package org.godotengine.editor.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min

private fun prettyName(name: String): String =
	name.replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

private fun parseEnumOptions(hint: String): List<Pair<String, String>> {
	var next = 0
	return hint.split(",").filter { it.isNotBlank() }.map { entry ->
		val label = entry.substringBefore(':')
		val value = entry.substringAfter(':', "").toIntOrNull() ?: next
		next = value + 1
		label to value.toString()
	}
}

private fun parseFlagOptions(hint: String): List<Pair<String, Int>> {
	var next = 1
	return hint.split(",").filter { it.isNotBlank() }.map { entry ->
		val label = entry.substringBefore(':')
		val value = entry.substringAfter(':', "").toIntOrNull() ?: next
		next = if (value > 0) value * 2 else 1
		label to value
	}
}

private fun godotColor(text: String, fallback: Color): Color {
	val hex = text.trim().removePrefix("#")
	return try {
		when (hex.length) {
			6 -> Color(0xFF000000L.toInt() or hex.toLong(16).toInt())
			8 -> {
				val rgba = hex.toLong(16)
				Color(
					((rgba shr 24) and 0xFF).toInt(),
					((rgba shr 16) and 0xFF).toInt(),
					((rgba shr 8) and 0xFF).toInt(),
					(rgba and 0xFF).toInt(),
				)
			}
			else -> fallback
		}
	} catch (e: Exception) {
		fallback
	}
}

private fun isFiniteNumber(text: String): Boolean {
	val parsed = text.trim().toDoubleOrNull() ?: return false
	return parsed.isFinite()
}

private fun isIntegerNumber(text: String): Boolean = text.trim().toLongOrNull() != null

private fun numericError(kind: String, text: String): String? = when {
	text.isBlank() -> "Informe um valor numérico."
	kind == "int" && !isIntegerNumber(text) -> "Use um número inteiro válido."
	kind == "float" && !isFiniteNumber(text) -> "Use um número válido (sem infinito ou NaN)."
	else -> null
}

private val colorPalette = listOf(
	"#ffffff", "#d6d6d6", "#9a9a9a", "#5a5a5a", "#292929", "#000000",
	"#478cbf", "#6fb3e0", "#2a5f8a", "#73d680", "#4caf50", "#2e7d32",
	"#e06c60", "#f44336", "#b71c1c", "#d4c79e", "#ffc107", "#ff9800",
	"#9c27b0", "#673ab7", "#3f51b5", "#00bcd4", "#009688", "#795548",
)

