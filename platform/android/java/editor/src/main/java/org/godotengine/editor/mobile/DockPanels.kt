package org.godotengine.editor.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File

@Composable
private fun DockHeader(title: String, icon: String, onClose: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
	Row(
		Modifier.fillMaxWidth().height(46.dp).background(GodotColors.surfaceLow).padding(horizontal = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		GIconButton("ArrowLeft", "Voltar", size = 34, iconSize = 16, onClick = onClose)
		GodotIcon(icon.ifEmpty { "EditorDock" }, Modifier.size(17.dp))
		GText(title, Modifier.weight(1f), size = 13, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
		trailing?.invoke()
	}
	GDivider()
}

@Composable
private fun EmptyHint(text: String) {
	Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
		GText(text, color = GodotColors.textDim, size = 12)
	}
}

/** Renderiza cada painel da aba "Painéis" inteiramente em Compose. */
@Composable
fun DockScreen(
	dock: DockItem,
	state: EditorState,
	bridge: MobileBridge?,
	onClose: () -> Unit,
	onInspect: () -> Unit,
	onSceneOpened: () -> Unit,
	onScript: (File) -> Unit,
) {
	when (dock.kind) {
		"scene" -> Column(Modifier.fillMaxSize().background(GodotColors.background)) {
			DockHeader("Cena · ${dock.title}", dock.icon, onClose)
			ScenePanel(state, bridge, onInspect = onInspect)
		}
		"inspector" -> Column(Modifier.fillMaxSize().background(GodotColors.background)) {
			DockHeader("Inspetor", dock.icon, onClose)
			InspectorPanel(state, bridge)
		}
		"files" -> Column(Modifier.fillMaxSize().background(GodotColors.background)) {
			DockHeader("Arquivos", dock.icon, onClose)
			FilesPanel(state, bridge, onSceneOpened = onSceneOpened, onScript = onScript)
		}
		"history" -> HistoryDockPanel(dock, bridge, onClose)
		"groups" -> GroupsDockPanel(dock, state, bridge, onClose)
		"signals" -> SignalsDockPanel(dock, state, bridge, onClose)
		"import" -> ImportDockPanel(dock, bridge, onClose)
		"output" -> OutputDockPanel(dock, bridge, onClose)
		"debugger" -> DebuggerDockPanel(dock, bridge, onClose)
		"audio" -> AudioDockPanel(dock, bridge, onClose)
		"animation" -> AnimationDockPanel(dock, bridge, onClose)
		"tilemap" -> TileMapDockPanel(dock, bridge, onClose, "TileMap")
		"tileset" -> TileMapDockPanel(dock, bridge, onClose, "TileSet")
		"theme" -> ThemeDockPanel(dock, bridge, onClose)
		"spriteframes" -> SpriteFramesDockPanel(dock, bridge, onClose)
		"shader" -> ShaderDockPanel(dock, bridge, onClose)
		"search" -> SearchDockPanel(dock, state, bridge, onClose, onScript)
		else -> GenericDockPanel(dock, bridge, onClose)
	}
}

@Composable
private fun HistoryDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(Unit) { bridge?.requestHistory() }
	LaunchedEffect(bridge?.state?.selected, bridge?.state?.scene) { bridge?.requestHistory() }
	val items = bridge?.history.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Histórico", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar histórico", size = 32, iconSize = 15, onClick = { bridge?.requestHistory() })
			GIconButton("UndoRedo", "Desfazer", size = 32, iconSize = 15, onClick = { bridge?.send("undo"); bridge?.requestHistory() })
			GIconButton("Redo", "Refazer", size = 32, iconSize = 15, onClick = { bridge?.send("redo"); bridge?.requestHistory() })
		}
		if (items.isEmpty()) {
			EmptyHint("Nenhuma ação registrada ainda.")
		} else {
			LazyColumn(Modifier.fillMaxSize()) {
				itemsIndexed(items) { index, entry ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 12.dp, vertical = 11.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						GText("$index", Modifier.width(24.dp), color = GodotColors.textDisabled, size = 11)
						GodotIcon(if (entry.redo) "Redo" else "UndoRedo", Modifier.size(14.dp), if (entry.redo) 0.5f else 0.85f)
						GText(
							entry.name.ifEmpty { "(sem nome)" },
							Modifier.weight(1f),
							color = when {
								entry.redo -> GodotColors.textDisabled
								entry.global -> GodotColors.accentBright
								else -> GodotColors.text
							},
							size = 12,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}
					GDivider()
				}
			}
		}
	}
}

