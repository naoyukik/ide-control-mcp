package com.github.naoyukik.idecontrolmcp.infra

import com.intellij.ide.impl.OpenProjectTask
import com.intellij.mcpserver.ClientInfo
import com.intellij.mcpserver.McpCallAdditionalDataElement
import com.intellij.mcpserver.McpCallInfo
import com.intellij.mcpserver.McpExpectedError
import com.intellij.mcpserver.McpTool
import com.intellij.mcpserver.McpToolCallResult
import com.intellij.mcpserver.McpToolCallResultContent
import com.intellij.mcpserver.McpToolFilter
import com.intellij.mcpserver.McpToolset
import com.intellij.mcpserver.emptyMcpCallHeaders
import com.intellij.mcpserver.impl.McpServerService
import com.intellij.mcpserver.impl.util.asTools
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.project.TestProjectManager
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * 下流プラグインから参照できない公式 `McpToolsetTestBase` の代替ハーネス。
 *
 * 公式のリフレクション経路（`asTools` / `ReflectionCallableMcpTool.call`）をそのまま使い、 フレームワークが tools 呼び出し時に注入する
 * `McpCallAdditionalDataElement` をテスト側で供給する。
 */
internal object McpToolsetTestHarness {

    fun tools(toolset: McpToolset = IdeControlMcpToolset()): List<McpTool> = toolset.asTools()

    suspend fun callTool(
        project: Project,
        toolName: String,
        arguments: JsonObject = JsonObject(emptyMap()),
        toolset: McpToolset = IdeControlMcpToolset(),
    ): McpToolCallResult {
        val tool = tools(toolset).first { it.descriptor.name == toolName }
        val callInfo =
            McpCallInfo(
                callId = 1,
                clientInfo = ClientInfo("test-client", "1.0"),
                project = project,
                mcpToolDescriptor = tool.descriptor,
                rawArguments = arguments,
                meta = JsonObject(emptyMap()),
                mcpSessionOptions =
                    McpServerService.McpSessionOptions(
                        McpServerService.AskCommandExecutionMode.DONT_ASK,
                        McpToolFilter.AllowAll,
                    ),
                headers = emptyMcpCallHeaders(),
            )
        return withContext(McpCallAdditionalDataElement(callInfo)) {
            try {
                tool.call(arguments)
            } catch (e: McpExpectedError) {
                // 公式サーバー層が McpExpectedError を MCP エラー応答へ変換する挙動を模擬する。
                McpToolCallResult.error(e.mcpErrorText, e.mcpErrorStructureContent)
            }
        }
    }

    fun textOf(result: McpToolCallResult): String =
        result.content.filterIsInstance<McpToolCallResultContent.Text>().joinToString("\n") {
            it.text
        }

    fun createAndOpenExtraProject(prefix: String): Project {
        val dir = Files.createTempDirectory(prefix)
        val manager = ProjectManagerEx.getInstanceEx()
        val project = requireNotNull(manager.newProject(dir, OpenProjectTask()))
        check((manager as TestProjectManager).openProject(project)) {
            "TestProjectManager.openProject must register the extra project"
        }
        return project
    }

    suspend fun cleanupProject(project: Project) {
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

    fun createFile(project: Project, relativePath: String): Path {
        val file = Path.of(project.basePath!!).resolve(relativePath)
        Files.createDirectories(file.parent)
        Files.writeString(file, "content")
        return file
    }

    suspend fun openInEditor(project: Project, file: Path) {
        withContext(Dispatchers.EDT) {
            val virtualFile =
                requireNotNull(LocalFileSystem.getInstance().findFileByNioFile(file)) {
                    "VirtualFile not found for $file"
                }
            FileEditorManager.getInstance(project).openFile(virtualFile, true)
        }
    }

    suspend fun isPinnedInEditor(project: Project, file: Path): Boolean {
        return withContext(Dispatchers.EDT) {
            val virtualFile =
                requireNotNull(LocalFileSystem.getInstance().findFileByNioFile(file)) {
                    "VirtualFile not found for $file"
                }
            FileEditorManagerEx.getInstanceEx(project).windows.any {
                it.isFileOpen(virtualFile) && it.isFilePinned(virtualFile)
            }
        }
    }
}
