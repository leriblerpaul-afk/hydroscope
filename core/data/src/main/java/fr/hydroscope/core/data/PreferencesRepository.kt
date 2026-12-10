package fr.hydroscope.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.hydroscope.core.model.ReadingMode
import fr.hydroscope.core.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "preferences")

data class UserPreferences(
    val readingMode: ReadingMode = ReadingMode.PUBLIC,
    val theme: ThemePreference = ThemePreference.SYSTEM,
)

/** Préférences stockées localement uniquement (aucun compte). */
class PreferencesRepository(private val context: Context) {
    private val readingKey = stringPreferencesKey("reading_mode")
    private val themeKey = stringPreferencesKey("theme")

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            readingMode = p[readingKey]?.let { runCatching { ReadingMode.valueOf(it) }.getOrNull() } ?: ReadingMode.PUBLIC,
            theme = p[themeKey]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() } ?: ThemePreference.SYSTEM,
        )
    }

    suspend fun setReadingMode(mode: ReadingMode) {
        context.dataStore.edit { it[readingKey] = mode.name }
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.dataStore.edit { it[themeKey] = theme.name }
    }
}
