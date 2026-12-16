package com.heksas.skonis

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

// Retain the original file/key so existing visits survive this upgrade.
private val Context.visitDataStore by preferencesDataStore("skonis_visits")

private object AccountDiaryStore {
    private var store: androidx.datastore.core.DataStore<Preferences>? = null

    @Synchronized
    fun get(context: Context): androidx.datastore.core.DataStore<Preferences> =
        store ?: PreferenceDataStoreFactory.create(produceFile = {
            java.io.File(context.noBackupFilesDir, "skonis_accounts.preferences_pb")
        }).also { store = it }
}

class VisitRepository(private val context: Context, private val accountId: String? = null) {
    private val store = if (accountId == null) context.applicationContext.visitDataStore else AccountDiaryStore.get(context.applicationContext)
    fun forAccount(id: String) = VisitRepository(context, id)
    private fun key(name: String) = stringPreferencesKey(if (accountId == null) name else "account_${accountId}_$name")
    private val baseKey = key("sync_base")
    private val importedKey = key("imported")
    private val visitsKey = key("visits_json_v1")
    private val restaurantsKey = key("restaurants_json_v1")
    private val dishesKey = key("dish_catalog_json_v1")
    private val categoriesKey = key("dish_categories_json_v1")
    val diary: Flow<DiarySnapshot> = store.data.map(::decode).flowOn(Dispatchers.IO)

    suspend fun save(visit: VisitUi, addedCategories: List<DishCategory> = emptyList()): DiarySnapshot =
        update { it.withVisit(visit, addedCategories) }
    suspend fun updateAddress(id: String, address: String): DiarySnapshot = update { it.withRestaurantAddress(id, address) }
    suspend fun deleteDishReview(visitId: String, dishId: String): DiarySnapshot =
        update { it.withoutDishReview(visitId, dishId) }
    suspend fun delete(id: String): DiarySnapshot = update { it.withoutVisit(id) }
    suspend fun ensureRestaurant(restaurant: RestaurantUi): DiarySnapshot =
        update { it.ensureRestaurant(restaurant) }
    suspend fun setSaved(restaurant: RestaurantUi, saved: Boolean): DiarySnapshot =
        update { it.withSavedRestaurant(restaurant, saved) }

    private fun decode(values: Preferences): DiarySnapshot = DiarySnapshot(
        visits = DiaryJson.decodeVisits(values[visitsKey] ?: "[]"),
        restaurants = DiaryJson.decodeRestaurants(values[restaurantsKey] ?: "[]"),
        dishCatalog = DiaryJson.decodeCatalog(values[dishesKey] ?: "[]"),
        customCategories = DiaryJson.decodeCategories(values[categoriesKey] ?: "[]")
    ).withDishCatalog()

    internal data class SyncState(val diary: DiarySnapshot, val base: DiarySnapshot?, val imported: Boolean)

    internal suspend fun syncState(): SyncState {
        val values = store.data.first()
        return SyncState(decode(values), values[baseKey]?.let { DiaryJson.decodeSnapshot(org.json.JSONObject(it)) },
            values[importedKey] == "true")
    }

    internal suspend fun importOffline(offline: DiarySnapshot) {
        store.edit { values ->
            if (values[importedKey] == "true") return@edit
            encode(values, mergeDiary(DiarySnapshot(), offline, decode(values)))
            values[importedKey] = "true"
        }
    }

    internal suspend fun acceptSync(sampled: DiarySnapshot, synced: DiarySnapshot, retained: DiarySnapshot = synced) {
        store.edit { values ->
            encode(values, mergeDiary(sampled, retained, decode(values)))
            values[baseKey] = DiaryJson.encodeSnapshot(synced).toString()
        }
    }

    private fun encode(values: androidx.datastore.preferences.core.MutablePreferences, diary: DiarySnapshot) {
        values[visitsKey] = DiaryJson.encodeVisits(diary.visits)
        values[restaurantsKey] = DiaryJson.encodeRestaurants(diary.restaurants)
        values[dishesKey] = DiaryJson.encodeCatalog(diary.dishCatalog)
        values[categoriesKey] = DiaryJson.encodeCategories(diary.customCategories)
    }

    private suspend fun update(transform: (DiarySnapshot) -> DiarySnapshot): DiarySnapshot {
        val values = store.edit { preferences -> encode(preferences, transform(decode(preferences))) }
        return decode(values)
    }
}
