package com.heksas.skonis.cloud

import com.heksas.skonis.*
import org.junit.Assert.*
import org.junit.Test

class PendingPhotosTest {
    @Test fun failedPhotosRemainLocalWithoutUndoingSyncedText() {
        val dish = DishUi("dish", "Soup", 8, null, "", photoUri = "content://missing")
        val original = VisitUi("Cafe", 1, 8, "Synced note", listOf(dish), id = "visit",
            placePhotoUris = listOf("content://pending", "file://uploaded"))
        val synced = original.copy(placePhotoUris = listOf("file://uploaded"), dishes = listOf(dish.copy(photoUri = null)))
        val result = retainPendingPhotos(DiarySnapshot(visits = listOf(synced)), DiarySnapshot(visits = listOf(original)),
            setOf("content://missing", "content://pending")).visits.single()
        assertEquals(original.note, result.note)
        assertEquals(original.dishes, result.dishes)
        assertEquals(original.placePhotoUris, result.placePhotoUris)
        assertNull(synced.dishes.single().photoUri)
    }

    @Test fun successfulConversionKeepsItsPositionBesidePendingPhotos() {
        val original = VisitUi("Cafe", 1, null, "", id = "visit",
            placePhotoUris = listOf("content://pending", "content://uploaded"))
        val synced = original.copy(placePhotoUris = listOf("file://cached"))
        val result = retainPendingPhotos(DiarySnapshot(visits = listOf(synced)), DiarySnapshot(visits = listOf(original)),
            setOf("content://pending"), mapOf("content://uploaded" to "file://cached"))
        assertEquals(listOf("content://pending", "file://cached"), result.visits.single().placePhotoUris)
    }
}
