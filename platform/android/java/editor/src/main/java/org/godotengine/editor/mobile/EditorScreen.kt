package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import org.godotengine.editor.BaseGodotEditor
import java.io.File

private enum class EditorTab(val label: String, val icon: String) {
	VIEW("Vista", "2D"),
	SCENE("Cena", "Node"),
	INSPECTOR("Inspetor", "EditorInspector"),
	FILES("Arquivos", "Filesystem"),
	SCRIPT("Scripts", "Script"),
	DOCKS("Painéis", "EditorDock"),
}

@Composable
fun EditorScreen(activity: BaseGodotEditor, bridge: MobileBridge?, onViewportBounds: (IntRect) -> Unit) {
	val state = bridge?.state ?: EditorState()
	var tab by remember { mutableStateOf(EditorTab.VIEW) }
	var scriptFile by remember { mutableStateOf<File?>(null) }
	var leaving by remember { mutableStateOf(false) }
	var mainMenu by remember { mutableStateOf(false) }
	var moreMenu by remember { mutableStateOf(false) }
	var openedMain by remember { mutableStateOf(false) }
	var openDock by remember { mutableStateOf<DockItem?>(null) }
	var showSettings by remember { mutableStateOf(false) }
	var showScreen by remember { mutableStateOf(false) }
	var showMcp by remember { mutableStateOf(false) }
	val mcp = remember(bridge) { McpServer { bridge } }

	LaunchedEffect(bridge) {
		bridge?.resetIcons()
		bridge?.requestIcons(GodotAssets.themeIcons)
		bridge?.send("node_types")
		if (bridge != null && !mcp.running) mcp.start(8765)
	}
	DisposableEffect(bridge) {
		onDispose { mcp.stop() }
	}
	LaunchedEffect(state.ready, state.scene) {
		if (state.ready && state.scene.isEmpty() && !openedMain && File(state.project, "main.tscn").isFile) {
			openedMain = true
			bridge?.send("open", "res://main.tscn")
		}
	}
	LaunchedEffect(state.dialog) {
		if (state.dialog.isNotEmpty()) tab = EditorTab.VIEW
	}
	LaunchedEffect(state.panel) {
		if (state.panel.isNotEmpty()) tab = EditorTab.VIEW
	}
	LaunchedEffect(tab) {
		if (tab == EditorTab.DOCKS) {
			bridge?.send("docks")
		} else {
			openDock = null
		}
	}
	LaunchedEffect(bridge?.docks) {
		bridge?.let { it.requestIcons(it.docks.map { dock -> dock.icon }) }
	}
	LaunchedEffect(state.nodes.map { it.type }.distinct()) {
		bridge?.requestIcons(state.nodes.map { it.type }.distinct(), byClass = true)
	}

	val openScript = scriptFile
	if (openScript != null) {
		ScriptScreen(
			file = openScript,
			project = state.project,
			bridge = bridge,
			onClose = { scriptFile = null },
		)
		return
	}

	if (showSettings) {
		ProjectSettingsScreen(bridge) { showSettings = false }
		return
	}

	if (showScreen) {
		QuickScreenDialog(bridge) { showScreen = false }
		return
	}

	if (showMcp) {
		McpScreen(mcp) { showMcp = false }
		return
	}

	BackHandler {
		when {
			tab != EditorTab.VIEW -> tab = EditorTab.VIEW
			else -> activity.moveTaskToBack(true)
		}
	}

	BoxWithConstraints(Modifier.fillMaxSize()) {
		val wide = maxWidth >= 720.dp
		Column(Modifier.fillMaxSize().safeDrawingPadding()) {
			EditorTopBar(
				state = state,
				bridge = bridge,
				onMenu = { mainMenu = true },
				onMore = { moreMenu = true },
				onBack = { leaving = true },
			)
			if (state.tabs.isNotEmpty()) {
				SceneTabsRow(state, bridge)
			}
			Row(Modifier.weight(1f).fillMaxWidth()) {
				if (wide) {
					EditorRail(tab) { tab = it }
				}
				Box(Modifier.weight(1f).fillMaxHeight()) {
					Column(Modifier.fillMaxSize()) {
						if (state.panel.isNotEmpty() || state.dialog.isNotEmpty()) {
							NativeHeader(state) { bridge?.send("close_native") }
						} else if (tab == EditorTab.VIEW || wide) {
							ToolRow(state, bridge)
						}
						Box(
							Modifier
								.weight(1f)
								.fillMaxWidth()
								.onGloballyPositioned { onViewportBounds(it.boundsInRoot().roundToIntRect()) },
						) {
							if (!state.ready) {
								Box(Modifier.fillMaxSize().background(GodotColors.background), contentAlignment = Alignment.Center) {
									GLoading("Abrindo o projeto…")
								}
							}
							if (state.ready && state.panel.isEmpty() && state.dialog.isEmpty()) {
								ViewportHistoryOverlay(
									bridge = bridge,
									modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
								)
							}
						}
					}
					if (!wide && tab != EditorTab.VIEW) {
						Box(Modifier.fillMaxSize().background(GodotColors.background)) {
							PanelContent(
								tab, state, bridge,
								dock = openDock,
								onOpenDock = { openDock = it },
								onTab = { tab = it },
								onScript = { scriptFile = it },
							)
						}
					}
				}
				if (wide && tab != EditorTab.VIEW) {
					Column(Modifier.width(370.dp).fillMaxHeight().background(GodotColors.base)) {
						PanelContent(
							tab, state, bridge,
							dock = openDock,
							onOpenDock = { openDock = it },
							onTab = { tab = it },
							onScript = { scriptFile = it },
						)
					}
				}
			}
			if (!wide) {
				BottomTabs(tab) { tab = it }
			}
		}
	}

	if (leaving) {
		ConfirmDialog(
			"Fechar projeto?",
			"As cenas abertas serão salvas antes de sair.",
			"Salvar e sair",
			{ leaving = false },
		) {
			leaving = false
			if (state.ready) bridge?.send("exit") else activity.closeProject()
		}
	}
	if (mainMenu) {
		MainMenuDialog(
			onPick = { id ->
				mainMenu = false
				bridge?.send("menu", id)
			},
			onDismiss = { mainMenu = false },
		)
	}
	if (moreMenu) {
		MoreMenuDialog(
			onDismiss = { moreMenu = false },
			onDocks = { moreMenu = false; tab = EditorTab.DOCKS },
			onSettings = { moreMenu = false; showSettings = true },
			onScreen = { moreMenu = false; showScreen = true },
			onMcp = { moreMenu = false; showMcp = true },
			onRescan = { moreMenu = false; bridge?.send("rescan") },
			onMainMenu = { moreMenu = false; mainMenu = true },
			onLeave = { moreMenu = false; leaving = true },
		)
	}
	val activeBridge = bridge
	val menu = activeBridge?.menu
	if (activeBridge != null && menu != null) {
		EngineMenuDialog(
			menu = menu,
			onOpenSubmenu = { id -> activeBridge.send("menu", id) },
			onActivate = { id, index ->
				val item = menu.items.firstOrNull { it.index == index }
				val text = item?.text.orEmpty()
				if (id == "main/project" && (text.contains("Settings", ignoreCase = true) || text.contains("Configura", ignoreCase = true))) {
					activeBridge.clearMenu()
					showSettings = true
				} else {
					activeBridge.send("menu_activate", id, mapOf("index" to index.toString()))
					activeBridge.clearMenu()
				}
			},
			onBack = { id -> activeBridge.send("menu", id) },
			onDismiss = { activeBridge.clearMenu() },
		)
	}
	val runtimeError = activeBridge?.runtimeError
	if (activeBridge != null && runtimeError != null) {
		RuntimeErrorDialog(runtimeError) { activeBridge.clearRuntimeError() }
	}
}

