package com.heksas.skonis

import java.math.BigDecimal
import java.math.RoundingMode

/** Use decimals to keep the price exact. */
fun parsePriceCents(input: String): Long? {
    val text = input.trim().replace(',', '.')
    if (!Regex("[0-9]+(?:\\.[0-9]{1,2})?").matches(text)) return null
    return runCatching {
        BigDecimal(text).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    }.getOrNull()?.takeIf { it >= 0 }
}
fun isValidPriceInput(input: String): Boolean = input.isBlank() || parsePriceCents(input) != null
fun priceInput(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()

data class RatingAverage(val value: Double, val count: Int)
/** Average the rated reviews only. */
fun personalAverage(ratings: List<Int?>): RatingAverage? {
    val rated = ratings.filterNotNull().filter { it in 1..10 }
    return if (rated.isEmpty()) null else RatingAverage(rated.average(), rated.size)
}
data class RatingPoint(val visitId: String, val dateMillis: Long, val rating: Int)
/** One point per rated visit, including separate visits on the same day. */
fun restaurantRatingHistory(visits: List<VisitUi>): List<RatingPoint> = visits
    .filter { it.conflictOf == null && it.rating != null && it.rating in 1..10 }
    .sortedWith(compareBy<VisitUi> { it.dateMillis }.thenBy { it.id })
    .map { RatingPoint(it.id, it.dateMillis, checkNotNull(it.rating)) }
