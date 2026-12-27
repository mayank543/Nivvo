package com.example.scout.data.ingestion

import com.example.scout.domain.model.MonitoredApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DiagnosticStatus {
    CAPTURED,
    DUPLICATE,
    IGNORED
}

/**
 * Privacy-safe diagnostic entry showing whether Scout's NotificationListenerService
 * received a notification and what decision it made. Never stores personal chat text.
 */
data class NotificationDiagnosticEvent(
    val id: Long,
    val appLabel: String,
    val packageName: String,
    val status: DiagnosticStatus,
    val reason: String,
    val timestampEpochMillis: Long
)

data class NotificationDiagnosticsState(
    val isListenerConnected: Boolean = false,
    val totalSeen: Int = 0,
    val totalCaptured: Int = 0,
    val recentEvents: List<NotificationDiagnosticEvent> = emptyList()
)

class NotificationDiagnostics(
    private val maxEvents: Int = 15,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val _state = MutableStateFlow(NotificationDiagnosticsState())
    val state: StateFlow<NotificationDiagnosticsState> = _state.asStateFlow()

    @Volatile
    private var nextId: Long = 1L

    fun setListenerConnected(connected: Boolean) {
        _state.update { it.copy(isListenerConnected = connected) }
    }

    fun record(
        packageName: String,
        status: DiagnosticStatus,
        reason: String
    ) {
        val event = NotificationDiagnosticEvent(
            id = nextId++,
            appLabel = MonitoredApp.displayNameFor(packageName),
            packageName = packageName,
            status = status,
            reason = reason,
            timestampEpochMillis = clock()
        )
        _state.update { current ->
            current.copy(
                totalSeen = current.totalSeen + 1,
                totalCaptured = current.totalCaptured + if (status == DiagnosticStatus.CAPTURED) 1 else 0,
                recentEvents = (listOf(event) + current.recentEvents).take(maxEvents)
            )
        }
    }

    fun clear() {
        _state.update { current ->
            NotificationDiagnosticsState(isListenerConnected = current.isListenerConnected)
        }
    }
}
