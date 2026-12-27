package com.opencode.clone

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/** true enquanto o app está visível. Usado para decidir se manda notificação. */
object Foreground {
    @Volatile
    var visible: Boolean = false
}

/**
 * Motor do agente. Roda em escopo próprio (não preso à tela), então continua
 * mesmo com o app minimizado. Faz o ciclo: modelo -> ferramentas -> modelo,
 * até o modelo responder sem pedir ferramenta (ou até o limite de passos).
 */
object ChatEngine {
    private const val MAX_STEPS = 25
    private const val SYSTEM_PROMPT =
        "Você é o OpenCode, um agente de programação que roda dentro de um app Android. " +
            "Você tem ferramentas para listar, ler, criar, editar e apagar arquivos do workspace, " +
            "buscar arquivos e texto, rodar comandos no shell e baixar páginas. " +
            "Use as ferramentas para executar a tarefa em vez de só descrever. " +
            "Responda em português. Use blocos de código com a linguagem indicada."

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val busy = mutableStateMapOf<String, Boolean>()
    private val stops = HashMap<String, AtomicBoolean>()

    fun stop(id: String) {
        stops[id]?.set(true)
    }

    fun regenerate(store: AppStore, conv: Conversation) = send(store, conv, null, emptyList())

    /** Envia [text] (ou tenta de novo, se null) com os arquivos [files] anexados. */
    fun send(store: AppStore, conv: Conversation, text: String?, files: List<String>) {
        if (busy[conv.id] == true) return
        val msgs = conv.messages
        if (text == null) {
            // tentar de novo: descarta o que veio depois da última mensagem do usuário
            while (msgs.isNotEmpty() && msgs.last().role != "user") msgs.removeAt(msgs.lastIndex)
            if (msgs.isEmpty()) return
        } else {
            msgs.add(Msg(role = "user", content = text, files = files.joinToString("\n")))
        }

        conv.providerId = store.providerId
        val p = PROVIDERS.firstOrNull { it.id == conv.providerId } ?: PROVIDERS[0]
        val key = store.keys[p.id].orEmpty()
        if (p.keyRequired && key.isEmpty()) {
            msgs.add(
                Msg(
                    role = "assistant",
                    content = "Falta a API key de ${p.name}. Vá em Provedores, cole a chave e toque em Salvar.",
                    error = true,
                )
            )
            store.save()
            return
        }
        val stop = AtomicBoolean(false)
        stops[conv.id] = stop
        busy[conv.id] = true
        scope.launch { agent(store, conv, p, key, stop) }
    }

