package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.testFramework.junit5.TestApplication
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@TestApplication
class LegacyPathAdaptersTest {

    @Test
    fun `IntelliJLegacyProjectCloser はパス一致でプロジェクトを終了する`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-legacy-close")
            try {
                val basePath = requireNotNull(project.basePath)
                val outcome =
                    withContext(Dispatchers.IO) {
                        IntelliJLegacyProjectCloser().close(ProjectPath(basePath))
                    }
                assertTrue(outcome is ProjectCloseOutcome.Closed)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `IntelliJLegacyProjectCloser は未一致パスで ProjectNotFound を返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-legacy-close")
            try {
                val unknown =
                    Path.of(requireNotNull(project.basePath)).resolveSibling("no-such-project")
                val outcome =
                    withContext(Dispatchers.IO) {
                        IntelliJLegacyProjectCloser().close(ProjectPath(unknown.toString()))
                    }
                assertTrue(outcome is ProjectCloseOutcome.ProjectNotFound)
                assertTrue(
                    (outcome as ProjectCloseOutcome.ProjectNotFound).openProjectPaths.isNotEmpty(),
                )
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `IntelliJLegacyTabPinner は未一致パスで ProjectNotFound を返す`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-legacy-pin")
            try {
                val unknown =
                    Path.of(requireNotNull(project.basePath)).resolveSibling("no-such-project")
                val outcome =
                    withContext(Dispatchers.IO) {
                        IntelliJLegacyTabPinner()
                            .pin(
                                ProjectPath(unknown.toString()),
                                TabFilePath("target.txt"),
                                true,
                            )
                    }
                assertTrue(outcome is TabPinOutcome.ProjectNotFound)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }

    @Test
    fun `IntelliJLegacyTabPinner は一致プロジェクトへファイル解決を委譲する`() =
        runBlocking(Dispatchers.Default) {
            val project =
                McpToolsetTestHarness.createAndOpenExtraProject("ide-control-mcp-legacy-pin")
            try {
                val missing = Path.of(requireNotNull(project.basePath)).resolve("missing.txt")
                val outcome =
                    withContext(Dispatchers.IO) {
                        IntelliJLegacyTabPinner()
                            .pin(
                                ProjectPath(project.basePath!!),
                                TabFilePath(missing.toString()),
                                true,
                            )
                    }
                assertTrue(outcome is TabPinOutcome.FileNotFound)
            } finally {
                McpToolsetTestHarness.cleanupProject(project)
            }
        }
}
