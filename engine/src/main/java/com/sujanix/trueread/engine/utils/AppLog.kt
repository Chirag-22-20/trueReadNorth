package com.sujanix.trueread.engine.utils

import android.util.Log
import com.sujanix.trueread.engine.BuildConfig

/**
 * Drop-in for android.util.Log (files import it as `Log`).
 *
 * Debug and info lines are written only in debug builds: release builds must not put consumer
 * data, file paths, intent extras or tokens in logcat. BuildConfig.DEBUG is a compile-time
 * constant, so in release these calls do nothing and R8 removes them. Warnings and errors are
 * always written (field diagnosis).
 */
@Suppress("NOTHING_TO_INLINE")
object AppLog {
    inline fun d(tag: String?, msg: String?): Int = if (BuildConfig.DEBUG) Log.d(tag, msg.orEmpty()) else 0
    inline fun d(tag: String?, msg: String?, tr: Throwable?): Int = if (BuildConfig.DEBUG) Log.d(tag, msg, tr) else 0
    inline fun i(tag: String?, msg: String?): Int = if (BuildConfig.DEBUG) Log.i(tag, msg.orEmpty()) else 0
    inline fun i(tag: String?, msg: String?, tr: Throwable?): Int = if (BuildConfig.DEBUG) Log.i(tag, msg, tr) else 0

    fun w(tag: String?, msg: String?): Int = Log.w(tag, msg.orEmpty())
    fun w(tag: String?, msg: String?, tr: Throwable?): Int = Log.w(tag, msg, tr)
    fun w(tag: String?, tr: Throwable?): Int = Log.w(tag, tr)
    fun e(tag: String?, msg: String?): Int = Log.e(tag, msg.orEmpty())
    fun e(tag: String?, msg: String?, tr: Throwable?): Int = Log.e(tag, msg, tr)
}