@Composable
fun InspectorPanel(state: EditorState, bridge: MobileBridge?) {
	var query by remember { mutableStateOf("") }
	var pickNodeFor by remember { mutableStateOf<String?>(null) }
	var pickPathFor by remember { mutableStateOf<String?>(null) }
	var editMultiline by remember { mutableStateOf<NodeProperty?>(null) }
	var editColor by remember { mutableStateOf<NodeProperty?>(null) }
	var editEnum by remember { mutableStateOf<NodeProperty?>(null) }
	var editFlags by remember { mutableStateOf<NodeProperty?>(null) }

	val selected = state.nodes.firstOrNull { it.id == state.selected }
	if (selected == null) {
		Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
			GText("Selecione um nó na aba Cena ou toque direto na vista.", color = GodotColors.textDim, size = 12)
		}
		return
	}

	// A prévia acompanha as propriedades: cada alteração no inspetor pede uma
	// nova imagem ao módulo C++ com a textura e as transformações atuais.
	LaunchedEffect(state.selected, state.properties) {
		bridge?.requestNodePreview(state.selected)
	}
	val preview = bridge?.nodePreview?.takeIf { it.id == state.selected }

	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			if (state.depth > 0) {
				GIconButton("ArrowLeft", "Voltar ao nó", size = 32, iconSize = 16, onClick = { bridge?.send("inspect_back") })
			}
			Column(Modifier.weight(1f)) {
				GText(selected.name, size = 13, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
				GText(
					state.inspected.ifEmpty { selected.type } + if (state.depth > 0) " · sub-recurso" else "",
					color = GodotColors.textDim,
					size = 10,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			GodotIcon(selected.type, Modifier.size(18.dp))
		}
		GDivider()
		if (preview != null && preview.hasTexture) {
			NodePreviewCard(preview)
		}
		GTextField(
			value = query,
			onValueChange = { query = it },
			placeholder = "Filtrar propriedades…",
			modifier = Modifier.fillMaxWidth().padding(8.dp),
		)
		val visible = state.properties.filter { property ->
			query.isBlank() ||
				property.name.contains(query, ignoreCase = true) ||
				prettyName(property.name).contains(query, ignoreCase = true)
		}
		if (visible.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
				GText("Nenhuma propriedade encontrada.", color = GodotColors.textDim, size = 12)
			}
		} else {
			LazyColumn(Modifier.fillMaxWidth()) {
				items(visible) { property ->
					when (property.kind) {
						"category" -> InspectorHeader(property.name, category = true)
						"group" -> InspectorHeader(prettyName(property.name), category = false)
						else -> PropertyEditor(
							property = property,
							externalError = bridge?.propertyErrors?.get(property.name).orEmpty(),
							bridge = bridge,
							onPickNode = { pickNodeFor = property.name },
							onPickPath = { pickPathFor = property.name },
							onMultiline = { editMultiline = property },
							onColor = { editColor = property },
							onEnum = { editEnum = property },
							onFlags = { editFlags = property },
						)
					}
				}
			}
		}
	}

	val picker = pickNodeFor
	if (picker != null) {
		NodePickerDialog("Escolher nó", state.nodes, onPick = { node ->
			pickNodeFor = null
			bridge?.send("set_node_ref", node.id, mapOf("path" to picker))
		}, onDismiss = { pickNodeFor = null })
	}
	val pathPicker = pickPathFor
	if (pathPicker != null) {
		NodePickerDialog("Escolher nó para o caminho", state.nodes, onPick = { node ->
			pickPathFor = null
			bridge?.send("set_node_path", node.id, mapOf("path" to pathPicker))
		}, onDismiss = { pickPathFor = null })
	}
	editMultiline?.let { property ->
		MultilineDialog(prettyName(property.name), property.value, onApply = { text ->
			editMultiline = null
			bridge?.send("set_property", text, mapOf("path" to property.name))
		}, onDismiss = { editMultiline = null })
	}
	editColor?.let { property ->
		ColorDialog(prettyName(property.name), property.value, onApply = { hex ->
			editColor = null
			bridge?.send("set_property", hex, mapOf("path" to property.name))
		}, onDismiss = { editColor = null })
	}
	editEnum?.let { property ->
		val options = if (property.kind == "enum_text") {
			parseEnumOptions(property.options).map { it.first to it.first }
		} else {
			parseEnumOptions(property.options)
		}
		OptionDialog(prettyName(property.name), options, property.value, onPick = { value ->
			editEnum = null
			bridge?.send("set_property", value, mapOf("path" to property.name))
		}, onDismiss = { editEnum = null })
	}
	editFlags?.let { property ->
		FlagsDialog(
			title = prettyName(property.name),
			options = parseFlagOptions(property.options),
			current = property.value.toIntOrNull() ?: 0,
			onApply = { value ->
				editFlags = null
				bridge?.send("set_property", value.toString(), mapOf("path" to property.name))
			},
			onDismiss = { editFlags = null },
		)
	}
	val options = bridge?.resourceOptions
	if (options != null && bridge != null) {
		ResourceDialog(
			options = options,
			onType = { type ->
				bridge.send("res_new", type, mapOf("path" to options.property))
				bridge.clearResourceOptions()
			},
			onFile = { path ->
				bridge.send("res_load", path, mapOf("path" to options.property))
				bridge.clearResourceOptions()
			},
			onDismiss = { bridge.clearResourceOptions() },
		)
	}
}

