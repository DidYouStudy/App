// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.model.preferences

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.never
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesRepositoryFirestoreTest {

  private lateinit var firestore: FirebaseFirestore
  private lateinit var collection: CollectionReference
  private lateinit var documentReference: DocumentReference
  private lateinit var cacheQuery: Query
  private lateinit var repository: PreferencesRepositoryFirestore
  // Virtual time, so nothing really waits. Differs from the default to show the parameter is used.
  private val serverReadTimeout = 2.seconds

  @Before
  fun setUp() {
    firestore = mock(FirebaseFirestore::class.java)
    collection = mock(CollectionReference::class.java)
    documentReference = mock(DocumentReference::class.java)
    cacheQuery = mock(Query::class.java)

    `when`(firestore.collection("preferences")).thenReturn(collection)
    `when`(collection.document(any())).thenReturn(documentReference)
    // The save barrier selects the user's document by ID, like EventsRepositoryFirestore.
    `when`(collection.whereEqualTo(FieldPath.documentId(), "user123")).thenReturn(cacheQuery)

    repository = PreferencesRepositoryFirestore(firestore, serverReadTimeout)
  }

  @Test
  fun getPreferences_returnsUserPreferences_whenDocumentExists() = runTest {
    val documentSnapshot = mock(DocumentSnapshot::class.java)
    val expectedPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 60)

    `when`(documentSnapshot.exists()).thenReturn(true)
    `when`(documentSnapshot.toObject(UserPreferences::class.java)).thenReturn(expectedPrefs)
    `when`(documentReference.get()).thenReturn(Tasks.forResult(documentSnapshot))

    val result = repository.getPreferences("user123")

    assertTrue(result.isSuccess)
    assertEquals(expectedPrefs, result.getOrNull())
  }

  @Test
  fun getPreferences_returnsNull_whenDocumentDoesNotExist() = runTest {
    val documentSnapshot = mock(DocumentSnapshot::class.java)

    `when`(documentSnapshot.exists()).thenReturn(false)
    `when`(documentReference.get()).thenReturn(Tasks.forResult(documentSnapshot))

    val result = repository.getPreferences("user123")

    assertTrue(result.isSuccess)
    assertNull(result.getOrNull())
  }

  /** An unreachable server (offline) falls back to the cached document. */
  @Test
  fun getPreferences_fallsBackToCache_whenUnavailable() = runTest {
    val documentSnapshot = mock(DocumentSnapshot::class.java)
    val expectedPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 45)
    val offline = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)

    `when`(documentSnapshot.exists()).thenReturn(true)
    `when`(documentSnapshot.toObject(UserPreferences::class.java)).thenReturn(expectedPrefs)
    `when`(documentReference.get()).thenReturn(Tasks.forException(offline))
    `when`(documentReference.get(Source.CACHE)).thenReturn(Tasks.forResult(documentSnapshot))

    val result = repository.getPreferences("user123")

    assertTrue(result.isSuccess)
    assertEquals(expectedPrefs, result.getOrNull())
  }

  /** A server that does not answer in time is not waited for: the cached document is returned. */
  @Test
  fun getPreferences_returnsCachedCopy_whenServerIsSlow() = runTest {
    val documentSnapshot = mock(DocumentSnapshot::class.java)
    val cachedPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 45)
    val server = TaskCompletionSource<DocumentSnapshot>()

    `when`(documentSnapshot.exists()).thenReturn(true)
    `when`(documentSnapshot.toObject(UserPreferences::class.java)).thenReturn(cachedPrefs)
    `when`(documentReference.get()).thenReturn(server.task)
    `when`(documentReference.get(Source.CACHE)).thenReturn(Tasks.forResult(documentSnapshot))

    val result = repository.getPreferences("user123")

    assertEquals(cachedPrefs, result.getOrNull())
    // The test's virtual clock shows that exactly the time limit passed.
    assertEquals(serverReadTimeout.inWholeMilliseconds, currentTime)
    assertFalse(server.task.isComplete)
  }

  /** With nothing cached, a slow server is still waited for instead of failing the read. */
  @Test
  fun getPreferences_keepsWaitingForSlowServer_whenNothingIsCached() = runTest {
    val documentSnapshot = mock(DocumentSnapshot::class.java)
    val serverPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 60)
    val server = TaskCompletionSource<DocumentSnapshot>()

    `when`(documentSnapshot.exists()).thenReturn(true)
    `when`(documentSnapshot.toObject(UserPreferences::class.java)).thenReturn(serverPrefs)
    `when`(documentReference.get()).thenReturn(server.task)
    `when`(documentReference.get(Source.CACHE))
        .thenReturn(Tasks.forException(RuntimeException("Cache miss")))

    val read = async { repository.getPreferences("user123") }
    advanceTimeBy(5_000L)
    runCurrent()
    // Well past the time limit, the read is still waiting.
    assertFalse(read.isCompleted)

    server.setResult(documentSnapshot)

    assertEquals(serverPrefs, read.await().getOrNull())
  }

  /** A server that answers within the time limit wins over a different cached copy. */
  @Test
  fun getPreferences_returnsServerCopy_whenServerAnswersInTime() = runTest {
    val serverSnapshot = mock(DocumentSnapshot::class.java)
    val cachedSnapshot = mock(DocumentSnapshot::class.java)
    val serverPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 60)
    val cachedPrefs = UserPreferences(userId = "user123", sessionLengthMinutes = 45)
    val server = TaskCompletionSource<DocumentSnapshot>()

    `when`(serverSnapshot.exists()).thenReturn(true)
    `when`(serverSnapshot.toObject(UserPreferences::class.java)).thenReturn(serverPrefs)
    `when`(cachedSnapshot.exists()).thenReturn(true)
    `when`(cachedSnapshot.toObject(UserPreferences::class.java)).thenReturn(cachedPrefs)
    `when`(documentReference.get()).thenReturn(server.task)
    `when`(documentReference.get(Source.CACHE)).thenReturn(Tasks.forResult(cachedSnapshot))

    val read = async { repository.getPreferences("user123") }
    advanceTimeBy(500L)
    runCurrent()
    // Within the time limit, the cached copy is not returned early.
    assertFalse(read.isCompleted)

    server.setResult(serverSnapshot)

    assertEquals(serverPrefs, read.await().getOrNull())
  }

  /** With nothing cached, an error from a slow server is returned unchanged. */
  @Test
  fun getPreferences_returnsServerError_whenSlowServerFailsAndNothingIsCached() = runTest {
    val offline = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
    val server = TaskCompletionSource<DocumentSnapshot>()

    `when`(documentReference.get()).thenReturn(server.task)
    `when`(documentReference.get(Source.CACHE))
        .thenReturn(Tasks.forException(RuntimeException("Cache miss")))

    val read = async { repository.getPreferences("user123") }
    advanceTimeBy(5_000L)
    runCurrent()
    // Well past the time limit, the read is still waiting.
    assertFalse(read.isCompleted)

    server.setException(offline)

    val result = read.await()
    assertTrue(result.isFailure)
    assertSame(offline, result.exceptionOrNull())
  }

  /** A permission error is returned as a failure instead of being hidden by cached data. */
  @Test
  fun getPreferences_doesNotFallBack_onPermissionDenied() = runTest {
    val denied =
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    `when`(documentReference.get()).thenReturn(Tasks.forException(denied))

    val result = repository.getPreferences("user123")

    assertTrue(result.isFailure)
    assertSame(denied, result.exceptionOrNull())
    verify(documentReference, never()).get(Source.CACHE)
  }

  /** When offline and nothing is cached, the original server error is returned. */
  @Test
  fun getPreferences_returnsServerError_whenCacheAlsoFails() = runTest {
    val offline = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
    `when`(documentReference.get()).thenReturn(Tasks.forException(offline))
    `when`(documentReference.get(Source.CACHE))
        .thenReturn(Tasks.forException(RuntimeException("Cache miss")))

    val result = repository.getPreferences("user123")

    assertTrue(result.isFailure)
    assertSame(offline, result.exceptionOrNull())
  }

  /**
   * Cancellation during the cache fallback propagates instead of becoming the server error. It
   * checks the exact instance thrown and that the cache was actually read, so it can only pass if
   * the cancellation came through the cache branch.
   */
  @Test
  fun getPreferences_rethrowsCancellationException_duringCacheFallback() = runTest {
    val offline = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
    val cancellation = CancellationException("Job cancelled")
    `when`(documentReference.get()).thenReturn(Tasks.forException(offline))
    `when`(documentReference.get(Source.CACHE)).thenReturn(Tasks.forException(cancellation))

    val thrown = runCatching { repository.getPreferences("user123") }.exceptionOrNull()

    assertSame(cancellation, thrown)
    verify(documentReference).get(Source.CACHE)
  }

  @Test
  fun getPreferences_returnsFailure_onFirestoreError() = runTest {
    val exception = RuntimeException("Firestore error")
    `when`(documentReference.get()).thenReturn(Tasks.forException(exception))

    val result = repository.getPreferences("user123")

    assertTrue(result.isFailure)
    assertEquals("Firestore error", result.exceptionOrNull()?.message)
  }

  @Test(expected = CancellationException::class)
  fun getPreferences_rethrowsCancellationException() = runTest {
    val exception = CancellationException("Job cancelled")
    `when`(documentReference.get()).thenReturn(Tasks.forException(exception))

    repository.getPreferences("user123")
  }

  @Test
  fun getPreferences_returnsFailure_whenUserIdIsBlank() = runTest {
    val result = repository.getPreferences("   ")

    assertTrue(result.isFailure)
    assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    assertEquals("User ID must not be blank", result.exceptionOrNull()?.message)
  }

  /** A completed server acknowledgement and a cache barrier yield a successful save. */
  @Test
  fun savePreferences_succeeds_whenUserIdIsNotBlank() = runTest {
    val prefs = UserPreferences(userId = "user123", sessionLengthMinutes = 45)
    `when`(documentReference.set(prefs)).thenReturn(Tasks.forResult(null))
    `when`(cacheQuery.get(Source.CACHE))
        .thenReturn(Tasks.forResult(mock(QuerySnapshot::class.java)))

    val result = repository.savePreferences(prefs)

    assertTrue(result.isSuccess)
    verify(collection).document("user123")
    verify(documentReference).set(prefs)
  }

  /**
   * A pending server acknowledgement (as when offline) does not block the save: it finishes once
   * the cache barrier does, and `set()` is queued before the barrier read.
   */
  @Test
  fun savePreferences_waitsForLocalCacheOnly() = runTest {
    val prefs = UserPreferences(userId = "user123", sessionLengthMinutes = 45)
    val server = TaskCompletionSource<Void>()
    val cache = TaskCompletionSource<QuerySnapshot>()
    `when`(documentReference.set(prefs)).thenReturn(server.task)
    `when`(cacheQuery.get(Source.CACHE)).thenReturn(cache.task)

    val save = async { repository.savePreferences(prefs) }
    runCurrent()
    // Still waiting for the local cache barrier, not for the server.
    assertFalse(save.isCompleted)

    cache.setResult(mock(QuerySnapshot::class.java))
    runCurrent()

    assertTrue(save.await().isSuccess)
    // The server never acknowledged, yet the save completed.
    assertFalse(server.task.isComplete)
    inOrder(documentReference, cacheQuery) {
      verify(documentReference).set(prefs)
      verify(cacheQuery).get(Source.CACHE)
    }
  }

  /** A write the server already rejected is reported after the cache barrier, not as success. */
  @Test
  fun savePreferences_reportsFailedAcknowledgementAfterCacheBarrier() = runTest {
    val prefs = UserPreferences(userId = "user123")
    val server = TaskCompletionSource<Void>()
    val cache = TaskCompletionSource<QuerySnapshot>()
    val rejection =
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    `when`(documentReference.set(prefs)).thenReturn(server.task)
    `when`(cacheQuery.get(Source.CACHE)).thenReturn(cache.task)

    val save = async { repository.savePreferences(prefs) }
    runCurrent()
    server.setException(rejection)
    runCurrent()
    // The failure is only reported once the barrier has run.
    assertFalse(save.isCompleted)

    cache.setResult(mock(QuerySnapshot::class.java))
    runCurrent()

    val result = save.await()
    assertTrue(result.isFailure)
    assertSame(rejection, result.exceptionOrNull())
  }

  /** A failing cache barrier read is returned as a failure. */
  @Test
  fun savePreferences_returnsFailure_whenCacheBarrierFails() = runTest {
    val prefs = UserPreferences(userId = "user123")
    val exception = RuntimeException("Cache failed")
    `when`(documentReference.set(prefs)).thenReturn(TaskCompletionSource<Void>().task)
    `when`(cacheQuery.get(Source.CACHE)).thenReturn(Tasks.forException(exception))

    val result = repository.savePreferences(prefs)

    assertTrue(result.isFailure)
    assertSame(exception, result.exceptionOrNull())
  }

  @Test
  fun savePreferences_returnsFailure_whenUserIdIsBlank() = runTest {
    val prefs = UserPreferences(userId = "   ")

    val result = repository.savePreferences(prefs)

    assertTrue(result.isFailure)
    assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    assertEquals("User ID must not be blank", result.exceptionOrNull()?.message)
  }

  /** An acknowledgement that has already failed is returned as the failure's cause. */
  @Test
  fun savePreferences_returnsFailure_onFailedAcknowledgement() = runTest {
    val prefs = UserPreferences(userId = "user123")
    val exception = RuntimeException("Write failed")
    `when`(documentReference.set(prefs)).thenReturn(Tasks.forException(exception))
    `when`(cacheQuery.get(Source.CACHE))
        .thenReturn(Tasks.forResult(mock(QuerySnapshot::class.java)))

    val result = repository.savePreferences(prefs)

    assertTrue(result.isFailure)
    assertEquals("Write failed", result.exceptionOrNull()?.message)
  }

  /** Cancellation from the barrier read propagates instead of becoming a failure result. */
  @Test(expected = CancellationException::class)
  fun savePreferences_rethrowsCancellationException() = runTest {
    val prefs = UserPreferences(userId = "user123")
    val exception = CancellationException("Job cancelled")
    `when`(documentReference.set(prefs)).thenReturn(TaskCompletionSource<Void>().task)
    `when`(cacheQuery.get(Source.CACHE)).thenReturn(Tasks.forException(exception))

    repository.savePreferences(prefs)
  }
}
