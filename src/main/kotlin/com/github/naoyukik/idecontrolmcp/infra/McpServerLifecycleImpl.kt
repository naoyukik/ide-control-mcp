package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import kotlinx.coroutines.runBlocking

/**
 * MCP Kotlin SDK と Ktor の CIO エンジンによるライフサイクル実装。
 *
 * SDK と Ktor への依存をこのクラスに閉じるため、利用側は Domain のインターフェースだけを参照する。
 */
class McpServerLifecycleImpl : McpServerLifecycle {

    private var engine: EmbeddedServer<*, *>? = null
    private var sdkServer: Server? = null

    override val isRunning: Boolean
        get() = engine != null

    @Synchronized
    override fun start() {
        if (engine != null) return

        val server =
            Server(
                Implementation(name = SERVER_NAME, version = SERVER_VERSION),
                ServerOptions(capabilities = ServerCapabilities()),
            )

        val startedEngine =
            try {
                embeddedServer(
                        CIO,
                        host = McpServerEndpoint.HOST,
                        port = McpServerEndpoint.DEFAULT_PORT,
                    ) {
                        mcpStreamableHttp(path = McpServerEndpoint.PATH) { server }
                    }
                    .start(wait = false)
            } catch (e: Exception) {
                runBlocking { server.close() }
                throw e
            }

        sdkServer = server
        engine = startedEngine
    }

    @Synchronized
    override fun stop() {
        val currentEngine = engine ?: return
        engine = null
        currentEngine.stop()

        val server = sdkServer
        sdkServer = null
        if (server != null) runBlocking { server.close() }
    }

    private companion object {
        const val SERVER_NAME = "ide-control-mcp"
        const val SERVER_VERSION = "0.0.1"
    }
}
