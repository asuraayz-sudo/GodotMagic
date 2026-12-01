package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File

private object GdColors {
	val text = Color(0xFFD6D6D6)
	val comment = Color(0xFF7F7F7F)
	val keyword = Color(0xFFFF7085)
	val control = Color(0xFFFF8CCD)
	val baseType = Color(0xFF42FFC2)
	val engineType = Color(0xFF8FFFD8)
	val function = Color(0xFF57B2FF)
	val member = Color(0xFF9DB8D6)
	val number = Color(0xFFA1FFE0)
	val string = Color(0xFFFFEDA1)
	val symbol = Color(0xFFAAC9FF)
	val annotation = Color(0xFFFFC27A)
}

private val gdControlKeywords = setOf(
	"if", "elif", "else", "for", "while", "match", "break", "continue", "pass", "return", "await", "yield",
)

private val gdKeywords = setOf(
	"class", "class_name", "extends", "is", "in", "as", "self", "super", "signal", "func", "static", "const",
	"var", "enum", "assert", "preload", "breakpoint", "tool", "onready", "export", "and", "or", "not",
	"true", "false", "null", "PI", "TAU", "INF", "NAN", "namespace", "trait", "when",
)

private val gdBaseTypes = setOf(
	"bool", "int", "float", "String", "StringName", "NodePath", "Vector2", "Vector2i", "Vector3", "Vector3i",
	"Vector4", "Vector4i", "Color", "Rect2", "Rect2i", "Transform2D", "Transform3D", "Quaternion", "Basis",
	"AABB", "Plane", "Projection", "RID", "Callable", "Signal", "Variant", "Array", "Dictionary",
	"PackedByteArray", "PackedInt32Array", "PackedInt64Array", "PackedFloat32Array", "PackedFloat64Array",
	"PackedStringArray", "PackedVector2Array", "PackedVector3Array", "PackedColorArray",
)

private val gdBuiltins = setOf(
	"print", "prints", "printerr", "printraw", "push_error", "push_warning", "range", "len", "str", "abs", "min",
	"max", "clamp", "lerp", "sin", "cos", "tan", "sqrt", "pow", "randi", "randf", "randf_range", "randi_range",
	"randomize", "typeof", "is_instance_valid", "load", "hash", "sign", "floor", "ceil", "round", "snapped",
	"deg_to_rad", "rad_to_deg", "wrap", "wrapf", "move_toward", "smoothstep", "get_stack",
)

private fun highlightGd(source: String): AnnotatedString = buildAnnotatedString {
	var i = 0
	val n = source.length
	while (i < n) {
		val c = source[i]
		when {
			c == '#' -> {
				var j = i
				while (j < n && source[j] != '\n') j++
				withStyle(SpanStyle(color = GdColors.comment)) { append(source.substring(i, j)) }
				i = j
			}
			c == '"' || c == '\'' -> {
				val quote = c
				var j = i + 1
				var escaped = false
				while (j < n) {
					val ch = source[j]
					if (escaped) {
						escaped = false
					} else if (ch == '\\') {
						escaped = true
					} else if (ch == quote) {
						j++
						break
					} else if (ch == '\n') {
						break
					}
					j++
				}
				withStyle(SpanStyle(color = GdColors.string)) { append(source.substring(i, j)) }
				i = j
			}
			c == '@' -> {
				var j = i + 1
				while (j < n && (source[j].isLetterOrDigit() || source[j] == '_')) j++
				withStyle(SpanStyle(color = GdColors.annotation)) { append(source.substring(i, j)) }
				i = j
			}
			c.isLetter() || c == '_' -> {
				var j = i + 1
				while (j < n && (source[j].isLetterOrDigit() || source[j] == '_')) j++
				val word = source.substring(i, j)
				val previous = source.getOrNull(i - 1)
				val color = when {
					word in gdControlKeywords -> GdColors.control
					word in gdKeywords -> GdColors.keyword
					word in gdBaseTypes -> GdColors.baseType
					word in gdBuiltins -> GdColors.function
					j < n && source[j] == '(' -> GdColors.function
					previous == '.' -> GdColors.member
					word.first().isUpperCase() -> GdColors.engineType
					else -> GdColors.text
				}
				withStyle(SpanStyle(color = color)) { append(word) }
				i = j
			}
			c.isDigit() || (c == '.' && source.getOrNull(i + 1)?.isDigit() == true) -> {
				var j = i + 1
				while (j < n && (source[j].isLetterOrDigit() || source[j] == '.' || source[j] == '_')) j++
				withStyle(SpanStyle(color = GdColors.number)) { append(source.substring(i, j)) }
				i = j
			}
			else -> {
				val color = if (c in "()[]{}.,;:+-*/%=<>!&|^~?") GdColors.symbol else GdColors.text
				withStyle(SpanStyle(color = color)) { append(c.toString()) }
				i++
			}
		}
	}
}

