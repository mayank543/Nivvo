package com.example.scout.data.local.db

import androidx.room.TypeConverter
import com.example.scout.domain.learning.IntentScope
import com.example.scout.domain.learning.LlmProvider
import com.example.scout.domain.learning.ModelKind
import com.example.scout.domain.learning.PreferenceEventType
import com.example.scout.domain.learning.SharedItemIntent
import com.example.scout.domain.learning.SharedItemKind
import com.example.scout.domain.learning.SignalStrength
import com.example.scout.domain.model.DealFeedbackStatus
import com.example.scout.domain.model.DealSource
import com.example.scout.domain.model.ExtractionConfidence
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.WishlistPriority

class RoomConverters {

    @TypeConverter
    fun encodeStringList(values: List<String>): String = StringListCodec.encode(values)

    @TypeConverter
    fun decodeStringList(encoded: String): List<String> = StringListCodec.decode(encoded)

    @TypeConverter
    fun encodePriority(priority: WishlistPriority): String = priority.name

    @TypeConverter
    fun decodePriority(name: String): WishlistPriority =
        WishlistPriority.entries.firstOrNull { it.name == name } ?: WishlistPriority.MEDIUM

    @TypeConverter
    fun encodeDealSource(source: DealSource): String = source.name

    @TypeConverter
    fun decodeDealSource(name: String): DealSource =
        DealSource.entries.firstOrNull { it.name == name } ?: DealSource.MANUAL

    @TypeConverter
    fun encodeExtractionSource(source: ExtractionSource): String = source.name

    @TypeConverter
    fun decodeExtractionSource(name: String): ExtractionSource =
        ExtractionSource.entries.firstOrNull { it.name == name } ?: ExtractionSource.TEXT_HEURISTIC

    @TypeConverter
    fun encodeExtractionConfidence(confidence: ExtractionConfidence): String = confidence.name

    @TypeConverter
    fun decodeExtractionConfidence(name: String): ExtractionConfidence =
        ExtractionConfidence.entries.firstOrNull { it.name == name } ?: ExtractionConfidence.LOW

    @TypeConverter
    fun encodeFeedbackStatus(status: DealFeedbackStatus): String = status.name

    @TypeConverter
    fun decodeFeedbackStatus(name: String): DealFeedbackStatus =
        DealFeedbackStatus.entries.firstOrNull { it.name == name } ?: DealFeedbackStatus.SAVED

    @TypeConverter
    fun encodePreferenceEventType(type: PreferenceEventType): String = type.name

    @TypeConverter
    fun decodePreferenceEventType(name: String): PreferenceEventType =
        PreferenceEventType.entries.firstOrNull { it.name == name } ?: PreferenceEventType.OPEN

    @TypeConverter
    fun encodeSignalStrength(strength: SignalStrength): String = strength.name

    @TypeConverter
    fun decodeSignalStrength(name: String): SignalStrength =
        SignalStrength.entries.firstOrNull { it.name == name } ?: SignalStrength.WEAK

    @TypeConverter
    fun encodeIntentScope(scope: IntentScope): String = scope.name

    @TypeConverter
    fun decodeIntentScope(name: String): IntentScope =
        IntentScope.entries.firstOrNull { it.name == name } ?: IntentScope.TASTE

    @TypeConverter
    fun encodeSharedItemKind(kind: SharedItemKind): String = kind.name

    @TypeConverter
    fun decodeSharedItemKind(name: String): SharedItemKind =
        SharedItemKind.entries.firstOrNull { it.name == name } ?: SharedItemKind.TEXT

    @TypeConverter
    fun encodeSharedItemIntent(intent: SharedItemIntent): String = intent.name

    @TypeConverter
    fun decodeSharedItemIntent(name: String): SharedItemIntent =
        SharedItemIntent.entries.firstOrNull { it.name == name } ?: SharedItemIntent.LIKE_STYLE

    @TypeConverter
    fun encodeModelKind(kind: ModelKind): String = kind.name

    @TypeConverter
    fun decodeModelKind(name: String): ModelKind =
        ModelKind.entries.firstOrNull { it.name == name } ?: ModelKind.RULES

    @TypeConverter
    fun encodeLlmProvider(provider: LlmProvider): String = provider.name

    @TypeConverter
    fun decodeLlmProvider(name: String): LlmProvider =
        LlmProvider.entries.firstOrNull { it.name == name } ?: LlmProvider.NANO
}
