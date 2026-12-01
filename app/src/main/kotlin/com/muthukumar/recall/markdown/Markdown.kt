package com.muthukumar.recall.markdown

/** A dependency-free Markdown parser covering the CommonMark/GFM features people actually use. */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Code(val lang: String, val code: String) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class ListBlock(val ordered: Boolean, val start: Int, val items: List<MdItem>) : MdBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

/** A list item; [checked] is non-null for GFM task items. */
data class MdItem(val blocks: List<MdBlock>, val checked: Boolean?)

object Markdown {
    private val heading = Regex("^ {0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val rule = Regex("^ {0,3}([-*_])( *\\1){2,}\\s*$")
    private val fence = Regex("^ {0,3}(```+|~~~+)\\s*(\\S*).*$")
    private val bullet = Regex("^( *)([-*+])\\s+(.*)$")
    private val ordered = Regex("^( *)(\\d{1,9})[.)]\\s+(.*)$")
    private val task = Regex("^\\[([ xX])]\\s+(.*)$")
    private val tableSep = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

    fun parse(source: String): List<MdBlock> =
        parseLines(withoutFrontMatter(source.replace("\r\n", "\n").replace("\t", "    ").lines()))

    /** Drops a leading YAML front-matter block (--- … ---), which isn't meant to be shown. */
    private fun withoutFrontMatter(lines: List<String>): List<String> {
        if (lines.firstOrNull()?.trim() != "---") return lines
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" || it.trim() == "..." }
        return if (end < 0) lines else lines.drop(end + 2)
    }

    private fun parseLines(lines: List<String>): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) { i++; continue }

            val f = fence.find(line)
            if (f != null) {
                val marker = f.groupValues[1]
                val body = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith(marker)) body += lines[i++]
                i++ // closing fence
                out += MdBlock.Code(f.groupValues[2], body.joinToString("\n"))
                continue
            }

            val h = heading.find(line)
            if (h != null) {
                out += MdBlock.Heading(h.groupValues[1].length, h.groupValues[2]); i++; continue
            }
            if (rule.matches(line)) { out += MdBlock.Rule; i++; continue }

            if (line.trimStart().startsWith(">")) {
                val inner = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank()) {
                    inner += lines[i].trimStart().removePrefix(">").removePrefix(" ")
                    i++
                }
                out += MdBlock.Quote(parseLines(inner)); continue
            }

            if (line.contains('|') && i + 1 < lines.size && tableSep.matches(lines[i + 1]) && lines[i + 1].contains('-')) {
                val header = cells(line)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) rows += cells(lines[i++])
                out += MdBlock.Table(header, rows); continue
            }

            val b = bullet.find(line)
            val o = ordered.find(line)
            if (b != null || o != null) {
                val isOrdered = b == null
                val baseIndent = (b ?: o)!!.groupValues[1].length
                val items = mutableListOf<MdItem>()
                val start = o?.groupValues?.get(2)?.toIntOrNull() ?: 1
                var current: MutableList<String>? = null
                fun flush() {
                    val c = current ?: return
                    val t = task.find(c.first())
                    if (t != null) {
                        c[0] = t.groupValues[2]
                        items += MdItem(parseLines(c), t.groupValues[1] != " ")
                    } else items += MdItem(parseLines(c), null)
                }
                while (i < lines.size) {
                    val l = lines[i]
                    val m = (if (isOrdered) ordered else bullet).find(l)
                    if (m != null && m.groupValues[1].length <= baseIndent + 1) {
                        flush(); current = mutableListOf(m.groupValues[3]); i++; continue
                    }
                    if (l.isBlank()) {
                        // A blank line continues the list only if the next line is indented or another item.
                        val next = lines.getOrNull(i + 1) ?: break
                        val nextItem = (if (isOrdered) ordered else bullet).find(next)
                        if (next.startsWith("  ") || (nextItem != null && nextItem.groupValues[1].length <= baseIndent + 1)) {
                            current?.add(""); i++; continue
                        }
                        break
                    }
                    val indented = l.length - l.trimStart().length > baseIndent
                    if (indented || (current != null && !isBlockStart(l))) {
                        current?.add(l.drop(minOf(baseIndent + 2, l.length - l.trimStart().length))); i++
                    } else break
                }
                flush()
                out += MdBlock.ListBlock(isOrdered, start, items); continue
            }

            val para = mutableListOf(line.trim())
            i++
            while (i < lines.size && lines[i].isNotBlank() && !isBlockStart(lines[i])) para += lines[i++].trim()
            out += MdBlock.Paragraph(para.joinToString("\n"))
        }
        return out
    }

    private fun isBlockStart(l: String) = heading.containsMatchIn(l) || fence.matches(l) || rule.matches(l) ||
        l.trimStart().startsWith(">") || bullet.matches(l) || ordered.matches(l)

    private fun cells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split(Regex("(?<!\\\\)\\|")).map { it.trim() }

    /** First heading, used as the document title when there is one. */
    fun title(blocks: List<MdBlock>): String? = (blocks.firstOrNull { it is MdBlock.Heading } as? MdBlock.Heading)?.text?.let(::plain)

    /** Inline text without its markup: links keep their label, emphasis and code marks go. */
    fun plain(text: String): String = text
        .replace(Regex("!?\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("[*_~`]+"), "")
        .trim()
}
