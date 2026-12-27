package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.ContentBlock
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnpinTabToolTest {

    @Test
    fun `projectPath と filePath が IdeTabPinner へ渡り pinned は false 固定である`() {
        val pinner = FakeIdeTabPinner(TabPinOutcome.Pinned("/projects/demo/src/Main.kt", false))
        val tool = UnpinTabTool(pinner)

        tool.handle(requestWith(projectPath = "/projects/demo", filePath = "src/Main.kt"))

        assertEquals(
            listOf(
                TabPinRequest(ProjectPath("/projects/demo"), TabFilePath("src/Main.kt"), false),
            ),
            pinner.requestedCalls,
        )
    }

    @Test
    fun `Pinned の outcome は対象パスと unpinned 状態を含む成功応答へ変換される`() {
        val tool =
            UnpinTabTool(
                FakeIdeTabPinner(TabPinOutcome.Pinned("/projects/demo/src/Main.kt", false)),
            )

        val result =
            tool.handle(requestWith(projectPath = "/projects/demo", filePath = "src/Main.kt"))

        assertEquals(false, result.isError)
        val text = textOf(result.content)
        assertTrue(text.contains("/projects/demo/src/Main.kt"))
        assertTrue(text.contains("unpinned"))
    }

    @Test
    fun `要求が unpinned でも実測が pinned なら不一致を説明するエラー応答へ変換される`() {
        val tool =
            UnpinTabTool(
                FakeIdeTabPinner(TabPinOutcome.Pinned("/projects/demo/src/Main.kt", true)),
            )

        val result =
            tool.handle(requestWith(projectPath = "/projects/demo", filePath = "src/Main.kt"))

        assertEquals(true, result.isError)
        val text = textOf(result.content)
        assertTrue(text.contains("/projects/demo/src/Main.kt"))
        assertTrue(text.contains("requested state was unpinned"))
        assertTrue(text.contains("measured state is pinned"))
        assertTrue(text.contains("retry", ignoreCase = true))
    }

    @Test
    fun `ProjectNotFound の outcome は開いているプロジェクト一覧を含むエラー応答へ変換される`() {
        val outcome =
            TabPinOutcome.ProjectNotFound(
                "/projects/missing",
                listOf("/projects/a", "/projects/b"),
            )
        val tool = UnpinTabTool(FakeIdeTabPinner(outcome))

        val result =
            tool.handle(requestWith(projectPath = "/projects/missing", filePath = "src/Main.kt"))

        assertEquals(true, result.isError)
        val text = textOf(result.content)
        assertTrue(text.contains("/projects/missing"))
        assertTrue(text.contains("/projects/a"))
        assertTrue(text.contains("/projects/b"))
    }

    @Test
    fun `FileNotFound の outcome は対象パスを含むエラー応答へ変換される`() {
        val tool =
            UnpinTabTool(FakeIdeTabPinner(TabPinOutcome.FileNotFound("/projects/demo/missing.txt")))

        val result =
            tool.handle(requestWith(projectPath = "/projects/demo", filePath = "missing.txt"))

        assertEquals(true, result.isError)
        assertTrue(textOf(result.content).contains("/projects/demo/missing.txt"))
    }

    @Test
    fun `TabNotOpen の outcome はファイルを開く次の行動を含むエラー応答へ変換される`() {
        val tool =
            UnpinTabTool(FakeIdeTabPinner(TabPinOutcome.TabNotOpen("/projects/demo/closed.txt")))

        val result =
            tool.handle(requestWith(projectPath = "/projects/demo", filePath = "closed.txt"))

        assertEquals(true, result.isError)
        val text = textOf(result.content)
        assertTrue(text.contains("/projects/demo/closed.txt"))
        assertTrue(text.contains("Open the file", ignoreCase = true))
    }

    @Test
    fun `projectPath と filePath の欠落空欄文字列以外はエラー応答となり pinner を呼ばない`() {
        val pinner = FakeIdeTabPinner(TabPinOutcome.Pinned("/projects/demo/src/Main.kt", false))
        val tool = UnpinTabTool(pinner)
        val numericProjectPath =
            CallToolRequest(
                CallToolRequestParams(
                    name = UnpinTabTool.TOOL_NAME,
                    arguments =
                        buildJsonObject {
                            put("projectPath", JsonPrimitive(123))
                            put("filePath", JsonPrimitive("src/Main.kt"))
                        },
                ),
            )
        val booleanFilePath =
            CallToolRequest(
                CallToolRequestParams(
                    name = UnpinTabTool.TOOL_NAME,
                    arguments =
                        buildJsonObject {
                            put("projectPath", JsonPrimitive("/projects/demo"))
                            put("filePath", JsonPrimitive(true))
                        },
                ),
            )
        val requests =
            listOf(
                requestWith(projectPath = null, filePath = "src/Main.kt"),
                requestWith(projectPath = "   ", filePath = "src/Main.kt"),
                requestWith(projectPath = "/projects/demo", filePath = null),
                requestWith(projectPath = "/projects/demo", filePath = "   "),
                numericProjectPath,
                booleanFilePath,
            )

        requests.forEach { request ->
            val result = tool.handle(request)
            assertEquals(true, result.isError)
            assertFalse(textOf(result.content).isBlank())
        }
        assertTrue(pinner.requestedCalls.isEmpty())
    }

    @Test
    fun `ツール定義は projectPath と filePath のみを必須とし pinned を宣言しない`() {
        assertEquals("unpin_tab", UnpinTabTool.TOOL_NAME)
        assertEquals(false, UnpinTabTool.TOOL_ANNOTATIONS.readOnlyHint)
        val schema = UnpinTabTool.INPUT_SCHEMA
        assertEquals(listOf("projectPath", "filePath"), schema.required)
        assertNotNull(schema.properties?.get("projectPath"))
        assertNotNull(schema.properties?.get("filePath"))
        assertEquals(null, schema.properties?.get("pinned"))
        assertEquals("string", propertyType(schema.properties, "projectPath"))
        assertEquals("string", propertyType(schema.properties, "filePath"))
    }

    private fun requestWith(projectPath: String?, filePath: String?): CallToolRequest {
        val arguments = buildJsonObject {
            projectPath?.let { put("projectPath", JsonPrimitive(it)) }
            filePath?.let { put("filePath", JsonPrimitive(it)) }
        }
        return CallToolRequest(
            CallToolRequestParams(name = UnpinTabTool.TOOL_NAME, arguments = arguments),
        )
    }

    private fun propertyType(properties: JsonObject?, name: String): String? =
        (properties?.get(name) as? JsonObject)?.get("type")?.let { (it as? JsonPrimitive)?.content }

    private fun textOf(content: List<ContentBlock>): String =
        content.filterIsInstance<TextContent>().joinToString { it.text }
}
