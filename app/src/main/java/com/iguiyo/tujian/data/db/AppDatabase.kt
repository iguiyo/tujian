package com.iguiyo.tujian.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.iguiyo.tujian.data.db.dao.AiDao
import com.iguiyo.tujian.data.db.dao.CategoryDao
import com.iguiyo.tujian.data.db.dao.CategoryRecordDao
import com.iguiyo.tujian.data.db.dao.ModelDao
import com.iguiyo.tujian.data.db.dao.PlanCheckInDao
import com.iguiyo.tujian.data.db.dao.PlanDao
import com.iguiyo.tujian.data.db.dao.SettingsDao
import com.iguiyo.tujian.data.db.dao.TemplateFieldDao
import com.iguiyo.tujian.data.db.entity.AiMessage
import com.iguiyo.tujian.data.db.entity.AiSession
import com.iguiyo.tujian.data.db.entity.AppSettings
import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.CloudAiConfig
import com.iguiyo.tujian.data.db.entity.LocalModelInfo
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import com.iguiyo.tujian.data.db.entity.TemplateField

@Database(
    entities = [
        Category::class,
        TemplateField::class,
        CategoryRecord::class,
        PlanGoal::class,
        PlanCheckIn::class,
        AiSession::class,
        AiMessage::class,
        LocalModelInfo::class,
        CloudAiConfig::class,
        AppSettings::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun categoryDao(): CategoryDao
    abstract fun templateFieldDao(): TemplateFieldDao
    abstract fun categoryRecordDao(): CategoryRecordDao
    abstract fun planDao(): PlanDao
    abstract fun planCheckInDao(): PlanCheckInDao
    abstract fun aiDao(): AiDao
    abstract fun modelDao(): ModelDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        const val NAME = "tujian.db"

        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_check_in ADD COLUMN videoPath TEXT")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_goal ADD COLUMN selfModule TEXT DEFAULT 'plan'")
            }
        }

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }

        fun close() {
            instance?.close()
            instance = null
        }
    }
}
