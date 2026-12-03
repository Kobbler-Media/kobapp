package dev.kobbler.app.ui.dashboard.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import dev.kobbler.app.runUiTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Shift+wheel is how a mouse scrolls a rail sideways. Compose's AWT input layer turns it into a
 * horizontal scroll; Nucleus's Tao windows hand Compose the raw vertical delta with Shift held,
 * so a rail never moved and the page under it scrolled instead.
 */
@OptIn(ExperimentalTestApi::class)
class RailPagerShiftWheelTest {

    @Test
    fun `shift and the wheel scroll a rail sideways`() = runUiTest {
        lateinit var state: LazyListState
        setContent {
            state = rememberLazyListState()
            Box(Modifier.size(400.dp, 200.dp)) {
                RailPager(state, gutter = 24.dp, enabled = true) {
                    LazyRow(Modifier.testTag("rail"), state = state) {
                        items(40) { Text("card $it", Modifier.width(120.dp)) }
                    }
                }
            }
        }
        onNodeWithTag("rail").performKeyInput { keyDown(Key.ShiftLeft) }
        onNodeWithTag("rail").performMouseInput {
            moveTo(center)
            repeat(3) { scroll(1f, ScrollWheel.Vertical) }
        }
        waitForIdle()
        assertTrue(state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0, "rail stayed at ${state.firstVisibleItemIndex}")
    }
}