    /** Roda um comando do shell direto (/executar) e mostra o resultado como aviso. */
    fun runLocal(store: AppStore, conv: Conversation, cmd: String) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { Tools.run("bash", JSONObject().put("command", cmd).toString()) }
            res.touched.forEach { (path, action) -> store.markAi(path, action) }
            conv.messages.add(Msg(role = "notice", content = "$ $cmd\n${res.output}"))
            store.save()
        }
    }

    private suspend fun agent(store: AppStore, conv: Conversation, p: Provider, key: String, stop: AtomicBoolean) {
        val (base, model) = endpointOf(store, p)
        var failure: String? = null
        val turnFiles = LinkedHashSet<String>()
        try {
            for (step in 0 until MAX_STEPS) {
                if (stop.get()) break
                val placeholder = Msg(role = "assistant", content = "", streaming = true)
                conv.messages.add(placeholder)
                val pid = placeholder.id
                val lock = Any()
                val sbText = StringBuilder()
                val sbThink = StringBuilder()
                val history = history(conv.messages.dropLast(1), p)
                val tools = if (p.kind == Kind.DEMO) emptyList() else Tools.specs

                val calls: List<ToolCall> = coroutineScope {
                    // atualiza a tela ~22 vezes por segundo, em vez de a cada token
                    val ticker = launch {
                        while (true) {
                            delay(45)
                            flush(conv, pid, lock, sbText, sbThink)
                        }
                    }
                    try {
                        withContext(Dispatchers.IO) {
                            Chat.stream(
                                p, base, model, key, history, store.anthropicThinking, tools, { stop.get() }
                            ) { th, t ->
                                synchronized(lock) {
                                    if (th) sbThink.append(t) else sbText.append(t)
                                }
                            }
                        }
                    } finally {
                        ticker.cancel()
                    }
                }

                val text = synchronized(lock) { sbText.toString() }
                val think = synchronized(lock) { sbThink.toString() }
                val idx = conv.messages.indexOfFirst { it.id == pid }
                if (idx >= 0) {
                    if (text.isEmpty() && think.isEmpty() && calls.isEmpty() && stop.get()) {
                        conv.messages.removeAt(idx)
                    } else {
                        conv.messages[idx] = conv.messages[idx].copy(
                            content = text,
                            thinking = think,
                            streaming = false,
                            toolCallsJson = encodeCalls(calls),
                        )
                    }
                }
                if (calls.isEmpty()) break

                for (c in calls) {
                    val res = if (stop.get()) {
                        ToolResult("Cancelado pelo usuário antes de executar.")
                    } else {
                        withContext(Dispatchers.IO) { Tools.run(c.name, c.args) }
                    }
                    res.touched.forEach { (path, action) ->
                        store.markAi(path, action)
                        if (action != "apagado") turnFiles.add(path)
                    }
                    conv.messages.add(
                        Msg(role = "tool", content = res.output, callId = c.id, toolName = c.name, toolArgs = c.args)
                    )
                }
                store.save()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = friendlyError(e)
        } finally {
            closeStreaming(conv, failure)
            busy.remove(conv.id)
            stops.remove(conv.id)
            if (conv.title == DEFAULT_TITLE) conv.title = titleFrom(conv.messages)
            conv.updatedAt = System.currentTimeMillis()
            store.save()
            if (turnFiles.isNotEmpty() && store.autoOpen) {
                turnFiles.take(5).forEach { store.attach(it) }
                store.requestOpen(turnFiles.last())
            }
            val last = conv.messages.lastOrNull { it.role == "assistant" && !it.error && it.content.isNotBlank() }
            if (failure == null && !stop.get() && last != null && !Foreground.visible) {
                Notifier.done(Graph.app, conv.title, last.content.take(120))
            }
        }
    }

    private fun flush(conv: Conversation, id: String, lock: Any, text: StringBuilder, think: StringBuilder) {
        val t = synchronized(lock) { text.toString() }
        val th = synchronized(lock) { think.toString() }
        val i = conv.messages.indexOfFirst { it.id == id }
        if (i < 0) return
        val m = conv.messages[i]
        if (m.content != t || m.thinking != th) conv.messages[i] = m.copy(content = t, thinking = th)
    }

    /** Fecha a mensagem em streaming (terminou, parou ou deu erro). */
    private fun closeStreaming(conv: Conversation, failure: String?) {
        val i = conv.messages.indexOfLast { it.streaming }
        if (i < 0) return
        val m = conv.messages[i]
        if (failure == null && m.content.isEmpty() && m.thinking.isEmpty()) {
            conv.messages.removeAt(i)
            return
        }
        conv.messages[i] = when {
            failure == null -> m.copy(streaming = false)
            m.content.isEmpty() -> m.copy(streaming = false, content = "⚠ $failure", error = true)
            else -> m.copy(streaming = false, content = m.content + "\n\n⚠ $failure")
        }
    }

    /** Histórico no formato da API. Avisos locais ficam de fora. */
    private fun history(msgs: List<Msg>, p: Provider): List<ApiMsg> {
        val out = ArrayList<ApiMsg>()
        if (p.kind != Kind.DEMO) out.add(ApiMsg("system", SYSTEM_PROMPT))
        for (m in msgs) {
            if (m.error || m.streaming) continue
            when (m.role) {
                "user" -> out.add(ApiMsg("user", withFiles(m)))
                "assistant" -> {
                    val calls = decodeCalls(m.toolCallsJson)
                    if (m.content.isEmpty() && calls.isEmpty()) continue
                    out.add(ApiMsg("assistant", m.content, calls))
                }
                "tool" -> out.add(ApiMsg("tool", m.content, toolCallId = m.callId, toolName = m.toolName))
            }
        }
        return out
    }

    /** Anexa o conteúdo atual dos arquivos marcados à mensagem enviada ao modelo. */
    private fun withFiles(m: Msg): String {
        if (m.files.isEmpty()) return m.content
        val sb = StringBuilder(m.content)
        m.files.split("\n").filter { it.isNotBlank() }.forEach { path ->
            val f = runCatching { Workspace.resolve(path) }.getOrNull()
            if (f != null && f.isFile) {
                val body = runCatching { f.readText().take(30_000) }.getOrDefault("(não foi possível ler)")
                sb.append("\n\n<arquivo caminho=\"").append(path).append("\">\n")
                sb.append(body).append("\n</arquivo>")
            }
        }
        return sb.toString()
    }

    private fun encodeCalls(calls: List<ToolCall>): String {
        if (calls.isEmpty()) return ""
        val a = JSONArray()
        calls.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("args", it.args)) }
        return a.toString()
    }

    private fun decodeCalls(json: String): List<ToolCall> {
        if (json.isEmpty()) return emptyList()
        val a = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            ToolCall(o.optString("id"), o.optString("name"), o.optString("args"))
        }
    }

    private fun titleFrom(msgs: List<Msg>): String {
        val first = msgs.firstOrNull { it.role == "user" }?.content?.trim().orEmpty()
        if (first.isEmpty()) return DEFAULT_TITLE
        return if (first.length > 40) first.take(40) + "…" else first
    }
}
