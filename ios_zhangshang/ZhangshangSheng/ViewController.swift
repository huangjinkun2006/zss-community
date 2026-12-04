import UIKit
import WebKit

/// iOS 版「掌上求生」—— 复刻安卓 com.kos.zss 的行为
/// 核心：WKWebView 加载真服统计网页，JS Bridge 实现 token/凭据加密保存、自动登录、快照缓存
class ViewController: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {

    var webView: WKWebView!
    let BASE = "http://8.148.81.243"
    let START_URL = "http://8.148.81.243/stats"

    // 存储键
    let PREFS_TOKEN = "zss2_token"
    let PREFS_CREDS = "zss2_creds"       // {"a":account,"p":password} (加密)
    let PREFS_SNAP  = "zss2_last_good"   // 上次成功页面的 HTML

    var lastURL = "http://8.148.81.243/stats"
    var didLoadGood = false

    // MARK: - 简易 AES-GCM 加密（对齐安卓 AES/GCM/NoPadding，密钥存 Keychain）
    let crypto = SecureStore()

    // MARK: - 诊断日志（写到 Documents，便于越狱设备排查白屏）
    let dbgPath = NSHomeDirectory() + "/Documents/zss_debug.log"
    var statusLabel: UILabel?
    func dbg(_ s: String) {
        let line = "[\(Date())] \(s)\n"
        if let d = line.data(using: .utf8) {
            if let h = FileHandle(forWritingAtPath: dbgPath) {
                h.seekToEndOfFile(); h.write(d); h.closeFile()
            } else {
                try? d.write(to: URL(fileURLWithPath: dbgPath))
            }
        }
        DispatchQueue.main.async { self.statusLabel?.text = s }
    }

