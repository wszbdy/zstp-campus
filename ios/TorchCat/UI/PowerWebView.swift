import SwiftUI
import WebKit

private let powerHomeURL = "https://ecardhall.zstp.edu.cn/"
private let powerTextJS = "(function(){try{return document.body?document.body.innerText:''}catch(e){return ''}})()"
private let clickPowerJS = """
(function(){
  try{
    var all=document.querySelectorAll('*');
    for(var i=0;i<all.length;i++){
      var el=all[i];
      if(el.children.length===0 && (el.textContent||'').trim()==='电费充值'){
        el.click();
        if(el.parentElement){ el.parentElement.click(); }
        return 'clicked';
      }
    }
  }catch(e){}
  return 'none';
})()
"""

struct CapturedCredentials: Identifiable {
    let id = UUID()
    let username: String
    let password: String
}

struct PowerWebView: View {
    @Environment(\.cds) private var c
    @ObservedObject var vm: PowerViewModel
    @State private var status = "正在打开学校统一认证…"
    @State private var progress: Double = 0
    @State private var capturedCredentials: CapturedCredentials?
    @State private var credentialPrompted = false

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: CdsSpace.sm) {
                Button {
                    vm.closeWeb()
                } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(c.ink)
                        .frame(width: 36, height: 36)
                        .background(c.s2)
                        .clipShape(Circle())
                }
                .buttonStyle(CdsTapStyle())
                VStack(alignment: .leading, spacing: 1) {
                    Text("电费查询")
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

            PowerWebContainer(
                status: $status,
                progress: $progress,
                onReading: { reading in vm.onReading(reading) },
                onCredentials: { username, password in
                    if !credentialPrompted, capturedCredentials == nil, !username.isEmpty, !password.isEmpty {
                        capturedCredentials = CapturedCredentials(username: username, password: password)
                    }
                }
            )
            .padding(.horizontal, CdsSpace.sm)
            .clipShape(RoundedRectangle(cornerRadius: CdsRadius.xl, style: .continuous))
            .background(Color.white)

            Text("登录后自动打开「电费充值」并读取剩余电量；只读，不会执行充值。")
                .font(.system(size: CdsType.caption))
                .foregroundStyle(c.muted)
                .padding(.horizontal, CdsSpace.lg)
                .padding(.vertical, CdsSpace.sm)
        }
        .background(c.page.ignoresSafeArea())
        .alert(item: $capturedCredentials) { item in
            Alert(
                title: Text("保存统一认证账号？"),
                message: Text("检测到本次手动登录使用的账号 \(item.username)。是否加密保存在本机，用于电费会话过期时自动重新登录？账号密码仅保存在本机，不会上传。"),
                primaryButton: .default(Text("保存")) {
                    credentialPrompted = true
                    vm.savePowerCredentials(username: item.username, password: item.password)
                },
                secondaryButton: .cancel(Text("不保存")) {
                    credentialPrompted = true
                }
            )
        }
    }
}


private let credentialHookJS = """
(function(){
  try{
    var host = location.hostname || '';
    if(host.indexOf('zstp.edu.cn') < 0) return;
    if(window.__zstpCredHook) return;
    window.__zstpCredHook = true;
    function report(){
      try{
        var u=document.querySelector('input[name="username"], input#username, input[name="yhm"], input[name="account"], input[type="text"], input[type="tel"]');
        var p=document.querySelector('input[type="password"]');
        if(u && p && u.value && p.value && window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.zstpCred){
          window.webkit.messageHandlers.zstpCred.postMessage({username: u.value, password: p.value});
        }
      }catch(e){}
    }
    document.addEventListener('submit', report, true);
    document.addEventListener('keydown', function(e){ if(e.key==='Enter') setTimeout(report, 50); }, true);
    document.addEventListener('click', function(e){
      var t=e.target;
      if(t && (t.type==='submit' || /登录|登 录/.test((t.textContent||'')))) setTimeout(report, 50);
    }, true);
  }catch(e){}
})()
"""

private struct PowerWebContainer: UIViewRepresentable {
    @Binding var status: String
    @Binding var progress: Double
    let onReading: (PowerReading) -> Void
    let onCredentials: (String, String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        config.userContentController.add(context.coordinator, name: "zstpCred")
        config.userContentController.addUserScript(WKUserScript(source: credentialHookJS, injectionTime: .atDocumentEnd, forMainFrameOnly: true))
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
        if let url = URL(string: powerHomeURL) {
            webView.load(URLRequest(url: url))
        }
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}

    static func dismantleUIView(_ webView: WKWebView, coordinator: Coordinator) {
        coordinator.stop()
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKScriptMessageHandler {
        var parent: PowerWebContainer
        weak var webView: WKWebView?
        var progressObservation: NSKeyValueObservation?
        private var polling = false
        private var found = false
        private var clickAttempts = 0

        init(_ parent: PowerWebContainer) {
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

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.name == "zstpCred", let body = message.body as? [String: Any],
                  let username = body["username"] as? String,
                  let password = body["password"] as? String
            else { return }
            DispatchQueue.main.async {
                self.parent.onCredentials(username, password)
            }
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
            webView.evaluateJavaScript(powerTextJS) { [weak self] result, _ in
                guard let self, !self.found else { return }
                let text = result as? String ?? ""
                if let reading = parsePowerReading(text) {
                    self.found = true
                    self.polling = false
                    self.parent.onReading(reading)
                    return
                }
                let loginPage = text.contains("统一身份认证") || text.contains("账号登录")
                    || text.contains("请输入学号") || text.contains("用户登录")
                if text.contains("电费充值") && self.clickAttempts < 2 {
                    self.clickAttempts += 1
                    DispatchQueue.main.async {
                        self.parent.status = "已进入服务大厅，正在打开电费查询…"
                    }
                    webView.evaluateJavaScript(clickPowerJS, completionHandler: nil)
                } else if loginPage {
                    DispatchQueue.main.async {
                        self.parent.status = "请使用学号 + 密码登录学校统一认证"
                    }
                } else {
                    DispatchQueue.main.async {
                        self.parent.status = "正在读取宿舍电费…"
                    }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) { [weak self] in
                    self?.poll()
                }
            }
        }
    }
}
