package com.example.data.themes

import com.example.data.settings.SettingsDataStore
import com.example.domain.models.ThemeConfig
import com.example.domain.models.ThemePresets
import com.example.domain.repositories.ThemeRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class ThemeRepositoryImpl(
    private val settingsDataStore: SettingsDataStore
) : ThemeRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val singleThemeAdapter = moshi.adapter(ThemeConfig::class.java)
    private val listType = Types.newParameterizedType(List::class.java, ThemeConfig::class.java)
    private val themeListAdapter = moshi.adapter<List<ThemeConfig>>(listType)

    private var committedTheme: ThemeConfig = ThemePresets.MidnightGlass
    private var customThemes: MutableList<ThemeConfig> = mutableListOf()
    private val undoStack = ArrayDeque<ThemeConfig>()

    private val _activeTheme = MutableStateFlow(ThemePresets.MidnightGlass)
    override val activeTheme: StateFlow<ThemeConfig> = _activeTheme.asStateFlow()

    private val _savedThemes = MutableStateFlow(ThemePresets.all)
    override val savedThemes: StateFlow<List<ThemeConfig>> = _savedThemes.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    override val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    override val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    init {
        scope.launch {
            val json = settingsDataStore.customThemesJson.first()
            if (!json.isNullOrBlank()) {
                try {
                    val parsed = themeListAdapter.fromJson(json).orEmpty()
                    customThemes = parsed.map { it.sanitized().copy(isBuiltIn = false) }.toMutableList()
                } catch (_: Exception) {
                    customThemes = mutableListOf()
                }
            }
            refreshSavedList()

            val activeId = settingsDataStore.activeThemeId.first()
            val resolved = _savedThemes.value.firstOrNull { it.id == activeId }
                ?: ThemePresets.MidnightGlass
            committedTheme = resolved
            _activeTheme.value = resolved
        }
    }

    override fun previewThemeChange(transform: (ThemeConfig) -> ThemeConfig) {
        val current = _activeTheme.value
        val updated = transform(current).sanitized()
        if (updated == current) return

        undoStack.addLast(current)
        if (undoStack.size > 30) undoStack.removeFirst()
        _activeTheme.value = updated
        _canUndo.value = undoStack.isNotEmpty()
        _hasUnsavedChanges.value = updated != committedTheme
    }

    override fun selectTheme(themeId: String) {
        val found = _savedThemes.value.firstOrNull { it.id == themeId } ?: return
        undoStack.clear()
        committedTheme = found
        _activeTheme.value = found
        _canUndo.value = false
        _hasUnsavedChanges.value = false
        scope.launch {
            settingsDataStore.saveActiveThemeId(found.id)
        }
    }

    override suspend fun saveChanges() {
        val current = _activeTheme.value.sanitized()
        if (current.isBuiltIn) {
            // If user customized a built-in preset and hit Save, save an edited custom copy or update active state
            val customizedId = "${current.id}_custom"
            val existingIdx = customThemes.indexOfFirst { it.id == customizedId }
            val customCopy = current.copy(
                id = customizedId,
                name = "${current.name} (Edited)",
                isBuiltIn = false
            )
            if (existingIdx >= 0) {
                customThemes[existingIdx] = customCopy
            } else {
                customThemes.add(customCopy)
            }
            committedTheme = customCopy
            _activeTheme.value = customCopy
            persistCustomThemes()
            settingsDataStore.saveActiveThemeId(customCopy.id)
        } else {
            val idx = customThemes.indexOfFirst { it.id == current.id }
            if (idx >= 0) {
                customThemes[idx] = current
            } else {
                customThemes.add(current)
            }
            committedTheme = current
            _activeTheme.value = current
            persistCustomThemes()
            settingsDataStore.saveActiveThemeId(current.id)
        }
        undoStack.clear()
        _canUndo.value = false
        _hasUnsavedChanges.value = false
        refreshSavedList()
    }

    override fun cancelChanges() {
        undoStack.clear()
        _activeTheme.value = committedTheme
        _canUndo.value = false
        _hasUnsavedChanges.value = false
    }

    override fun undoLastChange() {
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        _activeTheme.value = previous
        _canUndo.value = undoStack.isNotEmpty()
        _hasUnsavedChanges.value = previous != committedTheme
    }

    override suspend fun resetEntireTheme() {
        val basePreset = ThemePresets.byId(committedTheme.id) ?: ThemePresets.MidnightGlass
        undoStack.clear()
        committedTheme = basePreset
        _activeTheme.value = basePreset
        _canUndo.value = false
        _hasUnsavedChanges.value = false
        settingsDataStore.saveActiveThemeId(basePreset.id)
    }

    override suspend fun saveAsCustomTheme(name: String) {
        val cleanName = name.trim().take(36).ifBlank { "Custom Theme" }
        val newTheme = _activeTheme.value.sanitized().copy(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            isBuiltIn = false
        )
        customThemes.add(newTheme)
        committedTheme = newTheme
        _activeTheme.value = newTheme
        undoStack.clear()
        _canUndo.value = false
        _hasUnsavedChanges.value = false
        persistCustomThemes()
        settingsDataStore.saveActiveThemeId(newTheme.id)
        refreshSavedList()
    }

    override suspend fun renameCustomTheme(themeId: String, newName: String) {
        val clean = newName.trim().take(36).ifBlank { return }
        val idx = customThemes.indexOfFirst { it.id == themeId }
        if (idx < 0) return
        val renamed = customThemes[idx].copy(name = clean)
        customThemes[idx] = renamed
        if (committedTheme.id == themeId) committedTheme = renamed
        if (_activeTheme.value.id == themeId) _activeTheme.value = _activeTheme.value.copy(name = clean)
        persistCustomThemes()
        refreshSavedList()
    }

    override suspend fun duplicateTheme(themeId: String) {
        val source = _savedThemes.value.firstOrNull { it.id == themeId } ?: return
        val copy = source.sanitized().copy(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = "${source.name.take(28)} Copy",
            isBuiltIn = false
        )
        customThemes.add(copy)
        persistCustomThemes()
        refreshSavedList()
        selectTheme(copy.id)
    }

    override suspend fun deleteCustomTheme(themeId: String) {
        val removed = customThemes.removeAll { it.id == themeId }
        if (!removed) return
        persistCustomThemes()
        refreshSavedList()
        if (_activeTheme.value.id == themeId) {
            selectTheme(ThemePresets.MidnightGlass.id)
        }
    }

    override suspend fun restoreFactoryPresets() {
        customThemes.clear()
        persistCustomThemes()
        refreshSavedList()
        selectTheme(ThemePresets.MidnightGlass.id)
    }

    override fun exportThemeJson(theme: ThemeConfig): String {
        return singleThemeAdapter.indent("  ").toJson(theme.sanitized())
    }

    override suspend fun importThemeJson(json: String): Result<ThemeConfig> {
        return try {
            if (json.length > 64_000) {
                return Result.failure(IllegalArgumentException("Theme file is too large."))
            }
            val parsed = singleThemeAdapter.fromJson(json)
                ?: return Result.failure(IllegalArgumentException("Invalid theme JSON format."))
            val sanitized = parsed.sanitized().copy(
                id = "import_${UUID.randomUUID().toString().take(8)}",
                isBuiltIn = false
            )
            customThemes.add(sanitized)
            persistCustomThemes()
            refreshSavedList()
            selectTheme(sanitized.id)
            Result.success(sanitized)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun persistCustomThemes() {
        val json = themeListAdapter.toJson(customThemes)
        settingsDataStore.saveCustomThemesJson(json)
    }

    private fun refreshSavedList() {
        _savedThemes.value = ThemePresets.all + customThemes
    }
}
