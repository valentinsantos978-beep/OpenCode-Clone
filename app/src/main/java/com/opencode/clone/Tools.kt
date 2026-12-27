package com.opencode.clone

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Pasta de trabalho do agente: filesDir/workspace. Nada sai dela. */
object Workspace {
    val root: File by lazy { File(Graph.app.filesDir, "workspace").apply { mkdirs() } }

    /** Converte um caminho relativo em arquivo dentro do workspace (recusa "..", links para fora). */
    fun resolve(path: String): File {
        val clean = path.trim().trimStart('/')
        val f = (if (clean.isEmpty()) root else File(root, clean)).canonicalFile
        val base = root.canonicalPath
        if (f.path != base && !f.path.startsWith(base + File.separator)) {
            throw IllegalArgumentException("caminho fora do workspace")
        }
        return f
    }

    fun rel(f: File): String = f.canonicalFile.relativeTo(root.canonicalFile).path

    fun all(limit: Int = 5000): List<File> =
        root.walkTopDown()
            .onEnter { it == root || !it.name.startsWith(".") }
            .filter { it.isFile }
            .take(limit)
            .toList()

    fun snapshot(): Map<String, Long> = all().associate { rel(it) to it.lastModified() * 31 + it.length() }
}

/** Resultado de uma ferramenta: texto para o modelo e arquivos afetados (caminho, ação). */
class ToolResult(val output: String, val touched: List<Pair<String, String>> = emptyList())

/** Ferramentas do agente. Todas operam dentro do workspace. */
object Tools {
    private const val MAX_OUT = 12_000

    private fun prop(type: String, desc: String): JSONObject =
        JSONObject().put("type", type).put("description", desc)

    private fun params(required: List<String>, vararg props: Pair<String, JSONObject>): JSONObject {
        val p = JSONObject()
        props.forEach { p.put(it.first, it.second) }
        return JSONObject()
            .put("type", "object")
            .put("properties", p)
            .put("required", JSONArray(required))
    }

    val specs: List<ToolSpec> = listOf(
        ToolSpec(
            "list_dir", "Lista arquivos e pastas de uma pasta do workspace.",
            params(emptyList(), "path" to prop("string", "Pasta relativa; vazio = raiz")),
        ),
        ToolSpec(
            "read_file",
            "Lê um arquivo de texto com número das linhas. Use offset e limit em arquivos grandes.",
            params(
                listOf("path"),
                "path" to prop("string", "Caminho relativo do arquivo"),
                "offset" to prop("integer", "Linha inicial (1 = primeira)"),
                "limit" to prop("integer", "Quantas linhas (máximo 2000)"),
            ),
        ),
        ToolSpec(
            "write_file", "Cria ou sobrescreve um arquivo com o conteúdo completo.",
            params(
                listOf("path", "content"),
                "path" to prop("string", "Caminho relativo"),
                "content" to prop("string", "Conteúdo completo do arquivo"),
            ),
        ),
        ToolSpec(
            "edit_file",
            "Troca um trecho exato de um arquivo. old_string precisa existir e ser único, ou use replace_all.",
            params(
                listOf("path", "old_string", "new_string"),
                "path" to prop("string", "Caminho relativo"),
                "old_string" to prop("string", "Trecho exato atual"),
                "new_string" to prop("string", "Novo trecho"),
                "replace_all" to prop("boolean", "Trocar todas as ocorrências"),
            ),
        ),
        ToolSpec(
            "append_file", "Adiciona texto ao fim de um arquivo (cria se não existir).",
            params(
                listOf("path", "content"),
                "path" to prop("string", "Caminho relativo"),
                "content" to prop("string", "Texto a adicionar"),
            ),
        ),
        ToolSpec(
            "make_dir", "Cria uma pasta, incluindo as pastas pai que faltarem.",
            params(listOf("path"), "path" to prop("string", "Caminho relativo")),
        ),
        ToolSpec(
            "move_path", "Move ou renomeia um arquivo ou pasta.",
            params(
                listOf("from", "to"),
                "from" to prop("string", "Origem relativa"),
                "to" to prop("string", "Destino relativo"),
            ),
        ),
        ToolSpec(
            "delete_path", "Apaga um arquivo ou uma pasta inteira.",
            params(listOf("path"), "path" to prop("string", "Caminho relativo")),
        ),
        ToolSpec(
            "glob", "Procura arquivos pelo padrão, por exemplo **/*.kt ou src/*.md.",
            params(listOf("pattern"), "pattern" to prop("string", "Padrão glob")),
        ),
        ToolSpec(
            "grep", "Procura um texto ou regex nos arquivos e mostra caminho e linha.",
            params(
                listOf("pattern"),
                "pattern" to prop("string", "Expressão regular (Java)"),
                "path" to prop("string", "Pasta onde procurar; vazio = tudo"),
                "include" to prop("string", "Filtro pelo nome, por exemplo *.kt"),
            ),
        ),
        ToolSpec(
            "bash",
            "Executa um comando shell (sh com toybox do Android) dentro do workspace. " +
                "Retorna o código de saída e a saída. Não há root nem apt.",
            params(
                listOf("command"),
                "command" to prop("string", "Comando shell"),
                "timeout_seconds" to prop("integer", "Tempo máximo, de 1 a 300 segundos"),
            ),
        ),
        ToolSpec(
            "web_fetch", "Baixa uma página http(s) e devolve o texto, sem HTML.",
            params(listOf("url"), "url" to prop("string", "Endereço completo")),
        ),
        ToolSpec("get_time", "Retorna a data e a hora atuais do aparelho.", params(emptyList())),
    )

