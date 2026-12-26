package com.example.data.repository

import android.net.Uri
import com.example.data.local.ProtectorDao
import com.example.data.local.ProtectorWithPhones
import com.example.data.local.ScreenProtectorEntity
import com.example.data.photo.PhotoStorageManager
import kotlinx.coroutines.flow.Flow

class ProtectorRepository(
    private val dao: ProtectorDao,
    private val photoStorage: PhotoStorageManager,
) {
    val allProtectors: Flow<List<ProtectorWithPhones>> = dao.observeAllWithPhones()

    fun observeById(id: Long): Flow<ProtectorWithPhones?> = dao.observeById(id)

    suspend fun getById(id: Long): ProtectorWithPhones? = dao.getById(id)

    fun createCameraCaptureUri(): Uri = photoStorage.createTempCameraUri()

    suspend fun savePhotoFromUri(uri: Uri): Result<String> = photoStorage.savePhotoFromUri(uri)

    suspend fun deletePhotoFile(path: String?) = photoStorage.deletePhoto(path)

    suspend fun saveProtector(
        protector: ScreenProtectorEntity,
        modelNames: List<String>,
        previousImagePath: String? = null,
    ): Long {
        val savedId = dao.saveProtectorWithPhones(protector, modelNames)
        if (!previousImagePath.isNullOrBlank() && previousImagePath != protector.imagePath) {
            photoStorage.deletePhoto(previousImagePath)
        }
        return savedId
    }

    suspend fun updateStock(id: Long, newQuantity: Int) {
        val clamped = newQuantity.coerceAtLeast(0)
        dao.updateStockQuantity(
            id = id,
            quantity = clamped,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deleteProtector(item: ProtectorWithPhones) {
        dao.deleteProtectorById(item.protector.id)
        photoStorage.deletePhoto(item.protector.imagePath)
    }
}
