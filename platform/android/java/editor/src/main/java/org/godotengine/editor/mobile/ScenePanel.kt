package org.godotengine.editor.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

private val FALLBACK_TYPES = listOf(
	"Node", "Node2D", "Sprite2D", "AnimatedSprite2D", "Camera2D", "CharacterBody2D", "RigidBody2D",
	"StaticBody2D", "Area2D", "CollisionShape2D", "TileMapLayer", "Node3D", "MeshInstance3D",
	"Camera3D", "DirectionalLight3D", "OmniLight3D", "CharacterBody3D", "RigidBody3D",
	"StaticBody3D", "Area3D", "CollisionShape3D", "WorldEnvironment", "Control", "CanvasLayer",
	"Label", "Button", "TextureRect", "ColorRect", "VBoxContainer", "HBoxContainer",
	"MarginContainer", "Timer", "AudioStreamPlayer", "AnimationPlayer",
)

private data class SceneAction(
	val id: String,
	val label: String,
	val icon: String,
	val needsSelection: Boolean = true,
	val danger: Boolean = false,
)

private val sceneActions = listOf(
	SceneAction("instantiate", "Instanciar cena…", "Instance"),
	SceneAction("change_type", "Mudar tipo…", "Edit"),
	SceneAction("reparent", "Reparentar…", "Node"),
	SceneAction("reparent_new", "Reparentar para novo nó…", "Add"),
	SceneAction("duplicate", "Duplicar", "Duplicate"),
	SceneAction("cut", "Recortar", "ActionCut"),
	SceneAction("copy", "Copiar", "ActionCopy"),
	SceneAction("paste", "Colar", "ActionPaste"),
	SceneAction("paste_sibling", "Colar como irmão", "ActionPaste"),
	SceneAction("move_up", "Mover para cima", "ArrowUp"),
	SceneAction("move_down", "Mover para baixo", "ArrowDown"),
	SceneAction("detach_script", "Remover script", "ScriptRemove"),
	SceneAction("extend_script", "Estender script…", "ScriptExtend"),
	SceneAction("make_root", "Tornar raiz da cena", "Node2D"),
	SceneAction("save_branch", "Salvar ramo como cena…", "Save"),
	SceneAction("unique_name", "Nome único na cena", "SceneUniqueName"),
	SceneAction("editable_children", "Filhos editáveis", "Edit"),
	SceneAction("make_local", "Tornar local", "Instance"),
	SceneAction("open_instance", "Abrir cena instanciada", "EditorFileDialog"),
	SceneAction("documentation", "Abrir documentação", "Info"),
	SceneAction("delete", "Excluir nó", "Remove", danger = true),
)

