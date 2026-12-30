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
import com.mohgwatch.phone.widget.WidgetThemeHelper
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
        AppearanceSettingsSection.PHONE -> "Wygląd telefonu"
        AppearanceSettingsSection.WIDGETS -> "Widżety"
        AppearanceSettingsSection.STATUS -> "Ekran Status"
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
                                            settingsStore.update { it.copy(themeMode = mode) }
                                        }
                                    },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        EnumColorSelector(
                            "Kolor wiodący", AppTheme.entries.filter { it != AppTheme.MATCH_GLUCOSE }, settings.appTheme, settings.colorPickerStyle,
                            label = { it.label }, color = { resolveAppThemeColor(it, settings, isDark) }
                        ) { choice ->
                            scope.launch {
                                settingsStore.update { it.copy(appTheme = choice) }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        EnumColorSelector(
                            "Kolor akcentu", AppTheme.entries.filter { it != AppTheme.MATCH_GLUCOSE }, settings.accentTheme, settings.colorPickerStyle,
                            description = "Przyciski tonalne (np. wyciszanie na ekranie Status), zaznaczone filtry i wskaźnik dolnego paska. „Uzależnij od koloru tła” bierze barwę kolorowego tła, a przy neutralnym tle barwę koloru wiodącego.",
                            label = { it.label }, color = {
                                themeSwatch(resolveAccentTheme(it, settings.appTheme, settings.logBackgroundColor), isDark)
                                    ?: resolveAppThemeColor(AppTheme.DEFAULT, settings, isDark)
                            }
                        ) { choice ->
                            scope.launch {
                                settingsStore.update { it.copy(accentTheme = choice) }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        EnumColorSelector(
                            "Kolor tła aplikacji", LogBgColor.entries, settings.logBackgroundColor, settings.colorPickerStyle,
                            label = { it.label }, color = { resolveLogBgColor(it) }
                        ) { choice ->
                            scope.launch {
                                settingsStore.update { it.copy(logBackgroundColor = choice) }
                            }
                        }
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
                                                settingsStore.update { it.copy(colorPickerStyle = key) }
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
                            title = "Usuń nagłówek z zakładki Status",
                            description = "Ukrywa tytuł 'Status Glukozy' i dopasowuje układ, aby wszystko mieściło się na ekranie bez przewijania",
                            checked = settings.hideStatusHeader
                        ) { checked -> scope.launch { settingsStore.update { it.copy(hideStatusHeader = checked) } } }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        StatusToggle(
                            title = "Pokazuj źródło danych",
                            description = "Nazwa źródła (LibreLinkUp lub xDrip+) nad ostatnim odczytem. Komunikaty o braku danych zawsze ją podają.",
                            checked = settings.showSourceOnStatus
                        ) { checked -> scope.launch { settingsStore.update { it.copy(showSourceOnStatus = checked) } } }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        StatusToggle(
                            title = "Ukryj przycisk „Przerwij wszystkie alerty”",
                            description = "Przycisk usuwa wszystkie powiadomienia i zatrzymuje dźwięk, także alarmy rozłączenia i braku danych, których wyciszanie nie obejmuje",
                            checked = settings.hideClearAlertsButton
                        ) { checked -> scope.launch { settingsStore.update { it.copy(hideClearAlertsButton = checked) } } }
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

                        EnumColorSelector(
                            "Kolor wiodący widżetów", AppTheme.entries, settings.widgetPrimaryTheme, settings.colorPickerStyle,
                            label = { it.label }, color = { resolveAppThemeColor(it, settings, isDark) }
                        ) { choice ->
                            scope.launch {
                                settingsStore.update { it.copy(widgetPrimaryTheme = choice) }
                                WidgetUpdateHelper.updateAllWidgets(context)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        EnumColorSelector(
                            "Kolor tła widżetów", WidgetBgColor.entries, settings.widgetBgColor, settings.colorPickerStyle,
                            label = { it.label }, color = { WidgetThemeHelper.surfaceColor(it, isDark) }
                        ) { choice ->
                            scope.launch {
                                settingsStore.update { it.copy(widgetBgColor = choice) }
                                WidgetUpdateHelper.updateAllWidgets(context)
                            }
                        }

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
                                    settingsStore.update { it.copy(widgetGlucoseColor = selectedKey) }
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

/** A titled [ColorSelector] for a setting stored as an enum. */
@Composable
private fun <T : Enum<T>> EnumColorSelector(
    title: String,
    entries: List<T>,
    selected: T,
    mode: String,
    description: String? = null,
    label: (T) -> String,
    color: (T) -> Color,
    onSelect: (T) -> Unit
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    if (description != null) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(modifier = Modifier.height(8.dp))
    ColorSelector(
        options = entries.map { ColorOption(it.name, label(it), color(it)) },
        selectedId = selected.name,
        mode = mode,
        onSelect = { name -> onSelect(entries.first { it.name == name }) }
    )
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
    "blue" -> themeSwatch(AppTheme.BLUE, isDark)!!
    "green" -> themeSwatch(AppTheme.GREEN, isDark)!!
    "amber" -> themeSwatch(AppTheme.AMBER, isDark)!!
    "purple" -> themeSwatch(AppTheme.PURPLE, isDark)!!
    "red" -> themeSwatch(AppTheme.RED, isDark)!!
    else -> Color(0xFF10B981) // by_range default (in range)
}
