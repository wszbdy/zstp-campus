import SwiftUI
import WebKit

struct CetView: View {
    @Environment(\.cds) private var c
    let onBack: () -> Void
    private let store = CetStore()
    @State private var saved: CetResult?
    @State private var showWeb = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Spacer().frame(height: CdsSpace.md)
                BackHeader(title: "四六级", onBack: onBack)
                Spacer().frame(height: CdsSpace.lg)
                CdsCard {
                    Text("全国大学英语四、六级考试")
                        .font(.system(size: CdsType.title, weight: .semibold))
                        .foregroundStyle(c.ink)
                    Spacer().frame(height: CdsSpace.sm)
                    Text("通过中国教育考试网官方查询页查询：输入姓名、证件号码/准考证号和验证码，读取到成绩后只保存在本机。")
                        .font(.system(size: CdsType.body))
                        .foregroundStyle(c.inkSecondary)
                        .lineSpacing(4)
                        .fixedSize(horizontal: false, vertical: true)
                    Spacer().frame(height: CdsSpace.lg)
                    PrimaryPillButton(title: "打开官方查询页") {
                        showWeb = true
                    }
                }
                if let result = saved {
                    Spacer().frame(height: CdsSpace.md)
                    CdsCard {
                        HStack(alignment: .center) {
                            Text("上次查询结果")
                                .font(.system(size: CdsType.title, weight: .semibold))
                                .foregroundStyle(c.ink)
                            Spacer()
                            Text(formatShortTime(result.updatedAt))
                                .font(.system(size: CdsType.caption))
                                .foregroundStyle(c.muted)
                        }
                        Spacer().frame(height: CdsSpace.lg)
                        HStack(alignment: .top, spacing: 0) {
                            cetMetric(result.totalScore.map(String.init) ?? "—", label: "笔试总分")
                            cetMetric(result.oralGrade ?? "—", label: "口试等级")
                        }
                    }
                }
                Spacer().frame(height: CdsSpace.xxl)
            }
            .padding(.horizontal, CdsSpace.lg)
        }
        .onAppear {
            if saved == nil {
                saved = store.load()
            }
        }
        .fullScreenCover(isPresented: $showWeb) {
            CetWebViewScreen(
                onClose: { showWeb = false },
                onResult: { parsed in
                    let result = CetResult(
                        totalScore: parsed.totalScore,
                        oralGrade: parsed.oralGrade,
                        updatedAt: Date().timeIntervalSince1970
                    )
                    store.save(result)
                    saved = result
                    showWeb = false
                }
            )
            .environment(\.cds, c)
        }
    }

    private func cetMetric(_ value: String, label: String) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(.system(size: CdsType.numLg, weight: .bold))
                .foregroundStyle(c.ink)
            Text(label)
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
        }
        .frame(maxWidth: .infinity)
    }
}

struct CetWebViewScreen: View {
    @Environment(\.cds) private var c
    let onClose: () -> Void
    let onResult: (ParsedCet) -> Void
    @State private var status = "正在打开中国教育考试网…"
    @State private var progress: Double = 0

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: CdsSpace.sm) {
                Button(action: onClose) {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(c.ink)
                        .frame(width: 36, height: 36)
                        .background(c.s2)
                        .clipShape(Circle())
                }
                .buttonStyle(CdsTapStyle())
                VStack(alignment: .leading, spacing: 1) {
                    Text("四六级查询")
                        .font(.system(size: CdsType.titleLg, weight: .bold))
                        .foregroundStyle(c.ink)
                    Text(status)
                        .font(.system(size: CdsType.caption))
                        .foregroundStyle(c.inkSecondary)
                        .lineLimit(1)
                }
                Spacer()
            }
            .padding(.horizontal, CdsSpace.lg)
            .padding(.vertical, CdsSpace.sm)

            if progress > 0 && progress < 1 {
                ProgressView(value: progress)
                    .tint(c.brand)
                    .padding(.horizontal, CdsSpace.lg)
            }

            CetWebView(status: $status, progress: $progress, onResult: onResult)
                .padding(.horizontal, CdsSpace.sm)
                .clipShape(RoundedRectangle(cornerRadius: CdsRadius.xl, style: .continuous))
                .background(Color.white)

            Text("官方查询页：输入姓名、证件号/准考证号和验证码；只读查询，成绩只保存在本机。")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
                .padding(.horizontal, CdsSpace.lg)
                .padding(.vertical, CdsSpace.sm)
        }
        .background(c.page.ignoresSafeArea())
    }
}

private struct CetWebView: UIViewRepresentable {
    @Binding var status: String
    @Binding var progress: Double
    let onResult: (ParsedCet) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator
        context.coordinator.webView = webView
        context.coordinator.progressObservation = webView.observe(\.estimatedProgress, options: [.new]) {
            [weak coordinator = context.coordinator] view, _ in
            let value = view.estimatedProgress
            DispatchQueue.main.async {
                coordinator?.parent.progress = value
            }
        }
        if let url = URL(string: "https://cet.neea.edu.cn/cet/") {
            webView.load(URLRequest(url: url))
        }
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}

    static func dismantleUIView(_ webView: WKWebView, coordinator: Coordinator) {
        coordinator.stop()
    }

    final class Coordinator: NSObject, WKNavigationDelegate {
        var parent: CetWebView
        weak var webView: WKWebView?
        var progressObservation: NSKeyValueObservation?
        private var polling = false
        private var found = false

        init(_ parent: CetWebView) {
            self.parent = parent
        }

        deinit {
            stop()
        }

        func stop() {
            found = true
            polling = false
            progressObservation?.invalidate()
            progressObservation = nil
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            DispatchQueue.main.async {
                self.parent.progress = 1.0
            }
            startPolling()
        }

        private func startPolling() {
            if polling || found { return }
            polling = true
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { [weak self] in
                self?.poll()
            }
        }

        private func poll() {
            guard !found else {
                polling = false
                return
            }
            guard let webView else {
                polling = false
                return
            }
            webView.evaluateJavaScript("(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()") {
                [weak self] result, _ in
                guard let self, !self.found else { return }
                let text = result as? String ?? ""
                if let parsed = parseCetResultText(text) {
                    self.found = true
                    self.polling = false
                    self.parent.onResult(parsed)
                    return
                }
                let update: String
                if text.contains("查询") && (text.contains("姓名") || text.contains("准考证")) {
                    update = "请在页面输入姓名、证件号/准考证号和验证码查询"
                } else if text.contains("未开放") || text.contains("尚未") {
                    update = "当前不在成绩查询开放时段"
                } else {
                    update = "正在打开官方成绩查询页…"
                }
                DispatchQueue.main.async {
                    self.parent.status = update
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) { [weak self] in
                    self?.poll()
                }
            }
        }
    }
}
