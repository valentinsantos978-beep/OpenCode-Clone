@file:OptIn(ExperimentalMaterial3Api::class)

package com.opencode.clone

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val WELCOME =
    "Olá! Eu sou o OpenCode Clone. Escolha um provedor, cole a API key e me peça algo. Enquanto isso, divirta-se nos mini-jogos 🎮"

/** Dados salvos no aparelho (SharedPreferences). */
class AppStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("opencode", Context.MODE_PRIVATE)
    val keys = mutableStateMapOf<String, String>()
    var providerId by mutableStateOf(prefs.getString("provider", "demo") ?: "demo")
    var customBase by mutableStateOf(prefs.getString("custom_base", "http://192.168.0.10:11434/v1") ?: "")
    var customModel by mutableStateOf(prefs.getString("custom_model", "llama3.2") ?: "")

    init {
        val o = JSONObject(prefs.getString("keys", "{}") ?: "{}")
        o.keys().asSequence().forEach { k -> keys[k] = o.getString(k) }
    }

    fun setKey(id: String, key: String) {
        keys[id] = key
        persist()
    }

    fun removeKey(id: String) {
        keys.remove(id)
        persist()
    }

    fun setProvider(id: String) {
        providerId = id
        persist()
    }

    fun setCustom(base: String, model: String) {
        customBase = base
        customModel = model
        persist()
    }

    private fun persist() {
        prefs.edit()
            .putString("keys", JSONObject(keys.toMap()).toString())
            .putString("provider", providerId)
            .putString("custom_base", customBase)
            .putString("custom_model", customModel)
            .apply()
    }
}

fun currentProvider(store: AppStore): Provider =
    PROVIDERS.firstOrNull { it.id == store.providerId } ?: PROVIDERS[0]

/** (URL base, modelo) efetivos para o provedor. */
fun endpointOf(store: AppStore, p: Provider): Pair<String, String> =
    if (p.id == "custom") store.customBase.trim() to store.customModel.trim() else p.baseUrl to p.model

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Desenha atrás das barras do sistema; o Scaffold cuida dos recuos.
        enableEdgeToEdge()
        setContent {
            OpenCodeTheme {
                AppScreen(AppStore(applicationContext))
            }
        }
    }
}

enum class Tab(val label: String) {
    CHAT("Chat"),
    PROVIDERS("Provedores"),
    GAMES("Jogos"),
    ABOUT("Sobre"),
}

@Composable
fun AppScreen(store: AppStore) {
    var tab by rememberSaveable { mutableStateOf(Tab.CHAT) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
    val provider = currentProvider(store)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "OpenCode",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            provider.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                val items = listOf(
                    Triple(Tab.CHAT, "Chat", Icons.AutoMirrored.Filled.Send),
                    Triple(Tab.PROVIDERS, "Provedores", Icons.Filled.Settings),
                    Triple(Tab.GAMES, "Jogos", Icons.Filled.Star),
                    Triple(Tab.ABOUT, "Sobre", Icons.Filled.Info),
                )
                items.forEach { (t, label, icon) ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                    )
                }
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
                    Tab.GAMES -> GamesScreen()
                    Tab.ABOUT -> AboutScreen()
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Chat

@Composable
fun ChatScreen(store: AppStore, notify: (String) -> Unit) {
    val p = currentProvider(store)
    val messages = remember { mutableStateListOf(ChatMsg("assistant", WELCOME)) }
    var input by rememberSaveable { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || pending) return
        val key = store.keys[p.id].orEmpty()
        if (p.keyRequired && key.isEmpty()) {
            notify("Falta a API key de ${p.name}")
            return
        }
        messages.add(ChatMsg("user", text))
        input = ""
        pending = true
        val history = messages.toList()
        val (base, model) = endpointOf(store, p)
        scope.launch {
            val reply = withContext(Dispatchers.IO) {
                try {
                    Chat.complete(p, base, model, key, history)
                } catch (e: Exception) {
                    "⚠ Erro: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            messages.add(ChatMsg("assistant", reply))
            pending = false
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            "${p.name} · ${endpointOf(store, p).second}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            items(messages) { m -> Bubble(m) }
            if (pending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.height(24.dp))
                        Text(
                            "  Pensando...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Digite sua mensagem") },
                shape = RoundedCornerShape(28.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            )
            ExtendedFloatingActionButton(
                onClick = { send() },
                icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null) },
                text = { Text("Enviar") },
            )
        }
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    val user = m.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (user) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = if (user) {
                RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
            } else {
                RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
            },
            color = if (user) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Text(
                m.content,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = if (user) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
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

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                        onValueChange = { store.setCustom(it, store.customModel) },
                        label = { Text("URL base") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = store.customModel,
                        onValueChange = { store.setCustom(store.customBase, it) },
                        label = { Text("Modelo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
                    FilledTonalButton(onClick = { store.setProvider(p.id) }) { Text("Selecionado") }
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar entre ${PROVIDERS.size} provedores") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(cats) { i, c ->
                FilterChip(
                    selected = cat == i,
                    onClick = { cat = i },
                    label = { Text(c) },
                )
            }
        }

        Text(
            "${list.size} resultados",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        LazyColumn(Modifier.weight(1f)) {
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
}

// ---------------------------------------------------------------- Jogos

enum class GameKind(val label: String) {
    SNAKE("🐍 Snake"),
    G2048("🔢 2048"),
    TICTAC("❌ Velha"),
    REACTION("⚡ Reação"),
    MEMORY("🧠 Memória"),
}

@Composable
fun GamesScreen() {
    var game by rememberSaveable { mutableStateOf(GameKind.SNAKE) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "Mini-jogos",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            "Divirta-se enquanto o agente trabalha 😄",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(GameKind.entries) { g ->
                FilterChip(
                    selected = game == g,
                    onClick = { game = g },
                    label = { Text(g.label) },
                )
            }
        }
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (game) {
                    GameKind.SNAKE -> SnakeGame()
                    GameKind.G2048 -> Game2048()
                    GameKind.TICTAC -> TicTacGame()
                    GameKind.REACTION -> ReactionGame()
                    GameKind.MEMORY -> MemoryGame()
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Sobre

@Composable
fun AboutScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Sobre",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Versão 2.0 · ${PROVIDERS.size} opções de provedor",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text("• Chat com provedores que usam API key (formato OpenAI ou Anthropic).")
                Text("• Modo demo offline para testar sem chave.")
                Text("• Provedores locais (Ollama, LM Studio, etc.): use o IP do PC na rede Wi-Fi, não localhost.")
                Text("• As chaves ficam salvas só neste aparelho.")
                Text("• Mini-jogos: Snake, 2048, Jogo da Velha, Reação e Memória.")
            }
        }
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("Build automático", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("O APK é gerado pelo GitHub Actions a cada push. Baixe em Actions → Artifacts.")
            }
        }
    }
}
