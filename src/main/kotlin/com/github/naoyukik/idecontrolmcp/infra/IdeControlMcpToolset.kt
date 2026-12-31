@file:Suppress("FunctionName", "unused")

package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.annotations.McpDescription
import com.intellij.mcpserver.annotations.McpTool
import com.intellij.mcpserver.annotations.McpToolHintValue
import com.intellij.mcpserver.annotations.McpToolHints
import com.intellij.mcpserver.mcpFail
import com.intellij.mcpserver.project
import com.intellij.openapi.project.Project
import kotlinx.coroutines.currentCoroutineContext

open class IdeControlMcpToolset : McpToolset {

    override fun displayName(): String = MyBundle.message("toolset.display.name.ideControlMcp")

    override fun displayDescription(toolName: String): String? =
        MyBundle.messageOrNull("tool.description.$toolName")

    override fun isExperimental(): Boolean = false

    // JUnit の FileEditorManager はピン状態を保持しないため、テストで実測値を固定した実装へ差し替えられるようにする。
    internal open fun tabPinner(project: Project): IdeTabPinner =
        project.getService(IdeTabPinner::class.java)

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
    @McpToolHints(
        readOnlyHint = McpToolHintValue.FALSE,
        destructiveHint = McpToolHintValue.FALSE,
    )
    @McpDescription(
        """
        |Pin an open editor tab in the project targeted by the framework-injected projectPath argument.
        |The tab is pinned in every tab group where the file is open.
        |The response includes the resolved file path and the measured pinned state.
        """,
    )
    suspend fun pin_tab(
        @McpDescription("Absolute path or path relative to the project root of the tab to pin.")
        file_path: String,
    ): String = changeTabPin(file_path, pinned = true, operation = "pin", pastTense = "Pinned")

    @McpTool
    @McpToolHints(
        readOnlyHint = McpToolHintValue.FALSE,
        destructiveHint = McpToolHintValue.FALSE,
    )
    @McpDescription(
        """
        |Unpin a pinned editor tab in the project targeted by the framework-injected projectPath argument.
        |The tab is unpinned in every tab group where the file is open.
        |The response includes the resolved file path and the measured pinned state.
        """,
    )
    suspend fun unpin_tab(
        @McpDescription("Absolute path or path relative to the project root of the tab to unpin.")
        file_path: String,
    ): String = changeTabPin(file_path, pinned = false, operation = "unpin", pastTense = "Unpinned")

    private suspend fun changeTabPin(
        file_path: String,
        pinned: Boolean,
        operation: String,
        pastTense: String,
    ): String {
        val project = currentCoroutineContext().project
        val filePath =
            try {
                TabFilePath(file_path)
            } catch (e: IllegalArgumentException) {
                mcpFail(
                    "The 'file_path' argument must be a non-empty absolute or project-root-relative " +
                        "file path. Specify an existing file path and retry.",
                )
            }
        return when (val outcome = tabPinner(project).pin(filePath, pinned)) {
            is TabPinOutcome.Pinned -> {
                val measured = if (outcome.pinned) "pinned" else "unpinned"
                if (outcome.pinned != pinned) {
                    val requested = if (pinned) "pinned" else "unpinned"
                    mcpFail(
                        "Cannot $operation '${outcome.filePath}': requested state was $requested " +
                            "but the measured state is $measured. The tab state may have " +
                            "changed during the operation. Check the editor tab and retry.",
                    )
                } else "$pastTense the tab for '${outcome.filePath}'. Current state: $measured."
            }
            is TabPinOutcome.FileNotFound ->
                mcpFail(
                    "Cannot $operation '${outcome.filePath}': the file does not exist or is a " +
                        "directory. Specify an existing file path and retry.",
                )
            is TabPinOutcome.TabNotOpen ->
                mcpFail(
                    "Cannot $operation '${outcome.filePath}': the file is not open in the editor. " +
                        "Open the file in the editor and retry.",
                )
            is TabPinOutcome.ProjectNotFound ->
                mcpFail(
                    "No open project matches '${outcome.projectPath}'. " +
                        "Select an open project via projectPath and retry.",
                )
        }
    }
}
