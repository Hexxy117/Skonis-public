package com.heksas.skonis

import java.util.UUID

data class PublishedReview(val city: String, val text: String, val wholeVisit: Boolean = false)

data class VisitUi(
    val restaurant: String,
    val dateMillis: Long,
    val rating: Int?,
    val note: String,
    val dishes: List<DishUi> = emptyList(),
    val id: String = UUID.randomUUID().toString(),
    val placePhotoUris: List<String> = emptyList(),
    val restaurantId: String? = null,
    val publishedReview: PublishedReview? = null,
    val conflictOf: String? = null,
    val placePhotoDescription: String = ""
)

/** Restaurant identity is shared by the map, wishlist, and any number of visits. */
data class RestaurantUi(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String = "",
    val isSaved: Boolean = false
)

data class DiarySnapshot(
    val visits: List<VisitUi> = emptyList(),
    val restaurants: List<RestaurantUi> = emptyList(),
    val dishCatalog: List<CatalogDish> = emptyList(),
    val customCategories: List<DishCategory> = emptyList()
) {
    fun withVisit(visit: VisitUi, addedCategories: List<DishCategory> = emptyList()): DiarySnapshot =
        withDishCatalog().commitVisit(visit, addedCategories)

    fun withRestaurantAddress(id: String, address: String): DiarySnapshot {
        require(restaurants.any { it.id == id })
        return copy(restaurants = restaurants.map { if (it.id == id) it.copy(address = address.trim()) else it })
    }

    fun withoutVisit(id: String): DiarySnapshot = copy(visits = visits.filterNot { it.id == id })

    fun withoutDishReview(visitId: String, dishId: String): DiarySnapshot = copy(
        visits = visits.map { visit ->
            if (visit.id == visitId) visit.copy(dishes = visit.dishes.filterNot { it.id == dishId }) else visit
        }
    )

    fun ensureRestaurant(restaurant: RestaurantUi): DiarySnapshot {
        if (restaurants.any { it.id == restaurant.id }) return this
        validateRestaurant(restaurant)
        return copy(restaurants = restaurants + restaurant.copy(
            name = restaurant.name.trim(), address = restaurant.address.trim(), isSaved = false
        ))
    }

    fun withSavedRestaurant(restaurant: RestaurantUi, saved: Boolean): DiarySnapshot {
        val base = ensureRestaurant(restaurant)
        return base.copy(restaurants = base.restaurants.map {
            if (it.id == restaurant.id) it.copy(isSaved = saved) else it
        })
    }
}

private fun validateRestaurant(restaurant: RestaurantUi) {
    require(restaurant.id.isNotBlank() && restaurant.name.isNotBlank())
    require(restaurant.latitude.isFinite() && restaurant.latitude in -90.0..90.0)
    require(restaurant.longitude.isFinite() && restaurant.longitude in -180.0..180.0)
}

fun RestaurantUi.visitCount(visits: List<VisitUi>): Int = visits.count { it.restaurantId == id && it.conflictOf == null }
fun RestaurantUi.shouldShowOnMap(visits: List<VisitUi>): Boolean = isSaved || visitCount(visits) > 0
