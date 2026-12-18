package com.oursecretnotes.app.data

import android.content.Context
import androidx.core.content.edit

/** Small settings saved on this phone (survive app restarts). */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("osn", Context.MODE_PRIVATE)

    var nickname: String?
        get() = sp.getString("nickname", null)
        set(v) = sp.edit { putString("nickname", v) }

    /** This phone's current 6-character pairing code (only while not paired). */
    var myCode: String?
        get() = sp.getString("myCode", null)
        set(v) = sp.edit { putString("myCode", v) }

    var pairId: String?
        get() = sp.getString("pairId", null)
        set(v) = sp.edit { putString("pairId", v) }

    var partnerUid: String?
        get() = sp.getString("partnerUid", null)
        set(v) = sp.edit { putString("partnerUid", v) }

    /** Widget privacy: when on, the widget shows a lock until you unlock it with your face, fingerprint or PIN. */
    var privateWidget: Boolean
        get() = sp.getBoolean("privateWidget", false)
        set(v) = sp.edit { putBoolean("privateWidget", v) }

    /** After unlocking, the widget shows everything until this time (millis). */
    var revealUntil: Long
        get() = sp.getLong("revealUntil", 0L)
        set(v) = sp.edit { putLong("revealUntil", v) }

    /** Time (millis) of the partner's newest item you've already seen (by unlocking or opening the app). */
    var lastSeenTheirs: Long
        get() = sp.getLong("lastSeenTheirs", 0L)
        set(v) = sp.edit { putLong("lastSeenTheirs", v) }

    /** True when the widget should show the lock instead of the notes and photos. */
    fun widgetLocked(now: Long = System.currentTimeMillis()) = privateWidget && now >= revealUntil

    fun clearPair() = sp.edit { remove("pairId"); remove("partnerUid") }
}
