package dev.kobbler.app.ui.detail.tvshow

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.kobbler.app.UiTimeoutMs
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.offline.JvmOfflineFs
import dev.kobbler.app.offline.OfflineEngine
import dev.kobbler.app.offline.OfflineStore
import dev.kobbler.app.offline.Reachability
import dev.kobbler.app.offline.stopAndDelete
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.detail.ChooseStreamLabel
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import dev.kobbler.app.ui.player.StubServer
import io.ktor.client.HttpClient
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** An episode the server only streams is saved from its stream, without wanting it into the library. */
@OptIn(ExperimentalTestApi::class)
class EpisodeSaveStreamedTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val root = Files.createTempDirectory("offline").toFile()
    private val engine = OfflineEngine(OfflineStore(JvmOfflineFs(root), scope), Reachability(scope), scope, startProxy = { null })
    private val wanted = CopyOnWriteArrayList<String>()
    private val saved = CopyOnWriteArrayList<String>()
    private val picked = CopyOnWriteArrayList<Int>()

    @AfterTest
    fun tearDown() {
        scope.stopAndDelete(root)
    }

    private fun row(episode: Episode, test: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runUiTest {
        StubServer(mapOf("/api/v1/admin/tv/episodes/${episode.id}/want" to { _ -> wanted += episode.id!!; "{}" })).use { stub ->
            val api = KobblerApi(HttpClient(), stub.url, "token")
            setContent {
                CompositionLocalProvider(LocalOfflineEngine provides engine) {
                    KobappTheme(formFactor = FormFactor.Phone) {
                        val accent = KobappTheme.colors.textHi
                        LazyColumn {
                            episodeList(
                                season = Season(number = 1, episodes = listOf(episode)),
                                seasonIdx = 0,
                                columns = 1,
                                accent = accent,
                                artTone = accent,
                                fallbackArt = null,
                                currentEpisodeId = null,
                                api = api,
                                watchedOverrides = mutableStateMapOf(),
                                onPlayEpisode = { _, _, _ -> },
                                onStreamEpisode = { _, _ -> },
                                onStreamEpisodePick = { _, index -> picked += index },
                                wantOverrides = mutableStateMapOf(),
                                onDownload = { saved += it.id!! },
                            )
                        }
                    }
                }
            }
            waitForIdle()
            test()
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.pick(label: String, title: String) {
        onNodeWithText(title).performTouchInput { longClick() }
        waitForIdle()
        onNodeWithText(label).performClick()
    }

    @Test
    fun onlyAStreamedEpisodeHasStreamsToChooseFrom() {
        row(Episode(id = "e1", number = 1, title = "Streamed")) {
            pick(ChooseStreamLabel, "Streamed")
            waitForIdle()
            assertEquals(listOf(0), picked.toList())
        }
        row(Episode(id = "e1", number = 1, title = "On disk", filePath = "/a.mkv")) {
            onNodeWithText("On disk").performTouchInput { longClick() }
            waitForIdle()
            onAllNodesWithText(ChooseStreamLabel).assertCountEquals(0)
            onAllNodesWithText("Save offline").assertCountEquals(1)
        }
    }

    @Test
    fun savingAStreamedEpisodeQueuesItWithoutWantingIt() = row(Episode(id = "e1", number = 1, title = "Streamed")) {
        pick("Save offline", "Streamed")
        waitUntil(timeoutMillis = UiTimeoutMs) { saved.isNotEmpty() }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertEquals(listOf("e1"), saved.toList())
        assertEquals(emptyList(), wanted.toList())
    }

    @Test
    fun anEpisodeNotOutYetHasNothingToSave() = row(Episode(id = "e1", number = 1, title = "Soon", airDate = kotlinx.datetime.LocalDate(2999, 1, 1))) {
        onNodeWithText("Soon").performTouchInput { longClick() }
        waitForIdle()
        onAllNodesWithText("Save offline").assertCountEquals(0)
    }
}
