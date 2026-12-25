package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.RuntimeExceptionWithAttachments
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.project.TestProjectManager
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue

class IntelliJTabPinnerTest : BasePlatformTestCase() {

    private val closableProjects: MutableList<Project> = mutableListOf()
    private val projectDirs: MutableList<Path> = mutableListOf()

    override fun tearDown() {
        try {
            closableProjects.forEach { project ->
                if (!project.isDisposed) {
                    ProjectManagerEx.getInstanceEx().forceCloseProject(project)
                }
            }
            projectDirs.forEach { dir ->
                if (Files.exists(dir)) {
                    com.intellij.openapi.util.io.NioFiles.deleteRecursively(dir)
                }
            }
        } finally {
            super.tearDown()
        }
    }

    // 経路 B のテスト環境制約: TestEditorManagerImpl は windows が空配列を返し、ピン状態を保持しない。
    // そのため FileEditorManagerEx.windows による実測値は常に false になり、pinned = true の実測は
    // Phase 4 の実機手動検証へ委譲する。
    fun testPinOpenFileFromBackgroundThreadReturnsPinnedWithMeasuredState() {
        val project = createAndOpenExtraProject()
        val file = createFile(project, "target.txt")
        openInEditor(project, file)

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath(file.toString()),
                true,
            )

        assertTrue("Expected Pinned but was $outcome", outcome is TabPinOutcome.Pinned)
        val pinned = outcome as TabPinOutcome.Pinned
        assertEquals(file.toString(), pinned.filePath)
        assertEquals(isPinnedInEditor(project, file), pinned.pinned)
    }

    fun testUnpinOpenFileFromBackgroundThreadReturnsPinnedWithMeasuredState() {
        val project = createAndOpenExtraProject()
        val file = createFile(project, "target.txt")
        openInEditor(project, file)
        pinOnBackgroundThread(ProjectPath(project.basePath!!), TabFilePath(file.toString()), true)

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath(file.toString()),
                false,
            )

        assertTrue("Expected Pinned but was $outcome", outcome is TabPinOutcome.Pinned)
        val pinned = outcome as TabPinOutcome.Pinned
        assertEquals(file.toString(), pinned.filePath)
        assertEquals(isPinnedInEditor(project, file), pinned.pinned)
    }

    fun testRelativeFilePathIsResolvedAgainstProjectRoot() {
        val project = createAndOpenExtraProject()
        val file = createFile(project, "sub/target.txt")
        openInEditor(project, file)

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath("sub/target.txt"),
                true,
            )

        assertTrue("Expected Pinned but was $outcome", outcome is TabPinOutcome.Pinned)
        val pinned = outcome as TabPinOutcome.Pinned
        assertEquals(file.toString(), pinned.filePath)
        assertEquals(isPinnedInEditor(project, file), pinned.pinned)
    }

    fun testMissingFileReturnsFileNotFound() {
        val project = createAndOpenExtraProject()
        val missing = Path.of(project.basePath!!).resolve("missing.txt")

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath(missing.toString()),
                true,
            )

        assertTrue("Expected FileNotFound but was $outcome", outcome is TabPinOutcome.FileNotFound)
        assertEquals(missing.toString(), (outcome as TabPinOutcome.FileNotFound).filePath)
    }

    fun testDirectoryPathReturnsFileNotFound() {
        val project = createAndOpenExtraProject()
        val dir = Path.of(project.basePath!!).resolve("sub")
        Files.createDirectories(dir)

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath(dir.toString()),
                true,
            )

        assertTrue("Expected FileNotFound but was $outcome", outcome is TabPinOutcome.FileNotFound)
        assertEquals(dir.toString(), (outcome as TabPinOutcome.FileNotFound).filePath)
    }

    fun testExistingFileNotOpenInEditorReturnsTabNotOpen() {
        val project = createAndOpenExtraProject()
        val file = createFile(project, "closed.txt")

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(project.basePath!!),
                TabFilePath(file.toString()),
                true,
            )

        assertTrue("Expected TabNotOpen but was $outcome", outcome is TabPinOutcome.TabNotOpen)
        assertEquals(file.toString(), (outcome as TabPinOutcome.TabNotOpen).filePath)
    }

    fun testUnknownProjectReturnsProjectNotFoundWithOpenProjectPaths() {
        val project = createAndOpenExtraProject()
        val unknown = Path.of(project.basePath!!).resolveSibling("no-such-project").toString()

        val outcome =
            pinOnBackgroundThread(
                ProjectPath(unknown),
                TabFilePath("target.txt"),
                true,
            )

        assertTrue(
            "Expected ProjectNotFound but was $outcome",
            outcome is TabPinOutcome.ProjectNotFound,
        )
        val notFound = outcome as TabPinOutcome.ProjectNotFound
        assertEquals(unknown, notFound.projectPath)
        assertTrue(notFound.openProjectPaths.contains(project.basePath!!))
    }

    fun testCallFromEdtThrowsAndDoesNotPin() {
        val project = createAndOpenExtraProject()
        val file = createFile(project, "target.txt")
        openInEditor(project, file)
        val pinner = IntelliJTabPinner()

        assertThrows(RuntimeExceptionWithAttachments::class.java) {
            pinner.pin(ProjectPath(project.basePath!!), TabFilePath(file.toString()), true)
        }

        assertFalse(isPinnedInEditor(project, file))
    }

    private fun createAndOpenExtraProject(): Project {
        val dir = Files.createTempDirectory("ide-control-mcp-pin-test")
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

    private fun createFile(project: Project, relativePath: String): Path {
        val file = Path.of(project.basePath!!).resolve(relativePath)
        Files.createDirectories(file.parent)
        Files.writeString(file, "content")
        return file
    }

    private fun openInEditor(project: Project, file: Path) {
        val virtualFile =
            requireNotNull(LocalFileSystem.getInstance().findFileByNioFile(file)) {
                "VirtualFile not found for $file"
            }
        runOnEdt { FileEditorManager.getInstance(project).openFile(virtualFile, true) }
    }

    private fun isPinnedInEditor(project: Project, file: Path): Boolean {
        val virtualFile =
            requireNotNull(LocalFileSystem.getInstance().findFileByNioFile(file)) {
                "VirtualFile not found for $file"
            }
        return runOnEdtAndGet {
            FileEditorManagerEx.getInstanceEx(project).windows.any {
                it.isFileOpen(virtualFile) && it.isFilePinned(virtualFile)
            }
        }
    }

    private fun runOnEdt(action: () -> Unit) {
        val future =
            ApplicationManager.getApplication().executeOnPooledThread {
                ApplicationManager.getApplication().invokeAndWait(action)
            }
        PlatformTestUtil.waitForFuture(future)
    }

    private fun <T> runOnEdtAndGet(action: () -> T): T {
        var result: T? = null
        runOnEdt { result = action() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun pinOnBackgroundThread(
        projectPath: ProjectPath,
        filePath: TabFilePath,
        pinned: Boolean,
    ): TabPinOutcome {
        val pinner = IntelliJTabPinner()
        val future =
            ApplicationManager.getApplication().executeOnPooledThread<TabPinOutcome> {
                pinner.pin(projectPath, filePath, pinned)
            }
        PlatformTestUtil.waitForFuture(future)
        return future.get()
    }
}
