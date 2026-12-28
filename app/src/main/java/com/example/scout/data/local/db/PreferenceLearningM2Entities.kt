package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.scout.domain.learning.ItemEmbedding
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.learning.SharedItemIntent
import com.example.scout.domain.learning.SharedItemKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Entity(
    tableName = "shared_items",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["created_at_epoch_millis"])
    ]
)
data class SharedItemEntity(
    @PrimaryKey
    val id: String,
    val fingerprint: String,
    val kind: SharedItemKind,
    @ColumnInfo(name = "raw_url")
    val rawUrl: String?,
    @ColumnInfo(name = "local_image_path")
    val localImagePath: String?,
    @ColumnInfo(name = "user_note")
    val userNote: String,
    val intent: SharedItemIntent,
    @ColumnInfo(name = "extracted_tags")
    val extractedTags: List<String>,
    @ColumnInfo(name = "needs_context")
    val needsContext: Boolean,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long
)

fun SharedItemEntity.toDomain(): SharedItem = SharedItem(
    id = id,
    fingerprint = fingerprint,
    kind = kind,
    rawUrl = rawUrl,
    localImagePath = localImagePath,
    userNote = userNote,
    intent = intent,
    extractedTags = extractedTags,
    needsContext = needsContext,
    createdAtEpochMillis = createdAtEpochMillis
)

fun SharedItem.toEntity(): SharedItemEntity = SharedItemEntity(
    id = id,
    fingerprint = fingerprint,
    kind = kind,
    rawUrl = rawUrl,
    localImagePath = localImagePath,
    userNote = userNote,
    intent = intent,
    extractedTags = extractedTags,
    needsContext = needsContext,
    createdAtEpochMillis = createdAtEpochMillis
)

@Entity(
    tableName = "item_embeddings",
    primaryKeys = ["fingerprint", "model_signature"]
)
data class ItemEmbeddingEntity(
    val fingerprint: String,
    @ColumnInfo(name = "model_signature")
    val modelSignature: String,
    val dimension: Int,
    @ColumnInfo(name = "vector_blob", typeAffinity = ColumnInfo.BLOB)
    val vectorBlob: ByteArray,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ItemEmbeddingEntity) return false
        return fingerprint == other.fingerprint &&
            modelSignature == other.modelSignature &&
            dimension == other.dimension &&
            vectorBlob.contentEquals(other.vectorBlob)
    }

    override fun hashCode(): Int {
        var result = fingerprint.hashCode()
        result = 31 * result + modelSignature.hashCode()
        result = 31 * result + dimension
        result = 31 * result + vectorBlob.contentHashCode()
        return result
    }
}

fun ItemEmbeddingEntity.toDomain(): ItemEmbedding = ItemEmbedding(
    fingerprint = fingerprint,
    modelSignature = modelSignature,
    dimension = dimension,
    vector = bytesToFloats(vectorBlob),
    updatedAtEpochMillis = updatedAtEpochMillis
)

fun ItemEmbedding.toEntity(): ItemEmbeddingEntity = ItemEmbeddingEntity(
    fingerprint = fingerprint,
    modelSignature = modelSignature,
    dimension = dimension,
    vectorBlob = floatsToBytes(vector),
    updatedAtEpochMillis = updatedAtEpochMillis
)

@Entity(
    tableName = "preference_model_state",
    indices = [
        Index(value = ["kind", "is_active"])
    ]
)
data class PreferenceModelStateEntity(
    @PrimaryKey
    val id: String,
    val kind: ModelKind,
    @ColumnInfo(name = "weights_json")
    val weightsJson: String,
    @ColumnInfo(name = "validation_score")
    val validationScore: Double,
    @ColumnInfo(name = "sample_count")
    val sampleCount: Int,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long
)

fun PreferenceModelStateEntity.toDomain(): PreferenceModelState = PreferenceModelState(
    id = id,
    kind = kind,
    weightsJson = weightsJson,
    validationScore = validationScore,
    sampleCount = sampleCount,
    isActive = isActive,
    createdAtEpochMillis = createdAtEpochMillis
)

fun PreferenceModelState.toEntity(): PreferenceModelStateEntity = PreferenceModelStateEntity(
    id = id,
    kind = kind,
    weightsJson = weightsJson,
    validationScore = validationScore,
    sampleCount = sampleCount,
    isActive = isActive,
    createdAtEpochMillis = createdAtEpochMillis
)

private fun floatsToBytes(floats: FloatArray): ByteArray {
    val buffer = ByteBuffer.allocate(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    floats.forEach(buffer::putFloat)
    return buffer.array()
}

private fun bytesToFloats(bytes: ByteArray): FloatArray {
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val count = bytes.size / 4
    return FloatArray(count) { buffer.getFloat() }
}
