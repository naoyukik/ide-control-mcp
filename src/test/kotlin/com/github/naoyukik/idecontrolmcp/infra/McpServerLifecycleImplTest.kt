package com.github.naoyukik.idecontrolmcp.infra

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

    fun testStartedServerRespondsToInitialize() {
        val server = McpServerLifecycleImpl()
        lifecycle = server

        server.start()

        val request = URL("http://127.0.0.1:3000/mcp").openConnection() as HttpURLConnection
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

    fun testStopReleasesPort() {
        val server = McpServerLifecycleImpl()
        lifecycle = server
        server.start()

        server.stop()
        lifecycle = null

        ServerSocket(3000).use { socket -> assertEquals(3000, socket.localPort) }
    }

    fun testStartFailurePropagatesWhenPortIsOccupied() {
        occupiedPort = ServerSocket(3000)
        val server = McpServerLifecycleImpl()
        lifecycle = server

        try {
            server.start()
            fail("Expected start() to fail when the port is occupied")
        } catch (expected: Exception) {
            assertNotNull(expected)
        }
    }

    private companion object {
        const val INITIALIZE_REQUEST =
            """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test-client","version":"1.0"}}}"""
    }
}
