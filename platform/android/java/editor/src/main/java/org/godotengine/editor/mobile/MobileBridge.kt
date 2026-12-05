package org.godotengine.editor.mobile

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import org.godotengine.godot.Godot
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.UsedByGodot
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue

data class SceneNode(
	val id: String,
	val name: String,
	val type: String,
	val depth: Int,
	val selected: Boolean,
	val script: Boolean,
	val instance: Boolean,
	val unique: Boolean,
	val visible: Int,
)

data class ToolbarItem(
	val id: String,
	val label: String,
	val text: String,
	val icon: String,
	val pressed: Boolean,
	val disabled: Boolean,
	val menu: Boolean,
	val kind: String = "button",
	val value: String = "",
	val options: String = "",
)

data class NodeProperty(
	val name: String,
	val kind: String,
	val type: String,
	val value: String,
	val options: String,
	val components: List<String>,
	val readonly: Boolean,
	val changed: Boolean,
)

data class SceneTab(val title: String, val current: Boolean)

data class MenuItem(
	val index: Int,
	val text: String,
	val separator: Boolean,
	val disabled: Boolean,
	val checkable: Boolean,
	val checked: Boolean,
	val submenu: Boolean,
	val icon: String,
)

data class MenuState(val id: String, val items: List<MenuItem>) {
	val parentId: String? get() = id.substringBeforeLast('/', "").ifEmpty { null }
}

data class DockItem(val id: String, val title: String, val icon: String, val kind: String = "other")

data class HistoryEntry(val name: String, val redo: Boolean, val global: Boolean)

data class NodeGroups(val node: String, val hasNode: Boolean, val items: List<String>)

data class SignalInfo(val name: String, val links: List<String>)

data class SignalsState(val node: String, val hasNode: Boolean, val items: List<SignalInfo>)

data class LogEntry(val text: String, val type: Int)

data class AudioBus(val index: Int, val name: String, val volume: Double, val mute: Boolean, val solo: Boolean)

data class ImportParam(val name: String, val value: String)

data class ImportInfo(val path: String, val importer: String, val params: List<ImportParam>)

data class CompletionOption(val display: String, val insert: String, val kind: Int, val location: Int)

data class AnimationEntry(val name: String, val length: Double, val loop: Int, val tracks: Int)

data class AnimationTreeState(val name: String, val type: String, val caption: String)

data class AnimationTreeTransition(
	val from: String,
	val to: String,
	val switchMode: Int,
	val advanceMode: Int,
	val advanceCondition: String,
	val advanceExpression: String,
	val xfade: Double,
	val priority: Int,
)

data class AnimationTreeParameter(
	val name: String,
	val type: String,
	val hint: String,
	val value: String,
	val readOnly: Boolean,
)

data class AnimationTreeNode(val name: String, val type: String, val caption: String)

data class AnimationGraphPort(val name: String, val index: Int, val connectedFrom: String)

data class AnimationGraphNode(
	val name: String,
	val type: String,
	val caption: String,
	val x: Float,
	val y: Float,
	val isStart: Boolean,
	val isEnd: Boolean,
	val isOutput: Boolean,
	val canEnter: Boolean,
	val animation: String,
	val inputs: List<AnimationGraphPort>,
)

data class AnimationGraphLink(
	val from: String,
	val to: String,
	val port: Int,
	val switchMode: Int,
	val advanceMode: Int,
	val advanceCondition: String,
	val advanceExpression: String,
	val xfade: Float,
	val priority: Int,
)

data class AnimationBlendPoint(
	val index: Int,
	val x: Float,
	val y: Float,
	val name: String,
	val animation: String,
	val type: String,
)

data class AnimationBlendTriangle(val a: Int, val b: Int, val c: Int)

data class AnimationBlendSpace(
	val is2d: Boolean,
	val minX: Float,
	val minY: Float,
	val maxX: Float,
	val maxY: Float,
	val snapX: Float,
	val snapY: Float,
	val blendMode: Int,
	val syncMode: Int,
	val cyclicLength: Float,
	val xLabel: String,
	val yLabel: String,
	val autoTriangles: Boolean,
	val points: List<AnimationBlendPoint>,
	val triangles: List<AnimationBlendTriangle>,
)

data class AnimationGraph(
	val id: String,
	val path: List<String>,
	val rootType: String,
	val isStateMachine: Boolean,
	val isBlendTree: Boolean,
	val canEdit: Boolean,
	val hasParent: Boolean,
	val nodes: List<AnimationGraphNode>,
	val links: List<AnimationGraphLink>,
	val allowedTypes: List<String>,
	val animations: List<String>,
	val rootCaption: String = "",
	val blendSpace: AnimationBlendSpace? = null,
)

data class AnimationNodeInfo(
	val id: String,
	val name: String,
	val path: String,
	val kind: String,
	val active: Boolean,
	val current: String,
	val animations: List<AnimationEntry>,
	val rootType: String = "",
	val rootCaption: String = "",
	val advanceExpressionBaseNode: String = ".",
	val isStateMachine: Boolean = false,
	val isBlendTree: Boolean = false,
	val currentState: String = "",
	val fadingFrom: String = "",
	val travelPath: List<String> = emptyList(),
	val statePlaying: Boolean = false,
	val stateEnd: Boolean = false,
	val statePosition: Double = 0.0,
	val stateLength: Double = 0.0,
	val states: List<AnimationTreeState> = emptyList(),
	val transitions: List<AnimationTreeTransition> = emptyList(),
	val treeNodes: List<AnimationTreeNode> = emptyList(),
	val parameters: List<AnimationTreeParameter> = emptyList(),
)

data class AnimationKeyInfo(val time: Double, val transition: Double, val value: String)

data class AnimationTrackInfo(
	val index: Int,
	val path: String,
	val type: Int,
	val typeName: String,
	val enabled: Boolean,
	val keys: List<AnimationKeyInfo>,
)

