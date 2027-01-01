package dev.kobbler.app.ui.player

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import dev.kobbler.app.platform.Settings
import dev.kobbler.app.ui.reader.PageSpreadSide.Auto
import dev.kobbler.kobplayer.AspectRatio
import dev.kobbler.kobplayer.Player
import dev.kobbler.kobplayer.ui.PictureShape
import kotlin.math.abs
import kotlinx.coroutines.flow.first

private const val AspectBucketKeyPrefix = "aspect_ratio:"
private const val AutoChoice = "AUTO"

// A picture this close to the screen's own shape loses a sliver to fill it, not a scene.
private const val AutoFillTolerance = 0.15f

internal fun autoRatio(pictureWidth: Int, pictureHeight: Int, screenWidth: Int, screenHeight: Int): AspectRatio {
    if (pictureWidth <= 0 || pictureHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return AspectRatio.FIT
    val picture = pictureWidth.toFloat() / pictureHeight
    val screen = screenWidth.toFloat() / screenHeight
    return if (abs(picture - screen) / screen <= AutoFillTolerance) AspectRatio.CROP else AspectRatio.FIT
}

@Immutable
internal class PictureShaping(val shape: PictureShape, val onShape: (PictureShape) -> Unit)

/**
 * The shape the viewer picked for pictures like this one, put on every stream that has it.
 *
 * Keyed on the stream and its shape, not on the title: one live session plays the tuner's
 * broadcast and, behind the live edge, the server's transcode of it, and the two are not the same
 * geometry. Keying this per title left a choice made about the broadcast applied to a stream that
 * had never been asked about.
 */
@Composable
internal fun rememberPictureShaping(state: GlobalPlayerState, player: Player): PictureShaping {
    val ratio by player.aspectRatio.collectAsState()
    val videoSize by player.videoSize.collectAsState()
    val screen = LocalWindowInfo.current.containerSize
    var auto by remember { mutableStateOf(false) }
    var appliedFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pickedFor by remember { mutableStateOf<String?>(null) }

    fun size(): Pair<Int, Int>? {
        val w = state.videoWidth ?: player.videoSize.value.first.takeIf { it > 0 } ?: return null
        val h = state.videoHeight ?: player.videoSize.value.second.takeIf { it > 0 } ?: return null
        return w to h
    }
    fun apply(shape: PictureShape) {
        auto = shape == PictureShape.Auto
        val wanted = when (shape) {
            PictureShape.Auto -> size()?.let { (w, h) ->
                val area = state.picture
                autoRatio((w * (area?.width ?: 1.0).toDouble()).toInt(), (h * (area?.height ?: 1.0).toDouble()).toInt(), screen.width, screen.height)
            } ?: AspectRatio.FIT
            PictureShape.Fit -> AspectRatio.FIT
            PictureShape.Fill -> AspectRatio.CROP
            PictureShape.Stretch -> AspectRatio.STRETCH
        }
        if (wanted != player.aspectRatio.value) player.setAspectRatio(wanted)
    }

    LaunchedEffect(state.lastStreamUrl, state.videoWidth, state.videoHeight, state.picture, videoSize) {
        val source = state.lastStreamUrl ?: return@LaunchedEffect
        val (w, h) = size() ?: return@LaunchedEffect
        val bucket = aspectBucket(w, h, state.picture) ?: return@LaunchedEffect
        val previous = appliedFor
        appliedFor = source to bucket
        // A new stream of the same shape keeps whatever is set — including a choice the
        // viewer made by hand this session, which is deliberately not written down. Bars are
        // measured while the stream plays, and a choice made before then stands too.
        val keeps = previous?.second == bucket || previous?.first == source && pickedFor == source
        if (!keeps) apply(savedShape(bucket)) else if (auto) apply(PictureShape.Auto)
    }

    return PictureShaping(if (auto) PictureShape.Auto else ratio.asShape()) { shape ->
        apply(shape)
        pickedFor = state.lastStreamUrl
        if (shape == PictureShape.Stretch) return@PictureShaping
        val bucket = size()?.let { (w, h) -> aspectBucket(w, h, state.picture) } ?: return@PictureShaping
        Settings.putString(AspectBucketKeyPrefix + bucket, if (shape == PictureShape.Auto) AutoChoice else player.aspectRatio.value.name)
    }
}

private fun savedShape(bucket: String): PictureShape {
    val saved = Settings.getString(AspectBucketKeyPrefix + bucket) ?: return PictureShape.Fit
    if (saved == AutoChoice) return PictureShape.Auto
    return AspectRatio.entries.firstOrNull { it.name == saved }?.asShape() ?: PictureShape.Fit
}

private fun AspectRatio.asShape() = when (this) {
    AspectRatio.FIT -> PictureShape.Fit
    AspectRatio.CROP -> PictureShape.Fill
    AspectRatio.STRETCH -> PictureShape.Stretch
}
