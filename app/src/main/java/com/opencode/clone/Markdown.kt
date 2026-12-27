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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Copia texto para a área de transferência do Android. */
fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("OpenCode", text))
}

private class Part(val isCode: Boolean, val lang: String, val body: String)

/** Separa texto comum de blocos ``` (cercas de código). */
private fun splitFences(text: String): List<Part> {
    val out = ArrayList<Part>()
    val plain = StringBuilder()
    val code = StringBuilder()
    var inCode = false
    var lang = ""
    for (line in text.split("\n")) {
        val t = line.trimStart()
        if (t.startsWith("```")) {
            if (!inCode) {
                out.add(Part(false, "", plain.toString()))
                plain.clear()
                inCode = true
                lang = t.removePrefix("```").trim()
                code.clear()
            } else {
                out.add(Part(true, lang, code.toString().trimEnd('\n')))
                code.clear()
                inCode = false
            }
        } else if (inCode) {
            code.append(line).append('\n')
        } else {
            plain.append(line).append('\n')
        }
    }
    if (inCode) out.add(Part(true, lang, code.toString().trimEnd('\n')))
    else out.add(Part(false, "", plain.toString()))
    return out
}

/** Texto de resposta com blocos de código copiáveis. */
@Composable
fun Markdown(text: String, color: Color, modifier: Modifier = Modifier) {
    val parts = remember(text) { splitFences(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (part in parts) {
            if (part.isCode) {
                CodeBlock(part.lang, part.body)
            } else if (part.body.isNotBlank()) {
                Text(
                    part.body.trim('\n'),
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                )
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
                TextButton(onClick = {
                    copyText(ctx, code)
                    copied = true
                }) {
                    Text(if (copied) "Copiado ✔" else "Copiar")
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
