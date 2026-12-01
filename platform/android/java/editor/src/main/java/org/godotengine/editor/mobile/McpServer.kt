package org.godotengine.editor.mobile

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class McpTool(val name: String, val description: String, val schema: JSONObject)

/**
 * Servidor MCP (Model Context Protocol) local do GodotMagic.
 * Fala JSON-RPC 2.0 por HTTP em 127.0.0.1 e executa ferramentas sobre o projeto
 * aberto usando o mesmo canal de comandos da interface Compose.
 */
class McpServer(private val bridgeProvider: () -> MobileBridge?) {
	var running by mutableStateOf(false)
		private set
	var port by mutableIntStateOf(8765)
		private set
	var logs by mutableStateOf<List<String>>(emptyList())
		private set
	var requestCount by mutableIntStateOf(0)
		private set

	private var server: ServerSocket? = null
	private var acceptThread: Thread? = null
	private val handler = Handler(Looper.getMainLooper())

	val endpoint: String get() = "http://127.0.0.1:$port/mcp"
	val tools: List<McpTool> = buildTools()

	@Synchronized
	fun start(requestedPort: Int = port) {
		if (running) return
		val safePort = requestedPort.coerceIn(1024, 65535)
		try {
			val socket = ServerSocket(safePort, 24, InetAddress.getByName("127.0.0.1"))
			server = socket
			port = socket.localPort
			running = true
			log("Servidor MCP ativo em $endpoint")
			acceptThread = Thread({ acceptLoop(socket) }, "GodotMagic-MCP").apply {
				isDaemon = true
				start()
			}
		} catch (error: Exception) {
			running = false
			log("Falha ao iniciar MCP: ${error.message ?: error.javaClass.simpleName}")
		}
	}

	@Synchronized
	fun stop() {
		if (!running && server == null) return
		runCatching { server?.close() }
		server = null
		acceptThread = null
		running = false
		log("Servidor MCP parado.")
	}

	fun clearLogs() {
		logs = emptyList()
	}

	private fun log(message: String) {
		handler.post {
			val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
			logs = (logs + "$stamp  $message").takeLast(120)
		}
	}

	private fun acceptLoop(socket: ServerSocket) {
		while (!socket.isClosed) {
			try {
				val client = socket.accept()
				Thread({ handleClient(client) }, "GodotMagic-MCP-client").apply {
					isDaemon = true
					start()
				}
			} catch (error: Exception) {
				if (!socket.isClosed) log("Conexão encerrada: ${error.message}")
				break
			}
		}
	}

	private data class HttpRequest(
		val method: String,
		val path: String,
		val body: String,
	)

	private fun readLine(input: InputStream): String? {
		val builder = StringBuilder()
		while (true) {
			val byte = input.read()
			if (byte == -1) return if (builder.isEmpty()) null else builder.toString()
			if (byte == '\n'.code) {
				if (builder.endsWith("\r")) builder.setLength(builder.length - 1)
				return builder.toString()
			}
			builder.append(byte.toChar())
		}
	}

	private fun readRequest(input: InputStream): HttpRequest? {
		val requestLine = readLine(input) ?: return null
		val parts = requestLine.split(" ")
		if (parts.size < 2) return null
		var contentLength = 0
		while (true) {
			val line = readLine(input) ?: break
			if (line.isEmpty()) break
			val split = line.indexOf(':')
			if (split > 0 && line.substring(0, split).trim().equals("Content-Length", ignoreCase = true)) {
				contentLength = line.substring(split + 1).trim().toIntOrNull() ?: 0
			}
		}
		val body = if (contentLength > 0) {
			val bytes = ByteArray(contentLength)
			var read = 0
			while (read < contentLength) {
				val count = input.read(bytes, read, contentLength - read)
				if (count <= 0) break
				read += count
			}
			String(bytes, 0, read, StandardCharsets.UTF_8)
		} else {
			""
		}
		return HttpRequest(parts[0], parts.getOrElse(1) { "/" }, body)
	}