@Composable
fun ScenePanel(state: EditorState, bridge: MobileBridge?, onInspect: () -> Unit) {
	var adding by remember { mutableStateOf(false) }
	var deleting by remember { mutableStateOf(false) }
	var renaming by remember { mutableStateOf(false) }
	var actionsOpen by remember { mutableStateOf(false) }
	var attaching by remember { mutableStateOf(false) }
	var instantiating by remember { mutableStateOf(false) }
	var multi by remember { mutableStateOf(false) }
	var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }

	val selected = state.nodes.firstOrNull { it.id == state.selected }
	val rootId = state.nodes.firstOrNull()?.id

	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			GIconButton("Add", "Adicionar nó", size = 36, iconSize = 18, enabled = rootId != null, onClick = { adding = true })
			GIconButton("Duplicate", "Duplicar", size = 36, iconSize = 18, enabled = state.selected.isNotEmpty(), onClick = {
				bridge?.send("tree_tool", "duplicate")
			})
			GIconButton("Rename", "Renomear", size = 36, iconSize = 18, enabled = state.selected.isNotEmpty(), onClick = { renaming = true })
			GIconButton("Remove", "Excluir", size = 36, iconSize = 18, enabled = state.selected.isNotEmpty() && state.selected != rootId, onClick = { deleting = true })
			GIconButton("ScriptCreate", "Anexar script", size = 36, iconSize = 18, enabled = state.selected.isNotEmpty(), onClick = { attaching = true })
			GIconButton("EditorInspector", "Inspecionar", size = 36, iconSize = 18, enabled = state.selected.isNotEmpty(), onClick = onInspect)
			GIconButton("Tools", "Mais ações", size = 36, iconSize = 18, onClick = { actionsOpen = true })
		}
		GDivider()
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			GText("${state.nodes.size} nó(s)", color = GodotColors.textDim, size = 11, modifier = Modifier.weight(1f))
			GChip("Multi", selected = multi, icon = "Node", onClick = { multi = !multi })
		}
		GDivider()
		if (state.nodes.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
				GText("Abra uma cena na aba Arquivos.", color = GodotColors.textDim, size = 12)
			}
		} else {
			val visibleNodes = visibleTree(state.nodes, collapsed)
			val hasChildren = remember(state.nodes) {
				buildSet {
					state.nodes.forEachIndexed { index, node ->
						if (index + 1 < state.nodes.size && state.nodes[index + 1].depth > node.depth) add(node.id)
					}
				}
			}
			LazyColumn(Modifier.fillMaxWidth()) {
				items(visibleNodes, key = { it.id }) { node ->
					SceneNodeRow(
						node = node,
						isCollapsed = node.id in collapsed,
						hasChildren = node.id in hasChildren,
						onToggleCollapse = {
							collapsed = if (node.id in collapsed) collapsed - node.id else collapsed + node.id
						},
						onSelect = {
							if (multi) bridge?.send("select_toggle", node.id) else bridge?.send("select", node.id)
						},
						onVisibility = { bridge?.send("toggle_visible", node.id) },
					)
				}
			}
		}
	}

	if (adding) {
		NodeTypePickerDialog(
			types = bridge?.nodeTypes.orEmpty(),
			onRequest = { bridge?.send("node_types") },
			onDismiss = { adding = false },
			onPick = { adding = false; bridge?.send("add_node", it) },
		)
	}
	if (deleting) {
		ConfirmDialog("Excluir nó?", "Os filhos dele também serão removidos.", "Excluir", { deleting = false }) {
			deleting = false
			bridge?.send("tree_tool", "delete")
		}
	}
	if (renaming) {
		TextDialog("Renomear nó", "Novo nome", initial = selected?.name.orEmpty(), onDismiss = { renaming = false }) { name ->
			renaming = false
			bridge?.send("rename_node", name)
		}
	}
	if (attaching) {
		AttachScriptDialog(
			project = state.project,
			onDismiss = { attaching = false },
			onPick = { path -> attaching = false; bridge?.send("attach_script", path) },
		)
	}
	if (instantiating) {
		ScenePickerDialog(
			project = state.project,
			onDismiss = { instantiating = false },
			onPick = { path -> instantiating = false; bridge?.send("instantiate_scene", path) },
		)
	}
	if (actionsOpen) {
		SceneActionsDialog(
			enabled = state.selected.isNotEmpty(),
			onDismiss = { actionsOpen = false },
			onAction = { id ->
				actionsOpen = false
				when (id) {
					"attach_script" -> attaching = true
					"instantiate" -> instantiating = true
					else -> bridge?.send("tree_tool", id)
				}
			},
		)
	}
}

private fun visibleTree(nodes: List<SceneNode>, collapsed: Set<String>): List<SceneNode> {
	val result = ArrayList<SceneNode>(nodes.size)
	var hiddenDepth = Int.MAX_VALUE
	for (node in nodes) {
		if (node.depth > hiddenDepth) continue
		hiddenDepth = Int.MAX_VALUE
		result.add(node)
		if (node.id in collapsed) hiddenDepth = node.depth
	}
	return result
}

@Composable
private fun SceneNodeRow(
	node: SceneNode,
	isCollapsed: Boolean,
	hasChildren: Boolean,
	onToggleCollapse: () -> Unit,
	onSelect: () -> Unit,
	onVisibility: () -> Unit,
) {
	Row(
		Modifier
			.fillMaxWidth()
			.background(if (node.selected) GodotColors.selection else GodotColors.base)
			.gClickable(onClick = onSelect)
			.padding(start = (4 + node.depth.coerceAtMost(12) * 12).dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(4.dp),
	) {
		if (hasChildren) {
			GIconButton(
				if (isCollapsed) "GuiTreeArrowRight" else "GuiTreeArrowDown",
				if (isCollapsed) "Expandir" else "Recolher",
				size = 22,
				iconSize = 12,
				onClick = onToggleCollapse,
			)
		} else {
			Spacer(Modifier.width(22.dp))
		}
		GodotIcon(node.type, Modifier.size(16.dp))
		Column(Modifier.weight(1f)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				GText(
					node.name,
					size = 13,
					color = if (node.selected) GodotColors.text else GodotColors.text,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.weight(1f, fill = false),
				)
				if (node.script) GodotIcon("Script", Modifier.size(11.dp), 0.8f)
				if (node.instance) GodotIcon("Instance", Modifier.size(11.dp), 0.8f)
				if (node.unique) GodotIcon("SceneUniqueName", Modifier.size(11.dp), 0.8f)
			}
			GText(node.type, color = GodotColors.textDisabled, size = 9, maxLines = 1)
		}
		if (node.visible >= 0) {
			GIconButton(
				if (node.visible == 1) "GuiVisibilityVisible" else "GuiVisibilityHidden",
				"Alternar visibilidade",
				size = 30,
				iconSize = 15,
				onClick = onVisibility,
			)
		}
	}
}

