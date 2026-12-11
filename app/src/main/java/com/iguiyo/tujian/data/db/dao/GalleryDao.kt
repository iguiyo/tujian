package com.iguiyo.tujian.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.iguiyo.tujian.data.db.entity.Category
import com.iguiyo.tujian.data.db.entity.CategoryRecord
import com.iguiyo.tujian.data.db.entity.TemplateField
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM category WHERE id = :id")
    fun observeById(id: Long): Flow<Category?>

    @Query("SELECT * FROM category WHERE id = :id")
    suspend fun getById(id: Long): Category?

    @Query("SELECT * FROM category ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<Category>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM category")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(item: Category): Long

    @Update
    suspend fun update(item: Category)

    @Delete
    suspend fun delete(item: Category)

    @Query("DELETE FROM category")
    suspend fun clear()
}

@Dao
interface TemplateFieldDao {
    @Query("SELECT * FROM template_field WHERE categoryId = :categoryId ORDER BY sortOrder ASC, id ASC")
    fun observeByCategory(categoryId: Long): Flow<List<TemplateField>>

    @Query("SELECT * FROM template_field WHERE categoryId = :categoryId ORDER BY sortOrder ASC, id ASC")
    suspend fun getByCategory(categoryId: Long): List<TemplateField>

    @Query("SELECT * FROM template_field ORDER BY categoryId ASC, sortOrder ASC")
    suspend fun getAllOnce(): List<TemplateField>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM template_field WHERE categoryId = :categoryId")
    suspend fun maxSortOrder(categoryId: Long): Int

    @Insert
    suspend fun insert(item: TemplateField): Long

    @Update
    suspend fun update(item: TemplateField)

    @Delete
    suspend fun delete(item: TemplateField)

    @Query("DELETE FROM template_field WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query("DELETE FROM template_field")
    suspend fun clear()
}

@Dao
interface CategoryRecordDao {
    @Query("SELECT * FROM category_record WHERE categoryId = :categoryId ORDER BY recordDate DESC, id DESC")
    fun observeByCategory(categoryId: Long): Flow<List<CategoryRecord>>

    @Query("SELECT * FROM category_record WHERE categoryId = :categoryId AND recordDate BETWEEN :from AND :to ORDER BY recordDate ASC")
    suspend fun getBetween(categoryId: Long, from: Long, to: Long): List<CategoryRecord>

    @Query("SELECT * FROM category_record WHERE id = :id")
    suspend fun getById(id: Long): CategoryRecord?

    @Query("SELECT * FROM category_record ORDER BY recordDate ASC")
    suspend fun getAllOnce(): List<CategoryRecord>

    @Query("SELECT * FROM category_record ORDER BY recordDate ASC")
    fun observeAll(): Flow<List<CategoryRecord>>

    @Insert
    suspend fun insert(item: CategoryRecord): Long

    @Update
    suspend fun update(item: CategoryRecord)

    @Delete
    suspend fun delete(item: CategoryRecord)

    @Query("DELETE FROM category_record WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query("DELETE FROM category_record")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM category_record")
    suspend fun count(): Int
}
