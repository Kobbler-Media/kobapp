package dev.kobbler.app.platform.dlna

import io.ktor.client.HttpClient
import kotlin.math.roundToInt

/** A renderer's own volume. Its range is its business to declare, but 0 to 100 is what they use. */
internal class RenderingControl(private val http: HttpClient, private val endpoint: ServiceEndpoint) {
    private val master = listOf("InstanceID" to "0", "Channel" to "Master")

    suspend fun volume(): Float? =
        http.soap(endpoint, "GetVolume", master)["CurrentVolume"]?.trim()?.toIntOrNull()?.let { it.coerceIn(0, 100) / 100f }

    suspend fun setVolume(level: Float) {
        http.soap(endpoint, "SetVolume", master + ("DesiredVolume" to (level.coerceIn(0f, 1f) * 100).roundToInt().toString()))
    }
}
