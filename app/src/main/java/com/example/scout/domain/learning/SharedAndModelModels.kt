package com.example.scout.domain.learning

enum class SharedItemKind {
    LINK,
    TEXT,
    IMAGE
}

enum class SharedItemIntent(val label: String) {
    LIKE_STYLE("Like this style"),
    WANT_SIMILAR("Want something like this"),
    SAVE_AS_DEAL("Save as deal"),
    NOT_MY_STYLE("Not my style")
}

/**
 * Content shared into Scout via the Android share sheet (Instagram link, text, or screenshot).
 * Never scrapes third-party sites; when a link carries no content, `needsContext` is true
 * so the UI asks the user for a brief optional note or screenshot.
 */
data class SharedItem(
    val id: String,
    val fingerprint: String,
    val kind: SharedItemKind,
    val rawUrl: String? = null,
    val localImagePath: String? = null,
    val userNote: String = "",
    val intent: SharedItemIntent = SharedItemIntent.LIKE_STYLE,
    val extractedTags: List<String> = emptyList(),
    val needsContext: Boolean = false,
    val createdAtEpochMillis: Long
)

data class ItemEmbedding(
    val fingerprint: String,
    val modelSignature: String,
    val dimension: Int,
    val vector: FloatArray,
    val updatedAtEpochMillis: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ItemEmbedding) return false
        return fingerprint == other.fingerprint &&
            modelSignature == other.modelSignature &&
            dimension == other.dimension &&
            vector.contentEquals(other.vector)
    }

    override fun hashCode(): Int {
        var result = fingerprint.hashCode()
        result = 31 * result + modelSignature.hashCode()
        result = 31 * result + dimension
        result = 31 * result + vector.contentHashCode()
        return result
    }
}

enum class ModelKind {
    RULES,
    CLASSIFIER
}

/**
 * Persisted weights-only snapshot for the local preference model (never executable code).
 */
data class PreferenceModelState(
    val id: String,
    val kind: ModelKind,
    val weightsJson: String,
    val validationScore: Double,
    val sampleCount: Int,
    val isActive: Boolean,
    val createdAtEpochMillis: Long
)
