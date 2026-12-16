package com.heksas.skonis

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class ReviewStatisticsTest {
    private fun visit(id: String, date: Long, rating: Int?, dishes: List<DishUi> = emptyList()) =
        VisitUi(id = id, restaurant = "Place", dateMillis = date, rating = rating, note = "", dishes = dishes)

    @Test fun optionalPriceAcceptsCommaDotAndZeroExactly() {
        assertTrue(isValidPriceInput("  "))
        assertNull(parsePriceCents(""))
        assertEquals(1250L, parsePriceCents("12.50"))
        assertEquals(1250L, parsePriceCents(" 12,50 "))
        assertEquals(1200L, parsePriceCents("12"))
        assertEquals(1210L, parsePriceCents("12.1"))
        assertEquals(0L, parsePriceCents("0,00"))
        assertEquals("12.50", priceInput(1250))
    }
    @Test fun priceRejectsNegativeMixedSeparatorsExponentsPrecisionAndOverflow() {
        listOf("-1", "1.234", "1,234", "12,3.4", "EUR 2", "1e3", "2.", "NaN",
            "92233720368547758.08").forEach { assertFalse(it, isValidPriceInput(it)) }
        assertEquals(Long.MAX_VALUE, parsePriceCents("92233720368547758.07"))
    }
    @Test fun averageExcludesUnratedAndHasCount() {
        assertNull(personalAverage(listOf(null, null)))
        assertNull(personalAverage(emptyList()))
        assertEquals(RatingAverage(8.0, 2), personalAverage(listOf(7, null, 9)))
        assertEquals(RatingAverage(1.0, 1), personalAverage(listOf(null, 1)))
    }
    @Test fun restaurantHistoryUsesVisitRatingsAndChronologicalDates() {
        val dish = DishUi("d", "Burger", 10, null, "")
        val points = restaurantRatingHistory(listOf(visit("late", 30, 6, listOf(dish)),
            visit("unrated", 20, null), visit("first", 10, 9), visit("same-day", 30, 3)))
        assertEquals(listOf("first", "late", "same-day"), points.map { it.visitId })
        assertEquals(listOf(9, 6, 3), points.map { it.rating })
        assertEquals(30L, points.last().dateMillis)
    }
    @Test fun editsAndDeletionRecomputeHistoryAndAverage() {
        val original = listOf(visit("a", 1, 4), visit("b", 2, 10))
        assertEquals(7.0, personalAverage(original.map { it.rating })!!.value, 0.0)
        val edited = original.map { if (it.id == "a") it.copy(rating = 8) else it }
        assertEquals(9.0, personalAverage(edited.map { it.rating })!!.value, 0.0)
        assertEquals(listOf(8), restaurantRatingHistory(edited.filter { it.id != "b" }).map { it.rating })
    }
    @Test fun priceRoundTripsAndOlderJsonGetsNullPrice() {
        val dish = DishUi("d", "Soup", 7, null, "", priceCents = 899)
        val item = visit("v", 1, 8, listOf(dish))
        assertEquals(item, DiaryJson.decodeVisits(DiaryJson.encodeVisits(listOf(item))).single())
        val older = DiaryJson.encodeVisits(listOf(item)).replace(",\"priceCents\":899", "")
            .replace("\"priceCents\":899,", "")
        assertNull(DiaryJson.decodeVisits(older).single().dishes.single().priceCents)
    }
    @Test fun currentDraftKeepsPriceAndV3RestoresWithoutPrice() {
        val scope = object : SaverScope { override fun canBeSaved(value: Any) = true }
        val dishes = listOf(DishUi("d", "Soup", 7, null, "", priceCents = 899))
        val saved = with(DishListSaver) { scope.save(dishes) }
        assertEquals(dishes, DishListSaver.restore(checkNotNull(saved)))
        val old = DishListSaver.restore(listOf("dish-list-v3", "d", "Soup", "7", "", "", "", "shared", "soups"))
        assertNull(old!!.single().priceCents)
        assertEquals("shared", old.single().catalogDishId)
    }
    @Test fun repeatObservationStartsWithoutAnOldPrice() {
        val fresh = CatalogDish("shared", "place:r", "Soup", "soups").newObservation()
        assertNull(fresh.priceCents)
    }
}
