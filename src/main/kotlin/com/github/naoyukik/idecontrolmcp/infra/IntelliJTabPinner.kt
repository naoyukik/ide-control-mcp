package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.util.concurrency.ThreadingAssertions
import java.nio.file.Path

/**
 * IntelliJ Platform API によるエディタタブのピン留め処理の実装。
 *
 * プロジェクトの特定とファイルの解決はバックグラウンドスレッドで行い、ピン留め操作と操作後の状態確認だけを 1 つの EDT ブロックで実行する。 対象タブが存在しない場合は
 * `FileEditorManager.isFileOpen` で事前判定する。 EDT 内ではすべてのタブグループを対象とするため `FileEditorManagerEx.windows`
 * を走査し、 `EditorWindow.setFilePinned` が未オープンファイルで例外となるため `window.isFileOpen` をガードに用いる。
 */
class IntelliJTabPinner : IdeTabPinner {

    override fun pin(
        projectPath: ProjectPath,
        filePath: TabFilePath,
        pinned: Boolean,
    ): TabPinOutcome {
        ThreadingAssertions.assertBackgroundThread()

        // getOpenProjects() の Javadoc が read action の外での使用時に各プロジェクトの
        // isDisposed 確認を求めるため、走査時に破棄済みのプロジェクトを除外する。
        val matcher = service<ProjectPathMatcher>()
        val openProjects = ProjectManager.getInstance().openProjects.filter { !it.isDisposed }
        val project =
            openProjects.firstOrNull { matcher.matches(projectPath, it.basePath) }
                ?: return TabPinOutcome.ProjectNotFound(
                    projectPath.normalized.toString(),
                    openProjects.mapNotNull { it.basePath },
                )

        val rawPath = Path.of(filePath.rawValue)
        val resolvedPath =
            if (rawPath.isAbsolute) rawPath.normalize()
            else projectPath.normalized.resolve(rawPath).normalize()
        val virtualFile = LocalFileSystem.getInstance().findFileByNioFile(resolvedPath)
        if (virtualFile == null || virtualFile.isDirectory) {
            return TabPinOutcome.FileNotFound(resolvedPath.toString())
        }

        val editorManager = FileEditorManager.getInstance(project)
        if (!editorManager.isFileOpen(virtualFile)) {
            return TabPinOutcome.TabNotOpen(resolvedPath.toString())
        }

        var actualPinned = false
        ApplicationManager.getApplication().invokeAndWait {
            val ex = FileEditorManagerEx.getInstanceEx(project)
            ex.windows
                .filter { it.isFileOpen(virtualFile) }
                .forEach { it.setFilePinned(virtualFile, pinned) }
            actualPinned =
                ex.windows.any { it.isFileOpen(virtualFile) && it.isFilePinned(virtualFile) }
        }
        return TabPinOutcome.Pinned(resolvedPath.toString(), actualPinned)
    }
}
