// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.groupsession

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import com.android.sample.model.profile.FakeProfileRepository
import com.android.sample.model.profile.UserProfile
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for [ParticipantsSheetController]. */
@OptIn(ExperimentalCoroutinesApi::class)
class ParticipantsSheetControllerTest {
  private val start = Instant.parse("2026-10-28T10:00:00Z")
  private val end = Instant.parse("2026-10-28T12:00:00Z")

  private fun session(
      id: String = "gs-1",
      createdBy: String = "host-1",
      memberIds: List<String> = listOf("member-1", "host-1"),
      subject: String = "Algebra",
  ) =
      GroupSession(
          id = id,
          details =
              EventDetails(
                  type = EventType.STUDY_SESSION,
                  subject = subject,
                  startsAt = start,
                  endsAt = end,
              ),
          createdBy = createdBy,
          memberIds = memberIds,
          createdAt = start,
      )

  @Test
  fun openResolvesProfilesHostFirstAndDismissClearsSheet() = runTest {
    val repo =
        FakeProfileRepository().apply {
          enqueue(
              "host-1",
              Result.success(
                  UserProfile(
                      uid = "host-1",
                      username = "Maya",
                      profilePictureUrl = "https://img/m",
                  )
              ),
          )
          setUsername("member-1", "Alice")
        }
    val sessions = mutableMapOf("gs-1" to session())
    var currentSheet: GroupSessionParticipantsSheetState? = null
    var profileUpdates = 0

    val controller =
        ParticipantsSheetController(
            scope = this,
            profileRepositoryProvider = { repo },
            currentUserId = { "member-1" },
            findSession = { sessions[it] },
            onSheetChanged = { currentSheet = it },
            onProfilesUpdated = { profileUpdates++ },
        )

    controller.open("gs-1")
    advanceUntilIdle()

    val sheet = requireNotNull(currentSheet)
    assertEquals("Algebra", sheet.sessionSubject)
    assertEquals(2, sheet.participantCount)
    assertFalse(sheet.isLoading)
    assertEquals(listOf("host-1", "member-1"), sheet.rows.map { it.userId })
    assertTrue(sheet.rows[0].isHost)
    assertEquals("Maya", sheet.rows[0].username)
    assertEquals("https://img/m", sheet.rows[0].profilePictureUrl)
    assertTrue(sheet.rows[1].isCurrentUser)
    assertEquals("Alice", sheet.rows[1].username)
    assertEquals(2, profileUpdates)
    assertEquals("Maya", controller.profileFor("host-1")?.username)

    controller.dismiss()
    advanceUntilIdle()
    assertNull(currentSheet)
  }

  @Test
  fun marksFailedProfileUnavailableAndMissingProfileUnknown() = runTest {
    val repo =
        FakeProfileRepository().apply {
          enqueue("host-1", Result.failure(RuntimeException("network")))
          enqueue("member-1", Result.success(null))
        }
    val sessions = mutableMapOf("gs-1" to session())
    var currentSheet: GroupSessionParticipantsSheetState? = null

    val controller =
        ParticipantsSheetController(
            scope = this,
            profileRepositoryProvider = { repo },
            currentUserId = { "member-1" },
            findSession = { sessions[it] },
            onSheetChanged = { currentSheet = it },
        )

    controller.open("gs-1")
    advanceUntilIdle()

    val sheet = requireNotNull(currentSheet)
    assertFalse(sheet.isLoading)
    assertTrue(sheet.rows[0].isUnavailable)
    assertNull(sheet.rows[0].username)
    assertFalse(sheet.rows[1].isUnavailable)
    assertNull(sheet.rows[1].username)
  }

  @Test
  fun resetForAuthChangeIgnoresStaleInFlightLookupsAndClosesSheet() = runTest {
    val pendingHost = CompletableDeferred<Result<UserProfile?>>()
    val repo =
        FakeProfileRepository().apply {
          hold("host-1", pendingHost)
          setUsername("member-1", "Alice")
        }
    val sessions = mutableMapOf("gs-1" to session())
    var signedInUser: String? = "member-1"
    var currentSheet: GroupSessionParticipantsSheetState? = null

    val controller =
        ParticipantsSheetController(
            scope = this,
            profileRepositoryProvider = { repo },
            currentUserId = { signedInUser },
            findSession = { sessions[it] },
            onSheetChanged = { currentSheet = it },
        )

    controller.open("gs-1")
    advanceUntilIdle()
    assertTrue(requireNotNull(currentSheet).isLoading)

    signedInUser = null
    controller.resetForAuthChange()
    assertNull(currentSheet)
    assertNull(controller.profileFor("member-1"))

    pendingHost.complete(Result.success(UserProfile(uid = "host-1", username = "Maya")))
    advanceUntilIdle()
    assertNull(currentSheet)
    assertNull(controller.profileFor("host-1"))
  }

  @Test
  fun refreshClosesSheetWhenSessionDisappears() = runTest {
    val repo =
        FakeProfileRepository().apply {
          setUsername("host-1", "Maya")
          setUsername("member-1", "Alice")
        }
    val sessions = mutableMapOf("gs-1" to session())
    var currentSheet: GroupSessionParticipantsSheetState? = null

    val controller =
        ParticipantsSheetController(
            scope = this,
            profileRepositoryProvider = { repo },
            currentUserId = { "member-1" },
            findSession = { sessions[it] },
            onSheetChanged = { currentSheet = it },
        )

    controller.open("gs-1")
    advanceUntilIdle()
    assertTrue(currentSheet != null)

    sessions.remove("gs-1")
    controller.refresh()
    assertNull(currentSheet)
  }

  @Test
  fun prefetchSkipsAlreadyCachedUsers() = runTest {
    val repo = FakeProfileRepository().apply { setUsername("host-1", "Maya") }
    val controller =
        ParticipantsSheetController(
            scope = this,
            profileRepositoryProvider = { repo },
            currentUserId = { "member-1" },
            findSession = { null },
            onSheetChanged = {},
        )

    controller.prefetch(listOf("host-1"))
    advanceUntilIdle()
    controller.prefetch(listOf("host-1"))
    advanceUntilIdle()

    assertEquals(listOf("host-1"), repo.getProfileUserIds)
  }
}