private class GdHighlightTransformation : VisualTransformation {
	override fun filter(text: AnnotatedString): TransformedText =
		TransformedText(highlightGd(text.text), OffsetMapping.Identity)
}

private fun lineOf(text: String, offset: Int): Int =
	text.substring(0, offset.coerceIn(0, text.length)).count { it == '\n' } + 1

private fun columnOf(text: String, offset: Int): Int {
	val safe = offset.coerceIn(0, text.length)
	val start = text.lastIndexOf('\n', (safe - 1).coerceAtLeast(0))
	return safe - start
}

private fun offsetOf(text: String, line: Int, column: Int): Int {
	var currentLine = 1
	var index = 0
	while (index < text.length && currentLine < line) {
		if (text[index] == '\n') currentLine++
		index++
	}
	return (index + (column - 1).coerceAtLeast(0)).coerceIn(0, text.length)
}

@Composable
fun ScriptScreen(file: File, project: String, bridge: MobileBridge?, onClose: () -> Unit) {
	val res = remember(file, project) { GodotAssets.resPath(project, file) }
	var value by remember(res) { mutableStateOf(TextFieldValue("")) }
	var original by remember(res) { mutableStateOf("") }
	var loaded by remember(res) { mutableStateOf(false) }
	var pendingSuggest by remember { mutableStateOf(false) }
	var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
	var showSuggest by remember { mutableStateOf(false) }
	var showIssues by remember { mutableStateOf(false) }
	var confirmClose by remember { mutableStateOf(false) }

	fun requestCompletion() {
		val cursor = value.selection.end.coerceIn(0, value.text.length)
		suggestions = emptyList()
		pendingSuggest = true
		bridge?.send(
			"complete",
			res,
			mapOf("code" to value.text.substring(0, cursor), "after" to value.text.substring(cursor)),
		)
	}

	fun insertSuggestion(insert: String) {
		val cursor = value.selection.end.coerceIn(0, value.text.length)
		val before = value.text.substring(0, cursor)
		val start = before.indexOfLast { !(it.isLetterOrDigit() || it == '_' || it == '.') } + 1
		val next = value.text.substring(0, start) + insert + value.text.substring(cursor)
		value = TextFieldValue(next, TextRange((start + insert.length).coerceIn(0, next.length)))
		showSuggest = false
	}

	fun save() {
		bridge?.writeFile(res, value.text)
		if (res.endsWith(".gd")) bridge?.send("check", res, mapOf("code" to value.text))
		original = value.text
	}

	LaunchedEffect(res) { bridge?.readFile(res) }
	val loadedFile = bridge?.loadedFile
	LaunchedEffect(loadedFile) {
		if (loadedFile != null && loadedFile.path == res && !loaded) {
			original = loadedFile.text
			value = TextFieldValue(loadedFile.text)
			loaded = true
		}
	}
	LaunchedEffect(value.text) {
		if (loaded && res.endsWith(".gd")) {
			delay(700)
			bridge?.send("check", res, mapOf("code" to value.text))
		}
	}
	val version = bridge?.completionVersion ?: 0
	LaunchedEffect(version) {
		if (pendingSuggest) {
			suggestions = bridge?.completion.orEmpty()
			pendingSuggest = false
			showSuggest = true
		}
	}

	BackHandler { if (value.text != original) confirmClose = true else onClose() }

	val issues = bridge?.issues?.get(res).orEmpty()
	val cursor = value.selection.end.coerceIn(0, value.text.length)
	val line = lineOf(value.text, cursor)
	val column = columnOf(value.text, cursor)

	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		Row(
			Modifier.fillMaxWidth().height(52.dp).background(GodotColors.base).padding(horizontal = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(2.dp),
		) {
			GIconButton("ArrowLeft", "Voltar", size = 38, iconSize = 17, onClick = {
				if (value.text != original) confirmClose = true else onClose()
			})
			Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
				GText(file.name, size = 14, weight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
				GText(res, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			if (issues.isNotEmpty()) {
				GIconButton("Error", "${issues.size} erros", size = 38, iconSize = 17, tint = GodotColors.danger, onClick = { showIssues = true })
			}
			GIconButton("Search", "Autocompletar", size = 38, iconSize = 17, onClick = { requestCompletion() })
			GIconButton(
				"Save",
				"Salvar",
				size = 38,
				iconSize = 18,
				selected = value.text != original,
				onClick = { save() },
			)
		}
		GDivider()
		Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF1E1E1E))) {
			BasicTextField(
				value = value,
				onValueChange = { value = it },
				modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
				textStyle = TextStyle(
					color = GdColors.text,
					fontSize = 13.sp,
					fontFamily = FontFamily.Monospace,
					lineHeight = 18.sp,
				),
				cursorBrush = SolidColor(GodotColors.accentBright),
				visualTransformation = remember { GdHighlightTransformation() },
				keyboardOptions = KeyboardOptions(
					autoCorrectEnabled = false,
					capitalization = KeyboardCapitalization.None,
					keyboardType = KeyboardType.Text,
					imeAction = ImeAction.Default,
				),
			)
		}
		if (showSuggest) {
			GDivider()
			Row(
				Modifier.fillMaxWidth().heightIn(max = 120.dp).background(GodotColors.surfaceLow).padding(horizontal = 6.dp, vertical = 4.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(4.dp),
			) {
				if (suggestions.isEmpty()) {
					GText("Sem sugestões", color = GodotColors.textDim, size = 11, modifier = Modifier.weight(1f).padding(8.dp))
				} else {
					LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
						items(suggestions) { suggestion ->
							GChip(suggestion, selected = false, onClick = { insertSuggestion(suggestion) })
						}
					}
				}
				GIconButton("Close", "Fechar sugestões", size = 30, iconSize = 14, onClick = { showSuggest = false })
			}
		}
		GDivider()
		Row(
			Modifier.fillMaxWidth().height(30.dp).background(GodotColors.surfaceLow).padding(horizontal = 10.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(10.dp),
		) {
			GText("Ln $line, Col $column", color = GodotColors.textDim, size = 11)
			GText("GDScript", color = GodotColors.textDisabled, size = 11)
			Spacer(Modifier.weight(1f))
			if (issues.isEmpty()) {
				GText("Sem erros", color = GodotColors.success, size = 11)
			} else {
				GText("${issues.size} erro(s)", color = GodotColors.danger, size = 11, modifier = Modifier.gClickable { showIssues = true })
			}
		}
	}

	if (showIssues) {
		GDialog("Erros do script", { showIssues = false }) {
			LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
				items(issues) { issue ->
					Row(
						Modifier.fillMaxWidth().gClickable {
							val offset = offsetOf(value.text, issue.line, issue.column)
							value = TextFieldValue(value.text, TextRange(offset))
							showIssues = false
						}.padding(horizontal = 8.dp, vertical = 9.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GText("${issue.line}:${issue.column}", color = GodotColors.danger, size = 11)
						GText(issue.message, Modifier.weight(1f), color = GodotColors.text, size = 12, maxLines = 3)
					}
					GDivider()
				}
			}
		}
	}

	if (confirmClose) {
		ConfirmDialog(
			"Descartar alterações?",
			"Há mudanças não salvas em ${file.name}.",
			"Descartar",
			onDismiss = { confirmClose = false },
		) {
			confirmClose = false
			onClose()
		}
	}

}

