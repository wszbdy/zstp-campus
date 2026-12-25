import Foundation
import Combine
import UserNotifications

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

/// Holds dorm electricity reading, history, low-balance alert and silent SSO session renewal.
@MainActor
final class PowerViewModel: ObservableObject {
    private let store = PowerStore()
    private let vault = CredentialVault()
    private let sessionGate = SessionCheckGate(intervalMs: 60_000)
    private var sessionChecking = false

    @Published var state: PowerUiState = .empty
    @Published var webVisible = false
    @Published var autoLoginEnabled: Bool
    @Published var reuseJwCredentials: Bool
    @Published var hasPowerCredentials: Bool
    @Published var savedPowerUsername: String?
    @Published var manualVerificationNeeded = false

    init() {
        autoLoginEnabled = store.autoLoginEnabled
        reuseJwCredentials = store.reuseJwCredentials
        hasPowerCredentials = vault.load(domain: .power) != nil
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

    func onReading(_ reading: PowerReading) {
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
        webVisible = false
        if isLowBalance(reading.kwh) && store.lastLowNotifiedDay != today {
            store.lastLowNotifiedDay = today
            PowerNotifier.notifyLow(kwh: reading.kwh)
        }
    }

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

    /// scenePhase-active probe with 60s debounce; silently refreshes ecardhall cookies.
    func checkSessionOnStart() {
        let now = Date().timeIntervalSince1970 * 1000
        guard sessionGate.shouldCheck(nowMs: now, lastCompletedAt: store.lastSessionCheckAt, inProgress: sessionChecking) else {
            return
        }
        guard autoLoginEnabled, let creds = effectiveCredentials() else {
            store.lastSessionCheckAt = now
            return
        }
        sessionChecking = true
        Task { [weak self] in
            guard let self else { return }
            let status = await PowerSessionChecker.check()
            if case .invalid = status {
                let result = await PowerSilentLoginRunner.run(username: creds.username, password: creds.password)
                switch result {
                case .success:
                    self.manualVerificationNeeded = false
                case .needManualVerification:
                    self.manualVerificationNeeded = true
                case .badCredential:
                    self.vault.clear(domain: .power)
                    self.hasPowerCredentials = false
                    self.savedPowerUsername = nil
                    self.store.autoLoginEnabled = false
                    self.autoLoginEnabled = false
                    self.manualVerificationNeeded = false
                case .error:
                    break
                }
            } else if case .valid = status {
                self.manualVerificationNeeded = false
            }
            self.sessionChecking = false
            self.store.lastSessionCheckAt = Date().timeIntervalSince1970 * 1000
        }
    }
}
