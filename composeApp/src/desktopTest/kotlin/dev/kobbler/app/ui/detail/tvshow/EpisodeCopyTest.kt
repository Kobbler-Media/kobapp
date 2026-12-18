package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import dev.kobbler.app.platform.FormFactor
import kotlin.test.Test

/** Which copy of an episode is on disk, shown to the people who can replace it. */
@OptIn(ExperimentalTestApi::class)
class EpisodeCopyTest {

    private val json = showJson(
        file = { _, _ -> """{"file_size":2100000000,"quality":"1080p WEB-DL","release_title":"Remote.Show.S03E03.1080p.WEB-DL-GRP","file_name":"Remote Show - S03E03.mkv"}""" },
    )

    private fun DesktopComposeUiTest.openEpisodeMenu(title: String) {
        onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(title))
        onAllNodesWithText(title).onFirst().performTouchInput { longClick() }
        waitForIdle()
    }

    @Test
    fun `a contributor's episode menu names the copy on disk`() = showPage(json = json, formFactor = FormFactor.Desktop) {
        openEpisodeMenu("S3E3 title")
        onNodeWithText("Copy: Remote.Show.S03E03.1080p.WEB-DL-GRP · 1080p WEB-DL · 2.1 GB").assertExists()
    }

    @Test
    fun `a viewer's episode menu does not`() = showPage(json = json, formFactor = FormFactor.Desktop, canWant = false) {
        openEpisodeMenu("S3E3 title")
        onNodeWithText("Mark earlier episodes watched").assertExists()
        onAllNodesWithText("Copy:", substring = true).assertCountEquals(0)
    }
}
