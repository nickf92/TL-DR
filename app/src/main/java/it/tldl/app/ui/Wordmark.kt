package it.tldl.app.ui

import it.tldl.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The green of the ";" in the app icon: text cursor on top, play below. */
private val WordmarkAccent = Color(0xFF2ECC71)

/**
 * The name "TL;DL" drawn with the same shapes as the app icon (ic_launcher_foreground),
 * cropped to the glyph: letters in [letters], the ";" in the icon's green.
 */
fun tldlWordmark(letters: Color, accent: Color = WordmarkAccent): ImageVector {
    // The glyph spans x 21.5..86.5 and y 40.5..67.5 in the icon's 108 canvas.
    val builder = ImageVector.Builder(
        name = "TLDLWordmark",
        defaultWidth = 65.dp,
        defaultHeight = 27.dp,
        viewportWidth = 65f,
        viewportHeight = 27f
    ).addGroup(translationX = -21.5f, translationY = -40.5f)

    fun shape(data: String, color: Color, evenOdd: Boolean = false) {
        builder.addPath(
            pathData = addPathNodes(data),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = SolidColor(color)
        )
    }
    shape("M21.5,45 h12 v4.2 h-3.9 v13.8 h-4.2 v-13.8 h-3.9 z", letters) // T
    shape("M35,45 h4.2 v13.8 h5.3 v4.2 h-9.5 z", letters) // L
    shape("M50.75,40.5 h7.5 v2.3 h-2.6 v7.9 h2.6 v2.3 h-7.5 v-2.3 h2.6 v-7.9 h-2.6 z", accent) // cursor
    shape("M50.9,55.5 L61.4,61.5 L50.9,67.5 z", accent) // play
    shape("M64.5,45 h4.2 a6.8,9 0 0 1 0,18 h-4.2 z M68.7,49.2 a2.6,4.8 0 0 1 0,9.6 z", letters, evenOdd = true) // D
    shape("M77,45 h4.2 v13.8 h5.3 v4.2 h-9.5 z", letters) // L
    return builder.clearGroup().build()
}

/** The app's name as in its icon, sized by [height] (the width follows). */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: Dp = 22.dp) {
    val letters = MaterialTheme.colorScheme.onSurface
    val vector = remember(letters) { tldlWordmark(letters) }
    Image(imageVector = vector, contentDescription = stringResource(R.string.app_name), modifier = modifier.height(height))
}