    override func loadView() {
        let cfg = WKWebViewConfiguration()

        // JS -> Native bridge, 名称 KOS（对应安卓 addJavascriptInterface(KOS)）
        let cc = WKUserContentController()
        cc.add(self, name: "KOS")
        cfg.userContentController = cc

        // 注入的 JS（对齐安卓 injectJs）—— buildJs() 的核心
        let js = """
        (function(){
          function KOScall(m,a){try{window.webkit.messageHandlers.KOS.postMessage({m:m,a:a});}catch(e){}}
          window.KOS = {
            onToken: function(t){ KOScall('onToken',t); },
            rememberCreds: function(a,p){ KOScall('rememberCreds',{a:a,p:p}); },
            getCreds: function(){ return window.__zss_creds || ''; },
            logout: function(){ KOScall('logout',''); },
            saveSnapshot: function(h){ KOScall('saveSnapshot',h); }
          };
          var href=location.href;
          var m=href.match(/[?&]t=([^&#]+)/);
          if(m){ try{ window.KOS.onToken(decodeURIComponent(m[1])); }catch(e){} }
          var f=document.querySelector('form[action="/login"]');
          if(f){
            if(!f.__zssHook){
              f.__zssHook=1;
              f.addEventListener('submit',function(){
                try{ var a=f.querySelector('input[name=account]'),p=f.querySelector('input[name=password]');
                     if(a&&p){ window.KOS.rememberCreds(a.value,p.value); } }catch(e){}
              });
            }
            try{
              var c=window.KOS.getCreds();
              var o=c?JSON.parse(c):null;
              if(o&&o.a&&o.p&&!sessionStorage.zssAuto){
                var a=f.querySelector('input[name=account]'),p=f.querySelector('input[name=password]');
                if(a&&p){ a.value=o.a||''; p.value=o.p||''; sessionStorage.zssAuto='1'; setTimeout(function(){f.submit();},120); }
              }
            }catch(e){}
          }
          var hasT=/[?&]t=/.test(href);
          if(hasT&&!document.getElementById('zssOut')){
            var d=document.createElement('div'); d.id='zssOut'; d.textContent='退出登录';
            d.style.cssText='position:fixed;right:14px;bottom:18px;z-index:2147483647;background:rgba(47,109,246,.92);color:#fff;font-size:13px;padding:9px 16px;border-radius:20px;box-shadow:0 4px 14px rgba(0,0,0,.45);font-family:sans-serif';
            d.onclick=function(){ if(confirm('退出登录并清除本机保存的账号信息？')){ window.KOS.logout(); } };
            document.body.appendChild(d);
          }
          if(hasT){ setTimeout(function(){ try{ window.KOS.saveSnapshot(document.documentElement.outerHTML); }catch(e){} },1500); }
        })();
        """
        let script = WKUserScript(source: js, injectionTime: .atDocumentEnd, forMainFrameOnly: true)
        cc.addUserScript(script)

        // 让 window.__zss_creds 在页面加载前就注入（getCreds 用）
        let creds = crypto.loadCredsPlain() ?? ""
        let preJs = "window.__zss_creds = \(self.jsString(creds));"
        cc.addUserScript(WKUserScript(source: preJs, injectionTime: .atDocumentStart, forMainFrameOnly: true))

        cfg.dataDetectorTypes = []
        webView = WKWebView(frame: .zero, configuration: cfg)
        webView.translatesAutoresizingMaskIntoConstraints = false
        self.view = webView!
        NSLayoutConstraint.activate([
            webView.leadingAnchor.constraint(equalTo: self.view.leadingAnchor),
            webView.trailingAnchor.constraint(equalTo: self.view.trailingAnchor),
            webView.topAnchor.constraint(equalTo: self.view.topAnchor),
            webView.bottomAnchor.constraint(equalTo: self.view.bottomAnchor),
        ])
        // 顶部诊断状态条（白天青底白字，一眼可见）
        let lbl = UILabel()
        lbl.text = "正在加载…"
        lbl.textColor = .white
        lbl.backgroundColor = UIColor(red: 0.1, green: 0.45, blue: 0.85, alpha: 0.95)
        lbl.font = .systemFont(ofSize: 13, weight: .medium)
        lbl.textAlignment = .center
        lbl.numberOfLines = 2
        lbl.translatesAutoresizingMaskIntoConstraints = false
        self.view.addSubview(lbl)
        NSLayoutConstraint.activate([
            lbl.leadingAnchor.constraint(equalTo: self.view.leadingAnchor),
            lbl.trailingAnchor.constraint(equalTo: self.view.trailingAnchor),
            lbl.topAnchor.constraint(equalTo: self.view.safeAreaLayoutGuide.topAnchor),
            lbl.heightAnchor.constraint(equalToConstant: 40),
        ])
        self.statusLabel = lbl

    }

    override func viewDidLoad() {
        super.viewDidLoad()
        dbg("viewDidLoad 开始")
        webView.navigationDelegate = self
        webView.uiDelegate = self
        webView.allowsBackForwardNavigationGestures = true
        if #available(iOS 16.4, *) { webView.isInspectable = true }
        // UA 标注（对齐安卓 ZSS/2.0）
        webView.customUserAgent = (webView.value(forKey: "userAgent") as? String ?? "") + " ZSS/2.0 iOS"
        dbg("WKWebView 配置完成, 开始加载 \(START_URL)")
        loadStart()
    }

