package com.example.scout.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.domain.model.MonitoredApp
import com.example.scout.domain.model.UserPreferences
import com.example.scout.ui.theme.ScoutTheme

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SettingsScreen(
        preferences = uiState,
        onToggleApp = viewModel::setPackageMonitored,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    onToggleApp: (packageName: String, monitored: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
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
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_notifications_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_notifications_subtitle)) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                SectionHeader(text = stringResource(R.string.settings_alerts_section))
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.settings_currency_title)) },
                    supportingContent = { Text(text = stringResource(R.string.settings_currency_value)) }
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
private fun SettingsScreenPreview() {
    ScoutTheme(dynamicColor = false) {
        SettingsScreen(
            preferences = UserPreferences(),
            onToggleApp = { _, _ -> }
        )
    }
}
