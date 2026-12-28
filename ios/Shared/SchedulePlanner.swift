import Foundation

enum SemesterPhase: Equatable {
    case normal
    case finished
    case vacation
}

enum WidgetCourseStatus: Equatable {
    case ongoing
    case next
    case later
}

struct PlannedCourse: Equatable {
    let slot: CourseSlot
    let startText: String
    let endText: String
    let status: WidgetCourseStatus
    let colorIndex: Int
}

struct NextClassUi: Equatable {
    let label: String
    let timeText: String
    let location: String
    let courseName: String
    let ongoing: Bool
}

enum NextClassState: Equatable {
    case classInfo(NextClassUi)
    case semester(SemesterPhase)
    case noSchedule
}

struct TodayTimelineDay: Equatable {
    let weekdayTitle: String
    let subtitle: String
    let courses: [PlannedCourse]
    let isNextDayPreview: Bool
}

enum TodayTimelineState: Equatable {
    case day(TodayTimelineDay)
    case semester(phase: SemesterPhase, week: Int?)
    case noSchedule
}

struct ScheduleSnapshot: Equatable {
    let slots: [CourseSlot]
    let times: [Int: PeriodTime]
    let calendar: SemesterCalendar?
    let fallbackWeek: Int

    init(slots: [CourseSlot], times: [Int: PeriodTime], calendar: SemesterCalendar?, fallbackWeek: Int = 1) {
        self.slots = slots
        self.times = times
        self.calendar = calendar
        self.fallbackWeek = fallbackWeek
    }
}

