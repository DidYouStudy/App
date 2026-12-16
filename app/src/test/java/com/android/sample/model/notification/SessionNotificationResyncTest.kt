// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5
package com.android.sample.model.notification

import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.event.InMemoryEventsRepository
import com.android.sample.model.event.PersonalEvent
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.ui.auth.TestAuthRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests that the resync rebuilds the notifications from the signed-in user's stored events. */
class SessionNotificationResyncTest {
  private val now = Instant.parse("2026-10-28T12:00:00Z")
  private val clock = Clock.fixed(now, ZoneOffset.UTC)
  private val horizonEnd = now.plus(SessionNotificationScheduler.HORIZON)

  private val auth = TestAuthRepository()
  private val events = InMemoryEventsRepository()
  private val preferences = StoredPreferences()
  private val scheduler = FakeSessionNotificationScheduler()

  /** Returns a resync over the fakes of this test, reading events from [eventsRepository]. */
  private fun resync(eventsRepository: EventsRepository = events) =
      SessionNotificationResync(auth, eventsRepository, preferences, scheduler, clock)

  /** Signs Alice in. */
  private fun signIn() {
    auth.currentUser.value = UserAccount("alice", "alice@example.com", "Alice")
  }

  /** Builds one of Alice's events, from [start] to [end]. */
  private fun event(id: String, start: Instant, end: Instant) =
      PersonalEvent(
          id = id,
          ownerId = "alice",
          details = EventDetails(EventType.STUDY_SESSION, "Algebra", start, end),
          createdAt = Instant.EPOCH,
      )

  /** With nobody signed in, every notification is cancelled and nothing is scheduled. */
  @Test
  fun cancelsEverythingWhenNobodyIsSignedIn() = runTest {
    resync().resync()

    assertEquals(1, scheduler.cancelAllCount)
    assertTrue(scheduler.rescheduled.isEmpty())
    assertTrue(scheduler.refreshDelays.isEmpty())
  }

  /**
   * The events read are those in progress or starting before the horizon ends, plus its margin of
   * an hour; past ones and later ones are left out. The next refresh is a full interval away.
   */
  @Test
  fun reschedulesTheEventsAroundTheHorizon() = runTest {
    signIn()
    val stored = UserPreferences(userId = "alice", breakFrequencyMinutes = 30)
    preferences.stored = stored
    val hour = Duration.ofHours(1)
    events.saveEvent(
        event("past", now.minus(hour.multipliedBy(4)), now.minus(hour.multipliedBy(2)))
    )
    events.saveEvent(event("in-progress", now.minus(hour), now.plus(hour)))
    events.saveEvent(
        event("tomorrow", now.plus(Duration.ofDays(1)), now.plus(Duration.ofDays(1)).plus(hour))
    )
    events.saveEvent(event("at-horizon", horizonEnd.plusSeconds(300), horizonEnd.plus(hour)))
    events.saveEvent(
        event("later", horizonEnd.plus(hour.multipliedBy(2)), horizonEnd.plus(hour.multipliedBy(3)))
    )

    resync().resync()

    val call = scheduler.rescheduled.single()
    assertEquals(listOf("in-progress", "tomorrow", "at-horizon"), call.events.map { it.id })
    assertEquals(stored, call.preferences)
    // Each refresh asked for replaces the previous one: the last one is in force.
    assertEquals(SessionNotificationScheduler.REFRESH_INTERVAL, scheduler.refreshDelays.last())
  }

  /** A user without stored preferences gets the default ones. */
  @Test
  fun usesTheDefaultPreferencesWhenNoneAreStored() = runTest {
    signIn()

    resync().resync()

    assertEquals(UserPreferences(userId = "alice"), scheduler.rescheduled.single().preferences)
  }

  /**
   * When the events cannot be read, the notifications already scheduled are left alone and a retry
   * is asked for soon.
   */
  @Test
  fun keepsTheNotificationsWhenTheEventsCannotBeRead() = runTest {
    signIn()
    val unreadable =
        object : EventsRepository by InMemoryEventsRepository() {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> =
              flowOf(Result.failure(IllegalStateException("Offline")))
        }

    resync(unreadable).resync()

    assertTrue(scheduler.rescheduled.isEmpty())
    assertEquals(0, scheduler.cancelAllCount)
    assertEquals(SessionNotificationScheduler.RETRY_INTERVAL, scheduler.refreshDelays.last())
  }

  /** A repository that throws does not make the resync throw, and changes nothing. */
  @Test
  fun doesNotThrowWhenTheRepositoryThrows() = runTest {
    signIn()
    val throwing =
        object : EventsRepository by InMemoryEventsRepository() {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> = flow { throw IllegalStateException("Broken") }
        }

    resync(throwing).resync()

    assertTrue(scheduler.rescheduled.isEmpty())
    assertEquals(0, scheduler.cancelAllCount)
  }

  /**
   * A read that never answers ends the resync without changing the notifications, leaves a retry
   * soon, and frees the next resync to run.
   */
  @Test
  fun aStalledReadTimesOutAndLetsTheNextResyncRun() = runTest {
    signIn()
    val stalled =
        object : EventsRepository by InMemoryEventsRepository() {
          override fun observeEvents(
              ownerId: String,
              from: Instant,
              to: Instant,
          ): Flow<Result<List<PersonalEvent>>> = flow { awaitCancellation() }
        }

    resync(stalled).resync()

    assertTrue(scheduler.rescheduled.isEmpty())
    assertEquals(0, scheduler.cancelAllCount)
    assertEquals(SessionNotificationScheduler.RETRY_INTERVAL, scheduler.refreshDelays.last())

    resync().resync()

    assertEquals(1, scheduler.rescheduled.size)
  }

  /** Preferences kept in memory; [stored] is what every read returns. */
  private class StoredPreferences(var stored: UserPreferences? = null) : PreferencesRepository {
    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(stored)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> =
        Result.success(Unit)
  }
}
