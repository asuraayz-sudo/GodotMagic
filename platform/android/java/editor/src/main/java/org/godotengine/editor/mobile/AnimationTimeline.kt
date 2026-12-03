package org.godotengine.editor.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

private val animationPlayhead = Color(0xFFFF5C5C)
private val animationTrackLabelWidth = 150.dp
private val animationTrackHeight = 38.dp

@Composable
fun AnimationDockPanel(dock: DockItem, bridge: MobileBridge?, onClose: () -> Unit) {
	LaunchedEffect(bridge) { bridge?.requestAnimation() }
	LaunchedEffect(bridge?.state?.selected) { bridge?.requestAnimation() }

	val nodes = bridge?.animationNodes.orEmpty()
	var selectedNodeId by remember { mutableStateOf<String?>(null) }
	var selectedAnimation by remember { mutableStateOf<String?>(null) }
	var showCreate by remember { mutableStateOf(false) }
	var showDelete by remember { mutableStateOf(false) }
	var editingLength by remember { mutableStateOf(false) }
	var addingTrack by remember { mutableStateOf(false) }
	val selectedNode = nodes.firstOrNull { it.id == selectedNodeId } ?: nodes.firstOrNull()
	val animations = selectedNode?.animations.orEmpty()
	val editorState = bridge?.state
	val editorNode = editorState?.nodes?.firstOrNull { it.id == editorState.selected }

	LaunchedEffect(nodes) {
		if (selectedNodeId == null || nodes.none { it.id == selectedNodeId }) {
			selectedNodeId = nodes.firstOrNull()?.id
		}
	}
	LaunchedEffect(selectedNode?.id, selectedNode?.current, animations) {
		val node = selectedNode ?: return@LaunchedEffect
		val names = node.animations.map { it.name }
		if (selectedAnimation == null || selectedAnimation !in names) {
			selectedAnimation = node.current.takeIf { it in names } ?: names.firstOrNull()
		}
	}
	LaunchedEffect(selectedNode?.id, selectedAnimation) {
		val node = selectedNode
		val animation = selectedAnimation
		if (node != null && animation != null) {
			bridge?.requestAnimationDetail(node.id, animation)
		}
	}

	val detail = bridge?.animationDetail?.takeIf {
		it.nodeId == selectedNode?.id && it.animation == selectedAnimation
	}
	val playback = bridge?.animationPlayback?.takeIf {
		it.nodeId == selectedNode?.id && (selectedAnimation == null || it.current == selectedAnimation)
	}
	val playing = playback?.playing ?: detail?.playing ?: false
	val position = playback?.position ?: detail?.position ?: 0.0
	val length = detail?.length ?: animations.firstOrNull { it.name == selectedAnimation }?.length ?: 0.0

	LaunchedEffect(playing, selectedNode?.id) {
		val node = selectedNode ?: return@LaunchedEffect
		if (playing) {
			while (true) {
				bridge?.requestAnimationPosition(node.id)
				delay(100)
			}
		}
	}

	Column(Modifier.fillMaxSize().background(GodotColors.background)) {
		DockHeader("Animação", dock.icon, onClose) {
			if (selectedNode?.kind == "player") {
				GIconButton("Add", "Nova animação", size = 32, iconSize = 15, onClick = { showCreate = true })
			}
			if (selectedAnimation != null) {
				GIconButton("Remove", "Excluir animação", size = 32, iconSize = 15, tint = GodotColors.danger, onClick = { showDelete = true })
			}
			GIconButton("Reload", "Atualizar animações", size = 32, iconSize = 15, onClick = { bridge?.requestAnimation() })
		}
		if (nodes.isEmpty()) {
			EmptyHint("Nenhum AnimationPlayer ou AnimationTree na cena.")
			return@Column
		}

		if (nodes.size > 1) {
			Row(
				Modifier.fillMaxWidth().height(42.dp).background(GodotColors.base)
					.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				nodes.forEach { item ->
					GChip(
						text = item.name,
						selected = item.id == selectedNode?.id,
						icon = if (item.kind == "tree") "AnimationTree" else "AnimationPlayer",
						onClick = {
							selectedNodeId = item.id
							selectedAnimation = null
						},
					)
				}
			}
			GDivider()
		}

		if (animations.isEmpty()) {
			Column(
				Modifier.fillMaxWidth().padding(20.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				GText("Este nó ainda não possui animações.", color = GodotColors.textDim, size = 12)
				if (selectedNode?.kind == "player") {
					GButton("Criar animação…", icon = "Add", selected = true, onClick = { showCreate = true })
				}
			}
		} else {
			Row(
				Modifier.fillMaxWidth().height(42.dp).background(GodotColors.base)
					.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				animations.forEach { animation ->
					GChip(
						text = animation.name,
						selected = animation.name == selectedAnimation,
						icon = "Animation",
						onClick = { selectedAnimation = animation.name },
					)
				}
			}
			GDivider()

			val node = selectedNode
			if (node != null) {
				Row(
					Modifier.fillMaxWidth().height(44.dp).background(GodotColors.surfaceLow)
						.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(4.dp),
				) {
					if (node.kind == "player") {
						GIconButton(
							name = if (playing) "Stop" else "Play",
							contentDescription = if (playing) "Parar" else "Reproduzir",
							size = 34,
							iconSize = 17,
							selected = playing,
							enabled = selectedAnimation != null,
							onClick = {
								if (playing) {
									bridge?.stopAnimation(node.id)
								} else {
									selectedAnimation?.let { bridge?.playAnimation(node.id, it) }
								}
							},
						)
					} else {
						GChip(
							text = if (node.active) "Ativo" else "Inativo",
							selected = node.active,
							onClick = { bridge?.setAnimationActive(node.id, !node.active) },
						)
					}
					GText(formatAnimationTime(position), color = GodotColors.accentBright, size = 12, family = FontFamily.Monospace)
					GText("/ ${formatAnimationTime(length)}", color = GodotColors.textDim, size = 10, family = FontFamily.Monospace)
					Spacer(Modifier.weight(1f))
					if (node.kind == "player") {
						GIconButton(
							"Add",
							"Nova trilha",
							size = 32,
							iconSize = 15,
							enabled = selectedAnimation != null,
							onClick = { addingTrack = true },
						)
					}
					GChip(
						text = "Duração ${formatAnimationTime(length)}",
						selected = false,
						enabled = selectedAnimation != null,
						onClick = { editingLength = true },
					)
					val loop = detail?.loop ?: animations.firstOrNull { it.name == selectedAnimation }?.loop ?: 0
					GChip(
						text = animationLoopLabel(loop),
						selected = loop != 0,
						enabled = selectedAnimation != null,
						onClick = {
							selectedAnimation?.let { bridge?.setAnimationLoop(node.id, it, (loop + 1) % 3) }
						},
					)
				}
				GDivider()
			}

			val nodeId = node?.id
			if (nodeId != null) {
				AnimationTimeline(
					detail = detail,
					playback = playback,
					modifier = Modifier.weight(1f).fillMaxWidth(),
					onSeek = { time -> selectedAnimation?.let { bridge?.seekAnimation(nodeId, it, time) } },
					onMoveKey = { track, key, time ->
						selectedAnimation?.let { bridge?.moveAnimationKey(nodeId, it, track, key, time) }
					},
					onInsertKey = { track, time ->
						selectedAnimation?.let { bridge?.insertAnimationKey(nodeId, it, track, time) }
					},
					onRemoveKey = { track, key ->
						selectedAnimation?.let { bridge?.removeAnimationKey(nodeId, it, track, key) }
					},
					onTrackEnabled = { track, enabled ->
						selectedAnimation?.let { bridge?.setAnimationTrackEnabled(nodeId, it, track, enabled) }
					},
				)
			}
		}
	}

	if (showCreate) {
		TextDialog(
			title = "Nova animação",
			label = "Nome da animação",
			initial = "NovaAnimacao",
			onDismiss = { showCreate = false },
		) { name ->
			showCreate = false
			val node = selectedNode ?: return@TextDialog
			bridge?.createAnimation(node.id, name.trim())
			selectedAnimation = name.trim()
		}
	}
	if (showDelete && selectedAnimation != null) {
		ConfirmDialog(
			"Excluir animação?",
			"\"${selectedAnimation}\" será removida do AnimationPlayer.",
			"Excluir",
			onDismiss = { showDelete = false },
		) {
			showDelete = false
			val node = selectedNode ?: return@ConfirmDialog
			val animation = selectedAnimation ?: return@ConfirmDialog
			bridge?.removeAnimation(node.id, animation)
			selectedAnimation = null
		}
	}
	if (editingLength && selectedAnimation != null) {
		TextDialog(
			title = "Duração da animação",
			label = "Segundos",
			initial = String.format(Locale.US, "%.2f", length.coerceAtLeast(0.01)),
			onDismiss = { editingLength = false },
		) { text ->
			val value = text.trim().replace(',', '.').toDoubleOrNull()
			if (value != null && value.isFinite() && value > 0.0) {
				editingLength = false
				val node = selectedNode ?: return@TextDialog
				val animation = selectedAnimation ?: return@TextDialog
				bridge?.setAnimationLength(node.id, animation, value)
			}
		}
	}
	if (addingTrack && selectedAnimation != null && selectedNode != null) {
		AnimationTrackDialog(
			nodes = editorState?.nodes.orEmpty(),
			initialTarget = editorNode,
			onDismiss = { addingTrack = false },
		) { target, property ->
			addingTrack = false
			val animation = selectedAnimation ?: return@AnimationTrackDialog
			bridge?.addAnimationTrack(selectedNode.id, animation, target.id, property, position)
		}
	}

}

private val animationTrackPresets = listOf("position", "rotation", "scale", "modulate", "visible")

@Composable
private fun AnimationTrackDialog(
	nodes: List<SceneNode>,
	initialTarget: SceneNode?,
	onDismiss: () -> Unit,
	onAdd: (SceneNode, String) -> Unit,
) {
	var target by remember(initialTarget?.id) { mutableStateOf(initialTarget) }
	var property by remember { mutableStateOf("position") }
	var picking by remember { mutableStateOf(false) }
	GDialog("Nova trilha", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GText("Nó alvo", color = GodotColors.textDim, size = 11)
			GButton(
				text = target?.let { "${it.name}  ·  ${it.type}" } ?: "Escolher nó…",
				icon = target?.type ?: "Node",
				onClick = { picking = true },
			)
			GText("Propriedade animada", color = GodotColors.textDim, size = 11)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				animationTrackPresets.forEach { preset ->
					GChip(
						text = preset,
						selected = property == preset,
						onClick = { property = preset },
					)
				}
			}
			GTextField(
				value = property,
				onValueChange = { property = it },
				placeholder = "position, modulate, visible…",
				modifier = Modifier.fillMaxWidth(),
			)
			GText(
				"A chave inicial é criada no cursor usando o valor atual do nó.",
				color = GodotColors.textDim,
				size = 10,
			)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Criar trilha",
					selected = true,
					enabled = target != null && property.isNotBlank(),
					onClick = { target?.let { onAdd(it, property.trim()) } },
				)
			}
		}
	}
	if (picking) {
		NodePickerDialog(
			title = "Escolher nó da animação",
			nodes = nodes,
			onPick = { node -> target = node; picking = false },
			onDismiss = { picking = false },
		)
	}
}

