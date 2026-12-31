package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.util.concurrency.ThreadingAssertions
import kotlinx.coroutines.runBlocking

/**
 * `ProjectManager` によるプロジェクト終了の実装。
 *
 * 対象プロジェクトはプロジェクトスコープサービスのコンストラクタ注入で受け取るため、パス比較を行わない。 ファイル I/O を EDT
 * の外で行うため、バックグラウンドスレッドからの呼び出しを前提とする。 終了は `ProjectManager.closeAndDispose(project)` に委ねる。同 API
 * は未保存のドキュメントとプロジェクト設定を 保存してから終了し、CloseHandler と `VetoableProjectManagerListener` が拒否すれば `false`
 * を返す。
 *
 * 終了は Platform 自身の async 実装（`ProjectManagerImpl.forceCloseProjectAsync`）と同じく EDT 上の write intent
 * read action で実行する。`writeIntentReadAction` は EDT 上では直接実行し、非 EDT では EDT へディスパッチするため、MCP
 * ハンドラーのバックグラウンドスレッドからでも呼び出せる。呼び出し元のブロックには `runBlocking` を用いる。
 */
class IntelliJProjectCloser(private val project: Project) : IdeProjectCloser {

    override fun close(): ProjectCloseOutcome {
        ThreadingAssertions.assertBackgroundThread()

        val closed = runBlocking {
            writeIntentReadAction { ProjectManager.getInstance().closeAndDispose(project) }
        }
        return if (closed) ProjectCloseOutcome.Closed else ProjectCloseOutcome.Rejected
    }
}
