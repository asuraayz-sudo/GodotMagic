package org.godotengine.editor.mobile

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

/** Na tela de teste só o jogo aparece, com um botão discreto para voltar. */
fun installGameOverlay(view: ComposeView, onClose: () -> Unit) {
	view.setContent {
		MagicTheme {
			FilledTonalIconButton(onClick = onClose, modifier = Modifier.safeDrawingPadding().padding(8.dp).alpha(0.7f)) {
				Icon(Icons.Filled.Close, contentDescription = "Parar o jogo e voltar ao editor")
			}
		}
	}
}
