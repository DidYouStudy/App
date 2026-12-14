// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.FirestorePaths
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Emulator tests for Firestore rules under `users/{userId}/studyLogs/{eventId}`. */
@RunWith(AndroidJUnit4::class)
class StudyLogRulesEmulatorTest {
  private lateinit var app: FirebaseApp
  private lateinit var auth: FirebaseAuth
  private lateinit var db: FirebaseFirestore
  private lateinit var uid: String

  @Before
  fun setup() = runBlocking {
    val name = "study-log-rules-${UUID.randomUUID()}"
    app =
        FirebaseApp.initializeApp(
            ApplicationProvider.getApplicationContext(),
            FirebaseOptions.Builder()
                .setProjectId("demo-didyoustudy")
                .setApplicationId("1:123:android:studylogrules")
                .setApiKey("fake-${UUID.randomUUID()}")
                .build(),
            name,
        )
    auth = FirebaseAuth.getInstance(app)
    auth.useEmulator("10.0.2.2", 9099)
    db = FirebaseFirestore.getInstance(app)
    db.useEmulator("10.0.2.2", 8080)
    uid =
        auth
            .createUserWithEmailAndPassword("$name@example.test", "EmulatorOnly123!")
            .await()
            .user!!
            .uid
  }

  @After
  fun cleanup() = runBlocking {
    if (::db.isInitialized) {
      db.terminate().await()
      db.clearPersistence().await()
    }
    if (::auth.isInitialized) auth.signOut()
    if (::app.isInitialized) app.delete()
  }

  private fun doc(id: String = "log") =
      db.collection(FirestorePaths.USERS)
          .document(uid)
          .collection(StudyLogFirestoreFields.COLLECTION)
          .document(id)

  private fun ts(seconds: Long) = Timestamp(seconds, 0)

  private fun openInterval(start: Long) =
      mapOf(
          StudyLogFirestoreFields.STARTED_AT to ts(start),
          StudyLogFirestoreFields.ENDED_AT to null,
      )

  private fun closedInterval(start: Long, end: Long) =
      mapOf(
          StudyLogFirestoreFields.STARTED_AT to ts(start),
          StudyLogFirestoreFields.ENDED_AT to ts(end),
      )

  private fun task(number: Int) =
      mapOf(
          StudyLogFirestoreFields.TASK_TEXT to "task $number",
          StudyLogFirestoreFields.TASK_COMPLETED_AT to null,
      )

  private fun validLog(
      intervals: List<Map<String, Any?>> = emptyList(),
      tasks: List<Map<String, Any?>> = emptyList(),
      subject: Any? = absent,
      comment: Any? = absent,
  ): Map<String, Any?> = buildMap {
    put(StudyLogFirestoreFields.EVENT_TYPE, "STUDY_SESSION")
    if (subject !== absent) put(StudyLogFirestoreFields.SUBJECT, subject)
    put(StudyLogFirestoreFields.PLANNED_START, ts(1_796_115_600))
    put(StudyLogFirestoreFields.PLANNED_END, ts(1_796_122_800))
    put(StudyLogFirestoreFields.INTERVALS, intervals)
    put(StudyLogFirestoreFields.TASKS, tasks)
    if (comment !== absent) put(StudyLogFirestoreFields.COMMENT, comment)
  }

  private suspend fun writeAndRead(
      reference: com.google.firebase.firestore.DocumentReference,
      expected: Map<String, Any?>,
  ) {
    reference.set(expected).await()
    assertEquals(expected, reference.get(Source.SERVER).await().data)
  }

  private suspend fun writeLogThroughTransitions(
      reference: com.google.firebase.firestore.DocumentReference,
      count: Int,
      subject: Any? = absent,
  ): List<Map<String, Any?>> {
    var intervals = listOf(openInterval(1_796_115_600))
    reference.set(validLog(intervals = intervals, subject = subject)).await()
    for (index in 0 until count - 1) {
      val start = 1_796_115_600 + index * 60L
      intervals = intervals.dropLast(1) + closedInterval(start, start + 30)
      reference.set(validLog(intervals = intervals, subject = subject)).await()
      intervals = intervals + openInterval(start + 60)
      reference.set(validLog(intervals = intervals, subject = subject)).await()
    }
    return intervals
  }

