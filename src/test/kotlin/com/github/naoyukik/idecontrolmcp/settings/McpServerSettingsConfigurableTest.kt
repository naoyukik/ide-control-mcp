package com.github.naoyukik.idecontrolmcp.settings

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerLifecycle
import com.github.naoyukik.idecontrolmcp.domain.McpServerPort
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import com.intellij.util.ui.UIUtil
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.JCheckBox
import javax.swing.JTextField
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class McpServerSettingsConfigurableTest : BasePlatformTestCase() {

    private lateinit var settings: McpServerSettingsService
    private lateinit var availability: StubPortAvailability
    private lateinit var lifecycle: RecordingLifecycle
    private lateinit var server: McpServerService
    private lateinit var scope: CoroutineScope
    private lateinit var configurable: McpServerSettingsConfigurable
    private lateinit var panel: DialogPanel

    override fun setUp() {
        super.setUp()
        settings = McpServerSettingsService()
        availability = StubPortAvailability()
        ApplicationManager.getApplication()
            .replaceService(McpServerSettingsService::class.java, settings, testRootDisposable)
        ApplicationManager.getApplication()
            .replaceService(McpServerPortAvailability::class.java, availability, testRootDisposable)

        lifecycle = RecordingLifecycle()
        ApplicationManager.getApplication()
            .replaceService(McpServerLifecycle::class.java, lifecycle, testRootDisposable)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        server = McpServerService(scope)
        ApplicationManager.getApplication()
            .replaceService(McpServerService::class.java, server, testRootDisposable)
    }

    override fun tearDown() {
        try {
            Disposer.dispose(server)
            scope.cancel()
        } finally {
            super.tearDown()
        }
    }

    fun testInitialValueShowsSavedPort() {
        settings.port = 4321
        setUpPanel()

        assertEquals("4321", portField().text)
    }

    fun testIsModifiedDetectsInputChange() {
        settings.port = McpServerEndpoint.DEFAULT_PORT
        setUpPanel()
        assertFalse(configurable.isModified())

        portField().text = "4321"

        assertTrue(configurable.isModified())
    }

    fun testApplySavesPort() {
        setUpPanel()
        portField().text = "4321"

        configurable.apply()

        assertEquals(4321, settings.port)
    }

    fun testOutOfRangeInputIsBlocked() {
        setUpPanel()
        portField().text = "0"

        assertTrue(panel.validateAll().isNotEmpty())
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    fun testNonNumericInputUsesRangeErrorOnApply() {
        setUpPanel()
        val rangeMessage =
            MyBundle.message("mcp.settings.port.error.range", McpServerPort.MIN, McpServerPort.MAX)
        val inUseMessage = MyBundle.message("mcp.settings.port.error.inUse")

        for (input in listOf("", "abc")) {
            portField().text = input

            val errors = panel.validateAll()
            assertTrue(
                "Expected range error for '$input'",
                errors.any { it.message == rangeMessage },
            )
            assertTrue(
                "Unexpected in-use error for '$input'",
                errors.none { it.message == inUseMessage },
            )
        }
    }

    fun testOccupiedPortIsBlocked() {
        availability.available = false
        setUpPanel()
        portField().text = "4321"

        assertTrue(panel.validateAll().isNotEmpty())
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    fun testApplyWithoutEditingPortDoesNotMarkPortAsSaved() {
        settings.enabled = false
        setUpPanel()

        configurable.apply()

        assertFalse(settings.hasSavedPort)
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    fun testApplyWithEditedPortMarksPortAsSaved() {
        settings.enabled = false
        setUpPanel()
        portField().text = "4321"

        configurable.apply()

        assertTrue(settings.hasSavedPort)
        assertEquals(4321, settings.port)
    }

    fun testInitialValueShowsSavedEnabledState() {
        settings.enabled = false
        setUpPanel()

        assertFalse(enabledCheckBox().isSelected)
    }

    fun testIsModifiedDetectsEnabledChange() {
        settings.enabled = true
        setUpPanel()
        assertFalse(configurable.isModified())

        enabledCheckBox().isSelected = false

        assertTrue(configurable.isModified())
    }

    fun testApplySavesEnabledAndStartsServer() {
        settings.enabled = false
        setUpPanel()
        enabledCheckBox().isSelected = true

        configurable.apply()

        assertTrue(settings.enabled)
        waitForState(McpServerState.RUNNING)
        assertEquals(1, lifecycle.startCalls.get())
    }

    fun testApplyStopsServerWhenDisabled() {
        settings.enabled = true
        setUpPanel()
        server.requestStart()
        waitForState(McpServerState.RUNNING)
        enabledCheckBox().isSelected = false

        configurable.apply()

        assertFalse(settings.enabled)
        waitForState(McpServerState.NOT_STARTED)
        waitUntil { lifecycle.stopCalls.get() == 1 }
    }

    fun testApplyReportsValidationErrorAndDoesNotToggleServer() {
        settings.enabled = false
        setUpPanel()
        val rangeMessage =
            MyBundle.message("mcp.settings.port.error.range", McpServerPort.MIN, McpServerPort.MAX)
        val inUseMessage = MyBundle.message("mcp.settings.port.error.inUse")
        portField().text = "0"
        enabledCheckBox().isSelected = true

        var exception: ConfigurationException? = null
        try {
            configurable.apply()
        } catch (e: ConfigurationException) {
            exception = e
        }

        assertNotNull(exception)
        assertTrue(exception!!.message in listOf(rangeMessage, inUseMessage))
        assertEquals(McpServerState.NOT_STARTED, server.serverState)
        assertEquals(0, lifecycle.startCalls.get())
    }

    private fun setUpPanel() {
        configurable = McpServerSettingsConfigurable()
        panel = configurable.createComponent() as DialogPanel
    }

    private fun portField(): JTextField =
        UIUtil.findComponentOfType(panel, JTextField::class.java)
            ?: throw AssertionError("Port text field not found")

    private fun enabledCheckBox(): JCheckBox =
        UIUtil.findComponentOfType(panel, JCheckBox::class.java)
            ?: throw AssertionError("Enabled check box not found")

    private fun waitForState(expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (server.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${server.serverState}")
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("Condition was not met within 10 seconds")
    }

    private class StubPortAvailability(var available: Boolean = true) : McpServerPortAvailability {
        override fun isAvailable(port: Int): Boolean = available
    }

    private class RecordingLifecycle : McpServerLifecycle {
        val startCalls = AtomicInteger()
        val stopCalls = AtomicInteger()

        override val isRunning: Boolean
            get() = false

        override fun start(port: Int) {
            startCalls.incrementAndGet()
        }

        override fun stop() {
            stopCalls.incrementAndGet()
        }
    }
}