@Composable
private fun GroupsDockPanel(dock: DockItem, state: EditorState, bridge: MobileBridge?, onClose: () -> Unit) {
	var input by remember { mutableStateOf("") }
	LaunchedEffect(state.selected) { bridge?.requestGroups() }
	val info = bridge?.groups
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Grupos", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar grupos", size = 32, iconSize = 15, onClick = { bridge?.requestGroups() })
		}
		if (info == null || !info.hasNode) {
			EmptyHint("Selecione um nó na aba Cena.")
			return@Column
		}
		GText("Nó: ${info.node}", color = GodotColors.textDim, size = 11, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			GTextField(input, { input = it }, placeholder = "Novo grupo…", modifier = Modifier.weight(1f))
			GIconButton("Add", "Adicionar grupo", size = 38, iconSize = 18, selected = input.isNotBlank(), onClick = {
				if (input.isNotBlank()) {
					bridge?.send("group_add", input.trim())
					input = ""
				}
			})
		}
		GDivider()
		if (info.items.isEmpty()) {
			EmptyHint("Este nó não está em nenhum grupo.")
		} else {
			LazyColumn(Modifier.fillMaxSize()) {
				items(info.items, key = { it }) { group ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon("Groups", Modifier.size(15.dp))
						GText(group, Modifier.weight(1f), size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
						GIconButton("Remove", "Remover do grupo", size = 30, iconSize = 14, onClick = { bridge?.send("group_remove", group) })
					}
					GDivider()
				}
			}
		}
	}
}

@Composable
private fun SignalsDockPanel(dock: DockItem, state: EditorState, bridge: MobileBridge?, onClose: () -> Unit) {
	var viewing by remember { mutableStateOf<SignalInfo?>(null) }
	LaunchedEffect(state.selected) { bridge?.requestSignals() }
	val info = bridge?.signals
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Sinais", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar sinais", size = 32, iconSize = 15, onClick = { bridge?.requestSignals() })
		}
		if (info == null || !info.hasNode) {
			EmptyHint("Selecione um nó na aba Cena.")
			return@Column
		}
		GText("Nó: ${info.node}", color = GodotColors.textDim, size = 11, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
		GDivider()
		if (info.items.isEmpty()) {
			EmptyHint("Este nó não possui sinais.")
		} else {
			LazyColumn(Modifier.fillMaxSize()) {
				items(info.items, key = { it.name }) { signal ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).gClickable { viewing = signal }
							.padding(horizontal = 12.dp, vertical = 10.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						GodotIcon("Signals", Modifier.size(15.dp))
						Column(Modifier.weight(1f)) {
							GText(signal.name, size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
							GText(
								if (signal.links.isEmpty()) "Não conectado" else "${signal.links.size} conexão(ões)",
								color = if (signal.links.isEmpty()) GodotColors.textDisabled else GodotColors.success,
								size = 10,
							)
						}
						GodotIcon("ArrowRight", Modifier.size(13.dp), 0.6f)
					}
					GDivider()
				}
			}
		}
	}
	viewing?.let { signal ->
		GDialog(signal.name, { viewing = null }) {
			if (signal.links.isEmpty()) {
				GText("Nenhuma conexão.", color = GodotColors.textDim, size = 12, modifier = Modifier.padding(8.dp))
			} else {
				LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
					items(signal.links, key = { it }) { link ->
						Row(
							Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon("Script", Modifier.size(14.dp))
							GText(link, Modifier.weight(1f), size = 12, family = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis)
						}
						GDivider()
					}
				}
			}
		}
	}
}

