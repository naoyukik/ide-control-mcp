package com.github.naoyukik.idecontrolmcp.domain

/**
 * プロジェクトを開く処理の境界。
 *
 * IntelliJ Platform API への依存を Infra に隔離するため、利用側はこのインターフェースだけを参照する。
 */
interface IdeProjectOpener {

    /** 指定したパスのプロジェクトを新規ウィンドウで開き、その結果を返す。 */
    fun open(projectPath: ProjectPath): ProjectOpenOutcome
}
