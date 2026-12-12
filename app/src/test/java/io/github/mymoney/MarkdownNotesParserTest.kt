package io.github.mymoney

import androidx.compose.ui.graphics.Color
import io.github.mymoney.ui.design.MarkdownBlock
import io.github.mymoney.ui.design.buildMarkdownInlineText
import io.github.mymoney.ui.design.parseMarkdownBlocks
import io.github.mymoney.ui.formatBytes
import io.github.mymoney.ui.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownNotesParserTest {
    @Test
    fun parseMarkdownBlocksHandlesReleaseNotesStructure() {
        val md = """
            ## 麦米 My Money 1.12.1（Build 169）

            ### 主要更新
            - **服务端单一实时主账本化**：保留 `ledger_items`
            1. 支持直连模式
            ---
            普通说明文字
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(
            listOf(
                MarkdownBlock.Heading(2, "麦米 My Money 1.12.1（Build 169）"),
                MarkdownBlock.Heading(3, "主要更新"),
                MarkdownBlock.BulletItem(null, "**服务端单一实时主账本化**：保留 `ledger_items`"),
                MarkdownBlock.BulletItem("1.", "支持直连模式"),
                MarkdownBlock.Divider,
                MarkdownBlock.Paragraph("普通说明文字"),
            ),
            blocks,
        )
    }

    @Test
    fun buildMarkdownInlineTextStripsMarkersAndPreservesContent() {
        val annotated = buildMarkdownInlineText(
            text = "**实时同步** 已支持 `ledger_items` 和 [查看详情](https://example.com)",
            accentColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Black,
        )
        assertTrue(annotated.text.contains("实时同步"))
        assertTrue(annotated.text.contains("ledger_items"))
        assertTrue(annotated.text.contains("查看详情"))
        assertTrue(!annotated.text.contains("**"))
    }

    @Test
    fun formatHelpersRenderReadableSizesAndDurations() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("2.0 KB", formatBytes(2048))
        assertEquals("53.3 MB", formatBytes(55_918_872))
        assertEquals("45 秒", formatDuration(45))
        assertEquals("1 分 30 秒", formatDuration(90))
    }
}