@Composable
fun ScriptsPanel(state: EditorState, bridge: MobileBridge?, onOpen: (File) -> Unit) {
	var query by remember { mutableStateOf("") }
	LaunchedEffect(Unit) { bridge?.requestScripts() }
	LaunchedEffect(bridge?.writtenVersion) { bridge?.requestScripts() }

	val root = File(state.project)
	val scripts = bridge?.scriptFiles.orEmpty().filter { query.isBlank() || it.contains(query, ignoreCase = true) }

	Column(Modifier.fillMaxWidth()) {
		Row(
			Modifier.fillMaxWidth().height(44.dp).background(GodotColors.surfaceLow).padding(horizontal = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			GodotIcon("Script", Modifier.size(18.dp))
			GText("Scripts", Modifier.weight(1f), size = 14, weight = androidx.compose.ui.text.font.FontWeight.SemiBold)
			GIconButton("Reload", "Atualizar", size = 32, iconSize = 15, onClick = {
				bridge?.send("rescan")
				bridge?.requestScripts()
			})
		}
		GDivider()
		GTextField(
			value = query,
			onValueChange = { query = it },
			placeholder = "Filtrar scripts…",
			modifier = Modifier.fillMaxWidth().padding(8.dp),
		)
		if (scripts.isEmpty()) {
			Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
				GText("Nenhum script GDScript no projeto.", color = GodotColors.textDim, size = 12)
			}
		} else {
			LazyColumn(Modifier.fillMaxWidth()) {
				items(scripts, key = { it }) { path ->
					val file = File(root, path.removePrefix("res://"))
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base)
							.gClickable { onOpen(file) }
							.padding(horizontal = 10.dp, vertical = 9.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						GodotIcon("Script", Modifier.size(17.dp))
						Column(Modifier.weight(1f)) {
							GText(file.name, size = 13, maxLines = 1, overflow = TextOverflow.Ellipsis)
							GText(path.removePrefix("res://"), color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
						}
					}
					GDivider()
				}
			}
		}
	}
}

