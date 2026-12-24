import SwiftUI

struct ScheduleGrid: View {
    @Environment(\.cds) private var c
    let slots: [CourseSlot]
    let week: Int
    let times: [Int: PeriodTime]

    private let cellHeight: CGFloat = 58
    private let timeWidth: CGFloat = 38

    private var maxPeriod: Int {
        min(12, max(10, slots.map { $0.endPeriod }.max() ?? 10))
    }

    private var effectiveTimes: [Int: PeriodTime] {
        times.isEmpty ? periodTimes : times
    }

    private var visibleSlots: [CourseSlot] {
        slots.filter { (1...7).contains($0.weekday) && ($0.weeks.isEmpty || $0.weeks.contains(week)) }
    }

    var body: some View {
        HStack(alignment: .top, spacing: 0) {
            VStack(spacing: 0) {
                ForEach(1...maxPeriod, id: \.self) { period in
                    VStack(spacing: 0) {
                        Text("\(period)")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundStyle(c.ink)
                        if let time = effectiveTimes[period] {
                            Text(formatClock(time.startMin))
                                .font(.system(size: 8))
                                .foregroundStyle(c.muted)
                                .lineLimit(1)
                            Text(formatClock(time.endMin))
                                .font(.system(size: 8))
                                .foregroundStyle(c.muted)
                                .lineLimit(1)
                        }
                    }
                    .frame(width: timeWidth, height: cellHeight, alignment: .top)
                }
            }

            GeometryReader { geometry in
                let colWidth = geometry.size.width / 7
                let totalHeight = cellHeight * CGFloat(maxPeriod)
                ZStack(alignment: .topLeading) {
                    Path { path in
                        for column in 1..<7 {
                            let x = colWidth * CGFloat(column)
                            path.move(to: CGPoint(x: x, y: 0))
                            path.addLine(to: CGPoint(x: x, y: totalHeight))
                        }
                        for row in 1..<maxPeriod {
                            let y = cellHeight * CGFloat(row)
                            path.move(to: CGPoint(x: 0, y: y))
                            path.addLine(to: CGPoint(x: geometry.size.width, y: y))
                        }
                    }
                    .stroke(c.hairline, lineWidth: 0.5)

                    ForEach(visibleSlots) { slot in
                        let pair = colorFor(slot)
                        let span = max(1, slot.endPeriod - slot.startPeriod + 1)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(slot.name)
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundStyle(pair.ink)
                                .lineLimit(3)
                            if !slot.location.isEmpty {
                                Text("@\(slot.location)")
                                    .font(.system(size: 8))
                                    .foregroundStyle(pair.ink.opacity(0.82))
                                    .lineLimit(2)
                            }
                            if !slot.teacher.isEmpty {
                                Text(slot.teacher)
                                    .font(.system(size: 8))
                                    .foregroundStyle(pair.ink.opacity(0.82))
                                    .lineLimit(1)
                            }
                        }
                        .padding(3)
                        .frame(
                            width: max(0, colWidth - 2),
                            height: cellHeight * CGFloat(span) - 2,
                            alignment: .topLeading
                        )
                        .background(pair.background)
                        .clipShape(RoundedRectangle(cornerRadius: CdsRadius.courseCell, style: .continuous))
                        .offset(
                            x: colWidth * CGFloat(slot.weekday - 1) + 1,
                            y: cellHeight * CGFloat(slot.startPeriod - 1) + 1
                        )
                    }
                }
            }
            .frame(height: cellHeight * CGFloat(maxPeriod))
        }
    }

    private func colorFor(_ slot: CourseSlot) -> (background: Color, ink: Color) {
        let palette: [(Color, Color)] = c.isDark
            ? [
                (Color(hex: 0x3B2A24), Color(hex: 0xF2D5C8)),
                (Color(hex: 0x3B2430), Color(hex: 0xF5D3E2)),
                (Color(hex: 0x2C2844), Color(hex: 0xDCD4FF)),
                (Color(hex: 0x1F3328), Color(hex: 0xC9EBD5)),
                (Color(hex: 0x1E2F3A), Color(hex: 0xCBE4F5)),
                (Color(hex: 0x39301B), Color(hex: 0xF2E2B0)),
                (Color(hex: 0x31243A), Color(hex: 0xE9D0F5)),
            ]
            : [
                (Color(hex: 0xF9E3DC), Color(hex: 0x8A3B1F)),
                (Color(hex: 0xFBE3EE), Color(hex: 0x8A2E52)),
                (Color(hex: 0xE8E2FA), Color(hex: 0x4A3A8F)),
                (Color(hex: 0xDDEFE3), Color(hex: 0x1F5D3A)),
                (Color(hex: 0xD9ECF7), Color(hex: 0x1F4E73)),
                (Color(hex: 0xF6EBCB), Color(hex: 0x6E5314)),
                (Color(hex: 0xF1E2FB), Color(hex: 0x6B2D8E)),
            ]
        var hash: Int32 = 0
        for unit in slot.name.utf16 {
            hash = 31 &* hash &+ Int32(unit)
        }
        let count = palette.count
        let index = ((Int(hash) % count) + count) % count
        return (palette[index].0, palette[index].1)
    }
}
