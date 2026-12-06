package dev.kobbler.kobplayer

import java.io.File

/** What the whole process has spent so far: CPU, and busy time on each engine of the GPUs it uses. */
internal class ProcessSample(val wallNs: Long, val cpuNs: Long, val engineNs: Map<String, Long>) {

    companion object {
        // USER_HZ, which /proc reports CPU time in; 100 on every Linux this runs on.
        private const val TicksPerSecond = 100L

        fun now(): ProcessSample {
            // Fields after the parenthesised command: state is the 3rd field, utime the 14th.
            val fields = File("/proc/self/stat").readText().substringAfterLast(") ").split(' ')
            val ticks = fields[11].toLong() + fields[12].toLong()
            return ProcessSample(System.nanoTime(), ticks * 1_000_000_000 / TicksPerSecond, gpuEngines())
        }

        // Every open DRM fd reports its client's engine time; fds of one client repeat it.
        private fun gpuEngines(): Map<String, Long> {
            val clients = HashMap<String, Map<String, Long>>()
            File("/proc/self/fdinfo").listFiles()?.forEach { fd ->
                val lines = runCatching { fd.readLines() }.getOrNull() ?: return@forEach
                val client = lines.firstOrNull { it.startsWith("drm-client-id:") }?.substringAfter(':')?.trim() ?: return@forEach
                val driver = lines.firstOrNull { it.startsWith("drm-driver:") }?.substringAfter(':')?.trim().orEmpty()
                clients["$driver/$client"] = lines
                    .filter { it.startsWith("drm-engine-") && it.endsWith(" ns") && !it.startsWith("drm-engine-capacity") }
                    .associate { "$driver " + it.substringAfter("drm-engine-").substringBefore(':') to it.substringAfter(':').removeSuffix(" ns").trim().toLong() }
            }
            return clients.values.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        }
    }
}

internal fun busyPercent(before: ProcessSample, after: ProcessSample): Map<String, Double> {
    val wall = (after.wallNs - before.wallNs).toDouble()
    return after.engineNs.mapValues { (engine, ns) -> 100.0 * (ns - (before.engineNs[engine] ?: 0)) / wall }
}

internal fun cpuPercent(before: ProcessSample, after: ProcessSample) =
    100.0 * (after.cpuNs - before.cpuNs) / (after.wallNs - before.wallNs)

/** Which modules VLC decoded and drew with, and how often it gave up on a late picture. */
internal class VlcPath(log: File) {
    private val text = log.takeIf(File::exists)?.readText().orEmpty()

    private fun used(kind: String) = Regex("""using $kind module "([^"]+)"""").findAll(text).map { it.groupValues[1] }.distinct().joinToString(",").ifEmpty { "-" }

    val decoderDevice = used("decoder device")
    val videoDecoder = used("video decoder")
    val interop = used("glinterop")
    val hwaccel = Regex("""trying format (\w+)""").findAll(text).map { it.groupValues[1] }.distinct().joinToString(",").ifEmpty { "-" }
    val tooLate = text.lineSequence().count { "picture is too late to be displayed" in it }
    val deinterlace = Regex("""using (?:video filter|opengl filter) module "([^"]*deinterlace[^"]*|[^"]*yadif[^"]*|[^"]*vaapi[^"]*)"""").findAll(text).map { it.groupValues[1] }.distinct().joinToString(",").ifEmpty { "-" }
}

internal fun List<Long>.gapsMs(): List<Double> = zipWithNext { a, b -> (b - a) / 1e6 }

internal fun List<Double>.percentile(p: Double): Double = if (isEmpty()) Double.NaN else sorted()[((size - 1) * p).toInt()]
