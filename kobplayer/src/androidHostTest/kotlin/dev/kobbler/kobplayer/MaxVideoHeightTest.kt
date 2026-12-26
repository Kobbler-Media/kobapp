package dev.kobbler.kobplayer

import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaxVideoHeightTest {

    @After
    fun forget() = ShadowMediaCodecList.reset()

    private fun decoder(level: Int, hardware: Boolean) = ShadowMediaCodecList.addCodec(
        MediaCodecInfoBuilder.newBuilder()
            .setName(if (hardware) "c2.vendor.hevc.decoder" else "c2.android.hevc.decoder")
            .setIsHardwareAccelerated(hardware)
            .setIsSoftwareOnly(!hardware)
            .setCapabilities(
                MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder()
                    .setMediaFormat(MediaFormat().apply { setString(MediaFormat.KEY_MIME, MediaFormat.MIMETYPE_VIDEO_HEVC) })
                    .setProfileLevels(arrayOf(CodecProfileLevel().apply {
                        profile = CodecProfileLevel.HEVCProfileMain10
                        this.level = level
                    }))
                    .setColorFormats(intArrayOf(CodecCapabilities.COLOR_FormatYUV420Flexible))
                    .build(),
            )
            .build(),
    )

    @Test
    fun aHardwareDecoderFor4kTakesAnyPicture() {
        decoder(CodecProfileLevel.HEVCMainTierLevel51, hardware = true)
        assertEquals(null, deviceMaxVideoHeight())
    }

    @Test
    fun aHardwareDecoderFor1080pStopsThere() {
        decoder(CodecProfileLevel.HEVCMainTierLevel41, hardware = true)
        assertEquals(1080, deviceMaxVideoHeight())
    }

    @Test
    fun aSoftwareDecoderFor4kDoesNotCount() {
        decoder(CodecProfileLevel.HEVCMainTierLevel41, hardware = true)
        decoder(CodecProfileLevel.HEVCMainTierLevel51, hardware = false)
        assertEquals(1080, deviceMaxVideoHeight())
    }
}
