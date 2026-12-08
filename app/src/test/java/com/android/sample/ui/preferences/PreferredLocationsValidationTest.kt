// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import com.android.sample.model.preferences.TimeOfDay
import com.android.sample.model.preferences.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferredLocationsValidationTest {
  private val base = UserPreferences(preferredStudyTimes = listOf(TimeOfDay.MORNING))

  // A non-blank, new location is appended without changing existing order.
  @Test
  fun addPreferredLocation_appendsNewNames() {
    assertEquals(listOf("CO 01"), addPreferredLocation(emptyList(), "CO 01"))
    assertEquals(
        listOf("CO 01", "BC 03"),
        addPreferredLocation(listOf("CO 01"), "BC 03"),
    )
  }

  // Blank and duplicate names do not change the current list.
  @Test
  fun addPreferredLocation_rejectsBlankAndDuplicateNames() {
    val current = listOf("CO 01")
    assertEquals(current, addPreferredLocation(current, "CO 01"))
    assertEquals(current, addPreferredLocation(current, ""))
    assertEquals(current, addPreferredLocation(current, "  "))
  }

  // The five-name cap applies only when adding to a list below the cap.
  @Test
  fun addPreferredLocation_enforcesTheCapWithoutTrimmingStoredData() {
    val four = listOf("A", "B", "C", "D")
    val five = four + "E"
    val six = five + "F"
    assertEquals(five, addPreferredLocation(four, "E"))
    assertEquals(five, addPreferredLocation(five, "G"))
    assertEquals(six, addPreferredLocation(six, "G"))
  }

  // Editing favorites participates in Save change detection, but onboarding remains saveable.
  @Test
  fun canSavePreferences_detectsFavoriteChangesAndIgnoresFavoriteOrder() {
    val stored = base.copy(preferredLocations = emptyList())
    assertTrue(
        canSavePreferences(
            base.copy(preferredLocations = listOf("A")),
            stored,
            isEditing = true,
        )
    )
    assertFalse(
        canSavePreferences(
            base.copy(preferredLocations = listOf("B", "A")),
            base.copy(preferredLocations = listOf("A", "B")),
            isEditing = true,
        )
    )
    assertTrue(
        canSavePreferences(
            base.copy(preferredLocations = listOf("A")),
            base.copy(preferredLocations = listOf("A", "B")),
            isEditing = true,
        )
    )
    assertTrue(
        canSavePreferences(
            base,
            base,
            isEditing = false,
        )
    )
  }
}
