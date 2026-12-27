@file:OptIn(ExperimentalMaterial3Api::class)

package com.opencode.clone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ChatScreen(store: AppStore, notify: (String) -> Unit) {
    val conv = store.current()
    val p = currentProvider(store)
    val busy = ChatEngine.busy[conv.id] == true
    var input by rememberSaveable(conv.id) { mutableStateOf("") }
    var showList by rememberSaveable { mutableStateOf(false) }
    var showFiles by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val lastLen = conv.messages.lastOrNull()?.content?.length ?: 0

    // mantém a tela colada no fim enquanto a resposta chega
    LaunchedEffect(conv.messages.size, lastLen) {
        if (listState.firstVisibleItemIndex <= 1) listState.scrollToItem(0)
    }

    var openPath by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(store.openRequest) {
        val r = store.openRequest
        if (r != null) {
            store.openRequest = null
            openPath = r
            showFiles = true
        }
    }

    val submit: () -> Unit = {
        val t = input.trim()
        if (t.isNotEmpty()) {
            if (t.startsWith("/")) {
                val r = Commands.handle(t, store, conv)
                input = ""
                if (r.openFiles) showFiles = true
            } else if (!busy) {
                val files = store.attached.toList()
                input = ""
                store.clearAttached()
                ChatEngine.send(store, conv, t, files)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp),
    ) {
        // cabeçalho: histórico, título e nova conversa
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { showList = true }) {
                Icon(Icons.Filled.Menu, contentDescription = "Histórico de conversas")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    conv.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${p.name} · ${store.modelOf(p)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { store.newConversation() }) {
                Icon(Icons.Filled.Add, contentDescription = "Nova conversa")
            }
        }

        // mensagens + setinha do workspace na borda direita
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (conv.messages.isEmpty()) {
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Digite abaixo para começar.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Dica: digite / para ver os comandos. A seta à direita abre o workspace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 36.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    items(conv.messages.asReversed(), key = { it.id }) { m ->
                        MessageItem(m, store) { ChatEngine.regenerate(store, conv) }
                    }
                }
            }
            WorkspaceTab(
                count = store.aiFiles.size,
                modifier = Modifier.align(Alignment.CenterEnd),
            ) { showFiles = true }
        }

        CommandSuggestions(input) { input = it }
        if (store.attached.isNotEmpty()) AttachedRow(store)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 10.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Mensagem ou / para comandos") },
                shape = RoundedCornerShape(28.dp),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
            )
            if (busy) {
                FilledTonalButton(onClick = { ChatEngine.stop(conv.id) }) { Text("Parar") }
            } else {
                ExtendedFloatingActionButton(
                    onClick = { submit() },
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                    text = { Text("Enviar") },
                )
            }
        }
    }

    if (showList) ConversationSheet(store) { showList = false }
    if (showFiles) WorkspaceSheet(store, conv, openPath) {
        showFiles = false
        openPath = null
    }
}

/** Setinha para a esquerda, na borda direita, que abre o workspace. */
@Composable
private fun WorkspaceTab(count: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        tonalElevation = 2.dp,
    ) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Abrir workspace",
                modifier = Modifier.size(20.dp),
            )
            if (count > 0) {
                Text("$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CommandSuggestions(input: String, onPick: (String) -> Unit) {
    if (!input.startsWith("/") || input.contains(' ')) return
    val matches = Commands.LIST.filter { it.first.startsWith(input, true) }
    if (matches.isEmpty()) return
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(matches) { (cmd, desc) ->
            SuggestionChip(
                onClick = { onPick("$cmd ") },
                label = { Text("$cmd · $desc", maxLines = 1) },
            )
        }
    }
}

@Composable
private fun AttachedRow(store: AppStore) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(store.attached.toList()) { path ->
            InputChip(
                selected = true,
                onClick = { store.detach(path) },
                label = { Text(path.substringAfterLast('/'), maxLines = 1) },
                trailingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = "Remover", modifier = Modifier.size(16.dp))
                },
            )
        }
    }
}

@Composable
private fun MessageItem(m: Msg, store: AppStore, onRetry: () -> Unit) {
    when (m.role) {
        "tool" -> ToolCard(m)
        "notice" -> NoticeCard(m.content)
        "user" -> UserBubble(m)
        else -> AssistantBlock(m, store, onRetry)
    }
}

