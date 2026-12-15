package com.antomanc.bit.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antomanc.bit.data.AppSettings
import com.antomanc.bit.data.ThemeChoice
import com.antomanc.bit.data.WeightUnit
import com.antomanc.bit.ui.LocalStrings
import com.antomanc.bit.ui.components.BitIcons
import com.antomanc.bit.ui.theme.colorSchemeFor

@Composable
fun SettingsSheet(
    settings: AppSettings,
    demoAvailable: Boolean,
    onUnit: (WeightUnit) -> Unit,
    onAutoSave: (Boolean) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onTheme: (ThemeChoice) -> Unit,
    onDemo: () -> Unit,
    onDiagnostics: () -> Unit,
    onGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme

    BitSheet(onDismiss = onDismiss) {
        SheetHeader(title = strings.settingsTitle) {
            TextButton(onClick = onDismiss) {
                Text(strings.done, color = scheme.primary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            SectionLabel(strings.paletteTitle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PaletteChoice(
                    choice = ThemeChoice.Sage,
                    label = strings.paletteSage,
                    selected = settings.theme == ThemeChoice.Sage,
                    onClick = { onTheme(ThemeChoice.Sage) },
                    modifier = Modifier.weight(1f),
                )
                PaletteChoice(
                    choice = ThemeChoice.Copper,
                    label = strings.paletteCopper,
                    selected = settings.theme == ThemeChoice.Copper,
                    onClick = { onTheme(ThemeChoice.Copper) },
                    modifier = Modifier.weight(1f),
                )
                PaletteChoice(
                    choice = ThemeChoice.Mono,
                    label = strings.paletteMono,
                    selected = settings.theme == ThemeChoice.Mono,
                    onClick = { onTheme(ThemeChoice.Mono) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            SectionLabel(strings.unitLabel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ChoicePill(
                    label = strings.grams,
                    selected = settings.unit == WeightUnit.Grams,
                    onClick = { onUnit(WeightUnit.Grams) },
                    modifier = Modifier.weight(1f),
                )
                ChoicePill(
                    label = strings.ounces,
                    selected = settings.unit == WeightUnit.Ounces,
                    onClick = { onUnit(WeightUnit.Ounces) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(12.dp))
            SettingSwitch(
                title = strings.autoSaveTitle,
                body = strings.autoSaveBody,
                checked = settings.autoSave,
                onChange = onAutoSave,
            )
            SettingSwitch(
                title = strings.keepScreenOnTitle,
                body = strings.keepScreenOnBody,
                checked = settings.keepScreenOn,
                onChange = onKeepScreenOn,
            )
            SettingSwitch(
                title = strings.hapticsTitle,
                body = strings.hapticsBody,
                checked = settings.haptics,
                onChange = onHaptics,
            )
            SettingSwitch(
                title = strings.dynamicColorTitle,
                body = strings.dynamicColorBody,
                checked = settings.dynamicColor,
                onChange = onDynamicColor,
            )
            if (demoAvailable) {
                SettingSwitch(
                    title = strings.demoTitle,
                    body = strings.demoBody,
                    checked = false,
                    onChange = { if (it) onDemo() },
                )
            }

            Spacer(Modifier.height(8.dp))
            NavRow(
                icon = BitIcons.Pulse,
                label = strings.diagnostics,
                onClick = onDiagnostics,
            )
            NavRow(
                icon = BitIcons.Bookmark,
                label = strings.guideTitle,
                onClick = onGuide,
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = strings.aboutPill,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun PaletteChoice(
    choice: ThemeChoice,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val preview = colorSchemeFor(choice, isSystemInDarkTheme())
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(preview.surface)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) preview.primary else preview.outlineVariant,
                    shape = CircleShape,
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(preview.primary),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 9.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(preview.tertiary),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NavRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
        )
    }
}
