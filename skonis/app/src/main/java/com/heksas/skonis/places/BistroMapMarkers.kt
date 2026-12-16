package com.heksas.skonis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

val SavedMarkerColor = Color(0xFF20374B)
val VisitedMarkerColor = Color(0xFFA77B1F)
val SavedVisitedMarkerColor = Color(0xFFA4553A)

/** Draw the marker ourselves to get the right colour. */
@Composable
fun bistroMapMarker(color: Color): BitmapDescriptor {
    val density = LocalDensity.current.density
    return remember(color, density) {
        val bitmap = Bitmap.createBitmap((32 * density).toInt().coerceAtLeast(1),
            (42 * density).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(density, density)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pin = Path().apply {
            moveTo(16f, 41f)
            cubicTo(12f, 34f, 1f, 24f, 1f, 16f)
            cubicTo(1f, -4f, 31f, -4f, 31f, 16f)
            cubicTo(31f, 24f, 20f, 34f, 16f, 41f)
            close()
        }
        paint.color = color.toArgb()
        canvas.drawPath(pin, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = android.graphics.Color.rgb(247, 242, 232)
        canvas.drawPath(pin, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(16f, 15f, 5f, paint)
        BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}
