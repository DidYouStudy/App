// Co-authored-by: Gemini 4 Neon
package com.android.sample.ui.eventplanning

import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventType
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Pre-filled form values applied when entering the Create Personal Event or Create Group Session
 * screen on this demo branch.
 *
 * @property type Event activity type.
 * @property date Pre-filled event date.
 * @property startTime Pre-filled start time of day.
 * @property subject Pre-filled subject name.
 * @property location Pre-filled campus room name.
 * @property description Pre-filled event description.
 * @property tasks Pre-filled checklist tasks (personal events only).
 */
internal data class DemoEventPreset(
    val type: EventType,
    val date: LocalDate,
    val startTime: LocalTime,
    val subject: String,
    val location: String,
    val description: String,
    val tasks: List<EventTask> = emptyList(),
)

/**
 * Provides demo presets for creating personal events and group sessions so live walkthroughs can
 * skip manual form entry.
 */
internal object DemoEventDefaults {
  private val DEMO_DATE: LocalDate = LocalDate.of(2026, 12, 18)
  private val PERSONAL_START_TIME: LocalTime = LocalTime.of(16, 0)

  private const val PERSONAL_SUBJECT = "Linear Algebra"
  private const val PERSONAL_LOCATION = "CO 021"
  private const val PERSONAL_DESCRIPTION = "Review lecture 24 and make notes"
  private val PERSONAL_TASKS: List<EventTask> =
      listOf(
          EventTask("Re-read lecture 24 slides"),
          EventTask("Summarize key theorems and proofs"),
          EventTask("Work through lecture 24 examples"),
          EventTask("Write clean revision notes"),
      )

  private const val GROUP_SESSION_SUBJECT = "Analysis I"
  private const val GROUP_SESSION_LOCATION = "STCC 0 7326"
  private const val GROUP_SESSION_DESCRIPTION = "Let's study together and ace our exams !"

  /**
   * Builds the demo preset for [kind], using [clock] to compute the group session start time as one
   * minute after the current minute.
   */
  fun presetFor(kind: EventKind, clock: Clock): DemoEventPreset =
      when (kind) {
        EventKind.PERSONAL ->
            DemoEventPreset(
                type = EventType.STUDY_SESSION,
                date = DEMO_DATE,
                startTime = PERSONAL_START_TIME,
                subject = PERSONAL_SUBJECT,
                location = PERSONAL_LOCATION,
                description = PERSONAL_DESCRIPTION,
                tasks = PERSONAL_TASKS,
            )
        EventKind.GROUP_SESSION ->
            DemoEventPreset(
                type = EventType.STUDY_SESSION,
                date = DEMO_DATE,
                startTime = LocalTime.now(clock).truncatedTo(ChronoUnit.MINUTES).plusMinutes(1),
                subject = GROUP_SESSION_SUBJECT,
                location = GROUP_SESSION_LOCATION,
                description = GROUP_SESSION_DESCRIPTION,
            )
      }
}
