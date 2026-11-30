package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.LogBgColor
import com.mohgwatch.core.model.ThemeMode
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.WidgetBgColor
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.service.DataLayerSender
import com.mohgwatch.phone.ui.components.SettingsPage
import com.mohgwatch.phone.ui.theme.resolveAccentTheme
import com.mohgwatch.phone.ui.theme.themeSwatch
import com.mohgwatch.phone.util.tr
import com.mohgwatch.phone.widget.WidgetUpdateHelper
import kotlinx.coroutines.launch

data class ColorOption(
    val id: String,
    val label: String,
    val color: Color
)

enum class AppearanceSettingsSection { PHONE, WIDGETS, STATUS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsThemeScreen(
    section: AppearanceSettingsSection = AppearanceSettingsSection.PHONE,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val dataLayerSender = remember { DataLayerSender(context) }
    val settings by settingsStore.settingsFlow.collectAsState(initial = UserSettings())
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val title = when (section) {
        AppearanceSettingsSection.PHONE -> tr("Wygląd telefonu", "Phone appearance")
        AppearanceSettingsSection.WIDGETS -> tr("Widżety", "Widgets")
        AppearanceSettingsSection.STATUS -> tr("Ekran Status", "Status screen")
    }

    SettingsPage(title = title, onBack = onBack) {
        when (section) {
            AppearanceSettingsSection.PHONE -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(tr("Język", "Language"), style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "system" to tr("Systemowy", "System"),
                                "en" to tr("Angielski", "English"),
                                "pl" to tr("Polski", "Polish")
                            ).forEach { (code, label) ->
                                FilterChip(
                                    selected = settings.language == code,
                                    onClick = {
                                        scope.launch {
                                            val newSettings = settings.copy(language = code)
                                            settingsStore.saveSettings(newSettings)
                                            dataLayerSender.sendSettings(newSettings)
                                        }
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                com.mohgwatch.phone.ui.components.SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Zakładka Główna", "Home tab"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr("Odczyt, wykres i dziennik wstrzyknięć; otwiera się po uruchomieniu aplikacji. Po wyłączeniu startuje Status, a dane zostają zapisane.",
                                    "Reading, chart and injection log; opens when the app starts. When off, the app starts on Status and the data is kept."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.historyTabEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { settingsStore.saveSettings(settingsStore.getSettings().copy(historyTabEnabled = enabled)) }
                            }
                        )
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Wygląd aplikacji", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))

                        Text("Tryb", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = {
                                        scope.launch {
                                            val newSettings = settings.copy(themeMode = mode)
                                            settingsStore.saveSettings(newSettings)
                                        }
                                    },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Kolor wiodący", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val appThemeOptions = AppTheme.entries.filter { it != AppTheme.MATCH_GLUCOSE }.map { theme ->
                            ColorOption(
                                id = theme.name,
                                label = theme.label,
                                color = resolveAppThemeColor(theme, settings, isDark)
                            )
                        }
                        ColorSelector(
                            options = appThemeOptions,
                            selectedId = settings.appTheme.name,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedName ->
                                val theme = try { AppTheme.valueOf(selectedName) } catch (e: Exception) { AppTheme.DEFAULT }
                                scope.launch {
                                    val newSettings = settings.copy(appTheme = theme)
                                    settingsStore.saveSettings(newSettings)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(tr("Kolor akcentu", "Accent colour"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            tr("Przyciski tonalne (np. wyciszanie na ekranie Status), zaznaczone filtry i wskaźnik dolnego paska. „Uzależnij od koloru tła” bierze barwę kolorowego tła, a przy neutralnym tle barwę koloru wiodącego.",
                                "Tonal buttons (e.g. snooze on the Status screen), selected filters and the bottom bar indicator. “Match background” takes the hue of a coloured background, or the primary colour on a neutral one."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val accentOptions = AppTheme.entries.filter { it != AppTheme.MATCH_GLUCOSE }.map { theme ->
                            ColorOption(
                                id = theme.name,
                                label = theme.label,
                                color = themeSwatch(resolveAccentTheme(theme, settings.appTheme, settings.logBackgroundColor), isDark)
                                    ?: resolveAppThemeColor(AppTheme.DEFAULT, settings, isDark)
                            )
                        }
                        ColorSelector(
                            options = accentOptions,
                            selectedId = settings.accentTheme.name,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedName ->
                                val theme = runCatching { AppTheme.valueOf(selectedName) }.getOrDefault(AppTheme.MATCH_BACKGROUND)
                                scope.launch { settingsStore.saveSettings(settings.copy(accentTheme = theme)) }
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Kolor tła aplikacji", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val logBgOptions = LogBgColor.entries.map { bg ->
                            ColorOption(
                                id = bg.name,
                                label = bg.label,
                                color = resolveLogBgColor(bg)
                            )
                        }
                        ColorSelector(
                            options = logBgOptions,
                            selectedId = settings.logBackgroundColor.name,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedName ->
                                val bg = try { LogBgColor.valueOf(selectedName) } catch (e: Exception) { LogBgColor.WHITE }
                                scope.launch {
                                    val newSettings = settings.copy(logBackgroundColor = bg)
                                    settingsStore.saveSettings(newSettings)
                                }
                            }
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Opcja dobierania kolorów", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val pickerStyles = listOf(
                            "list" to "Nazwy z podglądem",
                            "grid" to "Tabela"
                        )
                        var pickerStyleExpanded by remember { mutableStateOf(false) }
                        val currentPickerStyleLabel = pickerStyles.find { it.first == settings.colorPickerStyle }?.second ?: "Nazwy z podglądem"

                        ExposedDropdownMenuBox(
                            expanded = pickerStyleExpanded,
                            onExpandedChange = { pickerStyleExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = currentPickerStyleLabel,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = pickerStyleExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = pickerStyleExpanded,
                                onDismissRequest = { pickerStyleExpanded = false }
                            ) {
                                pickerStyles.forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            scope.launch {
                                                val newSettings = settings.copy(colorPickerStyle = key)
                                                settingsStore.saveSettings(newSettings)
                                            }
                                            pickerStyleExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            AppearanceSettingsSection.STATUS -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        StatusToggle(
                            title = tr("Usuń nagłówek z zakładki Status", "Hide Status tab header"),
                            description = tr("Ukrywa tytuł 'Status Glukozy' i dopasowuje układ, aby wszystko mieściło się na ekranie bez przewijania",
                                "Hides the 'Glucose Status' title so everything fits on screen without scrolling"),
                            checked = settings.hideStatusHeader
                        ) { checked -> scope.launch { settingsStore.saveSettings(settings.copy(hideStatusHeader = checked)) } }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        StatusToggle(
                            title = tr("Pokazuj źródło danych", "Show data source"),
                            description = tr("Nazwa źródła (LibreLinkUp lub xDrip+) nad ostatnim odczytem. Komunikaty o braku danych zawsze ją podają.",
                                "Source name (LibreLinkUp or xDrip+) above the last reading. Missing-data messages always include it."),
                            checked = settings.showSourceOnStatus
                        ) { checked -> scope.launch { settingsStore.saveSettings(settings.copy(showSourceOnStatus = checked)) } }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        StatusToggle(
                            title = tr("Ukryj przycisk „Przerwij wszystkie alerty”", "Hide “Stop all alerts” button"),
                            description = tr("Przycisk usuwa wszystkie powiadomienia i zatrzymuje dźwięk, także alarmy rozłączenia i braku danych, których wyciszanie nie obejmuje",
                                "The button clears all notifications and stops sound, including disconnection and missing-data alarms that snoozing does not cover"),
                            checked = settings.hideClearAlertsButton
                        ) { checked -> scope.launch { settingsStore.saveSettings(settings.copy(hideClearAlertsButton = checked)) } }
                    }
                }
            }
            AppearanceSettingsSection.WIDGETS -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Wygląd widżetów", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))

                        Text("Kolor wiodący widżetów", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val widgetPrimaryOptions = AppTheme.entries.map { theme ->
                            ColorOption(
                                id = theme.name,
                                label = theme.label,
                                color = resolveAppThemeColor(theme, settings, isDark)
                            )
                        }
                        ColorSelector(
                            options = widgetPrimaryOptions,
                            selectedId = settings.widgetPrimaryTheme.name,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedName ->
                                val theme = try { AppTheme.valueOf(selectedName) } catch (e: Exception) { AppTheme.DEFAULT }
                                scope.launch {
                                    val newSettings = settings.copy(widgetPrimaryTheme = theme)
                                    settingsStore.saveSettings(newSettings)
                                    WidgetUpdateHelper.updateAllWidgets(context)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Kolor tła widżetów", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val widgetBgOptions = WidgetBgColor.entries.map { bg ->
                            ColorOption(
                                id = bg.name,
                                label = bg.label,
                                color = resolveWidgetBgColor(bg, isDark)
                            )
                        }
                        ColorSelector(
                            options = widgetBgOptions,
                            selectedId = settings.widgetBgColor.name,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedName ->
                                val bg = try { WidgetBgColor.valueOf(selectedName) } catch (e: Exception) { WidgetBgColor.SYSTEM }
                                scope.launch {
                                    val newSettings = settings.copy(widgetBgColor = bg)
                                    settingsStore.saveSettings(newSettings)
                                    WidgetUpdateHelper.updateAllWidgets(context)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Kolor stężenia glukozy", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                        val glucoseColorRawOptions = listOf(
                            "by_range" to "Zależny od poziomu (domyślny)",
                            "theme" to "Motyw systemowy",
                            "light" to "Jasny",
                            "dark" to "Ciemny",
                            "light_gray" to "Jasny szary",
                            "gray" to "Szary",
                            "dark_gray" to "Ciemny szary",
                            "primary" to "Kolor wiodący widżetów",
                            "blue" to "Niebieski",
                            "green" to "Zielony",
                            "amber" to "Bursztynowy",
                            "purple" to "Fioletowy",
                            "red" to "Czerwony"
                        )
                        val glucoseColorOptions = glucoseColorRawOptions.map { (key, label) ->
                            ColorOption(
                                id = key,
                                label = label,
                                color = resolveGlucoseColor(key, settings, isDark)
                            )
                        }
                        ColorSelector(
                            options = glucoseColorOptions,
                            selectedId = settings.widgetGlucoseColor,
                            mode = settings.colorPickerStyle,
                            onSelect = { selectedKey ->
                                scope.launch {
                                    val newSettings = settings.copy(widgetGlucoseColor = selectedKey)
                                    settingsStore.saveSettings(newSettings)
                                    WidgetUpdateHelper.updateAllWidgets(context)
                                }
                            }
                        )

                    }
                }
            }
        }
    }
}

@Composable
private fun StatusToggle(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun ColorPreviewSquare(
    color: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 20.dp,
    isSelected: Boolean = false
) {
    Box(
        modifier = modifier
            .size(size)
            .background(color, RoundedCornerShape(6.dp))
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(6.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(size * 0.65f),
                tint = if (color.luminance() > 0.5f) Color.Black else Color.White
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSelector(
    options: List<ColorOption>,
    selectedId: String,
    mode: String,
    onSelect: (String) -> Unit
) {
    val selectedOption = options.find { it.id == selectedId } ?: options.firstOrNull()

    if (mode == "grid") {
        Column {
            if (selectedOption != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    ColorPreviewSquare(color = selectedOption.color, size = 18.dp)
                    Text(
                        selectedOption.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            options.chunked(5).forEach { rowOptions ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowOptions.forEach { opt ->
                        val isSelected = opt.id == selectedId
                        ColorPreviewSquare(
                            color = opt.color,
                            size = 34.dp,
                            isSelected = isSelected,
                            modifier = Modifier.clickable { onSelect(opt.id) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    } else {
        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedTextField(
                value = selectedOption?.label ?: "",
                onValueChange = {},
                readOnly = true,
                leadingIcon = selectedOption?.let { { ColorPreviewSquare(color = it.color, size = 18.dp) } },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        leadingIcon = { ColorPreviewSquare(color = opt.color, size = 18.dp) },
                        text = { Text(opt.label) },
                        onClick = {
                            onSelect(opt.id)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

fun resolveAppThemeColor(theme: AppTheme, settings: UserSettings, isDark: Boolean): Color = themeSwatch(theme, isDark) ?: when (theme) {
    AppTheme.MATCH_GLUCOSE -> resolveGlucoseColor(settings.widgetGlucoseColor, settings, isDark)
    else -> resolveLogBgColor(settings.logBackgroundColor)
}

fun resolveLogBgColor(bg: LogBgColor): Color = when (bg) {
    LogBgColor.DEFAULT, LogBgColor.WHITE -> Color(0xFFFFFFFF)
    LogBgColor.GRAY -> Color(0xFFE5E7EB)
    LogBgColor.ORANGE -> Color(0xFFFFEDD5)
    LogBgColor.LIGHT_BLUE -> Color(0xFFE0F2FE)
    LogBgColor.MONOCHROME -> Color(0xFFF3F4F6)
    LogBgColor.PURPLE -> Color(0xFFF3E8FF)
    LogBgColor.DARK_GREEN -> Color(0xFFDCFCE7)
    LogBgColor.CRIMSON -> Color(0xFFFFE4E6)
    LogBgColor.VAPOR -> Color(0xFFFAE8FF)
    LogBgColor.TIDE -> Color(0xFFCCFBF1)
    LogBgColor.PULSE -> Color(0xFFEDE9FE)
    LogBgColor.ACID -> Color(0xFFFEF9C3)
}

fun resolveWidgetBgColor(bg: WidgetBgColor, isDark: Boolean): Color = when (bg) {
    WidgetBgColor.SYSTEM -> if (isDark) Color(0xFF121318) else Color(0xFFF9F8FE)
    WidgetBgColor.LIGHT -> Color(0xFFF9F8FE)
    WidgetBgColor.DARK -> Color(0xFF121318)
    WidgetBgColor.LIGHT_GRAY -> if (isDark) Color(0xFF475569) else Color(0xFFF1F5F9)
    WidgetBgColor.GRAY -> if (isDark) Color(0xFF242424) else Color(0xFFE5E7EB)
    WidgetBgColor.DARK_GRAY -> if (isDark) Color(0xFF1E293B) else Color(0xFF334155)
    WidgetBgColor.ORANGE -> if (isDark) Color(0xFF431407) else Color(0xFFFFEDD5)
    WidgetBgColor.LIGHT_BLUE -> if (isDark) Color(0xFF082F49) else Color(0xFFE0F2FE)
    WidgetBgColor.MONOCHROME -> if (isDark) Color(0xFF111827) else Color(0xFFF3F4F6)
    WidgetBgColor.PURPLE -> if (isDark) Color(0xFF3B0764) else Color(0xFFF3E8FF)
    WidgetBgColor.DARK_GREEN -> if (isDark) Color(0xFF052E16) else Color(0xFFDCFCE7)
    WidgetBgColor.CRIMSON -> if (isDark) Color(0xFF4C0519) else Color(0xFFFFE4E6)
    WidgetBgColor.VAPOR -> if (isDark) Color(0xFF350035) else Color(0xFFFAE8FF)
    WidgetBgColor.TIDE -> if (isDark) Color(0xFF042F2E) else Color(0xFFCCFBF1)
    WidgetBgColor.PULSE -> if (isDark) Color(0xFF2E1065) else Color(0xFFEDE9FE)
    WidgetBgColor.ACID -> if (isDark) Color(0xFF1F2405) else Color(0xFFFEF9C3)
}

fun resolveGlucoseColor(key: String, settings: UserSettings, isDark: Boolean): Color = when (key) {
    "theme" -> if (isDark) Color(0xFFF9FAFB) else Color(0xFF111827)
    "light" -> Color(0xFFFFFFFF)
    "dark" -> Color(0xFF111827)
    "light_gray" -> if (isDark) Color(0xFFCBD5E1) else Color(0xFF64748B)
    "gray" -> Color(0xFF9CA3AF)
    "dark_gray" -> if (isDark) Color(0xFF64748B) else Color(0xFF334155)
    "primary" -> resolveAppThemeColor(
        settings.widgetPrimaryTheme.takeUnless { it == AppTheme.MATCH_GLUCOSE } ?: AppTheme.DEFAULT,
        settings, isDark
    )
    "blue" -> if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    "green" -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    "amber" -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    "purple" -> if (isDark) Color(0xFFC084FC) else Color(0xFF9333EA)
    "red" -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    else -> Color(0xFF10B981) // by_range default (in range)
}
