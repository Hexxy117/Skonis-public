package com.heksas.skonis

import org.junit.Assert.*
import org.junit.Test

class DiaryRulesTest {
    private val restaurant = RestaurantUi("google:one", "Same name", 54.68, 25.28)
    private fun visit(id: String = "visit-one", restaurantId: String? = restaurant.id) = VisitUi(
        restaurant = "Same name", dateMillis = 1_700_000_000_000L,
        rating = 8, note = "Visit note", id = id, restaurantId = restaurantId
    )

    @Test fun recordingVisitKeepsRestaurantOnWishlist() {
        val data = DiarySnapshot().withSavedRestaurant(restaurant, true).withVisit(visit())
        assertTrue(data.restaurants.single().isSaved)
        assertEquals(1, data.restaurants.single().visitCount(data.visits))
    }

    @Test fun removingSavedPlaceRetainsVisitsAndMapMarker() {
        val before = DiarySnapshot().withSavedRestaurant(restaurant, true).withVisit(visit())
        val after = before.withSavedRestaurant(restaurant, false)
        assertFalse(after.restaurants.single().isSaved)
        assertEquals(before.visits, after.visits)
        assertTrue(after.restaurants.single().shouldShowOnMap(after.visits))
    }

    @Test fun deletingLastVisitKeepsWishlistMarker() {
        val before = DiarySnapshot().withSavedRestaurant(restaurant, true).withVisit(visit())
        val after = before.withoutVisit("visit-one")
        assertTrue(after.visits.isEmpty())
        assertTrue(after.restaurants.single().shouldShowOnMap(after.visits))
        val unsaved = after.withSavedRestaurant(restaurant, false)
        assertFalse(unsaved.restaurants.single().shouldShowOnMap(unsaved.visits))
    }

    @Test fun sameNameDifferentIdsRemainDifferentRestaurants() {
        val branch = restaurant.copy(id = "google:two", latitude = 54.70)
        val data = DiarySnapshot().withSavedRestaurant(restaurant, true)
            .ensureRestaurant(branch).withVisit(visit(restaurantId = branch.id))
        assertEquals(0, data.restaurants.first().visitCount(data.visits))
        assertEquals(1, data.restaurants.last().visitCount(data.visits))
        assertFalse(data.restaurants.last().isSaved)
    }

    @Test fun revisitingOnePlaceDoesNotDuplicateTheRestaurant() {
        val data = DiarySnapshot().ensureRestaurant(restaurant)
            .withVisit(visit()).ensureRestaurant(restaurant.copy(name = "Name in another language"))
            .withVisit(visit(id = "visit-two"))
        assertEquals(1, data.restaurants.size)
        assertEquals(2, data.restaurants.single().visitCount(data.visits))
        assertEquals("Same name", data.restaurants.single().name)
    }

    @Test fun editingVisitMovesItsLinkWithoutChangingWishlistFlags() {
        val branch = restaurant.copy(id = "custom:branch")
        val before = DiarySnapshot().withSavedRestaurant(restaurant, true)
            .ensureRestaurant(branch).withVisit(visit())
        val after = before.withVisit(visit(restaurantId = branch.id))
        assertEquals(1, after.visits.size)
        assertEquals(0, after.restaurants.first().visitCount(after.visits))
        assertTrue(after.restaurants.first().isSaved)
        assertEquals(1, after.restaurants.last().visitCount(after.visits))
    }

    @Test fun oldVisitJsonLoadsWithoutInventingAMapLink() {
        val old = """[{"id":"old","restaurant":"Same name","dateMillis":123,
            "rating":null,"note":"","dishes":[{"id":"dish","name":"Soup",
            "rating":7,"orderAgain":null,"note":""}]}]"""
        val loaded = DiaryJson.decodeVisits(old).single()
        assertNull(loaded.restaurantId)
        assertTrue(loaded.placePhotoUris.isEmpty())
        assertNull(loaded.dishes.single().photoUri)
        assertEquals(7, loaded.dishes.single().rating)
    }

    @Test fun photosNotesWishlistAndLinksSurviveJsonRoundTrip() {
        val original = visit().copy(
            note = "Lietuvių pastaba \"quoted\"\nNew line",
            placePhotoUris = listOf("content://place/one", "content://place/two"),
            dishes = listOf(DishUi("dish", "Sriuba", null, OrderAgain.YES, "Pastaba", "content://dish/one"))
        )
        val restaurants = listOf(restaurant.copy(isSaved = true, address = "Address"))
        assertEquals(listOf(original), DiaryJson.decodeVisits(DiaryJson.encodeVisits(listOf(original))))
        assertEquals(restaurants, DiaryJson.decodeRestaurants(DiaryJson.encodeRestaurants(restaurants)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingRestaurantLinkCannotBeSaved() {
        DiarySnapshot().withVisit(visit())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCoordinatesCannotEnterTheRegistry() {
        DiarySnapshot().ensureRestaurant(restaurant.copy(latitude = Double.NaN))
    }
    @Test fun deletingOneDishReviewPreservesVisitAndOtherObservations() {
        val soup = DishUi(id = "soup", name = "Soup", rating = 7, orderAgain = null, note = "Good", photoUri = "soup.jpg")
        val cake = soup.copy(id = "cake", name = "Cake", photoUri = "cake.jpg")
        val publication = PublishedReview("Kaunas", "Lunch", wholeVisit = true)
        val first = visit().copy(dishes = listOf(soup, cake), placePhotoUris = listOf("place.jpg"), publishedReview = publication)
        val second = visit("visit-two").copy(dishes = listOf(soup))
        val before = DiarySnapshot(visits = listOf(first, second), restaurants = listOf(restaurant))
        val after = before.withoutDishReview(first.id, soup.id)
        assertEquals(first.copy(dishes = listOf(cake)), after.visits.first())
        assertEquals(second, after.visits.last())
        assertEquals(before.restaurants, after.restaurants)
        assertEquals(before.dishCatalog, after.dishCatalog)
        assertEquals(after, after.withoutDishReview(first.id, soup.id))
        assertEquals(2, after.visits.size)
    }
}
