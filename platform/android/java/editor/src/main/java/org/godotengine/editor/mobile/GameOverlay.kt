package org.godotengine.editor.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

/** Durante o teste do jogo só a cena aparece, com um botão discreto para voltar. */
fun installGameOverlay(view: ComposeView, onClose: () -> Unit) {
	view.setContent {
		MagicTheme {
			Box(
				Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
				contentAlignment = Alignment.TopEnd,
			) {
				GButton("Parar", icon = "Stop", selected = true, height = 34, onClick = onClose)
			}
		}
	}
}
