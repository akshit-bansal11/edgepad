package me.akshitbansal.edgepad.screens

import android.content.Context
import android.os.Bundle
import android.os.Parcelable
import android.view.AbsSavedState
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat

/**
 * What Edgepad is and how to use it, in six pages, the last of them how to connect the laptop. On the first run it
 * opens the app, can be skipped, and ends by finding the laptop; from Settings it is the Guide and ends by going
 * back. Steps shows one page at a time with a drawing; Page shows them all on one scrolling page. The choice is
 * remembered, and is made from the Settings copy: a first run has no reason to touch it yet.
 */
object GuideScreen {
    private class Page(
        val kicker: Int,
        val title: Int,
        val keys: Int,
        val values: Int,
        val art: GuideArt.Kind,
    )

    private val pages =
        listOf(
            // First, because a first run needs it before anything else. It shares the picture of the page after it.
            Page(
                R.string.guide_connect_kicker,
                R.string.guide_connect_title,
                R.array.guide_connect_keys,
                R.array.guide_connect_values,
                GuideArt.Kind.FEATURES,
            ),
            Page(
                R.string.guide_features_kicker,
                R.string.guide_features_title,
                R.array.guide_features_keys,
                R.array.guide_features_values,
                GuideArt.Kind.FEATURES,
            ),
            Page(
                R.string.guide_anatomy_kicker,
                R.string.guide_anatomy_title,
                R.array.guide_anatomy_keys,
                R.array.guide_anatomy_values,
                GuideArt.Kind.ANATOMY,
            ),
            Page(
                R.string.guide_surface_kicker,
                R.string.guide_surface_title,
                R.array.guide_surface_keys,
                R.array.guide_surface_values,
                GuideArt.Kind.SURFACE,
            ),
            Page(
                R.string.guide_keyboard_kicker,
                R.string.guide_keyboard_title,
                R.array.guide_keyboard_keys,
                R.array.guide_keyboard_values,
                GuideArt.Kind.KEYBOARD,
            ),
            Page(
                R.string.guide_gamepad_kicker,
                R.string.guide_gamepad_title,
                R.array.guide_gamepad_keys,
                R.array.guide_gamepad_values,
                GuideArt.Kind.GAMEPAD,
            ),
        )

    private const val ART_DP = 132f
    private const val ART_WIDE_DP = 150f
    private const val TITLE_LEADING = 1.2f

    /** Beside a step's kicker and title, so they sit just in from the drawing's rounded panel above them. */
    private const val TEXT_INSET_DP = 4f

    // The page dots: the current page a wide accent pill, the rest small round dots, each drawn small in the
    // middle of a full-size touch target.
    private const val DOT_DP = 8f
    private const val DOT_CURRENT_DP = 22f
    private const val ENTER_DP = 10f

    private const val EASE_X1 = 0.2f
    private const val EASE_Y1 = 0.7f
    private const val EASE_X2 = 0.2f
    private const val EASE_Y2 = 1f

