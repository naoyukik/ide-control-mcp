package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.net.ServerSocket

class McpServerServiceTest : BasePlatformTestCase() {

    private lateinit var scope: CoroutineScope
    private lateinit var service: McpServerService
    private var occupiedPort: ServerSocket? = null

    override fun setUp() {
        super.setUp()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)
    }

    override fun tearDown() {
        try {
            occupiedPort?.close()
            Disposer.dispose(service)
            scope.cancel()
        } finally {
            super.tearDown()
        }
    }

    fun testFirstStartRequestStartsServer() {
        service.requestStart()

        waitForState(McpServerState.RUNNING)
        assertEquals(McpServerState.RUNNING, service.serverState)
    }

    fun testRepeatedStartRequestsKeepOneServer() {
        service.requestStart()
        waitForState(McpServerState.RUNNING)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(McpServerState.RUNNING, service.serverState)
    }

    fun testFailedStartTransitionsToFailed() {
        occupiedPort = ServerSocket(3000)

        service.requestStart()

        waitForState(McpServerState.FAILED)
        assertEquals(McpServerState.FAILED, service.serverState)
    }

    fun testDisposeStopsServer() {
        service.requestStart()
        waitForState(McpServerState.RUNNING)

        Disposer.dispose(service)

        assertEquals(McpServerState.NOT_STARTED, service.serverState)
        ServerSocket(3000).use { socket ->
            assertEquals(3000, socket.localPort)
        }
    }

    private fun waitForState(expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (service.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${service.serverState}")
    }
}
