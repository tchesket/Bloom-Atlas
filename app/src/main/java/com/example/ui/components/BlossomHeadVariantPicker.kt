package com.example.ui.components

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Single-choice list for the Beta panel's Heads tab. */
@Composable
fun HeadVariantPicker(selected: HeadVariant, onSelect: (HeadVariant) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().selectableGroup().testTag("beta_head_variant_picker")) {
        HeadVariant.entries.forEach { v ->
            val isSelected = v == selected
            val rowMod = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .selectable(selected = isSelected, enabled = v.available, role = Role.RadioButton, onClick = { onSelect(v) })
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("beta_head_variant_${v.name.lowercase()}")
                .semantics {
                    contentDescription = v.label + (if (v.available) "" else ", coming soon") + ". ${v.subtitle}"
                }
            Row(modifier = rowMod, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RadioButton(selected = isSelected, onClick = null, enabled = v.available)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (v.available) v.label else "${v.label} — coming soon",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (v.available) 1f else 0.5f)
                    )
                    Text(
                        text = v.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (v.available) 1f else 0.5f)
                    )
                }
            }
        }
    }
}
// AI Studio sync refresh 2026-12-22
