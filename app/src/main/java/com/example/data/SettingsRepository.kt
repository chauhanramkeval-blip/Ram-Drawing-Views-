package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.cad.model.CadUnit
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cadDataStore by preferencesDataStore(name = "dwg_pro_settings")

data class CadSettings(
    val defaultUnit: CadUnit = CadUnit.MM,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val gridVisible: Boolean = true,
    val gridSpacing: Double = 20.0,
    val gridSnapEnabled: Boolean = false,
    val osnapEnabled: Boolean = true,
    val orthoEnabled: Boolean = false,
    val polarEnabled: Boolean = true,
    val polarAngleDeg: Double = 45.0,
    val dynamicInput: Boolean = true,
    val showLineWeights: Boolean = true,
    val crosshairFullScreen: Boolean = false,
    val autosaveIntervalSec: Int = 60,
    val defaultTextHeight: Double = 12.0,
    val defaultFilletRadius: Double = 12.0,
    val defaultOffsetDist: Double = 15.0,
    val favoriteCommandIds: Set<String> = emptySet(),
    val recentCommandIds: List<String> = emptyList(),
    val dwgConverterUrl: String = ""
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_UNIT = stringPreferencesKey("default_unit")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val GRID_VISIBLE = booleanPreferencesKey("grid_visible")
        val GRID_SPACING = doublePreferencesKey("grid_spacing")
        val GRID_SNAP = booleanPreferencesKey("grid_snap")
        val OSNAP = booleanPreferencesKey("osnap")
        val ORTHO = booleanPreferencesKey("ortho")
        val POLAR = booleanPreferencesKey("polar")
        val POLAR_ANGLE = doublePreferencesKey("polar_angle")
        val DYNAMIC_INPUT = booleanPreferencesKey("dynamic_input")
        val SHOW_LINEWEIGHTS = booleanPreferencesKey("show_lineweights")
        val CROSSHAIR_FULL = booleanPreferencesKey("crosshair_full")
        val AUTOSAVE_SEC = intPreferencesKey("autosave_sec")
        val TEXT_HEIGHT = doublePreferencesKey("text_height")
        val FILLET_RADIUS = doublePreferencesKey("fillet_radius")
        val OFFSET_DIST = doublePreferencesKey("offset_dist")
        val FAVORITE_COMMANDS = stringPreferencesKey("favorite_commands")
        val RECENT_COMMANDS = stringPreferencesKey("recent_commands")
        val DWG_CONVERTER_URL = stringPreferencesKey("dwg_converter_url")
    }

    val settingsFlow: Flow<CadSettings> = context.cadDataStore.data.map { p ->
        val unitName = p[Keys.DEFAULT_UNIT] ?: CadUnit.MM.name
        val modeName = p[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        CadSettings(
            defaultUnit = CadUnit.entries.firstOrNull { it.name == unitName } ?: CadUnit.MM,
            themeMode = ThemeMode.entries.firstOrNull { it.name == modeName } ?: ThemeMode.DARK,
            gridVisible = p[Keys.GRID_VISIBLE] ?: true,
            gridSpacing = p[Keys.GRID_SPACING] ?: 20.0,
            gridSnapEnabled = p[Keys.GRID_SNAP] ?: false,
            osnapEnabled = p[Keys.OSNAP] ?: true,
            orthoEnabled = p[Keys.ORTHO] ?: false,
            polarEnabled = p[Keys.POLAR] ?: true,
            polarAngleDeg = p[Keys.POLAR_ANGLE] ?: 45.0,
            dynamicInput = p[Keys.DYNAMIC_INPUT] ?: true,
            showLineWeights = p[Keys.SHOW_LINEWEIGHTS] ?: true,
            crosshairFullScreen = p[Keys.CROSSHAIR_FULL] ?: false,
            autosaveIntervalSec = p[Keys.AUTOSAVE_SEC] ?: 60,
            defaultTextHeight = p[Keys.TEXT_HEIGHT] ?: 12.0,
            defaultFilletRadius = p[Keys.FILLET_RADIUS] ?: 12.0,
            defaultOffsetDist = p[Keys.OFFSET_DIST] ?: 15.0,
            favoriteCommandIds = p[Keys.FAVORITE_COMMANDS]
                ?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
            recentCommandIds = p[Keys.RECENT_COMMANDS]
                ?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
            dwgConverterUrl = p[Keys.DWG_CONVERTER_URL] ?: ""
        )
    }

    suspend fun update(transform: (CadSettings) -> CadSettings) {
        context.cadDataStore.edit { p ->
            val current = CadSettings(
                defaultUnit = CadUnit.entries.firstOrNull { it.name == (p[Keys.DEFAULT_UNIT] ?: "MM") } ?: CadUnit.MM,
                themeMode = ThemeMode.entries.firstOrNull { it.name == (p[Keys.THEME_MODE] ?: "DARK") } ?: ThemeMode.DARK,
                gridVisible = p[Keys.GRID_VISIBLE] ?: true,
                gridSpacing = p[Keys.GRID_SPACING] ?: 20.0,
                gridSnapEnabled = p[Keys.GRID_SNAP] ?: false,
                osnapEnabled = p[Keys.OSNAP] ?: true,
                orthoEnabled = p[Keys.ORTHO] ?: false,
                polarEnabled = p[Keys.POLAR] ?: true,
                polarAngleDeg = p[Keys.POLAR_ANGLE] ?: 45.0,
                dynamicInput = p[Keys.DYNAMIC_INPUT] ?: true,
                showLineWeights = p[Keys.SHOW_LINEWEIGHTS] ?: true,
                crosshairFullScreen = p[Keys.CROSSHAIR_FULL] ?: false,
                autosaveIntervalSec = p[Keys.AUTOSAVE_SEC] ?: 60,
                defaultTextHeight = p[Keys.TEXT_HEIGHT] ?: 12.0,
                defaultFilletRadius = p[Keys.FILLET_RADIUS] ?: 12.0,
                defaultOffsetDist = p[Keys.OFFSET_DIST] ?: 15.0,
                favoriteCommandIds = p[Keys.FAVORITE_COMMANDS]
                    ?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
                recentCommandIds = p[Keys.RECENT_COMMANDS]
                    ?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
                dwgConverterUrl = p[Keys.DWG_CONVERTER_URL] ?: ""
            )
            val next = transform(current)
            p[Keys.DEFAULT_UNIT] = next.defaultUnit.name
            p[Keys.THEME_MODE] = next.themeMode.name
            p[Keys.GRID_VISIBLE] = next.gridVisible
            p[Keys.GRID_SPACING] = next.gridSpacing
            p[Keys.GRID_SNAP] = next.gridSnapEnabled
            p[Keys.OSNAP] = next.osnapEnabled
            p[Keys.ORTHO] = next.orthoEnabled
            p[Keys.POLAR] = next.polarEnabled
            p[Keys.POLAR_ANGLE] = next.polarAngleDeg
            p[Keys.DYNAMIC_INPUT] = next.dynamicInput
            p[Keys.SHOW_LINEWEIGHTS] = next.showLineWeights
            p[Keys.CROSSHAIR_FULL] = next.crosshairFullScreen
            p[Keys.AUTOSAVE_SEC] = next.autosaveIntervalSec
            p[Keys.TEXT_HEIGHT] = next.defaultTextHeight
            p[Keys.FILLET_RADIUS] = next.defaultFilletRadius
            p[Keys.OFFSET_DIST] = next.defaultOffsetDist
            p[Keys.FAVORITE_COMMANDS] = next.favoriteCommandIds.joinToString(",")
            p[Keys.RECENT_COMMANDS] = next.recentCommandIds.joinToString(",")
            p[Keys.DWG_CONVERTER_URL] = next.dwgConverterUrl
        }
    }
}
