package com.heksas.skonis

enum class OrderAgain { YES, MAYBE, NO }

/** id is for this entry. catalogDishId links it to the shared dish. */
data class DishUi(
    val id: String,
    val name: String,
    val rating: Int?,
    val orderAgain: OrderAgain?,
    val note: String,
    val photoUri: String? = null,
    val catalogDishId: String? = null,
    val categoryId: String? = null,
    // Price paid for this visit, in cents.
    val priceCents: Long? = null,
    val photoDescription: String = ""
)
