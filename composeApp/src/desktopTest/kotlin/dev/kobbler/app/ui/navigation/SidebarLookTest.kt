package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappColorsDefault
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.theme.Section
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SidebarLookTest {

    private val tabs = listOf(Destination.Tab.Home, Destination.Tab.TvShows, Destination.Tab.LiveTv, Destination.Tab.Watchlist, Destination.Tab.Settings)

    private fun sidebar(expanded: Boolean, check: DesktopComposeUiTest.(PixelMap) -> Unit) = runUiTest(width = 400, height = 540) {
        setContent {
            KobappTheme(formFactor = FormFactor.TV) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    KobSidebar(items = sidebarItemsFor(tabs), active = Section.LiveTv, expanded = expanded, tvMode = true, onSearchClick = {})
                }
            }
        }
        waitForIdle()
        check(onRoot().captureToImage().toPixelMap())
    }

    @Test
    fun `the page you are on is a filled gold block, square on the rail and as wide as the open menu`() {
        for (expanded in listOf(false, true)) sidebar(expanded) { pixels ->
            val icon = onNodeWithContentDescription("Live TV").getUnclippedBoundsInRoot()
            val y = ((icon.top + icon.bottom) / 2).value.toInt()
            val gold = (0 until pixels.width).filter { pixels[it, y] == KobappColorsDefault.action }
            val block = if (expanded) 10..228 else 10..53
            assertEquals(block.first, gold.first(), "expanded=$expanded")
            assertTrue(gold.last() in block.last - 1..block.last + 1, "expanded=$expanded: ends at ${gold.last()}")
            val other = onNodeWithContentDescription("TV Shows").getUnclippedBoundsInRoot()
            assertNotEquals(KobappColorsDefault.action, pixels[12, ((other.top + other.bottom) / 2).value.toInt()])
        }
    }

    @Test
    fun `it carries kobbler's name and logo`() = sidebar(expanded = true) { pixels ->
        val name = onNodeWithText("kobbler").getUnclippedBoundsInRoot()
        val y = ((name.top + name.bottom) / 2).value.toInt()
        val logo = (16..48).map { pixels[it, y] }.toSet()
        assertTrue(logo.size > 10, "a picture, not a flat tile: ${logo.size} colours")
    }

    @Test
    fun `no two sections share an icon`() {
        val icons = defaultNavConfig.menuTabs.map { it.icon.name }
        assertEquals(icons.size, icons.toSet().size, "$icons")
    }
}
