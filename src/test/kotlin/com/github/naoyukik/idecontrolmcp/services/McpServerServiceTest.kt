package com.github.naoyukik.idecontrolmcp.services

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.infra.FakeMcpServerPortAvailability
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.DefaultLogger
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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

    fun testRequestStartSelectsDefaultPortAndPersistsIt() {
        val startedPorts = mutableListOf<Int>()
        val availability = FakeMcpServerPortAvailability()
        replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(listOf(McpServerEndpoint.DEFAULT_PORT), startedPorts)
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
        assertEquals(McpServerEndpoint.DEFAULT_PORT, availability.lastCheckedPort)
    }

    fun testRequestStartUsesSavedPortWithoutSearchingOthers() {
        settings.port = 45678
        val startedPorts = mutableListOf<Int>()
        val availability = FakeMcpServerPortAvailability()
        replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(listOf(45678), startedPorts)
        assertEquals(45678, availability.lastCheckedPort)
    }

    fun testRequestStartUsesPortRestoredFromSavedState() {
        settings.loadState(McpServerSettingsService.State().apply { port = 45678 })
        val startedPorts = mutableListOf<Int>()
        val availability = FakeMcpServerPortAvailability()
        replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        assertEquals(listOf(45678), startedPorts)
        assertEquals(45678, availability.lastCheckedPort)
    }

    fun testRestoredPortInUseIsNotChangedToAnotherPort() {
        withRecordingLogger {
            settings.loadState(McpServerSettingsService.State().apply { port = 45678 })
            val startedPorts = mutableListOf<Int>()
            val availability = FakeMcpServerPortAvailability().apply { available = false }
            replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

            service.requestStart()

            waitForState(McpServerState.FAILED)
            assertTrue(startedPorts.isEmpty())
            assertEquals(45678, settings.port)
            assertEquals(45678, availability.lastCheckedPort)
        }
    }

    fun testRequestStartFailsAndKeepsSavedPortWhenItIsInUse() {
        withRecordingLogger {
            settings.port = 45678
            val startedPorts = mutableListOf<Int>()
            val availability = FakeMcpServerPortAvailability().apply { available = false }
            replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

            // ポート選択は非同期に行われるため、起動要求自体は受理される。
            val result = service.requestStart()

            assertTrue(result)
            waitForState(McpServerState.FAILED)
            assertTrue(startedPorts.isEmpty())
            assertEquals(45678, settings.port)
            assertEquals(45678, availability.lastCheckedPort)
        }
    }

    fun testRequestStartFailsWithoutStartingWhenAllCandidatesAreInUse() {
        withRecordingLogger {
            val startedPorts = mutableListOf<Int>()
            val availability = FakeMcpServerPortAvailability().apply { available = false }
            replaceServiceWithLifecycle(recordingLifecycle(startedPorts), availability)

            // ポート選択は非同期に行われるため、起動要求自体は受理される。
            val result = service.requestStart()

            assertTrue(result)
            waitForState(McpServerState.FAILED)
            assertTrue(startedPorts.isEmpty())
            assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
            assertFalse(settings.hasSavedPort)
            assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.getState().port)
        }
    }

    fun testPortSelectionFailureIsLoggedAsError() {
        withRecordingLogger { logger ->
            settings.port = 45678
            val availability = FakeMcpServerPortAvailability().apply { available = false }
            replaceServiceWithLifecycle(
                recordingLifecycle(mutableListOf()),
                availability,
            )

            service.requestStart()
            waitForState(McpServerState.FAILED)

            assertTrue(logger.messages.any { it.contains("in use") })
        }
    }

    fun testRestartWaitsForStopBeforeSelectingPort() {
        settings.port = 45678
        val boundPort = AtomicInteger(-1)
        val stopEntered = AtomicBoolean(false)
        val allowStop = CountDownLatch(1)
        val startedPorts = Collections.synchronizedList(mutableListOf<Int>())
        val lifecycle =
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = boundPort.get() >= 0

                override fun start(port: Int) {
                    startedPorts.add(port)
                    boundPort.set(port)
                }

                override fun stop() {
                    stopEntered.set(true)
                    allowStop.await(5, TimeUnit.SECONDS)
                    boundPort.set(-1)
                }
            }
        val availability =
            object : McpServerPortAvailability {
                override fun isAvailable(port: Int): Boolean = boundPort.get() != port
            }
        replaceServiceWithLifecycle(lifecycle, availability)

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        service.requestStop()
        waitUntil { stopEntered.get() }

        // 停止が完了する前に再起動を要求しても、ポート選択は停止完了後に行われるため自己ポートを占有中と誤判定しない。
        val accepted = service.requestStart()
        allowStop.countDown()

        assertTrue(accepted)
        waitForState(McpServerState.RUNNING)
        assertEquals(listOf(45678, 45678), startedPorts.toList())
    }

    fun testSelectedPortIsNotSavedWhenStartFails() {
        val availability = FakeMcpServerPortAvailability()
        val lifecycle =
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = false

                override fun start(port: Int) = throw IllegalStateException("Port is occupied")

                override fun stop() = Unit
            }
        replaceServiceWithLifecycle(lifecycle, availability)

        service.requestStart()
        waitForState(McpServerState.FAILED)

        assertFalse(settings.hasSavedPort)
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.getState().port)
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

    fun testRequestStopStopsRunningServer() {
        val stopCalls = AtomicInteger()
        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = false

                override fun start(port: Int) = Unit

                override fun stop() {
                    stopCalls.incrementAndGet()
                }
            },
        )

        service.requestStart()
        waitForState(McpServerState.RUNNING)

        service.requestStop()

        waitForState(McpServerState.NOT_STARTED)
        waitUntil { stopCalls.get() == 1 }
        assertEquals(1, stopCalls.get())
    }

    fun testRequestStopWhenNotStartedDoesNotStop() {
        val stopCalls = AtomicInteger()
        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = false

                override fun start(port: Int) = Unit

                override fun stop() {
                    stopCalls.incrementAndGet()
                }
            },
        )

        service.requestStop()
        Thread.sleep(100)

        assertEquals(0, stopCalls.get())
        assertEquals(McpServerState.NOT_STARTED, service.serverState)
    }

    fun testRequestStopFromFailedResetsToNotStarted() {
        val stopCalls = AtomicInteger()
        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = false

                override fun start(port: Int) = throw IllegalStateException("Port is occupied")

                override fun stop() {
                    stopCalls.incrementAndGet()
                }
            },
        )

        service.requestStart()
        waitForState(McpServerState.FAILED)

        service.requestStop()

        waitForState(McpServerState.NOT_STARTED)
        waitUntil { stopCalls.get() == 1 }
        assertEquals(1, stopCalls.get())
    }

    fun testRequestStopDuringStartupStopsServerAfterStartCompletes() {
        val startCalls = AtomicInteger()
        val stopCalls = AtomicInteger()
        val started = AtomicBoolean(false)
        val startEntered = CountDownLatch(1)
        val allowStart = CountDownLatch(1)

        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = started.get()

                override fun start(port: Int) {
                    startCalls.incrementAndGet()
                    startEntered.countDown()
                    allowStart.await()
                    started.set(true)
                }

                override fun stop() {
                    if (started.compareAndSet(true, false)) {
                        stopCalls.incrementAndGet()
                    }
                }
            },
        )

        service.requestStart()
        assertTrue(startEntered.await(5, TimeUnit.SECONDS))

        service.requestStop()
        allowStart.countDown()

        waitForState(McpServerState.NOT_STARTED)
        waitUntil { stopCalls.get() == 1 }
        assertEquals(1, startCalls.get())
        assertEquals(1, stopCalls.get())
        assertEquals(McpServerState.NOT_STARTED, service.serverState)
    }

    fun testStopThenStartDuringStartupKeepsNewServerRunning() {
        // postStartupActivity の自動起動を先に完了させ、フェイクへの干渉を防ぐ。
        val appService = ApplicationManager.getApplication().service<McpServerService>()
        val startupDeadline = System.currentTimeMillis() + 10_000
        while (
            appService.serverState != McpServerState.RUNNING &&
                System.currentTimeMillis() < startupDeadline
        ) {
            Thread.sleep(20)
        }
        assertEquals(McpServerState.RUNNING, appService.serverState)

        val startCalls = AtomicInteger()
        val stopCalls = AtomicInteger()
        val started = AtomicBoolean(false)
        val startEntered = CountDownLatch(1)
        val allowStart = CountDownLatch(1)

        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = started.get()

                override fun start(port: Int) {
                    startCalls.incrementAndGet()
                    startEntered.countDown()
                    allowStart.await()
                    started.set(true)
                }

                override fun stop() {
                    if (started.compareAndSet(true, false)) {
                        stopCalls.incrementAndGet()
                    }
                }
            },
        )

        service.requestStart()
        assertTrue(startEntered.await(5, TimeUnit.SECONDS))

        service.requestStop()
        service.requestStart()
        allowStart.countDown()

        waitForState(McpServerState.RUNNING)
        waitUntil { stopCalls.get() == 1 }
        Thread.sleep(100)

        assertEquals(2, startCalls.get())
        assertEquals(1, stopCalls.get())
        assertEquals(McpServerState.RUNNING, service.serverState)
    }

    fun testApplyEnabledStartsAndStopsServer() {
        val startCalls = AtomicInteger()
        val stopCalls = AtomicInteger()
        replaceServiceWithLifecycle(
            object : McpServerLifecycle {
                override val isRunning: Boolean
                    get() = false

                override fun start(port: Int) {
                    startCalls.incrementAndGet()
                }

                override fun stop() {
                    stopCalls.incrementAndGet()
                }
            },
        )

        service.applyEnabled(true)
        waitForState(McpServerState.RUNNING)

        service.applyEnabled(false)
        waitForState(McpServerState.NOT_STARTED)
        waitUntil { stopCalls.get() == 1 }

        service.applyEnabled(true)
        waitForState(McpServerState.RUNNING)

        assertEquals(2, startCalls.get())
        assertEquals(1, stopCalls.get())
    }

    fun testApplyEnabledLogsStateChanges() {
        withRecordingLogger { logger ->
            service.applyEnabled(true)
            waitForState(McpServerState.RUNNING)

            service.applyEnabled(false)
            waitForState(McpServerState.NOT_STARTED)
            waitUntil { logger.messages.any { it.startsWith("MCP server disabled at ") } }

            assertTrue(
                logger.messages.any {
                    it == "MCP server started at ${McpServerEndpoint.url(settings.port)}"
                },
            )
            assertTrue(logger.messages.any { it == "MCP server enabled" })
            assertTrue(logger.messages.any { it.startsWith("MCP server disabled at ") })
        }
    }

    private fun replaceServiceWithLifecycle(
        lifecycle: McpServerLifecycle,
        availability: McpServerPortAvailability = FakeMcpServerPortAvailability(),
    ) {
        Disposer.dispose(service)
        scope.cancel()
        ApplicationManager.getApplication()
            .replaceService(McpServerLifecycle::class.java, lifecycle, testRootDisposable)
        ApplicationManager.getApplication()
            .replaceService(
                McpServerPortAvailability::class.java,
                availability,
                testRootDisposable,
            )
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        service = McpServerService(scope)
    }

    private fun recordingLifecycle(startedPorts: MutableList<Int>): McpServerLifecycle =
        object : McpServerLifecycle {
            override val isRunning: Boolean
                get() = false

            override fun start(port: Int) {
                startedPorts.add(port)
            }

            override fun stop() = Unit
        }

    private fun waitForState(expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (service.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${service.serverState}")
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("Condition was not met within 10 seconds")
    }

    private fun <T> withRecordingLogger(block: (RecordingLogger) -> T): T {
        val logger = RecordingLogger()
        val previousFactory = Logger.getFactory()
        Logger.setFactory(RecordingLoggerFactory(logger))
        try {
            return block(logger)
        } finally {
            Logger.setFactory(previousFactory)
        }
    }

    private class RecordingLogger : DefaultLogger("test") {
        val messages = Collections.synchronizedList(mutableListOf<String>())

        override fun info(message: String) {
            messages.add(message)
        }

        override fun error(message: String) {
            messages.add(message)
        }
    }

    private class RecordingLoggerFactory(private val logger: RecordingLogger) : Logger.Factory {
        override fun getLoggerInstance(category: String): Logger = logger
    }
}
