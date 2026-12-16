package com.heksas.skonis.cloud

internal data class PublicDish(val name: String, val rating: Int?, val note: String, val priceCents: Long?, val photo: String?, val photoDescription: String)
internal data class CityReview(val restaurant: String, val rating: Int?, val review: String, val publishedAt: Long,
    val restaurantId: String? = null, val visitedAt: Long? = null,
    val dishes: List<PublicDish> = emptyList(), val photos: List<String> = emptyList(), val photoDescription: String = "")
