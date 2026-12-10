package dev.kobbler.app.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.kobbler.app.data.Episode
import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.Season
import dev.kobbler.app.data.TvShow
import dev.kobbler.app.offline.JvmOfflineFs
import dev.kobbler.app.offline.OfflineEngine
import dev.kobbler.app.offline.OfflineItem
import dev.kobbler.app.offline.OfflineKind
import dev.kobbler.app.offline.OfflineStore
import dev.kobbler.app.offline.Reachability
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.runUiTest
import dev.kobbler.app.theme.KobappTheme
import dev.kobbler.app.ui.offline.LocalOfflineEngine
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A season the server only streams is saved from its streams, from the season's menu. */
@OptIn(ExperimentalTestApi::class)
class SeasonSaveStreamedTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val root = Files.createTempDirectory("offline").toFile()
    private val engine = OfflineEngine(OfflineStore(JvmOfflineFs(root), scope), Reachability(scope), scope, startProxy = { null })
    private val season = Season(
        number = 1,
        id = "se1",
        episodes = listOf(
            Episode(id = "e1", number = 1, title = "Streamed"),
            Episode(id = "e2", number = 2, title = "Soon", airDate = LocalDate(2999, 1, 1)),
        ),
    )
    private val show = TvShow(id = "s1", title = "Show", year = 2020, posterUrl = "", seasons = listOf(season))

    @AfterTest
    fun tearDown() {
        scope.cancel()
        root.deleteRecursively()
    }

    private fun menu(canStream: Boolean, test: ComposeUiTest.() -> Unit) = runUiTest {
        val api = KobblerApi(HttpClient(), "http://127.0.0.1:9", "token").also { it.canStream = canStream }
        setContent {
            CompositionLocalProvider(LocalOfflineEngine provides engine) {
                KobappTheme(formFactor = FormFactor.Phone) {
                    val toast = remember { ToastState() }
                    Column {
                        seasonMenu(show, season, api, mutableStateMapOf(), mutableStateMapOf(), toast, KobappTheme.colors.textHi)?.invoke(this) {}
                    }
                }
            }
        }
        waitForIdle()
        test()
    }

    private fun saved(id: String) = engine.store.item(OfflineItem.keyOf(OfflineKind.Episode, id))

    @Test
    fun savingAStreamedSeasonQueuesWhatHasAiredFromItsStream() = menu(canStream = true) {
        onNodeWithText("Save season 1 offline").performClick()
        waitForIdle()
        assertEquals(true, saved("e1")?.streamed)
        assertEquals(null, saved("e2"))
    }

    @Test
    fun withoutStreamingASeasonWithNoFilesHasNothingToSave() = menu(canStream = false) {
        onAllNodesWithText("Save season 1 offline").assertCountEquals(0)
    }
}
