package com.example.scout.ui.intelligence

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scout.R
import com.example.scout.domain.model.ExtractionSource
import com.example.scout.domain.model.PriceObservation
import com.example.scout.domain.model.PriceSummary
import com.example.scout.domain.model.PriceTrend
import com.example.scout.domain.pricing.PriceAnalyzer
import com.example.scout.ui.components.EmptyStateView
import com.example.scout.ui.theme.ScoutTheme
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun PriceIntelligenceRoute(
    viewModel: PriceIntelligenceViewModel,
    modifier: Modifier = Modifier
) {
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    PriceIntelligenceScreen(
        summaries = summaries,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriceIntelligenceScreen(
    summaries: List<PriceSummary>,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.intelligence_title)) }
            )
        }
    ) { innerPadding ->
        if (summaries.isEmpty()) {
            EmptyStateView(
                iconRes = R.drawable.ic_nav_intelligence,
                title = stringResource(R.string.intelligence_empty_title),
                message = stringResource(R.string.intelligence_empty_message),
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = summaries,
                    key = { it.productKey }
                ) { summary ->
                    PriceSummaryCard(summary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PriceSummaryCard(summary: PriceSummary) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = summary.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!summary.retailer.isNullOrBlank()) {
                Text(
                    text = summary.retailer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = formatInr(summary.latestPriceInr),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                summary.diffFromAveragePercent?.let { diff ->
                    val label = when {
                        diff < 0 -> "${-diff}% below avg"
                        diff > 0 -> "$diff% above avg"
                        else -> "At observed avg"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (diff < 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TrendChip(summary.trend)
                if (summary.isLowestObserved) {
                    BadgeChip(
                        text = stringResource(
                            R.string.intelligence_lowest_observed,
                            summary.observationCount
                        ),
                        isHighlighted = true
                    )
                } else if (summary.observationCount < PriceAnalyzer.MIN_OBSERVATIONS_FOR_LOWEST_BADGE) {
                    BadgeChip(
                        text = stringResource(
                            R.string.intelligence_early_history,
                            summary.observationCount
                        ),
                        isHighlighted = false
                    )
                }
            }

            if (summary.highestObservedInr > summary.lowestObservedInr) {
                Spacer(modifier = Modifier.height(12.dp))
                PriceRangeBar(
                    min = summary.lowestObservedInr,
                    max = summary.highestObservedInr,
                    current = summary.latestPriceInr
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatColumn("Min", formatInr(summary.lowestObservedInr))
                StatColumn("Avg", formatInr(summary.averageObservedInr))
                StatColumn("Max", formatInr(summary.highestObservedInr))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text(
                text = stringResource(R.string.intelligence_recent_observations),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            summary.observations.take(5).forEach { obs ->
                val dateText = remember(obs.observedAtEpochMillis) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(obs.observedAtEpochMillis))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatInr(obs.sellingPriceInr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceRangeBar(
    min: Double,
    max: Double,
    current: Double
) {
    val fraction = ((current - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Box(
            modifier = Modifier
                .offset(x = (maxWidth - 12.dp) * fraction)
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TrendChip(trend: PriceTrend) {
    val (labelRes, highlighted) = when (trend) {
        PriceTrend.DROPPING -> R.string.trend_dropping to true
        PriceTrend.RISING -> R.string.trend_rising to false
        PriceTrend.STABLE -> R.string.trend_stable to false
        PriceTrend.INSUFFICIENT_DATA -> R.string.trend_collecting to false
    }
    BadgeChip(text = stringResource(labelRes), isHighlighted = highlighted)
}

@Composable
private fun BadgeChip(text: String, isHighlighted: Boolean) {
    Surface(
        color = if (isHighlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (isHighlighted) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun formatInr(amount: Double): String {
    val rounded = amount.roundToInt()
    return if (amount == rounded.toDouble()) "₹$rounded" else "₹%.2f".format(amount)
}

@Preview(showBackground = true)
@Composable
private fun PriceIntelligencePopulatedPreview() {
    val obs = listOf(
        PriceObservation("1", "url:dec", "d1", "Nike Dri-FIT Running Shorts", "Decathlon India", null, 899.0, 1795.0, ExtractionSource.JSON_LD, 3_000_000L),
        PriceObservation("2", "url:dec", "d1", "Nike Dri-FIT Running Shorts", "Decathlon India", null, 1199.0, 1795.0, ExtractionSource.JSON_LD, 2_000_000L),
        PriceObservation("3", "url:dec", "d1", "Nike Dri-FIT Running Shorts", "Decathlon India", null, 1399.0, 1795.0, ExtractionSource.JSON_LD, 1_000_000L)
    )
    ScoutTheme(dynamicColor = false) {
        PriceIntelligenceScreen(summaries = PriceAnalyzer.summarize(obs))
    }
}
