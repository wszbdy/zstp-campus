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
import com.zstp.campus.data.power.CachedPower
import com.zstp.campus.data.power.PowerHistorySummary
import com.zstp.campus.data.power.PowerPoint
import com.zstp.campus.data.power.PowerReading
import com.zstp.campus.data.power.PowerSessionChecker
import com.zstp.campus.data.power.PowerSessionStatus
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

/** Holds the dorm electricity reading, daily history, low-balance alert and silent SSO login. */
class PowerViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PowerStore(app)
    private val vault = CredentialVault(app)
    private val sessionGate = SessionCheckGate(60_000L)
    private var sessionChecking = false

    var state by mutableStateOf<PowerUiState>(PowerUiState.Empty)
        private set
    var webVisible by mutableStateOf(false)
        private set
    var autoLoginEnabled by mutableStateOf(store.autoLoginEnabled)
        private set
    var reuseJwCredentials by mutableStateOf(store.reuseJwCredentials)
        private set
    var hasPowerCredentials by mutableStateOf(vault.load(CredentialDomain.POWER) != null)
        private set
    var savedPowerUsername by mutableStateOf(vault.username(CredentialDomain.POWER))
        private set
    var manualVerificationNeeded by mutableStateOf(false)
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
     * ON_START probe with 60s debounce: if ecardhall cookie is still valid do nothing; otherwise
     * run the headless SSO login once (with 20s timeout) and silently refresh cookies.
     */
    fun checkSessionOnStart() {
        val now = System.currentTimeMillis()
        if (!sessionGate.shouldCheck(now, store.lastSessionCheckAt, sessionChecking)) return
        if (!autoLoginEnabled) {
            store.lastSessionCheckAt = now
            return
        }
        val creds = effectiveCredentials()
        if (creds == null) {
            store.lastSessionCheckAt = now
            return
        }
        sessionChecking = true
        viewModelScope.launch {
            try {
                when (val status = PowerSessionChecker.check()) {
                    PowerSessionStatus.Valid -> manualVerificationNeeded = false
                    is PowerSessionStatus.Error -> Unit
                    PowerSessionStatus.Invalid -> {
                        when (val result = PowerSilentLoginRunner.run(getApplication(), creds.first, creds.second)) {
                            PowerSilentLoginResult.Success -> manualVerificationNeeded = false
                            PowerSilentLoginResult.NeedManualVerification -> manualVerificationNeeded = true
                            is PowerSilentLoginResult.BadCredential -> {
                                vault.clear(CredentialDomain.POWER)
                                hasPowerCredentials = false
                                savedPowerUsername = null
                                store.autoLoginEnabled = false
                                autoLoginEnabled = false
                                manualVerificationNeeded = false
                            }
                            is PowerSilentLoginResult.Error -> Unit
                        }
                    }
                }
            } finally {
                sessionChecking = false
                store.lastSessionCheckAt = System.currentTimeMillis()
            }
        }
    }
}
