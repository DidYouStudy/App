// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model.groupsession

import com.android.sample.model.event.EventFirestoreMapper
import com.android.sample.model.event.GroupSession

/** Maps group sessions to their explicit Firestore wire format. */
internal object GroupSessionFirestoreMapper {
  const val COLLECTION = "groupSessions"

  /** Creation time field; `firestore.rules` requires the server time when a session is created. */
  const val CREATED_AT = "createdAt"

  /** Last-edit time field; `firestore.rules` requires the server time on every creator write. */
  const val UPDATED_AT = "updatedAt"

  /** Creator field; `firestore.rules` forbids changing it. */
  const val CREATED_BY = "createdBy"

  /** Member list field; joining and leaving change only this one. */
  const val MEMBER_IDS = "memberIds"

  /** Optional password hash field; `firestore.rules` forbids changing it after creation. */
  const val PASSWORD_HASH = "passwordHash"

  /** Encodes a session without storing its document ID. */
  fun encode(session: GroupSession): Map<String, Any?> =
      with(session) {
        EventFirestoreMapper.encodeDetails(details) +
            mapOf(
                CREATED_BY to createdBy,
                MEMBER_IDS to memberIds,
                CREATED_AT to EventFirestoreMapper.timestamp(createdAt),
                UPDATED_AT to EventFirestoreMapper.timestamp(updatedAt),
                PASSWORD_HASH to passwordHash,
            )
      }

  /** Decodes a session using its document ID and stored fields. */
  fun decode(id: String, data: Map<String, Any?>): GroupSession = EventFirestoreMapper.decodeData {
    with(EventFirestoreMapper) {
      val memberIds = (data[MEMBER_IDS] as List<*>).map { it as String }
      GroupSession(
          id = id,
          createdBy = data[CREATED_BY] as String,
          memberIds = memberIds,
          details = decodeDetails(data),
          createdAt = instant(data[CREATED_AT]),
          updatedAt = instant(data[UPDATED_AT]),
          // Sessions stored before passwords existed have no field and stay public.
          passwordHash = data[PASSWORD_HASH] as String?,
      )
    }
  }
}
