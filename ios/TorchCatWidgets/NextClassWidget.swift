import SwiftUI
import WidgetKit

struct NextClassEntry: TimelineEntry {
    let date: Date
    let state: NextClassState
}

struct NextClassProvider: TimelineProvider {
    func placeholder(in context: Context) -> NextClassEntry {
        NextClassEntry(date: Date(), state: .classInfo(WidgetPreviewData.nextClass))
    }

    func getSnapshot(in context: Context, completion: @escaping (NextClassEntry) -> Void) {
        let now = Date()
        if context.isPreview {
            completion(NextClassEntry(date: now, state: .classInfo(WidgetPreviewData.nextClass)))
        } else {
            let snapshot = WidgetSnapshotStore.loadSnapshot(today: now)
            completion(NextClassEntry(date: now, state: SchedulePlanner.nextClassState(snapshot, now: now)))
        }
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<NextClassEntry>) -> Void) {
        let now = Date()
        let snapshot = WidgetSnapshotStore.loadSnapshot(today: now)
        let entries = WidgetTimelineBuilder.dates(snapshot: snapshot, now: now).map { date in
            NextClassEntry(date: date, state: SchedulePlanner.nextClassState(snapshot, now: date))
        }
        completion(Timeline(entries: entries, policy: WidgetTimelineBuilder.policy(snapshot: snapshot)))
    }
}

struct NextClassWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetKinds.nextClass, provider: NextClassProvider()) { entry in
            NextClassWidgetView(state: entry.state)
        }
        .configurationDisplayName("下一节")
        .description("显示下一节课的时间、教室和课程名")
        .supportedFamilies([.systemSmall])
        .contentMarginsDisabled()
    }
}

struct NextClassWidgetView: View {
    @Environment(\.colorScheme) private var colorScheme
    let state: NextClassState

    var body: some View {
        let p = WidgetPalette(dark: colorScheme == .dark)
        Group {
            switch normalizedState {
            case .classInfo(let info):
                classContent(info: info, p: p)
            case .semester(let phase):
                SemesterStateView(phase: phase, dark: colorScheme == .dark, style: .small)
            case .noSchedule:
                EmptyView()
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(for: .widget) { p.cardBg }
        .widgetURL(WidgetLinks.today)
    }

    private var normalizedState: NextClassState {
        if case .noSchedule = state {
            return .classInfo(NextClassUi(
                label: "下一节",
                timeText: "--:--",
                location: "",
                courseName: "暂无课表",
                ongoing: false
            ))
        }
        return state
    }

    private func classContent(info: NextClassUi, p: WidgetPalette) -> some View {
        let dot: Color
        let labelColor: Color
        if info.ongoing {
            dot = p.blue
            labelColor = p.blueText
        } else if info.label == "下一节" {
            dot = p.orange
            labelColor = p.muted
        } else {
            dot = p.grayDot
            labelColor = p.muted
        }
        return VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 6) {
                Circle().fill(dot).frame(width: 7, height: 7)
                Text(info.label)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(labelColor)
                    .lineLimit(1)
            }
            Spacer().frame(height: 14)
            Text(info.timeText)
                .font(.system(size: 40, weight: .semibold))
                .tracking(-1)
                .foregroundStyle(p.primary)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Spacer(minLength: 0)
            Text(info.location)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(p.primary)
                .lineLimit(1)
            Text(info.courseName)
                .font(.system(size: 12))
                .foregroundStyle(info.ongoing ? p.blueText : labelColor)
                .lineLimit(1)
                .padding(.top, 2)
        }
    }
}
