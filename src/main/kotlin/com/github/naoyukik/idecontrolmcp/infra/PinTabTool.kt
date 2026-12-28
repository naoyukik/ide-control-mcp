package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema

/**
 * `pin_tab` ツールの引数パースと応答変換を担うハンドラー。
 *
 * MCP SDK の型をこのクラスと共通処理へ閉じ、outcome ごとの変換を `IdeTabPinner` の差し替えで検証できるようにする。
 */
class PinTabTool(private val pinner: IdeTabPinner) {

    /** 引数をパースしてピン留めを依頼し、outcome を MCP のツール応答へ変換する。 */
    fun handle(request: CallToolRequest): CallToolResult =
        TabPinToolSupport.handle(
            request = request,
            pinner = pinner,
            pinned = true,
            operation = "pin",
            pastTense = "Pinned",
        )

    companion object {

        const val TOOL_NAME = "pin_tab"

        /** 状態を変更するツールであることをクライアントへ明示する。 */
        val TOOL_ANNOTATIONS = ToolAnnotations(readOnlyHint = false)

        /** エージェント向けの説明文。操作内容、引数の意味、ピン留めの副作用を明示する。 */
        const val TOOL_DESCRIPTION =
            "Pin an open editor tab in an IntelliJ project by its file path. " +
                "This changes the IDE tab state by pinning the tab in every tab group where " +
                "the file is open. " +
                "Identify the project with projectPath and the tab with filePath, which may be " +
                "absolute or relative to the project root. " +
                "The response includes the resolved path and the measured pinned state."

        val INPUT_SCHEMA: ToolSchema =
            TabPinToolSupport.inputSchema(
                "Absolute path or path relative to the project root of the tab to pin.",
            )
    }
}