    /** Executa uma ferramenta pelo nome, com os argumentos em JSON. Nunca lança exceção. */
    fun run(name: String, argsJson: String): ToolResult {
        val a = runCatching { JSONObject(argsJson.ifBlank { "{}" }) }.getOrElse { JSONObject() }
        val r = try {
            when (name) {
                "list_dir" -> listDir(a)
                "read_file" -> readFile(a)
                "write_file" -> writeFile(a)
                "edit_file" -> editFile(a)
                "append_file" -> appendFile(a)
                "make_dir" -> makeDir(a)
                "move_path" -> movePath(a)
                "delete_path" -> deletePath(a)
                "glob" -> glob(a)
                "grep" -> grep(a)
                "bash" -> bash(a)
                "web_fetch" -> webFetch(a)
                "get_time" -> ToolResult(ZonedDateTime.now().toString())
                else -> ToolResult("Erro: ferramenta desconhecida: $name")
            }
        } catch (e: Exception) {
            ToolResult("Erro: ${e.message ?: e.javaClass.simpleName}")
        }
        return if (r.output.length > MAX_OUT) ToolResult(r.output.take(MAX_OUT) + "\n… (saída cortada)", r.touched) else r
    }

    private fun JSONObject.s(k: String): String = optString(k, "")

    private fun listDir(a: JSONObject): ToolResult {
        val dir = Workspace.resolve(a.s("path"))
        if (!dir.isDirectory) return ToolResult("Erro: não é uma pasta: ${a.s("path")}")
        val items = dir.listFiles().orEmpty()
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        if (items.isEmpty()) return ToolResult("(pasta vazia)")
        return ToolResult(
            items.joinToString("\n") {
                if (it.isDirectory) "[pasta] ${it.name}/" else "[arquivo] ${it.name} (${it.length()} bytes)"
            }
        )
    }

