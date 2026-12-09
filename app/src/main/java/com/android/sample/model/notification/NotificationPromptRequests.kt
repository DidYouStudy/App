// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tells the UI that a save just happened and the user may be offered to turn the reminders on.
 *
 * A ViewModel only raises the request; the UI decides whether to act on it (the device may not
 * allow the question) and clears it. It is a holder of its own, not part of a ViewModel's state,
 * because the screen that saved may be closed before the offer is shown.
 */
class NotificationPromptRequests {
  private val _pending = MutableStateFlow(false)

  /** Whether a request is waiting for the UI. */
  val pending: StateFlow<Boolean> = _pending.asStateFlow()

  /** Raises a request; several requests before [clear] count as one. */
  fun request() {
    _pending.value = true
  }

  /** Marks the request as handled. */
  fun clear() {
    _pending.value = false
  }

  companion object {
    /** The instance shared by the application's ViewModels and UI. */
    val shared = NotificationPromptRequests()
  }
}
