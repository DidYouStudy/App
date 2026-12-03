// Co-authored-by: Copilot
// Co-authored-by: Codex AI Agent
// Co-authored-by: Claude Code
package com.android.sample.model.profile

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.`when`
import org.mockito.kotlin.verify

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRepositoryFirestoreTest {
  private lateinit var firestore: FirebaseFirestore
  private lateinit var collection: CollectionReference
  private lateinit var document: DocumentReference
  private lateinit var usernames: CollectionReference
  private lateinit var repository: ProfileRepositoryFirestore

  @Before
  fun setUp() {
    firestore = mock(FirebaseFirestore::class.java)
    collection = mock(CollectionReference::class.java)
    document = mock(DocumentReference::class.java)
    `when`(firestore.collection("profiles")).thenReturn(collection)
    `when`(collection.document(any())).thenReturn(document)
    usernames = mock(CollectionReference::class.java)
    `when`(firestore.collection("usernames")).thenReturn(usernames)
    `when`(usernames.document(any())).thenReturn(mock(DocumentReference::class.java))
    repository = ProfileRepositoryFirestore(firestore)
  }

  // Returns the stored profile when the requested document exists.
  @Test
  fun getProfile_returnsProfile_whenDocumentExists() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    val expected = UserProfile("user123")
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(expected)
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    val result = repository.getProfile("user123")

    assertTrue(result.isSuccess)
    assertEquals(expected, result.getOrNull())
    verify(collection).document("user123")
  }

  // Returns null when the requested profile document does not exist.
  @Test
  fun getProfile_returnsNull_whenDocumentDoesNotExist() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(false)
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    val result = repository.getProfile("user123")

    assertTrue(result.isSuccess)
    assertNull(result.getOrNull())
    verify(collection).document("user123")
  }

  // Rejects a blank user ID without accessing Firestore.
  @Test
  fun getProfile_returnsInvalidUserIdFailure_whenUserIdIsBlank() = runTest {
    val result = repository.getProfile("   ")

    assertProfileError(result, ProfileError.INVALID_USER_ID)
    verify(collection, never()).document(any())
  }

  // Maps an unexpected synchronous read failure to the unknown profile error.
  @Test
  fun getProfile_returnsUnknownFailure_whenFirestoreCallThrowsUnexpectedException() = runTest {
    val exception = IllegalStateException("Read failed")
    `when`(document.get()).thenThrow(exception)

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.UNKNOWN)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  // Maps a failed Firestore read task to the Firestore profile error.
  @Test
  fun getProfile_returnsFirestoreFailure_whenFirestoreTaskFails() = runTest {
    val exception = firestoreException("Read failed")
    `when`(document.get()).thenReturn(Tasks.forException(exception))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.FIRESTORE_FAILURE)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  // Reports invalid profile data when an existing document cannot be deserialized.
  @Test
  fun getProfile_returnsInvalidProfileData_whenExistingDocumentCannotBeDeserialized() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(null)
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
  }

  // Reports invalid profile data when document conversion throws during a profile read.
  @Test
  fun getProfile_returnsInvalidProfileData_whenDeserializationThrows() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    val exception = IllegalStateException("Malformed profile")
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenThrow(exception)
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  // Propagates cancellation thrown synchronously during profile deserialization.
  @Test
  fun getProfile_propagatesCancellation_whenDeserializationIsCancelled() = runTest {
    val cancellation = CancellationException("Cancelled")
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenThrow(cancellation)
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    try {
      repository.getProfile("user123")
      fail("Expected cancellation to propagate")
    } catch (actual: CancellationException) {
      assertSame(cancellation, actual)
    }
  }

  // Rejects a stored profile whose UID does not match the requested document ID.
  @Test
  fun getProfile_returnsInvalidProfileData_whenStoredUidDoesNotMatchRequestedId() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(UserProfile("other-user"))
    `when`(document.get()).thenReturn(Tasks.forResult(snapshot))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
  }

  // Propagates cancellation thrown synchronously by the Firestore read call.
  @Test
  fun getProfile_propagatesSynchronousCancellationFromFirestoreCall() = runTest {
    val cancellation = CancellationException("Cancelled")
    `when`(document.get()).thenThrow(cancellation)

    try {
      repository.getProfile("user123")
      fail("Expected cancellation to propagate")
    } catch (actual: CancellationException) {
      assertSame(cancellation, actual)
    }
  }

  // Propagates coroutine cancellation while a profile read is pending.
  @Test
  fun getProfile_propagatesCancellation_whileFirestoreTaskIsPending() = runTest {
    val task = TaskCompletionSource<DocumentSnapshot>()
    `when`(document.get()).thenReturn(task.task)

    val request = async { repository.getProfile("user123") }
    runCurrent()
    request.cancelAndJoin()

    assertTrue(request.isCancelled)
  }

  // Maps a wrapped cancellation cause to the current unknown profile error.
  @Test
  fun getProfile_returnsUnknownFailure_whenReadTaskWrapsCancellation() = runTest {
    val cancellation = CancellationException("Cancelled")
    val wrapped = IllegalStateException("Firestore wrapper", cancellation)
    `when`(document.get()).thenReturn(Tasks.forException(wrapped))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.UNKNOWN)
    assertEquals(wrapped, result.exceptionOrNull()?.cause)
  }

  // Creates and returns a profile when the transaction finds no existing document.
  @Test
  fun createProfile_createsAndReturnsProfile_whenDocumentDoesNotExist() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    val transaction = mock(Transaction::class.java)
    val expected = UserProfile("user123")
    `when`(snapshot.exists()).thenReturn(false)
    `when`(transaction.get(document)).thenReturn(snapshot)
    stubTransaction(transaction)

    val result = repository.createProfile("user123")

    assertTrue(result.isSuccess)
    assertEquals(expected, result.getOrNull())
    verify(transaction).get(document)
    verify(transaction).set(document, expected)
    verify(collection).document("user123")
  }

  // Returns an existing profile without overwriting it during creation.
  @Test
  fun createProfile_preservesAndReturnsExistingProfile() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    val transaction = mock(Transaction::class.java)
    val existing = UserProfile("user123")
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(existing)
    `when`(transaction.get(document)).thenReturn(snapshot)
    stubTransaction(transaction)

    val result = repository.createProfile("user123")

    assertTrue(result.isSuccess)
    assertEquals(existing, result.getOrNull())
    verify(transaction).get(document)
    verify(transaction, never()).set(any(), any())
    verify(collection).document("user123")
  }

  // Rejects a blank user ID without accessing Firestore.
  @Test
  fun createProfile_returnsInvalidUserIdFailure_whenUserIdIsBlank() = runTest {
    val result = repository.createProfile("")

    assertProfileError(result, ProfileError.INVALID_USER_ID)
    verify(collection, never()).document(any())
  }

  // Rejects whitespace-only user IDs without accessing Firestore.
  @Test
  fun createProfile_returnsInvalidUserIdFailure_whenUserIdContainsOnlyWhitespace() = runTest {
    listOf(" ", "\t", "\n", "\r\n", " \t\n ").forEach { userId ->
      val result = repository.createProfile(userId)

      assertProfileError(result, ProfileError.INVALID_USER_ID)
    }
    verify(collection, never()).document(any())
  }

  // Maps an unexpected synchronous transaction failure to the unknown profile error.
  @Test
  fun createProfile_returnsUnknownFailure_whenTransactionFailsUnexpectedly() = runTest {
    val exception = IllegalStateException("Transaction failed")
    `when`(firestore.runTransaction<UserProfile>(any())).thenThrow(exception)

    val result = repository.createProfile("user123")

    assertProfileError(result, ProfileError.UNKNOWN)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  // Maps a failed Firestore transaction task to the Firestore profile error.
  @Test
  fun createProfile_returnsFirestoreFailure_whenTransactionTaskFails() = runTest {
    val exception = firestoreException("Transaction failed")
    `when`(firestore.runTransaction<UserProfile>(any())).thenReturn(Tasks.forException(exception))

    val result = repository.createProfile("user123")

    assertProfileError(result, ProfileError.FIRESTORE_FAILURE)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  // Reports invalid profile data without overwriting an existing malformed document.
  @Test
  fun createProfile_returnsInvalidProfileData_whenExistingDocumentCannotBeDeserialized() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    val transaction = mock(Transaction::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(null)
    `when`(transaction.get(document)).thenReturn(snapshot)
    stubTransaction(transaction)

    val result = repository.createProfile("user123")

    assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
    verify(transaction, never()).set(any(), any())
  }

  // Reports invalid profile data when existing-document conversion throws in the transaction.
  @Test
  fun createProfile_returnsInvalidProfileData_whenExistingDocumentDeserializationThrows() =
      runTest {
        val snapshot = mock(DocumentSnapshot::class.java)
        val transaction = mock(Transaction::class.java)
        val exception = IllegalStateException("Malformed profile")
        `when`(snapshot.exists()).thenReturn(true)
        `when`(snapshot.toObject(UserProfile::class.java)).thenThrow(exception)
        `when`(transaction.get(document)).thenReturn(snapshot)
        stubTransaction(transaction)

        val result = repository.createProfile("user123")

        assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
        assertEquals(exception, result.exceptionOrNull()?.cause)
        verify(transaction, never()).set(any(), any())
      }

  // Propagates cancellation thrown during existing-profile deserialization in the transaction.
  @Test
  fun createProfile_propagatesCancellation_whenExistingDeserializationIsCancelled() = runTest {
    val cancellation = CancellationException("Cancelled")
    val snapshot = mock(DocumentSnapshot::class.java)
    val transaction = mock(Transaction::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenThrow(cancellation)
    `when`(transaction.get(document)).thenReturn(snapshot)
    stubTransaction(transaction)

    try {
      repository.createProfile("user123")
      fail("Expected cancellation to propagate")
    } catch (actual: CancellationException) {
      assertSame(cancellation, actual)
    }
    verify(transaction, never()).set(any(), any())
  }

  // Rejects an existing profile whose UID does not match the requested document ID.
  @Test
  fun createProfile_returnsInvalidProfileData_whenExistingStoredUidDoesNotMatchRequestedId() =
      runTest {
        val snapshot = mock(DocumentSnapshot::class.java)
        val transaction = mock(Transaction::class.java)
        `when`(snapshot.exists()).thenReturn(true)
        `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(UserProfile("other-user"))
        `when`(transaction.get(document)).thenReturn(snapshot)
        stubTransaction(transaction)

        val result = repository.createProfile("user123")

        assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
        verify(transaction, never()).set(any(), any())
      }

  // Propagates cancellation thrown synchronously by the Firestore transaction call.
  @Test
  fun createProfile_propagatesSynchronousCancellationFromFirestoreCall() = runTest {
    val cancellation = CancellationException("Cancelled")
    `when`(firestore.runTransaction<UserProfile>(any())).thenThrow(cancellation)

    try {
      repository.createProfile("user123")
      fail("Expected cancellation to propagate")
    } catch (actual: CancellationException) {
      assertSame(cancellation, actual)
    }
  }

  // Propagates coroutine cancellation while profile creation is pending.
  @Test
  fun createProfile_propagatesCancellation_whileTransactionIsPending() = runTest {
    val task = TaskCompletionSource<UserProfile>()
    `when`(firestore.runTransaction<UserProfile>(any())).thenReturn(task.task)

    val request = async { repository.createProfile("user123") }
    runCurrent()
    request.cancelAndJoin()

    assertTrue(request.isCancelled)
  }

  // Maps a wrapped cancellation cause to the current unknown profile error.
  @Test
  fun createProfile_returnsUnknownFailure_whenTransactionTaskWrapsCancellation() = runTest {
    val cancellation = CancellationException("Cancelled")
    val wrapped = IllegalStateException("Firestore wrapper", cancellation)
    `when`(firestore.runTransaction<UserProfile>(any())).thenReturn(Tasks.forException(wrapped))

    val result = repository.createProfile("user123")

    assertProfileError(result, ProfileError.UNKNOWN)
    assertEquals(wrapped, result.exceptionOrNull()?.cause)
  }

  // Claims a first username: reserves it, updates the profile and returns the new name.
  @Test
  fun updateUsername_reservesNameAndUpdatesProfile() = runTest {
    val transaction = mock(Transaction::class.java)
    val reservation = reservationStub(transaction, "alice", takenBy = null)
    stubProfile(transaction, UserProfile("user123"))
    stubTransaction(transaction)

    val result = repository.updateUsername("user123", " Alice ")

    assertEquals(UserProfile("user123", "Alice"), result.getOrNull())
    verify(transaction).set(reservation, mapOf("uid" to "user123"))
    verify(transaction).update(document, "username", "Alice")
    verify(transaction, never()).delete(any())
  }

  // Rejects a name reserved by another user and writes nothing.
  @Test
  fun updateUsername_returnsTaken_whenReservedByAnotherUser() = runTest {
    val transaction = mock(Transaction::class.java)
    reservationStub(transaction, "alice", takenBy = "someone-else")
    stubProfile(transaction, UserProfile("user123"))
    stubTransaction(transaction)

    val result = repository.updateUsername("user123", "Alice")

    assertProfileError(result, ProfileError.USERNAME_TAKEN)
    verify(transaction, never()).set(any(), any())
    verify(transaction, never()).update(any(), any<String>(), any())
  }

  // Renaming releases the previous reservation in the same transaction.
  @Test
  fun updateUsername_releasesPreviousReservation_whenRenaming() = runTest {
    val transaction = mock(Transaction::class.java)
    reservationStub(transaction, "bob", takenBy = null)
    val old = reservationRef("alice")
    stubProfile(transaction, UserProfile("user123", "Alice"))
    stubTransaction(transaction)

    val result = repository.updateUsername("user123", "Bob")

    assertEquals("Bob", result.getOrNull()?.username)
    verify(transaction).delete(old)
  }

  // Choosing the owned name again (only the letter case differs) keeps the reservation.
  @Test
  fun updateUsername_keepsReservation_whenOnlyCaseChanges() = runTest {
    val transaction = mock(Transaction::class.java)
    reservationStub(transaction, "alice", takenBy = "user123")
    stubProfile(transaction, UserProfile("user123", "alice"))
    stubTransaction(transaction)

    val result = repository.updateUsername("user123", "ALICE")

    assertEquals("ALICE", result.getOrNull()?.username)
    verify(transaction, never()).delete(any())
    verify(transaction, never()).set(any(), any())
    verify(transaction).update(document, "username", "ALICE")
  }

  // Fails when the profile document does not exist.
  @Test
  fun updateUsername_returnsInvalidProfileData_whenProfileIsMissing() = runTest {
    val transaction = mock(Transaction::class.java)
    reservationStub(transaction, "alice", takenBy = null)
    val missing = mock(DocumentSnapshot::class.java)
    `when`(missing.exists()).thenReturn(false)
    `when`(transaction.get(document)).thenReturn(missing)
    stubTransaction(transaction)

    val result = repository.updateUsername("user123", "Alice")

    assertProfileError(result, ProfileError.INVALID_PROFILE_DATA)
  }

  // Rejects blank user IDs and malformed names before touching Firestore.
  @Test
  fun updateUsername_rejectsInvalidInput_withoutAccessingFirestore() = runTest {
    assertProfileError(repository.updateUsername(" ", "Alice"), ProfileError.INVALID_USER_ID)
    for (bad in listOf("", "ab", "a".repeat(21), "has space", "bad/name", "_start")) {
      assertProfileError(repository.updateUsername("user123", bad), ProfileError.INVALID_USERNAME)
    }
    verify(firestore, never()).runTransaction<UserProfile>(any())
  }

  // Maps a failed transaction to a Firestore failure.
  @Test
  fun updateUsername_returnsFirestoreFailure_whenTransactionTaskFails() = runTest {
    `when`(firestore.runTransaction<UserProfile>(any()))
        .thenReturn(Tasks.forException(firestoreException("denied")))

    val result = repository.updateUsername("user123", "Alice")

    assertProfileError(result, ProfileError.FIRESTORE_FAILURE)
  }

  // Maps an unexpected exception to the unknown category.
  @Test
  fun updateUsername_returnsUnknownFailure_whenTransactionFailsUnexpectedly() = runTest {
    `when`(firestore.runTransaction<UserProfile>(any()))
        .thenReturn(Tasks.forException(IllegalStateException("boom")))

    assertProfileError(repository.updateUsername("user123", "Alice"), ProfileError.UNKNOWN)
  }

  // Propagates cancellation instead of returning a failed result.
  @Test
  fun updateUsername_propagatesCancellation() = runTest {
    `when`(firestore.runTransaction<UserProfile>(any()))
        .thenThrow(CancellationException("cancelled"))

    try {
      repository.updateUsername("user123", "Alice")
      fail("Expected cancellation")
    } catch (expected: CancellationException) {
      assertEquals("cancelled", expected.message)
    }
  }

  private fun unavailable() =
      FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)

  private fun existingSnapshot(profile: UserProfile): DocumentSnapshot {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(profile)
    return snapshot
  }

  // Offline read: the server is unreachable, so the cached profile is returned.
  @Test
  fun getProfile_returnsCachedProfile_whenServerIsUnavailable() = runTest {
    val cached = UserProfile("user123", username = "alice")
    val cachedSnapshot = existingSnapshot(cached)
    `when`(document.get()).thenReturn(Tasks.forException(unavailable()))
    `when`(document.get(Source.CACHE)).thenReturn(Tasks.forResult(cachedSnapshot))

    val result = repository.getProfile("user123")

    assertEquals(cached, result.getOrNull())
  }

  // The cache is not consulted when the server answers.
  @Test
  fun getProfile_doesNotReadCache_whenServerAnswers() = runTest {
    val server = UserProfile("user123", username = "fresh")
    val serverSnapshot = existingSnapshot(server)
    `when`(document.get()).thenReturn(Tasks.forResult(serverSnapshot))

    val result = repository.getProfile("user123")

    assertEquals(server, result.getOrNull())
    verify(document, never()).get(Source.CACHE)
  }

  // Other server errors are not hidden by stale cached data.
  @Test
  fun getProfile_returnsFailure_whenServerFailsWithOtherCode_withoutReadingCache() = runTest {
    `when`(document.get()).thenReturn(Tasks.forException(firestoreException("denied")))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.FIRESTORE_FAILURE)
    verify(document, never()).get(Source.CACHE)
  }

  // Offline with nothing cached: the failure reports the real cause (offline), not the cache miss.
  @Test
  fun getProfile_returnsOfflineFailure_whenServerUnavailableAndNothingCached() = runTest {
    val server = unavailable()
    `when`(document.get()).thenReturn(Tasks.forException(server))
    `when`(document.get(Source.CACHE)).thenReturn(Tasks.forException(unavailable()))

    val result = repository.getProfile("user123")

    assertProfileError(result, ProfileError.OFFLINE)
    assertSame(server, result.exceptionOrNull()?.cause)
  }

  // Cancellation while reading the cache is propagated, not turned into a failure.
  @Test
  fun getProfile_propagatesCancellation_whenCacheReadIsCancelled() = runTest {
    `when`(document.get()).thenReturn(Tasks.forException(unavailable()))
    `when`(document.get(Source.CACHE)).thenReturn(Tasks.forCanceled())

    try {
      repository.getProfile("user123")
      fail("Expected cancellation")
    } catch (expected: CancellationException) {
      // Expected.
    }
  }

  // Losing the connection during the save transaction is reported as OFFLINE.
  @Test
  fun updateUsername_returnsOffline_whenTransactionIsUnavailable() = runTest {
    `when`(firestore.runTransaction<UserProfile>(any()))
        .thenReturn(Tasks.forException(unavailable()))

    assertProfileError(repository.updateUsername("user123", "Alice"), ProfileError.OFFLINE)
  }

  // A transaction that never completes is abandoned after the limit and reported as OFFLINE.
  @Test
  fun updateUsername_returnsOffline_whenTransactionExceedsTimeLimit() = runTest {
    val pending = TaskCompletionSource<UserProfile>()
    `when`(firestore.runTransaction<UserProfile>(any())).thenReturn(pending.task)
    val timed = ProfileRepositoryFirestore(firestore, updateTimeoutMillis = 5_000)

    val result = async { timed.updateUsername("user123", "Alice") }
    testScheduler.advanceTimeBy(4_999)
    runCurrent()
    assertTrue(result.isActive)
    testScheduler.advanceTimeBy(2)
    runCurrent()

    assertProfileError(result.await(), ProfileError.OFFLINE)
  }

  // A transaction that Firestore retries after we gave up must abort before writing anything.
  @Test
  fun updateUsername_abortsLateTransaction_afterTimeLimit() = runTest {
    val captured = mutableListOf<Transaction.Function<UserProfile>>()
    val pending = TaskCompletionSource<UserProfile>()
    `when`(firestore.runTransaction<UserProfile>(any())).thenAnswer { invocation ->
      captured += invocation.getArgument<Transaction.Function<UserProfile>>(0)
      pending.task
    }
    val timed = ProfileRepositoryFirestore(firestore, updateTimeoutMillis = 5_000)

    val result = async { timed.updateUsername("user123", "Alice") }
    testScheduler.advanceTimeBy(5_001)
    runCurrent()
    assertProfileError(result.await(), ProfileError.OFFLINE)

    val transaction = mock(Transaction::class.java)
    try {
      captured.single().apply(transaction)
      fail("Expected the late transaction to abort")
    } catch (expected: ProfileException) {
      assertEquals(ProfileError.OFFLINE, expected.error)
    }
    verify(transaction, never()).update(any(DocumentReference::class.java), any<String>(), any())
    verify(transaction, never()).set(any(DocumentReference::class.java), any<Any>())
  }

  // A transaction that finishes in time is unaffected by the limit.
  @Test
  fun updateUsername_succeeds_whenTransactionFinishesBeforeTimeLimit() = runTest {
    val expected = UserProfile("user123", username = "Alice")
    `when`(firestore.runTransaction<UserProfile>(any())).thenReturn(Tasks.forResult(expected))
    val timed = ProfileRepositoryFirestore(firestore, updateTimeoutMillis = 5_000)

    assertEquals(expected, timed.updateUsername("user123", "Alice").getOrNull())
  }

  // Other storage failures keep the generic Firestore category.
  @Test
  fun updateUsername_keepsFirestoreFailure_forOtherCodes() = runTest {
    `when`(firestore.runTransaction<UserProfile>(any()))
        .thenReturn(
            Tasks.forException(
                FirebaseFirestoreException(
                    "aborted",
                    FirebaseFirestoreException.Code.ABORTED,
                )
            )
        )

    assertProfileError(
        repository.updateUsername("user123", "Alice"),
        ProfileError.FIRESTORE_FAILURE,
    )
  }

  private fun reservationRef(key: String): DocumentReference {
    val reference = mock(DocumentReference::class.java)
    `when`(usernames.document(key)).thenReturn(reference)
    return reference
  }

  // Stubs the reservation read; takenBy is the owning UID, or null when the name is free.
  private fun reservationStub(
      transaction: Transaction,
      key: String,
      takenBy: String?,
  ): DocumentReference {
    val reference = reservationRef(key)
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(takenBy != null)
    `when`(snapshot.getString("uid")).thenReturn(takenBy)
    `when`(transaction.get(reference)).thenReturn(snapshot)
    return reference
  }

  private fun stubProfile(transaction: Transaction, profile: UserProfile) {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.toObject(UserProfile::class.java)).thenReturn(profile)
    `when`(transaction.get(document)).thenReturn(snapshot)
  }

  // Updates only the profilePictureUrl field of the user's own profile document.
  @Test
  fun updateProfilePictureUrl_updatesOnlyThePictureUrlField() = runTest {
    `when`(document.update("profilePictureUrl", "https://example.test/a.jpg"))
        .thenReturn(Tasks.forResult<Void>(null))

    val result = repository.updateProfilePictureUrl("user123", "https://example.test/a.jpg")

    assertTrue(result.isSuccess)
    verify(collection).document("user123")
    verify(document).update("profilePictureUrl", "https://example.test/a.jpg")
  }

  // A null URL clears the picture: the field goes back to null, as in a newly created profile.
  @Test
  fun updateProfilePictureUrl_withNullUrl_clearsThePictureUrlField() = runTest {
    `when`(document.update("profilePictureUrl", null)).thenReturn(Tasks.forResult<Void>(null))

    val result = repository.updateProfilePictureUrl("user123", null)

    assertTrue(result.isSuccess)
    verify(collection).document("user123")
    verify(document).update("profilePictureUrl", null)
  }

  // Rejects a blank user ID without accessing Firestore.
  @Test
  fun updateProfilePictureUrl_returnsInvalidUserIdFailure_whenUserIdIsBlank() = runTest {
    val result = repository.updateProfilePictureUrl("   ", "https://example.test/a.jpg")

    assertProfileError(result, ProfileError.INVALID_USER_ID)
    verify(collection, never()).document(any())
  }

  // Maps a failed update, such as a missing profile document, to the Firestore profile error.
  @Test
  fun updateProfilePictureUrl_returnsFirestoreFailure_whenFirestoreTaskFails() = runTest {
    val exception = firestoreException("Update failed")
    `when`(document.update("profilePictureUrl", "https://example.test/a.jpg"))
        .thenReturn(Tasks.forException<Void>(exception))

    val result = repository.updateProfilePictureUrl("user123", "https://example.test/a.jpg")

    assertProfileError(result, ProfileError.FIRESTORE_FAILURE)
    assertEquals(exception, result.exceptionOrNull()?.cause)
  }

  private fun stubTransaction(transaction: Transaction) {
    `when`(firestore.runTransaction<UserProfile>(any())).thenAnswer { invocation ->
      val function = invocation.getArgument<Transaction.Function<UserProfile>>(0)
      Tasks.forResult(function.apply(transaction))
    }
  }

  private fun assertProfileError(result: Result<*>, expected: ProfileError) {
    assertTrue(result.isFailure)
    val exception = result.exceptionOrNull()
    assertTrue(exception is ProfileException)
    assertEquals(expected, (exception as ProfileException).error)
  }

  private fun firestoreException(message: String) =
      FirebaseFirestoreException(
          message,
          FirebaseFirestoreException.Code.PERMISSION_DENIED,
      )
}
