package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.RuntimeExceptionWithAttachments
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.VetoableProjectManagerListener
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.project.TestProjectManager
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue

class IntelliJProjectCloserTest : BasePlatformTestCase() {

    private var extraProject: Project? = null
    private var projectDir: Path? = null
    private var vetoListener: VetoableProjectManagerListener? = null

    override fun tearDown() {
        try {
            vetoListener?.let { ProjectManager.getInstance().removeProjectManagerListener(it) }
            extraProject?.let { project ->
                if (!project.isDisposed) {
                    ProjectManagerEx.getInstanceEx().forceCloseProject(project)
                }
            }
            cleanupProjectDir()
        } finally {
            super.tearDown()
        }
    }

    fun testCloseFromBackgroundThreadReturnsClosed() {
        val project = createAndOpenExtraProject()

        val outcome = closeOnBackgroundThread(project)

        assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
    }

    fun testCreatedProjectDirectoryIsTrackedForCleanup() {
        val project = createAndOpenExtraProject()

        val dir = projectDir
        assertNotNull(dir)
        assertTrue(Files.exists(dir!!))
        ProjectManagerEx.getInstanceEx().forceCloseProject(project)
        extraProject = null
        cleanupProjectDir()
        assertTrue(Files.notExists(dir))
    }

    fun testCloseByInjectedProjectRemovesProject() {
        val project = createAndOpenExtraProject()

        val outcome = closeOnBackgroundThread(project)

        assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
        assertFalse(
            "Closed project must be removed from open projects",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseRejectedByVetoableListenerReturnsRejectedAndKeepsProject() {
        val project = createAndOpenExtraProject()
        val listener =
            object : VetoableProjectManagerListener {
                override fun canClose(project: Project): Boolean = false
            }
        ProjectManager.getInstance().addProjectManagerListener(listener)
        vetoListener = listener

        val outcome = closeOnBackgroundThread(project)

        assertTrue("Expected Rejected but was $outcome", outcome is ProjectCloseOutcome.Rejected)
        assertTrue(
            "Rejected project must remain open",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseFromEdtThrowsAndKeepsProject() {
        val project = createAndOpenExtraProject()
        val closer = IntelliJProjectCloser(project)

        assertThrows(RuntimeExceptionWithAttachments::class.java) { closer.close() }

        assertTrue(
            "Project must remain open when called from EDT",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    private fun closeOnBackgroundThread(project: Project): ProjectCloseOutcome {
        val closer = IntelliJProjectCloser(project)
        val future =
            ApplicationManager.getApplication().executeOnPooledThread<ProjectCloseOutcome> {
                closer.close()
            }
        PlatformTestUtil.waitForFuture(future)
        return future.get()
    }

    private fun cleanupProjectDir() {
        projectDir?.let { dir ->
            if (Files.exists(dir)) {
                com.intellij.openapi.util.io.NioFiles.deleteRecursively(dir)
            }
        }
        projectDir = null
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
