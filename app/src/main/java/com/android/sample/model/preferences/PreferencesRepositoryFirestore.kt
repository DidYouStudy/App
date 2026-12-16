// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.model.preferences

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Firestore implementation of [PreferencesRepository].
 *
 * Stores and retrieves preferences under the `preferences` collection in Cloud Firestore.
 *
 * @param firestore The [FirebaseFirestore] instance used for database operations.
 * @param serverReadTimeout How long a read waits for the server before settling for the cached
 *   copy.
 */
class PreferencesRepositoryFirestore(
    private val firestore: FirebaseFirestore,
    private val serverReadTimeout: Duration = 1.seconds,
) : PreferencesRepository {

  private val collection = firestore.collection(COLLECTION)

  /**
   * Fetches the preferences for a given user from Firestore.
   *
   * Tries to fetch from Firestore first and falls back to local cache ([Source.CACHE]) when the
   * server is unreachable ([FirebaseFirestoreException.Code.UNAVAILABLE], e.g. offline) or slow to
   * answer. Other errors, such as `PERMISSION_DENIED`, are returned as failures so stale cached
   * data does not hide them, unless they arrive after the cached data was already returned.
   *
   * @param userId The ID of the user whose preferences are requested. Must not be blank.
   * @return A [Result] containing [UserPreferences] if found, `null` if the document does not
   *   exist, or a [Result.failure] if an error occurs.
   * @throws CancellationException if the coroutine is cancelled during execution.
   */
  override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
      try {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val documentSnapshot = getWithCacheFallback(collection.document(userId))
        if (documentSnapshot.exists()) {
          Result.success(documentSnapshot.toObject(UserPreferences::class.java))
        } else {
          Result.success(null)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }

  /**
   * Reads [doc] from the server, using the local cache if the server is unreachable or has not
   * answered within [serverReadTimeout]. A slow read with nothing cached keeps waiting for the
   * server.
   *
   * @param doc The preferences document to read.
   * @return The server snapshot, or the cached snapshot when the server is slow or its read fails
   *   with [FirebaseFirestoreException.Code.UNAVAILABLE].
   * @throws Exception the original server error if it is not `UNAVAILABLE`, or if nothing is cached
   *   either (the cache error is discarded so callers see the real cause).
   * @throws CancellationException if the coroutine is cancelled during execution.
   */
  private suspend fun getWithCacheFallback(doc: DocumentReference): DocumentSnapshot {
    // Kept as a Task, so that it can be awaited again after the time limit.
    val serverRead = doc.get()
    return try {
      withTimeoutOrNull(serverReadTimeout) { serverRead.await() }
          ?: getCached(doc)
          ?: serverRead.await()
    } catch (e: FirebaseFirestoreException) {
      // Among errors, only an unreachable server justifies serving cached data. Catching just
      // Firestore errors lets cancellation and any other exception propagate untouched.
      if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
      getCached(doc) ?: throw e
    }
  }

  /**
   * Reads [doc] from the local cache.
   *
   * @param doc The preferences document to read.
   * @return The cached snapshot, or `null` if it cannot be read, for example because the document
   *   was never cached.
   * @throws CancellationException if the coroutine is cancelled during execution.
   */
  private suspend fun getCached(doc: DocumentReference): DocumentSnapshot? =
      try {
        doc.get(Source.CACHE).await()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        null
      }

  /**
   * Saves the provided user preferences, local-first.
   *
   * Success means the write is stored in the local Firestore cache and queued for sync; it does not
   * wait for the server, so it also completes while offline. A server-side rejection of the queued
   * write is not reported here (the same contract as the events repository).
   *
   * @param preferences The [UserPreferences] instance to persist. [UserPreferences.userId] must not
   *   be blank.
   * @return A [Result] containing [Unit] on success or [Result.failure] on error.
   * @throws CancellationException if the coroutine is canceled during execution.
   */
  override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
      try {
        require(preferences.userId.isNotBlank()) { "User ID must not be blank" }
        commitLocally(preferences)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }

  /**
   * Queues the write and returns once it has been applied to the local cache.
   *
   * A cache-only query queued right after `set()` acts as a local-write barrier on Firestore's
   * serial worker queue: it completes after the write is applied locally, without waiting for the
   * server. A query (rather than a document read) is used so a missing document yields an empty
   * snapshot instead of throwing. Cancelling the caller does not undo an already queued write.
   *
   * @param preferences The preferences to write; [UserPreferences.userId] is the document ID.
   * @throws Exception the acknowledgement's exception if the write has already failed, or the
   *   barrier's exception if the cache read fails.
   */
  private suspend fun commitLocally(preferences: UserPreferences) {
    val id = preferences.userId
    // Not awaited: the Task completes already once the server acknowledges the write.
    val acknowledgement = collection.document(id).set(preferences)
    collection.whereEqualTo(FieldPath.documentId(), id).get(Source.CACHE).await()
    // The write may already have been rejected by now; surface that instead of reporting success.
    if (acknowledgement.isComplete && !acknowledgement.isSuccessful) {
      throw acknowledgement.exception ?: IllegalStateException("Failed to save preferences")
    }
  }

  private companion object {
    /** Preferences collection; must match `firestore.rules`. */
    const val COLLECTION = "preferences"
  }
}
