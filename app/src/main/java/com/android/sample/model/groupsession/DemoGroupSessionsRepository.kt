// Co-authored-by: Gemini 4 Neon
package com.android.sample.model.groupsession

import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Generates 80 deterministic dummy group sessions spread across the EPFL campus (excluding STCC)
 * for live demos:
 * - 40 start tomorrow, 40 start next week (7–10 days from today).
 * - 17 have subject `"Analysis I"`, with only one (`"AAC 0 06"` in AAC) within 350 m of STCC and
 *   the remaining 16 placed in buildings at least 400 m away from STCC.
 * - 63 cover other EPFL subjects across 63 distinct non-STCC buildings.
 */
object DemoGroupSessionCatalog {
  private const val ANALYSIS_I = "Analysis I"

  /** Synthetic UID for the demo student "Bob" who joins newly created group sessions. */
  const val DEMO_BOB_USER_ID = "demo-user-bob"

  /** Delay before Bob joins the pre-filled group session during a live demo. */
  const val DEFAULT_BOB_JOIN_DELAY_MILLIS = 3_000L

  /** Subject of the pre-filled demo group session that Bob automatically joins. */
  const val PREFILLED_GROUP_SESSION_SUBJECT = ANALYSIS_I

  /** Location of the pre-filled demo group session that Bob automatically joins. */
  const val PREFILLED_GROUP_SESSION_LOCATION = "STCC 0 7326"

  /** Deterministic dummy student profiles keyed by UID so host and member names display cleanly. */
  val demoUsernames: Map<String, String> =
      mapOf(
          "demo-user-01" to "Alex",
          "demo-user-02" to "Sophie",
          "demo-user-03" to "Lucas",
          "demo-user-04" to "Emma",
          "demo-user-05" to "Noah",
          "demo-user-06" to "Chloé",
          "demo-user-07" to "Léo",
          "demo-user-08" to "Mia",
          "demo-user-09" to "Hugo",
          "demo-user-10" to "Léa",
          "demo-user-11" to "Nathan",
          "demo-user-12" to "Clara",
          "demo-user-13" to "Théo",
          "demo-user-14" to "Camille",
          "demo-user-15" to "Julien",
          "demo-user-16" to "Inès",
          "demo-user-17" to "Mathis",
          "demo-user-18" to "Elena",
          "demo-user-19" to "Romain",
          "demo-user-20" to "Zoé",
          DEMO_BOB_USER_ID to "Bob",
      )

  private val demoUserIds: List<String> = demoUsernames.keys.filterNot { it == DEMO_BOB_USER_ID }

  /**
   * 17 rooms for Analysis I: index 0 is in AAC (within 350 m of STCC); indices 1..16 are all in
   * non-STCC buildings at least 400 m from STCC.
   */
  private val analysisRooms: List<String> =
      listOf(
          "AAC 0 06", // AAC (204m–262m from STCC)
          "BI A0 397", // BI (408m)
          "ELG 019", // ELG (437m)
          "INF 017", // INF (444m)
          "INM 011", // INM (443m)
          "ELH 010", // ELH (445m)
          "CH A0 365", // CH (453m)
          "INN 011", // INN (452m)
          "CH B2 355", // CHB (474m)
          "BC 01", // BC (472m)
          "ELL 020", // ELL (482m)
          "INJ 032", // INJ (498m)
          "INR 019", // INR (508m)
          "BS 150", // BS (531m)
          "PPH 022", // PPH (545m)
          "Auditoire BCH2", // BCH (655m)
          "BC 02", // BC (489m)
      )

  /** 63 rooms across non-STCC buildings spread across the entire EPFL campus. */
  private val otherRooms: List<String> =
      listOf(
          "AAB 0 26",
          "AAC 0 08",
          "AAD 0 01",
          "AI 0111",
          "AN 0 109",
          "BC 03",
          "BC 04",
          "Auditoire CM2",
          "BC 010",
          "BI A0 398",
          "BM 0128",
          "BP 0223",
          "BS 160",
          "Auditoire CE1",
          "CH A0 376",
          "CH B3 30",
          "Auditoire CM1",
          "Auditoire CO1",
          "DIA 003",
          "Auditoire ELA1",
          "ELB 011",
          "ELD 016",
          "ELG 022",
          "ELH 014",
          "ELL 038",
          "GA 0 10",
          "GC A1 416",
          "GC B3 30",
          "GC C3 30",
          "GC D0 386",
          "GR A3 30",
          "GR B0 01",
          "GR C0 01",
          "INF 018",
          "INM 012",
          "INN 033",
          "INR 021",
          "LE 0 11",
          "MA A1 10",
          "MA B1 11",
          "Auditoire ME31",
          "ME B3 31",
          "MXC 010",
          "MXD 014",
          "MXE 010",
          "Auditoire MXF1",
          "MXH 012",
          "Auditoire CM3",
          "PH A0 392",
          "PH H3 31",
          "AAC 0 14",
          "PPH 033",
          "AAC 0 20",
          "QIG 0 103",
          "RLC E1 240",
          "Auditoire SG1",
          "SKIL 0 01",
          "SOS2 0 112",
          "SV 0513",
          "TCV 027",
          "GC A0 001",
          "GC A0 002",
          "ZP 0 DEM",
      )

