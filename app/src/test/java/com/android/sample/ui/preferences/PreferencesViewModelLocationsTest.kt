// Co-authored-by: Copilot
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.preferences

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
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesViewModelLocationsTest {
  private val dispatcher = StandardTestDispatcher()
  private val userId = "locations-user"
  private lateinit var preferences: RecordingPreferencesRepository
  private lateinit var auth: TestAuthRepository
  private lateinit var locations: FakeCampusLocationRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    preferences = RecordingPreferencesRepository(UserPreferences(userId = userId))
    auth = TestAuthRepository().apply { currentUser.value = UserAccount(userId, null, null) }
    locations = FakeCampusLocationRepository(defaultLocations)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  // A non-blank query is forwarded unchanged and results preserve repository order.
  @Test
  fun searchLocations_exposesOrderedMatchesAndRecordsFilter() = runTest {
    val viewModel = viewModel()
    viewModel.searchLocations("co")
    advanceUntilIdle()
    assertEquals(
        listOf("CO 01", "CO 010", "CO 011"),
        viewModel.locationSearchResults.value.map { it.name },
    )
    assertEquals(listOf(CampusLocationFilter(query = "co")), locations.filters)
  }

  // Search filters preserve mixed case and inner spaces exactly as entered.
  @Test
  fun searchLocations_preservesMixedCaseAndSpacesInFilter() = runTest {
    val viewModel = viewModel()
    viewModel.searchLocations("Co 0")
    advanceUntilIdle()
    assertEquals(listOf(CampusLocationFilter(query = "Co 0")), locations.filters)
  }

  // Blank queries clear results and do not call the repository.
  @Test
  fun searchLocations_blankQueryClearsWithoutSearching() = runTest {
    val viewModel = viewModel()
    viewModel.searchLocations("co")
    advanceUntilIdle()
    locations.filters.clear()
    viewModel.searchLocations("   ")
    advanceUntilIdle()
    assertEquals(emptyList<CampusLocation>(), viewModel.locationSearchResults.value)
    assertTrue(locations.filters.isEmpty())
  }

  // Repository failures and a missing repository both produce no results.
  @Test
  fun searchLocations_failureAndNullRepositoryExposeEmptyResults() = runTest {
    val recovered = viewModel()
    recovered.searchLocations("co")
    advanceUntilIdle()
    locations.failure = true
    recovered.searchLocations("inm")
    advanceUntilIdle()
    assertEquals(emptyList<CampusLocation>(), recovered.locationSearchResults.value)
    val missing =
        PreferencesViewModel(
            preferences,
            auth,
            InMemoryTrackedSubjectRepository(),
            campusLocationRepository = null,
        )
    missing.searchLocations("co")
    advanceUntilIdle()
    assertEquals(emptyList<CampusLocation>(), missing.locationSearchResults.value)
  }

  // Clearing completed results leaves the public state empty.
  @Test
  fun clearLocationSearch_clearsCompletedResults() = runTest {
    val viewModel = viewModel()
    viewModel.searchLocations("co")
    advanceUntilIdle()
    viewModel.clearLocationSearch()
    assertEquals(emptyList<CampusLocation>(), viewModel.locationSearchResults.value)
  }

  // A newer search remains authoritative after an older suspended search completes.
  @Test
  fun searchLocations_newerSearchWins() = runTest {
    val first = CompletableDeferred<Result<List<CampusLocation>>>()
    locations.gates += first
    val viewModel = viewModel()
    viewModel.searchLocations("co")
    advanceUntilIdle()
    viewModel.searchLocations("inm")
    advanceUntilIdle()
    assertEquals(listOf("INM 011"), viewModel.locationSearchResults.value.map { it.name })
    first.complete(Result.success(defaultLocations))
    advanceUntilIdle()
    assertEquals(listOf("INM 011"), viewModel.locationSearchResults.value.map { it.name })
  }

  // A cancelled repository request cannot overwrite results from the newer search.
  @Test
  fun searchLocations_cancelledSearchCannotWriteItsFailure() = runTest {
    val gate = CompletableDeferred<List<CampusLocation>>()
    val release = CompletableDeferred<Unit>()
    val repository = CancellationSwallowingCampusLocationRepository(gate, release)
    val viewModel =
        PreferencesViewModel(
            preferences,
            auth,
            InMemoryTrackedSubjectRepository(),
            campusLocationRepository = repository,
        )

    viewModel.searchLocations("co")
    advanceUntilIdle()
    viewModel.searchLocations("inm")
    advanceUntilIdle()
    assertEquals(listOf("INM 011"), viewModel.locationSearchResults.value.map { it.name })
    release.complete(Unit)
    advanceUntilIdle()
    assertEquals(listOf("INM 011"), viewModel.locationSearchResults.value.map { it.name })
  }

  // Clearing search prevents an in-flight request from repopulating the dialog.
  @Test
  fun clearLocationSearch_cancelsVisibleResultsAndInFlightSearch() = runTest {
    val pending = CompletableDeferred<Result<List<CampusLocation>>>()
    locations.gates += pending
    val viewModel = viewModel()
    viewModel.searchLocations("co")
    advanceUntilIdle()
    viewModel.clearLocationSearch()
    pending.complete(Result.success(defaultLocations))
    advanceUntilIdle()
    assertEquals(emptyList<CampusLocation>(), viewModel.locationSearchResults.value)
  }

  // Saving preferences writes the preferred locations together with the other fields.
  @Test
  fun updatePreferences_savesPreferredLocationsExactly() = runTest {
    val viewModel = viewModel()
    val draft = preferences.initial.copy(preferredLocations = listOf("CO 01", "BC 03"))
    viewModel.updatePreferences(draft)
    advanceUntilIdle()
    assertEquals(draft, preferences.saved)
  }

  private fun viewModel() =
      PreferencesViewModel(
          preferences,
          auth,
          InMemoryTrackedSubjectRepository(),
          campusLocationRepository = locations,
      )

  private class RecordingPreferencesRepository(val initial: UserPreferences) :
      PreferencesRepository {
    var saved: UserPreferences? = null

    override suspend fun getPreferences(userId: String): Result<UserPreferences?> =
        Result.success(initial)

    override suspend fun savePreferences(preferences: UserPreferences): Result<Unit> {
      saved = preferences
      return Result.success(Unit)
    }
  }

  private class FakeCampusLocationRepository(
      private val all: List<CampusLocation>,
  ) : CampusLocationRepository {
    val filters = CopyOnWriteArrayList<CampusLocationFilter>()
    val gates = ArrayDeque<CompletableDeferred<Result<List<CampusLocation>>>>()
    var failure = false

    override suspend fun search(filter: CampusLocationFilter): Result<List<CampusLocation>> {
      filters += filter
      if (gates.isNotEmpty()) return gates.removeFirst().await()
      if (failure) return Result.failure(IllegalStateException("search failed"))
      val query = filter.query.orEmpty().filterNot(Char::isWhitespace)
      return Result.success(
          all.filter { it.name.filterNot(Char::isWhitespace).contains(query, ignoreCase = true) }
      )
    }

    override suspend fun getAllLocations(): Result<List<CampusLocation>> = Result.success(all)

    override suspend fun getZones(): Result<List<String>> = Result.success(listOf("CO", "INM"))
  }

  private class CancellationSwallowingCampusLocationRepository(
      private val gate: CompletableDeferred<List<CampusLocation>>,
      private val release: CompletableDeferred<Unit>,
  ) : CampusLocationRepository {
    override suspend fun search(filter: CampusLocationFilter): Result<List<CampusLocation>> {
      if (filter.query == "co") {
        val result = runCatching { gate.await() }
        withContext(NonCancellable) { release.await() }
        return result
      }
      return Result.success(listOf(location("INM 011")))
    }

    override suspend fun getAllLocations(): Result<List<CampusLocation>> =
        Result.success(emptyList())

    override suspend fun getZones(): Result<List<String>> = Result.success(emptyList())
  }

  private companion object {
    val defaultLocations =
        listOf("CO 01", "CO 010", "CO 011", "INM 011", "BC 03", "CM 1 5").map(::location)

    fun location(name: String) =
        CampusLocation(name, "CO", CampusLocationType.LECTURE_ROOM, 1, Location(0.0, 0.0))
  }
}
