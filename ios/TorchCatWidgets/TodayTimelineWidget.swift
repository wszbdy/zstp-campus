import SwiftUI
import WidgetKit

struct TodayTimelineEntry: TimelineEntry {
    let date: Date
    let state: TodayTimelineState
}

struct TodayTimelineProvider: TimelineProvider {
    func placeholder(in context: Context) -> TodayTimelineEntry {
        TodayTimelineEntry(date: Date(), state: .day(WidgetPreviewData.todayTimeline))
    }

    func getSnapshot(in context: Context, completion: @escaping (TodayTimelineEntry) -> Void) {
        let now = Date()
        if context.isPreview {
            completion(TodayTimelineEntry(date: now, state: .day(WidgetPreviewData.todayTimeline)))
        } else {
            let snapshot = WidgetSnapshotStore.loadSnapshot(today: now)
            completion(TodayTimelineEntry(date: now, state: SchedulePlanner.todayTimelineState(snapshot, now: now)))
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<TodayTimelineEntry>) -> Void) {
        let now = Date()
        let snapshot = WidgetSnapshotStore.loadSnapshot(today: now)
        let entries = WidgetTimelineBuilder.dates(snapshot: snapshot, now: now).map { date in
            TodayTimelineEntry(date: date, state: SchedulePlanner.todayTimelineState(snapshot, now: date))
        }
        completion(Timeline(entries: entries, policy: WidgetTimelineBuilder.policy(snapshot: snapshot)))
    }
}

struct TodayTimelineWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetKinds.todayTimeline, provider: TodayTimelineProvider()) { entry in
            TodayTimelineWidgetView(state: entry.state)
        }
        .configurationDisplayName("今日时间线")
        .description("显示今天的课程时间线")
        .supportedFamilies([.systemLarge])
        .contentMarginsDisabled()
    }
}

struct TodayTimelineWidgetView: View {
    @Environment(\.colorScheme) private var colorScheme
    let state: TodayTimelineState

    var body: some View {
        let p = WidgetPalette(dark: colorScheme == .dark)
        Group {
            switch state {
            case .day(let day):
                dayView(day, p: p)
            case .semester(let phase, let week):
                semesterView(phase: phase, week: week, p: p)
            case .noSchedule:
                noScheduleView(p: p)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(for: .widget) { p.cardBg }
        .widgetURL(WidgetLinks.today)
    }

    private func header(_ title: String, _ subtitle: String, p: WidgetPalette, bottom: CGFloat) -> some View {
        HStack(alignment: .lastTextBaseline) {
            Text(title)
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(p.primary)
                .lineLimit(1)
            Spacer(minLength: 8)
            Text(subtitle)
                .font(.system(size: 12))
                .foregroundStyle(p.muted)
                .lineLimit(1)
        }
        .padding(.horizontal, 8)
        .padding(.top, 4)
        .padding(.bottom, bottom)
    }

    @ViewBuilder
    private func dayView(_ day: TodayTimelineDay, p: WidgetPalette) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            header(day.weekdayTitle, day.subtitle, p: p, bottom: day.isNextDayPreview ? 10 : 8)
            if day.isNextDayPreview {
                previewRows(day, p: p)
            } else {
                normalRows(day, p: p)
            }
        }
        .frame(maxHeight: .infinity, alignment: .top)
    }

    @ViewBuilder
    private func normalRows(_ day: TodayTimelineDay, p: WidgetPalette) -> some View {
        let shown = Array(day.courses.prefix(4))
        let extra = max(0, day.courses.count - 4)
        VStack(alignment: .leading, spacing: 4) {
            ForEach(shown.indices, id: \.self) { index in
                NormalCourseRow(course: shown[index], p: p)
            }
            Spacer(minLength: 0)
            if extra > 0 {
                Text("还有 \(extra) 节")
                    .font(.system(size: 12))
                    .foregroundStyle(p.muted)
                    .padding(.horizontal, 8)
                    .padding(.top, 4)
            }
        }
    }

