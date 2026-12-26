package com.opencode.clone

import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class ChatMsg(val role: String, val content: String)

/** Erro HTTP do provedor, com mensagem já explicada em português. */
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
 * Cliente de streaming. Chama [emit] (é-pensamento, texto) a cada pedaço recebido
 * do modelo, em tempo real. Bloqueante: deve rodar em thread de IO.
 */
object Chat {
    fun stream(
        p: Provider,
        base: String,
        model: String,
        key: String,
        msgs: List<ChatMsg>,
        thinking: Boolean,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ) {
        when (p.kind) {
            Kind.DEMO -> demo(msgs, cancelled, emit)
            Kind.OPENAI -> openai(base, model, key, msgs, cancelled, emit)
            Kind.ANTHROPIC -> anthropic(base, model, key, msgs, thinking, cancelled, emit)
        }
    }

    // ------------------------------------------------------------ demo offline
    private fun demo(msgs: List<ChatMsg>, cancelled: () -> Boolean, emit: (Boolean, String) -> Unit) {
        val last = msgs.lastOrNull { it.role == "user" }?.content.orEmpty()
        for (w in "Analisando: $last".split(" ")) {
            if (cancelled()) return
            emit(true, "$w ")
            Thread.sleep(40)
        }
        val answer = "(Modo demo) Você disse: \"$last\". Escolha um provedor na aba Provedores e cole a API key para respostas reais."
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
        msgs: List<ChatMsg>,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ) {
        val arr = JSONArray()
        msgs.forEach { arr.put(JSONObject().put("role", it.role).put("content", it.content)) }
        val body = JSONObject().put("model", model).put("messages", arr).put("stream", true)
        val headers = if (key.isNotEmpty()) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val conn = open("${base.trimEnd('/')}/chat/completions", headers, body)
        try {
            if (conn.contentType.orEmpty().contains("text/event-stream")) {
                readSse(conn, cancelled) { data ->
                    val o = JSONObject(data)
                    o.optJSONObject("error")?.let { throw ChatHttpException(0, it.optString("message", "erro no stream")) }
                    val d = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return@readSse
                    str(d, "reasoning_content").let { if (it.isNotEmpty()) emit(true, it) }
                    str(d, "reasoning").let { if (it.isNotEmpty()) emit(true, it) }
                    str(d, "content").let { if (it.isNotEmpty()) emit(false, it) }
                }
            } else {
                // provedor ignorou stream: lê a resposta inteira de uma vez
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val m = JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                str(m, "reasoning_content").let { if (it.isNotEmpty()) emit(true, it) }
                emit(false, str(m, "content"))
            }
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------ Anthropic
    private fun anthropic(
        base: String,
        model: String,
        key: String,
        msgs: List<ChatMsg>,
        thinking: Boolean,
        cancelled: () -> Boolean,
        emit: (Boolean, String) -> Unit,
    ) {
        val system = msgs.filter { it.role == "system" }.joinToString("\n") { it.content }
        val arr = JSONArray()
        msgs.filter { it.role != "system" }.forEach { arr.put(JSONObject().put("role", it.role).put("content", it.content)) }
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", if (thinking) 8192 else 2048)
            .put("messages", arr)
            .put("stream", true)
        if (system.isNotEmpty()) body.put("system", system)
        if (thinking) body.put("thinking", JSONObject().put("type", "enabled").put("budget_tokens", 4096))
        val headers = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
        val conn = open("${base.trimEnd('/')}/messages", headers, body)
        try {
            if (conn.contentType.orEmpty().contains("text/event-stream")) {
                readSse(conn, cancelled) { data ->
                    val o = JSONObject(data)
                    when (o.optString("type")) {
                        "error" -> throw ChatHttpException(0, o.optJSONObject("error")?.optString("message") ?: data)
                        "content_block_delta" -> {
                            val d = o.optJSONObject("delta") ?: return@readSse
                            when (d.optString("type")) {
                                "text_delta" -> emit(false, str(d, "text"))
                                "thinking_delta" -> emit(true, str(d, "thinking"))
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
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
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

    private fun httpMessage(code: Int, body: String): String {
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