data class AnimationDetail(
	val nodeId: String,
	val name: String,
	val path: String,
	val animation: String,
	val length: Double,
	val step: Double,
	val loop: Int,
	val position: Double,
	val playing: Boolean,
	val speed: Double,
	val tracks: List<AnimationTrackInfo>,
)

data class AnimationPlayback(
	val nodeId: String,
	val position: Double,
	val playing: Boolean,
	val current: String,
	val speed: Double,
	val stateLength: Double = 0.0,
	val fadingFrom: String = "",
	val travelPath: List<String> = emptyList(),
	val stateEnd: Boolean = false,
)

data class FrameAnimationInfo(val name: String, val frames: Int, val speed: Double)

data class NodeFrameInfo(
	val id: String,
	val kind: String,
	val hframes: Int,
	val vframes: Int,
	val totalFrames: Int,
	val frame: Int,
	val animation: String,
	val animations: List<FrameAnimationInfo>,
)

data class NodePreview(
	val id: String,
	val nodeClass: String,
	val kind: String,
	val imageKey: String,
	val hasTexture: Boolean,
	val width: Int,
	val height: Int,
	val regionEnabled: Boolean,
	val regionX: Float,
	val regionY: Float,
	val regionWidth: Float,
	val regionHeight: Float,
	val hframes: Int,
	val vframes: Int,
	val frame: Int,
	val flipH: Boolean,
	val flipV: Boolean,
	val centered: Boolean,
	val offsetX: Float,
	val offsetY: Float,
	val scaleX: Float,
	val scaleY: Float,
	val rotation: Float,
	val modulate: String,
)

data class TileSourceInfo(val id: Int, val name: String, val texture: String, val tiles: Int)

data class TileMapInfo(
	val id: String,
	val name: String,
	val path: String,
	val tileSet: String,
	val usedCells: Int,
	val sources: List<TileSourceInfo>,
)

data class ThemeColor(val name: String, val value: String)

data class ThemeValue(val name: String, val value: String)

data class ThemeTypeInfo(
	val name: String,
	val colors: List<ThemeColor>,
	val constants: List<ThemeValue>,
	val fontSizes: List<ThemeValue>,
	val fonts: List<String>,
	val styles: List<String>,
	val icons: List<String>,
)

data class ThemeState(val source: String, val items: List<ThemeTypeInfo>)

data class SpriteFrameInfo(val texture: String, val duration: Double)

data class SpriteAnimationInfo(
	val name: String,
	val speed: Double,
	val loop: Boolean,
	val frameCount: Int,
	val frames: List<SpriteFrameInfo>,
)

data class SpriteFramesInfo(
	val id: String,
	val name: String,
	val path: String,
	val animation: String,
	val playing: Boolean,
	val animations: List<SpriteAnimationInfo>,
)

data class ShaderParam(val name: String, val type: String, val value: String)

data class ShaderInfo(
	val id: String,
	val name: String,
	val path: String,
	val shader: String,
	val params: List<ShaderParam>,
)

data class SearchHit(val path: String, val line: Int, val column: Int, val text: String)

data class SearchState(val query: String, val items: List<SearchHit>)

data class DockGenericState(val id: String, val title: String, val items: List<ToolbarItem>)

data class ProjectSetting(
	val name: String,
	val value: String,
	val type: String,
	val hint: String,
	val kind: String,
	val restart: Boolean,
)

data class NodeTypeInfo(val name: String, val parent: String)

data class ScriptIssue(val line: Int, val column: Int, val message: String)

data class ResourceOptions(val property: String, val types: List<String>, val files: List<String>)

data class FileListing(val path: String, val dirs: List<String>, val items: List<String>)

data class LoadedFile(val path: String, val text: String)

data class EditorState(
	val ready: Boolean = false,
	val project: String = "",
	val name: String = "",
	val playing: Boolean = false,
	val screen: String = "2D",
	val dialog: String = "",
	val panel: String = "",
	val scene: String = "",
	val selected: String = "",
	val inspected: String = "",
	val depth: Int = 0,
	val nodes: List<SceneNode> = emptyList(),
	val properties: List<NodeProperty> = emptyList(),
	val toolbar: List<ToolbarItem> = emptyList(),
	val tabs: List<SceneTab> = emptyList(),
)

/** Fila de comandos da interface e estado publicado pelo módulo C++ do editor. */
class MobileBridge(godot: Godot, private val onClose: () -> Unit) : GodotPlugin(godot) {
	var state by mutableStateOf(EditorState())
		private set

	var menu by mutableStateOf<MenuState?>(null)
		private set

	var docks by mutableStateOf<List<DockItem>>(emptyList())
		private set

	var nodeTypes by mutableStateOf<List<NodeTypeInfo>>(emptyList())
		private set

	var resourceOptions by mutableStateOf<ResourceOptions?>(null)
		private set

	var fileListing by mutableStateOf<FileListing?>(null)
		private set

	var loadedFile by mutableStateOf<LoadedFile?>(null)
		private set

	var scriptFiles by mutableStateOf<List<String>>(emptyList())
		private set

	var writtenVersion by mutableIntStateOf(0)
		private set

	var fileContentVersion by mutableIntStateOf(0)
		private set

	var nodePreview by mutableStateOf<NodePreview?>(null)
		private set

	var nodeFrameInfo by mutableStateOf<NodeFrameInfo?>(null)
		private set

	var issues by mutableStateOf<Map<String, List<ScriptIssue>>>(emptyMap())
		private set

	var completion by mutableStateOf<List<String>>(emptyList())
		private set

	var completionVersion by mutableIntStateOf(0)
		private set

	var history by mutableStateOf<List<HistoryEntry>>(emptyList())
		private set

	var groups by mutableStateOf<NodeGroups?>(null)
		private set

	var signals by mutableStateOf<SignalsState?>(null)
		private set

	var output by mutableStateOf<List<LogEntry>>(emptyList())
		private set

