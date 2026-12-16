package com.heksas.skonis.cloud

import com.heksas.skonis.DiarySnapshot

/** Keep failed uploads local so they can be retried. */
internal fun retainPendingPhotos(synced: DiarySnapshot, original: DiarySnapshot, pending: Set<String>,
    localReferences: Map<String, String> = emptyMap()): DiarySnapshot {
    val originals = original.visits.associateBy { it.id }
    return synced.copy(visits = synced.visits.map { visit ->
        val source = originals[visit.id] ?: return@map visit
        val dishes = source.dishes.associateBy { it.id }
        visit.copy(placePhotoUris = if (source.placePhotoUris.any { it in pending })
                source.placePhotoUris.map { localReferences[it] ?: it }.distinct() else visit.placePhotoUris,
            dishes = visit.dishes.map { dish ->
                val photo = dishes[dish.id]?.photoUri
                if (photo in pending) dish.copy(photoUri = photo) else dish
            })
    })
}

