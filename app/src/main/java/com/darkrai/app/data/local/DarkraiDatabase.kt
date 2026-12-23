package com.darkrai.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VideoJobEntity::class,
        SocialAccountEntity::class,
        LogoPresetEntity::class,
        AnalyticsSnapshotEntity::class,
        ChatMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DarkraiDatabase : RoomDatabase() {
    abstract fun dao(): DarkraiDao

    companion object {
        @Volatile
        private var instance: DarkraiDatabase? = null

        fun getInstance(context: Context): DarkraiDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DarkraiDatabase::class.java,
                    "darkrai.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
    }
}
