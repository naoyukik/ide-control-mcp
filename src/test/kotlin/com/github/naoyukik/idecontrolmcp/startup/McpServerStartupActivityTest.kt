package com.github.naoyukik.idecontrolmcp.startup

import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.replaceService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

class McpServerStartupActivityTest : BasePlatformTestCase() {

    fun testStartupRequestsServerStartOnce() {
        val service = setUpService(enabled = true)
        val activity = McpServerStartupActivity()
        try {
            runBlocking { activity.execute(project) }
            waitForState(service, McpServerState.RUNNING)

            // App レベルサービスのため、複数プロジェクトの起動でも同じインスタンスへ要求が集まる。
            runBlocking { activity.execute(project) }
            waitForState(service, McpServerState.RUNNING)

            assertEquals(McpServerState.RUNNING, service.serverState)
        } finally {
            Disposer.dispose(service)
        }
    }

    fun testStartupDoesNotStartServerWhenDisabled() {
        val service = setUpService(enabled = false)
        val activity = McpServerStartupActivity()
        try {
            runBlocking { activity.execute(project) }
            Thread.sleep(100)

            assertEquals(McpServerState.NOT_STARTED, service.serverState)
        } finally {
            Disposer.dispose(service)
        }
    }

    private fun setUpService(enabled: Boolean): McpServerService {
        val settings = McpServerSettingsService()
        settings.enabled = enabled
        ApplicationManager.getApplication()
            .replaceService(McpServerSettingsService::class.java, settings, testRootDisposable)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val service = McpServerService(scope)
        ApplicationManager.getApplication()
            .replaceService(McpServerService::class.java, service, testRootDisposable)
        return service
    }

    private fun waitForState(service: McpServerService, expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (service.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${service.serverState}")
    }
}
