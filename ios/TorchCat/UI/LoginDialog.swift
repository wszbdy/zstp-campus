import SwiftUI
import UIKit

struct LoginDialog: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: JwViewModel
    @State private var username = ""
    @State private var password = ""
    @State private var captcha = ""
    @State private var rememberPassword = true

    private var isLoading: Bool {
        if case .loading = vm.loginState { return true }
        return false
    }

    private var captchaState: (image: Data?, message: String)? {
        if case .needCaptcha(let image, let message) = vm.loginState { return (image, message) }
        return nil
    }

    private var captchaStamp: Int {
        if case .needCaptcha(let image, _) = vm.loginState { return image?.count ?? -1 }
        return 0
    }

    private var errorMessage: String? {
        if case .error(let message) = vm.loginState { return message }
        return nil
    }

    var body: some View {
        ZStack {
            Color.black.opacity(0.35)
                .ignoresSafeArea()
                .onTapGesture {
                    if !isLoading { vm.dismissLogin() }
                }
            VStack(alignment: .leading, spacing: 0) {
                Text("登录教务")
                    .font(.system(size: CdsType.titleLg, weight: .bold))
                    .foregroundStyle(c.ink)
                Text("正方教务 · 凭据仅加密保存在本机")
                    .font(.system(size: CdsType.caption))
                    .foregroundStyle(c.muted)
                    .padding(.top, 2)
                Spacer().frame(height: CdsSpace.lg)

                TextField("学号", text: $username)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .keyboardType(.asciiCapable)
                    .disabled(isLoading)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 11)
                    .background(c.s1)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(c.hairline, lineWidth: 0.5)
                    )
                    .foregroundStyle(c.ink)
                    .onChange(of: username) { _, _ in vm.clearLoginError() }

                Spacer().frame(height: CdsSpace.sm)

                SecureField("密码", text: $password)
                    .disabled(isLoading)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 11)
                    .background(c.s1)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(c.hairline, lineWidth: 0.5)
                    )
                    .foregroundStyle(c.ink)
                    .onChange(of: password) { _, _ in vm.clearLoginError() }

                Spacer().frame(height: CdsSpace.sm)
                Toggle(isOn: $rememberPassword) {
                    Text("记住密码并自动登录")
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.inkSecondary)
                }
                .disabled(isLoading)

                if let captchaState {
                    Spacer().frame(height: CdsSpace.sm)
                    HStack(spacing: CdsSpace.sm) {
                        TextField("验证码", text: $captcha)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .disabled(isLoading)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 11)
                            .background(c.s1)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .foregroundStyle(c.ink)
                            .onChange(of: captcha) { _, _ in vm.clearLoginError() }
                        if let data = captchaState.image, let image = UIImage(data: data) {
                            Image(uiImage: image)
                                .resizable()
                                .scaledToFit()
                                .frame(width: 104, height: 48)
                                .background(c.s1)
                                .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        }
                    }
                    if !captchaState.message.isEmpty {
                        Text(captchaState.message)
                            .font(.system(size: CdsType.caption))
                            .foregroundStyle(c.inkSecondary)
                            .padding(.top, CdsSpace.xs)
                    }
                }

                if let errorMessage {
                    Text(errorMessage)
                        .font(.system(size: CdsType.bodySm))
                        .foregroundStyle(c.danger)
                        .padding(.top, CdsSpace.sm)
                }

                Spacer().frame(height: CdsSpace.lg)
                HStack(spacing: CdsSpace.sm) {
                    Button {
                        vm.submitLogin(
                            usernameInput: username,
                            password: password,
                            captcha: captchaState != nil ? captcha : nil,
                            remember: rememberPassword
                        )
                    } label: {
                        Text(isLoading ? "登录中…" : "登录")
                            .font(.system(size: CdsType.label, weight: .semibold))
                            .foregroundStyle(c.onBrand)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, CdsSpace.md)
                            .background(isLoading ? c.muted : c.brand)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(CdsTapStyle(enabled: !isLoading))
                    .disabled(isLoading)

                    Button {
                        if !isLoading { vm.dismissLogin() }
                    } label: {
                        Text("取消")
                            .font(.system(size: CdsType.label))
                            .foregroundStyle(c.inkSecondary)
                            .padding(.horizontal, CdsSpace.lg)
                            .padding(.vertical, CdsSpace.md)
                            .background(c.s1)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(CdsTapStyle(enabled: !isLoading))
                    .disabled(isLoading)
                }
            }
            .padding(CdsSpace.xl)
            .frame(maxWidth: .infinity)
            .background(c.s2)
            .clipShape(RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: CdsRadius.composer, style: .continuous)
                    .stroke(c.hairline, lineWidth: 0.5)
            )
            .padding(.horizontal, 24)
        }
        .onAppear {
            let saved = vm.savedLoginCredential()
            if username.isEmpty {
                username = saved?.username ?? vm.account
            }
            if password.isEmpty {
                password = saved?.password ?? ""
            }
            rememberPassword = vm.autoLoginEnabled
        }
        .onChange(of: captchaStamp) { _, _ in
            captcha = ""
        }
    }
}
