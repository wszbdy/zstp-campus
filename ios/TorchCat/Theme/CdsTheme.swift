import SwiftUI

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255.0,
            green: Double((hex >> 8) & 0xFF) / 255.0,
            blue: Double(hex & 0xFF) / 255.0,
            opacity: alpha
        )
    }
}

struct CdsColors {
    let page: Color
    let s0: Color
    let s1: Color
    let s2: Color
    let ink: Color
    let inkSecondary: Color
    let muted: Color
    let hairline: Color
    let brand: Color
    let onBrand: Color
    let accent: Color
    let danger: Color
    let success: Color
    let warning: Color
    let isDark: Bool

    static let light = CdsColors(
        page: Color(hex: 0xF3F4F6),
        s0: Color(hex: 0xF7F8FA),
        s1: Color(hex: 0xFBFBFC),
        s2: Color(hex: 0xFFFFFF),
        ink: Color(hex: 0x1A1A19),
        inkSecondary: Color(hex: 0x52514E),
        muted: Color(hex: 0x898781),
        hairline: Color(hex: 0x20201F, alpha: 0x14 / 255.0),
        brand: Color(hex: 0x1D4E89),
        onBrand: Color(hex: 0xFFFFFF),
        accent: Color(hex: 0x2A78D6),
        danger: Color(hex: 0xD03B3B),
        success: Color(hex: 0x009300),
        warning: Color(hex: 0xFAB219),
        isDark: false
    )

    static let dark = CdsColors(
        page: Color(hex: 0x0B0B0B),
        s0: Color(hex: 0x111112),
        s1: Color(hex: 0x151515),
        s2: Color(hex: 0x1A1A19),
        ink: Color(hex: 0xF0F0F2),
        inkSecondary: Color(hex: 0xB7B7BC),
        muted: Color(hex: 0x8E8E93),
        hairline: Color(hex: 0xFFFFFF, alpha: 0x24 / 255.0),
        brand: Color(hex: 0x6EA8E8),
        onBrand: Color(hex: 0x07131F),
        accent: Color(hex: 0x6EA8E8),
        danger: Color(hex: 0xE06A6A),
        success: Color(hex: 0x4CB04C),
        warning: Color(hex: 0xF0B43A),
        isDark: true
    )
}

private struct CdsColorsKey: EnvironmentKey {
    static let defaultValue: CdsColors = .light
}

extension EnvironmentValues {
    var cds: CdsColors {
        get { self[CdsColorsKey.self] }
        set { self[CdsColorsKey.self] = newValue }
    }
}

enum CdsSpace {
    static let hairline: CGFloat = 2
    static let xs: CGFloat = 4
    static let sm: CGFloat = 8
    static let md: CGFloat = 12
    static let lg: CGFloat = 16
    static let xl: CGFloat = 24
    static let xxl: CGFloat = 32
}

enum CdsRadius {
    static let sm: CGFloat = 6
    static let md: CGFloat = 8
    static let lg: CGFloat = 12
    static let xl: CGFloat = 16
    static let xxl: CGFloat = 20
    static let composer: CGFloat = 24
    static let courseCell: CGFloat = 10
}

enum CdsType {
    static let body: CGFloat = 13
    static let bodySm: CGFloat = 12
    static let caption: CGFloat = 11
    static let label: CGFloat = 12
    static let title: CGFloat = 15
    static let titleLg: CGFloat = 17
    static let display: CGFloat = 22
    static let numLg: CGFloat = 26
    static let numXl: CGFloat = 62
}

/// Press feedback shared by buttons across the app.
struct CdsTapStyle: ButtonStyle {
    var enabled: Bool = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && enabled ? 0.985 : 1.0)
            .opacity(configuration.isPressed && enabled ? 0.9 : 1.0)
            .animation(.easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

struct CdsCard<Content: View>: View {
    @Environment(\.cds) private var c
    var padding: CGFloat
    var content: () -> Content

    init(padding: CGFloat = CdsSpace.lg, @ViewBuilder content: @escaping () -> Content) {
        self.padding = padding
        self.content = content
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(padding)
        .background(c.s2)
        .clipShape(RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous)
                .stroke(c.hairline, lineWidth: 0.5)
        )
    }
}

struct CdsPill: View {
    let text: String
    let color: Color

    var body: some View {
        Text(text)
            .font(.system(size: CdsType.caption, weight: .medium))
            .foregroundStyle(color)
            .padding(.horizontal, CdsSpace.sm)
            .padding(.vertical, 3)
            .background(color.opacity(0.10))
            .clipShape(Capsule())
            .lineLimit(1)
    }
}

struct PrimaryPillButton: View {
    @Environment(\.cds) private var c
    let title: String
    var background: Color? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: CdsType.label, weight: .semibold))
                .foregroundStyle(c.onBrand)
                .padding(.horizontal, CdsSpace.lg)
                .padding(.vertical, CdsSpace.sm)
                .background(background ?? c.brand)
                .clipShape(Capsule())
        }
        .buttonStyle(CdsTapStyle())
    }
}

struct SecondaryPillButton: View {
    @Environment(\.cds) private var c
    let title: String
    var foreground: Color? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: CdsType.label, weight: .semibold))
                .foregroundStyle(foreground ?? c.brand)
                .padding(.horizontal, CdsSpace.lg)
                .padding(.vertical, CdsSpace.sm)
                .background(c.s1)
                .clipShape(Capsule())
        }
        .buttonStyle(CdsTapStyle())
    }
}

struct BackHeader: View {
    @Environment(\.cds) private var c
    let title: String
    let onBack: () -> Void

    var body: some View {
        HStack(spacing: CdsSpace.sm) {
            Button(action: onBack) {
                Image(systemName: "chevron.left")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(c.ink)
                    .frame(width: 36, height: 36)
                    .background(c.s2)
                    .clipShape(Circle())
            }
            .buttonStyle(CdsTapStyle())
            Text(title)
                .font(.system(size: CdsType.display, weight: .bold))
                .foregroundStyle(c.ink)
            Spacer()
        }
    }
}

struct EmptyStateCard: View {
    @Environment(\.cds) private var c
    let title: String
    let message: String
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        CdsCard {
            Text(title)
                .font(.system(size: CdsType.titleLg, weight: .semibold))
                .foregroundStyle(c.ink)
            Spacer().frame(height: CdsSpace.sm)
            Text(message)
                .font(.system(size: CdsType.body))
                .foregroundStyle(c.inkSecondary)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
            if let actionTitle, let action {
                Spacer().frame(height: CdsSpace.lg)
                PrimaryPillButton(title: actionTitle, action: action)
            }
        }
    }
}

struct Hairline: View {
    @Environment(\.cds) private var c

    var body: some View {
        Rectangle()
            .fill(c.hairline)
            .frame(height: 1)
    }
}
