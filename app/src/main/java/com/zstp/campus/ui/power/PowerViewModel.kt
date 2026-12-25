package com.zstp.campus.ui.power

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zstp.campus.data.auth.CredentialDomain
import com.zstp.campus.data.auth.CredentialVault
import com.zstp.campus.data.auth.SessionCheckGate
import com.zstp.campus.data.jw.JwStore
import com.zstp.campus.data.power.CachedPower
import com.zstp.campus.data.power.PowerCredentialPolicy
import com.zstp.campus.data.power.PowerHistorySummary
import com.zstp.campus.data.power.PowerPoint
import com.zstp.campus.data.power.PowerReading
import com.zstp.campus.data.power.PowerStore
import com.zstp.campus.data.power.addPowerPoint
import com.zstp.campus.data.power.isLowBalance
import com.zstp.campus.data.power.summarizePowerHistory
import kotlinx.coroutines.launch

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

/**
 * Holds the dorm electricity reading, daily history, low-balance alert and one-channel
 * "open app -> refresh balance" flow (5 minute debounce, silent on background failures).
 */
class PowerViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PowerStore(app)
    private val vault = CredentialVault(app)
    private val refreshGate = SessionCheckGate(300_000L)
    private var refreshRunning = false

    /** Bound by the scaffold so invalidating JW credentials also refreshes the JW screen state. */
    var onJwCredentialInvalidated: (() -> Unit)? = null

    var state by mutableStateOf<PowerUiState>(PowerUiState.Empty)
        private set
    var webVisible by mutableStateOf(false)
        private set
    var autoLoginEnabled by mutableStateOf(store.autoLoginEnabled)
        private set
    var reuseJwCredentials by mutableStateOf(store.reuseJwCredentials)
        private set
    var hasPowerCredentials by mutableStateOf(vault.username(CredentialDomain.POWER) != null)
        private set
    var savedPowerUsername by mutableStateOf(vault.username(CredentialDomain.POWER))
        private set
    var manualVerificationNeeded by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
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

    /**
     * Saves a reading. [fromBackground] readings come from the headless refresh: they must never
     * close or disturb the visible manual WebView page.
     */
    fun onReading(reading: PowerReading, fromBackground: Boolean = false) {
        val now = System.currentTimeMillis()
        val today = java.time.LocalDate.now().toEpochDay()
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
        manualVerificationNeeded = false
        store.lastSessionCheckAt = now
        if (!fromBackground) webVisible = false
        if (isLowBalance(reading.kwh) && store.lastLowNotifiedDay != today) {
            store.lastLowNotifiedDay = today
            PowerNotifier.notifyLow(getApplication(), reading.kwh)
        }
    }

    /** Only used by the visible WebView; background failures silently keep the cached reading. */
    fun onWebError(message: String) {
        webVisible = false
        state = PowerUiState.Error(message)
    }

    fun loadPowerCredentials(): Pair<String, String>? = vault.load(CredentialDomain.POWER)

    fun savePowerCredentials(username: String, password: String) {
        val user = username.trim()
        if (user.isEmpty() || password.isEmpty()) return
        vault.save(CredentialDomain.POWER, user, password)
        store.reuseJwCredentials = false
        reuseJwCredentials = false
        store.autoLoginEnabled = true
        autoLoginEnabled = true
        hasPowerCredentials = true
        savedPowerUsername = user
    }

    fun updateAutoLoginEnabled(enabled: Boolean) {
        if (!enabled) {
            vault.clear(CredentialDomain.POWER)
            hasPowerCredentials = false
            savedPowerUsername = null
        }
        store.autoLoginEnabled = enabled
        autoLoginEnabled = enabled
    }

    fun updateReuseJwCredentials(enabled: Boolean) {
        store.reuseJwCredentials = enabled
        reuseJwCredentials = enabled
    }

    private fun effectiveCredentials(): Pair<String, String>? =
        if (reuseJwCredentials) vault.load(CredentialDomain.JW) else vault.load(CredentialDomain.POWER)

    /**
     * ON_START entry point: one headless WebView refreshes the balance when due (5 min debounce).
     * Skips without touching the WebView when auto-login is off, or when there is neither a
     * campus cookie nor a saved credential. A real attempt always records lastSessionCheckAt.
     */
    fun refreshOnStart() {
        val now = System.currentTimeMillis()
        if (!refreshGate.shouldCheck(now, store.lastSessionCheckAt, refreshRunning)) return
        if (!autoLoginEnabled) return
        if (webVisible) return
        val creds = effectiveCredentials()
        if (creds == null && !PowerAutoRefreshRunner.hasCampusCookie()) return

        refreshRunning = true
        refreshing = true
        val usedReuse = reuseJwCredentials
        viewModelScope.launch {
            try {
                val result = PowerAutoRefreshRunner.run(getApplication(), creds) { reading ->
                    onReading(reading, fromBackground = true)
                }
                when (result) {
                    PowerAutoRefreshResult.Success -> manualVerificationNeeded = false
                    PowerAutoRefreshResult.NeedManualVerification -> manualVerificationNeeded = true
                    is PowerAutoRefreshResult.BadCredential -> applyBadCredential(usedReuse)
                    is PowerAutoRefreshResult.Error -> Unit
                }
            } finally {
                refreshRunning = false
                refreshing = false
                store.lastSessionCheckAt = System.currentTimeMillis()
            }
        }
    }

    private fun applyBadCredential(usedReuseJw: Boolean) {
        manualVerificationNeeded = false
        val effect = PowerCredentialPolicy.onBadCredential(usedReuseJw)
        vault.clear(effect.domainToClear)
        if (effect.clearPowerCredentialState) {
            hasPowerCredentials = false
            savedPowerUsername = null
        }
        if (effect.disableJwAutoLogin) {
            JwStore(getApplication()).autoLoginEnabled = false
            onJwCredentialInvalidated?.invoke()
        }
        if (effect.clearReuseJw) {
            store.reuseJwCredentials = false
            reuseJwCredentials = false
        }
        store.autoLoginEnabled = false
        autoLoginEnabled = false
    }
}
