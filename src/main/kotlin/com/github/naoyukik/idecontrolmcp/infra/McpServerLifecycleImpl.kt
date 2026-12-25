package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.intellij.openapi.components.service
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
    override fun start(port: Int) {
        if (engine != null) return

        val server =
            Server(
                Implementation(name = SERVER_NAME, version = SERVER_VERSION),
                ServerOptions(
                    capabilities =
                        ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false)),
                ),
            )

        // addTool は capabilities.tools が null だと IllegalStateException を投げるため、
        // 上の capabilities 宣言を登録より先行させる。
        val closeProjectTool = CloseProjectTool(service<IdeProjectCloser>())
        server.addTool(
            name = CloseProjectTool.TOOL_NAME,
            description = CloseProjectTool.TOOL_DESCRIPTION,
            inputSchema = CloseProjectTool.INPUT_SCHEMA,
            toolAnnotations = CloseProjectTool.TOOL_ANNOTATIONS,
        ) { request ->
            closeProjectTool.handle(request)
        }

        val openProjectTool = OpenProjectTool(service<IdeProjectOpener>())
        server.addTool(
            name = OpenProjectTool.TOOL_NAME,
            description = OpenProjectTool.TOOL_DESCRIPTION,
            inputSchema = OpenProjectTool.INPUT_SCHEMA,
            toolAnnotations = OpenProjectTool.TOOL_ANNOTATIONS,
        ) { request ->
            openProjectTool.handle(request)
        }

        val pinTabTool = PinTabTool(service<IdeTabPinner>())
        server.addTool(
            name = PinTabTool.TOOL_NAME,
            description = PinTabTool.TOOL_DESCRIPTION,
            inputSchema = PinTabTool.INPUT_SCHEMA,
            toolAnnotations = PinTabTool.TOOL_ANNOTATIONS,
        ) { request ->
            pinTabTool.handle(request)
        }

        val unpinTabTool = UnpinTabTool(service<IdeTabPinner>())
        server.addTool(
            name = UnpinTabTool.TOOL_NAME,
            description = UnpinTabTool.TOOL_DESCRIPTION,
            inputSchema = UnpinTabTool.INPUT_SCHEMA,
            toolAnnotations = UnpinTabTool.TOOL_ANNOTATIONS,
        ) { request ->
            unpinTabTool.handle(request)
        }

        val startedEngine =
            try {
                embeddedServer(
                        CIO,
                        host = McpServerEndpoint.HOST,
                        port = port,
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
