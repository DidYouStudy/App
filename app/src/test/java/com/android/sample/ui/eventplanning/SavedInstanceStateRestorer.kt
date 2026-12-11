// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.ui.eventplanning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.test.junit4.ComposeContentTestRule

/**
 * Test helper that emulates saving and restoring the instance state of a composition, such as
 * across a configuration change, to check that `rememberSaveable` values survive it.
 *
 * It hosts the content in its own [SaveableStateRegistry]. [emulateSavedInstanceStateRestore] saves
 * that registry, removes the content from the composition and then adds it back under a new
 * registry that holds the saved values. Objects kept in plain `remember` are lost, as they would be
 * in a recreated activity, while objects created outside the composition, such as a ViewModel
 * passed to the content, are kept.
 *
 * The content is removed and added back under the same `if`, and not under a changing `key`,
 * because `rememberSaveable` finds its saved value by the position of the call in the composition,
 * which a different key would change.
 *
 * @param rule The Compose rule that hosts the content.
 */
class SavedInstanceStateRestorer(private val rule: ComposeContentTestRule) {
  private var restoredValues: Map<String, List<Any?>>? = null
  private var registry: SaveableStateRegistry? = null
  private val showContent = mutableStateOf(true)

  /** Sets [content] as the content of the rule, hosted in a registry that can be saved. */
  fun setContent(content: @Composable () -> Unit) {
    rule.setContent {
      if (showContent.value) {
        val current = remember { SaveableStateRegistry(restoredValues) { true } }
        registry = current
        CompositionLocalProvider(LocalSaveableStateRegistry provides current) { content() }
      }
    }
  }

  /** Saves the state of the current composition, then recomposes the content from that state. */
  fun emulateSavedInstanceStateRestore() {
    rule.runOnIdle {
      restoredValues = checkNotNull(registry) { "setContent must be called first" }.performSave()
      showContent.value = false
    }
    // The content has to leave the composition before it can come back with the saved state.
    rule.waitForIdle()
    rule.runOnIdle { showContent.value = true }
    rule.waitForIdle()
  }
}
