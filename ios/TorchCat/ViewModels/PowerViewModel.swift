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

/// Holds the dorm electricity reading, its daily history and the low-balance notification.
@MainActor
final class PowerViewModel: ObservableObject {
    private let store = PowerStore()

    @Published var state: PowerUiState = .empty
    @Published var webVisible = false

    init() {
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
}
