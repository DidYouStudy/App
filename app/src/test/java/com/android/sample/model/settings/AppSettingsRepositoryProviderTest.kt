// Co-authored-by: Claude Sonnet 5.5
package com.android.sample.model.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for [AppSettingsRepositoryProvider]. The provider keeps static state, so it is reset
 * before and after every test.
 */
@RunWith(RobolectricTestRunner::class)
class AppSettingsRepositoryProviderTest {
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    AppSettingsRepositoryProvider.setRepository(null)
  }

  @After
  fun tearDown() {
    AppSettingsRepositoryProvider.setRepository(null)
  }

  @Test
  fun getRepositoryWithContextCreatesASharedPreferencesRepository() {
    val repository = AppSettingsRepositoryProvider.getRepository(context)

    assertTrue(repository is SharedPreferencesAppSettingsRepository)
  }

  @Test
  fun getRepositoryWithContextReturnsTheSameInstanceEveryTime() {
    val first = AppSettingsRepositoryProvider.getRepository(context)

    assertSame(first, AppSettingsRepositoryProvider.getRepository(context))
  }

  @Test
  fun getRepositoryWithoutContextReturnsTheExistingSharedInstance() {
    val shared = AppSettingsRepositoryProvider.getRepository(context)

    assertSame(shared, AppSettingsRepositoryProvider.getRepository())
  }

  @Test
  fun getRepositoryWithoutContextFallsBackToOneInMemoryRepository() {
    val fallback = AppSettingsRepositoryProvider.getRepository()

    assertTrue(fallback is InMemoryAppSettingsRepository)
    assertSame(fallback, AppSettingsRepositoryProvider.getRepository())
  }

  @Test
  fun setRepositoryReplacesTheRepositoryForBothGetters() {
    val replacement = InMemoryAppSettingsRepository()

    AppSettingsRepositoryProvider.setRepository(replacement)

    assertSame(replacement, AppSettingsRepositoryProvider.getRepository(context))
    assertSame(replacement, AppSettingsRepositoryProvider.getRepository())
  }

  @Test
  fun setRepositoryToNullRestoresTheDefaultBehavior() {
    val replacement = InMemoryAppSettingsRepository()
    AppSettingsRepositoryProvider.setRepository(replacement)

    AppSettingsRepositoryProvider.setRepository(null)

    assertNotSame(replacement, AppSettingsRepositoryProvider.getRepository())
    assertTrue(
        AppSettingsRepositoryProvider.getRepository(context)
            is SharedPreferencesAppSettingsRepository
    )
  }

  @Test
  fun setRepositoryToNullDiscardsTheFallbackRepository() {
    val oldFallback = AppSettingsRepositoryProvider.getRepository()

    AppSettingsRepositoryProvider.setRepository(null)

    assertNotSame(oldFallback, AppSettingsRepositoryProvider.getRepository())
  }
}
