package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val Heading = Color(0xFFE7BDC6)
private val Label = Color(0xFFF6DDE3)

/**
 * "Adjust legs" in the Movements menu ([LegControls]). On her back the sliders set that position's own legs
 * ([onBackLegs], read here so dragging one redraws only this panel); on all fours, or in one of the alpha's positions,
 * they set [pose]. With the [alpha] on, her back and arms follow, folded away until asked for.
 */
@Composable
internal fun LegControlsPanel(
    allFoursMode: Boolean,
    alpha: Boolean,
    pose: FreeLegPose,
    onBackLegs: () -> OnBackLegs,
    onPose: (FreeLegPose) -> Unit,
    onOnBackLegs: (OnBackLegs) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val left = LegControls.side(left = true, allFours = allFoursMode)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelText("Adjust legs", Heading, FontWeight.SemiBold)
            PanelAction("Reset", "Reset her legs", "legs_reset", onReset)
        }
        if (allFoursMode) {
            for ((name, side) in listOf("Left leg" to left, "Right leg" to -left)) {
                val straight = LegControls.straightness(pose.hipOf(side), pose.position)
                PanelSlider(name, straight, 0f, 1f, if (side == left) "legs_left" else "legs_right", percentStraight(straight)) {
                    onPose(pose.withHip(side, LegControls.hipDeg(it, pose.position)))
                }
            }
            PanelSlider("Legs apart", pose.outwardDeg, FreeLegPose.OUTWARD_MIN, FreeLegPose.OUTWARD_MAX, "legs_apart",
                degrees(pose.outwardDeg)) { onPose(pose.copy(outwardDeg = it)) }
            // Sitting, each knee bends as its leg slider brings it up, the foot staying on the floor.
            if (pose.position != FreePosition.SITTING) {
                PanelSlider("Knee bend", pose.kneeDeg, 0f, FreeLegPose.KNEE_MAX, "legs_knee_bend", degrees(pose.kneeDeg)) {
                    onPose(pose.copy(kneeDeg = it))
                }
            }
            if (alpha) BackAndArms(pose, left, onPose)
        } else {
            val legs = onBackLegs()
            for ((name, side) in listOf("Left leg" to left, "Right leg" to -left)) {
                PanelSlider(name, legs.leg(side), 0f, 1f, if (side == left) "legs_left" else "legs_right",
                    percentStraight(legs.leg(side))) { onOnBackLegs(onBackLegs().withLeg(side, it)) }
            }
            PanelSlider("Legs apart", legs.apart, OnBackLegs.APART_MIN, OnBackLegs.APART_MAX, "legs_apart",
                percent((legs.apart - OnBackLegs.APART_MIN) / (OnBackLegs.APART_MAX - OnBackLegs.APART_MIN))
            ) { onOnBackLegs(onBackLegs().withApart(it)) }
            PanelSlider("Knees out", legs.kneesOut, 0f, 1f, "legs_knees_out", percent(legs.kneesOut)) {
                onOnBackLegs(onBackLegs().withKneesOut(it))
            }
        }
    }
}

/** The alpha's positions, two to a row; [selected] is the one she is in, if any. */
@Composable
internal fun AlphaPositionPicker(selected: FreePosition?, onSelect: (FreePosition) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        PanelText("More positions (alpha)", Heading, FontWeight.SemiBold)
        for (row in LegControls.ALPHA_POSITIONS.chunked(2)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (position in row) {
                    FilterChip(
                        selected = position == selected,
                        onClick = { onSelect(position) },
                        label = { Text(position.label, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2) },
                        modifier = Modifier.weight(1f).testTag("alpha_position_${position.name.lowercase()}")
                    )
                }
            }
        }
    }
}

