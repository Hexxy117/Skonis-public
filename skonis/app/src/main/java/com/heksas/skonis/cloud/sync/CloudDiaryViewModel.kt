package com.heksas.skonis.cloud

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.heksas.skonis.BuildConfig
import com.heksas.skonis.DiaryJson
import com.heksas.skonis.DiarySnapshot
import com.heksas.skonis.VisitRepository
import com.heksas.skonis.VisitUi
import com.heksas.skonis.mergeDiary
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class AccountStatus { IDLE, CONFIRM_EMAIL, AUTH_FAILED, SYNC_FAILED, SIGN_IN_AGAIN, SYNCED, PHOTOS_PENDING, RATE_LIMITED }

internal data class AccountState(
    val accountId: String? = null,
    val email: String? = null,
    val cloudMode: Boolean = false,
    val configured: Boolean = false,
    val busy: Boolean = false,
    val syncing: Boolean = false,
    val needsSignIn: Boolean = false,
    val canImport: Boolean = false,
    val status: AccountStatus = AccountStatus.IDLE,
    val syncedDiary: DiarySnapshot? = null
)

internal class CloudDiaryViewModel(private val application: Application) : AndroidViewModel(application) {
    private val offline = VisitRepository(application)
    private val credentials = CloudCredentials(application)
    private val api = CloudConfiguration.parse(BuildConfig.SKONIS_SUPABASE_URL,
        BuildConfig.SKONIS_SUPABASE_KEY, BuildConfig.DEBUG)?.let(::CloudDiaryApi)

    private val mutableState = MutableStateFlow(AccountState(credentials.accountId, credentials.email,
        credentials.cloudMode, api != null))
    val state = mutableState.asStateFlow()
    private var session: CloudSession? = null
    private val sessionLock = Mutex()
    private var syncJob: Job? = null
    private var foreground = false
    private var knownRevision: Long? = null
    private var lastCleanup = 0L

    fun setForeground(active: Boolean) {
        if (foreground == active) return
        foreground = active
        if (active) observeSync() else syncJob?.cancel()
    }

    init { observeSync() }

    fun authenticate(email: String, password: String, register: Boolean) {
        val client = api ?: return
        accountAction {
            val authenticated = sessionLock.withLock {
                val next = if (register) client.register(email.trim(), password) else client.signIn(email.trim(), password)
                if (next != null) {
                    credentials.save(next)
                    session = next
                    credentials.cloudMode = true
                }
                next
            }
            if (authenticated == null) {
                mutableState.update { it.copy(status = AccountStatus.CONFIRM_EMAIL) }
            } else {
                mutableState.update { it.copy(accountId = authenticated.accountId, email = authenticated.email,
                    cloudMode = true, needsSignIn = false, status = AccountStatus.IDLE) }
                knownRevision = null
                refreshImport()
                observeSync()
            }
        }
    }

    fun setMode(cloud: Boolean) {
        if (cloud && state.value.accountId == null) return
        credentials.cloudMode = cloud
        mutableState.update { it.copy(cloudMode = cloud, syncing = false, status = AccountStatus.IDLE) }
        observeSync()
    }

    fun signOut() = accountAction {
        syncJob?.cancel()
        val stale = sessionLock.withLock {
            // Restore the session before sign-out so the refresh token gets revoked.
            val previous = session ?: try { credentials.refreshToken()?.let { api?.refresh(it) } }
                catch (error: CancellationException) { throw error }
                catch (_: Exception) { null }
            credentials.clear()
            session = null
            previous
        }
        mutableState.update { AccountState(configured = api != null) }
        knownRevision = null
        if (stale != null) {
            try { api?.signOut(stale) } catch (error: CancellationException) { throw error } catch (_: IOException) {}
        }
    }

    fun importOffline() = accountAction {
        val id = state.value.accountId ?: return@accountAction
        offline.forAccount(id).importOffline(offline.diary.first())
        refreshImport()
        syncNow()
    }

    fun syncNow() = observeSync()

