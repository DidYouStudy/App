// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`

/**
 * Tests Firestore repository behavior that emulator tests cannot isolate.
 *
 * Writes read the cache, write with set/delete, then read the cache as a barrier. Observation uses
 * one-argument document and auth-state listeners; all of those collaborators are mocked here.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StudyLogRepositoryFirestoreTest {
  private lateinit var db: FirebaseFirestore
  private lateinit var auth: FirebaseAuth
  private lateinit var user: FirebaseUser
  private lateinit var users: CollectionReference
  private lateinit var userDoc: DocumentReference
  private lateinit var logs: CollectionReference
  private lateinit var logDoc: DocumentReference
  private lateinit var repository: StudyLogRepositoryFirestore
  private val target =
      StudyLogTarget(
          "event-1",
          EventType.OTHER,
          null,
          Instant.parse("2026-12-01T09:00:00Z"),
          Instant.parse("2026-12-01T10:00:00Z"),
      )

  /** Builds an isolated Firestore path and signed-in user mock. */
  @Before
  fun setUp() {
    db = mock(FirebaseFirestore::class.java)
    auth = mock(FirebaseAuth::class.java)
    user = mock(FirebaseUser::class.java)
    users = mock(CollectionReference::class.java)
    userDoc = mock(DocumentReference::class.java)
    logs = mock(CollectionReference::class.java)
    logDoc = mock(DocumentReference::class.java)
    `when`(auth.currentUser).thenReturn(user)
    `when`(user.uid).thenReturn("owner")
    `when`(db.collection("users")).thenReturn(users)
    `when`(users.document("owner")).thenReturn(userDoc)
    `when`(userDoc.collection("studyLogs")).thenReturn(logs)
    `when`(logs.document("event-1")).thenReturn(logDoc)
    repository = StudyLogRepositoryFirestore(db, auth)
  }

  /** Every repository method rejects blank and slash-containing IDs before Firestore access. */
  @Test
  fun everyMethod_rejectsInvalidIdsWithoutFirestore() = runTest {
    val invalid = listOf("", " ")
    invalid.forEach { id ->
      assertError(repository.observeLog(id, "event-1").first(), StudyLogError.INVALID_ARGUMENT)
      assertError(repository.observeLog("owner", id).first(), StudyLogError.INVALID_ARGUMENT)
      assertError(
          repository.observeLogs(id, target.plannedStart, target.plannedEnd).first(),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.startInterval(id, target, target.plannedStart),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.stopInterval(id, "event-1", target.plannedEnd),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.stopInterval("owner", id, target.plannedEnd),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.saveComment(id, target.copy(eventId = id), "note"),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.saveTasks(id, target.copy(eventId = id), emptyList()),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(repository.deleteLog(id, "event-1"), StudyLogError.INVALID_ARGUMENT)
    }
    listOf("owner/id", "event/id").forEach { id ->
      assertError(repository.observeLog("owner", id).first(), StudyLogError.INVALID_ARGUMENT)
      assertError(
          repository.stopInterval("owner", id, target.plannedEnd),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(repository.deleteLog("owner", id), StudyLogError.INVALID_ARGUMENT)
      assertError(
          repository.startInterval("owner", target.copy(eventId = id), target.plannedStart),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.saveComment("owner", target.copy(eventId = id), "note"),
          StudyLogError.INVALID_ARGUMENT,
      )
      assertError(
          repository.saveTasks("owner", target.copy(eventId = id), emptyList()),
          StudyLogError.INVALID_ARGUMENT,
      )
    }
    verifyNoInteractions(db)
  }

  /** Signed-out and mismatched owners cannot write any operation. */
  @Test
  fun writes_rejectUnauthenticatedAndOtherOwnersWithoutWriting() = runTest {
    `when`(auth.currentUser).thenReturn(null)
    assertError(
        repository.startInterval("owner", target, target.plannedStart),
        StudyLogError.PERMISSION_DENIED,
    )
    assertError(repository.saveComment("owner", target, "note"), StudyLogError.PERMISSION_DENIED)
    assertError(
        repository.saveTasks("owner", target, listOf(EventTask("task"))),
        StudyLogError.PERMISSION_DENIED,
    )
    assertError(repository.deleteLog("owner", "event-1"), StudyLogError.PERMISSION_DENIED)
    `when`(auth.currentUser).thenReturn(user)
    `when`(user.uid).thenReturn("other")
    assertError(
        repository.stopInterval("owner", "event-1", target.plannedEnd),
        StudyLogError.PERMISSION_DENIED,
    )
    verifyNoInteractions(db)
  }

  /** Signed-out and mismatched owners produce a terminal observer error. */
  @Test
  fun observeLog_rejectsUnauthenticatedAndOtherOwners() = runTest {
    `when`(auth.currentUser).thenReturn(null)
    assertError(repository.observeLog("owner", "event-1").first(), StudyLogError.PERMISSION_DENIED)
    `when`(auth.currentUser).thenReturn(user)
    `when`(user.uid).thenReturn("other")
    assertError(repository.observeLog("owner", "event-1").first(), StudyLogError.PERMISSION_DENIED)
  }

  /** Snapshot listener errors map permission and storage categories. */
  @Test
  fun observeLog_mapsSnapshotErrors() = runTest {
    val permission = snapshotResult(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    assertError(permission, StudyLogError.PERMISSION_DENIED)
    val unavailable = snapshotResult(FirebaseFirestoreException.Code.UNAVAILABLE)
    assertError(unavailable, StudyLogError.STORAGE_FAILURE)
  }

  /** Invalid snapshot data becomes INVALID_DATA. */
  @Test
  fun observeLog_mapsInvalidSnapshotData() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(true)
    `when`(snapshot.data).thenReturn(mapOf("bad" to true))
    `when`(logDoc.addSnapshotListener(any())).thenAnswer { invocation ->
      invocation.getArgument<EventListener<DocumentSnapshot>>(0).onEvent(snapshot, null)
      mock(ListenerRegistration::class.java)
    }
    assertError(repository.observeLog("owner", "event-1").first(), StudyLogError.INVALID_DATA)
  }

  /** Auth changes terminate observation and remove both listeners. */
  @Test
  fun observeLog_authChangeEmitsPermissionAndRemovesListeners() = runTest {
    var authListener: FirebaseAuth.AuthStateListener? = null
    val registration = mock(ListenerRegistration::class.java)
    `when`(logDoc.addSnapshotListener(any())).thenReturn(registration)
    `when`(auth.addAuthStateListener(any())).thenAnswer {
      authListener = it.getArgument<FirebaseAuth.AuthStateListener>(0)
      null
    }
    val result =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.observeLog("owner", "event-1").first()
        }
    testScheduler.runCurrent()
    assertTrue(authListener != null)
    `when`(auth.currentUser).thenReturn(null)
    authListener?.onAuthStateChanged(auth)
    assertError(result.await(), StudyLogError.PERMISSION_DENIED)
    verify(registration).remove()
    verify(auth).removeAuthStateListener(any())
  }

  /** An already failed write acknowledgement maps Firestore permission errors. */
  @Test
  fun failedWriteAcknowledgement_mapsPermissionDenied() = runTest {
    stubMissingDocumentInCache()
    val failed = failedTask(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    `when`(logDoc.set(any())).thenReturn(failed)
    assertError(repository.saveComment("owner", target, "note"), StudyLogError.PERMISSION_DENIED)
  }

  /** Firestore task cancellation is propagated instead of wrapped in a Result. */
  @Test
  fun cancellation_isRethrown() = runTest {
    stubMissingDocumentInCache()
    `when`(logDoc.set(any())).thenThrow(CancellationException("cancelled"))
    try {
      repository.saveComment("owner", target, "note")
      fail("Expected CancellationException")
    } catch (exception: CancellationException) {
      assertEquals("cancelled", exception.message)
    }
  }

  private fun snapshotResult(code: FirebaseFirestoreException.Code): Result<StudyLog?> {
    doAnswer { invocation ->
          invocation
              .getArgument<EventListener<DocumentSnapshot>>(0)
              .onEvent(null, FirebaseFirestoreException("failure", code))
          mock(ListenerRegistration::class.java)
        }
        .`when`(logDoc)
        .addSnapshotListener(any())
    return kotlinx.coroutines.runBlocking { repository.observeLog("owner", "event-1").first() }
  }

  private fun stubMissingDocumentInCache() {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(false)
    `when`(snapshot.data).thenReturn(null)
    `when`(logDoc.get(com.google.firebase.firestore.Source.CACHE))
        .thenReturn(Tasks.forResult(snapshot))
  }

  private fun failedTask(code: FirebaseFirestoreException.Code): Task<Void> {
    val task = mock(Task::class.java) as Task<Void>
    `when`(task.isComplete).thenReturn(true)
    `when`(task.isSuccessful).thenReturn(false)
    `when`(task.exception).thenReturn(FirebaseFirestoreException("failure", code))
    return task
  }

  private fun assertError(result: Result<*>, expected: StudyLogError) {
    assertTrue(result.isFailure)
    assertEquals(expected, (result.exceptionOrNull() as StudyLogException).error)
  }
}
