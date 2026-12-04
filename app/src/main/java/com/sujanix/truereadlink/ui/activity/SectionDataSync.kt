package com.sujanix.truereadlink.ui.activity

import android.content.Context
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.gson.Gson
import com.sujanix.truereadlink.data.local.entity.SectionData
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.utils.AppLog as Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The office / section list (zone, circle, division, sub-division, agency for each section code)
 * now comes from Firebase Remote Config `sectionData` instead of the getofficedatalist API.
 * The value is a JSON array in the same format as assets/section.json.
 *
 *  - list read -> replaces the saved list (same as the API answer used to)
 *  - nothing usable (no internet before the first fetch, empty or broken value) -> the saved list
 *    is kept; if there is none yet, assets/section.json is saved (same fallback as before)
 *
 * Without internet Remote Config still returns the last fetched value, so the list stays current.
 */
internal object SectionDataSync {

    const val KEY = "sectionData"
    private const val TAG = "SECTION_DATA"

    fun refresh(context: Context, repository: UserRepository) {
        val app = context.applicationContext
        val remoteConfig = FirebaseRemoteConfig.getInstance()
        RemoteConfigFetcher.fetchAndActivate().addOnCompleteListener { task ->
            if (!task.isSuccessful) Log.w(TAG, "Remote Config fetch failed; using the last fetched $KEY")
            val json = remoteConfig.getString(KEY)
            CoroutineScope(Dispatchers.IO).launch { store(app, repository, json) }
        }
    }

    /** sectionData was changed in Firebase and is already active: save it (no fetch). */
    fun applyChanged(context: Context, repository: UserRepository) {
        val app = context.applicationContext
        val json = FirebaseRemoteConfig.getInstance().getString(KEY)
        Log.i(TAG, "$KEY changed in Firebase")
        CoroutineScope(Dispatchers.IO).launch { store(app, repository, json) }
    }

    suspend fun store(context: Context, repository: UserRepository, json: String) {
        val list = parse(json)
        try {
            if (list.isNotEmpty()) {
                repository.replaceSectionList(list) // one transaction: never empty half-way
                Log.i(TAG, "Saved ${list.size} sections from Remote Config")
            } else if (repository.getSectionData().isEmpty()) {
                Log.w(TAG, "No usable $KEY; saving the built-in section.json")
                repository.insertSectionList(builtIn(context))
            } else {
                Log.w(TAG, "No usable $KEY; keeping the saved section list")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not save the section list", e)
        }
    }

    /** The Remote Config value; empty when missing or not a JSON array of sections. */
    fun parse(json: String?): List<SectionData> =
        runCatching { Gson().fromJson(json, Array<SectionData>::class.java)?.asList() }
            .onFailure { Log.e(TAG, "$KEY is not a valid section list", it) }
            .getOrNull()
            .orEmpty()
            .filter { !it.sectionCode.isNullOrBlank() }

    private fun builtIn(context: Context): List<SectionData> =
        context.assets.open("section.json").use { input ->
            Gson().fromJson(input.reader(), Array<SectionData>::class.java).asList()
        }
}