@Composable
private fun AnimationTimeline(
	detail: AnimationDetail?,
	playback: AnimationPlayback?,
	modifier: Modifier = Modifier,
	onSeek: (Double) -> Unit,
	onMoveKey: (Int, Int, Double) -> Unit,
	onInsertKey: (Int, Double) -> Unit,
	onRemoveKey: (Int, Int) -> Unit,
	onTrackEnabled: (Int, Boolean) -> Unit,
) {
	val tracks = detail?.tracks.orEmpty()
	val length = (detail?.length ?: 1.0).coerceAtLeast(0.01)
	val density = LocalDensity.current
	val textMeasurer = rememberTextMeasurer()
	val rulerStyle = remember {
		TextStyle(color = GodotColors.textDim, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
	}
	val basePxPerSec = with(density) { 90.dp.toPx() }
	var zoom by remember(detail?.nodeId, detail?.animation) { mutableFloatStateOf(1f) }
	var viewStart by remember(detail?.nodeId, detail?.animation) { mutableStateOf(0.0) }
	var viewportWidth by remember { mutableFloatStateOf(1f) }
	var selectedTrack by remember(detail?.nodeId, detail?.animation) { mutableIntStateOf(-1) }
	var selectedKey by remember(detail?.nodeId, detail?.animation) { mutableIntStateOf(-1) }
	var dragTrack by remember { mutableIntStateOf(-1) }
	var dragKey by remember { mutableIntStateOf(-1) }
	var dragTime by remember { mutableStateOf<Double?>(null) }

	val pxPerSec = basePxPerSec * zoom
	val position = playback?.takeIf { it.nodeId == detail?.nodeId }?.position ?: detail?.position ?: 0.0

	fun maxStart(): Double = (length - viewportWidth / pxPerSec).coerceAtLeast(0.0)

	fun setZoom(next: Float) {
		val clamped = next.coerceIn(0.25f, 8f)
		val center = viewStart + (viewportWidth / pxPerSec) / 2.0
		zoom = clamped
		val newPx = basePxPerSec * clamped
		val visible = viewportWidth / newPx
		viewStart = (center - visible / 2.0).coerceIn(0.0, (length - visible).coerceAtLeast(0.0))
	}

	LaunchedEffect(pxPerSec, viewportWidth, length) {
		viewStart = viewStart.coerceIn(0.0, maxStart())
	}

	Column(modifier) {
		Row(
			Modifier.fillMaxWidth().height(36.dp).background(GodotColors.surfaceLow).padding(horizontal = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(2.dp),
		) {
			GIconButton("Remove", "Diminuir zoom", size = 30, iconSize = 15, onClick = { setZoom(zoom / 1.35f) })
			GText(
				"${(zoom * 100).toInt()}%",
				Modifier.width(42.dp),
				color = GodotColors.textDim,
				size = 10,
				maxLines = 1,
			)
			GIconButton("Add", "Aumentar zoom", size = 30, iconSize = 15, onClick = { setZoom(zoom * 1.35f) })
			GButton("Ajustar", height = 30, onClick = {
				zoom = (viewportWidth / (basePxPerSec * length.toFloat())).coerceIn(0.25f, 8f)
				viewStart = 0.0
			})
			Spacer(Modifier.weight(1f))
			GIconButton(
				"Add",
				"Adicionar chave no cursor",
				size = 30,
				iconSize = 15,
				enabled = selectedTrack >= 0,
				onClick = { onInsertKey(selectedTrack, position) },
			)
			GIconButton(
				"Remove",
				"Remover chave selecionada",
				size = 30,
				iconSize = 15,
				enabled = selectedTrack >= 0 && selectedKey >= 0,
				onClick = { onRemoveKey(selectedTrack, selectedKey) },
			)
		}
		GDivider()

		Row(Modifier.fillMaxWidth().height(26.dp)) {
			Box(
				Modifier.width(animationTrackLabelWidth).fillMaxHeight()
					.background(GodotColors.surfaceLow).padding(horizontal = 8.dp),
				contentAlignment = Alignment.CenterStart,
			) {
				GText("Trilhas", color = GodotColors.textDim, size = 9)
			}
			Box(
				Modifier.weight(1f).fillMaxHeight().background(GodotColors.surfaceLow)
					.onSizeChanged { viewportWidth = it.width.toFloat().coerceAtLeast(1f) }
					.pointerInput(pxPerSec, viewStart, length) {
						detectTapGestures { offset ->
							onSeek((viewStart + offset.x / pxPerSec).coerceIn(0.0, length))
						}
					}
					.pointerInput(pxPerSec, viewportWidth, length) {
						detectHorizontalDragGestures { change, amount ->
							change.consume()
							viewStart = (viewStart - amount / pxPerSec).coerceIn(0.0, maxStart())
						}
					},
			) {
				Canvas(Modifier.fillMaxSize()) {
					val tick = animationTickStep(pxPerSec)
					var time = floor(viewStart / tick) * tick
					while (time <= viewStart + size.width / pxPerSec + tick) {
						val x = ((time - viewStart) * pxPerSec).toFloat()
						if (x >= -1f && x <= size.width + 1f) {
							drawLine(GodotColors.borderLight, Offset(x, size.height * 0.45f), Offset(x, size.height), 1f)
							val label = textMeasurer.measure(AnnotatedString(formatAnimationTime(time)), rulerStyle)
							drawText(
								label,
								topLeft = Offset(
									(x + 3f).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f)),
									1f,
								),
							)
						}
						time += tick
					}
					val playheadX = ((position - viewStart) * pxPerSec).toFloat()
					if (playheadX in 0f..size.width) {
						drawLine(animationPlayhead, Offset(playheadX, 0f), Offset(playheadX, size.height), 2.dp.toPx())
					}
				}
			}
		}
		GDivider()

		Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
			if (tracks.isEmpty()) {
				Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
					GText(
						if (detail == null) "Carregando trilhas…" else "Esta animação não possui trilhas.",
						color = GodotColors.textDim,
						size = 12,
					)
				}
			}
			tracks.forEach { track ->
				val selected = track.index == selectedTrack
				Row(
					Modifier.fillMaxWidth().height(animationTrackHeight)
						.background(if (selected) GodotColors.accentDim.copy(alpha = 0.35f) else Color.Transparent),
				) {
					Row(
						Modifier.width(animationTrackLabelWidth).fillMaxHeight().padding(start = 6.dp, end = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(4.dp),
					) {
						Box(Modifier.size(8.dp).clip(CircleShape).background(animationTrackColor(track.type)))
						Column(Modifier.weight(1f)) {
							GText(
								animationTrackLabel(track),
								size = 10,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
							GText(track.typeName, color = GodotColors.textDim, size = 8, maxLines = 1)
						}
						GIconButton(
							name = if (track.enabled) "GuiChecked" else "Close",
							contentDescription = if (track.enabled) "Desativar trilha" else "Ativar trilha",
							size = 22,
							iconSize = 12,
							tint = if (track.enabled) GodotColors.text else GodotColors.textDisabled,
							onClick = { onTrackEnabled(track.index, !track.enabled) },
						)
					}
					Box(
						Modifier.weight(1f).fillMaxHeight()
							.background(if (selected) GodotColors.surfaceLow.copy(alpha = 0.35f) else Color.Transparent)
							.pointerInput(track.index, detail?.animation, pxPerSec, viewStart, length) {
								detectTapGestures { offset ->
									val time = (viewStart + offset.x / pxPerSec).coerceIn(0.0, length)
									val nearest = track.keys.indices.minByOrNull { abs(track.keys[it].time - time) }
									if (nearest != null && abs(track.keys[nearest].time - time) * pxPerSec <= 18.dp.toPx()) {
										selectedTrack = track.index
										selectedKey = nearest
										onSeek(track.keys[nearest].time)
									} else {
										selectedTrack = track.index
										selectedKey = -1
										onSeek(time)
									}
								}
							}
							.pointerInput(track.index, detail?.animation, pxPerSec, viewportWidth, length) {
								var keyDrag = false
								var localTrack = -1
								var localKey = -1
								var localTime = 0.0
								detectHorizontalDragGestures(
									onDragStart = { offset ->
										val time = (viewStart + offset.x / pxPerSec).coerceIn(0.0, length)
										val nearest = track.keys.indices.minByOrNull { abs(track.keys[it].time - time) }
										if (nearest != null && abs(track.keys[nearest].time - time) * pxPerSec <= 22.dp.toPx()) {
											keyDrag = true
											localTrack = track.index
											localKey = nearest
											localTime = track.keys[nearest].time
											selectedTrack = track.index
											selectedKey = nearest
											dragTrack = track.index
											dragKey = nearest
											dragTime = localTime
										} else {
											keyDrag = false
										}
									},
									onHorizontalDrag = { change, amount ->
										change.consume()
										if (keyDrag) {
											localTime = (localTime + amount / pxPerSec).coerceIn(0.0, length)
											dragTime = localTime
										} else {
											viewStart = (viewStart - amount / pxPerSec).coerceIn(0.0, maxStart())
										}
									},
									onDragEnd = {
										if (keyDrag && localTrack >= 0 && localKey >= 0) {
											onMoveKey(localTrack, localKey, localTime)
										}
										keyDrag = false
										localTrack = -1
										localKey = -1
										dragTrack = -1
										dragKey = -1
										dragTime = null
									},
									onDragCancel = {
										keyDrag = false
										localTrack = -1
										localKey = -1
										dragTrack = -1
										dragKey = -1
										dragTime = null
									},
								)
							},
					) {
						Canvas(Modifier.fillMaxSize()) {
							val tick = animationTickStep(pxPerSec)
							var time = floor(viewStart / tick) * tick
							while (time <= viewStart + size.width / pxPerSec + tick) {
								val x = ((time - viewStart) * pxPerSec).toFloat()
								if (x in 0f..size.width) {
									drawLine(
										GodotColors.border.copy(alpha = 0.35f),
										Offset(x, 0f),
										Offset(x, size.height),
										1f,
									)
								}
								time += tick
							}
							drawLine(
								GodotColors.border.copy(alpha = 0.45f),
								Offset(0f, size.height / 2f),
								Offset(size.width, size.height / 2f),
								1f,
							)
							track.keys.forEachIndexed { index, key ->
								val keyTime = if (dragTrack == track.index && dragKey == index) {
									dragTime ?: key.time
								} else {
									key.time
								}
								val x = ((keyTime - viewStart) * pxPerSec).toFloat()
								if (x < -12f || x > size.width + 12f) {
									return@forEachIndexed
								}
								val centerY = size.height / 2f
								val radius = 5.dp.toPx()
								val diamond = Path().apply {
									moveTo(x, centerY - radius)
									lineTo(x + radius, centerY)
									lineTo(x, centerY + radius)
									lineTo(x - radius, centerY)
									close()
								}
								val isSelected = selectedTrack == track.index && selectedKey == index
								drawPath(diamond, if (isSelected) GodotColors.accentBright else animationTrackColor(track.type))
								if (isSelected) {
									drawPath(diamond, Color.White, style = Stroke(1.5f))
								}
							}
							val playheadX = ((position - viewStart) * pxPerSec).toFloat()
							if (playheadX in 0f..size.width) {
								drawLine(
									animationPlayhead,
									Offset(playheadX, 0f),
									Offset(playheadX, size.height),
									2.dp.toPx(),
								)
							}
						}
					}
				}
				GDivider()
			}
			Spacer(Modifier.height(16.dp))
		}
	}
}

