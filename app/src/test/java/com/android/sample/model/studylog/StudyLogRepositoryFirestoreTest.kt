// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventTextLimits
import com.android.sample.model.event.EventType
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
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
    `when`(logDoc.id).thenReturn("event-1")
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

  /** Ranges with no positive width are rejected before Firestore is accessed. */
  @Test
  fun observeLogs_rejectsEmptyAndReversedRangesWithoutFirestore() = runTest {
    assertError(
        repository.observeLogs("owner", target.plannedStart, target.plannedStart).first(),
        StudyLogError.INVALID_ARGUMENT,
    )
    assertError(
        repository.observeLogs("owner", target.plannedEnd, target.plannedStart).first(),
        StudyLogError.INVALID_ARGUMENT,
    )
    verifyNoInteractions(db)
  }

  /** Planned-range listener errors map permission and unavailable failures exactly. */
  @Test
  fun observeLogs_mapsListenerErrors() = runTest {
    val query = mock(Query::class.java)
    `when`(logs.whereGreaterThanOrEqualTo(anyString(), any())).thenReturn(query)
    `when`(query.whereLessThan(anyString(), any())).thenReturn(query)
    val permission = queryResult(query, FirebaseFirestoreException.Code.PERMISSION_DENIED)
    assertError(permission, StudyLogError.PERMISSION_DENIED)
    val unavailable = queryResult(query, FirebaseFirestoreException.Code.UNAVAILABLE)
    assertError(unavailable, StudyLogError.STORAGE_FAILURE)
  }

  /** A malformed document in a planned range maps to INVALID_DATA. */
  @Test
  fun observeLogs_mapsInvalidDocumentData() = runTest {
    val query = mock(Query::class.java)
    val snapshots = mock(QuerySnapshot::class.java)
    val document = mock(DocumentSnapshot::class.java)
    `when`(logs.whereGreaterThanOrEqualTo(anyString(), any())).thenReturn(query)
    `when`(query.whereLessThan(anyString(), any())).thenReturn(query)
    `when`(snapshots.documents).thenReturn(listOf(document))
    `when`(document.id).thenReturn("event-1")
    `when`(document.data).thenReturn(mapOf("bad" to true))
    doAnswer { invocation ->
          invocation.getArgument<EventListener<QuerySnapshot>>(0).onEvent(snapshots, null)
          mock(ListenerRegistration::class.java)
        }
        .`when`(query)
        .addSnapshotListener(any())

    assertError(
        repository.observeLogs("owner", target.plannedStart, target.plannedEnd).first(),
        StudyLogError.INVALID_DATA,
    )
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

  /** A cache and server read failure prevents a comment write. */
  @Test
  fun saveComment_readFailure_doesNotWrite() = runTest {
    `when`(logDoc.get(com.google.firebase.firestore.Source.CACHE))
        .thenReturn(
            Tasks.forException(
                FirebaseFirestoreException(
                    "cache unavailable",
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                )
            )
        )
    `when`(logDoc.get())
        .thenReturn(
            Tasks.forException(
                FirebaseFirestoreException(
                    "permission denied",
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                )
            )
        )

    assertError(repository.saveComment("owner", target, "note"), StudyLogError.PERMISSION_DENIED)
    verify(logDoc, never()).set(any())
  }

  /** Unexpected set failures map to UNKNOWN and INVALID_ARGUMENT. */
  @Test
  fun saveComment_mapsSetExceptions() = runTest {
    stubMissingDocumentInCache()
    `when`(logDoc.set(any())).thenThrow(IllegalStateException("state"))
    assertError(repository.saveComment("owner", target, "note"), StudyLogError.UNKNOWN)

    doThrow(IllegalArgumentException("argument")).`when`(logDoc).set(any())
    assertError(repository.saveComment("owner", target, "note"), StudyLogError.INVALID_ARGUMENT)
  }

  /** A failed completed write with no exception maps to STORAGE_FAILURE. */
  @Test
  fun failedWriteAcknowledgement_withNullException_mapsStorageFailure() = runTest {
    stubMissingDocumentInCache()
    val failed = mock(Task::class.java) as Task<Void>
    `when`(failed.isComplete).thenReturn(true)
    `when`(failed.isSuccessful).thenReturn(false)
    `when`(failed.exception).thenReturn(null)
    `when`(logDoc.set(any())).thenReturn(failed)

    assertError(repository.saveComment("owner", target, "note"), StudyLogError.STORAGE_FAILURE)
  }

  /** Completed successful and still-pending writes both complete successfully. */
  @Test
  fun writeAcknowledgement_successfulOrPending_returnsSuccess() = runTest {
    stubMissingDocumentInCache()
    val successful = mock(Task::class.java) as Task<Void>
    `when`(successful.isComplete).thenReturn(true)
    `when`(successful.isSuccessful).thenReturn(true)
    `when`(logDoc.set(any())).thenReturn(successful)
    assertTrue(repository.saveComment("owner", target, "note").isSuccess)

    val pending = mock(Task::class.java) as Task<Void>
    `when`(pending.isComplete).thenReturn(false)
    `when`(logDoc.set(any())).thenReturn(pending)
    assertTrue(repository.saveComment("owner", target, "note").isSuccess)
  }

  /** A write remains active until its cache barrier completes. */
  @Test
  fun write_waitsForCacheBarrier() = runTest {
    val missing = mock(DocumentSnapshot::class.java)
    `when`(missing.exists()).thenReturn(false)
    val barrier = TaskCompletionSource<DocumentSnapshot>()
    `when`(logDoc.get(Source.CACHE)).thenReturn(Tasks.forResult(missing), barrier.task)
    val pendingWrite = mock(Task::class.java) as Task<Void>
    `when`(pendingWrite.isComplete).thenReturn(false)
    `when`(logDoc.set(any())).thenReturn(pendingWrite)

    val call =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.saveComment("owner", target, "note")
        }
    testScheduler.runCurrent()
    verify(logDoc).set(any())
    assertTrue(!call.isCompleted)

    barrier.setResult(missing)
    assertTrue(call.await().isSuccess)
  }

  /** A cached miss falls back to the server and rejects starting an already open interval. */
  @Test
  fun startInterval_cacheMissWithServerCopy_returnsAlreadyStarted() = runTest {
    val server = mock(DocumentSnapshot::class.java)
    val current =
        StudyLog(
            "event-1",
            EventType.OTHER,
            null,
            target.plannedStart,
            target.plannedEnd,
            listOf(StudyInterval(target.plannedStart)),
        )
    `when`(server.exists()).thenReturn(true)
    `when`(server.data).thenReturn(StudyLogFirestoreMapper.encode(current))
    `when`(logDoc.get(Source.CACHE))
        .thenReturn(
            Tasks.forException(
                FirebaseFirestoreException(
                    "cache unavailable",
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                )
            )
        )
    `when`(logDoc.get()).thenReturn(Tasks.forResult(server))

    val result = repository.startInterval("owner", target, target.plannedStart)
    assertError(result, StudyLogError.ALREADY_STARTED)
    verify(logDoc, never()).set(any())
  }

  /** When both reads miss offline, starting still writes locally and waits for its barrier. */
  @Test
  fun startInterval_cacheMissOffline_writesLocally() = runTest {
    val unavailable =
        FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
    `when`(logDoc.get(Source.CACHE))
        .thenReturn(
            Tasks.forException(unavailable),
            Tasks.forResult(mock(DocumentSnapshot::class.java)),
        )
    `when`(logDoc.get()).thenReturn(Tasks.forException(unavailable))
    val barrier = mock(Query::class.java)
    `when`(logs.whereEqualTo(FieldPath.documentId(), "event-1")).thenReturn(barrier)
    val empty = mock(QuerySnapshot::class.java)
    `when`(barrier.get(Source.CACHE)).thenReturn(Tasks.forResult(empty))
    val pendingWrite = mock(Task::class.java) as Task<Void>
    `when`(pendingWrite.isComplete).thenReturn(false)
    `when`(logDoc.set(any())).thenReturn(pendingWrite)

    assertTrue(repository.startInterval("owner", target, target.plannedStart).isSuccess)
    verify(logDoc).set(any())
  }

  /** Deletion uses the delete operation directly and never decodes the existing log. */
  @Test
  fun deleteLog_deletesWithoutReadingLog() = runTest {
    stubMissingDocumentInCache()
    val deleted = mock(Task::class.java) as Task<Void>
    `when`(deleted.isComplete).thenReturn(true)
    `when`(deleted.isSuccessful).thenReturn(true)
    `when`(logDoc.delete()).thenReturn(deleted)
    val barrier = mock(Query::class.java)
    `when`(logs.whereEqualTo(FieldPath.documentId(), "event-1")).thenReturn(barrier)
    `when`(barrier.get(Source.CACHE)).thenReturn(Tasks.forResult(mock(QuerySnapshot::class.java)))

    assertTrue(repository.deleteLog("owner", "event-1").isSuccess)
    verify(logDoc).delete()
    verify(logDoc, never()).get(any<Source>())
  }

  /** Deletion waits for the collection cache barrier before completing. */
  @Test
  fun deleteLog_waitsForCacheBarrier() = runTest {
    val deleted = mock(Task::class.java) as Task<Void>
    `when`(deleted.isComplete).thenReturn(false)
    `when`(logDoc.delete()).thenReturn(deleted)
    val barrier = TaskCompletionSource<QuerySnapshot>()
    val query = mock(Query::class.java)
    `when`(logs.whereEqualTo(FieldPath.documentId(), "event-1")).thenReturn(query)
    `when`(query.get(Source.CACHE)).thenReturn(barrier.task)

    val call =
        async(start = CoroutineStart.UNDISPATCHED) { repository.deleteLog("owner", "event-1") }
    testScheduler.runCurrent()
    verify(logDoc).delete()
    assertFalse(call.isCompleted)

    barrier.setResult(mock(QuerySnapshot::class.java))
    assertTrue(call.await().isSuccess)
  }

  /** A completed permission failure from delete is returned as PERMISSION_DENIED. */
  @Test
  fun deleteLog_failedAcknowledgement_returnsPermissionDenied() = runTest {
    val failed = failedTask(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    `when`(logDoc.delete()).thenReturn(failed)
    val query = mock(Query::class.java)
    `when`(logs.whereEqualTo(FieldPath.documentId(), "event-1")).thenReturn(query)
    `when`(query.get(Source.CACHE)).thenReturn(Tasks.forResult(mock(QuerySnapshot::class.java)))

    assertError(
        repository.deleteLog("owner", "event-1"),
        StudyLogError.PERMISSION_DENIED,
    )
  }

  /** A task at the maximum text length is written successfully. */
  @Test
  fun saveTasks_acceptsMaximumTaskTextLength() = runTest {
    stubMissingDocumentInCache()
    val successful = mock(Task::class.java) as Task<Void>
    `when`(successful.isComplete).thenReturn(true)
    `when`(successful.isSuccessful).thenReturn(true)
    `when`(logDoc.set(any())).thenReturn(successful)
    val task = EventTask("a".repeat(EventTextLimits.TASK))

    assertTrue(repository.saveTasks("owner", target, listOf(task)).isSuccess)
    verify(logDoc)
        .set(
            StudyLogFirestoreMapper.encode(
                StudyLogChanges.create(target).copy(tasks = listOf(task))
            )
        )
  }

  /** A sign-out observed before a document snapshot prevents the snapshot from being emitted. */
  @Test
  fun observeLog_signOutBeforeSnapshot_emitsPermissionDenied() = runTest {
    val snapshot = mock(DocumentSnapshot::class.java)
    `when`(snapshot.exists()).thenReturn(false)
    `when`(logDoc.addSnapshotListener(any())).thenAnswer { invocation ->
      `when`(auth.currentUser).thenReturn(null)
      invocation.getArgument<EventListener<DocumentSnapshot>>(0).onEvent(snapshot, null)
      mock(ListenerRegistration::class.java)
    }

    assertError(
        repository.observeLog("owner", "event-1").first(),
        StudyLogError.PERMISSION_DENIED,
    )
  }

  /** A sign-out observed before a range snapshot prevents any log from being emitted. */
  @Test
  fun observeLogs_signOutBeforeSnapshot_emitsPermissionDenied() = runTest {
    val query = mock(Query::class.java)
    val snapshots = mock(QuerySnapshot::class.java)
    `when`(logs.whereGreaterThanOrEqualTo(anyString(), any())).thenReturn(query)
    `when`(query.whereLessThan(anyString(), any())).thenReturn(query)
    `when`(query.addSnapshotListener(any())).thenAnswer { invocation ->
      `when`(auth.currentUser).thenReturn(null)
      invocation.getArgument<EventListener<QuerySnapshot>>(0).onEvent(snapshots, null)
      mock(ListenerRegistration::class.java)
    }

    assertError(
        repository.observeLogs("owner", target.plannedStart, target.plannedEnd).first(),
        StudyLogError.PERMISSION_DENIED,
    )
  }

  /** A changed owner after storage is acknowledged as PERMISSION_DENIED. */
  @Test
  fun write_ownerChangeAfterStorage_returnsPermissionDenied() = runTest {
    stubMissingDocumentInCache()
    val otherUser = mock(FirebaseUser::class.java)
    `when`(otherUser.uid).thenReturn("other")
    `when`(auth.currentUser).thenReturn(user, otherUser)
    val successful = mock(Task::class.java) as Task<Void>
    `when`(successful.isComplete).thenReturn(true)
    `when`(successful.isSuccessful).thenReturn(true)
    `when`(logDoc.set(any())).thenReturn(successful)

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

  private fun queryResult(
      query: Query,
      code: FirebaseFirestoreException.Code,
  ): Result<List<StudyLog>> {
    doAnswer { invocation ->
          invocation
              .getArgument<EventListener<QuerySnapshot>>(0)
              .onEvent(null, FirebaseFirestoreException("failure", code))
          mock(ListenerRegistration::class.java)
        }
        .`when`(query)
        .addSnapshotListener(any())
    return kotlinx.coroutines.runBlocking {
      repository.observeLogs("owner", target.plannedStart, target.plannedEnd).first()
    }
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
