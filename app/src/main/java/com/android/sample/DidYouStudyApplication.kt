// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample

import android.app.Application
import com.android.sample.ui.notification.SessionNotificationInstaller

/**
 * The app's [Application], created before any activity, receiver or service of the process.
 *
 * The session notifications are set up here rather than in [MainActivity]: after a reboot or an app
 * update, the system can start the process only to run a receiver that sets the alarms again, and
 * no activity is created then. Without this, the scheduler provider would still hand out its no-op
 * scheduler on that path.
 */
class DidYouStudyApplication : Application() {
  /** Creates the notification channels and installs the alarm scheduler, on every process start. */
  override fun onCreate() {
    super.onCreate()
    SessionNotificationInstaller.install(this)
  }
}
