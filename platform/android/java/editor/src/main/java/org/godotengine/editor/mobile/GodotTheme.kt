package org.godotengine.editor.mobile

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Paleta do editor da Godot (tema escuro padrão). */
object GodotColors {
	val background = Color(0xFF1B1B1B)
	val base = Color(0xFF292929)
	val surface = Color(0xFF313131)
	val surfaceHi = Color(0xFF3B3B3B)
	val surfaceLow = Color(0xFF212121)
	val input = Color(0xFF232323)
	val border = Color(0xFF141414)
	val borderLight = Color(0xFF454545)
	val accent = Color(0xFF478CBF)
	val accentBright = Color(0xFF6FB3E0)
	val accentDim = Color(0x55478CBF)
	val selection = Color(0x66478CBF)
	val text = Color(0xFFD6D6D6)
	val textDim = Color(0xFF9A9A9A)
	val textDisabled = Color(0xFF676767)
	val danger = Color(0xFFE06C60)
	val warning = Color(0xFFD4C79E)
	val success = Color(0xFF73D680)
}

/** Ícones oficiais do tema da Godot, entregues pela engine como PNG. */
object GodotIconStore {
	private val images = mutableStateMapOf<String, ImageBitmap>()
	private val names = mutableStateMapOf<String, String>()

	fun putImage(key: String, image: ImageBitmap) {
		images[key] = image
	}

	fun putNames(map: Map<String, String>) {
		names.putAll(map)
	}

	fun image(name: String): ImageBitmap? = names[name]?.let { images[it] } ?: images[name]

	fun clear() {
		images.clear()
		names.clear()
	}
}

@Composable
fun MagicTheme(content: @Composable () -> Unit) {
	content()
}

@Composable
fun Modifier.gClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
	val interaction = remember { MutableInteractionSource() }
	return clickable(
		interactionSource = interaction,
		indication = null,
		enabled = enabled,
		onClick = onClick,
	)
}

@Composable
fun GText(
	text: String,
	modifier: Modifier = Modifier,
	color: Color = GodotColors.text,
	size: Int = 14,
	weight: FontWeight = FontWeight.Normal,
	family: FontFamily = FontFamily.SansSerif,
	maxLines: Int = Int.MAX_VALUE,
	overflow: TextOverflow = TextOverflow.Clip,
	lineHeight: Int = 0,
) {
	BasicText(
		text = text,
		modifier = modifier,
		style = TextStyle(
			color = color,
			fontSize = size.sp,
			fontWeight = weight,
			fontFamily = family,
			lineHeight = if (lineHeight > 0) lineHeight.sp else TextUnitDefault,
		),
		maxLines = maxLines,
		overflow = overflow,
	)
}

private val TextUnitDefault = androidx.compose.ui.unit.TextUnit.Unspecified

