package com.example.scout.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.scout.domain.learning.IntentScope
import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.learning.SignalStrength

/**
 * Append-only event log for preference learning.
 * Intentionally has NO foreign-key CASCADE from `raw_deals` so learned history survives deal cleanup.
 */
@Entity(
    tableName = "preference_events",
    indices = [
        Index(value = ["fingerprint"]),
        Index(value = ["created_at_epoch_millis"])
    ]
)
data class PreferenceEventEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "item_id")
    val itemId: String,
    val fingerprint: String,
    @ColumnInfo(name = "event_type")
    val eventType: PreferenceEventType,
    @ColumnInfo(name = "signal_strength")
    val signalStrength: SignalStrength,
    @ColumnInfo(name = "intent_scope")
    val intentScope: IntentScope,
    @ColumnInfo(name = "rank_at_event")
    val rankAtEvent: Int?,
    @ColumnInfo(name = "baseline_rank_at_event")
    val baselineRankAtEvent: Int?,
    @ColumnInfo(name = "metadata_json")
    val metadataJson: String,
    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long
)

fun PreferenceEventEntity.toDomain(): PreferenceEvent = PreferenceEvent(
    id = id,
    itemId = itemId,
    fingerprint = fingerprint,
    eventType = eventType,
    signalStrength = signalStrength,
    intentScope = intentScope,
    rankAtEvent = rankAtEvent,
    baselineRankAtEvent = baselineRankAtEvent,
    metadataJson = metadataJson,
    createdAtEpochMillis = createdAtEpochMillis
)

fun PreferenceEvent.toEntity(): PreferenceEventEntity = PreferenceEventEntity(
    id = id,
    itemId = itemId,
    fingerprint = fingerprint,
    eventType = eventType,
    signalStrength = signalStrength,
    intentScope = intentScope,
    rankAtEvent = rankAtEvent,
    baselineRankAtEvent = baselineRankAtEvent,
    metadataJson = metadataJson,
    createdAtEpochMillis = createdAtEpochMillis
)
