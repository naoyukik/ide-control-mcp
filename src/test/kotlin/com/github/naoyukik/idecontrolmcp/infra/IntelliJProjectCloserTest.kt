package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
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
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue

class IntelliJProjectCloserTest : BasePlatformTestCase() {

    private var extraProject: Project? = null
    private var projectDir: Path? = null
    private var symlink: Path? = null
    private var vetoListener: VetoableProjectManagerListener? = null

    override fun tearDown() {
        try {
            vetoListener?.let { ProjectManager.getInstance().removeProjectManagerListener(it) }
            extraProject?.let { project ->
                if (!project.isDisposed) {
                    ProjectManagerEx.getInstanceEx().forceCloseProject(project)
                }
            }
            symlink?.let { Files.deleteIfExists(it) }
            cleanupProjectDir()
        } finally {
            super.tearDown()
        }
    }

    fun testCloseFromBackgroundThreadReturnsClosed() {
        val project = createAndOpenExtraProject()

        val outcome = closeOnBackgroundThread(ProjectPath(project.basePath!!))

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

    fun testCloseByBasePathReturnsClosedAndRemovesProject() {
        val project = createAndOpenExtraProject()

        val outcome = closeOnBackgroundThread(ProjectPath(project.basePath!!))

        assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
        assertFalse(
            "Closed project must be removed from open projects",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseByUnknownPathReturnsProjectNotFoundWithOpenProjectPaths() {
        val project = createAndOpenExtraProject()
        val unknownPath = Path.of(project.basePath!!).resolveSibling("no-such-project").toString()

        val outcome = closeOnBackgroundThread(ProjectPath(unknownPath))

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
        val listener =
            object : VetoableProjectManagerListener {
                override fun canClose(project: Project): Boolean = false
            }
        ProjectManager.getInstance().addProjectManagerListener(listener)
        vetoListener = listener

        val outcome = closeOnBackgroundThread(ProjectPath(project.basePath!!))

        assertTrue("Expected Rejected but was $outcome", outcome is ProjectCloseOutcome.Rejected)
        assertTrue(
            "Rejected project must remain open",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseFromEdtThrowsAndKeepsProject() {
        val project = createAndOpenExtraProject()
        val closer = IntelliJProjectCloser()

        assertThrows(RuntimeExceptionWithAttachments::class.java) {
            closer.close(ProjectPath(project.basePath!!))
        }

        assertTrue(
            "Project must remain open when called from EDT",
            ProjectManager.getInstance().openProjects.contains(project),
        )
    }

    fun testCloseByCaseDifferentPathFollowsFileSystem() {
        val project = createAndOpenExtraProject()
        val basePath = Path.of(project.basePath!!)
        val alternate = basePath.resolveSibling(basePath.fileName.toString().uppercase()).toString()
        assertTrue("大小文字が異なるパスを使用する", alternate != basePath.toString())
        val sameEntity =
            try {
                Files.isSameFile(basePath, Path.of(alternate))
            } catch (_: IOException) {
                false
            }

        val outcome = closeOnBackgroundThread(ProjectPath(alternate))

        if (sameEntity) {
            assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
        } else {
            assertTrue(
                "Expected ProjectNotFound but was $outcome",
                outcome is ProjectCloseOutcome.ProjectNotFound,
            )
        }
    }

    fun testCloseByCaseDifferentPathToDeletedDirectoryReturnsProjectNotFound() {
        val project = createAndOpenExtraProject()
        val basePath = Path.of(project.basePath!!)
        val alternate = basePath.resolveSibling(basePath.fileName.toString().uppercase()).toString()
        val sameEntity =
            try {
                Files.isSameFile(basePath, Path.of(alternate))
            } catch (_: IOException) {
                false
            }
        // 大小文字を区別するファイルシステムでは大文字違いのパスが別パスになり前提が成立しない。
        // BasePlatformTestCase では org.junit.Assume の失敗が skip
        // にならず失敗として報告されるため、前提条件が成立しない環境では早期リターンでテスト本体を終了する。
        if (!sameEntity) return

        com.intellij.openapi.util.io.NioFiles.deleteRecursively(basePath)

        val outcome = closeOnBackgroundThread(ProjectPath(alternate))

        assertTrue(
            "Expected ProjectNotFound but was $outcome",
            outcome is ProjectCloseOutcome.ProjectNotFound,
        )
    }

    fun testCloseBySymlinkPathReturnsClosed() {
        val project = createAndOpenExtraProject()
        val basePath = Path.of(project.basePath!!)
        val link = basePath.resolveSibling(basePath.fileName.toString() + "-link")
        val created =
            try {
                Files.createSymbolicLink(link, basePath)
                symlink = link
                true
            } catch (_: IOException) {
                false
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: SecurityException) {
                false
            }
        // シンボリックリンクを作成できない環境では前提が成立しない。BasePlatformTestCase では org.junit.Assume の失敗が skip
        // にならず失敗として報告されるため、早期リターンでテスト本体を終了する。
        if (!created) return

        val outcome = closeOnBackgroundThread(ProjectPath(link.toString()))

        assertTrue("Expected Closed but was $outcome", outcome is ProjectCloseOutcome.Closed)
    }

    private fun closeOnBackgroundThread(projectPath: ProjectPath): ProjectCloseOutcome {
        val closer = IntelliJProjectCloser()
        val future =
            ApplicationManager.getApplication().executeOnPooledThread<ProjectCloseOutcome> {
                closer.close(projectPath)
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
