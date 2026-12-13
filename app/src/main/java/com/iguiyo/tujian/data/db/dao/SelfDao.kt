package com.iguiyo.tujian.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.iguiyo.tujian.data.db.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SelfDao {

    // ===== 健身 =====
    @Query("SELECT * FROM self_fitness_log WHERE date >= :start AND date <= :end ORDER BY date DESC")
    fun fitnessBetween(start: Long, end: Long): Flow<List<FitnessLog>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFitness(log: FitnessLog): Long
    @Delete suspend fun deleteFitness(log: FitnessLog)

    // ===== 饮食 =====
    @Query("SELECT * FROM self_diet_log WHERE date = :date ORDER BY meal ASC")
    fun dietOfDay(date: Long): Flow<List<DietLog>>
    @Query("SELECT * FROM self_diet_log WHERE date >= :start AND date <= :end")
    fun dietBetween(start: Long, end: Long): Flow<List<DietLog>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiet(log: DietLog): Long
    @Delete suspend fun deleteDiet(log: DietLog)
    @Query("SELECT * FROM self_diet_food ORDER BY id ASC")
    fun allDietFoods(): Flow<List<DietFood>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDietFood(f: DietFood): Long
    @Delete suspend fun deleteDietFood(f: DietFood)

    // ===== 开发项目 =====
    @Query("SELECT * FROM self_dev_project ORDER BY status ASC, createdAt DESC")
    fun devProjects(): Flow<List<DevProject>>
    // 项目是 task/progress 的父表（外键 CASCADE）。这里必须用 @Upsert（UPDATE 优先），
    // 不能用 @Insert(REPLACE)：REPLACE 会先删除旧行再插入，导致子表被级联清空。
    @Upsert
    suspend fun upsertDevProject(p: DevProject): Long
    @Delete suspend fun deleteDevProject(p: DevProject)
    @Query("SELECT * FROM self_dev_task WHERE projectId = :pid ORDER BY done ASC, priority ASC, createdAt ASC")
    fun devTasksOf(pid: Long): Flow<List<DevTask>>
    @Query("SELECT * FROM self_dev_task ORDER BY done ASC, priority ASC, createdAt ASC")
    fun devTasksAll(): Flow<List<DevTask>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevTask(t: DevTask): Long
    @Delete suspend fun deleteDevTask(t: DevTask)
    @Query("SELECT * FROM self_dev_progress WHERE projectId = :pid ORDER BY date DESC, createdAt DESC")
    fun devProgressOf(pid: Long): Flow<List<DevProgress>>
    @Query("SELECT * FROM self_dev_progress ORDER BY date DESC, createdAt DESC")
    fun devProgressAll(): Flow<List<DevProgress>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevProgress(p: DevProgress): Long
    @Delete suspend fun deleteDevProgress(p: DevProgress)

    // ===== 自媒体 =====
    @Query("SELECT * FROM self_media_idea ORDER BY status ASC, createdAt DESC")
    fun mediaIdeas(): Flow<List<MediaIdea>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaIdea(i: MediaIdea): Long
    @Delete suspend fun deleteMediaIdea(i: MediaIdea)
    @Query("SELECT * FROM self_media_video ORDER BY publishDate DESC")
    fun mediaVideos(): Flow<List<MediaVideo>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaVideo(v: MediaVideo): Long
    @Delete suspend fun deleteMediaVideo(v: MediaVideo)
    @Query("SELECT * FROM self_media_income ORDER BY date DESC")
    fun mediaIncomes(): Flow<List<MediaIncome>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaIncome(i: MediaIncome): Long
    @Delete suspend fun deleteMediaIncome(i: MediaIncome)

    // ===== 咨询 =====
    @Query("SELECT * FROM self_consult_client ORDER BY createdAt DESC")
    fun consultClients(): Flow<List<ConsultClient>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConsultClient(c: ConsultClient): Long
    @Delete suspend fun deleteConsultClient(c: ConsultClient)
    @Query("SELECT * FROM self_consult_project WHERE clientName = :clientName ORDER BY createdAt DESC")
    fun consultProjectsOf(clientName: String): Flow<List<ConsultProject>>
    @Query("SELECT * FROM self_consult_project ORDER BY status ASC, createdAt DESC")
    fun consultProjectsAll(): Flow<List<ConsultProject>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConsultProject(p: ConsultProject): Long
    @Delete suspend fun deleteConsultProject(p: ConsultProject)
    @Query("SELECT * FROM self_consult_income ORDER BY date DESC")
    fun consultIncomes(): Flow<List<ConsultIncome>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConsultIncome(i: ConsultIncome): Long
    @Delete suspend fun deleteConsultIncome(i: ConsultIncome)

    // ===== 游戏 =====
    @Query("SELECT * FROM self_game ORDER BY createdAt DESC")
    fun games(): Flow<List<GameItem>>
    @Query("SELECT * FROM self_game")
    suspend fun gamesWithoutFlow(): List<GameItem>
    @Query("SELECT * FROM self_game WHERE name = :name LIMIT 1")
    suspend fun gameByName(name: String): GameItem?
    @Query("SELECT * FROM self_game_record WHERE gameId = :gid AND date = :date LIMIT 1")
    suspend fun gameRecordOf(gid: Long, date: Long): GameRecord?
    // 同上：游戏是游玩记录的父表，编辑游戏不能把记录级联删掉
    @Upsert
    suspend fun upsertGame(g: GameItem): Long
    @Delete suspend fun deleteGame(g: GameItem)
    @Query("SELECT * FROM self_game_record WHERE gameId = :gid ORDER BY date DESC")
    fun gameRecordsOf(gid: Long): Flow<List<GameRecord>>
    @Query("SELECT * FROM self_game_record WHERE date >= :start AND date <= :end ORDER BY date DESC")
    fun gameRecordsBetween(start: Long, end: Long): Flow<List<GameRecord>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameRecord(r: GameRecord): Long
    @Delete suspend fun deleteGameRecord(r: GameRecord)
}
