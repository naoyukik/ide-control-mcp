package com.github.naoyukik.idecontrolmcp.startup

import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/** IDE 起動時に MCP サーバーの起動を依頼する製品アクティビティ。 */
class McpServerStartupActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        service<McpServerService>().requestStart()
    }
}
