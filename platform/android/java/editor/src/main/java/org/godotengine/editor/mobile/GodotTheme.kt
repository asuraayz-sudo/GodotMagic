@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package org.godotengine.editor.mobile

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.godotengine.editor.R

private data class GodotPalette(
	val background: Color,
	val base: Color,
	val surface: Color,
	val surfaceHi: Color,
	val surfaceLow: Color,
	val input: Color,
	val border: Color,
	val borderLight: Color,
	val accent: Color,
	val accentBright: Color,
	val accentDim: Color,
	val selection: Color,
	val text: Color,
	val textDim: Color,
	val textDisabled: Color,
	val danger: Color,
	val warning: Color,
	val success: Color,
)

private val ClassicPalette = GodotPalette(
	background = Color(0xFF1B1B1B),
	base = Color(0xFF292929),
	surface = Color(0xFF313131),
	surfaceHi = Color(0xFF3B3B3B),
	surfaceLow = Color(0xFF212121),
	input = Color(0xFF232323),
	border = Color(0xFF141414),
	borderLight = Color(0xFF454545),
	accent = Color(0xFF478CBF),
	accentBright = Color(0xFF6FB3E0),
	accentDim = Color(0x55478CBF),
	selection = Color(0x66478CBF),
	text = Color(0xFFD6D6D6),
	textDim = Color(0xFF9A9A9A),
	textDisabled = Color(0xFF676767),
	danger = Color(0xFFE06C60),
	warning = Color(0xFFD4C79E),
	success = Color(0xFF73D680),
)

private val ModernPalette = GodotPalette(
	background = Color(0xFF000000),
	base = Color(0xFF111113),
	surface = Color(0xFF1C1C1E),
	surfaceHi = Color(0xFF2C2C2E),
	surfaceLow = Color(0xFF0A0A0B),
	input = Color(0xFF1C1C1E),
	border = Color(0xFF2A2A2C),
	borderLight = Color(0xFF3A3A3C),
	accent = Color(0xFFFFFFFF),
	accentBright = Color(0xFFFFFFFF),
	accentDim = Color(0x1FFFFFFF),
	selection = Color(0x2EFFFFFF),
	text = Color(0xFFFFFFFF),
	textDim = Color(0xFF8E8E93),
	textDisabled = Color(0xFF5A5A5E),
	danger = Color(0xFFF2F2F7),
	warning = Color(0xFFD1D1D6),
	success = Color(0xFFEDEDF0),
)

/** Paleta do editor. Alterna entre o tema clássico e o tema moderno em tempo real. */
object GodotColors {
	private var palette by mutableStateOf(ClassicPalette)

	val isModern: Boolean get() = palette === ModernPalette

	val background: Color get() = palette.background
	val base: Color get() = palette.base
	val surface: Color get() = palette.surface
	val surfaceHi: Color get() = palette.surfaceHi
	val surfaceLow: Color get() = palette.surfaceLow
	val input: Color get() = palette.input
	val border: Color get() = palette.border
	val borderLight: Color get() = palette.borderLight
	val accent: Color get() = palette.accent
	val accentBright: Color get() = palette.accentBright
	val accentDim: Color get() = palette.accentDim
	val selection: Color get() = palette.selection
	val text: Color get() = palette.text
	val textDim: Color get() = palette.textDim
	val textDisabled: Color get() = palette.textDisabled
	val danger: Color get() = palette.danger
	val warning: Color get() = palette.warning
	val success: Color get() = palette.success

	internal fun setModern(enabled: Boolean) {
		palette = if (enabled) ModernPalette else ClassicPalette
	}
}

val GodotCornerSmall: RoundedCornerShape
	get() = RoundedCornerShape(if (GodotColors.isModern) 18.dp else 2.dp)

val GodotCornerMedium: RoundedCornerShape
	get() = RoundedCornerShape(if (GodotColors.isModern) 28.dp else 2.dp)

val GodotCornerLarge: RoundedCornerShape
	get() = RoundedCornerShape(if (GodotColors.isModern) 32.dp else 3.dp)

