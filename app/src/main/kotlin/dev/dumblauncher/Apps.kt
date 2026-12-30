package dev.dumblauncher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/** Reads and opens installed apps, including work-profile and "dual app" copies. */
class Apps(private val context: Context, private val settings: Settings) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    fun load(): List<App> = launcher.profiles.flatMap { user ->
        val suffix = if (user == Process.myUserHandle()) "" else " (2)"
        launcher.getActivityList(null, user)
            .filter { it.componentName.packageName != context.packageName }
            .map {
                val key = "${it.componentName.flattenToString()}#${users.getSerialNumberForUser(user)}"
                App(key, settings.nameOf(key) ?: (it.label.toString() + suffix))
            }
    }

    /** Android only tells how long the user's own copy of an app was used, not one in another profile. */
    fun isTimed(app: App) = app.key.endsWith("#${users.getSerialNumberForUser(Process.myUserHandle())}")

    fun open(app: App): Boolean = attempt(app) { c, user -> launcher.startMainActivity(c, user, null, null) }

    fun showInfo(app: App): Boolean =
        attempt(app) { c, user -> launcher.startAppDetailsActivity(c, user, null, null) }

    fun uninstall(app: App): Boolean = attempt(app) { c, user ->
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", c.packageName, null))
                .putExtra(Intent.EXTRA_USER, user),
        )
    }

    /** Calls [changed] whenever an app is installed, removed or updated. */
    fun watch(changed: () -> Unit): LauncherApps.Callback {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String, user: UserHandle) = changed()
            override fun onPackageRemoved(name: String, user: UserHandle) = changed()
            override fun onPackageChanged(name: String, user: UserHandle) = changed()
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = changed()
        }
        launcher.registerCallback(callback)
        return callback
    }

    fun unwatch(callback: LauncherApps.Callback) = launcher.unregisterCallback(callback)

    // The app can be uninstalled, or its profile paused, between listing it and tapping it.
    private fun attempt(app: App, action: (ComponentName, UserHandle) -> Unit): Boolean {
        val component = ComponentName.unflattenFromString(app.key.substringBeforeLast('#')) ?: return false
        val user = users.getUserForSerialNumber(app.key.substringAfterLast('#').toLong()) ?: return false
        return try {
            action(component, user)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
