package com.example.data.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val QUOTA_PREFS = "platopro_ai_quota"
private const val KEY_USED_COUNT = "used_count"
private const val KEY_LAST_DATE = "last_reset_date"

class DailyAiQuotaManager(context: Context) {

    companion object {
        const val MAX_DAILY_USES = 3
    }

    private val prefs = context.applicationContext.getSharedPreferences(QUOTA_PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _remainingUses = MutableStateFlow(calculateRemaining())
    val remainingUses: StateFlow<Int> = _remainingUses.asStateFlow()

    fun refreshIfNewDay(): Int {
        synchronized(lock) {
            val remaining = calculateRemaining()
            _remainingUses.value = remaining
            return remaining
        }
    }

    fun hasRemainingUses(): Boolean = refreshIfNewDay() > 0

    fun consumeUse(): Int {
        synchronized(lock) {
            val today = currentDayKey()
            val savedDate = prefs.getString(KEY_LAST_DATE, null)
            val currentUsed = if (savedDate == today) prefs.getInt(KEY_USED_COUNT, 0) else 0
            val nextUsed = (currentUsed + 1).coerceAtMost(MAX_DAILY_USES)

            prefs.edit()
                .putString(KEY_LAST_DATE, today)
                .putInt(KEY_USED_COUNT, nextUsed)
                .apply()

            val remaining = (MAX_DAILY_USES - nextUsed).coerceAtLeast(0)
            _remainingUses.value = remaining
            return remaining
        }
    }

    private fun calculateRemaining(): Int {
        val today = currentDayKey()
        val savedDate = prefs.getString(KEY_LAST_DATE, null)
        val used = if (savedDate == today) {
            prefs.getInt(KEY_USED_COUNT, 0).coerceIn(0, MAX_DAILY_USES)
        } else {
            prefs.edit()
                .putString(KEY_LAST_DATE, today)
                .putInt(KEY_USED_COUNT, 0)
                .apply()
            0
        }
        return (MAX_DAILY_USES - used).coerceAtLeast(0)
    }

    private fun currentDayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
