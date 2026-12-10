// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.FirestorePaths
import com.android.sample.model.event.EventFirestoreMapper
import com.android.sample.model.event.EventTask
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed study-log repository.
 *
 * Writes complete once stored in the local cache; a later server rejection is not reported. Writes
 * check the local copy of the log, which the app's listeners keep up to date. Deletes are issued
 * directly without reading the log first. If the local copy is stale or missing offline, the server
 * may reject a write later without it being reported. Two devices writing the same log offline can
 * overwrite each other, and instants are stored at microsecond precision.
 */
class StudyLogRepositoryFirestore(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : StudyLogRepository {
  private val writeMutex = Mutex()

  /** Observes one stored study log. */
  override fun observeLog(ownerId: String, eventId: String): Flow<Result<StudyLog?>> =
      if (StudyLogChanges.invalidId(ownerId) || StudyLogChanges.invalidId(eventId)) {
        flowOf(Result.failure(StudyLogException(StudyLogError.INVALID_ARGUMENT)))
      } else {
        observe(ownerId) { emit ->
          logDocument(ownerId, eventId).addSnapshotListener { snapshot, error ->
            emit(
                capture {
                  checkOwner(ownerId)
                  if (error != null) throw error
                  if (snapshot == null || !snapshot.exists()) null
                  else StudyLogFirestoreMapper.decode(eventId, snapshot.data)
                },
                error != null,
            )
          }
        }
      }

  /** Observes logs in a planned-time range. */
  override fun observeLogs(
      ownerId: String,
      from: Instant,
      to: Instant,
  ): Flow<Result<List<StudyLog>>> =
      if (StudyLogChanges.invalidId(ownerId) || !from.isBefore(to)) {
        flowOf(Result.failure(StudyLogException(StudyLogError.INVALID_ARGUMENT)))
      } else {
        observe(ownerId) { emit ->
          logsCollection(ownerId)
              .whereGreaterThanOrEqualTo(
                  StudyLogFirestoreFields.PLANNED_START,
                  EventFirestoreMapper.timestamp(from),
              )
              .whereLessThan(
                  StudyLogFirestoreFields.PLANNED_START,
                  EventFirestoreMapper.exclusiveUpperBound(to),
              )
              .addSnapshotListener { snapshots, error ->
                emit(
                    capture {
                      checkOwner(ownerId)
                      if (error != null) throw error
                      snapshots
                          ?.documents
                          .orEmpty()
                          .map { StudyLogFirestoreMapper.decode(it.id, it.data) }
                          .sortedWith(compareBy<StudyLog> { it.plannedStart }.thenBy { it.eventId })
                    },
                    error != null,
                )
              }
        }
      }

  /** Starts an interval. */
  override suspend fun startInterval(
      ownerId: String,
      target: StudyLogTarget,
      startedAt: Instant,
  ): Result<Unit> =
      execute(ownerId, target.eventId) {
        writeMutex.withLock {
          write(ownerId, target.eventId) { current ->
            StudyLogChanges.start(current, target, startedAt.truncatedTo(ChronoUnit.MICROS))
          }
        }
      }

  /** Stops the running interval. */
  override suspend fun stopInterval(
      ownerId: String,
      eventId: String,
      stoppedAt: Instant,
  ): Result<Unit> =
      execute(ownerId, eventId) {
        writeMutex.withLock {
          write(ownerId, eventId) { current ->
            StudyLogChanges.stop(current, stoppedAt.truncatedTo(ChronoUnit.MICROS))
          }
        }
      }

  /** Saves or removes a comment. */
  override suspend fun saveComment(
      ownerId: String,
      target: StudyLogTarget,
      comment: String?,
  ): Result<Unit> =
      execute(ownerId, target.eventId) {
        StudyLogChanges.validateComment(comment)
        writeMutex.withLock {
          write(ownerId, target.eventId) { current ->
            StudyLogChanges.withComment(current, target, comment)
          }
        }
      }

  /** Replaces the task snapshot. */
  override suspend fun saveTasks(
      ownerId: String,
      target: StudyLogTarget,
      tasks: List<EventTask>,
  ): Result<Unit> =
      execute(ownerId, target.eventId) {
        StudyLogChanges.validateTasks(tasks)
        writeMutex.withLock {
          write(ownerId, target.eventId) { current ->
            StudyLogChanges.withTasks(current, target, tasks)
          }
        }
      }

  /** Removes a study log. */
  override suspend fun deleteLog(ownerId: String, eventId: String): Result<Unit> =
      execute(ownerId, eventId) {
        writeMutex.withLock {
          val acknowledgement = logDocument(ownerId, eventId).delete()
          logsCollection(ownerId)
              .whereEqualTo(FieldPath.documentId(), eventId)
              .get(Source.CACHE)
              .await()
          finishLocalWrite(ownerId, acknowledgement)
        }
      }

  private fun logsCollection(ownerId: String): CollectionReference =
      firestore
          .collection(FirestorePaths.USERS)
          .document(ownerId)
          .collection(StudyLogFirestoreFields.COLLECTION)

  private fun logDocument(ownerId: String, eventId: String): DocumentReference =
      logsCollection(ownerId).document(eventId)

  private suspend fun write(
      ownerId: String,
      eventId: String,
      change: (StudyLog?) -> StudyLog?,
  ) {
    val document = logDocument(ownerId, eventId)
    val current = readLocalFirst(document)
    val updated = change(current)
    if (updated == null || updated == current) return

    val acknowledgement = document.set(StudyLogFirestoreMapper.encode(updated))
    document.get(Source.CACHE).await()
    finishLocalWrite(ownerId, acknowledgement)
  }

  /** Completes a local write and verifies ownership. */
  private fun finishLocalWrite(ownerId: String, acknowledgement: Task<Void>) {
    if (acknowledgement.isComplete && !acknowledgement.isSuccessful) {
      throw acknowledgement.exception ?: StudyLogException(StudyLogError.STORAGE_FAILURE)
    }
    checkOwner(ownerId)
  }

  private suspend fun readLocalFirst(document: DocumentReference): StudyLog? {
    val snapshot =
        try {
          document.get(Source.CACHE).await()
        } catch (_: FirebaseFirestoreException) {
          try {
            document.get().await()
          } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.UNAVAILABLE) return null
            throw error
          }
        }
    return if (snapshot.exists()) StudyLogFirestoreMapper.decode(document.id, snapshot.data)
    else null
  }

  private fun checkOwner(ownerId: String) {
    if (auth.currentUser?.uid != ownerId) {
      throw StudyLogException(StudyLogError.PERMISSION_DENIED)
    }
  }

  private suspend fun <T> execute(
      ownerId: String,
      eventId: String,
      block: suspend () -> T,
  ): Result<T> =
      try {
        StudyLogChanges.requireValidIds(ownerId, eventId)
        checkOwner(ownerId)
        Result.success(block())
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(domainError(e))
      }

  private fun <T> observe(
      ownerId: String,
      subscribe: ((Result<T>, Boolean) -> Unit) -> ListenerRegistration,
  ): Flow<Result<T>> = callbackFlow {
    var registration: ListenerRegistration? = null
    val authListener = FirebaseAuth.AuthStateListener {
      if (it.currentUser?.uid != ownerId) {
        trySend(Result.failure(StudyLogException(StudyLogError.PERMISSION_DENIED)))
        close()
      }
    }
    try {
      checkOwner(ownerId)
      registration = subscribe { result, terminal ->
        trySend(result)
        if (terminal) close()
      }
      auth.addAuthStateListener(authListener)
    } catch (e: Exception) {
      trySend(Result.failure(domainError(e)))
      close()
    }
    awaitClose {
      registration?.remove()
      auth.removeAuthStateListener(authListener)
    }
  }
      .distinctUntilChanged()

  private fun <T> capture(block: () -> T): Result<T> =
      try {
        Result.success(block())
      } catch (e: Exception) {
        Result.failure(domainError(e))
      }

  private fun domainError(e: Exception): StudyLogException =
      when (e) {
        is StudyLogException -> e
        is FirebaseFirestoreException ->
            StudyLogException(
                when (e.code) {
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
                  FirebaseFirestoreException.Code.UNAUTHENTICATED -> StudyLogError.PERMISSION_DENIED
                  else -> StudyLogError.STORAGE_FAILURE
                },
                e,
            )
        is IllegalArgumentException -> StudyLogException(StudyLogError.INVALID_ARGUMENT, e)
        else -> StudyLogException(StudyLogError.UNKNOWN, e)
      }
}
