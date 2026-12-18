package dev.kobbler.app.ui.navigation

import kotlin.test.Test
import kotlin.test.assertTrue

class ViewerNavTest {

    @Test
    fun `downloads and wanted are only offered to profiles that may want`() {
        val viewer = navConfigFor(isKids = false, canWant = false)
        val contributor = navConfigFor(isKids = false, canWant = true)
        for (tabs in listOf(viewer.bottomBarTabs, viewer.drawerTabs, viewer.sidebarTabs)) {
            assertTrue(Destination.Tab.Downloads !in tabs, "$tabs")
            assertTrue(Destination.Tab.Movies in tabs, "$tabs")
        }
        for (tabs in listOf(contributor.drawerTabs, contributor.sidebarTabs)) {
            assertTrue(Destination.Tab.Downloads in tabs, "$tabs")
        }
    }
}
