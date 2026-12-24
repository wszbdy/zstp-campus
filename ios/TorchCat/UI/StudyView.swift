import SwiftUI

enum StudyRoute {
    case grades
    case cet
}

struct StudyView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @State private var route: StudyRoute?

    var body: some View {
        if let route {
            switch route {
            case .grades:
                GradesView(vm: vm) {
                    self.route = nil
                }
            case .cet:
                CetView {
                    self.route = nil
                }
            }
        } else {
            menu
        }
    }

    private var menu: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                Text("学习")
                    .font(.system(size: CdsType.display, weight: .bold))
                    .foregroundStyle(c.ink)
                Spacer().frame(height: CdsSpace.xs)
                Text("成绩与四六级")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)

                Spacer().frame(height: CdsSpace.xl)
                studyEntry(
                    icon: "trophy",
                    tint: c.brand,
                    title: "成绩绩点",
                    subtitle: "学期成绩 · 加权均分 · 绩点"
                ) { route = .grades }
                Spacer().frame(height: CdsSpace.md)
                studyEntry(
                    icon: "character.book.closed",
                    tint: c.accent,
                    title: "四六级",
                    subtitle: "中国教育考试网官方查询"
                ) { route = .cet }

                Spacer().frame(height: CdsSpace.xl)
                Text("成绩走正方教务同一登录态；四六级走官方网页查询，只保存准考证号。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.muted)
                    .lineSpacing(3)
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
    }

    private func studyEntry(
        icon: String,
        tint: Color,
        title: String,
        subtitle: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: CdsSpace.md) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: .medium))
                    .foregroundStyle(tint)
                    .frame(width: 40, height: 40)
                    .background(tint.opacity(0.12))
                    .clipShape(RoundedRectangle(cornerRadius: CdsRadius.lg, style: .continuous))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: CdsType.title, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Text(subtitle)
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.muted)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(c.muted)
            }
            .padding(CdsSpace.lg)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(c.s2)
            .clipShape(RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous)
                    .stroke(c.hairline, lineWidth: 0.5)
            )
        }
        .buttonStyle(CdsTapStyle())
    }
}
