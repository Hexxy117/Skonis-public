package com.heksas.skonis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Date
import java.util.Locale

@Composable
private fun reviewLocale(): Locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

@Composable
fun formattedPrice(cents: Long): String {
    val locale = reviewLocale()
    return remember(cents, locale) {
        NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance("EUR") }
            .format(BigDecimal.valueOf(cents, 2))
    }
}

@Composable
fun DishPrice(cents: Long?) {
    cents?.let { Text(stringResource(R.string.price_recorded, formattedPrice(it))) }
}

@Composable
fun PersonalAverage(ratings: List<Int?>, label: Int) {
    val average = personalAverage(ratings) ?: return
    val value = String.format(reviewLocale(), "%.1f", average.value)
    Text(stringResource(label, value, average.count))
}

@Composable
fun RestaurantRatingSummary(visits: List<VisitUi>) {
    val points = restaurantRatingHistory(visits)
    val locale = reviewLocale()
    var showValues by rememberSaveable { mutableStateOf(false) }
    val dateFormat = remember(locale) { DateFormat.getDateInstance(DateFormat.SHORT, locale) }
    BistroPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.rating_history_title), style = MaterialTheme.typography.titleMedium)
            PersonalAverage(visits.filter { it.conflictOf == null }.map { it.rating }, R.string.average_restaurant)
            if (points.isEmpty()) {
                Text(stringResource(R.string.rating_history_empty))
            } else {
                Text(stringResource(R.string.rating_history_hint), style = MaterialTheme.typography.bodySmall)
                val description = stringResource(R.string.a11y_chart_summary, points.size,
                    dateFormat.format(Date(points.first().dateMillis)), dateFormat.format(Date(points.last().dateMillis)),
                    points.minOf { it.rating }, points.maxOf { it.rating })
                val primary = MaterialTheme.colorScheme.primary
                val grid = MaterialTheme.colorScheme.outlineVariant
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.height(120.dp).clearAndSetSemantics {}, verticalArrangement = Arrangement.SpaceBetween) {
                        Text("10", style = MaterialTheme.typography.labelSmall)
                        Text("1", style = MaterialTheme.typography.labelSmall)
                    }
                    Canvas(Modifier.weight(1f).height(120.dp).padding(8.dp)
                        .semantics { contentDescription = description }) {
                        val start = points.first().dateMillis.toDouble()
                        val range = points.last().dateMillis.toDouble() - start
                        fun position(point: RatingPoint): Offset = Offset(
                            if (range == 0.0) size.width / 2f else
                                ((point.dateMillis.toDouble() - start) / range * size.width).toFloat(),
                            size.height * (10 - point.rating) / 9f
                        )
                        listOf(0f, .5f, 1f).forEach { fraction ->
                            drawLine(grid, Offset(0f, size.height * fraction), Offset(size.width, size.height * fraction))
                        }
                        points.zipWithNext().forEach { (a, b) ->
                            drawLine(primary, position(a), position(b), strokeWidth = 2.dp.toPx())
                        }
                        points.forEach { drawCircle(primary, radius = 4.dp.toPx(), center = position(it)) }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(dateFormat.format(Date(points.first().dateMillis)), style = MaterialTheme.typography.labelSmall)
                    if (points.size > 1) Text(dateFormat.format(Date(points.last().dateMillis)), style = MaterialTheme.typography.labelSmall)
                }
                if (points.size == 1) Text(stringResource(R.string.rating_history_one), style = MaterialTheme.typography.bodySmall)
                BistroTextButton(onClick = { showValues = !showValues }) {
                    Text(stringResource(if (showValues) R.string.rating_values_hide else R.string.rating_values_show))
                }
                if (showValues) points.forEach { point ->
                    Text(stringResource(R.string.a11y_chart_point, dateFormat.format(Date(point.dateMillis)), point.rating))
                }
            }
        }
    }
}
