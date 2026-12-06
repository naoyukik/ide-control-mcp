package com.github.naoyukik.idecontrolmcp.domain

/**
 * プロジェクト終了要求の結果。
 *
 * 成功と失敗を outcome として型で表現し、Infra のツール変換が分岐で網羅できるようにする。
 */
sealed class ProjectCloseOutcome {

    /** 終了が成功したことを表す。 */
    data object Closed : ProjectCloseOutcome()

    /**
     * 一致する起動中プロジェクトが存在しないことを表す。
     *
     * 呼び出し元が正しいパスを再指定できるよう、開いているプロジェクトのパス一覧を保持する。
     */
    data class ProjectNotFound(val openProjectPaths: List<String>) : ProjectCloseOutcome()

    /** IDE 側で終了が拒否されたことを表す。プロジェクトは閉じられないまま残る。 */
    data object Rejected : ProjectCloseOutcome()
}
