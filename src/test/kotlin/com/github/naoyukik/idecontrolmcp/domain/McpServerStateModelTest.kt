package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerStateModelTest {

    @Test
    fun `初期状態は未起動である`() {
        val model = McpServerStateModel()

        assertEquals(McpServerState.NOT_STARTED, model.state)
    }

    @Test
    fun `起動要求で起動中へ遷移する`() {
        val model = McpServerStateModel()

        assertTrue(model.requestStart())
        assertEquals(McpServerState.STARTING, model.state)
    }

    @Test
    fun `起動成功で実行中へ遷移する`() {
        val model = McpServerStateModel()
        model.requestStart()

        model.markRunning()

        assertEquals(McpServerState.RUNNING, model.state)
    }

    @Test
    fun `起動失敗で失敗へ遷移する`() {
        val model = McpServerStateModel()
        model.requestStart()

        model.markFailed()

        assertEquals(McpServerState.FAILED, model.state)
    }

    @Test
    fun `実行中の起動要求は冪等で追加起動しない`() {
        val model = McpServerStateModel()
        model.requestStart()
        model.markRunning()

        assertFalse(model.requestStart())
        assertEquals(McpServerState.RUNNING, model.state)
    }

    @Test
    fun `起動中の起動要求も冪等である`() {
        val model = McpServerStateModel()
        model.requestStart()

        assertFalse(model.requestStart())
        assertEquals(McpServerState.STARTING, model.state)
    }

    @Test
    fun `失敗後の起動要求は再起動しない`() {
        val model = McpServerStateModel()
        model.requestStart()
        model.markFailed()

        assertFalse(model.requestStart())
        assertEquals(McpServerState.FAILED, model.state)
    }

    @Test
    fun `停止で未起動へ戻り再起動できる`() {
        val model = McpServerStateModel()
        model.requestStart()
        model.markRunning()

        model.markStopped()

        assertEquals(McpServerState.NOT_STARTED, model.state)
        assertTrue(model.requestStart())
    }
}
