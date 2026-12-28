import SwiftUI

struct TodayView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @State private var now = Date()

    private var times: [Int: PeriodTime] {
        if case .success(let state) = vm.todayScheduleState, !state.periodTimes.isEmpty {
            return state.periodTimes
        }
        return periodTimes
    }

    private var todaySlots: [CourseSlot] {
        guard case .success(let state) = vm.todayScheduleState else { return [] }
        let weekday = DateUtil.weekdayMondayFirst(vm.today)
        return state.slots
            .filter { $0.weekday == weekday && ($0.weeks.isEmpty || $0.weeks.contains(vm.todayWeek)) }
            .sorted { $0.startPeriod < $1.startPeriod }
    }

    private var nowMinutes: Int { minutesOfDay(now) }

    private var heroSlot: (slot: CourseSlot, state: CourseTimeState)? {
        let slots = todaySlots
        if let current = slots.first(where: { courseTimeState($0, nowMinutes: nowMinutes, times: times) == .ongoing }) {
            return (current, .ongoing)
        }
        if let next = slots.first(where: { courseTimeState($0, nowMinutes: nowMinutes, times: times) == .upcoming }) {
            return (next, .upcoming)
        }
        return nil
    }

    private var timeSpan: (start: Int, end: Int)? {
        let ranges = todaySlots.compactMap { courseTimeRange($0, times) }
        guard let first = ranges.min(by: { $0.start < $1.start }),
              let last = ranges.max(by: { $0.end < $1.end })
        else { return nil }
        return (first.start, last.end)
    }

    private var semesterOver: Bool {
        guard case .success(let state) = vm.todayScheduleState else { return false }
        let snapshot = ScheduleSnapshot(
            slots: state.slots,
            times: state.periodTimes.isEmpty ? periodTimes : state.periodTimes,
            calendar: state.calendar,
            fallbackWeek: vm.todayWeek
        )
        return SchedulePlanner.isSemesterOver(snapshot, now: now)
    }

    private var weekPill: (text: String, color: Color)? {
        guard case .success = vm.todayScheduleState else { return nil }
        let notCurrent = vm.todayCurrentWeek != nil && vm.todayWeek != vm.todayCurrentWeek
        if notCurrent {
            return ("非本周 · 第 \(vm.todayWeek) 周", c.warning)
        }
        if vm.todayCurrentWeek != nil {
            return ("本周 · 第 \(vm.todayWeek) 周", c.brand)
        }
        return ("第 \(vm.todayWeek) 周", c.brand)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: CdsSpace.xs) {
                        Text(dateTitle(vm.today))
                            .font(.system(size: CdsType.bodySm))
                            .foregroundStyle(c.inkSecondary)
                        Text("今日课程")
                            .font(.system(size: CdsType.display, weight: .bold))
                            .foregroundStyle(c.ink)
                    }
                    Spacer()
                    if !semesterOver, let pill = weekPill {
                        CdsPill(text: pill.text, color: pill.color)
                        Spacer().frame(width: CdsSpace.sm)
                    }
                    Button {
                        vm.importSchedule()
                    } label: {
                        Text("+")
                            .font(.system(size: 22, weight: .medium))
                            .foregroundStyle(c.brand)
                            .frame(width: 40, height: 40)
                            .background(c.s2)
                            .clipShape(Circle())
                    }
                    .buttonStyle(CdsTapStyle())
                }

                Spacer().frame(height: CdsSpace.sm)
                switch vm.todayScheduleState {
                case .success:
                    successContent
                case .empty:
                    EmptyStateCard(
                        title: "尚未导入课表",
                        message: "导入正方教务课表后，这里会按当前时间显示正在上的课、下一节提醒和今日时间线。",
                        actionTitle: "导入课表",
                        action: { vm.importSchedule() }
                    )
                case .loading:
                    CdsCard {
                        Text("正在从正方教务导入全学期课表…")
                            .font(.system(size: CdsType.body))
                            .foregroundStyle(c.inkSecondary)
                    }
                case .needsLogin:
                    EmptyStateCard(
                        title: "登录状态已失效",
                        message: "重新登录教务后重新导入课表。",
                        actionTitle: "登录教务",
                        action: { vm.openLogin { vm.importSchedule() } }
                    )
                case .error(let message):
                    EmptyStateCard(
                        title: "导入失败",
                        message: message,
                        actionTitle: "重试",
                        action: { vm.importSchedule() }
                    )
                }
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .task {
            while !Task.isCancelled {
                now = Date()
                try? await Task.sleep(nanoseconds: 20_000_000_000)
            }
        }
    }

    @ViewBuilder
    private var successContent: some View {
        if semesterOver {
            CdsCard {
                Text("本学期所有课程已结束，尽情享受假期吧")
                    .font(.system(size: CdsType.titleLg, weight: .semibold))
                    .foregroundStyle(c.ink)
            }
        } else {
            let slots = todaySlots
            HStack(alignment: .center) {
                Text("\(slots.count) 节课")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
                Spacer()
                if let span = timeSpan {
                    Text("\(formatClock(span.start)) - \(formatClock(span.end))")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.inkSecondary)
                }
            }
            Spacer().frame(height: CdsSpace.lg)

            if slots.isEmpty {
                CdsCard {
                    Text("今天没有课程")
                        .font(.system(size: CdsType.titleLg, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Spacer().frame(height: CdsSpace.xs)
                    Text("按课表第 \(vm.todayWeek) 周显示，可在「课表」页左右滑动切换周次。")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.muted)
                }
            } else if let hero = heroSlot {
                HeroCourseCard(slot: hero.slot, state: hero.state, nowMinutes: nowMinutes, times: times)
            } else {
                CdsCard {
                    Text("今日课程已结束")
                        .font(.system(size: CdsType.titleLg, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Spacer().frame(height: CdsSpace.xs)
                    Text("今天 \(slots.count) 节课都上完了，早点休息。")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.muted)
                }
            }

            if !slots.isEmpty {
                Spacer().frame(height: CdsSpace.xl)
                HStack(spacing: 0) {
                    Hairline().frame(maxWidth: .infinity)
                    Text("现在")
                        .font(.system(size: CdsType.bodySm, weight: .semibold))
                        .foregroundStyle(c.ink)
                        .padding(.horizontal, CdsSpace.md)
                    Hairline().frame(maxWidth: .infinity)
                }
                Spacer().frame(height: CdsSpace.md)
                let nextSlot = slots.first { courseTimeState($0, nowMinutes: nowMinutes, times: times) == .upcoming }
                VStack(spacing: CdsSpace.sm) {
                    ForEach(slots) { slot in
                        let slotState = courseTimeState(slot, nowMinutes: nowMinutes, times: times)
                        TodayCourseRow(
                            slot: slot,
                            state: slotState,
                            isNext: nextSlot != nil && slot == nextSlot && slotState == .upcoming,
                            times: times
                        )
                    }
                }
                Spacer().frame(height: CdsSpace.sm)
                Text("课程状态按当前时间自动判断（每 20 秒刷新）；课表数据来自正方教务本地缓存。")
                    .font(.system(size: CdsType.caption))
                    .foregroundStyle(c.muted)
            }
        }
    }
}

