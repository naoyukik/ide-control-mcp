package com.github.naoyukik.idecontrolmcp.infra

import com.intellij.ide.impl.OpenProjectTask
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.VetoableProjectManagerListener
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.project.TestProjectManager
import com.intellij.testFramework.junit5.TestApplication
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@TestApplication
class CloseProjectToolsetTest {

    @Test
    fun `解決済みプロジェクトを保存処理を伴って閉じる`() =
        runBlocking(Dispatchers.Default) {
            val project = createAndOpenExtraProject()
            try {
                val result = McpToolsetTestHarness.callTool(project, "close_project")

                assertFalse(result.isError, McpToolsetTestHarness.textOf(result))
                assertTrue(McpToolsetTestHarness.textOf(result).contains(project.basePath!!))
                assertFalse(ProjectManager.getInstance().openProjects.contains(project))
            } finally {
                cleanup(project)
            }
        }

    @Test
    fun `終了が拒否された場合はエラー応答となりプロジェクトは残る`() =
        runBlocking(Dispatchers.Default) {
            val project = createAndOpenExtraProject()
            val listener =
                object : VetoableProjectManagerListener {
                    override fun canClose(project: Project): Boolean = false
                }
            ProjectManager.getInstance().addProjectManagerListener(listener)
            try {
                val result = McpToolsetTestHarness.callTool(project, "close_project")

                assertTrue(result.isError)
                assertTrue(McpToolsetTestHarness.textOf(result).contains("remains open"))
                assertTrue(ProjectManager.getInstance().openProjects.contains(project))
            } finally {
                ProjectManager.getInstance().removeProjectManagerListener(listener)
                cleanup(project)
            }
        }

    private fun createAndOpenExtraProject(): Project {
        val dir = Files.createTempDirectory("ide-control-mcp-close-toolset-test")
        val manager = ProjectManagerEx.getInstanceEx()
        val project = requireNotNull(manager.newProject(dir, OpenProjectTask()))
        assertTrue(
            (manager as TestProjectManager).openProject(project),
            "TestProjectManager.openProject must register the extra project",
        )
        return project
    }

    private suspend fun cleanup(project: Project) {
        val basePath = project.basePath?.let { Path.of(it) }
        if (!project.isDisposed) {
            writeIntentReadAction { ProjectManagerEx.getInstanceEx().forceCloseProject(project) }
        }
        basePath?.let { dir ->
            if (Files.exists(dir)) {
                com.intellij.openapi.util.io.NioFiles.deleteRecursively(dir)
            }
        }
    }
}
