package com.s08companion.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.s08companion.app.ui.theme.S08

/** Barra superior mínima: flecha para volver y título centrado. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, action: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = S08.colors.text)
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = S08.colors.text,
            modifier = Modifier.align(Alignment.Center),
        )
        if (action != null) Box(Modifier.align(Alignment.CenterEnd)) { action() }
    }
}

@Composable
fun S08Card(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(S08.colors.surface)
            .padding(padding),
        content = content,
    )
}

/** Botón redondo de acción rápida con etiqueta debajo. */
@Composable
fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, badge: Int = 0) {
    val c = S08.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box {
            Box(
                Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(if (active) c.accent else c.surfaceHigh)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = if (active) Color.White else c.text, modifier = Modifier.size(26.dp))
            }
            if (badge > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(c.danger),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$badge", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textMuted, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** Fila de menú: icono, título, subtítulo y flecha. */
@Composable
fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: String? = null,
    tag: String? = null,
) {
    val c = S08.colors
    val enabled = onClick != null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) c.text else c.textMuted, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) c.text else c.textMuted)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
            }
        }
        if (tag != null) Pill(tag, c.surfaceHigh, c.textMuted)
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
        if (enabled) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.textMuted)
        }
    }
}

@Composable
fun Pill(text: String, background: Color, color: Color) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Punto de color con texto, para estados como "Conectado". */
@Composable
fun StatusDot(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = S08.colors.textMuted)
    }
}

/** Dato grande: etiqueta pequeña arriba, número grande y unidad. */
@Composable
fun MetricTile(label: String, value: String, unit: String, modifier: Modifier = Modifier, accent: Color? = null) {
    val c = S08.colors
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(c.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.textMuted, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.displaySmall, color = accent ?: c.text, maxLines = 1)
            Spacer(Modifier.width(4.dp))
            Text(unit, style = MaterialTheme.typography.bodyMedium, color = c.textMuted, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

/** Barra horizontal fina para porcentajes (batería, combustible). */
@Composable
fun LevelBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val c = S08.colors
    Box(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(c.surfaceHigh)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = S08.colors
    Box(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) c.accent else c.surfaceHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else c.textMuted)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color? = null,
) {
    val c = S08.colors
    Box(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(c.surfaceHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) color ?: c.text else c.textMuted)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = S08.colors.textMuted,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 6.dp, top = 20.dp, bottom = 6.dp),
    )
}

/** Fila con un número editable: etiqueta, valor y unidad. Guarda al pulsar Listo o al salir del campo. */
@Composable
fun NumberField(
    label: String,
    value: Double?,
    unit: String,
    onCommit: (Double) -> Unit,
    decimals: Int = 2,
    hint: String? = null,
) {
    val c = S08.colors
    var text by remember(value) { mutableStateOf(value?.let { formatNumber(it, decimals) } ?: "") }
    val commit = { text.replace(',', '.').toDoubleOrNull()?.let(onCommit) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = c.text)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        }
        Box(
            Modifier.width(110.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceHigh).padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = text,
                onValueChange = { new -> text = new.filter { it.isDigit() || it == '.' || it == ',' } },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text, textAlign = TextAlign.End),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) commit() },
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(unit, style = MaterialTheme.typography.bodyMedium, color = c.textMuted, modifier = Modifier.width(56.dp))
    }
}

fun formatNumber(v: Double, decimals: Int): String =
    if (decimals == 0 || v % 1.0 == 0.0) "%.0f".format(java.util.Locale.US, v) else "%.${decimals}f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')

/** Campo de texto con etiqueta, en el estilo de la app. [secret] oculta el contenido. */
@Composable
fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String? = null,
    secret: Boolean = false,
    mono: Boolean = false,
) {
    val c = S08.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textMuted)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceHigh).padding(horizontal = 12.dp, vertical = 12.dp)) {
            if (value.isEmpty() && hint != null) {
                Text(hint, style = MaterialTheme.typography.bodyMedium, color = c.textMuted.copy(alpha = 0.6f))
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = c.text,
                    fontFamily = if (mono) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default,
                ),
                cursorBrush = SolidColor(c.accent),
                visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Fila con interruptor. */
@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = S08.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) c.text else c.textMuted)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, uncheckedTrackColor = c.surfaceHigh, uncheckedBorderColor = c.divider),
        )
    }
}

/** Dinero en pesos dominicanos. */
fun pesos(v: Double): String = "RD$ %,.0f".format(java.util.Locale.US, v)

/** Selector de opciones en forma de cápsula (por ejemplo, el tema). */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = S08.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(c.surfaceHigh).padding(4.dp),
    ) {
        options.forEach { option ->
            val isSel = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isSel) c.surface else Color.Transparent)
                    .clickable { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSel) c.text else c.textMuted,
                )
            }
        }
    }
}
