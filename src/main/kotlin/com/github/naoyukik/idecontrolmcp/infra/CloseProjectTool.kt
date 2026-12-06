package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * `close_project` ツールの引数パースと応答変換を担うハンドラー。
 *
 * MCP SDK の型をこのクラスへ閉じ、outcome ごとの変換を `IdeProjectCloser` の差し替えで検証できるようにする。
 */
class CloseProjectTool(private val closer: IdeProjectCloser) {

    /** 引数をパースしてプロジェクト終了を依頼し、outcome を MCP のツール応答へ変換する。 */
    fun handle(request: CallToolRequest): CallToolResult {
        // SDK は inputSchema に対する引数検証を行わないため、文字列以外は欠落と同じ扱いにする。
        val rawPath =
            (request.arguments?.get(PARAM_PROJECT_PATH) as? JsonPrimitive)?.takeIf { it.isString }
        val projectPath =
            rawPath
                ?.content
                ?.takeIf { it.isNotBlank() }
                ?.let { value ->
                    try {
                        ProjectPath(value)
                    } catch (e: IllegalArgumentException) {
                        null
                    }
                }
                ?: return errorResult(
                    "The 'projectPath' argument must be a non-empty path of an open project root directory.",
                )

        return when (val outcome = closer.close(projectPath)) {
            ProjectCloseOutcome.Closed ->
                CallToolResult(
                    content = listOf(TextContent("Closed project at '${projectPath.rawValue}'.")),
                    isError = false,
                )
            is ProjectCloseOutcome.ProjectNotFound -> {
                val openProjects = outcome.openProjectPaths.joinToString(", ").ifEmpty { "(none)" }
                errorResult(
                    "No open project matches '${projectPath.rawValue}'. Open projects: $openProjects",
                )
            }
            ProjectCloseOutcome.Rejected ->
                errorResult(
                    "The IDE rejected closing the project at '${projectPath.rawValue}'. The project remains open.",
                )
        }
    }

    private fun errorResult(message: String): CallToolResult =
        CallToolResult(content = listOf(TextContent(message)), isError = true)

    companion object {

        const val TOOL_NAME = "close_project"

        /** 状態を変更するツールであることをクライアントへ明示する。 */
        val TOOL_ANNOTATIONS = ToolAnnotations(readOnlyHint = false)

        /** エージェント向けの説明文。操作内容、引数の意味、保存を伴う副作用を明示する。 */
        const val TOOL_DESCRIPTION =
            "Close an open IntelliJ project by its root directory path. " +
                "Unsaved documents and project settings are saved before closing. " +
                "If the IDE prevents closing, the project remains open and an error is returned. " +
                "Specify projectPath as the absolute path of the project root directory."

        val INPUT_SCHEMA =
            ToolSchema(
                properties =
                    buildJsonObject {
                        put(
                            "projectPath",
                            buildJsonObject {
                                put("type", JsonPrimitive("string"))
                                put(
                                    "description",
                                    JsonPrimitive(
                                        "Absolute path of the project root directory to close.",
                                    ),
                                )
                            },
                        )
                    },
                required = listOf(PARAM_PROJECT_PATH),
            )

        private const val PARAM_PROJECT_PATH = "projectPath"
    }
}
