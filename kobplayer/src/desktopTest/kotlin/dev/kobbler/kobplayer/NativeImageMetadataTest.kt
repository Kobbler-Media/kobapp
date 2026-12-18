package dev.kobbler.kobplayer

import java.io.File
import java.lang.foreign.AddressLayout
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.MemoryLayout
import java.lang.foreign.ValueLayout
import kotlin.test.Test
import kotlin.test.assertTrue

/** A native image refuses any libVLC or libmpv call or callback whose shape its metadata does not list. */
class NativeImageMetadataTest {

    @Test
    fun everyCallShapeTheBindingMakesIsListedForNativeImage() {
        val log = File.createTempFile("vlc", ".log")
        withPlayer(PlayerConfig(hardwareAcceleration = false)) { player ->
            val instance = LibVlc.new(emptyList())
            VlcLogFile(instance, log.path).close()
            LibVlc.release(instance)
            player.load(MediaSource.Url(resourceUrl("red_176x100_chapters.mkv")))
            player.currentMs.await("under way") { it > 300 }
        }
        log.delete()
        withMpvPlayer { player ->
            player.load(MediaSource.Url(resourceUrl("red_176x100_chapters.mkv")))
            player.currentMs.await("mpv under way") { it > 300 }
            awaitFrame(player.video!!)
        }

        val metadata = javaClass.getResource("/META-INF/native-image/dev.kobbler/kobplayer/reachability-metadata.json")!!.readText()
        assertListed(metadata.substringAfter("\"downcalls\"").substringBefore("\"upcalls\""), "downcalls", downcallShapes)
        assertListed(metadata.substringAfter("\"upcalls\""), "upcalls", upcallShapes)
    }

    private fun assertListed(section: String, kind: String, made: Set<FunctionDescriptor>) {
        val listed = shape.findAll(section).map { match ->
            match.groupValues[1] to quoted.findAll(match.groupValues[2]).map { it.groupValues[1] }.toList()
        }.toSet()
        val missing = made.map { it.returnLayout().map(::jsonType).orElse("void") to it.argumentLayouts().map(::jsonType) }
            .filterNot { it in listed }
        assertTrue(missing.isEmpty(), "$kind missing from reachability-metadata.json: $missing")
    }

    private val shape = Regex("""\{\s*"returnType":\s*"([^"]+)",\s*"parameterTypes":\s*\[([^\]]*)]\s*}""")
    private val quoted = Regex(""""([^"]+)"""")

    private fun jsonType(layout: MemoryLayout): String = when {
        layout is AddressLayout -> "void*"
        layout is ValueLayout -> "j" + layout.carrier().name
        else -> error("no native-image name for $layout")
    }
}
