package com.sujanix.truereadlink.utils

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat.recreate
import com.sujanix.truereadlink.R
import java.util.Locale

class ChangeLanguageHelper(
    val context: Activity
) {

    fun changeLanguage(){
        val languages = arrayOf("English", "Hindi")
        val language = getLocaleLanguage()
        val position = if(language == "hi") 1; else 0
        val alertDialog = AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.select_language))
            .setSingleChoiceItems(languages, position) { dialog, index ->
                when(index){
                    0 -> { setLocale("en"); context.recreate() }
                    1 -> { setLocale("hi"); context.recreate() }
                }
            }.create()
        alertDialog.show()
    }

    private fun setLocale(language: String) {
        val locale = Locale(language)
        Locale.setDefault(locale)

        val configuration = Configuration()
        configuration.locale = locale
        context.resources.updateConfiguration(configuration, context.resources.displayMetrics)

        val editor = context.getSharedPreferences("Settings", AppCompatActivity.MODE_PRIVATE).edit()
        editor.putString("appLanguage", language)
        editor.apply()
    }

    fun loadLocale() {
        val language = getLocaleLanguage() ?: "en"
        setLocale(language)
    }

    private fun getLocaleLanguage(): String? {
        val sharedPreferences = context.getSharedPreferences("Settings", AppCompatActivity.MODE_PRIVATE)
        return sharedPreferences.getString("appLanguage", "")
    }
}