package com.heksas.skonis

import org.junit.Assert.*
import org.junit.Test

class DiaryBrowsingTest {
    private val first = RestaurantUi("place-a", "Cafe", 54.0, 25.0, "Vilniaus gatvė 12", true)
    private val second = first.copy(id = "place-b", address = "Kauno gatvė 6")
    private val category = DishCategory("custom-local", "Lietuviški patiekalai")
    private fun review(id: String, name: String = "House burger", rating: Int? = 8,
        note: String = "", categoryId: String? = "burgers", again: OrderAgain? = OrderAgain.YES) =
        DishUi(id, name, rating, again, note, categoryId = categoryId)
    private fun visit(id: String, date: Long, dish: DishUi, place: String? = first.id, note: String = "") =
        VisitUi("Cafe", date, null, note, listOf(dish), id = id, restaurantId = place)
    private fun base() = DiarySnapshot().ensureRestaurant(first).ensureRestaurant(second)

    @Test fun keywordSearchCombinesFieldsAndIgnoresCaseAndAccents() {
        assertTrue(matchesKeywords("VILNIAUS mesainiai", listOf("Vilniaus gatvė", "Mėsainiai")))
        assertTrue(matchesKeywords("saltibarsciai", listOf("Šaltibarščiai")))
        assertFalse(matchesKeywords("vilniaus pizza", listOf("Vilniaus gatvė", "Mėsainiai")))
        assertTrue(matchesKeywords("   ", emptyList()))
    }

    @Test fun globalListGroupsRepeatedReviewsAndKeepsBranchesSeparate() {
        val one = base().withVisit(visit("v1", 100, review("o1")))
        val repeated = one.withVisit(visit("v2", 300, one.dishCatalog.single().newObservation()))
            .withVisit(visit("v3", 200, review("o3"), second.id))
        val dishes = repeated.allRecordedDishes()
        assertEquals(2, dishes.size)
        assertEquals(2, dishes.first().summary.observations.size)
        assertEquals(first.id, dishes.first().restaurantId)
        assertEquals(first.address, dishes.first().address)
        assertEquals(second.id, dishes.last().restaurantId)
    }

    @Test fun oldUnlinkedVisitsAppearWithoutBeingMergedByRestaurantName() {
        val data = base().withVisit(visit("v1", 100, review("o1"), null))
            .withVisit(visit("v2", 200, review("o2"), null))
        val dishes = data.allRecordedDishes()
        assertEquals(2, dishes.size)
        assertTrue(dishes.all { it.restaurantId == null && it.address.isEmpty() })
        assertNotEquals(dishes.first().summary.dish.id, dishes.last().summary.dish.id)
    }

    @Test fun globalSearchFindsNotesFromOlderReviewsAndVisitNotes() {
        val firstVisit = base().withVisit(visit("v1", 100, review("o1", note = "Smoky sauce"), note = "Birthday dinner"))
        val after = firstVisit.withVisit(visit("v2", 200, firstVisit.dishCatalog.single().newObservation()))
        val dishes = after.allRecordedDishes()
        assertEquals(1, filterDiaryDishes(dishes, "birthday smoky", emptyList()).size)
        assertEquals(1, filterDiaryDishes(dishes, "mesainiai", emptyList()).size)
        assertEquals(1, filterDiaryDishes(dishes, "burgers vilniaus", emptyList()).size)
    }

    @Test fun customCategoriesAreSearchableInBothViews() {
        val data = base().withVisit(visit("v1", 100,
            review("o1", "Cepelinai", categoryId = category.id)), listOf(category))
        assertEquals(1, filterDiaryDishes(data.allRecordedDishes(), "lietuviski", data.customCategories).size)
        assertEquals(1, filterDiaryVisits(data.visits, data.restaurants, data.customCategories, "lietuviski").size)
    }

    @Test fun structuredDishFiltersIntersectAndUseLatestOrderAgainAnswer() {
        val one = base().withVisit(visit("v1", 100, review("o1", again = OrderAgain.YES)))
        val after = one.withVisit(visit("v2", 200, one.dishCatalog.single().newObservation().copy(orderAgain = OrderAgain.NO)))
            .withVisit(visit("v3", 300, review("o3"), second.id))
        val dishes = after.allRecordedDishes()
        assertEquals(1, filterDiaryDishes(dishes, "burger", emptyList(), "burgers", first.id, OrderAgain.NO).size)
        assertTrue(filterDiaryDishes(dishes, "", emptyList(), "burgers", first.id, OrderAgain.YES).isEmpty())
        assertTrue(filterDiaryDishes(dishes, "", emptyList(), "pizza").isEmpty())
        assertEquals(2, filterDiaryDishes(dishes, "", emptyList()).size)
    }

    @Test fun unratedLatestReviewDoesNotBorrowAnEarlierRating() {
        val one = base().withVisit(visit("v1", 100, review("o1")))
        val after = one.withVisit(visit("v2", 200, one.dishCatalog.single().newObservation()))
        assertNull(after.allRecordedDishes().single().summary.latest.dish.rating)
    }

    @Test fun dateAndRestaurantFiltersHaveInclusiveBoundsAndSortByVisitDate() {
        val data = base().withVisit(visit("v1", 100, review("o1")))
            .withVisit(visit("v2", 300, review("o2", "Soup", categoryId = "soups")))
            .withVisit(visit("v3", 200, review("o3"), second.id))
        val result = filterDiaryVisits(data.visits, data.restaurants, emptyList(), "", from = 100, through = 200)
        assertEquals(listOf("v3", "v1"), result.map { it.id })
        assertEquals(listOf("v1"), filterDiaryVisits(data.visits, data.restaurants, emptyList(), "",
            restaurantId = first.id, from = 100, through = 200).map { it.id })
    }

    @Test fun localRestaurantSearchFindsReviewKeywordsAndAddressTogether() {
        val data = base().withVisit(visit("v1", 100, review("o1", note = "Great sauce")))
        assertTrue(restaurantMatchesKeywords(first, data.visits, emptyList(), "sauce vilniaus"))
        assertFalse(restaurantMatchesKeywords(second, data.visits, emptyList(), "sauce"))
    }

    @Test fun deletingLastReviewRemovesItFromGlobalBrowse() {
        val data = base().withVisit(visit("v1", 100, review("o1")))
        assertEquals(1, data.allRecordedDishes().size)
        assertTrue(data.withoutVisit("v1").allRecordedDishes().isEmpty())
    }

    @Test fun addressEditPreservesBranchIdentityCoordinatesAndSavedStatus() {
        val before = base().withSavedRestaurant(first, true).withVisit(visit("v1", 100, review("o1")))
        val after = before.withRestaurantAddress(first.id, "  Naujas adresas  ")
        assertEquals("Naujas adresas", after.allRecordedDishes().single().address)
        assertEquals(before.visits, after.visits)
        assertEquals(before.dishCatalog, after.dishCatalog)
        assertTrue(after.restaurants.first().isSaved)
        assertEquals(first.latitude, after.restaurants.first().latitude, 0.0)
        assertEquals(before.restaurants.last(), after.restaurants.last())
        assertEquals(after.restaurants, DiaryJson.decodeRestaurants(DiaryJson.encodeRestaurants(after.restaurants)))
    }

    @Test fun emptyAddressCanBeSavedAndCleared() {
        val data = base().withRestaurantAddress(first.id, "  ")
        assertEquals("", data.restaurants.first().address)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownRestaurantAddressEditFailsWithoutCreatingANewBranch() {
        base().withRestaurantAddress("missing", "Address")
    }
}
