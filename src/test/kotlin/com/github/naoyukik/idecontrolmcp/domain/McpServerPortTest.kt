package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerPortTest {

    @Test
    fun `境界値 1 と 65535 は有効である`() {
        assertEquals(1, McpServerPort(1).value)
        assertEquals(65535, McpServerPort(65535).value)
        assertTrue(McpServerPort.isValid(1))
        assertTrue(McpServerPort.isValid(65535))
    }

    @Test
    fun `範囲外の値は無効である`() {
        assertFalse(McpServerPort.isValid(0))
        assertFalse(McpServerPort.isValid(65536))
        assertFalse(McpServerPort.isValid(-1))
    }

    @Test
    fun `範囲外の値で生成すると例外を投げる`() {
        assertThrows(IllegalArgumentException::class.java) { McpServerPort(0) }
        assertThrows(IllegalArgumentException::class.java) { McpServerPort(65536) }
    }

    @Test
    fun `既定値は 65501 である`() {
        assertEquals(65501, McpServerPort.DEFAULT.value)
    }
}
