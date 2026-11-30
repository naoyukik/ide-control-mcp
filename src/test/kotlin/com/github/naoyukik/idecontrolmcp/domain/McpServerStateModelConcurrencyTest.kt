package com.github.naoyukik.idecontrolmcp.domain

import java.util.Collections
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Test

class McpServerStateModelConcurrencyTest {

    @Test
    fun `並行して起動要求しても一度だけ起動を許可する`() {
        repeat(50) { iteration ->
            val model = McpServerStateModel()
            val accepted = Collections.synchronizedList(mutableListOf<Boolean>())
            val start = CountDownLatch(1)
            val threads =
                (1..8).map {
                    Thread {
                        start.await()
                        accepted.add(model.requestStart())
                    }
                }

            threads.forEach { it.start() }
            start.countDown()
            threads.forEach { it.join() }

            assertEquals("iteration $iteration", 1, accepted.count { it })
        }
    }
}
