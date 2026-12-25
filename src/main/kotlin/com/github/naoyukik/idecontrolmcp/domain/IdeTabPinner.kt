package com.github.naoyukik.idecontrolmcp.domain

/**
 * エディタタブのピン留め処理の境界。
 *
 * IntelliJ Platform API への依存を Infra に隔離するため、利用側はこのインターフェースだけを参照する。 ピン留めと解除は対称の同一処理のため、pinned
 * の真偽値で共通の 1 組とする。
 */
interface IdeTabPinner {

    /** 指定したプロジェクトの対象ファイルのタブを、pinned の値に従ってピン留めまたは解除する。 */
    fun pin(projectPath: ProjectPath, filePath: TabFilePath, pinned: Boolean): TabPinOutcome
}
