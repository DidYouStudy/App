// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: OpenAI Codex
package com.android.sample.ui.groupsession

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import com.android.sample.model.event.EventDetails
import com.android.sample.model.event.EventType
import com.android.sample.model.event.GroupSession
import com.android.sample.model.location.CampusLocationRepositoryProvider
import com.android.sample.model.location.Location
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.google.maps.android.compose.CameraPositionState
import java.time.Instant
import kotlinx.coroutines.runBlocking

/** Test tags of the map content. */
object GroupSessionMapTestTags {
  /** The horizontal carousel of session cards shown at the bottom once a pin is tapped. */
  const val SESSION_LIST = "group_session_map_session_list"

  /** Page indicator dots shown below the carousel when a room has multiple sessions. */
  const val SESSION_CAROUSEL_INDICATOR = "group_session_map_session_carousel_indicator"

  /** The marker representing the user's current location on the map. */
  const val USER_LOCATION_MARKER = "group_session_map_user_location_marker"

  /** The circle representing the active distance filter radius on the map. */
  const val FILTER_RADIUS_CIRCLE = "group_session_map_filter_radius_circle"
}

/**
 * The map view of the group session screen: a pin per room, and, once a pin is tapped, the cards of
 * the sessions held in that room in a list at the bottom. Tapping the map away from a pin closes
 * the list.
 *
 * Pin selection and external recenter requests via [cameraDestination] flow through a single
 * [CameraDestination] passed to [GroupSessionMapView]; initial camera placement is handled by
 * [GroupSessionMapView] when no room is selected. If the selected room disappears from [rooms], it
 * is deselected for good: the list does not reopen when sessions return to that room.
 *
 * @param rooms Rooms that have sessions, each with its sessions' list items.
 * @param now Reference time of the cards' relative labels.
 * @param onJoin Called with the session ID when a card's join button is pressed.
 * @param onLeave Called with the session ID when a card's leave button is pressed.
 * @param onEdit Called with the session ID when the creator of a session presses its edit button.
 * @param onParticipantsClick Called with the session ID when its participants pill is pressed.
 * @param initialSelectedRoom Name of the room selected when the map first appears, or null for
 *   none. Mainly for tests of the cards, which cannot tap a pin on the stand-in map.
 * @param cameraPositionState Camera of the map, passed on to [GroupSessionMapView] for a caller
 *   that needs to read or move it, such as instrumented tests; by default the map makes its own.
 * @param actionsEnabled Whether the cards' join, leave and edit buttons can be pressed; false while
 *   the device is offline.
 * @param filterRadiusMeters Active distance filter radius in metres, or null when no distance
 *   filter is applied.
 */
