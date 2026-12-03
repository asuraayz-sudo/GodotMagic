package org.godotengine.editor.mobile

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class Editor2DMode { SELECT, MOVE, ROTATE, SCALE, PAN }

private fun parseGodotColor(text: String): Color {
	val hex = text.removePrefix("#")
	if (hex.length < 6) return Color.White
	return try {
		val r = hex.substring(0, 2).toInt(16)
		val g = hex.substring(2, 4).toInt(16)
		val b = hex.substring(4, 6).toInt(16)
		val a = if (hex.length >= 8) hex.substring(6, 8).toInt(16) else 255
		Color(r, g, b, a)
	} catch (_: Exception) {
		Color.White
	}
}

private fun nodeBounds(node: Scene2DNode): Rect {
	if (node.width <= 0f || node.height <= 0f) {
		val half = 9f
		return Rect(-half, -half, half, half)
	}
	val left = if (node.centered) -node.width / 2f + node.offsetX else node.offsetX
	val top = if (node.centered) -node.height / 2f + node.offsetY else node.offsetY
	return Rect(left, top, left + node.width, top + node.height)
}

private fun nodeLocalToScene(node: Scene2DNode, point: Offset): Offset {
	val sx = point.x * node.scaleX
	val sy = point.y * node.scaleY
	val c = cos(node.rotation)
	val s = sin(node.rotation)
	return Offset(node.x + sx * c - sy * s, node.y + sx * s + sy * c)
}

private fun sceneToNode(node: Scene2DNode, point: Offset): Offset {
	val dx = point.x - node.x
	val dy = point.y - node.y
	val c = cos(node.rotation)
	val s = sin(node.rotation)
	val rx = dx * c + dy * s
	val ry = -dx * s + dy * c
	val sx = if (kotlin.math.abs(node.scaleX) < 0.0001f) 0.0001f else node.scaleX
	val sy = if (kotlin.math.abs(node.scaleY) < 0.0001f) 0.0001f else node.scaleY
	return Offset(rx / sx, ry / sy)
}

private fun sceneToScreen(point: Offset, pan: Offset, zoom: Float): Offset =
	Offset(point.x * zoom + pan.x, point.y * zoom + pan.y)

private fun screenToScene(point: Offset, pan: Offset, zoom: Float): Offset =
	Offset((point.x - pan.x) / zoom, (point.y - pan.y) / zoom)

private fun hitTest(nodes: List<Scene2DNode>, point: Offset): Scene2DNode? {
	for (node in nodes.asReversed()) {
		if (!node.visible) continue
		val local = sceneToNode(node, point)
		if (nodeBounds(node).contains(local)) return node
	}
	return null
}

