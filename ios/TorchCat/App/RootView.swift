import SwiftUI

enum MainTab: Int, CaseIterable, Identifiable {
    case today, schedule, study, life, mine

    var id: Int { rawValue }

    var title: String {
        switch self {
        case .today: return "今日课程"
        case .schedule: return "课表"
        case .study: return "学习"
        case .life: return "生活"
        case .mine: return "我的"
        }
    }

    var icon: String {
        switch self {
        case .today: return "sun.max"
        case .schedule: return "calendar"
        case .study: return "graduationcap"
        case .life: return "drop"
        case .mine: return "person"
        }
    }
}

struct LiquidTabBar: View {
    @Environment(\.cds) private var c
    let tabs: [MainTab]
    @Binding var selected: MainTab
    @Namespace private var thumbNS

    var body: some View {
        HStack(spacing: 0) {
            ForEach(tabs) { tab in
                Button {
                    withAnimation(.spring(response: 0.42, dampingFraction: 0.72)) {
                        selected = tab
                    }
                } label: {
                    VStack(spacing: 2) {
                        Image(systemName: tab.icon)
                            .font(.system(size: 19, weight: .medium))
                        Text(tab.title)
                            .font(.system(size: CdsType.caption, weight: tab == selected ? .semibold : .medium))
                            .lineLimit(1)
                    }
                    .foregroundStyle(tab == selected ? c.ink : c.muted)
                    .frame(maxWidth: .infinity)
                    .frame(height: 54)
                    .background {
                        if tab == selected {
                            Capsule(style: .continuous)
                                .fill(
                                    LinearGradient(
                                        colors: c.isDark
                                            ? [
                                                Color.white.opacity(0.25),
                                                Color.white.opacity(0.11),
                                                Color(hex: 0xD2E8FF, alpha: 0.17),
                                            ]
                                            : [
                                                Color.white.opacity(0.94),
                                                Color.white.opacity(0.72),
                                                Color(hex: 0xF0F5FF, alpha: 0.86),
                                            ],
                                        startPoint: .top,
                                        endPoint: .bottom
                                    )
                                )
                                .overlay(
                                    Capsule(style: .continuous)
                                        .stroke(Color.white.opacity(c.isDark ? 0.26 : 0.9), lineWidth: 0.5)
                                )
                                .shadow(color: Color.black.opacity(0.18), radius: 5, x: 0, y: 2)
                                .matchedGeometryEffect(id: "tab-thumb", in: thumbNS)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(CdsTapStyle())
            }
        }
        .padding(4)
        .background(
            Capsule(style: .continuous)
                .fill(
                    LinearGradient(
                        colors: c.isDark
                            ? [Color.white.opacity(0.09), Color.white.opacity(0.05)]
                            : [Color(hex: 0x767680, alpha: 0.14), Color(hex: 0x767680, alpha: 0.09)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .overlay(
                    Capsule(style: .continuous)
                        .stroke(c.isDark ? Color.white.opacity(0.16) : Color.black.opacity(0.15), lineWidth: 0.5)
                )
        )
        .padding(.horizontal, CdsSpace.lg)
        .padding(.vertical, CdsSpace.sm)
    }
}

struct RootView: View {
    @Environment(\.colorScheme) private var systemScheme
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var jwVM = JwViewModel()
    @StateObject private var powerVM = PowerViewModel()
    @StateObject private var waterVM = WaterViewModel()
    @State private var tab: MainTab = .today

    private var colors: CdsColors { systemScheme == .dark ? .dark : .light }

    var body: some View {
        ZStack {
            colors.page.ignoresSafeArea()
            VStack(spacing: 0) {
                Group {
                    switch tab {
                    case .today:
                        TodayView(vm: jwVM)
                    case .schedule:
                        ScheduleView(vm: jwVM)
                    case .study:
                        StudyView(vm: jwVM)
                    case .life:
                        LifeView(powerVM: powerVM, waterVM: waterVM)
                    case .mine:
                        MineView(vm: jwVM, powerVM: powerVM)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                LiquidTabBar(tabs: MainTab.allCases, selected: $tab)
            }

            if jwVM.loginVisible {
                LoginDialog(vm: jwVM)
            }
        }
        .environment(\.cds, colors)
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                jwVM.checkSessionOnStart()
                powerVM.refreshOnStart()
                WidgetSync.refreshFromCurrentTermCache()
            }
        }
        .onAppear {
            powerVM.onJwCredentialInvalidated = { [jwVM] in
                jwVM.markCredentialInvalidated()
            }
            WidgetSync.refreshFromCurrentTermCache()
        }
        .onOpenURL { url in
            if url.scheme?.lowercased() == "torchcat" {
                tab = .today
            }
        }
        .fullScreenCover(isPresented: $powerVM.webVisible) {
            PowerWebView(vm: powerVM)
                .environment(\.cds, colors)
        }
    }
}
