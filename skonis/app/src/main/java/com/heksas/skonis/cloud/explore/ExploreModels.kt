package com.heksas.skonis.cloud

import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale

internal data class PublicRestaurant(
    val id: String, val name: String, val city: String, val score: Double?,
    val average: Double, val reviewers: Long
)

internal fun decodePublicRestaurants(reply: String): List<PublicRestaurant> {
    val rows = JSONArray(reply)
    return List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        PublicRestaurant(row.getString("restaurant_id"), row.getString("restaurant"), row.getString("city"),
            if (row.isNull("score")) null else row.getDouble("score"), row.getDouble("average_rating"),
            row.getLong("reviewer_count"))
    }
}

/** Match a geocoded/typed label to the published spelling without guessing another city. */
internal fun resolveCityChoice(input: String, available: List<String>): String {
    val clean = input.trim().replace(Regex("\\s+"), " ").take(120)
    fun key(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
    return available.firstOrNull { key(it) == key(clean) } ?: clean
}