@Composable
fun GodotIcon(name: String, modifier: Modifier = Modifier, alpha: Float = 1f) {
	val image = GodotIconStore.image(name)
	if (image != null) {
		Image(
			bitmap = image,
			contentDescription = name,
			modifier = modifier.alpha(alpha),
		)
	} else {
		Canvas(modifier.alpha(alpha)) {
			val w = size.width
			val h = size.height
			val sw = 1.7f * density
			val c = GodotColors.textDisabled
			fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
				drawLine(c, Offset(w * x1, h * y1), Offset(w * x2, h * y2), sw, cap = StrokeCap.Round)
			}
			fun shape(vararg points: Pair<Float, Float>, close: Boolean = false, fill: Boolean = false) {
				val path = Path()
				points.forEachIndexed { index, (x, y) ->
					if (index == 0) path.moveTo(w * x, h * y) else path.lineTo(w * x, h * y)
				}
				if (close) path.close()
				drawPath(path, c, style = if (fill) Fill else Stroke(sw))
			}
			when (name) {
				"Add" -> { line(0.5f, 0.2f, 0.5f, 0.8f); line(0.2f, 0.5f, 0.8f, 0.5f) }
				"Remove" -> line(0.2f, 0.5f, 0.8f, 0.5f)
				"Close" -> { line(0.27f, 0.27f, 0.73f, 0.73f); line(0.73f, 0.27f, 0.27f, 0.73f) }
				"ArrowRight" -> { line(0.2f, 0.5f, 0.8f, 0.5f); line(0.56f, 0.28f, 0.8f, 0.5f); line(0.56f, 0.72f, 0.8f, 0.5f) }
				"ArrowLeft" -> { line(0.2f, 0.5f, 0.8f, 0.5f); line(0.44f, 0.28f, 0.2f, 0.5f); line(0.44f, 0.72f, 0.2f, 0.5f) }
				"ArrowUp" -> { line(0.5f, 0.2f, 0.5f, 0.8f); line(0.28f, 0.44f, 0.5f, 0.2f); line(0.72f, 0.44f, 0.5f, 0.2f) }
				"ArrowDown" -> { line(0.5f, 0.2f, 0.5f, 0.8f); line(0.28f, 0.56f, 0.5f, 0.8f); line(0.72f, 0.56f, 0.5f, 0.8f) }
				"Reload" -> {
					drawArc(c, 40f, 280f, false, Offset(w * 0.2f, h * 0.2f), Size(w * 0.6f, h * 0.6f), style = Stroke(sw))
					line(0.72f, 0.2f, 0.72f, 0.42f)
					line(0.72f, 0.2f, 0.5f, 0.2f)
				}
				"Folder" -> shape(0.12f to 0.34f, 0.12f to 0.22f, 0.4f to 0.22f, 0.48f to 0.32f, 0.88f to 0.32f, 0.88f to 0.8f, 0.12f to 0.8f, close = true)
				"File", "Script" -> {
					shape(0.24f to 0.12f, 0.62f to 0.12f, 0.78f to 0.3f, 0.78f to 0.88f, 0.24f to 0.88f, close = true)
					line(0.62f, 0.12f, 0.62f, 0.3f)
					line(0.62f, 0.3f, 0.78f, 0.3f)
				}
				"Warning" -> {
					shape(0.5f to 0.14f, 0.88f to 0.84f, 0.12f to 0.84f, close = true)
					line(0.5f, 0.36f, 0.5f, 0.6f)
					drawCircle(c, radius = sw * 0.9f, center = Offset(w * 0.5f, h * 0.72f))
				}
				"Lock" -> {
					drawArc(c, 180f, 180f, false, Offset(w * 0.3f, h * 0.16f), Size(w * 0.4f, h * 0.44f), style = Stroke(sw))
					drawRect(c, topLeft = Offset(w * 0.22f, h * 0.46f), size = Size(w * 0.56f, h * 0.4f), style = Stroke(sw))
				}
				"Search" -> {
					drawCircle(c, radius = w * 0.26f, center = Offset(w * 0.44f, h * 0.42f), style = Stroke(sw))
					line(0.63f, 0.61f, 0.84f, 0.82f)
				}
				"Play" -> shape(0.3f to 0.2f, 0.8f to 0.5f, 0.3f to 0.8f, close = true, fill = true)
				"Stop" -> drawRect(c, topLeft = Offset(w * 0.28f, h * 0.28f), size = Size(w * 0.44f, h * 0.44f))
				"Save" -> {
					shape(0.2f to 0.2f, 0.74f to 0.2f, 0.8f to 0.28f, 0.8f to 0.8f, 0.2f to 0.8f, close = true)
					line(0.34f, 0.2f, 0.34f, 0.42f)
					line(0.34f, 0.42f, 0.66f, 0.42f)
				}
				"MenuButton" -> { line(0.2f, 0.32f, 0.8f, 0.32f); line(0.2f, 0.5f, 0.8f, 0.5f); line(0.2f, 0.68f, 0.8f, 0.68f) }
				"GuiChecked" -> { line(0.2f, 0.52f, 0.42f, 0.74f); line(0.42f, 0.74f, 0.82f, 0.28f) }
				"Edit" -> {
					line(0.2f, 0.8f, 0.28f, 0.58f)
					line(0.28f, 0.58f, 0.7f, 0.16f)
					line(0.7f, 0.16f, 0.84f, 0.3f)
					line(0.84f, 0.3f, 0.42f, 0.72f)
					line(0.42f, 0.72f, 0.2f, 0.8f)
				}
				else -> drawRect(c, topLeft = Offset(w * 0.22f, h * 0.22f), size = Size(w * 0.56f, h * 0.56f), style = Stroke(sw))
			}
		}
	}
}

