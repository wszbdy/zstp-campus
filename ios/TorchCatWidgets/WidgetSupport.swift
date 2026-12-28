import SwiftUI
import WidgetKit

enum WidgetColors {
    static func hex(_ value: UInt32) -> Color {
        Color(
            red: Double((value >> 16) & 0xFF) / 255.0,
            green: Double((value >> 8) & 0xFF) / 255.0,
            blue: Double(value & 0xFF) / 255.0
        )
    }
}

enum WidgetLinks {
    static let today = URL(string: "torchcat://today")!
}

/// Shared palette for the minimal native iOS widget look.
struct WidgetPalette {
    let dark: Bool

    var cardBg: Color { dark ? WidgetColors.hex(0x1C1C1E) : WidgetColors.hex(0xFFFFFF) }
    var insetBg: Color { dark ? WidgetColors.hex(0x2C2C2E) : WidgetColors.hex(0xF2F2F7) }
    var primary: Color { dark ? WidgetColors.hex(0xFFFFFF) : WidgetColors.hex(0x000000) }
    var sub: Color { dark ? WidgetColors.hex(0xAEAEB2) : WidgetColors.hex(0x636366) }
    var muted: Color { dark ? WidgetColors.hex(0xAEAEB2) : WidgetColors.hex(0x6C6C70) }
    var orange: Color { dark ? WidgetColors.hex(0xFF9F0A) : WidgetColors.hex(0xFF9500) }
    var blue: Color { dark ? WidgetColors.hex(0x0A84FF) : WidgetColors.hex(0x007AFF) }
    var blueText: Color { dark ? WidgetColors.hex(0x64D2FF) : WidgetColors.hex(0x0066CC) }
    var grayDot: Color { WidgetColors.hex(0x8E8E93) }
    var laterBar: Color { dark ? WidgetColors.hex(0x3A3A3C) : WidgetColors.hex(0xD1D1D6) }
    var green: Color { dark ? WidgetColors.hex(0x30D158) : WidgetColors.hex(0x34C759) }
}

struct WidgetTimelineBuilder {
    /// Future moments where the widget content can change: class start/end or midnight.
    static func dates(snapshot: ScheduleSnapshot?, now: Date) -> [Date] {
        guard let snapshot else { return [now] }
        var result = [now]
        var cursor = now
        let horizon = now.addingTimeInterval(8 * 24 * 3600)
        while result.count < 48 {
            let next = SchedulePlanner.nextBoundary(snapshot, now: cursor)
            guard next > cursor, next <= horizon else { break }
            result.append(next)
            cursor = next
        }
        return result
    }

    static func policy(snapshot: ScheduleSnapshot?) -> TimelineReloadPolicy {
        snapshot == nil ? .never : .atEnd
    }
}

enum WidgetPreviewData {
    static let nextClass = NextClassUi(
        label: "下一节",
        timeText: "10:25",
        location: "实训楼 302",
        courseName: "网页设计",
        ongoing: false
    )

    static let todayTimeline = TodayTimelineDay(
        weekdayTitle: "周一",
        subtitle: "第 17 周 · 还剩 5 节",
        courses: [
            previewCourse("网页设计", "实训楼 302", 10 * 60 + 25, 12 * 60, .ongoing),
            previewCourse("大学英语", "B105", 14 * 60, 15 * 60 + 35, .next),
            previewCourse("体育", "操场", 15 * 60 + 55, 17 * 60 + 30, .later),
            previewCourse("职业规划", "A305", 19 * 60, 20 * 60 + 35, .later),
            previewCourse("晚自习", "A201", 21 * 60, 21 * 60 + 45, .later),
        ],
        isNextDayPreview: false
    )

    private static func previewCourse(
        _ name: String,
        _ location: String,
        _ start: Int,
        _ end: Int,
        _ status: WidgetCourseStatus
    ) -> PlannedCourse {
        let slot = CourseSlot(
            name: name,
            teacher: "",
            location: location,
            weekday: 1,
            startPeriod: 1,
            endPeriod: 2,
            weeks: [],
            weekText: "",
            courseId: name,
            className: ""
        )
        return PlannedCourse(
            slot: slot,
            startText: formatClock(start),
            endText: formatClock(end),
            status: status,
            colorIndex: 0
        )
    }
}

/// Semester-level copy block used by both widgets (课上完了 / 下学期见).
struct SemesterStateView: View {
    enum Style: Equatable {
        case small
        case large
    }

    let phase: SemesterPhase
    let dark: Bool
    let style: Style

    var body: some View {
        let p = WidgetPalette(dark: dark)
        let finished = phase == .finished
        let accent = finished ? p.green : p.orange
        let label = finished ? "本学期" : "假期中"
        let big = finished ? "课上完了" : "下学期见"
        let bottom = finished ? "考试安排请看\n教务系统" : "导入新课表后\n自动恢复"

        Group {
            if style == .small {
                VStack(alignment: .leading, spacing: 0) {
                    labelRow(label: label, accent: accent, p: p)
                    Spacer().frame(height: 14)
                    Text(big)
                        .font(.system(size: 26, weight: .semibold))
                        .foregroundStyle(p.primary)
                        .lineLimit(2)
                    Spacer(minLength: 0)
                    Text(bottom)
                        .font(.system(size: 12))
                        .foregroundStyle(accent)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                }
            } else {
                VStack(alignment: .leading, spacing: 0) {
                    labelRow(label: label, accent: accent, p: p)
                    Spacer().frame(height: 14)
                    Text(big)
                        .font(.system(size: 26, weight: .semibold))
                        .foregroundStyle(p.primary)
                        .lineLimit(2)
                    Spacer(minLength: 0)
                    Text(bottom)
                        .font(.system(size: 12))
                        .foregroundStyle(accent)
                        .lineLimit(2)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(18)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(p.insetBg)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            }
        }
    }

    private func labelRow(label: String, accent: Color, p: WidgetPalette) -> some View {
        HStack(spacing: 6) {
            Circle().fill(accent).frame(width: 7, height: 7)
            Text(label)
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(accent)
        }
    }
}
