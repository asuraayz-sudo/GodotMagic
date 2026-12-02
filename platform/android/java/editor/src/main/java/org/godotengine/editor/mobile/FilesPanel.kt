package org.godotengine.editor.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun FilesPanel(state: EditorState, bridge: MobileBridge?, onSceneOpened: () -> Unit, onScript: (File) -> Unit) {
	val root = File(state.project)
	var current by remember { mutableStateOf("res://") }
	var query by remember { mutableStateOf("") }
	var newTarget by remember { mutableStateOf<String?>(null) }
	var actionTarget by remember { mutableStateOf<File?>(null) }
	var renameTarget by remember { mutableStateOf<File?>(null) }
	var deleteTarget by remember { mutableStateOf<File?>(null) }

	LaunchedEffect(current) { bridge?.requestFiles(current) }
	LaunchedEffect(bridge?.writtenVersion) { bridge?.requestFiles(current) }

	fun resOf(name: String) = if (current == "res://") "res://$name" else "$current/$name"
	fun fileOf(res: String) = File(root, res.removePrefix("res://"))

	val listing = bridge?.fileListing?.takeIf { it.path == current }
	val dirs = listing?.dirs.orEmpty().filter { query.isBlank() || it.substringAfterLast('/').contains(query, true) }
	val files = listing?.items.orEmpty().filter { query.isBlank() || it.substringAfterLast('/').contains(query, true) }

	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 6.dp, vertical = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(4.dp),
		) {
			if (current != "res://") {
				GIconButton("ArrowUp", "Subir", size = 34, iconSize = 16, onClick = {
					current = current.substringBeforeLast('/', "res://").ifEmpty { "res://" }
				})
			}
			Row(
				Modifier.weight(1f).horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
			) {
				breadcrumbs(current).forEachIndexed { index, (label, path) ->
					if (index > 0) GText("/", color = GodotColors.textDisabled, size = 12)
					GText(
						label,
						Modifier.gClickable { current = path }.padding(horizontal = 5.dp, vertical = 6.dp),
						color = if (index == breadcrumbs(current).lastIndex) GodotColors.text else GodotColors.accentBright,
						size = 12,
						maxLines = 1,
					)
				}
			}
			GIconButton("Reload", "Atualizar", size = 34, iconSize = 15, onClick = {
				bridge?.send("rescan")
				bridge?.requestFiles(current)
			})
			GIconButton("Add", "Novo", size = 34, iconSize = 17, onClick = { newTarget = "menu" })
		}
		GDivider()
		GTextField(
			value = query,
			onValueChange = { query = it },
			placeholder = "Filtrar arquivos…",
			modifier = Modifier.fillMaxWidth().padding(8.dp),
		)
		if (listing == null) {
			Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Carregando arquivos…", color = GodotColors.textDim, size = 12)
			}
		} else if (dirs.isEmpty() && files.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Pasta vazia.", color = GodotColors.textDim, size = 12)
			}
		} else {
			LazyColumn(Modifier.fillMaxWidth()) {
				items(dirs, key = { "dir:$it" }) { dir ->
					FileRow(
						name = dir.substringAfterLast('/'),
						icon = "Folder",
						directory = true,
						onOpen = { current = dir },
					)
				}
				items(files, key = { "file:$it" }) { path ->
					val file = fileOf(path)
					FileRow(
						name = path.substringAfterLast('/'),
						icon = GodotAssets.fileIcon(file),
						directory = false,
						onOpen = {
							when {
								GodotAssets.isSceneFile(file) -> {
									bridge?.send("open", path)
									onSceneOpened()
								}
								GodotAssets.isTextFile(file) -> onScript(file)
								else -> Unit
							}
						},
						onActions = { actionTarget = file },
					)
				}
			}
		}
	}

	val menuTarget = newTarget
	if (menuTarget == "menu") {
		NewFileDialog(
			onScene = { type -> newTarget = "scene:$type" },
			onOther = { newTarget = "scene_type" },
			onScript = { newTarget = "script" },
			onFolder = { newTarget = "folder" },
			onDismiss = { newTarget = null },
		)
	}
	if (menuTarget == "scene_type") {
		NodeTypePickerDialog(
			types = bridge?.nodeTypes.orEmpty(),
			onRequest = { bridge?.send("node_types") },
			onDismiss = { newTarget = "menu" },
			onPick = { type -> newTarget = "scene:$type" },
			title = "Tipo da nova cena",
			placeholder = "Buscar tipo de nó…",
		)
	}
	if (menuTarget?.startsWith("scene:") == true) {
		val nodeType = menuTarget.removePrefix("scene:")
		TextDialog(
			title = "Nova cena",
			label = "nome.tscn",
			initial = "new_scene.tscn",
			onDismiss = { newTarget = null },
			onConfirm = { name ->
				val clean = name.trim().ifEmpty { "new_scene" }.let { if (it.endsWith(".tscn")) it else "$it.tscn" }
				bridge?.send("new_scene", nodeType, mapOf("path" to resOf(clean)))
				bridge?.requestFiles(current)
				newTarget = null
				onSceneOpened()
			},
		)
	}
	if (menuTarget == "script") {
		TextDialog(
			title = "Novo script",
			label = "nome.gd",
			initial = "new_script.gd",
			onDismiss = { newTarget = null },
			onConfirm = { name ->
				val clean = name.trim().ifEmpty { "new_script" }.let { if (it.endsWith(".gd")) it else "$it.gd" }
				bridge?.writeFile(
					resOf(clean),
					"extends Node\n\n\nfunc _ready():\n\tpass\n",
				)
				bridge?.requestFiles(current)
				newTarget = null
			},
		)
	}
	if (menuTarget == "folder") {
		TextDialog(
			title = "Nova pasta",
			label = "nome",
			initial = "new_folder",
			onDismiss = { newTarget = null },
			onConfirm = { name ->
				bridge?.send("file_create_dir", resOf(name.trim().ifEmpty { "new_folder" }))
				bridge?.requestFiles(current)
				newTarget = null
			},
		)
	}
	val acting = actionTarget
	if (acting != null) {
		FileActionsDialog(
			name = acting.name,
			onRename = { renameTarget = acting; actionTarget = null },
			onDelete = { deleteTarget = acting; actionTarget = null },
			onDismiss = { actionTarget = null },
		)
	}
	val renaming = renameTarget
	if (renaming != null) {
		TextDialog(
			title = "Renomear",
			label = "novo nome",
			initial = renaming.name,
			onDismiss = { renameTarget = null },
			onConfirm = { name ->
				val from = GodotAssets.resPath(state.project, renaming)
				val to = resOf(name.trim().ifEmpty { renaming.name })
				if (from != to) bridge?.send("file_rename", from, mapOf("path" to to))
				bridge?.requestFiles(current)
				renameTarget = null
			},
		)
	}
	val deleting = deleteTarget
	if (deleting != null) {
		ConfirmDialog(
			"Excluir",
			"Remover \"${deleting.name}\"? Esta ação não pode ser desfeita.",
			"Excluir",
			onDismiss = { deleteTarget = null },
		) {
			bridge?.send("file_delete", GodotAssets.resPath(state.project, deleting))
			bridge?.requestFiles(current)
			deleteTarget = null
		}
	}
}