private fun animationTickStep(pxPerSec: Float): Double {
	val candidates = doubleArrayOf(0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 30.0, 60.0, 120.0)
	for (candidate in candidates) {
		if (candidate * pxPerSec >= 64f) return candidate
	}
	return candidates.last()
}

private fun animationTrackLabel(track: AnimationTrackInfo): String {
	val node = track.path.substringBefore(':').substringAfterLast('/')
	val property = track.path.substringAfter(':', "")
	return if (property.isNotEmpty()) "$node · $property" else node.ifEmpty { track.path }
}

private fun animationTrackColor(type: Int): Color = when (type) {
	0 -> Color(0xFF57B2FF)
	1 -> Color(0xFF7CFFB2)
	2 -> Color(0xFFFFC27A)
	3 -> Color(0xFF42FFC2)
	4 -> Color(0xFFB48CFF)
	5 -> Color(0xFFFF7085)
	6 -> Color(0xFFFF8CCD)
	7 -> Color(0xFFFFEDA1)
	8 -> Color(0xFF8FFFD8)
	else -> GodotColors.textDim
}

private fun animationLoopLabel(loop: Int): String = when (loop) {
	1 -> "Loop"
	2 -> "PingPong"
	else -> "Sem loop"
}

private fun formatAnimationTime(time: Double): String {
	val safe = time.coerceAtLeast(0.0)
	val minutes = (safe / 60.0).toInt()
	val seconds = safe - minutes * 60.0
	return if (minutes > 0) {
		String.format(Locale.US, "%d:%05.2f", minutes, seconds)
	} else {
		String.format(Locale.US, "%.2fs", seconds)
	}
}
