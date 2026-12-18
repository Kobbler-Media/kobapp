package dev.kobbler.app.ui.detail

import dev.kobbler.app.data.FileCopy
import kotlin.test.Test
import kotlin.test.assertEquals

class CopyLineTest {

    @Test
    fun aCopyReadsAsReleaseQualityAndSize() {
        listOf(
            FileCopy("Blah.S01E02.1080p.WEB-DL", "1080p WEB-DL", 2_100_000_000) to "Blah.S01E02.1080p.WEB-DL · 1080p WEB-DL · 2.1 GB",
            FileCopy("Blah - S01E02.mkv", "720p", null) to "Blah - S01E02.mkv · 720p",
            FileCopy("Blah - S01E02.mkv", null, 350_000_000) to "Blah - S01E02.mkv · 350 MB",
        ).forEach { (copy, want) -> assertEquals(want, copy.line()) }
    }
}
