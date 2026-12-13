package com.iguiyo.tujian.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.iguiyo.tujian.data.db.entity.PlanCheckIn
import com.iguiyo.tujian.data.db.entity.PlanGoal
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM plan_goal WHERE archived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<PlanGoal>>

    @Query("SELECT * FROM plan_goal WHERE archived = 1 ORDER BY updatedAt DESC")
    fun observeArchived(): Flow<List<PlanGoal>>

    @Query("SELECT * FROM plan_goal ORDER BY archived ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<PlanGoal>>

    @Query("SELECT * FROM plan_goal WHERE id = :id")
    fun observeById(id: Long): Flow<PlanGoal?>

    @Query("SELECT * FROM plan_goal WHERE id = :id")
    suspend fun getById(id: Long): PlanGoal?

    @Query("SELECT * FROM plan_goal ORDER BY archived ASC, sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<PlanGoal>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM plan_goal")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(item: PlanGoal): Long

    @Update
    suspend fun update(item: PlanGoal)

    @Delete
    suspend fun delete(item: PlanGoal)

    @Query("UPDATE plan_goal SET archived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("DELETE FROM plan_goal")
    suspend fun clear()
}

@Dao
interface PlanCheckInDao {
    @Query("SELECT * FROM plan_check_in WHERE planId = :planId ORDER BY checkDate DESC, id DESC")
    fun observeByPlan(planId: Long): Flow<List<PlanCheckIn>>

    @Query("SELECT * FROM plan_check_in WHERE planId = :planId AND checkDate = :date")
    suspend fun getByPlanAndDate(planId: Long, date: Long): List<PlanCheckIn>

    @Query("SELECT * FROM plan_check_in WHERE planId = :planId AND checkDate BETWEEN :from AND :to ORDER BY checkDate ASC")
    suspend fun getBetween(planId: Long, from: Long, to: Long): List<PlanCheckIn>

    @Query("SELECT * FROM plan_check_in WHERE planId = :planId ORDER BY checkDate ASC")
    suspend fun getAllByPlan(planId: Long): List<PlanCheckIn>

    @Query("SELECT * FROM plan_check_in ORDER BY checkDate ASC")
    suspend fun getAllOnce(): List<PlanCheckIn>

    @Query("SELECT * FROM plan_check_in ORDER BY checkDate DESC")
    fun observeAll(): Flow<List<PlanCheckIn>>

    @Query("SELECT * FROM plan_check_in WHERE checkDate BETWEEN :from AND :to")
    fun observeBetween(from: Long, to: Long): Flow<List<PlanCheckIn>>

    @Insert
    suspend fun insert(item: PlanCheckIn): Long

    @Update
    suspend fun update(item: PlanCheckIn)

    @Delete
    suspend fun delete(item: PlanCheckIn)

    @Query("DELETE FROM plan_check_in WHERE planId = :planId")
    suspend fun deleteByPlan(planId: Long)

    @Query("DELETE FROM plan_check_in")
    suspend fun clear()
}
