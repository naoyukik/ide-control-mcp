package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class McpServerServiceTest : BasePlatformTestCase() {

    private lateinit var scope: CoroutineScope
    private lateinit var service: McpServerService
    private lateinit var settings: McpServerSettingsService

    override fun setUp() {
        super.setUp()
        settings = McpServerSettingsService()
        ApplicationManager.getApplication()
            .replaceService(McpServerSettingsService::class.java, settings, testRootDisposable)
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

    fun testRequestStartUsesSavedPortFromSettings() {
        settings.port = 45678
        val startedPorts = mutableListOf<Int>()
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start(port: Int) {
                        startedPorts.add(port)
                    }

                    override fun stop() = Unit
                },
                testRootDisposable,
            )

        // McpServerService は生成時にライフサイクルを解決するため、差し替え後に作り直す。
        Disposer.dispose(service)
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(listOf(45678), startedPorts)
        assertEquals(45678, service.currentPort)
    }

    fun testFailedStartTransitionsToFailed() {
        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = false

                    override fun start(port: Int) = throw IllegalStateException("Port is occupied")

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

                    override fun start(port: Int) = throw CancellationException("IDE shutdown")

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

                    override fun start(port: Int) = Unit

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

                    override fun start(port: Int) = Unit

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

    fun testDisposeDuringStartupStopsServerAfterStartCompletes() {
        var startCallCount = 0
        var stopCallCount = 0
        var started = false
        val startEntered = CountDownLatch(1)
        val allowStart = CountDownLatch(1)

        ApplicationManager.getApplication()
            .replaceService(
                McpServerLifecycle::class.java,
                object : McpServerLifecycle {
                    override val isRunning: Boolean
                        get() = started

                    override fun start(port: Int) {
                        startCallCount++
                        startEntered.countDown()
                        allowStart.await()
                        started = true
                    }

                    override fun stop() {
                        if (started) {
                            stopCallCount++
                            started = false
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
        assertTrue(startEntered.await(5, TimeUnit.SECONDS))

        service.dispose()
        allowStart.countDown()
        Thread.sleep(100)

        assertEquals(1, startCallCount)
        assertEquals(1, stopCallCount)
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
