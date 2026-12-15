package ca.sekhrit.alarmpro.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import ca.sekhrit.alarmpro.util.Storage

class TimerPresetRepository(context: Context) {
    private val prefs = Storage.prefs(context, PREFS_NAME)

    fun loadPresets(): List<TimerPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return emptyList()
        val array = JSONArray(raw)
        if (array.length() == 0) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    TimerPreset(
                        id = item.getString("id"),
                        totalSeconds = item.getInt("totalSeconds"),
                        label = item.optString("label", ""),
                        groupId = if (item.has("groupId")) item.getString("groupId") else null,
                        sortOrder = item.optInt("sortOrder", 0),
                        isAssistantCreated = item.optBoolean("isAssistantCreated", false)
                    )
                )
            }
        }
    }

    fun savePresets(presets: List<TimerPreset>) {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("totalSeconds", preset.totalSeconds)
                    put("label", preset.label)
                    preset.groupId?.let { put("groupId", it) }
                    put("sortOrder", preset.sortOrder)
                    put("isAssistantCreated", preset.isAssistantCreated)
                }
            )
        }
        prefs.edit().putString(KEY_PRESETS, array.toString()).apply()
    }

    fun removePreset(presetId: String) {
        savePresets(loadPresets().filter { it.id != presetId })
    }

    companion object {
        private const val PREFS_NAME = "alarmpro_prefs"
        private const val KEY_PRESETS = "timer_presets"
    }
}
