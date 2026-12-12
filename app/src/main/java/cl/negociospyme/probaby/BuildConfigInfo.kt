package cl.negociospyme.probaby

import android.content.Context

object BuildConfigInfo {
    @Suppress("DEPRECATION")
    fun versionName(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
}
