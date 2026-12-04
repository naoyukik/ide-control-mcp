package com.github.naoyukik.idecontrolmcp.startup

import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.github.naoyukik.idecontrolmcp.services.McpServerSettingsService
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/** IDE 起動時に MCP サーバーの起動を依頼する製品アクティビティ。 */
class McpServerStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        // 無効に設定されている場合は起動要求を出さない。ガードは呼び出し元の 1 箇所に集約する。
        if (!service<McpServerSettingsService>().enabled) return
        service<McpServerService>().requestStart()
    }
}
