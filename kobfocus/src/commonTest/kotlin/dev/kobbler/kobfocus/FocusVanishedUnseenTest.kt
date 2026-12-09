package dev.kobbler.kobfocus

import androidx.compose.ui.focus.FocusRequester
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A page replaced by another of the same layout hands its scope the new page's keys before
 * the old nodes detach, so the key that vanishes can be one this scope never saw registered.
 */
class FocusVanishedUnseenTest {
    @Test
    fun aKeyTheScopeNeverSawStillHandsOnToItsSiblings() {
        val scope = FocusScope()
        scope.register("page.resume", FocusRequester())
        scope.register("page.download", FocusRequester())
        scope.onFocused("page.play")
        scope.onVanished("page.play")
        assertEquals(listOf("page.play", "page.resume", "page.download"), scope.vanishedHeirs)
    }
}
