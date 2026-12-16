package com.heksas.skonis.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class CloudVisit(
    val id: String, val restaurant: String, val dateMillis: Long, val rating: Int?, val note: String
)

internal class CloudSession(val accessToken: String, val email: String, val accountId: String, val refreshToken: String)
internal class CloudHttpError(val status: Int, val retryAfterMillis: Long? = null) : IOException()
internal class CloudConfiguration private constructor(
    val base: URI, val publishableKey: String, val isLocal: Boolean
) {
    companion object {
        fun parse(url: String, key: String, debug: Boolean): CloudConfiguration? {
            val base = runCatching { URI(url.trim()) }.getOrNull() ?: return null
            val local = debug && base.scheme == "http" && base.port == 54321 &&
                base.host in setOf("10.0.2.2", "127.0.0.1", "localhost")
            if ((!local && base.scheme != "https") || base.host == null ||
                base.userInfo != null || base.rawQuery != null || base.rawFragment != null ||
                base.rawPath !in setOf("", "/") ||
                !key.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))
            ) return null
            return CloudConfiguration(base, key, local)
        }
    }
}

internal class CloudDiaryApi(private val config: CloudConfiguration) {
    suspend fun signIn(email: String, password: String): CloudSession = session(
        request("POST", "/auth/v1/token?grant_type=password", credentials(email, password)), email
    )

    suspend fun register(email: String, password: String): CloudSession? {
        val reply = request("POST", "/auth/v1/signup", credentials(email, password))
        val json = JSONObject(reply)
        if (json.isNull("access_token") || json.optString("access_token").isBlank()) return null
        return session(reply, email)
    }

    suspend fun signOut(session: CloudSession) {
        request("POST", "/auth/v1/logout?scope=local", token = session.accessToken)
    }

    suspend fun visits(session: CloudSession, offset: Int): List<CloudVisit> {
        require(offset >= 0)
        return decodeVisits(request("GET",
            "/rest/v1/visits?select=$VISIT_FIELDS&order=visited_at.desc,id.asc&limit=$PAGE_SIZE&offset=$offset",
            token = session.accessToken))
    }

