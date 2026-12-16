package com.github.naoyukik.idecontrolmcp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectOpenOutcomeTest {

    @Test
    fun `各状態が区別できる`() {
        val outcomes: List<ProjectOpenOutcome> =
            listOf(
                ProjectOpenOutcome.Opened,
                ProjectOpenOutcome.AlreadyOpened,
                ProjectOpenOutcome.InvalidPath,
                ProjectOpenOutcome.Cancelled,
                ProjectOpenOutcome.Failed("boom"),
            )

        assertEquals(5, outcomes.distinct().size)
        outcomes.forEachIndexed { index, outcome ->
            outcomes.forEachIndexed { otherIndex, other ->
                if (index != otherIndex) assertNotEquals(outcome, other)
            }
        }
    }

    @Test
    fun `状態ごとに型で判別できる`() {
        assertTrue(ProjectOpenOutcome.Opened is ProjectOpenOutcome.Opened)
        assertTrue(ProjectOpenOutcome.AlreadyOpened is ProjectOpenOutcome.AlreadyOpened)
        assertTrue(ProjectOpenOutcome.InvalidPath is ProjectOpenOutcome.InvalidPath)
        assertTrue(ProjectOpenOutcome.Cancelled is ProjectOpenOutcome.Cancelled)
        assertTrue(ProjectOpenOutcome.Failed("x") is ProjectOpenOutcome.Failed)
    }

    @Test
    fun `Failed は詳細を保持し詳細が異なれば等価でない`() {
        assertEquals("boom", ProjectOpenOutcome.Failed("boom").detail)
        assertEquals(ProjectOpenOutcome.Failed("boom"), ProjectOpenOutcome.Failed("boom"))
        assertNotEquals(ProjectOpenOutcome.Failed("boom"), ProjectOpenOutcome.Failed("other"))
    }
}
