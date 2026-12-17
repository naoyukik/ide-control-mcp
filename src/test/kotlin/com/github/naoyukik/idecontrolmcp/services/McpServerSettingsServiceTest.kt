package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.intellij.openapi.components.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerSettingsServiceTest {

    @Test
    fun `ストレージの宣言は新ファイル名のみである`() {
        val state = McpServerSettingsService::class.java.getAnnotation(State::class.java)
        assertNotNull(state)

        assertEquals(listOf("ideControlMcpSettings.xml"), state.storages.map { it.value })
    }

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
    fun `未設定時は保存値なしとして扱う`() {
        val settings = McpServerSettingsService()

        assertFalse(settings.hasSavedPort)
        assertNull(settings.savedPortOrNull())
    }

    @Test
    fun `設定したポートは保存値として扱う`() {
        val settings = McpServerSettingsService()
        settings.port = 4321

        assertTrue(settings.hasSavedPort)
        assertEquals(McpServerPort(4321), settings.savedPortOrNull())
    }

    @Test
    fun `復元したポートは保存値として扱う`() {
        val settings = McpServerSettingsService()
        val state = McpServerSettingsService.State()
        state.port = 4321

        settings.loadState(state)

        assertTrue(settings.hasSavedPort)
        assertEquals(McpServerPort(4321), settings.savedPortOrNull())
    }

    @Test
    fun `範囲外の保存値も既定値へ正規化して保存値として扱う`() {
        val settings = McpServerSettingsService()
        val state = McpServerSettingsService.State()
        state.port = 0

        settings.loadState(state)

        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
        assertTrue(settings.hasSavedPort)
    }

    @Test
    fun `既定値と同じ値を設定しても保存値にならない`() {
        val settings = McpServerSettingsService()

        settings.port = McpServerEndpoint.DEFAULT_PORT

        assertFalse(settings.hasSavedPort)
        assertNull(settings.savedPortOrNull())
    }

    @Test
    fun `選択した既定値ポートは保存値になる`() {
        val settings = McpServerSettingsService()

        settings.saveSelectedPort(McpServerPort(McpServerEndpoint.DEFAULT_PORT))

        assertTrue(settings.hasSavedPort)
        assertEquals(
            McpServerPort(McpServerEndpoint.DEFAULT_PORT),
            settings.savedPortOrNull(),
        )
    }

    @Test
    fun `選択したポートが永続化用の状態へ反映される`() {
        val settings = McpServerSettingsService()

        settings.saveSelectedPort(McpServerPort(50000))

        assertEquals(50000, settings.getState().port)
        assertEquals(McpServerPort(50000), settings.savedPortOrNull())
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

    @Test
    fun `未設定時の有効状態は true である`() {
        val settings = McpServerSettingsService()

        assertTrue(settings.enabled)
    }

    @Test
    fun `変更した有効状態が状態へ反映される`() {
        val settings = McpServerSettingsService()
        settings.enabled = false

        assertFalse(settings.getState().enabled)
    }

    @Test
    fun `保存済み有効状態が復元される`() {
        val settings = McpServerSettingsService()
        val state = McpServerSettingsService.State()
        state.enabled = false

        settings.loadState(state)

        assertFalse(settings.enabled)
    }

    @Test
    fun `有効状態の保存値がない場合は既定値が維持される`() {
        val settings = McpServerSettingsService()
        settings.enabled = false

        settings.loadState(McpServerSettingsService.State())

        assertTrue(settings.enabled)
    }
}
