package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectCloser
import com.github.naoyukik.idecontrolmcp.domain.ProjectCloseOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath

/**
 * テスト環境で IntelliJ Platform のプロジェクト終了を伴わないための実装。
 *
 * `plugin.xml` の `testServiceImplementation` に指定され、outcome を固定値で返す。 CloseProjectTool
 * の変換テストで差し替えて使用する。
 */
class FakeIdeProjectCloser(
    var outcome: ProjectCloseOutcome = ProjectCloseOutcome.Rejected,
) : IdeProjectCloser {

    val requestedPaths: MutableList<ProjectPath> = mutableListOf()

    override fun close(projectPath: ProjectPath): ProjectCloseOutcome {
        requestedPaths.add(projectPath)
        return outcome
    }
}
