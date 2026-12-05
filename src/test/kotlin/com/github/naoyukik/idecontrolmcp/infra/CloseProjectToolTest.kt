package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequestParams
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloseProjectToolTest {

    @Test
    fun `projectPath 引数が IdeProjectCloser へ渡る`() {
        val closer = FakeIdeProjectCloser(ProjectCloseOutcome.Closed)
        val tool = CloseProjectTool(closer)

        tool.handle(requestWith(projectPath = "/projects/demo"))

        assertEquals(listOf(ProjectPath("/projects/demo")), closer.requestedPaths)
    }

    @Test
    fun `Closed の outcome は対象パスを含む成功応答へ変換される`() {
        val tool = CloseProjectTool(FakeIdeProjectCloser(ProjectCloseOutcome.Closed))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertFalse(result.isError ?: false)
        assertTrue(result.content.joinToString { textOf(it) }.contains("/projects/demo"))
    }

    @Test
    fun `ProjectNotFound の outcome は開いているプロジェクト一覧を含むエラー応答へ変換される`() {
        val outcome = ProjectCloseOutcome.ProjectNotFound(listOf("/projects/a", "/projects/b"))
        val tool = CloseProjectTool(FakeIdeProjectCloser(outcome))

        val result = tool.handle(requestWith(projectPath = "/projects/missing"))

        assertEquals(true, result.isError)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("/projects/a"))
        assertTrue(text.contains("/projects/b"))
    }

    @Test
    fun `Rejected の outcome はエラー応答へ変換される`() {
        val tool = CloseProjectTool(FakeIdeProjectCloser(ProjectCloseOutcome.Rejected))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertEquals(true, result.isError)
        assertTrue(result.content.isNotEmpty())
    }

    @Test
    fun `projectPath が欠落または空文字列の場合はエラー応答へ変換される`() {
        val tool = CloseProjectTool(FakeIdeProjectCloser(ProjectCloseOutcome.Closed))

        val missing = tool.handle(requestWith(projectPath = null))
        val blank = tool.handle(requestWith(projectPath = "   "))

        assertEquals(true, missing.isError)
        assertEquals(true, blank.isError)
    }

    @Test
    fun `projectPath が文字列以外の場合はエラー応答へ変換される`() {
        val tool = CloseProjectTool(FakeIdeProjectCloser(ProjectCloseOutcome.Closed))
        val numeric =
            CallToolRequest(
                CallToolRequestParams(
                    name = CloseProjectTool.TOOL_NAME,
                    arguments = buildJsonObject { put("projectPath", JsonPrimitive(123)) },
                ),
            )
        val boolean =
            CallToolRequest(
                CallToolRequestParams(
                    name = CloseProjectTool.TOOL_NAME,
                    arguments = buildJsonObject { put("projectPath", JsonPrimitive(true)) },
                ),
            )

        assertEquals(true, tool.handle(numeric).isError)
        assertEquals(true, tool.handle(boolean).isError)
    }

    @Test
    fun `ツール定義は projectPath を必須の文字列として宣言する`() {
        assertEquals("close_project", CloseProjectTool.TOOL_NAME)
        val schema = CloseProjectTool.INPUT_SCHEMA
        assertEquals(listOf("projectPath"), schema.required)
        val projectPathProperty = schema.properties?.get("projectPath")
        assertNotNull(projectPathProperty)
        assertEquals(
            "string",
            projectPathProperty!!
                .let { it as? kotlinx.serialization.json.JsonObject }
                ?.get("type")
                ?.let { (it as? JsonPrimitive)?.content },
        )
    }

    private fun requestWith(projectPath: String?): CallToolRequest {
        val arguments =
            if (projectPath == null) {
                null
            } else {
                buildJsonObject { put("projectPath", JsonPrimitive(projectPath)) }
            }
        return CallToolRequest(
            CallToolRequestParams(name = CloseProjectTool.TOOL_NAME, arguments = arguments),
        )
    }

    private fun textOf(content: io.modelcontextprotocol.kotlin.sdk.types.ContentBlock): String =
        (content as? io.modelcontextprotocol.kotlin.sdk.types.TextContent)?.text.orEmpty()
}
