// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.model.notification

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tells the UI that events were just saved, so it may offer to turn the reminders on.
 *
 * A ViewModel creates the signal after every successful save of a personal event, and after an
 * import that saved events. The UI decides whether to act on it, for instance only the first time,
 * and then clears the signal. It is a holder of its own, not part of a ViewModel's state, because
 * the screen that saved may be closed before the offer is shown.
 */
class EventSavedSignal {
  private val _pending = MutableStateFlow(false)

  /** Whether a save is waiting to be handled by the UI. */
  val pending: StateFlow<Boolean> = _pending.asStateFlow()

  /**
   * Creates the signal after a save, whether or not it is the first one; creating it several times
   * before [clear] counts as once.
   */
  fun create() {
    _pending.value = true
  }

  /** Marks the signal as handled. */
  fun clear() {
    _pending.value = false
  }

  companion object {
    /** The instance shared by the application's ViewModels and UI. */
    val shared = EventSavedSignal()
  }
}
