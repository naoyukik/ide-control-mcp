package com.github.naoyukik.idecontrolmcp.domain

/**
 * ピン留め対象のファイルパスを表す値オブジェクト。
 *
 * 絶対・相対の判定と解決は Infra 側で行うため、本クラスは文字列の保持と空欄検証のみを担う。
 */
class TabFilePath(val rawValue: String) {

    init {
        require(rawValue.isNotBlank()) { "TabFilePath must not be blank but was '$rawValue'" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TabFilePath) return false
        return rawValue == other.rawValue
    }

    override fun hashCode(): Int = rawValue.hashCode()

    override fun toString(): String = rawValue
}
