package dev.kobbler.kobplayer

import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertTrue

/** Blu-ray titles open without menus, at the playlist asked for. */
class DesktopDiscTest {

    private val scratch = createTempDirectory("kobplayer-disc").toFile().apply { deleteOnExit() }

    private fun resource(name: String) = File(object {}.javaClass.getResource("/$name")!!.toURI())

    @Test
    fun `a disc image plays its film`() = withPlayer { player ->
        val iso = File(scratch, "main.iso")
        GZIPInputStream(resource("bluray_main.iso.gz").inputStream()).use { input -> iso.outputStream().use { input.copyTo(it) } }
        player.load(MediaSource.Url(iso.toURI().toString(), disc = DiscStart.Title(800)))
        player.durationMs.await("the film's length") { it > 0 }
        assertTrue(player.durationMs.value in 180_000..182_000, "duration ${player.durationMs.value}")
        player.currentMs.await("under way") { it > 300 }
    }

    // libbluray alone starts on the longest title; a shorter one has to be named.
    @Test
    fun `a named playlist opens instead of the longest`() = withPlayer { player ->
        ProcessBuilder("tar", "xzf", resource("bluray_folder.tar.gz").path, "-C", scratch.path).inheritIO().start().waitFor()
        val disc = scratch.walk().first { it.name == "BDMV" }.parentFile
        player.load(MediaSource.Url("bluray://${disc.path}", disc = DiscStart.Title(250)))
        player.durationMs.await("the extra's length") { it > 0 }
        assertTrue(player.durationMs.value in 60_000..62_000, "duration ${player.durationMs.value}")
    }
}
