package com.heksas.skonis

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.heksas.skonis.ui.theme.SkonisTheme

// Preview data stays out of the diary.
private val previewPlace = RestaurantUi("preview-place", "Bistro 18", 54.68, 25.27, "Vilnius", true)
private val previewVisit = VisitUi("Bistro 18", 1_792_195_200_000L, 8, "A quiet lunch.", listOf(
    DishUi("preview-review", "Smash burger", 9, OrderAgain.YES, "Crisp edges, soft bun.",
        "preview://burger", "preview-dish", "burgers", 1450)), "preview-visit", restaurantId = previewPlace.id)
private val previewEarlierVisit = previewVisit.copy(id = "preview-earlier", dateMillis = previewVisit.dateMillis - 86_400_000L,
    rating = 6, dishes = listOf(previewVisit.dishes.single().copy(id = "preview-earlier-review",
        rating = null, photoUri = null, priceCents = null, note = "An earlier meal.")))
private val previewSnapshot = DiarySnapshot(listOf(previewVisit, previewEarlierVisit), listOf(previewPlace)).withDishCatalog()

@Composable
private fun PreviewDiary(dishes: Boolean, dark: Boolean = false) {
    SkonisTheme(darkTheme = dark) {
        DiaryScreen(onAddVisit = {}, visits = previewSnapshot.visits, restaurants = previewSnapshot.restaurants,
            dishCatalog = previewSnapshot.dishCatalog, customCategories = emptyList(), onVisitClick = {},
            onDishClick = { _, _ -> }, onSelectTab = {}, initialShowDishes = dishes)
    }
}

@Preview(name = "Bistro / Dishes", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroDishesPreview() = PreviewDiary(true)

@Preview(name = "Bistro / Visits", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroVisitsPreview() = PreviewDiary(false)

@Preview(name = "Bistro / Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroDarkPreview() = PreviewDiary(true, dark = true)

@Preview(name = "Bistro / Large text", widthDp = 320, heightDp = 740, fontScale = 1.5f, showBackground = true)
@Composable private fun BistroLargeTextPreview() = PreviewDiary(true)

@Preview(name = "Bistro / Lithuanian", widthDp = 390, heightDp = 844, locale = "lt", showBackground = true)
@Composable private fun BistroLithuanianPreview() = PreviewDiary(true)

@Preview(name = "Bistro / Lithuanian visits small", widthDp = 320, heightDp = 740, locale = "lt", fontScale = 1.3f, showBackground = true)
@Composable private fun BistroLithuanianVisitsPreview() = PreviewDiary(false)

@Preview(name = "Bistro / Saved", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroSavedPreview() {
    SkonisTheme(darkTheme = false) {
        SavedRestaurantsScreen(previewSnapshot.restaurants, previewSnapshot.visits,
            onOpenRestaurant = {}, onShowMap = {}, onRemove = {}, onSelectTab = {}, onAddVisit = {})
    }
}

@Preview(name = "Bistro / Restaurant", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroRestaurantPreview() {
    SkonisTheme(darkTheme = false) {
        RestaurantDetailsScreen(previewPlace, previewSnapshot.visits, onBack = {}, onSetSaved = { _, _ -> },
            onRecordVisit = {}, onShowMap = {}, onVisitClick = {}, dishCatalog = previewSnapshot.dishCatalog)
    }
}

@Preview(name = "Bistro / Dish editor", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroDishEditorPreview() {
    SkonisTheme(darkTheme = false) {
        DishEditorScreen(previewSnapshot.visits.first().dishes.single(), onBack = {}, onConfirm = {})
    }
}

@Preview(name = "Bistro / Dish review", widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun BistroHistoryPreview() {
    SkonisTheme(darkTheme = false) {
        DishReviewScreen(previewSnapshot.recordedDishReviews().first(),
            emptyList(), onBack = {}, onVisitClick = {}, onEditReview = { _, _ -> }, onDeleteReview = { _, _ -> })
    }
}
