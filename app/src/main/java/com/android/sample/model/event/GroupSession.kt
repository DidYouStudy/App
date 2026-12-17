// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: GitHub Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.event

import java.time.Instant

/**
 * A shared, public study session with membership managed separately from its schedule.
 *
 * @property id stable session identifier assigned by the caller before saving.
 * @property createdBy identifier of the user who created the session and must remain a member.
 * @property memberIds unique identifiers of members, including [createdBy], at most [MAX_MEMBERS].
 *   Callers should pass a stable list and not mutate it afterwards; it is exposed as read-only but
 *   not defensively copied.
 * @property details planned content shared with every [Event] kind.
 * @property createdAt creation time supplied by the caller.
 * @property updatedAt last-edit time, initially [createdAt].
 * @property passwordHash SHA-256 hex digest of the optional password, or `null` for a public
 *   session. It is set at creation and never changed afterwards.
 */
data class GroupSession(
    override val id: String,
    val createdBy: String,
    val memberIds: List<String>,
    override val details: EventDetails,
    override val createdAt: Instant,
    override val updatedAt: Instant = createdAt,
    val passwordHash: String? = null,
) : Event {
  /** True when joining requires a password. */
  val isPrivate: Boolean
    get() = passwordHash != null

  init {
    require(passwordHash == null || passwordHash.isNotBlank()) { "Password hash must not be blank" }
    require(
        passwordHash == null || passwordHash.length <= EventTextLimits.GROUP_SESSION_PASSWORD_HASH
    ) {
      "Password hash must not exceed ${EventTextLimits.GROUP_SESSION_PASSWORD_HASH} characters"
    }
    require(id.isNotBlank()) { "Group session ID must not be blank" }
    require(createdBy.isNotBlank()) { "Creator ID must not be blank" }
    require(memberIds.all { it.isNotBlank() }) { "Member IDs must not be blank" }
    require(createdBy in memberIds) { "Creator must be a member" }
    require(memberIds.distinct().size == memberIds.size) { "Member IDs must be unique" }
    require(memberIds.size <= MAX_MEMBERS) { "Group session must not exceed $MAX_MEMBERS members" }
  }

  /**
   * Returns the member IDs in display order: [createdBy] first, then the other [memberIds] in their
   * stored order. Shared by every screen that lists who is in a session.
   */
  fun orderedMemberIds(): List<String> = listOf(createdBy) + memberIds.filter { it != createdBy }

  companion object {
    /** Maximum number of members allowed in a group session. */
    const val MAX_MEMBERS = 30
  }
}
