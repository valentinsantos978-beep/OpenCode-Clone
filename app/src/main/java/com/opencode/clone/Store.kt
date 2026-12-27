package com.opencode.clone

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

const val DEFAULT_TITLE = "Nova conversa"

fun newId(): String = System.nanoTime().toString(36) + (0..99999).random().toString(36)

/**
 * Uma mensagem.
 * role: user | assistant | tool | notice (aviso local, não vai para a API).
 * files: caminhos anexados (separados por \n) em mensagens do usuário.
 * toolCallsJson: chamadas de ferramenta pedidas pelo assistente, em JSON.
 */
data class Msg(
    val id: String = newId(),
    val role: String,
    val content: String,
    val thinking: String = "",
    val error: Boolean = false,
    val streaming: Boolean = false,
    val files: String = "",
    val callId: String = "",
    val toolName: String = "",
    val toolArgs: String = "",
    val toolCallsJson: String = "",
)

/** Uma conversa com histórico completo. */
class Conversation(
    val id: String,
    title: String,
    providerId: String,
    updatedAt: Long,
    initial: List<Msg>,
) {
    var title by mutableStateOf(title)
    var providerId by mutableStateOf(providerId)
    var updatedAt by mutableStateOf(updatedAt)
    val messages: SnapshotStateList<Msg> = mutableStateListOf<Msg>().also { it.addAll(initial) }
}

