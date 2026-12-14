package dev.kobbler.app.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals

class ByteSizeTest {
    @Test
    fun sizes() = listOf(
        24_000_000L to "24 MB",
        1_500_000_000L to "1.5 GB",
        300L to "1 KB",
    ).forEach { (bytes, text) -> assertEquals(text, formatBytes(bytes), "$bytes") }
}
