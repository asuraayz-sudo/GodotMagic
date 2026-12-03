package org.godotengine.editor.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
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
	private var lastText: String? = null
	private var lastResult: AnnotatedString? = null

	override fun filter(text: AnnotatedString): TransformedText {
		val result = if (text.text == lastText && lastResult != null) {
			lastResult!!
		} else {
			highlightGd(text.text).also {
				lastText = text.text
				lastResult = it
			}
		}
		return TransformedText(result, OffsetMapping.Identity)
	}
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

private fun wordAt(text: String, cursor: Int): String {
	val safe = cursor.coerceIn(0, text.length)
	var start = safe
	while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) start--
	return text.substring(start, safe)
}

private fun completionFallback(text: String, cursor: Int): List<String> {
	val word = wordAt(text, cursor)
	if (word.isEmpty()) return emptyList()
	val all = buildSet<String> {
		addAll(gdControlKeywords)
		addAll(gdKeywords)
		addAll(gdBaseTypes)
		addAll(gdBuiltins)
	}
	return all.filter { it.startsWith(word, ignoreCase = true) && !it.equals(word, ignoreCase = true) }
		.sorted()
		.take(60)
}

private fun completionKindLabel(kind: Int): String = when (kind) {
	0 -> "classe"
	1 -> "função"
	2 -> "sinal"
	3 -> "variável"
	4 -> "membro"
	5 -> "enum"
	6 -> "constante"
	7 -> "nó"
	8 -> "arquivo"
	10 -> "palavra-chave"
	else -> ""
}

private fun completionKindColor(kind: Int): Color = when (kind) {
	0, 5 -> GdColors.engineType
	1 -> GdColors.function
	2 -> GdColors.control
	3, 4 -> GdColors.member
	6 -> GdColors.baseType
	7, 8 -> GdColors.string
	10 -> GdColors.keyword
	else -> GdColors.text
}

