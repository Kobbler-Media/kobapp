package dev.kobbler.app.ui.dashboard.livetv

import dev.kobbler.app.data.LiveFollow
import kotlin.test.Test
import kotlin.test.assertEquals

/** The same pairs the server's own matching is held to (kobbler crates/core programme_title). */
class FollowMatcherTest {

    private fun matches(match: String, term: String, title: String) =
        FollowMatcher(listOf(LiveFollow("f", term, match))).find(ProgrammeTitle(title)) != null

    @Test
    fun `a followed title is the whole title whatever its case and punctuation`() {
        listOf(
            Triple("Law & Order", "LAW AND ORDER", true),
            Triple("S.W.A.T.", "SWAT", true),
            Triple("Bob's Burgers", "BOB’S BURGERS", true),
            Triple("Spider-Man", "Spiderman", true),
            Triple("NCIS: Los Angeles", "NCIS LOS ANGELES", true),
            Triple("NCIS", "NCIS: Sydney", false),
            Triple("", "...", false),
        ).forEach { (term, title, want) -> assertEquals(want, matches("title", term, title), "$term / $title") }
    }

    @Test
    fun `a followed word matches whole words only`() {
        listOf(
            Triple("motogp", "Live MotoGP: Qatar", true),
            Triple("motogp", "MotoGP™ Highlights", true),
            Triple("Utah Jazz", "New York Knicks vs Utah Jazz", true),
            Triple("motogp", "Motogpish", false),
            Triple("cat", "Scatter", false),
            Triple("  ", "Anything", false),
        ).forEach { (term, title, want) -> assertEquals(want, matches("contains", term, title), "$term in $title") }
    }
}
