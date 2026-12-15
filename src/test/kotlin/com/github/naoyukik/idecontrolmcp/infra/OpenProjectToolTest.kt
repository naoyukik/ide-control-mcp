package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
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

class OpenProjectToolTest {

    @Test
    fun `projectPath 引数が IdeProjectOpener へ渡る`() {
        val opener = FakeIdeProjectOpener(ProjectOpenOutcome.Opened)
        val tool = OpenProjectTool(opener)

        tool.handle(requestWith(projectPath = "/projects/demo"))

        assertEquals(listOf(ProjectPath("/projects/demo")), opener.requestedPaths)
    }

    @Test
    fun `Opened の outcome は対象パスを含む成功応答へ変換される`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.Opened))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertFalse(result.isError ?: false)
        assertTrue(result.content.joinToString { textOf(it) }.contains("/projects/demo"))
    }

    @Test
    fun `AlreadyOpened の outcome は対象パスと既に開いている旨を含む成功応答へ変換される`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.AlreadyOpened))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertFalse(result.isError ?: false)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("/projects/demo"))
        assertTrue(text.contains("already open"))
    }

    @Test
    fun `InvalidPath の outcome は対象パスを含むエラー応答へ変換される`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.InvalidPath))

        val result = tool.handle(requestWith(projectPath = "/projects/missing"))

        assertEquals(true, result.isError)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("/projects/missing"))
        assertTrue(text.contains("absolute path"))
        assertFalse(text.contains("not an existing directory"))
    }

    @Test
    fun `相対パスで InvalidPath の場合は存在しないと断定しないエラー応答になる`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.InvalidPath))

        val result = tool.handle(requestWith(projectPath = "relative/path"))

        assertEquals(true, result.isError)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("relative/path"))
        assertTrue(text.contains("absolute path"))
        assertFalse(text.contains("not an existing directory"))
    }

    @Test
    fun `Cancelled の outcome はエラー応答へ変換される`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.Cancelled))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertEquals(true, result.isError)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("/projects/demo"))
        assertTrue(text.contains("cancelled"))
    }

    @Test
    fun `Failed の outcome は詳細を含むエラー応答へ変換される`() {
        val tool = OpenProjectTool(FakeIdeProjectOpener(ProjectOpenOutcome.Failed("boom detail")))

        val result = tool.handle(requestWith(projectPath = "/projects/demo"))

        assertEquals(true, result.isError)
        val text = result.content.joinToString { textOf(it) }
        assertTrue(text.contains("/projects/demo"))
        assertTrue(text.contains("boom detail"))
    }

    @Test
    fun `projectPath が欠落または空文字列の場合はエラー応答へ変換され opener は呼ばれない`() {
        val opener = FakeIdeProjectOpener(ProjectOpenOutcome.Opened)
        val tool = OpenProjectTool(opener)

        val missing = tool.handle(requestWith(projectPath = null))
        val blank = tool.handle(requestWith(projectPath = "   "))

        assertEquals(true, missing.isError)
        assertEquals(true, blank.isError)
        assertTrue(opener.requestedPaths.isEmpty())
    }

    @Test
    fun `projectPath が文字列以外の場合はエラー応答へ変換され opener は呼ばれない`() {
        val opener = FakeIdeProjectOpener(ProjectOpenOutcome.Opened)
        val tool = OpenProjectTool(opener)
        val numeric =
            CallToolRequest(
                CallToolRequestParams(
                    name = OpenProjectTool.TOOL_NAME,
                    arguments = buildJsonObject { put("projectPath", JsonPrimitive(123)) },
                ),
            )
        val boolean =
            CallToolRequest(
                CallToolRequestParams(
                    name = OpenProjectTool.TOOL_NAME,
                    arguments = buildJsonObject { put("projectPath", JsonPrimitive(true)) },
                ),
            )

        assertEquals(true, tool.handle(numeric).isError)
        assertEquals(true, tool.handle(boolean).isError)
        assertTrue(opener.requestedPaths.isEmpty())
    }

    @Test
    fun `ツール定義は open_project と必須の projectPath 文字列と readOnlyHint=false を宣言する`() {
        assertEquals("open_project", OpenProjectTool.TOOL_NAME)
        assertFalse(OpenProjectTool.TOOL_ANNOTATIONS.readOnlyHint ?: true)
        val schema = OpenProjectTool.INPUT_SCHEMA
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
            CallToolRequestParams(name = OpenProjectTool.TOOL_NAME, arguments = arguments),
        )
    }

    private fun textOf(content: io.modelcontextprotocol.kotlin.sdk.types.ContentBlock): String =
        (content as? io.modelcontextprotocol.kotlin.sdk.types.TextContent)?.text.orEmpty()
}
