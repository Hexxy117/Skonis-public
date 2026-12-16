package com.heksas.skonis

import java.text.Normalizer
import java.util.Locale

/** Ignore accents for search. */
private fun searchable(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

fun matchesKeywords(query: String, fields: Iterable<String>): Boolean {
    val terms = searchable(query).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val text = searchable(fields.joinToString(" "))
    return terms.all { it in text }
}

fun categorySearchWords(id: String?, categories: List<DishCategory>): List<String> = listOf(when (id) {
    "burgers" -> "Burgers Mėsainiai"
    "pizza" -> "Pizza Picos"
    "pasta" -> "Pasta Makaronai"
    "sushi" -> "Sushi Sušiai"
    "salads" -> "Salads Salotos"
    "soups" -> "Soups Sriubos"
    "desserts" -> "Desserts Desertai"
    "drinks" -> "Drinks Gėrimai"
    null -> "Uncategorised Be kategorijos"
    else -> categories.firstOrNull { it.id == id }?.name.orEmpty()
})

fun reviewSearchWords(dish: DishUi, categories: List<DishCategory>): List<String> =
    listOf(dish.name, dish.note) + categorySearchWords(dish.categoryId, categories) + when (dish.orderAgain) {
        OrderAgain.YES -> listOf("Yes Taip")
        OrderAgain.MAYBE -> listOf("Maybe Galbūt")
        OrderAgain.NO -> listOf("No Ne")
        null -> emptyList()
    }

fun visitMatchesKeywords(visit: VisitUi, restaurant: RestaurantUi?, categories: List<DishCategory>, query: String): Boolean =
    matchesKeywords(query, listOf(visit.restaurant, visit.note, restaurant?.name.orEmpty(),
        restaurant?.address.orEmpty()) + visit.dishes.flatMap { reviewSearchWords(it, categories) })

data class DiaryDish(val summary: RestaurantDish, val restaurantName: String,
    val restaurantId: String?, val address: String)

/** Keep unlinked visits separate, even when names match. */
fun DiarySnapshot.allRecordedDishes(): List<DiaryDish> {
    val observations = visits.sortedWith(compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id })
        .flatMap { visit -> visit.dishes.map { DishObservation(visit, it) } }
        .groupBy { it.dish.catalogDishId }
    val places = restaurants.associateBy { it.id }
    return dishCatalog.mapNotNull { definition ->
        val entries = observations[definition.id]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val latest = entries.first().visit
        val restaurant = places[latest.restaurantId]
        DiaryDish(RestaurantDish(definition, entries), restaurant?.name ?: latest.restaurant,
            latest.restaurantId, restaurant?.address.orEmpty())
    }.sortedWith(compareByDescending<DiaryDish> { it.summary.latest.visit.dateMillis }
        .thenBy { it.restaurantName.lowercase(Locale.ROOT) }.thenBy { it.summary.dish.id })
}

fun DiaryDish.matches(query: String, categories: List<DishCategory>): Boolean = matchesKeywords(query,
    listOf(restaurantName, address, summary.dish.name) + categorySearchWords(summary.dish.categoryId, categories) +
        summary.observations.flatMap { listOf(it.visit.note) + reviewSearchWords(it.dish, categories) })

fun filterDiaryDishes(dishes: List<DiaryDish>, query: String, categories: List<DishCategory>,
    categoryId: String? = null, restaurantId: String? = null, orderAgain: OrderAgain? = null): List<DiaryDish> =
    dishes.filter { dish -> dish.matches(query, categories) &&
        (categoryId == null || dish.summary.dish.categoryId == categoryId) &&
        (restaurantId == null || dish.restaurantId == restaurantId) &&
        (orderAgain == null || dish.summary.latest.dish.orderAgain == orderAgain) }

fun filterDiaryVisits(visits: List<VisitUi>, restaurants: List<RestaurantUi>, categories: List<DishCategory>,
    query: String, restaurantId: String? = null, from: Long? = null, through: Long? = null): List<VisitUi> {
    val places = restaurants.associateBy { it.id }
    return visits.filter { visit -> visitMatchesKeywords(visit, places[visit.restaurantId], categories, query) &&
        (restaurantId == null || visit.restaurantId == restaurantId) &&
        (from == null || visit.dateMillis >= from) && (through == null || visit.dateMillis <= through) }
        .sortedWith(compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id })
}

fun restaurantMatchesKeywords(restaurant: RestaurantUi, visits: List<VisitUi>, categories: List<DishCategory>, query: String): Boolean =
    matchesKeywords(query, listOf(restaurant.name, restaurant.address) + visits.filter { it.restaurantId == restaurant.id }
        .flatMap { listOf(it.note) + it.dishes.flatMap { dish -> reviewSearchWords(dish, categories) } })

/** This is one meal. The catalog ID is for suggestions. */
data class RecordedDish(val observation: DishObservation, val restaurantName: String,
    val restaurantId: String?, val address: String) {
    val key: String get() = "${observation.visit.id.length}:${observation.visit.id}${observation.dish.id}"
}

fun DiarySnapshot.recordedDishReviews(): List<RecordedDish> {
    val places = restaurants.associateBy { it.id }
    return visits.sortedWith(compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id })
        .flatMap { visit ->
            val place = places[visit.restaurantId]
            visit.dishes.map { dish -> RecordedDish(DishObservation(visit, dish),
                place?.name ?: visit.restaurant, visit.restaurantId, place?.address.orEmpty()) }
        }
}

fun filterDishReviews(reviews: List<RecordedDish>, query: String, categories: List<DishCategory>,
    categoryId: String? = null, restaurantId: String? = null): List<RecordedDish> = reviews.filter { review ->
    val entry = review.observation
    (categoryId == null || entry.dish.categoryId == categoryId) &&
        (restaurantId == null || review.restaurantId == restaurantId) &&
        matchesKeywords(query, listOf(review.restaurantName, review.address, entry.visit.note) +
            reviewSearchWords(entry.dish, categories))
}
