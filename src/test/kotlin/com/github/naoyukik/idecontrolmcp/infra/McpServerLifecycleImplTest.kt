package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL

class McpServerLifecycleImplTest : BasePlatformTestCase() {

    private var lifecycle: McpServerLifecycleImpl? = null
    private var occupiedPort: ServerSocket? = null

    override fun tearDown() {
        try {
            lifecycle?.stop()
            occupiedPort?.close()
        } finally {
            super.tearDown()
        }
    }

    fun testStartedServerRespondsToInitializeOnCustomPort() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server

        server.start(port)

        val request =
            URL("http://${McpServerEndpoint.HOST}:$port${McpServerEndpoint.PATH}").openConnection()
                as HttpURLConnection
        request.requestMethod = "POST"
        request.connectTimeout = 5_000
        request.readTimeout = 5_000
        request.setRequestProperty("Content-Type", "application/json")
        request.setRequestProperty("Accept", "application/json, text/event-stream")
        request.doOutput = true
        request.outputStream.use { stream ->
            stream.write(INITIALIZE_REQUEST.toByteArray(Charsets.UTF_8))
        }

        val body = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertEquals(200, request.responseCode)
        assertTrue(body.contains("protocolVersion"))
        assertTrue(server.isRunning)
    }

    fun testStopReleasesCustomPort() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start(port)

        server.stop()
        lifecycle = null

        ServerSocket(port).use {}
    }

    fun testStartFailurePropagatesWhenPortIsOccupied() {
        val occupied = ServerSocket(0)
        occupiedPort = occupied
        val server = McpServerLifecycleImpl()
        lifecycle = server

        try {
            server.start(occupied.localPort)
            fail("Expected start() to fail when the port is occupied")
        } catch (expected: Exception) {
            assertNotNull(expected)
        }
    }

    fun testStartedServerListsCloseProjectTool() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start(port)

        val initialized = post(port, INITIALIZE_REQUEST, sessionId = null)
        assertEquals(200, initialized.code)
        val sessionId =
            initialized.headers.entries
                .firstOrNull { it.key.equals("mcp-session-id", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
        assertNotNull("initialize must return a session id", sessionId)

        val listed = post(port, TOOLS_LIST_REQUEST, sessionId)
        assertEquals(200, listed.code)
        assertTrue("tools/list must contain close_project", listed.body.contains(TOOL_NAME))
        assertTrue("close_project must declare projectPath", listed.body.contains("projectPath"))
        assertTrue(
            "close_project must declare readOnlyHint=false",
            Regex("\"readOnlyHint\"\\s*:\\s*false").containsMatchIn(listed.body),
        )
    }

    fun testStartedServerListsOpenProjectTool() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start(port)

        val initialized = post(port, INITIALIZE_REQUEST, sessionId = null)
        assertEquals(200, initialized.code)
        val sessionId =
            initialized.headers.entries
                .firstOrNull { it.key.equals("mcp-session-id", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
        assertNotNull("initialize must return a session id", sessionId)

        val listed = post(port, TOOLS_LIST_REQUEST, sessionId)
        assertEquals(200, listed.code)
        assertTrue(
            "tools/list must contain open_project",
            listed.body.contains(""""$OPEN_TOOL_NAME""""),
        )
        assertTrue("open_project must declare projectPath", listed.body.contains("projectPath"))
        assertTrue(
            "open_project must declare readOnlyHint=false",
            Regex(
                    "\"$OPEN_TOOL_NAME\".*?\"readOnlyHint\"\\s*:\\s*false",
                    RegexOption.DOT_MATCHES_ALL,
                )
                .containsMatchIn(listed.body),
        )
    }

    fun testStartedServerListsPinTabTool() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start(port)

        val initialized = post(port, INITIALIZE_REQUEST, sessionId = null)
        assertEquals(200, initialized.code)
        val sessionId =
            initialized.headers.entries
                .firstOrNull { it.key.equals("mcp-session-id", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
        assertNotNull("initialize must return a session id", sessionId)

        val listed = post(port, TOOLS_LIST_REQUEST, sessionId)
        assertEquals(200, listed.code)
        assertTrue("tools/list must contain pin_tab", listed.body.contains(""""$PIN_TOOL_NAME""""))
        assertTrue(
            "pin_tab must declare projectPath and filePath as required",
            Regex(
                    "\"$PIN_TOOL_NAME\".*?\"required\"\\s*:\\s*\\[[^\\]]*\"projectPath\"[^\\]]*\"filePath\"",
                    RegexOption.DOT_MATCHES_ALL,
                )
                .containsMatchIn(listed.body),
        )
        assertTrue(
            "pin_tab must declare readOnlyHint=false",
            Regex(
                    "\"$PIN_TOOL_NAME\".*?\"readOnlyHint\"\\s*:\\s*false",
                    RegexOption.DOT_MATCHES_ALL,
                )
                .containsMatchIn(listed.body),
        )
    }

    fun testStartedServerListsUnpinTabTool() {
        val port = findFreePort()
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start(port)

        val initialized = post(port, INITIALIZE_REQUEST, sessionId = null)
        assertEquals(200, initialized.code)
        val sessionId =
            initialized.headers.entries
                .firstOrNull { it.key.equals("mcp-session-id", ignoreCase = true) }
                ?.value
                ?.firstOrNull()
        assertNotNull("initialize must return a session id", sessionId)

        val listed = post(port, TOOLS_LIST_REQUEST, sessionId)
        assertEquals(200, listed.code)
        assertTrue(
            "tools/list must contain unpin_tab",
            listed.body.contains(""""$UNPIN_TOOL_NAME""""),
        )
        assertTrue(
            "unpin_tab must declare projectPath and filePath as required",
            Regex(
                    "\"$UNPIN_TOOL_NAME\".*?\"required\"\\s*:\\s*\\[[^\\]]*\"projectPath\"[^\\]]*\"filePath\"",
                    RegexOption.DOT_MATCHES_ALL,
                )
                .containsMatchIn(listed.body),
        )
        assertTrue(
            "unpin_tab must declare readOnlyHint=false",
            Regex(
                    "\"$UNPIN_TOOL_NAME\".*?\"readOnlyHint\"\\s*:\\s*false",
                    RegexOption.DOT_MATCHES_ALL,
                )
                .containsMatchIn(listed.body),
        )
    }

    private data class HttpResponse(
        val code: Int,
        val headers: Map<String, List<String>>,
        val body: String,
    )

    private fun post(port: Int, body: String, sessionId: String?): HttpResponse {
        val request =
            URL("http://${McpServerEndpoint.HOST}:$port${McpServerEndpoint.PATH}").openConnection()
                as HttpURLConnection
        request.requestMethod = "POST"
        request.connectTimeout = 5_000
        request.readTimeout = 5_000
        request.setRequestProperty("Content-Type", "application/json")
        request.setRequestProperty("Accept", "application/json, text/event-stream")
        sessionId?.let { request.setRequestProperty("Mcp-Session-Id", it) }
        request.doOutput = true
        request.outputStream.use { stream -> stream.write(body.toByteArray(Charsets.UTF_8)) }
        val responseBody = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return HttpResponse(request.responseCode, request.headerFields, responseBody)
    }

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    private companion object {
        const val TOOL_NAME = "close_project"
        const val OPEN_TOOL_NAME = "open_project"
        const val PIN_TOOL_NAME = "pin_tab"
        const val UNPIN_TOOL_NAME = "unpin_tab"
        const val INITIALIZE_REQUEST =
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test-client","version":"1.0"}}}"""
        const val TOOLS_LIST_REQUEST =
            """{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}"""
    }
}
