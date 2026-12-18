// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Codex AI Agent
// Co-authored-by: GitHub Copilot
// Co-authored-by: Claude AI Agent
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: OpenAI Codex
// Co-authored-by: Gemini 4 Neon
// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.theme

import androidx.compose.ui.unit.dp

/** Shared design tokens; use these instead of dp literals in screens. */
object Spacing {
  val extraExtraSmall = 2.dp
  val extraSmall = 4.dp
  val small = 8.dp
  val mediumSmall = 10.dp
  val medium = 12.dp
  val mediumLarge = 14.dp
  val large = 16.dp
  val extraLarge = 20.dp
  val extraExtraLarge = 24.dp
}

/** Shared design tokens; use these instead of dp literals in screens. */
object Dimens {
  val borderThin = 1.dp
  val cornerSmall = 8.dp
  val cornerMedium = 12.dp
  val cornerLarge = 16.dp
  val cornerExtraLarge = 24.dp
  val cornerFull = 32.dp
  val cardPadding = 18.dp
  val avatarSizeLarge = 56.dp
  val avatarSizeMedium = 40.dp
  val avatarSizeSmall = 20.dp
  val iconSizeSmall = 16.dp
  val actionButtonHeight = 40.dp
  val actionButtonWidth = 88.dp
  val groupSessionActionProgressSize = 20.dp
  val groupSessionCardElevation = 0.dp

  // Dashboard "Your day" timeline dimensions
  val sessionTimelineTimeMinWidth = 44.dp
  val sessionTimelineRailWidth = 12.dp
  val sessionTimelineDotSize = 11.dp
  val sessionTimelineLineWidth = 2.dp
  val sessionTimelineDotGap = 2.dp
  val sessionParticipantsPillHeight = 30.dp
  val yourDayEmptyMinHeight = 80.dp
  val fabClearance = 88.dp
  /** Standard Material 3 floating action button size, used to align sibling floating controls. */
  val fabSize = 56.dp
  val statsFocusRingSize = 68.dp
  val statsFocusRingStroke = 7.dp
  val signInLogoSize = 200.dp
  val signInTopSpacing = 125.dp
  val signInLogoToTitleSpacing = 75.dp
  val signInTitleToButtonSpacing = 172.dp
  val signInLoadingIndicatorSize = 24.dp
  val signInErrorHorizontalPadding = 24.dp
  val googleButtonWidth = 250.dp
  val googleButtonHeight = 40.dp
  val googleButtonHorizontalPadding = 12.dp
  val googleLogoSize = 20.dp
  val profileButtonPadding = 12.dp
  /** Matches the "Generic avatar" of the Figma app bar. */
  val profileButtonSize = 49.dp
  val profileButtonIconSize = 28.dp
  val cornerExtraSmall = 4.dp
  val iconSizeMedium = 20.dp

  // Subject statistics detail screen
  /** Width of one session focus ring with its labels. */
  val subjectStatsSessionRingSize = 52.dp
  val subjectStatsSessionRingStroke = 5.5.dp
  val subjectStatsCardCorner = 16.dp
  val subjectStatsCardBorder = 1.dp

  // Settings screen
  val settingsHorizontalPadding = 7.dp
  val settingsAvatarSize = 76.dp
  val settingsAvatarIconSize = 52.dp
  val settingsLoadingIndicatorSize = 24.dp
  val settingsEditButtonVerticalPadding = 6.dp
  val settingsPillButtonHeight = 50.dp
  val settingsPillIconSize = 22.dp
  val settingsLogoutButtonHeight = 52.dp
  val settingsSwitchRowVerticalPadding = 4.dp
  /** Opacity of Settings controls that are switched off, matching the Material disabled state. */
  const val SETTINGS_DISABLED_ALPHA = 0.38f
  const val SETTINGS_PREVIEW_HEIGHT_DP = 1100

  // Preferences screen
  val preferencesWideButtonHeight = 56.dp
  val preferencesChoiceHeight = 40.dp
  val preferencesEventTypeChipWidth = 85.dp
  /** Height of the preview showing content scrolled behind the disabled Save button. */
  const val PREFERENCES_DISABLED_SAVE_PREVIEW_HEIGHT_DP = 640
  /** Maximum height of the preferred-locations dialog's scrollable content. */
  val preferredLocationsMaxHeight = 350.dp

