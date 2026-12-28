import Foundation
import WidgetKit

/// Mirrors the app's current-term timetable into the App Group snapshot and asks WidgetKit to reload.
enum WidgetSync {
    static let nextClassKind = WidgetKinds.nextClass
    static let todayTimelineKind = WidgetKinds.todayTimeline

    static func refreshFromCurrentTermCache() {
        let store = JwStore()
        let term = academicTerm(of: Date())
        if let cached = store.loadScheduleRaw(term: term) {
            let payload = SharedSchedulePayload(
                raw: cached.raw,
                periodRaw: cached.periodRaw,
                calendarRaw: cached.calendarRaw,
                fallbackWeek: store.lastSelectedWeek ?? 1,
                updatedAt: Date().timeIntervalSince1970
            )
            WidgetSnapshotStore.write(payload)
        } else {
            WidgetSnapshotStore.write(nil)
        }
        WidgetCenter.shared.reloadTimelines(ofKind: nextClassKind)
        WidgetCenter.shared.reloadTimelines(ofKind: todayTimelineKind)
    }
}
