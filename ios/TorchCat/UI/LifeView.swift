import SwiftUI

struct LifeView: View {
    @Environment(\.cds) private var c
    @ObservedObject var powerVM: PowerViewModel
    @ObservedObject var waterVM: WaterViewModel
    @State private var lowAlertShownFor: Double = -1
    @State private var showPowerCredentialSheet = false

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
                Spacer().frame(height: CdsSpace.xs)
                Text("宿舍水电")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)

                Spacer().frame(height: CdsSpace.xl)
                powerSection
                Spacer().frame(height: CdsSpace.md)
                PowerLoginSettingsCard(vm: powerVM) { showPowerCredentialSheet = true }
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
        .sheet(isPresented: $showPowerCredentialSheet) {
            PowerCredentialSheet(vm: powerVM)
                .environment(\.cds, c)
        }
    }

    @ViewBuilder
    private var powerSection: some View {
        switch powerVM.state {
        case .empty:
            CdsCard {
                HStack(alignment: .center) {
                    Text("宿舍电费")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                    Spacer()
                    CdsPill(text: "未查询", color: c.warning)
                }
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
                HStack(alignment: .center) {
                    Text("宿舍电费")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                    Spacer()
                    CdsPill(text: "读取失败", color: c.danger)
                }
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
                HStack(alignment: .center) {
                    Text(state.room ?? "宿舍电费")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                    Spacer()
                    if state.summary.low {
                        CdsPill(text: "余额偏低", color: c.danger)
                    }
                }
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
                HStack(alignment: .center) {
                    Text("更新于 \(formatShortTime(state.updatedAt))")
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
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
private struct PowerLoginSettingsCard: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: PowerViewModel
    let onEdit: () -> Void

    private var pillActive: Bool {
        vm.autoLoginEnabled && (vm.reuseJwCredentials || vm.hasPowerCredentials)
    }

    private var pillText: String {
        let active = pillActive
        if vm.reuseJwCredentials && active {
            return "复用教务账号"
        }
        if vm.hasPowerCredentials && active {
            return "已保存账号"
        }
        if !vm.autoLoginEnabled {
            return "已关闭"
        }
        return "未设置"
    }

    var body: some View {
        CdsCard {
            HStack(alignment: .center) {
                Text("电费自动登录")
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(c.inkSecondary)
                Spacer()
                CdsPill(text: pillText, color: pillActive ? c.success : c.muted)
            }
            Spacer().frame(height: CdsSpace.sm)
            Text(statusText)
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: CdsSpace.md)
            PrimaryPillButton(title: "设置电费账号", action: onEdit)
        }
    }

    private var statusText: String {
        if vm.manualVerificationNeeded {
            return "上次自动登录遇到验证码 / 滑块 / 短信验证，需要手动打开一次电费查询完成验证。"
        }
        if vm.reuseJwCredentials {
            return "电费会话过期时使用教务学号和密码自动登录学校统一认证。"
        }
        if vm.hasPowerCredentials {
            return "已保存统一认证账号 \(vm.savedPowerUsername ?? "")，会话过期时自动重新登录。"
        }
        return "未设置电费登录账号。可在首次手动查询登录时保存，或点下方按钮设置账号 / 复用教务账号密码。"
    }
}

private struct PowerCredentialSheet: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: PowerViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var reuse = false
    @State private var username = ""
    @State private var password = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Text("电费登录账号")
                    .font(.system(size: CdsType.titleLg, weight: .bold))
                    .foregroundStyle(c.ink)
                Spacer()
                Button("取消") { dismiss() }
                    .foregroundStyle(c.inkSecondary)
                Button("保存") { save() }
                    .foregroundStyle(c.brand)
                    .fontWeight(.semibold)
            }
            Spacer().frame(height: CdsSpace.lg)
            Toggle(isOn: $reuse) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("复用教务学号和密码")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.ink)
                    Text("使用教务自动登录保存的凭据")
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                }
            }
            if !reuse {
                Spacer().frame(height: CdsSpace.md)
                TextField("统一认证账号", text: $username)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .padding(.horizontal, 12)
                    .padding(.vertical, 11)
                    .background(c.s1)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .foregroundStyle(c.ink)
                Spacer().frame(height: CdsSpace.sm)
                SecureField("密码", text: $password)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 11)
                    .background(c.s1)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .foregroundStyle(c.ink)
            }
            Spacer()
        }
        .padding(CdsSpace.lg)
        .background(c.page.ignoresSafeArea())
        .onAppear {
            reuse = vm.reuseJwCredentials
            if let saved = vm.loadPowerCredentials() {
                username = saved.username
                password = saved.password
            }
        }
    }

    private func save() {
        if reuse {
            vm.updateReuseJwCredentials(true)
            vm.updateAutoLoginEnabled(true)
        } else {
            vm.updateReuseJwCredentials(false)
            vm.savePowerCredentials(username: username, password: password)
        }
        dismiss()
    }
}
