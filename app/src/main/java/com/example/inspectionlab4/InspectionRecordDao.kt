package com.example.inspectionlab4

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface InspectionRecordDao {
    @Insert
    suspend fun insert(record: InspectionRecord): Long

    @Query("SELECT * FROM inspection_records WHERE id = :id")
    fun observeById(id: Long): Flow<InspectionRecord?>

    @Query("SELECT DISTINCT taskId FROM inspection_records")
    fun observeRecordedTaskIds(): Flow<List<String>>

    @Query("SELECT * FROM inspection_records ORDER BY recordedAt DESC, id DESC")
    fun observeAll(): Flow<List<InspectionRecord>>
}

