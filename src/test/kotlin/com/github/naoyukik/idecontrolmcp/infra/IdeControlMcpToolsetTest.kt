package com.github.naoyukik.idecontrolmcp.infra

import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.impl.util.asTools
import com.intellij.testFramework.junit5.TestApplication
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@TestApplication
class IdeControlMcpToolsetTest {

    @Test
    fun `ツールセットが拡張ポイントへ登録される`() {
        val registered =
            McpToolset.EP.extensionList.filter {
                it.javaClass.name == "com.github.naoyukik.idecontrolmcp.infra.IdeControlMcpToolset"
            }
        assertEquals(1, registered.size)
    }

    @Test
    fun `登録されたツールセットは有効かつ非実験である`() {
        val toolset = registeredToolset()
        assertTrue(toolset.isEnabled())
        assertFalse(toolset.isExperimental())
    }

    @Test
    fun `4 ツールが wire 名として公開される`() {
        val names = registeredToolset().asTools().map { it.descriptor.name }.toSet()
        assertEquals(setOf("open_project", "close_project", "pin_tab", "unpin_tab"), names)
    }

    @Test
    fun `displayName がバンドルキーを解決する`() {
        assertEquals("IDE Control MCP", registeredToolset().displayName())
    }

    @Test
    fun `displayDescription が全 4 ツールのバンドルキーを解決する`() {
        val toolset = registeredToolset()
        for (name in setOf("open_project", "close_project", "pin_tab", "unpin_tab")) {
            val description = toolset.displayDescription(name)
            assertNotNull(description, "tool.description.$name が未定義")
            assertTrue(description!!.isNotBlank(), "tool.description.$name が空")
        }
    }

    @Test
    fun `未定義のツール名は説明を返さない`() {
        assertNull(registeredToolset().displayDescription("not_a_tool"))
    }

    @Test
    fun `全ツールに readOnlyHint と parameter 説明が付与される`() {
        val tools = registeredToolset().asTools()
        assertEquals(4, tools.size)
        for (tool in tools) {
            assertEquals(false, tool.descriptor.annotations?.readOnlyHint, tool.descriptor.name)
            val properties = tool.descriptor.inputSchema.propertiesSchema
            assertTrue(properties.containsKey("projectPath"), tool.descriptor.name)
            for (key in properties.keys) {
                val property = properties[key]?.jsonObject
                assertNotNull(property?.get("description"), "${tool.descriptor.name}.$key")
            }
        }
    }

    @Test
    fun `pin_tab と unpin_tab は destructiveHint が false である`() {
        val tools = registeredToolset().asTools().associateBy { it.descriptor.name }
        for (name in listOf("pin_tab", "unpin_tab")) {
            assertEquals(false, requireNotNull(tools[name]).descriptor.annotations?.destructiveHint)
        }
    }

    @Test
    fun `UI 説明が projectPath と path_to_open の区別を案内する`() {
        val description = registeredToolset().displayDescription("open_project")
        assertNotNull(description)
        assertTrue(description!!.contains("projectPath"))
        assertTrue(description.contains("path_to_open"))
    }

    @Test
    fun `公式内蔵ツールセットと 4 ツール名が重複しない`() {
        val ours = setOf("open_project", "close_project", "pin_tab", "unpin_tab")
        val allNames =
            McpToolset.EP.extensionList.flatMap { toolset ->
                toolset.asTools().map { it.descriptor.name }
            }
        assertEquals(4, allNames.count { it in ours }, "Registered tool names: $allNames")
    }

    private fun registeredToolset(): McpToolset =
        McpToolset.EP.extensionList.first {
            it.javaClass.name == "com.github.naoyukik.idecontrolmcp.infra.IdeControlMcpToolset"
        }
}
