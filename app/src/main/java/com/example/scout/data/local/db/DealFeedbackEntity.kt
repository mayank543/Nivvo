package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import com.example.scout.domain.model.DealFeedback
import com.example.scout.domain.model.DealFeedbackStatus

@Entity(
    tableName = "deal_feedback",
    foreignKeys = [
        ForeignKey(
            entity = RawDealEntity::class,
            parentColumns = ["id"],
            childColumns = ["deal_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class DealFeedbackEntity(
    @PrimaryKey
    @ColumnInfo(name = "deal_id")
    val dealId: String,
    val status: DealFeedbackStatus,
    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
)

fun DealFeedbackEntity.toDomain(): DealFeedback = DealFeedback(
    dealId = dealId,
    status = status,
    updatedAtEpochMillis = updatedAtEpochMillis
)
