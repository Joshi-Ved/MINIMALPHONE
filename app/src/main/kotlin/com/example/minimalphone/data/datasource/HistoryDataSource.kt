package com.example.minimalphone.data.datasource

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.minimalphone.domain.model.DailyRecord
import com.example.minimalphone.util.retryReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Daily totals, kept because Android itself forgets detailed usage after about a week. */
class HistoryDataSource(context: Context) {

    private val dataStore = PreferenceDataStoreFactory.create(
        // A damaged file would otherwise crash the app, and so the home screen, at every start.
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    ) {
        context.preferencesDataStoreFile("focuslite_history")
    }

    private val recordsKey = stringSetPreferencesKey("daily_records")

    /** All saved days, oldest first, again after every save. Entries that cannot be read are left out. */
    fun observe(): Flow<List<DailyRecord>> = dataStore.data.retryReading().map { preferences ->
        preferences[recordsKey].orEmpty().mapNotNull(DailyRecord::decode).sortedBy { it.date }
    }

    /** Replaces the whole history with [records], keeping only the latest [MAX_DAYS]. */
    suspend fun save(records: List<DailyRecord>) {
        dataStore.edit { preferences ->
            preferences[recordsKey] = records.sortedBy { it.date }.takeLast(MAX_DAYS).map { it.encode() }.toSet()
        }
    }

    private companion object {
        const val MAX_DAYS = 365
    }
}
