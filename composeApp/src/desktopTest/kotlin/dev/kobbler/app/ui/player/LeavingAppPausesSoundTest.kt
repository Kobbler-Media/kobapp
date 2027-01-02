package dev.kobbler.app.ui.player

import androidx.compose.ui.test.ExperimentalTestApi
import dev.kobbler.app.data.AppForeground
import dev.kobbler.app.platform.FormFactor
import dev.kobbler.app.platform.Settings
import dev.kobbler.app.runUiTest
import dev.kobbler.kobplayer.PlayerEngine
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LeavingAppPausesSoundTest {

    private data class Case(
        val name: String,
        val formFactor: FormFactor = FormFactor.TV,
        val keepPlaying: String? = null,
        val walkedAway: Boolean = true,
        val hidden: Boolean = true,
        val startsAfterLeaving: Boolean = false,
        val playsOn: Boolean,
    )

    private val stored = Settings.getString(KEY_PICTURE_IN_PICTURE)

    @AfterTest
    fun restore() {
        store(stored)
        AppForeground.set(true)
        AppForeground.setWalkedAway(false)
    }

    private fun store(value: String?) =
        if (value == null) Settings.remove(KEY_PICTURE_IN_PICTURE) else Settings.putString(KEY_PICTURE_IN_PICTURE, value)

    @Test
    fun `an audiobook on a tv stops once the viewer has left`() {
        val cases = listOf(
            Case("home", playsOn = false),
            Case("home while it opens", startsAfterLeaving = true, playsOn = false),
            Case("home, set to keep playing", keepPlaying = "true", playsOn = true),
            Case("screensaver", walkedAway = false, playsOn = true),
            Case("a dialog over the app", hidden = false, playsOn = true),
            Case("phone", formFactor = FormFactor.Phone, keepPlaying = "false", playsOn = true),
        )
        assertEquals(cases.associate { it.name to it.playsOn }, cases.associate { it.name to playingAfter(it) })
    }

    private fun playingAfter(case: Case): Boolean {
        store(case.keepPlaying)
        AppForeground.set(true)
        AppForeground.setWalkedAway(false)
        val player = FakePlayer()
        runUiTest {
            val audio = SharedAudioPlayer(PlayerEngine.Vlc) { player }
            setContent { AudioManners(video = null, audio, case.formFactor) }
            runOnUiThread { audio.get().also { if (!case.startsAfterLeaving) it.play() } }
            waitForIdle()
            runOnUiThread {
                AppForeground.setWalkedAway(case.walkedAway)
                AppForeground.set(!case.hidden)
                if (case.startsAfterLeaving) player.play()
            }
            waitForIdle()
        }
        return player.isPlaying.value
    }
}
