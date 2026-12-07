package org.godotengine.editor.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

/** Durante o teste do jogo só a cena aparece, com botões para girar e voltar. */
fun installGameOverlay(
	view: ComposeView,
	onClose: () -> Unit,
	onToggleOrientation: () -> Boolean,
) {
	view.setContent {
		MagicTheme(showBackdrop = false) {
			var landscape by remember { mutableStateOf(true) }
			Box(
				Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
				contentAlignment = Alignment.TopEnd,
			) {
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					GButton(
						if (landscape) "Retrato" else "Paisagem",
						icon = "Rotate",
						height = 34,
						onClick = { landscape = onToggleOrientation() },
					)
					GButton("Parar", icon = "Stop", selected = true, height = 34, onClick = onClose)
				}
			}
		}
	}
}