@Composable
private fun InspectorHeader(text: String, category: Boolean) {
	Row(
		Modifier.fillMaxWidth()
			.background(if (category) GodotColors.surfaceLow else GodotColors.base)
			.padding(horizontal = 10.dp, vertical = if (category) 8.dp else 6.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		if (!category) GodotIcon("ArrowDown", Modifier.size(10.dp), 0.5f)
		GText(
			text,
			color = if (category) GodotColors.text else GodotColors.accentBright,
			size = if (category) 12 else 11,
			weight = FontWeight.SemiBold,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
	GDivider()
}

@Composable
private fun NodePreviewCard(preview: NodePreview) {
	val image = GodotIconStore.image(preview.imageKey)
	val modulate = godotColor(preview.modulate, Color.White)
	Column(Modifier.fillMaxWidth().background(GodotColors.surfaceLow)) {
		Row(
			Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			GodotIcon("Image", Modifier.size(14.dp))
			GText("Prévia do nó", Modifier.weight(1f), size = 11, weight = FontWeight.SemiBold)
			GText("${preview.width}×${preview.height}", color = GodotColors.textDim, size = 9)
		}
		Box(
			Modifier
				.fillMaxWidth()
				.height(190.dp)
				.clipToBounds()
				.background(GodotColors.input),
		) {
			Canvas(Modifier.fillMaxWidth().height(190.dp)) {
				val cell = 12.dp.toPx()
				var row = 0
				var y = 0f
				while (y < size.height) {
					var column = 0
					var x = 0f
					while (x < size.width) {
						drawRect(
							if ((row + column) % 2 == 0) Color(0xFF2A2A2A) else Color(0xFF232323),
							topLeft = Offset(x, y),
							size = androidx.compose.ui.geometry.Size(cell, cell),
						)
						x += cell
						column++
					}
					y += cell
					row++
				}
				if (image == null || preview.width <= 0 || preview.height <= 0) {
					return@Canvas
				}
				val imageWidth = preview.width.toFloat()
				val imageHeight = preview.height.toFloat()
				var srcX = 0f
				var srcY = 0f
				var srcWidth = imageWidth
				var srcHeight = imageHeight
				if (preview.regionEnabled && preview.regionWidth > 0f && preview.regionHeight > 0f) {
					srcX = preview.regionX.coerceIn(0f, imageWidth - 1f)
					srcY = preview.regionY.coerceIn(0f, imageHeight - 1f)
					srcWidth = preview.regionWidth.coerceIn(1f, imageWidth - srcX)
					srcHeight = preview.regionHeight.coerceIn(1f, imageHeight - srcY)
				} else if (preview.hframes > 1 || preview.vframes > 1) {
					val columns = preview.hframes.coerceAtLeast(1)
					val rows = preview.vframes.coerceAtLeast(1)
					val frameWidth = imageWidth / columns
					val frameHeight = imageHeight / rows
					val index = preview.frame.coerceIn(0, columns * rows - 1)
					srcX = (index % columns) * frameWidth
					srcY = (index / columns) * frameHeight
					srcWidth = frameWidth
					srcHeight = frameHeight
				}
				val fit = min((size.width * 0.88f) / srcWidth, (size.height * 0.88f) / srcHeight)
				val upscaling = fit >= 1f
				// Pixel art: ao ampliar, usa apenas múltiplos inteiros para cada pixel
				// da textura ocupar a mesma quantidade de pixels e permanecer nítido.
				// Ao reduzir, mantém a escala real e usa filtragem de alta qualidade
				// para preservar o máximo de detalhe da textura original.
				val pixelFit = if (upscaling) floor(fit).coerceAtLeast(1f) else fit
				val drawWidth = srcWidth * pixelFit
				val drawHeight = srcHeight * pixelFit
				val scaleX = (if (preview.scaleX == 0f) 1f else preview.scaleX) * (if (preview.flipH) -1f else 1f)
				val scaleY = (if (preview.scaleY == 0f) 1f else preview.scaleY) * (if (preview.flipV) -1f else 1f)
				withTransform({
					translate(size.width / 2f, size.height / 2f)
					rotate(preview.rotation * 180f / PI.toFloat(), pivot = Offset.Zero)
					scale(scaleX, scaleY, pivot = Offset.Zero)
					translate(preview.offsetX * fit, preview.offsetY * fit)
				}) {
					val left = if (preview.centered) -drawWidth / 2f else 0f
					val top = if (preview.centered) -drawHeight / 2f else 0f
					drawImage(
						image = image,
						srcOffset = IntOffset(srcX.toInt(), srcY.toInt()),
						srcSize = IntSize(srcWidth.toInt().coerceAtLeast(1), srcHeight.toInt().coerceAtLeast(1)),
						dstOffset = IntOffset(left.toInt(), top.toInt()),
						dstSize = IntSize(drawWidth.toInt().coerceAtLeast(1), drawHeight.toInt().coerceAtLeast(1)),
						colorFilter = if (modulate != Color.White) ColorFilter.tint(modulate, BlendMode.Modulate) else null,
						filterQuality = if (upscaling) FilterQuality.None else FilterQuality.High,
					)
				}
			}
		}
		GDivider()
	}
}

@Composable
private fun PropertyEditor(
	property: NodeProperty,
	externalError: String = "",
	bridge: MobileBridge?,
	onPickNode: () -> Unit,
	onPickPath: () -> Unit,
	onMultiline: () -> Unit,
	onColor: () -> Unit,
	onEnum: () -> Unit,
	onFlags: () -> Unit,
) {
	val label = prettyName(property.name)
	val readonly = property.readonly
	val send: (String) -> Unit = { value -> bridge?.send("set_property", value, mapOf("path" to property.name)) }
	val revert: () -> Unit = { bridge?.send("revert_property", "", mapOf("path" to property.name)) }

	Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GText(
				label,
				Modifier.weight(1f),
				color = if (readonly) GodotColors.textDisabled else GodotColors.text,
				size = 12,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			if (property.changed) {
				GIconButton("Reload", "Reverter ao padrão", size = 24, iconSize = 12, onClick = revert)
			}
		}
		Spacer(Modifier.height(4.dp))
		when (property.kind) {
			"bool" -> GCheckbox(
				checked = property.value == "true",
				enabled = !readonly,
				onChange = { send(it.toString()) },
			)
			"int", "float" -> {
				var text by remember(property.name, property.value) { mutableStateOf(property.value) }
				val localError = numericError(property.kind, text)
				val shownError = localError ?: externalError
				GTextField(
					value = text,
					onValueChange = { text = it },
					enabled = !readonly,
					keyboardType = if (property.kind == "int") KeyboardType.Number else KeyboardType.Decimal,
					modifier = Modifier.fillMaxWidth(),
					trailing = {
						if (localError == null && text != property.value) {
							GIconButton("GuiChecked", "Aplicar", size = 26, iconSize = 14, onClick = { send(text) })
						}
					},
					onDone = { if (localError == null) send(text) },
				)
				if (shownError.isNotEmpty()) {
					GText(shownError, color = GodotColors.danger, size = 10, modifier = Modifier.padding(top = 3.dp))
				}
			}
			"enum", "enum_text" -> {
				val options = if (property.kind == "enum_text") {
					parseEnumOptions(property.options).map { it.first to it.first }
				} else {
					parseEnumOptions(property.options)
				}
				val current = options.firstOrNull { it.second == property.value }?.first ?: property.value
				GButton(current.ifEmpty { property.value }, icon = "GuiTreeArrowDown", enabled = !readonly, onClick = onEnum)
			}
			"flags" -> GButton(
				text = parseFlagOptions(property.options)
					.filter { value -> ((property.value.toIntOrNull() ?: 0) and value.second) != 0 }
					.joinToString(", ") { it.first }
					.ifEmpty { property.value },
				icon = "GuiTreeArrowDown",
				enabled = !readonly,
				onClick = onFlags,
			)
			"multiline" -> GButton("Editar texto…", icon = "Edit", enabled = !readonly, onClick = onMultiline)
			"color" -> {
				var text by remember(property.name, property.value) { mutableStateOf(property.value) }
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					Box(
						Modifier.size(32.dp).clip(RoundedCornerShape(2.dp))
							.background(godotColor(text, GodotColors.surface))
							.border(1.dp, GodotColors.borderLight, RoundedCornerShape(2.dp))
							.gClickable(enabled = !readonly) { onColor() },
					)
					GTextField(
						value = text,
						onValueChange = { text = it },
						enabled = !readonly,
						modifier = Modifier.weight(1f),
						trailing = {
							if (text != property.value) {
								GIconButton("GuiChecked", "Aplicar", size = 26, iconSize = 14, onClick = { send(text) })
							}
						},
						onDone = { send(text) },
					)
				}
			}
			"vector" -> {
				val labels = listOf("X", "Y", "Z", "W")
				val constructor = property.type.ifEmpty { property.value.substringBefore('(') }
				var values by remember(property.name, property.value) {
					mutableStateOf(property.components.ifEmpty { listOf(property.value) })
				}
				val invalidIndex = values.indexOfFirst { !isFiniteNumber(it) }
				val shownError = when {
					invalidIndex >= 0 -> "Componente ${labels.getOrElse(invalidIndex) { "V$invalidIndex" }} inválido: use um número finito."
					else -> externalError
				}
				Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
					values.forEachIndexed { index, component ->
						Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
							GText(labels.getOrElse(index) { "V$index" }, Modifier.width(14.dp), color = GodotColors.textDim, size = 11)
							GTextField(
								value = component,
								onValueChange = { next -> values = values.toMutableList().also { it[index] = next } },
								enabled = !readonly,
								keyboardType = KeyboardType.Decimal,
								modifier = Modifier.weight(1f),
								onDone = { if (values.all { isFiniteNumber(it) }) send(constructor + "(" + values.joinToString(", ") + ")") },
							)
						}
					}
					if (shownError.isNotEmpty()) {
						GText(shownError, color = GodotColors.danger, size = 10)
					}
					if (invalidIndex < 0 && values.joinToString(", ") != property.components.joinToString(", ")) {
						GButton("Aplicar vetor", icon = "GuiChecked", selected = true, height = 32, onClick = {
							send(constructor + "(" + values.joinToString(", ") + ")")
						})
					}
				}
			}
			"nodepath" -> {
				var text by remember(property.name, property.value) { mutableStateOf(property.value) }
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					GTextField(
						value = text,
						onValueChange = { text = it },
						enabled = !readonly,
						modifier = Modifier.weight(1f),
						onDone = { send(text) },
					)
					GIconButton("Node", "Escolher nó", size = 34, iconSize = 16, enabled = !readonly, onClick = onPickPath)
				}
			}
			"noderef" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GButton(property.value.ifEmpty { "Nenhum" }, icon = "Node", enabled = !readonly, onClick = onPickNode)
			}
			"resource" -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
				GText(
					property.value.ifEmpty { "Nenhum recurso" },
					color = if (property.value.isEmpty()) GodotColors.textDisabled else GodotColors.accentBright,
					size = 12,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
				Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					GButton("Novo", icon = "Add", height = 32, enabled = !readonly, onClick = {
						bridge?.send("res_options", "", mapOf("path" to property.name, "hint" to property.options))
					})
					GButton("Carregar", icon = "Folder", height = 32, enabled = !readonly, onClick = {
						bridge?.send("res_options", "", mapOf("path" to property.name, "hint" to property.options))
					})
					if (property.value.isNotEmpty()) {
						GButton("Abrir", icon = "EditorInspector", height = 32, onClick = {
							bridge?.send("inspect_into", "", mapOf("path" to property.name))
						})
					}
					GButton("Limpar", icon = "Remove", height = 32, enabled = !readonly, onClick = {
						bridge?.send("res_clear", "", mapOf("path" to property.name))
					})
				}
			}
			else -> {
				var text by remember(property.name, property.value) { mutableStateOf(property.value) }
				GTextField(
					value = text,
					onValueChange = { text = it },
					enabled = !readonly,
					modifier = Modifier.fillMaxWidth(),
					textStyle = androidx.compose.ui.text.TextStyle(
						fontSize = 13.sp,
						color = GodotColors.text,
						fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
					),
					trailing = {
						if (text != property.value) {
							GIconButton("GuiChecked", "Aplicar", size = 26, iconSize = 14, onClick = { send(text) })
						}
					},
					onDone = { send(text) },
				)
			}
		}
		if (externalError.isNotEmpty() && property.kind != "int" && property.kind != "float" && property.kind != "vector") {
			GText(externalError, color = GodotColors.danger, size = 10, modifier = Modifier.padding(top = 4.dp))
		}
	}
	GDivider()
}

