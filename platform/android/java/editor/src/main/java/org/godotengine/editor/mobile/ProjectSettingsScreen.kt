package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.sp

private const val BETTER_2D_SETTING = "godot_magic/editor/better_2d_editor"

/** Configurações do projeto (ProjectSettings) inteiramente em Compose. */
@Composable
fun ProjectSettingsScreen(bridge: MobileBridge?, onClose: () -> Unit) {
	var query by remember { mutableStateOf("") }
	LaunchedEffect(bridge) { bridge?.requestProjectSettings() }
	val settings = bridge?.projectSettings.orEmpty()
	val filtered = settings
		.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
		.sortedWith(compareBy({ if (it.name == BETTER_2D_SETTING) 0 else 1 }, { it.name }))

	BackHandler { onClose() }

	Column(Modifier.fillMaxSize().background(GodotColors.background).safeDrawingPadding()) {
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			GIconButton("ArrowLeft", "Voltar", size = 38, iconSize = 17, onClick = onClose)
			Column(Modifier.weight(1f)) {
				GText("Configurações do projeto", size = 14, weight = FontWeight.SemiBold)
				GText("${settings.size} opções · project.godot", color = GodotColors.textDim, size = 10)
			}
			GIconButton("Reload", "Atualizar", size = 34, iconSize = 16, onClick = { bridge?.requestProjectSettings() })
		}
		GDivider()
		GTextField(
			query,
			{ query = it },
			placeholder = "Filtrar configurações…",
			modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
		)
		GDivider()
		when {
			settings.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Carregando configurações do projeto…", color = GodotColors.textDim, size = 12)
			}
			filtered.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Nenhuma configuração encontrada.", color = GodotColors.textDim, size = 12)
			}
			else -> LazyColumn(Modifier.fillMaxSize()) {
				items(filtered, key = { it.name }) { setting ->
					ProjectSettingRow(setting, bridge)
					GDivider()
				}
			}
		}
	}
}

@Composable
private fun ProjectSettingRow(setting: ProjectSetting, bridge: MobileBridge?) {
	Column(
		Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 12.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(5.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			GodotIcon(if (setting.name == BETTER_2D_SETTING) "2D" else "Tools", Modifier.size(14.dp), 0.8f)
			Column(Modifier.weight(1f)) {
				GText(
					if (setting.name == BETTER_2D_SETTING) "Melhor editor 2d da godot" else setting.name.substringAfterLast('/'),
					size = 12,
					weight = FontWeight.SemiBold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				GText(
					setting.name,
					color = GodotColors.textDim,
					size = 9,
					family = FontFamily.Monospace,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			if (setting.restart) {
				GChip("Reiniciar", selected = false, enabled = false, onClick = {})
			}
			GText(setting.type, color = GodotColors.textDisabled, size = 9)
		}
		if (setting.name == BETTER_2D_SETTING) {
			GText(
				"Arraste com um dedo para mover a vista e use dois dedos para dar zoom. Para selecionar e mover um nó, dê dois toques rápidos e arraste.",
				color = GodotColors.textDim,
				size = 10,
			)
		}
		if (setting.kind == "bool") {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GCheckbox(checked = setting.value == "true", onChange = {
					bridge?.setProjectSetting(setting.name, it.toString())
				})
				GText(
					if (setting.name == BETTER_2D_SETTING) {
						if (setting.value == "true") "Arrastar move a vista · dois toques movem nós" else "Comportamento padrão do editor"
					} else {
						if (setting.value == "true") "Ativado" else "Desativado"
					},
					color = GodotColors.textDim,
					size = 11,
				)
			}
		} else {
			var text by remember(setting.name, setting.value) { mutableStateOf(setting.value) }
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GTextField(
					text,
					{ text = it },
					modifier = Modifier.weight(1f),
					textStyle = androidx.compose.ui.text.TextStyle(
						fontSize = 12.sp,
						color = GodotColors.text,
						fontFamily = FontFamily.Monospace,
					),
					onDone = { bridge?.setProjectSetting(setting.name, text) },
				)
				GIconButton(
					"Save",
					"Aplicar",
					size = 34,
					iconSize = 15,
					selected = text != setting.value,
					onClick = { bridge?.setProjectSetting(setting.name, text) },
				)
			}
		}
	}
}