    /**
     * [intro] is the first run: the mark instead of back, and the last step finds the laptop through
     * [onFinish]. Otherwise the last step and back both leave through [onBack].
     */
    fun build(
        ui: Ui,
        settings: Settings,
        intro: Boolean,
        onFinish: () -> Unit,
        onUses: () -> Unit = {},
        onBack: () -> Unit,
    ): View {
        // The first run's bar, drawing, kicker and title grow with the screen. The rest keeps its size: the third
        // page already fills a tablet's height.
        val stage = if (intro) ui.staged() else ui
        val root = Steps(ui.context)
        // A quiet link to the full list of what Edgepad takes and needs: on the first run's first page, and at the end
        // of the all-on-one-page view. The Guide opened from Settings has Settings' own row for it.
        val uses: Column.() -> Unit = {
            if (intro) add(ui.button(ui.string(R.string.uses_title), Ui.Style.QUIET, onUses), Space.M)
        }

        fun show(direction: Int) {
            val step = root.step
            root.removeAllViews()
            val modes =
                ui.segmented(
                    listOf(ui.string(R.string.guide_steps), ui.string(R.string.guide_page)),
                    if (settings.guideScroll) 1 else 0,
                ) { i ->
                    settings.guideScroll = i == 1
                    show(0)
                }
            val bar =
                if (intro) {
                    val skip = stage.chip(ui.string(R.string.guide_skip), onFinish)
                    // A full touch target in real dp, also where the screen scales down.
                    skip.minHeight = maxOf(skip.minHeight, ui.dp(Space.TOUCH))
                    skip.minWidth = maxOf(skip.minHeight, ui.dp(Space.TOUCH))
                    stage.bar(ui.string(R.string.app_name), null, skip, lead = MarkView(stage.context)).apply {
                        // Skip ends where the cards under it end.
                        setPaddingRelative(paddingStart, paddingTop, ui.dp(Space.PAGE), paddingBottom)
                    }
                } else {
                    ui.bar(
                        ui.string(R.string.guide_title),
                        onBack,
                        modes,
                        backLabel = ui.string(R.string.settings_system),
                    )
                }
            val page =
                if (settings.guideScroll) {
                    val find: (Column.() -> Unit)? =
                        if (intro) {
                            { add(ui.button(ui.string(R.string.guide_find_laptop), Ui.Style.FILLED, onFinish)) }
                        } else {
                            null
                        }
                    ui.page(bar, footer = find, scrollBar = true) {
                        everything(ui, stage)
                        uses()
                    }
                } else {
                    val last = step == pages.lastIndex
                    val dots =
                        progress(ui, step) { i ->
                            root.step = i
                            show(i.compareTo(step))
                        }
                    val back =
                        ui.button(ui.string(R.string.guide_back), Ui.Style.QUIET) {
                            root.step = step - 1
                            show(-1)
                        }
                    back.visibility = if (step == 0) View.INVISIBLE else View.VISIBLE
                    val nextLabel =
                        when {
                            !last -> R.string.guide_next
                            intro -> R.string.guide_find_laptop
                            else -> R.string.guide_done
                        }
                    val next =
                        ui.button(ui.string(nextLabel), Ui.Style.FILLED) {
                            when {
                                !last -> {
                                    root.step = step + 1
                                    show(1)
                                }

                                intro -> {
                                    onFinish()
                                }

                                else -> {
                                    onBack()
                                }
                            }
                        }
                    // Next and Done are one width, so the button does not jump on the last step.
                    val labels = listOf(R.string.guide_next, R.string.guide_done)
                    val widest = labels.maxOf { next.paint.measureText(ui.string(it)) }
                    next.minWidth = (widest + 2 * ui.dp(Space.L)).toInt()
                    // Sideways there is no height to spare: the dots sit between the buttons, in the screen's middle
                    // whatever the buttons' widths.
                    val pinned: Column.() -> Unit = {
                        if (ui.landscape) {
                            add(SidewaysRow(ui, back, dots, next))
                        } else {
                            add(dots, Space.S)
                            add(
                                LinearLayout(ui.context).apply {
                                    gravity = Gravity.CENTER_VERTICAL
                                    addView(
                                        back,
                                        LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ),
                                    )
                                    addView(
                                        next,
                                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                            marginStart = ui.dp(Space.S)
                                        },
                                    )
                                },
                                Space.M,
                            )
                        }
                    }
                    ui.page(bar, footer = pinned, scrollBar = true) {
                        one(ui, stage, pages[step])
                        if (pages[step].kicker == R.string.guide_features_kicker) uses()
                    }
                }
            root.addView(page)
            if (direction != 0) enter(ui, page.getChildAt(1), direction)
        }
        show(0)
        root.onRestored = { show(0) }
        return root
    }

    /**
     * Back, the page dots and Next in one row: at the start, in the middle and at the end. The buttons are each held
     * to half of what the dots leave, so a long label at a large font wraps instead of running under the dots.
     */
    private class SidewaysRow(
        ui: Ui,
        back: View,
        private val dots: View,
        next: View,
    ) : FrameLayout(ui.context) {
        private val dotsWidth = pages.size * ui.dp(Space.TOUCH)

        init {
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            addView(back, LayoutParams(wrap, wrap, Gravity.START or Gravity.CENTER_VERTICAL))
            addView(dots, LayoutParams(wrap, wrap, Gravity.CENTER))
            addView(next, LayoutParams(wrap, wrap, Gravity.END or Gravity.CENTER_VERTICAL))
        }

        override fun measureChildWithMargins(
            child: View,
            parentWidthMeasureSpec: Int,
            widthUsed: Int,
            parentHeightMeasureSpec: Int,
            heightUsed: Int,
        ) {
            val side = ((MeasureSpec.getSize(parentWidthMeasureSpec) - dotsWidth) / 2).coerceAtLeast(0)
            val width =
                if (child === dots) {
                    parentWidthMeasureSpec
                } else {
                    MeasureSpec.makeMeasureSpec(side, MeasureSpec.AT_MOST)
                }
            super.measureChildWithMargins(child, width, widthUsed, parentHeightMeasureSpec, heightUsed)
        }
    }

    /**
     * The Guide's frame, which keeps the step on show across a rotation or a theme change. Both rebuild the
     * activity and the Guide with it, and a rebuilt Guide used to open at the first page again, however far
     * in the reader was. The step rides in the activity's saved view state, under the frame's own id.
     */
    private class Steps(
        context: Context,
    ) : FrameLayout(context) {
        var step = 0

        /** Shows the step [onRestoreInstanceState] brought back. */
        var onRestored: () -> Unit = {}

        init {
            id = R.id.guide
        }

        // The frame itself has nothing else worth keeping, so its own state is dropped rather than wrapped.
        override fun onSaveInstanceState(): Parcelable {
            super.onSaveInstanceState()
            return Bundle().apply { putInt(STEP, step) }
        }

        override fun onRestoreInstanceState(state: Parcelable?) {
            super.onRestoreInstanceState(AbsSavedState.EMPTY_STATE)
            step = ((state as? Bundle)?.getInt(STEP) ?: 0).coerceIn(pages.indices)
            onRestored()
        }

        private companion object {
            const val STEP = "step"
        }
    }

    /** One page with its drawing: the drawing, kicker and title, then its items beside or below them. */
    private fun Column.one(
        ui: Ui,
        stage: Ui,
        page: Page,
    ) {
        columns(
            {
                add(GuideArt(stage.context, page.art), Space.S, stage.dp(if (ui.landscape) ART_WIDE_DP else ART_DP))
                add(kicker(stage, page, TEXT_INSET_DP), Space.L)
                add(title(stage, page, TEXT_INSET_DP), Space.XS)
            },
            {
                card(if (ui.landscape) Space.S else Space.L) { items(ui, page) }
            },
        )
    }

    /** A page's number and subject, a small bold line over its title, [insetDp] in from either side. */
    private fun kicker(
        ui: Ui,
        page: Page,
        insetDp: Float,
    ): View =
        ui.text(ui.string(page.kicker), Type.SMALL, ui.palette.dim, face = Type.bold).apply {
            setPadding(ui.dp(insetDp), 0, ui.dp(insetDp), 0)
        }

    private fun title(
        ui: Ui,
        page: Page,
        insetDp: Float,
    ): View =
        ui.text(ui.string(page.title), Type.TITLE, ui.palette.ink, Type.TRACKING_TIGHT, Type.black).apply {
            isAccessibilityHeading = true
            setLineSpacing(0f, TITLE_LEADING)
            setPadding(ui.dp(insetDp), 0, ui.dp(insetDp), 0)
        }

    /** Every page, one after another, split into two columns sideways. */
    private fun Column.everything(
        ui: Ui,
        stage: Ui,
    ) {
        val split = (pages.size + 1) / 2
        columns(
            { pages.take(split).forEach { brief(ui, stage, it) } },
            { pages.drop(split).forEach { brief(ui, stage, it) } },
        )
    }

    /** One page in the scrolling view: its kicker and title as a header over its items' card. */
    private fun Column.brief(
        ui: Ui,
        stage: Ui,
        page: Page,
    ) {
        // Lined up with the card's text, like a section header over a card.
        add(kicker(stage, page, Space.CARD_PAD), Space.XL)
        add(title(stage, page, Space.CARD_PAD), Space.XS)
        card(Space.M) { items(ui, page) }
    }

    /** A page's items, meant for a [Column.card]: a bold name over its explanation, a hairline between each. */
    private fun Column.items(
        ui: Ui,
        page: Page,
    ) {
        val keys = ui.context.resources.getStringArray(page.keys)
        val values = ui.context.resources.getStringArray(page.values)
        keys.zip(values).forEachIndexed { i, (key, value) ->
            if (i > 0) hairline()
            add(
                LinearLayout(ui.context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.M))
                    addView(ui.text(key, Type.BODY, ui.palette.ink, face = Type.bold))
                    addView(
                        ui.text(value, Type.VALUE, ui.palette.dim).apply {
                            setLineSpacing(0f, Type.LEADING)
                            setPadding(0, ui.dp(Space.SUB_GAP), 0, 0)
                        },
                    )
                },
            )
        }
    }

    /**
     * One dot per page, centred: the current page a wide accent pill, the others small grey dots. Each is a
     * tap target that jumps to its page.
     */
    private fun progress(
        ui: Ui,
        step: Int,
        onJump: (Int) -> Unit,
    ): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            pages.indices.forEach { i ->
                val current = i == step
                val target =
                    FrameLayout(ui.context).apply {
                        contentDescription = ui.string(R.string.guide_step_description, i + 1, pages.size)
                        if (current) stateDescriptionCompat = ui.string(R.string.chosen)
                        val dot =
                            View(ui.context).apply {
                                background =
                                    ui.rounded(if (current) ui.palette.accent else ui.palette.track, DOT_DP / 2)
                            }
                        addView(
                            dot,
                            FrameLayout.LayoutParams(
                                ui.dp(if (current) DOT_CURRENT_DP else DOT_DP),
                                ui.dp(DOT_DP),
                                Gravity.CENTER,
                            ),
                        )
                        ui.tappable(this, Space.TOUCH / 2) { if (!current) onJump(i) }
                    }
                addView(target, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
            }
        }

    /** The new page slides in from the side it came from and fades up; instant with animations off. */
    private fun enter(
        ui: Ui,
        content: View,
        direction: Int,
    ) {
        if (!Motion.enabled()) return
        content.alpha = 0f
        // "Next" comes from the end side: the right in English, the left in Arabic.
        val side = if (content.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1
        content.translationX = side * direction * ui.dp(ENTER_DP).toFloat()
        content
            .animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(Motion.ms(Motion.REVEAL))
            .setInterpolator(PathInterpolator(EASE_X1, EASE_Y1, EASE_X2, EASE_Y2))
            .start()
    }
}
