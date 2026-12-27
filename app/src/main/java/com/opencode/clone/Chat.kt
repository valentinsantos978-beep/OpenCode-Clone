package com.opencode.clone

import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Mensagem no formato enviado às APIs. */
data class ApiMsg(
    val role: String,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String = "",
    val toolName: String = "",
)

/** Chamada de ferramenta pedida pelo modelo. [args] é JSON em texto. */
data class ToolCall(val id: String, val name: String, val args: String)

/** Descrição de uma ferramenta enviada ao modelo. */
class ToolSpec(val name: String, val description: String, val schema: JSONObject)

class ChatHttpException(val code: Int, message: String) : Exception(message)

/** Mensagem curta e útil para mostrar no chat. */
fun friendlyError(e: Throwable): String = when (e) {
    is ChatHttpException -> e.message ?: "Erro HTTP ${e.code}"
    is SocketTimeoutException -> "Tempo esgotado: o servidor demorou para responder."
    is UnknownHostException -> "Sem internet ou endereço do servidor inválido."
    is ConnectException -> "Não consegui conectar. Para servidores locais use o IP do PC na rede Wi-Fi, não localhost."
    is SSLException -> "Falha na conexão segura (SSL)."
    else -> e.message ?: e.javaClass.simpleName
}

/**
 * Cliente de streaming. [emit] recebe (é-pensamento, pedaço) em tempo real.
 * Devolve as chamadas de ferramenta pedidas pelo modelo neste turno.
 * Bloqueante: deve rodar em thread de IO.
 */
object Chat {
    fun stream(
        p: Provider,
        base: String,
        model: String,
        key: String,
        msgs: List<ApiMsg>,
        thinking: Boolean,
        tools: List<ToolSpec>,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ): List<ToolCall> = when (p.kind) {
        Kind.DEMO -> {
            demo(msgs, cancelled, emit)
            emptyList()
        }
        Kind.OPENAI -> openai(base, model, key, msgs, tools, cancelled, emit)
        Kind.ANTHROPIC -> anthropic(base, model, key, msgs, thinking, tools, cancelled, emit)
    }

    // ------------------------------------------------------------ demo offline
    private fun demo(msgs: List<ApiMsg>, cancelled: () -> Boolean, emit: (Boolean, String) -> Unit) {
        val last = msgs.lastOrNull { it.role == "user" }?.content.orEmpty()
        val answer = "(Modo demo) Você disse: \"${last.take(300)}\". " +
            "Escolha um provedor na aba Provedores, cole a API key e o agente poderá usar ferramentas de verdade."
        for (w in answer.split(" ")) {
            if (cancelled()) return
            emit(false, "$w ")
            Thread.sleep(35)
        }
    }

    // ------------------------------------------------------------ OpenAI-compatível
    private fun openai(
        base: String,
        model: String,
        key: String,
        msgs: List<ApiMsg>,
        tools: List<ToolSpec>,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ): List<ToolCall> {
        val arr = JSONArray()
        msgs.forEach { arr.put(openaiMsg(it)) }
        val body = JSONObject().put("model", model).put("messages", arr).put("stream", true)
        if (tools.isNotEmpty()) body.put("tools", openaiTools(tools))
        val headers = if (key.isNotEmpty()) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val conn = open("${base.trimEnd('/')}/chat/completions", headers, body)
        val calls = LinkedHashMap<Int, Array<String>>()
        try {
            if (conn.contentType.orEmpty().contains("text/event-stream")) {
                readSse(conn, cancelled) { data ->
                    val o = JSONObject(data)
                    o.optJSONObject("error")?.let { throw ChatHttpException(0, it.optString("message", "erro no stream")) }
                    val d = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return@readSse
                    val r1 = str(d, "reasoning_content")
                    if (r1.isNotEmpty()) emit(true, r1)
                    val r2 = str(d, "reasoning")
                    if (r2.isNotEmpty()) emit(true, r2)
                    val c = str(d, "content")
                    if (c.isNotEmpty()) emit(false, c)
                    collectOpenAiCalls(d.optJSONArray("tool_calls"), calls)
                }
            } else {
                // provedor ignorou stream: lê a resposta inteira de uma vez
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val m = JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                val r1 = str(m, "reasoning_content")
                if (r1.isNotEmpty()) emit(true, r1)
                val c = str(m, "content")
                if (c.isNotEmpty()) emit(false, c)
                collectOpenAiCalls(m.optJSONArray("tool_calls"), calls)
            }
        } finally {
            conn.disconnect()
        }
        return calls.entries.sortedBy { it.key }.map { (_, v) ->
            ToolCall(v[0].ifEmpty { "call_${newId()}" }, v[1], v[2].ifBlank { "{}" })
        }
    }

