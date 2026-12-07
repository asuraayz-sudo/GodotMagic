package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

	val modern = GodotColors.isModern
	Column(Modifier.fillMaxSize().background(GodotColors.background).safeDrawingPadding()) {
		if (modern) {
			Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
				Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
					GIconButton("ArrowLeft", "Voltar", size = 44, iconSize = 18, onClick = onClose)
					Spacer(Modifier.weight(1f))
					GIconButton("Reload", "Atualizar", size = 44, iconSize = 18, onClick = { bridge?.requestProjectSettings() })
				}
				Spacer(Modifier.height(14.dp))
				GText(
					"Configurações",
					size = 36,
					weight = FontWeight.Black,
					letterSpacing = (-1.2).sp,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				GText(
					"${settings.size} opções · project.godot",
					color = GodotColors.textDim,
					size = 15,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				Spacer(Modifier.height(16.dp))
			}
		} else {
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
		}
		GTextField(
			query,
			{ query = it },
			placeholder = "Pesquisar configurações",
			modifier = Modifier.fillMaxWidth().padding(
				horizontal = if (modern) 20.dp else 10.dp,
				vertical = if (modern) 8.dp else 6.dp,
			),
		)
		if (!modern) {
			GDivider()
		} else {
			Spacer(Modifier.size(4.dp))
		}
		when {
			settings.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Carregando configurações do projeto…", color = GodotColors.textDim, size = if (modern) 14 else 12)
			}
			filtered.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Nenhuma configuração encontrada.", color = GodotColors.textDim, size = if (modern) 14 else 12)
			}
			else -> LazyColumn(Modifier.fillMaxSize()) {
				items(filtered, key = { it.name }) { setting ->
					ProjectSettingRow(setting, bridge)
					GDivider(Modifier.padding(horizontal = if (modern) 20.dp else 0.dp))
				}
			}
		}
	}
}

@Composable
private fun ProjectSettingRow(setting: ProjectSetting, bridge: MobileBridge?) {
	val modern = GodotColors.isModern
	Column(
		Modifier
			.fillMaxWidth()
			.background(if (modern) Color.Transparent else GodotColors.base)
			.padding(horizontal = if (modern) 20.dp else 12.dp, vertical = if (modern) 16.dp else 8.dp),
		verticalArrangement = Arrangement.spacedBy(if (modern) 8.dp else 5.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (modern) 14.dp else 8.dp)) {
			if (modern) {
				Box(
					Modifier.size(44.dp).clip(CircleShape).background(GodotColors.surface),
					contentAlignment = Alignment.Center,
				) {
					GodotIcon(if (setting.name == BETTER_2D_SETTING) "2D" else "Tools", Modifier.size(20.dp))
				}
			} else {
				GodotIcon(if (setting.name == BETTER_2D_SETTING) "2D" else "Tools", Modifier.size(14.dp), 0.8f)
			}
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (modern) 3.dp else 0.dp)) {
				GText(
					if (setting.name == BETTER_2D_SETTING) "Melhor editor 2D da Godot" else setting.name.substringAfterLast('/'),
					size = if (modern) 15 else 12,
					weight = FontWeight.SemiBold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					letterSpacing = if (modern) (-0.2).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
				)
				GText(
					setting.name,
					color = GodotColors.textDim,
					size = if (modern) 10 else 9,
					family = FontFamily.Monospace,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			if (setting.restart) {
				GChip("Reiniciar", selected = false, enabled = false, onClick = {})
			}
			if (!modern) {
				GText(setting.type, color = GodotColors.textDisabled, size = 9)
			}
		}
		if (setting.name == BETTER_2D_SETTING) {
			GText(
				"Arraste com um dedo para mover a vista e use dois dedos para dar zoom. Para selecionar e mover um nó, dê dois toques rápidos e arraste.",
				color = GodotColors.textDim,
				size = if (modern) 12 else 10,
				lineHeight = if (modern) 18 else 0,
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
