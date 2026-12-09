package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.components.service
import com.intellij.openapi.project.ProjectManager
import com.intellij.util.concurrency.ThreadingAssertions
import kotlinx.coroutines.runBlocking

/**
 * `ProjectManager` によるプロジェクト終了の実装。
 *
 * IntelliJ Platform API への依存をこのクラスに閉じるため、利用側は Domain のインターフェースだけを参照する。 対象の特定は `ProjectPathMatcher`
 * に委ね、ファイル I/O を EDT の外で行うため、バックグラウンドスレッドからの呼び出しを前提とする。 終了は
 * `ProjectManager.closeAndDispose(project)` に委ねる。同 API は未保存のドキュメントとプロジェクト設定を 保存してから終了し、CloseHandler
 * と `VetoableProjectManagerListener` が拒否すれば `false` を返す。
 *
 * 終了は Platform 自身の async 実装（`ProjectManagerImpl.forceCloseProjectAsync`）と同じく EDT 上の write intent
 * read action で実行する。`writeIntentReadAction` は EDT 上では直接実行し、非 EDT では EDT へディスパッチするため、MCP
 * ハンドラーのバックグラウンドスレッドからでも呼び出せる。呼び出し元のブロックには `runBlocking` を用いる。
 */
class IntelliJProjectCloser : IdeProjectCloser {

    override fun close(projectPath: ProjectPath): ProjectCloseOutcome {
        ThreadingAssertions.assertBackgroundThread()

        // getOpenProjects() の Javadoc が read action の外での使用時に各プロジェクトの
        // isDisposed 確認を求めるため、走査時に破棄済みのプロジェクトを除外する。
        val openProjects = ProjectManager.getInstance().openProjects.filter { !it.isDisposed }
        val matcher = service<ProjectPathMatcher>()

        val target =
            openProjects.firstOrNull { matcher.matches(projectPath, it.basePath) }
                ?: return ProjectCloseOutcome.ProjectNotFound(
                    openProjects.mapNotNull { it.basePath },
                )

        val closed = runBlocking {
            writeIntentReadAction { ProjectManager.getInstance().closeAndDispose(target) }
        }
        return if (closed) ProjectCloseOutcome.Closed else ProjectCloseOutcome.Rejected
    }
}
