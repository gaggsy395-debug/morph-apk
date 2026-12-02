package com.example.domain.repositories

import com.example.domain.models.ThemeConfig
import kotlinx.coroutines.flow.StateFlow

interface ThemeRepository {
    val activeTheme: StateFlow<ThemeConfig>
    val savedThemes: StateFlow<List<ThemeConfig>>
    val canUndo: StateFlow<Boolean>
    val hasUnsavedChanges: StateFlow<Boolean>

    fun previewThemeChange(transform: (ThemeConfig) -> ThemeConfig)
    fun selectTheme(themeId: String)
    suspend fun saveChanges()
    fun cancelChanges()
    fun undoLastChange()
    suspend fun resetEntireTheme()
    suspend fun saveAsCustomTheme(name: String)
    suspend fun renameCustomTheme(themeId: String, newName: String)
    suspend fun duplicateTheme(themeId: String)
    suspend fun deleteCustomTheme(themeId: String)
    suspend fun restoreFactoryPresets()
    fun exportThemeJson(theme: ThemeConfig): String
    suspend fun importThemeJson(json: String): Result<ThemeConfig>
}
