@file:Suppress("FunctionName", "unused")

package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.annotations.McpDescription
import com.intellij.mcpserver.annotations.McpTool

class IdeControlMcpToolset : McpToolset {

    override fun displayName(): String = MyBundle.message("toolset.display.name.ideControlMcp")

    override fun displayDescription(toolName: String): String? =
        MyBundle.messageOrNull("tool.description.$toolName")

    override fun isExperimental(): Boolean = false

    @McpTool
    @McpDescription("Close the open project targeted by the implicit projectPath argument.")
    suspend fun close_project(): String = TODO("Phase 2")

    @McpTool
    @McpDescription("Open a project in a new IDE window.")
    suspend fun open_project(
        @McpDescription("Absolute path of the project root to open.") path_to_open: String,
        @McpDescription("Timeout in milliseconds (default: 60000).") timeout: Int = 60_000,
    ): String = TODO("Phase 2")

    @McpTool
    @McpDescription("Pin an editor tab in the target project.")
    suspend fun pin_tab(
        @McpDescription("Absolute or project-root-relative file path.") file_path: String,
    ): String = TODO("Phase 2")

    @McpTool
    @McpDescription("Unpin an editor tab in the target project.")
    suspend fun unpin_tab(
        @McpDescription("Absolute or project-root-relative file path.") file_path: String,
    ): String = TODO("Phase 2")
}
