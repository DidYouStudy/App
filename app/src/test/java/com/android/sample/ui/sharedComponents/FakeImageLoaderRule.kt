// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.sample.ui.sharedComponents

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.awaitCancellation
import org.junit.rules.ExternalResource

/**
 * Replaces Coil's shared loader, for the duration of a test, with one that never uses the network.
 * Every URL loads a small blank picture, except those listed as failing or pending.
 *
 * @param failingUrls URLs whose picture cannot be loaded.
 * @param pendingUrls URLs whose picture never finishes loading.
 */
@OptIn(DelicateCoilApi::class)
class FakeImageLoaderRule(
    private val failingUrls: Set<String> = emptySet(),
    private val pendingUrls: Set<String> = emptySet(),
) : ExternalResource() {

  /** URLs requested so far, in order. */
  val requestedUrls = ConcurrentLinkedQueue<String>()

  /** Installs the fake loader before the test. */
  override fun before() {
    val fakeSource =
        object : Fetcher.Factory<Uri> {
          override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher =
              object : Fetcher {
                override suspend fun fetch(): FetchResult = load(data.toString())
              }
        }
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
            .components { add(fakeSource) }
            .build()
    )
  }

  /** Puts Coil's shared loader back to its default for the other tests. */
  override fun after() {
    SingletonImageLoader.reset()
  }

  /** Records [url] and answers as the test asked for it. */
  private suspend fun load(url: String): FetchResult {
    requestedUrls += url
    if (url in pendingUrls) awaitCancellation()
    check(url !in failingUrls) { "The picture cannot be loaded" }
    return ImageFetchResult(
        image = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).asImage(),
        isSampled = false,
        dataSource = DataSource.MEMORY,
    )
  }
}
