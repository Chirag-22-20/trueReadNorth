package com.sujanix.truereadlink.ui.activity

import com.sujanix.truereadlink.utils.AppLog as Log
import org.json.JSONObject

/**
 * The forced-update rule read from Remote Config `new_sb_fg_version`, moved out of
 * MainActivity.appUpdate unchanged so it is locked by AppUpdatePolicyTest:
 *
 *   {"subdivisions":[{"name":"KOILWAR","version_code":15,"min_supported_version_code":12}, ...]}
 *
 * The first entry whose name matches the reader's subdivision (trimmed, any case) decides.
 * Every release is mandatory: an installed version below `version_code` must update.
 */
internal object AppUpdatePolicy {

    sealed class Decision {
        /** No "subdivisions" list: nothing else in the config is used (as before). */
        object MissingSubdivisions : Decision()
        /** No entry for this subdivision: the rest of the config is still used. */
        object NotFound : Decision()
        /** version_code / min_supported_version_code unusable: nothing else is used (as before). */
        data class Invalid(val name: String) : Decision()
        data class MustUpdate(val currentVersion: Int, val latestVersion: Int, val entry: JSONObject) : Decision()
        data class UpToDate(val entry: JSONObject) : Decision()
    }

    /**
     * Required TrueRead Engine version for the subdivision: `engine_version_code` in its entry,
     * e.g. {"name":"DAUD","version_code":14,...,"engine_version_code":3}. Null when missing or not
     * a positive number (then the app's built-in minimum applies, as before).
     */
    fun engineVersion(entry: JSONObject): Int? =
        entry.optInt("engine_version_code", -1).takeIf { it > 0 }

    /** Throws like the old code did on JSON that cannot be read (the caller logs it). */
    fun decide(json: String, subDiv: String, currentVersion: () -> Int): Decision {
        val root = JSONObject(json)
        val subdivisions = root.optJSONArray("subdivisions")

        if (subdivisions == null) {
            Log.e("UPDATE", "Missing subdivisions in Remote Config")
            return Decision.MissingSubdivisions
        }

        val installed = currentVersion()

        for (i in 0 until subdivisions.length()) {
            val item = subdivisions.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()

            if (!name.equals(subDiv.trim(), ignoreCase = true)) {
                continue
            }

            val latestVersion = item.optInt("version_code", -1)
            val minimumVersion =
                item.optInt("min_supported_version_code", -1)

            Log.d(
                "UPDATE",
                "Subdivision=$name, installed=$installed, " +
                        "minimum=$minimumVersion, latest=$latestVersion"
            )

            // Validate the configuration before acting on it.
            if (
                latestVersion <= 0 ||
                minimumVersion <= 0 ||
                minimumVersion > latestVersion
            ) {
                Log.e(
                    "UPDATE",
                    "Invalid version configuration for $name"
                )
                return Decision.Invalid(name)
            }

            return if (installed < latestVersion) {
                Decision.MustUpdate(installed, latestVersion, item)
            } else {
                Decision.UpToDate(item)
            }
        }
        return Decision.NotFound
    }
}
