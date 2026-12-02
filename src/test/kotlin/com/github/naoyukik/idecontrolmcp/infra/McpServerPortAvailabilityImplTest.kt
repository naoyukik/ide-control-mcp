package com.github.naoyukik.idecontrolmcp.infra

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.net.ServerSocket

class McpServerPortAvailabilityImplTest : BasePlatformTestCase() {

    private val availability = McpServerPortAvailabilityImpl()

    fun testFreePortIsAvailable() {
        val port = ServerSocket(0).use { it.localPort }

        assertTrue(availability.isAvailable(port))
    }

    fun testOccupiedPortIsUnavailable() {
        ServerSocket(0).use { occupied ->
            assertFalse(availability.isAvailable(occupied.localPort))
        }
    }
}
