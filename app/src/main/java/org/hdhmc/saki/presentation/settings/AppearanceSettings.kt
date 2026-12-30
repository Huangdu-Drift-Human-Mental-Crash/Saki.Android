package org.hdhmc.saki.presentation.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.DEFAULT_THEME_SEED_KEY
import org.hdhmc.saki.domain.model.SakiPaletteStyle
import org.hdhmc.saki.domain.model.TextScale
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.SakiSettingsUiState
import org.hdhmc.saki.presentation.SettingsPreferences
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.ui.theme.SakiThemePresets
import org.hdhmc.saki.ui.theme.SYSTEM_DYNAMIC_THEME_SEED_KEY
import org.hdhmc.saki.ui.theme.isSystemDynamicSeed
import org.hdhmc.saki.ui.theme.sakiExpressiveColorScheme
import org.hdhmc.saki.ui.theme.systemDynamicSeedColor

@Composable
internal fun appearanceSummary(preferences: SettingsPreferences): String {
    val seed = effectiveSeed(preferences.themeSeedKey)
    val name = SakiThemePresets.firstOrNull { it.key == seed }?.nameRes ?: R.string.settings_theme_seed_system
    val mode = if (preferences.themeMode == ThemeMode.SYSTEM) {
        R.string.settings_summary_system_theme
    } else {
        preferences.themeMode.labelRes()
    }
    return stringResource(
        R.string.settings_summary_appearance,
        stringResource(mode),
        stringResource(name),
        stringResource(preferences.language.labelRes()),
    )
}

private fun effectiveSeed(key: String): String = when {
    isSystemDynamicSeed(key) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> key
    SakiThemePresets.any { it.key == key } -> key
    else -> DEFAULT_THEME_SEED_KEY
}

@Composable
internal fun AppearanceSettings(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdatePaletteStyle: (SakiPaletteStyle) -> Unit,
    onUpdateThemeSeed: (String) -> Unit,
    onUpdateTextScale: (TextScale) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
) {
    val preferences = uiState.appPreferences
    val selectedSeed = effectiveSeed(preferences.themeSeedKey)

    // Precompute the theme-color swatch palette once, off the scroll path. Otherwise the theme
    // LazyColumn item generates 8 full color schemes the instant it composes mid-scroll (a frame
    // drop) and recomputes them every time it is recycled and scrolled back into view.
    val swatchPreviewDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val swatchPaletteStyle = preferences.paletteStyle
    val swatchContext = LocalContext.current
    val supportsSystemColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val themeSwatchColors: Map<String, ThemeSeedSwatchColors> =
        remember(swatchPreviewDark, swatchPaletteStyle, supportsSystemColor) {
            buildMap {
                SakiThemePresets.forEach { preset ->
                    put(
                        preset.key,
                        themeSeedSwatchColors(
                            sakiExpressiveColorScheme(preset.seed, swatchPreviewDark, swatchPaletteStyle),
                        ),
                    )
                }
                if (supportsSystemColor) {
                    put(
                        SYSTEM_DYNAMIC_THEME_SEED_KEY,
                        themeSeedSwatchColors(
                            sakiExpressiveColorScheme(
                                systemDynamicSeedColor(swatchContext),
                                swatchPreviewDark,
                                swatchPaletteStyle,
                            ),
                        ),
                    )
                }
            }
        }

    SettingsList(bottomOverlayPadding) {
        item {
            SettingsSection(R.string.settings_theme_mode_label) {
                SegmentedChoices(ThemeMode.entries, preferences.themeMode, { it.labelRes() }, onUpdateThemeMode)
                SettingsHeading(R.string.settings_palette_style_label)
                SegmentedChoices(
                    options = SakiPaletteStyle.entries,
                    selected = preferences.paletteStyle,
                    label = { it.labelRes() },
                    onSelect = onUpdatePaletteStyle,
                )
                SettingsHeading(R.string.settings_theme_seed_label)
                FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    themeSwatchColors[SYSTEM_DYNAMIC_THEME_SEED_KEY]?.let { systemColors ->
                        ThemeSeedSwatch(
                            colors = systemColors,
                            isSelected = isSystemDynamicSeed(selectedSeed),
                            description = stringResource(R.string.settings_theme_seed_system),
                            onClick = { onUpdateThemeSeed(SYSTEM_DYNAMIC_THEME_SEED_KEY) },
                            centerIcon = Icons.Rounded.Smartphone,
                        )
                    }
                    SakiThemePresets.forEach { preset ->
                        ThemeSeedSwatch(
                            colors = themeSwatchColors.getValue(preset.key),
                            isSelected = preset.key == selectedSeed,
                            description = stringResource(preset.nameRes),
                            onClick = { onUpdateThemeSeed(preset.key) },
                        )
                    }
                }
            }
        }
        item {
            SettingsGroup {
                SettingsPicker(
                    title = R.string.settings_text_size_title,
                    selected = uiState.textScale,
                    options = TextScale.entries,
                    label = { stringResource(it.labelRes()) },
                    onSelect = onUpdateTextScale,
                    description = R.string.settings_text_size_body,
                )
                SettingsPicker(
                    title = R.string.settings_language_title,
                    selected = preferences.language,
                    options = AppLanguage.entries,
                    label = { language ->
                        val coverage = if (language == AppLanguage.CHINESE) {
                            integerResource(R.integer.translation_coverage_zh)
                        } else {
                            null
                        }
                        languageLabel(stringResource(language.labelRes()), coverage) {
                            stringResource(R.string.settings_language_coverage, it)
                        }
                    },
                    onSelect = onUpdateLanguage,
                )
            }
        }
    }
}

