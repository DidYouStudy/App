// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.location.CampusLocationFilter
import com.android.sample.model.location.CampusLocationRepository
import com.android.sample.model.location.CampusLocationType
import com.android.sample.model.location.Location
import com.android.sample.model.preferences.PreferencesRepository
import com.android.sample.model.preferences.UserPreferences
import com.android.sample.model.subject.InMemoryTrackedSubjectRepository
import com.android.sample.ui.auth.TestAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PreferencesScreenLocationsTest {
  @get:Rule val composeRule = createComposeRule()
  private lateinit var viewModel: PreferencesViewModel
  private val userId = "screen-locations-user"
  private val locations =
      listOf("CO 01", "CO 010", "CO 011", "INM 011", "BC 03", "CM 1 5").map(::location)

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  // Onboarding opens the preferred-locations dialog from Add.
  @Test
  fun onboarding_addOpensPreferredLocationsDialog() {
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    launch(repository)
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
  }

  // Edit mode opens the same dialog from Add.
  @Test
  fun editMode_addOpensPreferredLocationsDialog() {
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    launch(repository, edit = true)
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
  }

  // Done moves a selected location into the draft and Save persists it.
  @Test
  fun doneThenSave_persistsPreferredLocationAndEnablesSave() {
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    launch(repository, edit = true)
    openAddAndSelect("CO 010")
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertDoesNotExist()
    assertEquals(emptyList<CampusLocation>(), viewModel.locationSearchResults.value)
    composeRule.onNodeWithTag(Tags.preferredLocationSaved("CO 010")).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsEnabled().performClick()
    assertEquals(listOf("CO 010"), repository.saved?.preferredLocations)
  }

  // Cancel leaves the draft and repository unchanged.
  @Test
  fun cancel_discardsPreferredLocationAndKeepsSaveDisabled() {
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    launch(repository, edit = true)
    openAddAndSelect("CO 010")
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_CANCEL).performClick()
    assertEquals(emptyList<CampusLocation>(), viewModel.locationSearchResults.value)
    composeRule.onNodeWithTag(Tags.preferredLocationSaved("CO 010")).assertDoesNotExist()
    composeRule.onNodeWithTag(Tags.SAVE_BUTTON).assertIsNotEnabled()
    assertEquals(null, repository.saved)
  }

  // Stored favorites are visible on the screen and when the dialog opens.
  @Test
  fun storedFavorites_showOnScreenAndInDialog() {
    launch(
        FakePreferencesRepository(
            UserPreferences(userId = userId, preferredLocations = listOf("BC 03"))
        )
    )
    composeRule.onNodeWithTag(Tags.preferredLocationSaved("BC 03")).assertIsDisplayed()
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.preferredLocationFavorite("BC 03")).assertIsDisplayed()
  }

  // Closing and reopening starts with an empty query and no stale search results.
  @Test
  fun reopeningDialog_clearsQueryAndOldResults() {
    launch(FakePreferencesRepository(UserPreferences(userId = userId)))
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_CANCEL).performClick()
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule
        .onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD)
        .assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString(""),
            )
        )
    composeRule.onNodeWithTag(Tags.preferredLocationResult("CO 01")).assertDoesNotExist()
  }

  // A preferred-location draft survives saved-instance-state restoration.
  @Test
  fun draftFavorites_surviveRotation() {
    val restoration = StateRestorationTester(composeRule)
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    restoration.setContent {
      val auth =
          TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null, null) }
      val viewModel =
          PreferencesViewModel(
              repository,
              auth,
              InMemoryTrackedSubjectRepository(),
              campusLocationRepository = FakeCampusLocationRepository(locations),
          )
      PreferencesScreen(viewModel = viewModel, onImportClick = {}, onSaved = {}, onBack = {})
    }
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    composeRule
        .onNodeWithTag(Tags.preferredLocationResult("CO 010"))
        .performScrollTo()
        .performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).performClick()
    restoration.emulateSavedInstanceStateRestore()
    composeRule.onNodeWithTag(Tags.preferredLocationSaved("CO 010")).assertIsDisplayed()
  }

  // Done updates the draft, which is the source for the next dialog opening.
  @Test
  fun doneDraftFavorite_isShownWhenDialogReopens() {
    launch(FakePreferencesRepository(UserPreferences(userId = userId)), edit = true)
    openAddAndSelect("CO 010")
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DONE).performClick()
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.preferredLocationFavorite("CO 010")).assertIsDisplayed()
  }

  // Restoring while the dialog is open keeps the dialog visible.
  @Test
  fun openDialog_survivesRotation() {
    val restoration = StateRestorationTester(composeRule)
    val repository = FakePreferencesRepository(UserPreferences(userId = userId))
    restoration.setContent {
      val auth =
          TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null, null) }
      viewModel =
          PreferencesViewModel(
              repository,
              auth,
              InMemoryTrackedSubjectRepository(),
              campusLocationRepository = FakeCampusLocationRepository(locations),
          )
      PreferencesScreen(viewModel = viewModel, onImportClick = {}, onSaved = {}, onBack = {})
    }
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    restoration.emulateSavedInstanceStateRestore()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_DIALOG).assertIsDisplayed()
  }

  private fun openAddAndSelect(name: String) {
    composeRule.onNodeWithTag(Tags.ADD_STUDY_LOCATION_BUTTON).performScrollTo().performClick()
    composeRule.onNodeWithTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD).performTextInput("CO")
    assertEquals(
        listOf("CO 01", "CO 010", "CO 011"),
        viewModel.locationSearchResults.value.map { it.name },
    )
    composeRule.onNodeWithTag(Tags.preferredLocationResult(name)).performScrollTo().performClick()
  }

  private fun launch(
      repository: FakePreferencesRepository,
      edit: Boolean = false,
  ) {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    val auth =
        TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null, null) }
    viewModel =
        PreferencesViewModel(
            repository,
            auth,
            InMemoryTrackedSubjectRepository(),
            campusLocationRepository = FakeCampusLocationRepository(locations),
        )
    composeRule.setContent {
      PreferencesScreen(
          viewModel = viewModel,
          onImportClick = {},
          onSaved = {},
          onBack = if (edit) ({}) else null,
      )
    }
    composeRule.waitForIdle()
  }

  private class FakePreferencesRepository(private val initial: UserPreferences) :
      PreferencesRepository {
    var saved: UserPreferences? = null

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(initial)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      saved = preferences
      return Result.success(Unit)
    }
  }

  private class FakeCampusLocationRepository(private val all: List<CampusLocation>) :
      CampusLocationRepository {
    override suspend fun search(filter: CampusLocationFilter): Result<List<CampusLocation>> {
      val query = filter.query.orEmpty().filterNot(Char::isWhitespace)
      return Result.success(
          all.filter { it.name.filterNot(Char::isWhitespace).contains(query, ignoreCase = true) }
      )
    }

    override suspend fun getAllLocations(): Result<List<CampusLocation>> = Result.success(all)

    override suspend fun getZones(): Result<List<String>> = Result.success(listOf("CO", "INM"))
  }

  private companion object {
    val Tags = PreferencesScreenTestTags

    fun location(name: String) =
        CampusLocation(name, "CO", CampusLocationType.LECTURE_ROOM, 1, Location(0.0, 0.0))
  }
}
