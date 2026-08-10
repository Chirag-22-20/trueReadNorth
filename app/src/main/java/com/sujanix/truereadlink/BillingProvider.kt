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
import android.os.Handler
import android.os.Looper
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.remote.RemoteDataSource
import com.sujanix.truereadlink.data.remote.UserApi
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ContentProvider implementation for managing billing data.
 * This class provides CRUD operations on the billing data stored in a SQLite database.
 */

class BillingProvider : ContentProvider() {

    private lateinit var myDB: SQLiteDatabase
    private val TABLE_NAME = "bill"

    companion object {
        /** Authority for the ContentProvider. */
        const val AUTHORITY = "com.sujanix.truereadlink.provider"

        /** The base content URI for accessing billing data. */
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/bill")
    }

    /**
     * Helper class for managing the SQLite database used to store billing data.
     *
     * @param context The application context.
     */

    inner class BillDatabase(context: Context) : SQLiteOpenHelper(context, "consumer", null, 1) {

        /**
         * Called when the database is created for the first time.
         * @param sqLiteDatabase The SQLite database.
         */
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

        /**
         * Called when the database needs to be upgraded.
         * @param sqLiteDatabase The SQLite database.
         * @param p1 The old database version.
         * @param p2 The new database version.
         */
        override fun onUpgrade(sqLiteDatabase: SQLiteDatabase?, p1: Int, p2: Int) {
            sqLiteDatabase?.execSQL("drop table if exists $TABLE_NAME")
        }
    }

    /**
     * Deletes records from the billing table.
     *
     * @param uri The URI for the content to delete.
     * @param selection A filter to apply to rows before deleting.
     * @param selectionArgs Arguments for the selection filter.
     * @return The number of rows deleted.
     */
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        return myDB.delete(TABLE_NAME, selection, selectionArgs)
    }

    /**
     * Retrieves the MIME type of the data at the given URI.
     *
     * @param uri The URI to query.
     * @return The MIME type of the data at the URI.
     */
    override fun getType(uri: Uri): String? {
        // Not implemented
        return null
    }

    /**
     * Inserts a new record into the billing table.
     *
     * @param uri The URI of the content provider.
     * @param values The values to insert.
     * @return The URI of the newly inserted item.
     */
    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val row = myDB.insert(TABLE_NAME, null, values)
        if (row > 0) {
            val myUri = ContentUris.withAppendedId(CONTENT_URI, row)
            context?.contentResolver?.notifyChange(myUri, null)
            return myUri
        }
        throw SQLiteException("Failed to add a record into $uri")
    }

    /**
     * Initializes the content provider and database.
     *
     * @return true if the provider was successfully loaded, false otherwise.
     */
    override fun onCreate(): Boolean {
        val billDatabase = context?.let { BillDatabase(it) }
        if (billDatabase != null) {
            myDB = billDatabase.writableDatabase
        }
        val billingProviderObserver = BillingProviderObserver(Handler(Looper.getMainLooper()))
        context?.contentResolver?.registerContentObserver(CONTENT_URI, true, billingProviderObserver)
        return true
    }

    /**
     * Queries the billing table and returns a Cursor over the result set.
     *
     * @param uri The URI to query.
     * @param projection The list of columns to include in the returned Cursor.
     * @param selection A filter declaring which rows to return.
     * @param selectionArgs Arguments for the selection filter.
     * @param sortOrder How to order the rows, formatted as an SQL ORDER BY clause.
     * @return A Cursor object, which is positioned before the first entry.
     */
    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?,
    ): Cursor? {
        val myQuery = SQLiteQueryBuilder()
        myQuery.tables = TABLE_NAME
        val cursor = myQuery.query(myDB, projection, selection, selectionArgs, null, null, sortOrder)
        cursor.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    /**
     * Updates records in the billing table.
     *
     * @param uri The URI to query.
     * @param values The values to update.
     * @param selection A filter to apply to rows before updating.
     * @param selectionArgs Arguments for the selection filter.
     * @return The number of rows affected.
     */
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<String>?,
    ): Int {
        // Not implemented
        return 0
    }

    /**
     * ContentObserver for observing changes in the billing data.
     *
     * @param handler Handler to run {@link #onChange} on, or null if none.
     */
    inner class BillingProviderObserver(handler: Handler) : ContentObserver(handler) {
        /**
         * This method is called when a change occurs to the content URI.
         *
         * @param selfChange True if this is a self-change notification.
         * @param uri The URI of the changed content.
         */
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            CoroutineScope(Dispatchers.IO).launch {
                val database by lazy { MeterDatabase.getDatabase(context!!) }
                val remoteDataSource by lazy { RemoteDataSource() }
                val userPref by lazy { UserPreferences(context!!) }
                val repository by lazy {
                    UserRepository(
                        remoteDataSource.buildApi(UserApi::class.java),
                        database.meterDao(),
                        context!!,
                        userPref
                    )
                }
                repository.getBillingData()
            }
        }
    }
}
