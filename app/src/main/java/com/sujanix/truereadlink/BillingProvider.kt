package com.sujanix.truereadlink

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteQueryBuilder
import android.net.Uri
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.sujanix.truereadlink.utils.AppLog as Log
import com.sujanix.truereadlink.data.repository.UserRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives bill details from the NIC Bihar billing app and merges them into saved readings.
 *
 * The provider has to stay exported for the billing app, but it used to accept reads, inserts
 * and deletes from *any* app on the device. Every call is now checked against an allow-list of
 * calling packages (this app + the billing app).
 */
class BillingProvider : ContentProvider() {

    private lateinit var myDB: SQLiteDatabase
    private val TABLE_NAME = "bill"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BillingEntryPoint {
        fun userRepository(): UserRepository
    }

    companion object {
        private const val TAG = "BillingProvider"

        /** Authority for the ContentProvider. */
        const val AUTHORITY = "com.sujanix.truereadlink.provider"

        /** The base content URI for accessing billing data. */
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/bill")

        /** Apps allowed to use this provider besides TrueReadLink itself. */
        val TRUSTED_CALLERS = setOf("com.nic.app.biharelectricitybilling")
    }

    inner class BillDatabase(context: Context) : SQLiteOpenHelper(context, "consumer", null, 1) {

        override fun onCreate(sqLiteDatabase: SQLiteDatabase?) {
            sqLiteDatabase?.execSQL(
                "create table $TABLE_NAME (" +
                        "_id integer primary key autoincrement, " +
                        "consumerId text, accountId text, readingStatus text, MRC text, " +
                        "MRU text, subDiv text, div text, lat text, lon text, agencyId text, " +
                        "billId text, billAmount text, billDate text, billTime text, " +
                        "billUnits text, lastPaidDate text, lastPaidAmount text, " +
                        "prevReadingStatus text, arrears text)"
            )
        }

        override fun onUpgrade(sqLiteDatabase: SQLiteDatabase?, p1: Int, p2: Int) {
            sqLiteDatabase?.execSQL("drop table if exists $TABLE_NAME")
            onCreate(sqLiteDatabase) // used to drop the table without recreating it
        }
    }

    /** Throws [SecurityException] unless the current call comes from this app or a trusted caller. */
    private fun enforceTrustedCaller() {
        if (Binder.getCallingUid() == Process.myUid()) return
        val caller = callingPackage
        if (caller == context?.packageName || caller in TRUSTED_CALLERS) return
        Log.w(TAG, "Rejected billing provider access from $caller (uid ${Binder.getCallingUid()})")
        throw SecurityException("Caller is not allowed to access billing data")
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        enforceTrustedCaller()
        return myDB.delete(TABLE_NAME, selection, selectionArgs)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        enforceTrustedCaller()
        val row = myDB.insert(TABLE_NAME, null, values)
        if (row > 0) {
            val myUri = ContentUris.withAppendedId(CONTENT_URI, row)
            context?.contentResolver?.notifyChange(myUri, null)
            return myUri
        }
        throw SQLiteException("Failed to add a record into $uri")
    }

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        myDB = BillDatabase(ctx).writableDatabase
        ctx.contentResolver.registerContentObserver(
            CONTENT_URI, true, BillingProviderObserver(Handler(Looper.getMainLooper()))
        )
        return true
    }

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?,
    ): Cursor? {
        enforceTrustedCaller()
        val myQuery = SQLiteQueryBuilder()
        myQuery.tables = TABLE_NAME
        myQuery.isStrict = true
        val cursor = myQuery.query(myDB, projection, selection, selectionArgs, null, null, sortOrder)
        cursor.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<String>?,
    ): Int {
        enforceTrustedCaller()
        return 0
    }

    /** When the billing app inserts a bill, merge it into matching readings and re-sync them. */
    inner class BillingProviderObserver(handler: Handler) : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            val appContext = context?.applicationContext ?: return
            scope.launch {
                try {
                    EntryPointAccessors.fromApplication(appContext, BillingEntryPoint::class.java)
                        .userRepository()
                        .getBillingData()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to merge billing data", e)
                }
            }
        }
    }
}
