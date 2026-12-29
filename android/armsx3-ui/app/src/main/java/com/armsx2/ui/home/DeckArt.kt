package com.armsx2.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.armsx2.GameInfo
import com.armsx2.ui.xmb.XmbMedia
import com.armsx2.ui.xmb.XmbMediaCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What stands behind the chosen game: its own background picture when it has one, else a blur of
 *  its cover. [accent] is the picture's own colour, for the Play button and the dials. */
internal class DeckPicture(val full: ImageBitmap?, val blur: ImageBitmap?, val accent: Color?)

/** Finds and keeps the picture behind the Deck home screen. Main thread, but for the reading. */
internal object DeckArt {
    val shown = mutableStateOf<DeckPicture?>(null)

    /** The last few, so going back and forth between neighbours is instant. A screen-sized picture
     *  is about 8 MB, so no more than that. */
    private const val Keep = 4
    private val kept = LinkedHashMap<String, DeckPicture>()

    /** One disc image is read at a time: a read cannot be stopped halfway, so passing over several
     *  games would otherwise start several. */
    private val disc = Mutex()

    /** Lets go of every picture. The memory is a running game's. */
    fun clear() {
        kept.clear()
        shown.value = null
    }

    suspend fun show(context: Context, game: GameInfo?, cover: Any?, version: Int, ready: Boolean, screen: IntSize) {
        if (game == null || screen.width <= 0 || screen.height <= 0) {
            shown.value = null
            return
        }
        val key = "${game.uri}|$version|$cover|$screen"
        val before = kept[key]
        if (before != null) {
            shown.value = before
            if (before.full != null) return
        } else {
            // Games only passed over on the way to another are not worth reading.
            delay(90)
            val file = withContext(Dispatchers.IO) { fileOf(context, game, extract = false) }
            put(key, load(context, file, cover, screen))
            if (file != null) return
        }
        // A disc image has its picture inside, and the core takes it out once, the first time.
        if (!ready || !withContext(Dispatchers.IO) { XmbMediaCache.unread(context, game) }) return
        delay(500)
        val file = disc.withLock { withContext(Dispatchers.IO) { fileOf(context, game, extract = true) } } ?: return
        put(key, load(context, file, cover, screen))
    }

    private fun put(key: String, picture: DeckPicture) {
        kept.remove(key)
        kept[key] = picture
        while (kept.size > Keep) kept.remove(kept.keys.first())
        shown.value = picture
    }

    private fun fileOf(context: Context, game: GameInfo, extract: Boolean): File? =
        XmbMedia.customPic1(game) ?: XmbMedia.pic1(XmbMedia.dirOf(context, game, extract))

    private suspend fun load(context: Context, file: File?, cover: Any?, screen: IntSize): DeckPicture {
        val small = (file ?: cover)?.let { decode(context, it, IntSize(48, 27), hardware = false) }
        val full = file?.let { decode(context, it, screen, hardware = true) }
        val tint = small?.let { bitmap ->
            withContext(Dispatchers.Default) {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                deckTint(pixels)
            }
        }
        return DeckPicture(
            full = full?.asImageBitmap(),
            blur = small?.asImageBitmap(),
            // Always light enough for the dark writing on the Play button.
            accent = tint?.let { (hue, saturation) -> Color.hsv(hue % 360f, saturation.coerceIn(0.28f, 0.52f), 1f) },
        )
    }

    private suspend fun decode(context: Context, data: Any, size: IntSize, hardware: Boolean): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(size.width, size.height)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowHardware(hardware)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        return (result.drawable as? BitmapDrawable)?.bitmap
    }
}

/** The chosen game's picture over the whole screen. Still, apart from the fade to the next one. */
@Composable
internal fun DeckBackdrop() {
    Box(Modifier.fillMaxSize().background(DeckMode.Background)) {
        Crossfade(DeckArt.shown.value, animationSpec = tween(420), label = "deck-backdrop") { picture ->
            val bitmap = picture?.full ?: picture?.blur
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    // The small copy, stretched this far with smoothing, is the blur.
                    filterQuality = if (picture?.full != null) FilterQuality.Low else FilterQuality.High,
                )
            }
        }
        DeckScrim()
    }
}

/** Darkens the left and bottom, where the words and covers are, and leaves the rest of the picture
 *  alone. In All games it darkens everything. */
@Composable
internal fun DeckScrim() {
    val all = animateFloatAsState(if (DeckInput.focus.value.library) 0.84f else 0f, tween(260), label = "deck-scrim")
    Box(
        Modifier.fillMaxSize().drawWithCache {
            fun ink(alpha: Float) = Color(0xFF04060A).copy(alpha = alpha)
            val left = Brush.horizontalGradient(0f to ink(0.80f), 0.30f to ink(0.50f), 0.62f to ink(0f))
            val bottom = Brush.verticalGradient(0.44f to ink(0f), 0.74f to ink(0.60f), 1f to ink(0.92f))
            val top = Brush.verticalGradient(0f to ink(0.50f), 0.20f to ink(0f))
            onDrawBehind {
                drawRect(left)
                drawRect(bottom)
                drawRect(top)
                if (all.value > 0f) drawRect(ink(all.value))
            }
        },
    )
}
