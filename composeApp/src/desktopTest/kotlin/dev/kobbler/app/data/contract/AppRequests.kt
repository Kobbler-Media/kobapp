package dev.kobbler.app.data.contract

data class AppRequest(val method: String, val path: String, val file: String, val line: Int)

const val UNRESOLVED = "?"

private const val HOLE = '\u0000'

private val Verbs = mapOf(
    "get" to "GET", "prepareGet" to "GET", "sseFrames" to "GET", "head" to "HEAD",
    "post" to "POST", "preparePost" to "POST", "put" to "PUT", "patch" to "PATCH", "delete" to "DELETE",
)
private val VerbNames = Verbs.keys.joinToString("|")
private val PathStart = Regex("""/api/|/health(?![\w-])""")
private val Assigned = Regex("""\b(?:val|var)\s+(\w+)\s*=""")
private val BuiltString = Regex("""\b(?:val|var)\s+(\w+)\s*=\s*buildString\b""")
private val FunctionHead = Regex("""\bfun\b""")
private val Declaration = Regex("""^([ \t]*)(?:\w+\s+)*fun\s""", RegexOption.MULTILINE)

private class Open(val char: Char, val callee: String, val head: String)

private class Literal(val text: String, val start: Int, val end: Int, val opens: List<Open>)

fun appRequests(sources: Map<String, String>): List<AppRequest> = sources.flatMap { (file, src) ->
    literals(src).flatMap { lit ->
        val path = requestPath(lit, src) ?: return@flatMap emptyList()
        val line = src.substring(0, lit.start).count { it == '\n' } + 1
        methods(lit, src, absolute = lit.text[0] == HOLE).ifEmpty { setOf(UNRESOLVED) }
            .map { AppRequest(it, path, file, line) }
    }
}

private fun requestPath(lit: Literal, src: String): String? {
    val at = PathStart.find(lit.text)?.range?.first ?: return null
    if (lit.text.substring(0, at).any { it != HOLE }) return null
    val path = lit.text.substring(at).substringBefore('?').replace(Regex("$HOLE+"), PARAM)
    if (!path.endsWith('/')) return path
    val extended = src.substring(lit.end).trimStart().startsWith('+')
    return if (extended) path + PARAM else null
}

private fun methods(lit: Literal, src: String, absolute: Boolean): Set<String> {
    val enclosing = lit.opens.asReversed().takeWhile { it.char == '(' || !FunctionHead.containsMatchIn(it.head) }
    enclosing.firstNotNullOfOrNull { if (it.char == '(') Verbs[it.callee] else null }?.let { return setOf(it) }
    val innermost = lit.opens.lastOrNull()?.takeIf { it.char == '(' }?.callee
    val variable = if (innermost == "append") {
        enclosing.firstNotNullOfOrNull { BuiltString.find(it.head)?.groupValues?.get(1) }
    } else {
        Assigned.find(src.substring(src.lastIndexOf('\n', lit.start - 1) + 1, lit.start))?.groupValues?.get(1)
    }
    val declaration = lit.opens.lastOrNull { it.char == '{' && FunctionHead.containsMatchIn(it.head) }?.head
        ?: Declaration.findAll(src.substring(0, lit.start)).lastOrNull()?.value
    variable?.let { name ->
        sentWith(name, src.substring(lit.end, bodyEnd(src, lit.end, indentOf(declaration.orEmpty())))).let { if (it.isNotEmpty()) return it }
    }
    if (!innermost.isNullOrEmpty()) {
        Regex("""^([ \t]*).*\bfun\s+$innermost\s*\(\s*(\w+)\s*:\s*String""", RegexOption.MULTILINE).find(src)?.let { helper ->
            sentWith(helper.groupValues[2], src.substring(helper.range.last, bodyEnd(src, helper.range.last, helper.groupValues[1].length)))
                .let { if (it.isNotEmpty()) return it }
        }
    }
    return if (absolute) setOf("GET") else emptySet()
}

private fun sentWith(name: String, scope: String): Set<String> =
    Regex("""\b($VerbNames)\(\s*(?:"(?:\$\{?[\w.]+\}?)*\$\{?)?$name\b""").findAll(scope)
        .map { Verbs.getValue(it.groupValues[1]) }.toSortedSet()

private fun indentOf(line: String) = line.takeWhile { it == ' ' || it == '\t' }.length

private fun bodyEnd(src: String, from: Int, indent: Int) =
    Regex("""\n[ \t]{0,$indent}(?=\S)""").find(src, from)?.range?.first ?: src.length

private fun literals(src: String): List<Literal> {
    val found = mutableListOf<Literal>()
    val opens = ArrayList<Open>()
    var i = 0
    while (i < src.length) {
        val c = src[i]
        when {
            src.startsWith("//", i) -> i = src.indexOf('\n', i).let { if (it < 0) src.length else it }
            src.startsWith("/*", i) -> i = src.indexOf("*/", i + 2).let { if (it < 0) src.length else it + 2 }
            c == '\'' -> i = charEnd(src, i)
            c == '"' -> {
                val (end, text) = readString(src, i)
                found += Literal(text, i, end, opens.toList())
                i = end
            }
            c == '(' || c == '{' -> {
                opens += Open(c, calleeBefore(src, i), src.substring(src.lastIndexOf('\n', i - 1) + 1, i))
                i++
            }
            c == ')' || c == '}' -> {
                opens.removeLastOrNull()
                i++
            }
            else -> i++
        }
    }
    return found
}

private fun charEnd(src: String, start: Int): Int {
    var i = start + 1
    while (i < src.length && src[i] != '\'') i += if (src[i] == '\\') 2 else 1
    return i + 1
}

private fun readString(src: String, start: Int): Pair<Int, String> {
    val raw = src.startsWith("\"\"\"", start)
    var i = start + if (raw) 3 else 1
    val text = StringBuilder()
    while (i < src.length) {
        val c = src[i]
        val next = src.getOrNull(i + 1)
        when {
            raw && src.startsWith("\"\"\"", i) -> {
                while (src.getOrNull(i) == '"') i++
                return i to text.toString()
            }
            !raw && c == '"' -> return i + 1 to text.toString()
            !raw && c == '\\' -> {
                text.append(next ?: "")
                i += 2
            }
            c == '$' && next == '{' -> {
                i = templateEnd(src, i + 2)
                text.append(HOLE)
            }
            c == '$' && next != null && (next.isLetter() || next == '_') -> {
                i++
                while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                text.append(HOLE)
            }
            else -> {
                text.append(c)
                i++
            }
        }
    }
    return src.length to text.toString()
}

private fun templateEnd(src: String, start: Int): Int {
    var depth = 1
    var i = start
    while (i < src.length) {
        when (src[i]) {
            '"' -> i = readString(src, i).first
            '\'' -> i = charEnd(src, i)
            '{' -> { depth++; i++ }
            '}' -> if (--depth == 0) return i + 1 else i++
            else -> i++
        }
    }
    return src.length
}

private fun calleeBefore(src: String, at: Int): String {
    var i = at - 1
    while (i >= 0 && (src[i].isLetterOrDigit() || src[i] == '_')) i--
    return src.substring(i + 1, at)
}
