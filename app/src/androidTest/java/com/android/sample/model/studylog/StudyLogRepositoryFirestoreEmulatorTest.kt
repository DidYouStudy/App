// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Emulator tests for the Firestore-backed study-log repository. */
@RunWith(AndroidJUnit4::class)
class StudyLogRepositoryFirestoreEmulatorTest {
  private lateinit var app: FirebaseApp
  private lateinit var db: FirebaseFirestore
  private lateinit var auth: FirebaseAuth
  private lateinit var repository: StudyLogRepositoryFirestore
  private lateinit var uid: String
  private val appName = "study-log-${UUID.randomUUID()}"
  private val eventId = "event-${UUID.randomUUID()}"
  private val plannedStart = Instant.parse("2026-12-01T09:00:00Z")
  private val plannedEnd = Instant.parse("2026-12-01T11:00:00Z")
  private val password = "EmulatorOnly123!"

  /** Creates a unique authenticated emulator client for each test. */
  @Before
  fun setup() = runBlocking {
    app =
        FirebaseApp.initializeApp(
            ApplicationProvider.getApplicationContext(),
            FirebaseOptions.Builder()
                .setProjectId("demo-didyoustudy")
                .setApplicationId("1:123:android:studylogrepository")
                .setApiKey("fake-${UUID.randomUUID()}")
                .build(),
            appName,
        )
    auth = FirebaseAuth.getInstance(app).apply { useEmulator("10.0.2.2", 9099) }
    db = FirebaseFirestore.getInstance(app).apply { useEmulator("10.0.2.2", 8080) }
    uid = auth.createUserWithEmailAndPassword("$appName@example.test", password).await().user!!.uid
    repository = StudyLogRepositoryFirestore(db, auth)
  }

  /** Releases the client and its local persistence after each test. */
  @After
  fun cleanup() = runBlocking {
    if (::auth.isInitialized) auth.signOut()
    if (::db.isInitialized) {
      db.terminate().await()
      db.clearPersistence().await()
    }
    if (::app.isInitialized) app.delete()
  }

  private suspend fun sync() = withTimeout(15000) { db.waitForPendingWrites().await() }

  private fun doc(id: String = eventId, ownerId: String = uid) =
      db.collection("users").document(ownerId).collection("studyLogs").document(id)

  private fun target(
      id: String = eventId,
      start: Instant = plannedStart,
      end: Instant = plannedEnd,
      subject: String? = " Analysis I ",
  ) = StudyLogTarget(id, EventType.OTHER, subject, start, end)

  private suspend fun serverLog(id: String = eventId): StudyLog? {
    val snapshot = doc(id).get(Source.SERVER).await()
    return if (snapshot.exists()) StudyLogFirestoreMapper.decode(id, snapshot.data) else null
  }

  private fun Result<*>.error() = (exceptionOrNull() as StudyLogException).error

  private suspend fun assertServer(expected: StudyLog, id: String = expected.eventId) {
    assertEquals(expected, serverLog(id))
  }

  private suspend fun assertAbsent(id: String = eventId, ownerId: String = uid) {
    assertFalse(doc(id, ownerId).get(Source.SERVER).await().exists())
  }

