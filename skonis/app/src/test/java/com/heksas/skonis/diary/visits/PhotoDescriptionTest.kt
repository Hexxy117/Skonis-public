package com.heksas.skonis

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class PhotoDescriptionTest {
    private val dish = DishUi("dish", "Soup", 8, null, "", photoUri = "photo-a", photoDescription = "Bowl of tomato soup")
    private val visit = VisitUi("Cafe", 1, 8, "", listOf(dish), id = "visit",
        placePhotoUris = listOf("interior"), placePhotoDescription = "Tables beside the window")

    @Test fun privatePhotoDescriptionsSurviveSnapshotRoundTrip() {
        val snapshot = DiarySnapshot(visits = listOf(visit))
        assertEquals(snapshot, DiaryJson.decodeSnapshot(DiaryJson.encodeSnapshot(snapshot)))
    }
    @Test fun oldDiariesAndDraftsRemainReadableWithoutCaptions() {
        val encoded = org.json.JSONArray(DiaryJson.encodeVisits(listOf(visit)))
        encoded.getJSONObject(0).remove("placePhotoDescription")
        encoded.getJSONObject(0).getJSONArray("dishes").getJSONObject(0).remove("photoDescription")
        val restored = DiaryJson.decodeVisits(encoded.toString()).single()
        assertEquals("", restored.placePhotoDescription)
        assertEquals("", restored.dishes.single().photoDescription)
        val legacy = DishListSaver.restore(listOf("dish-list-v4", "d", "Soup", "8", "", "", "photo", "", "", "600"))!!.single()
        assertEquals("", legacy.photoDescription)
        assertEquals(600L, legacy.priceCents)
    }
    @Test fun captionSurvivesDraftRecreation() {
        val scope = object : SaverScope { override fun canBeSaved(value: Any) = true }
        val saved = with(DishListSaver) { scope.save(listOf(dish)) }
        assertEquals(listOf(dish), DishListSaver.restore(checkNotNull(saved)))
    }
    @Test fun concurrentPhotoAndCaptionEditsDoNotAttachTheWrongDescription() {
        val base = DiarySnapshot(visits = listOf(visit))
        val remote = base.copy(visits = listOf(visit.copy(dishes = listOf(dish.copy(photoUri = "photo-b", photoDescription = "Bread beside the soup")))))
        val local = base.copy(visits = listOf(visit.copy(dishes = listOf(dish.copy(photoDescription = "Soup with fresh herbs")))))
        val merged = mergeDiary(base, remote, local)
        val current = merged.visits.single { it.id == visit.id }.dishes.single()
        val recovery = merged.visits.single { it.conflictOf == visit.id }.dishes.single()
        assertEquals("photo-a", current.photoUri)
        assertEquals("Soup with fresh herbs", current.photoDescription)
        assertEquals("photo-b", recovery.photoUri)
        assertEquals("Bread beside the soup", recovery.photoDescription)
    }
}
