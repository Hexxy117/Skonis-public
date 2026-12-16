package com.heksas.skonis

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

internal fun prefersAccessiblePlaceList(context: Context): Boolean =
    (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true

/** Change what TalkBack reads and let the button handle the action. */
@Composable
internal fun ContextualActionText(label: Int, subject: String) {
    val visible = stringResource(label)
    val spoken = stringResource(R.string.a11y_action_subject, visible, subject)
    Text(visible, Modifier.clearAndSetSemantics { contentDescription = spoken })
}

@Composable
internal fun LabeledValueText(label: Int, value: String) {
    val spoken = stringResource(R.string.a11y_action_subject, stringResource(label), value)
    Text(value, Modifier.clearAndSetSemantics { contentDescription = spoken })
}

@Composable
internal fun RatingText(rating: Int?, modifier: Modifier = Modifier) {
    val visible = rating?.let { stringResource(R.string.rating_value, it) } ?: stringResource(R.string.ui_unrated)
    val spoken = rating?.let { stringResource(R.string.a11y_rating, it) } ?: stringResource(R.string.ui_unrated)
    Text(visible, modifier.clearAndSetSemantics { contentDescription = spoken })
}

@Composable
internal fun dishPhotoDescription(dish: DishUi): String {
    val context = stringResource(R.string.photo_of_dish, dish.name)
    return if (dish.photoDescription.isBlank()) context
        else stringResource(R.string.a11y_photo_caption, context, dish.photoDescription)
}
