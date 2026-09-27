package dev.kriscarta.vibe.tinyphone.owner

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Status panel for the device-owner setup. Opening it (or rebooting) rescans
 * installed packages and re-applies the lock-task allowlist, so the workflow
 * after sideloading a new Tinyphone build is just: open Tinyphone Owner once.
 */
class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextIsSelectable(true)
        }
        val releaseButton = Button(this).apply {
            text = "Release device owner"
            setOnClickListener { confirmRelease() }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(status)
            addView(releaseButton, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = pad })
        }
        setContentView(ScrollView(this).apply {
            // Android 15 forces edge-to-edge; without this the first lines of the
            // status text render under the status bar and get clipped.
            fitsSystemWindows = true
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val packages = LockTaskAllowlist.refresh(this)
        status.text = if (packages == null) {
            "NOT device owner — kiosk apps will fall back to ordinary screen pinning.\n\n" +
                "To activate (device must have no accounts):\n\n" +
                "adb shell dpm set-device-owner $packageName/.AdminReceiver"
        } else {
            "Device owner active.\n\nLock-task allowlist " +
                "(${LockTaskAllowlist.PACKAGE_PREFIX}*):\n\n" +
                packages.joinToString("\n") { "• $it" }
        }
    }

    private fun confirmRelease() {
        AlertDialog.Builder(this)
            .setTitle("Release device owner?")
            .setMessage(
                "Tinyphone will fall back to ordinary screen pinning. " +
                    "Re-activating later requires removing all accounts and " +
                    "re-running the adb command."
            )
            .setPositiveButton("Release") { _, _ -> release() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun release() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        try {
            @Suppress("DEPRECATION")
            dpm?.clearDeviceOwnerApp(packageName)
        } catch (e: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Release failed")
                .setMessage(e.toString())
                .setPositiveButton("OK", null)
                .show()
        }
        refresh()
    }
}
