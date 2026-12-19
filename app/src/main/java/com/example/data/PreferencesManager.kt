package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hessa_prefs")

class PreferencesManager(private val context: Context) {
    private val themeKey = stringPreferencesKey("dark_mode_pref")

    val darkModePref: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[themeKey] ?: "system"
    }

    suspend fun setDarkModePref(value: String) {
        context.dataStore.edit { prefs ->
            prefs[themeKey] = value
        }
    }
}
