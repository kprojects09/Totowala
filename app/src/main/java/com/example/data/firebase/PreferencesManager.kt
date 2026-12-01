package com.example.data.firebase

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.totoDataStore by preferencesDataStore(name = "toto_finder_prefs")

class PreferencesManager(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("language_code")
    private val keyTheme = stringPreferencesKey("theme_mode")

    val languageFlow: Flow<AppLanguage> = context.totoDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[keyLanguage])
    }

    val themeModeFlow: Flow<ThemeMode> = context.totoDataStore.data.map { prefs ->
        ThemeMode.safeParse(prefs[keyTheme])
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.totoDataStore.edit { prefs ->
            prefs[keyLanguage] = language.code
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.totoDataStore.edit { prefs ->
            prefs[keyTheme] = mode.name
        }
    }
}