  // Height for group-session filter choices.
  val filterChoiceButtonHeight = 48.dp
  val groupSessionFilterTypeChipWidth = 85.dp
  // Height for the group-session filter action.
  val filterActionButtonHeight = 56.dp
  val groupSessionZoneMenuMaxHeight = 392.dp
  val groupSessionZoneMenuItemHeight = 56.dp
  val groupSessionZoneMenuShadowElevation = 8.dp

  // Calendar screen
  val calendarWeekSwitchHeaderHeight = 52.dp
  val calendarWeekSwitchHeaderHeightLandscape = 40.dp
  val calendarWeekNavigationButtonSize = 36.dp
  val calendarDayHeaderHeight = 54.dp
  val calendarDayHeaderHeightLandscape = 42.dp
  val calendarDayHeaderBorderWidth = 0.5.dp
  val calendarDayNumberSlotSize = 20.dp
  val calendarTodayCircleSize = 22.dp
  val calendarDayLabelVerticalOffset = (-5).dp
  val calendarHourLabelVerticalOffset = (-8).dp
  val calendarTimeAxisWidth = 48.dp
  val calendarInitialLabelClearance = 14.dp
  val calendarTodayChipHorizontalPadding = 8.dp
  val calendarTodayChipVerticalPadding = 4.dp
  val calendarLoadingSignSize = 24.dp
  val calendarRetryButtonWidth = 90.dp
  val calendarRetryButtonHeight = 48.dp
  val calendarEventCardCorner = 6.dp
  val calendarEventCardMinHeight = 34.dp
  val calendarGroupIconSize = 10.dp
  val calendarMinHourRowHeight = 48.dp
  // Event planning & form dimensions
  val borderMedium = 1.5.dp
  val cornerPill = 30.dp
  val pillMinHeight = 54.dp
  val pillHorizontalPadding = 20.dp
  val pillVerticalPadding = 14.dp
  val formHorizontalPadding = 24.dp
  val formVerticalPadding = 8.dp
  val formSpacing = 8.dp
  val saveButtonHorizontalPadding = 24.dp
  val saveButtonVerticalPadding = 8.dp
  val saveButtonHeight = 54.dp
  val saveButtonProgressSize = 24.dp
  val progressIndicatorStrokeWidth = 2.dp
  val taskRowHorizontalPadding = 12.dp
  val taskRowVerticalPadding = 4.dp
  val taskTextStartPadding = 4.dp
  val errorVerticalPadding = 4.dp
  val dialogCornerRadius = 28.dp
  val subjectPickerMaxHeight = 350.dp
  val screenHorizontalPadding = 16.dp
  val contentTopSpacing = 12.dp
  val titleToMetaSpacing = 4.dp
  val metaRowSpacing = 4.dp
  val sectionSpacing = 12.dp
  val sectionLabelToContentSpacing = 4.dp
  val taskListSpacing = 8.dp
  val actionButtonSpacing = 8.dp
  val actionsTopPadding = 16.dp
  val actionsBottomPadding = 24.dp
  val locationPickerMaxHeight = 350.dp
  val noPadding = 0.dp

  // Group session map
  /** Pin: a droplet with its tip down and a white dot in the middle. */
  val mapMarkerWidth = 32.dp
  val mapMarkerHeight = 40.dp
  val mapMarkerDotDiameter = 12.dp
  val mapFilterRadiusStrokeWidth = 1.5.dp
  val mapFilterRadiusCameraPadding = 48.dp
  /** Elevation for floating session cards displayed over the map. */
  val mapSessionCardElevation = 8.dp
  /**
   * Bottom content padding applied to GoogleMap while a session card is open so pins stay visible.
   */
  val mapSelectedCardBottomPadding = 260.dp
  val datePickerInputHeight = 260.dp
  val datePickerCalendarHeight = 512.dp
  val datePickerMaxLandscapeHeight = 120.dp
  val datePickerMinimumHeight = 200.dp

  // Current Event Ring & Card Design Tokens
  val currentSessionRingSize = 210.dp
  val currentSessionRingStrokeWidth = 30.dp
  val currentSessionRingDashLength = 3.dp
  val currentSessionRingCenterTextMaxWidth = 125.dp
  val currentSessionTasksMaxHeight = 150.dp
  val pagerIndicatorActiveDotSize = 8.dp
  val pagerIndicatorInactiveDotSize = 6.dp
}
