package com.example.ui.diary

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
