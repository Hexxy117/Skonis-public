package com.heksas.skonis

import java.util.Locale
import java.util.UUID

data class DishCategory(val id: String, val name: String)

/** Use these names to spot duplicates. */
object DishCategories {
    val defaults = listOf(
        DishCategory("burgers", "Burgers"), DishCategory("pizza", "Pizza"),
        DishCategory("pasta", "Pasta"), DishCategory("sushi", "Sushi"),
        DishCategory("salads", "Salads"), DishCategory("soups", "Soups"),
        DishCategory("desserts", "Desserts"), DishCategory("drinks", "Drinks")
    )
    private val aliases = defaults.associate { it.id to it.name } + mapOf(
        "burgers" to "Mėsainiai", "pizza" to "Picos", "pasta" to "Makaronai",
        "sushi" to "Sušiai", "salads" to "Salotos", "soups" to "Sriubos",
        "desserts" to "Desertai", "drinks" to "Gėrimai"
    )
    fun findByName(name: String, custom: List<DishCategory>): DishCategory? {
        val key = normalizedName(name)
        return defaults.firstOrNull { normalizedName(it.name) == key || normalizedName(aliases.getValue(it.id)) == key }
            ?: custom.firstOrNull { normalizedName(it.name) == key }
    }
}

internal fun normalizedName(name: String): String =
    name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

/** Keep unlinked visits separate, even with matching names. */
fun dishScope(restaurantId: String?, visitId: String): String =
    restaurantId?.let { "place:$it" } ?: "visit:$visitId"

data class CatalogDish(
    val id: String,
    val scope: String,
    val name: String,
    val categoryId: String? = null
) {
    fun newObservation(): DishUi = DishUi(
        id = UUID.randomUUID().toString(), name = name, rating = null,
        orderAgain = null, note = "", catalogDishId = id, categoryId = categoryId
    )
}

data class DishObservation(val visit: VisitUi, val dish: DishUi)

data class RestaurantDish(val dish: CatalogDish, val observations: List<DishObservation>) {
    val latest: DishObservation get() = observations.first()
    val latestPhotoUri: String? get() = observations.firstNotNullOfOrNull { it.dish.photoUri }
}

fun DiarySnapshot.restaurantDishes(restaurantId: String): List<RestaurantDish> {
    val scope = dishScope(restaurantId, "")
    val observations = visits.filter { it.restaurantId == restaurantId }
        .sortedWith(compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id })
        .flatMap { visit -> visit.dishes.map { DishObservation(visit, it) } }
        .groupBy { it.dish.catalogDishId }
    return dishCatalog.filter { it.scope == scope }.mapNotNull { dish ->
        observations[dish.id]?.takeIf { it.isNotEmpty() }?.let { RestaurantDish(dish, it) }
    }.sortedWith(compareByDescending<RestaurantDish> { it.latest.visit.dateMillis }
        .thenBy { normalizedName(it.dish.name) }.thenBy { it.dish.id })
}

/** Upgrade old observations using exact normalized names within one restaurant, never fuzzy matches.
 * Two same-name entries in one old visit remain distinct rather than losing an observation.
 * Stable derived IDs make migration repeatable before the next disk write.
 */
fun DiarySnapshot.withDishCatalog(): DiarySnapshot {
    val catalog = dishCatalog.toMutableList()
    val updated = visits.sortedWith(compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id }).map { visit ->
        val scope = dishScope(visit.restaurantId, visit.id)
        val used = mutableSetOf<String>()
        visit.copy(dishes = visit.dishes.map { observation ->
            val known = catalog.firstOrNull { it.id == observation.catalogDishId && it.scope == scope }
                ?: catalog.firstOrNull { it.scope == scope && normalizedName(it.name) == normalizedName(observation.name) && it.id !in used }
            val definition = known ?: CatalogDish(
                id = stableDishId("$scope:${normalizedName(observation.name)}:${used.size}"),
                scope = scope, name = observation.name, categoryId = observation.categoryId
            ).also { catalog.add(it) }
            used.add(definition.id)
            observation.copy(catalogDishId = definition.id)
        })
    }
    return copy(visits = updated, dishCatalog = catalog)
}

private fun stableDishId(value: String): String = UUID.nameUUIDFromBytes(value.toByteArray(Charsets.UTF_8)).toString()

/** Save this visit without changing earlier meals. */
internal fun DiarySnapshot.commitVisit(visit: VisitUi, addedCategories: List<DishCategory>): DiarySnapshot {
    require(visit.restaurantId == null || restaurants.any { it.id == visit.restaurantId })
    require(visit.restaurant.isNotBlank())
    val categories = customCategories.toMutableList()
    val categoryIds = mutableMapOf<String, String>()
    addedCategories.forEach { category ->
        require(category.id.isNotBlank() && category.name.isNotBlank())
        val existing = DishCategories.findByName(category.name, categories)
        if (existing != null) categoryIds[category.id] = existing.id
        else {
            require(DishCategories.defaults.none { it.id == category.id })
            require(categories.none { it.id == category.id })
            categories.add(category.copy(name = category.name.trim()))
        }
    }
    val catalog = dishCatalog.toMutableList()
    val scope = dishScope(visit.restaurantId, visit.id)
    val used = mutableSetOf<String>()
    require(visit.dishes.map { it.id }.distinct().size == visit.dishes.size)
    val observations = visit.dishes.map { observation ->
        require(observation.name.isNotBlank())
        require(observation.priceCents == null || observation.priceCents >= 0)
        val original = catalog.firstOrNull { it.id == observation.catalogDishId }
        val definition = original?.takeIf { it.scope == scope }
            ?: catalog.firstOrNull { it.scope == scope && normalizedName(it.name) == normalizedName(observation.name) && it.id !in used }
            ?: CatalogDish(
                id = if (original == null) observation.catalogDishId ?: UUID.randomUUID().toString()
                    else stableDishId("moved:$scope:${observation.id}"),
                scope = scope, name = observation.name.trim()
            )
        used.add(definition.id)
        val categoryId = observation.categoryId?.let { categoryIds[it] ?: it }
        require(categoryId == null || (DishCategories.defaults + categories).any { it.id == categoryId })
        val changed = definition.copy(name = observation.name.trim(), categoryId = categoryId)
        catalog.removeAll { it.id == changed.id }
        catalog.add(changed)
        observation.copy(catalogDishId = changed.id, name = changed.name, categoryId = categoryId)
    }
    val saved = visit.copy(dishes = observations)
    val visitsWithChange = visits.filterNot { it.id == saved.id } + saved
    return copy(visits = visitsWithChange.sortedWith(
        compareByDescending<VisitUi> { it.dateMillis }.thenBy { it.id }),
        dishCatalog = catalog, customCategories = categories)
}