    private fun readFile(a: JSONObject): ToolResult {
        val f = Workspace.resolve(a.s("path"))
        if (!f.isFile) return ToolResult("Erro: arquivo não existe: ${a.s("path")}")
        if (f.length() > 2_000_000) return ToolResult("Erro: arquivo muito grande (${f.length()} bytes)")
        val lines = f.readLines()
        val off = a.optInt("offset", 1).coerceAtLeast(1)
        val lim = a.optInt("limit", 400).coerceIn(1, 2000)
        val slice = lines.drop(off - 1).take(lim)
        if (slice.isEmpty()) return ToolResult("(sem linhas nesse intervalo; total ${lines.size})")
        val body = slice.mapIndexed { i, l -> "${off + i}\t$l" }.joinToString("\n")
        val more = if (off - 1 + lim < lines.size) "\n… (${lines.size} linhas no total; use offset)" else ""
        return ToolResult(body + more)
    }

    private fun writeFile(a: JSONObject): ToolResult {
        val f = Workspace.resolve(a.s("path"))
        val existed = f.exists()
        f.parentFile?.mkdirs()
        f.writeText(a.s("content"))
        val rel = Workspace.rel(f)
        val action = if (existed) "editado" else "criado"
        return ToolResult("Arquivo $action: $rel (${f.length()} bytes)", listOf(rel to action))
    }

    private fun editFile(a: JSONObject): ToolResult {
        val f = Workspace.resolve(a.s("path"))
        if (!f.isFile) return ToolResult("Erro: arquivo não existe: ${a.s("path")}")
        val old = a.s("old_string")
        if (old.isEmpty()) return ToolResult("Erro: old_string vazio")
        val text = f.readText()
        val count = text.split(old).size - 1
        if (count == 0) return ToolResult("Erro: trecho não encontrado. Leia o arquivo de novo e copie o texto exato.")
        val all = a.optBoolean("replace_all", false)
        if (count > 1 && !all) {
            return ToolResult("Erro: trecho aparece $count vezes. Inclua mais contexto ou use replace_all=true.")
        }
        val repl = a.s("new_string")
        f.writeText(if (all) text.replace(old, repl) else text.replaceFirst(old, repl))
        val rel = Workspace.rel(f)
        return ToolResult("Editado: $rel ($count ocorrência(s))", listOf(rel to "editado"))
    }

    private fun appendFile(a: JSONObject): ToolResult {
        val f = Workspace.resolve(a.s("path"))
        f.parentFile?.mkdirs()
        f.appendText(a.s("content"))
        val rel = Workspace.rel(f)
        return ToolResult("Texto adicionado em $rel", listOf(rel to "editado"))
    }

    private fun makeDir(a: JSONObject): ToolResult {
        val d = Workspace.resolve(a.s("path"))
        d.mkdirs()
        return ToolResult("Pasta pronta: ${Workspace.rel(d)}")
    }

    private fun movePath(a: JSONObject): ToolResult {
        val src = Workspace.resolve(a.s("from"))
        val dst = Workspace.resolve(a.s("to"))
        if (src == Workspace.root.canonicalFile) return ToolResult("Erro: não é permitido mover a raiz")
        if (!src.exists()) return ToolResult("Erro: origem não existe: ${a.s("from")}")
        dst.parentFile?.mkdirs()
        if (!src.renameTo(dst)) return ToolResult("Erro: não consegui mover")
        val from = Workspace.rel(src)
        val to = Workspace.rel(dst)
        return ToolResult("Movido: $from -> $to", listOf(from to "apagado", to to "criado"))
    }

    private fun deletePath(a: JSONObject): ToolResult {
        val f = Workspace.resolve(a.s("path"))
        if (f == Workspace.root.canonicalFile) return ToolResult("Erro: não é permitido apagar a raiz do workspace")
        if (!f.exists()) return ToolResult("Erro: não existe: ${a.s("path")}")
        val rel = Workspace.rel(f)
        f.deleteRecursively()
        return ToolResult("Apagado: $rel", listOf(rel to "apagado"))
    }

    private fun glob(a: JSONObject): ToolResult {
        val re = globRegex(a.s("pattern"))
        val hits = Workspace.all().map { Workspace.rel(it) }.filter { re.matches(it) }.sorted().take(300)
        return ToolResult(if (hits.isEmpty()) "Nenhum arquivo corresponde." else hits.joinToString("\n"))
    }

