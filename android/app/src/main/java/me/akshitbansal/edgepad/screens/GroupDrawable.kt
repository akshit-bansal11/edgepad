package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.MacroKind

// Sizes as shares of the tile's side, from the approved drawing (a 112 unit tile).
private const val CORNER = 28f / 112
private const val GRID_PAD = 14f / 112
private const val GRID_GAP = 9f / 112
private const val SCENE_MEMBER = 0.62f
private const val CARD_GLYPH = 0.54f
private const val DISC = 44f / 112
private const val DISC_RING = 5f / 112
private const val DISC_GLYPH = 0.56f
private const val OVER_SIDE = 6f / 112
private const val OVER_END = 8f / 112
private const val IN_FOLDER = 4
private const val IN_SCENE = 2

/** One macro inside a folder or a scene: its picture as sent, if any, and its kind, if known. */
internal class GroupMember(
    val png: ByteArray?,
    val kind: MacroKind?,
)

/**
 * A folder's or a scene's tile picture. A folder is a card with up to four of its macros in two by two; a scene is its
 * first two, one at the top start and one at the bottom end, with a play disc. A scene with a chosen [custom] icon
 * wears that on the card instead. The members are decoded only once the bounds are set, downsampled to the size drawn,
 * and go with the tile.
 */
internal class GroupDrawable(
    private val ui: Ui,
    private val scene: Boolean,
    private val members: List<GroupMember>,
    private val custom: SceneIcon?,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var drawn: List<Pair<Drawable, Rect>> = emptyList()
    private val card = Rect()
    private var disc: Rect? = null
    private var triangle: Drawable? = null

    private val onCard get() = !scene || custom != null || members.isEmpty()

    override fun onBoundsChange(bounds: Rect) {
        build(bounds)
    }

    override fun onLayoutDirectionChanged(layoutDirection: Int): Boolean {
        build(bounds)
        return true
    }

    private fun build(box: Rect) {
        val side = box.width()
        if (side <= 0) return
        card.set(box)
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL

        // A square [size] across at [x], [y] from the top start corner.
        fun square(
            x: Int,
            y: Int,
            size: Int,
        ): Rect {
            val left = if (rtl) box.right - x - size else box.left + x
            return Rect(left, box.top + y, left + size, box.top + y + size)
        }

        drawn =
            when {
                custom != null -> {
                    listOf(centred(glyph(custom.icon, ui.palette.accent), CARD_GLYPH, box))
                }

                members.isEmpty() -> {
                    val empty =
                        if (scene) {
                            glyph(R.drawable.ic_play_solid, ui.palette.accent)
                        } else {
                            glyph(R.drawable.ic_folder, ui.palette.ink)
                        }
                    listOf(centred(empty, CARD_GLYPH, box))
                }

                scene -> {
                    val size = (side * SCENE_MEMBER).toInt()
                    members.take(IN_SCENE).mapIndexed { at, member ->
                        val from = if (at == 0) 0 else side - size
                        picture(member, size) to square(from, from, size)
                    }
                }

                else -> {
                    val pad = (side * GRID_PAD).toInt()
                    val gap = (side * GRID_GAP).toInt()
                    val size = (side - 2 * pad - gap) / 2
                    members.take(IN_FOLDER).mapIndexed { at, member ->
                        val x = pad + at % 2 * (size + gap)
                        val y = pad + at / 2 * (size + gap)
                        picture(member, size) to square(x, y, size)
                    }
                }
            }
        disc = null
        triangle = null
        if (!scene || (custom == null && members.isEmpty())) return
        val size = (side * DISC).toInt()
        val across = (side * OVER_SIDE).toInt()
        // A chosen icon's disc sits at the bottom end, two members' at the bottom start.
        val x = if (custom != null) side - size + across else -across
        val place = square(x, side - size + (side * OVER_END).toInt(), size)
        disc = place
        triangle =
            glyph(R.drawable.ic_play_solid, ui.palette.onAccent).apply {
                bounds = centred(this, DISC_GLYPH, place).second
            }
    }

    private fun centred(
        drawable: Drawable,
        share: Float,
        box: Rect,
    ): Pair<Drawable, Rect> {
        val inset = (box.width() * (1 - share) / 2).toInt()
        return drawable to Rect(box).apply { inset(inset, inset) }
    }

    private fun glyph(
        icon: Int,
        color: Int,
    ): Drawable = checkNotNull(ui.context.getDrawable(icon)).mutate().apply { setTint(color) }

    private fun picture(
        member: GroupMember,
        size: Int,
    ): Drawable =
        iconDrawable(ui, member.png, size)
            ?: macroGlyph(ui, member.kind)
            ?: glyph(R.drawable.ic_macro, ui.palette.ink)

    override fun draw(canvas: Canvas) {
        if (onCard) {
            val radius = card.width() * CORNER
            paint.color = ui.palette.card
            canvas.drawRoundRect(
                card.left.toFloat(),
                card.top.toFloat(),
                card.right.toFloat(),
                card.bottom.toFloat(),
                radius,
                radius,
                paint,
            )
        }
        drawn.forEach { (drawable, place) ->
            drawable.bounds = place
            drawable.draw(canvas)
        }
        disc?.let {
            val x = it.exactCenterX()
            val y = it.exactCenterY()
            val radius = it.width() / 2f
            paint.color = ui.palette.background
            canvas.drawCircle(x, y, radius, paint)
            paint.color = ui.palette.accent
            canvas.drawCircle(x, y, radius - card.width() * DISC_RING, paint)
            triangle?.draw(canvas)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
