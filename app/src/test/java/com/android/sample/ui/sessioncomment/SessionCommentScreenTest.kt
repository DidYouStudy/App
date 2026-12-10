// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sessioncomment

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.isDebugInspectorInfoEnabled
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.sample.R
import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import com.android.sample.model.event.EventsRepository
import com.android.sample.model.studylog.InMemoryStudyLogRepository
import com.android.sample.model.studylog.StudyLogRepository
import com.android.sample.model.studylog.StudyLogTarget
import com.android.sample.ui.eventplanning.SAMPLE_END
import com.android.sample.ui.eventplanning.SAMPLE_EVENT_ID
import com.android.sample.ui.eventplanning.SAMPLE_OWNER_ID
import com.android.sample.ui.eventplanning.SAMPLE_START
import com.android.sample.ui.eventplanning.samplePersonalEvent
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * UI tests for the Session comment screen, on the JVM with Robolectric.
 *
 * Stateless tests pass an explicit [SessionCommentUiState]; stateful tests wire a real
 * [SessionCommentViewModel] to an [InMemoryStudyLogRepository]. Times are shown in Europe/Berlin,
 * where the sample event runs 10:15–12:00.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Config(qualifiers = "w411dp-h891dp")
@RunWith(AndroidJUnit4::class)
class SessionCommentScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val testDispatcher = UnconfinedTestDispatcher()
  private val zone = ZoneId.of("Europe/Berlin")
  private lateinit var authRepository: AuthRepository
  private lateinit var eventsRepository: EventsRepository
  private lateinit var studyLogRepository: InMemoryStudyLogRepository

  /** Repository used by the stateful screen; tests may swap it before [setStatefulContent]. */
  private lateinit var screenRepository: StudyLogRepository

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    authRepository = mock()
    whenever(authRepository.currentUser)
        .thenReturn(MutableStateFlow<UserAccount?>(UserAccount(SAMPLE_OWNER_ID, null, null, null)))
    eventsRepository = mock()
    runBlocking {
      whenever(eventsRepository.getEvent(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID))
          .thenReturn(Result.success(samplePersonalEvent()))
    }
    studyLogRepository = InMemoryStudyLogRepository()
    screenRepository = studyLogRepository
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  /** A loaded state for the sample event with 1h 20m of focus and the comment "Good". */
  private fun loadedState() =
      SessionCommentUiState(
          isLoading = false,
          subject = "Algebra",
          startsAt = SAMPLE_START,
          endsAt = SAMPLE_END,
          focusedSeconds = 4800,
          plannedSeconds = 6300,
          savedComment = "Good",
          draft = "Good",
      )

  /**
   * Shows the stateful screen; navigation callbacks record their names in [events]. With a
   * [restorationTester], the content is set through it so a state restore can be emulated.
   */
  private fun setStatefulContent(
      events: MutableList<String> = mutableListOf(),
      restorationTester: StateRestorationTester? = null,
  ) {
    val viewModel = SessionCommentViewModel(authRepository, eventsRepository, screenRepository)
    val content: @androidx.compose.runtime.Composable () -> Unit = {
      SessionCommentScreen(
          eventId = SAMPLE_EVENT_ID,
          onNavigateBack = { events += "back" },
          onSaved = { events += "saved" },
          viewModel = viewModel,
          zone = zone,
      )
    }
    if (restorationTester != null) restorationTester.setContent(content)
    else composeTestRule.setContent(content)
    settle()
  }

  private fun string(id: Int, vararg args: Any) = composeTestRule.activity.getString(id, *args)

  private fun typeAndSettle(text: String) {
    node(SessionCommentScreenTestTags.FIELD).performTextInput(text)
    settle()
  }

  private fun click(tag: String) {
    node(tag).performClick()
    settle()
  }

  private fun settle() {
    testDispatcher.scheduler.advanceUntilIdle()
    composeTestRule.waitForIdle()
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** Makes a fake speech app visible, so Dictate launches it instead of showing the snackbar. */
  private fun installFakeSpeechApp() {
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

  /** Taps Dictate and answers the speech request with [phrase]. Needs [installFakeSpeechApp]. */
  private fun dictate(phrase: String) {
    click(SessionCommentScreenTestTags.DICTATE_BUTTON)
    val request = shadowOf(composeTestRule.activity).nextStartedActivityForResult.intent
    val data = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(phrase))
    shadowOf(composeTestRule.activity).receiveResult(request, Activity.RESULT_OK, data)
    settle()
  }

  /** The field's cursor or selection, as Compose semantics report it. */
  private fun fieldSelection() =
      node(SessionCommentScreenTestTags.FIELD)
          .fetchSemanticsNode()
          .config[SemanticsProperties.TextSelectionRange]

  // A24
  @Test
  fun loadedState_showsContextFocusTimeCommentAndCounter() {
    composeTestRule.setContent { SessionCommentStateless(state = loadedState(), zone = zone) }

    node(SessionCommentScreenTestTags.CONTEXT_LINE)
        .assertTextEquals("Algebra · Nov 2, 2026, 10:15 – 12:00")
    node(SessionCommentScreenTestTags.FOCUS_TIME).assertTextEquals("1h 20m focused")
    node(SessionCommentScreenTestTags.PLANNED_TIME).assertTextEquals("of 1h 45m planned")
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("Good")
    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("4 / 500")
  }

  // A26
  @Test
  fun typing_updatesTheCounterLive() {
    setStatefulContent()

    node(SessionCommentScreenTestTags.FIELD).performTextInput("Hello")
    settle()

    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("5 / 500")
  }

  // A33
  @Test
  fun save_storesTheCommentAndNotifiesOnce() {
    val events = mutableListOf<String>()
    setStatefulContent(events)

    node(SessionCommentScreenTestTags.FIELD).performTextInput("New")
    settle()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).performClick()
    settle()

    assertEquals(listOf("saved"), events)
    val stored = runBlocking {
      studyLogRepository.observeLog(SAMPLE_OWNER_ID, SAMPLE_EVENT_ID).first().getOrThrow()
    }
    assertEquals("New", stored?.comment)
  }

  // A25
  @Test
  fun noRecordedFocus_showsTheNoFocusMessageOnly() {
    composeTestRule.setContent {
      SessionCommentStateless(state = loadedState().copy(focusedSeconds = null), zone = zone)
    }

    node(SessionCommentScreenTestTags.NO_FOCUS_TIME)
        .assertTextEquals(string(R.string.session_comment_no_focus))
    node(SessionCommentScreenTestTags.FOCUS_TIME).assertDoesNotExist()
    node(SessionCommentScreenTestTags.PLANNED_TIME).assertDoesNotExist()
  }

  // A22 at screen level: under one hour shows minutes only
  @Test
  fun shortSession_showsMinutesOnly() {
    composeTestRule.setContent {
      SessionCommentStateless(
          state = loadedState().copy(focusedSeconds = 2700, plannedSeconds = 3600),
          zone = zone,
      )
    }

    node(SessionCommentScreenTestTags.FOCUS_TIME).assertTextEquals("45m focused")
    node(SessionCommentScreenTestTags.PLANNED_TIME).assertTextEquals("of 1h 0m planned")
  }

  // A27
  @Test
  fun saveButton_followsCanSave() {
    val state = mutableStateOf(loadedState())
    composeTestRule.setContent { SessionCommentStateless(state = state.value, zone = zone) }

    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsNotEnabled()
    state.value = loadedState().copy(draft = "New")
    composeTestRule.waitForIdle()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsEnabled()
  }

  // A28
  @Test
  fun saveError_showsTheMessageAndKeepsTheDraft() {
    composeTestRule.setContent {
      SessionCommentStateless(
          state = loadedState().copy(draft = "New", saveError = SessionCommentError.SAVE_FAILED),
          zone = zone,
      )
    }

    node(SessionCommentScreenTestTags.SAVE_ERROR)
        .assertTextEquals(string(R.string.session_comment_error_save))
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("New")
    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsEnabled()
  }

  // A29
  @Test
  fun loadFailed_showsTheErrorWithoutFieldAndDisablesSave() {
    composeTestRule.setContent {
      SessionCommentStateless(
          state =
              SessionCommentUiState(isLoading = false, loadError = SessionCommentError.LOAD_FAILED),
          zone = zone,
      )
    }

    node(SessionCommentScreenTestTags.LOAD_ERROR)
        .assertTextEquals(string(R.string.session_comment_error_load))
    node(SessionCommentScreenTestTags.FIELD).assertDoesNotExist()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsNotEnabled()
  }

  // A29
  @Test
  fun signedOut_showsTheSignInMessage() {
    composeTestRule.setContent {
      SessionCommentStateless(
          state =
              SessionCommentUiState(
                  isLoading = false,
                  loadError = SessionCommentError.NO_SIGNED_IN_USER,
              ),
          zone = zone,
      )
    }

    node(SessionCommentScreenTestTags.LOAD_ERROR)
        .assertTextEquals(string(R.string.session_comment_error_signed_out))
  }

  // A29 (loading)
  @Test
  fun loading_showsTheIndicatorWithoutField() {
    composeTestRule.setContent {
      SessionCommentStateless(state = SessionCommentUiState(), zone = zone)
    }

    node(SessionCommentScreenTestTags.LOADING).assertIsDisplayed()
    node(SessionCommentScreenTestTags.FIELD).assertDoesNotExist()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsNotEnabled()
  }

  // A30
  @Test
  fun cancelWithChanges_asksFirst_keepEditingStays_discardLeaves() {
    val events = mutableListOf<String>()
    setStatefulContent(events)
    typeAndSettle("New")

    click(SessionCommentScreenTestTags.CANCEL_BUTTON)
    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    click(SessionCommentScreenTestTags.DISCARD_KEEP_EDITING)

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("New")
    assertEquals(emptyList<String>(), events)

    click(SessionCommentScreenTestTags.CANCEL_BUTTON)
    click(SessionCommentScreenTestTags.DISCARD_CONFIRM)

    assertEquals(listOf("back"), events)
  }

  // A30 (back arrow behaves like Cancel)
  @Test
  fun backArrowWithChanges_asksFirst() {
    val events = mutableListOf<String>()
    setStatefulContent(events)
    typeAndSettle("New")

    click(SessionCommentScreenTestTags.BACK_BUTTON)

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    assertEquals(emptyList<String>(), events)
  }

  // Leaving while a save runs is ignored: no dialog, no navigation, Cancel disabled
  @Test
  fun leaveWhileSaving_isIgnored() {
    screenRepository = NeverSavingStudyLogRepository(studyLogRepository)
    val events = mutableListOf<String>()
    setStatefulContent(events)
    typeAndSettle("New")

    click(SessionCommentScreenTestTags.SAVE_BUTTON)
    node(SessionCommentScreenTestTags.CANCEL_BUTTON).assertIsNotEnabled()
    click(SessionCommentScreenTestTags.BACK_BUTTON)
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    settle()

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(emptyList<String>(), events)
  }

  // A31
  @Test
  fun cancelWithoutChanges_leavesDirectly() {
    val events = mutableListOf<String>()
    setStatefulContent(events)

    click(SessionCommentScreenTestTags.CANCEL_BUTTON)

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertDoesNotExist()
    assertEquals(listOf("back"), events)
  }

  // A32
  @Test
  fun systemBackWithChanges_asksFirst() {
    val events = mutableListOf<String>()
    setStatefulContent(events)
    typeAndSettle("New")

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    settle()

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    assertEquals(emptyList<String>(), events)
  }

  // A32 (no changes: system back leaves)
  @Test
  fun systemBackWithoutChanges_leaves() {
    val events = mutableListOf<String>()
    setStatefulContent(events)

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    settle()

    assertEquals(listOf("back"), events)
  }

  // A34
  @Test
  fun dictateWithoutSpeechApp_showsUnavailableSnackbar() {
    setStatefulContent()
    composeTestRule.mainClock.autoAdvance = false

    node(SessionCommentScreenTestTags.DICTATE_BUTTON).performClick()
    composeTestRule.mainClock.advanceTimeBy(1_000)

    composeTestRule
        .onNodeWithText(string(R.string.session_comment_dictation_unavailable))
        .assertIsDisplayed()
  }

  // A36
  @Test
  fun discardDialogAndDraft_surviveStateRestoration() {
    val restorationTester = StateRestorationTester(composeTestRule)
    setStatefulContent(restorationTester = restorationTester)
    typeAndSettle("New")
    click(SessionCommentScreenTestTags.CANCEL_BUTTON)

    restorationTester.emulateSavedInstanceStateRestore()
    settle()

    node(SessionCommentScreenTestTags.DISCARD_DIALOG).assertIsDisplayed()
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("New")
  }

  // Preview stays renderable (guards: previews must be rendered by a test)
  @Test
  fun preview_renders() {
    composeTestRule.setContent { SessionCommentPreview() }

    node(SessionCommentScreenTestTags.SCREEN).assertIsDisplayed()
    node(SessionCommentScreenTestTags.FOCUS_TIME).assertTextEquals("1h 20m focused")
  }

  // A42 (review F3)
  @Test
  fun saving_disablesDictate() {
    composeTestRule.setContent {
      SessionCommentStateless(
          state = loadedState().copy(draft = "New", isSaving = true),
          zone = zone,
      )
    }

    node(SessionCommentScreenTestTags.DICTATE_BUTTON).assertIsNotEnabled()
  }

  // A43 (review F5): a recognized phrase ends up in the field
  @Test
  fun dictatedText_isAddedToTheField() {
    installFakeSpeechApp()
    setStatefulContent()

    dictate("hello world")

    node(SessionCommentScreenTestTags.FIELD).assertTextContains("Hello world")
    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("11 / 500")
  }

  // A44 (review F5, AC8): largest font on a landscape phone keeps the actions reachable
  @Test
  @Config(qualifiers = "w891dp-h411dp", fontScale = 2.0f)
  fun largestFont_keepsSaveAndCancelVisibleAndTheEditorScrollable() {
    composeTestRule.setContent {
      SessionCommentStateless(state = loadedState().copy(draft = "New ".repeat(60)), zone = zone)
    }

    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsDisplayed()
    node(SessionCommentScreenTestTags.CANCEL_BUTTON).assertIsDisplayed()
    node(SessionCommentScreenTestTags.DICTATE_BUTTON).performScrollTo().assertIsDisplayed()
    node(SessionCommentScreenTestTags.SAVE_BUTTON).assertIsDisplayed()
  }

  // A45: after dictation the cursor is at the end, so the next typed words follow the phrase
  @Test
  fun dictatedText_movesTheCursorToTheEnd() {
    installFakeSpeechApp()
    setStatefulContent()
    node(SessionCommentScreenTestTags.FIELD).performTextClearance()
    typeAndSettle("Good focus today.")
    node(SessionCommentScreenTestTags.FIELD).performTextInputSelection(TextRange(4))
    settle()

    dictate("need to review chapter 3")
    val expected = "Good focus today. Need to review chapter 3"
    assertEquals(TextRange(expected.length), fieldSelection())

    typeAndSettle(".")
    node(SessionCommentScreenTestTags.FIELD).assertTextContains("$expected.")
  }

  // A45 guard: typing in the middle keeps the cursor there (no jump to the end)
  @Test
  fun typingInTheMiddle_keepsTheCursorAfterTheTypedText() {
    setStatefulContent()
    node(SessionCommentScreenTestTags.FIELD).performTextClearance()
    typeAndSettle("Hello world")
    node(SessionCommentScreenTestTags.FIELD).performTextInputSelection(TextRange(5))
    settle()

    typeAndSettle(",")

    node(SessionCommentScreenTestTags.FIELD).assertTextContains("Hello, world")
    assertEquals(TextRange(6), fieldSelection())
  }

  // A45 guard: at the 500-character cap a typed letter is rejected and the text stays
  @Test
  fun typingAtTheCap_isRejected() {
    setStatefulContent()
    node(SessionCommentScreenTestTags.FIELD).performTextClearance()
    val full = "a".repeat(500)
    typeAndSettle(full)
    node(SessionCommentScreenTestTags.FIELD).performTextInputSelection(TextRange(10))
    settle()

    typeAndSettle("x")

    node(SessionCommentScreenTestTags.FIELD)
        .assertTextEquals(string(R.string.session_comment_field_label), full)
    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("500 / 500")
  }

  // A46: the screen pads for the keyboard, so Save, Cancel and the cursor stay above it
  @Test
  fun screen_padsForTheKeyboard() {
    isDebugInspectorInfoEnabled = true
    try {
      composeTestRule.setContent { SessionCommentStateless(state = loadedState(), zone = zone) }

      val modifierNames =
          node(SessionCommentScreenTestTags.SCREEN)
              .fetchSemanticsNode()
              .layoutInfo
              .getModifierInfo()
              .mapNotNull { (it.modifier as? InspectableValue)?.nameFallback }
      assertTrue("imePadding missing from $modifierNames", "imePadding" in modifierNames)
    } finally {
      isDebugInspectorInfoEnabled = false
    }
  }

  // A47: tapping outside the field takes the focus away, which closes the keyboard
  @Test
  fun tapOutsideTheField_clearsItsFocus() {
    composeTestRule.setContent { SessionCommentStateless(state = loadedState(), zone = zone) }
    click(SessionCommentScreenTestTags.FIELD)
    node(SessionCommentScreenTestTags.FIELD).assertIsFocused()

    composeTestRule.onNodeWithText(string(R.string.session_comment_hint)).performClick()
    settle()

    node(SessionCommentScreenTestTags.FIELD).assertIsNotFocused()
  }

  // A48: repeated Dictate taps without a speech app replace the message instead of queueing it
  @Test
  fun repeatedDictateWithoutSpeechApp_showsOneSnackbarAtATime() {
    setStatefulContent()
    composeTestRule.mainClock.autoAdvance = false
    val message = string(R.string.session_comment_dictation_unavailable)

    repeat(3) {
      node(SessionCommentScreenTestTags.DICTATE_BUTTON).performClick()
      composeTestRule.mainClock.advanceTimeBy(500)
    }
    composeTestRule.onAllNodesWithText(message).assertCountEquals(1)

    // A short snackbar lasts 4 s: a queued one would still be on screen 6 s later.
    composeTestRule.mainClock.advanceTimeBy(6_000)
    composeTestRule.onNodeWithText(message).assertDoesNotExist()
  }

  // A50: a full draft disables Dictate, since nothing spoken could be added
  @Test
  fun fullDraft_disablesDictate() {
    composeTestRule.setContent {
      SessionCommentStateless(state = loadedState().copy(draft = "a".repeat(500)), zone = zone)
    }

    node(SessionCommentScreenTestTags.DICTATE_BUTTON).assertIsNotEnabled()
  }

  // A49: a phrase cut at the limit says that only part of it fits
  @Test
  fun dictationCutAtTheLimit_showsTheTruncatedSnackbar() {
    installFakeSpeechApp()
    setStatefulContent()
    node(SessionCommentScreenTestTags.FIELD).performTextClearance()
    typeAndSettle("a".repeat(495))
    composeTestRule.mainClock.autoAdvance = false

    dictate("abcdefghij")
    composeTestRule.mainClock.advanceTimeBy(1_000)

    node(SessionCommentScreenTestTags.COUNTER).assertTextEquals("500 / 500")
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.resources.getQuantityString(
                R.plurals.session_comment_dictation_truncated,
                500,
                500,
            )
        )
        .assertIsDisplayed()
  }
}

/** Delegates to [delegate] but never finishes [saveComment], so the screen stays in "saving". */
private class NeverSavingStudyLogRepository(delegate: StudyLogRepository) :
    StudyLogRepository by delegate {
  override suspend fun saveComment(
      ownerId: String,
      target: StudyLogTarget,
      comment: String?,
  ): Result<Unit> = awaitCancellation()
}
