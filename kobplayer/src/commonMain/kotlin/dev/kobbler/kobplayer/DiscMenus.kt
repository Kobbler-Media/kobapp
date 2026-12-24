package dev.kobbler.kobplayer

/** Where a disc playing with its own menus stands; [None] for everything else. */
enum class DiscMenu { None, Hidden, Showing }

enum class DiscKey { Up, Down, Left, Right, Select, PopupMenu, TopMenu }

/** Whether [engine] runs a disc's menus here ([DiscStart.Menus]); mpv only plays a disc's titles. */
fun playsDiscMenus(engine: PlayerEngine): Boolean =
    engine == PlayerEngine.Vlc && "bluray" in deviceDiscFormats(engine)

private const val PastEndMs = 2_000L

// A disc title without video runs on libVLC's own clock, the machine's uptime, and a title that
// has not said its length has no place to report either.
internal fun discTimeMs(reportedMs: Long, lengthMs: Long): Long? =
    reportedMs.takeIf { lengthMs > 0 && it in 0..lengthMs + PastEndMs }

/**
 * Hands the disc a mouse at [x], [y] of a [width] by [height] container the picture is laid out in,
 * as VideoSurface does with the same [crop]. Off the picture there is nothing to point at.
 */
fun Player.pointDiscAt(x: Float, y: Float, width: Int, height: Int, crop: PictureCrop?, press: Boolean) {
    val (videoWidth, videoHeight) = videoSize.value
    val frame = videoFrameRect(aspectRatio.value, videoWidth, videoHeight, width, height, crop)
    if (frame.width <= 0 || frame.height <= 0) return
    val onPicture = (x - frame.left) / frame.width to (y - frame.top) / frame.height
    if (onPicture.first !in 0f..1f || onPicture.second !in 0f..1f) return
    pointDisc(onPicture.first, onPicture.second, press)
}

/** Where a point of the whole picture falls in a window of this size showing [part] of it. */
internal fun windowPoint(x: Float, y: Float, width: Int, height: Int, part: PictureCrop): Pair<Int, Int> =
    ((x - part.x) / part.width * width).toInt() to ((y - part.y) / part.height * height).toInt()
