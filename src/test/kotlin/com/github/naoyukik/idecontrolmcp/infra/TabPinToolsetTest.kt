package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.junit5.TestApplication
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@TestApplication
class TabPinToolsetTest {

    @Test
    fun `pin_tab は解決後のパスと実測のピン状態を返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-pin-toolset")
            try {
                val file = McpToolsetTestHarness.createFile(project, "target.txt")
                McpToolsetTestHarness.openInEditor(project, file)

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "pin_tab",
                        buildJsonObject { put("file_path", file.toString()) },
                        toolset = StableToolset(),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                val text = McpToolsetTestHarness.textOf(result)
                assertTrue(text.contains(file.toString()))
                assertTrue(text.contains("Current state: pinned."))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `pin_tab はプロジェクトルート相対パスを解決する`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-pin-toolset")
            try {
                val file = McpToolsetTestHarness.createFile(project, "sub/target.txt")
                McpToolsetTestHarness.openInEditor(project, file)

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "pin_tab",
                        buildJsonObject { put("file_path", "sub/target.txt") },
                        toolset = StableToolset(),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                assertTrue(McpToolsetTestHarness.textOf(result).contains(file.toString()))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `pin_tab はファイル不在を mcpFail で返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-pin-toolset")
            try {
                val missing = java.nio.file.Path.of(project.basePath!!).resolve("missing.txt")

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "pin_tab",
                        buildJsonObject { put("file_path", missing.toString()) },
                    )

                assertTrue(result.isError)
                assertTrue(McpToolsetTestHarness.textOf(result).contains("does not exist"))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `pin_tab はタブ未オープンを mcpFail で返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-pin-toolset")
            try {
                val file = McpToolsetTestHarness.createFile(project, "closed.txt")

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "pin_tab",
                        buildJsonObject { put("file_path", file.toString()) },
                    )

                assertTrue(result.isError)
                assertTrue(McpToolsetTestHarness.textOf(result).contains("not open in the editor"))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `unpin_tab は解決後のパスと実測のピン状態を返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-unpin-toolset")
            try {
                val file = McpToolsetTestHarness.createFile(project, "target.txt")
                McpToolsetTestHarness.openInEditor(project, file)

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "unpin_tab",
                        buildJsonObject { put("file_path", file.toString()) },
                        toolset = StableToolset(),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                val text = McpToolsetTestHarness.textOf(result)
                assertTrue(text.contains(file.toString()))
                assertTrue(text.contains("Current state: unpinned."))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `unpin_tab はファイル不在を mcpFail で返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-unpin-toolset")
            try {
                val missing = java.nio.file.Path.of(project.basePath!!).resolve("missing.txt")

                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "unpin_tab",
                        buildJsonObject { put("file_path", missing.toString()) },
                    )

                assertTrue(result.isError)
                assertTrue(McpToolsetTestHarness.textOf(result).contains("does not exist"))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `file_path と projectPath がスキーマに現れ filePath は現れない`() {
        val properties = McpToolsetTestHarness.tools().associateBy { it.descriptor.name }
        for (name in listOf("pin_tab", "unpin_tab")) {
            val schema = requireNotNull(properties[name]).descriptor.inputSchema
            assertEquals(
                listOf("file_path", "projectPath"),
                schema.propertiesSchema.keys.sorted(),
            )
            assertEquals(setOf("file_path"), schema.requiredProperties)
        }
    }

    /**
     * JUnit の `FileEditorManager` は `windows` が空でピン状態を保持しないため、 成功系の応答検証では要求どおりの実測値を返す
     * `IdeTabPinner` を注入する。
     */
    private class StableToolset : IdeControlMcpToolset() {

        override fun tabPinner(project: Project): IdeTabPinner = StablePinnedTabPinner(project)
    }

    private class StablePinnedTabPinner(private val project: Project) : IdeTabPinner {

        override fun pin(filePath: TabFilePath, pinned: Boolean): TabPinOutcome {
            val rawPath = Path.of(filePath.rawValue)
            val basePath = Path.of(requireNotNull(project.basePath))
            val resolved =
                if (rawPath.isAbsolute) rawPath.normalize()
                else basePath.resolve(rawPath).normalize()
            val virtualFile = LocalFileSystem.getInstance().findFileByNioFile(resolved)
            if (virtualFile == null || virtualFile.isDirectory) {
                return TabPinOutcome.FileNotFound(resolved.toString())
            }
            if (!FileEditorManager.getInstance(project).isFileOpen(virtualFile)) {
                return TabPinOutcome.TabNotOpen(resolved.toString())
            }
            return TabPinOutcome.Pinned(resolved.toString(), pinned)
        }
    }
}
