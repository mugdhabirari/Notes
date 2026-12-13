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

    fun clearPair() = sp.edit { remove("pairId"); remove("partnerUid") }
}
