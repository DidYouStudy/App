// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.groupsession

import com.android.sample.model.event.GroupSession
import com.android.sample.model.profile.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the screen shows of a member; [profilePictureUrl] is null rather than blank. */
internal data class CachedParticipantProfile(
    val username: String,
    val profilePictureUrl: String? = null,
)

/**
 * Owns profile resolution, caching, and roster state for [GroupSessionParticipantsSheet].
 *
 * Shared by ViewModels via composition so host-first ordering, auth-change race protection,
 * in-flight lookup deduplication, and unavailable-profile fallbacks live in one place.
 *
 * @property scope Coroutine scope used to launch profile lookups and sheet updates.
 * @property profileRepositoryProvider Lazy provider for [ProfileRepository] lookups.
 * @property currentUserId Returns the signed-in user's ID, or null when signed out.
 * @property findSession Looks up the latest [GroupSession] snapshot for a given session ID.
 * @property onSheetChanged Called whenever the published [GroupSessionParticipantsSheetState]
 *   changes.
 * @property onProfilesUpdated Called when cached profile display data changes (e.g. host cards).
 */
internal class ParticipantsSheetController(
    private val scope: CoroutineScope,
    private val profileRepositoryProvider: () -> ProfileRepository,
    private val currentUserId: () -> String?,
    private val findSession: (String) -> GroupSession?,
    private val onSheetChanged: (GroupSessionParticipantsSheetState?) -> Unit,
    private val onProfilesUpdated: () -> Unit = {},
) {
  private var authGeneration = 0L
  private var participantsSessionId: String? = null
  /**
   * Profiles that have a username, kept until a refresh or a change of signed-in user. Opening a
   * roster reads its members again, and returning to the screen reads the hosts again.
   */
  private val profilesByUserId = mutableMapOf<String, CachedParticipantProfile>()
  private val profileLookupsInProgress = mutableSetOf<String>()
  private val participantNamesWithoutUsername = mutableMapOf<String, ParticipantNameStatus>()

  /** Returns the cached profile for [userId], or null if none is cached. */
  fun profileFor(userId: String): CachedParticipantProfile? = profilesByUserId[userId]

  /**
   * Opens the participant roster for [sessionId] and refreshes every member's profile.
   *
   * Cached profiles stay visible immediately while fresh reads run in the background.
   */
  fun open(sessionId: String) {
    scope.launch {
      val session = findSession(sessionId) ?: return@launch
      participantsSessionId = sessionId
      participantNamesWithoutUsername.clear()
      // Cached or not. Refreshing then publishes the rows without starting a second read.
      session.orderedMemberIds().forEach(::fetchProfile)
      refresh()
    }
  }

  /**
   * Reads again the members of the open roster whose profile read failed.
   *
   * Members without a stored username are not read again: they would give the same answer.
   */
  fun retryUnavailable() {
    scope.launch {
      participantNamesWithoutUsername.values.removeAll { it == ParticipantNameStatus.UNAVAILABLE }
      // The failed members now have no row and no cache entry, so refresh reads them again.
      refresh()
    }
  }

  /** Closes the roster and discards any missing or failed lookup markers. */
  fun dismiss() {
    scope.launch { clearSheet() }
  }

  /**
   * Synchronizes the open roster with the latest session list: closes it if the session
   * disappeared, fetches uncached member profiles, and republishes the sheet.
   */
  fun refresh() {
    if (participantsSessionId == null) return
    val session = selectedSession()
    if (session == null) {
      clearSheet()
      return
    }
    val memberIds = session.orderedMemberIds()
    // A member who rejoins can retry an unavailable or missing profile.
    participantNamesWithoutUsername.keys.retainAll(memberIds.toSet())
    prefetch(memberIds.filterNot { it in participantNamesWithoutUsername })
    publishSheet()
  }

  /** Prefetches profiles for uncached [userIds] with no lookup already in progress. */
  fun prefetch(userIds: List<String>) {
    userIds.filterNot { it in profilesByUserId }.forEach(::fetchProfile)
  }

  /** Re-reads profiles for [userIds] even when already cached. */
  fun refreshProfiles(userIds: List<String>) {
    userIds.forEach(::fetchProfile)
  }

  /** Clears cached profiles (for example on manual pull-to-refresh). */
  fun clearProfileCache() {
    profilesByUserId.clear()
  }

  /** Invalidates in-flight lookups, clears caches, and closes the sheet when auth changes. */
  fun resetForAuthChange() {
    authGeneration += 1
    profilesByUserId.clear()
    profileLookupsInProgress.clear()
    clearSheet()
  }

  /** Reads one profile unless nobody is signed in or a read for [userId] is already running. */
  private fun fetchProfile(userId: String) {
    if (currentUserId() == null) return
    if (!profileLookupsInProgress.add(userId)) return
    val requestGeneration = authGeneration
    scope.launch { resolveProfile(userId, requestGeneration) }
  }

  /** Applies one profile result and releases its lookup slot for the same sign-in period. */
  private suspend fun resolveProfile(userId: String, requestGeneration: Long) {
    try {
      val result = profileRepositoryProvider().getProfile(userId)
      if (requestGeneration != authGeneration) return

      val profile = result.getOrNull()
      val username = profile?.username?.takeIf { it.isNotBlank() }
      if (username != null) {
        val pictureUrl = profile.profilePictureUrl?.takeIf { it.isNotBlank() }
        profilesByUserId[userId] = CachedParticipantProfile(username, pictureUrl)
        onProfilesUpdated()
        return
      }

      // A failed read says nothing new, so an earlier result stays. A successful one without a
      // username replaces it.
      if (result.isFailure && userId in profilesByUserId) return
      if (profilesByUserId.remove(userId) != null) onProfilesUpdated()

      if (selectedSession()?.orderedMemberIds()?.contains(userId) != true) return
      participantNamesWithoutUsername[userId] =
          if (result.isFailure) ParticipantNameStatus.UNAVAILABLE else ParticipantNameStatus.UNKNOWN
    } finally {
      if (requestGeneration == authGeneration) {
        profileLookupsInProgress.remove(userId)
        publishSheet()
      }
    }
  }

  /**
   * Resolves the selection against the latest unfiltered sessions so joins and leaves reach the
   * open sheet.
   */
  private fun selectedSession(): GroupSession? = participantsSessionId?.let(findSession)

  /** Publishes resolved rows in membership order with the host pinned to the top. */
  private fun publishSheet() {
    val session = selectedSession() ?: return
    val orderedIds = session.orderedMemberIds()
    val signedInUserId = currentUserId()
    val rows = orderedIds.mapNotNull { userId ->
      val profile = profilesByUserId[userId]
      val username = profile?.username
      val status = participantNamesWithoutUsername[userId]
      if (username == null && status == null) return@mapNotNull null
      GroupSessionParticipant(
          userId = userId,
          username = username,
          isHost = userId == session.createdBy,
          isCurrentUser = userId == signedInUserId,
          isUnavailable = username == null && status == ParticipantNameStatus.UNAVAILABLE,
          profilePictureUrl = profile?.profilePictureUrl,
      )
    }
    onSheetChanged(
        GroupSessionParticipantsSheetState(
            sessionSubject = session.details.subject,
            participantCount = orderedIds.size,
            rows = rows,
        )
    )
  }

  /** Clears the active selection and any failure/missing markers scoped to that sheet. */
  private fun clearSheet() {
    participantsSessionId = null
    participantNamesWithoutUsername.clear()
    onSheetChanged(null)
  }

  private enum class ParticipantNameStatus {
    UNKNOWN,
    UNAVAILABLE,
  }
}
