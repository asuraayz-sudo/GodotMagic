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

private fun graphNodeTitle(node: AnimationGraphNode): String =
	if (node.isOutput) "Output" else node.name.ifEmpty { node.caption }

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
	graph.blendSpace?.let { space ->
		BlendSpaceEditor(
			graph = graph,
			space = space,
			path = path,
			onNavigate = onNavigate,
			bridge = bridge,
			modifier = modifier,
		)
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
							val startZoom = zoomState.value
							val startPan = panState.value
							val startScale = startZoom * density
							fun toWorldAt(point: Offset, zoomValue: Float, panValue: Offset): Offset {
								val scaleValue = zoomValue * density
								return Offset((point.x - panValue.x) / scaleValue, (point.y - panValue.y) / scaleValue)
							}
							fun rectOf(name: String): Rect {
								val graphNode = currentGraph.nodes.firstOrNull { it.name == name } ?: return Rect.Zero
								val position = positions[name] ?: Offset(graphNode.x, graphNode.y)
								return Rect(position, Size(graphNodeWidth, graphNodeHeight(graphNode.inputs.size)))
							}
							val startScreen = down.position
							val startWorld = toWorldAt(startScreen, startZoom, startPan)
							val handleRadius = 24f / startScale
							val handleNode = currentGraph.nodes.firstOrNull { graphNode ->
								if (graphNode.isEnd) {
									return@firstOrNull false
								}
								val rect = rectOf(graphNode.name)
								val handle = Offset(rect.right, rect.top + graphNodeHeader / 2f)
								(handle - startWorld).getDistance() <= handleRadius
							}
							val hitNode = if (handleNode == null) {
								currentGraph.nodes.firstOrNull { rectOf(it.name).contains(startWorld) }
							} else {
								null
							}
							var hitLink: Int? = null
							if (handleNode == null && hitNode == null) {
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
									if (graphDistanceToSegment(startWorld, start, end) <= 14f / startScale) {
										hitLink = index
									}
								}
							}
							if (hitLink != null) {
								selectedLink = hitLink
								selectedNode = null
								return@awaitEachGesture
							}
							val handleNodeName = handleNode?.name
							val hitNodeName = hitNode?.name
							val hitNodeIsStart = hitNode?.isStart ?: false
							val hitNodeIsEnd = hitNode?.isEnd ?: false
							val grab = if (hitNode != null) startWorld - rectOf(hitNode.name).topLeft else Offset.Zero
							val active = mutableMapOf<Any, Offset>()
							active[down.id] = down.position
							var pinching = false
							var lastCentroid = Offset.Zero
							var lastDistance = 0f
							var previousScreen = startScreen
							var lastWorld = startWorld
							var moved = false
							while (true) {
								val event = awaitPointerEvent()
								event.changes.forEach { change ->
									if (change.pressed) {
										active[change.id] = change.position
									} else {
										active.remove(change.id)
									}
								}
								if (active.size >= 2) {
									val points = active.values.toList()
									if (points.size >= 2) {
										val a = points[0]
										val b = points[1]
										val centroid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
										val distance = (a - b).getDistance()
										if (!pinching) {
											pinching = true
											lastCentroid = centroid
											lastDistance = distance
										} else {
											val oldZoom = zoomState.value
											val oldPan = panState.value
											val factor = if (lastDistance > 1f) distance / lastDistance else 1f
											val newZoom = (oldZoom * factor).coerceIn(0.25f, 3f)
											val oldScale = oldZoom * density
											val anchor = Offset((centroid.x - oldPan.x) / oldScale, (centroid.y - oldPan.y) / oldScale)
											val newScale = newZoom * density
											val anchoredPan = Offset(centroid.x - anchor.x * newScale, centroid.y - anchor.y * newScale)
											zoom = newZoom
											pan = anchoredPan + (centroid - lastCentroid)
											lastCentroid = centroid
											lastDistance = distance
											moved = true
										}
										event.changes.forEach { change -> if (change.pressed) change.consume() }
										if (active.size < 2) {
											return@awaitEachGesture
										}
										continue
									}
								}
								if (pinching) {
									return@awaitEachGesture
								}
								val change = event.changes.firstOrNull { it.id == down.id } ?: continue
								val screen = change.position
								val world = toWorldAt(screen, zoomState.value, panState.value)
								if ((screen - startScreen).getDistance() > 8f) {
									moved = true
								}
								lastWorld = world
								change.consume()
								val released = !change.pressed
								when {
									handleNodeName != null -> {
										if (released) {
											if (moved) {
												val target = currentGraph.nodes.firstOrNull { graphNode ->
													graphNode.name != handleNodeName && !graphNode.isStart && rectOf(graphNode.name).contains(lastWorld)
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
													bridge?.connectAnimationGraph(currentGraph.id, currentGraph.path, handleNodeName, target.name, port)
												}
											}
											return@awaitEachGesture
										}
									}
									hitNodeName != null -> {
										if (moved && !hitNodeIsStart && !hitNodeIsEnd) {
											positions[hitNodeName] = world - grab
										}
										if (released) {
											if (moved) {
												if (!hitNodeIsStart && !hitNodeIsEnd) {
													positions[hitNodeName]?.let { position ->
														bridge?.moveAnimationGraphNode(currentGraph.id, currentGraph.path, hitNodeName, position.x, position.y)
													}
												}
											} else {
												selectedNode = hitNodeName
												selectedLink = null
											}
											return@awaitEachGesture
										}
									}
									else -> {
										val delta = screen - previousScreen
										previousScreen = screen
										if (delta.getDistance() > 0.5f) {
											moved = true
										}
										pan = pan + delta
										if (released) {
											if (!moved) {
												selectedNode = null
												selectedLink = null
											}
											return@awaitEachGesture
										}
									}
								}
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
				GText(graphNodeTitle(selectedNodeInfo), color = GodotColors.accentBright, size = 12, maxLines = 1)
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
				expressionBase = node.advanceExpressionBaseNode,
				onDismiss = { transitionTarget = null },
				onSave = { switchMode, advanceMode, condition, expression, xfade, priority ->
					bridge?.setAnimationGraphTransition(graph.id, graph.path, link.from, link.to, switchMode, advanceMode, condition, expression, xfade, priority)
					transitionTarget = null
				},
			)
		}
	}
}