@Composable
fun ScriptScreen(file: File, project: String, bridge: MobileBridge?, onClose: () -> Unit) {
	val res = remember(file, project) { GodotAssets.resPath(project, file) }
	var value by remember(res) { mutableStateOf(TextFieldValue("")) }
	var original by remember(res) { mutableStateOf("") }
	var loaded by remember(res) { mutableStateOf(false) }
	// Só aceita um conteúdo que tenha sido lido depois que esta tela foi aberta.
	// Isso evita que o texto antigo (em cache) reapareça ao reabrir um script salvo.
	val readBaseline = remember(res) { bridge?.fileContentVersion ?: 0 }
	var pendingSuggest by remember { mutableStateOf(false) }
	var suggestions by remember { mutableStateOf<List<CompletionOption>>(emptyList()) }
	var fallback by remember { mutableStateOf<List<CompletionOption>>(emptyList()) }
	var showSuggest by remember { mutableStateOf(false) }
	var showIssues by remember { mutableStateOf(false) }
	var confirmClose by remember { mutableStateOf(false) }
	var undoStack by remember(res) { mutableStateOf<List<TextFieldValue>>(emptyList()) }
	var redoStack by remember(res) { mutableStateOf<List<TextFieldValue>>(emptyList()) }
	var completionTrigger by remember { mutableIntStateOf(0) }
	var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
	var lastChecked by remember { mutableStateOf("") }

	fun currentWord(): String {
		val cursor = value.selection.end.coerceIn(0, value.text.length)
		return wordAt(value.text, cursor)
	}

	fun requestCompletion() {
		val cursor = value.selection.end.coerceIn(0, value.text.length)
		fallback = completionFallback(value.text, cursor).map { CompletionOption(it, it, 9, 1024) }
		suggestions = emptyList()
		pendingSuggest = true
		if (bridge == null) {
			suggestions = fallback
			pendingSuggest = false
			showSuggest = suggestions.isNotEmpty()
			return
		}
		bridge.send(
			"complete",
			res,
			mapOf("code" to value.text.substring(0, cursor), "after" to value.text.substring(cursor)),
		)
	}

	fun pushHistory(previous: TextFieldValue) {
		if (previous.text == value.text) return
		undoStack = (undoStack + previous).takeLast(200)
		redoStack = emptyList()
	}

	fun undoEdit() {
		val previous = undoStack.lastOrNull() ?: return
		redoStack = redoStack + value
		undoStack = undoStack.dropLast(1)
		value = previous
		showSuggest = false
	}

	fun redoEdit() {
		val next = redoStack.lastOrNull() ?: return
		undoStack = undoStack + value
		redoStack = redoStack.dropLast(1)
		value = next
		showSuggest = false
	}

	fun insertSuggestion(option: CompletionOption) {
		val insert = option.insert.ifEmpty { option.display }
		val cursor = value.selection.end.coerceIn(0, value.text.length)
		val before = value.text.substring(0, cursor)
		val start = before.indexOfLast { !(it.isLetterOrDigit() || it == '_') } + 1
		val next = value.text.substring(0, start) + insert + value.text.substring(cursor)
		pushHistory(value)
		value = TextFieldValue(next, TextRange((start + insert.length).coerceIn(0, next.length)))
		showSuggest = false
	}

	fun insertAtCursor(insert: String) {
		val sel = value.selection
		val start = minOf(sel.start, sel.end).coerceIn(0, value.text.length)
		val end = maxOf(sel.start, sel.end).coerceIn(0, value.text.length)
		val next = value.text.substring(0, start) + insert + value.text.substring(end)
		pushHistory(value)
		value = TextFieldValue(next, TextRange((start + insert.length).coerceIn(0, next.length)))
	}

	fun save() {
		bridge?.writeFile(res, value.text)
		if (res.endsWith(".gd")) {
			bridge?.send("check", res, mapOf("code" to value.text))
			lastChecked = value.text
		}
		original = value.text
	}

	fun handleChange(next: TextFieldValue) {
		val text = next.text
		val old = value.text
		val cursor = next.selection.end.coerceIn(0, text.length)
		// Auto-indentação: ao inserir uma quebra de linha copia a indentação anterior.
		if (text.length == old.length + 1 && cursor > 0 && text[cursor - 1] == '\n') {
			val before = text.substring(0, cursor)
			val prevLineEnd = cursor - 1
			val prevLineStart = before.lastIndexOf('\n', (prevLineEnd - 1).coerceAtLeast(0)) + 1
			val prevLine = before.substring(prevLineStart.coerceIn(0, prevLineEnd), prevLineEnd)
			var indent = prevLine.takeWhile { it == ' ' || it == '\t' }
			if (prevLine.trimEnd().endsWith(":")) indent += "\t"
			if (indent.isNotEmpty()) {
				val result = text.substring(0, cursor) + indent + text.substring(cursor)
				pushHistory(value)
				value = TextFieldValue(result, TextRange((cursor + indent.length).coerceIn(0, result.length)))
				return
			}
		}
		if (text != old) {
			pushHistory(value)
		}
		value = next
		// Autocomplete automático ao digitar palavras ou após um ponto.
		if (cursor > 0) {
			val typed = text[cursor - 1]
			if (typed == '.' || (typed.isLetterOrDigit() || typed == '_') && wordAt(text, cursor).length >= 1) {
				completionTrigger++
			}
		}
	}

	LaunchedEffect(res) { bridge?.readFile(res) }
	val loadedFile = bridge?.loadedFile
	val loadedVersion = bridge?.fileContentVersion ?: 0
	LaunchedEffect(loadedFile, loadedVersion, res) {
		if (loadedFile != null && loadedFile.path == res && !loaded && loadedVersion > readBaseline) {
			original = loadedFile.text
			value = TextFieldValue(loadedFile.text)
			undoStack = emptyList()
			redoStack = emptyList()
			loaded = true
		}
	}
	LaunchedEffect(value.text) {
		if (loaded && res.endsWith(".gd") && value.text != lastChecked) {
			delay(800)
			lastChecked = value.text
			bridge?.send("check", res, mapOf("code" to value.text))
		}
	}
	LaunchedEffect(completionTrigger) {
		if (completionTrigger > 0) {
			delay(280)
			requestCompletion()
		}
	}
	val version = bridge?.completionVersion ?: 0
	LaunchedEffect(version) {
		if (pendingSuggest) {
			val remote = bridge?.completionOptions.orEmpty()
			suggestions = if (remote.isNotEmpty()) remote else fallback
			pendingSuggest = false
			showSuggest = suggestions.isNotEmpty()
		}
	}

	BackHandler { if (value.text != original) confirmClose = true else onClose() }

	val issues = bridge?.issues?.get(res).orEmpty()
	val cursor = value.selection.end.coerceIn(0, value.text.length)
	val line = lineOf(value.text, cursor)
	val column = columnOf(value.text, cursor)

	Column(Modifier.fillMaxSize().background(GodotColors.background).safeDrawingPadding()) {
		Row(
			Modifier.fillMaxWidth().height(52.dp).background(GodotColors.base).padding(horizontal = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(2.dp),
		) {
			GIconButton("ArrowLeft", "Voltar", size = 38, iconSize = 17, onClick = {
				if (value.text != original) confirmClose = true else onClose()
			})
			Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
				GText(file.name, size = 14, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
				GText(res, color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
			if (issues.isNotEmpty()) {
				GIconButton("Error", "${issues.size} erros", size = 38, iconSize = 17, tint = GodotColors.danger, onClick = { showIssues = true })
			}
			GIconButton("UndoRedo", "Desfazer", size = 38, iconSize = 17, enabled = undoStack.isNotEmpty(), onClick = { undoEdit() })
			GIconButton("Redo", "Refazer", size = 38, iconSize = 17, enabled = redoStack.isNotEmpty(), onClick = { redoEdit() })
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
		EditorCodeArea(
			value = value,
			onValueChange = { handleChange(it) },
			onLayout = { textLayout = it },
			textLayout = textLayout,
			modifier = Modifier.weight(1f).fillMaxWidth(),
		)
		CodeToolsBar(
			onTab = { insertAtCursor("\t") },
			onInsert = { insertAtCursor(it) },
			onComplete = { requestCompletion() },
		)
		if (showSuggest) {
			GDivider()
			val word = currentWord()
			val filtered = if (word.isEmpty()) {
				suggestions
			} else {
				suggestions.filter {
					it.display.startsWith(word, ignoreCase = true) || it.insert.startsWith(word, ignoreCase = true)
				}
			}
			Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).background(GodotColors.surfaceLow)) {
				Row(
					Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GodotIcon("Search", Modifier.size(13.dp), 0.8f)
					GText(
						if (filtered.isEmpty()) "Sem sugestões para \"$word\"" else "Autocomplete da Godot · ${filtered.size}",
						Modifier.weight(1f),
						color = GodotColors.textDim,
						size = 10,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
					GIconButton("Close", "Fechar sugestões", size = 28, iconSize = 13, onClick = { showSuggest = false })
				}
				GDivider()
				if (filtered.isNotEmpty()) {
					LazyColumn(Modifier.fillMaxWidth()) {
						items(filtered) { option ->
							Row(
								Modifier.fillMaxWidth().gClickable { insertSuggestion(option) }
									.padding(horizontal = 12.dp, vertical = 7.dp),
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(10.dp),
							) {
								GodotIcon("Script", Modifier.size(13.dp), 0.7f)
								GText(
									option.display,
									Modifier.weight(1f),
									color = completionKindColor(option.kind),
									size = 12,
									family = FontFamily.Monospace,
									maxLines = 1,
									overflow = TextOverflow.Ellipsis,
								)
								val label = completionKindLabel(option.kind)
								if (label.isNotEmpty()) {
									GText(label, color = GodotColors.textDisabled, size = 9)
								}
							}
							GDivider()
						}
					}
				}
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
			GText("${value.text.count { it == '\n' } + 1} linhas", color = GodotColors.textDisabled, size = 11)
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
private fun EditorCodeArea(
	value: TextFieldValue,
	onValueChange: (TextFieldValue) -> Unit,
	onLayout: (TextLayoutResult) -> Unit,
	textLayout: TextLayoutResult?,
	modifier: Modifier = Modifier,
) {
	val density = LocalDensity.current
	val vScroll = rememberScrollState()
	val measurer = rememberTextMeasurer()
	val codeStyle = remember {
		TextStyle(
			color = GdColors.text,
			fontSize = 13.sp,
			fontFamily = FontFamily.Monospace,
			lineHeight = 19.sp,
		)
	}
	val numberStyle = remember {
		TextStyle(color = GodotColors.textDisabled, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
	}
	val contentHeight = textLayout?.size?.height ?: 0
	val contentHeightDp = if (contentHeight > 0) with(density) { contentHeight.toDp() } + 16.dp else 0.dp
	val fieldHeight = contentHeightDp.coerceAtLeast(320.dp)
	val gutterWidth = 46.dp

	LaunchedEffect(value.selection.start, value.selection.end, textLayout, vScroll.viewportSize) {
		val layout = textLayout ?: return@LaunchedEffect
		val viewport = vScroll.viewportSize
		if (viewport <= 0) return@LaunchedEffect
		val offset = value.selection.end.coerceIn(0, value.text.length)
		val lineIndex = layout.getLineForOffset(offset)
		val topPad = with(density) { 8.dp.toPx() }
		val lineTop = layout.getLineTop(lineIndex) + topPad
		val lineBottom = layout.getLineBottom(lineIndex) + topPad
		val current = vScroll.value.toFloat()
		val target = when {
			lineTop < current + 8f -> lineTop - 24f
			lineBottom > current + viewport - 8f -> lineBottom - viewport + 48f
			else -> null
		}
		if (target != null) {
			vScroll.animateScrollTo(target.toInt().coerceAtLeast(0))
		}
	}

	Row(modifier.verticalScroll(vScroll).background(Color(0xFF1B1B1B))) {
		Canvas(Modifier.width(gutterWidth).height(fieldHeight)) {
			val layout = textLayout ?: return@Canvas
			val layoutText = layout.layoutInput.text.text
			val topPad = 8.dp.toPx()
			for (i in 0 until layout.lineCount) {
				val start = layout.getLineStart(i)
				val isLogicalStart = i == 0 || (start > 0 && layoutText.getOrNull(start - 1) == '\n')
				if (!isLogicalStart) continue
				val lineNumber = layoutText.substring(0, start.coerceIn(0, layoutText.length)).count { it == '\n' } + 1
				val measured = measurer.measure(AnnotatedString(lineNumber.toString()), numberStyle)
				val lineTop = layout.getLineTop(i)
				val lineBottom = layout.getLineBottom(i)
				val y = lineTop + topPad + (lineBottom - lineTop - measured.size.height) / 2f
				val x = size.width - measured.size.width - 8.dp.toPx()
				drawText(measured, topLeft = Offset(x.coerceAtLeast(2.dp.toPx()), y))
			}
		}
		BasicTextField(
			value = value,
			onValueChange = onValueChange,
			modifier = Modifier.weight(1f).height(fieldHeight).padding(horizontal = 10.dp, vertical = 8.dp),
			textStyle = codeStyle,
			cursorBrush = SolidColor(GodotColors.accentBright),
			visualTransformation = remember { GdHighlightTransformation() },
			onTextLayout = onLayout,
			keyboardOptions = KeyboardOptions(
				autoCorrectEnabled = false,
				capitalization = KeyboardCapitalization.None,
				keyboardType = KeyboardType.Text,
				imeAction = ImeAction.Default,
			),
		)
	}
}

@Composable
private fun CodeToolsBar(onTab: () -> Unit, onInsert: (String) -> Unit, onComplete: () -> Unit) {
	Column {
		GDivider()
		Row(
			Modifier.fillMaxWidth().height(42.dp).background(GodotColors.surfaceLow)
				.horizontalScroll(rememberScrollState())
				.padding(horizontal = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(4.dp),
		) {
			GButton("Tab", icon = null, height = 32, selected = true, onClick = onTab)
			listOf("{", "}", "(", ")", "[", "]", ":", "=", "\"", "_").forEach { symbol ->
				GChip(symbol, selected = false, onClick = { onInsert(symbol) })
			}
			GIconButton("Search", "Autocompletar", size = 32, iconSize = 16, onClick = onComplete)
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
			GText("Scripts", Modifier.weight(1f), size = 14, weight = FontWeight.SemiBold)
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
