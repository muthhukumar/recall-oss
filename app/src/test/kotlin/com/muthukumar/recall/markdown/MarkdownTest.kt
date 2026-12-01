package com.muthukumar.recall.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
    @Test fun frontMatterIsHidden() {
        val blocks = Markdown.parse("---\ntitle: x\n---\n# Notes\n\nBody")
        assertTrue(blocks.first() is MdBlock.Heading)
        assertEquals("Notes", Markdown.title(blocks))
    }

    @Test fun ruleWithoutFrontMatterStays() {
        val blocks = Markdown.parse("Intro\n\n---\n\nAfter")
        assertTrue(blocks.any { it == MdBlock.Rule })
    }
}
