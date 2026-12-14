package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.ide.impl.ProjectUtil
import com.intellij.openapi.components.service
import com.intellij.openapi.project.ProjectManager
import com.intellij.util.concurrency.ThreadingAssertions
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/**
 * `ProjectUtil.openOrImportAsync` によるプロジェクトを開く処理の実装。
 *
 * IntelliJ Platform API への依存をこのクラスに閉じるため、利用側は Domain のインターフェースだけを参照する。 対象の特定は `ProjectPathMatcher`
 * に委ね、ファイル I/O を EDT の外で行うため、バックグラウンドスレッドからの 呼び出しを前提とする。開く処理は `OpenProjectTask {
 * forceOpenInNewFrame = true }` で常に新規ウィンドウに委ね、 既存プロジェクトは閉じない。信頼判定は IDE 標準のダイアログに委ね、自動で付与しない。
 *
 * 完了の定義は `openOrImportAsync` の戻りであり、インデックスの完了は待たない。 戻り値 `null` は失敗として扱い、
 * `CancellationException`（信頼ダイアログのキャンセルを含む）は取りやめとして扱う。
 */
class IntelliJProjectOpener : IdeProjectOpener {

    override fun open(projectPath: ProjectPath): ProjectOpenOutcome {
        ThreadingAssertions.assertBackgroundThread()

        val path = projectPath.normalized
        if (!path.isAbsolute || !Files.exists(path) || !Files.isDirectory(path)) {
            return ProjectOpenOutcome.InvalidPath
        }

        // getOpenProjects() の Javadoc が read action の外での使用時に各プロジェクトの
        // isDisposed 確認を求めるため、走査時に破棄済みのプロジェクトを除外する。
        // 既に開いているプロジェクトを forceOpenInNewFrame = true で開こうとすると
        // CancellationException が再送されるため、呼び出し前に一致を判定する。
        val matcher = service<ProjectPathMatcher>()
        val alreadyOpened =
            ProjectManager.getInstance()
                .openProjects
                .filter { !it.isDisposed }
                .any { matcher.matches(projectPath, it.basePath) }
        if (alreadyOpened) return ProjectOpenOutcome.AlreadyOpened

        val opened =
            try {
                runBlocking {
                    ProjectUtil.openOrImportAsync(
                        path,
                        OpenProjectTask { forceOpenInNewFrame = true },
                    )
                }
            } catch (e: CancellationException) {
                return ProjectOpenOutcome.Cancelled
            } catch (e: Exception) {
                return ProjectOpenOutcome.Failed(
                    e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.name,
                )
            }

        return if (opened != null) {
            ProjectOpenOutcome.Opened
        } else {
            ProjectOpenOutcome.Failed("The IDE did not open any project for the specified path.")
        }
    }
}
