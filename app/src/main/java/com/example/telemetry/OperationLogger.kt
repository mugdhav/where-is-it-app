package com.example.telemetry

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class OperationFlow(val code: String) {
    SAVE("SAVE"),
    FIND("FIND"),
    RELOCATE("REL"),
    ARCHIVE("ARCH"),
    DELETE("DEL"),
    TRANSCRIBE("TRN"),
    PLAYBACK("PLAY"),
    TUTORIAL("TUT")
}

enum class OperationStage {
    CAMERA_CAPTURE,
    PHOTO_RESIZE,
    AUDIO_RECORD,
    SPEECH_RECOGNITION,
    GEMINI_INDEXING,
    GEMINI_FALLBACK_LITE,
    LOCAL_FALLBACK,
    DUPLICATE_CHECK,
    FIRESTORE_SAVE,
    STORAGE_UPLOAD,
    GEMINI_SEARCH,
    LOCAL_SEARCH,
    GEMINI_TRANSCRIBE,
    ARCHIVE_ITEM,
    DELETE_ITEM,
    VOICE_PLAYBACK,
    TUTORIAL_VIEW,
    TUTORIAL_VOICE,
    CLEAR_RESET,
    FLOW_COMPLETE
}

enum class OperationStatus {
    STARTED,
    SUCCESS,
    TIMEOUT,
    FALLBACK,
    CANCELLED,
    ERROR
}

data class OperationLogEntry(
    val operationId: String,
    val flow: OperationFlow,
    val stage: OperationStage,
    val status: OperationStatus,
    val durationMs: Long,
    val frequentUsageCount: Int,
    val errorType: String? = null,
    val errorMessage: String? = null,
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJsonLine(): String = buildString {
        append('{')
        append("\"operationId\":\"").append(escapeJson(operationId)).append("\",")
        append("\"flow\":\"").append(flow.name).append("\",")
        append("\"stage\":\"").append(stage.name).append("\",")
        append("\"status\":\"").append(status.name).append("\",")
        append("\"durationMs\":").append(durationMs).append(',')
        append("\"frequentUsageCount\":").append(frequentUsageCount).append(',')
        append("\"timestampMs\":").append(timestampMs)
        if (!errorType.isNullOrBlank()) {
            append(",\"errorType\":\"").append(escapeJson(errorType)).append('"')
        }
        if (!errorMessage.isNullOrBlank()) {
            append(",\"errorMessage\":\"").append(escapeJson(errorMessage)).append('"')
        }
        if (detail.isNotBlank()) {
            append(",\"detail\":\"").append(escapeJson(detail)).append('"')
        }
        append('}')
    }

    private fun escapeJson(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}

interface UsageCounterStore {
    fun increment(key: String): Int
    fun getCount(key: String): Int
    fun snapshot(): Map<String, Int>
}

class InMemoryUsageCounterStore : UsageCounterStore {
    private val counts = ConcurrentHashMap<String, Int>()

    @Synchronized
    override fun increment(key: String): Int {
        val next = (counts[key] ?: 0) + 1
        counts[key] = next
        return next
    }

    override fun getCount(key: String): Int = counts[key] ?: 0

    override fun snapshot(): Map<String, Int> = counts.toMap()
}

class SharedPrefsUsageCounterStore(context: Context) : UsageCounterStore {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun increment(key: String): Int {
        val next = prefs.getInt(key, 0) + 1
        prefs.edit().putInt(key, next).apply()
        return next
    }

    override fun getCount(key: String): Int = prefs.getInt(key, 0)

    override fun snapshot(): Map<String, Int> = prefs.all
        .mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }
        .toMap()

    private companion object {
        const val PREFS_NAME = "yaad_rakho_op_usage_counts"
    }
}

