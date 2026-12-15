package com.example.data.db

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "sk_studio_prefs")

class AppPreferences(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val LAST_PROJECT_ID = stringPreferencesKey("last_active_project_id")
        val PROXY_PREVIEW = booleanPreferencesKey("proxy_preview_enabled")
    }

    val languageFlow: Flow<AppLanguage> = context.studioDataStore.data.map { prefs ->
        if (prefs[Keys.LANGUAGE] == AppLanguage.HINDI.code) AppLanguage.HINDI else AppLanguage.ENGLISH
    }

    val lastProjectIdFlow: Flow<String?> = context.studioDataStore.data.map { prefs ->
        prefs[Keys.LAST_PROJECT_ID]
    }

    val proxyPreviewEnabledFlow: Flow<Boolean> = context.studioDataStore.data.map { prefs ->
        prefs[Keys.PROXY_PREVIEW] ?: false
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }

    suspend fun setLastProjectId(projectId: String?) {
        context.studioDataStore.edit { prefs ->
            if (projectId == null) prefs.remove(Keys.LAST_PROJECT_ID)
            else prefs[Keys.LAST_PROJECT_ID] = projectId
        }
    }

    suspend fun setProxyPreviewEnabled(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PROXY_PREVIEW] = enabled
        }
    }
}
