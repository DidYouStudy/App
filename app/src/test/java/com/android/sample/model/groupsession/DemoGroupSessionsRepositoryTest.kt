// Co-authored-by: Gemini 4 Neon
package com.android.sample.model.groupsession

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoGroupSessionsRepositoryTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val fixedInstant = Instant.parse("2026-12-17T10:00:00Z")
  private val fixedClock = Clock.fixed(fixedInstant, zone)

  /** Catalog builds 80 non-STCC sessions split 40 tomorrow / 40 next week with 17 Analysis I. */
  @Test
  fun buildSessions_meetsCountTimingSubjectAndRoomConstraints() {
    val sessions = DemoGroupSessionCatalog.buildSessions(fixedClock)
    val today = LocalDate.now(fixedClock)
    val tomorrow = today.plusDays(1)

    assertEquals(80, sessions.size)
    assertTrue(sessions.none { it.details.location?.startsWith("STCC") == true })

    val tomorrowCount = sessions.count {
      it.details.startsAt.atZone(zone).toLocalDate() == tomorrow
    }
    val nextWeekCount = sessions.count {
      val date = it.details.startsAt.atZone(zone).toLocalDate()
      !date.isBefore(today.plusDays(7)) && !date.isAfter(today.plusDays(10))
    }
    assertEquals(40, tomorrowCount)
    assertEquals(40, nextWeekCount)

    assertTrue(
        sessions.all {
          !it.details.startsAt.atZone(zone).toLocalTime().isBefore(LocalTime.of(10, 0))
        }
    )

    val analysisSessions = sessions.filter { it.details.subject == "Analysis I" }
    assertEquals(17, analysisSessions.size)
    assertEquals("AAC 0 06", analysisSessions.first().details.location)
    assertEquals(tomorrow, analysisSessions.first().details.startsAt.atZone(zone).toLocalDate())
    assertEquals(
        LocalTime.of(10, 0),
        analysisSessions.first().details.startsAt.atZone(zone).toLocalTime(),
    )

    assertTrue(DemoGroupSessionCatalog.demoUsernames.values.none { it.contains(" ") })
  }

  /** observeSessions merges remote and active demo sessions sorted by start, end, and ID. */
  @Test
  fun observeSessions_mergesRemoteAndActiveDemoSessionsSorted() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val remoteStart = Instant.parse("2026-12-18T08:00:00Z")
    val remote =
        GroupSession(
            id = "remote-1",
            createdBy = "real-user",
            memberIds = listOf("real-user"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Algorithms",
                    startsAt = remoteStart,
                    endsAt = remoteStart.plusSeconds(3600),
                    location = "STCC 0 7326",
                ),
            createdAt = fixedInstant,
            updatedAt = fixedInstant,
        )
    delegate.saveSession("real-user", remote)
    val repo = DemoGroupSessionsRepository(delegate, fixedClock)

    val all = repo.observeSessions(fixedInstant).first().getOrThrow()
    assertEquals(81, all.size)
    assertEquals("remote-1", all.first().id)

    val farFuture = Instant.parse("2027-01-01T00:00:00Z")
    val none = repo.observeSessions(farFuture).first().getOrThrow()
    assertTrue(none.isEmpty())
  }

  /** observeSessions forwards failures emitted by the delegate repository. */
  @Test
  fun observeSessions_propagatesDelegateFailure() = runTest {
    val failingDelegate =
        object : GroupSessionsRepository by InMemoryGroupSessionsRepository() {
          override fun observeSessions(endingAfter: Instant): Flow<Result<List<GroupSession>>> =
              flowOf(Result.failure(IllegalStateException("boom")))
        }
    val repo = DemoGroupSessionsRepository(failingDelegate, fixedClock)

    val result = repo.observeSessions(fixedInstant).first()
    assertTrue(result.isFailure)
  }

  /** getSession returns demo sessions locally and delegates non-demo IDs to the delegate. */
  @Test
  fun getSession_resolvesDemoLocallyAndDelegatesRemote() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val repo = DemoGroupSessionsRepository(delegate, fixedClock)

    val demo = repo.getSession("demo-session-analysis-1").getOrThrow()
    assertEquals("Analysis I", demo.details.subject)
    assertEquals("AAC 0 06", demo.details.location)

    val missing = repo.getSession("non-existent-id")
    assertTrue(missing.isFailure)
  }

  /** joinSession and leaveSession update demo session membership in memory and are idempotent. */
  @Test
  fun joinAndLeaveSession_updatesDemoMembershipInMemory() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val repo = DemoGroupSessionsRepository(delegate, fixedClock)
    val demoId = "demo-session-analysis-1"

    assertTrue(repo.joinSession("current-user", demoId).isSuccess)
    assertTrue("current-user" in repo.getSession(demoId).getOrThrow().memberIds)

    // Joining a second time does not duplicate the member.
    assertTrue(repo.joinSession("current-user", demoId).isSuccess)
    assertEquals(1, repo.getSession(demoId).getOrThrow().memberIds.count { it == "current-user" })

    assertTrue(repo.leaveSession("current-user", demoId).isSuccess)
    assertFalse("current-user" in repo.getSession(demoId).getOrThrow().memberIds)
  }

  /**
   * newSessionId, saveSession, deleteSession, joinSession, and leaveSession delegate remote IDs.
   */
  @Test
  fun remoteOperations_delegateToUnderlyingRepository() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val repo = DemoGroupSessionsRepository(delegate)
    val id = repo.newSessionId()
    val start = Instant.parse("2026-12-19T12:00:00Z")
    val session =
        GroupSession(
            id = id,
            createdBy = "host-1",
            memberIds = listOf("host-1"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Physics",
                    startsAt = start,
                    endsAt = start.plusSeconds(3600),
                ),
            createdAt = fixedInstant,
            updatedAt = fixedInstant,
        )

    assertTrue(repo.saveSession("host-1", session).isSuccess)
    assertTrue(repo.joinSession("guest-1", id).isSuccess)
    assertTrue("guest-1" in delegate.getSession(id).getOrThrow().memberIds)
    assertTrue(repo.leaveSession("guest-1", id).isSuccess)
    assertFalse("guest-1" in delegate.getSession(id).getOrThrow().memberIds)
    assertTrue(repo.deleteSession("host-1", id).isSuccess)
    assertTrue(delegate.getSession(id).isFailure)
  }

  /** Creating a new group session causes Bob to join after 3 seconds in observe and getSession. */
  @Test
  fun saveSession_newSession_bobJoinsAfterThreeSeconds() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val repo = DemoGroupSessionsRepository(delegate, fixedClock, scope = this)
    val id = repo.newSessionId()
    val start = Instant.parse("2026-12-18T12:00:00Z")
    val session =
        GroupSession(
            id = id,
            createdBy = "host-1",
            memberIds = listOf("host-1"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Analysis I",
                    startsAt = start,
                    endsAt = start.plusSeconds(3600),
                    location = "STCC 0 7326",
                ),
            createdAt = fixedInstant,
            updatedAt = fixedInstant,
        )

    assertTrue(repo.saveSession("host-1", session).isSuccess)

    advanceTimeBy(2_999L)
    runCurrent()
    assertFalse(
        DemoGroupSessionCatalog.DEMO_BOB_USER_ID in repo.getSession(id).getOrThrow().memberIds
    )

    advanceTimeBy(1L)
    runCurrent()
    assertTrue(
        DemoGroupSessionCatalog.DEMO_BOB_USER_ID in repo.getSession(id).getOrThrow().memberIds
    )
    val observed = repo.observeSessions(fixedInstant).first().getOrThrow().first { it.id == id }
    assertTrue(DemoGroupSessionCatalog.DEMO_BOB_USER_ID in observed.memberIds)
  }

  /** Non-prefilled or edited sessions do not schedule Bob, and deleting cancels a pending join. */
  @Test
  fun saveSession_nonPrefilledOrEditDoesNotScheduleBob_andDeleteCancelsPendingJoin() = runTest {
    val delegate = InMemoryGroupSessionsRepository()
    val repo = DemoGroupSessionsRepository(delegate, fixedClock, scope = this)
    val start = Instant.parse("2026-12-18T14:00:00Z")
    val edited =
        GroupSession(
            id = "edited-1",
            createdBy = "host-1",
            memberIds = listOf("host-1"),
            details =
                EventDetails(
                    type = EventType.STUDY_SESSION,
                    subject = "Analysis I",
                    startsAt = start,
                    endsAt = start.plusSeconds(3600),
                    location = "STCC 0 7326",
                ),
            createdAt = fixedInstant,
            updatedAt = fixedInstant.plusSeconds(60),
        )
    assertTrue(repo.saveSession("host-1", edited).isSuccess)

    val otherSubject =
        edited.copy(
            id = "other-subject-1",
            details = edited.details.copy(subject = "Algorithms"),
            createdAt = fixedInstant,
            updatedAt = fixedInstant,
        )
    assertTrue(repo.saveSession("host-1", otherSubject).isSuccess)

    val otherLocation =
        edited.copy(
            id = "other-location-1",
            details = edited.details.copy(location = "CO 021"),
            createdAt = fixedInstant,
            updatedAt = fixedInstant,
        )
    assertTrue(repo.saveSession("host-1", otherLocation).isSuccess)

    val deleted = edited.copy(id = "deleted-1", createdAt = fixedInstant, updatedAt = fixedInstant)
    assertTrue(repo.saveSession("host-1", deleted).isSuccess)
    advanceTimeBy(1_000L)
    runCurrent()
    assertTrue(repo.deleteSession("host-1", "deleted-1").isSuccess)

    advanceTimeBy(3_000L)
    runCurrent()
    assertFalse(
        DemoGroupSessionCatalog.DEMO_BOB_USER_ID in
            repo.getSession("edited-1").getOrThrow().memberIds
    )
    assertFalse(
        DemoGroupSessionCatalog.DEMO_BOB_USER_ID in
            repo.getSession("other-subject-1").getOrThrow().memberIds
    )
    assertFalse(
        DemoGroupSessionCatalog.DEMO_BOB_USER_ID in
            repo.getSession("other-location-1").getOrThrow().memberIds
    )
  }
}
