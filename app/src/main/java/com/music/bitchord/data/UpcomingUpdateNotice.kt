package com.music.bitchord.data

import android.content.Context

/**
 * A one-time notice in Dial 1.8.7, a small bug fix update: a larger update
 * comes the week after. It shows only to people who updated to this version
 * (a new install starts with the tour instead), only once, and only while
 * this version is installed, so it does not show late after the larger
 * update is out.
 */
object UpcomingUpdateNotice {

    /** The version that announces the larger update. */
    const val VERSION = "1.8.7"

    private const val PREFS = "dial_upcoming_update_notice"
    private const val KEY_SEEN = "seen_$VERSION"

    fun shouldShow(context: Context, versionName: String): Boolean {
        if (!appliesTo(versionName)) return false
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)) return false
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            ?: return false
        return isUpdate(info.firstInstallTime, info.lastUpdateTime)
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply()
    }

    /** 1.8.7 and its own builds (for example "1.8.7-beta"), not 1.8.70 or a later version. */
    internal fun appliesTo(versionName: String): Boolean =
        versionName == VERSION || versionName.startsWith("$VERSION-")

    /** Android keeps the first install time; an update moves only the last update time. */
    internal fun isUpdate(firstInstallTime: Long, lastUpdateTime: Long): Boolean =
        lastUpdateTime > firstInstallTime
}
