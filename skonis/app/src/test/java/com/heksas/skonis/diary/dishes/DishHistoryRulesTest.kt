package com.heksas.skonis

import org.junit.Assert.*
import org.junit.Test

class DishHistoryRulesTest {
    private val restaurant = RestaurantUi("google:one", "Cafe", 54.68, 25.28)
    private val branch = restaurant.copy(id = "google:two")
    private fun entry(id: String, name: String = "Burger", catalogId: String? = null,
        categoryId: String? = "burgers", rating: Int? = 8, photo: String? = null) =
        DishUi(id, name, rating, OrderAgain.YES, "Note $id", photo, catalogId, categoryId)
    private fun visit(id: String, date: Long, dish: DishUi, place: String? = restaurant.id) =
        VisitUi("Cafe", date, null, "", listOf(dish), id = id, restaurantId = place)
    private fun base() = DiarySnapshot().ensureRestaurant(restaurant).ensureRestaurant(branch)

    @Test fun repeatCreatesOneCardAndTwoIndependentReviews() {
        val first = base().withVisit(visit("v1", 100, entry("o1")))
        val definition = first.dishCatalog.single()
        val fresh = definition.newObservation()
        assertNotEquals(first.visits.single().dishes.single().id, fresh.id)
        assertNull(fresh.rating)
        assertNull(fresh.orderAgain)
        assertEquals("", fresh.note)
        assertNull(fresh.photoUri)
        val after = first.withVisit(visit("v2", 200, fresh.copy(rating = 5, note = "Different")))
        val summary = after.restaurantDishes(restaurant.id).single()
        assertEquals(2, summary.observations.size)
        assertEquals(listOf(5, 8), summary.observations.map { it.dish.rating })
        assertEquals(listOf("Different", "Note o1"), summary.observations.map { it.dish.note })
    }

    @Test fun historyUsesVisitDatesAndLatestRatingIsNotLastNonNullRating() {
        val first = base().withVisit(visit("v1", 300, entry("o1", photo = "content://first")))
        val definition = first.dishCatalog.single()
        val older = first.withVisit(visit("v2", 100, definition.newObservation().copy(rating = 2)))
        val latest = older.withVisit(visit("v3", 500, definition.newObservation()))
        val summary = latest.restaurantDishes(restaurant.id).single()
        assertEquals(listOf(500L, 300L, 100L), summary.observations.map { it.visit.dateMillis })
        assertNull(summary.latest.dish.rating)
        assertEquals("content://first", summary.latestPhotoUri)
        assertEquals(listOf(500L, 300L, 100L), latest.visits.map { it.dateMillis })
    }

    @Test fun sameNameAtDifferentBranchesIsSeparate() {
        val after = base().withVisit(visit("v1", 100, entry("o1")))
            .withVisit(visit("v2", 200, entry("o2"), branch.id))
        assertEquals(2, after.dishCatalog.size)
        assertNotEquals(after.restaurantDishes(restaurant.id).single().dish.id,
            after.restaurantDishes(branch.id).single().dish.id)
    }

    @Test fun exactNameMigrationIsStableAndDoesNotGuessUnlinkedRestaurants() {
        val old = base().copy(visits = listOf(
            visit("v1", 100, entry("o1", " Burger ", categoryId = null)),
            visit("v2", 200, entry("o2", "burger", categoryId = null)),
            visit("v3", 300, entry("o3", "burger", categoryId = null), null)
        ))
        val migrated = old.withDishCatalog()
        assertEquals(migrated, old.withDishCatalog())
        assertEquals(migrated, migrated.withDishCatalog())
        assertEquals(2, migrated.dishCatalog.size)
        assertEquals(2, migrated.restaurantDishes(restaurant.id).single().observations.size)
        assertNull(migrated.visits.first { it.id == "v3" }.restaurantId)
    }

    @Test fun duplicateOldNamesInOneVisitDoNotLoseObservations() {
        val old = base().copy(visits = listOf(visit("v1", 100, entry("o1")).copy(
            dishes = listOf(entry("o1"), entry("o2")))))
        val migrated = old.withDishCatalog()
        assertEquals(2, migrated.restaurantDishes(restaurant.id).size)
        assertEquals(2, migrated.visits.single().dishes.map { it.catalogDishId }.distinct().size)
        assertEquals(migrated, migrated.withDishCatalog())
    }

    @Test fun movingVisitNeverRenamesSourceBranchDish() {
        val first = base().withVisit(visit("v1", 100, entry("o1")))
        val definition = first.dishCatalog.single()
        val two = first.withVisit(visit("v2", 200, definition.newObservation()))
        val moved = two.visits.first { it.id == "v2" }.copy(restaurantId = branch.id,
            dishes = two.visits.first { it.id == "v2" }.dishes.map { it.copy(name = "Branch burger") })
        val after = two.withVisit(moved)
        assertEquals("Burger", after.restaurantDishes(restaurant.id).single().dish.name)
        assertEquals("Branch burger", after.restaurantDishes(branch.id).single().dish.name)
        assertNotEquals(definition.id, after.restaurantDishes(branch.id).single().dish.id)
    }

