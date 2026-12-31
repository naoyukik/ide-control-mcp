package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.intellij.testFramework.junit5.TestApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@TestApplication
class OpenProjectToolsetTest {

    @Test
    fun `path_to_open で指定したプロジェクトを新規ウィンドウで開く`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.Opened)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val target = "/tmp/project-to-open"
                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject { put("path_to_open", target) },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                assertTrue(McpToolsetTestHarness.textOf(result).contains("in a new window"))
                assertEquals(listOf(ProjectPath(target)), opener.requestedPaths)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `既に開いているプロジェクトは新規ウィンドウを開かず成功する`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.AlreadyOpened)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject { put("path_to_open", project.basePath!!) },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                assertTrue(McpToolsetTestHarness.textOf(result).contains("already open"))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `無効パスとキャンセルと失敗はエラー応答を返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val invalid =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject { put("path_to_open", "/tmp/nonexistent") },
                        toolset = ToolsetWithOpener(FakeOpener(ProjectOpenOutcome.InvalidPath)),
                    )
                assertTrue(invalid.isError)
                assertTrue(McpToolsetTestHarness.textOf(invalid).contains("absolute path"))

                val cancelled =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject { put("path_to_open", "/tmp/untrusted") },
                        toolset = ToolsetWithOpener(FakeOpener(ProjectOpenOutcome.Cancelled)),
                    )
                assertTrue(cancelled.isError)
                assertTrue(McpToolsetTestHarness.textOf(cancelled).contains("Trust project dialog"))

                val failed =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject { put("path_to_open", "/tmp/failed") },
                        toolset = ToolsetWithOpener(FakeOpener(ProjectOpenOutcome.Failed("boom"))),
                    )
                assertTrue(failed.isError)
                assertTrue(McpToolsetTestHarness.textOf(failed).contains("boom"))
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `既存オープンプロジェクトを projectPath に指定し path_to_open で開く`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.Opened)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val target = "/tmp/second-project"
                val result =
                    McpToolsetTestHarness.callTool(
                        project = null,
                        "open_project",
                        buildJsonObject {
                            put("projectPath", project.basePath!!)
                            put("path_to_open", target)
                        },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                assertEquals(listOf(ProjectPath(target)), opener.requestedPaths)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `projectPath 拒否後にエラー列挙から再選択して path_to_open で開く`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.Opened)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val target = "/tmp/third-project"
                val rejected =
                    McpToolsetTestHarness.callTool(
                        project = null,
                        "open_project",
                        buildJsonObject {
                            put("projectPath", "/tmp/not-open-project")
                            put("path_to_open", target)
                        },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertTrue(rejected.isError)
                assertTrue(
                    McpToolsetTestHarness.textOf(rejected).contains("Currently open projects"),
                )
                val structured =
                    rejected.structuredContent ?: error("structuredContent must be present")
                val listed =
                    structured["projects"]
                        ?.jsonArray
                        ?.firstOrNull()
                        ?.jsonObject
                        ?.get("path")
                        ?.toString()
                assertTrue(listed != null)
                assertTrue(listed!!.contains(project.basePath!!.substringAfterLast('/')))
                assertTrue(opener.requestedPaths.isEmpty())

                val retried =
                    McpToolsetTestHarness.callTool(
                        project = null,
                        "open_project",
                        buildJsonObject {
                            put("projectPath", project.basePath!!)
                            put("path_to_open", target)
                        },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertFalse(retried.isError, McpToolsetTestHarness.textOf(retried))
                assertEquals(listOf(ProjectPath(target)), opener.requestedPaths)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `全プロジェクトが閉じている状態では path_to_open のみではツール本体へ到達しない`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.Opened)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            McpToolsetTestHarness.cleanupProject(project)

            val result =
                McpToolsetTestHarness.callTool(
                    project = null,
                    "open_project",
                    buildJsonObject { put("path_to_open", "/tmp/first-project") },
                    toolset = ToolsetWithOpener(opener),
                )

            assertTrue(result.isError)
            assertTrue(opener.requestedPaths.isEmpty())
        }

    @Test
    fun `path_to_open と timeout の既定値と説明文が公開される`() {
        val tool = McpToolsetTestHarness.tools().first { it.descriptor.name == "open_project" }
        assertEquals(
            listOf("path_to_open", "projectPath", "timeout"),
            tool.descriptor.inputSchema.propertiesSchema.keys.sorted(),
        )
        assertEquals(setOf("path_to_open"), tool.descriptor.inputSchema.requiredProperties)
        val description = tool.descriptor.description
        assertTrue(description.contains("path_to_open"))
        assertTrue(description.contains("projectPath"))
        assertTrue(description.contains("noSuitableProjectError"))
        assertTrue(description.contains("default: 60000"))
    }

    @Test
    fun `タイムアウト時は応答本文にその旨を含める`() =
        runBlocking(Dispatchers.Default) {
            val opener = FakeOpener(ProjectOpenOutcome.Opened, delayMillis = 500)
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-open-source")
            try {
                val result =
                    McpToolsetTestHarness.callTool(
                        project,
                        "open_project",
                        buildJsonObject {
                            put("path_to_open", "/tmp/slow-project")
                            put("timeout", 10)
                        },
                        toolset = ToolsetWithOpener(opener),
                    )

                assertTrue(
                    McpToolsetTestHarness.textOf(result).contains("Timed out"),
                    McpToolsetTestHarness.textOf(result),
                )
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    private class ToolsetWithOpener(private val opener: IdeProjectOpener) : IdeControlMcpToolset() {

        override fun projectOpener(): IdeProjectOpener = opener
    }

    private class FakeOpener(
        private val outcome: ProjectOpenOutcome,
        private val delayMillis: Long = 0,
    ) : IdeProjectOpener {

        val requestedPaths: MutableList<ProjectPath> = mutableListOf()

        override fun open(projectPath: ProjectPath): ProjectOpenOutcome {
            requestedPaths.add(projectPath)
            if (delayMillis > 0) Thread.sleep(delayMillis)
            return outcome
        }
    }
}