/// Pure schedule planner shared by the iOS app and the WidgetKit extension.
/// Mirrors Android's SchedulePlanner so both platforms agree on every state.
enum SchedulePlanner {
    static let defaultTotalWeeks = 20
    private static let weekdayNames = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]

    static func weekdayName(_ date: Date) -> String {
        let index = min(max(DateUtil.weekdayMondayFirst(date) - 1, 0), weekdayNames.count - 1)
        return weekdayNames[index]
    }

    static func slotsForDay(_ slots: [CourseSlot], weekday: Int, week: Int) -> [CourseSlot] {
        slots
            .filter { $0.weekday == weekday && ($0.weeks.isEmpty || $0.weeks.contains(week)) }
            .sorted { a, b in
                a.startPeriod != b.startPeriod ? a.startPeriod < b.startPeriod : a.endPeriod < b.endPeriod
            }
    }

    static func totalWeeks(_ snapshot: ScheduleSnapshot) -> Int {
        let calendarWeeks = snapshot.calendar?.totalWeeks ?? 0
        let maxSlotWeek = snapshot.slots.flatMap { $0.weeks }.max() ?? 0
        let total = max(calendarWeeks, maxSlotWeek)
        return total > 0 ? total : defaultTotalWeeks
    }

    static func semesterPhase(_ snapshot: ScheduleSnapshot?, now: Date) -> SemesterPhase? {
        guard let snapshot, !snapshot.slots.isEmpty else { return nil }
        let resolver = WeekResolver(snapshot: snapshot, today: DateUtil.startOfDay(now))
        return phaseInternal(snapshot, resolver, now)
    }

    /// True after finals week or once no course remains from now until the end of the term.
    /// Requires a calendar start date so pre-term dates are never mistaken for "semester over".
    static func isSemesterOver(_ snapshot: ScheduleSnapshot?, now: Date) -> Bool {
        guard let snapshot, !snapshot.slots.isEmpty, snapshot.calendar?.startDate != nil else { return false }
        let today = DateUtil.startOfDay(now)
        let resolver = WeekResolver(snapshot: snapshot, today: today)
        if resolver.rawWeek(today) < 1 { return false }
        return phaseInternal(snapshot, resolver, now) != .normal
    }

    static func nextClassState(_ snapshot: ScheduleSnapshot?, now: Date) -> NextClassState {
        guard let snapshot, !snapshot.slots.isEmpty else { return .noSchedule }
        let today = DateUtil.startOfDay(now)
        let resolver = WeekResolver(snapshot: snapshot, today: today)
        let phase = phaseInternal(snapshot, resolver, now)
        if phase != .normal { return .semester(phase) }

        let times = timesOf(snapshot)
        let nowMinutes = minutesOfDay(now)
        let active = resolver.activeSlots(today)

        if let ongoing = active.first(where: { isOngoing(courseTimeRange($0, times), nowMinutes) }),
           let range = courseTimeRange(ongoing, times) {
            return .classInfo(NextClassUi(
                label: "上课中 · 下课",
                timeText: formatClock(range.end),
                location: ongoing.location,
                courseName: ongoing.name,
                ongoing: true
            ))
        }

        if let upcoming = active.first(where: { slot in
            guard let range = courseTimeRange(slot, times) else { return true }
            return nowMinutes < range.start
        }) {
            let range = courseTimeRange(upcoming, times)
            return .classInfo(NextClassUi(
                label: "下一节",
                timeText: range.map { formatClock($0.start) } ?? "第\(upcoming.startPeriod)节",
                location: upcoming.location,
                courseName: upcoming.name,
                ongoing: false
            ))
        }

        guard let next = nextDayWithClasses(resolver, DateUtil.addDays(today, 1)),
              let slot = next.1.first
        else { return .semester(.finished) }
        let date = next.0
        let daySlots = next.1

        let range = courseTimeRange(slot, times)
        let daysAway = DateUtil.daysBetween(today, date)
        let sameWeek = resolver.rawWeek(date) == resolver.rawWeek(today)
        let nextWeek = resolver.rawWeek(date) == resolver.rawWeek(today) + 1
        let label: String
        if daysAway == 1 {
            label = "明天第一节"
        } else if sameWeek {
            label = "\(weekdayName(date))第一节"
        } else if nextWeek {
            label = "下\(weekdayName(date))第一节"
        } else {
            label = "第\(resolver.rawWeek(date))周\(weekdayName(date))"
        }
        return .classInfo(NextClassUi(
            label: label,
            timeText: range.map { formatClock($0.start) } ?? "第\(slot.startPeriod)节",
            location: slot.location,
            courseName: slot.name,
            ongoing: false
        ))
    }

    static func todayTimelineState(_ snapshot: ScheduleSnapshot?, now: Date) -> TodayTimelineState {
        guard let snapshot, !snapshot.slots.isEmpty else { return .noSchedule }
        let today = DateUtil.startOfDay(now)
        let resolver = WeekResolver(snapshot: snapshot, today: today)
        let phase = phaseInternal(snapshot, resolver, now)
        let rawToday = resolver.rawWeek(today)
        let weekToday = (1...resolver.totalWeeks).contains(rawToday) ? rawToday : nil
        if phase != .normal { return .semester(phase: phase, week: weekToday) }

        let times = timesOf(snapshot)
        let nowMinutes = minutesOfDay(now)
        let active = resolver.activeSlots(today)
        let remaining: [RemainingCourse] = active.compactMap { slot in
            let range = courseTimeRange(slot, times)
            if isEnded(range, nowMinutes) { return nil }
            return RemainingCourse(slot: slot, range: range, ongoing: isOngoing(range, nowMinutes))
        }

        if !remaining.isEmpty {
            let firstUpcomingIndex = remaining.firstIndex(where: { !$0.ongoing })
            let planned = remaining.enumerated().map { index, item -> PlannedCourse in
                let status: WidgetCourseStatus
                if item.ongoing {
                    status = .ongoing
                } else if index == firstUpcomingIndex {
                    status = .next
                } else {
                    status = .later
                }
                return PlannedCourse(
                    slot: item.slot,
                    startText: startText(item.slot, item.range),
                    endText: endText(item.slot, item.range),
                    status: status,
                    colorIndex: courseColorIndex(item.slot.name)
                )
            }
            return .day(TodayTimelineDay(
                weekdayTitle: weekdayName(today),
                subtitle: "第 \(rawToday) 周 · 还剩 \(planned.count) 节",
                courses: planned,
                isNextDayPreview: false
            ))
        }

        guard let next = nextDayWithClasses(resolver, DateUtil.addDays(today, 1)) else {
            return .semester(phase: .finished, week: weekToday)
        }
        let date = next.0
        let daySlots = next.1
        let planned = daySlots.map { slot -> PlannedCourse in
            let range = courseTimeRange(slot, times)
            return PlannedCourse(
                slot: slot,
                startText: startText(slot, range),
                endText: endText(slot, range),
                status: .later,
                colorIndex: courseColorIndex(slot.name)
            )
        }
        return .day(TodayTimelineDay(
            weekdayTitle: "\(weekdayName(today))没课",
            subtitle: "下次上课 · \(weekdayName(date))",
            courses: planned,
            isNextDayPreview: true
        ))
    }

    /// Next moment the widget content can change: a class start/end today, or the next midnight.
    static func nextBoundary(_ snapshot: ScheduleSnapshot?, now: Date) -> Date {
        let today = DateUtil.startOfDay(now)
        let nextMidnight = DateUtil.addDays(today, 1)
        guard let snapshot, !snapshot.slots.isEmpty else { return nextMidnight }
        let resolver = WeekResolver(snapshot: snapshot, today: today)
        if phaseInternal(snapshot, resolver, now) != .normal { return nextMidnight }

        let times = timesOf(snapshot)
        var candidates: [Date] = []
        for slot in resolver.activeSlots(today) {
            guard let range = courseTimeRange(slot, times) else { continue }
            let start = dateAtMinutes(today, range.start)
            let end = dateAtMinutes(today, range.end)
            if start > now { candidates.append(start) }
            if end > now { candidates.append(end) }
        }
        candidates.append(nextMidnight)
        return candidates.filter { $0 > now }.min() ?? nextMidnight
    }

    /// Stable palette index for a course name (FNV-1a; not used by the minimal iOS design yet).
    static func courseColorIndex(_ courseName: String) -> Int {
        var hash: UInt32 = 0x811c9dc5
        for byte in courseName.trimmingCharacters(in: .whitespaces).utf8 {
            hash ^= UInt32(byte)
            hash = hash &* 0x01000193
        }
        return Int(hash % 3)
    }

    private static func timesOf(_ snapshot: ScheduleSnapshot) -> [Int: PeriodTime] {
        snapshot.times.isEmpty ? periodTimes : snapshot.times
    }

    private static func startText(_ slot: CourseSlot, _ range: (start: Int, end: Int)?) -> String {
        range.map { formatClock($0.start) } ?? "第\(slot.startPeriod)节"
    }

    private static func endText(_ slot: CourseSlot, _ range: (start: Int, end: Int)?) -> String {
        range.map { formatClock($0.end) } ?? "第\(slot.endPeriod)节"
    }

    private static func isOngoing(_ range: (start: Int, end: Int)?, _ nowMinutes: Int) -> Bool {
        guard let range else { return false }
        return nowMinutes >= range.start && nowMinutes < range.end
    }

    private static func isEnded(_ range: (start: Int, end: Int)?, _ nowMinutes: Int) -> Bool {
        guard let range else { return false }
        return nowMinutes >= range.end
    }

    private static func dateAtMinutes(_ day: Date, _ minutes: Int) -> Date {
        DateUtil.calendar.date(byAdding: .minute, value: minutes, to: DateUtil.startOfDay(day)) ?? day
    }

    private static func phaseInternal(_ snapshot: ScheduleSnapshot, _ resolver: WeekResolver, _ now: Date) -> SemesterPhase {
        let today = DateUtil.startOfDay(now)
        if let start = snapshot.calendar?.startDate, today < start { return .vacation }
        let week = resolver.rawWeek(today)
        if week < 1 || week > resolver.totalWeeks { return .vacation }

        let times = timesOf(snapshot)
        let nowMinutes = minutesOfDay(now)
        let remainsToday = resolver.activeSlots(today).contains { slot in
            !isEnded(courseTimeRange(slot, times), nowMinutes)
        }
        if remainsToday { return .normal }
        return nextDayWithClasses(resolver, DateUtil.addDays(today, 1)) != nil ? .normal : .finished
    }

    private static func nextDayWithClasses(_ resolver: WeekResolver, _ startDate: Date) -> (Date, [CourseSlot])? {
        var date = DateUtil.startOfDay(startDate)
        let maxDays = resolver.totalWeeks * 7 + 7
        var checked = 0
        while checked < maxDays {
            let week = resolver.rawWeek(date)
            if week > resolver.totalWeeks { return nil }
            if week >= 1 {
                let slots = resolver.activeSlots(date)
                if !slots.isEmpty { return (date, slots) }
            }
            date = DateUtil.addDays(date, 1)
            checked += 1
        }
        return nil
    }

    fileprivate static func floorDiv(_ a: Int, _ b: Int) -> Int {
        let q = a / b
        return (a % b != 0 && (a < 0) != (b < 0)) ? q - 1 : q
    }

    private struct RemainingCourse {
        let slot: CourseSlot
        let range: (start: Int, end: Int)?
        let ongoing: Bool
    }

    private struct WeekResolver {
        let snapshot: ScheduleSnapshot
        let totalWeeks: Int
        private let startDate: Date?
        private let baseWeek: Int
        private let baseMonday: Date

        init(snapshot: ScheduleSnapshot, today: Date) {
            self.snapshot = snapshot
            self.totalWeeks = SchedulePlanner.totalWeeks(snapshot)
            self.startDate = snapshot.calendar?.startDate
            self.baseWeek = min(max(snapshot.fallbackWeek, 1), totalWeeks)
            self.baseMonday = DateUtil.mondayOfWeek(containing: today)
        }

        func rawWeek(_ date: Date) -> Int {
            if let startDate {
                return SchedulePlanner.floorDiv(DateUtil.daysBetween(startDate, date), 7) + 1
            }
            let days = DateUtil.daysBetween(baseMonday, date)
            return baseWeek + SchedulePlanner.floorDiv(days, 7)
        }

        func activeSlots(_ date: Date) -> [CourseSlot] {
            let week = rawWeek(date)
            if week < 1 || week > totalWeeks { return [] }
            let weekday = DateUtil.weekdayMondayFirst(date)
            return snapshot.slots
                .filter { $0.weekday == weekday && ($0.weeks.isEmpty || $0.weeks.contains(week)) }
                .sorted { a, b in
                    a.startPeriod != b.startPeriod ? a.startPeriod < b.startPeriod : a.endPeriod < b.endPeriod
                }
        }
    }
}
