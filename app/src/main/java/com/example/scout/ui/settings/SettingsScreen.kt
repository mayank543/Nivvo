package com.example.scout.ui.settings

import android.Manifest
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.data.ingestion.DiagnosticStatus
import com.example.scout.data.ingestion.NotificationAccessHelper
import com.example.scout.data.ingestion.NotificationDiagnostics
import com.example.scout.data.ingestion.NotificationDiagnosticsState
import com.example.scout.data.work.PreferenceMaintenanceWorker
import com.example.scout.domain.dedup.DealFingerprinter
import com.example.scout.domain.learning.EvaluationReport
import com.example.scout.domain.learning.LlmUsageDaily
import com.example.scout.domain.learning.PreferenceEvaluationCalculator
import com.example.scout.domain.learning.PreferenceEvent
import com.example.scout.domain.learning.PreferenceModelState
import com.example.scout.domain.learning.PreferenceProfile
import com.example.scout.domain.learning.SharedItem
import com.example.scout.domain.model.AlertThreshold
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.ui.theme.ScoutTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    diagnostics: NotificationDiagnostics,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferenceEvents by viewModel.preferenceEvents.collectAsStateWithLifecycle()
    val learnedProfile by viewModel.learnedProfile.collectAsStateWithLifecycle()
    val sharedItems by viewModel.sharedItems.collectAsStateWithLifecycle()
    val activeModelState by viewModel.activeModelState.collectAsStateWithLifecycle()
    val todayLlmUsage by viewModel.todayLlmUsage.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val evaluationReport by viewModel.evaluationReport.collectAsStateWithLifecycle()
    val evalWindowDays by viewModel.evalWindowDays.collectAsStateWithLifecycle()
    val diagnosticsState by diagnostics.state.collectAsStateWithLifecycle()
    var listenerAccessGranted by remember {
        mutableStateOf(NotificationAccessHelper.isAccessGranted(context))
    }
    var postNotificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotificationsAllowed = granted
        if (granted) {
            viewModel.setAlertsEnabled(true)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = NotificationAccessHelper.isAccessGranted(context)
        listenerAccessGranted = granted
        postNotificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (granted && !diagnosticsState.isListenerConnected) {
            NotificationAccessHelper.requestRebind(context)
        }
    }

    SettingsScreen(
        preferences = uiState,
        notificationAccessGranted = listenerAccessGranted,
        postNotificationsAllowed = postNotificationsAllowed,
        diagnosticsState = diagnosticsState,
        onOpenNotificationSettings = {
            NotificationAccessHelper.openNotificationListenerSettings(context)
        },
        onOpenAppInfo = {
            NotificationAccessHelper.openAppInfoSettings(context)
        },
        onReconnectListener = {
            NotificationAccessHelper.requestRebind(context)
        },
        onToggleNotificationIngestion = viewModel::setNotificationIngestionEnabled,
        onToggleAlerts = { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postNotificationsAllowed) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setAlertsEnabled(enabled)
            }
        },
        onSelectAlertThreshold = viewModel::setAlertThreshold,
        onToggleHideWomensAndKids = viewModel::setHideWomensAndKids,
        onToggleHideUnrelated = viewModel::setHideUnrelatedCategories,
        onToggleApp = viewModel::setPackageMonitored,
        onClearDiagnostics = diagnostics::clear,
        preferenceEvents = preferenceEvents,
        learnedProfile = learnedProfile,
        sharedItems = sharedItems,
        activeModelState = activeModelState,
        onTogglePreferenceLearning = { enabled ->
            viewModel.setPreferenceLearningEnabled(enabled)
            if (enabled) {
                PreferenceMaintenanceWorker.schedulePeriodic(context)
            }
        },
        onRebuildPreferencesNow = {
            PreferenceMaintenanceWorker.enqueueNow(context)
        },
        onHideLearnedKey = viewModel::hideLearnedKey,
        onOverrideLearnedWeight = viewModel::overrideLearnedWeight,
        onDeleteSharedItem = viewModel::deleteSharedItem,
        onDeletePreferenceEvent = viewModel::deletePreferenceEvent,
        onClearPreferenceEvents = viewModel::clearPreferenceEvents,
        todayLlmUsage = todayLlmUsage,
        hasApiKey = hasApiKey,
        onToggleLlmFallback = viewModel::setLlmFallbackEnabled,
        onToggleLlmCloud = viewModel::setLlmCloudEnabled,
        onSaveGeminiModel = viewModel::setGeminiModelName,
        onSelectLlmDailyCap = viewModel::setLlmDailyCap,
        onSaveApiKey = viewModel::saveApiKey,
        onClearApiKey = viewModel::clearApiKey,
        onClearLlmCache = viewModel::clearLlmCache,
        evaluationReport = evaluationReport,
        evalWindowDays = evalWindowDays,
        onSelectEvalWindow = viewModel::setEvalWindowDays,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    notificationAccessGranted: Boolean,
    postNotificationsAllowed: Boolean,
    diagnosticsState: NotificationDiagnosticsState,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onReconnectListener: () -> Unit,
    onToggleNotificationIngestion: (Boolean) -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onSelectAlertThreshold: (AlertThreshold) -> Unit,
    onToggleHideWomensAndKids: (Boolean) -> Unit,
    onToggleHideUnrelated: (Boolean) -> Unit,
    onToggleApp: (packageName: String, monitored: Boolean) -> Unit,
    onClearDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
    preferenceEvents: List<PreferenceEvent> = emptyList(),
    learnedProfile: PreferenceProfile = PreferenceProfile(),
    sharedItems: List<SharedItem> = emptyList(),
    activeModelState: PreferenceModelState? = null,
    todayLlmUsage: LlmUsageDaily = LlmUsageDaily(""),
    hasApiKey: Boolean = false,
    evaluationReport: EvaluationReport = EvaluationReport(),
    evalWindowDays: Int? = 30,
    onTogglePreferenceLearning: (Boolean) -> Unit = {},
    onRebuildPreferencesNow: () -> Unit = {},
    onHideLearnedKey: (String) -> Unit = {},
    onOverrideLearnedWeight: (String, Double?) -> Unit = { _, _ -> },
    onDeleteSharedItem: (String) -> Unit = {},
    onDeletePreferenceEvent: (String) -> Unit = {},
    onClearPreferenceEvents: () -> Unit = {},
    onToggleLlmFallback: (Boolean) -> Unit = {},
    onToggleLlmCloud: (Boolean) -> Unit = {},
    onSaveGeminiModel: (String) -> Unit = {},
    onSelectLlmDailyCap: (Int) -> Unit = {},
    onSaveApiKey: (String) -> Unit = {},
    onClearApiKey: () -> Unit = {},
    onClearLlmCache: () -> Unit = {},
    onSelectEvalWindow: (Int?) -> Unit = {}
) {
    var showEventLogSheet by remember { mutableStateOf(false) }
    var showLearnedSheet by remember { mutableStateOf(false) }
    var showLlmSheet by remember { mutableStateOf(false) }
    var showEvalSheet by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                SectionHeader(text = stringResource(R.string.settings_sources_section))
                ListenerSetupAndDiagnosticsCard(
                    notificationAccessGranted = notificationAccessGranted,
                    captureToggleEnabled = preferences.notificationIngestionEnabled,
                    state = diagnosticsState,
                    onEnableAccess = onOpenNotificationSettings,
                    onOpenAppInfo = onOpenAppInfo,
                    onReconnect = onReconnectListener,
                    onClear = onClearDiagnostics,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_capture_toggle_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_capture_toggle_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.notificationIngestionEnabled,
                            onCheckedChange = onToggleNotificationIngestion
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                SectionHeader(text = stringResource(R.string.settings_alerts_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_send_alerts_title)) },
                    supportingContent = {
                        Text(
                            text = stringResource(
                                if (postNotificationsAllowed) R.string.settings_send_alerts_subtitle
                                else R.string.settings_send_alerts_permission_note
                            )
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = preferences.alertsEnabled,
                            onCheckedChange = onToggleAlerts
                        )
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    FilterChip(
                        selected = preferences.alertThreshold == AlertThreshold.BUY_NOW_ONLY,
                        onClick = { onSelectAlertThreshold(AlertThreshold.BUY_NOW_ONLY) },
                        label = { Text(stringResource(R.string.settings_threshold_buy_now)) }
                    )
                    FilterChip(
                        selected = preferences.alertThreshold == AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING,
                        onClick = { onSelectAlertThreshold(AlertThreshold.BUY_NOW_AND_WORTH_CONSIDERING) },
                        label = { Text(stringResource(R.string.settings_threshold_worth_considering)) }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                SectionHeader(text = stringResource(R.string.settings_retailers_title))
            }
            MonitoredApp.entries.forEach { app ->
                item(key = app.packageName) {
                    val isMonitored = app.packageName in preferences.monitoredPackages
                    ListItem(
                        headlineContent = { Text(text = app.displayName) },
                        supportingContent = { Text(text = app.packageName) },
                        trailingContent = {
                            Switch(
                                checked = isMonitored,
                                onCheckedChange = { checked ->
                                    onToggleApp(app.packageName, checked)
                                }
                            )
                        }
                    )
                }
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_preferences_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_hide_womens_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_hide_womens_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.hideWomensAndKids,
                            onCheckedChange = onToggleHideWomensAndKids
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_hide_appliances_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_hide_appliances_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.hideUnrelatedCategories,
                            onCheckedChange = onToggleHideUnrelated
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_currency_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_currency_value)) }
                )
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_learning_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_learning_toggle_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_learning_toggle_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.preferenceLearningEnabled,
                            onCheckedChange = onTogglePreferenceLearning
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_learning_profile_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_learning_profile_subtitle)) },
                    trailingContent = {
                        TextButton(onClick = { showLearnedSheet = true }) {
                            Text(text = stringResource(R.string.home_show_details))
                        }
                    }
                )
                ListItem(
                    headlineContent = {
                        Text(text = stringResource(R.string.settings_learning_log_title, preferenceEvents.size))
                    },
                    supportingContent = { Text(text = stringResource(R.string.settings_learning_log_subtitle)) },
                    trailingContent = {
                        TextButton(onClick = { showEventLogSheet = true }) {
                            Text(text = stringResource(R.string.home_show_details))
                        }
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_llm_toggle_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_llm_toggle_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = preferences.llmFallbackEnabled,
                            onCheckedChange = onToggleLlmFallback
                        )
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_llm_row_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_llm_row_subtitle)) },
                    trailingContent = {
                        TextButton(onClick = { showLlmSheet = true }) {
                            Text(text = stringResource(R.string.home_show_details))
                        }
                    }
                )
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_eval_row_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_eval_row_subtitle)) },
                    trailingContent = {
                        TextButton(onClick = { showEvalSheet = true }) {
                            Text(text = stringResource(R.string.home_show_details))
                        }
                    }
                )
            }
            item {
                SectionHeader(text = stringResource(R.string.settings_data_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_storage_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_storage_subtitle)) }
                )
            }
        }
    }

    if (showEvalSheet) {
        EvaluationSheet(
            report = evaluationReport,
            selectedWindowDays = evalWindowDays,
            onSelectWindow = onSelectEvalWindow,
            onDismiss = { showEvalSheet = false }
        )
    }

    if (showLlmSheet) {
        LlmSettingsSheet(
            preferences = preferences,
            usage = todayLlmUsage,
            hasApiKey = hasApiKey,
            onToggleCloud = onToggleLlmCloud,
            onSaveModel = onSaveGeminiModel,
            onSelectDailyCap = onSelectLlmDailyCap,
            onSaveApiKey = onSaveApiKey,
            onClearApiKey = onClearApiKey,
            onClearCache = onClearLlmCache,
            onRunNow = onRebuildPreferencesNow,
            onDismiss = { showLlmSheet = false }
        )
    }

    if (showLearnedSheet) {
        LearnedPreferencesSheet(
            profile = learnedProfile,
            sharedItems = sharedItems,
            activeModelState = activeModelState,
            onRebuildNow = onRebuildPreferencesNow,
            onHideKey = onHideLearnedKey,
            onOverrideWeight = onOverrideLearnedWeight,
            onDeleteSharedItem = onDeleteSharedItem,
            onDismiss = { showLearnedSheet = false }
        )
    }

    if (showEventLogSheet) {
        PreferenceEventLogSheet(
            events = preferenceEvents,
            onDeleteEvent = onDeletePreferenceEvent,
            onClearAll = onClearPreferenceEvents,
            onDismiss = { showEventLogSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EvaluationSheet(
    report: EvaluationReport,
    selectedWindowDays: Int?,
    onSelectWindow: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_eval_row_title),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedWindowDays == 7,
                    onClick = { onSelectWindow(7) },
                    label = { Text(stringResource(R.string.settings_eval_window_7d)) }
                )
                FilterChip(
                    selected = selectedWindowDays == 30,
                    onClick = { onSelectWindow(30) },
                    label = { Text(stringResource(R.string.settings_eval_window_30d)) }
                )
                FilterChip(
                    selected = selectedWindowDays == null,
                    onClick = { onSelectWindow(null) },
                    label = { Text(stringResource(R.string.settings_eval_window_all)) }
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_eval_top10_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (report.positiveInteractionsCount == 0) {
                        Text(
                            text = stringResource(R.string.settings_eval_collecting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_eval_learned_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = PreferenceEvaluationCalculator.formatPercent(report.learnedTop10Share),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${report.learnedTop10Count}/${report.positiveInteractionsCount} deals",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.settings_eval_baseline_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = PreferenceEvaluationCalculator.formatPercent(report.baselineTop10Share),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (report.baselineComparedCount > 0) {
                                        "${report.baselineTop10Count}/${report.baselineComparedCount} deals"
                                    } else {
                                        "No baseline yet"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        report.top10DeltaPoints?.let { delta ->
                            val deltaLabel = when {
                                delta > 0 -> "+$delta pts vs baseline"
                                delta < 0 -> "$delta pts vs baseline"
                                else -> "0 pts vs baseline"
                            }
                            Text(
                                text = deltaLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (delta >= 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_eval_llm_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    val callsPer100Label = report.llmCallsPer100Deals?.let {
                        String.format(Locale.US, "%.1f", it)
                    } ?: "—"
                    Text(
                        text = stringResource(R.string.settings_eval_calls_per_100, callsPer100Label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_eval_cache_hit_rate,
                            PreferenceEvaluationCalculator.formatPercent(report.cacheHitRate)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_eval_llm_breakdown,
                            report.totalNanoCalls,
                            report.totalCloudCalls,
                            report.totalCacheHits,
                            report.totalFailedCalls,
                            report.totalLlmLabels
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_eval_model_battery_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (report.modelAccuracyPercent == null) {
                            stringResource(R.string.settings_learning_model_none)
                        } else {
                            stringResource(
                                R.string.settings_learning_model_active,
                                report.modelAccuracyPercent,
                                report.modelSampleCount
                            )
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = report.batteryProfileLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_eval_battery_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LlmSettingsSheet(
    preferences: UserPreferences,
    usage: LlmUsageDaily,
    hasApiKey: Boolean,
    onToggleCloud: (Boolean) -> Unit,
    onSaveModel: (String) -> Unit,
    onSelectDailyCap: (Int) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onClearCache: () -> Unit,
    onRunNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var modelInput by remember(preferences.geminiModelName) {
        mutableStateOf(preferences.geminiModelName)
    }
    var keyInput by remember { mutableStateOf("") }
    var runQueued by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_llm_row_title),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.settings_llm_usage_summary,
                            usage.cloudCalls,
                            preferences.llmDailyCap,
                            usage.nanoCalls,
                            usage.cacheHits
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRunNow()
                                runQueued = true
                            }
                        ) {
                            Text(stringResource(R.string.settings_llm_run_now))
                        }
                        if (runQueued) {
                            Text(
                                text = stringResource(R.string.settings_llm_run_queued),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_llm_cloud_title)) },
                supportingContent = { Text(stringResource(R.string.settings_llm_cloud_subtitle)) },
                trailingContent = {
                    Switch(
                        checked = preferences.llmCloudEnabled,
                        onCheckedChange = onToggleCloud
                    )
                }
            )

            Text(
                text = stringResource(R.string.settings_llm_cap_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 50).forEach { cap ->
                    FilterChip(
                        selected = preferences.llmDailyCap == cap,
                        onClick = { onSelectDailyCap(cap) },
                        label = { Text("$cap / day") }
                    )
                }
            }

            OutlinedTextField(
                value = modelInput,
                onValueChange = { modelInput = it },
                label = { Text(stringResource(R.string.settings_llm_model_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onSaveModel(modelInput) }) {
                    Text(stringResource(R.string.settings_llm_save_model))
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(
                    if (hasApiKey) R.string.settings_llm_key_saved
                    else R.string.settings_llm_key_missing
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasApiKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text(stringResource(R.string.settings_llm_key_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSaveApiKey(keyInput)
                        keyInput = ""
                    },
                    enabled = keyInput.isNotBlank()
                ) {
                    Text(stringResource(R.string.settings_llm_key_save))
                }
                if (hasApiKey) {
                    OutlinedButton(onClick = onClearApiKey) {
                        Text(stringResource(R.string.settings_llm_key_clear))
                    }
                }
            }

            HorizontalDivider()

            TextButton(onClick = onClearCache) {
                Text(stringResource(R.string.settings_llm_clear_cache))
            }

            Text(
                text = stringResource(R.string.settings_llm_nano_terms),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnedPreferencesSheet(
    profile: PreferenceProfile,
    sharedItems: List<SharedItem>,
    activeModelState: PreferenceModelState?,
    onRebuildNow: () -> Unit,
    onHideKey: (String) -> Unit,
    onOverrideWeight: (String, Double?) -> Unit,
    onDeleteSharedItem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rebuildQueued by remember { mutableStateOf(false) }

    val weightGroups = remember(profile) {
        listOf(
            "Brands" to ("brand:" to profile.brandWeights),
            "Categories" to ("category:" to profile.categoryWeights),
            "Price bands" to ("priceBand:" to profile.priceBandWeights),
            "Discount bands" to ("discountBand:" to profile.discountBandWeights),
            "Genders" to ("gender:" to profile.genderWeights),
            "Retailers" to ("retailer:" to profile.retailerWeights)
        ).filter { it.second.second.isNotEmpty() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_learning_profile_title),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (activeModelState == null) {
                            stringResource(R.string.settings_learning_model_none)
                        } else {
                            stringResource(
                                R.string.settings_learning_model_active,
                                (activeModelState.validationScore * 100.0).roundToInt(),
                                activeModelState.sampleCount
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRebuildNow()
                                rebuildQueued = true
                            }
                        ) {
                            Text(stringResource(R.string.settings_learning_rebuild))
                        }
                        if (rebuildQueued) {
                            Text(
                                text = stringResource(R.string.settings_learning_rebuild_started),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (weightGroups.isEmpty()) {
                    item(key = "no_weights") {
                        Text(
                            text = stringResource(R.string.settings_learning_no_weights),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                } else {
                    weightGroups.forEach { (title, prefixAndMap) ->
                        val (prefix, map) = prefixAndMap
                        item(key = "header_$prefix") {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        val sortedEntries = map.entries.sortedByDescending { abs(it.value) }
                        items(
                            items = sortedEntries,
                            key = { "$prefix${it.key}" }
                        ) { (label, weight) ->
                            val prefixedKey = "$prefix$label"
                            val displayScore = ((weight * 100).roundToInt()).let {
                                if (it > 0) "+$it%" else "$it%"
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = displayScore,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (weight >= 0) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            }
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            val rawNext = ((weight * 2.0) - 0.5).coerceIn(-2.0, 2.0)
                                            onOverrideWeight(prefixedKey, rawNext)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("−", fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            val rawNext = ((weight * 2.0) + 0.5).coerceIn(-2.0, 2.0)
                                            onOverrideWeight(prefixedKey, rawNext)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("+", fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(
                                        onClick = { onHideKey(prefixedKey) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete_outline),
                                            contentDescription = stringResource(R.string.action_delete),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "shared_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_learning_shared_section, sharedItems.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (sharedItems.isNotEmpty()) {
                    items(items = sharedItems, key = { "shared_${it.id}" }) { shared ->
                        val previewBitmap = remember(shared.localImagePath) {
                            shared.localImagePath?.let { path ->
                                runCatching {
                                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                    BitmapFactory.decodeFile(path, opts)
                                }.getOrNull()
                            }
                        }
                        val host = remember(shared.rawUrl) {
                            DealFingerprinter.displayHost(shared.rawUrl)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.share_sheet_image_desc),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = shared.intent.label + (host?.let { " · $it" }.orEmpty()),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val secondary = when {
                                        shared.userNote.isNotBlank() -> shared.userNote
                                        shared.needsContext -> stringResource(R.string.share_sheet_needs_context)
                                        shared.rawUrl != null -> shared.rawUrl
                                        else -> stringResource(R.string.share_sheet_screenshot_label)
                                    }
                                    Text(
                                        text = secondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSharedItem(shared.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete_outline),
                                        contentDescription = stringResource(R.string.action_delete),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreferenceEventLogSheet(
    events: List<PreferenceEvent>,
    onDeleteEvent: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_learning_log_title, events.size),
                    style = MaterialTheme.typography.titleMedium
                )
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text(stringResource(R.string.settings_learning_clear_all))
                    }
                }
            }
            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_learning_log_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(items = events, key = { it.id }) { event ->
                        val time = remember(event.createdAtEpochMillis) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                .format(Date(event.createdAtEpochMillis))
                        }
                        val rankText = event.rankAtEvent?.let { " · #$it" }.orEmpty()
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${event.eventType.name} (${event.signalStrength.name.lowercase()} · ${event.intentScope.name.lowercase()})$rankText",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$time · ${event.metadataJson}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteEvent(event.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete_outline),
                                        contentDescription = stringResource(R.string.action_delete),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListenerSetupAndDiagnosticsCard(
    notificationAccessGranted: Boolean,
    captureToggleEnabled: Boolean,
    state: NotificationDiagnosticsState,
    onEnableAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onReconnect: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                !notificationAccessGranted -> {
                    Text(
                        text = stringResource(R.string.listener_setup_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.listener_setup_step_1),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.listener_setup_step_2),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onEnableAccess) {
                            Text(stringResource(R.string.listener_enable_button))
                        }
                        OutlinedButton(onClick = onOpenAppInfo) {
                            Text(stringResource(R.string.listener_app_info_button))
                        }
                    }
                }
                !state.isListenerConnected -> {
                    Text(
                        text = stringResource(R.string.listener_reconnect_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.listener_reconnect_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onReconnect) {
                            Text(stringResource(R.string.listener_reconnect_button))
                        }
                        TextButton(onClick = onEnableAccess) {
                            Text(stringResource(R.string.listener_review_access_button))
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = stringResource(R.string.diagnostics_connected),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.diagnostics_counters,
                                    state.totalSeen,
                                    state.totalCaptured
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.recentEvents.isNotEmpty()) {
                            TextButton(onClick = onClear) {
                                Text(stringResource(R.string.diagnostics_clear))
                            }
                        }
                    }

                    if (!captureToggleEnabled) {
                        Text(
                            text = stringResource(R.string.listener_capture_off_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (state.recentEvents.isEmpty()) {
                        Text(
                            text = stringResource(R.string.diagnostics_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.recentEvents.take(5).forEach { event ->
                            val timeLabel = remember(event.timestampEpochMillis) {
                                DateFormat.getTimeInstance(DateFormat.SHORT)
                                    .format(Date(event.timestampEpochMillis))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${event.appLabel} • $timeLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = event.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = when (event.status) {
                                        DiagnosticStatus.CAPTURED -> stringResource(R.string.diagnostics_status_captured)
                                        DiagnosticStatus.DUPLICATE -> stringResource(R.string.diagnostics_status_duplicate)
                                        DiagnosticStatus.IGNORED -> stringResource(R.string.diagnostics_status_ignored)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (event.status == DiagnosticStatus.CAPTURED) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenSetupNeededPreview() {
    ScoutTheme(dynamicColor = false) {
        SettingsScreen(
            preferences = UserPreferences(),
            notificationAccessGranted = false,
            postNotificationsAllowed = false,
            diagnosticsState = NotificationDiagnosticsState(),
            onOpenNotificationSettings = {},
            onOpenAppInfo = {},
            onReconnectListener = {},
            onToggleNotificationIngestion = {},
            onToggleAlerts = {},
            onSelectAlertThreshold = {},
            onToggleHideWomensAndKids = {},
            onToggleHideUnrelated = {},
            onToggleApp = { _, _ -> },
            onClearDiagnostics = {}
        )
    }
}
