// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.ui.preferences

import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.model.preferences.UserPreferences

/** Adds a valid new preferred location without changing the existing list. */
fun addPreferredLocation(current: List<String>, name: String): List<String> {
  if (
      name.isBlank() ||
          name in current ||
          current.size >= PreferenceDefaults.MAX_PREFERRED_LOCATIONS
  ) {
    return current
  }
  return current + name
}

/**
 * Decides whether the Save button of the preferences screen is enabled.
 *
 * Saving requires at least one study time. In edit mode (opened from Settings) it also requires an
 * actual change, since saving the loaded values again does nothing. During onboarding the loaded
 * defaults are a valid choice, so they can be saved unchanged.
 *
 * @param draft Preferences currently selected on screen.
 * @param original Preferences the screen was loaded with.
 * @param isEditing True when editing existing preferences rather than onboarding.
 * @param hasOtherChanges True when something outside [UserPreferences] changed (the subject list),
 *   which also counts as a change in edit mode.
 * @return True if Save should be enabled.
 */
internal fun canSavePreferences(
    draft: UserPreferences,
    original: UserPreferences,
    isEditing: Boolean,
    hasOtherChanges: Boolean = false,
): Boolean {
  if (draft.preferredStudyTimes.isEmpty()) return false
  return !isEditing || hasOtherChanges || hasChanges(draft, original)
}

/**
 * Compares preferences ignoring the order of multi-select lists (`preferredStudyTimes`,
 * `preferredLocations`, and `trackedEventTypes`): deselecting then reselecting an item appends it
 * at the end, which is not a real change.
 */
private fun hasChanges(draft: UserPreferences, original: UserPreferences): Boolean =
    draft.preferredStudyTimes.toSet() != original.preferredStudyTimes.toSet() ||
        draft.preferredLocations.toSet() != original.preferredLocations.toSet() ||
        draft.trackedEventTypes.toSet() != original.trackedEventTypes.toSet() ||
        draft.copy(
            preferredStudyTimes = emptyList(),
            preferredLocations = emptyList(),
            trackedEventTypes = emptyList(),
        ) !=
            original.copy(
                preferredStudyTimes = emptyList(),
                preferredLocations = emptyList(),
                trackedEventTypes = emptyList(),
            )