@Composable
fun GIconButton(
	name: String,
	contentDescription: String = name,
	modifier: Modifier = Modifier,
	size: Int = 40,
	iconSize: Int = 20,
	enabled: Boolean = true,
	selected: Boolean = false,
	tint: Color = Color.Unspecified,
	onClick: () -> Unit,
) {
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val background = when {
		selected -> GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> Color.Transparent
	}
	Box(
		modifier = modifier
			.size(size.dp)
			.clip(RoundedCornerShape(2.dp))
			.background(background)
			.clickable(
				interactionSource = interaction,
				indication = null,
				enabled = enabled,
				onClick = onClick,
			),
		contentAlignment = Alignment.Center,
	) {
		if (tint == Color.Unspecified) {
			GodotIcon(name, Modifier.size(iconSize.dp), if (enabled) 1f else 0.35f)
		} else {
			val image = GodotIconStore.image(name)
			if (image != null) {
				Image(
					bitmap = image,
					contentDescription = contentDescription,
					modifier = Modifier.size(iconSize.dp).alpha(if (enabled) 1f else 0.35f),
					colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint),
				)
			} else {
				GodotIcon(name, Modifier.size(iconSize.dp), if (enabled) 1f else 0.35f)
			}
		}
	}
}

@Composable
fun GButton(
	text: String,
	modifier: Modifier = Modifier,
	icon: String? = null,
	enabled: Boolean = true,
	selected: Boolean = false,
	danger: Boolean = false,
	height: Int = 36,
	onClick: () -> Unit,
) {
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val background = when {
		!enabled -> GodotColors.surfaceLow
		selected -> GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> GodotColors.surface
	}
	val borderColor = when {
		danger -> GodotColors.danger.copy(alpha = 0.7f)
		selected -> GodotColors.accent
		else -> GodotColors.borderLight
	}
	Row(
		modifier = modifier
			.height(height.dp)
			.clip(RoundedCornerShape(2.dp))
			.background(background)
			.border(1.dp, borderColor, RoundedCornerShape(2.dp))
			.clickable(
				interactionSource = interaction,
				indication = null,
				enabled = enabled,
				onClick = onClick,
			)
			.padding(horizontal = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		if (icon != null) {
			GodotIcon(icon, Modifier.size(16.dp), if (enabled) 1f else 0.35f)
		}
		GText(
			text = text,
			color = if (!enabled) GodotColors.textDisabled else if (danger) GodotColors.danger else GodotColors.text,
			size = 13,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
		)
	}
}

@Composable
fun GChip(
	text: String,
	selected: Boolean,
	modifier: Modifier = Modifier,
	icon: String? = null,
	enabled: Boolean = true,
	onClick: () -> Unit,
) {
	val interaction = remember { MutableInteractionSource() }
	val pressed by interaction.collectIsPressedAsState()
	val background = when {
		!enabled -> GodotColors.surfaceLow
		selected -> GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> Color.Transparent
	}
	Row(
		modifier = modifier
			.height(32.dp)
			.clip(RoundedCornerShape(2.dp))
			.background(background)
			.border(1.dp, if (selected) GodotColors.accent else GodotColors.borderLight, RoundedCornerShape(2.dp))
			.clickable(
				interactionSource = interaction,
				indication = null,
				enabled = enabled,
				onClick = onClick,
			)
			.padding(horizontal = 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		if (icon != null) {
			GodotIcon(icon, Modifier.size(15.dp), if (enabled) 1f else 0.35f)
		}
		GText(
			text = text,
			color = when {
				!enabled -> GodotColors.textDisabled
				selected -> GodotColors.text
				else -> GodotColors.textDim
			},
			size = 12,
			maxLines = 1,
		)
	}
}

@Composable
fun GDivider(modifier: Modifier = Modifier, vertical: Boolean = false) {
	if (vertical) {
		Box(modifier.width(1.dp).background(GodotColors.border))
	} else {
		Box(modifier.fillMaxWidth().height(1.dp).background(GodotColors.border))
	}
}

@Composable
fun GTextField(
	value: String,
	onValueChange: (String) -> Unit,
	modifier: Modifier = Modifier,
	placeholder: String = "",
	singleLine: Boolean = true,
	enabled: Boolean = true,
	keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
	textStyle: TextStyle = TextStyle(fontSize = 14.sp, color = GodotColors.text, fontFamily = FontFamily.SansSerif),
	trailing: (@Composable () -> Unit)? = null,
	onDone: (() -> Unit)? = null,
) {
	BasicTextField(
		value = value,
		onValueChange = onValueChange,
		modifier = modifier,
		enabled = enabled,
		singleLine = singleLine,
		textStyle = textStyle,
		cursorBrush = SolidColor(GodotColors.accentBright),
		keyboardOptions = KeyboardOptions(
			autoCorrectEnabled = false,
			capitalization = KeyboardCapitalization.None,
			keyboardType = keyboardType,
			imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
		),
		keyboardActions = androidx.compose.foundation.text.KeyboardActions(
			onDone = { onDone?.invoke() },
		),
		decorationBox = { inner ->
			Row(
				Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(2.dp))
					.background(GodotColors.input)
					.border(1.dp, GodotColors.border, RoundedCornerShape(2.dp))
					.padding(horizontal = 10.dp, vertical = 9.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Box(Modifier.weight(1f)) {
					if (value.isEmpty() && placeholder.isNotEmpty()) {
						GText(placeholder, color = GodotColors.textDisabled, size = 14)
					}
					inner()
				}
				if (trailing != null) {
					Spacer(Modifier.width(6.dp))
					trailing()
				}
			}
		},
	)
}

@Composable
fun GCheckbox(checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
	Box(
		modifier = modifier
			.size(24.dp)
			.clip(RoundedCornerShape(2.dp))
			.background(if (checked) GodotColors.accentDim else GodotColors.input)
			.border(1.dp, if (checked) GodotColors.accent else GodotColors.borderLight, RoundedCornerShape(2.dp))
			.clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) {
				onChange(!checked)
			},
		contentAlignment = Alignment.Center,
	) {
		if (checked) {
			Canvas(Modifier.size(16.dp)) {
				val w = size.width
				val h = size.height
				drawLine(
					color = GodotColors.accentBright,
					start = Offset(w * 0.15f, h * 0.55f),
					end = Offset(w * 0.42f, h * 0.82f),
					strokeWidth = 2.2f * density,
					cap = StrokeCap.Round,
				)
				drawLine(
					color = GodotColors.accentBright,
					start = Offset(w * 0.42f, h * 0.82f),
					end = Offset(w * 0.88f, h * 0.2f),
					strokeWidth = 2.2f * density,
					cap = StrokeCap.Round,
				)
			}
		}
	}
}

@Composable
fun GLoading(text: String) {
	val transition = rememberInfiniteTransition(label = "loading")
	val alpha by transition.animateFloat(
		initialValue = 0.35f,
		targetValue = 1f,
		animationSpec = infiniteRepeatable(animation = tween(850), repeatMode = RepeatMode.Reverse),
		label = "loading-alpha",
	)
	Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
		Image(
			painter = androidx.compose.ui.res.painterResource(org.godotengine.godot.R.drawable.splash_icon),
			contentDescription = null,
			modifier = Modifier.size(52.dp).alpha(alpha),
		)
		Spacer(Modifier.height(14.dp))
		GText(text, color = GodotColors.textDim, size = 12)
	}
}

@Composable
fun GDialog(
	title: String,
	onDismiss: () -> Unit,
	modifier: Modifier = Modifier,
	content: @Composable ColumnScope.() -> Unit,
) {
	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Column(
			modifier = modifier
				.fillMaxWidth(0.94f)
				.heightIn(max = 640.dp)
				.clip(RoundedCornerShape(3.dp))
				.background(GodotColors.base)
				.border(1.dp, GodotColors.borderLight, RoundedCornerShape(3.dp)),
		) {
			Row(
				Modifier.fillMaxWidth().height(44.dp).background(GodotColors.surfaceLow).padding(horizontal = 12.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				GText(title, Modifier.weight(1f), size = 14, weight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
				GIconButton("Close", "Fechar", size = 34, iconSize = 16, onClick = onDismiss)
			}
			GDivider()
			Column(Modifier.padding(12.dp), content = content)
		}
	}
}