private struct HeroCourseCard: View {
    @Environment(\.cds) private var c
    let slot: CourseSlot
    let state: CourseTimeState
    let nowMinutes: Int
    let times: [Int: PeriodTime]

    var body: some View {
        let range = courseTimeRange(slot, times)
        let ongoing = state == .ongoing
        let statusText = ongoing ? "正在上课" : "即将开始"
        let countdown: String? = {
            guard let range else { return nil }
            if ongoing {
                return "还剩 \(formatDurationMinutes(minutesUntil(start: range.end, now: nowMinutes))) 下课"
            }
            return "还有 \(formatDurationMinutes(minutesUntil(start: range.start, now: nowMinutes))) 上课"
        }()
        let progress: Double? = ongoing ? courseProgress(slot, nowMinutes: nowMinutes, times: times) : nil

        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Circle()
                    .fill(Color.white.opacity(0.9))
                    .frame(width: 8, height: 8)
                Spacer().frame(width: CdsSpace.sm)
                Text(statusText)
                    .font(.system(size: CdsType.body, weight: .semibold))
                    .foregroundStyle(Color.white)
                Spacer()
                if let countdown {
                    Text(countdown)
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(Color.white.opacity(0.9))
                }
            }
            Spacer().frame(height: CdsSpace.lg)
            Text(slot.name)
                .font(.system(size: 24, weight: .bold))
                .foregroundStyle(Color.white)
                .lineSpacing(4)
            Spacer().frame(height: CdsSpace.md)
            HStack(alignment: .center) {
                let timeLabel = range.map { "\(formatClock($0.start))-\(formatClock($0.end))" }
                    ?? "第\(slot.startPeriod)-\(slot.endPeriod)节"
                Text(timeLabel)
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(Color.white.opacity(0.92))
                Spacer().frame(width: CdsSpace.sm)
                Text("第\(slot.startPeriod)-\(slot.endPeriod)节")
                    .font(.system(size: CdsType.caption, weight: .semibold))
                    .foregroundStyle(Color.white)
                    .padding(.horizontal, CdsSpace.sm)
                    .padding(.vertical, 3)
                    .background(Color.white.opacity(0.18))
                    .clipShape(Capsule())
            }
            let sub = [slot.location, slot.teacher].filter { !$0.isEmpty }.joined(separator: " · ")
            if !sub.isEmpty {
                Spacer().frame(height: CdsSpace.sm)
                Text(sub)
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(Color.white.opacity(0.88))
            }
            if let progress {
                Spacer().frame(height: CdsSpace.lg)
                HStack(alignment: .center, spacing: CdsSpace.sm) {
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.white.opacity(0.28))
                            Capsule().fill(Color.white).frame(width: geo.size.width * progress)
                        }
                    }
                    .frame(height: 5)
                    Text("\(Int((progress * 100).rounded()))%")
                        .font(.system(size: CdsType.caption, weight: .semibold))
                        .foregroundStyle(Color.white)
                }
            }
        }
        .padding(CdsSpace.xl)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            LinearGradient(
                colors: [c.brand, c.brand.opacity(0.86)],
                startPoint: .top,
                endPoint: .bottom
            )
        )
        .clipShape(RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous))
    }
}

