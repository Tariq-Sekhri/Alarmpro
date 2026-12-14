package ca.sekhrit.alarmpro.data
import androidx.annotation.StringRes
import ca.sekhrit.alarmpro.R
import ca.sekhrit.alarmpro.util.Strings

enum class SpeechRate(@StringRes private val baseNameRes: Int, val wpm: Int, val value: Float) {
    VERY_SLOW(R.string.speech_rate_very_slow, 75, 0.5f),
    SLOW(R.string.speech_rate_slow, 112, 0.75f),
    NORMAL(R.string.speech_rate_normal, 150, 1.0f),
    FAST(R.string.speech_rate_fast, 187, 1.25f),
    VERY_FAST(R.string.speech_rate_very_fast, 225, 1.5f),
    FASTEST(R.string.speech_rate_fastest, 300, 2.0f);

    val baseName: String
        get() = Strings.get(baseNameRes)

    val label: String
        get() = Strings.get(R.string.speech_rate_label, baseName, wpm)

    companion object {
        fun fromName(name: String?): SpeechRate {
            return entries.find { it.name == name } ?: NORMAL
        }
    }
}
