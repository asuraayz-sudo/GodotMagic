package org.godotengine.editor.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val animationPlayhead = Color(0xFFFF5C5C)
private val animationTrackLabelWidth = 172.dp
private val animationTrackHeight = 38.dp

private const val graphNodeWidth = 150f
private const val graphNodeHeader = 40f
private const val graphPortRow = 22f

private fun graphNodeHeight(inputCount: Int): Float =
	if (inputCount <= 0) 54f else graphNodeHeader + inputCount * graphPortRow + 8f

private fun graphInputPortOffset(index: Int): Float =
	graphNodeHeader + graphPortRow * index + graphPortRow / 2f

private fun graphDistanceToSegment(point: Offset, a: Offset, b: Offset): Float {
	val ab = b - a
	val lengthSq = ab.x * ab.x + ab.y * ab.y
	if (lengthSq <= 0.0001f) return (point - a).getDistance()
	val t = (((point - a).x * ab.x + (point - a).y * ab.y) / lengthSq).coerceIn(0f, 1f)
	val projected = Offset(a.x + ab.x * t, a.y + ab.y * t)
	return (point - projected).getDistance()
}

private fun graphTypeLabel(type: String): String = type.replaceFirst("AnimationNode", "")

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
		it.nodeId == selectedNode?.id &&
			(selectedNode?.kind == "tree" || selectedAnimation == null || it.current == selectedAnimation)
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
			if (selectedNode?.kind == "player" || selectedNode?.kind == "tree") {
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

		val treeNode = selectedNode
		if (treeNode != null && treeNode.kind == "tree") {
			AnimationTreeContent(
				node = treeNode,
				bridge = bridge,
				detail = detail,
				playback = playback,
				selectedAnimation = selectedAnimation,
				onSelectAnimation = { selectedAnimation = it },
				onOpenCreate = { showCreate = true },
				onOpenDelete = { showDelete = true },
				onOpenFrames = { showFrames = true },
				onOpenLength = { editingLength = true },
				onOpenTrack = { addingTrack = true },
				modifier = Modifier.weight(1f).fillMaxWidth(),
			)
			return@Column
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
			"\"${selectedAnimation}\" será removida deste nó de animação.",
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
	if (showFrames && framePlayer != null && (framePlayer.kind == "player" || framePlayer.kind == "tree")) {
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
private fun AnimationTreeContent(
	node: AnimationNodeInfo,
	bridge: MobileBridge?,
	detail: AnimationDetail?,
	playback: AnimationPlayback?,
	selectedAnimation: String?,
	onSelectAnimation: (String) -> Unit,
	onOpenCreate: () -> Unit,
	onOpenDelete: () -> Unit,
	onOpenFrames: () -> Unit,
	onOpenLength: () -> Unit,
	onOpenTrack: () -> Unit,
	modifier: Modifier = Modifier,
) {
	var tab by remember(node.id) { mutableIntStateOf(0) }
	val tabs = listOf("Grafo", "Reprodução", "Parâmetros", "Linha do tempo")
	var graphPath by remember(node.id) { mutableStateOf<List<String>>(emptyList()) }
	val graph = bridge?.animationGraph?.takeIf { it.id == node.id }
	LaunchedEffect(node.id, graphPath) { bridge?.requestAnimationGraph(node.id, graphPath) }
	val currentState = playback?.current?.takeIf { it.isNotEmpty() } ?: node.currentState
	val fadingFrom = playback?.fadingFrom?.takeIf { it.isNotEmpty() } ?: node.fadingFrom
	val travelPath = playback?.travelPath?.takeIf { it.isNotEmpty() } ?: node.travelPath
	val statePlaying = playback?.playing ?: node.statePlaying
	val stateLength = playback?.stateLength?.takeIf { it > 0.0 } ?: node.stateLength
	val statePosition = playback?.position ?: node.statePosition

	Column(modifier) {
		Row(
			Modifier.fillMaxWidth().height(48.dp).background(GodotColors.surfaceLow).padding(horizontal = 8.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			GodotIcon(if (node.isStateMachine) "AnimationNodeStateMachine" else if (node.isBlendTree) "AnimationNodeBlendTree" else "AnimationTree", Modifier.size(17.dp))
			Column(Modifier.weight(1f)) {
				GText(
					node.rootType.ifEmpty { "AnimationTree" },
					size = 12,
					weight = FontWeight.SemiBold,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
				GText(
					node.rootCaption.ifEmpty { node.path },
					color = GodotColors.textDim,
					size = 9,
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
				)
			}
			GChip(
				text = if (node.active) "Ativo" else "Inativo",
				selected = node.active,
				onClick = { bridge?.setAnimationActive(node.id, !node.active) },
			)
			GIconButton("Reload", "Atualizar AnimationTree", size = 30, iconSize = 14, onClick = { bridge?.requestAnimation() })
		}
		GDivider()
		Row(
			Modifier.fillMaxWidth().height(40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(4.dp),
		) {
			tabs.forEachIndexed { index, label ->
				GChip(text = label, selected = tab == index, onClick = { tab = index })
			}
		}
		GDivider()
		when (tab) {
			0 -> AnimationGraphTab(
				node = node,
				graph = graph,
				path = graphPath,
				onNavigate = { graphPath = it },
				bridge = bridge,
				modifier = Modifier.weight(1f).fillMaxWidth(),
			)
			1 -> TreePlaybackTab(
				node = node,
				currentState = currentState,
				fadingFrom = fadingFrom,
				travelPath = travelPath,
				statePlaying = statePlaying,
				statePosition = statePosition,
				stateLength = stateLength,
				bridge = bridge,
				modifier = Modifier.weight(1f).fillMaxWidth(),
			)
			2 -> TreeParametersTab(node, bridge, Modifier.weight(1f).fillMaxWidth())
			else -> TreeTimelineTab(
				node = node,
				detail = detail,
				selectedAnimation = selectedAnimation,
				onSelectAnimation = onSelectAnimation,
				bridge = bridge,
				onOpenCreate = onOpenCreate,
				onOpenDelete = onOpenDelete,
				onOpenFrames = onOpenFrames,
				onOpenLength = onOpenLength,
				onOpenTrack = onOpenTrack,
				modifier = Modifier.weight(1f).fillMaxWidth(),
			)
		}
	}
}

@Composable
private fun TreePlaybackTab(
	node: AnimationNodeInfo,
	currentState: String,
	fadingFrom: String,
	travelPath: List<String>,
	statePlaying: Boolean,
	statePosition: Double,
	stateLength: Double,
	bridge: MobileBridge?,
	modifier: Modifier = Modifier,
) {
	Column(
		modifier.verticalScroll(rememberScrollState()).padding(10.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		if (node.isStateMachine) {
			Row(
				Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GButton(
					text = if (statePlaying) "Reiniciar" else "Iniciar",
					icon = "Play",
					height = 32,
					selected = statePlaying,
					enabled = node.states.isNotEmpty(),
					onClick = {
						val target = currentState.ifEmpty { node.states.firstOrNull()?.name.orEmpty() }
						if (target.isNotEmpty()) {
							bridge?.startAnimationTree(node.id, target)
						}
					},
				)
				GButton("Avançar", icon = "ArrowRight", height = 32, onClick = { bridge?.nextAnimationTree(node.id) })
				GButton("Parar", icon = "Stop", height = 32, onClick = { bridge?.stopAnimationTree(node.id) })
			}
			if (stateLength > 0.0) {
				TreeStateProgress(statePosition, stateLength)
			}
			Row(
				Modifier.fillMaxWidth(),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText("Estado atual", color = GodotColors.textDim, size = 10)
				GText(currentState.ifEmpty { "—" }, color = GodotColors.accentBright, size = 12, weight = FontWeight.SemiBold)
				if (fadingFrom.isNotEmpty()) {
					GText("vindo de $fadingFrom", color = GodotColors.textDim, size = 10)
				}
			}
			if (node.states.isNotEmpty()) {
				GText("Estados · toque para viajar", color = GodotColors.textDim, size = 10)
				Row(
					Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					node.states.forEach { state ->
						GChip(
							text = state.name,
							selected = state.name == currentState,
							icon = "Animation",
							onClick = { bridge?.travelAnimationTree(node.id, state.name) },
						)
					}
				}
			}
			if (travelPath.isNotEmpty()) {
				Row(
					Modifier.fillMaxWidth().background(GodotColors.base).padding(8.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					GText("Caminho", color = GodotColors.textDim, size = 10)
					travelPath.forEach { state ->
						GText(state, color = GodotColors.accentBright, size = 10, family = FontFamily.Monospace)
					}
				}
			}
			if (node.transitions.isNotEmpty()) {
				GText("Transições", color = GodotColors.textDim, size = 10)
				node.transitions.forEach { transition ->
					Row(
						Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 8.dp, vertical = 7.dp),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(6.dp),
					) {
						GodotIcon("Animation", Modifier.size(12.dp), 0.75f)
						GText(transition.from, Modifier.weight(1f), size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
						GText("→", color = GodotColors.textDim, size = 11)
						GText(transition.to, Modifier.weight(1f), size = 11, maxLines = 1, overflow = TextOverflow.Ellipsis)
						if (transition.advanceCondition.isNotEmpty()) {
							GText(transition.advanceCondition, color = GodotColors.accentBright, size = 9, family = FontFamily.Monospace)
						} else if (transition.advanceMode != 0) {
							GText(animationAdvanceLabel(transition.advanceMode), color = GodotColors.textDim, size = 9)
						}
					}
				}
			}
		} else if (node.isBlendTree) {
			GText("Nós do BlendTree", color = GodotColors.textDim, size = 10)
			node.treeNodes.forEach { child ->
				Row(
					Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 8.dp, vertical = 7.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GodotIcon("Animation", Modifier.size(13.dp), 0.75f)
					Column(Modifier.weight(1f)) {
						GText(child.name, size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
						GText(child.type, color = GodotColors.textDim, size = 9, maxLines = 1, overflow = TextOverflow.Ellipsis)
					}
				}
			}
		} else {
			Column(
				Modifier.fillMaxWidth().background(GodotColors.base).padding(12.dp),
				verticalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText(node.rootType.ifEmpty { "AnimationTree" }, size = 12, weight = FontWeight.SemiBold)
				GText(
					"Use a aba Parâmetros para ajustar os valores deste nó de animação.",
					color = GodotColors.textDim,
					size = 10,
				)
			}
		}
	}
}

@Composable
private fun AnimationGraphTab(
	node: AnimationNodeInfo,
	graph: AnimationGraph?,
	path: List<String>,
	onNavigate: (List<String>) -> Unit,
	bridge: MobileBridge?,
	modifier: Modifier = Modifier,
) {
	if (graph == null || graph.id != node.id) {
		Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			GText("Carregando grafo…", color = GodotColors.textDim, size = 12)
		}
		return
	}
	val density = LocalDensity.current.density
	val textMeasurer = rememberTextMeasurer()
	var zoom by remember(graph.id, graph.path) { mutableFloatStateOf(1f) }
	var pan by remember(graph.id, graph.path) { mutableStateOf(Offset.Zero) }
	val positions = remember(graph.id, graph.path) {
		mutableStateMapOf<String, Offset>().apply { graph.nodes.forEach { put(it.name, Offset(it.x, it.y)) } }
	}
	var canvasSize by remember { mutableStateOf(IntSize.Zero) }
	var selectedNode by remember(graph.id, graph.path) { mutableStateOf<String?>(null) }
	var selectedLink by remember(graph.id, graph.path) { mutableStateOf<Int?>(null) }
	var showAdd by remember { mutableStateOf(false) }
	var connectSource by remember { mutableStateOf<String?>(null) }
	var renameTarget by remember { mutableStateOf<String?>(null) }
	var deleteTarget by remember { mutableStateOf<String?>(null) }
	var animationTarget by remember { mutableStateOf<String?>(null) }
	var transitionTarget by remember { mutableStateOf<Int?>(null) }
	var framedKey by remember { mutableStateOf<String?>(null) }

	LaunchedEffect(graph) {
		graph.nodes.forEach { graphNode ->
			if (!positions.containsKey(graphNode.name)) {
				positions[graphNode.name] = Offset(graphNode.x, graphNode.y)
			}
		}
	}

	LaunchedEffect(graph, canvasSize) {
		if (canvasSize.width <= 0 || canvasSize.height <= 0) {
			return@LaunchedEffect
		}
		val key = graph.id + "|" + graph.path.joinToString("/")
		if (framedKey == key) {
			return@LaunchedEffect
		}
		framedKey = key
		if (graph.nodes.isEmpty()) {
			return@LaunchedEffect
		}
		var minX = Float.MAX_VALUE
		var minY = Float.MAX_VALUE
		var maxX = -Float.MAX_VALUE
		var maxY = -Float.MAX_VALUE
		graph.nodes.forEach { graphNode ->
			val position = positions[graphNode.name] ?: Offset(graphNode.x, graphNode.y)
			minX = min(minX, position.x)
			minY = min(minY, position.y)
			maxX = max(maxX, position.x + graphNodeWidth)
			maxY = max(maxY, position.y + graphNodeHeight(graphNode.inputs.size))
		}
		val worldWidth = (maxX - minX).coerceAtLeast(1f)
		val worldHeight = (maxY - minY).coerceAtLeast(1f)
		val fitZoom = min(canvasSize.width / (worldWidth * density), canvasSize.height / (worldHeight * density)) * 0.85f
		zoom = fitZoom.coerceIn(0.35f, 2.5f)
		val scale = zoom * density
		val centerWorld = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
		pan = Offset(canvasSize.width / 2f - centerWorld.x * scale, canvasSize.height / 2f - centerWorld.y * scale)
	}

	val zoomState = rememberUpdatedState(zoom)
	val panState = rememberUpdatedState(pan)
	val graphState = rememberUpdatedState(graph)

	Column(modifier) {
		Row(
			Modifier.fillMaxWidth().height(44.dp).background(GodotColors.surfaceLow).padding(horizontal = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(6.dp),
		) {
			if (path.isNotEmpty()) {
				GIconButton("ArrowLeft", "Voltar", size = 30, iconSize = 15, onClick = { onNavigate(path.dropLast(1)) })
			}
			Row(
				Modifier.weight(1f).horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(4.dp),
			) {
				GChip(text = "Raiz", selected = path.isEmpty(), onClick = { onNavigate(emptyList()) })
				path.forEachIndexed { index, segment ->
					GText("/", color = GodotColors.textDim, size = 10)
					GChip(text = segment, selected = index == path.lastIndex, onClick = { onNavigate(path.take(index + 1)) })
				}
			}
			GIconButton("ZoomOut", "Diminuir zoom", size = 28, iconSize = 13, onClick = { zoom = (zoom / 1.2f).coerceIn(0.25f, 3f) })
			GIconButton("ZoomIn", "Aumentar zoom", size = 28, iconSize = 13, onClick = { zoom = (zoom * 1.2f).coerceIn(0.25f, 3f) })
			GIconButton("Add", "Adicionar nó", size = 30, iconSize = 15, selected = true, onClick = { showAdd = true })
		}
		GDivider()
		Box(Modifier.weight(1f).fillMaxWidth()) {
			val scale = zoom * density
			Canvas(
				Modifier
					.fillMaxSize()
					.clipToBounds()
					.background(GodotColors.base)
					.onSizeChanged { canvasSize = it }
					.pointerInput(graph.id, graph.path) {
						awaitEachGesture {
							val down = awaitFirstDown(requireUnconsumed = false)
							val currentGraph = graphState.value ?: return@awaitEachGesture
							val currentZoom = zoomState.value
							val currentPan = panState.value
							val currentScale = currentZoom * density
							fun toWorld(point: Offset): Offset =
								Offset((point.x - currentPan.x) / currentScale, (point.y - currentPan.y) / currentScale)
							fun rectOf(name: String): Rect {
								val graphNode = currentGraph.nodes.firstOrNull { it.name == name } ?: return Rect.Zero
								val position = positions[name] ?: Offset(graphNode.x, graphNode.y)
								return Rect(position, Size(graphNodeWidth, graphNodeHeight(graphNode.inputs.size)))
							}
							val startScreen = down.position
							val startWorld = toWorld(startScreen)
							val handleRadius = 24f / currentScale
							var moved = false

							val handleNode = currentGraph.nodes.firstOrNull { graphNode ->
								if (graphNode.isEnd) {
									return@firstOrNull false
								}
								val rect = rectOf(graphNode.name)
								val handle = Offset(rect.right, rect.top + graphNodeHeader / 2f)
								(handle - startWorld).getDistance() <= handleRadius
							}
							if (handleNode != null) {
								var lastWorld = startWorld
								while (true) {
									val event = awaitPointerEvent()
									val change = event.changes.firstOrNull { it.id == down.id } ?: break
									lastWorld = toWorld(change.position)
									if ((change.position - startScreen).getDistance() > 8f) {
										moved = true
									}
									change.consume()
									if (!change.pressed) {
										break
									}
								}
								if (moved) {
									val target = currentGraph.nodes.firstOrNull { graphNode ->
										graphNode.name != handleNode.name && !graphNode.isStart && rectOf(graphNode.name).contains(lastWorld)
									}
									if (target != null) {
										val port = if (currentGraph.isBlendTree) {
											val rect = rectOf(target.name)
											var best = 0
											var bestDistance = Float.MAX_VALUE
											target.inputs.forEach { input ->
												val handle = Offset(rect.left, rect.top + graphInputPortOffset(input.index))
												val distance = (handle - lastWorld).getDistance()
												if (distance < bestDistance) {
													bestDistance = distance
													best = input.index
												}
											}
											best
										} else {
											-1
										}
										bridge?.connectAnimationGraph(currentGraph.id, currentGraph.path, handleNode.name, target.name, port)
									}
								}
								return@awaitEachGesture
							}

							val hitNode = currentGraph.nodes.firstOrNull { rectOf(it.name).contains(startWorld) }
							if (hitNode != null) {
								val rect = rectOf(hitNode.name)
								val grab = startWorld - rect.topLeft
								while (true) {
									val event = awaitPointerEvent()
									val change = event.changes.firstOrNull { it.id == down.id } ?: break
									if ((change.position - startScreen).getDistance() > 8f) {
										moved = true
									}
									if (moved && !hitNode.isStart && !hitNode.isEnd) {
										positions[hitNode.name] = toWorld(change.position) - grab
									}
									change.consume()
									if (!change.pressed) {
										break
									}
								}
								if (moved) {
									if (!hitNode.isStart && !hitNode.isEnd) {
										positions[hitNode.name]?.let { position ->
											bridge?.moveAnimationGraphNode(currentGraph.id, currentGraph.path, hitNode.name, position.x, position.y)
										}
									}
								} else {
									selectedNode = hitNode.name
									selectedLink = null
								}
								return@awaitEachGesture
							}

							var hitLink: Int? = null
							currentGraph.links.forEachIndexed { index, link ->
								val fromNode = currentGraph.nodes.firstOrNull { it.name == link.from } ?: return@forEachIndexed
								val toNode = currentGraph.nodes.firstOrNull { it.name == link.to } ?: return@forEachIndexed
								val fromRect = rectOf(fromNode.name)
								val toRect = rectOf(toNode.name)
								val start = Offset(fromRect.right, fromRect.top + graphNodeHeader / 2f)
								val end = if (currentGraph.isStateMachine) {
									Offset(toRect.left, toRect.top + graphNodeHeader / 2f)
								} else {
									Offset(toRect.left, toRect.top + graphInputPortOffset(link.port))
								}
								if (graphDistanceToSegment(startWorld, start, end) <= 14f / currentScale) {
									hitLink = index
								}
							}
							if (hitLink != null) {
								selectedLink = hitLink
								selectedNode = null
								return@awaitEachGesture
							}

							var previous = startScreen
							while (true) {
								val event = awaitPointerEvent()
								val change = event.changes.firstOrNull { it.id == down.id } ?: break
								val delta = change.position - previous
								previous = change.position
								if (delta.getDistance() > 0.5f) {
									moved = true
								}
								pan = pan + delta
								change.consume()
								if (!change.pressed) {
									break
								}
							}
							if (!moved) {
								selectedNode = null
								selectedLink = null
							}
						}
					},
			) {
				drawGraph(
					graph = graph,
					positions = positions,
					scale = scale,
					pan = pan,
					selectedNode = selectedNode,
					selectedLink = selectedLink,
					textMeasurer = textMeasurer,
					zoom = zoom,
				)
			}
		}

		val selectedNodeInfo = selectedNode?.let { name -> graph.nodes.firstOrNull { it.name == name } }
		val selectedLinkInfo = selectedLink?.let { index -> graph.links.getOrNull(index) }
		if (selectedNodeInfo != null) {
			Row(
				Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp).horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText(selectedNodeInfo.caption.ifEmpty { selectedNodeInfo.name }, color = GodotColors.accentBright, size = 12, maxLines = 1)
				GText(graphTypeLabel(selectedNodeInfo.type), color = GodotColors.textDim, size = 9, family = FontFamily.Monospace)
				if (!selectedNodeInfo.isEnd) {
					GButton("Conectar", icon = "Curve2D", height = 30, selected = true, enabled = !selectedNodeInfo.isOutput, onClick = { connectSource = selectedNodeInfo.name })
				}
				if (selectedNodeInfo.canEnter) {
					GButton(
						"Entrar",
						icon = "Folder",
						height = 30,
						onClick = {
							selectedNode = null
							selectedLink = null
							onNavigate(path + selectedNodeInfo.name)
						},
					)
				}
				if (selectedNodeInfo.type == "AnimationNodeAnimation") {
					GButton("Animação", icon = "Animation", height = 30, onClick = { animationTarget = selectedNodeInfo.name })
				}
				if (!selectedNodeInfo.isStart && !selectedNodeInfo.isEnd && !selectedNodeInfo.isOutput) {
					GButton("Renomear", icon = "Edit", height = 30, onClick = { renameTarget = selectedNodeInfo.name })
					GButton("Excluir", icon = "Close", height = 30, danger = true, onClick = { deleteTarget = selectedNodeInfo.name })
				}
			}
		} else if (selectedLinkInfo != null) {
			Row(
				Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp).horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GodotIcon("Animation", Modifier.size(13.dp), 0.8f)
				GText("${selectedLinkInfo.from} → ${selectedLinkInfo.to}", color = GodotColors.accentBright, size = 11, family = FontFamily.Monospace)
				if (graph.isStateMachine) {
					GButton("Editar transição", icon = "Edit", height = 30, onClick = { transitionTarget = selectedLink })
				}
				GButton(
					"Remover",
					icon = "Close",
					height = 30,
					danger = true,
					onClick = {
						bridge?.disconnectAnimationGraph(graph.id, graph.path, selectedLinkInfo.from, selectedLinkInfo.to, selectedLinkInfo.port)
						selectedLink = null
					},
				)
			}
		} else {
			Row(
				Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				GText("Arraste um nó para mover, puxe do círculo direito para conectar.", color = GodotColors.textDim, size = 10, maxLines = 1, overflow = TextOverflow.Ellipsis)
			}
		}
	}

	if (showAdd) {
		GraphAddNodeDialog(
			graph = graph,
			onDismiss = { showAdd = false },
			onAdd = { type, name, animation ->
				val scale = zoom * density
				val center = if (canvasSize.width > 0 && canvasSize.height > 0) {
					Offset((canvasSize.width / 2f - pan.x) / scale, (canvasSize.height / 2f - pan.y) / scale)
				} else {
					Offset(240f, 140f)
				}
				bridge?.addAnimationGraphNode(graph.id, graph.path, type, name, center.x, center.y, animation, selectedNode.orEmpty())
				showAdd = false
			},
		)
	}
	connectSource?.let { source ->
		GraphConnectDialog(
			graph = graph,
			source = source,
			onDismiss = { connectSource = null },
			onConnect = { target, port ->
				bridge?.connectAnimationGraph(graph.id, graph.path, source, target, port)
				connectSource = null
			},
		)
	}
	renameTarget?.let { target ->
		TextDialog(
			title = "Renomear nó",
			label = "Novo nome",
			initial = target,
			onDismiss = { renameTarget = null },
			onConfirm = { newName ->
				bridge?.renameAnimationGraphNode(graph.id, graph.path, target, newName.trim())
				renameTarget = null
			},
		)
	}
	deleteTarget?.let { target ->
		ConfirmDialog(
			title = "Excluir nó",
			message = "Excluir \"$target\" do grafo? Conexões ligadas a ele também serão removidas.",
			confirm = "Excluir",
			onDismiss = { deleteTarget = null },
			onConfirm = {
				bridge?.removeAnimationGraphNode(graph.id, graph.path, target)
				selectedNode = null
				selectedLink = null
				deleteTarget = null
			},
		)
	}
	animationTarget?.let { target ->
		val current = graph.nodes.firstOrNull { it.name == target }?.animation.orEmpty()
		GraphAnimationDialog(
			animations = graph.animations,
			nodeName = target,
			current = current,
			onDismiss = { animationTarget = null },
			onPick = { animation ->
				bridge?.setAnimationGraphNodeAnimation(graph.id, graph.path, target, animation)
				animationTarget = null
			},
		)
	}
	transitionTarget?.let { index ->
		val link = graph.links.getOrNull(index)
		if (link != null) {
			GraphTransitionDialog(
				link = link,
				onDismiss = { transitionTarget = null },
				onSave = { switchMode, advanceMode, condition, expression, xfade, priority ->
					bridge?.setAnimationGraphTransition(graph.id, graph.path, link.from, link.to, switchMode, advanceMode, condition, expression, xfade, priority)
					transitionTarget = null
				},
			)
		}
	}
}

private fun DrawScope.drawGraph(
	graph: AnimationGraph,
	positions: Map<String, Offset>,
	scale: Float,
	pan: Offset,
	selectedNode: String?,
	selectedLink: Int?,
	textMeasurer: androidx.compose.ui.text.TextMeasurer,
	zoom: Float,
) {
	fun toScreen(point: Offset): Offset = Offset(point.x * scale + pan.x, point.y * scale + pan.y)
	fun rectOf(name: String): Rect {
		val graphNode = graph.nodes.firstOrNull { it.name == name } ?: return Rect.Zero
		val position = positions[name] ?: Offset(graphNode.x, graphNode.y)
		return Rect(position, Size(graphNodeWidth, graphNodeHeight(graphNode.inputs.size)))
	}

	graph.links.forEachIndexed { index, link ->
		val fromNode = graph.nodes.firstOrNull { it.name == link.from } ?: return@forEachIndexed
		val toNode = graph.nodes.firstOrNull { it.name == link.to } ?: return@forEachIndexed
		val fromRect = rectOf(fromNode.name)
		val toRect = rectOf(toNode.name)
		val start = toScreen(Offset(fromRect.right, fromRect.top + graphNodeHeader / 2f))
		val end = toScreen(
			if (graph.isStateMachine) {
				Offset(toRect.left, toRect.top + graphNodeHeader / 2f)
			} else {
				Offset(toRect.left, toRect.top + graphInputPortOffset(link.port))
			},
		)
		val control = max(48f * scale, abs(end.x - start.x) * 0.5f)
		val path = Path().apply {
			moveTo(start.x, start.y)
			cubicTo(start.x + control, start.y, end.x - control, end.y, end.x, end.y)
		}
		val color = if (index == selectedLink) GodotColors.accentBright else GodotColors.accent.copy(alpha = 0.75f)
		drawPath(path, color = color, style = Stroke(width = if (index == selectedLink) 3f * scale else 1.8f * scale))
		drawCircle(color = color, radius = if (index == selectedLink) 4f * scale else 3f * scale, center = end)
	}

	graph.nodes.forEach { graphNode ->
		val position = positions[graphNode.name] ?: Offset(graphNode.x, graphNode.y)
		val height = graphNodeHeight(graphNode.inputs.size)
		val topLeft = toScreen(position)
		val size = Size(graphNodeWidth * scale, height * scale)
		val selected = graphNode.name == selectedNode
		val corner = CornerRadius(8f * scale, 8f * scale)
		val bodyColor = when {
			graphNode.isStart -> Color(0xFF1E3A2A)
			graphNode.isEnd -> Color(0xFF3A1E1E)
			graphNode.isOutput -> Color(0xFF1E2A3A)
			else -> GodotColors.surface
		}
		drawRoundRect(color = bodyColor, topLeft = topLeft, size = size, cornerRadius = corner)
		drawRoundRect(
			color = if (graphNode.isStart || graphNode.isEnd) GodotColors.surfaceHi else GodotColors.surfaceLow,
			topLeft = topLeft,
			size = Size(size.width, graphNodeHeader * scale),
			cornerRadius = corner,
		)
		drawRoundRect(
			color = when {
				selected -> GodotColors.accentBright
				graphNode.isStart -> Color(0xFF57C27A)
				graphNode.isEnd -> Color(0xFFC25757)
				else -> GodotColors.borderLight
			},
			topLeft = topLeft,
			size = size,
			cornerRadius = corner,
			style = Stroke(width = if (selected) 2.4f * scale else 1.2f * scale),
		)
		val titleStyle = TextStyle(color = GodotColors.text, fontSize = (11f * zoom).sp, fontWeight = FontWeight.SemiBold)
		val captionStyle = TextStyle(color = GodotColors.textDim, fontSize = (8.5f * zoom).sp, fontFamily = FontFamily.Monospace)
		val title = textMeasurer.measure(AnnotatedString(graphNode.caption.ifEmpty { graphNode.name }), titleStyle)
		drawText(title, topLeft = Offset(topLeft.x + 10f * scale, topLeft.y + 5f * scale))
		val subtitle = if (graphNode.animation.isNotEmpty()) graphNode.animation else graphTypeLabel(graphNode.type)
		val caption = textMeasurer.measure(AnnotatedString(subtitle), captionStyle)
		drawText(caption, topLeft = Offset(topLeft.x + 10f * scale, topLeft.y + (graphNodeHeader - 12f) * scale))

		val handleColor = GodotColors.accentBright
		if (!graphNode.isStart && !graphNode.isOutput) {
			drawCircle(color = handleColor, radius = 6f * scale, center = Offset(topLeft.x, topLeft.y + graphNodeHeader / 2f * scale))
		}
		if (!graphNode.isEnd) {
			drawCircle(color = handleColor, radius = 6f * scale, center = Offset(topLeft.x + size.width, topLeft.y + graphNodeHeader / 2f * scale))
		}
		if (graph.isBlendTree) {
			graphNode.inputs.forEach { input ->
				val center = Offset(topLeft.x, topLeft.y + graphInputPortOffset(input.index) * scale)
				drawCircle(color = GodotColors.accentDim, radius = 5f * scale, center = center)
			}
		}
	}
}

@Composable
private fun GraphAddNodeDialog(
	graph: AnimationGraph,
	onDismiss: () -> Unit,
	onAdd: (type: String, name: String, animation: String) -> Unit,
) {
	var type by remember { mutableStateOf(graph.allowedTypes.firstOrNull() ?: "AnimationNodeAnimation") }
	var name by remember { mutableStateOf("") }
	var animation by remember { mutableStateOf(graph.animations.firstOrNull() ?: "") }
	GDialog("Adicionar nó", onDismiss) {
		Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GText("Tipo", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				graph.allowedTypes.forEach { candidate ->
					GChip(text = graphTypeLabel(candidate), selected = candidate == type, onClick = { type = candidate })
				}
			}
			GTextField(
				value = name,
				onValueChange = { name = it },
				placeholder = graphTypeLabel(type),
				modifier = Modifier.fillMaxWidth(),
			)
			if (type == "AnimationNodeAnimation") {
				GText("Animação", color = GodotColors.textDim, size = 10)
				if (graph.animations.isEmpty()) {
					GText("Nenhuma animação disponível no AnimationTree.", color = GodotColors.textDim, size = 10)
				} else {
					Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
						graph.animations.forEach { candidate ->
							GChip(text = candidate, selected = candidate == animation, onClick = { animation = candidate })
						}
					}
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Criar",
					selected = true,
					enabled = if (type == "AnimationNodeAnimation") graph.animations.isNotEmpty() && animation.isNotEmpty() else true,
					onClick = { onAdd(type, name.trim(), if (type == "AnimationNodeAnimation") animation else "") },
				)
			}
		}
	}
}

@Composable
private fun GraphConnectDialog(
	graph: AnimationGraph,
	source: String,
	onDismiss: () -> Unit,
	onConnect: (to: String, port: Int) -> Unit,
) {
	val targets = graph.nodes.filter { it.name != source && !it.isStart }
	GDialog("Conectar a partir de $source", onDismiss) {
		Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			if (targets.isEmpty()) {
				GText("Nenhum destino disponível.", color = GodotColors.textDim, size = 12)
			}
			targets.forEach { target ->
				Column(
					Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(8.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					GText(target.caption.ifEmpty { target.name }, size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
					if (graph.isBlendTree) {
						if (target.inputs.isEmpty()) {
							GText("Sem entradas.", color = GodotColors.textDim, size = 10)
						} else {
							Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
								target.inputs.forEach { input ->
									GChip(text = input.name.ifEmpty { "in ${input.index}" }, selected = false, onClick = { onConnect(target.name, input.index) })
								}
							}
						}
					} else {
						GButton("Conectar → ${target.name}", height = 28, selected = true, onClick = { onConnect(target.name, -1) })
					}
				}
			}
		}
	}
}

@Composable
private fun GraphAnimationDialog(
	animations: List<String>,
	nodeName: String,
	current: String,
	onDismiss: () -> Unit,
	onPick: (String) -> Unit,
) {
	var text by remember { mutableStateOf(current) }
	GDialog("Animação de $nodeName", onDismiss) {
		Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
			if (animations.isNotEmpty()) {
				Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					animations.forEach { candidate ->
						GChip(text = candidate, selected = candidate == text, onClick = { text = candidate })
					}
				}
			}
			GTextField(value = text, onValueChange = { text = it }, placeholder = "Nome da animação", modifier = Modifier.fillMaxWidth())
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton("OK", selected = true, enabled = text.isNotBlank(), onClick = { onPick(text) })
			}
		}
	}
}

@Composable
private fun GraphTransitionDialog(
	link: AnimationGraphLink,
	onDismiss: () -> Unit,
	onSave: (switchMode: Int, advanceMode: Int, condition: String, expression: String, xfade: Float, priority: Int) -> Unit,
) {
	var switchMode by remember { mutableIntStateOf(link.switchMode) }
	var advanceMode by remember { mutableIntStateOf(link.advanceMode) }
	var condition by remember { mutableStateOf(link.advanceCondition) }
	var expression by remember { mutableStateOf(link.advanceExpression) }
	var xfade by remember { mutableStateOf(link.xfade.toString()) }
	var priority by remember { mutableStateOf(link.priority.toString()) }
	GDialog("Transição ${link.from} → ${link.to}", onDismiss) {
		Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
			GText("Avanço", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GChip(text = "Desativado", selected = advanceMode == 0, onClick = { advanceMode = 0 })
				GChip(text = "Ativado", selected = advanceMode == 1, onClick = { advanceMode = 1 })
				GChip(text = "Automático", selected = advanceMode == 2, onClick = { advanceMode = 2 })
			}
			GText("Troca", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GChip(text = "Imediato", selected = switchMode == 0, onClick = { switchMode = 0 })
				GChip(text = "Sincronizar", selected = switchMode == 1, onClick = { switchMode = 1 })
				GChip(text = "No fim", selected = switchMode == 2, onClick = { switchMode = 2 })
			}
			GTextField(value = condition, onValueChange = { condition = it }, placeholder = "Condição (ex.: is_running)", modifier = Modifier.fillMaxWidth())
			GTextField(value = expression, onValueChange = { expression = it }, placeholder = "Expressão de avanço", modifier = Modifier.fillMaxWidth())
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GTextField(
					value = xfade,
					onValueChange = { xfade = it },
					modifier = Modifier.weight(1f),
					placeholder = "Crossfade (s)",
					keyboardType = KeyboardType.Number,
				)
				GTextField(
					value = priority,
					onValueChange = { priority = it },
					modifier = Modifier.weight(1f),
					placeholder = "Prioridade",
					keyboardType = KeyboardType.Number,
				)
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Salvar",
					selected = true,
					onClick = {
						onSave(
							switchMode,
							advanceMode,
							condition.trim(),
							expression.trim(),
							xfade.replace(",", ".").toFloatOrNull() ?: link.xfade,
							priority.toIntOrNull() ?: link.priority,
						)
					},
				)
			}
		}
	}
}

