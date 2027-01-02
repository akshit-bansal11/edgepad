package me.akshitbansal.edgepad.screens

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * What Edgepad is built with: a row for each, its name, what it is used for and its licence. Two cards side by side
 * sideways, one upright, so a row is never split between columns. The names of the works and licences are theirs and
 * are not translated.
 */
object LicencesScreen {
    private class Work(
        val name: String,
        val use: Int,
        val licence: String,
    )

    private const val APACHE = "Apache License 2.0"

    private val WORKS =
        listOf(
            Work("Lato", R.string.licences_use_lato, "SIL Open Font License 1.1"),
            Work("Lucide", R.string.licences_use_lucide, "ISC License"),
            Work("Feather", R.string.licences_use_feather, "MIT License"),
            Work("AndroidSVG", R.string.licences_use_svg, APACHE),
            Work("ZXing", R.string.licences_use_zxing, APACHE),
            Work("CameraX", R.string.licences_use_camerax, APACHE),
        )

    // Shipped only in a build with remote access on, and listed only there.
    private val REMOTE_WORKS =
        listOf(
            Work("libdatachannel, libjuice", R.string.licences_use_remote, "Mozilla Public License 2.0"),
            Work("usrsctp", R.string.licences_use_remote, "BSD 3-Clause License"),
            Work("plog", R.string.licences_use_remote, "MIT License"),
            Work("Mbed TLS", R.string.licences_use_remote, APACHE),
        )

    fun build(
        ui: Ui,
        backLabel: String,
        onBack: () -> Unit,
    ): View =
        ui.page(ui.bar("", onBack, backLabel = backLabel), title = ui.string(R.string.licences_title)) {
            val remote = ui.context.resources.getBoolean(R.bool.remote_enabled)
            val all = if (remote) WORKS + REMOTE_WORKS else WORKS
            val half = (all.size + 1) / 2
            columns(
                { works(ui, all.take(half)) },
                { works(ui, all.drop(half)) },
            )
        }

    private fun Column.works(
        ui: Ui,
        works: List<Work>,
    ) {
        card(Space.M) {
            works.forEachIndexed { i, work ->
                if (i > 0) hairline()
                add(row(ui, work))
            }
        }
    }

    private fun row(
        ui: Ui,
        work: Work,
    ): View {
        val words =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(ui.text(work.name, Type.BODY, ui.palette.ink, face = Type.bold))
                addView(ui.text(ui.string(work.use), Type.VALUE, ui.palette.dim))
            }
        return EndOrUnder(ui.context, words, ui.text(work.licence, Type.SMALL, ui.palette.dim), ui.dp(Space.M)).apply {
            setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.M))
        }
    }
}

/** [label] at the end of the line beside [words] where both fit whole, else on a line under them. */
private class EndOrUnder(
    context: Context,
    private val words: LinearLayout,
    private val label: TextView,
    private val gap: Int,
) : LinearLayout(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its two views. */
    constructor(context: Context) : this(context, LinearLayout(context), TextView(context), 0)

    // Made once: measuring allocates nothing.
    private val wordsBeside = LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private val wordsAbove = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private val labelBeside =
        LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = gap
        }
    private val labelUnder =
        LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    init {
        addView(words)
        addView(label)
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        var widest = 0f
        for (i in 0 until words.childCount) {
            val line = words.getChildAt(i) as? TextView ?: continue
            widest = maxOf(widest, line.paint.measureText(line.text, 0, line.text.length))
        }
        val beside = widest + gap + label.paint.measureText(label.text, 0, label.text.length) <= room
        orientation = if (beside) HORIZONTAL else VERTICAL
        gravity = if (beside) Gravity.CENTER_VERTICAL else Gravity.START
        words.layoutParams = if (beside) wordsBeside else wordsAbove
        label.layoutParams = if (beside) labelBeside else labelUnder
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
