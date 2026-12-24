import SwiftUI

struct GradesView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    let onBack: () -> Void

    private var selectedTerm: JwTerm { vm.gradeTerm ?? vm.defaultGradeTerm }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.md)
                BackHeader(title: "成绩绩点", onBack: onBack)
                Spacer().frame(height: CdsSpace.md)
                termChips
                Spacer().frame(height: CdsSpace.sm)
                content
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .onAppear {
            if case .empty = vm.gradesState {
                vm.loadGrades()
            }
        }
    }

    private var termChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: CdsSpace.sm) {
                ForEach(vm.terms, id: \.self) { term in
                    let selected = term == selectedTerm
                    Button {
                        vm.loadGrades(term: term)
                    } label: {
                        Text(term.label)
                            .font(.system(size: CdsType.caption, weight: selected ? .semibold : .regular))
                            .foregroundStyle(selected ? c.onBrand : c.inkSecondary)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                            .padding(.horizontal, CdsSpace.md)
                            .padding(.vertical, 7)
                            .background(selected ? c.brand : c.s2)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(CdsTapStyle())
                }
            }
            .padding(.vertical, CdsSpace.xs)
        }
    }

    @ViewBuilder
    private var content: some View {
        switch vm.gradesState {
        case .empty, .loading:
            CdsCard {
                Text("正在读取成绩")
                    .font(.system(size: CdsType.title, weight: .semibold))
                    .foregroundStyle(c.ink)
                Spacer().frame(height: CdsSpace.xs)
                Text("正在从正方教务获取 \(selectedTerm.label) 的成绩…")
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(c.inkSecondary)
            }
        case .needsLogin:
            EmptyStateCard(
                title: "登录状态已失效",
                message: "重新登录教务后继续查看成绩。",
                actionTitle: "登录教务",
                action: { vm.openLogin { vm.loadGrades(term: selectedTerm) } }
            )
        case .error(let message):
            EmptyStateCard(
                title: "读取失败",
                message: message,
                actionTitle: "重试",
                action: { vm.loadGrades(term: selectedTerm) }
            )
        case .success(let state):
            if state.fetchedAt > 0 {
                HStack(alignment: .center) {
                    Text(
                        (state.fromCache ? "已缓存 · 更新于 " : "更新于 ") + formatShortTime(state.fetchedAt)
                    )
                    .font(.system(size: CdsType.caption))
                    .foregroundStyle(c.muted)
                    Spacer()
                    Button {
                        vm.loadGrades(term: state.term, forceRefresh: true)
                    } label: {
                        Text("刷新")
                            .font(.system(size: CdsType.bodySm, weight: .medium))
                            .foregroundStyle(c.brand)
                            .padding(.horizontal, CdsSpace.sm)
                            .padding(.vertical, CdsSpace.xs)
                    }
                    .buttonStyle(CdsTapStyle())
                }
                .padding(.bottom, CdsSpace.sm)
            }
            summaryCard(state.summary)
            Spacer().frame(height: CdsSpace.md)
            if state.items.isEmpty {
                EmptyStateCard(
                    title: "暂无成绩",
                    message: "\(state.term.label) 没有查询到成绩记录，可以切换到其他学期看看。"
                )
            } else {
                VStack(spacing: CdsSpace.sm) {
                    ForEach(state.items) { item in
                        gradeRow(item)
                    }
                }
            }
        }
    }

    private func summaryCard(_ summary: GradeSummary) -> some View {
        CdsCard {
            HStack(alignment: .top, spacing: 0) {
                metricCell(formatFixed(summary.totalCredits, digits: 1), label: "总学分")
                metricCell(summary.weightedAverage.map { formatFixed($0, digits: 2) } ?? "—", label: "加权均分")
                metricCell(summary.gpa.map { formatFixed($0, digits: 2) } ?? "—", label: "绩点（必修）")
            }
            Spacer().frame(height: CdsSpace.sm)
            Text("绩点仅统计必修课，按学分加权；共 \(summary.courseCount) 条记录。")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
        }
    }

    private func metricCell(_ value: String, label: String) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(.system(size: CdsType.numLg, weight: .bold))
                .foregroundStyle(c.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(label)
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
    }

    private func gradeRow(_ item: GradeItem) -> some View {
        let scoreColor: Color = {
            switch item.passed {
            case .some(true): return c.ink
            case .some(false): return c.danger
            case .none: return c.inkSecondary
            }
        }()
        return CdsCard(padding: CdsSpace.md) {
            HStack(alignment: .center, spacing: CdsSpace.md) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(item.name)
                        .font(.system(size: CdsType.title, weight: .semibold))
                        .foregroundStyle(c.ink)
                        .lineSpacing(3)
                    Spacer().frame(height: 4)
                    HStack(spacing: CdsSpace.xs) {
                        if !item.nature.isEmpty {
                            CdsPill(text: item.nature, color: item.nature.contains("必修") ? c.brand : c.muted)
                        }
                        Text(detailLine(item))
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.muted)
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 0)
                VStack(alignment: .trailing, spacing: 0) {
                    Text(item.scoreText.isEmpty ? "—" : item.scoreText)
                        .font(.system(size: 20, weight: .bold))
                        .foregroundStyle(scoreColor)
                    if !item.gradePointText.isEmpty {
                        Text("绩点 \(item.gradePointText)")
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.muted)
                    }
                }
            }
        }
    }

    private func detailLine(_ item: GradeItem) -> String {
        var parts: [String] = []
        if !item.creditText.isEmpty { parts.append("\(item.creditText) 学分") }
        if !item.teacher.isEmpty { parts.append(item.teacher) }
        return parts.joined(separator: " · ")
    }
}
