package com.sujanix.truereadlink.service

import android.content.Context
object ModelVersionStore {
    private const val PREFS = "model_prefs"
    private const val KEY_VERSION = "models_version"

    fun getLocalVersion(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_VERSION, -1)

    fun setLocalVersion(context: Context, version: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_VERSION, version).apply()
    }
}