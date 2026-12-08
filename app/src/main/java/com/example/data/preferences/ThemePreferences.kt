package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.FreeLlmModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.profitEarnDataStore by preferencesDataStore(name = "profitearn_prefs")

class ThemePreferences(private val context: Context) {
    private val keyDarkTheme = booleanPreferencesKey("is_dark_theme")
    private val keySelectedModel = stringPreferencesKey("selected_free_model")

    val isDarkThemeFlow: Flow<Boolean> = context.applicationContext.profitEarnDataStore.data
        .map { prefs -> prefs[keyDarkTheme] ?: true } // Institutional dark-mode-first default

    val selectedModelFlow: Flow<FreeLlmModel> = context.applicationContext.profitEarnDataStore.data
        .map { prefs ->
            val saved = prefs[keySelectedModel] ?: FreeLlmModel.OPENROUTER_FREE.modelId
            FreeLlmModel.fromId(saved)
        }

    suspend fun setDarkTheme(darkTheme: Boolean) {
        context.applicationContext.profitEarnDataStore.edit { prefs ->
            prefs[keyDarkTheme] = darkTheme
        }
    }

    suspend fun setSelectedModel(model: FreeLlmModel) {
        context.applicationContext.profitEarnDataStore.edit { prefs ->
            prefs[keySelectedModel] = model.modelId
        }
    }
}
