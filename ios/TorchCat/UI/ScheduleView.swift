import SwiftUI

struct ScheduleView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @State private var showCalendar = false
    @State private var pickedDate: Date?
    @State private var pagerWeek = 1

    private var success: ScheduleSuccess? {
        if case .success(let state) = vm.scheduleState { return state }
        return nil
    }

    private var weekStart: Date {
        if let start = success?.calendar?.startDate {
            return DateUtil.addDays(start, (vm.week - 1) * 7)
        }
        return DateUtil.mondayOfWeek(containing: vm.today)
    }

    private var days: [Date] {
        (0..<7).map { DateUtil.addDays(weekStart, $0) }
    }

    private var highlightDate: Date? {
        if let picked = pickedDate, days.contains(where: { DateUtil.isSameDay($0, picked) }) {
            return picked
        }
        if days.contains(where: { DateUtil.isSameDay($0, vm.today) }) {
            return vm.today
        }
        return nil
    }

    private var maxWeek: Int {
        guard let success else { return 1 }
        let fromSlots = success.slots.flatMap { $0.weeks }.max() ?? 16
        return max(1, fromSlots)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                header
                Spacer().frame(height: CdsSpace.xs)
                Text(subtitle)
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)

                Spacer().frame(height: CdsSpace.lg)
                weekHeaderCard

                if showCalendar {
                    calendarSection
                        .transition(.opacity.combined(with: .move(edge: .top)))
                }

                Spacer().frame(height: CdsSpace.lg)
                stateContent
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .onAppear {
            syncPagerFromViewModel()
        }
        .onChange(of: vm.week) { _, newValue in
            let target = clampWeek(newValue)
            if pagerWeek != target {
                pagerWeek = target
            }
        }
        .onChange(of: maxWeek) { _, _ in
            syncPagerFromViewModel()
        }
    }

    private var subtitle: String {
        if let success {
            return "\(success.term.label) · \(success.slots.count) 条课程"
        }
        return "整学期课表 · 正方教务"
    }

    private var schedulePill: (text: String, color: Color) {
        switch vm.scheduleState {
        case .success:
            let notCurrent = vm.currentWeek != nil && vm.week != vm.currentWeek
            let label: String
            if notCurrent {
                label = "非本周 · 第 \(vm.week) 周"
            } else if vm.currentWeek != nil {
                label = "本周 · 第 \(vm.week) 周"
            } else {
                label = "第 \(vm.week) 周"
            }
            return (label, notCurrent ? c.warning : c.brand)
        case .loading:
            return ("导入中", c.warning)
        default:
            return ("未导入", c.warning)
        }
    }

    private var header: some View {
        let pill = schedulePill
        return HStack(alignment: .center) {
            Text("课表")
                .font(.system(size: CdsType.display, weight: .bold))
                .foregroundStyle(c.ink)
            Spacer()
            CdsPill(text: pill.text, color: pill.color)
        }
    }

    private var weekHeaderCard: some View {
        CdsCard(padding: CdsSpace.md) {
            HStack(alignment: .center, spacing: 0) {
                Button {
                    withAnimation(.easeOut(duration: 0.2)) {
                        showCalendar.toggle()
                    }
                } label: {
                    VStack(spacing: 0) {
                        Text("\(DateUtil.month(weekStart))")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(c.ink)
                        Text(monthAbbreviation(DateUtil.month(weekStart)))
                            .font(.system(size: 10))
                            .foregroundStyle(c.muted)
                    }
                    .frame(width: 48, height: 48)
                    .background(showCalendar ? c.s1 : Color.clear)
                    .clipShape(RoundedRectangle(cornerRadius: CdsRadius.lg, style: .continuous))
                }
                .buttonStyle(CdsTapStyle())

                ForEach(Array(days.enumerated()), id: \.offset) { index, day in
                    let isToday = DateUtil.isSameDay(day, vm.today)
                    let isHighlight = highlightDate.map { DateUtil.isSameDay($0, day) } ?? false
                    VStack(spacing: CdsSpace.xs) {
                        Text(isToday ? "今" : ["一", "二", "三", "四", "五", "六", "日"][index])
                            .font(.system(size: CdsType.caption, weight: isHighlight ? .bold : .regular))
                            .foregroundStyle(isHighlight ? c.brand : c.inkSecondary)
                        Text("\(DateUtil.day(day))")
                            .font(.system(size: CdsType.caption, weight: isHighlight ? .bold : .regular))
                            .foregroundStyle(isHighlight ? c.onBrand : c.inkSecondary)
                            .frame(width: 24, height: 24)
                            .background(isHighlight ? c.brand : c.s0)
                            .clipShape(Circle())
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        }
    }

    @ViewBuilder
    private var calendarSection: some View {
        if let startDate = success?.calendar?.startDate, let success {
            let calendarMaxWeek = max(1, success.slots.flatMap { $0.weeks }.max() ?? success.calendar?.totalWeeks ?? 20)
            MonthCalendarPanel(
                startDate: startDate,
                today: vm.today,
                maxWeek: calendarMaxWeek,
                selectedWeek: vm.week,
                onPick: { picked in
                    let target = min(max(currentTeachingWeek(picked, startDate), 1), calendarMaxWeek)
                    pickedDate = picked
                    vm.selectWeek(target)
                    withAnimation(.easeOut(duration: 0.2)) { showCalendar = false }
                }
            )
            .padding(.top, CdsSpace.sm)
        } else {
            CdsCard {
                Text("还没有校历数据，重新导入课表后可点击日期跳转周次。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
            }
            .padding(.top, CdsSpace.sm)
        }
    }

    @ViewBuilder
    private var stateContent: some View {
        switch vm.scheduleState {
        case .empty:
            EmptyStateCard(
                title: "尚未导入课表",
                message: "从正方教务一次导入全学期课程，之后按周查看，不再重复请求教务。",
                actionTitle: "导入教务课表",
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
        case .success(let success):
            successContent(success)
        }
    }

    @ViewBuilder
    private func successContent(_ success: ScheduleSuccess) -> some View {
        let maxW = maxWeek
        HStack(alignment: .center, spacing: CdsSpace.sm) {
            weekStepButton("−", enabled: vm.week > 1) { vm.selectWeek(vm.week - 1) }
            Text("第 \(vm.week)/\(maxW) 周")
                .font(.system(size: CdsType.body, weight: .medium))
                .foregroundStyle(c.ink)
            weekStepButton("+", enabled: vm.week < maxW) { vm.selectWeek(vm.week + 1) }
            if vm.currentWeek != nil && vm.week != vm.currentWeek {
                Button {
                    vm.selectWeek(vm.currentWeek ?? 1)
                } label: {
                    Text("回到本周")
                        .font(.system(size: CdsType.bodySm, weight: .medium))
                        .foregroundStyle(c.brand)
                        .padding(.horizontal, CdsSpace.sm)
                        .padding(.vertical, CdsSpace.xs)
                }
                .buttonStyle(CdsTapStyle())
            }
            Spacer()
            Button {
                vm.importSchedule()
            } label: {
                Text("重新导入")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.brand)
                    .padding(.horizontal, CdsSpace.sm)
                    .padding(.vertical, CdsSpace.xs)
            }
            .buttonStyle(CdsTapStyle())
        }
        Spacer().frame(height: CdsSpace.sm)

        if success.slots.isEmpty {
            CdsCard {
                Text("这个学期还没有课表数据")
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(c.inkSecondary)
            }
        } else {
            let gridPeriods = min(12, max(10, success.slots.map { $0.endPeriod }.max() ?? 10))
            let gridHeight = 58 * CGFloat(gridPeriods)
            TabView(selection: $pagerWeek) {
                ForEach(1...maxW, id: \.self) { week in
                    ScheduleGrid(slots: success.slots, week: week, times: success.periodTimes)
                        .frame(height: gridHeight)
                        .tag(week)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: gridHeight)
            .onChange(of: pagerWeek) { _, newValue in
                let clamped = clampWeek(newValue)
                if vm.week != clamped {
                    vm.selectWeek(clamped)
                }
            }
            Spacer().frame(height: CdsSpace.sm)
            let notCurrent = vm.currentWeek != nil && vm.week != vm.currentWeek
            Text(
                notCurrent
                    ? "当前查看第 \(vm.week) 周（非本周，本周为第 \(vm.currentWeek ?? 1) 周）；左右滑动切换周次，只显示当周课程。"
                    : "左右滑动切换上一周 / 下一周，只显示当周课程；切换周次只读本地缓存，不重复请求教务。"
            )
            .font(.system(size: CdsType.caption))
            .foregroundStyle(notCurrent ? c.warning : c.muted)
        }
    }

    private func weekStepButton(_ label: String, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 16, weight: .bold))
                .foregroundStyle(enabled ? c.brand : c.muted)
                .frame(width: 30, height: 30)
                .background(enabled ? c.s2 : c.s1)
                .clipShape(Circle())
        }
        .buttonStyle(CdsTapStyle(enabled: enabled))
        .disabled(!enabled)
    }

    private func clampWeek(_ value: Int) -> Int {
        min(max(value, 1), max(1, maxWeek))
    }

    private func syncPagerFromViewModel() {
        let target = clampWeek(vm.week)
        if pagerWeek != target {
            pagerWeek = target
        }
    }
}
