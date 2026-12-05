package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.VetoableProjectManagerListener
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.project.TestProjectManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Files

class IntelliJProjectCloserTest : BasePlatformTestCase() {

    private var extraProject: Project? = null
    private var projectDir: java.nio.file.Path? = null
    private var vetoListener: VetoableProjectManagerListener? = null

    override fun tearDown() {
        try {
            vetoListener?.let { ProjectManager.getInstance().removeProjectManagerListener(it) }
            extraProject?.let { project ->
                if (!project.isDisposed) {
                    ProjectManagerEx.getInstanceEx().forceCloseProject(project)
                }
            }
            projectDir?.let { com.intellij.openapi.util.io.NioFiles.deleteRecursively(it) }
        } finally {
            super.tearDown()
        }
    }

    fun testCreatedProjectDirectoryIsTrackedForCleanup() {
        createAndOpenExtraProject()

        val dir = projectDir
        assertNotNull(dir)
        assertTrue(Files.exists(dir!!))
    }

    fun testCloseByBasePathReturnsClosedAndRemovesProject() {
        val project = createAndOpenExtraProject()
        val closer = IntelliJProjectCloser()

        val outcome = closer.close(ProjectPath(project.basePath!!))

        assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
        assertFalse(
            "Closed project must be removed from open projects",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseByUnknownPathReturnsProjectNotFoundWithOpenProjectPaths() {
        val project = createAndOpenExtraProject()
        val closer = IntelliJProjectCloser()
        val unknownPath =
            java.nio.file.Path.of(project.basePath!!).resolveSibling("no-such-project").toString()

        val outcome = closer.close(ProjectPath(unknownPath))

        assertTrue(
            "Expected ProjectNotFound but was $outcome",
            outcome is ProjectCloseOutcome.ProjectNotFound,
        )
        val notFound = outcome as ProjectCloseOutcome.ProjectNotFound
        assertTrue(
            "Open project paths must contain the extra project base path",
            notFound.openProjectPaths.contains(project.basePath!!),
        )
        assertFalse(
            "Open project paths must not contain the requested path",
            notFound.openProjectPaths.contains(unknownPath),
        )
    }

    fun testCloseRejectedByVetoableListenerReturnsRejectedAndKeepsProject() {
        val project = createAndOpenExtraProject()
        val closer = IntelliJProjectCloser()
        val listener =
            object : VetoableProjectManagerListener {
                override fun canClose(project: Project): Boolean = false
            }
        ProjectManager.getInstance().addProjectManagerListener(listener)
        vetoListener = listener

        val outcome = closer.close(ProjectPath(project.basePath!!))

        assertTrue("Expected Rejected but was $outcome", outcome is ProjectCloseOutcome.Rejected)
        assertTrue(
            "Rejected project must remain open",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    /**
     * Light テストのフィクスチャプロジェクトは `closeProject` の light 短絡経路で `canClose` が走らないため、 終了と拒否の検証には light
     * 以外のプロジェクトが必要である。そこでテストフレームワーク自身が `LightPlatformTestCase` で使うのと同じ `newProject` +
     * `TestProjectManager.openProject` の手順で 追加プロジェクトを開く。パスに `light_temp` を含めないことで heavy 扱いとなる。
     */
    private fun createAndOpenExtraProject(): Project {
        val dir = Files.createTempDirectory("ide-control-mcp-close-test")
        projectDir = dir
        val manager = ProjectManagerEx.getInstanceEx()
        val project = requireNotNull(manager.newProject(dir, OpenProjectTask()))
        assertTrue(
            "TestProjectManager.openProject must register the extra project",
            (manager as TestProjectManager).openProject(project),
        )
        extraProject = project
        return project
    }
}
