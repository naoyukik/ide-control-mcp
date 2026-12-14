package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeProjectOpener
import com.github.naoyukik.idecontrolmcp.domain.ProjectOpenOutcome
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath

/**
 * テスト環境で IntelliJ Platform のプロジェクトを開く処理を伴わないための実装。
 *
 * `plugin.xml` の `testServiceImplementation` に指定され、outcome を固定値で返す。 `OpenProjectTool`
 * の変換テストで差し替えて使用する。
 */
class FakeIdeProjectOpener(
    var outcome: ProjectOpenOutcome = ProjectOpenOutcome.Failed("fake outcome is not configured"),
) : IdeProjectOpener {

    val requestedPaths: MutableList<ProjectPath> = mutableListOf()

    override fun open(projectPath: ProjectPath): ProjectOpenOutcome {
        requestedPaths.add(projectPath)
        return outcome
    }
}