private fun blendClamp(value: Float, low: Float, high: Float): Float {
	val lo = min(low, high)
	val hi = max(low, high)
	return value.coerceIn(lo, hi)
}

private fun snapBlendValue(value: Float, step: Float): Float =
	if (step > 0f) (value / step).roundToInt() * step else value

private fun blendModeLabel(mode: Int): String = when (mode) {
	1 -> "Discreto"
	2 -> "Discreto carry"
	else -> "Interpolado"
}

private fun syncModeLabel(mode: Int): String = when (mode) {
	1 -> "Independente"
	2 -> "Cíclico mutável"
	3 -> "Cíclico constante"
	else -> "Nenhum"
}

@Composable
private fun BlendSpaceEditor(
	graph: AnimationGraph,
	space: AnimationBlendSpace,
	path: List<String>,
	onNavigate: (List<String>) -> Unit,
	bridge: MobileBridge?,
	modifier: Modifier = Modifier,
) {
	val density = LocalDensity.current.density
	val textMeasurer = rememberTextMeasurer()
	var canvasSize by remember { mutableStateOf(IntSize.Zero) }
	var selectedIndex by remember(graph.id, graph.path) { mutableIntStateOf(-1) }
	var showAdd by remember(graph.id, graph.path) { mutableStateOf(false) }
	var showSettings by remember(graph.id, graph.path) { mutableStateOf(false) }
	var animationTarget by remember(graph.id, graph.path) { mutableStateOf<Int?>(null) }
	val localPositions = remember(graph.id, graph.path, space.points) {
		mutableStateMapOf<Int, Offset>().apply { space.points.forEach { put(it.index, Offset(it.x, it.y)) } }
	}
	LaunchedEffect(space.points) {
		space.points.forEach { point ->
			if (!localPositions.containsKey(point.index)) {
				localPositions[point.index] = Offset(point.x, point.y)
			}
		}
	}
	val selectedPoint = space.points.firstOrNull { it.index == selectedIndex }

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
				GChip(text = "Raiz", selected = false, onClick = { onNavigate(emptyList()) })
				path.forEachIndexed { index, segment ->
					GText("/", color = GodotColors.textDim, size = 10)
					GChip(text = segment, selected = index == path.lastIndex, onClick = { onNavigate(path.take(index + 1)) })
				}
			}
			GText(if (space.is2d) "BlendSpace2D" else "BlendSpace1D", color = GodotColors.textDim, size = 9, family = FontFamily.Monospace)
			GIconButton("Add", "Adicionar ponto", size = 30, iconSize = 15, selected = true, onClick = { showAdd = true })
			GIconButton("Edit", "Ajustes do blend space", size = 30, iconSize = 15, onClick = { showSettings = true })
		}
		GDivider()
		Box(Modifier.weight(1f).fillMaxWidth()) {
			Canvas(
				Modifier
					.fillMaxSize()
					.clipToBounds()
					.background(GodotColors.base)
					.onSizeChanged { canvasSize = it }
					.pointerInput(graph.id, graph.path, space) {
						awaitEachGesture {
							val down = awaitFirstDown(requireUnconsumed = false)
							val area = Size(canvasSize.width.toFloat(), canvasSize.height.toFloat())
							if (area.width <= 0f || area.height <= 0f) {
								return@awaitEachGesture
							}
							val pad = 28f * density
							val rangeX = (space.maxX - space.minX).coerceAtLeast(0.001f)
							val rangeY = (space.maxY - space.minY).coerceAtLeast(0.001f)
							val fitScale = if (space.is2d) {
								min((area.width - 2f * pad) / rangeX, (area.height - 2f * pad) / rangeY)
							} else {
								(area.width - 2f * pad) / rangeX
							}.coerceAtLeast(1f)
							val contentW = rangeX * fitScale
							val contentH = if (space.is2d) rangeY * fitScale else 0f
							val originX = (area.width - contentW) / 2f
							val originY = if (space.is2d) (area.height - contentH) / 2f else area.height / 2f
							fun toScreen(point: Offset): Offset = if (space.is2d) {
								Offset(originX + (point.x - space.minX) * fitScale, originY + (space.maxY - point.y) * fitScale)
							} else {
								Offset(originX + (point.x - space.minX) * fitScale, originY)
							}
							fun toWorld(point: Offset): Offset {
								val x = space.minX + (point.x - originX) / fitScale
								val y = if (space.is2d) space.maxY - (point.y - originY) / fitScale else 0f
								return Offset(x, y)
							}
							var hit = -1
							space.points.forEach { point ->
								val position = localPositions[point.index] ?: Offset(point.x, point.y)
								if ((toScreen(position) - down.position).getDistance() <= 26f * density) {
									hit = point.index
								}
							}
							if (hit < 0) {
								selectedIndex = -1
								return@awaitEachGesture
							}
							selectedIndex = hit
							var moved = false
							var lastWorld = toWorld(down.position)
							while (true) {
								val event = awaitPointerEvent()
								val change = event.changes.firstOrNull { it.id == down.id } ?: break
								if ((change.position - down.position).getDistance() > 4f) {
									moved = true
								}
								if (moved) {
									val raw = toWorld(change.position)
									val x = snapBlendValue(raw.x, space.snapX).let { blendClamp(it, space.minX, space.maxX) }
									val y = if (space.is2d) snapBlendValue(raw.y, space.snapY).let { blendClamp(it, space.minY, space.maxY) } else 0f
									lastWorld = Offset(x, y)
									localPositions[hit] = lastWorld
								}
								change.consume()
								if (!change.pressed) {
									if (moved) {
										bridge?.moveAnimationGraphPoint(graph.id, graph.path, hit, lastWorld.x, lastWorld.y)
									}
									break
								}
							}
						}
					},
			) {
				if (space.is2d) {
					drawBlendSpace2D(space, localPositions, selectedIndex, textMeasurer, density)
				} else {
					drawBlendSpace1D(space, localPositions, selectedIndex, textMeasurer, density)
				}
			}
		}
		if (selectedPoint != null) {
			Row(
				Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp).horizontalScroll(rememberScrollState()),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(6.dp),
			) {
				Column(Modifier.weight(1f)) {
					GText(selectedPoint.name.ifEmpty { selectedPoint.animation.ifEmpty { "Ponto ${selectedPoint.index}" } }, color = GodotColors.accentBright, size = 12, maxLines = 1)
					GText(selectedPoint.animation.ifEmpty { graphTypeLabel(selectedPoint.type) }, color = GodotColors.textDim, size = 9, maxLines = 1)
				}
				GButton("Animação", icon = "Animation", height = 30, onClick = { animationTarget = selectedPoint.index })
				GButton(
					"Excluir",
					icon = "Close",
					height = 30,
					danger = true,
					onClick = {
						bridge?.removeAnimationGraphPoint(graph.id, graph.path, selectedPoint.index)
						selectedIndex = -1
					},
				)
			}
		} else {
			Row(
				Modifier.fillMaxWidth().background(GodotColors.surfaceLow).padding(horizontal = 8.dp, vertical = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				GText(
					if (space.points.isEmpty()) {
						"Nenhum ponto ainda — toque em + para adicionar uma animação."
					} else {
						"Arraste um ponto para ajustar o blend. Toque em Ajustes para configurar o espaço."
					},
					color = GodotColors.textDim,
					size = 10,
					maxLines = 2,
					overflow = TextOverflow.Ellipsis,
				)
			}
		}
	}

	if (showAdd) {
		BlendPointDialog(
			animations = graph.animations,
			is2d = space.is2d,
			onDismiss = { showAdd = false },
			onAdd = { animation, name, x, y ->
				bridge?.addAnimationGraphPoint(
					graph.id,
					graph.path,
					animation,
					name,
					x.let { blendClamp(it, space.minX, space.maxX) },
					y.let { blendClamp(it, space.minY, space.maxY) },
				)
				showAdd = false
			},
		)
	}
	if (showSettings) {
		BlendSpaceSettingsDialog(
			space = space,
			onDismiss = { showSettings = false },
			onSave = { minX, minY, maxX, maxY, snapX, snapY, blendMode, syncMode, cyclicLength, xLabel, yLabel, autoTriangles ->
				bridge?.setAnimationGraphBlendSpace(
					graph.id,
					graph.path,
					minX,
					minY,
					maxX,
					maxY,
					snapX,
					snapY,
					blendMode,
					syncMode,
					cyclicLength,
					xLabel,
					yLabel,
					autoTriangles,
				)
				showSettings = false
			},
		)
	}
	animationTarget?.let { index ->
		val point = space.points.firstOrNull { it.index == index }
		GraphAnimationDialog(
			animations = graph.animations,
			nodeName = point?.name ?: "ponto $index",
			current = point?.animation.orEmpty(),
			onDismiss = { animationTarget = null },
			onPick = { animation ->
				bridge?.setAnimationGraphPointAnimation(graph.id, graph.path, index, animation)
				animationTarget = null
			},
		)
	}
}

