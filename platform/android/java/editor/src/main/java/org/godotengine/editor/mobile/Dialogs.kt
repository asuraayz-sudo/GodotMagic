package org.godotengine.editor.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun TextDialog(
	title: String,
	label: String,
	initial: String = "",
	error: String = "",
	extra: @Composable () -> Unit = {},
	onDismiss: () -> Unit,
	onConfirm: (String) -> Unit,
) {
	var text by remember { mutableStateOf(initial) }
	GDialog(title = title, onDismiss = onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GTextField(
				value = text,
				onValueChange = { text = it },
				placeholder = label,
				modifier = Modifier.fillMaxWidth(),
				onDone = { if (text.isNotBlank()) onConfirm(text) },
			)
			extra()
			if (error.isNotEmpty()) {
				GText(error, color = GodotColors.danger, size = 12)
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton("OK", enabled = text.isNotBlank(), selected = true, onClick = { onConfirm(text) })
			}
		}
	}
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
	GDialog(title = title, onDismiss = onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
			GText(message, color = GodotColors.textDim, size = 13)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(confirm, danger = true, onClick = onConfirm)
			}
		}
	}
}

@Composable
fun RuntimeErrorDialog(message: String, onDismiss: () -> Unit) {
	val context = LocalContext.current
	GDialog("Erro no jogo", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GText(
				"O teste foi encerrado por causa de um erro no jogo.",
				color = GodotColors.textDim,
				size = 12,
			)
			Box(
				Modifier
					.fillMaxWidth()
					.heightIn(max = 360.dp)
					.background(GodotColors.input)
					.padding(10.dp),
			) {
				Column(Modifier.verticalScroll(rememberScrollState())) {
					GText(message, size = 11, family = FontFamily.Monospace)
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Copiar tudo", icon = "Copy", onClick = {
					val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
					clipboard?.setPrimaryClip(ClipData.newPlainText("Erro do jogo", message))
					Toast.makeText(context, "Erro copiado", Toast.LENGTH_SHORT).show()
				})
				GButton("Fechar", selected = true, onClick = onDismiss)
			}
		}
	}
}
