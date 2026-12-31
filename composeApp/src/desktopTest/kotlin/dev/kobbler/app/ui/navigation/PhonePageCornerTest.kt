package dev.kobbler.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.kobbler.app.platform.CastRouter
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.PlaybackProtocol
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.components.BrowseHeader
import dev.kobbler.app.ui.components.SegmentedFilter
import dev.kobbler.app.ui.player.FakeBackend
import dev.kobbler.app.ui.player.LocalCastRouter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A phone's own pages have no way back, so nothing holds a strip open above them but the way to a TV, which floats. */
@OptIn(ExperimentalTestApi::class)
class PhonePageCornerTest {

    @Test
    fun `a page starts at the top, with Play on beside its first line when there is somewhere to play`() {
        for (device in listOf(false, true)) runUiTest(width = 412, height = 800) {
            val backend = FakeBackend(PlaybackProtocol.GoogleCast).apply { if (device) found("Projector TV") }
            setContent {
                CompositionLocalProvider(LocalCastRouter provides CastRouter(listOf(backend))) {
                    KobappTheme(formFactor = FormFactor.Phone) {
                        TabScreenWithTopBar(onBack = null, formFactor = FormFactor.Phone) {
                            Box(Modifier.padding(horizontal = KobappTheme.dimens.pageGutterPhone)) {
                                BrowseHeader(
                                    title = "Discover", accent = KobappTheme.colors.accHome, compact = true,
                                    trailing = { SegmentedFilter(listOf("All", "Movies", "TV shows"), 0) {} },
                                )
                            }
                        }
                    }
                }
            }
            waitForIdle()
            val title = onNodeWithText("Discover").getUnclippedBoundsInRoot()
            assertTrue(title.top < 24.dp, "device $device: an empty strip above $title")
            assertEquals(if (device) 1 else 0, onAllNodesWithContentDescription("Play on").fetchSemanticsNodes().size)
            if (device) {
                val button = onNodeWithContentDescription("Play on").getUnclippedBoundsInRoot()
                val beside = onNodeWithText("TV shows").getUnclippedBoundsInRoot()
                assertTrue(beside.right <= button.left, "the filter at $beside runs under Play on at $button")
            }
        }
    }
}
