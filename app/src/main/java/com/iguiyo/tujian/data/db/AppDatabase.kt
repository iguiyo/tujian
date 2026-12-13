package com.iguiyo.tujian.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.iguiyo.tujian.data.db.dao.AiDao
import com.iguiyo.tujian.data.db.dao.CategoryDao
import com.iguiyo.tujian.data.db.dao.CategoryRecordDao
import com.iguiyo.tujian.data.db.dao.ModelDao
import com.iguiyo.tujian.data.db.dao.PlanCheckInDao
import com.iguiyo.tujian.data.db.dao.PlanDao
import com.iguiyo.tujian.data.db.dao.SelfDao
import com.iguiyo.tujian.data.db.dao.SettingsDao
import com.iguiyo.tujian.data.db.dao.TemplateFieldDao
import com.iguiyo.tujian.data.db.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
        AppSettings::class,
        // self 专属模块
        FitnessLog::class,
        DietLog::class,
        DietFood::class,
        DevProject::class,
        DevTask::class,
        DevProgress::class,
        MediaIdea::class,
        MediaVideo::class,
        MediaIncome::class,
        ConsultClient::class,
        ConsultProject::class,
        ConsultIncome::class,
        GameItem::class,
        GameRecord::class
    ],
    version = 14,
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
    abstract fun selfDao(): SelfDao

    companion object {
        const val NAME = "tujian.db"

        @Volatile
        private var instance: AppDatabase? = null

        private val PRESET_GAMES = listOf(
            "三角洲行动" to "🎯",
            "永劫无间" to "⚔️",
            "王者荣耀" to "👑",
            "第五人格" to "🎭",
            "燕云十六声" to "🏯"
        )

        private val seedCallback = object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // ★ DB 真正打开后 seed 预置游戏（只在还没有同名时才插）
                instance?.let { dbInstance ->
                    CoroutineScope(Dispatchers.IO).launch {
                        val dao = dbInstance.selfDao()
                        try {
                            val existing = dao.gamesWithoutFlow()
                            val existingNames = existing.map { it.name }.toSet()
                            PRESET_GAMES.filter { it.first !in existingNames }.forEach { (name, emoji) ->
                                dao.upsertGame(GameItem(name = name, emoji = emoji))
                            }
                        } catch (_: Exception) { /* ignore */ }
                    }
                }
            }
        }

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

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_fitness_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    type TEXT NOT NULL,
                    part TEXT NOT NULL,
                    action TEXT NOT NULL,
                    sets INTEGER NOT NULL,
                    reps TEXT NOT NULL,
                    durationMin INTEGER NOT NULL,
                    distanceKm REAL NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_diet_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    meal TEXT NOT NULL,
                    foodName TEXT NOT NULL,
                    amount TEXT NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_diet_food (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    emoji TEXT NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_dev_project (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    status TEXT NOT NULL,
                    desc TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_dev_task (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    projectId INTEGER NOT NULL,
                    content TEXT NOT NULL,
                    priority TEXT NOT NULL,
                    done INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL,
                    FOREIGN KEY (projectId) REFERENCES self_dev_project(id) ON DELETE CASCADE)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_dev_task_projectId ON self_dev_task(projectId)")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_dev_progress (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    projectId INTEGER NOT NULL,
                    date INTEGER NOT NULL,
                    content TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    FOREIGN KEY (projectId) REFERENCES self_dev_project(id) ON DELETE CASCADE)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_dev_progress_projectId ON self_dev_progress(projectId)")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_media_idea (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    title TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    genre TEXT NOT NULL,
                    status TEXT NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_media_video (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    title TEXT NOT NULL,
                    platform TEXT NOT NULL,
                    publishDate INTEGER NOT NULL,
                    views INTEGER NOT NULL,
                    likes INTEGER NOT NULL,
                    collects INTEGER NOT NULL,
                    comments INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_media_income (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    platform TEXT NOT NULL,
                    item TEXT NOT NULL,
                    amount REAL NOT NULL,
                    received INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_consult_client (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    industry TEXT NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_consult_project (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    clientId INTEGER NOT NULL,
                    name TEXT NOT NULL,
                    amount REAL NOT NULL,
                    status TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    FOREIGN KEY (clientId) REFERENCES self_consult_client(id) ON DELETE CASCADE)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_consult_project_clientId ON self_consult_project(clientId)")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_consult_income (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL,
                    client TEXT NOT NULL,
                    project TEXT NOT NULL,
                    amount REAL NOT NULL,
                    received INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_game (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    emoji TEXT NOT NULL,
                    createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS self_game_record (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    gameId INTEGER NOT NULL,
                    date INTEGER NOT NULL,
                    durationMin INTEGER NOT NULL,
                    note TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    FOREIGN KEY (gameId) REFERENCES self_game(id) ON DELETE CASCADE)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_game_record_gameId ON self_game_record(gameId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_game_record_date ON self_game_record(date)")
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM self_game WHERE id NOT IN (SELECT MIN(id) FROM self_game GROUP BY name)")
                db.execSQL("DELETE FROM self_consult_client WHERE id NOT IN (SELECT MIN(id) FROM self_consult_client GROUP BY name)")
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE self_consult_project RENAME TO _consult_project_old")
                db.execSQL("""
                    CREATE TABLE self_consult_project (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        clientName TEXT NOT NULL,
                        name TEXT NOT NULL,
                        amount REAL NOT NULL,
                        status TEXT NOT NULL,
                        createdAt INTEGER NOT NULL)
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS index_self_consult_project_clientName ON self_consult_project(clientName)")
                db.execSQL("""
                    INSERT INTO self_consult_project (id, clientName, name, amount, status, createdAt)
                    SELECT op.id, COALESCE(c.name, '') as clientName, op.name, op.amount, op.status, op.createdAt
                    FROM _consult_project_old op
                    LEFT JOIN self_consult_client c ON op.clientId = c.id
                """)
                db.execSQL("DROP TABLE _consult_project_old")
            }
        }

        private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // ★ 迁移旧的激进参数 → 保守防发散
                // 本地参数
                db.execSQL("UPDATE app_settings SET local_context_size = 1024 WHERE local_context_size > 1024")
                db.execSQL("UPDATE app_settings SET local_temperature = 0.5 WHERE local_temperature > 0.5")
                db.execSQL("UPDATE app_settings SET local_top_p = 0.85 WHERE local_top_p > 0.85")
                db.execSQL("UPDATE app_settings SET local_top_k = 20 WHERE local_top_k > 20")
                db.execSQL("UPDATE app_settings SET local_max_tokens = 256 WHERE local_max_tokens > 256")
                // 云端参数
                db.execSQL("UPDATE cloud_ai_config SET temperature = 0.5 WHERE temperature > 0.5")
                db.execSQL("UPDATE cloud_ai_config SET top_p = 0.85 WHERE top_p > 0.85")
                db.execSQL("UPDATE cloud_ai_config SET max_tokens = 512 WHERE max_tokens > 512")
            }
        }

        private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 移除云端 AI：删除配置表，并把历史云端会话切换为本地会话
                db.execSQL("DROP TABLE IF EXISTS cloud_ai_config")
                db.execSQL("UPDATE ai_session SET mode = 'LOCAL' WHERE mode = 'CLOUD'")
            }
        }

        private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 新增性能模式开关，默认关闭（保留用户已有设置不丢失）
                db.execSQL("ALTER TABLE app_settings ADD COLUMN performanceMode INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 视觉开关：关闭时保留 mmprojPath，重新打开不用再选文件
                db.execSQL("ALTER TABLE local_model ADD COLUMN visionEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // self 各模块记录支持图片/视频附件（私有目录相对路径）
                listOf(
                    "self_fitness_log",
                    "self_diet_log",
                    "self_dev_project",
                    "self_dev_progress",
                    "self_media_idea",
                    "self_media_video",
                    "self_consult_client",
                    "self_consult_project",
                    "self_game_record"
                ).forEach { table ->
                    db.execSQL("ALTER TABLE $table ADD COLUMN imagePath TEXT")
                    db.execSQL("ALTER TABLE $table ADD COLUMN videoPath TEXT")
                }
            }
        }

        private val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 咨询项目支持备注
                db.execSQL("ALTER TABLE self_consult_project ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 今日计划支持「仅今天」：0 表示每天重复，非 0 表示只在该日期出现
                db.execSQL("ALTER TABLE plan_goal ADD COLUMN planDate INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // 数值型计划支持自定义快速打卡步长，默认每次 +1
                db.execSQL("ALTER TABLE plan_goal ADD COLUMN stepValue REAL NOT NULL DEFAULT 1")
            }
        }

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val builder = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        NAME
                    )
                        .addMigrations(
                            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4,
                            MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                            MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                            MIGRATION_13_14
                        )
                        .addCallback(seedCallback)
                    // 只在调试包允许清库兜底；正式包缺迁移宁可报错，也不静默清空用户数据
                    if (com.iguiyo.tujian.BuildConfig.DEBUG) {
                        builder.fallbackToDestructiveMigration()
                    }
                    builder.build().also { instance = it }
                }
            }
        }

        fun close() {
            instance?.close()
            instance = null
        }
    }
}
