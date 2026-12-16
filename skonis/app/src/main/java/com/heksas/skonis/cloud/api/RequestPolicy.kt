package com.heksas.skonis.cloud

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal fun retryAfterMillis(value: String?, nowMillis: Long = System.currentTimeMillis()): Long? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val seconds = text.toLongOrNull()
    if (seconds != null) return seconds.takeIf { it >= 0 }?.coerceAtMost(86_400)?.times(1000)?.coerceAtLeast(1000)
    val date = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT"); isLenient = false
        }.parse(text)?.time
    }.getOrNull() ?: return null
    return (date - nowMillis).coerceIn(1000, 86_400_000)
}

internal fun syncRetryDelay(failures: Int, serverDelay: Long? = null): Long =
    maxOf((5000L * (1L shl (failures - 1).coerceIn(0, 6))).coerceAtMost(300_000), serverDelay ?: 0)

/** Cache public results briefly. Keep private data out. */
internal class PublicResponseCache(
    private val ttlMillis: Long = 30_000,
    private val maxBytes: Int = 4 * 1024 * 1024,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private data class Entry(val value: String, val expires: Long)
    private val entries = linkedMapOf<String, Entry>()
    private var bytes = 0

    @Synchronized fun get(key: String): String? {
        val entry = entries[key] ?: return null
        if (entry.expires <= now()) { entries.remove(key); bytes -= entry.value.length * 2; return null }
        return entry.value
    }
    @Synchronized fun put(key: String, value: String) {
        entries.remove(key)?.let { bytes -= it.value.length * 2 }
        val size = value.length * 2
        if (size > maxBytes) return
        while (entries.isNotEmpty() && (bytes + size > maxBytes || entries.size >= 64)) {
            val first = entries.entries.first()
            bytes -= first.value.value.length * 2
            entries.remove(first.key)
        }
        entries[key] = Entry(value, now() + ttlMillis)
        bytes += size
    }
    @Synchronized fun invalidate(prefix: String) {
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key.startsWith(prefix)) { bytes -= entry.value.value.length * 2; iterator.remove() }
        }
    }
}
