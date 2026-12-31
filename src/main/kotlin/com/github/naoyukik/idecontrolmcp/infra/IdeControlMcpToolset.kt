@file:Suppress("FunctionName", "unused")

package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.annotations.McpDescription
import com.intellij.mcpserver.annotations.McpTool
import com.intellij.mcpserver.annotations.McpToolHintValue
import com.intellij.mcpserver.annotations.McpToolHints
import com.intellij.mcpserver.mcpFail
import com.intellij.mcpserver.project
import kotlinx.coroutines.currentCoroutineContext

class IdeControlMcpToolset : McpToolset {

    override fun displayName(): String = MyBundle.message("toolset.display.name.ideControlMcp")

    override fun displayDescription(toolName: String): String? =
        MyBundle.messageOrNull("tool.description.$toolName")

    override fun isExperimental(): Boolean = false

    @McpTool
    @McpToolHints(readOnlyHint = McpToolHintValue.FALSE)
    @McpDescription(
        """
        |Close the open IntelliJ project targeted by the framework-injected projectPath argument.
        |Unsaved documents and project settings are saved before closing.
        |If the IDE prevents closing, the project remains open and an error is returned.
        """,
    )
    suspend fun close_project(): String {
        val project = currentCoroutineContext().project
        val path = project.basePath ?: project.name
        return when (project.getService(IdeProjectCloser::class.java).close()) {
            ProjectCloseOutcome.Closed -> "Closed project at '$path'."
            ProjectCloseOutcome.Rejected ->
                mcpFail(
                    "The IDE rejected closing the project at '$path'. The project remains open. " +
                        "Save pending changes or resolve the blocking IDE dialog and retry.",
                )
            is ProjectCloseOutcome.ProjectNotFound ->
                mcpFail(
                    "No open project matches '$path'. Select an open project via projectPath and retry.",
                )
        }
    }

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
