package com.sujanix.truereadlink.utils

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.sujanix.truereadlink.R

/**
 * English / Hindi picker (Login screen and Dashboard menu).
 *
 * Uses AppCompat per-app languages: the whole app switches at once (all screens, dialogs and
 * toasts), and the choice is kept after a restart (Android 12 and older through AppCompat's
 * autoStoreLocales, Android 13+ by the system). The old updateConfiguration() call only reached
 * the current screen and ran after it was already drawn, so most text never changed.
 */
class ChangeLanguageHelper(
    val context: Activity
) {

    fun changeLanguage() {
        val languages = arrayOf("English", "हिंदी")
        val position = if (AppLanguage.current(context) == AppLanguage.HINDI) 1 else 0
        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.select_language))
            .setSingleChoiceItems(languages, position) { dialog, index ->
                dialog.dismiss()
                AppLanguage.set(context, if (index == 1) AppLanguage.HINDI else AppLanguage.ENGLISH)
            }
            .create()
            .show()
    }

    /** Readers who picked Hindi in an older build keep it after updating. */
    fun loadLocale() = AppLanguage.restoreOldChoice(context)
}

object AppLanguage {
    const val ENGLISH = "en"
    const val HINDI = "hi"

    // Where builds before 7.2.14 kept the choice.
    private const val PREFS = "Settings"
    private const val KEY = "appLanguage"

    fun current(context: Context): String {
        val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (tags.isNotBlank()) return if (tags.startsWith(HINDI)) HINDI else ENGLISH
        return if (saved(context) == HINDI) HINDI else ENGLISH
    }

    /** Switches the whole app; open screens are recreated by AppCompat. */
    fun set(context: Context, language: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language).apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
    }

    fun restoreOldChoice(context: Context) {
        if (!AppCompatDelegate.getApplicationLocales().isEmpty) return
        if (saved(context) == HINDI) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(HINDI))
        }
    }

    private fun saved(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
}
