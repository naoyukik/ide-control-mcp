package com.github.naoyukik.idecontrolmcp.settings

import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerPortValidationTest {

    @Test
    fun `有効な入力文字列を受け付ける`() {
        assertTrue(McpServerPortValidation.isValidInput("1"))
        assertTrue(McpServerPortValidation.isValidInput("65535"))
    }

    @Test
    fun `範囲外と非数値の入力を拒否する`() {
        assertFalse(McpServerPortValidation.isValidInput("0"))
        assertFalse(McpServerPortValidation.isValidInput("65536"))
        assertFalse(McpServerPortValidation.isValidInput("-1"))
        assertFalse(McpServerPortValidation.isValidInput("abc"))
        assertFalse(McpServerPortValidation.isValidInput(""))
    }

    @Test
    fun `空きポートは適用可能と判定する`() {
        val availability = StubPortAvailability()

        assertTrue(McpServerPortValidation.canApply(4000, 65501, false, availability))
    }

    @Test
    fun `占有ポートは適用不可と判定する`() {
        val availability = StubPortAvailability()
        availability.available = false

        assertFalse(McpServerPortValidation.canApply(4000, 65501, false, availability))
    }

    @Test
    fun `実行中の自サーバーのポートは重複判定から除外する`() {
        val availability = StubPortAvailability()
        availability.available = false

        assertTrue(McpServerPortValidation.canApply(4000, 4000, true, availability))
    }

    @Test
    fun `停止中は自サーバーのポートも重複判定する`() {
        val availability = StubPortAvailability()
        availability.available = false

        assertFalse(McpServerPortValidation.canApply(4000, 4000, false, availability))
    }

    private class StubPortAvailability(var available: Boolean = true) : McpServerPortAvailability {
        override fun isAvailable(port: Int): Boolean = available
    }
}
