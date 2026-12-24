package dev.kobbler.app.ui.dashboard.livetv

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.kobbler.app.data.KobblerApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Which programmes are set to record, ahead of the guide's own answer until it is fetched again. */
@Stable
internal class GuideRecordings(private val api: KobblerApi, private val scope: CoroutineScope, private val onChanged: () -> Unit) {
    private val changed = mutableStateMapOf<String, String?>()
    private var busy by mutableStateOf<String?>(null)
    var problem by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun isSet(show: GuideShow): Boolean = recordingOf(show) != null

    fun isBusy(show: GuideShow): Boolean = busy == show.id

    fun toggle(show: GuideShow) {
        if (busy != null) return
        busy = show.id
        problem = null
        val recording = recordingOf(show)
        scope.launch {
            runCatching {
                when {
                    recording == null -> changed[show.id] = api.recordLiveGuideEntry(show.id).id
                    // A capture already running has to be stopped; one yet to start is dropped.
                    show.recording -> api.stopLiveRecording(recording).also { changed[show.id] = null }
                    else -> api.deleteLiveRecording(recording).also { changed[show.id] = null }
                }
            }.onSuccess { onChanged() }.onFailure {
                problem = show.id to if (recording == null) "Couldn't set this to record." else "Couldn't cancel the recording."
            }
            busy = null
        }
    }

    private fun recordingOf(show: GuideShow): String? = if (show.id in changed) changed[show.id] else show.recordingId
}
