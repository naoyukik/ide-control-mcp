package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.util.concurrency.ThreadingAssertions
import java.nio.file.Path

/**
 * IntelliJ Platform API によるエディタタブのピン留め処理の実装。
 *
 * 対象プロジェクトはプロジェクトスコープサービスのコンストラクタ注入で受け取る。 ファイルの解決は バックグラウンドスレッドで行い、ピン留め操作と操作後の状態確認だけを 1 つの EDT
 * ブロックで実行する。 対象タブが存在しない場合は `FileEditorManager.isFileOpen` で事前判定する。 EDT 内ではすべてのタブグループを対象とするため
 * `FileEditorManagerEx.windows` を走査し、 `EditorWindow.setFilePinned` が未オープンファイルで例外となるため
 * `window.isFileOpen` をガードに用いる。
 */
class IntelliJTabPinner(private val project: Project) : IdeTabPinner {

    override fun pin(filePath: TabFilePath, pinned: Boolean): TabPinOutcome {
        ThreadingAssertions.assertBackgroundThread()

        val basePath =
            project.basePath?.let { Path.of(it) }
                ?: return TabPinOutcome.FileNotFound(
                    filePath.toString(),
                )
        val rawPath = Path.of(filePath.rawValue)
        val resolvedPath =
            if (rawPath.isAbsolute) rawPath.normalize() else basePath.resolve(rawPath).normalize()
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
