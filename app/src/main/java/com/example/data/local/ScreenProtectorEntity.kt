package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "screen_protectors")
data class ScreenProtectorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val code: String,
    val title: String,
    val protectorType: String,
    val imagePath: String?,
    val shelfLocation: String,
    val stockQuantity: Int,
    val lowStockThreshold: Int = 3,
    val notes: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "compatible_phones",
    foreignKeys = [
        ForeignKey(
            entity = ScreenProtectorEntity::class,
            parentColumns = ["id"],
            childColumns = ["protectorId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index(value = ["protectorId"]),
        Index(value = ["normalizedName"]),
    ],
)
data class CompatiblePhoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val protectorId: Long,
    val modelName: String,
    val normalizedName: String,
    val brand: String,
)

data class ProtectorWithPhones(
    @Embedded val protector: ScreenProtectorEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "protectorId",
    )
    val phones: List<CompatiblePhoneEntity>,
) {
    val type: ProtectorType
        get() = ProtectorType.fromKey(protector.protectorType)

    val isLowStock: Boolean
        get() = protector.stockQuantity in 1..protector.lowStockThreshold

    val isOutOfStock: Boolean
        get() = protector.stockQuantity <= 0

    val displayName: String
        get() = protector.title.ifBlank { protector.code }
}
