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
import java.time.LocalDate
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

/** One quote in four is one the user added or kept, each in turn. Null means: take the next one from the book. */
fun keptIndex(turn: Int, count: Int): Int? = if (count == 0 || turn % 4 != 0) null else (turn / 4) % count

class Quotes(private val context: Context, private val settings: Settings) {
    private val book by lazy { QuoteBook(lines(R.raw.quotes), lines(R.raw.quote_starts), lines(R.raw.quote_ends)) }

    val current: String get() = settings.keptQuoteShown ?: book.quote(settings.quoteSeed, settings.quoteIndex)

    /** What the lock screen shows, so that it is only drawn again when that changes. */
    private var drawn: String? = null

    /** Picks a new quote if it is a new day. */
    @Synchronized
    fun startDay() {
        val day = LocalDate.now().toEpochDay()
        if (settings.quoteDay == day) return
        settings.quoteDay = day
        pickNext()
    }

    /** Another quote for today. */
    fun next() {
        pickNext()
        settings.noteQuote(current)
    }

    /** The user's own words for today, also added to their quotes. */
    fun write(text: String) {
        val quote = text.trim().replace(Regex("\\s+"), " ")
        if (quote.isEmpty()) return
        if (settings.keptQuotes.none { it.name == quote }) settings.keptQuotes += Item(newId(), quote)
        settings.keptQuoteShown = quote
        settings.noteQuote(quote)
    }

    private fun pickNext() {
        val kept = settings.keptQuotes
        settings.quoteTurn += 1
        val index = keptIndex(settings.quoteTurn, kept.size)
        settings.keptQuoteShown = index?.let { kept[it].name }
        if (index == null) settings.quoteIndex += 1
    }

    /** The current quote among the kept ones, which are saved on one line. */
    private fun keptCurrent() = current.replace('\n', ' ').let { text -> settings.keptQuotes.find { it.name == text } }

    val isKept get() = keptCurrent() != null

    fun toggleKept() {
        val kept = keptCurrent()
        settings.keptQuotes = if (kept == null) settings.keptQuotes + Item(newId(), current) else settings.keptQuotes - kept
    }

    /** Puts today's quote on the lock screen if it isn't there yet. Slow, so keep it off the main thread. */
    fun updateLockScreen() {
        startDay()
        val wanted = "${palette.look.encode()} $current"
        if (!settings.lockQuotes || wanted == drawn) return
        showOnLockScreen()
        drawn = wanted
    }

    /** Draws the current quote as the lock screen wallpaper. */
    private fun showOnLockScreen() {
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
    fun clearLockScreen() {
        drawn = null
        WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_LOCK)
    }

    private fun lines(id: Int) =
        context.resources.openRawResource(id).bufferedReader().readLines().filter { it.isNotBlank() }
}
