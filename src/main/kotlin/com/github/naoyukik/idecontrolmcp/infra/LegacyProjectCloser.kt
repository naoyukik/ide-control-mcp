package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager

/**
 * 自前サーバー（Issue #57 で撤去予定）のパス指定契約を、プロジェクトスコープの [IdeProjectCloser] へ接続する適合層。
 *
 * 公式ツールセットはフレームワークが解決した `Project` を直接使うためこの層を通らない。
 */
interface LegacyProjectCloser {

    fun close(projectPath: ProjectPath): ProjectCloseOutcome
}

class IntelliJLegacyProjectCloser : LegacyProjectCloser {

    override fun close(projectPath: ProjectPath): ProjectCloseOutcome {
        val openProjects = ProjectManager.getInstance().openProjects.filter { !it.isDisposed }
        val matcher = service<ProjectPathMatcher>()
        val target =
            openProjects.firstOrNull { matcher.matches(projectPath, it.basePath) }
                ?: return ProjectCloseOutcome.ProjectNotFound(
                    openProjects.mapNotNull { it.basePath },
                )
        val project: Project = target
        return project.getService(IdeProjectCloser::class.java).close()
    }
}