@Composable
private fun OptionDialog(
	title: String,
	options: List<Pair<String, String>>,
	current: String,
	onPick: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	GDialog(title, onDismiss) {
		LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
			items(options, key = { it.second + it.first }) { option ->
				Row(
					Modifier.fillMaxWidth().background(if (option.second == current) GodotColors.selection else Color.Transparent)
						.gClickable { onPick(option.second) }
						.padding(horizontal = 10.dp, vertical = 11.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GText(option.first, Modifier.weight(1f), size = 13)
					if (option.second == current) GodotIcon("GuiChecked", Modifier.size(14.dp))
				}
			}
		}
	}
}

@Composable
private fun FlagsDialog(
	title: String,
	options: List<Pair<String, Int>>,
	current: Int,
	onApply: (Int) -> Unit,
	onDismiss: () -> Unit,
) {
	var selected by remember { mutableStateOf(current) }
	GDialog(title, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
				items(options, key = { it.second.toString() + it.first }) { option ->
					val checked = (selected and option.second) != 0
					Row(
						Modifier.fillMaxWidth().gClickable {
							selected = if (checked) selected and option.second.inv() else selected or option.second
						}.padding(horizontal = 6.dp, vertical = 8.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						GCheckbox(checked = checked, onChange = {
							selected = if (it) selected or option.second else selected and option.second.inv()
						})
						GText(option.first, size = 13)
					}
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton("Aplicar", selected = true, onClick = { onApply(selected) })
			}
		}
	}
}

