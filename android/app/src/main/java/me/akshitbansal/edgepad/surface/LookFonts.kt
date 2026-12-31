package me.akshitbansal.edgepad.surface

import android.content.Context
import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import android.util.Log
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Type
import java.io.File
import java.io.IOException

/**
 * The typefaces an overlay look can use, three weights per [OverlayFont]. Each is built on first use and cached, so
 * a family nobody picked is never loaded. A family that cannot be built, or a language Lato does not cover
 * ([R.bool.lato_covers]), gets the app's own [Type] face instead, and that is cached too.
 */
internal object LookFonts {
    private const val REGULAR = 0
    private const val BOLD = 1
    private const val BLACK = 2

    private const val W_REGULAR = 400
    private const val W_BOLD = 700
    private const val W_BLACK = 900

    private const val MAX_800 = 800
    private const val MAX_700 = 700

    private val cache = Array(OverlayFont.entries.size) { arrayOfNulls<Typeface>(WEIGHTS) }

    private const val WEIGHTS = 3

    fun regular(
        context: Context,
        font: OverlayFont,
    ): Typeface = get(context, font, REGULAR)

    fun bold(
        context: Context,
        font: OverlayFont,
    ): Typeface = get(context, font, BOLD)

    fun black(
        context: Context,
        font: OverlayFont,
    ): Typeface = get(context, font, BLACK)

    private fun get(
        context: Context,
        font: OverlayFont,
        slot: Int,
    ): Typeface {
        val own = fallback(slot)
        if (font == OverlayFont.LATO || !context.resources.getBoolean(R.bool.lato_covers)) return own
        val row = cache[font.ordinal]
        return row[slot] ?: (build(context, font, slot) ?: own).also { row[slot] = it }
    }

    private fun fallback(slot: Int): Typeface =
        when (slot) {
            REGULAR -> Type.face
            BOLD -> Type.bold
            else -> Type.black
        }

    private fun build(
        context: Context,
        font: OverlayFont,
        slot: Int,
    ): Typeface? {
        val resources = context.resources
        val weight = minOf(wanted(slot), maxWeight(font))
        return try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return fromFile(context, fileOf(font), weight)
            val file =
                Font
                    .Builder(resources, fileOf(font))
                    .setWeight(weight)
                    .setFontVariationSettings("'wght' $weight")
                    .build()
            Typeface.CustomFallbackBuilder(FontFamily.Builder(file).build()).build()
        } catch (e: IOException) {
            warn(font, e)
        } catch (e: Resources.NotFoundException) {
            warn(font, e)
        } catch (e: IllegalArgumentException) {
            warn(font, e)
        }
    }

    // Android 9 builds a variable font's weight from a file only, so the font is laid beside the app's cache first.
    private fun fromFile(
        context: Context,
        id: Int,
        weight: Int,
    ): Typeface? {
        val file = File(context.cacheDir, "font-$id")
        val part = File(context.cacheDir, "font-$id.part")
        context.resources.openRawResource(id).use { from -> part.outputStream().use(from::copyTo) }
        if (!part.renameTo(file)) throw IOException("The font could not be written")
        return Typeface
            .Builder(file)
            .setWeight(weight)
            .setFontVariationSettings("'wght' $weight")
            .build()
    }

    private fun warn(
        font: OverlayFont,
        e: Exception,
    ): Typeface? {
        Log.w("Edgepad", "Overlay font ${font.family} could not be built", e)
        return null
    }

    private fun wanted(slot: Int): Int =
        when (slot) {
            REGULAR -> W_REGULAR
            BOLD -> W_BOLD
            else -> W_BLACK
        }

    /** The heaviest weight each family's file reaches. */
    private fun maxWeight(font: OverlayFont): Int =
        when (font) {
            OverlayFont.MANROPE, OverlayFont.JETBRAINS_MONO -> MAX_800
            OverlayFont.SPACE_GROTESK -> MAX_700
            else -> W_BLACK
        }

    private fun fileOf(font: OverlayFont): Int =
        when (font) {
            OverlayFont.INTER -> R.font.inter
            OverlayFont.MANROPE -> R.font.manrope
            OverlayFont.SPACE_GROTESK -> R.font.space_grotesk
            OverlayFont.OUTFIT -> R.font.outfit
            OverlayFont.JETBRAINS_MONO -> R.font.jetbrains_mono
            OverlayFont.LATO -> R.font.lato_regular
        }
}
