package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ImageSizing
import android.content.Context
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import ai.clomni.messenger.log.ClomniLog
import coil.EventListener
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.decode.DataSource
import coil.decode.Decoder
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
import coil.size.Size
import coil.transition.CrossfadeTransition
import coil.transition.Transition
import coil.transition.TransitionTarget
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

/** Pictures by their URL instead of the network, for screenshot tests (which load nothing). */
internal val LocalPreviewImages = staticCompositionLocalOf<Map<String, ImageBitmap>> { emptyMap() }

/**
 * The messenger's own image loader, for the panel's pictures and the conversation's: a memory cache and a disk cache
 * of its own, not the app's, emptied on logout.
 */
internal object ClomniImages {
    @Volatile
    private var loader: ImageLoader? = null

    fun loader(context: Context): ImageLoader = loader ?: synchronized(this) {
        loader ?: context.applicationContext.let { app -> build(app, directory(app)) }.also { loader = it }
    }

    /**
     * Pictures kept on disk (DESIGN-PASS-3 C2). A panel picture's URL changes with its version, so a kept copy is the
     * picture: it is shown without asking the server, offline too, whatever the response's cache headers said. Only a
     * picture that came over the network fades in (200 ms); one from the disk or memory is simply there. A GIF moves
     * (SDK 1.0.8) wherever a picture is drawn with this loader: the system's ImageDecoder from Android 9, Coil's own
     * GIF decoder before it.
     */
    @OptIn(ExperimentalCoilApi::class)
    fun build(app: Context, directory: File): ImageLoader = ImageLoader.Builder(app)
        .components { add(gifDecoder()) }
        .memoryCache { MemoryCache.Builder(app).maxSizePercent(0.10).build() }
        .diskCache { DiskCache.Builder().directory(directory).maxSizeBytes(50L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        // A picture that does not come stays a grey square (test report: the logo and the bot's face): the address and
        // the server's answer go to the log, which is how such a report can be followed up.
        .eventListener(
            object : EventListener {
                override fun onError(request: ImageRequest, result: ErrorResult) {
                    ClomniLog.warning { failure(request.data, result.throwable) }
                }
            },
        )
        .transitionFactory(
            object : Transition.Factory {
                override fun create(target: TransitionTarget, result: ImageResult): Transition =
                    if (fadesIn(result)) CrossfadeTransition.Factory(200).create(target, result) else Transition.Factory.NONE.create(target, result)
            },
        )
        .build()

    /** Animated GIFs: [ImageDecoderDecoder] on API 28+, [GifDecoder] below. */
    fun gifDecoder(sdk: Int = Build.VERSION.SDK_INT): Decoder.Factory =
        if (sdk >= Build.VERSION_CODES.P) ImageDecoderDecoder.Factory() else GifDecoder.Factory()

    /** "image <address>: HTTP 403: Forbidden", or the reason nothing came back. */
    fun failure(data: Any, error: Throwable): String = "image $data: ${error.message ?: error.javaClass.simpleName}"

    /** Only what the network brought fades in. */
    fun fadesIn(result: ImageResult): Boolean = result is SuccessResult && result.dataSource == DataSource.NETWORK

    fun directory(context: Context): File = context.cacheDir.resolve("clomni_images")

    /** Logout: the next user sees none of this one's pictures. Disk work: not on the main thread. */
    fun clear(context: Context) = clear(loader, directory(context))

    fun clear(loader: ImageLoader?, directory: File) {
        loader?.memoryCache?.clear()
        // The cache's own clear while it is in use; otherwise the folder a previous run left.
        loader?.diskCache?.clear() ?: directory.deleteRecursively()
    }
}

/**
 * A picture of the panel's (logo, avatar, header picture) at the width this screen needs and as WebP
 * ([ImageSizing]), cached; [placeholder] until it is here (primary_soft, APPEARANCE-CONTRACT 4), then it fades in.
 */
@Composable
internal fun RemoteImage(
    url: String,
    kind: ImageSizing.Kind,
    dp: Float,
    placeholder: Color,
    modifier: Modifier = Modifier,
    fit: Boolean = false,
) {
    val scale = if (fit) ContentScale.Fit else ContentScale.Crop
    val preview = LocalPreviewImages.current[url]
    when {
        preview != null -> Image(preview, null, modifier, contentScale = scale)
        LocalInspectionMode.current -> Box(modifier.background(placeholder))
        else -> {
            val density = LocalDensity.current.density
            val sized = remember(url, kind, dp, density) { ImageSizing.url(url, kind, dp, density) }
            val soft = remember(placeholder) { ColorPainter(placeholder) }
            AsyncImage(
                sized,
                contentDescription = null,
                imageLoader = ClomniImages.loader(LocalContext.current),
                modifier = modifier,
                placeholder = soft,
                error = soft,
                contentScale = scale,
            )
        }
    }
}

/** [RemoteImage] filling the box it is in. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.RemoteImageFill(
    url: String,
    kind: ImageSizing.Kind,
    dp: Float,
    placeholder: Color,
    fit: Boolean = false,
) = RemoteImage(url, kind, dp, placeholder, Modifier.matchParentSize(), fit)

/** The panel's picture once it is here; null until then, and for good when its address does not open. */
@Composable
internal fun loadedImage(url: String, kind: ImageSizing.Kind, dp: Float): Painter? {
    LocalPreviewImages.current[url]?.let { preview -> return remember(preview) { BitmapPainter(preview) } }
    if (LocalInspectionMode.current) return null
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val request = remember(url, kind, dp, density) {
        // Its own size: the address already asks for the width this screen needs, and nothing is laid out to measure yet.
        ImageRequest.Builder(context).data(ImageSizing.url(url, kind, dp, density)).size(Size.ORIGINAL).build()
    }
    val painter = rememberAsyncImagePainter(request, ClomniImages.loader(context))
    return painter.takeIf { it.state is AsyncImagePainter.State.Success }
}
