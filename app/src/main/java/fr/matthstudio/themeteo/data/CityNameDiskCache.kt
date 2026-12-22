/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.math.abs
import fr.matthstudio.themeteo.utilClasses.round

@Serializable
data class CityDiskEntry(
    val key: String,
    val name: String,
    val lastAccessed: Long = System.currentTimeMillis()
)

/**
 * Cache disque persistant pour les noms de ville issus du géocodage inverse.
 * Fonctionne selon une politique LRU (Least Recently Used) avec une taille maximale fixée.
 * Lorsque la limite est atteinte, les entrées les moins récemment fréquentées sont évincées.
 */
class CityNameDiskCache(
    private val context: Context,
    private val maxEntries: Int = 100,
    private val fileName: String = "city_names_lru.json",
    private val includeLanguage: Boolean = true
) {
    private val mutex = Mutex()
    private val cacheFile = File(context.cacheDir, fileName)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    // Map ordonnée en RAM basée sur l'ordre d'accès (accessOrder = true).
    // Quand size > maxEntries, l'entrée la moins récemment consultée est automatiquement évincée.
    private val memoryLru = object : LinkedHashMap<String, CityDiskEntry>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CityDiskEntry>?): Boolean {
            return size > maxEntries
        }
    }

    private var isLoaded = false
    private var readHitsSinceSave = 0

    /**
     * Arrondit les coordonnées à 2 décimales (~1.1 km).
     * Permet d'obtenir un hit immédiat pour tous les déplacements au sein d'une même commune/zone.
     */
    fun formatKey(lat: Double, lon: Double): String {
        val rawLat = round(lat * 100.0) / 100.0
        val rawLon = round(lon * 100.0) / 100.0
        val rLat = if (abs(rawLat) < 0.0005) 0.0 else rawLat
        val rLon = if (abs(rawLon) < 0.0005) 0.0 else rawLon
        val coordKey = String.format(Locale.US, "%.2f,%.2f", rLat, rLon)
        return if (includeLanguage) {
            "${coordKey}_${Locale.getDefault().language}"
        } else {
            coordKey
        }
    }

    private suspend fun ensureLoadedLocked() {
        if (isLoaded) return
        val loaded = withContext(Dispatchers.IO) {
            try {
                if (cacheFile.exists()) {
                    val content = cacheFile.readText()
                    if (content.isNotBlank()) {
                        val entries = json.decodeFromString<List<CityDiskEntry>>(content)
                        // Trie par ordre d'accès pour reconstruire l'ordre LRU exact
                        entries.sortedBy { it.lastAccessed }.takeLast(maxEntries)
                    } else {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CityNameDiskCache", "Erreur lors du chargement du cache disque des villes", e)
                null
            }
        }
        if (loaded != null) {
            loaded.forEach { entry ->
                memoryLru[entry.key] = entry
            }
            isLoaded = true
        }
    }

    suspend fun get(lat: Double, lon: Double): String? = mutex.withLock {
        ensureLoadedLocked()
        val key = formatKey(lat, lon)
        val entry = memoryLru[key]
        if (entry != null) {
            memoryLru[key] = entry.copy(lastAccessed = System.currentTimeMillis())
            readHitsSinceSave++
            if (readHitsSinceSave >= 20) {
                saveToDiskLocked()
            }
        }
        entry?.name
    }

    suspend fun put(lat: Double, lon: Double, name: String) = mutex.withLock {
        ensureLoadedLocked()
        val key = formatKey(lat, lon)
        memoryLru[key] = CityDiskEntry(key = key, name = name, lastAccessed = System.currentTimeMillis())
        saveToDiskLocked()
    }

    private suspend fun saveToDiskLocked() {
        readHitsSinceSave = 0
        val snapshot = memoryLru.values.toList()
        withContext(Dispatchers.IO) {
            try {
                val content = json.encodeToString(snapshot)
                val tempFile = File(context.cacheDir, "$fileName.tmp")
                tempFile.writeText(content)
                if (tempFile.exists()) {
                    tempFile.renameTo(cacheFile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CityNameDiskCache", "Erreur lors de la sauvegarde du cache disque des villes", e)
            }
        }
    }
}
