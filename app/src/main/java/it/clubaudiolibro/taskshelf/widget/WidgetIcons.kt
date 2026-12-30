package it.clubaudiolibro.taskshelf.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.glance.ImageProvider
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** Le icone dell'app come immagini bianche, da tingere: un widget non sa disegnare gli ImageVector. */
internal object WidgetIcons {
    private val ready = ConcurrentHashMap<Pair<String, Int>, Bitmap>()

    fun of(context: Context, icon: ImageVector): ImageProvider {
        val side = (24 * context.resources.displayMetrics.density).roundToInt()
        return ImageProvider(ready.getOrPut(icon.name to side) { draw(icon, side) })
    }

    private fun draw(icon: ImageVector, side: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(side / icon.viewportWidth, side / icon.viewportHeight)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        fun group(nodes: VectorGroup) {
            for (node in nodes) when (node) {
                is VectorPath -> canvas.drawPath(node.pathData.toPath().asAndroidPath(), paint)
                is VectorGroup -> group(node)
            }
        }
        group(icon.root)
        return bitmap
    }
}
