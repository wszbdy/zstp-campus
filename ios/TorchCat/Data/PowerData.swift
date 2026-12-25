import Foundation

struct PowerReading: Equatable {
    let kwh: Double
    let room: String?
    let rawMatch: String
}

/// Extracts "剩余电量：102.97度" and an optional room label such as "6栋 6-101".
func parsePowerReading(_ text: String) -> PowerReading? {
    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty { return nil }
    guard let groups = regexGroups("剩余电量\\s*[：:]\\s*([0-9]+(?:\\.[0-9]+)?)", trimmed),
          let kwh = Double(groups[1])
    else { return nil }
    var room: String? = nil
    if let roomGroups = regexGroups("(\\d+栋\\s*[A-Za-z0-9\\-]+)", trimmed) {
        let cleaned = roomGroups[1]
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespaces)
        if !cleaned.isEmpty { room = cleaned }
    }
    return PowerReading(kwh: kwh, room: room, rawMatch: groups[0])
}

struct PowerPoint: Equatable, Identifiable {
    let epochDay: Int
    let kwh: Double
    var id: Int { epochDay }
}

struct PowerHistorySummary: Equatable {
    let averageDaily: Double?
    let daysLeft: Double?
    let recordedDays: Int
    let low: Bool
}

let lowBalanceKwh = 10.0

func todayEpochDay() -> Int {
    Int(floor(DateUtil.startOfDay(Date()).timeIntervalSince1970 / 86_400.0))
}

func addPowerPoint(_ points: [PowerPoint], epochDay: Int, kwh: Double, maxPoints: Int = 60) -> [PowerPoint] {
    var byDay = Dictionary(uniqueKeysWithValues: points.map { ($0.epochDay, $0) })
    byDay[epochDay] = PowerPoint(epochDay: epochDay, kwh: kwh)
    let sorted = byDay.values.sorted { $0.epochDay < $1.epochDay }
    if sorted.count > maxPoints { return Array(sorted.suffix(maxPoints)) }
    return sorted
}

/// Average daily consumption: only drops between consecutive days count as usage,
/// so a recharge (balance going up) is ignored instead of being treated as negative usage.
func averageDailyUsage(_ points: [PowerPoint]) -> Double? {
    if points.count < 2 { return nil }
    let sorted = points.sorted { $0.epochDay < $1.epochDay }
    var totalDrop = 0.0
    var totalDays = 0
    for index in 1..<sorted.count {
        let prev = sorted[index - 1]
        let cur = sorted[index]
        let days = cur.epochDay - prev.epochDay
        if days <= 0 { continue }
        let drop = prev.kwh - cur.kwh
        if drop > 0.01 {
            totalDrop += drop
            totalDays += days
        }
    }
    return totalDays > 0 ? totalDrop / Double(totalDays) : nil
}

func estimateDaysLeft(kwh: Double, averageDaily: Double?) -> Double? {
    guard let avg = averageDaily, avg > 0.05 else { return nil }
    return kwh / avg
}

func isLowBalance(_ kwh: Double, threshold: Double = lowBalanceKwh) -> Bool {
    kwh < threshold
}

func summarizePowerHistory(_ points: [PowerPoint], currentKwh: Double) -> PowerHistorySummary {
    let avg = averageDailyUsage(points)
    return PowerHistorySummary(
        averageDaily: avg,
        daysLeft: estimateDaysLeft(kwh: currentKwh, averageDaily: avg),
        recordedDays: points.count,
        low: isLowBalance(currentKwh)
    )
}

func formatKwh(_ value: Double) -> String {
    String(format: "%.2f", value)
}

func formatKwhShort(_ value: Double) -> String {
    String(format: "%.1f", value)
}

struct CachedPower {
    let kwh: Double
    let room: String?
    let updatedAt: Double
    let history: [PowerPoint]
}

final class PowerStore {
    private let defaults = UserDefaults.standard

    func load() -> CachedPower? {
        guard defaults.object(forKey: "power.last_kwh") != nil else { return nil }
        let kwh = defaults.double(forKey: "power.last_kwh")
        let roomText = defaults.string(forKey: "power.last_room")?.trimmingCharacters(in: .whitespacesAndNewlines)
        let room = (roomText?.isEmpty ?? true) ? nil : roomText
        return CachedPower(
            kwh: kwh,
            room: room,
            updatedAt: defaults.double(forKey: "power.last_at"),
            history: loadHistory()
        )
    }

    func save(_ cached: CachedPower) {
        defaults.set(cached.kwh, forKey: "power.last_kwh")
        defaults.set(cached.room, forKey: "power.last_room")
        defaults.set(cached.updatedAt, forKey: "power.last_at")
        let array = cached.history.map { ["day": $0.epochDay, "kwh": $0.kwh] as [String: Any] }
        if let data = try? JSONSerialization.data(withJSONObject: array) {
            defaults.set(data, forKey: "power.history")
        }
    }

    private func loadHistory() -> [PowerPoint] {
        guard let data = defaults.data(forKey: "power.history"),
              let array = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]]
        else { return [] }
        return array.compactMap { item in
            let day = (item["day"] as? NSNumber)?.intValue ?? 0
            let kwh = (item["kwh"] as? NSNumber)?.doubleValue ?? .nan
            if kwh.isNaN { return nil }
            return PowerPoint(epochDay: day, kwh: kwh)
        }.sorted { $0.epochDay < $1.epochDay }
    }

    var autoLoginEnabled: Bool {
        get {
            if defaults.object(forKey: "power.auto_login_enabled") == nil { return true }
            return defaults.bool(forKey: "power.auto_login_enabled")
        }
        set { defaults.set(newValue, forKey: "power.auto_login_enabled") }
    }

    var lastSessionCheckAt: Double {
        get { defaults.double(forKey: "power.last_session_check_at") }
        set { defaults.set(newValue, forKey: "power.last_session_check_at") }
    }

    var reuseJwCredentials: Bool {
        get { defaults.bool(forKey: "power.reuse_jw_credentials") }
        set { defaults.set(newValue, forKey: "power.reuse_jw_credentials") }
    }

    var lastLowNotifiedDay: Int {
        get {
            defaults.object(forKey: "power.last_low_day") == nil ? -1 : defaults.integer(forKey: "power.last_low_day")
        }
        set { defaults.set(newValue, forKey: "power.last_low_day") }
    }
}

/// What a bad-credential result from the power auto-refresh must invalidate.
/// The failing password always lives in the domain that supplied it: reusing JW credentials must
/// never wipe the independent POWER credential, and vice versa.
struct PowerBadCredentialEffect: Equatable {
    let domainToClear: CredentialDomain
    let disableJwAutoLogin: Bool
    let clearPowerCredentialState: Bool
    let clearReuseJw: Bool
}

enum PowerCredentialPolicy {
    static func onBadCredential(reuseJwCredentials: Bool) -> PowerBadCredentialEffect {
        if reuseJwCredentials {
            return PowerBadCredentialEffect(
                domainToClear: .jw,
                disableJwAutoLogin: true,
                clearPowerCredentialState: false,
                clearReuseJw: true
            )
        }
        return PowerBadCredentialEffect(
            domainToClear: .power,
            disableJwAutoLogin: false,
            clearPowerCredentialState: true,
            clearReuseJw: false
        )
    }
}
