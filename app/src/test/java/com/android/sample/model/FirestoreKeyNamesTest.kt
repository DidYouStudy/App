// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.model

import com.android.sample.model.event.EventFirestoreMapper
import com.android.sample.model.event.SubjectCatalogFirestoreMapper
import com.android.sample.model.groupsession.GroupSessionFirestoreMapper
import com.android.sample.model.subject.TrackedSubjectFirestoreMapper
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins stored names, so editing a constant cannot silently orphan existing documents. */
class FirestoreKeyNamesTest {
  /** Collection and document names match the paths already in the database. */
  @Test
  fun pathNamesAreUnchanged() {
    assertEquals("users", FirestorePaths.USERS)
    assertEquals("meta", FirestorePaths.META)
    assertEquals("events", EventFirestoreMapper.COLLECTION)
    assertEquals("groupSessions", GroupSessionFirestoreMapper.COLLECTION)
    assertEquals("subjects", SubjectCatalogFirestoreMapper.DOCUMENT)
    assertEquals("trackedSubjects", TrackedSubjectFirestoreMapper.DOCUMENT)
  }

  /** Personal event fields, including the shared dates and those of one checklist entry. */
  @Test
  fun eventFieldNamesAreUnchanged() {
    with(EventFirestoreMapper) {
      assertEquals(
          listOf("ownerId", "createdAt", "updatedAt", "importKey"),
          listOf(OWNER_ID, CREATED_AT, UPDATED_AT, IMPORT_KEY),
      )
      assertEquals(
          listOf("tasks", "text", "completedAt"),
          listOf(TASKS, TASK_TEXT, TASK_COMPLETED_AT),
      )
      assertEquals(
          listOf("type", "subject", "location", "description"),
          listOf(TYPE, SUBJECT, LOCATION, DESCRIPTION),
      )
      assertEquals(listOf("startsAt", "endsAt"), listOf(STARTS_AT, ENDS_AT))
    }
  }

  /** Group session timestamp and membership fields, and subject catalog entry fields. */
  @Test
  fun groupSessionAndCatalogFieldNamesAreUnchanged() {
    assertEquals("createdAt", GroupSessionFirestoreMapper.CREATED_AT)
    assertEquals("updatedAt", GroupSessionFirestoreMapper.UPDATED_AT)
    assertEquals("createdBy", GroupSessionFirestoreMapper.CREATED_BY)
    assertEquals("memberIds", GroupSessionFirestoreMapper.MEMBER_IDS)
    assertEquals("subjects", SubjectCatalogFirestoreMapper.SUBJECTS)
    assertEquals("spelling", SubjectCatalogFirestoreMapper.SPELLING)
    assertEquals("usedAt", SubjectCatalogFirestoreMapper.USED_AT)
  }
}
