import SwiftUI

enum MineDialog: String, Identifiable {
    case logout
    case about
    case disclaimer

    var id: String { rawValue }
}

private enum PowerLoginMode {
    case off
    case reuseJw
    case independent
}

struct MineView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @ObservedObject var powerVM: PowerViewModel
    @State private var dialog: MineDialog?
    @State private var showPowerDialog = false

    private var version: String {
        (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? ""
    }

    private var profileTitle: String {
        if vm.loggedIn {
            return vm.account.isEmpty ? "已登录教务" : vm.account
        }
        return "未登录"
    }

    private var jwAutoSubtitle: String {
        if !vm.autoLoginEnabled {
            return "已关闭 · 关闭会清除已保存的教务密码"
        }
        return vm.hasSavedCredentials
            ? "登录失效时自动重新登录并继续导入课表"
            : "已开启 · 登录教务时勾选「记住密码并自动登录」即可保存凭据"
    }

    private var powerAutoSubtitle: String {
        if !powerVM.autoLoginEnabled {
            return "已关闭 · 关闭会清除已保存的电费密码"
        }
        if powerVM.reuseJwCredentials {
            return "复用教务账号密码 · 点击切换登录方式"
        }
        if powerVM.hasPowerCredentials {
            return "独立账号 \(powerVM.savedPowerUsername ?? "") · 点击切换登录方式"
        }
        return "未设置 · 点击选择登录方式"
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.lg)
                Text("我的")
                    .font(.system(size: CdsType.display, weight: .bold))
                    .foregroundStyle(c.ink)
                Spacer().frame(height: CdsSpace.xl)

                profileCard
                Spacer().frame(height: CdsSpace.lg)
                autoLoginCard
                Spacer().frame(height: CdsSpace.lg)
                rowsCard
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .alert(item: $dialog) { item in
            switch item {
            case .logout:
                return Alert(
                    title: Text("退出教务登录"),
                    message: Text("将清除本机保存的正方教务登录会话和已保存的教务密码，不影响学校账号；已导入的课表与已查询的成绩缓存仍可离线查看。"),
                    primaryButton: .destructive(Text("退出")) { vm.logout() },
                    secondaryButton: .cancel(Text("取消"))
                )
            case .about:
                return Alert(
                    title: Text("TorchCat"),
                    message: Text(
                        "版本 \(version.isEmpty ? "—" : version)\n" +
                            "学生自制的校园助手：课表、成绩、电费、蓝牙水控、四六级。\n" +
                            "数据只保存在本机，无广告、无第三方统计。"
                    ),
                    dismissButton: .default(Text("好"))
                )
            case .disclaimer:
                return Alert(
                    title: Text("免责声明"),
                    message: Text(
                        "本应用为学生自制的非官方工具，与中山火炬职业技术学院官方无关。\n\n" +
                            "仅用于查询本人账号的本机数据；教务与电费账号密码经系统密钥库加密后仅保存在本机，用于登录失效时自动重新登录，不会上传；" +
                            "电费查询由系统 WebView 完成登录；只读查询，不提供充值、选课、修改数据功能。\n\n" +
                            "蓝牙水控直接连接宿舍水控器开启/结束用水，按学校水控计费规则实时扣费；" +
                            "离开页面不会自动结束用水，用完请务必点「结束用水」。\n\n" +
                            "参考了 design-system-layouts-skill 与 waterctl（均为 MIT 许可）的设计、架构或协议实现。"
                    ),
                    dismissButton: .default(Text("知道了"))
                )
            }
        }
        .sheet(isPresented: $showPowerDialog) {
            PowerLoginSheet(vm: powerVM)
                .environment(\.cds, c)
        }
    }

    private var profileCard: some View {
        CdsCard {
            HStack(alignment: .center, spacing: CdsSpace.md) {
                Image(systemName: "person")
                    .font(.system(size: 22, weight: .medium))
                    .foregroundStyle(vm.loggedIn ? c.brand : c.muted)
                    .frame(width: 52, height: 52)
                    .background(c.s1)
                    .clipShape(Circle())
                VStack(alignment: .leading, spacing: 2) {
                    Text(profileTitle)
                        .font(.system(size: CdsType.titleLg, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Text(vm.loggedIn ? "教务在线" : "登录后可导入课表、查成绩")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.inkSecondary)
                }
                Spacer()
                Button(vm.loggedIn ? "退出" : "登录") {
                    if vm.loggedIn {
                        dialog = .logout
                    } else {
                        vm.openLogin()
                    }
                }
                .font(.system(size: CdsType.bodySm, weight: .medium))
                .foregroundStyle(c.brand)
                .buttonStyle(CdsTapStyle())
            }
        }
    }

    private var autoLoginCard: some View {
        CdsCard(padding: CdsSpace.md) {
            VStack(alignment: .leading, spacing: 0) {
                Toggle(isOn: Binding(
                    get: { vm.autoLoginEnabled },
                    set: { vm.updateAutoLoginEnabled($0) }
                )) {
                    autoLoginLabel(title: "教务自动登录", subtitle: jwAutoSubtitle)
                }
                .padding(.vertical, CdsSpace.sm)
                Hairline()
                HStack(alignment: .center, spacing: CdsSpace.sm) {
                    Button {
                        showPowerDialog = true
                    } label: {
                        autoLoginLabel(title: "电费自动登录", subtitle: powerAutoSubtitle)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(CdsTapStyle())
                    Toggle("", isOn: Binding(
                        get: { powerVM.autoLoginEnabled },
                        set: { powerVM.updateAutoLoginEnabled($0) }
                    ))
                    .labelsHidden()
                }
                .padding(.vertical, CdsSpace.sm)
            }
        }
    }

    private func autoLoginLabel(title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.system(size: CdsType.body, weight: .medium))
                .foregroundStyle(c.ink)
            Text(subtitle)
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private var rowsCard: some View {
        CdsCard(padding: CdsSpace.xs) {
            mineRow(
                icon: "info.circle",
                title: "关于",
                subtitle: "TorchCat",
                trailing: version.isEmpty ? nil : "v\(version)"
            ) {
                dialog = .about
            }
            Hairline().padding(.horizontal, CdsSpace.md)
            mineRow(
                icon: "info.circle",
                title: "免责声明",
                subtitle: "学生自制，与学校官方无关"
            ) {
                dialog = .disclaimer
            }
        }
    }

    private func mineRow(
        icon: String,
        title: String,
        subtitle: String,
        trailing: String? = nil,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(alignment: .center, spacing: CdsSpace.md) {
                Image(systemName: icon)
                    .font(.system(size: 17, weight: .regular))
                    .foregroundStyle(c.inkSecondary)
                    .frame(width: 22)
                VStack(alignment: .leading, spacing: 1) {
                    Text(title)
                        .font(.system(size: CdsType.body, weight: .medium))
                        .foregroundStyle(c.ink)
                    Text(subtitle)
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                        .lineLimit(1)
                }
                Spacer()
                if let trailing {
                    Text(trailing)
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                }
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(c.muted)
            }
            .padding(.horizontal, CdsSpace.md)
            .padding(.vertical, CdsSpace.md)
            .contentShape(Rectangle())
        }
        .buttonStyle(CdsTapStyle())
    }
}

