// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini <noreply@google.com>
package com.android.sample.ui.groupsession

import android.Manifest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.android.sample.R
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import com.android.sample.model.location.CampusLocationRepositoryProvider
import com.android.sample.model.location.Location
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.rememberCameraPositionState
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests of [GroupSessionMapContent] with the real Google map, on a device or emulator with Google
 * Play services and a Maps key: tapping a real pin opens the cards of its room. The unit tests of
 * the content use a stand-in for the map, so this covers what they cannot, the pins themselves.
 * Without a valid key the map draws no pins, so these tests fail.
 *
 * A pin is not a node of the Compose tree, so a test finds it by tapping where its room is. A tap
 * that opens the room's cards therefore shows that the pin is drawn there and can be tapped. That
 * is also how [GroupSessionMapContentPreview] is tested, with the real rooms of the campus data.
 */
@RunWith(AndroidJUnit4::class)
class GroupSessionMapContentRealMapTest {

  @get:Rule(order = 0)
  val permissionRule: GrantPermissionRule =
      GrantPermissionRule.grant(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
      )

  @get:Rule(order = 1) val composeTestRule = createComposeRule()

  private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
  private val now = Instant.parse("2030-01-01T09:00:00Z")

  // Two rooms close enough to both be on screen at the start zoom.
  private val aab = MapTestDriver.lectureRoom("AAB 0 26", Location(46.5191, 6.5660))
  private val cm = MapTestDriver.lectureRoom("CM 1 121", Location(46.5191, 6.5676))
  private val rooms =
      listOf(
          RoomSessions(aab, listOf(item("s1", "Maths"), item("s2", "Physics"))),
          RoomSessions(cm, listOf(item("s3", "Chemistry"))),
      )

  private lateinit var camera: CameraPositionState
  private val map = MapTestDriver(composeTestRule) { camera }

  private fun item(id: String, subject: String) =
      GroupSessionItem(
          session =
              GroupSession(
                  id = id,
                  createdBy = "creator",
                  memberIds = listOf("creator"),
                  details =
                      EventDetails(
                          type = EventType.STUDY_SESSION,
                          subject = subject,
                          startsAt = now.plusSeconds(3600),
                          endsAt = now.plusSeconds(7200),
                      ),
                  createdAt = now,
              ),
          isMember = false,
          isCreator = false,
      )