    suspend fun refresh(refreshToken: String): CloudSession = session(
        request("POST", "/auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", refreshToken).toString()), ""
    )

    suspend fun cities(forceRefresh: Boolean = false): List<String> {
        val response = JSONArray(publicRequest("explore_cities", "{}", forceRefresh))
        return List(response.length()) { response.getJSONObject(it).getString("city") }
    }

    suspend fun cityReviews(city: String, offset: Int, forceRefresh: Boolean = false): List<CityReview> {
        return publicReviews("explore_city_reviews_v3", "selected_city", city, offset, forceRefresh)
    }

    suspend fun topRestaurants(city: String, offset: Int, forceRefresh: Boolean = false): List<PublicRestaurant> =
        decodePublicRestaurants(publicRequest("explore_top_restaurants",
            JSONObject().put("selected_city", city).put("page_offset", offset).toString(), forceRefresh))

    suspend fun restaurantSummary(id: String, forceRefresh: Boolean = false): PublicRestaurant? =
        decodePublicRestaurants(publicRequest("explore_restaurant_summary",
            JSONObject().put("selected_restaurant", id).toString(), forceRefresh)).firstOrNull()

    suspend fun restaurantReviews(id: String, offset: Int, forceRefresh: Boolean = false): List<CityReview> =
        publicReviews("explore_restaurant_reviews_v2", "selected_restaurant", id, offset, forceRefresh)

    private suspend fun publicReviews(function: String, selector: String, value: String, offset: Int, forceRefresh: Boolean): List<CityReview> {
        require(offset >= 0)
        val response = JSONArray(publicRequest(function,
            JSONObject().put(selector, value).put("page_offset", offset).toString(), forceRefresh))
        return List(response.length()) { index ->
            val row = response.getJSONObject(index)
            CityReview(row.getString("restaurant"), row.getIntOrNull("rating"), row.getString("review"),
                decodeVisitTime(row.getString("published_at")),
                if (row.isNull("restaurant_id")) null else row.getString("restaurant_id"),
                if (row.isNull("visited_at")) null else decodeVisitTime(row.getString("visited_at")),
                dishes = row.optJSONArray("dishes")?.let { array -> List(array.length()) { i ->
                    val dish = array.getJSONObject(i)
                    PublicDish(dish.optString("name"), dish.getIntOrNull("rating"), dish.optString("note"),
                        if (dish.isNull("priceCents")) null else dish.getLong("priceCents"),
                        if (dish.isNull("photo")) null else dish.getString("photo"), dish.optString("photoDescription"))
                } }.orEmpty(),
                photos = row.optJSONArray("photos")?.let { array -> List(array.length()) { array.getString(it) } }.orEmpty(),
                photoDescription = row.optString("photo_description"))
        }
    }

    private fun JSONObject.getIntOrNull(key: String) = if (isNull(key)) null else getInt(key)

    suspend fun snapshot(session: CloudSession): JSONObject? {
        val rows = JSONArray(request("GET", "/rest/v1/diary_snapshots?select=revision,diary",
            token = session.accessToken))
        return rows.optJSONObject(0)
    }

    suspend fun snapshotRevision(session: CloudSession): Long? =
        JSONArray(request("GET", "/rest/v1/diary_snapshots?select=revision", token = session.accessToken))
            .optJSONObject(0)?.getLong("revision")

    suspend fun cleanupUnusedPhotos(session: CloudSession) {
        val rows = JSONArray(request("POST", "/rest/v1/rpc/unused_diary_photos", "{}", session.accessToken))
        if (rows.length() == 0) return
        val names = JSONArray()
        repeat(rows.length()) { names.put(rows.getJSONObject(it).getString("name")) }
        request("DELETE", "/storage/v1/object/skonis-photos", JSONObject().put("prefixes", names).toString(), session.accessToken)
    }

    suspend fun saveSnapshot(session: CloudSession, revision: Long, diary: JSONObject): Boolean {
        val saved = request("POST", "/rest/v1/rpc/write_diary_snapshot",
            JSONObject().put("expected_revision", revision).put("new_diary", diary).toString(),
            session.accessToken).trim() == "true"
        if (saved) publicCache.invalidate(config.base.toString() + "\n")
        return saved
    }

    private suspend fun publicRequest(function: String, body: String, forceRefresh: Boolean): String {
        val key = config.base.toString() + "\n" + function + "\n" + body
        if (!forceRefresh) publicCache.get(key)?.let { return it }
        return request("POST", "/rest/v1/rpc/$function", body).also { publicCache.put(key, it) }
    }

    suspend fun downloadPublicPhoto(path: String): ByteArray {
        require(path.matches(Regex("[0-9a-f-]{36}/[0-9a-f-]{36}\\.jpg")))
        return exchange("GET", "/storage/v1/object/authenticated/skonis-photos/$path")
    }

    suspend fun uploadPhoto(session: CloudSession, id: String, jpeg: ByteArray) {
        val path = "/storage/v1/object/skonis-photos/${session.accountId}/$id.jpg"
        try {
            exchange("POST", path, jpeg, session.accessToken, contentType = "image/jpeg")
        } catch (error: CloudHttpError) {
            if (error.status != 400 && error.status != 409) throw error
            // Verify an existing object before accepting a retry.
            if (!downloadPhoto(session, id).contentEquals(jpeg)) throw error
        }
    }

    suspend fun downloadPhoto(session: CloudSession, id: String): ByteArray =
        exchange("GET", "/storage/v1/object/authenticated/skonis-photos/${session.accountId}/$id.jpg",
            token = session.accessToken)

    private fun decodeVisits(reply: String): List<CloudVisit> {
        val json = JSONArray(reply)
        return List(json.length()) { index ->
            val entry = json.getJSONObject(index)
            CloudVisit(entry.getString("id"), entry.getString("restaurant_name"),
                decodeVisitTime(entry.getString("visited_at")),
                if (entry.isNull("rating")) null else entry.getInt("rating"), entry.getString("note"))
        }
    }

    private fun credentials(email: String, password: String) =
        JSONObject().put("email", email).put("password", password).toString()

    private fun session(reply: String, email: String): CloudSession {
        val json = JSONObject(reply)
        val token = json.getString("access_token")
        require(token.length <= 8192 && token.matches(Regex("""[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")))
        val user = json.getJSONObject("user")
        val account = java.util.UUID.fromString(user.getString("id")).toString()
        return CloudSession(token, user.optString("email").ifBlank { email }, account, json.getString("refresh_token"))
    }

    private suspend fun request(
        method: String, path: String, json: String? = null,
        token: String? = null
    ): String = exchange(method, path, json?.toByteArray(StandardCharsets.UTF_8), token)
        .toString(StandardCharsets.UTF_8)

    private suspend fun exchange(
        method: String, path: String, body: ByteArray? = null, token: String? = null,
        contentType: String = "application/json; charset=utf-8"
    ): ByteArray = withContext(Dispatchers.IO) {
        val origin = config.base.toString()
        val remaining = (cooldowns[origin] ?: 0) - System.nanoTime() / 1_000_000
        if (remaining > 0) kotlinx.coroutines.delay(remaining)
        val connection = config.base.resolve(path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 8000
            connection.readTimeout = 12000
            connection.setRequestProperty("apikey", config.publishableKey)
            connection.setRequestProperty("Accept", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val wait = retryAfterMillis(connection.getHeaderField("Retry-After"))
                if (status == 429 || status == 503) {
                    cooldowns.merge(origin, System.nanoTime() / 1_000_000 + (wait ?: 5000), ::maxOf)
                }
                throw CloudHttpError(status, wait)
            }
            if (status == 204) ByteArray(0) else connection.inputStream.use { readReply(it) }
        } finally {
            connection.disconnect()
        }
    }

    private fun readReply(input: InputStream): ByteArray {
        val result = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            if (result.size() + count > 32 * 1024 * 1024) throw IOException()
            result.write(buffer, 0, count)
        }
        return result.toByteArray()
    }

    companion object {
        private val publicCache = PublicResponseCache()
        private val cooldowns = java.util.concurrent.ConcurrentHashMap<String, Long>()
        const val PAGE_SIZE = 40
        private const val VISIT_FIELDS = "id,restaurant_name,visited_at,rating,note"
    }
}

// java.text keeps the same minimum Android API as the existing app.
internal fun encodeVisitTime(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(millis))

internal fun decodeVisitTime(value: String): Long {
    val parts = Regex("""(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2}:\d{2})(?:\.(\d{1,6}))?(Z|[+-]\d{2}(?::?\d{2})?)""")
        .matchEntire(value)?.groupValues ?: throw IOException()
    val offset = when (val zone = parts[4].replace(":", "")) {
        "Z" -> "+0000"
        else -> if (zone.length == 3) zone + "00" else zone
    }
    val normalized = "${parts[1]}T${parts[2]}.${parts[3].padEnd(3, '0').take(3)}$offset"
    return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.ROOT).apply {
        isLenient = false
    }.parse(normalized)?.time ?: throw IOException()
}
