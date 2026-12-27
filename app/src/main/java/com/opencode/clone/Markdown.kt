package com.opencode.clone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/** Copia texto para a área de transferência do Android. */
fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("OpenCode", text))
}

// ------------------------------------------------------------ análise de blocos

private sealed class Block {
    class Code(val lang: String, val body: String) : Block()
    class Heading(val level: Int, val text: String) : Block()
    class Para(val text: String) : Block()
    class Bullet(val text: String, val depth: Int) : Block()
    class Numbered(val n: String, val text: String) : Block()
    class Quote(val text: String) : Block()
    object Rule : Block()
}

private val HEAD = Regex("^(#{1,6})\\s+(.*)$")
private val BULLET = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val NUMBERED = Regex("^\\s*(\\d+)[.)]\\s+(.*)$")
private val RULE = Regex("^(-{3,}|\\*{3,}|_{3,})$")
private val QUOTE = Regex("^>\\s?(.*)$")

/** Separa o texto em blocos: código, títulos, listas, citações, linha e parágrafos. */
private fun parseBlocks(text: String): List<Block> {
    val out = ArrayList<Block>()
    val para = ArrayList<String>()
    val code = ArrayList<String>()
    var inCode = false
    var lang = ""

    fun flushPara() {
        if (para.isNotEmpty()) {
            out.add(Block.Para(para.joinToString("\n")))
            para.clear()
        }
    }

    for (line in text.split("\n")) {
        val tr = line.trim()
        if (tr.startsWith("```")) {
            if (!inCode) {
                flushPara()
                inCode = true
                lang = tr.removePrefix("```").trim()
                code.clear()
            } else {
                out.add(Block.Code(lang, code.joinToString("\n")))
                code.clear()
                inCode = false
            }
            continue
        }
        if (inCode) {
            code.add(line)
            continue
        }
        if (tr.isEmpty()) {
            flushPara()
            continue
        }
        val hm = HEAD.matchEntire(tr)
        val bm = BULLET.matchEntire(line)
        val nm = NUMBERED.matchEntire(line)
        val qm = QUOTE.matchEntire(tr)
        when {
            hm != null -> {
                flushPara()
                out.add(Block.Heading(hm.groupValues[1].length, hm.groupValues[2]))
            }
            RULE.matches(tr) -> {
                flushPara()
                out.add(Block.Rule)
            }
            bm != null -> {
                flushPara()
                out.add(Block.Bullet(bm.groupValues[2], bm.groupValues[1].length / 2))
            }
            nm != null -> {
                flushPara()
                out.add(Block.Numbered(nm.groupValues[1], nm.groupValues[2]))
            }
            qm != null -> {
                flushPara()
                out.add(Block.Quote(qm.groupValues[1]))
            }
            else -> para.add(line)
        }
    }
    // bloco de código ainda aberto (resposta chegando): mostra como código mesmo assim
    if (inCode) out.add(Block.Code(lang, code.joinToString("\n")))
    flushPara()
    return out
}

// ------------------------------------------------------------ texto inline

/** Negrito (**), itálico (*), tachado (~~), código (`), links [texto](url). */
private fun inline(src: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < src.length) {
        if (src.startsWith("**", i)) {
            val end = src.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(src.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (src.startsWith("~~", i)) {
            val end = src.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(src.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (src[i] == '`') {
            val end = src.indexOf('`', i + 1)
            if (end > i) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33888888)))
                append(src.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        if (src[i] == '*' && i + 1 < src.length && src[i + 1] != ' ' && src[i + 1] != '*') {
            val end = src.indexOf('*', i + 1)
            if (end > i + 1 && src[end - 1] != ' ') {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(src.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        if (src[i] == '[') {
            val close = src.indexOf(']', i + 1)
            if (close > i && src.getOrNull(close + 1) == '(') {
                val pe = src.indexOf(')', close + 2)
                if (pe > close + 1) {
                    pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    append(src.substring(i + 1, close))
                    pop()
                    i = pe + 1
                    continue
                }
            }
        }
        append(src[i])
        i++
    }
}

// ------------------------------------------------------------ componentes

/** Texto de resposta formatado (títulos, listas, negrito, código) e selecionável. */
@Composable
fun Markdown(text: String, color: Color, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseBlocks(text) }
    val primary = MaterialTheme.colorScheme.primary
    SelectionContainer {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in blocks) {
                when (b) {
                    is Block.Code -> CodeBlock(b.lang, b.body)
                    is Block.Heading -> Text(
                        inline(b.text, primary),
                        style = when (b.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.titleMedium
                        },
                        fontWeight = FontWeight.Bold,
                        color = color,
                    )
                    is Block.Para -> Text(
                        inline(b.text, primary),
                        style = MaterialTheme.typography.bodyLarge,
                        color = color,
                    )
                    is Block.Bullet -> Row(Modifier.padding(start = (b.depth * 16).dp)) {
                        Text("•  ", style = MaterialTheme.typography.bodyLarge, color = color)
                        Text(
                            inline(b.text, primary),
                            style = MaterialTheme.typography.bodyLarge,
                            color = color,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    is Block.Numbered -> Row {
                        Text("${b.n}. ", style = MaterialTheme.typography.bodyLarge, color = color)
                        Text(
                            inline(b.text, primary),
                            style = MaterialTheme.typography.bodyLarge,
                            color = color,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    is Block.Quote -> Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            inline(b.text, primary),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = color,
                        )
                    }
                    Block.Rule -> HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(lang: String, code: String) {
    val ctx = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    lang.ifEmpty { "código" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = {
                    copyText(ctx, code)
                    copied = true
                }) {
                    Text(if (copied) "Copiado ✔" else "Copiar código")
                }
            }
            Text(
                code,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
