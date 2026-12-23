package com.zstp.campus.ui.power

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.zstp.campus.data.power.CachedPower
import com.zstp.campus.data.power.PowerHistorySummary
import com.zstp.campus.data.power.PowerPoint
import com.zstp.campus.data.power.PowerReading
import com.zstp.campus.data.power.PowerStore
import com.zstp.campus.data.power.addPowerPoint
import com.zstp.campus.data.power.isLowBalance
import com.zstp.campus.data.power.summarizePowerHistory
import java.time.LocalDate

sealed interface PowerUiState {
    data object Empty : PowerUiState
    data class Success(
        val kwh: Double,
        val room: String?,
        val updatedAt: Long,
        val history: List<PowerPoint>,
        val summary: PowerHistorySummary,
    ) : PowerUiState
    data class Error(val message: String) : PowerUiState
}

/** Holds the dorm electricity reading, its daily history and the low-balance notification. */
class PowerViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PowerStore(app)

    var state by mutableStateOf<PowerUiState>(PowerUiState.Empty)
        private set
    var webVisible by mutableStateOf(false)
        private set

    init {
        store.load()?.let { cached ->
            state = cached.toUiState()
        }
    }

    private fun CachedPower.toUiState(): PowerUiState.Success = PowerUiState.Success(
        kwh = kwh,
        room = room,
        updatedAt = updatedAt,
        history = history,
        summary = summarizePowerHistory(history, kwh),
    )

    fun openWeb() {
        webVisible = true
    }

    fun closeWeb() {
        webVisible = false
    }

    fun onReading(reading: PowerReading) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        val previous = store.load()
        val history = addPowerPoint(previous?.history ?: emptyList(), today, reading.kwh)
        val room = reading.room?.takeIf { it.isNotBlank() } ?: previous?.room
        store.save(CachedPower(reading.kwh, room, now, history))
        state = PowerUiState.Success(
            kwh = reading.kwh,
            room = room,
            updatedAt = now,
            history = history,
            summary = summarizePowerHistory(history, reading.kwh),
        )
        webVisible = false
        if (isLowBalance(reading.kwh) && store.lastLowNotifiedDay != today) {
            store.lastLowNotifiedDay = today
            PowerNotifier.notifyLow(getApplication(), reading.kwh)
        }
    }

    fun onWebError(message: String) {
        webVisible = false
        state = PowerUiState.Error(message)
    }
}