  private val otherSubjects: List<String> =
      listOf(
          "Linear Algebra",
          "Algorithms",
          "Computer Architecture",
          "Physics I",
          "Discrete Mathematics",
          "Software Engineering",
          "Databases",
          "Machine Learning",
          "Probability & Statistics",
          "Operating Systems",
          "Signals & Systems",
          "Thermodynamics",
          "Organic Chemistry",
          "Numerical Methods",
          "Quantum Mechanics",
      )

  private val analysisDescriptions: List<String> =
      listOf(
          "Reviewing series, limits, and convergence proofs together.",
          "Working through past Analysis I midterm and final problems.",
          "Practicing Taylor expansions and improper integrals.",
          "Going over continuity, differentiability, and key theorems.",
          "Solving the weekly Analysis I exercise sheet step by step.",
      )

  private val otherDescriptions: List<String> =
      listOf(
          "Collaborative review of lecture notes and problem sets.",
          "Focused exam prep session — bring your exercises and questions!",
          "Working through weekly problem sheets together.",
          "Quiet study group with short breaks to compare solutions.",
          "Preparing summaries and solving past exam papers.",
      )

  private val startTimes: List<LocalTime> =
      listOf(
          LocalTime.of(10, 0),
          LocalTime.of(11, 0),
          LocalTime.of(13, 15),
          LocalTime.of(14, 0),
          LocalTime.of(15, 0),
          LocalTime.of(16, 0),
          LocalTime.of(17, 15),
          LocalTime.of(18, 0),
      )

  /** Builds the 80 deterministic dummy [GroupSession] instances relative to [clock]. */
  fun buildSessions(clock: Clock = Clock.systemDefaultZone()): List<GroupSession> {
    val zone = clock.zone
    val today = LocalDate.now(clock)
    val tomorrow = today.plusDays(1)
    val now = clock.instant()
    val sessions = mutableListOf<GroupSession>()

    // 17 Analysis I sessions: 9 tomorrow (including AAC 0 06) + 8 next week.
    analysisRooms.forEachIndexed { index, room ->
      val date = if (index < 9) tomorrow else today.plusDays(7L + (index - 9) % 4)
      val startTime = if (index == 0) LocalTime.of(10, 0) else startTimes[index % startTimes.size]
      val durationMinutes = if (index % 2 == 0) 120L else 90L
      val startsAt = date.atTime(startTime).atZone(zone).toInstant()
      val endsAt = startsAt.plusSeconds(durationMinutes * 60)
      sessions +=
          buildSession(
              index = index,
              id = "demo-session-analysis-${index + 1}",
              subject = ANALYSIS_I,
              room = room,
              description = analysisDescriptions[index % analysisDescriptions.size],
              startsAt = startsAt,
              endsAt = endsAt,
              now = now,
          )
    }

    // 63 other sessions: 31 tomorrow + 32 next week -> grand total 40 tomorrow + 40 next week.
    otherRooms.forEachIndexed { index, room ->
      val date = if (index < 31) tomorrow else today.plusDays(7L + (index - 31) % 4)
      val startTime = startTimes[(index + 3) % startTimes.size]
      val durationMinutes = if (index % 3 == 0) 120L else 90L
      val startsAt = date.atTime(startTime).atZone(zone).toInstant()
      val endsAt = startsAt.plusSeconds(durationMinutes * 60)
      sessions +=
          buildSession(
              index = index + analysisRooms.size,
              id = "demo-session-campus-${index + 1}",
              subject = otherSubjects[index % otherSubjects.size],
              room = room,
              description = otherDescriptions[index % otherDescriptions.size],
              startsAt = startsAt,
              endsAt = endsAt,
              now = now,
          )
    }

    return sessions
  }

  private fun buildSession(
      index: Int,
      id: String,
      subject: String,
      room: String,
      description: String,
      startsAt: Instant,
      endsAt: Instant,
      now: Instant,
  ): GroupSession {
    val hostId = demoUserIds[index % demoUserIds.size]
    val memberCount = 1 + (index % 4)
    val members =
        (0 until memberCount).map { offset -> demoUserIds[(index + offset) % demoUserIds.size] }
    val type =
        if (index == 0 || index % 4 != 0) EventType.STUDY_SESSION else EventType.EXERCISE_SESSION
    return GroupSession(
        id = id,
        createdBy = hostId,
        memberIds = members,
        details =
            EventDetails(
                type = type,
                subject = subject,
                startsAt = startsAt,
                endsAt = endsAt,
                location = room,
                description = description,
            ),
        createdAt = now,
        updatedAt = now,
    )
  }
}