@Composable
private fun PanelContent(
	tab: EditorTab,
	state: EditorState,
	bridge: MobileBridge?,
	dock: DockItem?,
	onOpenDock: (DockItem?) -> Unit,
	onTab: (EditorTab) -> Unit,
	onScript: (File) -> Unit,
) {
	when (tab) {
		EditorTab.SCENE -> ScenePanel(state, bridge, onInspect = { onTab(EditorTab.INSPECTOR) })
		EditorTab.INSPECTOR -> InspectorPanel(state, bridge)
		EditorTab.FILES -> FilesPanel(state, bridge, onSceneOpened = { onTab(EditorTab.VIEW) }, onScript = onScript)
		EditorTab.SCRIPT -> ScriptsPanel(state, bridge, onOpen = onScript)
		EditorTab.DOCKS -> {
			val current = dock
			if (current != null) {
				DockScreen(
					dock = current,
					state = state,
					bridge = bridge,
					onClose = { onOpenDock(null) },
					onInspect = { onOpenDock(null); onTab(EditorTab.INSPECTOR) },
					onSceneOpened = { onOpenDock(null); onTab(EditorTab.VIEW) },
					onScript = onScript,
				)
			} else {
				DocksPanel(bridge, onOpen = onOpenDock)
			}
		}
		EditorTab.VIEW -> Unit
	}
}

