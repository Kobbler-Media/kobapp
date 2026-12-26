package dev.kobbler.kobplayer

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** Serves [file] as kobbler's server does a disc image: whole or by range, on kept-alive connections. */
internal class RangeServer(private val file: File) : AutoCloseable {

    private val threads = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = threads
        createContext("/") { exchange ->
            val size = file.length()
            val range = exchange.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.split('-')
            val from = range?.getOrNull(0)?.toLongOrNull() ?: 0
            val to = range?.getOrNull(1)?.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1)
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            if (range != null) exchange.responseHeaders.add("Content-Range", "bytes $from-$to/$size")
            exchange.sendResponseHeaders(if (range != null) 206 else 200, to - from + 1)
            runCatching { exchange.responseBody.use { copy(from, to, it) } }
        }
        start()
    }

    val url = "http://127.0.0.1:${server.address.port}/${file.name}"

    private fun copy(from: Long, to: Long, body: java.io.OutputStream) = RandomAccessFile(file, "r").use { input ->
        input.seek(from)
        val buffer = ByteArray(64 * 1024)
        var left = to - from + 1
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (n < 0) break
            body.write(buffer, 0, n)
            left -= n
        }
    }

    override fun close() {
        server.stop(0)
        threads.shutdownNow()
    }
}
