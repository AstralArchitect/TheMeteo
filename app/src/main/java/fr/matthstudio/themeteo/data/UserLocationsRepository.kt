/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import android.os.Parcelable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import kotlin.math.abs

@Parcelize
@Serializable // Pour pouvoir le convertir en JSON et le stocker
data class SavedLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String, // Utile pour l'affichage
    val timezone: String? = null
) : Parcelable

fun SavedLocation.sameCoordinatesAs(other: SavedLocation): Boolean =
    abs(latitude - other.latitude) < 1e-4 && abs(longitude - other.longitude) < 1e-4

class UserLocationsRepository(private val dataStore: DataStore<Preferences>) {
    // Clé pour stocker la liste en JSON
    private val LOCATIONS_KEY = stringPreferencesKey("saved_locations_json")
    private val safeJson = Json { ignoreUnknownKeys = true }

    // Flow pour obtenir la liste des lieux en temps réel
    val savedLocations: Flow<List<SavedLocation>> = dataStore.data.map { preferences ->
        val jsonString = preferences[LOCATIONS_KEY]
        if (jsonString != null) {
            // Utilisez un bloc try-catch pour la robustesse
            try {
                safeJson.decodeFromString<List<SavedLocation>>(jsonString)
            } catch (e: Exception) {
                // En cas d'erreur de désérialisation, retournez une liste vide
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    private fun decodeList(jsonString: String?): List<SavedLocation> {
        if (jsonString == null) return emptyList()
        return try {
            safeJson.decodeFromString<List<SavedLocation>>(jsonString)
        } catch (_: Exception) {
            emptyList()
        }
    }

    // Fonction pour ajouter un lieu et retourner l'entrée effectivement enregistrée (nom dédupliqué ou existante)
    suspend fun addLocation(location: SavedLocation): SavedLocation {
        var result: SavedLocation = location
        dataStore.edit { preferences ->
            val currentList = decodeList(preferences[LOCATIONS_KEY])

            val existing = currentList.find { it.sameCoordinatesAs(location) }
            if (existing != null) {
                result = existing
                return@edit
            }

            // Gérer la collision de noms (ex: "Paris", "Paris 1", "Paris 2"...)
            val baseName = location.name.trim().ifBlank { "Lieu" }
            var finalName = baseName
            var counter = 1
            while (currentList.any { it.name.equals(finalName, ignoreCase = true) }) {
                finalName = "$baseName $counter"
                counter++
            }

            val locationToAdd = location.copy(name = finalName)
            result = locationToAdd
            val newList = currentList + locationToAdd
            preferences[LOCATIONS_KEY] = safeJson.encodeToString(newList)
        }
        return result
    }

    // Fonction pour supprimer un lieu (tolérant aux mises à jour de fuseau horaire)
    suspend fun removeLocation(location: SavedLocation): List<SavedLocation> {
        var remaining: List<SavedLocation> = emptyList()
        dataStore.edit { preferences ->
            val currentListJson = preferences[LOCATIONS_KEY] ?: return@edit
            val currentList = decodeList(currentListJson)

            val newList = currentList.filterNot { it.sameCoordinatesAs(location) }
            remaining = newList
            preferences[LOCATIONS_KEY] = safeJson.encodeToString(newList)
        }
        return remaining
    }

    /**
     * Met à jour l'ordre de la liste entière des lieux.
     */
    suspend fun reorderLocations(newList: List<SavedLocation>) {
        dataStore.edit { preferences ->
            preferences[LOCATIONS_KEY] = safeJson.encodeToString(newList)
        }
    }

    /**
     * Renomme une localisation existante en évitant les noms vides ou doublons.
     */
    suspend fun renameLocation(location: SavedLocation, newName: String): SavedLocation? {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return null

        var updated: SavedLocation? = null
        dataStore.edit { preferences ->
            val currentListJson = preferences[LOCATIONS_KEY] ?: return@edit
            val currentList = decodeList(currentListJson)

            var finalName = trimmed
            var counter = 1
            while (currentList.any { !it.sameCoordinatesAs(location) && it.name.equals(finalName, ignoreCase = true) }) {
                finalName = "$trimmed $counter"
                counter++
            }

            val newList = currentList.map {
                if (it.sameCoordinatesAs(location)) {
                    it.copy(name = finalName).also { renamed -> updated = renamed }
                } else {
                    it
                }
            }
            if (updated != null) {
                preferences[LOCATIONS_KEY] = safeJson.encodeToString(newList)
            }
        }
        return updated
    }

    /**
     * Met à jour le fuseau horaire (IANA) d'une localisation sauvegardée.
     */
    suspend fun updateLocationTimezone(latitude: Double, longitude: Double, timezone: String) {
        dataStore.edit { preferences ->
            val currentListJson = preferences[LOCATIONS_KEY] ?: return@edit
            val currentList = decodeList(currentListJson)

            var changed = false
            val newList = currentList.map {
                if (abs(it.latitude - latitude) < 1e-4 && abs(it.longitude - longitude) < 1e-4 && it.timezone != timezone) {
                    changed = true
                    it.copy(timezone = timezone)
                } else {
                    it
                }
            }
            if (changed) {
                preferences[LOCATIONS_KEY] = safeJson.encodeToString(newList)
            }
        }
    }
}
