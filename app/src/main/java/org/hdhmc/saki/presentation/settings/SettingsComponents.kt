package org.hdhmc.saki.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.presentation.bottomContentPadding
import org.hdhmc.saki.ui.theme.sakiCardContainerColor
import kotlin.math.roundToInt

@Composable
internal fun SettingsList(
    bottomOverlayPadding: Dp,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding(bottomOverlayPadding).calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
internal fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = sakiCardContainerColor(),
    ) {
        Column { content() }
    }
}

@Composable
internal fun SettingsSection(
    @StringRes title: Int,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    SettingsGroup {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsHeading(title)
            if (description != null) SettingsNote(description)
            content()
        }
    }
}

@Composable
internal fun SettingsHeading(@StringRes title: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(title),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun SettingsNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun <T : Any> SettingsPicker(
    @StringRes title: Int,
    selected: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    @StringRes description: Int? = null,
    supportingText: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }
            .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val stacked = maxWidth < 320.dp * fontScale
        val value = label(selected)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                if (supportingText != null) SettingsNote(supportingText)
                if (stacked) PickerValue(value)
            }
            if (!stacked) PickerValue(value, Modifier.widthIn(max = 144.dp * fontScale))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) {
        SettingsChoiceDialog(
            title = title,
            selected = selected,
            options = options,
            label = label,
            description = description,
            onSelect = { option ->
                open = false
                onSelect(option)
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun PickerValue(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier = modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun <T : Any> SettingsChoiceDialog(
    @StringRes title: Int,
    selected: T?,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    @StringRes description: Int? = null,
    @StringRes selectedState: Int = R.string.settings_selected,
    detail: (@Composable (T) -> String)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                if (description != null) SettingsNote(stringResource(description))
                options.forEach { option ->
                    val checked = selected == option
                    val state = stringResource(if (checked) selectedState else R.string.settings_not_selected)
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .selectable(checked, role = Role.RadioButton, onClick = { onSelect(option) })
                            .semantics { stateDescription = state }
                            .heightIn(min = 52.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = checked, onClick = null)
                        Column {
                            Text(label(option), style = MaterialTheme.typography.bodyLarge)
                            if (detail != null) SettingsNote(detail(option))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
internal fun SettingsSwitch(
    @StringRes title: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    @StringRes description: Int? = null,
    descriptionText: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            val note = descriptionText ?: description?.let { stringResource(it) }
            if (note != null) SettingsNote(note)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun AdvancedSettings(@StringRes title: Int, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.settings_expanded else R.string.settings_collapsed)
    SettingsGroup {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = state }.heightIn(min = 64.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsHeading(title, Modifier.weight(1f))
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
        }
        AnimatedVisibility(visible = expanded) { Column { content() } }
    }
}

internal fun IntProgression.snap(value: Float): Int =
    (first + ((value - first) / step).roundToInt() * step).coerceIn(first, last)

@Composable
internal fun SettingsSlider(
    @StringRes title: Int,
    value: Int,
    range: IntProgression,
    format: @Composable (Int) -> String,
    onChange: (Int) -> Unit,
    @StringRes accessibilityLabel: Int = title,
) {
    var dragPosition by remember(value, range) { mutableStateOf<Float?>(null) }
    val position = dragPosition ?: value.toFloat()
    val formatted = format(range.snap(position))
    val description = stringResource(accessibilityLabel)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(formatted, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = description
                stateDescription = formatted
            },
            value = position,
            onValueChange = { dragPosition = it },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / range.step - 1,
            onValueChangeFinished = {
                val result = dragPosition?.let(range::snap)
                dragPosition = null
                if (result != null && result != value) onChange(result)
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SettingsNote(format(range.first))
            SettingsNote(format(range.last))
        }
    }
}