@Composable
private fun ImportDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	var query by remember { mutableStateOf("") }
	LaunchedEffect(Unit) { bridge?.requestImports() }
	val info = bridge?.importInfo

	if (info != null) {
		Column(Modifier.fillMaxSize().background(GodotColors.background)) {
			DockHeader("Importação", dock.icon, onClose) {
				GButton("Reimportar", icon = "Reload", height = 32, selected = true, onClick = { bridge?.send("import_reimport", info.path) })
			}

			Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				GText(info.path.removePrefix("res://"), size = 13, weight = FontWeight.SemiBold)
				GText("Importador: ${info.importer.ifEmpty { "—" }}", color = GodotColors.textDim, size = 11)
				GDivider()
				if (info.params.isEmpty()) {
					GText("Sem parâmetros de importação.", color = GodotColors.textDim, size = 12)
				} else {
					info.params.forEach { param ->
						Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
							GText(param.name, color = GodotColors.accentBright, size = 11, weight = FontWeight.SemiBold)
							GText(param.value, size = 12, family = FontFamily.Monospace)
						}
					}
				}
				Spacer(Modifier.height(8.dp))
				GButton("Voltar para a lista", icon = "ArrowLeft", modifier = Modifier.fillMaxWidth(), onClick = { bridge?.clearImportInfo() })
			}
		}
		return
	}

	val files = bridge?.importFiles.orEmpty().filter { query.isBlank() || it.contains(query, ignoreCase = true) }
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Importação", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar recursos", size = 32, iconSize = 15, onClick = { bridge?.requestImports() })
		}
		GTextField(query, { query = it }, placeholder = "Filtrar recursos importáveis…", modifier = Modifier.fillMaxWidth().padding(8.dp))
		if (files.isEmpty()) {
			EmptyHint("Nenhum recurso importável encontrado.")
		} else {
			LazyColumn(Modifier.fillMaxSize()) {
				items(files, key = { it }) { path ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).gClickable { bridge?.requestImportInfo(path) }
							.padding(horizontal = 12.dp, vertical = 9.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon(GodotAssets.fileIcon(File(path.removePrefix("res://"))), Modifier.size(16.dp))
						GText(path.removePrefix("res://"), Modifier.weight(1f), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					GDivider()
				}
			}
		}
	}
}

@Composable
private fun OutputDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	val listState = rememberLazyListState()
	val entries = bridge?.output.orEmpty()
	LaunchedEffect(Unit) { bridge?.requestOutput() }
	LaunchedEffect(Unit) {
		while (true) {
			delay(1200)
			bridge?.requestOutput()
		}
	}
	LaunchedEffect(entries.size) {
		if (entries.isNotEmpty()) listState.scrollToItem(entries.size - 1)
	}
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Saída", dock.icon, onClose) {
			GIconButton("Remove", "Limpar saída", size = 32, iconSize = 15, onClick = { bridge?.send("output_clear") })
		}
		if (entries.isEmpty()) {
			EmptyHint("Nada na saída ainda.")
		} else {
			LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
				itemsIndexed(entries) { _, entry ->
					val color = when (entry.type) {
						1 -> GodotColors.danger
						3 -> GodotColors.warning
						4 -> GodotColors.accentBright
						else -> GodotColors.text
					}
					GText(
						entry.text,
						Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
						color = color,
						size = 11,
						family = FontFamily.Monospace,
					)
				}
			}
		}
	}
}

@Composable
private fun DebuggerDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	val issues = bridge?.issues.orEmpty().flatMap { (path, list) -> list.map { path to it } }
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Depurador", dock.icon, onClose) {
			GIconButton("Reload", "Revalidar", size = 32, iconSize = 15, onClick = { bridge?.requestOutput() })
		}
		if (issues.isEmpty()) {
			EmptyHint("Nenhum erro de script encontrado.")
		} else {
			LazyColumn(Modifier.fillMaxSize()) {
				items(issues) { (path, issue) ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 12.dp, vertical = 9.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon("Error", Modifier.size(15.dp))
						Column(Modifier.weight(1f)) {
							GText(issue.message, size = 12, maxLines = 3, overflow = TextOverflow.Ellipsis)
							GText(
								"${path.removePrefix("res://")} · ${issue.line}:${issue.column}",
								color = GodotColors.textDim,
								size = 10,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						}
					}
					GDivider()
				}
			}
		}
	}
}