private struct PowerLoginSheet: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: PowerViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var mode: PowerLoginMode = .off
    @State private var username = ""
    @State private var password = ""
    @State private var loaded = false

    private var canSave: Bool {
        if mode != .independent { return true }
        return !username.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !password.isEmpty
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Text("电费自动登录")
                    .font(.system(size: CdsType.titleLg, weight: .bold))
                    .foregroundStyle(c.ink)
                Spacer()
                Button("取消") { dismiss() }
                    .foregroundStyle(c.inkSecondary)
                Button("保存") { save() }
                    .foregroundStyle(c.brand)
                    .fontWeight(.semibold)
                    .disabled(!canSave)
            }
            Spacer().frame(height: CdsSpace.lg)

            modeRow(.off, title: "关闭", subtitle: "停止自动刷新电量，并清除已保存的电费密码")
            modeRow(.reuseJw, title: "复用教务账号", subtitle: "使用教务自动登录保存的学号和密码")
            modeRow(.independent, title: "独立账号", subtitle: "单独保存统一认证学号和密码")

            if mode == .independent {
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
            guard !loaded else { return }
            loaded = true
            if !vm.autoLoginEnabled {
                mode = .off
            } else if vm.reuseJwCredentials {
                mode = .reuseJw
            } else {
                mode = .independent
            }
            if let saved = vm.loadPowerCredentials() {
                username = saved.username
                password = saved.password
            }
        }
    }

    private func modeRow(_ value: PowerLoginMode, title: String, subtitle: String) -> some View {
        Button {
            mode = value
        } label: {
            HStack(alignment: .center, spacing: CdsSpace.sm) {
                Image(systemName: mode == value ? "largecircle.fill.circle" : "circle")
                    .font(.system(size: 18))
                    .foregroundStyle(mode == value ? c.brand : c.muted)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: CdsType.body, weight: .medium))
                        .foregroundStyle(c.ink)
                    Text(subtitle)
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.muted)
                }
                Spacer()
            }
            .padding(.vertical, CdsSpace.sm)
            .contentShape(Rectangle())
        }
        .buttonStyle(CdsTapStyle())
    }

    private func save() {
        switch mode {
        case .off:
            vm.updateAutoLoginEnabled(false)
        case .reuseJw:
            vm.updateReuseJwCredentials(true)
            vm.updateAutoLoginEnabled(true)
        case .independent:
            vm.updateReuseJwCredentials(false)
            vm.savePowerCredentials(username: username, password: password)
        }
        dismiss()
    }
}
