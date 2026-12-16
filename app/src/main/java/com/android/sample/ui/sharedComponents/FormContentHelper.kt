// Co-authored-by: Codex AI Agent
// Co-authored-by: Claude AI Agent
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.sharedComponents

import android.content.res.Configuration
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.sample.R
import com.android.sample.model.event.EventTask
import com.android.sample.model.event.EventTextLimits
import com.android.sample.model.event.EventType
import com.android.sample.model.event.applyTextLimit
import com.android.sample.model.location.CampusLocation
import com.android.sample.ui.theme.AlphaTokens
import com.android.sample.ui.theme.AnimationTokens
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing
import com.android.sample.ui.theme.label
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Renders a bold section title label for form fields. */
@Composable
fun SectionLabel(text: String, testTag: String) {
  Text(
      text = text,
      color = MaterialTheme.colorScheme.onBackground,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.testTag(testTag),
  )
}

/** Clickable pill styled identically to dropdowns and date/time pickers using theme colors. */
@Composable
fun SelectorFieldPill(
    valueText: String?,
    placeholderText: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    hasDropdownArrow: Boolean = false,
    isError: Boolean = false,
    onClear: (() -> Unit)? = null,
    clearButtonTestTag: String? = null,
) {
  val shape = RoundedCornerShape(Dimens.cornerPill)
  Box(
      modifier =
          modifier
              .fillMaxWidth()
              .heightIn(min = Dimens.pillMinHeight)
              .clip(shape)
              .background(MaterialTheme.colorScheme.secondaryContainer)
              .then(
                  if (isError) {
                    Modifier.border(Dimens.borderMedium, MaterialTheme.colorScheme.error, shape)
                  } else {
                    Modifier
                  }
              )
              .clickable(onClick = onClick)
              .padding(
                  horizontal = Dimens.pillHorizontalPadding,
                  vertical = Dimens.pillVerticalPadding,
              )
              .testTag(testTag),
      contentAlignment = Alignment.CenterStart,
  ) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          text = if (!valueText.isNullOrBlank()) valueText else placeholderText,
          color =
              if (!valueText.isNullOrBlank()) MaterialTheme.colorScheme.onSecondaryContainer
              else
                  MaterialTheme.colorScheme.onSecondaryContainer.copy(
                      alpha = AlphaTokens.PLACEHOLDER
                  ),
          style = MaterialTheme.typography.bodyMedium,
      )
      if (onClear != null && !valueText.isNullOrBlank()) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = stringResource(R.string.clear_field_content_description),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier =
                Modifier.size(Dimens.iconSizeMedium)
                    .clickable(onClick = onClear)
                    .then(
                        if (clearButtonTestTag != null) Modifier.testTag(clearButtonTestTag)
                        else Modifier
                    ),
        )
      } else if (hasDropdownArrow) {
        Icon(
            imageVector = Icons.Default.ArrowDropDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
    }
  }
}

/**
 * Expandable multi-line field with the primary stroke and secondary container fill.
 *
 * @param value Text shown in the field.
 * @param onValueChange Called with the new text, already cut to [maxLength].
 * @param placeholder Hint shown while the field is empty.
 * @param testTag Test tag applied to the field.
 * @param modifier Modifier applied to the field.
 * @param minLines Fewest lines the field shows.
 * @param maxLength Most characters the field accepts.
 * @param onCut Called after [onValueChange] with the text that was kept, when an edit did not fit.
 */
@Composable
fun OutlinedInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLength: Int = EventTextLimits.DESCRIPTION,
    onCut: (String) -> Unit = {},
) {
  var isFocused by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(Dimens.cornerPill)
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val coroutineScope = rememberCoroutineScope()
  TextField(
      value = value,
      onValueChange = {
        val limited = applyTextLimit(current = value, newValue = it, limit = maxLength)
        onValueChange(limited)
        if (limited != it) onCut(limited)
      },
      placeholder = {
        Text(
            text = placeholder,
            color =
                MaterialTheme.colorScheme.onSecondaryContainer.copy(
                    alpha = AlphaTokens.PLACEHOLDER
                ),
        )
      },
      minLines = minLines,
      colors = formTextFieldColors(),
      shape = shape,
      modifier =
          modifier
              .fillMaxWidth()
              .bringIntoViewRequester(bringIntoViewRequester)
              .onFocusChanged { focusState ->
                isFocused = focusState.isFocused
                if (focusState.isFocused) {
                  coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
                }
              }
              .then(
                  if (isFocused) {
                    Modifier.border(Dimens.borderMedium, MaterialTheme.colorScheme.primary, shape)
                  } else {
                    Modifier
                  }
              )
              .testTag(testTag),
  )
}