@Composable
private fun TreeStateProgress(position: Double, length: Double) {
	val fraction = (position / length).coerceIn(0.0, 1.0).toFloat()
	Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
		Box(
			Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(GodotColors.input),
		) {
			Box(
				Modifier.fillMaxWidth(fraction).height(4.dp).background(GodotColors.accentBright),
			)
		}
		Row(Modifier.fillMaxWidth()) {
			GText(formatAnimationTime(position), color = GodotColors.accentBright, size = 9, family = FontFamily.Monospace)
			Spacer(Modifier.weight(1f))
			GText(formatAnimationTime(length), color = GodotColors.textDim, size = 9, family = FontFamily.Monospace)
		}
	}
}

@Composable
private fun TreeParametersTab(node: AnimationNodeInfo, bridge: MobileBridge?, modifier: Modifier = Modifier) {
	val editable = node.parameters.filter { !it.readOnly }
	val readOnly = node.parameters.filter { it.readOnly }
	if (editable.isEmpty() && readOnly.isEmpty()) {
		Box(modifier, contentAlignment = Alignment.Center) {
			GText("Nenhum parâmetro exposto por este AnimationTree.", color = GodotColors.textDim, size = 12)
		}
		return
	}
	LazyColumn(modifier) {
		items(editable, key = { it.name }) { parameter ->
			TreeParameterRow(node.id, parameter, bridge)
			GDivider()
		}
		if (readOnly.isNotEmpty()) {
			item {
				Row(
					Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 10.dp, vertical = 6.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(6.dp),
				) {
					GodotIcon("Info", Modifier.size(12.dp), 0.6f)
					GText("Somente leitura", color = GodotColors.textDim, size = 10)
				}
			}
			items(readOnly, key = { "readonly-${it.name}" }) { parameter ->
				Row(
					Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 10.dp, vertical = 7.dp),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GText(
						parameter.name.removePrefix("parameters/"),
						Modifier.weight(1f),
						color = GodotColors.textDim,
						size = 11,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
					GText(
						parameter.value,
						color = GodotColors.textDisabled,
						size = 10,
						family = FontFamily.Monospace,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
				GDivider()
			}
		}
	}
}

@Composable
private fun TreeParameterRow(nodeId: String, parameter: AnimationTreeParameter, bridge: MobileBridge?) {
	val isBool = parameter.type == "bool"
	val numeric = parameter.type == "int" || parameter.type == "float"
	var text by remember(parameter.name, parameter.value) { mutableStateOf(parameter.value) }
	Column(
		Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 10.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(5.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GText(
				parameter.name.removePrefix("parameters/"),
				Modifier.weight(1f),
				size = 12,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
			GText(parameter.type, color = GodotColors.textDim, size = 9)
		}
		if (isBool) {
			GCheckbox(
				checked = text == "true",
				onChange = { checked -> bridge?.setAnimationTreeParameter(nodeId, parameter.name, checked.toString()) },
			)
		} else {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GTextField(
					value = text,
					onValueChange = { text = it },
					modifier = Modifier.weight(1f),
					keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
					textStyle = TextStyle(fontSize = 12.sp, color = GodotColors.text, fontFamily = FontFamily.Monospace),
					onDone = { bridge?.setAnimationTreeParameter(nodeId, parameter.name, text) },
				)
				GIconButton(
					"GuiChecked",
					"Aplicar parâmetro",
					size = 32,
					iconSize = 15,
					selected = text != parameter.value,
					enabled = text != parameter.value,
					onClick = { bridge?.setAnimationTreeParameter(nodeId, parameter.name, text) },
				)
			}
		}
	}
}

@Composable
private fun TreeTimelineTab(
	node: AnimationNodeInfo,
	detail: AnimationDetail?,
	selectedAnimation: String?,
	onSelectAnimation: (String) -> Unit,
	bridge: MobileBridge?,
	onOpenCreate: () -> Unit,
	onOpenDelete: () -> Unit,
	onOpenFrames: () -> Unit,
	onOpenLength: () -> Unit,
	onOpenTrack: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val animations = node.animations
	Column(modifier) {
		if (animations.isEmpty()) {
			Column(
				Modifier.fillMaxWidth().padding(20.dp),
				horizontalAlignment = Alignment.CenterHorizontally,
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				GText("Este AnimationTree ainda não possui animações.", color = GodotColors.textDim, size = 12)
				Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					GButton("Criar animação…", icon = "Add", selected = true, onClick = onOpenCreate)
					GButton("Criar por frames…", icon = "Sprite2D", onClick = onOpenFrames)
				}
			}
			return@Column
		}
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
					onClick = { onSelectAnimation(animation.name) },
				)
			}
		}
		GDivider()
		val loop = detail?.loop ?: animations.firstOrNull { it.name == selectedAnimation }?.loop ?: 0
		val length = detail?.length ?: animations.firstOrNull { it.name == selectedAnimation }?.length ?: 0.0
		Row(
			Modifier.fillMaxWidth().height(44.dp).background(GodotColors.surfaceLow)
				.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(4.dp),
		) {
			GIconButton(
				"Add",
				"Nova trilha",
				size = 32,
				iconSize = 15,
				enabled = selectedAnimation != null,
				onClick = onOpenTrack,
			)
			GChip(
				text = "Duração ${formatAnimationTime(length)}",
				selected = false,
				enabled = selectedAnimation != null,
				onClick = onOpenLength,
			)
			GChip(
				text = animationLoopLabel(loop),
				selected = loop != 0,
				enabled = selectedAnimation != null,
				onClick = {
					selectedAnimation?.let { bridge?.setAnimationLoop(node.id, it, (loop + 1) % 3) }
				},
			)
			GButton("Frames", icon = "Sprite2D", height = 30, selected = true, onClick = onOpenFrames)
			GIconButton(
				"Remove",
				"Excluir animação",
				size = 32,
				iconSize = 15,
				tint = GodotColors.danger,
				enabled = selectedAnimation != null,
				onClick = onOpenDelete,
			)
			GIconButton("Reload", "Atualizar animações", size = 32, iconSize = 15, onClick = { bridge?.requestAnimation() })
		}
		GDivider()
		val nodeId = node.id
		AnimationTimeline(
			detail = detail,
			playback = null,
			modifier = Modifier.weight(1f).fillMaxWidth(),
			onSeek = {},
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

private fun animationAdvanceLabel(mode: Int): String = when (mode) {
	0 -> "manual"
	1 -> "condição"
	else -> "automático"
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