	private fun handleClient(client: Socket) {
		client.use { socket ->
			socket.soTimeout = 20000
			val input = BufferedInputStream(socket.getInputStream())
			val output = BufferedOutputStream(socket.getOutputStream())
			val request = try {
				readRequest(input)
			} catch (error: Exception) {
				null
			}
			if (request == null) {
				writeResponse(output, 400, """{"error":"requisição inválida"}""")
				return
			}
			when (request.method.uppercase()) {
				"OPTIONS" -> writeResponse(output, 204, "")
				"GET" -> {
					val info = JSONObject()
						.put("name", "GodotMagic MCP")
						.put("transport", "http-jsonrpc")
						.put("endpoint", endpoint)
						.put("tools", JSONArray(tools.map { it.name }))
					writeResponse(output, 200, info.toString(2))
				}
				"POST" -> {
					handler.post { requestCount++ }
					val body = request.body.trim()
					val response = processBody(body)
					if (response == null) {
						writeResponse(output, 202, "")
					} else {
						writeResponse(output, 200, response.toString())
					}
				}
				else -> writeResponse(output, 405, """{"error":"método não suportado"}""")
			}
		}
	}

	private fun writeResponse(output: BufferedOutputStream, status: Int, body: String) {
		val bytes = body.toByteArray(StandardCharsets.UTF_8)
		val reason = when (status) {
			200 -> "OK"
			202 -> "Accepted"
			204 -> "No Content"
			400 -> "Bad Request"
			405 -> "Method Not Allowed"
			else -> "OK"
		}
		val header = buildString {
			append("HTTP/1.1 $status $reason\r\n")
			append("Content-Type: application/json; charset=utf-8\r\n")
			append("Content-Length: ${bytes.size}\r\n")
			append("Access-Control-Allow-Origin: *\r\n")
			append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
			append("Access-Control-Allow-Headers: Content-Type, Accept, Mcp-Session-Id, MCP-Protocol-Version\r\n")
			append("Connection: close\r\n")
			append("\r\n")
		}
		output.write(header.toByteArray(StandardCharsets.UTF_8))
		if (bytes.isNotEmpty()) output.write(bytes)
		output.flush()
	}

	private fun processBody(body: String): JSONObject? {
		if (body.isEmpty()) return rpcError(null, -32700, "corpo vazio")
		return try {
			val parsed = JSONObject(body)
			val response = handleRpc(parsed) ?: return null
			response
		} catch (error: Exception) {
			rpcError(null, -32700, "JSON inválido: ${error.message}")
		}
	}

