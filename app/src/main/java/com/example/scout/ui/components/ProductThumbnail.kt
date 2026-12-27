package com.example.scout.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scout.R
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, dependency-free thumbnail loader with a bounded in-memory LRU cache,
 * downsampling, strict timeouts, and a category-specific icon badge fallback when no image is available.
 */
@Composable
fun ProductThumbnail(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    category: String? = null,
    title: String? = null
) {
    val safeUrl = remember(imageUrl) { imageUrl?.trim()?.takeIf(::isSafeHttpUrl) }
    var bitmap by remember(safeUrl) { mutableStateOf(safeUrl?.let(ThumbnailCache::get)) }

    LaunchedEffect(safeUrl) {
        if (safeUrl != null && bitmap == null) {
            bitmap = loadDownsampledBitmap(safeUrl)
        }
    }

    val shape = RoundedCornerShape(14.dp)
    val fallback = remember(category, title) { resolveFallbackBadge(category, title) }
    val bgColor = if (bitmap == null && fallback.isGeneralOffer) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fgColor = if (bitmap == null && fallback.isGeneralOffer) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(
                BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    painter = painterResource(fallback.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(if (size >= 68.dp) 26.dp else 22.dp),
                    tint = fgColor
                )
                if (size >= 68.dp) {
                    Text(
                        text = fallback.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.2.sp
                        ),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class FallbackBadge(
    @param:DrawableRes val iconRes: Int,
    val label: String,
    val isGeneralOffer: Boolean = false
)

private fun resolveFallbackBadge(category: String?, title: String?): FallbackBadge {
    val cat = category?.lowercase().orEmpty()
    val text = title?.lowercase().orEmpty()

    return when {
        cat == "grooming" || cat == "skincare" || GROOMING_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_cat_grooming, "Grooming")
        cat == "footwear" || FOOTWEAR_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_cat_footwear, "Footwear")
        cat == "topwear" || TOPWEAR_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_cat_topwear, "Topwear")
        cat == "bottomwear" || BOTTOMWEAR_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_cat_bottomwear, "Bottoms")
        cat == "outerwear" || OUTERWEAR_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_checkroom, "Outerwear")
        cat == "accessories" || ACCESSORY_FALLBACK_REGEX.containsMatchIn(text) ->
            FallbackBadge(R.drawable.ic_cat_accessory, "Accessory")
        cat == "apparel" || cat == "activewear" || text.contains("clothing") || text.contains("apparel") ->
            FallbackBadge(R.drawable.ic_checkroom, "Apparel")
        else -> FallbackBadge(R.drawable.ic_cat_offer, "Offer", isGeneralOffer = true)
    }
}

private val GROOMING_FALLBACK_REGEX = Regex(
    """\b(face\s*wash|facewash|cleanser|moisturizer|moisturiser|sunscreen|spf|serum|toner|niacinamide|salicylic|retinol|dermat|skincare|shampoo|conditioner|body\s*wash|shower\s*gel|deodorant|deo|perfume|cologne|beard|trimmer|razor|shaving|lotion|lip\s*balm|acne|dandruff|cerave|cetaphil|minimalist)\b"""
)
private val FOOTWEAR_FALLBACK_REGEX = Regex(
    """\b(shoe|shoes|sneaker|sneakers|loafer|loafers|boot|boots|sandal|sandals|slider|sliders|slipper|slippers|derby|brogue|footwear)\b"""
)
private val TOPWEAR_FALLBACK_REGEX = Regex(
    """\b(t-?shirt|tshirt|tee|polo|shirt|oxford|flannel|kurta|vest)\b"""
)
private val BOTTOMWEAR_FALLBACK_REGEX = Regex(
    """\b(pant|pants|trouser|trousers|chino|chinos|jeans|denim|jogger|joggers|sweatpant|sweatpants|track\s*pant|cargo|short|shorts|lower)\b"""
)
private val OUTERWEAR_FALLBACK_REGEX = Regex(
    """\b(jacket|hoodie|sweatshirt|blazer|coat|suit|sweater|cardigan|windcheater|pullover|overshirt)\b"""
)
private val ACCESSORY_FALLBACK_REGEX = Regex(
    """\b(watch|watches|belt|wallet|backpack|bag|sunglass|sunglasses|cap|hat|tie|cufflink)\b"""
)

private object ThumbnailCache {
    private val cache = object : LruCache<String, Bitmap>(24) {}

    fun get(url: String): Bitmap? = cache.get(url)

    fun put(url: String, bitmap: Bitmap) {
        cache.put(url, bitmap)
    }
}

private suspend fun loadDownsampledBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 5_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Accept", "image/*")
        }
        try {
            if (connection.responseCode !in 200..299) return@withContext null
            val bytes = readBoundedBytes(connection, maxBytes = 1024 * 1024)
            if (bytes.isEmpty()) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val targetPx = 256
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetPx &&
                bounds.outHeight / (sampleSize * 2) >= targetPx
            ) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (decoded != null) {
                ThumbnailCache.put(url, decoded)
            }
            decoded
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

private fun readBoundedBytes(connection: HttpURLConnection, maxBytes: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    connection.inputStream.use { stream ->
        while (total < maxBytes) {
            val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read == -1) break
            output.write(buffer, 0, read)
            total += read
        }
    }
    return output.toByteArray()
}

private fun isSafeHttpUrl(url: String): Boolean = runCatching {
    val uri = URI(url)
    val scheme = uri.scheme?.lowercase()
    (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}.getOrDefault(false)
