package org.godotengine.editor.mobile

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Preferência persistida da interface moderna. */
object ModernUi {
	private const val PREFS = "godot_magic_ui"
	private const val KEY_MODERN = "modern_ui"
	private var loaded = false

	fun load(context: Context) {
		if (loaded) return
		val enabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
			.getBoolean(KEY_MODERN, false)
		GodotColors.setModern(enabled)
		loaded = true
	}

	fun setEnabled(context: Context, enabled: Boolean) {
		context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
			.edit()
			.putBoolean(KEY_MODERN, enabled)
			.apply()
		GodotColors.setModern(enabled)
		loaded = true
	}
}

/** Fundo do tema moderno: preto profundo, brilho suave e grade de pontos. */
@Composable
fun ModernBackdrop(modifier: Modifier = Modifier) {
	Canvas(modifier.fillMaxSize()) {
		val w = size.width
		val h = size.height
		drawRect(
			Brush.radialGradient(
				colors = listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF), Color.Transparent),
				center = Offset(w * 0.82f, h * 0.02f),
				radius = w * 1.2f,
			),
		)
		drawRect(
			Brush.radialGradient(
				colors = listOf(Color(0x12FFFFFF), Color.Transparent),
				center = Offset(w * 0.08f, h * 0.72f),
				radius = w * 1.0f,
			),
		)
		val step = 22.dp.toPx()
		val dot = 0.9.dp.toPx()
		var y = step * 0.5f
		while (y < h) {
			var x = step * 0.5f
			while (x < w) {
				drawCircle(Color(0x16FFFFFF), dot, Offset(x, y))
				x += step
			}
			y += step
		}
	}
}
