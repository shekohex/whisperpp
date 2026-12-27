package com.github.shekohex.whisperpp.ui.ondevice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal data class CardColors(val background: Color, val card: Color, val stroke: Color)

@Composable
internal fun cardColors(): CardColors {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background.luminance() < .35f) {
        CardColors(Color.Black, Color(0xFF2C2C2C), Color(0xFF454545))
    } else {
        CardColors(scheme.background, scheme.surfaceContainerLow, scheme.outlineVariant)
    }
}

/** A titled card of rows. */
@Composable
internal fun CardSection(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = cardColors()
    val shape = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().padding(top = 26.dp)) {
        if (title.isNotBlank()) SectionTitle(title)
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(colors.card)
                .border(1.dp, colors.stroke, shape),
        ) { content() }
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
    )
}

/** The part of a card one lazy item draws, so a long card stays one card while only what shows is composed. */
@Composable
internal fun Modifier.cardSlice(first: Boolean, last: Boolean): Modifier {
    val colors = cardColors()
    val radius = 24.dp
    val top = if (first) radius else 0.dp
    val bottom = if (last) radius else 0.dp
    return padding(horizontal = 16.dp)
        .fillMaxWidth()
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .drawBehind {
            val r = radius.toPx()
            val line = 1.dp.toPx()
            val from = if (first) line / 2 else -r * 2
            val to = if (last) size.height - line / 2 else size.height + r * 2
            clipRect {
                drawRoundRect(colors.card, Offset(0f, from), Size(size.width, to - from), CornerRadius(r))
                drawRoundRect(
                    colors.stroke,
                    Offset(line / 2, from),
                    Size(size.width - line, to - from),
                    CornerRadius(r),
                    style = Stroke(line),
                )
            }
        }
}

@Composable
internal fun CardDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), color = cardColors().stroke)
}

@Composable
internal fun IntroRow(icon: ImageVector, title: String, body: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun RadioRow(title: String, selected: Boolean, onSelect: () -> Unit, subtitle: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 68.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ToggleRow(title: String, checked: Boolean, onChecked: (Boolean) -> Unit, subtitle: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChecked)
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
internal fun ActionRow(icon: ImageVector, title: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = color)
        Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}
