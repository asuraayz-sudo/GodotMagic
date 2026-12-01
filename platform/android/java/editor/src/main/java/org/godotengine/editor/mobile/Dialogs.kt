package org.godotengine.editor.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