@Composable
private fun UserBubble(m: Msg) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.widthIn(max = 340.dp),
        ) {
            Text(
                m.content,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        if (m.files.isNotEmpty()) {
            Text(
                "📎 " + m.files.split("\n").joinToString(" · ") { it.substringAfterLast('/') },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AssistantBlock(m: Msg, store: AppStore, onRetry: () -> Unit) {
    val waiting = m.streaming && m.content.isEmpty() && m.thinking.isEmpty()
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (store.showThinking && m.thinking.isNotEmpty()) ThinkingCard(m.id, m.thinking, m.streaming)
        if (waiting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Text(
                    "  Pensando…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (m.content.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                color = if (m.error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                Markdown(
                    if (m.streaming) m.content + " ▍" else m.content,
                    color = if (m.error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        if (!m.streaming && m.content.isNotEmpty()) {
            Row {
                TextButton(onClick = { copyText(ctx, m.content) }) { Text("Copiar resposta") }
                if (m.error) TextButton(onClick = onRetry) { Text("Tentar de novo") }
            }
        }
    }
}

/** Uma chamada de ferramenta: nome e argumentos; toque para ver o resultado. */
@Composable
private fun ToolCard(m: Msg) {
    var open by rememberSaveable(m.id) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = !open },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "🔧 ${m.toolName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            Text(
                m.toolArgs.take(200),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(visible = open) {
                Text(
                    m.content.take(8000),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
private fun NoticeCard(text: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Markdown(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
        )
    }
}

/** Raciocínio do modelo. Aberto e rolando enquanto ele pensa; recolhido depois. */
@Composable
private fun ThinkingCard(id: String, text: String, live: Boolean) {
    var expanded by rememberSaveable(id) { mutableStateOf(live) }
    LaunchedEffect(live) { expanded = live }
    val scroll = rememberScrollState()
    LaunchedEffect(text.length, live) {
        if (live && expanded) scroll.scrollTo(scroll.maxValue)
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.widthIn(max = 360.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (live) "🧠 Pensando agora…" else "🧠 Raciocínio",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .heightIn(max = 240.dp)
                        .verticalScroll(scroll),
                )
            }
        }
    }
}

/** Lista de conversas: abrir, criar e apagar. */
@Composable
private fun ConversationSheet(store: AppStore, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Conversas",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = {
                    store.newConversation()
                    onDismiss()
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(" Nova")
                }
            }
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(store.conversations.sortedByDescending { it.updatedAt }, key = { it.id }) { c ->
                    val pn = PROVIDERS.firstOrNull { it.id == c.providerId }?.name ?: c.providerId
                    ListItem(
                        headlineContent = {
                            Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text("$pn · ${c.messages.size} mensagens", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = if (c.id == store.currentId) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                store.select(c.id)
                                onDismiss()
                            },
                        trailingContent = {
                            IconButton(onClick = { store.delete(c.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Apagar conversa")
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Workspace: arquivos (marcar para anexar), visualizador e atividade das ferramentas. */
@Composable
private fun WorkspaceSheet(store: AppStore, conv: Conversation, initialOpen: String?, onDismiss: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var viewing by rememberSaveable(initialOpen) { mutableStateOf(initialOpen) }
    val files = remember(store.aiFiles.size, store.aiFiles.values.toList()) {
        Workspace.all().map { Workspace.rel(it) }.sorted()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        val v = viewing
        if (v != null) {
            FileViewer(store, v) { viewing = null }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Workspace", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${files.size} arquivos · ${store.attached.size} anexados",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Arquivos") })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Atividade") })
                }
                if (tab == 0) {
                    Text(
                        "Marque para anexar ao próximo envio. Toque no nome para ver o conteúdo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (files.isEmpty()) {
                        Text("Workspace vazio. Peça à IA para criar algo.", style = MaterialTheme.typography.bodyMedium)
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        items(files, key = { it }) { path ->
                            val action = store.aiFiles[path]
                            val checked = store.attached.contains(path)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { viewing = path }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on -> if (on) store.attach(path) else store.detach(path) },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    if (action != null) {
                                        Text(
                                            "feito pela IA · $action",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val acts = conv.messages.filter { it.role == "tool" }.asReversed()
                    if (acts.isEmpty()) {
                        Text("Nenhuma ferramenta usada nesta conversa ainda.", style = MaterialTheme.typography.bodyMedium)
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        items(acts, key = { it.id }) { m ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text("🔧 ${m.toolName}", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    m.toolArgs.take(160),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    m.content.take(160),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FileViewer(store: AppStore, path: String, onBack: () -> Unit) {
    val content = remember(path) {
        runCatching { Workspace.resolve(path).readText().take(60_000) }
            .getOrElse { "Erro ao ler: ${it.message}" }
    }
    val ctx = LocalContext.current
    val attached = store.attached.contains(path)
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.9f)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Text(
                path,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { if (attached) store.detach(path) else store.attach(path) }) {
                Text(if (attached) "Remover anexo" else "Anexar ao envio")
            }
            OutlinedButton(onClick = { copyText(ctx, content) }) { Text("Copiar") }
            OutlinedButton(onClick = {
                runCatching { Workspace.resolve(path).delete() }
                store.forgetAi(path)
                onBack()
            }) { Text("Apagar") }
        }
        Text(
            content,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
