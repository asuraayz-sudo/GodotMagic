package org.godotengine.editor.mobile

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.godotengine.godot.Godot
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.UsedByGodot
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue

data class SceneNode(val id: String, val name: String, val type: String, val depth: Int)

data class NodeProperty(val name: String, val type: String, val value: String, val options: String)

data class EditorState(
	val ready: Boolean = false,
	val project: String = "",
	val name: String = "",
	val playing: Boolean = false,
	val scene: String = "",
	val selected: String = "",
	val nodes: List<SceneNode> = emptyList(),
	val properties: List<NodeProperty> = emptyList(),
)

/** Fila de comandos da interface e estado publicado pelo módulo C++ do editor. */
class MobileBridge(godot: Godot, private val onClose: () -> Unit) : GodotPlugin(godot) {
	var state by mutableStateOf(EditorState())
		private set

	private val commands = ConcurrentLinkedQueue<String>()
	private val mainHandler = Handler(Looper.getMainLooper())

	override fun getPluginName() = "GodotMagicBridge"

	fun send(cmd: String, value: String = "", extra: Map<String, String> = emptyMap()) {
		val json = JSONObject().put("cmd", cmd).put("value", value)
		extra.forEach { (key, item) -> json.put(key, item) }
		commands.add(json.toString())
	}

	@UsedByGodot
	fun closeRequested() {
		mainHandler.post { onClose() }
	}

	@UsedByGodot
	fun pollCommand(): String = commands.poll() ?: ""

	@UsedByGodot
	fun publishState(raw: String) {
		val parsed = parse(JSONObject(raw))
		mainHandler.post { state = parsed }
	}

	private fun parse(json: JSONObject) = EditorState(
		ready = json.optBoolean("ready"),
		project = json.optString("project"),
		name = json.optString("name"),
		playing = json.optBoolean("playing"),
		scene = json.optString("scene"),
		selected = json.optString("selected"),
		nodes = json.optJSONArray("nodes").mapObjects {
			SceneNode(it.getString("id"), it.getString("name"), it.getString("type"), it.getInt("depth"))
		},
		properties = json.optJSONArray("properties").mapObjects {
			NodeProperty(it.getString("name"), it.getString("type"), it.getString("value"), it.optString("options"))
		},
	)

	private fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> =
		if (this == null) emptyList() else List(length()) { transform(getJSONObject(it)) }
}
