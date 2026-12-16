// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Gemini 3.6 Flash
package com.android.sample.model.subject

import com.android.sample.model.FirestorePaths
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/**
 * Firestore implementation of [TrackedSubjectRepository].
 *
 * Stores decisions, and the priority of each tracked subject, under
 * `users/{ownerId}/meta/trackedSubjects`. Local-first writes complete when stored in the local
 * cache, without waiting for server confirmation.
 */
class TrackedSubjectRepositoryFirestore(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : TrackedSubjectRepository {

  override fun observeDecisions(ownerId: String): Flow<Result<SubjectDecisions>> =
      observe(ownerId) { emit ->
        trackedSubjectsDoc(ownerId).addSnapshotListener { snapshot, error ->
          emit(
              capture {
                checkOwner(ownerId)
                if (error != null) throw error
                TrackedSubjectFirestoreMapper.decode(snapshot?.data)
              },
              error != null,
          )
        }
      }

  override suspend fun saveDecisions(
      ownerId: String,
      decisions: Map<String, Boolean>,
  ): Result<Unit> = execute {
    validateOwner(ownerId)
    if (decisions.isEmpty()) return@execute

    val seenKeys = mutableSetOf<String>()
    for (spelling in decisions.keys) {
      requireArgument(spelling.isNotBlank())
      val key = SubjectKey.of(spelling)
      requireArgument(seenKeys.add(key))
    }

    val encoded = TrackedSubjectFirestoreMapper.encode(decisions)
    val docRef = trackedSubjectsDoc(ownerId)
    awaitLocalWrite(ownerId, docRef.set(encoded, SetOptions.merge()))
  }

  override suspend fun savePriority(
      ownerId: String,
      subject: String,
      priority: Int,
  ): Result<Unit> = execute {
    validateOwner(ownerId)
    requireArgument(subject.isNotBlank())
    // Checked before any read or write, so an invalid level leaves storage untouched.
    requireArgument(priority in SubjectPriority.RANGE)

    val docRef = trackedSubjectsDoc(ownerId)
    val decisions = TrackedSubjectFirestoreMapper.decode(readLocalFirst(docRef).data)
    // Untracked and never-decided subjects have no priority; nothing is written for them.
    requireArgument(decisions.isTracked(subject))

    val encoded = TrackedSubjectFirestoreMapper.encodePriority(subject, SubjectPriority(priority))
    awaitLocalWrite(ownerId, docRef.set(encoded, SetOptions.merge()))
  }

  override suspend fun deleteSubjects(
      ownerId: String,
      subjects: Collection<String>,
  ): Result<Unit> = execute {
    validateOwner(ownerId)
    requireArgument(subjects.all { it.isNotBlank() })
    if (subjects.isEmpty()) return@execute

    val docRef = trackedSubjectsDoc(ownerId)
    val decisions = TrackedSubjectFirestoreMapper.decode(readLocalFirst(docRef).data)
    // Only stored subjects are removed, so deleting unknown ones never creates the document.
    val stored = subjects.filter { decisions.isDecided(it) }
    if (stored.isEmpty()) return@execute

    val encoded = TrackedSubjectFirestoreMapper.encodeDeletion(stored)
    awaitLocalWrite(ownerId, docRef.set(encoded, SetOptions.merge()))
  }

  /**
   * Reads the tracked subjects document, preferring the local cache so the read also works offline.
   *
   * Falls back to the default source when the cache has no copy of the document yet.
   */
  private suspend fun readLocalFirst(docRef: DocumentReference): DocumentSnapshot =
      try {
        docRef.get(Source.CACHE).await()
      } catch (e: FirebaseFirestoreException) {
        docRef.get().await()
      }

  /**
   * Waits until a merging write is stored in the local cache, without waiting for the server.
   *
   * @throws Exception the write's own failure if it was already rejected, or
   *   [TrackedSubjectError.PERMISSION_DENIED] if the signed-in user changed meanwhile.
   */
  private suspend fun awaitLocalWrite(ownerId: String, acknowledgement: Task<Void>) {
    metaCollection(ownerId)
        .whereEqualTo(FieldPath.documentId(), TrackedSubjectFirestoreMapper.DOCUMENT)
        .get(Source.CACHE)
        .await()

    if (acknowledgement.isComplete && !acknowledgement.isSuccessful) {
      throw acknowledgement.exception
          ?: TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE)
    }
    checkOwner(ownerId)
  }

  private fun trackedSubjectsDoc(ownerId: String) =
      metaCollection(ownerId).document(TrackedSubjectFirestoreMapper.DOCUMENT)

  private fun metaCollection(ownerId: String) =
      firestore.collection(FirestorePaths.USERS).document(ownerId).collection(FirestorePaths.META)

  private fun validateOwner(ownerId: String) {
    requireArgument(ownerId.isNotBlank() && '/' !in ownerId)
    checkOwner(ownerId)
  }

  private fun checkOwner(ownerId: String) {
    if (auth.currentUser?.uid != ownerId) {
      throw TrackedSubjectException(TrackedSubjectError.PERMISSION_DENIED)
    }
  }

  private fun requireArgument(condition: Boolean) {
    if (!condition) throw TrackedSubjectException(TrackedSubjectError.INVALID_ARGUMENT)
  }

  private fun <T> observe(
      ownerId: String,
      subscribe: ((Result<T>, Boolean) -> Unit) -> ListenerRegistration,
  ): Flow<Result<T>> = callbackFlow {
    var registration: ListenerRegistration? = null
    val authListener = FirebaseAuth.AuthStateListener {
      if (it.currentUser?.uid != ownerId) {
        trySend(Result.failure(TrackedSubjectException(TrackedSubjectError.PERMISSION_DENIED)))
        close()
      }
    }
    try {
      validateOwner(ownerId)
      registration = subscribe { result, terminal ->
        trySend(result)
        if (terminal) close()
      }
      auth.addAuthStateListener(authListener)
    } catch (e: CancellationException) {
      throw e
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
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(domainError(e))
      }

  private suspend fun <T> execute(block: suspend () -> T): Result<T> =
      try {
        Result.success(block())
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(domainError(e))
      }

  private fun domainError(e: Exception): TrackedSubjectException =
      when (e) {
        is TrackedSubjectException -> e
        is FirebaseFirestoreException ->
            TrackedSubjectException(
                when (e.code) {
                  FirebaseFirestoreException.Code.PERMISSION_DENIED,
                  FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                      TrackedSubjectError.PERMISSION_DENIED
                  else -> TrackedSubjectError.STORAGE_FAILURE
                },
                e,
            )
        is IllegalArgumentException ->
            TrackedSubjectException(TrackedSubjectError.INVALID_ARGUMENT, e)
        else -> TrackedSubjectException(TrackedSubjectError.UNKNOWN, e)
      }
}
