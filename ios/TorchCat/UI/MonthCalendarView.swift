import SwiftUI

struct MonthCalendarPanel: View {
    @Environment(\.cds) private var c
    let startDate: Date
    let today: Date
    let maxWeek: Int
    let selectedWeek: Int
    let onPick: (Date) -> Void

    @State private var monthIndex: Int
    @State private var notice: String?

    private let months: [MonthKey]
    private let cellHeight: CGFloat = 36

    init(startDate: Date, today: Date, maxWeek: Int, selectedWeek: Int, onPick: @escaping (Date) -> Void) {
        self.startDate = startDate
        self.today = today
        self.maxWeek = maxWeek
        self.selectedWeek = selectedWeek
        self.onPick = onPick
        let base = MonthKey(date: startDate)
        let list = (0..<24).map { base.advanced(by: $0) }
        months = list
        let todayKey = MonthKey(date: today)
        let rawIndex = list.firstIndex(of: todayKey)
            ?? ((todayKey.year - base.year) * 12 + todayKey.month - base.month)
        _monthIndex = State(initialValue: min(max(rawIndex, 0), list.count - 1))
    }

    var body: some View {
        CdsCard(padding: CdsSpace.md) {
            let currentMonth = months[min(max(monthIndex, 0), months.count - 1)]
            HStack(spacing: 0) {
                monthNavButton("‹") {
                    if monthIndex > 0 {
                        withAnimation(.easeOut(duration: 0.2)) { monthIndex -= 1 }
                    }
                }
                Spacer()
                Text("\(currentMonth.year)年\(currentMonth.month)月")
                    .font(.system(size: CdsType.body, weight: .semibold))
                    .foregroundStyle(c.ink)
                Spacer()
                monthNavButton("›") {
                    if monthIndex < months.count - 1 {
                        withAnimation(.easeOut(duration: 0.2)) { monthIndex += 1 }
                    }
                }
            }
            Spacer().frame(height: CdsSpace.sm)
            HStack(spacing: 0) {
                ForEach(["一", "二", "三", "四", "五", "六", "日"], id: \.self) { label in
                    Text(label)
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                        .frame(maxWidth: .infinity)
                }
            }
            Spacer().frame(height: CdsSpace.xs)
            TabView(selection: $monthIndex) {
                ForEach(0..<months.count, id: \.self) { index in
                    MonthGrid(
                        month: months[index],
                        startDate: startDate,
                        today: today,
                        maxWeek: maxWeek,
                        selectedWeek: selectedWeek,
                        onPick: onPick,
                        onOutOfRange: { notice = "该日期不在第 1–\(maxWeek) 周内" }
                    )
                    .tag(index)
                }
            }
            .tabViewStyle(.page(indexDisplayMode: .never))
            .frame(height: cellHeight * 6)
            Spacer().frame(height: CdsSpace.xs)
            Text("左右滑动切换月份 · 浅色行是当前第 \(selectedWeek) 周 · 点其他日期跳周")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
            if let notice {
                Spacer().frame(height: CdsSpace.xs)
                Text(notice)
                    .font(.system(size: CdsType.caption, weight: .medium))
                    .foregroundStyle(c.warning)
            }
        }
        .onChange(of: monthIndex) { _, _ in
            notice = nil
        }
    }

    private func monthNavButton(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(c.brand)
                .frame(width: 30, height: 30)
                .background(c.s1)
                .clipShape(Circle())
        }
        .buttonStyle(CdsTapStyle())
    }
}

private struct MonthGrid: View {
    @Environment(\.cds) private var c
    let month: MonthKey
    let startDate: Date
    let today: Date
    let maxWeek: Int
    let selectedWeek: Int
    let onPick: (Date) -> Void
    let onOutOfRange: () -> Void

    private let cellHeight: CGFloat = 36

    var body: some View {
        let firstOfMonth = DateUtil.date(year: month.year, month: month.month, day: 1) ?? startDate
        let leading = DateUtil.weekdayMondayFirst(firstOfMonth) - 1
        let daysInMonth = DateUtil.daysInMonth(year: month.year, month: month.month)
        let columns = Array(repeating: GridItem(.flexible(), spacing: 0), count: 7)
        LazyVGrid(columns: columns, spacing: 0) {
            ForEach(0..<42, id: \.self) { index in
                let dayNumber = index - leading + 1
                if dayNumber >= 1 && dayNumber <= daysInMonth,
                   let date = DateUtil.date(year: month.year, month: month.month, day: dayNumber) {
                    let isToday = DateUtil.isSameDay(date, today)
                    let rawWeek = currentTeachingWeek(date, startDate)
                    let inRange = rawWeek >= 1 && rawWeek <= maxWeek
                    let inSelectedWeek = inRange && rawWeek == selectedWeek && !isToday
                    let background: Color = {
                        if isToday { return c.brand }
                        if inSelectedWeek { return c.brand.opacity(0.12) }
                        return Color.clear
                    }()
                    let textColor: Color = {
                        if isToday { return c.onBrand }
                        if !inRange { return c.muted.opacity(0.45) }
                        if inSelectedWeek { return c.brand }
                        return c.ink
                    }()
                    Button {
                        if inRange {
                            onPick(date)
                        } else {
                            onOutOfRange()
                        }
                    } label: {
                        Text("\(dayNumber)")
                            .font(.system(size: 13, weight: (isToday || inSelectedWeek) ? .bold : .regular))
                            .foregroundStyle(textColor)
                            .frame(maxWidth: .infinity)
                            .frame(height: cellHeight)
                            .background(background)
                            .clipShape(RoundedRectangle(cornerRadius: CdsRadius.sm, style: .continuous))
                            .padding(2)
                    }
                    .buttonStyle(.plain)
                } else {
                    Color.clear.frame(height: cellHeight)
                }
            }
        }
    }
}
