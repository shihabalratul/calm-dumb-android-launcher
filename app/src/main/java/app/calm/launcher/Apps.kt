package app.calm.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserHandle
import android.os.UserManager
import android.widget.Toast
import java.text.Collator

data class App(val name: String, val component: ComponentName, val user: UserHandle, val key: String) {
    val pkg: String get() = component.packageName
}

object Apps {
    @Volatile var all: List<App> = emptyList(); private set

    fun load(ctx: Context) {
        val la = ctx.getSystemService(LauncherApps::class.java)
        val um = ctx.getSystemService(UserManager::class.java)
        val order = Collator.getInstance()
        all = la.profiles.flatMap { user ->
            val serial = um.getSerialNumberForUser(user)
            la.getActivityList(null, user).filter { it.applicationInfo.packageName != ctx.packageName }
                .map { App(it.label.toString(), it.componentName, user, "${it.componentName.flattenToString()}#$serial") }
        }.sortedWith { a, b -> order.compare(a.name, b.name) }
    }

    fun nameOf(ctx: Context, pkg: String): String = all.find { it.pkg == pkg }?.name ?: try {
        ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() }
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) { pkg }

    fun open(from: Activity, app: App) {
        try {
            from.getSystemService(LauncherApps::class.java).startMainActivity(app.component, app.user, null, null)
        } catch (_: RuntimeException) { // uninstalled a moment ago, or a paused work profile
            Toast.makeText(from, "${app.name} can't be opened right now", Toast.LENGTH_SHORT).show()
        }
    }

    fun info(from: Activity, app: App) = try {
        from.getSystemService(LauncherApps::class.java).startAppDetailsActivity(app.component, app.user, null, null)
    } catch (_: RuntimeException) { }
}
