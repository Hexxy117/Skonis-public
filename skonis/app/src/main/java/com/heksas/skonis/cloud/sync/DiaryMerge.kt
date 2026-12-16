package com.heksas.skonis

import java.util.UUID

/** Merge changes and keep private copies of conflicting visits. */
internal fun mergeDiary(base: DiarySnapshot, remote: DiarySnapshot, local: DiarySnapshot): DiarySnapshot {
    val recovery = mutableListOf<VisitUi>()
    val visits = mergeRecords(base.visits, remote.visits, local.visits, VisitUi::id) { old, incoming, current ->
        var conflict = false
        fun <T> field(b: T, r: T, l: T): T {
            if (l != b && r != b && l != r) conflict = true
            return if (l != b) l else r
        }
        val result = current.copy(
            restaurant = field(old.restaurant, incoming.restaurant, current.restaurant),
            restaurantId = field(old.restaurantId, incoming.restaurantId, current.restaurantId),
            dateMillis = field(old.dateMillis, incoming.dateMillis, current.dateMillis),
            rating = field(old.rating, incoming.rating, current.rating),
            note = field(old.note, incoming.note, current.note),
            placePhotoDescription = field(old.placePhotoDescription, incoming.placePhotoDescription, current.placePhotoDescription),
            publishedReview = field(old.publishedReview, incoming.publishedReview, current.publishedReview),
            placePhotoUris = mergePhotoReferences(old.placePhotoUris, incoming.placePhotoUris, current.placePhotoUris),
            dishes = mergeRecords(old.dishes, incoming.dishes, current.dishes, DishUi::id,
                onDeleteConflict = { _, l -> conflict = true; l }) { b, r, l ->
                // Keep each photo with its own caption.
                val photo = field(b.photoUri to b.photoDescription, r.photoUri to r.photoDescription, l.photoUri to l.photoDescription)
                l.copy(name = field(b.name, r.name, l.name), rating = field(b.rating, r.rating, l.rating),
                    note = field(b.note, r.note, l.note), photoUri = photo.first,
                    photoDescription = photo.second,
                    orderAgain = field(b.orderAgain, r.orderAgain, l.orderAgain),
                    catalogDishId = field(b.catalogDishId, r.catalogDishId, l.catalogDishId),
                    categoryId = field(b.categoryId, r.categoryId, l.categoryId),
                    priceCents = field(b.priceCents, r.priceCents, l.priceCents))
            }
        )
        if (conflict) recovery += recoveryCopy(incoming)
        result
    }
    // Keep the edit if someone deleted the same visit.
    val original = base.visits.associateBy { it.id }
    val incoming = remote.visits.associateBy { it.id }
    val current = local.visits.associateBy { it.id }
    // Imports and first sync can have matching IDs without a shared base.
    current.forEach { (id, visit) ->
        val other = incoming[id]
        if (id !in original && other != null && other != visit) recovery += recoveryCopy(other)
    }
    original.forEach { (id, old) ->
        val r = incoming[id]
        val l = current[id]
        if (r == null && l != null && l != old) recovery += recoveryCopy(l)
        if (l == null && r != null && r != old) recovery += recoveryCopy(r)
    }
    return DiarySnapshot(
        visits = (visits + recovery).distinctBy { it.id },
        restaurants = mergeRecords(base.restaurants, remote.restaurants, local.restaurants, RestaurantUi::id) { b, r, l ->
            fun <T> pick(old: T, remoteValue: T, localValue: T) = if (localValue != old) localValue else remoteValue
            l.copy(name = pick(b.name, r.name, l.name), address = pick(b.address, r.address, l.address),
                latitude = pick(b.latitude, r.latitude, l.latitude), longitude = pick(b.longitude, r.longitude, l.longitude),
                isSaved = pick(b.isSaved, r.isSaved, l.isSaved))
        },
        dishCatalog = mergeRecords(base.dishCatalog, remote.dishCatalog, local.dishCatalog, CatalogDish::id) { b, r, l ->
            l.copy(name = if (l.name != b.name) l.name else r.name,
                categoryId = if (l.categoryId != b.categoryId) l.categoryId else r.categoryId)
        },
        customCategories = mergeRecords(base.customCategories, remote.customCategories, local.customCategories, DishCategory::id)
    ).withDishCatalog()
}

private fun recoveryCopy(visit: VisitUi): VisitUi {
    // Reuse the same private recovery copy on retry.
    val identity = DiaryJson.encodeVisits(listOf(visit))
    return visit.copy(id = UUID.nameUUIDFromBytes("conflict:$identity".toByteArray(Charsets.UTF_8)).toString(),
        publishedReview = null, conflictOf = visit.conflictOf ?: visit.id)
}

internal fun mergePhotoReferences(base: List<String>, remote: List<String>, local: List<String>): List<String> =
    (remote + local).distinct().filter { it !in base || (it in remote && it in local) }

private fun <T> mergeRecords(
    base: List<T>, remote: List<T>, local: List<T>, id: (T) -> String,
    onDeleteConflict: (T?, T?) -> T? = { _, _ -> null }, merge: (T, T, T) -> T = { _, _, l -> l }
): List<T> {
    val original = base.associateBy(id)
    val incoming = remote.associateBy(id)
    val current = local.associateBy(id)
    return (incoming.keys + current.keys).mapNotNull { key ->
        val b = original[key]; val r = incoming[key]; val l = current[key]
        when {
            l == b -> r
            r == b -> l
            b != null && r != null && l != null -> merge(b, r, l)
            b != null && (r == null || l == null) -> onDeleteConflict(r, l)
            else -> l ?: r
        }
    }
}
