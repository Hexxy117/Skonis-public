package com.heksas.skonis.cloud

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.heksas.skonis.*
import com.heksas.skonis.R
import kotlinx.coroutines.CancellationException
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PublicRestaurantScreen(id: String, name: String, api: CloudDiaryApi?, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var summary by remember(id) { mutableStateOf<PublicRestaurant?>(null) }
    var reviews by remember(id) { mutableStateOf(emptyList<CityReview>()) }
    var offset by remember(id) { mutableStateOf(0) }
    var refresh by remember { mutableStateOf(0) }
    var consumedRefresh by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var limited by remember { mutableStateOf(false) }
    var requestGeneration by remember { mutableStateOf(0) }
    var more by remember(id) { mutableStateOf(false) }
    val refreshState = rememberPullToRefreshState()
    val demo = id.startsWith("demo:")
    LaunchedEffect(id, offset, refresh) {
        val generation = ++requestGeneration
        val forceRefresh = refresh != consumedRefresh
        consumedRefresh = refresh
        loading = true
        failed = false
        limited = false
        try {
            if (demo) {
                summary = ExploreDemo.restaurants.firstOrNull { it.id == id }
                reviews = ExploreDemo.reviews(id)
                more = false
                return@LaunchedEffect
            }
            val client = checkNotNull(api)
            if (offset == 0) summary = client.restaurantSummary(id, forceRefresh)
            val page = client.restaurantReviews(id, offset, forceRefresh)
            reviews = if (offset == 0) page else reviews + page
            more = page.size == 30
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) { if (generation == requestGeneration) { failed = true; limited = error is CloudHttpError && error.status == 429 } }
        finally { if (generation == requestGeneration) loading = false }
    }
    Scaffold(topBar = {
        BistroTopBar(title = { Text(stringResource(R.string.explore_reviews_title)) },
            navigationIcon = { BistroTextButton(onClick = onBack) { Text(stringResource(R.string.back)) } },
            actions = {
            IconButton(onClick = { offset = 0; refresh++ }, enabled = !loading) {
                Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.explore_refresh))
            }
            ProfileLanguageAction()
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            BistroPanel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(summary?.name ?: name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        summary?.let { Text(String.format(locale, "%.1f/10", it.average), color = MaterialTheme.colorScheme.primary) }
                    }
                    summary?.let {
                        Text(it.city + " · " + stringResource(R.string.explore_reviewer_count, it.reviewers),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!loading || reviews.isNotEmpty()) Text(stringResource(R.string.explore_review_count, reviews.size.toString() + if (more) "+" else ""),
                        style = MaterialTheme.typography.bodySmall)
                    if (demo) Text(stringResource(R.string.explore_demo_notice), style = MaterialTheme.typography.bodySmall)
                }
            }
            PullToRefreshBox(isRefreshing = loading, state = refreshState,
                onRefresh = { offset = 0; refresh++ }, modifier = Modifier.weight(1f).fillMaxWidth(),
                indicator = { PullToRefreshDefaults.Indicator(modifier = Modifier.align(Alignment.TopCenter), isRefreshing = loading, state = refreshState) }) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (failed) item { Text(stringResource(if (limited) R.string.api_rate_limited else R.string.explore_load_failed)) }
                    if (!loading && !failed && reviews.isEmpty()) item { Text(stringResource(R.string.explore_restaurant_empty)) }
                    items(reviews) { PublicReviewCard(it) }
                    if (!loading && !failed && more) item {
                        BistroOutlinedButton(onClick = { offset = reviews.size }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.explore_more)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PublicRestaurantCard(restaurant: PublicRestaurant, onOpen: () -> Unit) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    BistroPanel(Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(restaurant.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                restaurant.score?.let { Text(String.format(locale, "%.1f/10", it), color = MaterialTheme.colorScheme.primary) }
            }
            Text(restaurant.city + " · " + stringResource(R.string.explore_reviewer_count, restaurant.reviewers), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.explore_raw_average, String.format(locale, "%.1f", restaurant.average)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PublicNameRating(name: String, rating: Int?, small: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.weight(1f), style = if (small) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium)
        rating?.let { RatingText(it) }
    }
}

@Composable
internal fun PublicReviewCard(review: CityReview, truncate: Boolean = false, onOpen: (() -> Unit)? = null) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val format = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
    BistroPanel(Modifier.fillMaxWidth(), onClick = onOpen) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PublicNameRating(review.restaurant, review.rating)
            Text(stringResource(if (review.visitedAt != null) R.string.explore_visited_date else R.string.explore_published_date,
                format.format(Date(review.visitedAt ?: review.publishedAt))), style = MaterialTheme.typography.bodySmall)
            Text(review.review, maxLines = if (truncate && onOpen != null) 4 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            review.photos.forEach { PublicPhoto(it, review.photoDescription.ifBlank { review.restaurant }) }
            review.dishes.forEach { dish ->
                HorizontalDivider()
                PublicNameRating(dish.name, dish.rating, small = true)
                dish.priceCents?.let { Text(formattedPrice(it)) }
                if (dish.note.isNotBlank()) Text(dish.note)
                dish.photo?.let { PublicPhoto(it, dish.photoDescription.ifBlank { dish.name }) }
            }
        }
    }
}

@Composable
internal fun RankingExplanation(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.explore_ranking_info)) },
        text = {
            Box(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.explore_ranking_explanation))
            }
        },
        confirmButton = { BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.storage_ok)) } })
}

@Composable
private fun PublicPhoto(path: String, description: String) {
    val api = remember { CloudConfiguration.parse(BuildConfig.SKONIS_SUPABASE_URL, BuildConfig.SKONIS_SUPABASE_KEY, BuildConfig.DEBUG)?.let(::CloudDiaryApi) }
    var loading by remember(path) { mutableStateOf(true) }
    val bytes by produceState<ByteArray?>(null, path) {
        try { value = api?.downloadPublicPhoto(path) }
        catch (error: CancellationException) { throw error }
        catch (_: Exception) { }
        finally { loading = false }
    }
    var expanded by remember { mutableStateOf(false) }
    if (bytes != null) AsyncImage(bytes, description, contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().height(180.dp).clickable { expanded = true })
    else if (loading) Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else Text(stringResource(R.string.photo_unavailable), style = MaterialTheme.typography.bodySmall)
    if (expanded) Dialog(onDismissRequest = { expanded = false }) {
        Surface { Column {
            BistroTextButton(onClick = { expanded = false }) { Text(stringResource(R.string.gallery_close)) }
            AsyncImage(bytes, description, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp))
        } }
    }
}