/**
 * Trash can button that deletes one entry of a list. Shared by the task checklist and the tracked
 * subjects list.
 *
 * @param onClick Called when the button is tapped.
 * @param contentDescription Text read by screen readers, naming what is deleted.
 * @param modifier Modifier applied to the button.
 */
@Composable
fun DeleteItemButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
  IconButton(onClick = onClick, modifier = modifier) {
    Icon(
        imageVector = Icons.Outlined.Delete,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
    )
  }
}

/** Single task checklist entry displaying a checkbox, label, and delete action. */
@Composable
fun TaskRowItem(
    task: EventTask,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    itemTag: String,
    checkboxTag: String,
    deleteTag: String,
) {
  TaskCheckRow(
      text = task.text,
      isCompleted = task.isCompleted,
      onToggle = onToggle,
      modifier = Modifier.testTag(itemTag),
      checkboxTag = checkboxTag,
  ) {
    DeleteItemButton(
        onClick = onDelete,
        contentDescription =
            stringResource(R.string.event_planning_delete_task_content_description),
        modifier = Modifier.testTag(deleteTag),
    )
  }
}

/**
 * Pill text field that triggers adding a checklist item.
 *
 * A task is submitted either with the keyboard Done action or by tapping the leading "+" button.
 * Both paths share the same submission logic: the text is only reported when the field is [enabled]
 * and not blank, and the field is cleared afterwards. The "+" button is disabled (and reported as
 * such to accessibility services) while there is nothing to submit; its appearance is unchanged. A
 * [TextLimitMessage] shows under the field once it holds [EventTextLimits.TASK] characters or the
 * last edit was cut.
 *
 * @param onAddTask Called with non-blank text submitted via the keyboard action or the "+" button.
 * @param testTag Test tag applied to the input field.
 * @param submitButtonTestTag Test tag applied to the clickable "+" button.
 * @param modifier Optional modifier for the input field.
 * @param enabled Whether the user can type and submit new tasks.
 */
@Composable
fun AddTaskInputField(
    onAddTask: (String) -> Unit,
    testTag: String,
    submitButtonTestTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  var text by rememberSaveable { mutableStateOf("") }
  var wasCut by rememberSaveable { mutableStateOf(false) }
  var isFocused by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(Dimens.cornerPill)
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val coroutineScope = rememberCoroutineScope()
  val canSubmit = enabled && text.isNotBlank()

  // Single submission path shared by the keyboard Done action and the "+" button.
  fun submitTask() {
    if (canSubmit) {
      onAddTask(text)
      text = ""
      wasCut = false
    }
  }

  Column {
    TextField(
        value = text,
        onValueChange = {
          val limited = applyTextLimit(current = text, newValue = it, limit = EventTextLimits.TASK)
          // After a cut, moving the cursor can report the same text again: keep the message.
          if (it != text) wasCut = limited != it
          text = limited
        },
        enabled = enabled,
        placeholder = {
          Text(
              text = stringResource(R.string.event_planning_add_task_placeholder),
              color =
                  MaterialTheme.colorScheme.onSecondaryContainer.copy(
                      alpha = if (enabled) AlphaTokens.PLACEHOLDER else AlphaTokens.DISABLED
                  ),
          )
        },
        leadingIcon = {
          IconButton(
              onClick = { submitTask() },
              enabled = canSubmit,
              modifier = Modifier.testTag(submitButtonTestTag),
          ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription =
                    stringResource(R.string.event_planning_add_task_content_description),
                tint =
                    if (enabled) {
                      MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                      MaterialTheme.colorScheme.onSecondaryContainer.copy(
                          alpha = AlphaTokens.DISABLED
                      )
                    },
            )
          }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submitTask() }),
        colors = formTextFieldColors(),
        shape = shape,
        modifier =
            modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { focusState ->
                  isFocused = focusState.isFocused
                  if (focusState.isFocused) {
                    coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
                  }
                }
                .then(
                    if (isFocused && enabled) {
                      Modifier.border(Dimens.borderMedium, MaterialTheme.colorScheme.primary, shape)
                    } else {
                      Modifier
                    }
                )
                .testTag(testTag),
    )
    TextLimitMessage(
        length = text.length,
        limit = EventTextLimits.TASK,
        modifier = Modifier.padding(top = Spacing.extraSmall),
        wasCut = wasCut,
    )
  }
}

