package org.godotengine.editor.mobile

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.godotengine.editor.BaseGodotEditor
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
		window/handheld/orientation=0

		[rendering]

		renderer/rendering_method="gl_compatibility"
		renderer/rendering_method.mobile="gl_compatibility"
		textures/vram_compression/import_etc2_astc=true
		textures/canvas_textures/default_texture_filter=0
		""".trimIndent() + "\n"
	)
	File(dir, "main.tscn").writeText("[gd_scene format=3]\n\n[node name=\"Main\" type=\"$rootType\"]\n")
	return dir
}

@Composable
fun ProjectsScreen(activity: BaseGodotEditor, bridge: MobileBridge? = null) {
	var granted by remember { mutableStateOf(hasStorageAccess()) }
	var reload by remember { mutableIntStateOf(0) }
	var projects by remember { mutableStateOf<List<Project>?>(null) }
	var creating by remember { mutableStateOf(false) }
	var opening by remember { mutableStateOf(false) }

	LaunchedEffect(bridge) {
		if (bridge != null) {
			bridge.resetIcons()
			bridge.requestIcons(
				listOf("Folder", "ArrowRight", "Reload", "Add", "Warning", "Lock", "File", "Script", "PackedScene", "Search", "Godot", "Logo"),
			)
		}
	}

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

	Column(Modifier.fillMaxSize().background(GodotColors.background).safeDrawingPadding()) {
		Row(
			Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			Image(
				painter = painterResource(org.godotengine.godot.R.drawable.splash_icon),
				contentDescription = "Godot",
				modifier = Modifier.size(30.dp),
			)
			Column(Modifier.weight(1f)) {
				GText("GodotMagic", size = 17, weight = FontWeight.SemiBold)
				GText("Godot 4.7.2 · Android", color = GodotColors.textDim, size = 11)
			}
			GIconButton("Reload", "Atualizar", onClick = { reload++ })
			GIconButton("Folder", "Abrir pasta", onClick = { opening = true })
		}
		GDivider()
		Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
			val list = projects
			when {
				!granted -> PermissionHint(activity)
				list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
					GText("Procurando projetos…", color = GodotColors.textDim)
				}
				list.isEmpty() -> EmptyProjects(onCreate = { creating = true })
				else -> LazyColumn(
					Modifier.fillMaxSize().widthIn(max = 760.dp),
					contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					item {
						Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
							Column(Modifier.weight(1f)) {
								GText("Projetos recentes", size = 15, weight = FontWeight.SemiBold)
								GText("${list.size} projeto(s) encontrados", color = GodotColors.textDim, size = 11)
							}
							GButton("Novo projeto", icon = "Add", selected = true, onClick = { creating = true })
						}
					}
					items(list, key = { it.dir.absolutePath }) { project ->
						ProjectRow(project) { open(project.dir) }
					}
				}
			}
		}
	}

	if (creating) {
		var rootType by remember { mutableStateOf("Node2D") }
		var error by remember { mutableStateOf("") }
		TextDialog("Novo projeto", "Nome do projeto", error = error, onDismiss = { creating = false; error = "" }, extra = {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				listOf("Node2D" to "2D", "Node3D" to "3D").forEach { (type, label) ->
					GChip(label, selected = rootType == type, onClick = { rootType = type })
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
			error = error, onDismiss = { opening = false; error = "" },
		) { path ->
			val project = readProject(File(path.trim()))
			if (project == null) {
				error = "project.godot não encontrado"
			} else {
				opening = false
				open(project.dir)
			}
		}
	}
}

@Composable
private fun ProjectRow(project: Project, onOpen: () -> Unit) {
	val modified = remember(project.dir) {
		runCatching {
			SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
				.format(Date(File(project.dir, "project.godot").lastModified()))
		}.getOrDefault("")
	}
	Row(
		Modifier
			.fillMaxWidth()
			.background(GodotColors.base)
			.clickable(onClick = onOpen)
			.padding(horizontal = 12.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		GodotIcon("Folder", Modifier.size(30.dp))
		Column(Modifier.weight(1f)) {
			GText(project.name, size = 15, weight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
			GText(
				project.dir.absolutePath,
				color = GodotColors.textDim,
				size = 11,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			if (modified.isNotEmpty()) {
				GText("Modificado em $modified", color = GodotColors.textDisabled, size = 10)
			}
		}
		GodotIcon("ArrowRight", Modifier.size(16.dp), alpha = 0.7f)
	}
}

@Composable
private fun EmptyProjects(onCreate: () -> Unit) {
	Column(
		Modifier.fillMaxSize().padding(32.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		Image(
			painter = painterResource(org.godotengine.godot.R.drawable.splash_icon),
			contentDescription = null,
			modifier = Modifier.size(64.dp),
		)
		Spacer(Modifier.height(16.dp))
		GText("Nenhum projeto ainda", size = 16, weight = FontWeight.SemiBold)
		Spacer(Modifier.height(4.dp))
		GText(
			"Crie um projeto novo ou abra uma pasta que já tenha project.godot.",
			color = GodotColors.textDim,
			size = 12,
		)
		Spacer(Modifier.height(16.dp))
		GButton("Novo projeto", icon = "Add", selected = true, onClick = onCreate)
	}
}

@Composable
private fun PermissionHint(activity: BaseGodotEditor) {
	Column(
		Modifier.fillMaxSize().padding(32.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		GodotIcon("Warning", Modifier.size(40.dp))
		Spacer(Modifier.height(12.dp))
		GText("Acesso aos arquivos necessário", size = 16, weight = FontWeight.SemiBold)
		Spacer(Modifier.height(4.dp))
		GText(
			"Permita o acesso para listar e criar projetos em Documents/GodotMagic.",
			color = GodotColors.textDim,
			size = 12,
		)
		Spacer(Modifier.height(16.dp))
		GButton("Permitir", icon = "Lock", selected = true, onClick = {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				activity.startActivity(
					Intent(
						Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
						Uri.parse("package:${activity.packageName}"),
					),
				)
			}
		})
	}
}
