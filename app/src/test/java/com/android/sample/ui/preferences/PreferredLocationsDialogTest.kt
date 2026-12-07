// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.location.CampusLocationType
import com.android.sample.model.location.Location
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
class PreferredLocationsDialogTest {
  @get:Rule val composeRule = createComposeRule()
  private val allLocations =
      listOf("CO 01", "CO 010", "CO 011", "INM 011", "BC 03", "CM 1 5").map(::location)

  // An empty dialog shows the search, empty-state text and both actions.
  @Test
  fun emptyDialog_showsSearchEmptyStateAndActions() {
    render()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
    composeRule.onNodeWithText("Add study locations").assertIsDisplayed()
    composeRule.onNodeWithText("Search locations…").assertIsDisplayed()
    composeRule.onNodeWithText("Favorites").assertIsDisplayed()
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_EMPTY)
        .assertTextEquals("No favorites yet. Search for a location to add it.")
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_CANCEL).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).assertIsEnabled()
  }

  // Stored favorites render in order and expose name-specific removal descriptions.
  @Test
  fun initialFavorites_renderInOrderWithRemoveDescriptions() {
    render(listOf("CO 01", "INM 011", "BC 03"))
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_EMPTY).assertDoesNotExist()
    val first = composeRule.onNodeWithTag(Tags.preferredLocationFavorite("CO 01"))
    val second = composeRule.onNodeWithTag(Tags.preferredLocationFavorite("INM 011"))
    val third = composeRule.onNodeWithTag(Tags.preferredLocationFavorite("BC 03"))
    assertTrue(first.getBoundsInRoot().top < second.getBoundsInRoot().top)
    assertTrue(second.getBoundsInRoot().top < third.getBoundsInRoot().top)
    composeRule.onNodeWithContentDescription("Remove CO 01").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Remove INM 011").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Remove BC 03").assertIsDisplayed()
  }

  // Duplicate stored favorites render once and are deduplicated when saved.
  @Test
  fun duplicateInitialFavorites_renderOnceAndDoneReturnsUniqueList() {
    var done: List<String>? = null
    render(listOf("CO 01", "CO 01", "BC 03"), onDone = { done = it })
    assertEquals(
        1,
        composeRule
            .onAllNodesWithTag(Tags.preferredLocationFavorite("CO 01"))
            .fetchSemanticsNodes()
            .size,
    )
    composeRule.onNodeWithTag(Tags.preferredLocationFavorite("BC 03")).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).performClick()
    assertEquals(listOf("CO 01", "BC 03"), done)
  }

  // A result search hides favorites, then selecting a room appends it and clears the query.
  @Test
  fun searchingAndSelectingResult_appendsAndClearsQuery() {
    val queries = mutableListOf<String>()
    render(onQuery = { query -> queries += query })
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    assertEquals(listOf("CO"), queries)
    composeRule
        .onNodeWithTag(Tags.preferredLocationResult("CO 010"))
        .performScrollTo()
        .performClick()
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD)
        .assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString(""),
            )
        )
    assertEquals("", queries.last())
    composeRule.onNodeWithTag(Tags.preferredLocationFavorite("CO 010")).assertIsDisplayed()
  }

  // A query with no matching location displays the explicit no-results message.
  @Test
  fun searchWithNoMatch_showsNoLocationsFound() {
    render()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("ZZ")
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_NO_RESULTS)
        .assertTextEquals("No locations found")
  }

  // Selecting a favorite already present does not create a duplicate row.
  @Test
  fun selectingExistingFavorite_doesNotDuplicateIt() {
    render(listOf("CO 010"))
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    composeRule
        .onNodeWithTag(Tags.preferredLocationResult("CO 010"))
        .performScrollTo()
        .performClick()
    assertEquals(
        1,
        composeRule
            .onAllNodesWithTag(Tags.preferredLocationFavorite("CO 010"))
            .fetchSemanticsNodes()
            .size,
    )
  }

  // Done returns dialog edits, while removing a favorite never calls the dismiss callback.
  @Test
  fun removingFavoriteAndDone_returnsEditedList() {
    var done: List<String>? = null
    var dismisses = 0
    render(listOf("CO 01", "INM 011", "BC 03"), onDone = { done = it }, onDismiss = { dismisses++ })
    composeRule
        .onNodeWithTag(Tags.preferredLocationRemove("INM 011"))
        .performScrollTo()
        .performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).performClick()
    assertEquals(listOf("CO 01", "BC 03"), done)
    assertEquals(0, dismisses)
  }

  // Cancel discards dialog changes and invokes only dismissal.
  @Test
  fun cancel_discardsChanges() {
    var done = 0
    var dismisses = 0
    render(onDone = { done++ }, onDismiss = { dismisses++ })
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_CANCEL).performClick()
    assertEquals(0, done)
    assertEquals(1, dismisses)
  }

  // Back dismisses without committing the dialog's working list.
  @Test
  fun back_discardsChanges() {
    var done = 0
    var dismisses = 0
    render(onDone = { done++ }, onDismiss = { dismisses++ })
    pressBack()
    assertEquals(0, done)
    assertEquals(1, dismisses)
  }

  // Five favorites disable search and show the limit message; removal re-enables it.
  @Test
  fun fiveFavorites_showLimitAndRemovalReenablesSearch() {
    render(listOf("A", "B", "C", "D"))
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    composeRule
        .onNodeWithTag(Tags.preferredLocationResult("CO 01"))
        .performScrollTo()
        .performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).assertIsNotEnabled()
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_LIMIT_MESSAGE)
        .assertTextEquals("You can save up to 5 favorites. Remove one to add another.")
    composeRule.onNodeWithTag(Tags.preferredLocationRemove("A")).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).assertIsEnabled()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_LIMIT_MESSAGE).assertDoesNotExist()
  }

  // Stored data longer than the cap is preserved while still allowing removals.
  @Test
  fun sixStoredFavorites_areAllShownAndRemainAtLimitAfterRemoval() {
    render(listOf("A", "B", "C", "D", "E", "F"))
    listOf("A", "B", "C", "D", "E", "F").forEach {
      composeRule.onNodeWithTag(Tags.preferredLocationFavorite(it)).assertIsDisplayed()
    }
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).assertIsNotEnabled()
    composeRule.onNodeWithTag(Tags.preferredLocationRemove("A")).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).assertIsNotEnabled()
  }

  // The dialog's working favorites and query survive saved-instance-state restoration.
  @Test
  fun workingState_survivesRestoration() {
    val restoration = StateRestorationTester(composeRule)
    restoration.setContent { RenderContent() }
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    composeRule
        .onNodeWithTag(Tags.preferredLocationResult("CO 010"))
        .performScrollTo()
        .performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("BC")
    restoration.emulateSavedInstanceStateRestore()
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD)
        .assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString("BC"),
            )
        )
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextClearance()
    composeRule.onNodeWithTag(Tags.preferredLocationFavorite("CO 010")).assertIsDisplayed()
  }

  // The Done action remains reachable at a small size and large accessibility font.
  @Test
  @Config(qualifiers = "w320dp-h480dp")
  fun largeFontScale_keepsDoneVisible() {
    composeRule.setContent {
      androidx.compose.runtime.CompositionLocalProvider(
          LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)
      ) {
        PreferredLocationsDialog(
            initialLocations = listOf("A", "B", "C", "D", "E"),
            searchResults = allLocations,
            onSearchQueryChange = {},
            onDone = {},
            onDismiss = {},
        )
      }
    }
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).assertIsDisplayed()
  }

  // The light preview renders the dialog node.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun lightPreview_rendersDialog() {
    composeRule.setContent { PreferredLocationsDialogLightPreview() }
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
  }

  // The dark preview renders the dialog node.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun darkPreview_rendersDialog() {
    composeRule.setContent { PreferredLocationsDialogDarkPreview() }
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
  }

  private fun render(
      initial: List<String> = emptyList(),
      onQuery: (String) -> Unit = {},
      onDone: (List<String>) -> Unit = {},
      onDismiss: () -> Unit = {},
  ) {
    composeRule.setContent { RenderContent(initial, onQuery, onDone, onDismiss) }
  }

  @Composable
  private fun RenderContent(
      initial: List<String> = emptyList(),
      onQuery: (String) -> Unit = {},
      onDone: (List<String>) -> Unit = {},
      onDismiss: () -> Unit = {},
  ) {
    var results by remember { mutableStateOf(allLocations) }
    PreferredLocationsDialog(
        initialLocations = initial,
        searchResults = results,
        onSearchQueryChange = { query ->
          onQuery(query)
          results =
              if (query.isBlank()) emptyList()
              else allLocations.filter { it.name.contains(query, ignoreCase = true) }
        },
        onDone = onDone,
        onDismiss = onDismiss,
    )
  }

  private companion object {
    val Tags = PreferencesScreenTestTags

    fun location(name: String) =
        CampusLocation(name, "CO", CampusLocationType.LECTURE_ROOM, 1, Location(0.0, 0.0))
  }
}