private fun DrawScope.drawBlendSpace2D(
	space: AnimationBlendSpace,
	positions: Map<Int, Offset>,
	selectedIndex: Int,
	textMeasurer: androidx.compose.ui.text.TextMeasurer,
	density: Float,
) {
	val pad = 28f * density
	val rangeX = (space.maxX - space.minX).coerceAtLeast(0.001f)
	val rangeY = (space.maxY - space.minY).coerceAtLeast(0.001f)
	val fitScale = min((size.width - 2f * pad) / rangeX, (size.height - 2f * pad) / rangeY).coerceAtLeast(1f)
	val contentW = rangeX * fitScale
	val contentH = rangeY * fitScale
	val originX = (size.width - contentW) / 2f
	val originY = (size.height - contentH) / 2f
	fun toScreen(point: Offset): Offset =
		Offset(originX + (point.x - space.minX) * fitScale, originY + (space.maxY - point.y) * fitScale)
	val gridColor = GodotColors.border.copy(alpha = 0.45f)
	for (i in 0..4) {
		val fx = originX + contentW * (i / 4f)
		val fy = originY + contentH * (i / 4f)
		drawLine(gridColor, Offset(fx, originY), Offset(fx, originY + contentH), 1f * density)
		drawLine(gridColor, Offset(originX, fy), Offset(originX + contentW, fy), 1f * density)
	}
	drawRect(
		color = GodotColors.borderLight,
		topLeft = Offset(originX, originY),
		size = Size(contentW, contentH),
		style = Stroke(1.4f * density),
	)
	space.triangles.forEach { triangle ->
		val a = space.points.firstOrNull { it.index == triangle.a }
		val b = space.points.firstOrNull { it.index == triangle.b }
		val c = space.points.firstOrNull { it.index == triangle.c }
		if (a != null && b != null && c != null) {
			val pa = toScreen(positions[a.index] ?: Offset(a.x, a.y))
			val pb = toScreen(positions[b.index] ?: Offset(b.x, b.y))
			val pc = toScreen(positions[c.index] ?: Offset(c.x, c.y))
			val color = GodotColors.accent.copy(alpha = 0.3f)
			drawLine(color, pa, pb, 1.6f * density)
			drawLine(color, pb, pc, 1.6f * density)
			drawLine(color, pc, pa, 1.6f * density)
		}
	}
	val labelStyle = TextStyle(color = GodotColors.text, fontSize = 10.sp, fontWeight = FontWeight.Medium)
	space.points.forEach { point ->
		val screen = toScreen(positions[point.index] ?: Offset(point.x, point.y))
		val selected = point.index == selectedIndex
		drawCircle(if (selected) GodotColors.accentBright else GodotColors.accent, radius = (if (selected) 12f else 9f) * density, center = screen)
		drawCircle(GodotColors.base, radius = 3.5f * density, center = screen)
		val label = point.animation.ifEmpty { point.name }
		if (label.isNotEmpty()) {
			val measured = textMeasurer.measure(AnnotatedString(label), labelStyle)
			val left = (screen.x - measured.size.width / 2f).coerceIn(2f, (size.width - measured.size.width - 2f).coerceAtLeast(2f))
			val top = (screen.y - 26f * density).coerceAtLeast(2f)
			drawText(measured, topLeft = Offset(left, top))
		}
	}
	val axisStyle = TextStyle(color = GodotColors.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
	val xText = textMeasurer.measure(AnnotatedString("${space.xLabel}  ${space.minX} … ${space.maxX}"), axisStyle)
	drawText(xText, topLeft = Offset(originX, originY + contentH + 4f * density))
	val yText = textMeasurer.measure(AnnotatedString("${space.yLabel}  ${space.minY} … ${space.maxY}"), axisStyle)
	drawText(yText, topLeft = Offset(originX, (originY - 18f * density).coerceAtLeast(0f)))
}

private fun DrawScope.drawBlendSpace1D(
	space: AnimationBlendSpace,
	positions: Map<Int, Offset>,
	selectedIndex: Int,
	textMeasurer: androidx.compose.ui.text.TextMeasurer,
	density: Float,
) {
	val pad = 28f * density
	val range = (space.maxX - space.minX).coerceAtLeast(0.001f)
	val fitScale = ((size.width - 2f * pad) / range).coerceAtLeast(1f)
	val contentW = range * fitScale
	val originX = (size.width - contentW) / 2f
	val y = size.height / 2f
	fun toScreenX(value: Float): Float = originX + (value - space.minX) * fitScale
	drawLine(
		GodotColors.borderLight,
		Offset(originX, y),
		Offset(originX + contentW, y),
		2f * density,
	)
	val tickStyle = TextStyle(color = GodotColors.textDim, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
	for (i in 0..4) {
		val fraction = i / 4f
		val x = originX + contentW * fraction
		drawLine(GodotColors.border, Offset(x, y - 8f * density), Offset(x, y + 8f * density), 1.2f * density)
		val value = space.minX + range * fraction
		val text = textMeasurer.measure(AnnotatedString(value.toString()), tickStyle)
		drawText(text, topLeft = Offset(x - text.size.width / 2f, y + 12f * density))
	}
	val labelStyle = TextStyle(color = GodotColors.text, fontSize = 10.sp, fontWeight = FontWeight.Medium)
	space.points.forEach { point ->
		val x = toScreenX((positions[point.index] ?: Offset(point.x, point.y)).x)
		val selected = point.index == selectedIndex
		drawCircle(if (selected) GodotColors.accentBright else GodotColors.accent, radius = (if (selected) 12f else 9f) * density, center = Offset(x, y))
		drawCircle(GodotColors.base, radius = 3.5f * density, center = Offset(x, y))
		val label = point.animation.ifEmpty { point.name }
		if (label.isNotEmpty()) {
			val measured = textMeasurer.measure(AnnotatedString(label), labelStyle)
			val left = (x - measured.size.width / 2f).coerceIn(2f, (size.width - measured.size.width - 2f).coerceAtLeast(2f))
			drawText(measured, topLeft = Offset(left, (y - 30f * density).coerceAtLeast(2f)))
		}
	}
	val axisStyle = TextStyle(color = GodotColors.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
	val title = textMeasurer.measure(AnnotatedString("${space.xLabel}  ${space.minX} … ${space.maxX}"), axisStyle)
	drawText(title, topLeft = Offset(originX, (y - 54f * density).coerceAtLeast(2f)))
}

@Composable
private fun BlendPointDialog(
	animations: List<String>,
	is2d: Boolean,
	onDismiss: () -> Unit,
	onAdd: (animation: String, name: String, x: Float, y: Float) -> Unit,
) {
	var animation by remember { mutableStateOf(animations.firstOrNull().orEmpty()) }
	var name by remember { mutableStateOf("") }
	var x by remember { mutableStateOf("0") }
	var y by remember { mutableStateOf("0") }
	GDialog("Adicionar ponto", onDismiss) {
		Column(
			Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			GText("Animação", color = GodotColors.textDim, size = 10)
			if (animations.isEmpty()) {
				GText("Nenhuma animação disponível no AnimationTree.", color = GodotColors.textDim, size = 10)
			} else {
				Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					animations.forEach { candidate ->
						GChip(text = candidate, selected = candidate == animation, onClick = { animation = candidate })
					}
				}
			}
			GTextField(value = name, onValueChange = { name = it }, placeholder = "Nome do ponto (opcional)", modifier = Modifier.fillMaxWidth())
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GTextField(
					value = x,
					onValueChange = { x = it },
					modifier = Modifier.weight(1f),
					placeholder = "Posição X",
					keyboardType = KeyboardType.Text,
				)
				if (is2d) {
					GTextField(
						value = y,
						onValueChange = { y = it },
						modifier = Modifier.weight(1f),
						placeholder = "Posição Y",
						keyboardType = KeyboardType.Text,
					)
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Adicionar",
					selected = true,
					enabled = animations.isNotEmpty() && animation.isNotEmpty(),
					onClick = {
						onAdd(
							animation,
							name.trim(),
							x.replace(",", ".").toFloatOrNull() ?: 0f,
							y.replace(",", ".").toFloatOrNull() ?: 0f,
						)
					},
				)
			}
		}
	}
}

@Composable
private fun BlendSpaceSettingsDialog(
	space: AnimationBlendSpace,
	onDismiss: () -> Unit,
	onSave: (minX: Float, minY: Float, maxX: Float, maxY: Float, snapX: Float, snapY: Float, blendMode: Int, syncMode: Int, cyclicLength: Float, xLabel: String, yLabel: String, autoTriangles: Boolean) -> Unit,
) {
	var minX by remember { mutableStateOf(space.minX.toString()) }
	var minY by remember { mutableStateOf(space.minY.toString()) }
	var maxX by remember { mutableStateOf(space.maxX.toString()) }
	var maxY by remember { mutableStateOf(space.maxY.toString()) }
	var snapX by remember { mutableStateOf(space.snapX.toString()) }
	var snapY by remember { mutableStateOf(space.snapY.toString()) }
	var blendMode by remember { mutableIntStateOf(space.blendMode) }
	var syncMode by remember { mutableIntStateOf(space.syncMode) }
	var cyclicLength by remember { mutableStateOf(space.cyclicLength.toString()) }
	var xLabel by remember { mutableStateOf(space.xLabel) }
	var yLabel by remember { mutableStateOf(space.yLabel) }
	var autoTriangles by remember { mutableStateOf(space.autoTriangles) }
	GDialog("Ajustes do ${if (space.is2d) "BlendSpace2D" else "BlendSpace1D"}", onDismiss) {
		Column(
			Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(10.dp),
		) {
			GText("Limites", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GTextField(value = minX, onValueChange = { minX = it }, modifier = Modifier.weight(1f), placeholder = "Mín X")
				GTextField(value = maxX, onValueChange = { maxX = it }, modifier = Modifier.weight(1f), placeholder = "Máx X")
			}
			if (space.is2d) {
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					GTextField(value = minY, onValueChange = { minY = it }, modifier = Modifier.weight(1f), placeholder = "Mín Y")
					GTextField(value = maxY, onValueChange = { maxY = it }, modifier = Modifier.weight(1f), placeholder = "Máx Y")
				}
			}
			GText("Snap", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GTextField(value = snapX, onValueChange = { snapX = it }, modifier = Modifier.weight(1f), placeholder = "Snap X")
				if (space.is2d) {
					GTextField(value = snapY, onValueChange = { snapY = it }, modifier = Modifier.weight(1f), placeholder = "Snap Y")
				}
			}
			GText("Modo de blend", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				for (mode in 0..2) {
					GChip(text = blendModeLabel(mode), selected = blendMode == mode, onClick = { blendMode = mode })
				}
			}
			GText("Sincronização", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				for (mode in 0..3) {
					GChip(text = syncModeLabel(mode), selected = syncMode == mode, onClick = { syncMode = mode })
				}
			}
			GTextField(
				value = cyclicLength,
				onValueChange = { cyclicLength = it },
				modifier = Modifier.fillMaxWidth(),
				placeholder = "Duração do ciclo (s)",
				keyboardType = KeyboardType.Number,
			)
			GText("Rótulos", color = GodotColors.textDim, size = 10)
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				GTextField(value = xLabel, onValueChange = { xLabel = it }, modifier = Modifier.weight(1f), placeholder = "Rótulo X")
				if (space.is2d) {
					GTextField(value = yLabel, onValueChange = { yLabel = it }, modifier = Modifier.weight(1f), placeholder = "Rótulo Y")
				}
			}
			if (space.is2d) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					GCheckbox(checked = autoTriangles, onChange = { autoTriangles = it })
					GText("Triângulos automáticos", size = 12)
				}
			}
			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Row(Modifier.weight(1f)) {}
				GButton("Cancelar", onClick = onDismiss)
				GButton(
					"Salvar",
					selected = true,
					onClick = {
						onSave(
							minX.replace(",", ".").toFloatOrNull() ?: space.minX,
							if (space.is2d) minY.replace(",", ".").toFloatOrNull() ?: space.minY else 0f,
							maxX.replace(",", ".").toFloatOrNull() ?: space.maxX,
							if (space.is2d) maxY.replace(",", ".").toFloatOrNull() ?: space.maxY else 0f,
							snapX.replace(",", ".").toFloatOrNull() ?: space.snapX,
							if (space.is2d) snapY.replace(",", ".").toFloatOrNull() ?: space.snapY else 0f,
							blendMode,
							syncMode,
							cyclicLength.replace(",", ".").toFloatOrNull() ?: space.cyclicLength,
							xLabel.trim(),
							yLabel.trim(),
							autoTriangles,
						)
					},
				)
			}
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
		val title = textMeasurer.measure(AnnotatedString(graphNodeTitle(graphNode)), titleStyle)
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
					GText(graphNodeTitle(target), size = 12, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
	expressionBase: String,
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
			GText("Condição de avanço (parâmetro booleano)", color = GodotColors.textDim, size = 10)
			GTextField(value = condition, onValueChange = { condition = it }, placeholder = "ex.: is_running", modifier = Modifier.fillMaxWidth())
			GText("Expressão de avanço (ex.: is_walking && !is_idle)", color = GodotColors.textDim, size = 10)
			GTextField(
				value = expression,
				onValueChange = { expression = it },
				placeholder = "ex.: velocity.length() > 0.1",
				modifier = Modifier.fillMaxWidth(),
				singleLine = false,
				textStyle = TextStyle(fontSize = 12.sp, color = GodotColors.text, fontFamily = FontFamily.Monospace),
			)
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GodotIcon("Info", Modifier.size(11.dp), 0.6f)
				GText(
					if (advanceMode == 2) {
						"Nó base: ${expressionBase.ifEmpty { "." }} (ajuste em Parâmetros → Expressões)"
					} else {
						"Use Avanço = Automático para avaliar a condição/expressão."
					},
					color = GodotColors.textDim,
					size = 9,
				)
			}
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
	LazyColumn(modifier) {
		item(key = "expression-base") {
			TreeExpressionBaseRow(node, bridge)
			GDivider()
		}
		if (editable.isEmpty() && readOnly.isEmpty()) {
			item {
				Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
					GText("Nenhum parâmetro exposto por este AnimationTree.", color = GodotColors.textDim, size = 12)
				}
			}
		}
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
private fun TreeExpressionBaseRow(node: AnimationNodeInfo, bridge: MobileBridge?) {
	var text by remember(node.id, node.advanceExpressionBaseNode) { mutableStateOf(node.advanceExpressionBaseNode) }
	val changed = text.trim().ifEmpty { "." } != node.advanceExpressionBaseNode
	Column(
		Modifier.fillMaxWidth().background(GodotColors.base).padding(horizontal = 10.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(5.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GodotIcon("Info", Modifier.size(12.dp), 0.7f)
			GText("Expressões de avanço", Modifier.weight(1f), size = 12, weight = FontWeight.SemiBold)
		}
		GText(
			"Nó base das expressões (NodePath). Ex.: .. ou ../Player. As expressões são definidas nas transições, na aba Grafo.",
			color = GodotColors.textDim,
			size = 10,
		)
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			GTextField(
				value = text,
				onValueChange = { text = it },
				modifier = Modifier.weight(1f),
				placeholder = ".",
				textStyle = TextStyle(fontSize = 12.sp, color = GodotColors.text, fontFamily = FontFamily.Monospace),
				onDone = { bridge?.setAnimationTreeExpressionBaseNode(node.id, text.trim().ifEmpty { "." }) },
			)
			GIconButton(
				"GuiChecked",
				"Aplicar nó base das expressões",
				size = 32,
				iconSize = 15,
				selected = changed,
				enabled = changed,
				onClick = { bridge?.setAnimationTreeExpressionBaseNode(node.id, text.trim().ifEmpty { "." }) },
			)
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
