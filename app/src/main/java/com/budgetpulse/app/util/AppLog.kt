package com.budgetpulse.app.util

import android.util.Log
import com.budgetpulse.app.BuildConfig

/** Debug-only diagnostics; release builds never write app data or exception details to Logcat. */
object AppLog {
    const val NET = "BP-Net"
    const val DB = "BP-DB"
    const val STATE = "BP-State"
    const val EMAIL = "BP-Email"
    const val NAV = "BP-Nav"

    fun d(tag: String, msg: String) { if (BuildConfig.DEBUG) Log.d(tag, msg) }
    fun i(tag: String, msg: String) { if (BuildConfig.DEBUG) Log.i(tag, msg) }
    fun w(tag: String, msg: String, t: Throwable? = null) { if (BuildConfig.DEBUG) Log.w(tag, msg, t) }
    fun e(tag: String, msg: String, t: Throwable? = null) { if (BuildConfig.DEBUG) Log.e(tag, msg, t) }
}
