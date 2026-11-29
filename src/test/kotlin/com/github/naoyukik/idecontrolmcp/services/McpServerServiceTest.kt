package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class McpServerServiceTest : BasePlatformTestCase() {

    private lateinit var scope: CoroutineScope
    private lateinit var service: McpServerService

    override fun setUp() {
        super.setUp()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)
    }

    override fun tearDown() {
        try {
            Disposer.dispose(service)
            scope.cancel()
        } finally {
            super.tearDown()
        }
    }

    fun testFirstStartRequestStartsServer() {
        service.requestStart()

        waitForState(McpServerState.RUNNING)
        assertEquals(McpServerState.RUNNING, service.serverState)
    }

    fun testRepeatedStartRequestsKeepOneServer() {
        service.requestStart()
        waitForState(McpServerState.RUNNING)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(McpServerState.RUNNING, service.serverState)
    }

    fun testFailedStartTransitionsToFailed() {
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start() = throw IllegalStateException("Port is occupied")

                    override fun stop() = Unit
                },
                testRootDisposable,
            )

        // McpServerService は生成時に lifecycle を解決するため、差し替え後に作り直す。
        Disposer.dispose(service)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)

        service.requestStart()

        waitForState(McpServerState.FAILED)
        assertEquals(McpServerState.FAILED, service.serverState)
    }

    fun testCancellationExceptionDoesNotMarkFailed() {
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start() = throw CancellationException("IDE shutdown")

                    override fun stop() = Unit
                },
                testRootDisposable,
            )

        Disposer.dispose(service)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)

        service.requestStart()
        Thread.sleep(100)

        assertEquals(McpServerState.STARTING, service.serverState)
    }

    fun testDisposeStopsServer() {
        var stopCallCount = 0
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start() = Unit

                    override fun stop() {
                        stopCallCount++
                    }
                },
                testRootDisposable,
            )

        Disposer.dispose(service)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)

        Disposer.dispose(service)

        assertEquals(1, stopCallCount)
        assertEquals(McpServerState.NOT_STARTED, service.serverState)
    }

    fun testDisposeMarksStoppedEvenWhenStopThrows() {
        var throwOnce = true
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start() = Unit

                    override fun stop() {
                        if (throwOnce) {
                            throwOnce = false
                            throw IllegalStateException("stop failed")
                        }
                    }
                },
                testRootDisposable,
            )

        Disposer.dispose(service)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        try {
            service.dispose()
        } catch (_: IllegalStateException) {
            // stop 自体の例外は呼び出し元へ伝播してよい。状態遷移が保証されることを検証する。
        }

        assertEquals(McpServerState.NOT_STARTED, service.serverState)
    }

    private fun waitForState(expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (service.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${service.serverState}")
    }
}
