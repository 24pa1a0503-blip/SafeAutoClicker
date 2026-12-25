package com.safeautoclicker.app.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ClickMode {
    SINGLE,
    MULTI
}

enum class ActionType {
    TAP,
    SWIPE
}

enum class StopCondition {
    INFINITE,
    REPEAT_COUNT,
    DURATION_SECONDS
}

data class ClickStep(
    val id: String = UUID.randomUUID().toString(),
    val type: ActionType = ActionType.TAP,
    var x: Float = 540f,
    var y: Float = 960f,
    var endX: Float = 540f,
    var endY: Float = 600f,
    /** Delay after this step finishes before starting the next step (ms). */
    var delayAfterMs: Long = 300L,
    /** Tap hold duration or swipe duration (ms). */
    var durationMs: Long = 50L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("endX", endX.toDouble())
        put("endY", endY.toDouble())
        put("delayAfterMs", delayAfterMs)
        put("durationMs", durationMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): ClickStep = ClickStep(
            id = obj.optString("id", UUID.randomUUID().toString()),
            type = runCatching { ActionType.valueOf(obj.optString("type", "TAP")) }
                .getOrDefault(ActionType.TAP),
            x = obj.optDouble("x", 540.0).toFloat(),
            y = obj.optDouble("y", 960.0).toFloat(),
            endX = obj.optDouble("endX", 540.0).toFloat(),
            endY = obj.optDouble("endY", 600.0).toFloat(),
            delayAfterMs = obj.optLong("delayAfterMs", 300L).coerceAtLeast(MIN_INTERVAL_MS),
            durationMs = obj.optLong("durationMs", 50L).coerceIn(MIN_HOLD_MS, MAX_DURATION_MS)
        )
    }
}

data class ClickProfile(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Default",
    var mode: ClickMode = ClickMode.SINGLE,
    var stopCondition: StopCondition = StopCondition.INFINITE,
    var repeatCount: Int = 10,
    var runDurationSeconds: Int = 60,
    var steps: MutableList<ClickStep> = mutableListOf()
) {
    fun deepCopy(newId: String = id, newName: String = name): ClickProfile = ClickProfile(
        id = newId,
        name = newName,
        mode = mode,
        stopCondition = stopCondition,
        repeatCount = repeatCount,
        runDurationSeconds = runDurationSeconds,
        steps = steps.map { it.copy() }.toMutableList()
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("mode", mode.name)
        put("stopCondition", stopCondition.name)
        put("repeatCount", repeatCount)
        put("runDurationSeconds", runDurationSeconds)
        put("steps", JSONArray().apply {
            steps.forEach { put(it.toJson()) }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): ClickProfile {
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val parsedSteps = mutableListOf<ClickStep>()
            for (i in 0 until stepsArr.length()) {
                stepsArr.optJSONObject(i)?.let { parsedSteps.add(ClickStep.fromJson(it)) }
            }
            return ClickProfile(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", "Imported Profile").ifBlank { "Imported Profile" },
                mode = runCatching { ClickMode.valueOf(obj.optString("mode", "SINGLE")) }
                    .getOrDefault(ClickMode.SINGLE),
                stopCondition = runCatching {
                    StopCondition.valueOf(obj.optString("stopCondition", "INFINITE"))
                }.getOrDefault(StopCondition.INFINITE),
                repeatCount = obj.optInt("repeatCount", 10).coerceAtLeast(1),
                runDurationSeconds = obj.optInt("runDurationSeconds", 60).coerceAtLeast(1),
                steps = parsedSteps
            )
        }
    }
}

data class AppSettings(
    var defaultIntervalMs: Long = 300L,
    var defaultHoldMs: Long = 50L,
    var defaultSwipeMs: Long = 350L,
    /** Marker diameter in dp (40..72). */
    var targetSizeDp: Int = 52,
    /** Marker alpha while paused (0.4f..1.0f). */
    var targetOpacity: Float = 0.85f,
    /** Press Volume Down while running to emergency-stop. */
    var volumeDownStop: Boolean = true
)

const val MIN_INTERVAL_MS = 50L
const val MIN_HOLD_MS = 10L
const val MIN_SWIPE_MS = 100L
const val MAX_DURATION_MS = 5000L