@Composable
private fun <T> SegmentedChoices(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = selected == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.heightIn(min = 48.dp),
                icon = {},
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Text(stringResource(label(option)), textAlign = TextAlign.Center)
            }
        }
    }
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun SakiPaletteStyle.labelRes(): Int = when (this) {
    SakiPaletteStyle.TONAL_SPOT -> R.string.settings_palette_style_tonal_spot
    SakiPaletteStyle.VIBRANT -> R.string.settings_palette_style_vibrant
    SakiPaletteStyle.EXPRESSIVE -> R.string.settings_palette_style_expressive
}

@StringRes
private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.ENGLISH -> R.string.settings_language_english
    AppLanguage.CHINESE -> R.string.settings_language_chinese
}

internal inline fun languageLabel(label: String, coverage: Int?, percent: (Int) -> String): String =
    if (coverage == null || coverage >= 100) label else "$label (${percent(coverage)})"

private data class ThemeSeedSwatchColors(
    val top: Color,
    val bottom: Color,
    val center: Color,
    val onCenter: Color,
)

/** Maps a generated scheme to the swatch's roles, using the roles the app actually renders. */
private fun themeSeedSwatchColors(scheme: ColorScheme) = ThemeSeedSwatchColors(
    top = scheme.primaryContainer,
    bottom = scheme.secondaryContainer,
    center = scheme.primary,
    onCenter = scheme.onPrimary,
)

/**
 * "Pokéball" theme swatch (KernelSU-style, scaled down for Settings): a rounded surfaceContainer
 * tile holding a two-tone ball (top = primaryContainer, bottom = secondaryContainer) with a small
 * primary center button; selection grows the button into a ringed, checked badge.
 */
@Composable
private fun ThemeSeedSwatch(
    colors: ThemeSeedSwatchColors,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    centerIcon: ImageVector? = null,
) {
    val state = stringResource(if (isSelected) R.string.settings_selected else R.string.settings_not_selected)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description
                stateDescription = state
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(34.dp)) {
                drawArc(color = colors.top, startAngle = 180f, sweepAngle = 180f, useCenter = true)
                drawArc(color = colors.bottom, startAngle = 0f, sweepAngle = 180f, useCenter = true)
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .border(2.dp, colors.center, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.center),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.onCenter,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(colors.center),
                    contentAlignment = Alignment.Center,
                ) {
                    // System/Material You marker inside the center button when unselected.
                    if (centerIcon != null) {
                        Icon(
                            imageVector = centerIcon,
                            contentDescription = null,
                            tint = colors.onCenter,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
            }
        }
    }
}
