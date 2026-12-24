package dev.kobbler.app.ui.navigation

import dev.kobbler.app.data.defaultMenu
import kotlin.test.Test
import kotlin.test.assertEquals

/** Wanted folds into Downloads and Notifications into Activity: one entry for each pair. */
class MergedTabsTest {

    @Test
    fun `every menu lists the merged pages once and the old ones not at all`() {
        for (kids in listOf(false, true)) {
            val titles = navConfigFor(defaultMenu(kids)).menuTabs.map { it.title }
            assertEquals(1, titles.count { it == "Downloads" }, "$titles")
            assertEquals(1, titles.count { it == "Activity" }, "$titles")
            assertEquals(0, titles.count { it == "Wanted" || it == "Notifications" }, "$titles")
        }
    }
}
