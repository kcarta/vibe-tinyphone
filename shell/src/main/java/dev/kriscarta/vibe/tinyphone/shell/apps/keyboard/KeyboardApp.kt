package dev.kriscarta.vibe.tinyphone.shell.apps.keyboard

import android.content.Context
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import dev.kriscarta.vibe.tinyphone.shell.MiniApp

/**
 * The emoji typewriter (SPEC §1): a convincing phone keyboard under a big notes page.
 * Every key types into the page at once — letters, numbers and a scrolling strip of
 * about a thousand emoji. See NOTES.md.
 */
object KeyboardApp : MiniApp {
    override val title = "Keyboard"
    override val tileEmoji = "⌨️"
    override val tileColor = 0xFF546E7A

    override fun start(context: Context): MiniApp.Instance {
        val sounds = KeyboardSounds(context)
        val screen = KeyboardScreen(context, drawableEmoji(), sounds)
        return object : MiniApp.Instance {
            override val view: View = screen
            override fun stop() = sounds.release()
        }
    }

    /** One emoji category as offered on this phone: its key icon and its emoji. */
    internal class Category(val icon: String, val emoji: List<String>)

    /**
     * The roster minus anything this phone's font can't draw, so an older phone gets a
     * shorter strip instead of empty boxes. A category left empty is dropped; one whose
     * icon is missing borrows its first emoji.
     */
    private fun drawableEmoji(): List<Category> {
        val paint = Paint()
        return EmojiRoster.CATEGORIES.mapNotNull { c ->
            val kept = c.emoji.filter { paint.hasGlyph(it) }
            if (kept.isEmpty()) null
            else Category(if (paint.hasGlyph(c.icon)) c.icon else kept[0], kept)
        }
    }
}

/** The page on top, the keyboard below — the keyboard taking [KEYBOARD_SHARE] of the height. */
private class KeyboardScreen(
    context: Context,
    categories: List<KeyboardApp.Category>,
    sounds: KeyboardSounds,
) : ViewGroup(context) {

    private val page = PageView(context, sounds)
    private val keyboard = KeyboardView(context, categories, sounds, object : KeyboardView.Listener {
        override fun onGlyph(glyph: String) = page.type(glyph)
        override fun onSpace() = page.space()
        override fun onReturn() = page.newline()
        override fun onBackspace() = page.backspace()
    })

    init {
        // Key popovers rise out of the keyboard's top edge over the page.
        clipChildren = false
        addView(page)
        addView(keyboard)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        val split = h - (h * KEYBOARD_SHARE).toInt()
        page.layout(0, 0, w, split)
        keyboard.layout(0, split, w, h)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val kb = (h * KEYBOARD_SHARE).toInt()
        page.measure(exactly(w), exactly(h - kb))
        keyboard.measure(exactly(w), exactly(kb))
        setMeasuredDimension(w, h)
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    private companion object {
        const val KEYBOARD_SHARE = 0.45f
    }
}
