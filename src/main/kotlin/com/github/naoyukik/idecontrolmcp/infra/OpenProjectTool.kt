package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * `open_project` ツールの引数パースと応答変換を担うハンドラー。
 *
 * MCP SDK の型をこのクラスへ閉じ、outcome ごとの変換を `IdeProjectOpener` の差し替えで検証できるようにする。
 */
class OpenProjectTool(private val opener: IdeProjectOpener) {

    /** 引数をパースしてプロジェクトを開く処理を依頼し、outcome を MCP のツール応答へ変換する。 */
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
                    "The 'projectPath' argument must be a non-empty absolute path of the project " +
                        "root directory to open.",
                )

        return when (val outcome = opener.open(projectPath)) {
            ProjectOpenOutcome.Opened ->
                CallToolResult(
                    content =
                        listOf(
                            TextContent(
                                "Opened project at '${projectPath.rawValue}' in a new window.",
                            ),
                        ),
                    isError = false,
                )
            ProjectOpenOutcome.AlreadyOpened ->
                CallToolResult(
                    content =
                        listOf(
                            TextContent("Project at '${projectPath.rawValue}' is already open."),
                        ),
                    isError = false,
                )
            ProjectOpenOutcome.InvalidPath ->
                errorResult(
                    "Cannot open '${projectPath.rawValue}': 'projectPath' must be an absolute " +
                        "path to an existing project root directory. Specify the absolute path " +
                        "of an existing project root directory and retry.",
                )
            ProjectOpenOutcome.Cancelled ->
                errorResult(
                    "Opening the project at '${projectPath.rawValue}' was cancelled. " +
                        "If a Trust project dialog was shown, trust the project and retry, " +
                        "or open the project manually from the IDE.",
                )
            is ProjectOpenOutcome.Failed ->
                errorResult(
                    "Failed to open the project at '${projectPath.rawValue}': ${outcome.detail} " +
                        "Check that the path is an openable project root directory and retry.",
                )
        }
    }

    private fun errorResult(message: String): CallToolResult =
        CallToolResult(content = listOf(TextContent(message)), isError = true)

    companion object {

        const val TOOL_NAME = "open_project"

        /** 状態を変更するツールであることをクライアントへ明示する。 */
        val TOOL_ANNOTATIONS = ToolAnnotations(readOnlyHint = false)

        /** エージェント向けの説明文。操作内容、新規ウィンドウで開く副作用と信頼ダイアログの可能性を明示する。 */
        const val TOOL_DESCRIPTION =
            "Open an IntelliJ project by its root directory path in a new window. " +
                "Already open projects are not closed. " +
                "The IDE may show a Trust project dialog, and opening waits for the user's response. " +
                "If the project is already open, no new window is opened and a success result is returned. " +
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
                                        "Absolute path of the project root directory to open.",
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
