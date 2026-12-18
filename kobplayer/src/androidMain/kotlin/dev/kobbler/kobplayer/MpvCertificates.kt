package dev.kobbler.kobplayer

import android.content.Context
import java.io.File

// The updatable Conscrypt store (Android 14+) first, then the system image's.
private val systemCaDirs = listOf("/apex/com.android.conscrypt/cacerts", "/system/etc/security/cacerts")

/**
 * The system's trusted CAs as one PEM file for FFmpeg's TLS, which verifies servers and reads
 * only a CA file. Rebuilt once per process, so a CA the system adds or distrusts follows.
 */
internal fun mpvCaFile(context: Context): File = caFile ?: synchronized(systemCaDirs) {
    caFile ?: File(context.cacheDir, "mpv-cacert.pem").also { out ->
        val dir = systemCaDirs.map(::File).firstOrNull { it.isDirectory }
        out.writeText(dir?.listFiles().orEmpty().sortedBy { it.name }.joinToString("\n") { it.readText() })
        caFile = out
    }
}

@Volatile private var caFile: File? = null
