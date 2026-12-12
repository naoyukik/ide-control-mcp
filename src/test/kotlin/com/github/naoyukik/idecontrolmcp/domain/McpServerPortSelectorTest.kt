package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerPortSelectorTest {

    @Test
    fun `保存値が空きならそのポートを選択する`() {
        val availability = StubAvailability()
        val saved = McpServerPort(65523)

        val result = McpServerPortSelector.select(saved, availability)

        assertEquals(McpServerPortSelection.Selected(saved), result)
        assertEquals(listOf(65523), availability.checked)
    }

    @Test
    fun `保存値が使用中なら別ポートを探索せず失敗を返す`() {
        val saved = McpServerPort(65523)
        val availability = StubAvailability(65523)

        val result = McpServerPortSelector.select(saved, availability)

        assertEquals(
            McpServerPortSelection.Failed(saved, listOf(saved)),
            result,
        )
        assertEquals(listOf(65523), availability.checked)
    }

    @Test
    fun `保存値がない場合は 65501 から順に空きポートを選択する`() {
        val availability = StubAvailability(65501, 65502, 65503)

        val result = McpServerPortSelector.select(null, availability)

        assertEquals(McpServerPortSelection.Selected(McpServerPort(65504)), result)
        assertEquals(listOf(65501, 65502, 65503, 65504), availability.checked)
    }

    @Test
    fun `候補がすべて使用中なら失敗を返す`() {
        val availability = StubAvailability(*(65501..65535).toList().toIntArray())

        val result = McpServerPortSelector.select(null, availability)

        assertTrue(result is McpServerPortSelection.Failed)
        val failed = result as McpServerPortSelection.Failed
        assertNull(failed.savedPort)
        assertEquals((65501..65535).toList(), failed.checkedPorts.map { it.value })
    }

    @Test
    fun `保存値が 65501 で使用中でも 65502 へ逃げない`() {
        val availability = StubAvailability(65501)

        val result = McpServerPortSelector.select(McpServerPort.DEFAULT, availability)

        assertEquals(
            McpServerPortSelection.Failed(
                McpServerPort.DEFAULT,
                listOf(McpServerPort.DEFAULT),
            ),
            result,
        )
        assertEquals(listOf(65501), availability.checked)
    }

    @Test
    fun `探索範囲は 65501 から 65535 までである`() {
        assertEquals(65501, McpServerPortSelector.FIRST_CANDIDATE.value)
        assertEquals(65535, McpServerPortSelector.LAST_CANDIDATE.value)
    }

    private class StubAvailability(vararg busyPorts: Int) : McpServerPortAvailability {
        private val busy = busyPorts.toSet()
        val checked = mutableListOf<Int>()

        override fun isAvailable(port: Int): Boolean {
            checked.add(port)
            return port !in busy
        }
    }
}
