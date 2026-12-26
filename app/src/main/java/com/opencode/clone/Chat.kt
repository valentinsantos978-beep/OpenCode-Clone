package com.opencode.clone

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ChatMsg(val role: String, val content: String)

/** Cliente HTTP do chat. Roda em thread de IO (chamado pelo app com Dispatchers.IO). */
object Chat {
    fun complete(p: Provider, baseUrl: String, model: String, key: String, msgs: List<ChatMsg>): String =
        when (p.kind) {
            Kind.DEMO -> demo(msgs)
            Kind.OPENAI -> openai(baseUrl, model, key, msgs)
            Kind.ANTHROPIC -> anthropic(baseUrl, model, key, msgs)
        }

    private fun demo(msgs: List<ChatMsg>): String {
        val last = msgs.lastOrNull { it.role == "user" }?.content.orEmpty()
        return "(Modo demo) Você disse: \"$last\".\n\nEscolha um provedor na aba Provedores, cole a API key e as respostas virão de verdade."
    }

    private fun openai(base: String, model: String, key: String, msgs: List<ChatMsg>): String {
        val arr = JSONArray()
        msgs.forEach { arr.put(JSONObject().put("role", it.role).put("content", it.content)) }
        val body = JSONObject().put("model", model).put("messages", arr).put("stream", false)
        val headers = if (key.isNotEmpty()) mapOf("Authorization" to "Bearer $key") else emptyMap()
        val text = post("${base.trimEnd('/')}/chat/completions", headers, body)
        return JSONObject(text).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    }

    private fun anthropic(base: String, model: String, key: String, msgs: List<ChatMsg>): String {
        val system = msgs.filter { it.role == "system" }.joinToString("\n") { it.content }
        val arr = JSONArray()
        msgs.filter { it.role != "system" }.forEach {
            arr.put(JSONObject().put("role", it.role).put("content", it.content))
        }
        val body = JSONObject().put("model", model).put("max_tokens", 1024).put("messages", arr)
        if (system.isNotEmpty()) body.put("system", system)
        val headers = mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
        val text = post("${base.trimEnd('/')}/messages", headers, body)
        return JSONObject(text).getJSONArray("content").getJSONObject(0).getString("text")
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${text.take(300)}")
            return text
        } finally {
            conn.disconnect()
        }
    }
}
