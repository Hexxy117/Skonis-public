package com.heksas.skonis

import androidx.compose.runtime.saveable.listSaver

/** Restore old drafts and keep the extra fields in new ones. */
val DishListSaver = listSaver<List<DishUi>, String>(
    save = { dishes -> listOf("dish-list-v5") + dishes.flatMap { dish -> listOf(
        dish.id, dish.name, dish.rating?.toString().orEmpty(), dish.orderAgain?.name.orEmpty(),
        dish.note, dish.photoUri.orEmpty(), dish.catalogDishId.orEmpty(), dish.categoryId.orEmpty(), dish.priceCents?.toString().orEmpty(), dish.photoDescription
    ) } },
    restore = { values ->
        val version = values.firstOrNull()
        val count = when (version) { "dish-list-v5" -> 10; "dish-list-v4" -> 9; "dish-list-v3" -> 8; "dish-list-v2" -> 6; else -> 5 }
        val fields = if (count == 5) values else values.drop(1)
        fields.chunked(count).filter { it.size == count }.map { item -> DishUi(
            id = item[0], name = item[1], rating = item[2].toIntOrNull(),
            orderAgain = item[3].takeIf { it.isNotEmpty() }?.let { OrderAgain.valueOf(it) },
            note = item[4], photoUri = item.getOrNull(5)?.takeIf { it.isNotEmpty() },
            catalogDishId = item.getOrNull(6)?.takeIf { it.isNotEmpty() },
            categoryId = item.getOrNull(7)?.takeIf { it.isNotEmpty() },
            priceCents = item.getOrNull(8)?.toLongOrNull(), photoDescription = item.getOrNull(9).orEmpty()
        ) }
    }
)

val CategoryListSaver = listSaver<List<DishCategory>, String>(
    save = { categories -> categories.flatMap { listOf(it.id, it.name) } },
    restore = { values -> values.chunked(2).map { DishCategory(it[0], it[1]) } }
)
