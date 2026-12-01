package com.muthukumar.recall.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

/** The colours a Markdown view needs, so any screen's theme can drive it. */
data class MdColors(
    val text: Color,
    val secondaryText: Color,
    /** Code blocks, table stripes. */
    val subtle: Color,
    val divider: Color,
    val accent: Color,
)

/** Renders one parsed block. Callers lay blocks out in a LazyColumn so long files stay smooth. */
@Composable
fun MdBlockView(block: MdBlock, fontSize: TextUnit, palette: MdColors, fontFamily: FontFamily? = null, lineHeight: Float = 1.6f) {
    val accent = palette.accent
    val body = TextStyle(fontSize = fontSize, lineHeight = fontSize * lineHeight, color = palette.text, fontFamily = fontFamily)
    when (block) {
        is MdBlock.Heading -> {
            val scale = when (block.level) { 1 -> 1.75f; 2 -> 1.45f; 3 -> 1.22f; 4 -> 1.08f; else -> 1f }
            Column(Modifier.padding(top = if (block.level <= 2) 18.dp else 10.dp, bottom = 4.dp)) {
                Text(
                    inline(block.text, palette),
                    style = body.copy(
                        fontSize = fontSize * scale, lineHeight = fontSize * scale * 1.3f,
                        fontWeight = if (block.level <= 2) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (block.level == 6) palette.secondaryText else palette.text,
                    ),
                )
                if (block.level <= 2) {
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(if (block.level == 1) 48.dp else 28.dp).height(3.dp).background(accent, RoundedCornerShape(2.dp)))
                }
            }
        }
        is MdBlock.Paragraph -> Text(inline(block.text, palette), style = body)
        is MdBlock.Code -> Column(
            Modifier.fillMaxWidth()
                .background(palette.subtle, RoundedCornerShape(6.dp))
                .border(1.dp, palette.divider, RoundedCornerShape(6.dp)),
        ) {
            if (block.lang.isNotEmpty()) {
                Text(
                    block.lang.uppercase(), style = MaterialTheme.typography.labelSmall, color = accent,
                    modifier = Modifier.padding(start = 14.dp, top = 10.dp),
                )
            }
            Text(
                block.code,
                style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSize * 0.82f, lineHeight = fontSize * 1.35f, color = palette.text),
                softWrap = false,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(14.dp),
            )
        }
        is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(accent.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
            Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                block.blocks.forEach { MdBlockView(it, fontSize, palette, fontFamily, lineHeight) }
            }
        }
        is MdBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            block.items.forEachIndexed { idx, item ->
                Row {
                    Box(Modifier.widthIn(min = 26.dp).padding(end = 6.dp), contentAlignment = Alignment.TopStart) {
                        when {
                            item.checked != null -> Icon(
                                if (item.checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
                                tint = if (item.checked) accent else palette.secondaryText,
                                modifier = Modifier.padding(top = 2.dp).size((fontSize.value * 1.25f).dp),
                            )
                            block.ordered -> Text("${block.start + idx}.", style = body.copy(color = accent, fontWeight = FontWeight.SemiBold))
                            else -> Text("•", style = body.copy(color = accent, fontWeight = FontWeight.Bold))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item.blocks.forEach {
                            if (item.checked == true && it is MdBlock.Paragraph) {
                                Text(inline(it.text, palette), style = body.copy(color = palette.secondaryText, textDecoration = TextDecoration.LineThrough))
                            } else MdBlockView(it, fontSize, palette, fontFamily, lineHeight)
                        }
                    }
                }
            }
        }
        is MdBlock.Table -> Box(
            Modifier.horizontalScroll(rememberScrollState())
                .border(1.dp, palette.divider, RoundedCornerShape(6.dp)),
        ) {
            Column {
                (listOf(block.header) + block.rows).forEachIndexed { r, row ->
                    Row(
                        Modifier.background(
                            when { r == 0 -> palette.divider; r % 2 == 0 -> palette.subtle; else -> Color.Transparent },
                        ),
                    ) {
                        block.header.indices.forEach { c ->
                            Text(
                                inline(row.getOrElse(c) { "" }, palette),
                                style = body.copy(fontSize = fontSize * 0.9f, fontWeight = if (r == 0) FontWeight.SemiBold else null),
                                modifier = Modifier.width(150.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        MdBlock.Rule -> Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(palette.divider))
    }
}

private val inlineToken = Regex(
    "`([^`]+)`" +                              // 1 code
        "|!\\[([^\\]]*)]\\(([^)\\s]+)[^)]*\\)" + // 2,3 image
        "|\\[([^\\]]+)]\\(([^)\\s]+)[^)]*\\)" +  // 4,5 link
        "|<(https?://[^>]+)>" +                  // 6 autolink
        "|\\*\\*(.+?)\\*\\*|__(.+?)__" +         // 7,8 bold
        "|~~(.+?)~~" +                           // 9 strike
        "|\\*([^*\\s][^*]*?)\\*|(?<![\\w])_([^_\\s][^_]*?)_(?![\\w])", // 10,11 italic
)

/** Inline Markdown → styled, clickable text. Nested emphasis is handled by recursing into the match body. */
@Composable
private fun inline(text: String, palette: MdColors): AnnotatedString = remember(text, palette) { buildInline(text, palette) }

private fun buildInline(text: String, palette: MdColors): AnnotatedString = buildAnnotatedString {
    val accent = palette.accent
    fun AnnotatedString.Builder.walk(s: String) {
        var pos = 0
        for (m in inlineToken.findAll(s)) {
            append(s.substring(pos, m.range.first).replace("\\", "").replace("\n", " "))
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = palette.subtle, fontSize = 0.88.em)) {
                    append(" ${g[1]} ")
                }
                g[3].isNotEmpty() -> withStyle(SpanStyle(color = palette.secondaryText, fontStyle = FontStyle.Italic)) { append("🖼 ${g[2].ifEmpty { "image" }}") }
                g[5].isNotEmpty() || g[6].isNotEmpty() -> {
                    val url = g[5].ifEmpty { g[6] }
                    withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline)))) {
                        walk(g[4].ifEmpty { url })
                    }
                }
                g[7].isNotEmpty() || g[8].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { walk(g[7] + g[8]) }
                g[9].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = palette.secondaryText)) { walk(g[9]) }
                else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { walk(g[10] + g[11]) }
            }
            pos = m.range.last + 1
        }
        append(s.substring(pos).replace("\\", "").replace("\n", " "))
    }
    walk(text)
}

/** Rough reading time at ~230 wpm. */
fun readingMinutes(source: String): Int = maxOf(1, source.split(Regex("\\s+")).count { it.isNotBlank() } / 230)
