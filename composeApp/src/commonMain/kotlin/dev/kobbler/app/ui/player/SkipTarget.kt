package dev.kobbler.app.ui.player

import dev.kobbler.app.data.KobblerApi
import dev.kobbler.app.data.SkipSegment

private val EpisodeKinds = listOf("intro", "recap", "credits", "post_credits_scene")
private val FilmKinds = listOf("credits", "post_credits_scene")

/** Where the skip points of what is playing are kept: on its file, or on a Live TV recording as ad breaks. */
internal sealed interface SkipTarget {
    val kinds: List<String>
    suspend fun load(): List<SkipPart>
    /** What the player should now skip by, or null when nothing had changed. */
    suspend fun save(before: List<SkipPart>, after: List<SkipPart>): List<SkipSegment>?

    class OfFile(private val api: KobblerApi, private val movie: Boolean, private val fileId: String, private val segments: List<SkipSegment>) : SkipTarget {
        override val kinds = if (movie) FilmKinds else EpisodeKinds

        override suspend fun load() = segments.filter { it.segmentType in kinds }.sortedBy { it.startSeconds }
            .mapIndexed { i, it -> SkipPart(i, it.segmentType, it.startSeconds, it.endSeconds) }

        override suspend fun save(before: List<SkipPart>, after: List<SkipPart>): List<SkipSegment>? {
            val (types, parts) = changedKinds(before, after) ?: return null
            val saved = api.setSkipSegments(movie, fileId, types, parts)
            return (segments.filter { it.segmentType !in types } + saved.filter { it.segmentType in types }).sortedBy { it.startSeconds }
        }
    }

    class OfRecording(private val api: KobblerApi, private val recordingId: String) : SkipTarget {
        override val kinds = listOf("ad_break")

        override suspend fun load() = api.getAdBreaks(recordingId).sortedBy { it.startSeconds }
            .mapIndexed { i, it -> SkipPart(i, "ad_break", it.startSeconds, it.endSeconds, it.id) }

        override suspend fun save(before: List<SkipPart>, after: List<SkipPart>): List<SkipSegment>? {
            val changes = adBreakChanges(before, after)
            if (!changes.any) return null
            // The server refuses overlaps, so room is made before anything moves into it.
            for (id in changes.remove) api.deleteAdBreak(recordingId, id)
            for (part in changes.update) api.moveAdBreak(recordingId, part.id.orEmpty(), part.start, part.end)
            for (part in changes.add) api.addAdBreak(recordingId, part.start, part.end)
            return api.getAdBreaks(recordingId).map { SkipSegment("ad_break", it.startSeconds, it.endSeconds, source = it.method.orEmpty()) }
        }
    }
}

/** Null when there is nothing here to edit, or it is not this viewer's to change. */
internal fun GlobalPlayerState.skipTarget(api: KobblerApi): SkipTarget? {
    if (!api.canWant) return null
    recordingId?.let { return SkipTarget.OfRecording(api, it) }
    val file = fileId ?: return null
    return when (mediaType) {
        "movie" -> if (discStart == null) SkipTarget.OfFile(api, movie = true, file, skipSegments) else null
        "episode" -> SkipTarget.OfFile(api, movie = false, file, skipSegments)
        else -> null
    }
}
