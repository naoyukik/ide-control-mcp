package com.github.naoyukik.idecontrolmcp.domain

/**
 * プロジェクトを開く要求の結果。
 *
 * 成功と失敗を outcome として型で表現し、Infra のツール変換が分岐で網羅できるようにする。
 */
sealed class ProjectOpenOutcome {

    /** プロジェクトが新規ウィンドウで開かれたことを表す。 */
    data object Opened : ProjectOpenOutcome()

    /** 指定したプロジェクトが既に開いていることを表す。新たには開かれない。 */
    data object AlreadyOpened : ProjectOpenOutcome()

    /** 指定パスが絶対パスでない、存在しない、またはディレクトリでないことを表す。 */
    data object InvalidPath : ProjectOpenOutcome()

    /** IDE または利用者が開くことを取りやめたことを表す。信頼ダイアログのキャンセルを含む。 */
    data object Cancelled : ProjectOpenOutcome()

    /** IDE がプロジェクトを開けなかったことを表す。失敗の詳細を保持する。 */
    data class Failed(val detail: String) : ProjectOpenOutcome()
}
