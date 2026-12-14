package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.RuntimeExceptionWithAttachments
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.project.TestProjectManager
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue

class IntelliJProjectOpenerTest : BasePlatformTestCase() {

    private val closableProjects: MutableList<Project> = mutableListOf()
    private val projectDirs: MutableList<Path> = mutableListOf()
    private val tempFiles: MutableList<Path> = mutableListOf()

    override fun tearDown() {
        try {
            closableProjects.forEach { project ->
                if (!project.isDisposed) {
                    ProjectManagerEx.getInstanceEx().forceCloseProject(project)
                }
            }
            tempFiles.forEach { Files.deleteIfExists(it) }
            projectDirs.forEach { dir ->
                if (Files.exists(dir)) {
                    com.intellij.openapi.util.io.NioFiles.deleteRecursively(dir)
                }
            }
        } finally {
            super.tearDown()
        }
    }

    fun testAlreadyOpenedProjectReturnsAlreadyOpenedWithoutDuplicate() {
        val project = createAndOpenExtraProject()
        val openCountBefore = ProjectManager.getInstance().openProjects.size

        val outcome = openOnBackgroundThread(ProjectPath(project.basePath!!))

        assertTrue(
            "Expected AlreadyOpened but was $outcome",
            outcome is ProjectOpenOutcome.AlreadyOpened,
        )
        assertEquals(openCountBefore, ProjectManager.getInstance().openProjects.size)
    }

    fun testNonExistentPathReturnsInvalidPath() {
        val missing = Files.createTempDirectory("ide-control-mcp-open-test").resolve("no-such-dir")
        projectDirs.add(missing.parent)

        val outcome = openOnBackgroundThread(ProjectPath(missing.toString()))

        assertTrue(
            "Expected InvalidPath but was $outcome",
            outcome is ProjectOpenOutcome.InvalidPath,
        )
    }

    fun testFilePathReturnsInvalidPath() {
        val file = Files.createTempFile("ide-control-mcp-open-test", ".txt")
        tempFiles.add(file)

        val outcome = openOnBackgroundThread(ProjectPath(file.toString()))

        assertTrue(
            "Expected InvalidPath but was $outcome",
            outcome is ProjectOpenOutcome.InvalidPath,
        )
    }

    fun testRelativePathReturnsInvalidPath() {
        val outcome = openOnBackgroundThread(ProjectPath(Path.of("relative", "project").toString()))

        assertTrue(
            "Expected InvalidPath but was $outcome",
            outcome is ProjectOpenOutcome.InvalidPath,
        )
    }

    fun testOpenFromEdtThrowsAndDoesNotOpen() {
        val dir = Files.createTempDirectory("ide-control-mcp-open-test")
        projectDirs.add(dir)
        val opener = IntelliJProjectOpener()

        assertThrows(RuntimeExceptionWithAttachments::class.java) {
            opener.open(ProjectPath(dir.toString()))
        }

        val opened = ProjectManager.getInstance().openProjects.any { it.basePath == dir.toString() }
        assertTrue("Project must not be opened when called from EDT", !opened)
    }

    fun testActuallyOpensProjectInNewWindow() {
        val dir = Files.createTempDirectory("ide-control-mcp-open-test")
        projectDirs.add(dir)
        val projectsBefore = ProjectManager.getInstance().openProjects.toSet()

        val outcome = openOnBackgroundThread(ProjectPath(dir.toString()))

        val openedProject =
            ProjectManager.getInstance().openProjects.firstOrNull { it !in projectsBefore }
        if (openedProject != null) closableProjects.add(openedProject)

        assertTrue("Expected Opened but was $outcome", outcome is ProjectOpenOutcome.Opened)
        assertNotNull(
            "Opened project must be present in open projects: " +
                "${ProjectManager.getInstance().openProjects.map { it.basePath }}",
            openedProject,
        )
        assertTrue(
            "Opened project basePath must match the requested directory",
            ProjectPathMatcherImpl().matches(ProjectPath(dir.toString()), openedProject!!.basePath),
        )
    }

    private fun openOnBackgroundThread(projectPath: ProjectPath): ProjectOpenOutcome {
        val opener = IntelliJProjectOpener()
        val future =
            ApplicationManager.getApplication().executeOnPooledThread<ProjectOpenOutcome> {
                opener.open(projectPath)
            }
        PlatformTestUtil.waitForFuture(future)
        return future.get()
    }

    /**
     * Light テストのフィクスチャプロジェクトは light 短絡経路を通るため、既に開いているプロジェクトの検証には light 以外のプロジェクトが必要である。そこで
     * `IntelliJProjectCloserTest` と同じく `newProject` + `TestProjectManager.openProject`
     * の手順で追加プロジェクトを開く。パスに `light_temp` を含めないことで heavy 扱いとなる。
     */
    private fun createAndOpenExtraProject(): Project {
        val dir = Files.createTempDirectory("ide-control-mcp-open-test")
        projectDirs.add(dir)
        val manager = ProjectManagerEx.getInstanceEx()
        val project = requireNotNull(manager.newProject(dir, OpenProjectTask()))
        assertTrue(
            "TestProjectManager.openProject must register the extra project",
            (manager as TestProjectManager).openProject(project),
        )
        closableProjects.add(project)
        return project
    }
}
