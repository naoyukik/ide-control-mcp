package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.domain.McpServerStateModel
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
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

    val serverState: McpServerState
        get() = stateModel.state

    /** 起動を要求する。既に起動中または起動済みの場合は何もしない。 */
    fun requestStart() {
        if (!stateModel.requestStart()) return

        coroutineScope.launch {
            try {
                lifecycle.start()
                stateModel.markRunning()
                thisLogger().info("MCP server started at ${McpServerEndpoint.url}")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                stateModel.markFailed()
                thisLogger().warn("Failed to start MCP server at ${McpServerEndpoint.url}", e)
            }
        }
    }

    override fun dispose() {
        try {
            lifecycle.stop()
        } finally {
            stateModel.markStopped()
        }
    }
}
