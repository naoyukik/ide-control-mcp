package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.ProjectPathMatcher
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome
import com.intellij.openapi.components.service
import com.intellij.openapi.project.ProjectManager

/**
 * 自前サーバー（Issue #57 で撤去予定）のパス指定契約を、プロジェクトスコープの [IdeTabPinner] へ接続する適合層。
 *
 * 公式ツールセットはフレームワークが解決した `Project` を直接使うためこの層を通らない。
 */
interface LegacyTabPinner {

    fun pin(
        projectPath: ProjectPath,
        filePath: TabFilePath,
        pinned: Boolean,
    ): TabPinOutcome
}

class IntelliJLegacyTabPinner : LegacyTabPinner {

    override fun pin(
        projectPath: ProjectPath,
        filePath: TabFilePath,
        pinned: Boolean,
    ): TabPinOutcome {
        val matcher = service<ProjectPathMatcher>()
        val openProjects = ProjectManager.getInstance().openProjects.filter { !it.isDisposed }
        val project =
            openProjects.firstOrNull { matcher.matches(projectPath, it.basePath) }
                ?: return TabPinOutcome.ProjectNotFound(
                    projectPath.normalized.toString(),
                    openProjects.mapNotNull { it.basePath },
                )
        return project.getService(IdeTabPinner::class.java).pin(filePath, pinned)
    }
}
