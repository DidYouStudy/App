// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.notification

import android.app.Application
import android.app.Notification
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.android.sample.MainActivity
import com.android.sample.R
import com.android.sample.model.event.EventType
import com.android.sample.model.notification.NotificationKind
import com.android.sample.model.notification.ScheduledNotification
import com.android.sample.model.notification.SessionNotificationChannel
import com.android.sample.model.notification.SessionNotificationPayload
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Tests the title, text and settings of the session notifications, on a Robolectric system. */
@RunWith(RobolectricTestRunner::class)
class SessionNotificationContentTest {
  private val context = ApplicationProvider.getApplicationContext<Application>()
  private val startsAt = Instant.parse("2026-10-28T13:00:00Z")
  private val defaultTimeZone = TimeZone.getDefault()
  private val defaultLocale = Locale.getDefault()

  /** Builds a payload whose notification is of [kind], due [minutesBefore] before the start. */
  private fun payload(
      kind: NotificationKind,
      subject: String? = "Algebra",
      minutesBefore: Long = 10,
      type: EventType = EventType.EXERCISE_SESSION,
  ) =
      SessionNotificationPayload(
          eventId = "event-1",
          subject = subject,
          type = type,
          startsAt = startsAt,
          notification = ScheduledNotification(kind, startsAt.minusSeconds(minutesBefore * 60)),
      )

  /** Returns the title shown by [notification]. */
  private fun titleOf(notification: Notification) =
      notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

  /** Returns the text shown by [notification]. */
  private fun textOf(notification: Notification) =
      notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

  /** Each kind has its own title. */
  @Test
  fun titleOfEachKind() {
    assertEquals(
        "Starting soon",
        SessionNotificationContent.title(context, NotificationKind.START_SOON),
    )
    assertEquals(
        "Break time!",
        SessionNotificationContent.title(context, NotificationKind.BREAK_START),
    )
    assertEquals(
        "Time to focus!",
        SessionNotificationContent.title(context, NotificationKind.BREAK_END),
    )
    assertEquals(
        "Session over",
        SessionNotificationContent.title(context, NotificationKind.SESSION_END),
    )
  }

  /**
   * Fixes the time zone and the locale, so the start time in the texts does not depend on the test
   * machine.
   */
  @Before
  fun useUtcAndUsLocale() {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    Locale.setDefault(Locale.US)
  }