@Composable
internal fun NodeTypePickerDialog(
	types: List<NodeTypeInfo>,
	onRequest: () -> Unit,
	onDismiss: () -> Unit,
	onPick: (String) -> Unit,
	title: String = "Adicionar nó",
	placeholder: String = "Buscar classe…",
) {
	var query by remember { mutableStateOf("") }
	androidx.compose.runtime.LaunchedEffect(types.isEmpty()) {
		if (types.isEmpty()) onRequest()
	}
	val names = if (types.isEmpty()) FALLBACK_TYPES.map { NodeTypeInfo(it, "") } else types
	val matches = if (query.isBlank()) names else names.filter {
		it.name.contains(query, ignoreCase = true) || it.parent.contains(query, ignoreCase = true)
	}
	GDialog(title, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GTextField(query, { query = it }, placeholder = placeholder, modifier = Modifier.fillMaxWidth())
			if (query.isNotBlank() && names.none { it.name.equals(query.trim(), ignoreCase = true) }) {
				GButton("Usar \"${query.trim()}\"", icon = "Add", selected = true, onClick = { onPick(query.trim()) })
			}
			LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).background(GodotColors.input)) {
				items(matches, key = { it.name }) { type ->
					Row(
						Modifier.fillMaxWidth().gClickable { onPick(type.name) }.padding(horizontal = 10.dp, vertical = 9.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						GodotIcon(type.name, Modifier.size(16.dp))
						Column(Modifier.weight(1f)) {
							GText(type.name, size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
							if (type.parent.isNotEmpty()) {
								GText(type.parent, color = GodotColors.textDisabled, size = 9, maxLines = 1)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun AttachScriptDialog(project: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
	val scripts = remember(project) {
		val root = File(project)
		if (!root.isDirectory) emptyList() else root.walkTopDown()
			.onEnter { it.name != ".godot" && !it.name.startsWith(".") }
			.filter { it.isFile && it.extension == "gd" }
			.map { GodotAssets.resPath(project, it) }
			.sorted()
			.toList()
	}
	var query by remember { mutableStateOf("") }
	val matches = scripts.filter { it.contains(query, ignoreCase = true) }
	GDialog("Anexar script", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GTextField(query, { query = it }, placeholder = "Buscar script…", modifier = Modifier.fillMaxWidth())
			if (matches.isEmpty()) {
				GText("Nenhum script .gd encontrado.", color = GodotColors.textDim, size = 12, modifier = Modifier.padding(8.dp))
			} else {
				LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).background(GodotColors.input)) {
					items(matches) { path ->
						Row(
							Modifier.fillMaxWidth().gClickable { onPick(path) }.padding(horizontal = 10.dp, vertical = 10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(10.dp),
						) {
							GodotIcon("Script", Modifier.size(16.dp))
							GText(path.removePrefix("res://"), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun ScenePickerDialog(project: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
	val scenes = remember(project) {
		val root = File(project)
		if (!root.isDirectory) emptyList() else root.walkTopDown()
			.onEnter { it.name != ".godot" && !it.name.startsWith(".") }
			.filter { it.isFile && it.extension.lowercase() in setOf("tscn", "scn") }
			.map { GodotAssets.resPath(project, it) }
			.sorted()
			.toList()
	}
	var query by remember { mutableStateOf("") }
	val matches = scenes.filter { it.contains(query, ignoreCase = true) }
	GDialog("Instanciar cena", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GText(
				"A cena escolhida será instanciada como filha do nó selecionado.",
				color = GodotColors.textDim,
				size = 11,
			)
			GTextField(query, { query = it }, placeholder = "Buscar cena…", modifier = Modifier.fillMaxWidth())
			if (matches.isEmpty()) {
				GText("Nenhuma cena .tscn ou .scn encontrada.", color = GodotColors.textDim, size = 12, modifier = Modifier.padding(8.dp))
			} else {
				LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).background(GodotColors.input)) {
					items(matches) { path ->
						Row(
							Modifier.fillMaxWidth().gClickable { onPick(path) }.padding(horizontal = 10.dp, vertical = 10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(10.dp),
						) {
							GodotIcon("PackedScene", Modifier.size(16.dp))
							Column(Modifier.weight(1f)) {
								GText(path.substringAfterLast('/'), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
								GText(path.removePrefix("res://"), color = GodotColors.textDim, size = 9, maxLines = 1, overflow = TextOverflow.Ellipsis)
							}
						}
					}
				}
			}
		}
	}
}

@Composable
private fun SceneActionsDialog(enabled: Boolean, onDismiss: () -> Unit, onAction: (String) -> Unit) {
	GDialog("Ações do nó", onDismiss) {
		Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(1.dp)) {
			sceneActions.forEach { action ->
				val active = enabled || !action.needsSelection
				Row(
					Modifier.fillMaxWidth()
						.gClickable(enabled = active) { onAction(action.id) }
						.padding(horizontal = 8.dp, vertical = 10.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					GodotIcon(action.icon, Modifier.size(16.dp), if (active) 1f else 0.35f)
					GText(
						action.label,
						color = when {
							!active -> GodotColors.textDisabled
							action.danger -> GodotColors.danger
							else -> GodotColors.text
						},
						size = 13,
					)
				}
			}
		}
	}
}
