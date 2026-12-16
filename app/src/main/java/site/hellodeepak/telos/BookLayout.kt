package site.hellodeepak.telos

import kotlin.math.min

internal object BookLayout {
    private const val TARGET = 480
    private const val LIMIT = 950
    private const val MIN_HEADING_LENGTH = 3
    private const val MAX_HEADING_LENGTH = 96
    private const val MAX_HEADING_SPACES = 10
    private const val MIN_CAPITALS = 4
    private const val SHORT_LINE = 55
    private const val THIRDS = 3
    private const val MIN_REMAINDER = 75
    private val section = Regex(
        """(?i)^(?:book|chapter|chap\.|section|part|volume|preface|introduction|conclusion|appendix|""" +
            """prologue|epilogue|contents|foreword|notes)(?:$|[ .:—-].*)"""
    )
    private val enumeration = Regex("""^(?:\d{1,4}|[IVXLCDM]{1,8})[.)]\s+""")
    private val dialogue = Regex("""^[\p{Lu}][\p{Lu} ’'-]{1,28}:\s+""")
    private val chapterNumber = Regex("""^(?:CHAP\.|Ch\.)\s+(?:[IVXLCDM]+|\d+)\.\s+""")
    private val sentence = Regex("""[.!?。！？][”’"')\]]*\s+(?=[“‘"'\[]?[\p{Lu}\d])""")
    private val abbreviation = Regex("""\b(?:Mr|Mrs|Dr|St|Prof|Rev|Vol|Ch|[A-Z])\.$""")
    private val spaces = Regex("""[ \t]+""")

    fun isHeading(line: String): Boolean {
        if (line.length !in MIN_HEADING_LENGTH..MAX_HEADING_LENGTH || '\n' in line) return false
        val titled = line.first().isUpperCase() && section.matches(line)
        val brief = line.count { it == ' ' } <= MAX_HEADING_SPACES
        return (titled && brief && !chapterNumber.containsMatchIn(line)) ||
            (line.none(Char::isLowerCase) && line.count(Char::isUpperCase) >= MIN_CAPITALS)
    }

    fun label(text: String): Int = enumeration.find(text)?.range?.last?.plus(1)
        ?: chapterNumber.find(text)?.range?.last?.plus(1)
        ?: dialogue.find(text)?.range?.last?.plus(1) ?: 0

    private fun preserveLines(lines: List<String>, trimmed: List<String>): Boolean {
        if (lines.size < 2 || trimmed.count { label(it) > 0 } >= 2) return false
        val shortLines = trimmed.dropLast(1).count { it.length < SHORT_LINE }
        return when {
            lines.drop(1).all { it.first().isWhitespace() } -> true
            lines.size == 2 -> trimmed.all { it.length < SHORT_LINE }
            else -> shortLines * THIRDS >= (lines.size - 1) * 2
        }
    }

    fun layout(block: String): List<String> {
        val lines = block.lines().filter(String::isNotBlank)
        val trimmed = lines.map(String::trim)
        val result = mutableListOf<String>()
        val structured = preserveLines(lines, trimmed)
        val rows = mutableListOf<String>()
        fun flush() {
            if (rows.isEmpty()) return
            val joined = if (structured) rows.joinToString("\n") else rows.joinToString(" ").replace(spaces, " ")
            result.addAll(split(joined))
            rows.clear()
        }
        trimmed.forEachIndexed { i, line ->
            val standalone = i == 0 || line.none(Char::isLowerCase)
            if (!structured && standalone && isHeading(line)) {
                flush()
                result.add(line)
            } else {
                val indented = i > 0 && lines[i].startsWith("  ") && !lines[i - 1].startsWith(' ')
                if (!structured && (label(line) > 0 || indented))flush()
                rows.add(line)
            }
        }
        flush()
        return result
    }

    private fun sentenceEnd(window: String): Int = sentence.findAll(window).map { it.range.last }
        .filter { it >= TARGET / 2 && !abbreviation.containsMatchIn(window.take(it)) }
        .minByOrNull { kotlin.math.abs(it - TARGET) } ?: -1

    private fun split(text: String): List<String> {
        val verse = '\n' in text
        val threshold = if (verse) LIMIT else TARGET
        if (text.length <= threshold) return listOf(text)
        val output = mutableListOf<String>()
        var start = 0
        while (text.length - start > TARGET) {
            val end = min(start + LIMIT, text.length)
            val window = text.substring(start, end)
            val stop = if (verse) window.lastIndexOf('\n') else sentenceEnd(window)
            val cut = when {
                stop > 0 && text.length - start - stop > MIN_REMAINDER -> stop
                end == text.length -> break
                else -> wordBoundary(window)
            }
            val part = text.substring(start, start + cut).trim()
            if (part.isNotEmpty())output.add(part)
            start += cut
            while (start < text.length && text[start].isWhitespace())start++
        }
        if (start < text.length)output.add(text.substring(start))
        return output
    }

    private fun wordBoundary(window: String): Int {
        val space = window.lastIndexOf(' ')
        if (space > TARGET / 2) return space
        return if (window.last().isHighSurrogate()) window.length - 1 else window.length
    }
}
