package com.heksas.skonis

import org.json.JSONArray
import org.json.JSONObject

/** Keep this separate from storage so JVM tests can cover it. */
internal object DiaryJson {
    fun encodeSnapshot(diary: DiarySnapshot): JSONObject = JSONObject()
        .put("visits", JSONArray(encodeVisits(diary.visits)))
        .put("restaurants", JSONArray(encodeRestaurants(diary.restaurants)))
        .put("catalog", JSONArray(encodeCatalog(diary.dishCatalog)))
        .put("categories", JSONArray(encodeCategories(diary.customCategories)))

    fun decodeSnapshot(json: JSONObject): DiarySnapshot = DiarySnapshot(
        visits = decodeVisits(json.getJSONArray("visits").toString()),
        restaurants = decodeRestaurants(json.getJSONArray("restaurants").toString()),
        dishCatalog = decodeCatalog(json.getJSONArray("catalog").toString()),
        customCategories = decodeCategories(json.getJSONArray("categories").toString())
    )

    fun encodeVisits(visits: List<VisitUi>): String {
        val array = JSONArray()
        visits.forEach { visit ->
            val dishes = JSONArray()
            visit.dishes.forEach { dish ->
                dishes.put(JSONObject()
                    .put("id", dish.id).put("name", dish.name)
                    .put("rating", dish.rating ?: JSONObject.NULL)
                    .put("orderAgain", dish.orderAgain?.name ?: JSONObject.NULL)
                    .put("note", dish.note).put("photoUri", dish.photoUri ?: JSONObject.NULL)
                    .put("photoDescription", dish.photoDescription)
                    .put("catalogDishId", dish.catalogDishId ?: JSONObject.NULL)
                    .put("categoryId", dish.categoryId ?: JSONObject.NULL)
                    .put("priceCents", dish.priceCents ?: JSONObject.NULL))
            }
            array.put(JSONObject()
                .put("id", visit.id).put("restaurant", visit.restaurant)
                .put("dateMillis", visit.dateMillis).put("rating", visit.rating ?: JSONObject.NULL)
                .put("note", visit.note).put("dishes", dishes)
                .put("placePhotoUris", JSONArray(visit.placePhotoUris))
                .put("placePhotoDescription", visit.placePhotoDescription)
                .put("restaurantId", visit.restaurantId ?: JSONObject.NULL)
                .put("conflictOf", visit.conflictOf ?: JSONObject.NULL)
                .put("publishedReview", visit.publishedReview?.let {
                    JSONObject().put("city", it.city).put("text", it.text).put("wholeVisit", it.wholeVisit)
                } ?: JSONObject.NULL))
        }
        return array.toString()
    }

    fun decodeVisits(json: String): List<VisitUi> {
        val array = JSONArray(json)
        return List(array.length()) { index ->
            val visit = array.getJSONObject(index)
            val dishes = visit.getJSONArray("dishes")
            VisitUi(
                id = visit.getString("id"), restaurant = visit.getString("restaurant"),
                dateMillis = visit.getLong("dateMillis"),
                rating = if (visit.isNull("rating")) null else visit.getInt("rating"),
                note = visit.getString("note"),
                placePhotoDescription = visit.optString("placePhotoDescription", ""),
                restaurantId = visit.nullableString("restaurantId"),
                conflictOf = visit.nullableString("conflictOf"),
                publishedReview = visit.optJSONObject("publishedReview")?.let {
                    PublishedReview(it.getString("city"), it.getString("text"), it.optBoolean("wholeVisit", false))
                },
                placePhotoUris = visit.optJSONArray("placePhotoUris")?.let { photos ->
                    List(photos.length()) { photos.getString(it) }.distinct()
                }.orEmpty(),
                dishes = List(dishes.length()) { dishIndex ->
                    val dish = dishes.getJSONObject(dishIndex)
                    DishUi(
                        id = dish.getString("id"), name = dish.getString("name"),
                        rating = if (dish.isNull("rating")) null else dish.getInt("rating"),
                        orderAgain = dish.nullableString("orderAgain")?.let { OrderAgain.valueOf(it) },
                        note = dish.getString("note"), photoUri = dish.nullableString("photoUri"),
                        photoDescription = dish.optString("photoDescription", ""),
                        catalogDishId = dish.nullableString("catalogDishId"),
                        categoryId = dish.nullableString("categoryId"),
                        priceCents = if (!dish.has("priceCents") || dish.isNull("priceCents")) null
                            else dish.getLong("priceCents").also { require(it >= 0) }
                    )
                }
            )
        }
    }

    fun encodeRestaurants(restaurants: List<RestaurantUi>): String {
        val array = JSONArray()
        restaurants.forEach { restaurant ->
            array.put(JSONObject()
                .put("id", restaurant.id).put("name", restaurant.name)
                .put("latitude", restaurant.latitude).put("longitude", restaurant.longitude)
                .put("address", restaurant.address).put("isSaved", restaurant.isSaved))
        }
        return array.toString()
    }

    fun decodeRestaurants(json: String): List<RestaurantUi> {
        val array = JSONArray(json)
        return List(array.length()) { index ->
            val restaurant = array.getJSONObject(index)
            RestaurantUi(
                id = restaurant.getString("id"), name = restaurant.getString("name"),
                latitude = restaurant.getDouble("latitude"), longitude = restaurant.getDouble("longitude"),
                address = restaurant.optString("address", ""),
                isSaved = restaurant.optBoolean("isSaved", false)
            )
        }
    }

    fun encodeCatalog(dishes: List<CatalogDish>): String = JSONArray().apply {
        dishes.forEach { dish -> put(JSONObject().put("id", dish.id).put("scope", dish.scope)
            .put("name", dish.name).put("categoryId", dish.categoryId ?: JSONObject.NULL)) }
    }.toString()

    fun decodeCatalog(json: String): List<CatalogDish> = JSONArray(json).let { array ->
        List(array.length()) { index -> array.getJSONObject(index).let { dish ->
            CatalogDish(dish.getString("id"), dish.getString("scope"), dish.getString("name"),
                dish.nullableString("categoryId"))
        } }
    }

    fun encodeCategories(categories: List<DishCategory>): String = JSONArray().apply {
        categories.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
    }.toString()

    fun decodeCategories(json: String): List<DishCategory> = JSONArray(json).let { array ->
        List(array.length()) { index -> array.getJSONObject(index).let {
            DishCategory(it.getString("id"), it.getString("name"))
        } }
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key)
}