    private fun accountAction(action: suspend () -> Unit) {
        if (state.value.busy) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { action() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                mutableState.update { it.copy(status = if (error is CloudHttpError && error.status == 429)
                    AccountStatus.RATE_LIMITED else AccountStatus.AUTH_FAILED) }
            }
            finally { mutableState.update { it.copy(busy = false) } }
        }
    }

    private fun observeSync() {
        syncJob?.cancel()
        val id = state.value.accountId ?: return
        if (!foreground) return
        syncJob = viewModelScope.launch {
            refreshImport()
            if (!state.value.cloudMode || api == null) return@launch
            val repository = offline.forAccount(id)
            var failures = 0
            while (true) {
                val observed = repository.diary.first()
                var retryDelay: Long? = null
                mutableState.update { it.copy(syncing = true) }
                try {
                    val photosComplete = withContext(kotlinx.coroutines.Dispatchers.Default) { sync(repository, id) }
                    failures = 0
                    val acknowledged = repository.syncState().base
                    mutableState.update { it.copy(status = if (photosComplete) AccountStatus.SYNCED else AccountStatus.PHOTOS_PENDING,
                        needsSignIn = false, syncedDiary = acknowledged) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    failures++
                    retryDelay = syncRetryDelay(failures, (error as? CloudHttpError)?.retryAfterMillis)
                    val status = when {
                        error is CloudHttpError && error.status == 429 -> AccountStatus.RATE_LIMITED
                        error is CloudHttpError && error.status in listOf(400, 401, 403) && session == null -> AccountStatus.SIGN_IN_AGAIN
                        else -> AccountStatus.SYNC_FAILED
                    }
                    mutableState.update { it.copy(status = status, needsSignIn = status == AccountStatus.SIGN_IN_AGAIN || it.needsSignIn) }
                } finally {
                    mutableState.update { it.copy(syncing = false) }
                }
                // Check on edits and poll the revision once a minute when idle.
                if (retryDelay != null) delay(retryDelay + kotlin.random.Random.nextLong(1000))
                else {
                    withTimeoutOrNull(60_000) { repository.diary.first { it != observed } }
                    delay(750)
                }
            }
        }
    }

    private suspend fun refreshImport() {
        val id = state.value.accountId ?: return
        val diary = offline.diary.first()
        val eligible = diary != DiarySnapshot() && !offline.forAccount(id).syncState().imported
        mutableState.update { if (it.accountId == id) it.copy(canImport = eligible) else it }
    }

    private suspend fun sync(repository: VisitRepository, accountId: String, uploadNew: Boolean = false): Boolean {
        val client = checkNotNull(api)
        val current = sessionLock.withLock {
            session ?: withContext(NonCancellable) {
                client.refresh(credentials.refreshToken() ?: throw CloudHttpError(401)).also {
                    check(it.accountId == accountId)
                    credentials.save(it)
                    session = it
                }
            }
        }
        try {
            val photos = CloudPhotos(application, client, current)
            val sampled = repository.syncState()
            if (sampled.diary == sampled.base && knownRevision != null && client.snapshotRevision(current) == knownRevision) {
                cleanupPhotos(client, current)
                return photos.downloadMissing(sampled.diary)
            }
            repeat(3) {
                val row = client.snapshot(current)
                val revision = row?.getLong("revision") ?: 0
                val remote = row?.let { photos.decode(DiaryJson.decodeSnapshot(it.getJSONObject("diary"))) }
                    ?: legacyDiary(client, current)
                val merged = mergeDiary(sampled.base ?: DiarySnapshot(), remote, sampled.diary)
                if (revision > 0 && merged == remote) {
                    repository.acceptSync(sampled.diary, merged)
                    knownRevision = revision
                    cleanupPhotos(client, current)
                    return photos.downloadMissing(merged)
                }
                // Sync text first, then upload photos.
                val encoded = photos.encode(merged, remote, uploadNew)
                val synced = photos.decode(encoded.diary)
                if (revision > 0 && synced == remote) {
                    repository.acceptSync(sampled.diary, synced, retainPendingPhotos(synced, merged, encoded.pending, encoded.localReferences))
                    knownRevision = revision
                    if (!uploadNew && encoded.pending.isNotEmpty()) return sync(repository, accountId, uploadNew = true)
                    return photos.downloadMissing(synced) && encoded.pending.isEmpty()
                }
                if (client.saveSnapshot(current, revision, DiaryJson.encodeSnapshot(encoded.diary))) {
                    val retained = retainPendingPhotos(synced, merged, encoded.pending, encoded.localReferences)
                    repository.acceptSync(sampled.diary, synced, retained)
                    knownRevision = revision + 1
                    if (!uploadNew && encoded.pending.isNotEmpty()) return sync(repository, accountId, uploadNew = true)
                    val downloaded = photos.downloadMissing(retained)
                    if (encoded.pending.isEmpty()) cleanupPhotos(client, current)
                    return encoded.pending.isEmpty() && downloaded
                }
            }
            throw IOException()
        } catch (error: CloudHttpError) {
            if (error.status == 401) sessionLock.withLock { if (session === current) session = null }
            throw error
        }
    }

    private suspend fun cleanupPhotos(client: CloudDiaryApi, current: CloudSession) {
        val now = System.currentTimeMillis()
        if (now - lastCleanup < 86_400_000) return
        try {
            client.cleanupUnusedPhotos(current)
            lastCleanup = now
        } catch (error: CancellationException) { throw error }
        catch (_: Exception) { /* Cleanup failure must not mark an acknowledged diary write as failed. */ }
    }

    private suspend fun legacyDiary(client: CloudDiaryApi, current: CloudSession): DiarySnapshot {
        val visits = mutableListOf<VisitUi>()
        do {
            val page = client.visits(current, visits.size)
            visits += page.map { VisitUi(it.restaurant, it.dateMillis, it.rating, it.note, id = it.id) }
        } while (page.size == CloudDiaryApi.PAGE_SIZE)
        return DiarySnapshot(visits = visits)
    }
}
