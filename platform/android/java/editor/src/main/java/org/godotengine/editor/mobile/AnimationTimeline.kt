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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

private val animationPlayhead = Color(0xFFFF5C5C)
private val animationTrackLabelWidth = 172.dp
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
	var showFrames by remember { mutableStateOf(false) }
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
					GButton("Criar por frames de sprite…", icon = "Sprite2D", onClick = { showFrames = true })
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
					GButton(
						"Frames",
						icon = "Sprite2D",
						height = 30,
						selected = true,
						onClick = { showFrames = true },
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
					onRemoveTrack = { track ->
						selectedAnimation?.let { bridge?.removeAnimationTrack(nodeId, it, track) }
					},
					onEditKeyValue = { track, key, value ->
						selectedAnimation?.let { bridge?.setAnimationKeyValue(nodeId, it, track, key, value) }
					},
					onEditKeyTransition = { track, key, transition ->
						selectedAnimation?.let { bridge?.setAnimationKeyTransition(nodeId, it, track, key, transition) }
					},
					onInsertKeyValue = { track, time, value ->
						selectedAnimation?.let { bridge?.insertAnimationKeyValue(nodeId, it, track, time, value) }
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
	val framePlayer = selectedNode
	if (showFrames && framePlayer != null && framePlayer.kind == "player") {
		SpriteFramesAnimationDialog(
			playerId = framePlayer.id,
			animation = selectedAnimation,
			nodes = editorState?.nodes.orEmpty(),
			initialTarget = editorNode,
			bridge = bridge,
			onDismiss = { showFrames = false },
			onCreated = { name ->
				selectedAnimation = name
				showFrames = false
			},
		)
	}

}

private val animationTrackPresets = listOf("frame", "position", "rotation", "scale", "modulate", "self_modulate", "visible", "z_index")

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
private fun SpriteFramesAnimationDialog(
	playerId: String,
	animation: String?,
	nodes: List<SceneNode>,
	initialTarget: SceneNode?,
	bridge: MobileBridge?,
	onDismiss: () -> Unit,
	onCreated: (String) -> Unit,
) {
	var target by remember(initialTarget?.id) {
		mutableStateOf(initialTarget?.takeIf { it.type.contains("Sprite", ignoreCase = true) })
	}
	var picking by remember { mutableStateOf(false) }
	var animationName by remember(animation) { mutableStateOf(animation ?: "frames") }
	var fromText by remember { mutableStateOf("0") }
	var toText by remember { mutableStateOf("") }
	var fpsText by remember { mutableStateOf("10") }
	var loop by remember { mutableStateOf(true) }
	var manual by remember { mutableStateOf(false) }
	val info = bridge?.nodeFrameInfo?.takeIf { it.id == target?.id }

	LaunchedEffect(target?.id) {
		target?.let { bridge?.requestFrameInfo(it.id) }
	}
	LaunchedEffect(info?.id, info?.totalFrames) {
		val total = info?.totalFrames ?: 0
		if (total > 0) {
			val from = fromText.toIntOrNull() ?: 0
			val to = toText.toIntOrNull()
			if (to == null || to >= total) {
				toText = (total - 1).toString()
			}
			if (from >= total) {
				fromText = "0"
			}
		}
	}

	val total = info?.totalFrames ?: 0
	val kind = info?.kind ?: "none"
	val supported = kind == "sprite2d" || kind == "sprite3d" || kind == "animated_sprite2d" || kind == "animated_sprite3d"

	GDialog("Animação por frames", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GText(
				"Gera uma trilha de frames pronta, com uma chave por frame e interpolação discreta.",
				color = GodotColors.textDim,
				size = 11,
			)
			GText("Sprite alvo", color = GodotColors.textDim, size = 11)
			GButton(
				text = target?.let { "${it.name}  ·  ${it.type}" } ?: "Escolher Sprite2D/AnimatedSprite2D…",
				icon = target?.type ?: "Sprite2D",
				onClick = { picking = true },
			)
			when (kind) {
				"sprite2d", "sprite3d" -> GText(
					"Sprite com ${info?.hframes ?: 1}×${info?.vframes ?: 1} = $total frames",
					color = GodotColors.accentBright,
					size = 11,
				)
				"animated_sprite2d", "animated_sprite3d" -> GText(
					"AnimatedSprite: ${info?.animation?.ifEmpty { "sem animação" }} · $total frames",
					color = GodotColors.accentBright,
					size = 11,
				)
				"none" -> if (target != null) {
					GText("Este nó não expõe frames de sprite.", color = GodotColors.danger, size = 11)
				}
			}
			GText("Nome da animação", color = GodotColors.textDim, size = 11)
			GTextField(
				value = animationName,
				onValueChange = { animationName = it },
				placeholder = "frames",
				modifier = Modifier.fillMaxWidth(),
			)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
					GText("FPS", color = GodotColors.textDim, size = 10)
					GTextField(
						value = fpsText,
						onValueChange = { fpsText = it.filter { ch -> ch.isDigit() }.take(3) },
						placeholder = "10",
						keyboardType = KeyboardType.Number,
						modifier = Modifier.fillMaxWidth(),
					)
				}
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
					GText("Do frame", color = GodotColors.textDim, size = 10)
					GTextField(
						value = fromText,
						onValueChange = { fromText = it.filter { ch -> ch.isDigit() }.take(5) },
						placeholder = "0",
						keyboardType = KeyboardType.Number,
						modifier = Modifier.fillMaxWidth(),
					)
				}
				Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
					GText("Até o frame", color = GodotColors.textDim, size = 10)
					GTextField(
						value = toText,
						onValueChange = { toText = it.filter { ch -> ch.isDigit() }.take(5) },
						placeholder = if (total > 0) (total - 1).toString() else "0",
						enabled = !manual,
						keyboardType = KeyboardType.Number,
						modifier = Modifier.fillMaxWidth(),
					)
				}
			}
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GCheckbox(checked = loop, onChange = { loop = it })
				GText("Repetir em loop", size = 12)
			}
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GCheckbox(checked = manual, onChange = { manual = it })
				Column(Modifier.weight(1f)) {
					GText("Montar manualmente", size = 12)
					GText(
						"Cria só a trilha inicial. Depois use as ferramentas de frame na timeline.",
						color = GodotColors.textDim,
						size = 9,
					)
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Criar animação",
					icon = "Animation",
					selected = true,
					enabled = target != null && supported && animationName.isNotBlank(),
					onClick = {
						val chosen = target
						if (chosen != null) {
							val from = (fromText.toIntOrNull() ?: 0).coerceAtLeast(0)
							var to = toText.toIntOrNull() ?: if (total > 0) total - 1 else from
							if (to < from) {
								to = from
							}
							val fps = (fpsText.toIntOrNull() ?: 10).coerceIn(1, 60)
							val name = animationName.trim().ifEmpty { "frames" }
							bridge?.buildFrameAnimation(playerId, name, chosen.id, from, to, fps, loop, manual)
							onCreated(name)
						}
					},
				)
			}
		}
	}
	if (picking) {
		NodePickerDialog(
			title = "Escolher sprite",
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
	onRemoveTrack: (Int) -> Unit,
	onEditKeyValue: (Int, Int, String) -> Unit,
	onEditKeyTransition: (Int, Int, Double) -> Unit,
	onInsertKeyValue: (Int, Double, String) -> Unit,
) {
	val tracks = detail?.tracks.orEmpty()
	val length = (detail?.length ?: 1.0).coerceAtLeast(0.01)
	val step = detail?.step?.takeIf { it > 0.0 } ?: 0.1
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
	var snap by remember(detail?.nodeId, detail?.animation) { mutableStateOf(true) }
	var editingKeyValue by remember { mutableStateOf(false) }
	var editingKeyTransition by remember { mutableStateOf(false) }
	var removingTrack by remember { mutableStateOf<Int?>(null) }
	var pendingKeyTime by remember { mutableStateOf<Double?>(null) }

	val pxPerSec = basePxPerSec * zoom
	val position = playback?.takeIf { it.nodeId == detail?.nodeId }?.position ?: detail?.position ?: 0.0
	val selectedTrackInfo = tracks.firstOrNull { it.index == selectedTrack }
	val selectedKeyInfo = selectedTrackInfo?.keys?.getOrNull(selectedKey)
	val frameTrack = selectedTrackInfo?.takeIf { it.path.substringAfter(':', "") == "frame" }
	val frameTrackIndex = frameTrack?.index
	var frameText by remember(detail?.nodeId, detail?.animation, frameTrackIndex) { mutableStateOf("0") }

	LaunchedEffect(detail?.nodeId, detail?.animation, tracks.size) {
		if (selectedTrack < 0 && tracks.size == 1) {
			selectedTrack = tracks[0].index
		}
	}
	LaunchedEffect(selectedKeyInfo?.value, frameTrackIndex) {
		if (frameTrack != null) {
			selectedKeyInfo?.let { frameText = it.value }
		}
	}
	LaunchedEffect(frameTrackIndex, tracks) {
		if (frameTrackIndex != null && selectedKeyInfo == null && frameText == "0") {
			val last = tracks.firstOrNull { it.index == frameTrackIndex }?.keys?.lastOrNull()?.value
			if (last != null) {
				frameText = last
			}
		}
	}
	LaunchedEffect(tracks, pendingKeyTime) {
		val wanted = pendingKeyTime ?: return@LaunchedEffect
		val track = tracks.firstOrNull { it.index == selectedTrack } ?: return@LaunchedEffect
		val nearest = track.keys.indices.minByOrNull { abs(track.keys[it].time - wanted) }
		if (nearest != null && abs(track.keys[nearest].time - wanted) <= step * 0.51) {
			selectedKey = nearest
			pendingKeyTime = null
		}
	}

	fun maxStart(): Double = (length - viewportWidth / pxPerSec).coerceAtLeast(0.0)

	fun snapTime(time: Double): Double {
		val clamped = time.coerceIn(0.0, length)
		return if (snap && step > 0.0) {
			(kotlin.math.round(clamped / step) * step).coerceIn(0.0, length)
		} else {
			clamped
		}
	}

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
			GChip(
				text = "Snap",
				selected = snap,
				onClick = { snap = !snap },
			)
			Spacer(Modifier.weight(1f))
			GIconButton(
				"Add",
				"Adicionar chave no cursor",
				size = 30,
				iconSize = 15,
				enabled = selectedTrack >= 0,
				onClick = {
					val time = snapTime(position)
					pendingKeyTime = time
					onInsertKey(selectedTrack, time)
				},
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
		if (selectedKeyInfo != null) {
			Row(
				Modifier.fillMaxWidth().height(34.dp).background(GodotColors.base).padding(horizontal = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText(
					formatAnimationTime(selectedKeyInfo.time),
					color = GodotColors.accentBright,
					size = 10,
					family = FontFamily.Monospace,
				)
				GText(
					selectedKeyInfo.value,
					Modifier.weight(1f),
					color = GodotColors.text,
					size = 10,
					family = FontFamily.Monospace,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				GIconButton("Edit", "Editar valor da chave", size = 26, iconSize = 13, onClick = { editingKeyValue = true })
				GChip(
					text = "Transição",
					selected = false,
					onClick = { editingKeyTransition = true },
				)
				GIconButton(
					"Remove",
					"Remover chave",
					size = 26,
					iconSize = 13,
					tint = GodotColors.danger,
					onClick = { onRemoveKey(selectedTrack, selectedKey) },
				)
			}
			GDivider()
		}

		if (frameTrackIndex != null) {
			Row(
				Modifier.fillMaxWidth().height(40.dp).background(GodotColors.surfaceLow)
					.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText("Frame", color = GodotColors.accentBright, size = 11, weight = androidx.compose.ui.text.font.FontWeight.SemiBold)
				GButton(
					"-",
					modifier = Modifier.width(36.dp),
					height = 30,
					onClick = {
						val value = ((frameText.toIntOrNull() ?: 0) - 1).coerceAtLeast(0)
						frameText = value.toString()
					},
				)
				GTextField(
					value = frameText,
					onValueChange = { frameText = it.filter { ch -> ch.isDigit() }.take(5) },
					keyboardType = KeyboardType.Number,
					modifier = Modifier.width(72.dp),
				)
				GButton(
					"+",
					modifier = Modifier.width(36.dp),
					height = 30,
					onClick = {
						val value = (frameText.toIntOrNull() ?: 0) + 1
						frameText = value.toString()
					},
				)
				GButton(
					"Inserir no cursor",
					icon = "Add",
					height = 30,
					selected = true,
					onClick = {
						val time = snapTime(position)
						pendingKeyTime = time
						onInsertKeyValue(frameTrackIndex, time, frameText.ifBlank { "0" })
					},
				)
				if (selectedKeyInfo != null) {
					GButton(
						"Aplicar na chave",
						icon = "Edit",
						height = 30,
						onClick = {
							onEditKeyValue(selectedTrack, selectedKey, frameText.ifBlank { "0" })
						},
					)
				}
			}
			GDivider()
		}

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
					.pointerInput(pxPerSec, viewStart, length, snap, step) {
						detectTapGestures { offset ->
							onSeek(snapTime(viewStart + offset.x / pxPerSec))
						}
					}
					.pointerInput(pxPerSec, viewStart, length, snap, step) {
						detectHorizontalDragGestures { change, _ ->
							change.consume()
							onSeek(snapTime(viewStart + change.position.x / pxPerSec))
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
						Modifier.width(animationTrackLabelWidth).fillMaxHeight()
							.gClickable {
								selectedTrack = track.index
								selectedKey = -1
							}
							.padding(start = 6.dp, end = 4.dp),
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
							GText("${track.typeName} · ${track.keys.size} chaves", color = GodotColors.textDim, size = 8, maxLines = 1)
						}
						GIconButton(
							name = if (track.enabled) "GuiChecked" else "Close",
							contentDescription = if (track.enabled) "Desativar trilha" else "Ativar trilha",
							size = 22,
							iconSize = 12,
							tint = if (track.enabled) GodotColors.text else GodotColors.textDisabled,
							onClick = { onTrackEnabled(track.index, !track.enabled) },
						)
						GIconButton(
							"Remove",
							"Remover trilha",
							size = 22,
							iconSize = 12,
							tint = GodotColors.danger,
							onClick = { removingTrack = track.index },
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
										onSeek(snapTime(time))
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
											onMoveKey(localTrack, localKey, snapTime(localTime))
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

	val keyInfo = selectedKeyInfo
	if (editingKeyValue && keyInfo != null) {
		TextDialog(
			title = "Valor da chave",
			label = "Valor (ex.: 3, Vector2(1, 2), true)",
			initial = keyInfo.value,
			onDismiss = { editingKeyValue = false },
		) { text ->
			editingKeyValue = false
			onEditKeyValue(selectedTrack, selectedKey, text)
		}
	}
	if (editingKeyTransition && keyInfo != null) {
		TextDialog(
			title = "Transição da chave",
			label = "Transição (0 a 1)",
			initial = String.format(Locale.US, "%.2f", keyInfo.transition),
			onDismiss = { editingKeyTransition = false },
		) { text ->
			val value = text.trim().replace(',', '.').toDoubleOrNull()
			if (value != null && value.isFinite() && value >= 0.0 && value <= 1.0) {
				editingKeyTransition = false
				onEditKeyTransition(selectedTrack, selectedKey, value)
			}
		}
	}
	val removeIndex = removingTrack
	if (removeIndex != null) {
		ConfirmDialog(
			"Remover trilha?",
			"A trilha e todas as suas chaves serão removidas.",
			"Remover",
			onDismiss = { removingTrack = null },
		) {
			removingTrack = null
			selectedTrack = -1
			selectedKey = -1
			onRemoveTrack(removeIndex)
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