private val ModernSans: FontFamily = if (android.os.Build.VERSION.SDK_INT >= 26) {
	FontFamily(
		Font(R.font.inter_variable, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
		Font(R.font.inter_variable, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
		Font(R.font.inter_variable, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
		Font(R.font.inter_variable, weight = FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
		Font(R.font.inter_variable, weight = FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
	)
} else {
	FontFamily.SansSerif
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
fun MagicTheme(showBackdrop: Boolean = true, content: @Composable () -> Unit) {
	if (!showBackdrop) {
		content()
		return
	}
	Box(Modifier.fillMaxSize().background(GodotColors.background)) {
		ModernBackdrop(Modifier.fillMaxSize().alpha(if (GodotColors.isModern) 1f else 0f))
		content()
	}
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
	family: FontFamily = if (GodotColors.isModern) ModernSans else FontFamily.SansSerif,
	maxLines: Int = Int.MAX_VALUE,
	overflow: TextOverflow = TextOverflow.Clip,
	lineHeight: Int = 0,
	letterSpacing: TextUnit = TextUnit.Unspecified,
	textAlign: TextAlign = TextAlign.Start,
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
			letterSpacing = letterSpacing,
			textAlign = textAlign,
		),
		maxLines = maxLines,
		overflow = overflow,
	)
}

@Composable
fun GLabel(
	text: String,
	modifier: Modifier = Modifier,
	color: Color = GodotColors.textDim,
	maxLines: Int = 1,
	overflow: TextOverflow = TextOverflow.Ellipsis,
) {
	GText(
		text = text.uppercase(),
		modifier = modifier,
		color = color,
		size = 10,
		weight = FontWeight.Medium,
		family = FontFamily.Monospace,
		maxLines = maxLines,
		overflow = overflow,
		letterSpacing = 1.6.sp,
	)
}

private val TextUnitDefault = androidx.compose.ui.unit.TextUnit.Unspecified

@Composable
fun GodotIcon(name: String, modifier: Modifier = Modifier, alpha: Float = 1f, tint: Color = Color.Unspecified) {
	val image = GodotIconStore.image(name)
	val effectiveTint = if (tint == Color.Unspecified && GodotColors.isModern) GodotColors.text else tint
	if (image != null) {
		Image(
			bitmap = image,
			contentDescription = name,
			modifier = modifier.alpha(alpha),
			colorFilter = effectiveTint.takeIf { it != Color.Unspecified }?.let { ColorFilter.tint(it) },
		)
	} else {
		Canvas(modifier.alpha(alpha)) {
			val w = size.width
			val h = size.height
			val sw = 1.7f * density
			val c = if (effectiveTint != Color.Unspecified) effectiveTint else GodotColors.textDisabled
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
	val modern = GodotColors.isModern
	val background = when {
		selected -> if (modern) GodotColors.accent else GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> if (modern && size >= 36) GodotColors.surfaceHi else Color.Transparent
	}
	val iconTint = when {
		tint != Color.Unspecified -> tint
		selected && modern -> Color.Black
		else -> Color.Unspecified
	}
	Box(
		modifier = modifier
			.size(size.dp)
			.clip(if (modern) CircleShape else RoundedCornerShape(2.dp))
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
			GodotIcon(name, Modifier.size(iconSize.dp), if (enabled) 1f else 0.35f, iconTint)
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
				GodotIcon(name, Modifier.size(iconSize.dp), if (enabled) 1f else 0.35f, iconTint)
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
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(999.dp) else RoundedCornerShape(2.dp)
	val background = when {
		!enabled -> GodotColors.surfaceLow
		selected -> if (modern) GodotColors.accent else GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> if (modern) GodotColors.surface else GodotColors.surface
	}
	val borderColor = when {
		!enabled -> Color.Transparent
		danger -> if (modern) Color.Transparent else GodotColors.danger.copy(alpha = 0.7f)
		selected -> GodotColors.accent
		modern -> Color.Transparent
		else -> GodotColors.borderLight
	}
	val fg = when {
		!enabled -> GodotColors.textDisabled
		selected && modern -> Color.Black
		danger && !modern -> GodotColors.danger
		else -> GodotColors.text
	}
	Row(
		modifier = modifier
			.height((if (modern) maxOf(height, 44) else height).dp)
			.clip(shape)
			.background(background)
			.border(1.dp, borderColor, shape)
			.clickable(
				interactionSource = interaction,
				indication = null,
				enabled = enabled,
				onClick = onClick,
			)
			.padding(horizontal = if (modern) 18.dp else 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(7.dp),
	) {
		if (icon != null) {
			GodotIcon(
				icon,
				Modifier.size(16.dp),
				if (enabled) 1f else 0.35f,
				if (modern && selected) Color.Black else Color.Unspecified,
			)
		}
		GText(
			text = text,
			color = fg,
			size = 13,
			weight = if (modern) FontWeight.Medium else FontWeight.Normal,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			letterSpacing = if (modern) 0.2.sp else TextUnit.Unspecified,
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
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(999.dp) else RoundedCornerShape(2.dp)
	val background = when {
		!enabled -> GodotColors.surfaceLow
		selected -> if (modern) GodotColors.accent else GodotColors.accentDim
		pressed -> GodotColors.surfaceHi
		else -> if (modern) GodotColors.surfaceHi else Color.Transparent
	}
	Row(
		modifier = modifier
			.height(if (modern) 36.dp else 32.dp)
			.clip(shape)
			.background(background)
			.border(
				1.dp,
				when {
					selected && modern -> GodotColors.accent
					modern -> Color.Transparent
					selected -> GodotColors.accent
					else -> GodotColors.borderLight
				},
				shape,
			)
			.clickable(
				interactionSource = interaction,
				indication = null,
				enabled = enabled,
				onClick = onClick,
			)
			.padding(horizontal = if (modern) 15.dp else 10.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		if (icon != null) {
			GodotIcon(
				icon,
				Modifier.size(15.dp),
				if (enabled) 1f else 0.35f,
				if (modern && selected) Color.Black else Color.Unspecified,
			)
		}
		GText(
			text = text,
			color = when {
				!enabled -> GodotColors.textDisabled
				selected && modern -> Color.Black
				selected -> GodotColors.text
				else -> GodotColors.textDim
			},
			size = 12,
			weight = if (modern) FontWeight.Medium else FontWeight.Normal,
			maxLines = 1,
			letterSpacing = if (modern) 0.3.sp else TextUnit.Unspecified,
		)
	}
}

@Composable
fun GDivider(modifier: Modifier = Modifier, vertical: Boolean = false) {
	val color = if (GodotColors.isModern) GodotColors.borderLight.copy(alpha = 0.55f) else GodotColors.border
	if (vertical) {
		Box(modifier.width(1.dp).background(color))
	} else {
		Box(modifier.fillMaxWidth().height(1.dp).background(color))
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
	textStyle: TextStyle = TextStyle(fontSize = 14.sp, color = GodotColors.text, fontFamily = if (GodotColors.isModern) ModernSans else FontFamily.SansSerif),
	trailing: (@Composable () -> Unit)? = null,
	onDone: (() -> Unit)? = null,
) {
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(26.dp) else RoundedCornerShape(2.dp)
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
					.clip(shape)
					.background(if (modern) GodotColors.surface else GodotColors.input)
					.border(1.dp, if (modern) Color.Transparent else GodotColors.border, shape)
					.padding(horizontal = if (modern) 18.dp else 10.dp, vertical = if (modern) 15.dp else 9.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Box(Modifier.weight(1f)) {
					if (value.isEmpty() && placeholder.isNotEmpty()) {
						GText(placeholder, color = GodotColors.textDim, size = if (modern) 15 else 14)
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
	if (GodotColors.isModern) {
		val thumbX by animateDpAsState(if (checked) 26.dp else 4.dp, tween(180), label = "switch-thumb")
		val track by animateColorAsState(
			if (checked) Color(0xFF5A5A5E) else Color(0xFF3A3A3C),
			tween(180),
			label = "switch-track",
		)
		Box(
			modifier = modifier
				.size(width = 56.dp, height = 32.dp)
				.clip(CircleShape)
				.background(track)
				.clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) {
					onChange(!checked)
				},
		) {
			Box(
				Modifier
					.align(Alignment.CenterStart)
					.offset(x = thumbX)
					.size(26.dp)
					.clip(CircleShape)
					.background(Color.White),
			)
		}
	} else {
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
	val modern = GodotColors.isModern
	val shape = if (modern) RoundedCornerShape(28.dp) else RoundedCornerShape(3.dp)
	Dialog(
		onDismissRequest = onDismiss,
		properties = DialogProperties(usePlatformDefaultWidth = false),
	) {
		Column(
			modifier = modifier
				.fillMaxWidth(if (modern) 0.92f else 0.94f)
				.heightIn(max = 680.dp)
				.clip(shape)
				.background(if (modern) GodotColors.surface else GodotColors.base)
				.border(1.dp, if (modern) GodotColors.borderLight.copy(alpha = 0.7f) else GodotColors.borderLight, shape),
		) {
			Row(
				Modifier
					.fillMaxWidth()
					.height(if (modern) 66.dp else 44.dp)
					.background(if (modern) GodotColors.surface else GodotColors.surfaceLow)
					.padding(horizontal = if (modern) 20.dp else 12.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				GText(
					title,
					Modifier.weight(1f),
					size = if (modern) 20 else 14,
					weight = if (modern) FontWeight.Black else FontWeight.SemiBold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					letterSpacing = if (modern) (-0.4).sp else TextUnit.Unspecified,
				)
				GIconButton("Close", "Fechar", size = if (modern) 40 else 34, iconSize = 16, onClick = onDismiss)
			}
			if (!modern) {
				GDivider()
			}
			Column(Modifier.padding(if (modern) 20.dp else 12.dp), content = content)
		}
	}
}
