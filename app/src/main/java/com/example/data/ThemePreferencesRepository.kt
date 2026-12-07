package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "envvault_prefs")

class ThemePreferencesRepository(context: Context) {
  private val dataStore = context.applicationContext.themeDataStore
  private val themeKey = stringPreferencesKey("theme_mode")

  val themeMode: Flow<ThemeMode> =
    dataStore.data.map { prefs ->
      val raw = prefs[themeKey] ?: ThemeMode.SYSTEM.name
      ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    dataStore.edit { prefs -> prefs[themeKey] = mode.name }
  }
}
