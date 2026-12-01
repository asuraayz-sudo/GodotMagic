package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import org.godotengine.editor.BaseGodotEditor
import java.io.File

private enum class Tab(val label: String, val icon: ImageVector) {
	VIEW("Editor", Icons.Filled.ViewInAr),
	SCENE("Cena", Icons.Filled.AccountTree),
	INSPECTOR("Inspetor", Icons.Filled.Tune),
	FILES("Arquivos", Icons.Filled.Folder),
}

@Composable
fun EditorScreen(activity: BaseGodotEditor, bridge: MobileBridge?, onViewportBounds: (IntRect) -> Unit) {
	val state = bridge?.state ?: EditorState()
	var tab by remember { mutableStateOf(Tab.VIEW) }
	var mode by remember { mutableStateOf("2D") }
	var tool by remember { mutableStateOf("select") }
	var script by remember { mutableStateOf<File?>(null) }
	var leaving by remember { mutableStateOf(false) }
	var openedMain by remember { mutableStateOf(false) }

	// Abre a cena principal e escolhe 2D/3D assim que o editor fica pronto.
	LaunchedEffect(state.ready, state.scene) {
		if (state.ready && state.scene.isEmpty() && !openedMain && File(state.project, "main.tscn").isFile) {
			openedMain = true
			bridge?.send("open", "res://main.tscn")
		}
	}
	LaunchedEffect(state.scene) {
		val rootType = state.nodes.firstOrNull()?.type ?: return@LaunchedEffect
		mode = if (rootType.endsWith("3D")) "3D" else "2D"
		tool = "select"
		bridge?.send("screen", mode)
	}

	val openScript = script
	if (openScript != null) {
		Surface(Modifier.fillMaxSize()) {
			ScriptScreen(openScript, onSaved = { bridge?.send("rescan") }, onClose = { script = null })
		}
		return
	}

	BackHandler { if (tab != Tab.VIEW) tab = Tab.VIEW else leaving = true }

	BoxWithConstraints(Modifier.fillMaxSize()) {
		val wide = maxWidth >= 720.dp
		Column(Modifier.fillMaxSize().safeDrawingPadding()) {
			Surface {
				TopRow(state, bridge, onBack = { leaving = true })
			}
			Row(Modifier.weight(1f).fillMaxWidth()) {
				if (wide) {
					NavigationRail {
						// No tablet a vista continua visível e um único painel abre ao lado.
						Tab.entries.forEach { item ->
							NavigationRailItem(
								selected = tab == item,
								onClick = { tab = item },
								icon = { Icon(item.icon, null) },
								label = { Text(item.label) },
							)
						}
					}
				}
				Box(Modifier.weight(1f).fillMaxHeight()) {
					// A área da vista fica transparente para a engine desenhar e receber o toque.
					Column(Modifier.fillMaxSize()) {
						Surface {
							ToolRow(mode, tool, bridge, onMode = {
								mode = it
								tool = "select"
								bridge?.send("screen", it)
								bridge?.send("tool${it.lowercase()}", "select")
							}, onTool = {
								tool = it
								bridge?.send("tool${mode.lowercase()}", it)
							})
						}
						Box(
							Modifier.weight(1f).fillMaxWidth()
								.onGloballyPositioned { onViewportBounds(it.boundsInRoot().roundToIntRect()) }
						) {
							if (!state.ready) {
								Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
									Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
										CircularProgressIndicator()
										Spacer(Modifier.height(12.dp))
										Text("Carregando o projeto…")
									}
								}
							}
						}
					}
					if (!wide && tab != Tab.VIEW) {
						Surface(Modifier.fillMaxSize()) { Panel(tab, state, bridge, { tab = it }) { script = it } }
					}
				}
				if (wide && tab != Tab.VIEW) {
					Surface(Modifier.width(340.dp).fillMaxHeight()) { Panel(tab, state, bridge, { tab = it }) { script = it } }
				}
			}
			if (!wide) {
				NavigationBar(windowInsets = WindowInsets(0)) {
					Tab.entries.forEach { item ->
						NavigationBarItem(
							selected = tab == item,
							onClick = { tab = item },
							icon = { Icon(item.icon, null) },
							label = { Text(item.label) },
						)
					}
				}
			}
		}
	}

	if (leaving) {
		ConfirmDialog("Fechar projeto?", "As cenas abertas serão salvas.", "Salvar e sair", { leaving = false }) {
			leaving = false
			if (state.ready) bridge?.send("exit") else activity.closeProject()
		}
	}
}

@Composable
private fun Panel(tab: Tab, state: EditorState, bridge: MobileBridge?, onTab: (Tab) -> Unit, onScript: (File) -> Unit) {
	when (tab) {
		Tab.SCENE -> ScenePanel(state, bridge) { onTab(Tab.INSPECTOR) }
		Tab.INSPECTOR -> InspectorPanel(state, bridge)
		Tab.FILES -> FilesPanel(state, bridge, onSceneOpened = { onTab(Tab.VIEW) }, onScript = onScript)
		Tab.VIEW -> Unit
	}
}

@Composable
private fun TopRow(state: EditorState, bridge: MobileBridge?, onBack: () -> Unit) {
	var menu by remember { mutableStateOf(false) }
	Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
		IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Projetos") }
		Column(Modifier.weight(1f)) {
			Text(state.name.ifEmpty { "GodotMagic" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
			Text(
				state.scene.removePrefix("res://"),
				style = MaterialTheme.typography.bodySmall,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		IconButton(onClick = { bridge?.send("undo") }) { Icon(Icons.AutoMirrored.Filled.Undo, "Desfazer") }
		IconButton(onClick = { bridge?.send("redo") }) { Icon(Icons.AutoMirrored.Filled.Redo, "Refazer") }
		IconButton(onClick = { bridge?.send("save") }) { Icon(Icons.Filled.Save, "Salvar") }
		FilledIconButton(onClick = { bridge?.send(if (state.playing) "stop" else "play") }, enabled = state.ready) {
			Icon(
				if (state.playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
				if (state.playing) "Parar" else "Testar cena",
			)
		}
		Box {
			IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mais") }
			DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
				DropdownMenuItem(text = { Text("Rodar projeto") }, onClick = { menu = false; bridge?.send("play_project") })
				DropdownMenuItem(text = { Text("Parar jogo") }, onClick = { menu = false; bridge?.send("stop") })
			}
		}
	}
}

@Composable
private fun ToolRow(mode: String, tool: String, bridge: MobileBridge?, onMode: (String) -> Unit, onTool: (String) -> Unit) {
	val tools = buildList {
		add("select" to "Selecionar")
		add("move" to "Mover")
		add("rotate" to "Girar")
		add("scale" to "Escalar")
		if (mode == "2D") add("pan" to "Navegar")
	}
	Row(
		Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		listOf("2D", "3D").forEach {
			FilterChip(selected = mode == it, onClick = { onMode(it) }, label = { Text(it) })
		}
		VerticalDivider(Modifier.height(32.dp).align(Alignment.CenterVertically))
		tools.forEach { (id, label) ->
			FilterChip(selected = tool == id, onClick = { onTool(id) }, label = { Text(label) })
		}
		AssistChip(onClick = { bridge?.send("focus", mode) }, label = { Text("Centralizar") })
	}
}
