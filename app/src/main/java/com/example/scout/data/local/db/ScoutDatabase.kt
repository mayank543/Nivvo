package com.example.scout.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [WishlistItemEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ScoutDatabase : RoomDatabase() {

    abstract fun wishlistDao(): WishlistDao

    companion object {
        const val DATABASE_NAME = "scout.db"

        fun create(context: Context): ScoutDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ScoutDatabase::class.java,
                DATABASE_NAME
            ).build()
    }
}
