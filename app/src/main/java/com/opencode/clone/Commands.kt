package com.opencode.clone

/** Comandos com barra (/) digitados no campo de mensagem. Rodam localmente, sem gastar tokens. */
object Commands {
    /** comando -> descrição (mostrado nas sugestões). */
    val LIST: List<Pair<String, String>> = listOf(
        "/ajuda" to "lista os comandos",
        "/novo" to "nova conversa",
        "/limpar" to "apaga as mensagens desta conversa",
        "/apagar" to "apaga esta conversa",
        "/modelo" to "mostra ou troca o modelo: /modelo nome",
        "/provedor" to "troca o provedor: /provedor nome",
        "/arquivos" to "abre o workspace",
        "/anexar" to "anexa um arquivo: /anexar caminho",
        "/ferramentas" to "lista as ferramentas do agente",
        "/executar" to "roda um comando no shell: /executar comando",
        "/pensar" to "mostra ou esconde o raciocínio: /pensar on|off",
        "/parar" to "para a resposta atual",
    )

    class Result(val openFiles: Boolean = false)

    fun handle(input: String, store: AppStore, conv: Conversation): Result {
        val parts = input.trim().split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrElse(1) { "" }.trim()

        fun notice(t: String) {
            conv.messages.add(Msg(role = "notice", content = t))
            store.save()
        }

        return when (cmd) {
            "/ajuda", "/help" -> {
                notice(LIST.joinToString("\n") { "${it.first} — ${it.second}" })
                Result()
            }
            "/novo", "/new" -> {
                store.newConversation()
                Result()
            }
            "/limpar", "/clear" -> {
                conv.messages.clear()
                store.save()
                Result()
            }
            "/apagar", "/delete" -> {
                store.delete(conv.id)
                Result()
            }
            "/modelo", "/model" -> {
                val p = currentProvider(store)
                if (arg.isEmpty()) {
                    notice("Modelo atual de ${p.name}: ${store.modelOf(p)}")
                } else {
                    store.setModel(p.id, arg)
                    notice("Modelo de ${p.name}: $arg")
                }
                Result()
            }
            "/provedor", "/provider" -> {
                val found = PROVIDERS.firstOrNull { it.id.equals(arg, true) }
                    ?: PROVIDERS.firstOrNull { it.name.contains(arg, true) }
                if (found == null) {
                    notice("Provedor não encontrado: $arg")
                } else {
                    store.setProvider(found.id)
                    notice("Provedor: ${found.name}")
                }
                Result()
            }
            "/arquivos", "/files" -> Result(openFiles = true)
            "/anexar", "/attach" -> {
                if (arg.isEmpty()) {
                    notice("Use /anexar caminho/do/arquivo")
                } else {
                    val f = runCatching { Workspace.resolve(arg) }.getOrNull()
                    if (f == null || !f.isFile) {
                        notice("Arquivo não encontrado: $arg")
                    } else {
                        store.attach(Workspace.rel(f))
                        notice("Anexado ao próximo envio: ${Workspace.rel(f)}")
                    }
                }
                Result()
            }
            "/ferramentas", "/tools" -> {
                notice(Tools.specs.joinToString("\n") { "• ${it.name} — ${it.description}" })
                Result()
            }
            "/executar", "/run" -> {
                if (arg.isEmpty()) notice("Use /executar comando") else ChatEngine.runLocal(store, conv, arg)
                Result()
            }
            "/pensar", "/think" -> {
                when (arg.lowercase()) {
                    "on", "ligar", "sim" -> store.updateShowThinking(true)
                    "off", "desligar", "não", "nao" -> store.updateShowThinking(false)
                    else -> notice("Use /pensar on ou /pensar off")
                }
                Result()
            }
            "/parar", "/stop" -> {
                ChatEngine.stop(conv.id)
                Result()
            }
            else -> {
                notice("Comando desconhecido: $cmd. Digite /ajuda para ver a lista.")
                Result()
            }
        }
    }
}
