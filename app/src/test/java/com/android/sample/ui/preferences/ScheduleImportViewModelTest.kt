// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.ImportSummary
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.ScheduleImporter
import com.android.sample.model.notification.EventSavedSignal
import com.android.sample.model.notification.FakeSessionNotificationScheduler
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.model.subject.SubjectDecisions
import com.android.sample.model.subject.TrackedSubjectError
import com.android.sample.model.subject.TrackedSubjectException
import com.android.sample.model.subject.TrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleImportViewModelTest {

  private lateinit var auth: TestAuthRepository
  private lateinit var viewModel: ScheduleImportViewModel
  private lateinit var trackedSubjects: InMemoryTrackedSubjectRepository

  // Shared by the importer and the assertions: a second import must see the first one's events.
  private val eventsRepository = InMemoryEventsRepository()
  private val scheduler = FakeSessionNotificationScheduler()
  private val savedSignal = EventSavedSignal()

  private val validIcs =
      """
      BEGIN:VCALENDAR
      BEGIN:VEVENT
      UID:a@x
      SUMMARY:Algebra
      CATEGORIES:Cours
      DTSTART;TZID=Europe/Zurich:20261015T080000
      DURATION:PT2H
      END:VEVENT
      END:VCALENDAR
      """
          .trimIndent()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    auth = TestAuthRepository()
    auth.currentUser.value = UserAccount("user-1", null, null)
    trackedSubjects = InMemoryTrackedSubjectRepository()
    viewModel = viewModelWith(trackedSubjects)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun initialState_isIdle() {
    assertEquals(ScheduleImportState.Idle, viewModel.state.value)
  }

  @Test
  fun importSchedule_validFile_reportsCount() = runTest {
    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
  }

  @Test
  fun importSchedule_malformedEntry_reportsSkippedCount() = runTest {
    val withBadEntry =
        validIcs.replace(
            "END:VCALENDAR",
            "BEGIN:VEVENT\nUID:bad@x\nSUMMARY:No start\nCATEGORIES:Cours\nEND:VEVENT\nEND:VCALENDAR",
        )

    viewModel.importSchedule { ByteArrayInputStream(withBadEntry.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(count = 1, skipped = 1), viewModel.state.value)
  }

  @Test
  fun importSchedule_fileWithoutCalendarEnd_reportsIncomplete() = runTest {
    val cutOff = validIcs.removeSuffix("\nEND:VCALENDAR")

    viewModel.importSchedule { ByteArrayInputStream(cutOff.toByteArray()) }

    awaitSettled()
    assertEquals(
        ScheduleImportState.Success(count = 1, skipped = 0, incomplete = true),
        viewModel.state.value,
    )
  }

  @Test
  fun importSchedule_invalidFile_reportsFailure() = runTest {
    viewModel.importSchedule { ByteArrayInputStream("nope".toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Failure, viewModel.state.value)
  }

  @Test
  fun importSchedule_signedOut_reportsFailure() = runTest {
    auth.currentUser.value = null

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Failure, viewModel.state.value)
  }

  @Test
  fun consumeResult_returnsToIdle() = runTest {
    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }
    awaitSettled()

    viewModel.consumeResult()

    assertEquals(ScheduleImportState.Idle, viewModel.state.value)
  }

  @Test
  fun importSchedule_whileImporting_isIgnored() = runTest {
    val release = CountDownLatch(1)
    val opened = AtomicInteger()
    val slowOpener = {
      opened.incrementAndGet()
      release.await(5, TimeUnit.SECONDS)
      ByteArrayInputStream(validIcs.toByteArray())
    }

    viewModel.importSchedule(slowOpener)
    viewModel.importSchedule(slowOpener)
    assertEquals(ScheduleImportState.Importing, viewModel.state.value)
    release.countDown()

    awaitSettled()
    assertEquals(1, opened.get())
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
  }

  @Test
  fun consumeResult_whileImporting_keepsImporting() = runTest {
    val release = CountDownLatch(1)
    viewModel.importSchedule {
      release.await(5, TimeUnit.SECONDS)
      ByteArrayInputStream(validIcs.toByteArray())
    }

    viewModel.consumeResult()

    assertEquals(ScheduleImportState.Importing, viewModel.state.value)
    release.countDown()
    awaitSettled()
  }

  /**
   * The factory wires the importer, the signed-in user and the tracked subjects it was given, and
   * the app-wide save signal that the reminders prompt listens to.
   */
  @Test
  fun factory_createsViewModelWiredToItsDependencies() = runTest {
    viewModel = factoryWith(trackedSubjects).create(ScheduleImportViewModel::class.java)

    try {
      viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

      awaitSettled()
      assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
      assertEquals(listOf("Algebra"), decisions().trackedSubjects)
      assertTrue(EventSavedSignal.shared.pending.value)
    } finally {
      // The shared signal outlives this test: leave it as the next test expects it.
      EventSavedSignal.shared.clear()
    }
  }

  @Test
  fun factory_rejectsOtherViewModelClasses() {
    val factory = factoryWith(trackedSubjects)

    assertThrows(IllegalArgumentException::class.java) {
      factory.create(androidx.lifecycle.ViewModel::class.java)
    }
  }

  @Test
  fun importSchedule_tracksUndecidedImportedSubjects() = runTest {
    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(listOf("Algebra"), decisions().trackedSubjects)
  }

  @Test
  fun importSchedule_keepsEarlierDecisions() = runTest {
    // The student unticked Algebra earlier: a re-import must not track it again.
    trackedSubjects.saveDecisions("user-1", mapOf("algebra" to false, "Biology" to true))

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
    assertFalse(decisions().isTracked("Algebra"))
    assertTrue(decisions().isTracked("Biology"))
  }

  @Test
  fun importSchedule_tracksOnlyTheNewSubjectsOfAFileWithSeveralSubjects() = runTest {
    trackedSubjects.saveDecisions("user-1", mapOf("Algebra" to false))
    val twoSubjects =
        validIcs.replace(
            "END:VCALENDAR",
            "BEGIN:VEVENT\nUID:b@x\nSUMMARY:Biology\nCATEGORIES:Cours\n" +
                "DTSTART;TZID=Europe/Zurich:20261016T080000\nDURATION:PT2H\nEND:VEVENT\nEND:VCALENDAR",
        )

    viewModel.importSchedule { ByteArrayInputStream(twoSubjects.toByteArray()) }

    awaitSettled()
    assertEquals(listOf("Biology"), decisions().trackedSubjects)
    assertTrue(decisions().isDecided("Algebra"))
  }

  /** An ICS file with one event per subject name. */
  private fun icsWith(subjects: List<String>): String =
      "BEGIN:VCALENDAR\n" +
          subjects
              .mapIndexed { i, s ->
                "BEGIN:VEVENT\nUID:e$i@x\nSUMMARY:$s\nCATEGORIES:Cours\n" +
                    "DTSTART;TZID=Europe/Zurich:20261015T080000\nDURATION:PT1H\nEND:VEVENT\n"
              }
              .joinToString("") +
          "END:VCALENDAR"

  @Test
  fun importSchedule_tracksAtMostFiftySubjects() = runTest {
    val file = icsWith((1..60).map { "Subject %02d".format(it) })

    viewModel.importSchedule { ByteArrayInputStream(file.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(60), viewModel.state.value)
    assertEquals(MAX_SUBJECTS, decisions().decidedCount)
  }

  @Test
  fun importSchedule_onlyFillsTheRoomLeftByEarlierDecisions() = runTest {
    trackedSubjects.saveDecisions(
        "user-1",
        (1..48).associate { "Old $it" to true },
    )

    viewModel.importSchedule {
      ByteArrayInputStream(icsWith(listOf("A", "B", "C", "D")).toByteArray())
    }

    awaitSettled()
    assertEquals(MAX_SUBJECTS, decisions().decidedCount)
    assertTrue(decisions().isDecided("A"))
    assertTrue(decisions().isDecided("B"))
    assertFalse(decisions().isDecided("C"))
  }

  @Test
  fun importSchedule_skipsSubjectNamesLongerThanTheLimit() = runTest {
    val file = icsWith(listOf("x".repeat(MAX_SUBJECT_LENGTH + 1), "Algebra"))

    viewModel.importSchedule { ByteArrayInputStream(file.toByteArray()) }

    awaitSettled()
    assertEquals(listOf("Algebra"), decisions().trackedSubjects)
  }

  @Test
  fun importSchedule_failedImport_savesNothing() = runTest {
    viewModel.importSchedule { ByteArrayInputStream("nope".toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Failure, viewModel.state.value)
    assertEquals(0, decisions().decidedCount)
    assertTrue(scheduler.scheduled.isEmpty())
    assertTrue(scheduler.cancelledEventIds.isEmpty())
  }

  @Test
  fun importSchedule_whenSavingSubjectsFails_stillReportsSuccess() = runTest {
    val failing =
        object : TrackedSubjectRepository by trackedSubjects {
          override suspend fun saveDecisions(
              ownerId: String,
              decisions: Map<String, Boolean>,
          ): Result<Unit> =
              Result.failure(TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE))
        }
    viewModel = viewModelWith(failing)

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
    assertEquals(0, decisions().decidedCount)
  }

  @Test
  fun importSchedule_whenReadingDecisionsFails_savesNothingAndStillSucceeds() = runTest {
    var saves = 0
    val unreadable =
        object : TrackedSubjectRepository by trackedSubjects {
          override fun observeDecisions(ownerId: String) =
              flowOf(
                  Result.failure<SubjectDecisions>(
                      TrackedSubjectException(TrackedSubjectError.STORAGE_FAILURE)
                  )
              )

          override suspend fun saveDecisions(
              ownerId: String,
              decisions: Map<String, Boolean>,
          ): Result<Unit> {
            saves++
            return Result.success(Unit)
          }
        }
    viewModel = viewModelWith(unreadable)

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
    assertEquals(0, saves)
  }

  @Test
  fun importSchedule_withoutSubjects_savesNothing() = runTest {
    val noSubject = validIcs.replace("SUMMARY:Algebra\n", "").replace("Cours", "Unknown")

    viewModel.importSchedule { ByteArrayInputStream(noSubject.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
    assertEquals(0, decisions().decidedCount)
  }

  /** Imported events get their notifications scheduled, with the user's preferences. */
  @Test
  fun importSchedule_schedulesTheImportedEvents() = runTest {
    val preferences = UserPreferences(userId = "user-1", sessionLengthMinutes = 45)
    viewModel =
        viewModelWith(trackedSubjects, FakePreferencesRepository(Result.success(preferences)))

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    val call = scheduler.scheduled.single()
    assertEquals("Algebra", call.event.details.subject)
    assertEquals(preferences, call.preferences)
  }

  /** An import that saved events creates the signal that lets the UI offer the reminders. */
  @Test
  fun importSchedule_createsTheSavedSignal() = runTest {
    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertTrue(savedSignal.pending.value)
  }

  /** An import that fails saved nothing, so it creates no signal. */
  @Test
  fun importSchedule_failedImport_createsNoSavedSignal() = runTest {
    viewModel.importSchedule { ByteArrayInputStream("nope".toByteArray()) }

    awaitSettled()
    assertFalse(savedSignal.pending.value)
  }

  /**
   * A successful import that saved no event, as one that only removed stale events, creates no
   * signal: there is nothing new whose reminders could be offered.
   */
  @Test
  fun importSchedule_successWithoutSavedEvents_createsNoSavedSignal() = runTest {
    val importer = mock<ScheduleImporter>()
    whenever(importer.import(any(), any()))
        .thenReturn(
            Result.success(
                ImportSummary(imported = 0, skipped = 0, removedEventIds = listOf("old"))
            )
        )
    val viewModel =
        ScheduleImportViewModel(
            importer,
            auth,
            trackedSubjects,
            FakePreferencesRepository(),
            scheduler,
            savedSignal,
        )

    viewModel.importSchedule { ByteArrayInputStream(ByteArray(0)) }

    assertEquals(ScheduleImportState.Success(0), viewModel.state.value)
    assertEquals(listOf("old"), scheduler.cancelledEventIds)
    assertFalse(savedSignal.pending.value)
  }

  /** A re-import that drops an event cancels that event's notifications. */
  @Test
  fun importSchedule_cancelsTheNotificationsOfPrunedEvents() = runTest {
    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }
    awaitSettled()
    val firstId = scheduler.scheduled.single().event.id
    // The same lecture moved to another day counts as a new event: the old one is pruned.
    val moved = validIcs.replace("20261015T080000", "20261016T080000")

    viewModel.importSchedule { ByteArrayInputStream(moved.toByteArray()) }

    awaitSettled()
    assertEquals(listOf(firstId), scheduler.cancelledEventIds)
    assertEquals(2, scheduler.scheduled.size)
  }

  /** Unreadable preferences never fail the import: the defaults are used. */
  @Test
  fun importSchedule_whenPreferencesAreUnreadable_schedulesWithDefaults() = runTest {
    val unreadable = FakePreferencesRepository(Result.failure(IllegalStateException("offline")))
    viewModel = viewModelWith(trackedSubjects, unreadable)

    viewModel.importSchedule { ByteArrayInputStream(validIcs.toByteArray()) }

    awaitSettled()
    assertEquals(ScheduleImportState.Success(1), viewModel.state.value)
    assertEquals(UserPreferences(userId = "user-1"), scheduler.scheduled.single().preferences)
  }

  /** A [PreferencesRepository] whose every read returns [result]; saving always succeeds. */
  private class FakePreferencesRepository(
      private val result: Result<UserPreferences?> = Result.success(null)
  ) : PreferencesRepository {
    override suspend fun getPreferences(userId: String) = result

    override suspend fun savePreferences(preferences: UserPreferences) = Result.success(Unit)
  }

  private fun viewModelWith(
      subjects: TrackedSubjectRepository,
      preferences: PreferencesRepository = FakePreferencesRepository(),
  ) =
      ScheduleImportViewModel(
          ScheduleImporter(eventsRepository),
          auth,
          subjects,
          preferences,
          scheduler,
          savedSignal,
      )

  private fun factoryWith(subjects: TrackedSubjectRepository) =
      ScheduleImportViewModelFactory(
          ScheduleImporter(eventsRepository),
          auth,
          subjects,
          FakePreferencesRepository(),
      )

  private suspend fun decisions() = trackedSubjects.observeDecisions("user-1").first().getOrThrow()

  /** The importer reads on Dispatchers.IO, so wait (bounded) until the import leaves Importing. */
  private fun awaitSettled() {
    val deadline = System.currentTimeMillis() + 5_000
    while (
        viewModel.state.value == ScheduleImportState.Importing &&
            System.currentTimeMillis() < deadline
    ) {
      Thread.sleep(10)
    }
  }
}