    @Test fun movingToKnownTargetDishReusesTargetHistory() {
        val first = base().withVisit(visit("v1", 100, entry("o1")))
            .withVisit(visit("v2", 200, entry("o2"), branch.id))
        val moved = first.withVisit(first.visits.first { it.id == "v1" }.copy(restaurantId = branch.id))
        assertTrue(moved.restaurantDishes(restaurant.id).isEmpty())
        assertEquals(2, moved.restaurantDishes(branch.id).single().observations.size)
    }

    @Test fun removingObservationAndVisitRecomputesHistory() {
        val first = base().withVisit(visit("v1", 100, entry("o1")))
        val two = first.withVisit(visit("v2", 200, first.dishCatalog.single().newObservation()))
        val removed = two.withVisit(two.visits.first { it.id == "v2" }.copy(dishes = emptyList()))
        assertEquals(1, removed.restaurantDishes(restaurant.id).single().observations.size)
        val empty = removed.withoutVisit("v1")
        assertTrue(empty.restaurantDishes(restaurant.id).isEmpty())
        assertEquals(1, empty.dishCatalog.size)
    }

    @Test fun customCategoriesPersistWithTheirOriginalNames() {
        val category = DishCategory("custom:one", "Cepelinai")
        val after = base().withVisit(visit("v1", 100, entry("o1", categoryId = category.id)), listOf(category))
        assertEquals(listOf(category), DiaryJson.decodeCategories(DiaryJson.encodeCategories(after.customCategories)))
        assertEquals(category.id, after.dishCatalog.single().categoryId)
        assertEquals(after.dishCatalog, DiaryJson.decodeCatalog(DiaryJson.encodeCatalog(after.dishCatalog)))
        assertEquals(after.visits, DiaryJson.decodeVisits(DiaryJson.encodeVisits(after.visits)))
    }

    @Test fun completeSnapshotRestoresTheSameRepeatedDishHistory() {
        val category = DishCategory("custom:local", "Namų patiekalai")
        val first = base().withVisit(visit("v1", 100, entry("o1", categoryId = category.id,
            photo = "content://one")), listOf(category))
        val second = first.withVisit(visit("v2", 200, first.dishCatalog.single().newObservation()
            .copy(rating = 6, note = "Antras apsilankymas", photoUri = "content://two")))
        val restored = DiarySnapshot(
            visits = DiaryJson.decodeVisits(DiaryJson.encodeVisits(second.visits)),
            restaurants = DiaryJson.decodeRestaurants(DiaryJson.encodeRestaurants(second.restaurants)),
            dishCatalog = DiaryJson.decodeCatalog(DiaryJson.encodeCatalog(second.dishCatalog)),
            customCategories = DiaryJson.decodeCategories(DiaryJson.encodeCategories(second.customCategories))
        ).withDishCatalog()
        assertEquals(second, restored)
        assertEquals(second.restaurantDishes(restaurant.id), restored.restaurantDishes(restaurant.id))
    }

    @Test fun duplicateCategoryAliasesReuseOneIdAcrossLanguages() {
        assertEquals("burgers", DishCategories.findByName(" MĖSAINIAI ", emptyList())?.id)
        assertEquals("burgers", DishCategories.findByName("  BURGERS ", emptyList())?.id)
        val custom = DishCategory("custom:one", "Street   food")
        assertEquals(custom.id, DishCategories.findByName("street food", listOf(custom))?.id)
        val after = base().withVisit(visit("v1", 100, entry("o1", categoryId = "new")),
            listOf(DishCategory("new", " Mėsainiai ")))
        assertTrue(after.customCategories.isEmpty())
        assertEquals("burgers", after.dishCatalog.single().categoryId)
    }

    @Test fun concurrentEquivalentCustomCategoryIsRemappedOnCommit() {
        val before = base().copy(customCategories = listOf(DishCategory("first", "Street food")))
        val after = before.withVisit(visit("v1", 100, entry("o1", categoryId = "second")),
            listOf(DishCategory("second", "STREET FOOD")))
        assertEquals(1, after.customCategories.size)
        assertEquals("first", after.dishCatalog.single().categoryId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownCategoryCannotBeSaved() {
        base().withVisit(visit("v1", 100, entry("o1", categoryId = "missing")))
    }

    @Test fun uncategorisedDishIsValid() {
        val saved = base().withVisit(visit("v1", 100, entry("o1", categoryId = null)))
        assertNull(saved.dishCatalog.single().categoryId)
    }
}
