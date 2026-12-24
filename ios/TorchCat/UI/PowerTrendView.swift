import SwiftUI

struct PowerTrendView: View {
    @Environment(\.cds) private var c
    let history: [PowerPoint]
    let summary: PowerHistorySummary

    var body: some View {
        if history.count >= 2 {
            CdsCard {
                HStack(alignment: .center) {
                    Text("用电趋势")
                        .font(.system(size: CdsType.title, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Spacer()
                    Text("\(history.count) 天记录")
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                }
                Spacer().frame(height: CdsSpace.sm)
                Canvas { context, size in
                    drawChart(context: &context, size: size)
                }
                .frame(height: 110)
                Spacer().frame(height: CdsSpace.sm)
                HStack(alignment: .top, spacing: 0) {
                    trendMetric(
                        value: summary.averageDaily.map { "\(formatKwhShort($0)) 度/天" } ?? "—",
                        label: "日均用电"
                    )
                    trendMetric(
                        value: summary.daysLeft.map { "\(Int($0.rounded())) 天" } ?? "—",
                        label: "预计可用"
                    )
                }
            }
        }
    }

    private func drawChart(context: inout GraphicsContext, size: CGSize) {
        let values = history.map { $0.kwh }
        guard let minValue = values.min(), let maxValue = values.max(), values.count >= 2 else { return }
        let span = max(maxValue - minValue, 0.5)
        let padX: CGFloat = 6
        let padY: CGFloat = 10
        let width = max(1, size.width - padX * 2)
        let height = max(1, size.height - padY * 2)
        let stepX = width / CGFloat(values.count - 1)
        var points: [CGPoint] = []
        for (index, value) in values.enumerated() {
            let x = padX + CGFloat(index) * stepX
            let y = padY + height - CGFloat((value - minValue) / span) * height
            points.append(CGPoint(x: x, y: y))
        }
        var line = Path()
        line.move(to: points[0])
        for point in points.dropFirst() {
            line.addLine(to: point)
        }
        var area = line
        area.addLine(to: CGPoint(x: points[points.count - 1].x, y: size.height - padY))
        area.addLine(to: CGPoint(x: points[0].x, y: size.height - padY))
        area.closeSubpath()
        context.fill(area, with: .color(c.brand.opacity(0.08)))
        context.stroke(line, with: .color(c.brand), lineWidth: 2)
        for point in points {
            let dot = Path(ellipseIn: CGRect(x: point.x - 2.5, y: point.y - 2.5, width: 5, height: 5))
            context.fill(dot, with: .color(c.brand))
        }
    }

    private func trendMetric(value: String, label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value)
                .font(.system(size: CdsType.title, weight: .semibold))
                .foregroundStyle(c.ink)
            Text(label)
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
