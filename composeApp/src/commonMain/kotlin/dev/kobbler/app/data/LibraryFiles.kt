package dev.kobbler.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class LibraryMedia(internal val wire: String) { Movie("movie"), Episode("tv_episode"), Book("book") }

data class LibraryFile(val id: String, val name: String, val kind: String?, val sizeBytes: Long?)

@Serializable
internal data class VideoFileDto(
    val id: String,
    @SerialName("file_path") val filePath: String,
    @SerialName("file_size") val fileSize: Long? = null,
    val format: String? = null,
    // A flattened string for movies, the parsed release object for episodes.
    val quality: JsonElement? = null,
) {
    fun toModel() = LibraryFile(id, filePath.substringAfterLast('/'), qualityLabel() ?: format?.uppercase(), fileSize)

    private fun qualityLabel(): String? = when (quality) {
        is JsonPrimitive -> quality.contentOrNull
        is JsonObject -> quality["resolution"]?.jsonPrimitive?.contentOrNull
        else -> null
    }
}

@Serializable
internal data class BookFilesDto(val files: List<BookFileDto> = emptyList())

@Serializable
internal data class BookFileDto(
    val id: String,
    val filename: String,
    val format: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
) {
    fun toModel() = LibraryFile(id, filename, format?.uppercase(), sizeBytes)
}