/**
 * Full-width pill button that shows a progress indicator instead of its label while in progress.
 */
@Composable
fun PillActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    isInProgress: Boolean,
    label: String,
    containerColor: Color,
    contentColor: Color,
    buttonTag: String,
    progressTag: String,
    icon: ImageVector? = null,
) {
  Button(
      onClick = onClick,
      enabled = enabled,
      colors =
          ButtonDefaults.buttonColors(
              containerColor = containerColor,
              contentColor = contentColor,
              disabledContainerColor = containerColor.copy(alpha = AlphaTokens.DISABLED),
              disabledContentColor = contentColor.copy(alpha = AlphaTokens.DISABLED),
          ),
      shape = RoundedCornerShape(Dimens.cornerPill),
      modifier = Modifier.fillMaxWidth().height(Dimens.saveButtonHeight).testTag(buttonTag),
  ) {
    if (isInProgress) {
      CircularProgressIndicator(
          modifier = Modifier.size(Dimens.saveButtonProgressSize).testTag(progressTag),
          color = contentColor,
          strokeWidth = Dimens.progressIndicatorStrokeWidth,
      )
    } else {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
          Icon(imageVector = icon, contentDescription = null, tint = contentColor)
          Spacer(modifier = Modifier.width(Spacing.extraSmall))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = contentColor,
        )
      }
    }
  }
}

/** Material 3 Type dropdown menu matching the types from EventType. */
@Composable
fun EventTypeDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onTypeSelected: (EventType) -> Unit,
    modifier: Modifier = Modifier,
) {
  MaterialTheme(
      shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(Dimens.cornerLarge))
  ) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(Dimens.cornerLarge),
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
      EventType.entries.forEach { type ->
        DropdownMenuItem(
            text = {
              Text(
                  text = type.label(),
                  style = MaterialTheme.typography.bodyLarge,
              )
            },
            onClick = {
              onTypeSelected(type)
              onDismissRequest()
            },
        )
        if (type != EventType.entries.last()) {
          HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.OUTLINE)
          )
        }
      }
    }
  }
}