@Composable
private fun MultilineDialog(title: String, initial: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
	var text by remember(initial) { mutableStateOf(initial) }
	GDialog(title, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GTextField(
				value = text,
				onValueChange = { text = it },
				singleLine = false,
				modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp),
			)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton("Aplicar", selected = true, onClick = { onApply(text) })
			}
		}
	}
}

@Composable
private fun ColorDialog(title: String, initial: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
	var text by remember(initial) { mutableStateOf(initial) }
	GDialog(title, onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Box(
					Modifier.size(40.dp).clip(RoundedCornerShape(2.dp))
						.background(godotColor(text, GodotColors.surface))
						.border(1.dp, GodotColors.borderLight, RoundedCornerShape(2.dp)),
				)
				GTextField(text, { text = it }, placeholder = "#rrggbb", modifier = Modifier.weight(1f))
			}
			Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
				colorPalette.chunked(6).forEach { row ->
					Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
						row.forEach { hex ->
							Box(
								Modifier.size(40.dp).clip(RoundedCornerShape(2.dp))
									.background(godotColor(hex, GodotColors.surface))
									.border(1.dp, GodotColors.borderLight, RoundedCornerShape(2.dp))
									.gClickable { text = hex },
							)
						}
					}
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton("Aplicar", selected = true, onClick = { onApply(text) })
			}
		}
	}
}