    private fun grep(a: JSONObject): ToolResult {
        val re = Regex(a.s("pattern"))
        val base = Workspace.resolve(a.s("path"))
        val inc = a.s("include").takeIf { it.isNotBlank() }?.let { globRegex(it) }
        val out = ArrayList<String>()
        for (f in base.walkTopDown().onEnter { it == base || !it.name.startsWith(".") }) {
            if (out.size >= 200) break
            if (!f.isFile || f.length() > 1_000_000) continue
            if (inc != null && !inc.matches(f.name)) continue
            val lines = runCatching { f.readLines() }.getOrNull() ?: continue
            lines.forEachIndexed { i, l ->
                if (out.size < 200 && re.containsMatchIn(l)) out.add("${Workspace.rel(f)}:${i + 1}: ${l.take(240)}")
            }
        }
        val tail = if (out.size >= 200) "\n… (limite de 200)" else ""
        return ToolResult(if (out.isEmpty()) "Nenhuma ocorrência." else out.joinToString("\n") + tail)
    }

    private fun bash(a: JSONObject): ToolResult {
        val cmd = a.s("command")
        if (cmd.isBlank()) return ToolResult("Erro: comando vazio")
        val timeout = a.optLong("timeout_seconds", 60L).coerceIn(1L, 300L)
        val before = Workspace.snapshot()
        val root = Workspace.root
        val pb = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(root).redirectErrorStream(true)
        pb.environment().apply {
            put("HOME", root.path)
            put("TMPDIR", root.path)
            put("PATH", "/system/bin:/system/xbin:/vendor/bin:/sbin")
        }
        val proc = pb.start()
        val buf = StringBuilder()
        val reader = Thread {
            runCatching {
                proc.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(buf) { if (buf.length < 60_000) buf.append(line).append('\n') }
                }
            }
        }
        reader.start()
        val finished = proc.waitFor(timeout, TimeUnit.SECONDS)
        if (!finished) proc.destroyForcibly()
        reader.join(2000)
        val code = if (finished) proc.exitValue().toString() else "tempo esgotado"
        val out = synchronized(buf) { buf.toString() }

        val after = Workspace.snapshot()
        val touched = ArrayList<Pair<String, String>>()
        for ((path, stamp) in after) {
            val old = before[path]
            if (old == null) {
                touched.add(path to "criado")
            } else if (old != stamp) {
                touched.add(path to "editado")
            }
        }
        for (path in before.keys) {
            if (!after.containsKey(path)) touched.add(path to "apagado")
        }
        return ToolResult("exit=$code\n$out".trimEnd(), touched)
    }

    private fun webFetch(a: JSONObject): ToolResult {
        val url = a.s("url").trim()
        if (!(url.startsWith("http://") || url.startsWith("https://"))) {
            return ToolResult("Erro: use um endereço http:// ou https://")
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "OpenCodeClone/2.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return ToolResult("Erro HTTP $code")
            val raw = conn.inputStream.bufferedReader().use { it.readText().take(300_000) }
            val text = raw
                .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n\\s*\\n+"), "\n\n")
                .trim()
            return ToolResult(text.take(15_000))
        } finally {
            conn.disconnect()
        }
    }

    /** Converte glob (*, **, ?) em regex. */
    private fun globRegex(g: String): Regex {
        val sb = StringBuilder()
        var i = 0
        while (i < g.length) {
            when {
                g.startsWith("**/", i) -> {
                    sb.append("(?:.*/)?")
                    i += 3
                    continue
                }
                g.startsWith("**", i) -> {
                    sb.append(".*")
                    i += 2
                    continue
                }
                g[i] == '*' -> sb.append("[^/]*")
                g[i] == '?' -> sb.append("[^/]")
                else -> sb.append(Regex.escape(g[i].toString()))
            }
            i++
        }
        return Regex(sb.toString())
    }
}
