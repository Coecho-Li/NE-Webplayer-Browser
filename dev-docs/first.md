Android WebView 封装网易云网页播放器技术方案

1. 背景与目标

本项目要在 Android 应用中加载 https://music.163.com/st/webplayer，实现一个稳定的网页播放器容器。核心目标：

· 应用启动后加载网页播放器，避免明显白屏。
· 支持网页内登录，并持久化登录态 Cookie。
· 网页每次从网络拉取，不做离线 HTML 快照。
· 兼容 SPA 动态渲染和页面内部外部 API 调用。
· 尽量降低被网易风控识别为异常客户端的概率。

2. 总体方案

采用 单 WebView + Loading 覆盖层 架构，不做双 WebView 快照，不把主流程登录交给系统浏览器。

```
FrameLayout
├── WebView
└── LoadingOverlay
```

关键策略：

· WebView 使用桌面版 Chrome User-Agent，避免移动端引导下载 App 或限制外链播放器。
· 登录在 WebView 内部完成，复用 WebView 自身 Cookie 会话。
· 通过轮询 Cookie 中的 MUSIC_U 判断登录成功。
· 在页面加载完成和应用退后台时调用 CookieManager.flush() 持久化 Cookie。
· 页面内 API 调用交给网页自身发起，应用层不额外用 OkHttp 混调网易 API。
· 音频播放遵循浏览器自动播放策略，需要用户至少一次交互。

3. 关键设计

3.1 WebView 基础配置

```kotlin
webView.settings.apply {
    javaScriptEnabled = true
    domStorageEnabled = true
    databaseEnabled = true
    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
}

CookieManager.getInstance().apply {
    setAcceptCookie(true)
    setAcceptThirdPartyCookies(webView, true)
}
```

3.2 User-Agent 伪装

建议伪装为桌面版 Chrome：

```kotlin
val desktopUA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
    "AppleWebKit/537.36 (KHTML, like Gecko) " +
    "Chrome/120.0.0.0 Safari/537.36"

webView.settings.userAgentString = desktopUA
```

注意事项：

· 不要频繁切换 UA，避免 Cookie 中的设备指纹与 UA 不一致。
· 应用层不要再用其他 HTTP 客户端混调网易 API，避免引入新的指纹。

3.3 防白屏与 Loading 覆盖层

Activity 主题背景色、WebView 背景色、Loading 覆盖层背景色保持一致。

```kotlin
webView.setBackgroundColor(Color.WHITE)
loadingOverlay.setBackgroundColor(Color.WHITE)
```

Loading 撤除时机：

· 普通页面：onPageCommitVisible 时淡出 Loading。
· SPA 页面：onPageFinished 后通过 JS 检测播放器关键节点，确认渲染后再撤除。
· 必须加超时兜底，例如 8 秒后强制隐藏 Loading。

```kotlin
override fun onPageCommitVisible(view: WebView, url: String) {
    hideLoadingWithFade()
}
```

3.4 登录流程

推荐登录在 WebView 内部完成，不采用系统浏览器作为主路径。

原因：网易登录验证和风控结果通常绑定在完成验证的客户端 Cookie 上。系统浏览器与 WebView 会话隔离，浏览器登录成功后 WebView 未必能直接获得可用登录态。

流程：

1. WebView 加载登录页或播放器页。
2. 用户在 WebView 内扫码或完成验证。
3. 应用轮询 CookieManager.getCookie("https://music.163.com")。
4. 检测到 MUSIC_U= 后判定登录成功。
5. 调用 CookieManager.getInstance().flush() 持久化。

```kotlin
fun checkLoginCookie(): Boolean {
    val cookie = CookieManager.getInstance()
        .getCookie("https://music.163.com") ?: return false
    return cookie.contains("MUSIC_U=")
}
```

轮询建议间隔 1 到 2 秒，登录成功后停止。应用退后台时也要调用 flush()。

3.5 SPA 加载完成判断

music.163.com/st/webplayer 是 SPA，onPageFinished 触发时页面可能仍为空壳。可在 onPageFinished 后注入检测脚本：

```kotlin
webView.evaluateJavascript("""
    (function check() {
        var el = document.querySelector('#app') || document.body;
        if (el && el.children.length > 0) {
            AndroidBridge.onPageReady();
        } else {
            setTimeout(check, 100);
        }
    })();
""", null)
```

原生端收到 onPageReady 后隐藏 Loading。必须加超时兜底。

3.6 音频自动播放限制

WebView 遵循浏览器自动播放策略。页面加载完成后，未经过用户交互时音频可能被阻止或静音。

处理原则：

· 不尝试绕过自动播放策略。
· 提示用户点击播放按钮或页面任意区域后再播放。
· 不承诺“打开即自动播放”。

3.7 外部 API 调用原则

页面内部 API 调用由网页自身发起，WebView 不限制同源 XHR/fetch。

应用层应避免：

· 用 OkHttp 等客户端额外调用网易 API。
· 手动改写 Cookie 或请求头。
· 在 WebView 外维护另一套登录态。

这样可以保证 Cookie、UA、设备标识尽量一致，降低风控概率。

3.8 系统浏览器登录备选方案

如未来必须使用系统浏览器登录，需要：

· 使用 Intent.ACTION_VIEW 打开登录页。
· 配置 Deep Link 回调。
· 登录成功后通过回调传递 token。
· 在 WebView 内用 token 建立会话。

该方案不推荐作为网易网页播放器的主路径，因为浏览器与 WebView 的 Cookie 不共享，且风控验证结果可能无法直接复用。

4. 风险与应对

风险 应对
应用重启后登录态丢失 onPageFinished 和 onPause 调用 CookieManager.flush()
页面首帧白屏 WebView、Activity、Loading 使用同一背景色，Loading 淡出
SPA 空壳时撤 Loading JS 检测关键节点，加超时兜底
被识别为移动 WebView 使用桌面 Chrome UA，避免混调 API
音频无法自动播放 接受需要用户一次交互
风控 -460 / -462 保持 WebView 内 Cookie、UA、请求一致，不外部混调
登录轮询耗电 1 到 2 秒轮询，登录成功即停止

5. 验收清单

· 冷启动无长时间白屏。
· 页面加载完成后 Loading 正常消失。
· WebView 内登录成功，重启应用后登录态仍保留。
· 播放器页面可正常渲染和操作。
· 音频在用户点击后可正常播放。
· 应用退后台再回来，页面状态基本保留。
· 不出现因应用层混调 API 导致的异常风控。
· 断网或加载失败时有提示或重试入口。

6. 结论

针对 music.163.com/st/webplayer，推荐采用 单 WebView + Loading 覆盖层 + 桌面 Chrome UA + WebView 内登录 + Cookie 轮询与 flush 的方案。该方案实现简单、会话一致性好，比双 WebView 快照或系统浏览器登录更稳妥。核心原则是：让网页自己管理请求和会话，应用层只负责容器、加载体验和 Cookie 持久化。