@Composable
private fun ResourceDialog(
	options: ResourceOptions,
	onType: (String) -> Unit,
	onFile: (String) -> Unit,
	onDismiss: () -> Unit,
) {
	var query by remember { mutableStateOf("") }
	GDialog("Recurso · ${prettyName(options.property)}", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			GTextField(query, { query = it }, placeholder = "Filtrar tipos e arquivos…", modifier = Modifier.fillMaxWidth())
			LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).background(GodotColors.input)) {
				val types = options.types.filter { it.contains(query, ignoreCase = true) }
				val files = options.files.filter { it.contains(query, ignoreCase = true) }
				if (types.isNotEmpty()) {
					item { GText("Tipos", color = GodotColors.textDim, size = 10, modifier = Modifier.padding(8.dp)) }
					items(types, key = { "type:$it" }) { type ->
						Row(
							Modifier.fillMaxWidth().gClickable { onType(type) }.padding(horizontal = 10.dp, vertical = 9.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon(type, Modifier.size(15.dp))
							GText(type, size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
				if (files.isNotEmpty()) {
					item { GText("Arquivos", color = GodotColors.textDim, size = 10, modifier = Modifier.padding(8.dp)) }
					items(files, key = { "file:$it" }) { path ->
						Row(
							Modifier.fillMaxWidth().gClickable { onFile(path) }.padding(horizontal = 10.dp, vertical = 9.dp),
							verticalAlignment = Alignment.CenterVertically,
							horizontalArrangement = Arrangement.spacedBy(8.dp),
						) {
							GodotIcon("File", Modifier.size(15.dp))
							GText(path.removePrefix("res://"), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
				}
			}
		}
	}
}