    @ViewBuilder
    private func previewRows(_ day: TodayTimelineDay, p: WidgetPalette) -> some View {
        let shown = Array(day.courses.prefix(4))
        let extra = max(0, day.courses.count - 4)
        VStack(alignment: .leading, spacing: 6) {
            ForEach(shown.indices, id: \.self) { index in
                PreviewCourseRow(course: shown[index], p: p)
            }
            Spacer(minLength: 0)
            if extra > 0 {
                Text("还有 \(extra) 节")
                    .font(.system(size: 12))
                    .foregroundStyle(p.muted)
                    .padding(.horizontal, 8)
                    .padding(.top, 4)
            } else {
                Text(previewSummary(day))
                    .font(.system(size: 12))
                    .foregroundStyle(p.muted)
                    .padding(.horizontal, 8)
                    .padding(.top, 4)
            }
        }
    }

    private func previewSummary(_ day: TodayTimelineDay) -> String {
        let weekday = day.weekdayTitle.replacingOccurrences(of: "没课", with: "")
        let lastEnd = day.courses.map { $0.endText }.max() ?? ""
        return "\(weekday)共 \(day.courses.count) 门课，\(lastEnd) 结束"
    }

    @ViewBuilder
    private func semesterView(phase: SemesterPhase, week: Int?, p: WidgetPalette) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            header(SchedulePlanner.weekdayName(Date()), semesterSubtitle(phase: phase, week: week), p: p, bottom: 10)
            SemesterStateView(phase: phase, dark: colorScheme == .dark, style: .large)
        }
        .frame(maxHeight: .infinity, alignment: .top)
    }

    private func semesterSubtitle(phase: SemesterPhase, week: Int?) -> String {
        guard phase == .finished else { return "假期中" }
        return week.map { "第 \($0) 周" } ?? "本学期"
    }

    @ViewBuilder
    private func noScheduleView(p: WidgetPalette) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            header(SchedulePlanner.weekdayName(Date()), "暂无课表", p: p, bottom: 10)
            Text("打开 App 导入课表")
                .font(.system(size: 14))
                .foregroundStyle(p.muted)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
        }
        .frame(maxHeight: .infinity, alignment: .top)
    }
}

private struct NormalCourseRow: View {
    let course: PlannedCourse
    let p: WidgetPalette

    private var barColor: Color {
        switch course.status {
        case .ongoing: return p.blue
        case .next: return p.orange
        case .later: return p.laterBar
        }
    }

    private var subtitle: String {
        let location = course.slot.location.trimmingCharacters(in: .whitespacesAndNewlines)
        let suffix: String?
        switch course.status {
        case .ongoing: suffix = "上课中"
        case .next: suffix = "下一节"
        case .later: suffix = nil
        }
        return [location.isEmpty ? nil : location, suffix].compactMap { $0 }.joined(separator: " · ")
    }

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(course.startText)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(p.primary)
                    .lineLimit(1)
                Text(course.endText)
                    .font(.system(size: 12))
                    .foregroundStyle(p.sub)
                    .lineLimit(1)
            }
            .frame(width: 42, alignment: .leading)

            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(barColor)
                .frame(width: 4, height: 38)

            VStack(alignment: .leading, spacing: 0) {
                Text(course.slot.name)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(p.primary)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.system(size: 12))
                    .foregroundStyle(p.sub)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .padding(12)
        .background(course.status == .ongoing ? p.insetBg : p.cardBg)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

private struct PreviewCourseRow: View {
    let course: PlannedCourse
    let p: WidgetPalette

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            Text(course.startText)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(p.primary)
                .lineLimit(1)
                .frame(width: 44, alignment: .leading)
            VStack(alignment: .leading, spacing: 0) {
                Text(course.slot.name)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(p.primary)
                    .lineLimit(1)
                Text(course.slot.location)
                    .font(.system(size: 12))
                    .foregroundStyle(p.sub)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 14)
        .padding(.horizontal, 14)
        .background(p.insetBg)
        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}
