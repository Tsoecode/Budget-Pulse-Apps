package com.arb.listener.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MonitoredAppEntity::class,
        CapturedLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ListenerArbDatabase : RoomDatabase() {

    abstract fun monitoredAppDao(): MonitoredAppDao
    abstract fun capturedLogDao(): CapturedLogDao

    companion object {
        private const val DB_NAME = "listener_arb.db"

        fun create(context: Context): ListenerArbDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                ListenerArbDatabase::class.java,
                DB_NAME
            ).build()
        }
    }
}
