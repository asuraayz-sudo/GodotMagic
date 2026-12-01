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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
		else -> UnsupportedDockPanel(dock, onClose)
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
private fun UnsupportedDockPanel(dock: DockItem, onClose: () -> Unit) {
	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader(dock.title.ifEmpty { "Painel" }, dock.icon, onClose)
		Column(
			Modifier.fillMaxSize().padding(28.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.Center,
		) {
			GodotIcon(dock.icon.ifEmpty { "EditorDock" }, Modifier.size(44.dp), 0.8f)
			Spacer(Modifier.height(14.dp))
			GText(dock.title.ifEmpty { "Painel" }, size = 15, weight = FontWeight.SemiBold)
			Spacer(Modifier.height(6.dp))
			GText(
				"Este painel é específico do editor de desktop e não tem versão para celular. Use as abas Cena, Inspetor, Arquivos, Scripts e Saída para editar o projeto.",
				color = GodotColors.textDim,
				size = 12,
			)
		}
	}
}
