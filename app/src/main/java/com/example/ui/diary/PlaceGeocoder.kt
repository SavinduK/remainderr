package com.example.ui.diary

import com.example.notifications.GeminiNotificationSummarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GeocodedPlace(
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val source: String = SOURCE_OSM,
) {
    companion object {
        const val SOURCE_OSM = "osm"
        const val SOURCE_GEMINI = "gemini"
    }
}

data class PlaceSearchOutcome(
    val places: List<GeocodedPlace>,
    val usedGemini: Boolean = false,
    val errorMessage: String? = null,
)

internal const val MAP_USER_AGENT = "Remainderr/1.0.0 (Android; com.aistudio.remainderr.kvnqzx)"

/**
 * Zero-API-key geocoding helper powered by OpenStreetMap Nominatim.
 */
object PlaceGeocoder {
    private const val TIMEOUT_MS = 7000

    suspend fun searchPlaces(query: String, limit: Int = 6): Result<List<GeocodedPlace>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext Result.success(emptyList())
            runCatching {
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val url = URL(
                    "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=$limit&q=$encoded",
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", MAP_USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("Search unavailable (HTTP $code)")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONArray(body)
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                            val parsed = parsePlaceFromObject(obj)
                            add(
                                GeocodedPlace(
                                    name = parsed.first,
                                    subtitle = parsed.second,
                                    latitude = lat,
                                    longitude = lon,
                                ),
                            )
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    /**
     * Searches OpenStreetMap Nominatim first; if no results are found or OSM fails,
     * falls back to Gemini coordinate lookup when a Gemini API key is configured.
     */
    suspend fun searchPlacesWithGeminiFallback(
        query: String,
        geminiApiKey: String,
        geminiModelId: String,
        limit: Int = 6,
        onFallbackToGemini: () -> Unit = {},
    ): PlaceSearchOutcome {
        val trimmed = query.trim()
        if (trimmed.length < 2) return PlaceSearchOutcome(emptyList())

        val osmResult = searchPlaces(trimmed, limit = limit)
        val osmPlaces = osmResult.getOrNull().orEmpty()
        if (osmPlaces.isNotEmpty()) {
            return PlaceSearchOutcome(places = osmPlaces, usedGemini = false)
        }

        val cleanKey = geminiApiKey.trim()
        if (cleanKey.isEmpty()) {
            val osmError = osmResult.exceptionOrNull()?.message
            val msg = if (!osmError.isNullOrBlank()) {
                "$osmError. Add a Gemini API key in AI Config for AI lookup, or tap the map."
            } else {
                "No places found. Add a Gemini API key in AI Config for AI lookup, or tap the map."
            }
            return PlaceSearchOutcome(places = emptyList(), usedGemini = false, errorMessage = msg)
        }

        onFallbackToGemini()
        val geminiResult = GeminiNotificationSummarizer.searchPlaceCoordinates(
            apiKey = cleanKey,
            modelId = geminiModelId,
            query = trimmed,
            limit = limit.coerceAtMost(5),
        )
        return geminiResult.fold(
            onSuccess = { candidates ->
                val mapped = candidates.map {
                    GeocodedPlace(
                        name = it.name,
                        subtitle = it.subtitle,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        source = GeocodedPlace.SOURCE_GEMINI,
                    )
                }
                if (mapped.isEmpty()) {
                    PlaceSearchOutcome(
                        places = emptyList(),
                        usedGemini = true,
                        errorMessage = "No places found on OpenStreetMap or Gemini. Try tapping the map directly.",
                    )
                } else {
                    PlaceSearchOutcome(places = mapped, usedGemini = true)
                }
            },
            onFailure = { err ->
                val fallbackMsg = err.message
                    ?: osmResult.exceptionOrNull()?.message
                    ?: "Search unavailable — tap the map instead."
                PlaceSearchOutcome(
                    places = emptyList(),
                    usedGemini = true,
                    errorMessage = fallbackMsg,
                )
            },
        )
    }

    suspend fun reverseGeocode(latitude: Double, longitude: Double): GeocodedPlace? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(
                    "https://nominatim.openstreetmap.org/reverse?format=json&addressdetails=1&lat=$latitude&lon=$longitude&zoom=12",
                )
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", MAP_USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext null
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val obj = JSONObject(body)
                    val parsed = parsePlaceFromObject(obj)
                    GeocodedPlace(
                        name = parsed.first,
                        subtitle = parsed.second,
                        latitude = latitude,
                        longitude = longitude,
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    private fun parsePlaceFromObject(obj: JSONObject): Pair<String, String> {
        val display = obj.optString("display_name").trim()
        val displayParts = display.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val address = obj.optJSONObject("address")

        val shortName = obj.optString("name").trim().ifBlank {
            address?.let { addr ->
                addr.optString("tourism").ifBlank {
                    addr.optString("city").ifBlank {
                        addr.optString("town").ifBlank {
                            addr.optString("village").ifBlank {
                                addr.optString("suburb").ifBlank {
                                    addr.optString("county").ifBlank {
                                        addr.optString("state")
                                    }
                                }
                            }
                        }
                    }
                }
            }.orEmpty().ifBlank { displayParts.firstOrNull().orEmpty() }
        }.ifBlank { "Pinned Place" }

        val subtitleParts = buildList {
            if (address != null) {
                val region = address.optString("state").ifBlank {
                    address.optString("region").ifBlank { address.optString("county") }
                }
                val country = address.optString("country")
                if (region.isNotBlank() && !region.equals(shortName, ignoreCase = true)) {
                    add(region)
                }
                if (country.isNotBlank() && !country.equals(shortName, ignoreCase = true)) {
                    add(country)
                }
            }
            if (isEmpty() && displayParts.size > 1) {
                val rest = displayParts.drop(1).filter { !it.equals(shortName, ignoreCase = true) }
                addAll(rest.takeLast(2))
            }
        }

        return shortName to subtitleParts.distinct().joinToString(", ")
    }
}