	private fun handleRpc(request: JSONObject): JSONObject? {
		val method = request.optString("method")
		val id = if (request.has("id")) request.opt("id") else null
		if (id == null && method.startsWith("notifications/")) {
			return null
		}
		val result: JSONObject = when (method) {
			"initialize" -> {
				val requested = request.optJSONObject("params")?.optString("protocolVersion").orEmpty()
				JSONObject()
					.put("protocolVersion", requested.ifEmpty { "2025-03-26" })
					.put("capabilities", JSONObject().put("tools", JSONObject()))
					.put(
						"serverInfo",
						JSONObject()
							.put("name", "GodotMagic MCP")
							.put("version", "1.0.0"),
					)
					.put(
						"instructions",
						"Ferramentas locais para inspecionar e editar o projeto Godot aberto no GodotMagic.",
					)
			}
			"ping" -> JSONObject()
			"tools/list" -> JSONObject().put(
				"tools",
				JSONArray(tools.map { tool ->
					JSONObject()
						.put("name", tool.name)
						.put("description", tool.description)
						.put("inputSchema", tool.schema)
				}),
			)
			"tools/call" -> {
				val params = request.optJSONObject("params")
				val name = params?.optString("name").orEmpty()
				val arguments = params?.optJSONObject("arguments") ?: JSONObject()
				try {
					val text = callTool(name, arguments)
					JSONObject()
						.put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
						.put("isError", false)
				} catch (error: Exception) {
					JSONObject()
						.put(
							"content",
							JSONArray().put(
								JSONObject()
									.put("type", "text")
									.put("text", error.message ?: "Falha ao executar a ferramenta."),
							),
						)
						.put("isError", true)
				}
			}
			"resources/list" -> JSONObject().put("resources", JSONArray())
			"prompts/list" -> JSONObject().put("prompts", JSONArray())
			else -> return rpcError(id, -32601, "Método não encontrado: $method")
		}
		return JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result)
	}

	private fun rpcError(id: Any?, code: Int, message: String): JSONObject =
		JSONObject()
			.put("jsonrpc", "2.0")
			.put("id", id ?: JSONObject.NULL)
			.put("error", JSONObject().put("code", code).put("message", message))

	private fun bridge(): MobileBridge =
		bridgeProvider() ?: throw IllegalStateException("O editor ainda não está pronto.")

	private fun <T> onMain(block: () -> T): T {
		if (Looper.myLooper() == Looper.getMainLooper()) return block()
		val latch = CountDownLatch(1)
		var value: T? = null
		var failure: Throwable? = null
		handler.post {
			try {
				value = block()
			} catch (error: Throwable) {
				failure = error
			} finally {
				latch.countDown()
			}
		}
		if (!latch.await(2, TimeUnit.SECONDS)) throw IllegalStateException("Tempo esgotado ao consultar o editor.")
		failure?.let { throw it }
		@Suppress("UNCHECKED_CAST")
		return value as T
	}

	private fun waitFor(timeoutMs: Long = 900, predicate: () -> Boolean): Boolean {
		val deadline = System.currentTimeMillis() + timeoutMs
		while (System.currentTimeMillis() < deadline) {
			if (runCatching { onMain(predicate) }.getOrDefault(false)) return true
			Thread.sleep(40)
		}
		return false
	}

	private fun requireArg(args: JSONObject, name: String): String {
		val value = args.optString(name).trim()
		if (value.isEmpty()) throw IllegalArgumentException("Argumento obrigatório: $name")
		return value
	}

	private fun stateJson(state: EditorState, includeProperties: Boolean = false): JSONObject {
		val json = JSONObject()
			.put("ready", state.ready)
			.put("project", state.project)
			.put("name", state.name)
			.put("scene", state.scene)
			.put("selected", state.selected)
			.put("inspected", state.inspected)
			.put("playing", state.playing)
			.put("screen", state.screen)
			.put(
				"nodes",
				JSONArray(state.nodes.map { node ->
					JSONObject()
						.put("id", node.id)
						.put("name", node.name)
						.put("type", node.type)
						.put("depth", node.depth)
						.put("selected", node.selected)
						.put("script", node.script)
						.put("visible", node.visible)
				}),
			)
		if (includeProperties) {
			json.put(
				"properties",
				JSONArray(state.properties.map { property ->
					JSONObject()
						.put("name", property.name)
						.put("kind", property.kind)
						.put("type", property.type)
						.put("value", property.value)
						.put("readonly", property.readonly)
						.put("changed", property.changed)
						.put("components", JSONArray(property.components))
				}),
			)
		}
		return json
	}

	private fun callTool(name: String, args: JSONObject): String {
		val bridge = bridge()
		val snapshot = onMain { bridge.state }
		return when (name) {
			"godot_get_state" -> stateJson(snapshot, includeProperties = true).toString(2)
			"godot_list_nodes" -> JSONArray(snapshot.nodes.map { node ->
				JSONObject()
					.put("id", node.id)
					.put("name", node.name)
					.put("type", node.type)
					.put("depth", node.depth)
					.put("selected", node.selected)
			}).toString(2)
			"godot_get_properties" -> {
				if (snapshot.selected.isEmpty()) throw IllegalStateException("Nenhum nó selecionado.")
				JSONArray(snapshot.properties.map { property ->
					JSONObject()
						.put("name", property.name)
						.put("kind", property.kind)
						.put("type", property.type)
						.put("value", property.value)
						.put("readonly", property.readonly)
						.put("changed", property.changed)
						.put("components", JSONArray(property.components))
				}).toString(2)
			}
			"godot_select_node" -> {
				val target = requireArg(args, "node")
				val match = snapshot.nodes.firstOrNull { it.id == target || it.name == target }
					?: throw IllegalArgumentException("Nó não encontrado: $target")
				bridge.send("select", match.id)
				waitFor { bridge.state.selected == match.id }
				stateJson(onMain { bridge.state }, includeProperties = true).toString(2)
			}
			"godot_set_property" -> {
				val property = args.optString("property").ifEmpty { args.optString("path") }
				if (property.isEmpty()) throw IllegalArgumentException("Argumento obrigatório: property")
				val value = args.opt("value")?.toString() ?: throw IllegalArgumentException("Argumento obrigatório: value")
				onMain { bridge.clearPropertyError(property) }
				bridge.send("set_property", value, mapOf("path" to property))
				val failed = waitFor(700) { bridge.propertyErrors[property] != null }
				if (failed) throw IllegalStateException(bridge.propertyErrors[property])
				"Propriedade \"$property\" atualizada para: $value"
			}
			"godot_add_node" -> {
				val type = requireArg(args, "type")
				val before = snapshot.nodes.size
				bridge.send("add_node", type)
				val added = waitFor(1200) { bridge.state.nodes.size > before }
				if (!added) throw IllegalStateException("Não foi possível adicionar o nó $type.")
				stateJson(onMain { bridge.state }, includeProperties = true).toString(2)
			}
			"godot_delete_node" -> {
				val target = args.optString("node")
				if (target.isNotEmpty()) {
					val match = snapshot.nodes.firstOrNull { it.id == target || it.name == target }
						?: throw IllegalArgumentException("Nó não encontrado: $target")
					bridge.send("select", match.id)
					waitFor(700) { bridge.state.selected == match.id }
				}
				val selected = onMain { bridge.state.selected }
				if (selected.isEmpty()) throw IllegalStateException("Nenhum nó selecionado para excluir.")
				val before = onMain { bridge.state.nodes.size }
				bridge.send("tree_tool", "delete")
				waitFor(1200) { bridge.state.nodes.size < before }
				"Nó excluído."
			}
			"godot_rename_node" -> {
				val newName = requireArg(args, "name")
				bridge.send("rename_node", newName)
				waitFor { onMain { bridge.state.nodes.any { it.selected && it.name == newName } } }
				"Nó renomeado para $newName."
			}
			"godot_open_scene" -> {
				val path = requireArg(args, "path")
				bridge.send("open", path)
				waitFor(2000) { bridge.state.scene == path }
				"Cena aberta: $path"
			}
			"godot_save" -> {
				bridge.send("save")
				"Cenas salvas."
			}
			"godot_play" -> {
				bridge.send("play")
				"Projeto em execução."
			}
			"godot_stop" -> {
				bridge.send("stop")
				"Execução interrompida."
			}
			"godot_undo" -> {
				bridge.send("undo")
				"Desfazer executado."
			}
			"godot_redo" -> {
				bridge.send("redo")
				"Refazer executado."
			}
			"godot_search" -> {
				val query = requireArg(args, "query")
				bridge.requestSearch(query)
				waitFor(1500) { bridge.searchState?.query == query }
				val search = onMain { bridge.searchState }
				JSONArray(search?.items.orEmpty().map { hit ->
					JSONObject()
						.put("path", hit.path)
						.put("line", hit.line)
						.put("column", hit.column)
						.put("text", hit.text)
				}).toString(2)
			}
			"godot_list_scripts" -> {
				bridge.requestScripts()
				waitFor { onMain { bridge.scriptFiles.isNotEmpty() } }
				JSONArray(onMain { bridge.scriptFiles }).toString(2)
			}
			"godot_read_script" -> {
				val path = requireArg(args, "path")
				bridge.readFile(path)
				waitFor(1500) { onMain { bridge.loadedFile?.path == path } }
				val loaded = onMain { bridge.loadedFile }
				if (loaded == null || loaded.path != path) throw IllegalStateException("Não foi possível ler $path.")
				loaded.text
			}
			"godot_write_script" -> {
				val path = requireArg(args, "path")
				val content = args.optString("content")
				if (content.isEmpty()) throw IllegalArgumentException("Argumento obrigatório: content")
				bridge.writeFile(path, content)
				"Script salvo: $path"
			}
			"godot_list_docks" -> {
				bridge.send("docks")
				waitFor { onMain { bridge.docks.isNotEmpty() } }
				JSONArray(onMain { bridge.docks }.map { dock ->
					JSONObject()
						.put("id", dock.id)
						.put("title", dock.title)
						.put("kind", dock.kind)
				}).toString(2)
			}
			"godot_get_history" -> {
				bridge.requestHistory()
				waitFor { onMain { bridge.history.isNotEmpty() } }
				JSONArray(onMain { bridge.history }.map { entry ->
					JSONObject().put("name", entry.name).put("redo", entry.redo).put("global", entry.global)
				}).toString(2)
			}
			"godot_project_settings" -> {
				bridge.requestProjectSettings()
				waitFor { onMain { bridge.projectSettings.isNotEmpty() } }
				JSONArray(onMain { bridge.projectSettings }.map { setting ->
					JSONObject()
						.put("name", setting.name)
						.put("value", setting.value)
						.put("type", setting.type)
						.put("kind", setting.kind)
				}).toString(2)
			}
			"godot_set_project_setting" -> {
				val setting = requireArg(args, "name")
				val value = args.opt("value")?.toString() ?: throw IllegalArgumentException("Argumento obrigatório: value")
				bridge.setProjectSetting(setting, value)
				"Configuração $setting definida como $value."
			}
			else -> throw IllegalArgumentException("Ferramenta desconhecida: $name")
		}
	}

	private fun buildTools(): List<McpTool> {
		fun schema(properties: Map<String, String>, required: List<String> = emptyList()): JSONObject {
			val props = JSONObject()
			properties.forEach { (key, description) ->
				props.put(key, JSONObject().put("type", "string").put("description", description))
			}
			return JSONObject()
				.put("type", "object")
				.put("properties", props)
				.put("required", JSONArray(required))
				.put("additionalProperties", false)
		}
		return listOf(
			McpTool("godot_get_state", "Retorna o estado do editor, cena atual, nó selecionado, árvore de nós e propriedades.", schema(emptyMap())),
			McpTool("godot_list_nodes", "Lista os nós da cena aberta.", schema(emptyMap())),
			McpTool("godot_get_properties", "Lista as propriedades do nó selecionado.", schema(emptyMap())),
			McpTool("godot_select_node", "Seleciona um nó pelo id ou nome.", schema(mapOf("node" to "Id ou nome do nó"), listOf("node"))),
			McpTool("godot_set_property", "Altera uma propriedade do nó selecionado com validação.", schema(mapOf("property" to "Nome da propriedade, ex.: position ou scale", "value" to "Novo valor, ex.: (1, 2)"), listOf("property", "value"))),
			McpTool("godot_add_node", "Adiciona um nó filho ao nó selecionado.", schema(mapOf("type" to "Classe do nó, ex.: Sprite2D"), listOf("type"))),
			McpTool("godot_delete_node", "Exclui o nó selecionado (ou o nó informado).", schema(mapOf("node" to "Id ou nome opcional do nó"))),
			McpTool("godot_rename_node", "Renomeia o nó selecionado.", schema(mapOf("name" to "Novo nome"), listOf("name"))),
			McpTool("godot_open_scene", "Abre uma cena pelo caminho res://.", schema(mapOf("path" to "Caminho da cena"), listOf("path"))),
			McpTool("godot_save", "Salva todas as cenas editadas.", schema(emptyMap())),
			McpTool("godot_play", "Executa a cena atual.", schema(emptyMap())),
			McpTool("godot_stop", "Interrompe a execução.", schema(emptyMap())),
			McpTool("godot_undo", "Desfaz a última ação.", schema(emptyMap())),
			McpTool("godot_redo", "Refaz a última ação desfeita.", schema(emptyMap())),
			McpTool("godot_search", "Busca texto nos arquivos do projeto.", schema(mapOf("query" to "Texto a procurar"), listOf("query"))),
			McpTool("godot_list_scripts", "Lista os scripts GDScript do projeto.", schema(emptyMap())),
			McpTool("godot_read_script", "Lê o conteúdo de um script.", schema(mapOf("path" to "Caminho res:// do script"), listOf("path"))),
			McpTool("godot_write_script", "Grava o conteúdo de um script.", schema(mapOf("path" to "Caminho res:// do script", "content" to "Conteúdo completo"), listOf("path", "content"))),
			McpTool("godot_list_docks", "Lista os painéis disponíveis na aba Painéis.", schema(emptyMap())),
			McpTool("godot_get_history", "Lista o histórico de desfazer/refazer.", schema(emptyMap())),
			McpTool("godot_project_settings", "Lista as configurações do projeto.", schema(emptyMap())),
			McpTool("godot_set_project_setting", "Altera uma configuração do projeto.", schema(mapOf("name" to "Nome da configuração", "value" to "Novo valor"), listOf("name", "value"))),
		)
	}
}
