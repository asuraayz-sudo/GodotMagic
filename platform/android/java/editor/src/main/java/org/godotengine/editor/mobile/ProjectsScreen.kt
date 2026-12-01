package org.godotengine.editor.mobile

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.godotengine.editor.BaseGodotEditor
import java.io.File

private data class Project(val name: String, val dir: File)

private fun projectsHome() = File(Environment.getExternalStorageDirectory(), "Documents/GodotMagic")

private fun hasStorageAccess() = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

private fun readProject(dir: File): Project? {
	val file = File(dir, "project.godot")
	if (!file.isFile) return null
	val name = runCatching {
		Regex("config/name=\"(.*)\"").find(file.readText())?.groupValues?.get(1)
	}.getOrNull()
	return Project(name ?: dir.name, dir)
}

private fun findProjects(): List<Project> {
	val storage = Environment.getExternalStorageDirectory()
	return listOf(projectsHome(), File(storage, "Documents"), File(storage, "Download"))
		.flatMap { base ->
			base.walkTopDown().maxDepth(3)
				.onEnter { !it.name.startsWith(".") }
				.filter { it.isDirectory }
				.mapNotNull(::readProject)
				.toList()
		}
		.distinctBy { it.dir.canonicalPath }
		.sortedByDescending { File(it.dir, "project.godot").lastModified() }
}

private fun createProject(name: String, rootType: String): File {
	val folder = name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim()
	require(folder.isNotEmpty()) { "Nome inválido" }
	val dir = File(projectsHome(), folder)
	require(!dir.exists()) { "Já existe um projeto com esse nome" }
	require(dir.mkdirs()) { "Não foi possível criar a pasta" }
	File(dir, "project.godot").writeText(
		"""
		config_version=5

		[application]

		config/name="$folder"
		run/main_scene="res://main.tscn"
		config/features=PackedStringArray("4.7", "GL Compatibility")

		[display]

		window/stretch/mode="canvas_items"
		window/stretch/aspect="expand"
		window/handheld/orientation=6

		[rendering]

		renderer/rendering_method="gl_compatibility"
		renderer/rendering_method.mobile="gl_compatibility"
		textures/vram_compression/import_etc2_astc=true
		""".trimIndent() + "\n"
	)
	File(dir, "main.tscn").writeText("[gd_scene format=3]\n\n[node name=\"Main\" type=\"$rootType\"]\n")
	return dir
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(activity: BaseGodotEditor) {
	var granted by remember { mutableStateOf(hasStorageAccess()) }
	var reload by remember { mutableIntStateOf(0) }
	var projects by remember { mutableStateOf<List<Project>?>(null) }
	var creating by remember { mutableStateOf(false) }
	var opening by remember { mutableStateOf(false) }

	LifecycleResumeEffect(Unit) {
		granted = hasStorageAccess()
		reload++
		onPauseOrDispose { }
	}
	LaunchedEffect(reload, granted) {
		projects = withContext(Dispatchers.IO) { findProjects() }
	}

	fun open(dir: File) {
		activity.onNewGodotInstanceRequested(arrayOf("--editor", "--path", dir.absolutePath))
	}

	Scaffold(
		topBar = {
			TopAppBar(
				title = { Text("GodotMagic") },
				actions = {
					IconButton(onClick = { opening = true }) { Icon(Icons.Filled.FolderOpen, "Abrir pasta") }
					IconButton(onClick = { reload++ }) { Icon(Icons.Filled.Refresh, "Atualizar") }
				},
			)
		},
		floatingActionButton = {
			if (granted) {
				ExtendedFloatingActionButton(
					onClick = { creating = true },
					icon = { Icon(Icons.Filled.Add, null) },
					text = { Text("Novo projeto") },
				)
			}
		},
	) { padding ->
		Box(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
			val list = projects
			when {
				!granted -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
					Text("Permita o acesso aos arquivos para ver seus projetos.")
					Spacer(Modifier.height(12.dp))
					Button(onClick = {
						if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
							activity.startActivity(
								Intent(
									Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
									Uri.parse("package:${activity.packageName}"),
								)
							)
						}
					}) { Text("Permitir") }
				}
				list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
				list.isEmpty() -> Text("Nenhum projeto ainda. Toque em Novo projeto.", Modifier.align(Alignment.Center))
				else -> LazyVerticalGrid(
					columns = GridCells.Adaptive(280.dp),
					horizontalArrangement = Arrangement.spacedBy(12.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp),
					contentPadding = PaddingValues(bottom = 96.dp),
				) {
					items(list, key = { it.dir.absolutePath }) { project ->
						ElevatedCard(Modifier.fillMaxWidth().clickable { open(project.dir) }) {
							Column(Modifier.padding(16.dp)) {
								Text(project.name, style = MaterialTheme.typography.titleMedium)
								Text(
									project.dir.absolutePath,
									style = MaterialTheme.typography.bodySmall,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
							}
						}
					}
				}
			}
		}
	}

	if (creating) {
		var rootType by remember { mutableStateOf("Node2D") }
		var error by remember { mutableStateOf("") }
		TextDialog("Novo projeto", "Nome", error = error, onDismiss = { creating = false }, extra = {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				listOf("Node2D" to "2D", "Node3D" to "3D").forEach { (type, label) ->
					FilterChip(selected = rootType == type, onClick = { rootType = type }, label = { Text(label) })
				}
			}
		}) { name ->
			runCatching { createProject(name, rootType) }
				.onSuccess { creating = false; open(it) }
				.onFailure { error = it.message ?: "Falha ao criar" }
		}
	}
	if (opening) {
		var error by remember { mutableStateOf("") }
		TextDialog(
			"Abrir pasta", "Caminho da pasta com project.godot",
			initial = Environment.getExternalStorageDirectory().absolutePath + "/",
			error = error, onDismiss = { opening = false },
		) { path ->
			val project = readProject(File(path.trim()))
			if (project == null) error = "project.godot não encontrado" else { opening = false; open(project.dir) }
		}
	}
}