    private fun openaiMsg(m: ApiMsg): JSONObject = when {
        m.role == "tool" -> JSONObject()
            .put("role", "tool")
            .put("tool_call_id", m.toolCallId)
            .put("content", m.content)
        m.toolCalls.isNotEmpty() -> {
            val tc = JSONArray()
            m.toolCalls.forEach { c ->
                tc.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("type", "function")
                        .put("function", JSONObject().put("name", c.name).put("arguments", c.args.ifBlank { "{}" }))
                )
            }
            JSONObject()
                .put("role", "assistant")
                .put("content", if (m.content.isEmpty()) JSONObject.NULL else m.content)
                .put("tool_calls", tc)
        }
        else -> JSONObject().put("role", m.role).put("content", m.content)
    }

    private fun openaiTools(tools: List<ToolSpec>): JSONArray {
        val a = JSONArray()
        tools.forEach {
            a.put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", it.name)
                            .put("description", it.description)
                            .put("parameters", it.schema)
                    )
            )
        }
        return a
    }

    /** Junta os pedaços de tool_calls (podem chegar fatiados em vários eventos). */
    private fun collectOpenAiCalls(arr: JSONArray?, calls: MutableMap<Int, Array<String>>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            val slot = calls.getOrPut(t.optInt("index", i)) { arrayOf("", "", "") }
            val id = t.optString("id")
            if (id.isNotEmpty()) slot[0] = id
            val f = t.optJSONObject("function") ?: continue
            val name = f.optString("name")
            if (name.isNotEmpty()) slot[1] = name
            slot[2] = slot[2] + f.optString("arguments")
        }
    }

    // ------------------------------------------------------------ Anthropic
    private fun anthropic(
        base: String,
        model: String,
        key: String,
        msgs: List<ApiMsg>,
        thinking: Boolean,
        tools: List<ToolSpec>,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ): List<ToolCall> {
        val system = msgs.filter { it.role == "system" }.joinToString("\n") { it.content }
        val arr = JSONArray()
        var toolUser: JSONObject? = null
        for (m in msgs) {
            if (m.role == "system") continue
            if (m.role == "tool") {
                // resultados de ferramenta vão juntos numa mensagem de usuário
                val block = JSONObject()
                    .put("type", "tool_result")
                    .put("tool_use_id", m.toolCallId)
                    .put("content", m.content)
                val cur = toolUser ?: JSONObject().put("role", "user").put("content", JSONArray()).also {
                    arr.put(it)
                    toolUser = it
                }
                cur.getJSONArray("content").put(block)
                continue
            }
            toolUser = null
            if (m.toolCalls.isNotEmpty()) {
                val content = JSONArray()
                if (m.content.isNotEmpty()) content.put(JSONObject().put("type", "text").put("text", m.content))
                m.toolCalls.forEach { c ->
                    val input = runCatching { JSONObject(c.args) }.getOrElse { JSONObject() }
                    content.put(
                        JSONObject().put("type", "tool_use").put("id", c.id).put("name", c.name).put("input", input)
                    )
                }
                arr.put(JSONObject().put("role", "assistant").put("content", content))
            } else {
                arr.put(JSONObject().put("role", m.role).put("content", m.content))
            }
        }
        // raciocínio estendido não é combinado com ferramentas (exige reenviar assinaturas)
        val useThinking = thinking && tools.isEmpty()
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", if (useThinking) 8192 else 4096)
            .put("messages", arr)
            .put("stream", true)
        if (system.isNotEmpty()) body.put("system", system)
        if (useThinking) body.put("thinking", JSONObject().put("type", "enabled").put("budget_tokens", 4096))
        if (tools.isNotEmpty()) {
            val ta = JSONArray()
            tools.forEach {
                ta.put(
                    JSONObject()
                        .put("name", it.name)
                        .put("description", it.description)
                        .put("input_schema", it.schema)
                )
            }
            body.put("tools", ta)
        }
        val headers = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
        val conn = open("${base.trimEnd('/')}/messages", headers, body)
        val blocks = LinkedHashMap<Int, Array<String>>()
        try {
            if (conn.contentType.orEmpty().contains("text/event-stream")) {
                readSse(conn, cancelled) { data ->
                    val o = JSONObject(data)
                    when (o.optString("type")) {
                        "error" -> throw ChatHttpException(0, o.optJSONObject("error")?.optString("message") ?: data)
                        "content_block_start" -> {
                            val cb = o.optJSONObject("content_block") ?: return@readSse
                            if (cb.optString("type") == "tool_use") {
                                blocks[o.optInt("index")] = arrayOf(cb.optString("id"), cb.optString("name"), "")
                            }
                        }
                        "content_block_delta" -> {
                            val d = o.optJSONObject("delta") ?: return@readSse
                            when (d.optString("type")) {
                                "text_delta" -> emit(false, str(d, "text"))
                                "thinking_delta" -> emit(true, str(d, "thinking"))
                                "input_json_delta" -> {
                                    val slot = blocks[o.optInt("index")]
                                    if (slot != null) slot[2] = slot[2] + str(d, "partial_json")
                                }
                            }
                        }
                    }
                }
            } else {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val content = JSONObject(text).getJSONArray("content")
                for (i in 0 until content.length()) {
                    val b = content.getJSONObject(i)
                    when (b.optString("type")) {
                        "thinking" -> emit(true, str(b, "thinking"))
                        "text" -> emit(false, str(b, "text"))
                        "tool_use" -> blocks[i] = arrayOf(
                            b.optString("id"),
                            b.optString("name"),
                            b.optJSONObject("input")?.toString() ?: "{}"
                        )
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        return blocks.entries.sortedBy { it.key }.map { (_, v) -> ToolCall(v[0], v[1], v[2].ifBlank { "{}" }) }
    }

    // ------------------------------------------------------------ utilitários HTTP
    private fun str(o: JSONObject, k: String): String = if (o.isNull(k)) "" else o.optString(k, "")

    private fun open(url: String, headers: Map<String, String>, body: JSONObject): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream, application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            throw ChatHttpException(code, httpMessage(code, text))
        }
        return conn
    }

    /** Lê eventos SSE ("data: ..."), um por linha, até o fim ou [DONE]. */
    private fun readSse(conn: HttpURLConnection, cancelled: () -> Boolean, onData: (String) -> Unit) {
        conn.inputStream.bufferedReader().use { r ->
            while (!cancelled()) {
                val line = r.readLine() ?: break
                if (line.startsWith("data:")) {
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isNotEmpty()) onData(data)
                }
            }
        }
    }

    fun httpMessage(code: Int, body: String): String {
        val server = runCatching {
            JSONObject(body).let { o ->
                o.optJSONObject("error")?.optString("message") ?: o.optString("message", "")
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: body.take(200)
        val hint = when (code) {
            400 -> "requisição recusada (modelo ou recurso não suportado)"
            401, 403 -> "chave inválida ou sem permissão"
            404 -> "endereço ou modelo não encontrado"
            408 -> "tempo esgotado"
            429 -> "limite de uso atingido, tente de novo em instantes"
            in 500..599 -> "erro no servidor do provedor"
            else -> "erro"
        }
        return "HTTP $code · $hint" + if (server.isNotBlank()) ": $server" else ""
    }
}
