package dev.kobbler.app.ui.dashboard.livetv

import dev.kobbler.app.data.LiveChannel
import dev.kobbler.app.data.LiveGuideEntry
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal val T0 = Instant.parse("2026-12-24T09:00:00Z")

internal fun show(title: String, from: Int, to: Int, id: String = "$title@$from", image: String? = null) = GuideShow(
    id = id, title = title, start = T0 + from.minutes, end = T0 + to.minutes, imageUrl = image,
)

internal fun channel(id: String) = LiveChannel(
    id = id, name = "Channel $id", lcn = null, callsign = null, logoUrl = null, network = null, region = null, kind = null,
    hd = false, enabled = true, favourite = false, muxLabel = null, typeLabel = null, hasGuide = true, guideEntryCount = 0,
    videoCodec = null, audioCodec = null, signalQuality = null,
)

internal fun entry(id: String, title: String, from: Int, to: Int) = LiveGuideEntry(
    id = id, channelId = "c", startTime = (T0 + from.minutes).toString(), endTime = (T0 + to.minutes).toString(), title = title,
    episodeNumber = null, episodeTitle = null, synopsis = null, genres = emptyList(), imageUrl = null, posterUrl = null,
    isFirst = false, episodeKey = null, durationSeconds = (to - from) * 60L, progressPct = null, recordingId = null,
    recordingStatus = null, repeatCount = 0,
)
