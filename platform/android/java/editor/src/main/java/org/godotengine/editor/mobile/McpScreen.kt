package org.godotengine.editor.mobile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun McpScreen(server: McpServer, onClose: () -> Unit) {
	val context = LocalContext.current
	var portText by remember { mutableStateOf(server.port.toString()) }

	Column(Modifier.fillMaxSize().background(GodotColors.background).safeDrawingPadding()) {
		Row(
			Modifier.fillMaxWidth().height(52.dp).background(GodotColors.base).padding(horizontal = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(4.dp),
		) {
			GIconButton("ArrowLeft", "Voltar", size = 38, iconSize = 17, onClick = onClose)
			Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
				GText("MCP local", size = 14, weight = FontWeight.SemiBold, maxLines = 1)
				GText("Servidor de ferramentas do GodotMagic", color = GodotColors.textDim, size = 10, maxLines = 1)
			}
			GChip(if (server.running) "Ativo" else "Parado", selected = server.running, onClick = {})
		}
		GDivider()
		LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
			item {
				Column(Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
					GText("Conexão", size = 13, weight = FontWeight.SemiBold)
					GText(
						"O servidor fala JSON-RPC 2.0 (MCP) via HTTP e escuta apenas no próprio aparelho (127.0.0.1). " +
							"Use o endpoint abaixo em um cliente MCP local ou agente de IA.",
						color = GodotColors.textDim,
						size = 11,
					)
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GTextField(
							value = portText,
							onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
							enabled = !server.running,
							keyboardType = KeyboardType.Number,
							placeholder = "Porta",
							modifier = Modifier.weight(1f),
						)
						if (server.running) {
							GButton("Parar", icon = "Stop", danger = true, onClick = { server.stop() })
						} else {
							GButton("Iniciar", icon = "Play", selected = true, onClick = {
								val requested = portText.toIntOrNull() ?: 8765
								server.start(requested)
								portText = server.port.toString()
							})
						}
					}
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						GText(
							server.endpoint,
							Modifier.weight(1f),
							color = if (server.running) GodotColors.accentBright else GodotColors.textDisabled,
							size = 12,
							family = FontFamily.Monospace,
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
						GIconButton("Copy", "Copiar endpoint", size = 34, iconSize = 16, onClick = {
							val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
							clipboard?.setPrimaryClip(ClipData.newPlainText("GodotMagic MCP", server.endpoint))
							Toast.makeText(context, "Endpoint copiado", Toast.LENGTH_SHORT).show()
						})
					}
					GText(
						if (server.running) "Aguardando conexões · ${server.requestCount} requisição(ões)" else "Servidor parado. Toque em Iniciar para subir na porta informada.",
						color = if (server.running) GodotColors.success else GodotColors.textDim,
						size = 10,
					)
				}
				Spacer(Modifier.height(12.dp))
			}
			item {
				Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
					GodotIcon("Tools", Modifier.size(16.dp))
					Spacer(Modifier.size(6.dp))
					GText("Ferramentas (${server.tools.size})", Modifier.weight(1f), size = 13, weight = FontWeight.SemiBold)
				}
			}
			items(server.tools, key = { it.name }) { tool ->
				Column(Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 10.dp, vertical = 8.dp)) {
					GText(tool.name, color = GodotColors.accentBright, size = 12, family = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
					GText(tool.description, color = GodotColors.textDim, size = 10, maxLines = 3, overflow = TextOverflow.Ellipsis)
				}
				GDivider()
			}
			item {
				Spacer(Modifier.height(12.dp))
				Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
					GodotIcon("Output", Modifier.size(16.dp))
					Spacer(Modifier.size(6.dp))
					GText("Atividade", Modifier.weight(1f), size = 13, weight = FontWeight.SemiBold)
					GIconButton("Close", "Limpar registro", size = 30, iconSize = 14, onClick = { server.clearLogs() })
				}
			}
			if (server.logs.isEmpty()) {
				item {
					GText("Nenhuma atividade registrada.", color = GodotColors.textDim, size = 11, modifier = Modifier.padding(8.dp))
				}
			} else {
				items(server.logs) { line ->
					GText(line, color = GodotColors.textDim, size = 10, family = FontFamily.Monospace, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
				}
			}
		}
	}
}
