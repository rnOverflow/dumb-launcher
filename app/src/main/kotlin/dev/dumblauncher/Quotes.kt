package dev.dumblauncher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.Display
import java.io.IOException
import kotlin.random.Random

/** Every quote once, in a shuffled order: the whole ones first, then each opening line with each answer. */
class QuoteBook(private val whole: List<String>, private val starts: List<String>, private val ends: List<String>) {
    val size = whole.size + starts.size * ends.size

    fun quote(seed: Int, index: Int): String {
        val random = Random(seed + index / size)
        val i = index % size
        val wholeOrder = whole.indices.shuffled(random)
        if (i < whole.size) return whole[wholeOrder[i]]
        val pair = (0 until starts.size * ends.size).shuffled(random)[i - whole.size]
        return "${starts[pair / ends.size]}\n${ends[pair % ends.size]}"
    }
}

class Quotes(private val context: Context, private val settings: Settings) {
    private val book by lazy { QuoteBook(lines(R.raw.quotes), lines(R.raw.quote_starts), lines(R.raw.quote_ends)) }

    val current: String get() = book.quote(settings.quoteSeed, settings.quoteIndex)

    fun next() {
        settings.quoteIndex += 1
    }

    /** Draws the current quote as the lock screen wallpaper. Slow, so keep it off the main thread. */
    fun showOnLockScreen() {
        val size = android.graphics.Point()
        @Suppress("DEPRECATION")
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size)
        val width = minOf(size.x, size.y)
        val height = maxOf(size.x, size.y)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(tint(R.color.black))
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = tint(R.color.light)
            typeface = Typeface.create("serif", Typeface.ITALIC)
            textSize = width * 0.068f
        }
        val quote = "“$current”"
        val text = StaticLayout.Builder.obtain(quote, 0, quote.length, paint, (width * 0.8f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.25f)
            .setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED)
            .build()
        // Below the clock and a few notifications, above the fingerprint reader and shortcuts.
        canvas.translate(width * 0.1f, height * 0.73f - text.height / 2f)
        text.draw(canvas)
        try {
            WallpaperManager.getInstance(context).setBitmap(bitmap, null, false, WallpaperManager.FLAG_LOCK)
        } catch (e: IOException) {
            Log.w("Quotes", "Lock screen not updated", e)
        }
        bitmap.recycle()
    }

    /** Goes back to showing the home wallpaper on the lock screen. */
    fun clearLockScreen() = WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_LOCK)

    private fun lines(id: Int) =
        context.resources.openRawResource(id).bufferedReader().readLines().filter { it.isNotBlank() }
}