  /** The owner can create comment-only and task-only logs and read their stored values. */
  @Test
  fun ownerCreatesCommentOnlyAndTasksOnlyLogs() = runBlocking {
    writeAndRead(doc("comment"), validLog(comment = "review chapter 1"))
    writeAndRead(doc("tasks"), validLog(tasks = listOf(task(1), task(2))))
  }

  /** The owner can create open logs with an absent or null subject. */
  @Test
  fun ownerCreatesOpenLogsWithOptionalSubjects() = runBlocking {
    writeAndRead(doc("absent"), validLog(intervals = listOf(openInterval(1_796_115_600))))
    writeAndRead(
        doc("null"),
        validLog(intervals = listOf(openInterval(1_796_115_600)), subject = null),
    )
  }

  /** The owner can close, pause, resume, and close intervals in order. */
  @Test
  fun ownerClosesAndAppendsIntervals() = runBlocking {
    val emptyHistory = doc("empty-history")
    writeAndRead(emptyHistory, validLog(comment = "before start"))
    writeAndRead(
        emptyHistory,
        validLog(comment = "before start", intervals = listOf(openInterval(1_796_115_600))),
    )

    val reference = doc()
    val firstOpen = validLog(intervals = listOf(openInterval(1_796_115_600)))
    writeAndRead(reference, firstOpen)
    val firstClosed = validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_960)))
    writeAndRead(reference, firstClosed)
    val resumed =
        validLog(
            intervals =
                listOf(
                    closedInterval(1_796_115_600, 1_796_115_960),
                    openInterval(1_796_115_960),
                ),
        )
    writeAndRead(reference, resumed)
    writeAndRead(
        reference,
        validLog(
            intervals =
                listOf(
                    closedInterval(1_796_115_600, 1_796_115_960),
                    closedInterval(1_796_115_960, 1_796_116_320),
                ),
        ),
    )
  }

  /** Saving tasks and comments leaves intervals unchanged and accepts removing a comment. */
  @Test
  fun ownerSavesTasksAndCommentsWithoutChangingIntervals() = runBlocking {
    val reference = doc()
    writeLogThroughTransitions(reference, 1)
    val interval = listOf(closedInterval(1_796_115_600, 1_796_115_630))
    writeAndRead(reference, validLog(intervals = interval))
    writeAndRead(
        reference,
        validLog(intervals = interval, tasks = listOf(task(1)), comment = "done"),
    )
    writeAndRead(reference, validLog(intervals = interval, tasks = listOf(task(1)), comment = null))
  }

  /** The app's “Start now” can create an interval before the planned start. */
  @Test
  fun ownerCanStartBeforePlannedStart() = runBlocking {
    writeAndRead(doc(), validLog(intervals = listOf(openInterval(1_796_113_800))))
  }

  /** Firestore counts comment length in UTF-16 code units, like the app. */
  @Test
  fun ownerCanStoreCommentCharacterLimits() = runBlocking {
    writeAndRead(doc("accented"), validLog(comment = "é".repeat(500)))
    writeAndRead(doc("emoji"), validLog(comment = "😀".repeat(250)))
  }

  /** Multiline comments are accepted and stored without normalization by the rules. */
  @Test
  fun ownerCanStoreMultilineComments() = runBlocking {
    writeAndRead(doc("multiline-create"), validLog(comment = "first\nsecond"))
    val reference = doc("multiline-update")
    writeAndRead(reference, validLog())
    writeAndRead(reference, validLog(comment = "\nsecond line"))
  }

  /** Partial comment updates are allowed, while immutable fields and interval history are not. */
  @Test
  fun ownerPartialUpdates() = runBlocking {
    val reference = doc("partial")
    writeLogThroughTransitions(reference, 1)
    reference.update(StudyLogFirestoreFields.COMMENT, "partial").await()
    assertEquals(
        "partial",
        reference.get(Source.SERVER).await().data?.get(StudyLogFirestoreFields.COMMENT),
    )
    denied { reference.update(StudyLogFirestoreFields.PLANNED_END, ts(1_796_126_400)).await() }
    denied {
      reference
          .update(
              StudyLogFirestoreFields.INTERVALS,
              listOf(openInterval(1_796_115_660)),
          )
          .await()
    }
  }

  /** The owner can store the maximum requested task and interval counts. */
  @Test
  fun ownerCanStoreFiftyTasksAndIntervals() = runBlocking {
    val reference = doc()
    val intervals = writeLogThroughTransitions(reference, 50)
    writeAndRead(reference, validLog(intervals = intervals, tasks = (1..50).map(::task)))
  }

  /** The owner can delete an existing study log. */
  @Test
  fun ownerCanDeleteLog() = runBlocking {
    val reference = doc()
    writeAndRead(reference, validLog(comment = "delete me"))
    reference.delete().await()
    assertFalse(reference.get(Source.SERVER).await().exists())
  }

  /** Signed-out and other users cannot read, create, update, or delete an owner's log. */
  @Test
  fun deniesSignedOutAndOtherUsers() = runBlocking {
    val reference = doc()
    writeAndRead(reference, validLog())
    val signedOutCreate = doc("signed-out-create")
    writeAndRead(signedOutCreate, validLog())
    signedOutCreate.delete().await()
    auth.signOut()
    denied { reference.get(Source.SERVER).await() }
    denied { signedOutCreate.set(validLog()).await() }
    denied { reference.update(StudyLogFirestoreFields.COMMENT, "no").await() }
    denied { reference.delete().await() }
    auth.signInAnonymously().await()
    val otherCreate = doc("other-create")
    denied { otherCreate.set(validLog()).await() }
    denied { reference.get(Source.SERVER).await() }
    denied { reference.update(StudyLogFirestoreFields.COMMENT, "no").await() }
    denied { reference.delete().await() }
  }

  /** Invalid create schemas are denied only after the owner has proved a valid write works. */
  @Test
  fun deniesInvalidCreates() = runBlocking {
    val required =
        listOf(
            StudyLogFirestoreFields.EVENT_TYPE,
            StudyLogFirestoreFields.PLANNED_START,
            StudyLogFirestoreFields.PLANNED_END,
            StudyLogFirestoreFields.INTERVALS,
            StudyLogFirestoreFields.TASKS,
        )
    for (field in required) {
      deniedCreate(validLog().toMutableMap().also { it.remove(field) })
    }
    deniedCreate(validLog() + ("ownerId" to uid))
    deniedCreate(
        validLog().toMutableMap().also { it[StudyLogFirestoreFields.EVENT_TYPE] = "MEETING" }
    )
    deniedCreate(validLog().toMutableMap().also { it[StudyLogFirestoreFields.EVENT_TYPE] = 3 })
    deniedCreate(validLog().toMutableMap().also { it[StudyLogFirestoreFields.SUBJECT] = "  " })
    deniedCreate(validLog().toMutableMap().also { it[StudyLogFirestoreFields.SUBJECT] = 3 })
    deniedCreate(
        validLog().toMutableMap().also {
          it[StudyLogFirestoreFields.PLANNED_START] = "2026-12-01T09:00:00Z"
        }
    )
    deniedCreate(
        validLog().toMutableMap().also {
          it[StudyLogFirestoreFields.PLANNED_END] = ts(1_796_115_600)
        }
    )
    deniedCreate(
        validLog().toMutableMap().also {
          it[StudyLogFirestoreFields.PLANNED_END] = ts(1_796_115_599)
        }
    )
    deniedCreate(
        validLog().toMutableMap().also { it[StudyLogFirestoreFields.INTERVALS] = "not-a-list" }
    )
    deniedCreate(
        validLog().toMutableMap().also { it[StudyLogFirestoreFields.TASKS] = "not-a-list" }
    )
    deniedCreate(validLog(tasks = (1..51).map(::task)))
    deniedCreate(validLog(comment = "a".repeat(501)))
    deniedCreate(validLog(comment = "😀".repeat(251)))
    deniedCreate(validLog(comment = "\n\n"))
    deniedCreate(validLog(comment = "   "))
    deniedCreate(validLog().toMutableMap().also { it[StudyLogFirestoreFields.COMMENT] = 3 })
    deniedCreate(
        validLog(intervals = listOf(openInterval(1_796_115_600), openInterval(1_796_115_601)))
    )
    deniedCreate(validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_960))))
    deniedCreate(validLog(intervals = listOf(openInterval(1_796_115_600) + ("extra" to true))))
    deniedCreate(
        validLog(
            intervals =
                listOf(
                    mapOf(
                        StudyLogFirestoreFields.STARTED_AT to "bad",
                        StudyLogFirestoreFields.ENDED_AT to null,
                    )
                )
        )
    )
  }

  /** Updates cannot alter immutable fields or earlier interval history. */
  @Test
  fun deniesImmutableAndEarlierIntervalUpdates() = runBlocking {
    val reference = doc()
    val originalIntervals = writeLogThroughTransitions(reference, 2, subject = "Analysis I")
    val original =
        validLog(
            subject = "Analysis I",
            intervals = originalIntervals,
        )
    assertEquals(original, reference.get(Source.SERVER).await().data)
    val mutations =
        listOf(
            original + (StudyLogFirestoreFields.EVENT_TYPE to "COURSE"),
            original + (StudyLogFirestoreFields.SUBJECT to "Analysis II"),
            original + (StudyLogFirestoreFields.PLANNED_START to ts(1_796_112_000)),
            original + (StudyLogFirestoreFields.PLANNED_END to ts(1_796_126_400)),
            validLog(subject = "Analysis I", intervals = listOf(openInterval(1_796_115_660))),
            validLog(
                subject = "Analysis I",
                intervals =
                    listOf(
                        closedInterval(1_796_115_600, 1_796_115_640),
                        openInterval(1_796_115_660),
                    ),
            ),
            validLog(
                subject = "Analysis I",
                intervals =
                    listOf(
                        openInterval(1_796_115_660),
                        closedInterval(1_796_115_600, 1_796_115_630),
                    ),
            ),
        )
    for (mutation in mutations) denied { reference.set(mutation).await() }
  }

  /** Earlier interval history cannot be rewritten during append, close, or comment updates. */
  @Test
  fun deniesHistoryRewritesDuringTransitions() = runBlocking {
    val appendReference = doc("history-append")
    writeLogThroughTransitions(appendReference, 1)
    writeAndRead(
        appendReference,
        validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_630))),
    )
    denied {
      appendReference
          .set(
              validLog(
                  intervals =
                      listOf(
                          closedInterval(1_796_115_600, 1_796_115_640),
                          openInterval(1_796_115_660),
                      ),
              ),
          )
          .await()
    }
    writeAndRead(
        appendReference,
        validLog(
            intervals =
                listOf(
                    closedInterval(1_796_115_600, 1_796_115_630),
                    openInterval(1_796_115_660),
                ),
        ),
    )

    val closeReference = doc("history-close")
    writeLogThroughTransitions(closeReference, 2)
    denied {
      closeReference
          .set(
              validLog(
                  intervals =
                      listOf(
                          closedInterval(1_796_115_600, 1_796_115_640),
                          closedInterval(1_796_115_660, 1_796_115_690),
                      ),
              ),
          )
          .await()
    }
    writeAndRead(
        closeReference,
        validLog(
            intervals =
                listOf(
                    closedInterval(1_796_115_600, 1_796_115_630),
                    closedInterval(1_796_115_660, 1_796_115_690),
                ),
        ),
    )

    val commentReference = doc("history-comment")
    writeLogThroughTransitions(commentReference, 1)
    writeAndRead(
        commentReference,
        validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_630))),
    )
    denied {
      commentReference
          .set(
              validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_700))),
          )
          .await()
    }
    writeAndRead(
        commentReference,
        validLog(
            intervals = listOf(closedInterval(1_796_115_600, 1_796_115_630)),
            comment = "time preserved",
        ),
    )
  }

  /** Updates enforce append and close transitions, counts, and task/comment limits. */
  @Test
  fun deniesInvalidIntervalAndListUpdates() = runBlocking {
    val reference = doc()
    writeAndRead(reference, validLog(intervals = listOf(openInterval(1_796_115_600))))
    denied {
      reference
          .set(
              validLog(
                  intervals = listOf(openInterval(1_796_115_600), openInterval(1_796_115_960)),
              ),
          )
          .await()
    }
    denied {
      reference
          .set(
              validLog(
                  intervals =
                      listOf(
                          openInterval(1_796_115_600),
                          closedInterval(1_796_115_960, 1_796_116_320),
                      ),
              ),
          )
          .await()
    }
    denied {
      reference
          .set(validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_600))))
          .await()
    }
    denied {
      reference
          .set(validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_599))))
          .await()
    }
    denied {
      reference
          .set(validLog(intervals = listOf(closedInterval(1_796_115_601, 1_796_115_960))))
          .await()
    }
    val closed = validLog(intervals = listOf(closedInterval(1_796_115_600, 1_796_115_960)))
    writeAndRead(reference, closed)
    denied {
      reference
          .set(
              validLog(
                  intervals =
                      listOf(
                          closedInterval(1_796_115_600, 1_796_115_960),
                          openInterval(1_796_115_959),
                      ),
              ),
          )
          .await()
    }
    denied {
      reference
          .set(
              validLog(
                  intervals =
                      listOf(
                          closedInterval(1_796_115_600, 1_796_115_960),
                          closedInterval(1_796_115_960, 1_796_116_320),
                      ),
              ),
          )
          .await()
    }
    denied {
      reference
          .set(
              validLog(
                  intervals =
                      listOf(
                          closedInterval(1_796_115_600, 1_796_115_960),
                          openInterval(1_796_115_960),
                          openInterval(1_796_116_000),
                      ),
              ),
          )
          .await()
    }
    denied { reference.set(validLog(intervals = listOf(openInterval(1_796_115_600)))).await() }
    val fiftyReference = doc("fifty-intervals")
    val fiftyIntervals = writeLogThroughTransitions(fiftyReference, 50)
    val fiftyClosedIntervals =
        fiftyIntervals.dropLast(1) + closedInterval(1_796_118_540, 1_796_118_570)
    writeAndRead(
        fiftyReference,
        validLog(intervals = fiftyClosedIntervals),
    )
    denied {
      fiftyReference
          .set(
              validLog(
                  intervals = fiftyClosedIntervals + openInterval(1_796_118_570),
              ),
          )
          .await()
    }
    val currentIntervals = listOf(closedInterval(1_796_115_600, 1_796_115_960))
    denied {
      reference.set(validLog(intervals = currentIntervals, tasks = (1..51).map(::task))).await()
    }
    denied {
      reference.set(validLog(intervals = currentIntervals, comment = "a".repeat(501))).await()
    }
    denied {
      reference.set(validLog(intervals = currentIntervals, comment = "😀".repeat(251))).await()
    }
  }

  private suspend fun deniedCreate(payload: Map<String, Any?>) {
    val reference = doc(UUID.randomUUID().toString())
    writeAndRead(reference, validLog())
    reference.delete().await()
    denied { reference.set(payload).await() }
  }

  private suspend fun denied(action: suspend () -> Any?) {
    try {
      withTimeout(15_000) { action() }
      fail("Expected server permission denial")
    } catch (e: FirebaseFirestoreException) {
      assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.code)
    }
  }

  private companion object {
    val absent = Any()
  }
}
