package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabPinOutcomeTest {

    @Test
    fun `各状態が区別できる`() {
        val outcomes: List<TabPinOutcome> =
            listOf(
                TabPinOutcome.Pinned("/a/b.txt", true),
                TabPinOutcome.ProjectNotFound("/p", listOf("/p1", "/p2")),
                TabPinOutcome.FileNotFound("/a/missing.txt"),
                TabPinOutcome.TabNotOpen("/a/closed.txt"),
            )

        assertEquals(4, outcomes.distinct().size)
        outcomes.forEachIndexed { index, outcome ->
            outcomes.forEachIndexed { otherIndex, other ->
                if (index != otherIndex) assertNotEquals(outcome, other)
            }
        }
    }

    @Test
    fun `状態ごとに型で判別できる`() {
        val outcomes: List<TabPinOutcome> =
            listOf(
                TabPinOutcome.Pinned("/a/b.txt", true),
                TabPinOutcome.ProjectNotFound("/p", emptyList()),
                TabPinOutcome.FileNotFound("/a/missing.txt"),
                TabPinOutcome.TabNotOpen("/a/closed.txt"),
            )

        assertEquals(
            listOf(
                TabPinOutcome.Pinned::class,
                TabPinOutcome.ProjectNotFound::class,
                TabPinOutcome.FileNotFound::class,
                TabPinOutcome.TabNotOpen::class,
            ),
            outcomes.map { it::class },
        )
    }

    @Test
    fun `Pinned は対象パスと実測のピン状態を保持する`() {
        assertEquals("/a/b.txt", TabPinOutcome.Pinned("/a/b.txt", true).filePath)
        assertTrue(TabPinOutcome.Pinned("/a/b.txt", true).pinned)
        assertEquals("/a/b.txt", TabPinOutcome.Pinned("/a/b.txt", false).filePath)
        assertEquals(false, TabPinOutcome.Pinned("/a/b.txt", false).pinned)
        assertNotEquals(
            TabPinOutcome.Pinned("/a/b.txt", true),
            TabPinOutcome.Pinned("/a/b.txt", false),
        )
    }

    @Test
    fun `ProjectNotFound は対象パスと開いているプロジェクト一覧を保持する`() {
        val outcome = TabPinOutcome.ProjectNotFound("/p/missing", listOf("/p/one", "/p/two"))
        assertEquals("/p/missing", outcome.projectPath)
        assertEquals(listOf("/p/one", "/p/two"), outcome.openProjectPaths)
    }

    @Test
    fun `FileNotFound と TabNotOpen は対象パスを保持する`() {
        assertEquals("/a/missing.txt", TabPinOutcome.FileNotFound("/a/missing.txt").filePath)
        assertEquals("/a/closed.txt", TabPinOutcome.TabNotOpen("/a/closed.txt").filePath)
    }
}
