package dev.kobbler.app.data.contract

private val MethodCall = Regex("""(?:^|[.:\s(])(get|post|put|patch|delete)\(""")
private val Nest = Regex("""\.nest\(\s*"([^"]+)"""")
private val StrConst = Regex("""const\s+(\w+)\s*:\s*&(?:'static\s+)?str\s*=\s*"([^"]+)"""")
private val PathArg = Regex("""^\s*(?:"([^"]+)"|([\w:]+)\s*,)""")
private val RustParam = Regex("""\{[^}]+\}""")

const val PARAM = "{}"

fun normalisedPath(path: String): List<String> = path.substringBefore('?').trim('/').split('/')

class BackendRoute(val method: String, val path: String) {
    private val segments = normalisedPath(path)

    fun matches(method: String, app: List<String>): Boolean {
        if (method != this.method && !(method == "HEAD" && this.method == "GET")) return false
        segments.forEachIndexed { i, segment ->
            if (segment.startsWith("{*")) return app.size > i
            val other = app.getOrNull(i) ?: return false
            if (!segmentMatches(segment, other)) return false
        }
        return app.size == segments.size
    }

    private fun segmentMatches(backend: String, app: String): Boolean = when {
        backend == app || app == PARAM -> true
        PARAM in app -> '{' in backend || wildcard(app, Regex.escape(PARAM)).matches(backend)
        else -> wildcard(backend, RustParam.pattern).matches(app)
    }

    private fun wildcard(segment: String, param: String) =
        Regex(segment.split(Regex(param)).joinToString("[^/]+") { Regex.escape(it) })
}

fun backendRoutes(sources: List<String>): List<BackendRoute> {
    val code = sources.map { src -> src.lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n") }
    val consts = code.flatMap { StrConst.findAll(it).map { m -> m.groupValues[1] to m.groupValues[2] } }.toMap()
    val prefixes = listOf("") + code.flatMap { src -> Nest.findAll(src).map { it.groupValues[1] } }
    return code.flatMap { src -> routeCalls(src) }.flatMap { body ->
        val arg = PathArg.find(body) ?: return@flatMap emptyList()
        val path = arg.groupValues[1].ifEmpty { consts[arg.groupValues[2].substringAfterLast("::")] }
            ?: return@flatMap emptyList()
        val bases = if (path.startsWith("/api/") || path == "/health") listOf("") else prefixes
        val methods = MethodCall.findAll(body).map { it.groupValues[1].uppercase() }.toList()
        bases.flatMap { base -> methods.map { BackendRoute(it, base + path) } }
    }
}

private fun routeCalls(src: String): Sequence<String> = sequence {
    var at = src.indexOf(".route(")
    while (at >= 0) {
        val open = at + ".route".length
        var depth = 0
        var end = open
        while (end < src.length) {
            if (src[end] == '(') depth++ else if (src[end] == ')' && --depth == 0) break
            end++
        }
        yield(src.substring(open + 1, end))
        at = src.indexOf(".route(", end)
    }
}
