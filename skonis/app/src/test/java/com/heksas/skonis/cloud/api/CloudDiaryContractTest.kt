package com.heksas.skonis.cloud

import com.heksas.skonis.DiaryJson
import com.heksas.skonis.DiarySnapshot
import com.heksas.skonis.DishUi
import com.heksas.skonis.OrderAgain
import com.heksas.skonis.RestaurantUi
import com.heksas.skonis.VisitUi
import com.heksas.skonis.mergeDiary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudDiaryContractTest {
    private val publishable = "sb_publishable_example"

    @Test fun cleartextOnlyWorksForTheDebugLocalServer() {
        assertTrue(CloudConfiguration.parse("http://10.0.2.2:54321", publishable, true)!!.isLocal)
        assertTrue(CloudConfiguration.parse("http://127.0.0.1:54321", publishable, true)!!.isLocal)
        assertNull(CloudConfiguration.parse("http://10.0.2.2:54321", publishable, false))
        assertNull(CloudConfiguration.parse("http://10.0.2.2:54322", publishable, true))
        assertNull(CloudConfiguration.parse("http://example.com:54321", publishable, true))
    }

    @Test fun hostedConfigurationNeedsAClientKeyAndCleanHttpsOrigin() {
        val url = "https://example.supabase.co"
        assertNotNull(CloudConfiguration.parse(url, publishable, false))
        assertFalse(CloudConfiguration.parse(url, publishable, true)!!.isLocal)
        assertNull(CloudConfiguration.parse(url, "sb_secret_example", false))
        assertNull(CloudConfiguration.parse("$url/unexpected", publishable, false))
        assertNull(CloudConfiguration.parse("https://user@host", publishable, false))
    }

    @Test fun readsPostgresOffsetsAndPreservesMilliseconds() {
        assertEquals(123L, decodeVisitTime("1970-01-01T00:00:00.123456+00:00"))
        assertEquals(123L, decodeVisitTime("1970-01-01T02:00:00.123+02:00"))
        assertEquals(123L, decodeVisitTime("1970-01-01T00:00:00.123Z"))
        assertEquals(123L, decodeVisitTime(encodeVisitTime(123L)))
    }

    @Test fun independentEditsAndDeletionsSurviveSync() {
        val older = VisitUi("Cafe", 1, null, "", id = "older")
        val shared = VisitUi("Cafe", 2, 5, "", id = "shared")
        val added = VisitUi("Bistro", 3, null, "", id = "added")
        val base = DiarySnapshot(visits = listOf(older, shared))
        val remote = base.copy(visits = listOf(older, shared.copy(rating = 8)))
        val local = base.copy(visits = listOf(shared, added))
        assertEquals(listOf(added, shared.copy(rating = 8)), mergeDiary(base, remote, local).visits)
    }

    @Test fun snapshotKeepsDishDetailsAndPhotoReferences() {
        val dish = DishUi(id = "dish", name = "Soup", rating = 8, orderAgain = OrderAgain.YES,
            note = "Hot", photoUri = "dish-photo", categoryId = "soups", priceCents = 650)
        val restaurant = RestaurantUi("google:place", "Cafe", 54.7, 25.2, isSaved = true)
        val visit = VisitUi("Cafe", 123, 8, "Lunch", listOf(dish), id = "visit",
            placePhotoUris = listOf("visit-photo"), restaurantId = restaurant.id)
        val diary = DiarySnapshot(visits = listOf(visit), restaurants = listOf(restaurant))
        assertEquals(diary, DiaryJson.decodeSnapshot(DiaryJson.encodeSnapshot(diary)))
    }
    @Test fun wholeVisitSharingSurvivesSyncAndLegacyReviewsKeepTheirScope() {
        val visit = VisitUi("Cafe", 123, 8, "Lunch", id = "public",
            publishedReview = com.heksas.skonis.PublishedReview("Kaunas", "Lunch", wholeVisit = true))
        val encoded = DiaryJson.encodeVisits(listOf(visit))
        assertTrue(DiaryJson.decodeVisits(encoded).single().publishedReview!!.wholeVisit)
        val legacy = org.json.JSONArray(encoded)
        legacy.getJSONObject(0).getJSONObject("publishedReview").remove("wholeVisit")
        assertFalse(DiaryJson.decodeVisits(legacy.toString()).single().publishedReview!!.wholeVisit)
    }
}
