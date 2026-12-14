// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Tests the speech recognizer launch of [rememberDictationLauncher] (A34, A35). */
@RunWith(AndroidJUnit4::class)
class DictationLauncherTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val events = mutableListOf<String>()

  /** Shows a button running the launcher; results are recorded in [events]. */
  private fun setContent() {
    composeTestRule.setContent {
      val dictate =
          rememberDictationLauncher(
              onText = { events += "text:$it" },
              onUnavailable = { events += "unavailable" },
          )
      Button(onClick = dictate) { Text("dictate") }
    }
  }

  /** Registers a fake speech app so the recognizer intent resolves. */
  private fun installSpeechApp() {
    val info =
        ResolveInfo().apply {
          activityInfo =
              ActivityInfo().apply {
                packageName = "com.example.speech"
                name = "com.example.speech.RecognizeActivity"
              }
        }
    shadowOf(composeTestRule.activity.packageManager)
        .addResolveInfoForIntent(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), info)
  }

  private fun clickDictate() {
    composeTestRule.onNodeWithText("dictate").performClick()
    composeTestRule.waitForIdle()
  }

  private fun startedRequest(): Intent {
    val started = shadowOf(composeTestRule.activity).nextStartedActivityForResult
    return started.intent
  }

  // A34: without a speech app, Dictate reports unavailable and launches nothing
  @Test
  fun noSpeechApp_reportsUnavailableAndLaunchesNothing() {
    setContent()

    clickDictate()

    assertEquals(listOf("unavailable"), events)
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivityForResult)
  }

  // A35: with a speech app, Dictate opens the free-form recognizer
  @Test
  fun speechApp_launchesFreeFormRecognizer() {
    installSpeechApp()
    setContent()

    clickDictate()

    val request = startedRequest()
    assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, request.action)
    assertEquals(
        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
        request.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL),
    )
    assertEquals(emptyList<String>(), events)
  }

  // A35: only the first recognized phrase is passed on, once
  @Test
  fun recognizedText_isPassedOnOnce() {
    installSpeechApp()
    setContent()
    clickDictate()
    val request = startedRequest()

    val data =
        Intent()
            .putStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS,
                arrayListOf("hello world", "hello word"),
            )
    shadowOf(composeTestRule.activity).receiveResult(request, Activity.RESULT_OK, data)
    composeTestRule.waitForIdle()

    assertEquals(listOf("text:hello world"), events)
  }

  // A35: an OK result without any phrase passes nothing
  @Test
  fun okWithoutAnyResult_passesNothing() {
    installSpeechApp()
    setContent()
    clickDictate()
    val request = startedRequest()

    val data = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf())
    shadowOf(composeTestRule.activity).receiveResult(request, Activity.RESULT_OK, data)
    composeTestRule.waitForIdle()

    assertEquals(emptyList<String>(), events)
  }

  // A35: a blank phrase or a result without data passes nothing
  @Test
  fun okWithBlankResultOrNoData_passesNothing() {
    installSpeechApp()
    setContent()
    clickDictate()
    val blank = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("  "))
    shadowOf(composeTestRule.activity).receiveResult(startedRequest(), Activity.RESULT_OK, blank)
    clickDictate()
    shadowOf(composeTestRule.activity).receiveResult(startedRequest(), Activity.RESULT_OK, null)
    composeTestRule.waitForIdle()

    assertEquals(emptyList<String>(), events)
  }

  // A35: a cancelled recognition passes nothing
  @Test
  fun cancelledRecognition_passesNothing() {
    installSpeechApp()
    setContent()
    clickDictate()
    val request = startedRequest()

    shadowOf(composeTestRule.activity).receiveResult(request, Activity.RESULT_CANCELED, null)
    composeTestRule.waitForIdle()

    assertEquals(emptyList<String>(), events)
  }

  // A51: a speech app that disappears between the check and the launch reports unavailable
  @Test
  fun launchFailsAfterTheCheck_reportsUnavailable() {
    installSpeechApp()
    val failingOwner =
        object : ActivityResultRegistryOwner {
          override val activityResultRegistry =
              object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                  throw ActivityNotFoundException()
                }
              }
        }
    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides failingOwner) {
        val dictate =
            rememberDictationLauncher(
                onText = { events += "text:$it" },
                onUnavailable = { events += "unavailable" },
            )
        Button(onClick = dictate) { Text("dictate") }
      }
    }

    clickDictate()

    assertEquals(listOf("unavailable"), events)
  }
}
