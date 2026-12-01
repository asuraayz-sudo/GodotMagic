package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private val TEXT_FILES = setOf("gd", "gdshader", "txt", "md", "json", "cfg")

private fun File.resPath(root: File) = "res://" + relativeTo(root).invariantSeparatorsPath

@Composable
fun FilesPanel(state: EditorState, bridge: MobileBridge?, onSceneOpened: () -> Unit, onScript: (File) -> Unit) {
	if (state.project.isEmpty()) {
		EmptyHint("Aguardando o projeto…")
		return
	}
	val root = File(state.project)
	var folder by remember(state.project) { mutableStateOf(root) }
	var version by remember { mutableIntStateOf(0) }
	var creating by remember { mutableStateOf("") }
	var error by remember { mutableStateOf("") }
	val files = remember(folder, version, state.scene) {
		folder.listFiles().orEmpty()
			.filter { !it.name.startsWith(".") && it.extension !in setOf("import", "uid") }
			.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
	}
	if (folder != root) BackHandler { folder = folder.parentFile ?: root }

	Column(Modifier.fillMaxSize()) {
		Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			OutlinedButton(onClick = { creating = "tscn" }) { Text("Nova cena") }
			OutlinedButton(onClick = { creating = "gd" }) { Text("Novo script") }
		}
		LazyColumn(Modifier.weight(1f)) {
			if (folder != root) {
				item { ListItem(headlineContent = { Text("..") }, modifier = Modifier.clickable { folder = folder.parentFile ?: root }) }
			}
			items(files, key = { it.absolutePath }) { file ->
				ListItem(
					headlineContent = { Text(file.name) },
					leadingContent = {
						Icon(if (file.isDirectory) Icons.Filled.Folder else Icons.Filled.Description, null)
					},
					modifier = Modifier.clickable {
						when {
							file.isDirectory -> folder = file
							file.extension in setOf("tscn", "scn") -> {
								bridge?.send("open", file.resPath(root))
								onSceneOpened()
							}
							file.extension in TEXT_FILES -> onScript(file)
						}
					},
				)
			}
		}
	}

	if (creating.isNotEmpty()) {
		var rootType by remember { mutableStateOf("Node2D") }
		val extension = creating
		TextDialog(
			if (extension == "gd") "Novo script" else "Nova cena", "Nome",
			error = error,
			onDismiss = { creating = ""; error = "" },
			extra = {
				if (extension == "tscn") {
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						listOf("Node2D", "Node3D", "Control").forEach {
							FilterChip(rootType == it, { rootType = it }, { Text(it) })
						}
					}
				}
			},
		) { name ->
			val file = File(folder, name.trim().removeSuffix(".$extension") + ".$extension")
			if (name.contains('/') || file.exists()) {
				error = "Nome inválido ou já usado"
				return@TextDialog
			}
			if (extension == "gd") {
				val base = state.nodes.firstOrNull { it.id == state.selected }?.type ?: "Node"
				val written = runCatching { file.writeText("extends $base\n\n\nfunc _ready() -> void:\n\tpass\n") }
				if (written.isFailure) {
					error = "Não foi possível criar"
					return@TextDialog
				}
				bridge?.send("rescan")
				onScript(file)
			} else {
				bridge?.send("new_scene", rootType, mapOf("path" to file.resPath(root)))
				onSceneOpened()
			}
			version++
			creating = ""
			error = ""
		}
	}
}

@Composable
fun ScriptScreen(file: File, onSaved: () -> Unit, onClose: () -> Unit) {
	val original = remember(file) { runCatching { file.readText() } }
	var saved by remember(file) { mutableStateOf(original.getOrDefault("")) }
	var text by remember(file) { mutableStateOf(saved) }
	var failed by remember { mutableStateOf(false) }
	var discarding by remember { mutableStateOf(false) }
	val dirty = text != saved
	val close = { if (dirty) discarding = true else onClose() }
	BackHandler { close() }

	Column(Modifier.fillMaxSize().safeDrawingPadding()) {
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
			Text(file.name + if (dirty) " •" else "", Modifier.weight(1f))
			IconButton(
				enabled = dirty && original.isSuccess,
				onClick = {
					runCatching { file.writeText(text) }
						.onSuccess { saved = text; failed = false; onSaved() }
						.onFailure { failed = true }
				},
			) { Icon(Icons.Filled.Save, "Salvar") }
		}
		if (failed || original.isFailure) {
			Text("Erro ao acessar o arquivo", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp))
		}
		TextField(
			text, { text = it },
			modifier = Modifier.fillMaxWidth().weight(1f),
			textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
			keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
		)
	}
	if (discarding) {
		ConfirmDialog("Descartar alterações?", "O script não foi salvo.", "Descartar", { discarding = false }, onClose)
	}
}
