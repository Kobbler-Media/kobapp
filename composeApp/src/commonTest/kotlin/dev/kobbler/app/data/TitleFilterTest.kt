package dev.kobbler.app.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleFilterTest {

    @Test
    fun what_a_home_row_keeps_opens_as_the_same_filter() {
        for (params in listOf(
            mapOf("type" to "movie", "sort" to "rating", "genre" to "Horror", "studio" to "41077", "certificate" to "R"),
            mapOf("type" to "tv", "sort" to "popular", "network" to "49", "status" to "ended"),
            mapOf(
                "sort" to "popular", "service" to "8,9", "keywords" to "5,6", "without_keywords" to "7", "language" to "ko",
                "runtime_min" to "60", "runtime_max" to "120", "from" to "1990-01-01", "to" to "1999-12-31", "min_score" to "7", "min_votes" to "50",
            ),
        )) assertEquals(params, TitleFilter.of(TitleList.Popular, params).params())
        val today = mapOf("type" to "tv", "window" to "day")
        assertEquals(today, TitleFilter.of(TitleList.Trending, today).params())
    }

    @Test
    fun what_only_the_other_kind_has_is_left_out() {
        val all = TitleFilter(TitleList.Popular, studio = 3, certificate = "R", network = 49, status = ShowStatus.Ended)
        assertEquals(setOf("sort", "studio", "certificate", "network", "status"), all.params().keys)
        assertEquals(setOf("type", "sort", "studio", "certificate"), all.copy(kind = TitleKind.Movies).params().keys)
        assertEquals(setOf("type", "sort", "network", "status"), all.copy(kind = TitleKind.Shows).params().keys)
    }

    @Test
    fun dates_stand_in_for_a_period() {
        val dated = TitleFilter(TitleList.New, from = parseIsoDate("2020-01-01"))
        assertEquals(mapOf("sort" to "newest", "from" to "2020-01-01", "min_votes" to "10"), dated.params())
    }

    @Test
    fun whether_titles_you_have_show_is_asked_but_not_kept_in_a_row() {
        val shown = TitleFilter(TitleList.Popular, owned = true)
        assertEquals("sort=popular&owned=show&cursor=2", shown.query("2"))
        assertEquals(mapOf("sort" to "popular"), shown.params())
        assertEquals("sort=popular", TitleFilter(TitleList.Popular).query(null))
    }

    @Test
    fun a_year_alone_is_all_of_it() {
        assertEquals("1990-01-01", dateTyped("1990", end = false).toString())
        assertEquals("1990-12-31", dateTyped(" 1990 ", end = true).toString())
        assertEquals("1990-05-31", dateTyped("1990-05-31", end = false).toString())
        for (wrong in listOf("", "soon", "19", "1990-13-01")) assertNull(dateTyped(wrong, end = false), wrong)
    }
}
