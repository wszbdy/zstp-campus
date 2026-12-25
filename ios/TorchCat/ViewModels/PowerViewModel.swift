import Foundation
import Combine
import UserNotifications
import WebKit

enum PowerNotifier {
    static func requestAuthorization() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound]) { _, _ in }
    }

    static func notifyLow(kwh: Double) {
        let content = UNMutableNotificationContent()
        content.title = "电费余额偏低"
        content.body = String(format: "宿舍剩余电量 %.2f 度，已低于 10 度预警线，请尽快充值。", kwh)
        content.sound = .default
        let request = UNNotificationRequest(
            identifier: "power_low",
            content: content,
            trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        )
        UNUserNotificationCenter.current().add(request)
    }
}

enum PowerUiState {
    case empty
    case success(PowerSuccess)
    case error(String)
}

struct PowerSuccess {
    let kwh: Double
    let room: String?
    let updatedAt: Double
    let history: [PowerPoint]
    let summary: PowerHistorySummary
}

/// Holds dorm electricity reading, history, low-balance alert and one-channel
/// "open app -> refresh balance" flow (5 minute debounce, silent on background failures).
@MainActor
final class PowerViewModel: ObservableObject {
    private let store = PowerStore()
    private let vault = CredentialVault()
    private let refreshGate = SessionCheckGate(intervalMs: 300_000)
    private var refreshRunning = false

    /// Bound by RootView so invalidating JW credentials also refreshes the JW screen state.
    var onJwCredentialInvalidated: (() -> Void)?

    @Published var state: PowerUiState = .empty
    @Published var webVisible = false
    @Published var autoLoginEnabled: Bool
    @Published var reuseJwCredentials: Bool
    @Published var hasPowerCredentials: Bool
    @Published var savedPowerUsername: String?
    @Published var manualVerificationNeeded = false
    @Published var refreshing = false

    init() {
        autoLoginEnabled = store.autoLoginEnabled
        reuseJwCredentials = store.reuseJwCredentials
        hasPowerCredentials = vault.username(domain: .power) != nil
        savedPowerUsername = vault.username(domain: .power)
        if let cached = store.load() {
            state = .success(
                PowerSuccess(
                    kwh: cached.kwh,
                    room: cached.room,
                    updatedAt: cached.updatedAt,
                    history: cached.history,
                    summary: summarizePowerHistory(cached.history, currentKwh: cached.kwh)
                )
            )
        }
    }

    func openWeb() {
        webVisible = true
    }

    func closeWeb() {
        webVisible = false
    }

    /// Saves a reading. Background readings must never close or disturb the visible manual WebView.
    func onReading(_ reading: PowerReading, fromBackground: Bool = false) {
        let now = Date().timeIntervalSince1970
        let today = todayEpochDay()
        let previous = store.load()
        let history = addPowerPoint(previous?.history ?? [], epochDay: today, kwh: reading.kwh)
        let roomText = reading.room?.trimmingCharacters(in: .whitespacesAndNewlines)
        let room = (roomText?.isEmpty ?? true) ? previous?.room : roomText
        store.save(CachedPower(kwh: reading.kwh, room: room, updatedAt: now, history: history))
        state = .success(
            PowerSuccess(
                kwh: reading.kwh,
                room: room,
                updatedAt: now,
                history: history,
                summary: summarizePowerHistory(history, currentKwh: reading.kwh)
            )
        )
        manualVerificationNeeded = false
        store.lastSessionCheckAt = now * 1000
        if !fromBackground { webVisible = false }
        if isLowBalance(reading.kwh) && store.lastLowNotifiedDay != today {
            store.lastLowNotifiedDay = today
            PowerNotifier.notifyLow(kwh: reading.kwh)
        }
    }

    /// Only used by the visible WebView; background failures silently keep the cached reading.
    func onWebError(_ message: String) {
        webVisible = false
        state = .error(message)
    }

    func loadPowerCredentials() -> (username: String, password: String)? {
        vault.load(domain: .power)
    }

    func savePowerCredentials(username: String, password: String) {
        let user = username.trimmingCharacters(in: .whitespacesAndNewlines)
        if user.isEmpty || password.isEmpty { return }
        vault.save(domain: .power, username: user, password: password)
        store.reuseJwCredentials = false
        reuseJwCredentials = false
        store.autoLoginEnabled = true
        autoLoginEnabled = true
        hasPowerCredentials = true
        savedPowerUsername = user
    }

    func updateAutoLoginEnabled(_ enabled: Bool) {
        if !enabled {
            vault.clear(domain: .power)
            hasPowerCredentials = false
            savedPowerUsername = nil
        }
        store.autoLoginEnabled = enabled
        autoLoginEnabled = enabled
    }

    func updateReuseJwCredentials(_ enabled: Bool) {
        store.reuseJwCredentials = enabled
        reuseJwCredentials = enabled
    }

    private func effectiveCredentials() -> (username: String, password: String)? {
        if reuseJwCredentials { return vault.load(domain: .jw) }
        return vault.load(domain: .power)
    }

    /// scenePhase-active entry point: one headless WebView refreshes the balance when due (5 min).
    /// Skips without creating a WebView when auto-login is off, or when there is neither a campus
    /// cookie nor a saved credential. A real attempt always records lastSessionCheckAt.
    func refreshOnStart() {
        let now = Date().timeIntervalSince1970 * 1000
        guard refreshGate.shouldCheck(nowMs: now, lastCompletedAt: store.lastSessionCheckAt, inProgress: refreshRunning) else {
            return
        }
        guard autoLoginEnabled else { return }
        guard !webVisible else { return }
        let creds = effectiveCredentials()
        let usedReuse = reuseJwCredentials
        refreshRunning = true
        Task { [weak self] in
            guard let self else { return }
            var canRefresh = creds != nil
            if !canRefresh {
                canRefresh = await PowerAutoRefreshRunner.hasCampusCookie()
            }
            if !canRefresh {
                self.refreshRunning = false
                return
            }
            self.refreshing = true
            let result = await PowerAutoRefreshRunner.run(credentials: creds) { reading in
                self.onReading(reading, fromBackground: true)
            }
            switch result {
            case .success:
                self.manualVerificationNeeded = false
            case .needManualVerification:
                self.manualVerificationNeeded = true
            case .badCredential:
                self.applyBadCredential(usedReuseJw: usedReuse)
            case .error:
                break
            }
            self.refreshRunning = false
            self.refreshing = false
            self.store.lastSessionCheckAt = Date().timeIntervalSince1970 * 1000
        }
    }

    private func applyBadCredential(usedReuseJw: Bool) {
        manualVerificationNeeded = false
        let effect = PowerCredentialPolicy.onBadCredential(reuseJwCredentials: usedReuseJw)
        vault.clear(domain: effect.domainToClear)
        if effect.clearPowerCredentialState {
            hasPowerCredentials = false
            savedPowerUsername = nil
        }
        if effect.disableJwAutoLogin {
            JwStore().autoLoginEnabled = false
            onJwCredentialInvalidated?()
        }
        if effect.clearReuseJw {
            store.reuseJwCredentials = false
            reuseJwCredentials = false
        }
        store.autoLoginEnabled = false
        autoLoginEnabled = false
    }
}
