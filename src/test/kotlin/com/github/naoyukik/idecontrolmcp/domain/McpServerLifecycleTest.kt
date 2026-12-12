package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServerLifecycleTest {

    @Test
    fun `起動と停止で状態照会が変化する`() {
        val lifecycle = FakeMcpServerLifecycle()

        assertFalse(lifecycle.isRunning)
        lifecycle.start(65501)
        assertTrue(lifecycle.isRunning)
        lifecycle.stop()
        assertFalse(lifecycle.isRunning)
    }

    private class FakeMcpServerLifecycle : McpServerLifecycle {
        override var isRunning: Boolean = false
            private set

        override fun start(port: Int) {
            isRunning = true
        }

        override fun stop() {
            isRunning = false
        }
    }
}