@Composable
fun GroupSessionMapContent(
    rooms: List<RoomSessions>,
    now: Instant,
    onJoin: (String) -> Unit,
    onLeave: (String) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialSelectedRoom: String? = null,
    selectedRoom: String? = null,
    onSelectedRoomChange: ((String?) -> Unit)? = null,
    onLocationClick: (GroupSessionItem) -> Unit = {},
    cameraPositionState: CameraPositionState? = null,
    userLocation: Location? = null,
    cameraDestination: CameraDestination? = null,
    hasLocationPermission: Boolean = false,
    campusCenter: Location = defaultCampusCenter(),
    onParticipantsClick: (String) -> Unit = {},
    actionsEnabled: Boolean = true,
    filterRadiusMeters: Int? = null,
) {
  // Supports both state hosting (controlled by parent via selectedRoom/onSelectedRoomChange)
  // and self-contained state (uncontrolled, falling back to internalSelectedRoom initialized with
  // initialSelectedRoom).
  var internalSelectedRoom by rememberSaveable { mutableStateOf(initialSelectedRoom) }
  val activeSelectedRoom = if (onSelectedRoomChange != null) selectedRoom else internalSelectedRoom
  val updateSelectedRoom: (String?) -> Unit = { room ->
    if (onSelectedRoomChange != null) {
      onSelectedRoomChange(room)
    } else {
      internalSelectedRoom = room
    }
  }
  val campusRooms = remember(rooms) { rooms.map { it.room } }
  val selected = rooms.firstOrNull { it.room.name == activeSelectedRoom }
  // A room no longer in the rooms list should no longer be selected. Without this, the saved name
  // would reopen the list on its own if a session in that room appeared again. It is an effect
  // because state must not be written while composing.
  LaunchedEffect(activeSelectedRoom, selected == null) {
    if (activeSelectedRoom != null && selected == null) updateSelectedRoom(null)
  }
  var internalDestinationTrigger by remember { mutableIntStateOf(0) }
  var lastFocusedRoom by remember { mutableStateOf(selected?.room?.name) }
  var internalDestination by remember {
    mutableStateOf(
        selected?.let { CameraDestination(it.room.location, internalDestinationTrigger) }
    )
  }

  LaunchedEffect(selected) {
    if (selected == null) {
      lastFocusedRoom = null
    } else if (selected.room.name != lastFocusedRoom) {
      lastFocusedRoom = selected.room.name
      internalDestination = CameraDestination(selected.room.location, ++internalDestinationTrigger)
    }
  }

  LaunchedEffect(cameraDestination) {
    if (cameraDestination != null) {
      lastFocusedRoom = null
      internalDestination =
          CameraDestination(cameraDestination.location, ++internalDestinationTrigger)
      updateSelectedRoom(null)
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    GroupSessionMapView(
        rooms = campusRooms,
        cameraDestination = internalDestination,
        onMarkerClick = { roomName ->
          updateSelectedRoom(roomName)
          rooms
              .firstOrNull { it.room.name == roomName }
              ?.let { roomSessions ->
                lastFocusedRoom = roomName
                internalDestination =
                    CameraDestination(roomSessions.room.location, ++internalDestinationTrigger)
              }
        },
        onMapClick = {
          val previouslySelected = selected
          lastFocusedRoom = null
          updateSelectedRoom(null)
          if (previouslySelected != null) {
            internalDestination =
                CameraDestination(
                    previouslySelected.room.location,
                    ++internalDestinationTrigger,
                    resetZoom = true,
                )
          }
        },
        cameraPositionState = cameraPositionState,
        userLocation = userLocation,
        hasLocationPermission = hasLocationPermission,
        campusCenter = campusCenter,
        filterRadiusMeters = filterRadiusMeters,
    )
    if (selected != null) {
      SessionCardCarousel(
          room = selected,
          now = now,
          onJoin = onJoin,
          onLeave = onLeave,
          onEdit = onEdit,
          onLocationClick = onLocationClick,
          onParticipantsClick = onParticipantsClick,
          actionsEnabled = actionsEnabled,
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.large),
      )
    }
  }
}

/**
 * Floating horizontal carousel of a room's session cards overlaid directly on the map.
 *
 * Cards render without an outer container surface so the map remains visible around their edges,
 * and can be swiped horizontally when multiple sessions share the same room.
 */
@Composable
private fun SessionCardCarousel(
    room: RoomSessions,
    now: Instant,
    onJoin: (String) -> Unit,
    onLeave: (String) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLocationClick: (GroupSessionItem) -> Unit = {},
    onParticipantsClick: (String) -> Unit,
    actionsEnabled: Boolean = true,
) {
  // Keyed by room name so switching to another pin resets the pager to the first session.
  key(room.room.name) {
    val pagerState = rememberPagerState(pageCount = { room.items.size })
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
      HorizontalPager(
          state = pagerState,
          key = { page -> room.items[page].session.id },
          contentPadding = PaddingValues(horizontal = Spacing.large, vertical = Spacing.small),
          pageSpacing = Spacing.medium,
          verticalAlignment = Alignment.Bottom,
          modifier = Modifier.fillMaxWidth().testTag(GroupSessionMapTestTags.SESSION_LIST),
      ) { page ->
        val item = room.items[page]
        GroupSessionCard(
            item = item,
            now = now,
            onJoin = onJoin,
            onLeave = onLeave,
            onEdit = onEdit,
            onLocationClick = onLocationClick,
            onParticipantsClick = { onParticipantsClick(item.session.id) },
            actionsEnabled = actionsEnabled,
            elevation = Dimens.mapSessionCardElevation,
        )
      }
      if (room.items.size > 1) {
        SessionCarouselIndicator(
            pageCount = room.items.size,
            currentPage = pagerState.currentPage,
            modifier = Modifier.testTag(GroupSessionMapTestTags.SESSION_CAROUSEL_INDICATOR),
        )
      }
    }
  }
}

