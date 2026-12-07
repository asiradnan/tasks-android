package com.asiradnan.asirtasks.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase


/**
 * Database class with a singleton Instance object.
 */
@Database(entities = [Task::class], version = 8, exportSchema = true)
abstract class AsirTasksDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDAO

    companion object {
        @Volatile
        private var Instance: AsirTasksDatabase? = null

        fun getDatabase(context: Context): AsirTasksDatabase {
            // if the Instance is not null, return it, otherwise create a new database instance.
            return Instance ?: synchronized(this) {
                Room.databaseBuilder(context, AsirTasksDatabase::class.java, "task_database")
                    .build()
                    .also { Instance = it }
            }
        }
    }
}