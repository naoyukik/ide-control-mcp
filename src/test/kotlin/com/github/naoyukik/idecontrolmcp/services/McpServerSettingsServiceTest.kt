package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class McpServerSettingsServiceTest : BasePlatformTestCase() {

    private lateinit var settings: McpServerSettingsService

    override fun setUp() {
        super.setUp()
        settings = McpServerSettingsService()
    }

    fun testDefaultPortIs3000() {
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    fun testGetStateReflectsChangedPort() {
        settings.port = 4321

        assertEquals(4321, settings.getState().port)
    }

    fun testLoadStateRestoresSavedPort() {
        val state = McpServerSettingsService.State()
        state.port = 4321

        settings.loadState(state)

        assertEquals(4321, settings.port)
    }

    fun testLoadStateFallsBackToDefaultForOutOfRangeValues() {
        for (invalid in listOf(0, 65536, -1)) {
            val state = McpServerSettingsService.State()
            state.port = invalid

            settings.loadState(state)

            assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
        }
    }
}
