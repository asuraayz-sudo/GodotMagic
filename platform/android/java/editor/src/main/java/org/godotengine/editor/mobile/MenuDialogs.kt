package org.godotengine.editor.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private data class MainMenuEntry(val id: String, val title: String, val icon: String)

private val mainMenus = listOf(
	MainMenuEntry("main/scene", "Cena", "PackedScene"),
	MainMenuEntry("main/project", "Projeto", "ProjectList"),
	MainMenuEntry("main/debug", "Depuração", "Debug"),
	MainMenuEntry("main/editor", "Editor", "Tools"),
	MainMenuEntry("main/help", "Ajuda", "Info"),
)

@Composable
fun MainMenuDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
	GDialog("Menu principal", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
			mainMenus.forEach { entry ->
				Row(
					Modifier.fillMaxWidth().gClickable { onPick(entry.id) }.padding(horizontal = 8.dp, vertical = 11.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(12.dp),
				) {
					GodotIcon(entry.icon, Modifier.size(18.dp))
					GText(entry.title, size = 14)
				}
			}
		}
	}
}

@Composable
fun EngineMenuDialog(
	menu: MenuState,
	onOpenSubmenu: (String) -> Unit,
	onActivate: (String, Int) -> Unit,
	onBack: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	val canGoBack = menu.id.count { it == '/' } >= 2
	GDialog("Menu", onDismiss) {
		Column {
			if (canGoBack) {
				Row(
					Modifier.fillMaxWidth().gClickable { onBack(menu.id.substringBeforeLast('/')) }
						.padding(horizontal = 8.dp, vertical = 10.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(10.dp),
				) {
					GodotIcon("ArrowLeft", Modifier.size(16.dp))
					GText("Voltar", color = GodotColors.textDim, size = 13)
				}
				GDivider()
			}
			LazyColumn(Modifier.heightIn(max = 460.dp)) {
				items(menu.items, key = { "${menu.id}/${it.index}" }) { item ->
					if (item.separator) {
						GDivider(Modifier.padding(vertical = 4.dp))
					} else {
						Row(
							Modifier
								.fillMaxWidth()
								.gClickable(enabled = !item.disabled) {
									if (item.submenu) onOpenSubmenu("${menu.id}/${item.index}")
									else onActivate(menu.id, item.index)
								}
								.padding(horizontal = 8.dp, vertical = 10.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(10.dp),
						) {
							if (item.icon.isNotEmpty()) {
								GodotIcon(item.icon, Modifier.size(16.dp), if (item.disabled) 0.35f else 1f)
							} else {
								Spacer(Modifier.width(16.dp))
							}
							GText(
								item.text,
								Modifier.weight(1f),
								color = if (item.disabled) GodotColors.textDisabled else GodotColors.text,
								size = 13,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							if (item.checkable && item.checked) {
								GodotIcon("GuiChecked", Modifier.size(15.dp))
							}
							if (item.submenu) {
								GodotIcon("ArrowRight", Modifier.size(14.dp), 0.7f)
							}
						}
					}
				}
			}
		}
	}
}

private fun dockSubtitle(kind: String): String = when (kind) {
	"scene" -> "Árvore de nós da cena"
	"inspector" -> "Propriedades do nó selecionado"
	"files" -> "Arquivos e pastas do projeto"
	"history" -> "Histórico de ações (desfazer/refazer)"
	"groups" -> "Grupos do nó"
	"signals" -> "Sinais e conexões do nó"
	"import" -> "Configurações de importação"
	"output" -> "Mensagens e erros da engine"
	"debugger" -> "Erros de script do projeto"
	"audio" -> "Buses de áudio"
	"animation" -> "Animação (players e árvores)"
	"tilemap" -> "TileMap e células"
	"tileset" -> "Fontes e tiles do TileSet"
	"theme" -> "Itens do tema"
	"spriteframes" -> "Animações de SpriteFrames"
	"shader" -> "Parâmetros de shader"
	"search" -> "Buscar nos arquivos"
	"mesh_library" -> "Biblioteca de malhas"
	"preloader" -> "Recursos pré-carregados"
	"gridmap" -> "Mapa de blocos 3D"
	"replication" -> "Replicação multijogador"
	"openxr" -> "Mapa de ações OpenXR"
	else -> "Controles do painel"
}

@Composable
fun DocksPanel(bridge: MobileBridge?, onOpen: (DockItem) -> Unit) {
	val docks = bridge?.docks.orEmpty()
	Column(Modifier.fillMaxWidth()) {
		Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
			Column(Modifier.weight(1f)) {
				GText("Painéis da Godot", size = 14, weight = FontWeight.SemiBold)
				GText("Telas nativas em Compose, sem abrir janelas da engine.", color = GodotColors.textDim, size = 11)
			}
			GIconButton("Reload", "Atualizar painéis", onClick = { bridge?.send("docks") })
		}
		GDivider()
		if (docks.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
				GText("Carregando painéis…", color = GodotColors.textDim, size = 12)
			}
		} else {
			LazyColumn(Modifier.fillMaxWidth()) {
				items(docks, key = { it.id }) { dock ->
					Row(
						Modifier.fillMaxWidth().gClickable { onOpen(dock) }.padding(horizontal = 12.dp, vertical = 10.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(12.dp),
					) {
						GodotIcon(dock.icon.ifEmpty { "EditorDock" }, Modifier.size(18.dp))
						Column(Modifier.weight(1f)) {
							GText(dock.title.ifEmpty { "Painel" }, size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
							GText(dockSubtitle(dock.kind), color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
						GodotIcon("ArrowRight", Modifier.size(14.dp), 0.7f)
					}
				}
			}
		}
	}
}

private const val SETTING_VIEWPORT_WIDTH = "display/window/size/viewport_width"
private const val SETTING_VIEWPORT_HEIGHT = "display/window/size/viewport_height"
private const val SETTING_WINDOW_WIDTH = "display/window/size/window_width_override"
private const val SETTING_WINDOW_HEIGHT = "display/window/size/window_height_override"
private const val SETTING_TEXTURE_FILTER = "rendering/textures/canvas_textures/default_texture_filter"

private val quickScreenSettings = listOf(
	SETTING_VIEWPORT_WIDTH,
	SETTING_VIEWPORT_HEIGHT,
	SETTING_WINDOW_WIDTH,
	SETTING_WINDOW_HEIGHT,
	SETTING_TEXTURE_FILTER,
)

/** Ajustes rápidos de resolução do jogo e nitidez de pixel art. */
@Composable
fun QuickScreenDialog(bridge: MobileBridge?, onDismiss: () -> Unit) {
	LaunchedEffect(Unit) {
		quickScreenSettings.forEach { bridge?.requestSetting(it) }
	}
	val values = bridge?.settingValues.orEmpty()
	GDialog("Tela e pixel art", onDismiss) {
		Column(
			Modifier.verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			GText("Viewport (resolução interna do jogo)", size = 12, weight = FontWeight.SemiBold)
			QuickNumberField("Largura", SETTING_VIEWPORT_WIDTH, values, bridge, "1152")
			QuickNumberField("Altura", SETTING_VIEWPORT_HEIGHT, values, bridge, "648")
			GText("Tamanho da janela (0 = automático)", size = 12, weight = FontWeight.SemiBold)
			QuickNumberField("Largura", SETTING_WINDOW_WIDTH, values, bridge, "0")
			QuickNumberField("Altura", SETTING_WINDOW_HEIGHT, values, bridge, "0")
			GDivider(Modifier.padding(vertical = 4.dp))
			Row(
				Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(10.dp),
			) {
				GCheckbox(
					checked = (values[SETTING_TEXTURE_FILTER] ?: "1") == "0",
					onChange = { bridge?.setProjectSetting(SETTING_TEXTURE_FILTER, if (it) "0" else "1") },
				)
				Column(Modifier.weight(1f)) {
					GText("Pixel art nítida (Nearest)", size = 13)
					GText(
						"Evita o borrão ao ampliar sprites e texturas.",
						color = GodotColors.textDim,
						size = 10,
					)
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Fechar", selected = true, onClick = onDismiss)
			}
		}
	}
}

@Composable
private fun QuickNumberField(
	label: String,
	name: String,
	values: Map<String, String>,
	bridge: MobileBridge?,
	default: String,
) {
	var text by remember(name, values[name]) { mutableStateOf(values[name] ?: default) }
	Row(
		Modifier.fillMaxWidth(),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(8.dp),
	) {
		GText(label, Modifier.width(64.dp), color = GodotColors.textDim, size = 12)
		GTextField(
			text,
			{ text = it },
			modifier = Modifier.weight(1f),
			onDone = { bridge?.setProjectSetting(name, text) },
		)
		GIconButton(
			"Save",
			"Aplicar",
			size = 34,
			iconSize = 15,
			selected = text != values[name],
			onClick = { bridge?.setProjectSetting(name, text) },
		)
	}
}

@Composable
fun NodePickerDialog(
	title: String,
	nodes: List<SceneNode>,
	onPick: (SceneNode) -> Unit,
	onDismiss: () -> Unit,
) {
	var query by remember { mutableStateOf("") }
	val matches = nodes.filter { it.name.contains(query, ignoreCase = true) || it.type.contains(query, ignoreCase = true) }
	GDialog(title, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GTextField(query, { query = it }, placeholder = "Filtrar nós", modifier = Modifier.fillMaxWidth())
			if (matches.isEmpty()) {
				GText("Nenhum nó encontrado.", color = GodotColors.textDim, size = 12, modifier = Modifier.padding(8.dp))
			} else {
				LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp).background(GodotColors.input)) {
					items(matches, key = { it.id }) { node ->
						Row(
							Modifier.fillMaxWidth().gClickable { onPick(node) }
								.padding(start = (8 + node.depth.coerceAtMost(8) * 12).dp, top = 9.dp, bottom = 9.dp, end = 8.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon(node.type, Modifier.size(16.dp))
							GText(node.name, Modifier.weight(1f), size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
							GText(node.type, color = GodotColors.textDim, size = 10, maxLines = 1)
						}
					}
				}
			}
		}
	}
}
