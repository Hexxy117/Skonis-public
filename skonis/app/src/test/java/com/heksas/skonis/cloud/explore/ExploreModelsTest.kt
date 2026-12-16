package com.heksas.skonis.cloud

import org.junit.Assert.*
import org.junit.Test

class ExploreModelsTest {
    @Test fun readsWeightedScoreSeparatelyFromReviewerAverage() {
        val result = decodePublicRestaurants("""[{"restaurant_id":"google:one","restaurant":"Cafe","city":"Kaunas","score":8.125,"average_rating":9.0,"reviewer_count":3}]""").single()
        assertEquals(8.125, result.score!!, 0.0001)
        assertEquals(9.0, result.average, 0.0001)
        assertEquals(3L, result.reviewers)
        assertEquals("google:one", result.id)
    }

    @Test fun underThresholdRestaurantHasNoRankButKeepsItsPublicSummary() {
        val result = decodePublicRestaurants("""[{"restaurant_id":"branch","restaurant":"Cafe","city":"Kaunas","score":null,"average_rating":10,"reviewer_count":1}]""").single()
        assertNull(result.score)
        assertEquals(1L, result.reviewers)
        assertEquals(10.0, result.average, 0.0)
    }

    @Test fun cityChoiceUsesExistingPublishedSpelling() {
        assertEquals("Klaipėda", resolveCityChoice("  KLAIPEDA  ", listOf("Kaunas", "Klaipėda")))
    }

    @Test fun anEmptyCityCanStillBeChosenWithoutSwitchingToAnotherCity() {
        assertEquals("New Town", resolveCityChoice("  New   Town  ", listOf("Kaunas")))
        assertEquals("", resolveCityChoice("   ", listOf("Kaunas")))
    }
    @Test fun kaunasPreviewContainsConsistentRankedRestaurantsWithoutPhotos() {
        val restaurants = ExploreDemo.restaurants
        assertEquals(5, restaurants.size)
        assertEquals(restaurants.sortedByDescending { it.score }, restaurants)
        restaurants.forEach { restaurant ->
            assertEquals("Kaunas", restaurant.city)
            assertTrue(restaurant.id.startsWith("demo:"))
            assertTrue(restaurant.reviewers >= 3)
            val reviews = ExploreDemo.reviews(restaurant.id)
            assertEquals(restaurant.reviewers.toInt(), reviews.size)
            assertEquals(restaurant.average, reviews.mapNotNull { it.rating }.average(), 0.0001)
            assertTrue(reviews.all { it.photos.isEmpty() && it.dishes.all { dish -> dish.photo == null } })
        }
    }
}
