package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class LibraryMedia(internal val wire: String) { Movie("movie"), Episode("tv_episode"), Book("book"), Audiobook("audiobook") }

data class LibraryFile(
    val id: String,
    val name: String,
    val kind: String?,
    val sizeBytes: Long?,
    val media: LibraryMedia,
    val releaseTitle: String? = null,
)

@Serializable
internal data class VideoFileDto(
    val id: String,
    @SerialName("file_path") val filePath: String,
    @SerialName("file_size") val fileSize: Long? = null,
    val format: String? = null,
    // A flattened string for movies, the parsed release object for episodes.
    val quality: JsonElement? = null,
    @SerialName("release_title") val releaseTitle: String? = null,
) {
    fun toModel(media: LibraryMedia) = LibraryFile(
        id, filePath.substringAfterLast('/'), listOfNotNull(qualityLabel(), format?.uppercase()).joinToString(" · ").ifEmpty { null }, fileSize, media,
        releaseTitle?.trim()?.ifEmpty { null },
    )

    private fun qualityLabel(): String? = when (quality) {
        is JsonPrimitive -> quality.contentOrNull
        is JsonObject -> listOf("resolution", "source", "codec")
            .mapNotNull { (quality[it] as? JsonPrimitive)?.contentOrNull?.ifEmpty { null } }
            .joinToString(" ").ifEmpty { null }
        else -> null
    }
}

@Serializable
internal data class BookFilesDto(
    val files: List<BookFileDto> = emptyList(),
    @SerialName("audio_files") val audioFiles: List<AudioFileRefDto> = emptyList(),
    @SerialName("audio_summary") val audioSummary: AudioSummaryDto? = null,
) {
    // The audiobook is one entry, not a track each: the server replaces every track of the release.
    fun toModels(): List<LibraryFile> = files.map { it.toModel() } + listOfNotNull(
        audioFiles.firstOrNull()?.let { first ->
            val count = audioSummary?.count ?: audioFiles.size
            val format = audioSummary?.format?.uppercase()?.let { "$it " }.orEmpty()
            LibraryFile(first.id, "Audiobook", "$count ${format}file${if (count == 1) "" else "s"}", audioSummary?.totalSize, LibraryMedia.Audiobook)
        },
    )
}

@Serializable
internal data class AudioFileRefDto(val id: String)

@Serializable
internal data class AudioSummaryDto(
    val count: Int,
    val format: String? = null,
    @SerialName("total_size") val totalSize: Long? = null,
)

@Serializable
internal data class BookFileDto(
    val id: String,
    val filename: String,
    val format: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
) {
    fun toModel() = LibraryFile(id, filename, format?.uppercase(), sizeBytes, LibraryMedia.Book)
}
