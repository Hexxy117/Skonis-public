package com.heksas.skonis

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class DishDraftSaverTest {
    private val scope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    @Test fun newDraftPreservesDishIdentityCategoryAndPhoto() {
        val original = listOf(DishUi("observation", "Burger", 7, OrderAgain.MAYBE,
            "Note", "content://photo", "shared-dish", "burgers"))
        val saved = with(DishListSaver) { scope.save(original) }
        assertEquals(original, DishListSaver.restore(checkNotNull(saved)))
    }

    @Test fun previousPhotoDraftStillRestores() {
        val restored = DishListSaver.restore(listOf("dish-list-v2", "o", "Soup", "8", "YES", "Note", "content://old"))
        assertEquals("content://old", restored?.single()?.photoUri)
        assertNull(restored?.single()?.catalogDishId)
        assertNull(restored?.single()?.categoryId)
    }

    @Test fun originalFiveFieldDraftStillRestores() {
        val restored = DishListSaver.restore(listOf("o", "Soup", "", "", "Note"))
        assertEquals("Soup", restored?.single()?.name)
        assertNull(restored?.single()?.rating)
        assertNull(restored?.single()?.photoUri)
    }

    @Test fun draftCategoryNamesSurviveRestoration() {
        val original = listOf(DishCategory("custom:one", "Lietuviški patiekalai"))
        val saved = with(CategoryListSaver) { scope.save(original) }
        assertEquals(original, CategoryListSaver.restore(checkNotNull(saved)))
    }
}
