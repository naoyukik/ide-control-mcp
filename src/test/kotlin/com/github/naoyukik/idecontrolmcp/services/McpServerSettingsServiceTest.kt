package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import org.junit.Assert.assertEquals
import org.junit.Test

class McpServerSettingsServiceTest {

    @Test
    fun `未設定時のポートは既定値である`() {
        val settings = McpServerSettingsService()

        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    @Test
    fun `変更したポートが状態へ反映される`() {
        val settings = McpServerSettingsService()
        settings.port = 4321

        assertEquals(4321, settings.getState().port)
    }

    @Test
    fun `保存済みポートが復元される`() {
        val settings = McpServerSettingsService()
        val state = McpServerSettingsService.State()
        state.port = 4321

        settings.loadState(state)

        assertEquals(4321, settings.port)
    }

    @Test
    fun `範囲外の保存値は既定値へ戻る`() {
        val settings = McpServerSettingsService()

        for (invalid in listOf(0, 65536, -1)) {
            val state = McpServerSettingsService.State()
            state.port = invalid

            settings.loadState(state)

            assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
        }
    }
}
