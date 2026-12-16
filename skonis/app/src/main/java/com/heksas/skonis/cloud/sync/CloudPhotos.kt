package com.heksas.skonis.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.heksas.skonis.DiarySnapshot
import com.heksas.skonis.VisitUi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal class CloudPhotos(context: Context, private val api: CloudDiaryApi, private val session: CloudSession) {
    private val resolver = context.contentResolver
    private val folder = File(context.noBackupFilesDir, "diary_photos/${session.accountId}")
    private val photoId = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

    data class Encoded(val diary: DiarySnapshot, val pending: Set<String>, val localReferences: Map<String, String>)

    suspend fun encode(diary: DiarySnapshot, remote: DiarySnapshot = DiarySnapshot(), uploadNew: Boolean = true): Encoded = withContext(Dispatchers.IO) {
        val uploaded = mutableMapOf<String, String>()
        val known = remote.visits.flatMap { it.placePhotoUris + it.dishes.mapNotNull { dish -> dish.photoUri } }.toSet()
        val pending = mutableSetOf<String>()
        val wire = mapPhotos(diary) { source ->
            if (!uploadNew && source !in known) { pending.add(source); return@mapPhotos null }
            try { uploaded.getOrPutSuspend(source) {
                val uri = Uri.parse(source)
                val file = uri.path?.let(::File)
                if (uri.scheme == "file" && file?.parentFile == folder && photoId.matches(file.nameWithoutExtension)) {
                    // The server might have cleaned up this cached photo.
                    if (source !in known) api.uploadPhoto(session, file.nameWithoutExtension, file.readBytes())
                    return@getOrPutSuspend file.nameWithoutExtension
                }
                val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    val sample = kotlin.math.ceil(maxOf(info.size.width, info.size.height) / 1600.0).toInt()
                    decoder.setTargetSampleSize(sample.coerceAtLeast(1))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                val jpeg = try {
                    ByteArrayOutputStream().also { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) throw IOException() }
                        .toByteArray()
                } finally {
                    bitmap.recycle()
                }
                val id = UUID.nameUUIDFromBytes(jpeg).toString()
                api.uploadPhoto(session, id, jpeg)
                cache(id, jpeg)
                id
            } } catch (error: CancellationException) { throw error }
            catch (error: CloudHttpError) {
                if (error.status in listOf(401, 403, 429, 503)) throw error
                pending.add(source)
                null
            } catch (_: Exception) { pending.add(source); null }
        }
        Encoded(wire, pending, uploaded.mapValues { (_, id) -> Uri.fromFile(File(folder, "$id.jpg")).toString() })
    }

    /** Resolve the photo links so missing images cannot block text changes. */
    suspend fun decode(diary: DiarySnapshot): DiarySnapshot = withContext(Dispatchers.IO) {
        mapPhotos(diary) { id ->
            require(photoId.matches(id))
            val file = File(folder, "$id.jpg")
            Uri.fromFile(file).toString()
        }
    }

    suspend fun downloadMissing(diary: DiarySnapshot): Boolean = withContext(Dispatchers.IO) {
        var complete = true
        var attempted = 0
        val sources = diary.visits.flatMap { it.placePhotoUris + it.dishes.mapNotNull { dish -> dish.photoUri } }.distinct()
        sources.forEach { source ->
            val uri = Uri.parse(source)
            val file = uri.path?.let(::File)
            if (uri.scheme == "file" && file?.parentFile == folder && !file.isFile && photoId.matches(file.nameWithoutExtension)) {
                if (attempted++ >= 8) { complete = false; return@forEach }
                try { cache(file.nameWithoutExtension, api.downloadPhoto(session, file.nameWithoutExtension)) }
                catch (error: CancellationException) { throw error }
                catch (error: CloudHttpError) {
                    if (error.status in listOf(401, 403, 429, 503)) throw error
                    complete = false
                } catch (_: Exception) { complete = false }
            }
        }
        complete
    }

    private fun cache(id: String, jpeg: ByteArray) {
        folder.mkdirs()
        val target = File(folder, "$id.jpg")
        if (target.isFile) return
        val temporary = File.createTempFile("photo", ".tmp", folder)
        try {
            temporary.writeBytes(jpeg)
            if (!temporary.renameTo(target) && !target.isFile) throw IOException()
            PhotoCacheUpdates.changed()
        } finally {
            temporary.delete()
        }
    }
}

private suspend fun mapPhotos(diary: DiarySnapshot, convert: suspend (String) -> String?): DiarySnapshot =
    diary.copy(visits = diary.visits.map { visit: VisitUi ->
        visit.copy(placePhotoUris = visit.placePhotoUris.mapNotNull { convert(it) }.distinct(), dishes = visit.dishes.map { dish ->
            dish.copy(photoUri = dish.photoUri?.let { convert(it) })
        })
    })

private suspend fun <K, V : Any> MutableMap<K, V>.getOrPutSuspend(key: K, value: suspend () -> V): V =
    this[key] ?: value().also { this[key] = it }
