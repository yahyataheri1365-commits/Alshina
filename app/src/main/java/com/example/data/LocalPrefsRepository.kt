package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shinaDataStore: DataStore<Preferences> by preferencesDataStore(name = "shina_local_prefs")

class LocalPrefsRepository(private val context: Context) {
    private val githubTokenKey = stringPreferencesKey("github_pat_token")
    private val backendUrlKey = stringPreferencesKey("external_backend_url")

    val githubTokenFlow: Flow<String> = context.shinaDataStore.data.map { prefs ->
        prefs[githubTokenKey].orEmpty()
    }

    val backendUrlFlow: Flow<String> = context.shinaDataStore.data.map { prefs ->
        prefs[backendUrlKey].orEmpty()
    }

    suspend fun saveGithubToken(token: String) {
        context.shinaDataStore.edit { prefs ->
            if (token.isBlank()) prefs.remove(githubTokenKey)
            else prefs[githubTokenKey] = token.trim()
        }
    }

    suspend fun saveBackendUrl(url: String) {
        context.shinaDataStore.edit { prefs ->
            if (url.isBlank()) prefs.remove(backendUrlKey)
            else prefs[backendUrlKey] = url.trim()
        }
    }
}
