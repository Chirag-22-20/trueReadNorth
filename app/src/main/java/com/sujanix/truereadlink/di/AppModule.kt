package com.sujanix.truereadlink.di

import android.content.Context
import androidx.room.Room
import com.sujanix.truereadlink.data.local.MeterDatabase
import com.sujanix.truereadlink.data.local.dao.NotificationDao
import com.sujanix.truereadlink.data.local.dao.OutboxDao
import com.sujanix.truereadlink.data.remote.RemoteDataSource
import com.sujanix.truereadlink.data.remote.UserApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton
import javax.inject.Qualifier

/**
 * AppModule provides application-level dependencies using Dagger-Hilt.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Qualifier
    @Retention(AnnotationRetention.BINARY)
    annotation class ApplicationScope

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Provides an instance of [UserApi] for network operations related to user and consumer data.
     *
     * @param remoteDataSource The data source responsible for creating the API implementation.
     * @return An implementation of [UserApi].
     */
    @Provides
    @Singleton
    fun provideUserApi(
        remoteDataSource: RemoteDataSource
    ): UserApi {
        return remoteDataSource.buildApi(UserApi::class.java)
    }
    /**
     * Provides an instance of [MeterDatabase] for storing meter-related data.
     *
     * @param app The application context used to create the database.
     * @return An instance of [MeterDatabase].
     */
    @Singleton
    @Provides
    fun provideMeterDatabase(
        @ApplicationContext app: Context,
    ): MeterDatabase = MeterDatabase.getDatabase(app)

    /**
     * Provides an instance of [MeterDao] for accessing meter data in the database.
     *
     * @param appDatabase The [MeterDatabase] instance.
     * @return An instance of [MeterDao].
     */
    @Singleton
    @Provides
    fun provideMeterDao(appDatabase: MeterDatabase) = appDatabase.meterDao()

    /**
     * Provides an instance of [NotificationDao] for accessing notification data in the database.
     *
     * @param appDatabase The [MeterDatabase] instance.
     * @return An instance of [NotificationDao].
     */
    @Provides
    @Singleton
    fun provideNotificationDao(
        appDatabase: MeterDatabase
    ): NotificationDao {
        return appDatabase.notificationDao()
    }

    /** The DynamoDB upload table (outbox_readings). */
    @Provides
    @Singleton
    fun provideOutboxDao(appDatabase: MeterDatabase): OutboxDao = appDatabase.outboxDao()
}
