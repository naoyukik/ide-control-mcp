package com.github.naoyukik.idecontrolmcp.settings

import com.github.naoyukik.idecontrolmcp.domain.McpServerEndpoint
import com.github.naoyukik.idecontrolmcp.domain.McpServerPortAvailability
import com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.ui.DialogPanel
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import com.intellij.util.ui.UIUtil
import javax.swing.JTextField

class McpServerSettingsConfigurableTest : BasePlatformTestCase() {

    private lateinit var settings: McpServerSettingsService
    private lateinit var availability: StubPortAvailability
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

        panel.apply()

        assertEquals(4321, settings.port)
    }

    fun testOutOfRangeInputIsBlocked() {
        setUpPanel()
        portField().text = "0"

        assertTrue(panel.validateAll().isNotEmpty())
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    fun testOccupiedPortIsBlocked() {
        availability.available = false
        setUpPanel()
        portField().text = "4321"

        assertTrue(panel.validateAll().isNotEmpty())
        assertEquals(McpServerEndpoint.DEFAULT_PORT, settings.port)
    }

    private fun setUpPanel() {
        configurable = McpServerSettingsConfigurable()
        panel = configurable.createComponent() as DialogPanel
    }

    private fun portField(): JTextField =
        UIUtil.findComponentOfType(panel, JTextField::class.java)
            ?: throw AssertionError("Port text field not found")

    private class StubPortAvailability(var available: Boolean = true) : McpServerPortAvailability {
        override fun isAvailable(port: Int): Boolean = available
    }
}
