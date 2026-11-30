package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ArmMovement(val label: String) {
    REST("Rest"), SINGLE_SPREAD("One-hand spread"), PAIRED_SPREAD("Two-hand spread"), BREAST_HOLD("Hold breast");

    val spreads get() = this == SINGLE_SPREAD || this == PAIRED_SPREAD
}

data class ArmPlacement(val movement: ArmMovement, val progress: Float) {
    val breastLift: Float get() {
        if (movement != ArmMovement.BREAST_HOLD) return 0f
        val grip = ((progress - 0.64f) / 0.36f).coerceIn(0f, 1f)
        return 0.24f * grip * grip * (3f - 2f * grip)
    }
}

internal class ArmTrack {
    var requested by mutableStateOf(ArmMovement.REST)
    var placement by mutableStateOf(ArmPlacement(ArmMovement.REST, 0f))
        private set

    suspend fun reach(target: ArmMovement) {
        suspend fun travel(movement: ArmMovement, end: Float) {
            val start = placement.progress
            val duration = (abs(end - start) * 1900f).roundToInt().coerceAtLeast(1)
            animate(start, end, animationSpec = tween(duration, easing = FastOutSlowInEasing)) { p, _ ->
                placement = ArmPlacement(movement, p)
            }
        }
        if (placement.movement != target && placement.progress > 0f) travel(placement.movement, 0f)
        if (target == ArmMovement.REST) placement = ArmPlacement(target, 0f)
        else if (placement.progress < 1f) travel(target, 1f)
    }
}

@Composable
internal fun MovementMenu(session: BlossomViewportSessionState) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(selected = expanded, onClick = { expanded = true }, label = { Text("Movements") })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((side, arm) in listOf("Left" to session.leftHand, "Right" to session.rightHand)) {
                for (pose in listOf(ArmMovement.REST, ArmMovement.BREAST_HOLD, ArmMovement.SINGLE_SPREAD)) {
                    DropdownMenuItem(
                        text = { Text("$side hand · ${pose.label}") },
                        onClick = { arm.requested = pose; expanded = false },
                        trailingIcon = { if (arm.requested == pose) Text("✓") }
                    )
                }
            }
        }
    }
}