private struct TodayCourseRow: View {
    @Environment(\.cds) private var c
    let slot: CourseSlot
    let state: CourseTimeState?
    let isNext: Bool
    let times: [Int: PeriodTime]

    var body: some View {
        let range = courseTimeRange(slot, times)
        let ended = state == .ended
        let ongoing = state == .ongoing
        let nameColor: Color = ended ? c.muted : (ongoing ? c.brand : c.ink)
        HStack(alignment: .top, spacing: CdsSpace.sm) {
            VStack(alignment: .leading, spacing: 0) {
                Text(range.map { formatClock($0.start) } ?? "\(slot.startPeriod)节")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundStyle(ended ? c.muted : c.ink)
                if let range {
                    Text(formatClock(range.end))
                        .font(.system(size: 11))
                        .foregroundStyle(c.muted)
                }
            }
            .frame(width: 48, alignment: .leading)

            CdsCard(padding: CdsSpace.md) {
                HStack(alignment: .center, spacing: CdsSpace.sm) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(slot.name)
                            .font(.system(size: CdsType.title, weight: .semibold))
                            .foregroundStyle(nameColor)
                            .lineSpacing(3)
                        let sub = [slot.location, slot.teacher].filter { !$0.isEmpty }.joined(separator: " · ")
                        if !sub.isEmpty {
                            Spacer().frame(height: 3)
                            Text(sub)
                                .font(.system(size: CdsType.bodySm))
                                .foregroundStyle(c.inkSecondary)
                        }
                        if !slot.weekText.isEmpty {
                            Spacer().frame(height: 3)
                            Text(slot.weekText)
                                .font(.system(size: CdsType.caption))
                                .foregroundStyle(c.muted)
                        }
                    }
                    Spacer(minLength: 0)
                    statusPill(ended: ended, ongoing: ongoing)
                }
            }
            .opacity(ended ? 0.55 : 1.0)
        }
    }

    @ViewBuilder
    private func statusPill(ended: Bool, ongoing: Bool) -> some View {
        if ended {
            CdsPill(text: "已结束", color: c.muted)
        } else if ongoing {
            CdsPill(text: "进行中", color: c.brand)
        } else if isNext {
            CdsPill(text: "下一节", color: c.success)
        }
    }
}
