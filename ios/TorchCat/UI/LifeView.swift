import SwiftUI

struct LifeView: View {
    @Environment(\.cds) private var c
    @ObservedObject var powerVM: PowerViewModel
    @ObservedObject var waterVM: WaterViewModel
    @State private var lowAlertShownFor: Double = -1

    private var alertSuccess: PowerSuccess? {
        guard case .success(let state) = powerVM.state, state.summary.low, state.updatedAt != lowAlertShownFor else {
            return nil
        }
        return state
    }

    private var alertBinding: Binding<Bool> {
        Binding(
            get: { alertSuccess != nil },
            set: { showing in
                if !showing, let state = alertSuccess {
                    lowAlertShownFor = state.updatedAt
                }
            }
        )
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                Text("生活")
                    .font(.system(size: CdsType.display, weight: .bold))
                    .foregroundStyle(c.ink)

                Spacer().frame(height: CdsSpace.xl)
                powerSection
                Spacer().frame(height: CdsSpace.md)
                WaterCardView(vm: waterVM)
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .onAppear {
            PowerNotifier.requestAuthorization()
        }
        .alert(
            "电费余额偏低",
            isPresented: alertBinding,
            presenting: alertSuccess
        ) { _ in
            Button("知道了", role: .cancel) {}
        } message: { state in
            Text("当前剩余 \(formatKwh(state.kwh)) 度，已低于 10 度预警线，请尽快充值，避免宿舍断电。")
        }
    }

    @ViewBuilder
    private func powerTitle(_ title: String, pill: (text: String, color: Color)?) -> some View {
        HStack(spacing: CdsSpace.xs) {
            Text(title)
                .font(.system(size: CdsType.body))
                .foregroundStyle(c.inkSecondary)
            Spacer()
            if powerVM.manualVerificationNeeded {
                CdsPill(text: "需验证", color: c.warning)
            }
            if let pill {
                CdsPill(text: pill.text, color: pill.color)
            }
        }
    }

    @ViewBuilder
    private var powerSection: some View {
        switch powerVM.state {
        case .empty:
            CdsCard {
                powerTitle("宿舍电费", pill: (text: "未查询", color: c.warning))
                Spacer().frame(height: CdsSpace.lg)
                HStack(alignment: .lastTextBaseline, spacing: CdsSpace.sm) {
                    Text("—")
                        .font(.system(size: CdsType.numXl, weight: .bold))
                        .foregroundStyle(c.ink)
                    Text("度")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                }
                Spacer().frame(height: CdsSpace.md)
                Hairline()
                Spacer().frame(height: CdsSpace.md)
                Text("通过学校统一认证打开一卡通「电费充值」页，读取剩余电量（只读，不执行充值）。低于 10 度会弹窗并发送通知提醒。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
                    .lineSpacing(4)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer().frame(height: CdsSpace.lg)
                PrimaryPillButton(title: "去查询") {
                    powerVM.openWeb()
                }
            }

        case .error(let message):
            CdsCard {
                powerTitle("宿舍电费", pill: (text: "读取失败", color: c.danger))
                Spacer().frame(height: CdsSpace.sm)
                Text(message)
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
                    .lineSpacing(4)
                Spacer().frame(height: CdsSpace.lg)
                PrimaryPillButton(title: "重新查询") {
                    powerVM.openWeb()
                }
            }

        case .success(let state):
            CdsCard {
                powerTitle(
                    state.room ?? "宿舍电费",
                    pill: state.summary.low ? (text: "余额偏低", color: c.danger) : nil
                )
                Spacer().frame(height: CdsSpace.lg)
                HStack(alignment: .lastTextBaseline, spacing: CdsSpace.sm) {
                    Text(formatKwh(state.kwh))
                        .font(.system(size: CdsType.numXl, weight: .bold))
                        .foregroundStyle(c.ink)
                        .kerning(-1.5)
                    Text("度")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                }
                Spacer().frame(height: CdsSpace.md)
                Hairline()
                Spacer().frame(height: CdsSpace.md)
                HStack(alignment: .center, spacing: CdsSpace.xs) {
                    Text("更新于 \(formatShortTime(state.updatedAt))")
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                    if powerVM.refreshing {
                        Text("更新中…")
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.muted)
                    }
                    Spacer()
                    Button {
                        powerVM.openWeb()
                    } label: {
                        Text("重新查询")
                            .font(.system(size: CdsType.bodySm, weight: .medium))
                            .foregroundStyle(c.brand)
                            .padding(.horizontal, CdsSpace.sm)
                            .padding(.vertical, CdsSpace.xs)
                    }
                    .buttonStyle(CdsTapStyle())
                }
            }
            Spacer().frame(height: CdsSpace.md)
            PowerTrendView(history: state.history, summary: state.summary)
        }
    }
}