class OperationLogger(
    private val store: UsageCounterStore = InMemoryUsageCounterStore(),
    private val logSink: (message: String, isFailure: Boolean) -> Unit = { _, _ -> }
) {
    private val sequence = AtomicLong(0L)
    private val lock = Any()

    private val _recentEntries = MutableStateFlow<List<OperationLogEntry>>(emptyList())
    val recentEntries: StateFlow<List<OperationLogEntry>> = _recentEntries.asStateFlow()

    private val _usageCounts = MutableStateFlow(store.snapshot())
    val usageCounts: StateFlow<Map<String, Int>> = _usageCounts.asStateFlow()

    fun newOperationId(flow: OperationFlow): String {
        val seq = sequence.incrementAndGet()
        val timePart = (System.currentTimeMillis() and 0xFFFFFL).toString(36).uppercase()
        val seqPart = seq.toString(36).uppercase().padStart(2, '0')
        return "OP-${flow.code}-$timePart-$seqPart"
    }

    fun startOperation(
        flow: OperationFlow,
        stage: OperationStage = OperationStage.FLOW_COMPLETE,
        detail: String = ""
    ): String {
        val opId = newOperationId(flow)
        val flowCount = store.increment("flow:${flow.name}")
        val entry = OperationLogEntry(
            operationId = opId,
            flow = flow,
            stage = stage,
            status = OperationStatus.STARTED,
            durationMs = 0L,
            frequentUsageCount = flowCount,
            detail = detail
        )
        recordEntry(entry)
        return opId
    }

    fun logStage(
        operationId: String,
        flow: OperationFlow,
        stage: OperationStage,
        status: OperationStatus,
        durationMs: Long = 0L,
        error: Throwable? = null,
        errorMessage: String? = null,
        detail: String = ""
    ) {
        val usageCount = if (status == OperationStatus.STARTED) {
            store.getCount("flow:${flow.name}")
        } else {
            val stageCount = store.increment("stage:${flow.name}:${stage.name}")
            if (status == OperationStatus.ERROR || status == OperationStatus.TIMEOUT) {
                store.increment("fail:${flow.name}:${stage.name}")
            }
            stageCount
        }
        val resolvedErrorType = error?.javaClass?.simpleName
        val resolvedErrorMessage = errorMessage ?: error?.localizedMessage
        val entry = OperationLogEntry(
            operationId = operationId,
            flow = flow,
            stage = stage,
            status = status,
            durationMs = durationMs.coerceAtLeast(0L),
            frequentUsageCount = usageCount,
            errorType = resolvedErrorType,
            errorMessage = resolvedErrorMessage,
            detail = detail
        )
        recordEntry(entry)
    }

    fun getUsageCount(key: String): Int = store.getCount(key)

    fun getTopFrequentFlows(limit: Int = 5): List<Pair<String, Int>> {
        return store.snapshot()
            .filterKeys { it.startsWith("flow:") }
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key.removePrefix("flow:") to it.value }
    }

    fun getFailureBreakdown(): Map<String, Int> {
        return store.snapshot()
            .filterKeys { it.startsWith("fail:") }
            .mapKeys { it.key.removePrefix("fail:") }
    }

    private fun recordEntry(entry: OperationLogEntry) {
        val line = entry.toJsonLine()
        val isFailure = entry.status == OperationStatus.ERROR || entry.status == OperationStatus.TIMEOUT
        logSink(line, isFailure)
        synchronized(lock) {
            val updated = (_recentEntries.value + entry).takeLast(MAX_RECENT_ENTRIES)
            _recentEntries.value = updated
            _usageCounts.value = store.snapshot()
        }
    }

    companion object {
        private const val TAG = "YaadRakhoOps"
        private const val MAX_RECENT_ENTRIES = 120

        fun forAndroid(context: Context): OperationLogger {
            return OperationLogger(
                store = SharedPrefsUsageCounterStore(context),
                logSink = { message, isFailure ->
                    if (isFailure) {
                        Log.e(TAG, message)
                    } else {
                        Log.i(TAG, message)
                    }
                }
            )
        }
    }
}