  /** Starting creates a normalized, open server log with frozen target metadata. */
  @Test
  fun startInterval_createsOpenServerLog() = runBlocking {
    repository.startInterval(uid, target(), plannedStart).getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(plannedStart)),
        )
    )
  }

  /** Pause and resume append two closed intervals in order. */
  @Test
  fun pauseAndResume_closesTwoServerIntervals() = runBlocking {
    val half = Instant.parse("2026-12-01T09:30:00Z")
    val end = Instant.parse("2026-12-01T10:00:00Z")
    repository.startInterval(uid, target(), plannedStart).getOrThrow()
    repository.stopInterval(uid, eventId, half).getOrThrow()
    repository.startInterval(uid, target(), half).getOrThrow()
    repository.stopInterval(uid, eventId, end).getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(plannedStart, half), StudyInterval(half, end)),
        )
    )
  }

  /** Starting before the planned start is accepted and stored. */
  @Test
  fun startBeforePlannedStart_isAccepted() = runBlocking {
    val early = Instant.parse("2026-12-01T08:30:00Z")
    repository.startInterval(uid, target(), early).getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(early)),
        )
    )
  }

  /** Invalid mutations return domain errors and leave the server copy unchanged. */
  @Test
  fun invalidMutations_areRejectedAtomically() = runBlocking {
    val half = Instant.parse("2026-12-01T09:30:00Z")
    repository.startInterval(uid, target(), plannedStart).getOrThrow()
    sync()
    val open = serverLog()!!
    assertEquals(
        StudyLogError.ALREADY_STARTED,
        repository.startInterval(uid, target(), half).error(),
    )
    sync()
    assertEquals(open, serverLog())

    assertEquals(
        StudyLogError.ALREADY_STARTED,
        repository.startInterval(uid, target(), plannedStart.minusSeconds(1)).error(),
    )
    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.stopInterval(uid, eventId, plannedStart).error(),
    )
    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.saveComment(uid, target(), "a".repeat(501)).error(),
    )
    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.saveTasks(uid, target(), (1..51).map { EventTask("task $it") }).error(),
    )
    sync()
    assertEquals(open, serverLog())

    repository.stopInterval(uid, eventId, half).getOrThrow()
    sync()
    val closed = serverLog()!!
    assertEquals(
        StudyLogError.NOT_STARTED,
        repository.stopInterval(uid, eventId, plannedEnd).error(),
    )
    sync()
    assertEquals(closed, serverLog())
    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.startInterval(uid, target(), plannedStart).error(),
    )
    sync()
    assertEquals(closed, serverLog())
    repository.startInterval(uid, target(), half).getOrThrow()
    sync()
    val resumed = serverLog()!!
    assertEquals(
        listOf(StudyInterval(plannedStart, half), StudyInterval(half)),
        resumed.intervals,
    )

    val missingId = "missing-${UUID.randomUUID()}"
    assertEquals(
        StudyLogError.NOT_STARTED,
        repository.stopInterval(uid, missingId, plannedStart).error(),
    )
    assertAbsent(missingId)
    assertEquals(
        listOf(StudyInterval(plannedStart, half), StudyInterval(half)),
        serverLog()!!.intervals,
    )
  }

  /** Comment writes do not replace the target's frozen planned times. */
  @Test
  fun laterTargetMetadata_doesNotChangeFrozenPlan() = runBlocking {
    repository.startInterval(uid, target(), plannedStart).getOrThrow()
    repository
        .saveComment(
            uid,
            target(end = Instant.parse("2026-12-01T12:00:00Z")),
            "note",
        )
        .getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(plannedStart)),
            comment = "note",
        )
    )
  }

  /** Empty task and comment saves do not create a missing document. */
  @Test
  fun emptySaves_onMissingLogCreateNothing() = runBlocking {
    val tasksId = "tasks-${UUID.randomUUID()}"
    val commentId = "comment-${UUID.randomUUID()}"
    assertTrue(repository.saveTasks(uid, target(tasksId), emptyList()).isSuccess)
    assertTrue(repository.saveComment(uid, target(commentId), null).isSuccess)
    sync()

    assertAbsent(tasksId)
    assertAbsent(commentId)
  }

  /** Task saves preserve task completion, intervals, comments, and frozen target times. */
  @Test
  fun saveTasks_preservesTaskAndLogFields() = runBlocking {
    val started = Instant.parse("2026-12-01T09:15:00Z")
    val completed = Instant.parse("2026-12-01T10:00:00Z")
    repository.startInterval(uid, target(), started).getOrThrow()
    repository.stopInterval(uid, eventId, completed).getOrThrow()
    repository.saveComment(uid, target(), "note").getOrThrow()
    repository
        .saveTasks(
            uid,
            target(end = Instant.parse("2026-12-01T12:00:00Z")),
            listOf(EventTask("open"), EventTask("completed", completed)),
        )
        .getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(started, completed)),
            listOf(EventTask("open"), EventTask("completed", completed)),
            "note",
        )
    )
  }

  /** Maximum task count and text length are accepted, while one beyond each limit is atomic. */
  @Test
  fun saveTasks_enforcesCountAndTextLimits() = runBlocking {
    val accepted = List(50) { EventTask("task $it") }
    repository.saveTasks(uid, target(), accepted).getOrThrow()
    sync()
    assertEquals(accepted, serverLog()!!.tasks)

    val tooLong = listOf(EventTask("a".repeat(201)))
    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.saveTasks(uid, target(), tooLong).error(),
    )
    sync()
    assertEquals(accepted, serverLog()!!.tasks)
  }

  /**
   * An uncached offline deletion completes locally and removes the server document on reconnect.
   */
  @Test
  fun deleteLog_offlineUncachedLog_isSyncedAsDeleted() = runBlocking {
    repository.saveComment(uid, target(), "note").getOrThrow()
    sync()
    db.terminate().await()
    db.clearPersistence().await()
    db = FirebaseFirestore.getInstance(app).apply { useEmulator("10.0.2.2", 8080) }
    repository = StudyLogRepositoryFirestore(db, auth)

    db.disableNetwork().await()
    withTimeout(5000) { repository.deleteLog(uid, eventId).getOrThrow() }
    db.enableNetwork().await()
    sync()

    assertAbsent()
  }

  /** Malformed local data can still be deleted without decoding it first. */
  @Test
  fun deleteLog_malformedLog_isDeleted() = runBlocking {
    repository.saveComment(uid, target(), "note").getOrThrow()
    sync()
    doc().update("tasks", listOf(mapOf("text" to 5))).await()

    repository.deleteLog(uid, eventId).getOrThrow()
    sync()

    assertAbsent()
  }

  /** Blank comments remove comments, and deletion is idempotent. */
  @Test
  fun blankCommentRemovesAndDeleteIsIdempotent() = runBlocking {
    repository.saveComment(uid, target(), "note").getOrThrow()
    repository.saveComment(uid, target(), "  ").getOrThrow()
    sync()
    assertServer(StudyLog(eventId, EventType.OTHER, "Analysis I", plannedStart, plannedEnd))

    repository.deleteLog(uid, eventId).getOrThrow()
    repository.deleteLog(uid, eventId).getOrThrow()
    sync()
    assertAbsent()
  }

  /** Microsecond timestamps keep a close write valid without an intermediate sync. */
  @Test
  fun nanosecondIntervals_areStoredAtMicrosecondPrecision() = runBlocking {
    val started = Instant.parse("2026-12-01T09:00:00.123456789Z")
    val stopped = Instant.parse("2026-12-01T09:00:01.000000500Z")
    repository.startInterval(uid, target(), started).getOrThrow()
    repository.stopInterval(uid, eventId, stopped).getOrThrow()
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(
                StudyInterval(
                    Instant.parse("2026-12-01T09:00:00.123456Z"),
                    Instant.parse("2026-12-01T09:00:01Z"),
                )
            ),
        )
    )
  }

  /** Stopping within the same Firestore microsecond is rejected without a write. */
  @Test
  fun sameMicrosecondStop_isRejectedAndWritesNothing() = runBlocking {
    val started = Instant.parse("2026-12-01T09:00:00.000000100Z")
    val stopped = Instant.parse("2026-12-01T09:00:00.000000900Z")
    repository.startInterval(uid, target(), started).getOrThrow()

    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.stopInterval(uid, eventId, stopped).error(),
    )
    sync()

    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(Instant.parse("2026-12-01T09:00:00Z"))),
        )
    )
  }

  /** The maximum interval count is accepted and the next start is rejected. */
  @Test
  fun fiftyIntervals_areStoredAndFiftyFirstIsRejected() = runBlocking {
    var start = plannedStart
    repeat(50) {
      repository.startInterval(uid, target(), start).getOrThrow()
      repository.stopInterval(uid, eventId, start.plusSeconds(30)).getOrThrow()
      start = start.plusSeconds(60)
    }
    sync()
    assertEquals(50, serverLog()!!.intervals.size)

    assertEquals(
        StudyLogError.INVALID_ARGUMENT,
        repository.startInterval(uid, target(), start).error(),
    )
    sync()
    assertEquals(50, serverLog()!!.intervals.size)
  }

  /** Concurrent starts serialize so only one interval is created. */
  @Test
  fun concurrentStarts_haveOneSuccessAndOneAlreadyStarted() = runBlocking {
    val results = coroutineScope {
      listOf(
              async { repository.startInterval(uid, target(), plannedStart) },
              async { repository.startInterval(uid, target(), plannedStart) },
          )
          .awaitAll()
    }

    assertEquals(1, results.count { it.isSuccess })
    assertEquals(
        listOf(StudyLogError.ALREADY_STARTED),
        results.filter { it.isFailure }.map { it.error() },
    )
    sync()
    assertEquals(1, serverLog()!!.intervals.size)
  }

  /** Observation emits absence, creation, and the closed interval. */
  @Test
  fun observeLog_emitsNullThenStartThenStop() = runBlocking {
    val values = Channel<Result<StudyLog?>>(Channel.UNLIMITED)
    val job = launch { repository.observeLog(uid, eventId).collect { values.send(it) } }
    assertNull(withTimeout(15000) { values.receive().getOrThrow() })

    repository.startInterval(uid, target(), plannedStart).getOrThrow()
    sync()
    assertEquals(
        listOf(StudyInterval(plannedStart)),
        withTimeout(15000) { values.receive().getOrThrow() }!!.intervals,
    )

    repository.stopInterval(uid, eventId, plannedStart.plusSeconds(1800)).getOrThrow()
    sync()
    assertEquals(
        listOf(StudyInterval(plannedStart, plannedStart.plusSeconds(1800))),
        withTimeout(15000) { values.receive().getOrThrow() }!!.intervals,
    )
    job.cancel()
  }

  /** Range observation filters boundaries, sorts IDs, and re-emits changes. */
  @Test
  fun observeLogs_filtersSortsAndReemits() = runBlocking {
    val atNine = target("nine", plannedStart)
    val atTenB =
        target(
            "b",
            plannedStart.plusSeconds(3600),
            plannedEnd.plusSeconds(3600),
        )
    val atEleven = target("eleven", plannedEnd, plannedEnd.plusSeconds(3600))
    val atTenA =
        target(
            "a",
            plannedStart.plusSeconds(3600),
            plannedEnd.plusSeconds(3600),
        )
    repository.startInterval(uid, atTenB, atTenB.plannedStart).getOrThrow()
    repository.startInterval(uid, atEleven, atEleven.plannedStart).getOrThrow()
    repository.startInterval(uid, atNine, atNine.plannedStart).getOrThrow()
    repository.startInterval(uid, atTenA, atTenA.plannedStart).getOrThrow()
    sync()

    val values = Channel<Result<List<StudyLog>>>(Channel.UNLIMITED)
    val job = launch {
      repository.observeLogs(uid, plannedStart, plannedEnd).collect { values.send(it) }
    }
    val initial = withTimeout(15000) { values.receive().getOrThrow() }
    assertEquals(listOf("nine", "a", "b"), initial.map { it.eventId })

    repository.saveComment(uid, atTenB, "changed").getOrThrow()
    sync()
    var changed = emptyList<StudyLog>()
    withTimeout(15000) {
      while (changed.none { it.comment == "changed" }) {
        changed = values.receive().getOrThrow()
      }
    }
    assertEquals(listOf("nine", "a", "b"), changed.map { it.eventId })
    job.cancel()
  }

  /** Offline writes complete locally, remain observable, and later reach the server. */
  @Test
  fun offlineStartAndStop_syncAfterReconnect() = runBlocking {
    db.disableNetwork().await()
    withTimeout(5000) {
      repository.startInterval(uid, target(), plannedStart).getOrThrow()
      repository.stopInterval(uid, eventId, plannedStart.plusSeconds(1800)).getOrThrow()
    }
    val local =
        withTimeout(5000) {
          repository.observeLog(uid, eventId).first { it.getOrThrow()?.isRunning == false }
        }
    assertEquals(
        listOf(StudyInterval(plannedStart, plannedStart.plusSeconds(1800))),
        local.getOrThrow()!!.intervals,
    )

    db.enableNetwork().await()
    sync()
    assertServer(
        StudyLog(
            eventId,
            EventType.OTHER,
            "Analysis I",
            plannedStart,
            plannedEnd,
            listOf(StudyInterval(plannedStart, plannedStart.plusSeconds(1800))),
        )
    )
  }

  /** Other owners are denied, and signing out terminates observation with permission denied. */
  @Test
  fun otherOwnerIsDenied_andSignOutTerminatesObservation() = runBlocking {
    val otherOwner = "other-${UUID.randomUUID()}"
    assertEquals(
        StudyLogError.PERMISSION_DENIED,
        repository.startInterval(otherOwner, target(), plannedStart).error(),
    )
    val otherUid =
        auth.createUserWithEmailAndPassword("$otherOwner@example.test", password).await().user!!.uid
    assertAbsent(eventId, otherUid)

    auth.signInWithEmailAndPassword("$appName@example.test", password).await()
    val values = Channel<Result<StudyLog?>>(Channel.UNLIMITED)
    val job = launch { repository.observeLog(uid, eventId).collect { values.send(it) } }
    assertNull(withTimeout(15000) { values.receive().getOrThrow() })
    auth.signOut()
    val denied = withTimeout(15000) { values.receive() }
    assertEquals(StudyLogError.PERMISSION_DENIED, denied.error())
    withTimeout(15000) { job.join() }
  }
}
