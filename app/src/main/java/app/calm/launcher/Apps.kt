package app.calm.launcher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.widget.Toast
import java.text.Collator

data class App(val name: String, val component: ComponentName, val user: UserHandle, val key: String) {
    val pkg: String get() = component.packageName
    val isMine get() = user == Process.myUserHandle()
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

    /** Opens [app], or the block screen if its time is up or it is locked. */
    fun open(from: Activity, app: App) {
        if (app.isMine && Blocker.verdict(from, app.pkg) !is Verdict.Open) return BlockActivity.show(from, app.pkg)
        try {
            from.getSystemService(LauncherApps::class.java).startMainActivity(app.component, app.user, null, null)
        } catch (_: RuntimeException) { // uninstalled a moment ago, or a paused work profile
            Toast.makeText(from, "${app.name} can't be opened right now", Toast.LENGTH_SHORT).show()
        }
    }

    fun info(from: Activity, app: App) = try {
        from.getSystemService(LauncherApps::class.java).startAppDetailsActivity(app.component, app.user, null, null)
    } catch (_: RuntimeException) { }

    /** Apps that must always open: calls, Android itself and this launcher. */
    fun isProtected(ctx: Context, pkg: String): Boolean {
        val dialer = ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        if (pkg == dialer || pkg == ctx.packageName) return true
        if (pkg in setOf("android", "com.android.systemui", "com.android.phone", "com.android.server.telecom", "com.android.emergency")) return true
        val pm = ctx.packageManager
        if (pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName == pkg) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        if (pm.queryIntentActivities(home, 0).any { it.activityInfo.packageName == pkg }) return true
        val keyboard = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return keyboard?.substringBefore('/') == pkg
    }
}
