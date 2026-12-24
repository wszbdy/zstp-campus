import SwiftUI
import UIKit

struct WaterCardView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: WaterViewModel

    private var pillInfo: (text: String, color: Color) {
        switch vm.state {
        case .idle: return ("未连接", c.muted)
        case .bluetoothOff: return ("蓝牙未开启", c.warning)
        case .scanning(_, let finished): return (finished ? "扫描完成" : "正在扫描", finished ? c.muted : c.accent)
        case .connecting: return ("连接中", c.brand)
        case .starting: return ("启动中", c.brand)
        case .running: return ("用水中", c.success)
        case .stopping: return ("结束中", c.brand)
        case .error: return ("未连接", c.danger)
        }
    }

    var body: some View {
        CdsCard {
            HStack(alignment: .center) {
                Text("宿舍用水")
                    .font(.system(size: CdsType.body))
                    .foregroundStyle(c.inkSecondary)
                Spacer()
                CdsPill(text: pillInfo.text, color: pillInfo.color)
            }
            Spacer().frame(height: CdsSpace.sm)
            content
        }
    }

    @ViewBuilder
    private var content: some View {
        switch vm.state {
        case .idle:
            Text("连接宿舍蓝牙水控器（常工电子）后可直接开启、结束用水，不经过微信。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: CdsSpace.lg)
            PrimaryPillButton(title: "扫描水控器") {
                vm.startScan()
            }

        case .bluetoothOff:
            Text("请先打开手机蓝牙，再扫描附近的水控器。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: CdsSpace.lg)
            PrimaryPillButton(title: "打开设置") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }

        case .scanning(let devices, let finished):
            if devices.isEmpty {
                Text(
                    finished
                        ? "没有扫描到已命名的蓝牙设备。请确认水控器已通电、手机靠近水控器，然后重试。"
                        : "正在搜索附近的蓝牙水控器…"
                )
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            } else {
                Text("点选你的水控器，连接成功后会自动开启用水（计时计费）。")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
                    .lineSpacing(4)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer().frame(height: CdsSpace.xs)
                ForEach(devices) { device in
                    Button {
                        vm.connect(device)
                    } label: {
                        HStack(alignment: .center) {
                            VStack(alignment: .leading, spacing: 1) {
                                Text(device.name)
                                    .font(.system(size: CdsType.body, weight: .medium))
                                    .foregroundStyle(c.ink)
                                Text(signalLabel(device.rssi))
                                    .font(.system(size: CdsType.caption))
                                    .foregroundStyle(c.muted)
                            }
                            Spacer()
                            Text("连接")
                                .font(.system(size: CdsType.bodySm, weight: .semibold))
                                .foregroundStyle(c.brand)
                        }
                        .padding(.vertical, CdsSpace.sm)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(CdsTapStyle())
                    if device.id != devices.last?.id {
                        Hairline()
                    }
                }
            }
            Spacer().frame(height: CdsSpace.md)
            if finished {
                PrimaryPillButton(title: "重新扫描") {
                    vm.startScan()
                }
            } else {
                Button {
                    vm.stopScan()
                } label: {
                    Text("停止扫描")
                        .font(.system(size: CdsType.bodySm, weight: .medium))
                        .foregroundStyle(c.brand)
                        .padding(.horizontal, CdsSpace.sm)
                        .padding(.vertical, CdsSpace.xs)
                }
                .buttonStyle(CdsTapStyle())
            }

        case .connecting(let name):
            Text("正在连接 \(name)…")
                .font(.system(size: CdsType.body))
                .foregroundStyle(c.ink)
            Spacer().frame(height: CdsSpace.xs)
            Text("连接成功后会自动开启用水。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.muted)

        case .starting(let name):
            Text("正在启动用水（\(name)）…")
                .font(.system(size: CdsType.body))
                .foregroundStyle(c.ink)
            Spacer().frame(height: CdsSpace.xs)
            Text("正在进行水控器握手与密钥校验，通常 1–2 秒。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.muted)

        case .running(let name, let startedAt):
            WaterRunningContent(deviceName: name, startedAt: startedAt) {
                vm.endSession()
            }

        case .stopping:
            Text("正在结束用水…")
                .font(.system(size: CdsType.body))
                .foregroundStyle(c.ink)
            Spacer().frame(height: CdsSpace.xs)
            Text("等待水控器确认后会自动断开蓝牙。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.muted)

        case .error(let message):
            Text(message)
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: CdsSpace.lg)
            PrimaryPillButton(title: "重新扫描") {
                vm.startScan()
            }
        }
    }

    private func signalLabel(_ rssi: Int) -> String {
        if rssi >= -60 { return "信号很强" }
        if rssi >= -75 { return "信号良好" }
        if rssi >= -90 { return "信号较弱" }
        return "信号很弱"
    }
}

private struct WaterRunningContent: View {
    @Environment(\.cds) private var c
    let deviceName: String
    let startedAt: Double
    let onEnd: () -> Void
    @State private var now = Date()

    var body: some View {
        let seconds = max(0, Int(now.timeIntervalSince1970 - startedAt))
        let elapsed = String(format: "%02d:%02d", seconds / 60, seconds % 60)
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .lastTextBaseline, spacing: CdsSpace.sm) {
                Text(elapsed)
                    .font(.system(size: CdsType.numLg, weight: .bold))
                    .foregroundStyle(c.ink)
                    .monospacedDigit()
                Text("用水中 · \(deviceName)")
                    .font(.system(size: CdsType.bodySm))
                    .foregroundStyle(c.inkSecondary)
            }
            Spacer().frame(height: CdsSpace.sm)
            Text("离开本页不会自动结束用水，用完请点下方按钮，否则会持续计费。")
                .font(.system(size: CdsType.bodySm))
                .foregroundStyle(c.muted)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: CdsSpace.lg)
            Button(action: onEnd) {
                Text("结束用水")
                    .font(.system(size: CdsType.label, weight: .semibold))
                    .foregroundStyle(c.danger)
                    .padding(.horizontal, CdsSpace.xl)
                    .padding(.vertical, CdsSpace.md)
                    .background(c.danger.opacity(0.14))
                    .clipShape(Capsule())
            }
            .buttonStyle(CdsTapStyle())
        }
        .task {
            while !Task.isCancelled {
                now = Date()
                try? await Task.sleep(nanoseconds: 500_000_000)
            }
        }
    }
}
