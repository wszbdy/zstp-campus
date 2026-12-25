import SwiftUI

/// Inline academic-year + semester picker for the timetable.
struct TermPickerPanel: View {
    @Environment(\.cds) private var c
    let currentTerm: JwTerm
    let selectedTerm: JwTerm
    let savedTerms: Set<JwTerm>
    let onSelect: (JwTerm) -> Void

    @State private var yearCount: Int
    @State private var selectedYear: Int
    @State private var selectedXq: Int

    init(currentTerm: JwTerm, selectedTerm: JwTerm, savedTerms: Set<JwTerm>, onSelect: @escaping (JwTerm) -> Void) {
        self.currentTerm = currentTerm
        self.selectedTerm = selectedTerm
        self.savedTerms = savedTerms
        self.onSelect = onSelect
        _yearCount = State(initialValue: max(5, currentTerm.xn - selectedTerm.xn + 1))
        _selectedYear = State(initialValue: selectedTerm.xn)
        _selectedXq = State(initialValue: selectedTerm.xq)
    }

    private var years: [Int] {
        (0..<yearCount).map { currentTerm.xn - $0 }
    }

    var body: some View {
        CdsCard(padding: CdsSpace.md) {
            Text("选择学年 / 学期")
                .font(.system(size: CdsType.body, weight: .semibold))
                .foregroundStyle(c.ink)
            Spacer().frame(height: CdsSpace.sm)
            Text("学年")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
            Spacer().frame(height: CdsSpace.xs)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: CdsSpace.sm) {
                    ForEach(years, id: \.self) { year in
                        let selected = year == selectedYear
                        Button {
                            selectedYear = year
                        } label: {
                            Text("\(year)-\(year + 1)")
                                .font(.system(size: CdsType.caption, weight: selected ? .semibold : .regular))
                                .foregroundStyle(selected ? c.onBrand : c.inkSecondary)
                                .lineLimit(1)
                                .fixedSize(horizontal: true, vertical: false)
                                .padding(.horizontal, CdsSpace.md)
                                .padding(.vertical, 7)
                                .background(selected ? c.brand : c.s1)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(CdsTapStyle())
                    }
                    Button {
                        yearCount += 4
                    } label: {
                        Text("更早学年 ‹")
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.brand)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                            .padding(.horizontal, CdsSpace.md)
                            .padding(.vertical, 7)
                            .background(c.s1)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(CdsTapStyle())
                }
            }
            Spacer().frame(height: CdsSpace.md)
            Text("学期")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
            Spacer().frame(height: CdsSpace.xs)
            HStack(spacing: CdsSpace.sm) {
                ForEach([3, 12], id: \.self) { xq in
                    let term = JwTerm(xn: selectedYear, xq: xq)
                    let selected = selectedXq == xq
                    Button {
                        selectedXq = xq
                        onSelect(term)
                    } label: {
                        VStack(spacing: CdsSpace.xs) {
                            Text(xq == 3 ? "第一学期" : "第二学期")
                                .font(.system(size: CdsType.body, weight: .semibold))
                                .foregroundStyle(selected ? c.onBrand : c.ink)
                                .lineLimit(1)
                            HStack(spacing: CdsSpace.xs) {
                                if term == currentTerm {
                                    CdsPill(text: "当前", color: selected ? c.onBrand : c.brand)
                                }
                                if savedTerms.contains(term) {
                                    CdsPill(text: "已保存", color: selected ? c.onBrand : c.success)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.horizontal, CdsSpace.sm)
                        .padding(.vertical, CdsSpace.md)
                        .background(selected ? c.brand : c.s1)
                        .clipShape(RoundedRectangle(cornerRadius: CdsRadius.lg, style: .continuous))
                    }
                    .buttonStyle(CdsTapStyle())
                }
            }
            if selectedTerm != currentTerm {
                Spacer().frame(height: CdsSpace.md)
                HStack {
                    Spacer()
                    Button {
                        onSelect(currentTerm)
                    } label: {
                        Text("回到当前学期")
                            .font(.system(size: CdsType.bodySm, weight: .medium))
                            .foregroundStyle(c.brand)
                            .padding(.horizontal, CdsSpace.sm)
                            .padding(.vertical, CdsSpace.xs)
                    }
                    .buttonStyle(CdsTapStyle())
                }
            }
            Spacer().frame(height: CdsSpace.xs)
            Text("已保存的学期可离线查看；未保存的学期选择后会自动从教务拉取。")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
        }
    }
}
