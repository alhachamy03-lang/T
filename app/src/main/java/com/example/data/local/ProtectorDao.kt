package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProtectorDao {

    @Transaction
    @Query("SELECT * FROM screen_protectors ORDER BY updatedAt DESC")
    fun observeAllWithPhones(): Flow<List<ProtectorWithPhones>>

    @Transaction
    @Query("SELECT * FROM screen_protectors WHERE id = :id")
    fun observeById(id: Long): Flow<ProtectorWithPhones?>

    @Transaction
    @Query("SELECT * FROM screen_protectors WHERE id = :id")
    suspend fun getById(id: Long): ProtectorWithPhones?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProtector(protector: ScreenProtectorEntity): Long

    @Update
    suspend fun updateProtector(protector: ScreenProtectorEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhones(phones: List<CompatiblePhoneEntity>)

    @Query("DELETE FROM compatible_phones WHERE protectorId = :protectorId")
    suspend fun deletePhonesForProtector(protectorId: Long)

    @Query("UPDATE screen_protectors SET stockQuantity = :quantity, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStockQuantity(id: Long, quantity: Int, updatedAt: Long)

    @Query("DELETE FROM screen_protectors WHERE id = :id")
    suspend fun deleteProtectorById(id: Long)

    @Transaction
    suspend fun saveProtectorWithPhones(
        protector: ScreenProtectorEntity,
        modelNames: List<String>,
    ): Long {
        val now = System.currentTimeMillis()
        val protectorId = if (protector.id == 0L) {
            insertProtector(protector.copy(createdAt = now, updatedAt = now))
        } else {
            updateProtector(protector.copy(updatedAt = now))
            deletePhonesForProtector(protector.id)
            protector.id
        }

        val uniquePhones = modelNames
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
            .distinctBy { normalizeSearchText(it) }
            .map { name ->
                CompatiblePhoneEntity(
                    protectorId = protectorId,
                    modelName = name,
                    normalizedName = normalizeSearchText(name),
                    brand = inferBrand(name),
                )
            }

        if (uniquePhones.isNotEmpty()) {
            insertPhones(uniquePhones)
        }
        return protectorId
    }
}
