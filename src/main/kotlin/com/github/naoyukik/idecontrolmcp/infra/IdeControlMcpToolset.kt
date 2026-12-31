@file:Suppress("FunctionName", "unused")

package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.MyBundle
import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.annotations.McpDescription
import com.intellij.mcpserver.annotations.McpTool
import com.intellij.mcpserver.annotations.McpToolHintValue
import com.intellij.mcpserver.annotations.McpToolHints
import com.intellij.mcpserver.mcpFail
import com.intellij.mcpserver.project
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

open class IdeControlMcpToolset : McpToolset {

    override fun displayName(): String = MyBundle.message("toolset.display.name.ideControlMcp")

    override fun displayDescription(toolName: String): String? =
        MyBundle.messageOrNull("tool.description.$toolName")

    override fun isExperimental(): Boolean = false

    // JUnit の FileEditorManager はピン状態を保持しないため、テストで実測値を固定した実装へ差し替えられるようにする。
    internal open fun tabPinner(project: Project): IdeTabPinner =
        project.getService(IdeTabPinner::class.java)

    internal open fun projectOpener(): IdeProjectOpener = service()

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
    @McpToolHints(readOnlyHint = McpToolHintValue.FALSE)
    @McpDescription(
        """
        |Open the project at `path_to_open` in a new IDE window.
        |Already-open projects are not closed. If the project at `path_to_open` is already open, no new window is opened and a success result is returned.
        |The IDE may show a Trust project dialog, and this call waits for the user's response.
        |
        |`projectPath` and `path_to_open` have different meanings:
        |- `projectPath` is the framework-injected path of an existing open project that the call targets. It is not the project to open.
        |- `path_to_open` is the absolute path of the project root directory to open. You must pass that absolute path in `path_to_open` because `projectPath` alone cannot open a project.
        |
        |If `projectPath` is rejected with `noSuitableProjectError`, the error text and `structuredContent` list the currently open projects. Select one of those listed paths for `projectPath` and call this tool again with `path_to_open`.
        |At least one project must already be open in the IDE. When all projects are closed, no tool including this one is reachable, so passing only `path_to_open` never reaches the tool body.
        |`timeout` bounds the wait in milliseconds (default: 60000). If exceeded, the response reports a timeout.
        """,
    )
    suspend fun open_project(
        @McpDescription("Absolute path of the project root directory to open.")
        path_to_open: String,
        @McpDescription("Maximum wait time in milliseconds (default: 60000).")
        timeout: Int = 60_000,
    ): String {
        val projectPath =
            try {
                ProjectPath(path_to_open)
            } catch (e: IllegalArgumentException) {
                mcpFail(
                    "The 'path_to_open' argument must be a non-empty absolute path of a project " +
                        "root directory. Specify the absolute path and retry.",
                )
            }
        val outcome =
            withTimeoutOrNull(timeout.milliseconds) {
                withContext(Dispatchers.IO) { projectOpener().open(projectPath) }
            }
        if (outcome == null) {
            return "Timed out after ${timeout}ms while opening the project at " +
                "'${projectPath.rawValue}'. The IDE may still be opening it; check the IDE " +
                "window and retry if needed."
        }
        return when (outcome) {
            ProjectOpenOutcome.Opened ->
                "Opened project at '${projectPath.rawValue}' in a new window."
            ProjectOpenOutcome.AlreadyOpened ->
                "Project at '${projectPath.rawValue}' is already open."
            ProjectOpenOutcome.InvalidPath ->
                mcpFail(
                    "Cannot open '${projectPath.rawValue}': 'path_to_open' must be an absolute " +
                        "path to an existing project root directory. Specify the absolute path " +
                        "of an existing project root directory and retry.",
                )
            ProjectOpenOutcome.Cancelled ->
                mcpFail(
                    "Opening the project at '${projectPath.rawValue}' was cancelled. " +
                        "If a Trust project dialog was shown, trust the project and retry, " +
                        "or open the project manually from the IDE.",
                )
            is ProjectOpenOutcome.Failed ->
                mcpFail(
                    "Failed to open the project at '${projectPath.rawValue}': ${outcome.detail} " +
                        "Check that the path is an openable project root directory and retry.",
                )
        }
    }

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
