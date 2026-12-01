package org.godotengine.editor.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(title) },
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
				OutlinedTextField(text, { text = it }, label = { Text(label) }, singleLine = true)
				extra()
				if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
			}
		},
		confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("OK") } },
		dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
	)
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(title) },
		text = { Text(message) },
		confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
		dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
	)
}
