package com.github.naoyukik.idecontrolmcp.infra

import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.impl.util.asTools
import com.intellij.testFramework.junit5.TestApplication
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

    private fun registeredToolset(): McpToolset =
        McpToolset.EP.extensionList.first {
            it.javaClass.name == "com.github.naoyukik.idecontrolmcp.infra.IdeControlMcpToolset"
        }
}
