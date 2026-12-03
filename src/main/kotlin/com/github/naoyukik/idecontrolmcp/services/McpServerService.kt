package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.domain.McpServerStateModel
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * MCP サーバーの起動と停止を管理する App レベルのサービス。
 *
 * Infra の具象を参照せず、Domain のインターフェース経由でライフサイクルを操作する。
 */
@Service(Service.Level.APP)
class McpServerService(
    private val coroutineScope: CoroutineScope,
) : Disposable {

    private val stateModel = McpServerStateModel()
    private val lifecycle: McpServerLifecycle = service()
    private val settings: McpServerSettingsService = service()
    private val disposed = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    val serverState: McpServerState
        get() = stateModel.state

    /** 直近の起動要求で使用したポート。実行中サーバーのポートとして設定画面の検証に使う。 */
    @Volatile
    var currentPort: Int = McpServerEndpoint.DEFAULT_PORT
        private set

    /** 起動を要求する。既に起動中または起動済みの場合は何もしない。 */
    fun requestStart() {
        if (disposed.get()) return
        if (!stateModel.requestStart()) return
        // 新しい起動要求で以前の OFF 要求を打ち消す。
        stopRequested.set(false)
        val port = settings.port
        currentPort = port

        coroutineScope.launch {
            try {
                lifecycle.start(port)
                // 起動中に停止が要求された場合は、起動完了後に必ず停止して管理外のサーバーを残さない。
                if (shouldAbortStart()) {
                    lifecycle.stop()
                    return@launch
                }
                stateModel.markRunning()
                thisLogger().info("MCP server started at ${McpServerEndpoint.url(port)}")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (shouldAbortStart()) {
                    lifecycle.stop()
                    return@launch
                }
                stateModel.markFailed()
                thisLogger()
                    .warn(
                        "Failed to start MCP server at ${McpServerEndpoint.url(port)}",
                        e,
                    )
            }
        }
    }

    /** 停止を要求する。未起動なら何もしない。実際の停止は EDT をブロックしないようコルーチンで行う。 */
    fun requestStop() {
        if (disposed.get()) return
        if (!stateModel.requestStop()) return
        stopRequested.set(true)

        coroutineScope.launch {
            try {
                // 新しい起動要求が先に来た場合は停止しない。
                if (!stopRequested.get()) return@launch
                lifecycle.stop()
            } finally {
                if (stopRequested.get()) stateModel.markStopped()
            }
        }
    }

    /** 有効・無効の切替をサーバーの起動・停止へ反映し、状態変更をログへ記録する。 */
    fun applyEnabled(enabled: Boolean) {
        if (disposed.get()) return
        if (enabled) {
            requestStart()
            thisLogger().info("MCP server enabled at ${McpServerEndpoint.url(settings.port)}")
        } else {
            val port = currentPort
            requestStop()
            thisLogger().info("MCP server disabled at ${McpServerEndpoint.url(port)}")
        }
    }

    private fun shouldAbortStart(): Boolean = disposed.get() || stopRequested.get()

    override fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        try {
            lifecycle.stop()
        } finally {
            stateModel.markStopped()
        }
    }
}