	var audioBuses by mutableStateOf<List<AudioBus>>(emptyList())
		private set

	var importFiles by mutableStateOf<List<String>>(emptyList())
		private set

	var importInfo by mutableStateOf<ImportInfo?>(null)
		private set

	var completionOptions by mutableStateOf<List<CompletionOption>>(emptyList())
		private set

	var callHint by mutableStateOf("")
		private set

	var animationNodes by mutableStateOf<List<AnimationNodeInfo>>(emptyList())
		private set

	var animationDetail by mutableStateOf<AnimationDetail?>(null)
		private set

	var animationPlayback by mutableStateOf<AnimationPlayback?>(null)
		private set

	var animationGraph by mutableStateOf<AnimationGraph?>(null)
		private set

	var tilemaps by mutableStateOf<List<TileMapInfo>>(emptyList())
		private set

	var themeState by mutableStateOf<ThemeState?>(null)
		private set

	var spriteFrames by mutableStateOf<List<SpriteFramesInfo>>(emptyList())
		private set

	var shaders by mutableStateOf<List<ShaderInfo>>(emptyList())
		private set

	var searchState by mutableStateOf<SearchState?>(null)
		private set

	var dockGeneric by mutableStateOf<DockGenericState?>(null)
		private set

	var projectSettings by mutableStateOf<List<ProjectSetting>>(emptyList())
		private set

	var propertyErrors by mutableStateOf<Map<String, String>>(emptyMap())
		private set

	var runtimeError by mutableStateOf<String?>(null)
		private set

	var settingValues by mutableStateOf<Map<String, String>>(emptyMap())
		private set

	fun clearRuntimeError() {
		runtimeError = null
	}

	fun requestSetting(name: String) = send("project_setting_get", name)

	fun clearPropertyError(path: String) {
		if (propertyErrors.containsKey(path)) {
			propertyErrors = propertyErrors - path
		}
	}

	private val commands = ConcurrentLinkedQueue<String>()
	private val mainHandler = Handler(Looper.getMainLooper())

	override fun getPluginName() = "GodotMagicBridge"

	fun send(cmd: String, value: String = "", extra: Map<String, String> = emptyMap()) {
		val json = JSONObject().put("cmd", cmd).put("value", value)
		extra.forEach { (key, item) -> json.put(key, item) }
		commands.add(json.toString())
	}

	fun requestIcons(names: Collection<String>, byClass: Boolean = false) {
		val unique = names.filter { it.isNotBlank() }.distinct()
		if (unique.isEmpty()) return
		send("icons", unique.joinToString(","), mapOf("kind" to if (byClass) "class" else "theme"))
	}

	fun resetIcons() = send("reset_icons")

	fun clearMenu() {
		menu = null
	}

	fun clearResourceOptions() {
		resourceOptions = null
	}

	fun requestFiles(path: String = "res://") = send("files", path)

	fun clearFileListing() {
		fileListing = null
	}

	fun requestScripts() = send("scripts")

	fun requestHistory() = send("history")

	fun requestGroups() = send("groups")

	fun requestSignals() = send("signals")

	fun requestOutput() = send("output")

	fun requestAudio() = send("audio")

	fun requestImports() = send("imports")

	fun requestImportInfo(path: String) = send("import_info", path)

	fun clearImportInfo() {
		importInfo = null
	}

	fun requestAnimation() = send("animation")

	fun playAnimation(id: String, animation: String) = send("animation_play", animation, mapOf("path" to id))

	fun stopAnimation(id: String) = send("animation_stop", "", mapOf("path" to id))

	fun setAnimationActive(id: String, active: Boolean) = send("animation_active", active.toString(), mapOf("path" to id))

	fun setAnimationTreeParameter(id: String, parameter: String, text: String) =
		send("animation_tree_parameter", parameter, mapOf("path" to id, "text" to text))

	fun setAnimationTreeExpressionBaseNode(id: String, base: String) =
		send("animation_tree_expression_base", "", mapOf("path" to id, "text" to base))

	fun travelAnimationTree(id: String, state: String) = send("animation_tree_travel", state, mapOf("path" to id))

	fun startAnimationTree(id: String, state: String) = send("animation_tree_start", state, mapOf("path" to id))

	fun nextAnimationTree(id: String) = send("animation_tree_next", "", mapOf("path" to id))

	fun stopAnimationTree(id: String) = send("animation_tree_stop", "", mapOf("path" to id))

	fun requestAnimationDetail(id: String, animation: String) =
		send("animation_detail", animation, mapOf("path" to id))

	fun requestAnimationPosition(id: String) = send("animation_position", "", mapOf("path" to id))

	fun requestAnimationGraph(id: String, path: List<String> = emptyList()) =
		send("animation_graph", "", mapOf("path" to id, "graph_path" to path.joinToString("\n")))

	fun addAnimationGraphNode(
		id: String,
		path: List<String>,
		type: String,
		name: String,
		x: Float,
		y: Float,
		animation: String = "",
		from: String = "",
	) = send(
		"animation_tree_add_node",
		"",
		mapOf(
			"path" to id,
			"graph_path" to path.joinToString("\n"),
			"type" to type,
			"name" to name,
			"x" to x.toString(),
			"y" to y.toString(),
			"animation" to animation,
			"from" to from,
		),
	)

	fun removeAnimationGraphNode(id: String, path: List<String>, name: String) =
		send("animation_tree_remove_node", "", mapOf("path" to id, "graph_path" to path.joinToString("\n"), "name" to name))

