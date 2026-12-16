package com.heksas.skonis

import org.junit.Assert.*
import org.junit.Test

class DiaryMergeTest {
    private val dish = DishUi("soup", "Soup", 6, null, "", priceCents = 500)
    private val visit = VisitUi("Cafe", 1, 7, "Original", listOf(dish), id = "visit")
    private fun diary(v: VisitUi) = DiarySnapshot(visits = listOf(v))

    @Test fun independentVisitAndDishFieldsAreMerged() {
        val remote = visit.copy(note = "Remote note", dishes = listOf(dish.copy(priceCents = 650)))
        val local = visit.copy(rating = 9, dishes = listOf(dish.copy(rating = 8)))
        val result = mergeDiary(diary(visit), diary(remote), diary(local)).visits.single()
        assertEquals("Remote note", result.note)
        assertEquals(9, result.rating)
        assertEquals(650L, result.dishes.single().priceCents)
        assertEquals(8, result.dishes.single().rating)
    }

    @Test fun sameFieldConflictKeepsPrivateRecoveryCopyAndStableRetryId() {
        val remote = visit.copy(note = "Remote", publishedReview = PublishedReview("Kaunas", "Public"))
        val local = visit.copy(note = "Local")
        val result = mergeDiary(diary(visit), diary(remote), diary(local))
        assertEquals("Local", result.visits.first { it.id == visit.id }.note)
        val recovery = result.visits.single { it.conflictOf == visit.id }
        assertEquals("Remote", recovery.note)
        assertNull(recovery.publishedReview)
        assertEquals(result, mergeDiary(diary(visit), diary(remote), diary(local)))
        assertEquals(result, DiaryJson.decodeSnapshot(DiaryJson.encodeSnapshot(result)))
    }

    @Test fun deleteVersusEditRetainsEditedVersionPrivately() {
        val changed = visit.copy(note = "Keep this edit")
        val result = mergeDiary(diary(visit), diary(changed), DiarySnapshot())
        assertEquals("Keep this edit", result.visits.single().note)
        assertEquals(visit.id, result.visits.single().conflictOf)
        assertNotEquals(visit.id, result.visits.single().id)
    }

    @Test fun independentDishAdditionsAndPhotoDeletionsSurvive() {
        val original = visit.copy(placePhotoUris = listOf("old"))
        val remote = original.copy(dishes = listOf(dish, dish.copy(id = "remote")), placePhotoUris = listOf("old", "remote"))
        val local = original.copy(dishes = listOf(dish, dish.copy(id = "local")), placePhotoUris = listOf("local"))
        val result = mergeDiary(diary(original), diary(remote), diary(local)).visits.single()
        assertEquals(setOf("soup", "remote", "local"), result.dishes.map { it.id }.toSet())
        assertEquals(listOf("remote", "local"), result.placePhotoUris)
    }

    @Test fun dishDeleteVersusEditRetainsRemoteMealAsRecovery() {
        val remote = visit.copy(dishes = listOf(dish.copy(note = "Remote dish note")))
        val local = visit.copy(dishes = emptyList())
        val result = mergeDiary(diary(visit), diary(remote), diary(local))
        assertTrue(result.visits.first { it.id == visit.id }.dishes.isEmpty())
        assertEquals("Remote dish note", result.visits.single { it.conflictOf != null }.dishes.single().note)
    }

    @Test fun remoteDishDeletionDoesNotEraseLocalDishEdit() {
        val remote = visit.copy(dishes = emptyList())
        val local = visit.copy(dishes = listOf(dish.copy(note = "Keep local")))
        val result = mergeDiary(diary(visit), diary(remote), diary(local))
        assertEquals("Keep local", result.visits.first { it.id == visit.id }.dishes.single().note)
        assertTrue(result.visits.any { it.conflictOf == visit.id })
    }

    @Test fun acknowledgedMergeIsStableAfterStorageNormalization() {
        val remote = DiarySnapshot(visits = listOf(visit, visit.copy(id = "newer", dateMillis = 2)))
        val result = mergeDiary(DiarySnapshot(), remote, DiarySnapshot())
        assertEquals(result, result.withDishCatalog())
        assertEquals(listOf("newer", "visit"), result.visits.map { it.id })
    }

    @Test fun firstSyncCollisionRetainsBothVersionsWithoutSharedBase() {
        val remote = visit.copy(note = "Previously synced on another phone")
        val local = visit.copy(note = "Imported offline changes")
        val result = mergeDiary(DiarySnapshot(), diary(remote), diary(local))
        assertEquals(local.note, result.visits.first { it.id == visit.id }.note)
        assertEquals(remote.note, result.visits.single { it.conflictOf == visit.id }.note)
    }
}
