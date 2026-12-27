package com.opencode.clone

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Busca automaticamente a lista de modelos do provedor (GET /models). */
object Models {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun refresh(store: AppStore, p: Provider) {
        if (p.kind == Kind.DEMO) {
            store.modelStatus[p.id] = "O modo demo não tem lista de modelos."
            return
        }
        val key = store.keys[p.id].orEmpty()
        if (p.keyRequired && key.isEmpty()) {
            store.modelStatus[p.id] = "Cadastre a API key para carregar os modelos."
            return
        }
        val (base, _) = endpointOf(store, p)
        store.modelStatus[p.id] = "Buscando modelos…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { fetch(p, base, key) } }
            r.onSuccess { list ->
                store.modelLists[p.id] = list
                store.modelStatus[p.id] = if (list.isEmpty()) {
                    "O provedor não retornou modelos."
                } else {
                    "${list.size} modelos encontrados automaticamente."
                }
            }.onFailure {
                store.modelStatus[p.id] = "Não consegui listar os modelos: ${friendlyError(it)}"
            }
        }
    }

    private fun fetch(p: Provider, base: String, key: String): List<String> {
        val conn = (URL("${base.trimEnd('/')}/models").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            if (p.kind == Kind.ANTHROPIC) {
                setRequestProperty("x-api-key", key)
                setRequestProperty("anthropic-version", "2023-06-01")
            } else if (key.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $key")
            }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw ChatHttpException(code, Chat.httpMessage(code, text))
            val root = JSONObject(text)
            val arr: JSONArray = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
            return (0 until arr.length())
                .mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    o.optString("id").ifBlank { o.optString("name") }
                        .removePrefix("models/")
                        .takeIf { it.isNotBlank() }
                }
                .distinct()
                .sorted()
        } finally {
            conn.disconnect()
        }
    }
}
