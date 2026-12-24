package dev.kobbler.app.ui.dashboard.iptv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

class PagedTest {

    @Test
    fun `a row that moved onto the next page is not listed twice`() = runTest {
        val asked = mutableListOf<Int>()
        val rows = Paged<String>({ it }) { _, _, offset ->
            asked += offset
            (if (offset == 0) listOf("a", "b") else listOf("b", "c")) to 4
        }
        rows.restart(null, null)
        rows.more()
        rows.more()
        assertEquals(listOf("a", "b", "c"), rows.items)
        assertEquals(listOf(0, 2), asked)
        assertFalse(rows.hasMore)
    }

    @Test
    fun `an answer to an older question is dropped`() = runTest {
        val slow = CompletableDeferred<Unit>()
        val rows = Paged<String>({ it }) { query, _, _ ->
            if (query == "old") slow.await()
            listOf(query.orEmpty()) to 1
        }
        launch { rows.restart("old", null) }
        yield()
        rows.restart("new", null)
        slow.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("new"), rows.items)
        assertFalse(rows.loading)
    }

    @Test
    fun `an empty page ends the list whatever the count says`() = runTest {
        val rows = Paged<String>({ it }) { _, _, offset -> (if (offset == 0) listOf("a") else emptyList()) to 9 }
        rows.restart(null, null)
        rows.more()
        assertEquals(listOf("a"), rows.items)
        assertFalse(rows.hasMore)
    }
}
