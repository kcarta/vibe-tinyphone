package dev.kriscarta.vibe.tinyphone.shell

import dev.kriscarta.vibe.tinyphone.shell.apps.busyboard.BusyBoardApp
import dev.kriscarta.vibe.tinyphone.shell.apps.camera.CameraApp
import dev.kriscarta.vibe.tinyphone.shell.apps.camera.MirrorApp
import dev.kriscarta.vibe.tinyphone.shell.apps.keyboard.KeyboardApp

/**
 * The list of mini-apps shown on the launcher, in order. Adding an app is one line
 * here plus a new package under `apps/`.
 */
object Registry {
    val APPS: List<MiniApp> = listOf(
        KeyboardApp,
        BusyBoardApp,
        MirrorApp,
        CameraApp,
    )
}