@Composable
fun Compose2DEditor(
	scene: Scene2DState?,
	selectedId: String,
	bridge: MobileBridge?,
	mode: Editor2DMode,
	modifier: Modifier = Modifier,
) {
	var zoom by remember { mutableStateOf(1f) }
	var pan by remember { mutableStateOf(Offset.Zero) }
	var nodes by remember { mutableStateOf<List<Scene2DNode>>(emptyList()) }
	var canvasSize by remember { mutableStateOf(IntSize.Zero) }
	var dragging by remember { mutableStateOf(false) }
	var localSelected by remember { mutableStateOf("") }
	var fittedScene by remember { mutableStateOf("") }
	val currentNodes = rememberUpdatedState(nodes)
	val currentPan = rememberUpdatedState(pan)
	val currentZoom = rememberUpdatedState(zoom)

	fun replaceNode(updated: Scene2DNode) {
		nodes = nodes.map { if (it.id == updated.id) updated else it }
	}

	fun fitView(items: List<Scene2DNode>) {
		if (canvasSize.width <= 0 || canvasSize.height <= 0) return
		val visible = items.filter { it.visible && it.width > 0f && it.height > 0f }
		if (visible.isEmpty()) {
			zoom = 1f
			pan = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
			return
		}
		var minX = Float.MAX_VALUE
		var minY = Float.MAX_VALUE
		var maxX = -Float.MAX_VALUE
		var maxY = -Float.MAX_VALUE
		for (node in visible) {
			val bounds = nodeBounds(node)
			val corners = listOf(bounds.topLeft, bounds.topRight, bounds.bottomRight, bounds.bottomLeft)
			for (corner in corners) {
				val scenePoint = nodeLocalToScene(node, corner)
				if (scenePoint.x < minX) minX = scenePoint.x
				if (scenePoint.y < minY) minY = scenePoint.y
				if (scenePoint.x > maxX) maxX = scenePoint.x
				if (scenePoint.y > maxY) maxY = scenePoint.y
			}
		}
		val margin = 56f
		val width = (maxX - minX).coerceAtLeast(1f)
		val height = (maxY - minY).coerceAtLeast(1f)
		val fit = minOf(
			(canvasSize.width - margin * 2f) / width,
			(canvasSize.height - margin * 2f) / height,
		).coerceIn(0.05f, 8f)
		zoom = fit
		pan = Offset(
			canvasSize.width / 2f - ((minX + maxX) / 2f) * fit,
			canvasSize.height / 2f - ((minY + maxY) / 2f) * fit,
		)
	}

	LaunchedEffect(Unit) {
		while (true) {
			bridge?.requestScene2D()
			delay(650)
		}
	}
	LaunchedEffect(scene, canvasSize) {
		val current = scene ?: return@LaunchedEffect
		if (dragging) return@LaunchedEffect
		nodes = current.items
		if (canvasSize.width > 0 && fittedScene != current.scene) {
			fittedScene = current.scene
			fitView(current.items)
		}
	}

	Box(modifier.background(GodotColors.background)) {
		Canvas(
			Modifier
				.fillMaxSize()
				.onSizeChanged { canvasSize = it }
				.pointerInput(mode) {
					awaitEachGesture {
						val down = awaitFirstDown(requireUnconsumed = false)
						var moved = false
						var startNode: Scene2DNode? = null
						var startX = 0f
						var startY = 0f
						var startRotation = 0f
						var startScaleX = 1f
						var startScaleY = 1f
						var startAngle = 0f
						var startDistance = 1f
						var totalDrag = Offset.Zero
						var lastSend = 0L
						val downScene = screenToScene(down.position, currentPan.value, currentZoom.value)
						if (mode != Editor2DMode.PAN) {
							val hit = hitTest(currentNodes.value, downScene)
							if (hit != null) {
								startNode = hit
								startX = hit.x
								startY = hit.y
								startRotation = hit.rotation
								startScaleX = hit.scaleX
								startScaleY = hit.scaleY
								localSelected = hit.id
								bridge?.send("select", hit.id)
								val origin = sceneToScreen(Offset(hit.x, hit.y), currentPan.value, currentZoom.value)
								startAngle = atan2(down.position.y - origin.y, down.position.x - origin.x)
								startDistance = (down.position - origin).getDistance().coerceAtLeast(1f)
								dragging = true
							}
						}
						while (true) {
							val event = awaitPointerEvent()
							val pressed = event.changes.filter { it.pressed }
							if (pressed.isEmpty()) break
							if (pressed.size >= 2) {
								val centroid = pressed.fold(Offset.Zero) { acc, change -> acc + change.position } /
									pressed.size.toFloat()
								val zoomChange = event.calculateZoom()
								val panChange = event.calculatePan()
								val oldZoom = zoom
								val newZoom = (zoom * zoomChange).coerceIn(0.05f, 8f)
								pan = centroid - (centroid - pan) * (newZoom / oldZoom) + panChange
								zoom = newZoom
								moved = true
								event.changes.forEach { it.consume() }
								continue
							}
							val change = pressed.first()
							val delta = change.position - change.previousPosition
							if (delta.getDistance() > 0.01f) moved = true
							val node = startNode
							if (mode == Editor2DMode.PAN || node == null) {
								pan += delta
							} else {
								totalDrag += delta
								val updated = when (mode) {
									Editor2DMode.ROTATE -> {
										val origin = sceneToScreen(Offset(startX, startY), pan, zoom)
										val angle = atan2(change.position.y - origin.y, change.position.x - origin.x)
										node.copy(rotation = startRotation + (angle - startAngle))
									}
									Editor2DMode.SCALE -> {
										val origin = sceneToScreen(Offset(startX, startY), pan, zoom)
										val distance = (change.position - origin).getDistance()
										val factor = (distance / startDistance).coerceIn(0.05f, 20f)
										node.copy(scaleX = startScaleX * factor, scaleY = startScaleY * factor)
									}
									else -> node.copy(
										x = startX + totalDrag.x / zoom,
										y = startY + totalDrag.y / zoom,
									)
								}
								replaceNode(updated)
								val now = System.currentTimeMillis()
								if (now - lastSend >= 70L) {
									lastSend = now
									bridge?.transformNode2D(
										updated.id,
										updated.x,
										updated.y,
										updated.rotation,
										updated.scaleX,
										updated.scaleY,
									)
								}
							}
							change.consume()
						}
						if (startNode != null && moved) {
							val updated = nodes.firstOrNull { it.id == startNode.id }
							if (updated != null) {
								bridge?.transformNode2D(
									updated.id,
									updated.x,
									updated.y,
									updated.rotation,
									updated.scaleX,
									updated.scaleY,
									final = true,
									oldX = startX,
									oldY = startY,
									oldRotation = startRotation,
									oldScaleX = startScaleX,
									oldScaleY = startScaleY,
								)
							}
						} else if (!moved && startNode == null && mode != Editor2DMode.PAN) {
							localSelected = ""
							bridge?.send("select", "")
						}
						if (startNode != null) dragging = false
					}
				},
		) {
			drawRect(GodotColors.background)
			drawGrid(pan, zoom)
			val ordered = nodes.sortedBy { it.zIndex }
			for (node in ordered) {
				if (!node.visible) continue
				val origin = sceneToScreen(Offset(node.x, node.y), pan, zoom)
				withTransform({
					translate(origin.x, origin.y)
					rotate(node.rotation * 180f / Math.PI.toFloat(), Offset.Zero)
					scale(zoom * node.scaleX, zoom * node.scaleY, Offset.Zero)
				}) {
					drawNode(node)
				}
			}
			val active = localSelected.ifEmpty { selectedId }
			val selected = ordered.filter { it.selected || it.id == active }
			for (node in selected) {
				drawSelection(node, pan, zoom)
			}
			if (ordered.isEmpty()) {
				val paint = Paint().apply {
					color = android.graphics.Color.GRAY
					textSize = 14.sp.toPx()
					isAntiAlias = true
				}
				drawContext.canvas.nativeCanvas.drawText(
					if (scene == null) "Carregando cena 2D…" else "Cena vazia",
					size.width / 2f - 60f,
					size.height / 2f,
					paint,
				)
			}
		}

		Row(
			Modifier.align(Alignment.TopStart).padding(8.dp)
				.background(GodotColors.base.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
				.padding(horizontal = 8.dp, vertical = 4.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			GText("${(zoom * 100f).roundToInt()}%", color = GodotColors.textDim, size = 10)
			GText(
				nodes.firstOrNull { it.id == (localSelected.ifEmpty { selectedId }) }?.name ?: "Editor 2D Compose",
				color = GodotColors.text,
				size = 10,
			)
		}

		Column(
			Modifier.align(Alignment.BottomEnd).padding(8.dp)
				.background(GodotColors.base.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
				.padding(3.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(2.dp),
		) {
			GIconButton("ZoomMore", "Aproximar", size = 38, iconSize = 18) {
				val oldZoom = zoom
				val newZoom = (zoom * 1.25f).coerceAtMost(8f)
				val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
				pan = center - (center - pan) * (newZoom / oldZoom)
				zoom = newZoom
			}
			GIconButton("ZoomLess", "Afastar", size = 38, iconSize = 18) {
				val oldZoom = zoom
				val newZoom = (zoom / 1.25f).coerceAtLeast(0.05f)
				val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
				pan = center - (center - pan) * (newZoom / oldZoom)
				zoom = newZoom
			}
			GIconButton("CenterView", "Enquadrar", size = 38, iconSize = 18) {
				fitView(nodes)
			}
		}
	}
}

private fun DrawScope.drawGrid(pan: Offset, zoom: Float) {
	val step = when {
		zoom >= 2f -> 32f
		zoom >= 1f -> 64f
		zoom >= 0.5f -> 128f
		else -> 256f
	}
	val sceneStep = step / zoom
	if (sceneStep <= 0f) return
	val left = screenToScene(Offset.Zero, pan, zoom).x
	val top = screenToScene(Offset.Zero, pan, zoom).y
	val right = screenToScene(Offset(size.width, size.height), pan, zoom).x
	val bottom = screenToScene(Offset(size.width, size.height), pan, zoom).y
	val color = GodotColors.borderLight.copy(alpha = 0.22f)
	var x = kotlin.math.floor(left / sceneStep) * sceneStep
	while (x <= right) {
		val sx = x * zoom + pan.x
		drawLine(color, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
		x += sceneStep
	}
	var y = kotlin.math.floor(top / sceneStep) * sceneStep
	while (y <= bottom) {
		val sy = y * zoom + pan.y
		drawLine(color, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
		y += sceneStep
	}
	val origin = sceneToScreen(Offset.Zero, pan, zoom)
	drawLine(GodotColors.accent.copy(alpha = 0.35f), Offset(origin.x, 0f), Offset(origin.x, size.height), strokeWidth = 1.5f)
	drawLine(GodotColors.accent.copy(alpha = 0.35f), Offset(0f, origin.y), Offset(size.width, origin.y), strokeWidth = 1.5f)
}

private fun DrawScope.drawNode(node: Scene2DNode) {
	val bounds = nodeBounds(node)
	val color = parseGodotColor(node.modulate)
	when (node.kind) {
		"sprite2d", "animated_sprite2d" -> drawTexture(node, bounds, color)
		"texture_rect" -> drawTexture(node, Rect(0f, 0f, node.width, node.height), color)
		"color_rect" -> {
			val fill = parseGodotColor(node.color)
			drawRect(fill, topLeft = Offset(0f, 0f), size = Size(node.width, node.height))
		}
		"label", "button", "control" -> {
			drawRect(
				GodotColors.accent.copy(alpha = 0.08f),
				topLeft = Offset(0f, 0f),
				size = Size(node.width.coerceAtLeast(1f), node.height.coerceAtLeast(1f)),
			)
			drawRect(
				GodotColors.borderLight,
				topLeft = Offset(0f, 0f),
				size = Size(node.width.coerceAtLeast(1f), node.height.coerceAtLeast(1f)),
				style = Stroke(width = 1f),
			)
			if (node.text.isNotBlank()) {
				val paint = Paint().apply {
					this.color = android.graphics.Color.WHITE
					textSize = 12f
					isAntiAlias = true
				}
				drawContext.canvas.nativeCanvas.drawText(node.text, 3f, 13f, paint)
			}
		}
		else -> {
			val c = GodotColors.accent
			drawCircle(c.copy(alpha = 0.5f), radius = 5f, center = Offset.Zero)
			drawLine(c, Offset(-9f, 0f), Offset(9f, 0f), strokeWidth = 1.5f)
			drawLine(c, Offset(0f, -9f), Offset(0f, 9f), strokeWidth = 1.5f)
		}
	}
}

private fun DrawScope.drawTexture(node: Scene2DNode, bounds: Rect, color: Color) {
	val image: ImageBitmap = GodotIconStore.image(node.texture) ?: return
	val srcW = (node.srcW.coerceIn(0.001f, 1f) * image.width).roundToInt().coerceAtLeast(1)
	val srcH = (node.srcH.coerceIn(0.001f, 1f) * image.height).roundToInt().coerceAtLeast(1)
	val srcX = (node.srcX.coerceIn(0f, 1f) * image.width).roundToInt().coerceIn(0, image.width - srcW)
	val srcY = (node.srcY.coerceIn(0f, 1f) * image.height).roundToInt().coerceIn(0, image.height - srcH)
	val dstW = bounds.width.roundToInt().coerceAtLeast(1)
	val dstH = bounds.height.roundToInt().coerceAtLeast(1)
	val dstX = bounds.left.roundToInt()
	val dstY = bounds.top.roundToInt()
	val tinted = color != Color.White
	val center = Offset(bounds.left + bounds.width / 2f, bounds.top + bounds.height / 2f)
	withTransform({
		if (node.flipH || node.flipV) {
			scale(if (node.flipH) -1f else 1f, if (node.flipV) -1f else 1f, center)
		}
	}) {
		drawImage(
			image = image,
			srcOffset = IntOffset(srcX, srcY),
			srcSize = IntSize(srcW, srcH),
			dstOffset = IntOffset(dstX, dstY),
			dstSize = IntSize(dstW, dstH),
			alpha = color.alpha,
			colorFilter = if (tinted) ColorFilter.tint(color, BlendMode.Modulate) else null,
			filterQuality = FilterQuality.Low,
		)
	}
}

private fun DrawScope.drawSelection(node: Scene2DNode, pan: Offset, zoom: Float) {
	val bounds = nodeBounds(node)
	val corners = listOf(bounds.topLeft, bounds.topRight, bounds.bottomRight, bounds.bottomLeft)
		.map { sceneToScreen(nodeLocalToScene(node, it), pan, zoom) }
	val path = Path()
	path.moveTo(corners[0].x, corners[0].y)
	path.lineTo(corners[1].x, corners[1].y)
	path.lineTo(corners[2].x, corners[2].y)
	path.lineTo(corners[3].x, corners[3].y)
	path.close()
	drawPath(path, GodotColors.accent, style = Stroke(width = 2.dp.toPx()))
	for (corner in corners) {
		drawCircle(GodotColors.accentBright, radius = 4.dp.toPx(), center = corner)
	}
	val paint = Paint().apply {
		color = android.graphics.Color.WHITE
		textSize = 11.sp.toPx()
		isAntiAlias = true
	}
	val top = corners.minByOrNull { it.y } ?: corners[0]
	drawContext.canvas.nativeCanvas.drawText(node.name, top.x, top.y - 6f, paint)
}