	fun connectAnimationGraph(id: String, path: List<String>, from: String, to: String, port: Int) = send(
		"animation_tree_connect",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "from" to from, "to" to to, "port" to port.toString()),
	)

	fun disconnectAnimationGraph(id: String, path: List<String>, from: String, to: String, port: Int) = send(
		"animation_tree_disconnect",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "from" to from, "to" to to, "port" to port.toString()),
	)

	fun moveAnimationGraphNode(id: String, path: List<String>, name: String, x: Float, y: Float) = send(
		"animation_tree_move_node",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "name" to name, "x" to x.toString(), "y" to y.toString()),
	)

	fun renameAnimationGraphNode(id: String, path: List<String>, old: String, new: String) = send(
		"animation_tree_rename_node",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "old" to old, "new" to new),
	)

	fun setAnimationGraphTransition(
		id: String,
		path: List<String>,
		from: String,
		to: String,
		switchMode: Int,
		advanceMode: Int,
		advanceCondition: String,
		advanceExpression: String,
		xfade: Float,
		priority: Int,
	) = send(
		"animation_tree_set_transition",
		"",
		mapOf(
			"path" to id,
			"graph_path" to path.joinToString("\n"),
			"from" to from,
			"to" to to,
			"switch_mode" to switchMode.toString(),
			"advance_mode" to advanceMode.toString(),
			"advance_condition" to advanceCondition,
			"advance_expression" to advanceExpression,
			"xfade" to xfade.toString(),
			"priority" to priority.toString(),
		),
	)

	fun setAnimationGraphNodeAnimation(id: String, path: List<String>, name: String, animation: String) = send(
		"animation_tree_set_animation",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "name" to name, "animation" to animation),
	)

	fun addAnimationGraphPoint(
		id: String,
		path: List<String>,
		animation: String,
		name: String,
		x: Float,
		y: Float,
	) = send(
		"animation_tree_add_point",
		"",
		mapOf(
			"path" to id,
			"graph_path" to path.joinToString("\n"),
			"animation" to animation,
			"name" to name,
			"x" to x.toString(),
			"y" to y.toString(),
		),
	)

	fun removeAnimationGraphPoint(id: String, path: List<String>, index: Int) = send(
		"animation_tree_remove_point",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "index" to index.toString()),
	)

	fun moveAnimationGraphPoint(id: String, path: List<String>, index: Int, x: Float, y: Float) = send(
		"animation_tree_move_point",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "index" to index.toString(), "x" to x.toString(), "y" to y.toString()),
	)

	fun setAnimationGraphPointAnimation(id: String, path: List<String>, index: Int, animation: String) = send(
		"animation_tree_set_point_animation",
		"",
		mapOf("path" to id, "graph_path" to path.joinToString("\n"), "index" to index.toString(), "animation" to animation),
	)

	fun setAnimationGraphBlendSpace(
		id: String,
		path: List<String>,
		minX: Float,
		minY: Float,
		maxX: Float,
		maxY: Float,
		snapX: Float,
		snapY: Float,
		blendMode: Int,
		syncMode: Int,
		cyclicLength: Float,
		xLabel: String,
		yLabel: String,
		autoTriangles: Boolean,
	) = send(
		"animation_tree_blend_space",
		"",
		mapOf(
			"path" to id,
			"graph_path" to path.joinToString("\n"),
			"min_x" to minX.toString(),
			"min_y" to minY.toString(),
			"max_x" to maxX.toString(),
			"max_y" to maxY.toString(),
			"snap_x" to snapX.toString(),
			"snap_y" to snapY.toString(),
			"blend_mode" to blendMode.toString(),
			"sync_mode" to syncMode.toString(),
			"cyclic_length" to cyclicLength.toString(),
			"x_label" to xLabel,
			"y_label" to yLabel,
			"auto_triangles" to autoTriangles.toString(),
		),
	)

	fun seekAnimation(id: String, animation: String, time: Double) =
		send("animation_seek", time.toString(), mapOf("path" to id, "animation" to animation))

	fun moveAnimationKey(id: String, animation: String, track: Int, key: Int, time: Double) = send(
		"animation_key_move",
		animation,
		mapOf("path" to id, "track" to track.toString(), "key" to key.toString(), "time" to time.toString()),
	)

	fun insertAnimationKey(id: String, animation: String, track: Int, time: Double) = send(
		"animation_key_insert",
		animation,
		mapOf("path" to id, "track" to track.toString(), "time" to time.toString()),
	)

	fun removeAnimationKey(id: String, animation: String, track: Int, key: Int) = send(
		"animation_key_remove",
		animation,
		mapOf("path" to id, "track" to track.toString(), "key" to key.toString()),
	)

	fun setAnimationTrackEnabled(id: String, animation: String, track: Int, enabled: Boolean) = send(
		"animation_track_enabled",
		if (enabled) "true" else "false",
		mapOf("path" to id, "animation" to animation, "track" to track.toString()),
	)

	fun setAnimationLoop(id: String, animation: String, loop: Int) = send(
		"animation_loop",
		loop.toString(),
		mapOf("path" to id, "animation" to animation),
	)

	fun createAnimation(id: String, animation: String) = send("animation_create", animation, mapOf("path" to id))

	fun removeAnimation(id: String, animation: String) = send("animation_remove", animation, mapOf("path" to id))

	fun setAnimationLength(id: String, animation: String, length: Double) = send(
		"animation_length",
		length.toString(),
		mapOf("path" to id, "animation" to animation),
	)

	fun addAnimationTrack(id: String, animation: String, node: String, property: String, time: Double) = send(
		"animation_track_add",
		time.toString(),
		mapOf("path" to id, "animation" to animation, "node" to node, "property" to property),
	)

	fun removeAnimationTrack(id: String, animation: String, track: Int) = send(
		"animation_track_remove",
		animation,
		mapOf("path" to id, "track" to track.toString()),
	)

	fun insertAnimationKeyValue(id: String, animation: String, track: Int, time: Double, value: String) = send(
		"animation_key_insert_value",
		animation,
		mapOf("path" to id, "track" to track.toString(), "time" to time.toString(), "value" to value),
	)

	fun setAnimationKeyValue(id: String, animation: String, track: Int, key: Int, value: String) = send(
		"animation_key_value",
		animation,
		mapOf("path" to id, "track" to track.toString(), "key" to key.toString(), "value" to value),
	)

	fun setAnimationKeyTransition(id: String, animation: String, track: Int, key: Int, transition: Double) = send(
		"animation_key_transition",
		animation,
		mapOf("path" to id, "track" to track.toString(), "key" to key.toString(), "transition" to transition.toString()),
	)

	fun requestFrameInfo(id: String) = send("animation_frames_info", id)

	fun buildFrameAnimation(
		id: String,
		animation: String,
		node: String,
		from: Int,
		to: Int,
		fps: Int,
		loop: Boolean,
		manual: Boolean = false,
	) = send(
		"animation_frames_build",
		animation,
		mapOf(
			"path" to id,
			"animation" to animation,
			"node" to node,
			"from" to from.toString(),
			"to" to to.toString(),
			"fps" to fps.toString(),
			"loop" to loop.toString(),
			"manual" to manual.toString(),
		),
	)

	fun requestNodePreview(id: String) = send("node_preview", id)

	fun requestTilemap() = send("tilemap")

	fun requestTheme() = send("theme")

	fun requestSpriteFrames() = send("spriteframes")

	fun playSpriteFrames(id: String, animation: String) = send("spriteframes_play", animation, mapOf("path" to id))

	fun stopSpriteFrames(id: String) = send("spriteframes_stop", "", mapOf("path" to id))

	fun requestShader() = send("shader")

	fun setShaderParam(id: String, name: String, text: String) = send("shader_param", id, mapOf("path" to name, "text" to text))

	fun requestSearch(query: String) = send("search", query)

	fun requestDockGeneric(id: String) = send("dock_generic", id)

	fun requestProjectSettings() = send("project_settings")

	fun setProjectSetting(name: String, value: String) = send("project_setting_set", value, mapOf("name" to name))

	fun readFile(path: String) = send("read_file", path)

	fun writeFile(path: String, code: String) = send("write_file", path, mapOf("code" to code))

	@UsedByGodot
	fun closeRequested() {
		mainHandler.post { onClose() }
	}

	@UsedByGodot
	fun pollCommand(): String = commands.poll() ?: ""

	@UsedByGodot
	fun publishState(raw: String) {
		val parsed = runCatching { parseState(JSONObject(raw)) }.getOrNull() ?: return
		mainHandler.post {
			if (parsed.selected != state.selected || parsed.scene != state.scene) {
				propertyErrors = emptyMap()
			}
			state = parsed
		}
	}

	@UsedByGodot
	fun publishEvent(raw: String) {
		val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
		mainHandler.post { applyEvent(json) }
	}

	private fun applyEvent(json: JSONObject) {
		when (json.optString("type")) {
			"icon" -> {
				val key = json.optString("key")
				val png = json.optString("png")
				if (key.isEmpty() || png.isEmpty()) return
				runCatching {
					val bytes = Base64.decode(png, Base64.DEFAULT)
					val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching
					GodotIconStore.putImage(key, bitmap.asImageBitmap())
				}
			}
			"icons" -> {
				val map = json.optJSONObject("map") ?: return
				val names = buildMap {
					map.keys().forEach { name -> put(name, map.optString(name)) }
				}
				GodotIconStore.putNames(names)
			}
			"menu" -> {
				menu = MenuState(
					id = json.optString("id"),
					items = json.optJSONArray("items").mapObjects { item ->
						MenuItem(
							index = item.optInt("index"),
							text = item.optString("text"),
							separator = item.optBoolean("separator"),
							disabled = item.optBoolean("disabled"),
							checkable = item.optBoolean("checkable"),
							checked = item.optBoolean("checked"),
							submenu = item.optBoolean("submenu"),
							icon = item.optString("icon"),
						)
					},
				)
			}
			"docks" -> {
				docks = json.optJSONArray("items").mapObjects { item ->
					DockItem(item.optString("id"), item.optString("title"), item.optString("icon"), item.optString("kind", "other"))
				}
			}
			"node_types" -> {
				nodeTypes = json.optJSONArray("items").mapObjects { item ->
					NodeTypeInfo(item.optString("name"), item.optString("parent"))
				}
			}
			"res_options" -> {
				resourceOptions = ResourceOptions(
					property = json.optString("property"),
					types = json.optJSONArray("types").strings(),
					files = json.optJSONArray("files").strings(),
				)
			}
			"file_content" -> {
				loadedFile = LoadedFile(json.optString("path"), json.optString("text"))
				fileContentVersion++
			}
			"file_written" -> {
				val path = json.optString("path")
				val text = json.optString("text", "")
				if (text.isNotEmpty() && loadedFile?.path == path) {
					loadedFile = LoadedFile(path, text)
				}
				writtenVersion++
			}
			"scripts" -> {
				scriptFiles = json.optJSONArray("items").strings()
			}
			"files" -> {
				fileListing = FileListing(
					path = json.optString("path", "res://"),
					dirs = json.optJSONArray("dirs").strings(),
					items = json.optJSONArray("items").strings(),
				)
			}
			"check" -> {
				val path = json.optString("path")
				val items = json.optJSONArray("items").mapObjects { item ->
					ScriptIssue(item.optInt("line"), item.optInt("column"), item.optString("message"))
				}
				issues = issues + (path to items)
			}
			"complete" -> {
				completion = json.optJSONArray("items").strings()
				val parsedOptions = json.optJSONArray("options").mapObjects { item ->
					CompletionOption(
						display = item.optString("display"),
						insert = item.optString("insert"),
						kind = item.optInt("kind"),
						location = item.optInt("location"),
					)
				}
				completionOptions = if (parsedOptions.isNotEmpty()) {
					parsedOptions
				} else {
					completion.map { CompletionOption(it, it, 9, 1024) }
				}
				callHint = json.optString("call_hint")
				completionVersion++
			}
			"history" -> {
				history = json.optJSONArray("items").mapObjects { item ->
					HistoryEntry(
						name = item.optString("name"),
						redo = item.optBoolean("redo"),
						global = item.optBoolean("global"),
					)
				}
			}
			"groups" -> {
				groups = NodeGroups(
					node = json.optString("node"),
					hasNode = json.optBoolean("has_node"),
					items = json.optJSONArray("items").strings(),
				)
			}
			"signals" -> {
				signals = SignalsState(
					node = json.optString("node"),
					hasNode = json.optBoolean("has_node"),
					items = json.optJSONArray("items").mapObjects { item ->
						SignalInfo(
							name = item.optString("name"),
							links = item.optJSONArray("links").strings(),
						)
					},
				)
			}
			"output" -> {
				output = json.optJSONArray("items").mapObjects { item ->
					LogEntry(item.optString("text"), item.optInt("type"))
				}
			}
			"audio" -> {
				audioBuses = json.optJSONArray("items").mapObjects { item ->
					AudioBus(
						index = item.optInt("index"),
						name = item.optString("name"),
						volume = item.optDouble("volume"),
						mute = item.optBoolean("mute"),
						solo = item.optBoolean("solo"),
					)
				}
			}
			"imports" -> {
				importFiles = json.optJSONArray("items").strings()
			}
			"import_info" -> {
				importInfo = ImportInfo(
					path = json.optString("path"),
					importer = json.optString("importer"),
					params = json.optJSONArray("items").mapObjects { item ->
						ImportParam(item.optString("name"), item.optString("value"))
					},
				)
			}
			"animation" -> {
				animationNodes = json.optJSONArray("items").mapObjects { item ->
					AnimationNodeInfo(
						id = item.optString("id"),
						name = item.optString("name"),
						path = item.optString("path"),
						kind = item.optString("kind", "player"),
						active = item.optBoolean("active"),
						current = item.optString("current"),
						animations = item.optJSONArray("animations").mapObjects { anim ->
							AnimationEntry(
								name = anim.optString("name"),
								length = anim.optDouble("length"),
								loop = anim.optInt("loop"),
								tracks = anim.optInt("tracks"),
							)
						},
						rootType = item.optString("root_type"),
						rootCaption = item.optString("root_caption"),
						advanceExpressionBaseNode = item.optString("advance_expression_base_node", "."),
						isStateMachine = item.optBoolean("is_state_machine"),
						isBlendTree = item.optBoolean("is_blend_tree"),
						currentState = item.optString("current_state"),
						fadingFrom = item.optString("fading_from"),
						travelPath = item.optJSONArray("travel_path").strings(),
						statePlaying = item.optBoolean("state_playing"),
						stateEnd = item.optBoolean("state_end"),
						statePosition = item.optDouble("state_position"),
						stateLength = item.optDouble("state_length"),
						states = item.optJSONArray("states").mapObjects { state ->
							AnimationTreeState(
								name = state.optString("name"),
								type = state.optString("type"),
								caption = state.optString("caption"),
							)
						},
						transitions = item.optJSONArray("transitions").mapObjects { transition ->
							AnimationTreeTransition(
								from = transition.optString("from"),
								to = transition.optString("to"),
								switchMode = transition.optInt("switch_mode"),
								advanceMode = transition.optInt("advance_mode"),
								advanceCondition = transition.optString("advance_condition"),
								advanceExpression = transition.optString("advance_expression"),
								xfade = transition.optDouble("xfade"),
								priority = transition.optInt("priority", 1),
							)
						},
						treeNodes = item.optJSONArray("tree_nodes").mapObjects { node ->
							AnimationTreeNode(
								name = node.optString("name"),
								type = node.optString("type"),
								caption = node.optString("caption"),
							)
						},
						parameters = item.optJSONArray("parameters").mapObjects { parameter ->
							AnimationTreeParameter(
								name = parameter.optString("name"),
								type = parameter.optString("type"),
								hint = parameter.optString("hint"),
								value = parameter.optString("value"),
								readOnly = parameter.optBoolean("read_only"),
							)
						},
					)
				}
			}
			"animation_detail" -> {
				animationDetail = AnimationDetail(
					nodeId = json.optString("id"),
					name = json.optString("name"),
					path = json.optString("path"),
					animation = json.optString("animation"),
					length = json.optDouble("length"),
					step = json.optDouble("step", 0.1),
					loop = json.optInt("loop"),
					position = json.optDouble("position"),
					playing = json.optBoolean("playing"),
					speed = json.optDouble("speed", 1.0),
					tracks = json.optJSONArray("tracks").mapObjects { track ->
						AnimationTrackInfo(
							index = track.optInt("index"),
							path = track.optString("path"),
							type = track.optInt("type"),
							typeName = track.optString("type_name"),
							enabled = track.optBoolean("enabled", true),
							keys = track.optJSONArray("keys").mapObjects { key ->
								AnimationKeyInfo(
									time = key.optDouble("time"),
									transition = key.optDouble("transition", 1.0),
									value = key.optString("value"),
								)
							},
						)
					},
				)
			}
			"animation_position" -> {
				animationPlayback = AnimationPlayback(
					nodeId = json.optString("id"),
					position = json.optDouble("position"),
					playing = json.optBoolean("playing"),
					current = json.optString("current"),
					speed = json.optDouble("speed", 1.0),
					stateLength = json.optDouble("state_length"),
					fadingFrom = json.optString("fading_from"),
					travelPath = json.optJSONArray("travel_path").strings(),
					stateEnd = json.optBoolean("state_end"),
				)
			}
			"animation_graph" -> {
				animationGraph = AnimationGraph(
					id = json.optString("id"),
					path = json.optJSONArray("path").strings(),
					rootType = json.optString("root_type"),
					isStateMachine = json.optBoolean("is_state_machine"),
					isBlendTree = json.optBoolean("is_blend_tree"),
					canEdit = json.optBoolean("can_edit"),
					hasParent = json.optBoolean("has_parent"),
					nodes = json.optJSONArray("nodes").mapObjects { graphNode ->
						AnimationGraphNode(
							name = graphNode.optString("name"),
							type = graphNode.optString("type"),
							caption = graphNode.optString("caption"),
							x = graphNode.optDouble("x").toFloat(),
							y = graphNode.optDouble("y").toFloat(),
							isStart = graphNode.optBoolean("is_start"),
							isEnd = graphNode.optBoolean("is_end"),
							isOutput = graphNode.optBoolean("is_output"),
							canEnter = graphNode.optBoolean("can_enter"),
							animation = graphNode.optString("animation"),
							inputs = graphNode.optJSONArray("inputs").mapObjects { input ->
								AnimationGraphPort(
									name = input.optString("name"),
									index = input.optInt("index"),
									connectedFrom = input.optString("connected_from"),
								)
							},
						)
					},
					links = json.optJSONArray("links").mapObjects { link ->
						AnimationGraphLink(
							from = link.optString("from"),
							to = link.optString("to"),
							port = link.optInt("port", -1),
							switchMode = link.optInt("switch_mode"),
							advanceMode = link.optInt("advance_mode"),
							advanceCondition = link.optString("advance_condition"),
							advanceExpression = link.optString("advance_expression"),
							xfade = link.optDouble("xfade").toFloat(),
							priority = link.optInt("priority", 1),
						)
					},
					allowedTypes = json.optJSONArray("allowed_types").strings(),
					animations = json.optJSONArray("animations").strings(),
					blendSpace = json.optJSONObject("blend_space")?.let { space ->
						AnimationBlendSpace(
							is2d = space.optBoolean("is_2d"),
							minX = space.optDouble("min_x").toFloat(),
							minY = space.optDouble("min_y").toFloat(),
							maxX = space.optDouble("max_x").toFloat(),
							maxY = space.optDouble("max_y").toFloat(),
							snapX = space.optDouble("snap_x").toFloat(),
							snapY = space.optDouble("snap_y").toFloat(),
							blendMode = space.optInt("blend_mode"),
							syncMode = space.optInt("sync_mode"),
							cyclicLength = space.optDouble("cyclic_length").toFloat(),
							xLabel = space.optString("x_label"),
							yLabel = space.optString("y_label"),
							autoTriangles = space.optBoolean("auto_triangles", true),
							points = space.optJSONArray("points").mapObjects { point ->
								AnimationBlendPoint(
									index = point.optInt("index"),
									x = point.optDouble("x").toFloat(),
									y = point.optDouble("y").toFloat(),
									name = point.optString("name"),
									animation = point.optString("animation"),
									type = point.optString("type"),
								)
							},
							triangles = space.optJSONArray("triangles").mapObjects { triangle ->
								AnimationBlendTriangle(
									a = triangle.optInt("a"),
									b = triangle.optInt("b"),
									c = triangle.optInt("c"),
								)
							},
						)
					},
				)
			}
			"node_preview" -> {
				val key = json.optString("key")
				val png = json.optString("png")
				if (key.isNotEmpty() && png.isNotEmpty()) {
					runCatching {
						val bytes = Base64.decode(png, Base64.DEFAULT)
						val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching
						GodotIconStore.putImage(key, bitmap.asImageBitmap())
					}
				}
				nodePreview = NodePreview(
					id = json.optString("id"),
					nodeClass = json.optString("node_class"),
					kind = json.optString("kind"),
					imageKey = key,
					hasTexture = json.optBoolean("has_texture"),
					width = json.optInt("width"),
					height = json.optInt("height"),
					regionEnabled = json.optBoolean("region_enabled"),
					regionX = json.optDouble("region_x").toFloat(),
					regionY = json.optDouble("region_y").toFloat(),
					regionWidth = json.optDouble("region_w").toFloat(),
					regionHeight = json.optDouble("region_h").toFloat(),
					hframes = json.optInt("hframes", 1),
					vframes = json.optInt("vframes", 1),
					frame = json.optInt("frame"),
					flipH = json.optBoolean("flip_h"),
					flipV = json.optBoolean("flip_v"),
					centered = json.optBoolean("centered", true),
					offsetX = json.optDouble("offset_x").toFloat(),
					offsetY = json.optDouble("offset_y").toFloat(),
					scaleX = json.optDouble("scale_x", 1.0).toFloat(),
					scaleY = json.optDouble("scale_y", 1.0).toFloat(),
					rotation = json.optDouble("rotation").toFloat(),
					modulate = json.optString("modulate", "#ffffffff"),
				)
			}
			"sprite_frames_info" -> {
				nodeFrameInfo = NodeFrameInfo(
					id = json.optString("id"),
					kind = json.optString("kind", "none"),
					hframes = json.optInt("hframes", 1),
					vframes = json.optInt("vframes", 1),
					totalFrames = json.optInt("total_frames"),
					frame = json.optInt("frame"),
					animation = json.optString("animation"),
					animations = json.optJSONArray("animations").mapObjects { anim ->
						FrameAnimationInfo(
							name = anim.optString("name"),
							frames = anim.optInt("frames"),
							speed = anim.optDouble("speed", 5.0),
						)
					},
				)
			}
			"tilemap" -> {
				tilemaps = json.optJSONArray("items").mapObjects { item ->
					TileMapInfo(
						id = item.optString("id"),
						name = item.optString("name"),
						path = item.optString("path"),
						tileSet = item.optString("tile_set"),
						usedCells = item.optInt("used_cells"),
						sources = item.optJSONArray("sources").mapObjects { source ->
							TileSourceInfo(
								id = source.optInt("id"),
								name = source.optString("name"),
								texture = source.optString("texture"),
								tiles = source.optInt("tiles"),
							)
						},
					)
				}
			}
			"theme" -> {
				themeState = ThemeState(
					source = json.optString("source", "editor"),
					items = json.optJSONArray("items").mapObjects { item ->
						ThemeTypeInfo(
							name = item.optString("name"),
							colors = item.optJSONArray("colors").mapObjects { color ->
								ThemeColor(color.optString("name"), color.optString("value"))
							},
							constants = item.optJSONArray("constants").mapObjects { value ->
								ThemeValue(value.optString("name"), value.optString("value"))
							},
							fontSizes = item.optJSONArray("font_sizes").mapObjects { value ->
								ThemeValue(value.optString("name"), value.optString("value"))
							},
							fonts = item.optJSONArray("fonts").strings(),
							styles = item.optJSONArray("styles").strings(),
							icons = item.optJSONArray("icons").strings(),
						)
					},
				)
			}
			"spriteframes" -> {
				spriteFrames = json.optJSONArray("items").mapObjects { item ->
					SpriteFramesInfo(
						id = item.optString("id"),
						name = item.optString("name"),
						path = item.optString("path"),
						animation = item.optString("animation"),
						playing = item.optBoolean("playing"),
						animations = item.optJSONArray("animations").mapObjects { anim ->
							SpriteAnimationInfo(
								name = anim.optString("name"),
								speed = anim.optDouble("speed"),
								loop = anim.optBoolean("loop"),
								frameCount = anim.optInt("frame_count"),
								frames = anim.optJSONArray("frames").mapObjects { frame ->
									SpriteFrameInfo(frame.optString("texture"), frame.optDouble("duration"))
								},
							)
						},
					)
				}
			}
			"shader" -> {
				shaders = json.optJSONArray("items").mapObjects { item ->
					ShaderInfo(
						id = item.optString("id"),
						name = item.optString("name"),
						path = item.optString("path"),
						shader = item.optString("shader"),
						params = item.optJSONArray("params").mapObjects { param ->
							ShaderParam(param.optString("name"), param.optString("type"), param.optString("value"))
						},
					)
				}
			}
			"search" -> {
				searchState = SearchState(
					query = json.optString("query"),
					items = json.optJSONArray("items").mapObjects { item ->
						SearchHit(
							path = item.optString("path"),
							line = item.optInt("line"),
							column = item.optInt("column"),
							text = item.optString("text"),
						)
					},
				)
			}
			"dock_generic" -> {
				dockGeneric = DockGenericState(
					id = json.optString("id"),
					title = json.optString("title"),
					items = json.optJSONArray("items").mapObjects { item ->
						ToolbarItem(
							id = item.optString("id"),
							label = item.optString("label"),
							text = item.optString("text"),
							icon = item.optString("icon"),
							pressed = item.optBoolean("pressed"),
							disabled = item.optBoolean("disabled"),
							menu = item.optBoolean("menu"),
							kind = item.optString("kind", "button"),
							value = item.optString("value"),
							options = item.optString("options"),
						)
					},
				)
			}
			"property_result" -> {
				val path = json.optString("path")
				if (path.isEmpty()) return
				if (json.optBoolean("ok")) {
					if (propertyErrors.containsKey(path)) propertyErrors = propertyErrors - path
				} else {
					propertyErrors = propertyErrors + (path to json.optString("message", "Valor inválido."))
				}
			}
			"runtime_error" -> {
				runtimeError = json.optString("message").ifBlank { "Erro desconhecido no jogo." }
			}
			"project_setting_value" -> {
				val name = json.optString("name")
				if (name.isNotEmpty()) {
					settingValues = settingValues + (name to json.optString("value"))
				}
			}
			"project_settings" -> {
				projectSettings = json.optJSONArray("items").mapObjects { item ->
					ProjectSetting(
						name = item.optString("name"),
						value = item.optString("value"),
						type = item.optString("type"),
						hint = item.optString("hint"),
						kind = item.optString("kind", "text"),
						restart = item.optBoolean("restart"),
					)
				}
			}
		}
	}

	private fun parseState(json: JSONObject) = EditorState(
		ready = json.optBoolean("ready"),
		project = json.optString("project"),
		name = json.optString("name"),
		playing = json.optBoolean("playing"),
		screen = json.optString("screen").ifEmpty { "2D" },
		dialog = json.optString("dialog"),
		panel = json.optString("panel"),
		scene = json.optString("scene"),
		selected = json.optString("selected"),
		inspected = json.optString("inspected"),
		depth = json.optInt("depth"),
		nodes = json.optJSONArray("nodes").mapObjects { node ->
			SceneNode(
				id = node.optString("id"),
				name = node.optString("name"),
				type = node.optString("type"),
				depth = node.optInt("depth"),
				selected = node.optBoolean("selected"),
				script = node.optBoolean("script"),
				instance = node.optBoolean("instance"),
				unique = node.optBoolean("unique"),
				visible = node.optInt("visible", -1),
			)
		},
		properties = json.optJSONArray("properties").mapObjects { property ->
			NodeProperty(
				name = property.optString("name"),
				kind = property.optString("kind", "raw"),
				type = property.optString("type"),
				value = property.optString("value"),
				options = property.optString("options"),
				components = property.optJSONArray("components").strings(),
				readonly = property.optBoolean("readonly"),
				changed = property.optBoolean("changed"),
			)
		},
		toolbar = json.optJSONArray("toolbar").mapObjects { item ->
			ToolbarItem(
				id = item.optString("id"),
				label = item.optString("label"),
				text = item.optString("text"),
				icon = item.optString("icon"),
				pressed = item.optBoolean("pressed"),
				disabled = item.optBoolean("disabled"),
				menu = item.optBoolean("menu"),
				kind = item.optString("kind", "button"),
				value = item.optString("value"),
				options = item.optString("options"),
			)
		},
		tabs = json.optJSONArray("tabs").mapObjects { tab ->
			SceneTab(tab.optString("title"), tab.optBoolean("current"))
		},
	)

	private fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> =
		if (this == null) emptyList() else List(length()) { transform(getJSONObject(it)) }

	private fun JSONArray?.strings(): List<String> =
		if (this == null) emptyList() else List(length()) { optString(it) }
}