@Composable
private fun AudioDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(Unit) { bridge?.requestAudio() }
	val buses = bridge?.audioBuses.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Áudio", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar buses", size = 32, iconSize = 15, onClick = { bridge?.requestAudio() })
		}
		if (buses.isEmpty()) {
			EmptyHint("Nenhum bus de áudio.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(buses, key = { it.index }) { bus ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GodotIcon("AudioStreamPlayer", Modifier.size(16.dp))
						GText(bus.name, Modifier.weight(1f), size = 13, weight = FontWeight.SemiBold)
						GText("${"%.1f".format(bus.volume)} dB", color = GodotColors.textDim, size = 11)
					}
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
						GIconButton("Remove", "Diminuir volume", size = 32, iconSize = 14, onClick = {
							bridge?.send("audio_volume", (bus.volume - 3.0).toString(), mapOf("path" to bus.index.toString()))
						})
						GIconButton("Add", "Aumentar volume", size = 32, iconSize = 14, onClick = {
							bridge?.send("audio_volume", (bus.volume + 3.0).toString(), mapOf("path" to bus.index.toString()))
						})
						Spacer(Modifier.weight(1f))
						GChip("Mudo", selected = bus.mute, onClick = {
							bridge?.send("audio_mute", if (bus.mute) "false" else "true", mapOf("path" to bus.index.toString()))
						})
						GChip("Solo", selected = bus.solo, onClick = {
							bridge?.send("audio_solo", if (bus.solo) "false" else "true", mapOf("path" to bus.index.toString()))
						})
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun AnimationDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(Unit) { bridge?.requestAnimation() }
	LaunchedEffect(bridge?.state?.selected) { bridge?.requestAnimation() }
	val nodes = bridge?.animationNodes.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Animação", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar animações", size = 32, iconSize = 15, onClick = { bridge?.requestAnimation() })
		}
		if (nodes.isEmpty()) {
			EmptyHint("Nenhum AnimationPlayer ou AnimationTree na cena.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(nodes, key = { it.id }) { node ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GodotIcon(if (node.kind == "tree") "AnimationTree" else "AnimationPlayer", Modifier.size(17.dp))
						Column(Modifier.weight(1f)) {
							GText(node.name, size = 13, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
							GText(node.path, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
						if (node.kind == "player") {
							GIconButton("Play", "Reproduzir", size = 32, iconSize = 15, selected = node.current.isNotEmpty(), onClick = {
								val target = node.current.ifEmpty { node.animations.firstOrNull()?.name.orEmpty() }
								if (target.isNotEmpty()) bridge?.playAnimation(node.id, target)
							})
							GIconButton("Stop", "Parar", size = 32, iconSize = 15, onClick = { bridge?.stopAnimation(node.id) })
						} else {
							GChip(if (node.active) "Ativo" else "Inativo", selected = node.active, onClick = {
								bridge?.setAnimationActive(node.id, !node.active)
							})
						}
					}
					if (node.animations.isEmpty()) {
						GText("Sem animações.", color = GodotColors.textDim, size = 11)
					} else {
						node.animations.forEach { anim ->
							Row(
								Modifier.fillMaxWidth().background(GodotColors.input).padding(horizontal = 8.dp, vertical = 6.dp),
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(8.dp),
							) {
								GodotIcon("Animation", Modifier.size(13.dp))
								GText(anim.name, Modifier.weight(1f), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
								GText("%.2fs · %d trilhas".format(anim.length, anim.tracks), color = GodotColors.textDim, size = 10)
								GIconButton("Play", "Reproduzir ${anim.name}", size = 30, iconSize = 14, onClick = {
									bridge?.playAnimation(node.id, anim.name)
								})
							}
						}
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun TileMapDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit, title: String) {
	LaunchedEffect(Unit) { bridge?.requestTilemap() }
	val layers = bridge?.tilemaps.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader(title, dock.icon, onClose) {
			GIconButton("Reload", "Atualizar tilemaps", size = 32, iconSize = 15, onClick = { bridge?.requestTilemap() })
		}
		if (layers.isEmpty()) {
			EmptyHint("Nenhum TileMapLayer com TileSet na cena.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(layers, key = { it.id }) { layer ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GodotIcon("TileMapLayer", Modifier.size(17.dp))
						Column(Modifier.weight(1f)) {
							GText(layer.name, size = 13, weight = FontWeight.SemiBold)
							GText(layer.path, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
						GText("${layer.usedCells} células", color = GodotColors.accentBright, size = 10)
					}
					if (layer.tileSet.isNotEmpty()) {
						GText(layer.tileSet.removePrefix("res://"), color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					layer.sources.forEach { source ->
						Row(
							Modifier.fillMaxWidth().background(GodotColors.input).padding(horizontal = 8.dp, vertical = 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon("Texture2D", Modifier.size(14.dp))
							Column(Modifier.weight(1f)) {
								GText(source.name, size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
								GText("Fonte ${source.id} · ${source.tiles} tiles", color = GodotColors.textDim, size = 10)
							}
						}
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun ThemeDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	var query by remember { mutableStateOf("") }
	LaunchedEffect(Unit) { bridge?.requestTheme() }
	val theme = bridge?.themeState
	val types = theme?.items.orEmpty().filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Tema", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar tema", size = 32, iconSize = 15, onClick = { bridge?.requestTheme() })
		}
		if (theme != null) {
			GText(
				if (theme.source == "node") "Tema do nó selecionado" else "Tema do editor (padrão)",
				color = GodotColors.textDim,
				size = 10,
				modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
			)
		}
		GTextField(query, { query = it }, placeholder = "Filtrar tipos do tema…", modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp))
		if (types.isEmpty()) {
			EmptyHint("Nenhum item de tema encontrado.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(types, key = { it.name }) { type ->
				var expanded by remember(type.name) { mutableStateOf(false) }
				Column(Modifier.fillMaxWidth().background(GodotColors.base)) {
					Row(
						Modifier.fillMaxWidth().gClickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon(if (expanded) "GuiTreeArrowDown" else "GuiTreeArrowRight", Modifier.size(14.dp), 0.7f)
						GText(type.name, Modifier.weight(1f), size = 13, weight = FontWeight.SemiBold)
						GText("${type.colors.size + type.constants.size + type.fontSizes.size + type.fonts.size + type.styles.size + type.icons.size}", color = GodotColors.textDim, size = 10)
					}
					if (expanded) {
						Column(Modifier.fillMaxWidth().padding(start = 30.dp, end = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
							type.colors.forEach { color ->
								Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									GText(color.name, Modifier.weight(1f), color = GodotColors.textDim, size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
									GText(color.value, color = GodotColors.accentBright, size = 11, family = FontFamily.Monospace)
								}
							}
							type.constants.forEach { constant ->
								Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									GText(constant.name, Modifier.weight(1f), color = GodotColors.textDim, size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
									GText(constant.value, color = GodotColors.accentBright, size = 11, family = FontFamily.Monospace)
								}
							}
							type.fontSizes.forEach { fontSize ->
								Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
									GText(fontSize.name, Modifier.weight(1f), color = GodotColors.textDim, size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
									GText(fontSize.value + " px", color = GodotColors.accentBright, size = 11, family = FontFamily.Monospace)
								}
							}
							(type.fonts + type.styles + type.icons).forEach { name ->
								GText(name, color = GodotColors.textDim, size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
							}
						}
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun SpriteFramesDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(Unit) { bridge?.requestSpriteFrames() }
	LaunchedEffect(bridge?.state?.selected) { bridge?.requestSpriteFrames() }
	val sprites = bridge?.spriteFrames.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("SpriteFrames", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar SpriteFrames", size = 32, iconSize = 15, onClick = { bridge?.requestSpriteFrames() })
		}
		if (sprites.isEmpty()) {
			EmptyHint("Nenhum AnimatedSprite2D/3D na cena.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(sprites, key = { it.id }) { sprite ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GodotIcon("AnimatedSprite2D", Modifier.size(17.dp))
						Column(Modifier.weight(1f)) {
							GText(sprite.name, size = 13, weight = FontWeight.SemiBold)
							GText(sprite.path, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
						GIconButton("Stop", "Parar", size = 32, iconSize = 15, onClick = { bridge?.stopSpriteFrames(sprite.id) })
					}
					sprite.animations.forEach { anim ->
						Row(
							Modifier.fillMaxWidth().background(if (anim.name == sprite.animation) GodotColors.accentDim else GodotColors.input)
								.gClickable { bridge?.playSpriteFrames(sprite.id, anim.name) }
								.padding(horizontal = 8.dp, vertical = 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon("Animation", Modifier.size(13.dp))
							Column(Modifier.weight(1f)) {
								GText(anim.name, size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
								GText(
									"%.1f fps · %s · %d quadros".format(anim.speed, if (anim.loop) "loop" else "uma vez", anim.frameCount),
									color = GodotColors.textDim,
									size = 10,
								)
							}
							if (anim.name == sprite.animation && sprite.playing) {
								GodotIcon("Play", Modifier.size(14.dp))
							} else {
								GodotIcon("Play", Modifier.size(14.dp), 0.5f)
							}
						}
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun ShaderDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(Unit) { bridge?.requestShader() }
	val shaders = bridge?.shaders.orEmpty()
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Shader", dock.icon, onClose) {
			GIconButton("Reload", "Atualizar shaders", size = 32, iconSize = 15, onClick = { bridge?.requestShader() })
		}
		if (shaders.isEmpty()) {
			EmptyHint("Nenhum ShaderMaterial na cena.")
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(shaders, key = { it.id }) { shader ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GodotIcon("ShaderMaterial", Modifier.size(17.dp))
						Column(Modifier.weight(1f)) {
							GText(shader.name, size = 13, weight = FontWeight.SemiBold)
							GText(shader.path, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
					if (shader.shader.isNotEmpty()) {
						GText(shader.shader.removePrefix("res://"), color = GodotColors.accentBright, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
					if (shader.params.isEmpty()) {
						GText("Shader sem parâmetros.", color = GodotColors.textDim, size = 11)
					} else {
						shader.params.forEach { param ->
							ShaderParamRow(shader.id, param, bridge)
						}
					}
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun ShaderParamRow(nodeId: String, param: ShaderParam, bridge: MobileBridge?) {
	var text by remember(param.name, param.value) { mutableStateOf(param.value) }
	Column(Modifier.fillMaxWidth().background(GodotColors.input).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GText(param.name, Modifier.weight(1f), size = 11, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
			GText(param.type, color = GodotColors.textDim, size = 9)
		}
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GTextField(text, { text = it }, modifier = Modifier.weight(1f), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = GodotColors.text, fontFamily = FontFamily.Monospace))
			GIconButton("Save", "Aplicar", size = 34, iconSize = 15, selected = text != param.value, onClick = {
				bridge?.setShaderParam(nodeId, param.name, text)
			})
		}
	}
}

@Composable
private fun SearchDockPanel(
	dock: DockItem,
	state: EditorState,
	bridge: MobileBridge?,
	onClose: () -> Unit,
	onScript: (File) -> Unit,
) {
	var query by remember { mutableStateOf("") }
	val result = bridge?.searchState
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Buscar nos arquivos", dock.icon, onClose)
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			GTextField(query, { query = it }, placeholder = "Texto para procurar…", modifier = Modifier.weight(1f), onDone = { bridge?.requestSearch(query) })
			GButton("Buscar", icon = "Search", height = 36, selected = true, enabled = query.isNotBlank(), onClick = { bridge?.requestSearch(query) })
		}
		GDivider()
		val hits = result?.items.orEmpty()
		when {
			result == null -> EmptyHint("Digite um texto e toque em Buscar.")
			hits.isEmpty() -> EmptyHint("Nenhum resultado para \"${result.query}\".")
			else -> LazyColumn(Modifier.fillMaxSize()) {
				items(hits) { hit ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).gClickable {
							if (state.project.isNotEmpty()) {
								onScript(File(state.project, hit.path.removePrefix("res://")))
							}
						}.padding(horizontal = 12.dp, vertical = 8.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon(GodotAssets.fileIcon(File(hit.path.removePrefix("res://"))), Modifier.size(15.dp))
						Column(Modifier.weight(1f)) {
							GText(hit.text.ifEmpty { "(linha vazia)" }, size = 12, maxLines = 2, overflow = TextOverflow.Ellipsis)
							GText(
								"${hit.path.removePrefix("res://")} · ${hit.line}:${hit.column}",
								color = GodotColors.textDim,
								size = 10,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						}
					}
					GDivider()
				}
			}
		}
	}
}

private fun parseChoices(raw: String): List<Pair<String, String>> =
	raw.split(",").mapNotNull { entry ->
		val split = entry.indexOf(':')
		if (split <= 0) null else entry.substring(0, split).trim() to entry.substring(split + 1)
	}

@Composable
private fun ControlChoiceDialog(
	title: String,
	options: List<Pair<String, String>>,
	current: String,
	onPick: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	GDialog(title, onDismiss) {
		LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
			items(options, key = { it.first }) { option ->
				Row(
					Modifier.fillMaxWidth()
						.background(if (option.first == current) GodotColors.selection else androidx.compose.ui.graphics.Color.Transparent)
						.gClickable { onPick(option.first) }
						.padding(horizontal = 10.dp, vertical = 11.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GText(option.second, Modifier.weight(1f), size = 13, maxLines = 2, overflow = TextOverflow.Ellipsis)
					if (option.first == current) GodotIcon("GuiChecked", Modifier.size(14.dp))
				}
			}
		}
	}
}

@Composable
private fun GenericDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(dock.id) { bridge?.requestDockGeneric(dock.id) }
	LaunchedEffect(bridge?.state?.selected) { bridge?.requestDockGeneric(dock.id) }
	val generic = bridge?.dockGeneric
	var choice by remember { mutableStateOf<ToolbarItem?>(null) }
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader(dock.title.ifEmpty { "Painel" }, dock.icon, onClose) {
			GIconButton("UndoRedo", "Desfazer", size = 32, iconSize = 15, onClick = {
				bridge?.send("undo")
				bridge?.requestDockGeneric(dock.id)
			})
			GIconButton("Redo", "Refazer", size = 32, iconSize = 15, onClick = {
				bridge?.send("redo")
				bridge?.requestDockGeneric(dock.id)
			})
			GIconButton("Save", "Salvar cena", size = 32, iconSize = 15, onClick = { bridge?.send("save") })
			GIconButton("Reload", "Atualizar painel", size = 32, iconSize = 15, onClick = { bridge?.requestDockGeneric(dock.id) })
		}
		val items = generic?.items.orEmpty()
		if (items.isEmpty()) {
			Column(
				Modifier.fillMaxWidth().padding(18.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				GodotIcon(dock.icon.ifEmpty { "EditorDock" }, Modifier.size(38.dp), 0.75f)
				GText(dock.title.ifEmpty { "Painel" }, size = 14, weight = FontWeight.SemiBold)
				GText(
					"Este painel está ativo. No momento não há controles visíveis (por exemplo, nenhum item selecionado). Selecione um objeto na cena e toque em Atualizar.",
					color = GodotColors.textDim,
					size = 11,
				)
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					GButton("Atualizar", icon = "Reload", height = 34, onClick = { bridge?.requestDockGeneric(dock.id) })
					GButton("Desfazer", icon = "UndoRedo", height = 34, onClick = {
						bridge?.send("undo")
						bridge?.requestDockGeneric(dock.id)
					})
					GButton("Refazer", icon = "Redo", height = 34, onClick = {
						bridge?.send("redo")
						bridge?.requestDockGeneric(dock.id)
					})
				}
			}
			return@Column
		}
		LazyColumn(Modifier.fillMaxSize()) {
			items(items, key = { it.id }) { item ->
				val tint = if (item.disabled) GodotColors.textDisabled else GodotColors.text
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 12.dp, vertical = 8.dp)) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						if (item.icon.isNotEmpty()) {
							GodotIcon(item.icon, Modifier.size(16.dp), if (item.disabled) 0.35f else 1f)
						} else {
							GodotIcon(
								when (item.kind) {
									"text" -> "Edit"
									"number" -> "SpinBox"
									"bool" -> "CheckBox"
									"choice", "list" -> "GuiTreeArrowDown"
									else -> "Button"
								},
								Modifier.size(16.dp),
								if (item.disabled) 0.35f else 0.8f,
							)
						}
						GText(
							item.label.ifEmpty { item.text },
							Modifier.weight(1f),
							color = tint,
							size = 12,
							maxLines = 2,
							overflow = TextOverflow.Ellipsis,
						)
					}
					if (item.kind == "text" || item.kind == "number") {
						var text by remember(item.id, item.value) { mutableStateOf(item.value) }
						val invalidNumber = item.kind == "number" && (text.trim().toDoubleOrNull()?.isFinite() != true)
						Row(
							Modifier.fillMaxWidth().padding(top = 6.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(6.dp),
						) {
							GTextField(
								text,
								{ text = it },
								enabled = !item.disabled,
								keyboardType = if (item.kind == "number") KeyboardType.Number else KeyboardType.Text,
								modifier = Modifier.weight(1f),
							)
							GIconButton("GuiChecked", "Aplicar", size = 32, iconSize = 15, enabled = !item.disabled && !invalidNumber && text != item.value, onClick = {
								bridge?.send("control_set", text, mapOf("path" to item.id, "text" to text))
								bridge?.requestDockGeneric(dock.id)
							})
						}
						if (invalidNumber) {
							GText("Use um número finito.", color = GodotColors.danger, size = 10, modifier = Modifier.padding(top = 3.dp))
						}
					} else if (item.kind == "bool") {
						Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
							GCheckbox(
								checked = item.value == "true" || item.pressed,
								enabled = !item.disabled,
								onChange = { state ->
									val text = state.toString()
									bridge?.send("control_set", text, mapOf("path" to item.id, "text" to text))
									bridge?.requestDockGeneric(dock.id)
								},
							)
						}
					} else if (item.kind == "choice" || item.kind == "list") {
						val options = parseChoices(item.options)
						val selected = options.firstOrNull { it.first == item.value }?.second
						GButton(
							selected ?: item.value.ifEmpty { "Escolher…" },
							icon = "GuiTreeArrowDown",
							height = 32,
							enabled = !item.disabled,
							onClick = { choice = item },
							modifier = Modifier.padding(top = 6.dp),
						)
					} else {
						Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
							GChip(
								if (item.menu) "Menu" else if (item.pressed) "Ativo" else "Ação",
								selected = item.pressed,
								enabled = !item.disabled,
								onClick = {
									if (item.menu) bridge?.send("menu", "button/${item.id}") else bridge?.send("button", item.id)
									bridge?.requestDockGeneric(dock.id)
								},
							)
						}
					}
				}
				GDivider()
			}
		}
	}
	choice?.let { item ->
		ControlChoiceDialog(
			title = item.label.ifEmpty { "Escolher valor" },
			options = parseChoices(item.options),
			current = item.value,
			onPick = { index ->
				choice = null
				bridge?.send("control_set", index, mapOf("path" to item.id, "text" to index))
				bridge?.requestDockGeneric(dock.id)
			},
			onDismiss = { choice = null },
		)
	}
}
