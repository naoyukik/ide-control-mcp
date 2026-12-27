package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * `pin_tab` と `unpin_tab` で共通の引数パースと outcome 変換。
 *
 * MCP SDK の型を Infra に閉じ、両ツールは操作の固定値と定義だけを宣言する。
 */
internal object TabPinToolSupport {

    const val PARAM_PROJECT_PATH = "projectPath"
    const val PARAM_FILE_PATH = "filePath"

    fun inputSchema(filePathDescription: String): ToolSchema =
        ToolSchema(
            properties =
                buildJsonObject {
                    put(
                        PARAM_PROJECT_PATH,
                        buildJsonObject {
                            put("type", JsonPrimitive("string"))
                            put(
                                "description",
                                JsonPrimitive("Absolute path of the project root directory."),
                            )
                        },
                    )
                    put(
                        PARAM_FILE_PATH,
                        buildJsonObject {
                            put("type", JsonPrimitive("string"))
                            put("description", JsonPrimitive(filePathDescription))
                        },
                    )
                },
            required = listOf(PARAM_PROJECT_PATH, PARAM_FILE_PATH),
        )

    fun handle(
        request: CallToolRequest,
        pinner: IdeTabPinner,
        pinned: Boolean,
        operation: String,
        pastTense: String,
    ): CallToolResult {
        val arguments = request.arguments
        val projectPath =
            stringArgument(arguments, PARAM_PROJECT_PATH)?.let { value ->
                try {
                    ProjectPath(value)
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
                ?: return errorResult(
                    "The 'projectPath' argument must be a non-empty absolute path of an open " +
                        "project root directory.",
                )
        val filePath =
            stringArgument(arguments, PARAM_FILE_PATH)?.let { value ->
                try {
                    TabFilePath(value)
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
                ?: return errorResult(
                    "The 'filePath' argument must be a non-empty absolute or project-relative " +
                        "file path.",
                )

        return when (val outcome = pinner.pin(projectPath, filePath, pinned)) {
            is TabPinOutcome.Pinned -> {
                val measured = if (outcome.pinned) "pinned" else "unpinned"
                if (outcome.pinned != pinned) {
                    val requested = if (pinned) "pinned" else "unpinned"
                    errorResult(
                        "Cannot $operation '${outcome.filePath}': requested state was $requested " +
                            "but the measured state is $measured. The tab state may have " +
                            "changed during the operation. Check the editor tab and retry.",
                    )
                } else {
                    CallToolResult(
                        content =
                            listOf(
                                TextContent(
                                    "$pastTense the tab for '${outcome.filePath}'. " +
                                        "Current state: $measured.",
                                ),
                            ),
                        isError = false,
                    )
                }
            }
            is TabPinOutcome.ProjectNotFound -> {
                val openProjects = outcome.openProjectPaths.joinToString(", ").ifEmpty { "(none)" }
                errorResult(
                    "No open project matches '${outcome.projectPath}'. " +
                        "Open projects: $openProjects. " +
                        "Specify the root directory of an open project and retry.",
                )
            }
            is TabPinOutcome.FileNotFound ->
                errorResult(
                    "Cannot $operation '${outcome.filePath}': the file does not exist or is a " +
                        "directory. Specify an existing file path and retry.",
                )
            is TabPinOutcome.TabNotOpen ->
                errorResult(
                    "Cannot $operation '${outcome.filePath}': the file is not open in the editor. " +
                        "Open the file in the editor and retry.",
                )
        }
    }

    private fun stringArgument(arguments: JsonObject?, key: String): String? =
        (arguments?.get(key) as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.takeIf { it.isNotBlank() }

    private fun errorResult(message: String): CallToolResult =
        CallToolResult(content = listOf(TextContent(message)), isError = true)
}
