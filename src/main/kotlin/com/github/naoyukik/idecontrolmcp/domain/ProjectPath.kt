package com.github.naoyukik.idecontrolmcp.domain

import java.nio.file.Path

/**
 * 終了対象のプロジェクトルートディレクトリを表す値オブジェクト。
 *
 * MCP クライアントから受け取った生の文字列を保持し、等価判定は `java.nio.file.Path` の正規化に基づく。 区切り文字と末尾スラッシュの差は正規化で吸収し、Windows
 * の大文字小文字の差は比較時に許容する。 文字列表現も持つためインライン値クラスにはせず、通常クラスとする。
 */
class ProjectPath(
    val rawValue: String,
    /** 大小文字を区別しないのは Windows だけ。大文字小文字を区別する OS で別プロジェクトを誤って閉じないようにする。 */
    private val isCaseInsensitive: Boolean =
        System.getProperty("os.name").lowercase().contains("windows"),
) {

    init {
        require(rawValue.isNotBlank()) { "ProjectPath must not be blank but was '$rawValue'" }
    }

    /** 比較と表示に用いる正規化済みパス。 */
    val normalized: Path = Path.of(rawValue).normalize()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProjectPath) return false
        val left = normalized.toString()
        val right = other.normalized.toString()
        return if (isCaseInsensitive) left.equals(right, ignoreCase = true) else left == right
    }

    override fun hashCode(): Int =
        if (isCaseInsensitive) normalized.toString().lowercase().hashCode()
        else normalized.toString().hashCode()

    override fun toString(): String = normalized.toString()
}
