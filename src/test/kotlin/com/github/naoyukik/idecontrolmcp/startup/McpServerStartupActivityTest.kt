package com.github.naoyukik.idecontrolmcp.startup

import com.github.naoyukik.idecontrolmcp.domain.McpServerState
import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import kotlinx.coroutines.runBlocking

class McpServerStartupActivityTest : BasePlatformTestCase() {

    fun testStartupRequestsServerStartOnce() {
        val activity = McpServerStartupActivity()
        val service = ApplicationManager.getApplication().service<McpServerService>()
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

    private fun waitForState(service: McpServerService, expected: McpServerState) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (service.serverState == expected) return
            Thread.sleep(20)
        }
        fail("State did not become $expected but was ${service.serverState}")
    }
}
