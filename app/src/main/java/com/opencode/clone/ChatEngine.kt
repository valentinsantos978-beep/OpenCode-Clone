package com.opencode.clone

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicBoolean

/** Um pedaço de texto chegando do modelo (pensamento ou resposta). */
private data class Delta(val thinking: Boolean, val text: String)

/** true enquanto o app está visível. Usado para decidir se manda notificação. */
object Foreground {
    @Volatile
    var visible: Boolean = false
}

/**
 * Motor de geração. Roda em escopo próprio (não preso à tela), então a resposta
 * continua mesmo com o app minimizado. Atualiza a tela em lotes (~25 vezes por segundo)
 * para ficar fluido sem recompor a cada token.
 */
object ChatEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** conversa id -> gerando agora (observável pela tela). */
    val busy = mutableStateMapOf<String, Boolean>()
    private val jobs = HashMap<String, Job>()
    private val stops = HashMap<String, AtomicBoolean>()

    fun stop(id: String) {
        stops[id]?.set(true)
        jobs[id]?.cancel()
    }

    /** Gera de novo a última resposta (usa a última mensagem do usuário). */
    fun regenerate(store: AppStore, conv: Conversation) = send(store, conv, null)

    /** Envia [text] (ou regenera, se for null) e faz streaming da resposta. */
    fun send(store: AppStore, conv: Conversation, text: String?) {
        if (busy[conv.id] == true) return
        val msgs = conv.messages
        // remove erros anteriores antes de tentar de novo
        while (msgs.isNotEmpty() && msgs.last().error) msgs.removeAt(msgs.lastIndex)
        if (text != null) {
            msgs.add(Msg(role = "user", content = text))
        } else if (msgs.lastOrNull()?.role != "user") {
            return
        }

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

        val history = msgs.filter { !it.error && it.content.isNotEmpty() }.map { ChatMsg(it.role, it.content) }
        val placeholder = Msg(role = "assistant", content = "", streaming = true)
        msgs.add(placeholder)

        val (base, model) = endpointOf(store, p)
        val stop = AtomicBoolean(false)
        val thinkingOn = store.anthropicThinking
        val ch = Channel<Delta>(Channel.UNLIMITED)
        stops[conv.id] = stop
        busy[conv.id] = true

        val job = scope.launch(start = CoroutineStart.LAZY) {
            var error: String? = null
            val sbText = StringBuilder()
            val sbThink = StringBuilder()

            // produtor: thread de rede, empurra pedaços para o canal
            val producer = launch(Dispatchers.IO) {
                try {
                    Chat.stream(p, base, model, key, history, thinkingOn, { stop.get() }) { th, t ->
                        ch.trySend(Delta(th, t))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = friendlyError(e)
                } finally {
                    ch.close()
                }
            }

            try {
                // consumidor (thread principal): aplica em lotes
                while (true) {
                    val first = ch.receiveCatching().getOrNull() ?: break
                    absorb(first, sbText, sbThink)
                    while (true) {
                        val more = ch.tryReceive().getOrNull() ?: break
                        absorb(more, sbText, sbThink)
                    }
                    replace(conv, placeholder.id, Msg(placeholder.id, "assistant", sbText.toString(), sbThink.toString(), false, true))
                    delay(40)
                }
                producer.join()
            } finally {
                // roda sempre: terminou, deu erro ou foi parado
                val err = error
                val stopped = stop.get()
                val content = when {
                    err == null -> sbText.toString()
                    sbText.isEmpty() -> "⚠ $err"
                    else -> "$sbText\n\n⚠ $err"
                }
                replace(conv, placeholder.id, Msg(placeholder.id, "assistant", content, sbThink.toString(), err != null, false))
                busy.remove(conv.id)
                jobs.remove(conv.id)
                stops.remove(conv.id)
                if (conv.title == DEFAULT_TITLE) conv.title = titleFrom(conv.messages)
                conv.updatedAt = System.currentTimeMillis()
                store.save()
                if (err == null && !stopped && !Foreground.visible) {
                    Notifier.done(Graph.app, conv.title, content.take(120).ifBlank { "Resposta pronta" })
                }
            }
        }
        jobs[conv.id] = job
        job.start()
    }

    private fun absorb(d: Delta, text: StringBuilder, think: StringBuilder) {
        if (d.thinking) think.append(d.text) else text.append(d.text)
    }

    private fun replace(conv: Conversation, id: String, m: Msg) {
        val i = conv.messages.indexOfFirst { it.id == id }
        if (i >= 0) conv.messages[i] = m
    }

    private fun titleFrom(msgs: List<Msg>): String {
        val first = msgs.firstOrNull { it.role == "user" }?.content?.trim().orEmpty()
        if (first.isEmpty()) return DEFAULT_TITLE
        return if (first.length > 40) first.take(40) + "…" else first
    }
}
