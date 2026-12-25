import SwiftUI

enum MineDialog: String, Identifiable {
    case logout
    case about
    case disclaimer

    var id: String { rawValue }
}

struct MineView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @ObservedObject var powerVM: PowerViewModel
    @State private var dialog: MineDialog?

    private var version: String {
        (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? ""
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
                Spacer().frame(height: CdsSpace.xl)
                Text("数据只保存在本机，不接入广告或第三方统计；电费查询只读，不执行充值；蓝牙水控用完请及时结束用水。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.muted)
                    .lineSpacing(4)
                    .padding(.horizontal, CdsSpace.xs)
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .alert(item: $dialog) { item in
            switch item {
            case .logout:
                return Alert(
                    title: Text("退出教务登录"),
                    message: Text("将清除本机保存的正方教务登录会话，不影响学校账号；已导入的课表与已查询的成绩缓存仍可离线查看。"),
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
                    Text(vm.loggedIn ? "已登录教务" : "未登录")
                        .font(.system(size: CdsType.titleLg, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Text(vm.loggedIn && !vm.account.isEmpty ? "学号 \(vm.account)" : "登录教务后可导入课表、查成绩")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.inkSecondary)
                }
                Spacer()
                CdsPill(text: vm.loggedIn ? "教务在线" : "未登录", color: vm.loggedIn ? c.success : c.muted)
            }
        }
    }

    private var autoLoginCard: some View {
        CdsCard(padding: CdsSpace.md) {
            VStack(alignment: .leading, spacing: CdsSpace.md) {
                Toggle(isOn: Binding(
                    get: { vm.autoLoginEnabled },
                    set: { vm.updateAutoLoginEnabled($0) }
                )) {
                    autoLoginLabel(
                        title: "教务自动登录",
                        subtitle: !vm.autoLoginEnabled
                            ? "已关闭 · 关闭会清除已保存的教务密码"
                            : (vm.hasSavedCredentials
                                ? "登录失效时自动重新登录并继续导入课表"
                                : "已开启 · 登录教务时勾选「记住密码并自动登录」即可保存凭据")
                    )
                }
                Hairline()
                Toggle(isOn: Binding(
                    get: { powerVM.autoLoginEnabled },
                    set: { powerVM.updateAutoLoginEnabled($0) }
                )) {
                    autoLoginLabel(
                        title: "电费自动登录",
                        subtitle: !powerVM.autoLoginEnabled
                            ? "已关闭 · 关闭会清除已保存的电费密码"
                            : (powerVM.reuseJwCredentials
                                ? "复用教务账号密码，会话过期时自动登录统一认证"
                                : (powerVM.hasPowerCredentials
                                    ? "已保存账号 \(powerVM.savedPowerUsername ?? "")，会话过期时自动登录"
                                    : "未设置统一认证账号 · 可在「生活」页设置"))
                    )
                }
                Hairline()
                Toggle(isOn: Binding(
                    get: { powerVM.reuseJwCredentials },
                    set: { powerVM.updateReuseJwCredentials($0) }
                )) {
                    autoLoginLabel(title: "电费复用教务账号密码", subtitle: "电费自动登录直接使用教务学号和密码")
                }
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
                icon: "lock",
                title: "账号与会话",
                subtitle: vm.loggedIn
                    ? "已登录\(vm.account.isEmpty ? "" : " · \(vm.account)") · 点击退出"
                    : "未登录 · 点击登录教务"
            ) {
                if vm.loggedIn {
                    dialog = .logout
                } else {
                    vm.openLogin()
                }
            }
            Hairline().padding(.horizontal, CdsSpace.md)
            mineRow(
                icon: "info.circle",
                title: "关于",
                subtitle: version.isEmpty ? "TorchCat" : "TorchCat v\(version)"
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

    private func mineRow(icon: String, title: String, subtitle: String, action: @escaping () -> Void) -> some View {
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
