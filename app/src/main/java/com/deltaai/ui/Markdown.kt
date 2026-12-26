package com.deltaai.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Block {
    data class Para(val text: String) : Block
    data class Code(val lang: String, val code: String) : Block
}

/** Делит ответ на обычный текст и блоки кода в тройных кавычках. Незакрытый блок тоже понимает. */
fun parseBlocks(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val buf = StringBuilder()
    var inCode = false
    var lang = ""
    for (line in src.split("\n")) {
        if (line.trimStart().startsWith("```")) {
            if (!inCode) {
                if (buf.isNotBlank()) out.add(Block.Para(buf.toString().trim('\n')))
                buf.clear()
                lang = line.trim().removePrefix("```").trim()
                inCode = true
            } else {
                out.add(Block.Code(lang, buf.toString().trimEnd('\n')))
                buf.clear()
                inCode = false
            }
        } else {
            buf.append(line).append('\n')
        }
    }
    if (buf.isNotEmpty()) {
        if (inCode) out.add(Block.Code(lang, buf.toString().trimEnd('\n')))
        else if (buf.isNotBlank()) out.add(Block.Para(buf.toString().trim('\n')))
    }
    return out
}

private fun renderParagraph(text: String, accent: Color, codeBg: Color): AnnotatedString =
    buildAnnotatedString {
        text.split("\n").forEachIndexed { idx, raw ->
            if (idx > 0) append("\n")
            val line = raw.trimStart()
            val indent = " ".repeat(raw.length - line.length)
            val heading = Regex("^#{1,6}\\s+").find(line)
            if (heading != null) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, color = accent)) {
                    appendInline(line.substring(heading.value.length), accent, codeBg)
                }
            } else if (line.startsWith("- ") || line.startsWith("* ")) {
                append("$indent•  ")
                appendInline(line.substring(2), accent, codeBg)
            } else {
                append(indent)
                appendInline(line, accent, codeBg)
            }
        }
    }

/** Жирный **текст**, `код` и ссылки [текст](https://...). */
private fun AnnotatedString.Builder.appendInline(s: String, accent: Color, codeBg: Color) {
    var i = 0
    while (i < s.length) {
        if (s.startsWith("**", i)) {
            val end = s.indexOf("**", i + 2)
            if (end >= i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, end)) }
                i = end + 2
                continue
            }
        } else if (s[i] == '`') {
            val end = s.indexOf('`', i + 1)
            if (end > i) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = accent)) {
                    append(s.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        } else if (s[i] == '[') {
            val mid = s.indexOf("](", i + 1)
            val end = if (mid > 0) s.indexOf(')', mid + 2) else -1
            if (mid > 0 && end > 0) {
                val label = s.substring(i + 1, mid)
                val url = s.substring(mid + 2, end)
                if (url.startsWith("http")) {
                    val style = TextLinkStyles(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
                    withLink(LinkAnnotation.Url(url, style)) { append(label) }
                    i = end + 1
                    continue
                }
            }
        }
        append(s[i])
        i++
    }
}

@Composable
fun RichText(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val blocks = parseBlocks(text)
    SelectionContainer {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { b ->
                when (b) {
                    is Block.Para -> Text(
                        text = renderParagraph(b.text, scheme.primary, Color(0x33FFFFFF)),
                        color = scheme.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                    is Block.Code -> if (b.lang == "deltavideo") VideoCard(b.code) else CodeBlock(b.lang, b.code)
                }
            }
        }
    }
}

@Composable
fun CodeBlock(lang: String, code: String) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF070707))
            .border(1.dp, scheme.primary.copy(alpha = 0.25f), shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(scheme.primary.copy(alpha = 0.10f))
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = lang.ifBlank { "код" },
                color = scheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    Toast.makeText(context, "Код скопирован", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "Копировать код",
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Text(
            text = code,
            color = Color(0xFFE6E6E6),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            softWrap = false,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        )
    }
}