  /** Puts back the machine's time zone, its locale and the default 12/24-hour setting. */
  @After
  fun restoreTimeSettings() {
    TimeZone.setDefault(defaultTimeZone)
    Locale.setDefault(defaultLocale)
    Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, null)
  }

  /** Makes the device show times in 24-hour format when [enabled], else in 12-hour format. */
  private fun use24HourFormat(enabled: Boolean) {
    Settings.System.putString(
        context.contentResolver,
        Settings.System.TIME_12_24,
        if (enabled) "24" else "12",
    )
  }

  /** The reminder before the start gives the start time, in 24-hour format on such a device. */
  @Test
  fun startSoonTextGivesTheStartTime() {
    use24HourFormat(true)

    val text = SessionNotificationContent.text(context, payload(NotificationKind.START_SOON))

    assertEquals("Algebra starts at 13:00.", text)
  }

  /** On a device set to 12-hour format, the start time is in that format. */
  @Test
  fun startSoonTextFollowsThe12HourSetting() {
    use24HourFormat(false)

    val text = SessionNotificationContent.text(context, payload(NotificationKind.START_SOON))

    // The space before "PM" depends on the locale data, so only the parts around it are checked.
    assertTrue(text, text.startsWith("Algebra starts at 1:00"))
    assertTrue(text, text.endsWith("PM."))
  }

  /** The text is the same however long before the start the reminder is due. */
  @Test
  fun startSoonTextDoesNotDependOnTheLeadTime() {
    use24HourFormat(true)

    for (minutesBefore in listOf(0L, 1L, 15L)) {
      val text =
          SessionNotificationContent.text(
              context,
              payload(NotificationKind.START_SOON, minutesBefore = minutesBefore),
          )
      assertEquals("Algebra starts at 13:00.", text)
    }
  }

  /** The break reminders and the end reminder have their own texts. */
  @Test
  fun textOfTheOtherKinds() {
    assertEquals(
        "Take a rest from Algebra.",
        SessionNotificationContent.text(context, payload(NotificationKind.BREAK_START)),
    )
    assertEquals(
        "The break is over. Back to Algebra.",
        SessionNotificationContent.text(context, payload(NotificationKind.BREAK_END)),
    )
    assertEquals(
        "Algebra reached its planned end. Remember to end your session!",
        SessionNotificationContent.text(context, payload(NotificationKind.SESSION_END)),
    )
  }

  /** Without a subject, the text names the type of the event instead. */
  @Test
  fun nullSubjectFallsBackToTheTypeLabel() {
    val text =
        SessionNotificationContent.text(
            context,
            payload(NotificationKind.BREAK_START, subject = null, type = EventType.EXAM),
        )

    assertEquals("Take a rest from ${context.getString(R.string.event_type_exam)}.", text)
  }

  /** A subject made of spaces counts as missing, so the text never shows an empty name. */
  @Test
  fun blankSubjectFallsBackToTheTypeLabel() {
    val text =
        SessionNotificationContent.text(
            context,
            payload(NotificationKind.SESSION_END, subject = "   ", type = EventType.LAB),
        )

    assertEquals(
        "${context.getString(R.string.event_type_lab)} reached its planned end. Remember to end your session!",
        text,
    )
  }

  /** The built notification carries the title and the text of its reminder. */
  @Test
  fun builtNotificationShowsTitleAndText() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.BREAK_END),
            SessionNotificationChannel.SILENT,
        )

    assertEquals("Time to focus!", titleOf(notification))
    assertEquals("The break is over. Back to Algebra.", textOf(notification))
  }

  /** The notification is posted on the channel it was built for. */
  @Test
  fun builtNotificationUsesTheGivenChannel() {
    for (channel in SessionNotificationChannel.entries) {
      val notification =
          SessionNotificationContent.build(context, payload(NotificationKind.START_SOON), channel)

      assertEquals(channel.id, notification.channelId)
    }
  }

  /** Tapping the notification removes it. */
  @Test
  fun builtNotificationCancelsItselfWhenTapped() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.START_SOON),
            SessionNotificationChannel.SOUND_AND_VIBRATION,
        )

    assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
  }

  /** The status bar shows the app's notification icon. */
  @Test
  fun builtNotificationUsesTheNotificationIcon() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.START_SOON),
            SessionNotificationChannel.SOUND_AND_VIBRATION,
        )

    assertEquals(R.drawable.ic_notification, notification.smallIcon.resId)
  }

  /** It is a reminder, shown with the time it is about. */
  @Test
  fun builtNotificationIsAReminderWithItsTime() {
    val payload = payload(NotificationKind.START_SOON)

    val notification =
        SessionNotificationContent.build(context, payload, SessionNotificationChannel.SILENT)

    assertEquals(Notification.CATEGORY_REMINDER, notification.category)
    assertEquals(payload.notification.at.toEpochMilli(), notification.`when`)
    assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
  }

  /** Tapping the notification opens the app. */
  @Test
  fun builtNotificationOpensTheApp() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.START_SOON),
            SessionNotificationChannel.SILENT,
        )

    val launch = shadowOf(notification.contentIntent).savedIntent
    assertEquals(MainActivity::class.java.name, launch.component?.className)
  }

  /** Tapping the notification returns to the open app rather than starting a second copy of it. */
  @Test
  fun tappingReusesTheOpenApp() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.START_SOON),
            SessionNotificationChannel.SILENT,
        )

    val flags = shadowOf(notification.contentIntent).savedIntent.flags
    val expected = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    assertEquals(expected, flags and expected)
  }

  /** The whole text can be read by expanding the notification, however long the subject is. */
  @Test
  fun builtNotificationShowsTheWholeTextWhenExpanded() {
    val notification =
        SessionNotificationContent.build(
            context,
            payload(NotificationKind.BREAK_END),
            SessionNotificationChannel.SILENT,
        )

    assertEquals(
        "The break is over. Back to Algebra.",
        notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString(),
    )
  }

  /** If the system has no way to open the app, the notification is still built, without a tap. */
  @Test
  fun builtNotificationHasNoTapActionWithoutLaunchIntent() {
    val unknownPackage =
        object : ContextWrapper(context) {
          override fun getPackageName(): String = "com.example.unknown"

          override fun getApplicationContext(): Context = this
        }

    val notification =
        SessionNotificationContent.build(
            unknownPackage,
            payload(NotificationKind.START_SOON),
            SessionNotificationChannel.SILENT,
        )

    assertNull(notification.contentIntent)
  }
}