/**
 * Decorator around a real [GroupSessionsRepository] that merges the 80 in-memory demo sessions into
 * [observeSessions], handles [getSession], [joinSession], and [leaveSession] for them locally
 * without writing dummy records to Firestore, and has the demo user "Bob" automatically join newly
 * created group sessions after [bobJoinDelayMillis].
 */
class DemoGroupSessionsRepository(
    private val delegate: GroupSessionsRepository,
    clock: Clock = Clock.systemDefaultZone(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val bobJoinDelayMillis: Long = DemoGroupSessionCatalog.DEFAULT_BOB_JOIN_DELAY_MILLIS,
) : GroupSessionsRepository {
  private val demoSessions =
      MutableStateFlow(DemoGroupSessionCatalog.buildSessions(clock).associateBy { it.id })
  private val extraMembersBySessionId = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
  private val scheduledBobSessionIds = Collections.synchronizedSet(mutableSetOf<String>())

  override fun observeSessions(endingAfter: Instant): Flow<Result<List<GroupSession>>> =
      combine(delegate.observeSessions(endingAfter), demoSessions, extraMembersBySessionId) {
          remoteResult,
          demos,
          extras ->
        val activeDemos = demos.values.filter { it.details.endsAt.isAfter(endingAfter) }
        remoteResult.map { remoteSessions ->
          val enrichedRemote = remoteSessions.map { withExtraMembers(it, extras) }
          (enrichedRemote + activeDemos).sortedWith(
              compareBy<GroupSession> { it.details.startsAt }
                  .thenBy { it.details.endsAt }
                  .thenBy { it.id }
          )
        }
      }

  override fun newSessionId(): String = delegate.newSessionId()

  override suspend fun getSession(sessionId: String): Result<GroupSession> =
      demoSessions.value[sessionId]?.let { Result.success(it) }
          ?: delegate.getSession(sessionId).map {
            withExtraMembers(it, extraMembersBySessionId.value)
          }

  override suspend fun saveSession(userId: String, session: GroupSession): Result<Unit> {
    val result = delegate.saveSession(userId, session)
    if (
        result.isSuccess &&
            session.createdAt == session.updatedAt &&
            isPrefilledGroupSession(session) &&
            scheduledBobSessionIds.add(session.id)
    ) {
      scope.launch {
        delay(bobJoinDelayMillis)
        if (session.id in scheduledBobSessionIds) {
          extraMembersBySessionId.update { current ->
            val members = current[session.id].orEmpty() + DemoGroupSessionCatalog.DEMO_BOB_USER_ID
            current + (session.id to members)
          }
        }
      }
    }
    return result
  }

  /** Returns whether [session] matches the pre-filled demo group session preset. */
  private fun isPrefilledGroupSession(session: GroupSession): Boolean =
      session.details.subject == DemoGroupSessionCatalog.PREFILLED_GROUP_SESSION_SUBJECT &&
          session.details.location == DemoGroupSessionCatalog.PREFILLED_GROUP_SESSION_LOCATION

  override suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
    val result = delegate.deleteSession(userId, sessionId)
    if (result.isSuccess) {
      scheduledBobSessionIds.remove(sessionId)
      extraMembersBySessionId.update { it - sessionId }
    }
    return result
  }

  private fun withExtraMembers(
      session: GroupSession,
      extras: Map<String, Set<String>>,
  ): GroupSession {
    val extraIds = extras[session.id] ?: return session
    return session.copy(memberIds = (session.memberIds + extraIds).distinct())
  }

  override suspend fun joinSession(userId: String, sessionId: String): Result<Unit> {
    if (sessionId !in demoSessions.value) return delegate.joinSession(userId, sessionId)
    demoSessions.update { map ->
      val existing = map[sessionId] ?: return@update map
      if (userId in existing.memberIds) map
      else map + (sessionId to existing.copy(memberIds = existing.memberIds + userId))
    }
    return Result.success(Unit)
  }

  override suspend fun leaveSession(userId: String, sessionId: String): Result<Unit> {
    if (sessionId !in demoSessions.value) return delegate.leaveSession(userId, sessionId)
    demoSessions.update { map ->
      val existing = map[sessionId] ?: return@update map
      map + (sessionId to existing.copy(memberIds = existing.memberIds.filterNot { it == userId }))
    }
    return Result.success(Unit)
  }
}
