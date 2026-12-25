import SwiftUI

struct ScheduleView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @State private var showCalendar = false
    @State private var showTermPicker = false
    @State private var pickedDate: Date?
    @State private var pagerWeek = 1

    private var success: ScheduleSuccess? {
        if case .success(let state) = vm.scheduleState { return state }
        return nil
    }

    private var isCurrentTerm: Bool {
        vm.selectedScheduleTerm == vm.currentTerm
    }

    private var weekStart: Date? {
        guard let start = success?.calendar?.startDate else { return nil }
        return DateUtil.addDays(start, (vm.scheduleWeek - 1) * 7)
    }

    private var days: [Date] {
        guard let weekStart else { return [] }
        return (0..<7).map { DateUtil.addDays(weekStart, $0) }
    }

    private var highlightDate: Date? {
        if let picked = pickedDate, days.contains(where: { DateUtil.isSameDay($0, picked) }) {
            return picked
        }
        if isCurrentTerm, days.contains(where: { DateUtil.isSameDay($0, vm.today) }) {
            return vm.today
        }
        return nil
    }

    private var maxWeek: Int {
        guard let success else { return 1 }
        let fromSlots = success.slots.flatMap { $0.weeks }.max()
        return max(1, fromSlots ?? success.calendar?.totalWeeks ?? 20)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                header
                Spacer().frame(height: CdsSpace.xs)
                Button {
                    showTermPicker.toggle()
                } label: {
                    HStack(spacing: CdsSpace.xs) {
                        Text("\(subtitle) \(showTermPicker ? "▴" : "▾")")
                            .font(.system(size: CdsType.bodySm, weight: .medium))
                            .foregroundStyle(c.brand)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)

                if showTermPicker {
                    TermPickerPanel(
                        currentTerm: vm.currentTerm,
                        selectedTerm: vm.selectedScheduleTerm,
                        savedTerms: vm.savedTerms
                    ) { term in
                        showTermPicker = false
                        pickedDate = nil
                        vm.selectScheduleTerm(term)
                    }
                    .padding(.top, CdsSpace.sm)
                }

                Spacer().frame(height: CdsSpace.lg)
                weekHeaderCard

                if showCalendar {
                    calendarSection
                        .padding(.top, CdsSpace.sm)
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
        .onChange(of: vm.scheduleWeek) { _, newValue in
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
            if !isCurrentTerm {
                return ("往期 · 第 \(vm.scheduleWeek) 周", c.muted)
            }
            let notCurrent = vm.scheduleCurrentWeek != nil && vm.scheduleWeek != vm.scheduleCurrentWeek
            if notCurrent {
                return ("非本周 · 第 \(vm.scheduleWeek) 周", c.warning)
            } else if vm.scheduleCurrentWeek != nil {
                return ("本周 · 第 \(vm.scheduleWeek) 周", c.brand)
            } else {
                return ("第 \(vm.scheduleWeek) 周", c.brand)
            }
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
            if let weekStart, !days.isEmpty {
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
                        let isToday = isCurrentTerm && DateUtil.isSameDay(day, vm.today)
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
            } else {
                HStack(spacing: 0) {
                    ForEach(["一", "二", "三", "四", "五", "六", "日"], id: \.self) { label in
                        Text(label)
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.inkSecondary)
                            .frame(maxWidth: .infinity)
                    }
                }
                Spacer().frame(height: CdsSpace.xs)
                Text("该学期没有校历数据，仅显示周次标题")
                    .font(.system(size: CdsType.caption))
                    .foregroundStyle(c.muted)
                    .frame(maxWidth: .infinity)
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
                selectedWeek: vm.scheduleWeek,
                onPick: { picked in
                    let target = min(max(currentTeachingWeek(picked, startDate), 1), calendarMaxWeek)
                    pickedDate = picked
                    vm.selectScheduleWeek(target)
                    withAnimation(.easeOut(duration: 0.2)) { showCalendar = false }
                }
            )
        } else {
            CdsCard {
                Text("该学期没有校历数据，无法按日期跳转周次。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
            }
        }
    }

    @ViewBuilder
    private var stateContent: some View {
        switch vm.scheduleState {
        case .empty:
            EmptyStateCard(
                title: "尚未导入\(vm.selectedScheduleTerm.label)课表",
                message: "从正方教务一次导入该学期全部课程，之后按周查看，不再重复请求教务。",
                actionTitle: "导入该学期课表",
                action: { vm.importSchedule(term: vm.selectedScheduleTerm) }
            )
        case .loading:
            CdsCard {
                Text("正在从正方教务导入\(vm.selectedScheduleTerm.label)课表…")
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(c.inkSecondary)
            }
        case .needsLogin:
            EmptyStateCard(
                title: "登录状态已失效",
                message: "重新登录教务后重新导入课表。",
                actionTitle: "登录教务",
                action: { vm.openLogin { vm.importSchedule(term: vm.selectedScheduleTerm) } }
            )
        case .error(let message):
            EmptyStateCard(
                title: "导入失败",
                message: message,
                actionTitle: "重试",
                action: { vm.importSchedule(term: vm.selectedScheduleTerm) }
            )
        case .success(let success):
            successContent(success)
        }
    }

    @ViewBuilder
    private func successContent(_ success: ScheduleSuccess) -> some View {
        let maxW = maxWeek
        HStack(alignment: .center, spacing: CdsSpace.sm) {
            weekStepButton("−", enabled: vm.scheduleWeek > 1) { vm.selectScheduleWeek(vm.scheduleWeek - 1) }
            Text("第 \(vm.scheduleWeek)/\(maxW) 周")
                .font(.system(size: CdsType.body, weight: .medium))
                .foregroundStyle(c.ink)
            weekStepButton("+", enabled: vm.scheduleWeek < maxW) { vm.selectScheduleWeek(vm.scheduleWeek + 1) }
            if isCurrentTerm && vm.scheduleCurrentWeek != nil && vm.scheduleWeek != vm.scheduleCurrentWeek {
                Button {
                    vm.selectScheduleWeek(vm.scheduleCurrentWeek ?? 1)
                } label: {
                    Text("回到本周")
                        .font(.system(size: CdsType.bodySm, weight: .medium))
                        .foregroundStyle(c.brand)
                        .padding(.horizontal, CdsSpace.sm)
                        .padding(.vertical, CdsSpace.xs)
                }
                .buttonStyle(CdsTapStyle())
            }
            if !isCurrentTerm {
                Button {
                    vm.selectScheduleTerm(vm.currentTerm)
                } label: {
                    Text("回到当前学期")
                        .font(.system(size: CdsType.bodySm, weight: .medium))
                        .foregroundStyle(c.brand)
                        .padding(.horizontal, CdsSpace.sm)
                        .padding(.vertical, CdsSpace.xs)
                }
                .buttonStyle(CdsTapStyle())
            }
            Spacer()
            Button {
                vm.importSchedule(term: vm.selectedScheduleTerm)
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
                Text("\(success.term.label) 暂无课表记录")
                    .font(.system(size: CdsType.title, weight: .semibold))
                    .foregroundStyle(c.ink)
                Spacer().frame(height: CdsSpace.xs)
                Text("可以切换其他学年 / 学期查看，或稍后重新导入。")
                    .font(.system(size: CdsType.bodySm))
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
            .id(success.term.label)
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: gridHeight)
            .onChange(of: pagerWeek) { _, newValue in
                let clamped = clampWeek(newValue)
                if vm.scheduleWeek != clamped {
                    vm.selectScheduleWeek(clamped)
                }
            }
            Spacer().frame(height: CdsSpace.sm)
            let hintInfo = successHint(success)
            Text(hintInfo.text)
                .font(.system(size: CdsType.caption))
                .foregroundStyle(hintInfo.color)
        }
    }

    private func successHint(_ success: ScheduleSuccess) -> (text: String, color: Color) {
        let notCurrentWeek = isCurrentTerm && vm.scheduleCurrentWeek != nil && vm.scheduleWeek != vm.scheduleCurrentWeek
        if !isCurrentTerm {
            let text = success.fromCache
                ? "往期课表（已保存于 \(formatShortTime(success.fetchedAt))）· 左右滑动切换周次，离线可查。"
                : "往期课表 · 左右滑动切换周次，离线可查。"
            return (text, c.muted)
        }
        if notCurrentWeek {
            return ("当前查看第 \(vm.scheduleWeek) 周（非本周，本周为第 \(vm.scheduleCurrentWeek ?? 1) 周）；左右滑动切换周次，只显示当周课程。", c.warning)
        }
        return ("左右滑动切换上一周 / 下一周，只显示当周课程；切换周次只读本地缓存，不重复请求教务。", c.muted)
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
        let target = clampWeek(vm.scheduleWeek)
        if pagerWeek != target {
            pagerWeek = target
        }
    }
}
