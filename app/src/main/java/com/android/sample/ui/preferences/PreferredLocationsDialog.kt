// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.ui.preferences

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.sample.R
import com.android.sample.model.location.CampusLocation
import com.android.sample.model.preferences.PreferenceDefaults
import com.android.sample.ui.preferences.PreferencesScreenTestTags as Tags
import com.android.sample.ui.theme.AlphaTokens
import com.android.sample.ui.theme.DidYouStudyTheme
import com.android.sample.ui.theme.Dimens
import com.android.sample.ui.theme.Spacing

/** Displays and edits the draft list of preferred study locations. */
@Composable
internal fun PreferredLocationsDialog(
    initialLocations: List<String>,
    searchResults: List<CampusLocation>,
    onSearchQueryChange: (String) -> Unit,
    onDone: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var locations by
      rememberSaveable(initialLocations) { mutableStateOf(initialLocations.distinct()) }
  var query by rememberSaveable { mutableStateOf("") }

  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
        shape = RoundedCornerShape(Dimens.dialogCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.formHorizontalPadding)
                .testTag(Tags.PREFERRED_LOCATIONS_DIALOG),
    ) {
      Column(modifier = Modifier.padding(Dimens.formHorizontalPadding)) {
        Text(
            text = stringResource(R.string.preferred_locations_dialog_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Spacing.large))
        OutlinedTextField(
            value = query,
            onValueChange = {
              query = it
              onSearchQueryChange(it)
            },
            enabled = locations.size < PreferenceDefaults.MAX_PREFERRED_LOCATIONS,
            placeholder = { Text(stringResource(R.string.location_picker_search_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag(Tags.PREFERRED_LOCATIONS_SEARCH_FIELD),
        )
        if (locations.size >= PreferenceDefaults.MAX_PREFERRED_LOCATIONS) {
          Text(
              text =
                  pluralStringResource(
                      R.plurals.preferred_locations_limit_message,
                      PreferenceDefaults.MAX_PREFERRED_LOCATIONS,
                      PreferenceDefaults.MAX_PREFERRED_LOCATIONS,
                  ),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag(Tags.PREFERRED_LOCATIONS_LIMIT_MESSAGE),
          )
        }
        Spacer(Modifier.height(Spacing.medium))
        Column(
            modifier =
                Modifier.weight(1f, fill = false).heightIn(max = Dimens.preferredLocationsMaxHeight)
        ) {
          if (query.isBlank()) {
            PreferredLocationsFavorites(locations) { name ->
              locations = locations.filterNot { it == name }
            }
          } else {
            PreferredLocationsResults(searchResults) { name ->
              locations = addPreferredLocation(locations, name)
              query = ""
              onSearchQueryChange("")
            }
          }
        }
        Spacer(Modifier.height(Spacing.large))
        PreferredLocationsActions(
            onCancel = onDismiss,
            onDone = { onDone(locations) },
        )
      }
    }
  }
}

/** Renders the preferred locations dialog in the light application theme. */
@Preview
@Composable
internal fun PreferredLocationsDialogLightPreview() {
  DidYouStudyTheme(darkTheme = false) {
    PreferredLocationsDialog(
        initialLocations = listOf("CO 01", "BC 03", "INM 011"),
        searchResults = emptyList(),
        onSearchQueryChange = {},
        onDone = {},
        onDismiss = {},
    )
  }
}

/** Renders the preferred locations dialog in the dark application theme. */
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun PreferredLocationsDialogDarkPreview() {
  DidYouStudyTheme(darkTheme = true) {
    PreferredLocationsDialog(
        initialLocations = listOf("CO 01", "BC 03", "INM 011"),
        searchResults = emptyList(),
        onSearchQueryChange = {},
        onDone = {},
        onDismiss = {},
    )
  }
}

/** Renders the favorite locations and their remove actions. */
@Composable
private fun PreferredLocationsFavorites(
    locations: List<String>,
    onRemove: (String) -> Unit,
) {
  Text(
      text = stringResource(R.string.preferred_locations_favorites),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
  )
  if (locations.isEmpty()) {
    Text(
        text = stringResource(R.string.preferred_locations_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(Tags.PREFERRED_LOCATIONS_EMPTY),
    )
  } else {
    PreferredLocationsListContainer {
      itemsIndexed(locations, key = { _, name -> name }) { index, name ->
        val removeDescription =
            stringResource(R.string.preferred_locations_remove_description, name)
        ListItem(
            headlineContent = { Text(name) },
            trailingContent = {
              TextButton(
                  onClick = { onRemove(name) },
                  modifier =
                      Modifier.testTag(Tags.preferredLocationRemove(name)).semantics {
                        contentDescription = removeDescription
                      },
              ) {
                Text(stringResource(R.string.preferred_locations_remove))
              }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.fillMaxWidth().testTag(Tags.preferredLocationFavorite(name)),
        )
        if (index < locations.lastIndex) {
          HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.OUTLINE)
          )
        }
      }
    }
  }
}

/** Renders selectable campus location search results. */
@Composable
private fun PreferredLocationsResults(
    results: List<CampusLocation>,
    onSelect: (String) -> Unit,
) {
  if (results.isEmpty()) {
    Text(
        text = stringResource(R.string.location_picker_empty_results),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(Tags.PREFERRED_LOCATIONS_NO_RESULTS),
    )
  } else {
    PreferredLocationsListContainer {
      itemsIndexed(results, key = { _, result -> result.name }) { index, result ->
        ListItem(
            headlineContent = { Text(result.name) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier =
                Modifier.fillMaxWidth()
                    .clickable { onSelect(result.name) }
                    .testTag(Tags.preferredLocationResult(result.name)),
        )
        if (index < results.lastIndex) {
          HorizontalDivider(
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.OUTLINE)
          )
        }
      }
    }
  }
}

/** Wraps a preferred-location list in the shared rounded Material 3 surface. */
@Composable
private fun PreferredLocationsListContainer(content: LazyListScope.() -> Unit) {
  Surface(
      shape = RoundedCornerShape(Dimens.cornerLarge),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth(),
  ) {
    LazyColumn(modifier = Modifier.fillMaxWidth(), content = content)
  }
}

/** Renders the cancel and done actions for the dialog. */
@Composable
private fun PreferredLocationsActions(
    onCancel: () -> Unit,
    onDone: () -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    TextButton(onClick = onCancel, modifier = Modifier.testTag(Tags.PREFERRED_LOCATIONS_CANCEL)) {
      Text(stringResource(R.string.cancel))
    }
    TextButton(onClick = onDone, modifier = Modifier.testTag(Tags.PREFERRED_LOCATIONS_DONE)) {
      Text(stringResource(R.string.preferred_locations_done))
    }
  }
}