/** Material 3 DatePickerDialog configured for text input mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDatePickerDialog(
    initialDate: LocalDate?,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
  val initialMillis =
      initialDate?.atStartOfDay(ZoneId.of("UTC"))?.toInstant()?.toEpochMilli()
          ?: System.currentTimeMillis()

  val datePickerState =
      rememberDatePickerState(
          initialSelectedDateMillis = initialMillis,
          initialDisplayMode = DisplayMode.Picker,
      )

  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

  // Smooth height transition for portrait mode
  val portraitTargetHeight by
      animateDpAsState(
          targetValue =
              if (datePickerState.displayMode == DisplayMode.Picker) {
                Dimens.datePickerCalendarHeight
              } else {
                Dimens.datePickerInputHeight
              },
          animationSpec =
              tween(
                  durationMillis = AnimationTokens.DATE_PICKER_HEIGHT_TRANSITION_MS,
                  easing = FastOutSlowInEasing,
              ),
          label = "datePickerHeightAnimation",
      )

  DatePickerDialog(
      onDismissRequest = onDismiss,
      confirmButton = {
        TextButton(
            onClick = {
              datePickerState.selectedDateMillis?.let { millis ->
                val selectedDate =
                    Instant.ofEpochMilli(millis).atZone(ZoneId.of("UTC")).toLocalDate()
                onDateSelected(selectedDate)
              }
              onDismiss()
            }
        ) {
          Text(stringResource(R.string.confirm))
        }
      },
      dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
      properties =
          DialogProperties(
              // In landscape, allowing full-width avoids side clipping
              usePlatformDefaultWidth = !isLandscape
          ),
      modifier =
          Modifier.padding(
              horizontal = if (isLandscape) Dimens.formHorizontalPadding else Dimens.noPadding,
              vertical = if (isLandscape) Dimens.formVerticalPadding else Dimens.noPadding,
          ),
  ) {
    if (isLandscape) {
      // Landscape: limit to viewport height and allow vertical scrolling
      val scrollState = rememberScrollState()
      val windowInfo = LocalWindowInfo.current
      val density = LocalDensity.current
      val maxLandscapeHeight =
          with(density) {
            (windowInfo.containerSize.height.toDp() - Dimens.datePickerMaxLandscapeHeight)
                .coerceAtLeast(Dimens.datePickerMinimumHeight)
          }

      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .heightIn(max = maxLandscapeHeight)
                  .verticalScroll(scrollState)
                  .testTag(FormContentTestTags.LANDSCAPE_DATE_PICKER_SCROLL)
      ) {
        DatePicker(state = datePickerState)
      }
    } else {
      // Portrait: maintain smooth animated container height
      Box(modifier = Modifier.fillMaxWidth().height(portraitTargetHeight)) {
        DatePicker(state = datePickerState)
      }
    }
  }
}

/** Material 3 TimePickerDialog using the dial clock picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventTimePickerDialog(
    initialTime: LocalTime?,
    title: String,
    onTimeSelected: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
  val defaultTime = initialTime ?: LocalTime.now()
  val timePickerState =
      rememberTimePickerState(
          initialHour = defaultTime.hour,
          initialMinute = defaultTime.minute,
          is24Hour = true,
      )

  val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
        shape = RoundedCornerShape(Dimens.dialogCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier =
            Modifier.padding(
                horizontal = Dimens.formHorizontalPadding,
                vertical = if (isLandscape) Dimens.cornerSmall else Dimens.formVerticalPadding,
            ),
    ) {
      Column(
          modifier =
              Modifier.verticalScroll(rememberScrollState())
                  .padding(
                      horizontal = Dimens.formHorizontalPadding,
                      vertical =
                          if (isLandscape) Dimens.cornerMedium else Dimens.formHorizontalPadding,
                  ),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier.align(Alignment.Start)
                    .padding(bottom = if (isLandscape) Dimens.cornerSmall else Dimens.cornerLarge),
        )

        TimePicker(state = timePickerState)

        Row(
            modifier =
                Modifier.align(Alignment.End)
                    .padding(top = if (isLandscape) Dimens.noPadding else Dimens.cornerMedium),
            horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
          Spacer(modifier = Modifier.width(Dimens.cornerSmall))
          TextButton(
              onClick = {
                onTimeSelected(LocalTime.of(timePickerState.hour, timePickerState.minute))
                onDismiss()
              }
          ) {
            Text(stringResource(R.string.confirm))
          }
        }
      }
    }
  }
}

/** Subject Picker Dialog content with integrated search and custom new subject entry. */
@Composable
fun SubjectPickerDialogContent(
    currentSelection: String,
    allSubjects: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var wasCut by rememberSaveable { mutableStateOf(false) }

  val filteredSubjects =
      remember(searchQuery, allSubjects) {
        if (searchQuery.isBlank()) allSubjects
        else allSubjects.filter { it.contains(searchQuery, ignoreCase = true) }
      }

  val isNewSubject =
      searchQuery.isNotBlank() &&
          allSubjects.none { subject -> subject.equals(searchQuery.trim(), ignoreCase = true) }

  Surface(
      shape = RoundedCornerShape(Dimens.dialogCornerRadius),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.formHorizontalPadding),
  ) {
    Column(modifier = Modifier.padding(Dimens.formHorizontalPadding)) {
      Text(
          text = stringResource(R.string.event_planning_select_subject_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
      )

      Spacer(modifier = Modifier.height(Dimens.cornerLarge))

      Column(modifier = Modifier.fillMaxWidth().heightIn(max = Dimens.subjectPickerMaxHeight)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
              val limited =
                  applyTextLimit(
                      current = searchQuery,
                      newValue = it,
                      limit = EventTextLimits.SUBJECT,
                  )
              // After a cut, moving the cursor can report the same text again: keep the message.
              if (it != searchQuery) wasCut = limited != it
              searchQuery = limited
            },
            placeholder = {
              Text(stringResource(R.string.event_planning_subject_search_placeholder))
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextLimitMessage(
            length = searchQuery.length,
            limit = EventTextLimits.SUBJECT,
            modifier = Modifier.padding(top = Spacing.extraSmall),
            wasCut = wasCut,
        )

        Spacer(modifier = Modifier.height(Dimens.cornerMedium))

        Surface(
            shape = RoundedCornerShape(Dimens.cornerLarge),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
          LazyColumn(modifier = Modifier.fillMaxWidth()) {
            if (isNewSubject) {
              item {
                ListItem(
                    headlineContent = {
                      Text(
                          text = "+ Use \"${searchQuery.trim()}\"",
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.primary,
                      )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth().clickable { onConfirm(searchQuery.trim()) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              }
            }

            pickerListItems(
                items = filteredSubjects,
                headline = { it },
                onItemClick = onConfirm,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(Dimens.formHorizontalPadding))

      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        Spacer(modifier = Modifier.width(Dimens.cornerSmall))
        TextButton(
            onClick = {
              val choice =
                  if (searchQuery.isNotBlank()) searchQuery.trim() else currentSelection.trim()
              if (choice.isNotBlank()) onConfirm(choice) else onDismiss()
            }
        ) {
          Text(stringResource(R.string.confirm))
        }
      }
    }
  }
}

/** Subject Picker Dialog wrapper. */
@Composable
fun SubjectPickerDialog(
    currentSelection: String,
    allSubjects: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    SubjectPickerDialogContent(
        currentSelection = currentSelection,
        allSubjects = allSubjects,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
  }
}

/**
 * Emits [items] inside a [LazyColumn] as clickable, divider-separated [ListItem] rows. Shared by
 * picker dialogs ([SubjectPickerDialogContent], [LocationPickerDialogContent]) so the row and
 * divider styling stays in one place.
 */
private fun <T> LazyListScope.pickerListItems(
    items: List<T>,
    headline: (T) -> String,
    onItemClick: (T) -> Unit,
    itemTestTag: ((T) -> String)? = null,
) {
  itemsIndexed(items) { index, item ->
    ListItem(
        headlineContent = { Text(headline(item)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier =
            Modifier.fillMaxWidth()
                .then(itemTestTag?.let { Modifier.testTag(it(item)) } ?: Modifier)
                .clickable { onItemClick(item) },
    )
    if (index < items.lastIndex) {
      HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.OUTLINE)
      )
    }
  }
}

/**
 * Location Picker Dialog content: a search field whose text is reported through
 * [onSearchQueryChange] so the caller's ViewModel can resolve [searchResults] via
 * [com.android.sample.model.location.CampusLocationRepository], which ranks matches (exact name
 * first). An empty query shows [preferredLocations] in saved order when available; non-blank
 * queries show only search results. Tapping a row immediately reports the chosen name through
 * [onConfirm]; there is no custom-entry option, so the search text itself is never saved as a
 * location.
 */
@Composable
fun LocationPickerDialogContent(
    searchResults: List<CampusLocation>,
    onDismiss: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    preferredLocations: List<String> = emptyList(),
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }

  Surface(
      shape = RoundedCornerShape(Dimens.dialogCornerRadius),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.formHorizontalPadding),
  ) {
    Column(modifier = Modifier.padding(Dimens.formHorizontalPadding)) {
      Text(
          text = stringResource(R.string.location_picker_dialog_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
      )

      Spacer(modifier = Modifier.height(Dimens.cornerLarge))

      Column(
          modifier =
              Modifier.fillMaxWidth()
                  .weight(1f, fill = false)
                  .heightIn(max = Dimens.locationPickerMaxHeight)
      ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
              searchQuery = it
              onSearchQueryChange(it)
            },
            placeholder = { Text(stringResource(R.string.location_picker_search_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(Dimens.cornerMedium))

        if (searchQuery.isBlank() && preferredLocations.isNotEmpty()) {
          FavoriteLocationPickerContent(
              preferredLocations = preferredLocations,
              onConfirm = onConfirm,
              modifier = Modifier.fillMaxWidth().weight(1f),
          )
        } else if (searchResults.isEmpty()) {
          Text(
              text =
                  stringResource(
                      if (searchQuery.isBlank()) R.string.location_picker_search_prompt
                      else R.string.location_picker_empty_results
                  ),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = Spacing.medium),
          )
        } else {
          Surface(
              shape = RoundedCornerShape(Dimens.cornerLarge),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier = Modifier.fillMaxWidth().weight(1f),
          ) {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
              pickerListItems(
                  items = searchResults,
                  headline = { it.name },
                  onItemClick = { onConfirm(it.name) },
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(Dimens.formHorizontalPadding))

      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
      }
    }
  }
}

/**
 * Displays the favorites label above saved favorite locations for the location picker.
 *
 * @param preferredLocations favorite location names in the order saved by the user.
 * @param onConfirm called with the selected favorite location name.
 * @param modifier layout modifier for the favorites content.
 */
@Composable
private fun FavoriteLocationPickerContent(
    preferredLocations: List<String>,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(
        text = stringResource(R.string.preferred_locations_favorites),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(FormContentTestTags.LOCATION_PICKER_FAVORITES_LABEL),
    )
    Spacer(modifier = Modifier.height(Spacing.small))
    Surface(
        shape = RoundedCornerShape(Dimens.cornerLarge),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
      LazyColumn(modifier = Modifier.fillMaxWidth()) {
        pickerListItems(
            items = preferredLocations,
            headline = { it },
            onItemClick = onConfirm,
            itemTestTag = { FormContentTestTags.LOCATION_PICKER_FAVORITE_PREFIX + it },
        )
      }
    }
  }
}

/**
 * Location Picker Dialog wrapper. Selection happens by tapping a favorite or search row in
 * [LocationPickerDialogContent]; the single Cancel button only closes the dialog without changing
 * the location.
 */
@Composable
fun LocationPickerDialog(
    searchResults: List<CampusLocation>,
    onDismiss: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    preferredLocations: List<String> = emptyList(),
) {
  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    LocationPickerDialogContent(
        searchResults = searchResults,
        onDismiss = onDismiss,
        onSearchQueryChange = onSearchQueryChange,
        onConfirm = onConfirm,
        preferredLocations = preferredLocations,
    )
  }
}

@Composable
private fun formTextFieldColors(): TextFieldColors =
    TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        disabledContainerColor =
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = AlphaTokens.DISABLED),
        focusedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
        unfocusedTextColor = MaterialTheme.colorScheme.onSecondaryContainer,
        disabledTextColor =
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = AlphaTokens.DISABLED),
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )

/** Test tags for reusable form components. */
object FormContentTestTags {
  const val SCROLL_CONTAINER = "form_content_scroll_container"

  // Section Labels
  const val TYPE_LABEL = "form_content_type_label"
  const val DATE_LABEL = "form_content_date_label"
  const val START_TIME_LABEL = "form_content_start_time_label"
  const val END_TIME_LABEL = "form_content_end_time_label"
  const val SUBJECT_LABEL = "form_content_subject_label"
  const val LOCATION_LABEL = "form_content_location_label"
  const val DESCRIPTION_LABEL = "form_content_description_label"
  const val TASKS_LABEL = "form_content_tasks_label"

  // Interactive Elements / Selectors
  const val TYPE_SELECTOR = "form_content_type_selector"
  const val DATE_SELECTOR = "form_content_date_selector"
  const val START_TIME_SELECTOR = "form_content_start_time_selector"
  const val END_TIME_SELECTOR = "form_content_end_time_selector"
  const val SUBJECT_SELECTOR = "form_content_subject_selector"
  const val LOCATION_SELECTOR = "form_content_location_selector"
  const val LOCATION_CLEAR_BUTTON = "form_content_location_clear_button"
  const val LOCATION_PICKER_FAVORITES_LABEL = "form_content_location_picker_favorites_label"
  const val LOCATION_PICKER_FAVORITE_PREFIX = "form_content_location_picker_favorite_"
  const val DESCRIPTION_INPUT = "form_content_description_input"

  // Tasks
  const val ADD_TASK_BUTTON = "form_content_add_task_button"
  const val ADD_TASK_SUBMIT_BUTTON = "form_content_add_task_submit_button"
  const val TASKS_LIMIT_MESSAGE = "form_content_tasks_limit_message"
  const val TASK_ITEM_PREFIX = "form_content_task_item_"
  const val TASK_CHECKBOX_PREFIX = "form_content_task_checkbox_"
  const val TASK_DELETE_PREFIX = "form_content_task_delete_"

  // Actions & Feedback
  const val ENDS_NEXT_DAY_WARNING = "form_content_ends_next_day_warning"
  const val LANDSCAPE_DATE_PICKER_SCROLL = "form_content_landscape_date_picker_scroll"

  // Track-subject prompt dialog
  const val TRACK_SUBJECT_DIALOG = "form_content_track_subject_dialog"
  const val TRACK_SUBJECT_TITLE = "form_content_track_subject_title"
  const val TRACK_SUBJECT_MESSAGE = "form_content_track_subject_message"
  const val TRACK_SUBJECT_ERROR = "form_content_track_subject_error"
  const val TRACK_SUBJECT_CONFIRM_BUTTON = "form_content_track_subject_confirm_button"
  const val TRACK_SUBJECT_DECLINE_BUTTON = "form_content_track_subject_decline_button"
}
