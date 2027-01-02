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
import com.intellij.mcpserver.noSuitableProjectError
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.writeIntentReadAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.ex.FileEditorManagerEx
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.project.TestProjectManager
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 下流プラグインから参照できない公式 `McpToolsetTestBase` の代替ハーネス。
 *
 * 公式のリフレクション経路（`asTools` / `ReflectionCallableMcpTool.call`）をそのまま使い、 フレームワークが tools 呼び出し時に注入する
 * `McpCallAdditionalDataElement` をテスト側で供給する。
 */
internal object McpToolsetTestHarness {

    fun tools(toolset: McpToolset = IdeControlMcpToolset()): List<McpTool> = toolset.asTools()

    suspend fun callTool(
        project: Project? = null,
        toolName: String,
        arguments: JsonObject = JsonObject(emptyMap()),
        toolset: McpToolset = IdeControlMcpToolset(),
    ): McpToolCallResult {
        val tool = tools(toolset).first { it.descriptor.name == toolName }
        val resolvedProject =
            try {
                resolveProject(project, arguments)
            } catch (e: McpExpectedError) {
                return McpToolCallResult.error(e.mcpErrorText, e.mcpErrorStructureContent)
            }
        val callInfo =
            McpCallInfo(
                callId = 1,
                clientInfo = ClientInfo("test-client", "1.0"),
                project = resolvedProject,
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

    /**
     * 公式サーバーの strict / chaining モードによる `projectPath` 解決を模擬する。
     *
     * 未オープンの `projectPath` はツール本体へ到達させず、公式の `noSuitableProjectError` （エラー本文と `structuredContent`
     * に既存オープンプロジェクト一覧を含む）を返す。
     */
    private fun resolveProject(explicit: Project?, arguments: JsonObject): Project {
        val openProjects = ProjectManager.getInstance().openProjects.filter { !it.isDisposed }
        val requested =
            (arguments["projectPath"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (requested != null) {
            val normalized = requested.replace('\\', '/').trimEnd('/')
            return openProjects.firstOrNull {
                it.basePath?.replace('\\', '/')?.trimEnd('/') == normalized
            }
                ?: throw noSuitableProjectError(
                    "`projectPath`=`$requested` doesn't correspond to any open project.",
                )
        }
        if (explicit != null) return explicit
        return when (openProjects.size) {
            0 -> throw noSuitableProjectError("No projects are opened.")
            1 -> openProjects.single()
            else ->
                throw noSuitableProjectError(
                    "No exact project is specified while multiple projects are opened.",
                )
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
