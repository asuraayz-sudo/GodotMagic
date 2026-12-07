package org.godotengine.editor.mobile

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

	val modern = GodotColors.isModern
	Column(
		Modifier
			.fillMaxSize()
			.background(if (modern) Color.Transparent else GodotColors.background)
			.safeDrawingPadding(),
	) {
		if (modern) {
			Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
				Row(
					Modifier.fillMaxWidth().height(56.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Image(
						painter = painterResource(org.godotengine.godot.R.drawable.splash_icon),
						contentDescription = "Godot",
						modifier = Modifier.size(44.dp),
						colorFilter = ColorFilter.tint(Color.White),
					)
					Spacer(Modifier.weight(1f))
					GIconButton("Reload", "Atualizar", size = 44, iconSize = 20, onClick = { reload++ })
					Spacer(Modifier.width(8.dp))
					GIconButton("Folder", "Abrir pasta", size = 44, iconSize = 20, onClick = { opening = true })
				}
				Spacer(Modifier.height(14.dp))
				GText(
					"GodotMagic",
					size = 36,
					weight = FontWeight.Black,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					letterSpacing = (-1.2).sp,
				)
				GText(
					"Godot 4.7.2 · Android",
					color = GodotColors.textDim,
					size = 16,
					maxLines = 1,
				)
				Spacer(Modifier.height(18.dp))
			}
		} else {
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
		}
		ModernUiCard()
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
					contentPadding = androidx.compose.foundation.layout.PaddingValues(
						start = if (modern) 20.dp else 12.dp,
						end = if (modern) 20.dp else 12.dp,
						top = if (modern) 12.dp else 6.dp,
						bottom = 24.dp,
					),
					verticalArrangement = Arrangement.spacedBy(if (modern) 16.dp else 6.dp),
				) {
					item {
						Row(
							Modifier.fillMaxWidth().padding(vertical = if (modern) 8.dp else 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(12.dp),
						) {
							Column(Modifier.weight(1f)) {
								if (modern) {
									GLabel("${list.size} projeto(s) encontrados")
								}
								GText(
									"Projetos recentes",
									size = if (modern) 28 else 15,
									weight = if (modern) FontWeight.Black else FontWeight.SemiBold,
									letterSpacing = if (modern) (-0.9).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
								)
								if (!modern) {
									GText("${list.size} projeto(s) encontrados", color = GodotColors.textDim, size = 11)
								}
							}
							GButton(
								text = if (modern) "Novo" else "Novo projeto",
								icon = "Add",
								selected = true,
								height = if (modern) 46 else 36,
								onClick = { creating = true },
							)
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
private fun ModernUiCard() {
	val context = LocalContext.current
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(28.dp) else RoundedCornerShape(3.dp)
	Row(
		Modifier
			.fillMaxWidth()
			.padding(horizontal = if (modern) 20.dp else 12.dp, vertical = if (modern) 8.dp else 8.dp)
			.clip(shape)
			.background(if (modern) GodotColors.surface else GodotColors.base)
			.border(1.dp, if (modern) GodotColors.borderLight.copy(alpha = 0.45f) else GodotColors.border, shape)
			.padding(horizontal = if (modern) 18.dp else 16.dp, vertical = if (modern) 18.dp else 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(if (modern) 16.dp else 14.dp),
	) {
		if (modern) {
			Box(
				Modifier.size(50.dp).clip(CircleShape).background(GodotColors.surfaceHi),
				contentAlignment = Alignment.Center,
			) {
				GodotIcon("Tools", Modifier.size(24.dp))
			}
		}
		Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (modern) 3.dp else 2.dp)) {
			GText(
				"Interface moderna",
				size = if (modern) 16 else 13,
				weight = FontWeight.SemiBold,
				letterSpacing = if (modern) (-0.2).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
			)
			GText(
				"Visual escuro premium com cartões e tipografia ampla.",
				color = GodotColors.textDim,
				size = if (modern) 13 else 10,
				lineHeight = if (modern) 18 else 0,
			)
		}
		GCheckbox(checked = modern, onChange = { ModernUi.setEnabled(context, it) })
	}
}

@Composable
private fun ProjectRow(project: Project, onOpen: () -> Unit) {
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp)
	val modified = remember(project.dir) {
		runCatching {
			SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
				.format(Date(File(project.dir, "project.godot").lastModified()))
		}.getOrDefault("")
	}
	Row(
		Modifier
			.fillMaxWidth()
			.clip(shape)
			.background(if (modern) GodotColors.surface else GodotColors.base)
			.border(
				if (modern) 1.dp else 0.dp,
				if (modern) GodotColors.borderLight.copy(alpha = 0.45f) else Color.Transparent,
				shape,
			)
			.clickable(onClick = onOpen)
			.padding(horizontal = if (modern) 18.dp else 12.dp, vertical = if (modern) 18.dp else 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(if (modern) 16.dp else 12.dp),
	) {
		if (modern) {
			Box(
				Modifier.size(50.dp).clip(CircleShape).background(GodotColors.surfaceHi),
				contentAlignment = Alignment.Center,
			) {
				GodotIcon("Folder", Modifier.size(24.dp))
			}
		} else {
			GodotIcon("Folder", Modifier.size(30.dp))
		}
		Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (modern) 4.dp else 1.dp)) {
			GText(
				project.name,
				size = if (modern) 17 else 15,
				weight = if (modern) FontWeight.SemiBold else FontWeight.Medium,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				letterSpacing = if (modern) (-0.3).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
			)
			GText(
				project.dir.absolutePath,
				color = GodotColors.textDim,
				size = if (modern) 11 else 11,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			if (modified.isNotEmpty()) {
				if (modern) {
					GLabel("Modificado em $modified", color = GodotColors.textDisabled)
				} else {
					GText("Modificado em $modified", color = GodotColors.textDisabled, size = 10)
				}
			}
		}
		if (modern) {
			Box(
				Modifier.size(38.dp).clip(CircleShape).background(GodotColors.surfaceHi),
				contentAlignment = Alignment.Center,
			) {
				GodotIcon("ArrowRight", Modifier.size(16.dp))
			}
		} else {
			GodotIcon("ArrowRight", Modifier.size(16.dp), alpha = 0.7f)
		}
	}
}

@Composable
private fun EmptyProjects(onCreate: () -> Unit) {
	val modern = GodotColors.isModern
	Column(
		Modifier.fillMaxSize().padding(horizontal = if (modern) 32.dp else 32.dp, vertical = 32.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		if (modern) {
			Box(
				Modifier
					.size(92.dp)
					.clip(CircleShape)
					.background(GodotColors.surface),
				contentAlignment = Alignment.Center,
			) {
				Image(
					painter = painterResource(org.godotengine.godot.R.drawable.splash_icon),
					contentDescription = null,
					modifier = Modifier.size(58.dp),
					colorFilter = ColorFilter.tint(Color.White),
				)
			}
		} else {
			Image(
				painter = painterResource(org.godotengine.godot.R.drawable.splash_icon),
				contentDescription = null,
				modifier = Modifier.size(64.dp),
			)
		}
		Spacer(Modifier.height(if (modern) 26.dp else 16.dp))
		if (modern) {
			GLabel("Primeiro projeto")
			Spacer(Modifier.height(10.dp))
		}
		GText(
			if (modern) "Comece agora" else "Nenhum projeto ainda",
			size = if (modern) 36 else 16,
			weight = if (modern) FontWeight.Black else FontWeight.SemiBold,
			letterSpacing = if (modern) (-1.2).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
			textAlign = TextAlign.Center,
		)
		Spacer(Modifier.height(if (modern) 12.dp else 4.dp))
		GText(
			"Crie um projeto novo ou abra uma pasta que já tenha project.godot.",
			color = GodotColors.textDim,
			size = if (modern) 15 else 12,
			textAlign = TextAlign.Center,
			lineHeight = if (modern) 21 else 0,
		)
		Spacer(Modifier.height(if (modern) 26.dp else 16.dp))
		GButton(
			text = "Novo projeto",
			icon = "Add",
			selected = true,
			height = if (modern) 48 else 36,
			onClick = onCreate,
		)
	}
}

@Composable
private fun PermissionHint(activity: BaseGodotEditor) {
	val modern = GodotColors.isModern
	Column(
		Modifier.fillMaxSize().padding(32.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		GodotIcon("Warning", Modifier.size(if (modern) 52.dp else 40.dp))
		Spacer(Modifier.height(if (modern) 20.dp else 12.dp))
		GText(
			"Acesso aos arquivos necessário",
			size = if (modern) 30 else 16,
			weight = if (modern) FontWeight.Black else FontWeight.SemiBold,
			letterSpacing = if (modern) (-0.8).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
			textAlign = TextAlign.Center,
		)
		Spacer(Modifier.height(if (modern) 10.dp else 4.dp))
		GText(
			"Permita o acesso para listar e criar projetos em Documents/GodotMagic.",
			color = GodotColors.textDim,
			size = if (modern) 15 else 12,
			textAlign = TextAlign.Center,
			lineHeight = if (modern) 21 else 0,
		)
		Spacer(Modifier.height(if (modern) 26.dp else 16.dp))
		GButton("Permitir", icon = "Lock", selected = true, height = if (modern) 48 else 36, onClick = {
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
