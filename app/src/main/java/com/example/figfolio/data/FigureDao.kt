package com.example.figfolio.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FigureDao {
    @Query("SELECT * FROM figures")
    fun observeAll(): Flow<List<Figure>>

    @Query("SELECT * FROM figures")
    suspend fun getAll(): List<Figure>

    @Query("SELECT * FROM figures WHERE id = :id")
    fun observe(id: Long): Flow<Figure?>

    @Query("SELECT COALESCE(MAX(customOrder), -1) + 1 FROM figures")
    suspend fun nextOrder(): Int

    @Insert
    suspend fun insert(figure: Figure): Long

    @Insert
    suspend fun insertAll(figures: List<Figure>)

    @Update
    suspend fun update(figure: Figure)

    @Update
    suspend fun updateAll(figures: List<Figure>)

    @Delete
    suspend fun delete(figure: Figure)
}
