package com.example.scout.ui.intelligence

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.scout.R
import com.example.scout.ui.components.EmptyStateView
import com.example.scout.ui.theme.ScoutTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriceIntelligenceScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.intelligence_title)) }
            )
        }
    ) { innerPadding ->
        EmptyStateView(
            iconRes = R.drawable.ic_nav_intelligence,
            title = stringResource(R.string.intelligence_empty_title),
            message = stringResource(R.string.intelligence_empty_message),
            modifier = Modifier.padding(innerPadding)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PriceIntelligenceScreenPreview() {
    ScoutTheme(dynamicColor = false) {
        PriceIntelligenceScreen()
    }
}
