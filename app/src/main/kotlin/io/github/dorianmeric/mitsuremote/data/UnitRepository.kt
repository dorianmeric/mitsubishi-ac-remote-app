package io.github.dorianmeric.mitsuremote.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.dorianmeric.mitsuremote.core.store.UnitStore
import io.github.dorianmeric.mitsuremote.core.store.UnitStoreCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "units")

/** Persists the [UnitStore] as a single escaped string in DataStore. */
class UnitRepository(private val context: Context) {

    private val unitsKey = stringPreferencesKey("units")

    val store: Flow<UnitStore?> = context.dataStore.data.map { prefs ->
        prefs[unitsKey]?.let { UnitStoreCodec.decode(it) }
    }

    suspend fun save(store: UnitStore) {
        context.dataStore.edit { prefs ->
            prefs[unitsKey] = UnitStoreCodec.encode(store)
        }
    }
}