@Composable
private fun EditorTopBar(
	state: EditorState,
	bridge: MobileBridge?,
	onMenu: () -> Unit,
	onMore: () -> Unit,
	onBack: () -> Unit,
) {
	val modern = GodotColors.isModern
	Row(
		Modifier
			.fillMaxWidth()
			.height(if (modern) 68.dp else 54.dp)
			.background(if (modern) GodotColors.background else GodotColors.base)
			.padding(horizontal = if (modern) 10.dp else 4.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		GIconButton("MenuButton", "Menu", size = if (modern) 44 else 40, iconSize = 20, onClick = onMenu)
		Column(
			Modifier.weight(1f).padding(horizontal = if (modern) 10.dp else 4.dp),
			verticalArrangement = Arrangement.spacedBy(if (modern) 2.dp else 0.dp),
		) {
			GText(
				state.name.ifEmpty { "GodotMagic" },
				size = if (modern) 18 else 14,
				weight = if (modern) FontWeight.Black else FontWeight.SemiBold,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				letterSpacing = if (modern) (-0.5).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
			)
			if (modern) {
				GLabel(state.scene.removePrefix("res://").ifEmpty { "Nenhuma cena aberta" })
			} else {
				GText(
					state.scene.removePrefix("res://").ifEmpty { "Nenhuma cena aberta" },
					color = GodotColors.textDim,
					size = 10,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
		}
		GIconButton("Back", "Desfazer", size = if (modern) 40 else 38, iconSize = 18, onClick = { bridge?.send("undo") })
		GIconButton("Forward", "Refazer", size = if (modern) 40 else 38, iconSize = 18, onClick = { bridge?.send("redo") })
		GIconButton("Save", "Salvar", size = if (modern) 40 else 38, iconSize = 18, onClick = { bridge?.send("save") })
		GIconButton(
			name = if (state.playing) "Stop" else "Play",
			contentDescription = if (state.playing) "Parar" else "Testar",
			size = if (modern) 44 else 40,
			iconSize = 20,
			selected = state.playing,
			enabled = state.ready,
			onClick = { bridge?.send(if (state.playing) "stop" else "play") },
		)
		GIconButton("Tools", "Mais", size = if (modern) 40 else 38, iconSize = 18, onClick = onMore)
	}
	if (!modern) {
		GDivider()
	}
}

@Composable
private fun SceneTabsRow(state: EditorState, bridge: MobileBridge?) {
	val modern = GodotColors.isModern
	Row(
		Modifier
			.fillMaxWidth()
			.height(if (modern) 50.dp else 38.dp)
			.background(if (modern) GodotColors.background else GodotColors.surfaceLow)
			.horizontalScroll(rememberScrollState())
			.padding(horizontal = if (modern) 12.dp else 0.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = if (modern) Arrangement.spacedBy(6.dp) else Arrangement.Start,
	) {
		state.tabs.forEachIndexed { index, sceneTab ->
			Row(
				Modifier
					.height(if (modern) 38.dp else 38.dp)
					.clip(if (modern) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp))
					.background(
						when {
							modern && sceneTab.current -> GodotColors.surface
							modern -> Color.Transparent
							sceneTab.current -> GodotColors.base
							else -> GodotColors.surfaceLow
						},
					)
					.gClickable { bridge?.send("scene_tab", index.toString()) }
					.padding(start = if (modern) 12.dp else 12.dp, end = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GodotIcon("PackedScene", Modifier.size(14.dp), if (sceneTab.current) 1f else 0.6f)
				GText(
					sceneTab.title,
					color = if (sceneTab.current) GodotColors.text else GodotColors.textDim,
					size = 12,
					weight = if (modern) FontWeight.Medium else FontWeight.Normal,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					modifier = Modifier.padding(end = 2.dp),
				)
				GIconButton(
					"Close",
					"Fechar cena",
					size = 24,
					iconSize = 12,
					onClick = { bridge?.send("close_tab", index.toString()) },
				)
			}
			if (!modern) {
				GDivider(Modifier.height(38.dp), vertical = true)
			}
		}
	}
	if (!modern) {
		GDivider()
	}
}

@Composable
private fun ToolRow(state: EditorState, bridge: MobileBridge?) {
	val modern = GodotColors.isModern
	Row(
		Modifier
			.fillMaxWidth()
			.height(if (modern) 54.dp else 46.dp)
			.background(if (modern) GodotColors.background else GodotColors.base)
			.horizontalScroll(rememberScrollState())
			.padding(horizontal = if (modern) 12.dp else 6.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(if (modern) 8.dp else 6.dp),
	) {
		GChip("2D", selected = state.screen == "2D", icon = "2D", onClick = {
			bridge?.send("screen", "2D")
		})
		GChip("3D", selected = state.screen == "3D", icon = "3D", onClick = {
			bridge?.send("screen", "3D")
		})
		GDivider(Modifier.height(26.dp), vertical = true)
		state.toolbar.forEach { item ->
			if (item.menu) {
				GIconButton(
					name = item.icon.ifEmpty { "MenuButton" },
					contentDescription = item.label,
					size = 36,
					iconSize = 18,
					selected = item.pressed,
					enabled = !item.disabled,
					onClick = { bridge?.send("menu", "button/${item.id}") },
				)
			} else if (item.icon.isEmpty()) {
				GChip(
					text = item.text.ifEmpty { item.label },
					selected = item.pressed,
					enabled = !item.disabled,
					onClick = { bridge?.send("button", item.id) },
				)
			} else {
				GIconButton(
					name = item.icon,
					contentDescription = item.label,
					size = 36,
					iconSize = 18,
					selected = item.pressed,
					enabled = !item.disabled,
					onClick = { bridge?.send("button", item.id) },
				)
			}
		}
		if (state.toolbar.isNotEmpty()) {
			GDivider(Modifier.height(26.dp), vertical = true)
		}
		GIconButton("CenterView", "Centralizar seleção", size = 36, iconSize = 18, onClick = {
			bridge?.send("focus", state.screen)
		})
	}
	if (!modern) {
		GDivider()
	}
}

@Composable
private fun ViewportHistoryOverlay(bridge: MobileBridge?, modifier: Modifier = Modifier) {
	val shape = if (GodotColors.isModern) RoundedCornerShape(24.dp) else RoundedCornerShape(14.dp)
	Column(
		modifier
			.background(if (GodotColors.isModern) GodotColors.surface.copy(alpha = 0.88f) else GodotColors.base.copy(alpha = 0.9f), shape)
			.border(1.dp, GodotColors.borderLight.copy(alpha = if (GodotColors.isModern) 0.5f else 0.75f), shape)
			.padding(if (GodotColors.isModern) 6.dp else 4.dp),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(2.dp),
	) {
		GIconButton("UndoRedo", "Desfazer", size = 42, iconSize = 21) { bridge?.send("undo") }
		GIconButton("Redo", "Refazer", size = 42, iconSize = 21) { bridge?.send("redo") }
	}
}

@Composable
private fun NativeHeader(state: EditorState, onClose: () -> Unit) {
	Row(
		Modifier.fillMaxWidth().height(46.dp).background(GodotColors.surfaceLow).padding(horizontal = 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		GodotIcon("EditorDock", Modifier.size(16.dp))
		GText(
			state.panel.ifEmpty { state.dialog },
			Modifier.weight(1f),
			size = 13,
			weight = FontWeight.Medium,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
		GButton("Fechar", icon = "Close", onClick = onClose)
	}
	GDivider()
}

@Composable
private fun EditorRail(tab: EditorTab, onTab: (EditorTab) -> Unit) {
	val modern = GodotColors.isModern
	Column(
		Modifier
			.width(if (modern) 68.dp else 64.dp)
			.fillMaxHeight()
			.background(if (modern) GodotColors.base.copy(alpha = 0.7f) else GodotColors.surfaceLow),
		horizontalAlignment = Alignment.CenterHorizontally,
	) {
		EditorTab.entries.forEach { item ->
			TabButton(item, selected = tab == item, compact = true) { onTab(item) }
		}
	}
}

@Composable
private fun BottomTabs(tab: EditorTab, onTab: (EditorTab) -> Unit) {
	val modern = GodotColors.isModern
	if (modern) {
		Row(
			Modifier
				.fillMaxWidth()
				.padding(horizontal = 16.dp, vertical = 10.dp)
				.height(68.dp)
				.clip(RoundedCornerShape(32.dp))
				.background(GodotColors.surface.copy(alpha = 0.94f))
				.border(1.dp, GodotColors.borderLight.copy(alpha = 0.5f), RoundedCornerShape(32.dp))
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			EditorTab.entries.forEach { item ->
				TabButton(item, selected = tab == item, compact = false) { onTab(item) }
			}
		}
	} else {
		Column {
			GDivider()
			Row(
				Modifier.fillMaxWidth().height(58.dp).background(GodotColors.surfaceLow)
					.horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
			) {
				EditorTab.entries.forEach { item ->
					TabButton(item, selected = tab == item, compact = false) { onTab(item) }
				}
			}
		}
	}
}

@Composable
private fun TabButton(tab: EditorTab, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
	val icon = if (tab == EditorTab.VIEW) "2D" else tab.icon
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(22.dp) else RoundedCornerShape(0.dp)
	Column(
		Modifier
			.width(if (compact) 64.dp else 66.dp)
			.height(if (compact) 56.dp else 58.dp)
			.padding(if (modern) 3.dp else 0.dp)
			.clip(shape)
			.background(
				when {
					selected && modern -> GodotColors.surfaceHi
					selected -> GodotColors.accentDim
					modern -> Color.Transparent
					else -> GodotColors.surfaceLow
				},
			)
			.gClickable(onClick = onClick),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.Center,
	) {
		GodotIcon(
			icon,
			Modifier.size(if (compact) 20.dp else 19.dp),
			if (selected) 1f else 0.72f,
		)
		Spacer(Modifier.height(if (modern) 4.dp else 3.dp))
		GText(
			tab.label,
			color = if (selected) GodotColors.text else GodotColors.textDim,
			size = if (compact) 9 else 9,
			weight = if (modern) FontWeight.Medium else FontWeight.Normal,
			maxLines = 1,
		)
	}
}

@Composable
private fun MoreMenuDialog(
	onDismiss: () -> Unit,
	onDocks: () -> Unit,
	onSettings: () -> Unit,
	onScreen: () -> Unit,
	onMcp: () -> Unit,
	onRescan: () -> Unit,
	onMainMenu: () -> Unit,
	onLeave: () -> Unit,
) {
	GDialog("Mais", onDismiss) {
		Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
			MoreItem("EditorDock", "Painéis da Godot", onDocks)
			MoreItem("Tools", "Configurações do projeto", onSettings)
			MoreItem("Image", "Tela e pixel art", onScreen)
			MoreItem("Server", "MCP local (ferramentas de IA)", onMcp)
			MoreItem("Reload", "Atualizar arquivos", onRescan)
			MoreItem("MenuButton", "Menu principal", onMainMenu)
			GDivider(Modifier.padding(vertical = 4.dp))
			MoreItem("Close", "Sair do projeto", onLeave, danger = true)
		}
	}
}

@Composable
private fun MoreItem(icon: String, text: String, onClick: () -> Unit, danger: Boolean = false) {
	Row(
		Modifier.fillMaxWidth().gClickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 11.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		GodotIcon(icon, Modifier.size(18.dp))
		GText(text, color = if (danger) GodotColors.danger else GodotColors.text, size = 13)
	}
}
