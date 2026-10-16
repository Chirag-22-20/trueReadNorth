package com.sujanix.truereadlink.utils

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.sujanix.truereadlink.data.remote.response.RegisterData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton


private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "my_data_store")
@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    val gson = Gson()

    val accessUserData: Flow<RegisterData?>
        get() = appContext.dataStore.data.map { preferences ->
            val userDataString = preferences[USER_DATA]
            gson.fromJson(userDataString, RegisterData::class.java)
        }


    suspend fun saveUserData(userDataString: RegisterData) {
        appContext.dataStore.edit { preferences ->
            preferences[USER_DATA] = gson.toJson(userDataString)
        }
    }

    suspend fun clear() {
        appContext.dataStore.edit { preferences ->
            preferences.clear()
        }
    }

    suspend fun setDataUploadBatchSize(batchSize: Int){
        val editor = appContext.getSharedPreferences("TruereadLink", AppCompatActivity.MODE_PRIVATE).edit()
        editor.putInt("batchSize", batchSize)
        editor.apply()
    }

    fun getDataUploadBatchSize() = appContext.getSharedPreferences("TruereadLink", AppCompatActivity.MODE_PRIVATE).getInt("batchSize", 10)

    companion object {
        private val USER_DATA = stringPreferencesKey("USER_DATA")
        private val DATA_UPLOAD_BATCH_SIZE = intPreferencesKey("DATA_UPLOAD_BATCH_SIZE")

    }

}