  private fun showContent(
      userLocation: Location? = null,
      filterRadiusMeters: Int? = null,
      initialSelectedRoom: String? = null,
  ) {
    composeTestRule.setContent {
      camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(46.5191, 6.5668), START_ZOOM)
      }
      GroupSessionMapContent(
          rooms = rooms,
          now = now,
          onJoin = {},
          onLeave = {},
          onEdit = {},
          initialSelectedRoom = initialSelectedRoom,
          cameraPositionState = camera,
          userLocation = userLocation,
          filterRadiusMeters = filterRadiusMeters,
      )
    }
    map.waitForMap()
  }

  // The rooms of the preview, as the campus data places them.
  private val previewRooms: Map<String, LatLng> by lazy {
    runBlocking {
      CampusLocationRepositoryProvider.getRepository(targetContext).getAllLocations().getOrThrow()
    }
        .associate { it.name to it.location.toLatLng() }
  }

  private fun previewRoom(name: String) = checkNotNull(previewRooms[name])

  private fun betweenThePreviewRooms() =
      MapTestDriver.midpoint(previewRoom(PREVIEW_FIRST_ROOM), previewRoom(PREVIEW_SECOND_ROOM))

  /** Shows the preview, with the camera on both of its rooms. */
  private fun showPreview() {
    val resources = targetContext.resources
    val campusCenter =
        LatLng(
            ResourcesCompat.getFloat(resources, R.dimen.map_campus_center_latitude).toDouble(),
            ResourcesCompat.getFloat(resources, R.dimen.map_campus_center_longitude).toDouble(),
        )
    composeTestRule.setContent {
      // Starting on the campus centre, where the content first sends the camera, so that it makes
      // no move of its own later.
      camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(campusCenter, PREVIEW_ZOOM)
      }
      GroupSessionMapContentPreview(cameraPositionState = camera)
    }
    map.waitForMap()
    showBothPreviewRooms()
  }

  /**
   * Puts both rooms of the preview on the screen, whatever its size. Tapping a pin zooms in on it,
   * which can push the other room off the screen, so tests do this again before tapping another.
   */
  private fun showBothPreviewRooms() {
    map.waitForCameraStill()
    map.moveCameraTo(betweenThePreviewRooms(), PREVIEW_ZOOM)
  }

  private fun listIsShown() =
      composeTestRule
          .onAllNodesWithTag(GroupSessionMapTestTags.SESSION_LIST)
          .fetchSemanticsNodes()
          .isNotEmpty()

  private fun isShown(text: String) =
      composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

  /** Tapping a pin opens the cards of its room only; tapping another pin switches to its cards. */
  @Test
  fun tappingPins_showsTheCardsOfTheTappedRoomOnly() {
    showContent()
    assert(!listIsShown()) // no list before any tap

    map.tapPinUntil(aab.location.toLatLng()) { listIsShown() }
    composeTestRule.onNodeWithText("Maths").assertIsDisplayed()
    assert(!isShown("Chemistry"))

    // Tapping the first pin zoomed in, pushing the second pin off-screen; frame both again.
    map.waitForCameraStill()
    map.moveCameraTo(LatLng(46.5191, 6.5668), START_ZOOM)
    map.tapPinUntil(cm.location.toLatLng()) { isShown("Chemistry") }
    assert(!isShown("Maths"))
  }

  /** Tapping a pin in [GroupSessionMapContent] focuses the camera on its room at focus zoom. */
  @Test
  fun tappingAPin_focusesCameraOnItsRoomAtLeastToFocusZoom() {
    showContent()
    val focusZoom = ResourcesCompat.getFloat(targetContext.resources, R.dimen.map_focus_zoom)

    map.tapPinUntil(aab.location.toLatLng()) { listIsShown() }
    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) {
      val position = camera.position
      !camera.isMoving &&
          kotlin.math.abs(position.target.latitude - aab.location.latitude) < 0.0002 &&
          kotlin.math.abs(position.target.longitude - aab.location.longitude) < 0.0002 &&
          position.zoom >= focusZoom - 0.05f
    }
  }

  @Test
  fun tappingTheMapAwayFromPins_closesTheList() {
    showContent()
    map.tapPinUntil(aab.location.toLatLng()) { listIsShown() }
    map.waitForCameraStill()

    // North of the pin, in the half of the screen the list does not cover.
    map.tapAt(LatLng(46.5194, 6.5660))

    val defaultZoom = ResourcesCompat.getFloat(targetContext.resources, R.dimen.map_default_zoom)
    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) {
      !listIsShown() &&
          !camera.isMoving &&
          kotlin.math.abs(camera.position.zoom - defaultZoom) < 0.05f
    }
  }

  /** Waits until the camera stops moving with all four extremes of the filter circle visible. */
  private fun waitForCircleInView(userLocation: Location, radiusMeters: Int) {
    val expectedBounds =
        circleBounds(FilterArea(userLocation, radiusMeters), targetContext.resources)
    val north = LatLng(expectedBounds.northeast.latitude, userLocation.longitude)
    val south = LatLng(expectedBounds.southwest.latitude, userLocation.longitude)
    val east = LatLng(userLocation.latitude, expectedBounds.northeast.longitude)
    val west = LatLng(userLocation.latitude, expectedBounds.southwest.longitude)

    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) {
      val visibleBounds = composeTestRule.runOnUiThread {
        checkNotNull(camera.projection).visibleRegion.latLngBounds
      }
      !camera.isMoving &&
          visibleBounds.contains(north) &&
          visibleBounds.contains(south) &&
          visibleBounds.contains(east) &&
          visibleBounds.contains(west)
    }
  }

  /**
   * With a filter radius set, the camera fits all four extreme points of the circle and pins inside
   * it remain tappable.
   */
  @Test
  fun filterRadius_fitsCircleInCameraAndPinsInsideRemainTappable() {
    val userLocation = Location(46.5191, 6.5668)
    showContent(userLocation = userLocation, filterRadiusMeters = 500)
    waitForCircleInView(userLocation, 500)

    map.tapPinUntil(aab.location.toLatLng()) { listIsShown() }
    composeTestRule.onNodeWithText("Maths").assertIsDisplayed()
  }

  /** Changing the filter radius re-fits the camera so the new circle remains visible. */
  @Test
  fun filterRadius_changingRadiusRefitsCameraToNewCircle() {
    val userLocation = Location(46.5191, 6.5668)
    var radiusMeters by mutableStateOf<Int?>(250)
    composeTestRule.setContent {
      camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(46.5191, 6.5668), START_ZOOM)
      }
      GroupSessionMapContent(
          rooms = rooms,
          now = now,
          onJoin = {},
          onLeave = {},
          onEdit = {},
          cameraPositionState = camera,
          userLocation = userLocation,
          hasLocationPermission = true,
          filterRadiusMeters = radiusMeters,
      )
    }
    map.waitForMap()
    waitForCircleInView(userLocation, 250)

    radiusMeters = 1000
    composeTestRule.waitForIdle()
    waitForCircleInView(userLocation, 1000)
  }

  /** Tapping inside the filter circle away from pins behaves like a map tap and closes the list. */
  @Test
  fun filterRadius_tappingInsideCircleClosesOpenSessionList() {
    val userLocation = Location(46.5191, 6.5668)
    val focusZoom = ResourcesCompat.getFloat(targetContext.resources, R.dimen.map_focus_zoom)
    showContent(userLocation = userLocation, filterRadiusMeters = 500)
    waitForCircleInView(userLocation, 500)

    map.tapPinUntil(aab.location.toLatLng()) { listIsShown() }
    // Wait until the pin-focus zoom finishes before tapping north of the pin; at the zoomed-out
    // circle view, 0.0003° north is only a few dp away and can land on the pin itself.
    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) {
      !camera.isMoving && camera.position.zoom >= focusZoom - 0.05f
    }
    map.waitForCameraStill()

    // Tap inside the circle north of the pin, in the half of the screen the list does not cover.
    map.tapAt(LatLng(46.5194, 6.5660))

    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) { !listIsShown() }
  }

  /**
   * Opening the map on a selected room while a filter radius is active focuses the room instead of
   * zooming out to fit the circle.
   */
  @Test
  fun filterRadius_withInitialSelectedRoom_focusesRoomInsteadOfCircle() {
    val userLocation = Location(46.5191, 6.5668)
    val focusZoom = ResourcesCompat.getFloat(targetContext.resources, R.dimen.map_focus_zoom)
    showContent(
        userLocation = userLocation,
        filterRadiusMeters = 500,
        initialSelectedRoom = aab.name,
    )

    composeTestRule.waitUntil(MapTestDriver.TIMEOUT_MS) {
      val position = camera.position
      !camera.isMoving &&
          kotlin.math.abs(position.target.latitude - aab.location.latitude) < 0.0002 &&
          kotlin.math.abs(position.target.longitude - aab.location.longitude) < 0.0002 &&
          position.zoom >= focusZoom - 0.05f
    }
    assert(listIsShown())
  }

  /** The preview shows no cards at first, then the session cards of whichever room is tapped. */
  @Test
  fun preview_tappingEachRoomsPin_showsItsSessionCards() {
    showPreview()
    assert(!listIsShown()) // no cards before any tap

    map.tapPinUntil(previewRoom(PREVIEW_FIRST_ROOM)) { listIsShown() }
    composeTestRule.onNodeWithText("Linear Algebra").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(GroupSessionMapTestTags.SESSION_LIST)
        .performScrollToNode(hasText("Software Architecture"))
    composeTestRule.onNodeWithText("Software Architecture").assertIsDisplayed()
    assert(!isShown("Thermodynamics"))

    // The first tap zoomed in, so bring the other room back on the screen.
    showBothPreviewRooms()
    map.tapPinUntil(previewRoom(PREVIEW_SECOND_ROOM)) { isShown("Thermodynamics") }
    assert(!isShown("Linear Algebra"))
    assert(!isShown("Software Architecture"))
  }

  /** With no room selected, the content leaves the camera where it started instead of moving it. */
  @Test
  fun noSelectedRoom_preservesInitialCameraPositionAndZoom() {
    val startTarget = LatLng(46.5175, 6.5610)
    val startZoom = 15f
    composeTestRule.setContent {
      camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(startTarget, startZoom)
      }
      GroupSessionMapContent(
          rooms = rooms,
          now = now,
          onJoin = {},
          onLeave = {},
          onEdit = {},
          cameraPositionState = camera,
      )
    }
    map.waitForMap()
    map.waitForCameraStill()

    val position = camera.position
    assert(kotlin.math.abs(position.target.latitude - startTarget.latitude) < 0.0002)
    assert(kotlin.math.abs(position.target.longitude - startTarget.longitude) < 0.0002)
    assert(kotlin.math.abs(position.zoom - startZoom) < 0.05f)
  }

  private companion object {
    // Test geometry, not the app's zoom: close enough in to tell the test rooms apart, which are
    // about 150 dp apart at this zoom, so both are on screen even on a small one.
    const val START_ZOOM = 17f

    // Test geometry, not the app's zoom: far enough in to tell the preview's pins apart, far enough
    // out to hold both on a small screen.
    const val PREVIEW_ZOOM = 16f
  }
}
