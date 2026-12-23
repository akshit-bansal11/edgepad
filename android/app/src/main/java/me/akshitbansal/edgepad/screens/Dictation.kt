package me.akshitbansal.edgepad.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import me.akshitbansal.edgepad.MainActivity
import me.akshitbansal.edgepad.startSpeech
import java.lang.ref.WeakReference

/**
 * Speech to text through the phone's own recogniser: Edgepad opens the system's dialog and takes its first answer, so
 * it never touches the microphone and needs no permission. Process memory only; nothing heard is stored or logged.
 */
object Dictation {
    // Weak: an activity Android rebuilt meanwhile is not held, and its screen is never called.
    private var waiting: Pair<WeakReference<Context>, (String) -> Unit>? = null

    private fun intent(): Intent {
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        // Asks for punctuation; a recogniser may ignore it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.putExtra(
                RecognizerIntent.EXTRA_ENABLE_FORMATTING,
                RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY,
            )
        }
        return intent
    }

    /** True when a recogniser answers and [context] can ask it; the mic buttons are only drawn then. */
    fun available(context: Context): Boolean =
        context is MainActivity && intent().resolveActivity(context.packageManager) != null

    /** Opens the recogniser; [onText] gets the tidied first result, or is dropped if the user cancels. */
    fun start(
        context: Context,
        onText: (String) -> Unit,
    ) {
        val activity = context as? MainActivity ?: return
        waiting = WeakReference<Context>(activity) to onText
        activity.startSpeech(intent())
    }

    /**
     * The recogniser answered [context]: [data] holds its transcripts, or is null when it heard nothing. When the
     * screen that asked is gone, the words wait in the Type text box.
     */
    fun finish(
        context: Context,
        data: Intent?,
    ) {
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        val asked = waiting
        waiting = null
        if (text.isBlank()) return
        val heard = SpeechTidy.tidy(text)
        if (asked != null && asked.first.get() === context) asked.second(heard) else TextDraft.keep(heard)
    }

    /** The recogniser was cancelled. */
    fun cancel() {
        waiting = null
    }
}