    func loadStart() {
        guard let url = URL(string: START_URL) else { return }
        webView.load(URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 15))
    }

    // MARK: - JS Bridge 回调
    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let m = body["m"] as? String else { return }
        let a = body["a"]
        switch m {
        case "onToken":
            if let t = a as? String {
                crypto.saveToken(t)
                print("[ZSS] onToken saved len=\(t.count)")
            }
        case "rememberCreds":
            if let d = a as? [String: Any], let acc = d["a"] as? String, let pw = d["p"] as? String {
                let json = "{\"a\":\"\(self.esc(acc))\",\"p\":\"\(self.esc(pw))\"}"
                crypto.saveCreds(json)
                // 同步给页面
                webView.evaluateJavaScript("window.__zss_creds=\(jsString(json));", completionHandler: nil)
                print("[ZSS] rememberCreds saved len=\(json.count)")
            }
        case "logout":
            let d = crypto.loadCredsPlain() ?? ""
            webView.evaluateJavaScript("window.__zss_creds='';sessionStorage.clear();", completionHandler: nil)
            crypto.clearAll()
            // 跳到服务器 logout
            if let url = URL(string: BASE + "/logout") {
                webView.load(URLRequest(url: url))
            }
            toast("已退出登录")
        case "saveSnapshot":
            if let h = a as? String { crypto.saveSnapshot(h) }
        default: break
        }
    }

    // MARK: - NavigationDelegate
    func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        if let u = webView.url { lastURL = u.absoluteString }
        dbg("didStartProvisional: \(webView.url?.absoluteString ?? "nil")")
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        didLoadGood = true
        dbg("didFinish: \(webView.url?.absoluteString ?? "nil")")
        if let u = webView.url { lastURL = u.absoluteString }
        // 成功加载后，重新注入 creds（页面导航会清掉 window.__zss_creds）
        let creds = crypto.loadCredsPlain() ?? ""
        webView.evaluateJavaScript("window.__zss_creds=\(jsString(creds));", completionHandler: nil)
        // 诊断：读页面标题 + body 文本长度，确认内容真的渲染了
        webView.evaluateJavaScript("JSON.stringify({title:document.title, blen:(document.body&&document.body.innerText||'').length, hlen:document.documentElement.outerHTML.length})") { r, e in
            if let s = r as? String { self.dbg("页面内容: \(s)") }
            else if let e = e { self.dbg("读内容失败: \(e.localizedDescription)") }
        }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        dbg("didFail: \(error.localizedDescription)")
        showErrorOrCache()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        dbg("didFailProvisional: \(error.localizedDescription)")
        showErrorOrCache()
    }

    func showErrorOrCache() {
        if let snap = crypto.loadSnapshot(), !snap.isEmpty {
            // 显示上次缓存
            webView.loadHTMLString(snap, baseURL: URL(string: BASE))
            toast("已显示上次缓存页面")
        } else {
            let html = """
            <!DOCTYPE html><meta name=viewport content='width=device-width,initial-scale=1'><body style='background:#0B0E14;color:#e6e8ee;font-family:sans-serif;padding:28px;text-align:center'><h2 style='font-weight:600'>连接不上服务器</h2><p style='color:#8b93a3;font-size:14px'>请检查网络后重试</p><a href='\(BASE)/stats' style='display:inline-block;margin-top:18px;padding:11px 26px;border-radius:8px;background:#2f6df6;color:#fff;text-decoration:none;font-size:15px'>重试</a></body>
            """
            webView.loadHTMLString(html, baseURL: nil)
        }
    }

    // 外链拦截（对齐安卓 shouldOverrideUrlLoading / showExternal）
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if let url = navigationAction.request.url, navigationAction.navigationType == .linkActivated {
            let s = url.absoluteString
            if !s.hasPrefix(BASE) && !s.hasPrefix("http://8.148.81.243") && !s.hasPrefix("about:") {
                let ac = UIAlertController(title: "该链接要打开站外页面", message: s, preferredStyle: .alert)
                ac.addAction(UIAlertAction(title: "取消", style: .cancel))
                ac.addAction(UIAlertAction(title: "复制", style: .default) { _ in
                    UIPasteboard.general.string = s
                    self.toast("链接已复制")
                })
                present(ac, animated: true)
                decisionHandler(.cancel)
                return
            }
        }
        decisionHandler(.allow)
    }

    // MARK: - helpers
    func esc(_ s: String) -> String {
        return s.replacingOccurrences(of: "\\", with: "\\\\")
                 .replacingOccurrences(of: "\"", with: "\\\"")
                 .replacingOccurrences(of: "\n", with: "\\n")
    }
    func jsString(_ s: String) -> String {
        return "\"" + esc(s) + "\""
    }
    func toast(_ msg: String) {
        let ac = UIAlertController(title: nil, message: msg, preferredStyle: .alert)
        present(ac, animated: true)
        DispatchQueue.main.asyncAfter(deadline: .now()+1.2) { ac.dismiss(animated: true) }
    }
}
