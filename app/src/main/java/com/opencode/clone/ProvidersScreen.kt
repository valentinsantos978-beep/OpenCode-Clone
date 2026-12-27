package com.opencode.clone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ProvidersScreen(store: AppStore, notify: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var modelSearch by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableIntStateOf(0) }
    var keyInput by remember { mutableStateOf("") }
    val cats = remember { listOf("Todos") + PROVIDERS.map { it.category }.distinct() }
    val p = currentProvider(store)
    val list = PROVIDERS.filter {
        (cat == 0 || it.category == cats[cat]) &&
            (search.isBlank() || it.name.contains(search, true) || it.category.contains(search, true))
    }
    val hasKey = store.keys[p.id].orEmpty().isNotEmpty()
    val models = store.modelLists[p.id].orEmpty()
    val shownModels = models
        .filter { modelSearch.isBlank() || it.contains(modelSearch, true) }
        .take(200)

    // busca os modelos sozinha sempre que o provedor, a chave ou a URL mudam
    LaunchedEffect(p.id, store.keys[p.id], store.customBase) {
        Models.refresh(store, p)
    }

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
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Modelo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = store.modelOf(p),
                        onValueChange = { store.setModel(p.id, it) },
                        label = { Text("Modelo em uso (toque abaixo ou digite)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        store.modelStatus[p.id].orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (models.isNotEmpty()) {
                        OutlinedTextField(
                            value = modelSearch,
                            onValueChange = { modelSearch = it },
                            placeholder = { Text("Filtrar modelos") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FilledTonalButton(onClick = { Models.refresh(store, p) }) { Text("Buscar modelos de novo") }
                }
            }
        }

        items(shownModels, key = { "m_$it" }) { id ->
            val current = store.modelOf(p) == id
            ListItem(
                headlineContent = { Text(id, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = ListItemDefaults.colors(
                    containerColor = if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        store.setModel(p.id, id)
                        notify("Modelo: $id")
                    },
            )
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
                "${list.size} provedores",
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
                        subtitle = "Pede ao Claude que pense antes de responder. Desligado quando há ferramentas.",
                        checked = store.anthropicThinking,
                    ) { store.updateAnthropicThinking(it) }
                    SettingRow(
                        title = "Abrir e marcar arquivos criados pela IA",
                        subtitle = "Ao fim da resposta, os arquivos que a IA criou ou alterou são marcados para anexar e o workspace abre neles.",
                        checked = store.autoOpen,
                    ) { store.updateAutoOpen(it) }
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
                    Text("Agente e workspace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${Tools.specs.size} ferramentas: ler, criar, editar e apagar arquivos, buscar (glob/grep), " +
                            "rodar comandos shell, baixar páginas e ver a data. Tudo fica dentro do workspace do app. " +
                            "A IA marca o que criou ou alterou; abra a setinha à direita do chat para ver e anexar arquivos.",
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
