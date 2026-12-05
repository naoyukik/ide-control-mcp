package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test

class ProjectPathTest {

    @Test
    fun `空文字列と空白文字列は拒否する`() {
        assertThrows(IllegalArgumentException::class.java) { ProjectPath("") }
        assertThrows(IllegalArgumentException::class.java) { ProjectPath("   ") }
    }

    @Test
    fun `末尾スラッシュの差は等価と判定する`() {
        assertEquals(ProjectPath("/a/b"), ProjectPath("/a/b/"))
    }

    @Test
    fun `大文字小文字の差は Windows のみ等価と判定する`() {
        val lower = ProjectPath("/a/b")
        val upper = ProjectPath("/A/B")
        if (isWindows()) {
            assertEquals(lower, upper)
        } else {
            assertNotEquals(lower, upper)
        }
    }

    @Test
    fun `os name の切り替えで大小文字の扱いが変わる`() {
        val original = System.getProperty("os.name")
        try {
            System.setProperty("os.name", "Linux")
            assertNotEquals(ProjectPath("/a/b"), ProjectPath("/A/B"))
            System.setProperty("os.name", "Windows 11")
            assertEquals(ProjectPath("/a/b"), ProjectPath("/A/B"))
        } finally {
            System.setProperty("os.name", original)
        }
    }

    @Test
    fun `区切り文字の差は等価と判定する`() {
        assumeTrue(isWindows())
        assertEquals(ProjectPath("/a/b"), ProjectPath("""\a\b"""))
    }

    @Test
    fun `異なるパスは非等価である`() {
        assertNotEquals(ProjectPath("/a/b"), ProjectPath("/a/c"))
        assertNotEquals(ProjectPath("/a/b"), ProjectPath("/a/b/c"))
    }

    private fun isWindows(): Boolean = System.getProperty("os.name").lowercase().contains("windows")
}
