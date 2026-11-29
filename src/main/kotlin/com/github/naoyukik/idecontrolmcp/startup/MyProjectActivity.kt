package com.github.naoyukik.idecontrolmcp.startup

import com.github.naoyukik.idecontrolmcp.services.McpServerService
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

class MyProjectActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        thisLogger()
            .warn(
                "Don't forget to remove all non-needed sample code files with their corresponding registration entries in `plugin.xml`.",
            )
        service<McpServerService>().requestStart()
    }
}
