package org.godotengine.editor.mobile

import android.widget.FrameLayout
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.delay
import org.godotengine.editor.BaseGodotEditor
import org.godotengine.editor.R

object MobileUi {
	/** Monta a interface Compose por cima do editor. */
	fun installEditor(activity: BaseGodotEditor, bridge: () -> MobileBridge?, isProject: () -> Boolean) {
		val view = activity.findViewById<ComposeView>(R.id.godot_magic_ui) ?: return
		view.setContent {
			var activeBridge by remember { mutableStateOf(bridge()) }
			LaunchedEffect(Unit) {
				while (activeBridge == null) {
					delay(120)
					activeBridge = bridge()
				}
			}
			MagicTheme {
				if (isProject()) {
					EditorScreen(activity, activeBridge) { placeViewport(activity, it) }
				} else {
					ProjectsScreen(activity, activeBridge)
				}
			}
		}
	}

	/** Recorta a superfície real da engine na área reservada pelo layout. */
	private fun placeViewport(activity: BaseGodotEditor, bounds: IntRect) {
		if (bounds.width <= 0 || bounds.height <= 0) return
		val container = activity.findViewById<FrameLayout>(R.id.godot_fragment_container) ?: return
		val params = container.layoutParams as android.view.ViewGroup.MarginLayoutParams
		if (params.width == bounds.width && params.height == bounds.height &&
			params.leftMargin == bounds.left && params.topMargin == bounds.top
		) return
		params.width = bounds.width
		params.height = bounds.height
		params.leftMargin = bounds.left
		params.topMargin = bounds.top
		container.layoutParams = params
	}

	/** Oculta a superfície da engine quando o editor 2D em Compose está ativo. */
	fun setEngineViewportVisible(activity: BaseGodotEditor, visible: Boolean) {
		val container = activity.findViewById<FrameLayout>(R.id.godot_fragment_container) ?: return
		val target = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
		if (container.visibility != target) {
			container.visibility = target
		}
	}
}
