package com.heksas.skonis.cloud

import org.junit.Assert.*
import org.junit.Test

class RequestPolicyTest {
    @Test fun retryAfterAcceptsSecondsAndHttpDates() {
        assertEquals(60_000L, retryAfterMillis("60", 0))
        assertEquals(60_000L, retryAfterMillis("Thu, 01 Jan 1970 00:01:00 GMT", 0))
    }
    @Test fun invalidRetryHeadersDoNotDisableRetries() {
        assertNull(retryAfterMillis(null))
        assertNull(retryAfterMillis("invalid"))
        assertNull(retryAfterMillis("-2"))
        assertEquals(1000L, retryAfterMillis("0", 0))
    }
    @Test fun unusuallyLargeRetryHeadersAreBounded() {
        assertEquals(86_400_000L, retryAfterMillis("999999999", 0))
    }
    @Test fun syncBacksOffInsteadOfHammeringAnUnavailableServer() {
        assertEquals(listOf(5000L, 10000L, 20000L, 40000L), (1..4).map { syncRetryDelay(it) })
        assertEquals(300_000L, syncRetryDelay(20))
        assertEquals(60_000L, syncRetryDelay(1, 60_000))
        assertEquals(3_600_000L, syncRetryDelay(20, 3_600_000))
    }
    @Test fun publicCacheExpiresWithoutSlidingTheTtlOnEachRead() {
        var time = 0L
        val cache = PublicResponseCache(ttlMillis = 100, now = { time })
        cache.put("project\nfeed", "value")
        time = 90
        assertEquals("value", cache.get("project\nfeed"))
        time = 100
        assertNull(cache.get("project\nfeed"))
    }
    @Test fun cacheEvictionKeepsMemoryBoundedAndSkipsOversizedPages() {
        val cache = PublicResponseCache(maxBytes = 10)
        cache.put("first", "1234")
        cache.put("second", "abcd")
        assertNull(cache.get("first"))
        assertEquals("abcd", cache.get("second"))
        cache.put("large", "more than five characters")
        assertNull(cache.get("large"))
    }
    @Test fun publishingInvalidatesOnlyTheMatchingProject() {
        val cache = PublicResponseCache()
        cache.put("project-a\ncity", "a")
        cache.put("project-b\ncity", "b")
        cache.invalidate("project-a\n")
        assertNull(cache.get("project-a\ncity"))
        assertEquals("b", cache.get("project-b\ncity"))
    }
}
