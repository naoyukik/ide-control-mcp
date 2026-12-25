package com.github.naoyukik.idecontrolmcp.infra

import com.github.naoyukik.idecontrolmcp.domain.IdeTabPinner
import com.github.naoyukik.idecontrolmcp.domain.ProjectPath
import com.github.naoyukik.idecontrolmcp.domain.TabFilePath
import com.github.naoyukik.idecontrolmcp.domain.TabPinOutcome

data class TabPinRequest(
    val projectPath: ProjectPath,
    val filePath: TabFilePath,
    val pinned: Boolean,
)

/**
 * テスト環境で IntelliJ Platform のタブ操作を伴わないための実装。
 *
 * `plugin.xml` の `testServiceImplementation` に指定され、outcome を固定値で返す。 `PinTabTool` と `UnpinTabTool`
 * の変換テストで差し替えて使用する。
 */
class FakeIdeTabPinner(
    var outcome: TabPinOutcome = TabPinOutcome.FileNotFound("fake outcome is not configured"),
) : IdeTabPinner {

    val requestedCalls: MutableList<TabPinRequest> = mutableListOf()

    override fun pin(
        projectPath: ProjectPath,
        filePath: TabFilePath,
        pinned: Boolean,
    ): TabPinOutcome {
        requestedCalls.add(TabPinRequest(projectPath, filePath, pinned))
        return outcome
    }
}
