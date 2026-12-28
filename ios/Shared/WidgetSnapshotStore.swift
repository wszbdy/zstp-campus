import Foundation

enum WidgetKinds {
    static let nextClass = "NextClassWidget"
    static let todayTimeline = "TodayTimelineWidget"
}

/// Raw schedule payload shared between the app and the WidgetKit extension through an App Group.
struct SharedSchedulePayload: Codable, Equatable {
    let raw: String
    let periodRaw: String?
    let calendarRaw: String?
    let fallbackWeek: Int
    let updatedAt: Double
}

enum WidgetSnapshotStore {
    static let appGroup = "group.com.zstp.campus"
    private static let payloadKey = "widget_schedule_payload_v1"

    private static func defaults() -> UserDefaults? {
        UserDefaults(suiteName: appGroup)
    }

    static func write(_ payload: SharedSchedulePayload?) {
        guard let defaults = defaults() else { return }
        if let payload, let data = try? JSONEncoder().encode(payload) {
            defaults.set(data, forKey: payloadKey)
        } else {
            defaults.removeObject(forKey: payloadKey)
        }
    }

    static func read() -> SharedSchedulePayload? {
        guard let defaults = defaults(), let data = defaults.data(forKey: payloadKey) else { return nil }
        return try? JSONDecoder().decode(SharedSchedulePayload.self, from: data)
    }

    /// Rebuilds the same snapshot the app sees from the shared raw timetable cache.
    static func loadSnapshot(today: Date = Date()) -> ScheduleSnapshot? {
        guard let payload = read() else { return nil }
        let slots = parseTimetable(payload.raw)
        guard !slots.isEmpty else { return nil }
        let parsedTimes = payload.periodRaw.map { parsePeriodTimes($0) } ?? [:]
        let times = parsedTimes.isEmpty ? periodTimes : parsedTimes
        let originalCalendar = payload.calendarRaw.map { parseSemesterCalendar($0) }
        let fallbackStart = parseStartDateFromSchedule(payload.raw)
        let calendar: SemesterCalendar?
        if let original = originalCalendar, original.startDate != nil {
            calendar = original
        } else if let fallbackStart {
            calendar = SemesterCalendar(startDate: fallbackStart, totalWeeks: originalCalendar?.totalWeeks)
        } else {
            calendar = originalCalendar
        }
        return ScheduleSnapshot(
            slots: slots,
            times: times,
            calendar: calendar,
            fallbackWeek: payload.fallbackWeek
        )
    }
}
