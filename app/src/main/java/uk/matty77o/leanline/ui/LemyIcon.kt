package uk.matty77o.leanline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.lemy.LemyArt
import uk.matty77o.leanline.lemy.LemySeason
import uk.matty77o.leanline.lemy.Mood

/**
 * Lemy as a still picture: the app's own "emoji" of him (head only by default), in his seasonal outfit.
 * Use [uk.matty77o.leanline.lemy.LemyView] (via LemyHalo) where he should move.
 */
@Composable
fun LemyIcon(size: Dp, modifier: Modifier = Modifier, mood: Mood = Mood.HAPPY, headOnly: Boolean = true,
             item: uk.matty77o.leanline.lemy.LemyItem = LemySeason.outfit(), look: uk.matty77o.leanline.lemy.LemyLook? = null,
             bodyItem: uk.matty77o.leanline.lemy.LemyItem? = null, neckItem: uk.matty77o.leanline.lemy.LemyItem? = null) {
    Canvas(modifier.size(size)) {
        drawIntoCanvas { cv ->
            val c = cv.nativeCanvas
            c.save()
            if (headOnly) {
                // Head and hat: x 10..90, y −10..70 (80 square)
                val sc = this.size.minDimension / 80f
                c.scale(sc, sc); c.translate(-10f, 10f)
            } else {
                val sc = this.size.minDimension / 116f
                c.scale(sc, sc); c.translate(8f, 12f)
            }
            val lk = look ?: uk.matty77o.leanline.lemy.LemyLook.current
            LemyArt.draw(c, LemyArt.Pose(mood = mood, item = item, headOnly = headOnly, look = look,
                bodyItem = bodyItem ?: lk.body, neckItem = neckItem ?: lk.neck, faceItem = lk.face, backItem = lk.back, handItem = lk.hand, feetItem = lk.feet))
            c.restore()
        }
    }
}

/** A line of text with Lemy's face in front, in place of an emoji. */
@Composable
fun LemyLine(text: String, style: TextStyle = MaterialTheme.typography.titleMedium, modifier: Modifier = Modifier,
             mood: Mood = Mood.HAPPY, fontWeight: androidx.compose.ui.text.font.FontWeight? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LemyIcon((style.fontSize.value * 1.6f).dp, mood = mood)
        Spacer(Modifier.width(8.dp))
        Text(text, style = style, fontWeight = fontWeight)
    }
}

/** A picture of one wardrobe item on Lemy: just the head for hats and glasses, the whole of Lemy for everything else. */
@Composable
fun LemyItemIcon(i: uk.matty77o.leanline.lemy.LemyItem, size: Dp, look: uk.matty77o.leanline.lemy.LemyLook? = null, modifier: Modifier = Modifier) {
    val base = (look ?: uk.matty77o.leanline.lemy.LemyLook()).copy(fur = (look ?: uk.matty77o.leanline.lemy.LemyLook.current).fur, eyes = (look ?: uk.matty77o.leanline.lemy.LemyLook.current).eyes)
    val slot = i.outfit.slot
    val show = if (i.outfit == uk.matty77o.leanline.lemy.LemyOutfit.NONE) base else
        uk.matty77o.leanline.lemy.LemyLook(base.fur, base.eyes, name = base.name).with(i)
    val head = slot == uk.matty77o.leanline.lemy.Slot.HEAD || slot == uk.matty77o.leanline.lemy.Slot.FACE
    LemyIcon(size, modifier, headOnly = head, item = show.wear, look = show, bodyItem = show.body, neckItem = show.neck)
}
