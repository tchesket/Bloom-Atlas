package com.example.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PanelColor = Color(0xFF1D1416)

/**
 * Pose mode over the 3D view: the Pose button (above the orbit button, [bottomInset] from the bottom), and while posing
 * the dots on her and a bar with Undo, Mirror, Reset and Done. The dots take no touch themselves ([PoseMode.touch] gets
 * it from the view's own gestures); each frame [view] is asked for her pose and camera, and what the held limbs turn to
 * is given to [onApply]. [place] is the position she is in: in another one Undo starts afresh. Not [enabled] (a peak
 * moves her) only the button is there.
 */
@Composable
internal fun PoseModeOverlay(mode: PoseMode, place: Any, view: (Float, Float) -> PoseView, onApply: (PoseSettings) -> Unit, onReset: () -> Unit,
                             onTap: () -> Unit, bottomInset: Dp, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(mode, place) { mode.inPlace(place) }
    LaunchedEffect(mode, enabled) { if (!enabled) mode.letGo() }
    fun current(): PoseView = view(size.width.coerceAtLeast(1).toFloat(), size.height.coerceAtLeast(1).toFloat())

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        if (mode.on && enabled) {
            PoseDots(mode, place, { if (size.width > 0 && size.height > 0) current() else null }, onApply)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    // Clear of the round buttons at the end.
                    .padding(start = 8.dp, end = 64.dp, bottom = bottomInset),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!mode.canUndo && mode.held.isEmpty()) {
                    Text(
                        text = "Drag a dot to move her. Drag anywhere else to turn the view.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(PanelColor.copy(alpha = 0.78f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(PanelColor.copy(alpha = 0.86f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PoseBarButton("Undo", "Undo the last change", Icons.AutoMirrored.Filled.Undo, "pose_undo", mode.canUndo) {
                        mode.undo(current())?.let(onApply)
                        onTap()
                    }
                    PoseBarButton("Mirror", "Copy the limb moved last to her other side", Icons.Filled.Flip, "pose_mirror", mode.canMirror) {
                        mode.mirror(current())?.let(onApply)
                        onTap()
                    }
                    PoseBarButton("Reset", "Reset her pose", Icons.Filled.RestartAlt, "pose_reset") {
                        mode.letGo()
                        mode.remember(current())
                        onReset()
                        onTap()
                    }
                    PoseBarButton("Done", "Finish posing", Icons.Filled.Check, "pose_done") {
                        mode.on = false
                        onTap()
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = bottomInset + 56.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(if (mode.on) MaterialTheme.colorScheme.primary.copy(alpha = 0.92f) else PanelColor.copy(alpha = 0.78f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .toggleable(value = mode.on, role = Role.Switch) { on ->
                    mode.on = on
                    onTap()
                }
                .testTag("toggle_pose_mode")
                .semantics { contentDescription = "Pose: drag the dots on her to move her" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.OpenWith,
                contentDescription = null,
                tint = if (mode.on) MaterialTheme.colorScheme.onPrimary else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** The dots, kept on her frame by frame; one under a finger is larger, the ones farther from the camera fainter. */
@Composable
private fun PoseDots(mode: PoseMode, place: Any, view: () -> PoseView?, onApply: (PoseSettings) -> Unit) {
    val latestView by rememberUpdatedState(view)
    val latestApply by rememberUpdatedState(onApply)
    var dots by remember(place) { mutableStateOf<List<Pair<PoseHandle, ProjectedScreenPoint>>>(emptyList()) }
    LaunchedEffect(mode, place) {
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { now ->
            latestView()?.let { v ->
                if (last != 0L) mode.step(v, (now - last) / 1e9f)?.let(latestApply)
                // While her ground is being measured they stay where they were.
                mode.dots(v).takeIf { it.isNotEmpty() }?.let { dots = it }
            }
            last = now
        }
    }
    val fill = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val near = dots.minOfOrNull { it.second.depth } ?: return@Canvas
        val held = mode.held
        for ((handle, p) in dots.sortedByDescending { it.second.depth }) {
            val at = Offset(p.x * size.width, p.y * size.height)
            val isHeld = handle in held
            val shown = if (isHeld) 1f else (1f - 0.12f * (p.depth - near)).coerceIn(0.5f, 1f)
            val r = (if (isHeld) 14.dp else 10.dp).toPx()
            drawCircle(Color.Black.copy(alpha = 0.35f * shown), r + 1.5.dp.toPx(), at)
            drawCircle(fill.copy(alpha = 0.88f * shown), r, at)
            drawCircle(Color.White.copy(alpha = shown), r, at, style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun PoseBarButton(label: String, description: String, icon: ImageVector, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
    Column(
        modifier = Modifier
            .widthIn(min = 52.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = description }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, color = tint, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp), fontWeight = FontWeight.SemiBold)
    }
}
