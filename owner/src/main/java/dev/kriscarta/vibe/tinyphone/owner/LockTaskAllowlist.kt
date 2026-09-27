package dev.kriscarta.vibe.tinyphone.owner

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

object LockTaskAllowlist {
    /** Every installed package under this prefix gets silent lock-task privileges. */
    const val PACKAGE_PREFIX = "dev.kriscarta.vibe.tinyphone."

    /**
     * Rescans installed packages and applies the lock-task allowlist.
     * Returns the allowlisted packages, or null if this app is not device owner.
     */
    fun refresh(context: Context): List<String>? {
        val dpm = context.getSystemService(DevicePolicyManager::class.java) ?: return null
        if (!dpm.isDeviceOwnerApp(context.packageName)) return null

        val admin = ComponentName(context, AdminReceiver::class.java)
        // The int-flags overload: its PackageInfoFlags replacement is API 33, far above
        // minSdk, and the old one still works everywhere.
        @Suppress("DEPRECATION")
        val installed = context.packageManager.getInstalledPackages(0)
        val packages = installed
            .map { it.packageName }
            .filter { it.startsWith(PACKAGE_PREFIX) }
            .sorted()
        dpm.setLockTaskPackages(admin, packages.toTypedArray())
        return packages
    }
}