/** Page indicator dots showing which session is active in the map carousel. */
@Composable
private fun SessionCarouselIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(pageCount) { page ->
      val isSelected = page == currentPage
      val size =
          if (isSelected) Dimens.pagerIndicatorActiveDotSize
          else Dimens.pagerIndicatorInactiveDotSize
      val color =
          if (isSelected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.outlineVariant
      Box(modifier = Modifier.size(size).clip(CircleShape).background(color))
    }
  }
}

/**
 * Preview of the map content with two sample rooms, each holding sessions. The rooms are the real
 * ones of the bundled campus data, so their names and coordinates are exact.
 *
 * @param cameraPositionState Camera of the map, for tests that need to read or move it.
 */
@Preview(showBackground = true)
@Composable
internal fun GroupSessionMapContentPreview(cameraPositionState: CameraPositionState? = null) {
  val now = Instant.parse("2030-01-01T09:00:00Z")
  val context = LocalContext.current
  // Effects do not run in a static preview, so the bundled rooms are read right here; the file is
  // small.
  val campusRooms = remember {
    runBlocking {
      CampusLocationRepositoryProvider.getRepository(context).getAllLocations().getOrThrow()
    }
        .associateBy { it.name }
  }

  fun room(name: String) = checkNotNull(campusRooms[name]) { "No campus room named $name" }

  fun item(id: String, subject: String, type: EventType, room: String, startsInHours: Long) =
      GroupSessionItem(
          session =
              GroupSession(
                  id = id,
                  createdBy = "creator",
                  memberIds = listOf("creator", "member"),
                  details =
                      EventDetails(
                          type = type,
                          subject = subject,
                          startsAt = now.plusSeconds(startsInHours * SECONDS_PER_HOUR),
                          endsAt = now.plusSeconds((startsInHours + 1) * SECONDS_PER_HOUR),
                          location = room,
                      ),
                  createdAt = now,
              ),
          isMember = false,
          isCreator = false,
      )

  DidYouStudyTheme {
    GroupSessionMapContent(
        rooms =
            listOf(
                RoomSessions(
                    room(PREVIEW_FIRST_ROOM),
                    listOf(
                        item(
                            "s1",
                            "Linear Algebra",
                            EventType.STUDY_SESSION,
                            PREVIEW_FIRST_ROOM,
                            1,
                        ),
                        item(
                            "s2",
                            "Software Architecture",
                            EventType.PROJECT,
                            PREVIEW_FIRST_ROOM,
                            3,
                        ),
                    ),
                ),
                RoomSessions(
                    room(PREVIEW_SECOND_ROOM),
                    listOf(
                        item(
                            "s3",
                            "Thermodynamics",
                            EventType.EXERCISE_SESSION,
                            PREVIEW_SECOND_ROOM,
                            2,
                        )
                    ),
                ),
            ),
        now = now,
        onJoin = {},
        onLeave = {},
        onEdit = {},
        cameraPositionState = cameraPositionState,
    )
  }
}

/** Names of the two campus rooms the preview shows sessions in. */
internal const val PREVIEW_FIRST_ROOM = "AAB 0 26"
internal const val PREVIEW_SECOND_ROOM = "CM 1 121"

private const val SECONDS_PER_HOUR = 3600L
