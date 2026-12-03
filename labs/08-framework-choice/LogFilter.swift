import AppKit
#if WEB_VIEW
import WebKit
#endif

@MainActor
final class LogFilter: NSObject, NSApplicationDelegate {
    private var window: NSWindow?
    private var text = ""
    #if WEB_VIEW
    private var pageURL: URL?
    #endif

    func applicationDidFinishLaunching(_ notification: Notification) {
        do {
            guard let path = CommandLine.arguments.last, CommandLine.arguments.count == 2, path.hasPrefix("/") else {
                throw CocoaError(.fileReadInvalidFileName)
            }
            text = try String(contentsOfFile: path, encoding: .utf8)
            let window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 640, height: 400),
                                  styleMask: [.titled, .closable, .resizable, .miniaturizable],
                                  backing: .buffered, defer: false)
            self.window = window
            window.isReleasedWhenClosed = false
            window.center()
            #if WEB_VIEW
            window.title = "日志筛选实验 · WKWebView"
            guard let page = Bundle.main.url(forResource: "index", withExtension: "html") else {
                throw CocoaError(.fileNoSuchFile)
            }
            pageURL = page
            let view = WKWebView()
            view.navigationDelegate = self
            window.contentView = view
            window.makeKeyAndOrderFront(nil)
            view.loadFileURL(page, allowingReadAccessTo: page.deletingLastPathComponent())
            #else
            window.title = "日志筛选实验 · AppKit"
            let result = text.components(separatedBy: "\n")
                .filter { $0.hasPrefix("W/") || $0.hasPrefix("E/") }
                .joined(separator: "\n")
            let scroll = NSScrollView(frame: NSRect(origin: .zero, size: window.contentLayoutRect.size))
            scroll.hasVerticalScroller = true
            let preview = NSTextView(frame: scroll.contentView.bounds)
            preview.isEditable = false
            preview.isVerticallyResizable = true
            preview.autoresizingMask = [.width]
            preview.font = .monospacedSystemFont(ofSize: 14, weight: .regular)
            preview.setAccessibilityLabel("筛选后的日志")
            preview.string = result
            scroll.documentView = preview
            window.contentView = scroll
            window.makeKeyAndOrderFront(nil)
            window.displayIfNeeded()
            report(preview.string)
            #endif
        } catch {
            fail(error)
        }
    }

    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool { true }

    private func report(_ text: String) {
        do {
            let line = "PROBE " + String(decoding: try JSONEncoder().encode(text), as: UTF8.self) + "\n"
            try FileHandle.standardOutput.write(contentsOf: Data(line.utf8))
        } catch {
            fail(error)
        }
    }

    private func fail(_ error: Error) {
        try? FileHandle.standardError.write(contentsOf: Data((error.localizedDescription + "\n").utf8))
        exit(1)
    }
}

#if WEB_VIEW
extension LogFilter: WKNavigationDelegate {
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        decisionHandler(navigationAction.targetFrame?.isMainFrame == true && navigationAction.request.url == pageURL
                        ? .allow : .cancel)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        webView.callAsyncJavaScript("return await globalThis.renderLog(text)", arguments: ["text": text],
                                    in: nil, in: .page) { result in
            switch result {
            case .success(let value):
                guard let text = value as? String else { return self.fail(CocoaError(.formatting)) }
                self.report(text)
            case .failure(let error):
                self.fail(error)
            }
        }
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        fail(error)
    }
}
#endif

@main
struct Launcher {
    @MainActor
    static func main() {
        let app = NSApplication.shared
        let controller = LogFilter()
        app.delegate = controller
        app.setActivationPolicy(.regular)
        withExtendedLifetime(controller) { app.run() }
    }
}
