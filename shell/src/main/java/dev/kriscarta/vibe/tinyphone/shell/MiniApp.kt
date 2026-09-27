package dev.kriscarta.vibe.tinyphone.shell

import android.content.Context
import android.view.View

/**
 * A single focused activity the shell can host — a game, a toy, a viewer.
 *
 * Nothing in memory carries between visits: every entry calls [start] for a brand-new
 * [Instance], and leaving calls [Instance.stop] and drops it. A mini-app may keep a
 * bounded set of files in its own folder of the app's private storage (the camera's
 * photos), re-read on each [start]. Implement this as a Kotlin `object` and add it to
 * [Registry.APPS] — that is the whole registration.
 */
interface MiniApp {
    /** Short label shown under the launcher tile. */
    val title: String

    /** Big glyph drawn on the launcher tile. */
    val tileEmoji: String

    /** Launcher tile background, 0xFFRRGGBB. */
    val tileColor: Long

    /** Called on every entry. Must return a fresh instance. */
    fun start(context: Context): Instance

    interface Instance {
        /** Fills the screen; the shell floats its corner button on top. */
        val view: View

        /** Release audio/TTS/threads/etc. Called exactly once, when leaving. */
        fun stop()
    }
}

/**
 * Optional capability a [MiniApp.Instance] may *also* implement when it has internal levels
 * (e.g. a picker that opens into a player). The shell floats one corner button over every
 * mini-app: a plain Instance gets 🏠 (leaves to the launcher), while a BackNavigator gets ◀
 * whenever [canGoBack] is true
 * and a tap calls [goBack] to pop one level instead. The mini-app invokes the callback handed
 * to [observeBackState] after each depth change so the button refreshes between 🏠 and ◀.
 *
 * Kept as a separate interface — not defaulted members on [MiniApp.Instance] — so flat
 * mini-apps stay byte-for-byte unaffected (Kotlin default interface methods surface as an
 * AbstractMethodError on their anonymous Instance objects).
 */
interface BackNavigator {
    val canGoBack: Boolean
    fun goBack()
    fun observeBackState(onChanged: () -> Unit)
}