private fun breadcrumbs(path: String): List<Pair<String, String>> {
	val items = mutableListOf("projeto" to "res://")
	val relative = path.removePrefix("res://").trim('/')
	var accumulated = "res://"
	relative.split('/').filter { it.isNotBlank() }.forEach { segment ->
		accumulated = if (accumulated == "res://") "res://$segment" else "$accumulated/$segment"
		items.add(segment to accumulated)
	}
	return items
}

@Composable
private fun FileRow(
	name: String,
	icon: String,
	directory: Boolean,
	onOpen: () -> Unit,
	onActions: (() -> Unit)? = null,
) {
	Row(
		Modifier.fillMaxWidth().background(GodotColors.base).gClickable { onOpen() }
			.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		GodotIcon(icon, Modifier.size(19.dp))
		GText(
			name,
			Modifier.weight(1f),
			size = 13,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			color = if (directory) GodotColors.text else GodotColors.text,
		)
		if (onActions != null) {
			GIconButton("GuiTabMenu", "Ações", size = 30, iconSize = 15, onClick = onActions)
		}
	}
	GDivider()
}

@Composable
private fun FileActionsDialog(name: String, onRename: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
	GDialog(name, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GButton("Renomear", icon = "Edit", modifier = Modifier.fillMaxWidth(), onClick = onRename)
			GButton("Excluir", icon = "Remove", danger = true, modifier = Modifier.fillMaxWidth(), onClick = onDelete)
			GButton("Cancelar", modifier = Modifier.fillMaxWidth(), onClick = onDismiss)
		}
	}
}

@Composable
private fun NewFileDialog(
	onScene: (String) -> Unit,
	onOther: () -> Unit,
	onScript: () -> Unit,
	onFolder: () -> Unit,
	onDismiss: () -> Unit,
) {
	GDialog("Novo", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GButton("Cena 2D", icon = "Node2D", selected = true, modifier = Modifier.fillMaxWidth(), onClick = { onScene("Node2D") })
			GButton("Cena 3D", icon = "Node3D", modifier = Modifier.fillMaxWidth(), onClick = { onScene("Node3D") })
			GButton("Cena de interface", icon = "Control", modifier = Modifier.fillMaxWidth(), onClick = { onScene("Control") })
			GButton("Outro tipo de nó…", icon = "Node", modifier = Modifier.fillMaxWidth(), onClick = onOther)
			GButton("Script GDScript", icon = "Script", modifier = Modifier.fillMaxWidth(), onClick = onScript)
			GButton("Pasta", icon = "Folder", modifier = Modifier.fillMaxWidth(), onClick = onFolder)
			Spacer(Modifier.width(1.dp))
		}
	}
}
