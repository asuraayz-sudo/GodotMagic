package org.godotengine.editor.mobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

private val NODE_TYPES = listOf(
	"Node", "Node2D", "Sprite2D", "AnimatedSprite2D", "Camera2D", "CharacterBody2D", "RigidBody2D", "StaticBody2D",
	"Area2D", "CollisionShape2D", "TileMapLayer", "Node3D", "MeshInstance3D", "Camera3D", "DirectionalLight3D",
	"OmniLight3D", "CharacterBody3D", "RigidBody3D", "StaticBody3D", "Area3D", "CollisionShape3D",
	"WorldEnvironment", "Control", "CanvasLayer", "Label", "Button", "TextureRect", "ColorRect",
	"VBoxContainer", "HBoxContainer", "MarginContainer", "Timer", "AudioStreamPlayer", "AnimationPlayer",
)

@Composable
fun ScenePanel(state: EditorState, bridge: MobileBridge?, onInspect: () -> Unit) {
	var adding by remember { mutableStateOf(false) }
	var deleting by remember { mutableStateOf(false) }
	val rootId = state.nodes.firstOrNull()?.id
	Column(Modifier.fillMaxSize()) {
		Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			Button(onClick = { adding = true }, enabled = rootId != null) { Text("Adicionar nó") }
			OutlinedButton(
				onClick = { deleting = true },
				enabled = state.selected.isNotEmpty() && state.selected != rootId,
			) { Text("Excluir") }
			IconButton(onClick = onInspect, enabled = state.selected.isNotEmpty()) { Icon(Icons.Filled.Tune, "Inspecionar") }
		}
		if (state.nodes.isEmpty()) EmptyHint("Abra uma cena na aba Arquivos.")
		LazyColumn(Modifier.weight(1f)) {
			items(state.nodes, key = { it.id }) { node ->
				val selected = node.id == state.selected
				ListItem(
					headlineContent = { Text(node.name) },
					supportingContent = { Text(node.type) },
					trailingContent = { if (selected) Icon(Icons.Filled.Check, "Selecionado") },
					modifier = Modifier.clickable { bridge?.send("select", node.id) }
						.padding(start = (node.depth.coerceAtMost(8) * 16).dp),
				)
			}
		}
	}
	if (adding) {
		AddNodeDialog({ adding = false }) { adding = false; bridge?.send("add_node", it) }
	}
	if (deleting) {
		ConfirmDialog("Excluir nó?", "Os filhos dele também serão removidos.", "Excluir", { deleting = false }) {
			deleting = false
			bridge?.send("delete_node")
		}
	}
}

@Composable
private fun AddNodeDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
	var query by remember { mutableStateOf("") }
	val matches = NODE_TYPES.filter { it.contains(query, ignoreCase = true) }
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text("Adicionar nó") },
		text = {
			Column {
				OutlinedTextField(query, { query = it }, label = { Text("Buscar ou digitar a classe") }, singleLine = true)
				LazyColumn(Modifier.heightIn(max = 320.dp)) {
					items(matches) { Text(it, Modifier.fillMaxWidth().clickable { onPick(it) }.padding(14.dp)) }
					if (query.isNotBlank() && query !in NODE_TYPES) {
						item { TextButton(onClick = { onPick(query.trim()) }) { Text("Usar \"${query.trim()}\"") } }
					}
				}
			}
		},
		confirmButton = {},
		dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
	)
}

@Composable
fun InspectorPanel(state: EditorState, bridge: MobileBridge?) {
	var query by remember { mutableStateOf("") }
	if (state.selected.isEmpty()) {
		EmptyHint("Selecione um nó na aba Cena ou direto na vista.")
		return
	}
	Column(Modifier.fillMaxSize()) {
		OutlinedTextField(
			query, { query = it },
			label = { Text("Filtrar propriedades") },
			singleLine = true,
			modifier = Modifier.fillMaxWidth().padding(8.dp),
		)
		LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
			items(
				state.properties.filter { it.name.contains(query, ignoreCase = true) },
				key = { state.selected + "/" + it.name },
			) { property ->
				PropertyRow(property) {
					bridge?.send("set_property", it, mapOf("node" to state.selected, "property" to property.name))
				}
			}
		}
	}
}

@Composable
private fun PropertyRow(property: NodeProperty, onChange: (String) -> Unit) {
	val options = remember(property.options) {
		// Formato do Godot: "A,B,C" ou "A:1,B:4".
		var next = 0
		property.options.split(",").filter { it.isNotEmpty() }.map {
			val value = it.substringAfter(':', "").toIntOrNull() ?: next
			next = value + 1
			it.substringBefore(':') to value.toString()
		}
	}
	when {
		property.type == "bool" -> Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
			Text(property.name, Modifier.weight(1f))
			Switch(property.value == "true", { onChange(it.toString()) })
		}
		property.type == "int" && options.isNotEmpty() -> {
			var open by remember { mutableStateOf(false) }
			Box(Modifier.fillMaxWidth().padding(8.dp)) {
				OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
					val current = options.firstOrNull { it.second == property.value }?.first ?: property.value
					Text("${property.name}: $current")
				}
				DropdownMenu(open, { open = false }) {
					options.forEach { (label, value) ->
						DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onChange(value) })
					}
				}
			}
		}
		else -> {
			var text by remember(property.value) { mutableStateOf(property.value) }
			OutlinedTextField(
				text, { text = it },
				label = { Text("${property.name} (${property.type})") },
				modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
				keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
				keyboardActions = KeyboardActions(onDone = { onChange(text) }),
				trailingIcon = {
					if (text != property.value) {
						IconButton(onClick = { onChange(text) }) { Icon(Icons.Filled.Check, "Aplicar") }
					}
				},
			)
		}
	}
}

@Composable
fun EmptyHint(text: String) {
	Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Text(text) }
}
