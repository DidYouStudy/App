// Co-authored-by: Copilot
package com.android.sample.ui.preferences

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.sample.model.location.CampusLocation

@Composable
internal fun PreferredLocationsDialog(
    initialLocations: List<String>,
    searchResults: List<CampusLocation>,
    onSearchQueryChange: (String) -> Unit,
    onDone: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = TODO("#498")

@Composable internal fun PreferredLocationsDialogLightPreview(): Unit = TODO("#498")

@Composable internal fun PreferredLocationsDialogDarkPreview(): Unit = TODO("#498")