/** Configurações, chaves, modelos, conversas e arquivos do agente. */
class AppStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("opencode", Context.MODE_PRIVATE)
    private val file = File(ctx.filesDir, "conversations.json")
    private val writer = Executors.newSingleThreadExecutor()

    val keys = mutableStateMapOf<String, String>()
    val models = mutableStateMapOf<String, String>()
    val modelLists = mutableStateMapOf<String, List<String>>()
    val modelStatus = mutableStateMapOf<String, String>()
    val conversations = mutableStateListOf<Conversation>()
    /** caminho do arquivo -> "criado" | "editado" (feito pela IA). */
    val aiFiles = mutableStateMapOf<String, String>()
    /** arquivos marcados para entrar no próximo envio. */
    val attached = mutableStateListOf<String>()

    var providerId by mutableStateOf(prefs.getString("provider", "demo") ?: "demo")
    var customBase by mutableStateOf(prefs.getString("custom_base", "http://192.168.0.10:11434/v1") ?: "")
    var showThinking by mutableStateOf(prefs.getBoolean("show_thinking", true))
    var anthropicThinking by mutableStateOf(prefs.getBoolean("anth_thinking", false))
    var currentId by mutableStateOf(prefs.getString("current", "") ?: "")
    /** Abre e marca os arquivos que a IA criou ou alterou no fim de cada resposta. */
    var autoOpen by mutableStateOf(prefs.getBoolean("auto_open", true))
    /** Caminho que o workspace deve abrir na próxima vez que a tela for mostrada. */
    var openRequest by mutableStateOf<String?>(null)

    init {
        runCatching {
            val o = JSONObject(prefs.getString("keys", "{}") ?: "{}")
            o.keys().asSequence().forEach { keys[it] = o.getString(it) }
        }
        runCatching {
            val m = JSONObject(prefs.getString("models", "{}") ?: "{}")
            m.keys().asSequence().forEach { models[it] = m.getString(it) }
        }
        load()
        if (conversations.isEmpty()) newConversation()
        if (conversations.none { it.id == currentId }) currentId = conversations.first().id
    }

    // ------------------------------------------------------------ provedores
    fun setKey(id: String, key: String) {
        keys[id] = key
        saveSettings()
    }

    fun removeKey(id: String) {
        keys.remove(id)
        saveSettings()
    }

    fun setProvider(id: String) {
        providerId = id
        saveSettings()
    }

    fun modelOf(p: Provider): String = models[p.id]?.trim()?.takeIf { it.isNotEmpty() } ?: p.model

    fun setModel(id: String, model: String) {
        models[id] = model
        saveSettings()
    }

    fun updateCustomBase(base: String) {
        customBase = base
        saveSettings()
    }

    // ------------------------------------------------------------ ajustes
    fun updateShowThinking(v: Boolean) {
        showThinking = v
        saveSettings()
    }

    fun updateAutoOpen(v: Boolean) {
        autoOpen = v
        saveSettings()
    }

    fun requestOpen(path: String) {
        openRequest = path
    }

    fun updateAnthropicThinking(v: Boolean) {
        anthropicThinking = v
        saveSettings()
    }

    // ------------------------------------------------------------ workspace
    fun attach(path: String) {
        if (!attached.contains(path)) attached.add(path)
    }

    fun detach(path: String) {
        attached.remove(path)
    }

    fun clearAttached() {
        attached.clear()
    }

    /** Registra ação da IA sobre um arquivo. "apagado" remove o registro. */
    fun markAi(path: String, action: String) {
        if (action == "apagado") {
            aiFiles.remove(path)
            attached.remove(path)
        } else {
            aiFiles[path] = action
        }
        save()
    }

    fun forgetAi(path: String) {
        aiFiles.remove(path)
        attached.remove(path)
        save()
    }

    // ------------------------------------------------------------ conversas
    fun current(): Conversation =
        conversations.firstOrNull { it.id == currentId } ?: conversations.firstOrNull() ?: newConversation()

    fun newConversation(): Conversation {
        val c = Conversation(newId(), DEFAULT_TITLE, providerId, System.currentTimeMillis(), emptyList())
        conversations.add(0, c)
        currentId = c.id
        save()
        return c
    }

    fun select(id: String) {
        currentId = id
        save()
    }

    fun delete(id: String) {
        ChatEngine.stop(id)
        conversations.removeAll { it.id == id }
        if (conversations.isEmpty()) newConversation()
        else if (currentId == id) currentId = conversations.first().id
        save()
    }

    fun deleteAll() {
        conversations.map { it.id }.forEach { ChatEngine.stop(it) }
        conversations.clear()
        newConversation()
    }

    /** Salva tudo em segundo plano (escrita atômica por arquivo temporário). */
    fun save() {
        val json = encodeAll()
        prefs.edit().putString("current", currentId).apply()
        writer.execute {
            runCatching {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("keys", JSONObject(keys.toMap()).toString())
            .putString("models", JSONObject(models.toMap()).toString())
            .putString("provider", providerId)
            .putString("custom_base", customBase)
            .putBoolean("show_thinking", showThinking)
            .putBoolean("anth_thinking", anthropicThinking)
            .putBoolean("auto_open", autoOpen)
            .apply()
    }

    private fun encodeAll(): String {
        val arr = JSONArray()
        for (c in conversations) {
            val msgs = JSONArray()
            for (m in c.messages) {
                msgs.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("role", m.role)
                        .put("content", m.content)
                        .put("thinking", m.thinking)
                        .put("error", m.error)
                        .put("files", m.files)
                        .put("callId", m.callId)
                        .put("toolName", m.toolName)
                        .put("toolArgs", m.toolArgs)
                        .put("toolCallsJson", m.toolCallsJson)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("title", c.title)
                    .put("providerId", c.providerId)
                    .put("updatedAt", c.updatedAt)
                    .put("messages", msgs)
            )
        }
        val ai = JSONObject()
        aiFiles.forEach { (k, v) -> ai.put(k, v) }
        return JSONObject()
            .put("conversations", arr)
            .put("current", currentId)
            .put("ai_files", ai)
            .toString()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("conversations") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                val ma = c.optJSONArray("messages") ?: JSONArray()
                val msgs = (0 until ma.length()).map { j ->
                    val m = ma.getJSONObject(j)
                    Msg(
                        id = m.optString("id", newId()),
                        role = m.optString("role", "user"),
                        content = m.optString("content", ""),
                        thinking = m.optString("thinking", ""),
                        error = m.optBoolean("error", false),
                        files = m.optString("files", ""),
                        callId = m.optString("callId", ""),
                        toolName = m.optString("toolName", ""),
                        toolArgs = m.optString("toolArgs", ""),
                        toolCallsJson = m.optString("toolCallsJson", ""),
                    )
                }
                conversations.add(
                    Conversation(
                        id = c.getString("id"),
                        title = c.optString("title", DEFAULT_TITLE),
                        providerId = c.optString("providerId", "demo"),
                        updatedAt = c.optLong("updatedAt", 0L),
                        initial = msgs,
                    )
                )
            }
            currentId = root.optString("current", currentId)
            root.optJSONObject("ai_files")?.let { o ->
                o.keys().asSequence().forEach { aiFiles[it] = o.getString(it) }
            }
        }
    }
}

fun currentProvider(store: AppStore): Provider =
    PROVIDERS.firstOrNull { it.id == store.providerId } ?: PROVIDERS[0]

/** (URL base, modelo) efetivos para o provedor. */
fun endpointOf(store: AppStore, p: Provider): Pair<String, String> {
    val base = if (p.id == "custom") store.customBase.trim() else p.baseUrl
    return base to store.modelOf(p)
}
