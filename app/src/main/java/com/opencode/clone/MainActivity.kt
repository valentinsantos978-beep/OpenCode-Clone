@file:OptIn(ExperimentalMaterial3Api::class)

package com.opencode.clone

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Desenha atrás das barras do sistema; o Scaffold cuida dos recuos.
        enableEdgeToEdge()
        setContent {
            OpenCodeTheme {
                AppScreen(Graph.store)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Foreground.visible = true
    }

    override fun onStop() {
        super.onStop()
        Foreground.visible = false
    }
}

enum class Tab(val label: String) {
    CHAT("Chat"),
    PROVIDERS("Provedores"),
    SETTINGS("Ajustes"),
}

@Composable
fun AppScreen(store: AppStore) {
    var tab by rememberSaveable { mutableStateOf(Tab.CHAT) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    // Pede permissão de notificação (Android 13+) para avisar quando a resposta ficar pronta.
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val provider = currentProvider(store)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "OpenCode",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${provider.name} · ${tab.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.CHAT,
                    onClick = { tab = Tab.CHAT },
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Chat") },
                    label = { Text("Chat") },
                )
                NavigationBarItem(
                    selected = tab == Tab.PROVIDERS,
                    onClick = { tab = Tab.PROVIDERS },
                    icon = { Icon(Icons.Filled.Build, contentDescription = "Provedores") },
                    label = { Text("Provedores") },
                )
                NavigationBarItem(
                    selected = tab == Tab.SETTINGS,
                    onClick = { tab = Tab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Ajustes") },
                    label = { Text("Ajustes") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "tab",
            ) { t ->
                when (t) {
                    Tab.CHAT -> ChatScreen(store, notify)
                    Tab.PROVIDERS -> ProvidersScreen(store, notify)
                    Tab.SETTINGS -> SettingsScreen(store)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Chat

@Composable
fun ChatScreen(store: AppStore, notify: (String) -> Unit) {
    val conv = store.current()
    val p = PROVIDERS.firstOrNull { it.id == conv.providerId } ?: PROVIDERS[0]
    val busy = ChatEngine.busy[conv.id] == true
    var input by rememberSaveable(conv.id) { mutableStateOf("") }
    var showList by rememberSaveable { mutableStateOf(false) }

    val send: () -> Unit = {
        val t = input.trim()
        if (t.isNotEmpty() && !busy) {
            val keyMissing = p.keyRequired && store.keys[p.id].orEmpty().isEmpty()
            input = ""
            ChatEngine.send(store, conv, t)
            if (keyMissing) notify("Cadastre a API key em Provedores")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp),
    ) {
        // cabeçalho da conversa: histórico, título e nova conversa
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

        // mensagens: lista invertida, então o fim da conversa fica sempre visível
        if (conv.messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Digite abaixo para começar.\nVocê pode voltar a qualquer conversa pelo menu ☰.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(conv.messages.asReversed(), key = { it.id }) { m ->
                    MessageItem(m, store) { ChatEngine.regenerate(store, conv) }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 10.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Digite sua mensagem") },
                shape = RoundedCornerShape(28.dp),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            if (busy) {
                FilledTonalButton(onClick = { ChatEngine.stop(conv.id) }) { Text("Parar") }
            } else {
                ExtendedFloatingActionButton(
                    onClick = { send() },
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                    text = { Text("Enviar") },
                )
            }
        }
    }

    if (showList) {
        ConversationSheet(store) { showList = false }
    }
}

@Composable
private fun MessageItem(m: Msg, store: AppStore, onRetry: () -> Unit) {
    val user = m.role == "user"
    val waiting = !user && m.streaming && m.content.isEmpty() && m.thinking.isEmpty()
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (user) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!user && store.showThinking && m.thinking.isNotEmpty()) {
            ThinkingCard(m.id, m.thinking, m.streaming)
        }
        if (waiting) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Text(
                    "  Pensando…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (m.content.isNotEmpty() || user) {
            val shape = if (user) {
                RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
            } else {
                RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
            }
            val color = when {
                m.error -> MaterialTheme.colorScheme.errorContainer
                user -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            Surface(shape = shape, color = color, modifier = Modifier.widthIn(max = 340.dp)) {
                Text(
                    if (m.streaming) m.content + " ▍" else m.content,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        m.error -> MaterialTheme.colorScheme.onErrorContainer
                        user -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
        if (m.error) {
            TextButton(onClick = onRetry) { Text("Tentar de novo") }
        }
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
        modifier = Modifier.widthIn(max = 340.dp),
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

// ---------------------------------------------------------------- Provedores

@Composable
fun ProvidersScreen(store: AppStore, notify: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableIntStateOf(0) }
    var keyInput by remember { mutableStateOf("") }
    val cats = remember { listOf("Todos") + PROVIDERS.map { it.category }.distinct() }
    val p = currentProvider(store)
    val list = PROVIDERS.filter {
        (cat == 0 || it.category == cats[cat]) &&
            (search.isBlank() || it.name.contains(search, true) || it.category.contains(search, true))
    }
    val hasKey = store.keys[p.id].orEmpty().isNotEmpty()

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${p.kind} · ${if (p.baseUrl.isEmpty()) "-" else p.baseUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (p.id == "custom") {
                        OutlinedTextField(
                            value = store.customBase,
                            onValueChange = { store.updateCustomBase(it) },
                            label = { Text("URL base") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = store.modelOf(p),
                        onValueChange = { store.setModel(p.id, it) },
                        label = { Text("Modelo (edite se quiser outro)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        when {
                            hasKey -> "✔ chave salva"
                            p.keyRequired -> "✖ API key obrigatória"
                            else -> "API key opcional"
                        },
                        color = when {
                            hasKey -> Color(0xFFA8E6B8)
                            p.keyRequired -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("Cole a API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (keyInput.isNotBlank()) {
                                store.setKey(p.id, keyInput.trim())
                                keyInput = ""
                                notify("Chave de ${p.name} salva")
                            }
                        }) { Text("Salvar") }
                        OutlinedButton(onClick = {
                            store.removeKey(p.id)
                            notify("Chave removida")
                        }) { Text("Remover") }
                        FilledTonalButton(onClick = { store.setProvider(p.id) }) { Text("Usar como padrão") }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Buscar entre ${PROVIDERS.size} provedores") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(cats) { i, c ->
                    FilterChip(
                        selected = cat == i,
                        onClick = { cat = i },
                        label = { Text(c) },
                    )
                }
            }
        }

        item {
            Text(
                "${list.size} resultados",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        items(list, key = { it.id }) { item ->
            val selected = item.id == p.id
            ListItem(
                headlineContent = { Text(item.name) },
                supportingContent = { Text(item.category) },
                colors = ListItemDefaults.colors(
                    containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        store.setProvider(item.id)
                        keyInput = ""
                    },
            )
        }
    }
}

// ---------------------------------------------------------------- Ajustes

@Composable
fun SettingsScreen(store: AppStore) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    SettingRow(
                        title = "Raciocínio em tempo real",
                        subtitle = "Mostra o que o modelo está pensando enquanto escreve.",
                        checked = store.showThinking,
                    ) { store.updateShowThinking(it) }
                    SettingRow(
                        title = "Raciocínio estendido (Anthropic)",
                        subtitle = "Pede ao Claude que pense antes de responder. Só para modelos que suportam.",
                        checked = store.anthropicThinking,
                    ) { store.updateAnthropicThinking(it) }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Segundo plano", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "As respostas continuam sendo geradas com o app minimizado. Quando ficam prontas, aparece uma notificação. As conversas são salvas no aparelho.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "OpenCode Clone 2.0 · ${PROVIDERS.size} opções de provedor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Chave de API, modelo e conversas ficam só neste aparelho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (confirmDelete) {
                        Text("Apagar todas as conversas? Isso não pode ser desfeito.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                store.deleteAll()
                                confirmDelete = false
                            }) { Text("Apagar tudo") }
                            OutlinedButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
                        }
                    } else {
                        OutlinedButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = null)
                            Text(" Apagar todas as conversas")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            "  Build automático pelo GitHub Actions.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