/** The alpha's lower back ([FreeBack]) and arm ([FreeArm]) sliders. */
@Composable
private fun BackAndArms(pose: FreeLegPose, left: Float, onPose: (FreeLegPose) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PanelAction(if (open) "Hide back and arms" else "Back and arms (alpha)", if (open) "Hide back and arms" else "Show back and arms",
        "legs_back_and_arms") { open = !open }
    if (!open) return
    PanelSlider("Back arch", pose.archDeg, FreeLegPose.ARCH_MIN, FreeLegPose.ARCH_MAX, "slider_free_back_arch",
        degrees(pose.archDeg)) { onPose(pose.copy(archDeg = it)) }
    PanelSlider("Back lean", pose.leanDeg, -FreeLegPose.LEAN_MAX, FreeLegPose.LEAN_MAX, "slider_free_back_lean",
        degrees(pose.leanDeg)) { onPose(pose.copy(leanDeg = it)) }
    PanelSlider("Back twist", pose.twistDeg, -FreeLegPose.TWIST_MAX, FreeLegPose.TWIST_MAX, "slider_free_back_twist",
        degrees(pose.twistDeg)) { onPose(pose.copy(twistDeg = it)) }
    for ((name, side) in listOf("Left" to left, "Right" to -left)) {
        val arm = pose.arm(side)
        val tag = "free_${name.lowercase()}_arm"
        fun set(a: FreeArm?) = onPose(if (side < 0f) pose.copy(leftArm = a) else pose.copy(rightArm = a))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelText("$name arm", Label, modifier = Modifier.weight(1f))
            // Off all fours there is no table for a hand to rest on: her arms are free there.
            if (pose.position == FreePosition.ALL_FOURS) {
                FilterChip(selected = arm == null, onClick = { set(null) }, label = { Text("Resting", fontSize = 10.sp) },
                    modifier = Modifier.testTag("chip_${tag}_table"))
                FilterChip(selected = arm != null, onClick = { if (arm == null) set(FreeArm()) },
                    label = { Text("Free", fontSize = 10.sp) }, modifier = Modifier.testTag("chip_${tag}_free"))
            }
        }
        if (arm == null) continue
        PanelSlider("Raise", arm.raiseDeg, FreeArm.RAISE_MIN, FreeArm.RAISE_MAX, "slider_${tag}_raise", degrees(arm.raiseDeg), name) { set(arm.copy(raiseDeg = it)) }
        PanelSlider("Out", arm.outDeg, 0f, FreeArm.OUT_MAX, "slider_${tag}_out", degrees(arm.outDeg), name) { set(arm.copy(outDeg = it)) }
        PanelSlider("Elbow", arm.elbowDeg, 0f, FreeArm.ELBOW_MAX, "slider_${tag}_elbow", degrees(arm.elbowDeg), name) { set(arm.copy(elbowDeg = it)) }
        PanelSlider("Forearm", arm.turnDeg, FreeArm.TURN_MIN, FreeArm.TURN_MAX, "slider_${tag}_turn", degrees(arm.turnDeg), name) { set(arm.copy(turnDeg = it)) }
        PanelSlider("Palm", arm.palmDeg, FreeArm.PALM_MIN, FreeArm.PALM_MAX, "slider_${tag}_palm", degrees(arm.palmDeg), name) { set(arm.copy(palmDeg = it)) }
    }
}

private fun percent(v: Float) = "${(v * 100f).roundToInt()} percent"
private fun percentStraight(v: Float) = "${percent(v)} straight"
private fun degrees(v: Float) = "${v.roundToInt()} degrees"

@Composable
private fun PanelText(text: String, color: Color, weight: FontWeight = FontWeight.Medium, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp), fontWeight = weight,
        color = color, maxLines = 1, softWrap = false, modifier = modifier)
}

@Composable
private fun PanelAction(text: String, spoken: String, tag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = spoken }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { PanelText(text, MaterialTheme.colorScheme.primary, FontWeight.SemiBold) }
}

/** One slider: its name on the left, the track beside it. [value] is spoken as [spoken], after [of] if given. */
@Composable
private fun PanelSlider(
    label: String, value: Float, min: Float, max: Float, tag: String, spoken: String, of: String = "", onChange: (Float) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Label, modifier = Modifier.width(66.dp))
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onChange,
            valueRange = min..max,
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .testTag(tag)
                .semantics { contentDescription = if (of.isEmpty()) "$label, $spoken" else "$of arm $label, $spoken" }
        )
    }
}
