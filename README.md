# NE-Webplayer-Browser

[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](https://github.com/the-shop/mitnc/blob/v1.0/LICENSE)

Android WebView 容器，用于加载网易云音乐网页播放器 <https://music.163.com/st/webplayer>。实现依据见 [`dev-docs/first.md`](dev-docs/first.md)。

## 特性

- **单 WebView + Loading 覆盖层**：不做离线 HTML 快照，每次从网络加载网页；顶部水平进度条实时显示加载进度。
- **防白屏**：Activity 主题、WebView、Loading 覆盖层统一背景色（支持日夜间随主题切换）；普通页面在 `onPageCommitVisible` 淡出 Loading，SPA 播放器通过 JS 检测渲染完成后再淡出，并有 8 秒超时兜底。
- **WebView 内登录**：不把主流程交给系统浏览器，登录会话、Cookie、UA 保持一致。
- **登录态持久化**：轮询 Cookie 中的 `MUSIC_U`（1.5 秒间隔，成功后停止），在登录成功、页面加载完成和退后台时调用 `CookieManager.flush()`。
- **桌面版 Chrome UA**：固定桌面 UA，避免被移动端引导下载 App，也不在应用层混调网易 API。
- **自动播放策略**：不绕过浏览器自动播放限制，提示用户点击播放按钮后再播放。
- **错误与重试**：断网、HTTP 错误或证书错误时显示提示和重试按钮。
- **系统设置入口**：通过 `ACTION_APPLICATION_PREFERENCES` 出现在系统「应用信息 → 应用设置」中，不遮挡播放器界面；可配置日夜间模式（跟随系统/浅色/深色）、查看登录状态、导出/复制/清除 Cookie、打开播放器。
- **WebView 检测与提供程序切换**：启动时检测当前 WebView 提供程序及 Chromium 内核版本，低于 Chromium 90 时提示更新或切换；设置页显示当前提供程序（系统 WebView / 其他 WebView 提供程序）和版本，并可通过系统 `ACTION_WEBVIEW_SETTINGS` 选择器切换提供程序。
- **返回键**：网页可后退时在 WebView 内后退，否则退出应用。
- **自由屏幕方向与横屏**：`fullSensor` 自由旋转；旋转时不重建 Activity，保留 WebView 页面状态；横屏刘海/挖孔与系统栏通过 insets 避让。
- **最低系统**：Android 9（API 28），目标 API 36。

## 架构

```
MainActivity (AppCompatActivity)
├── FrameLayout root
│   ├── WebView                 # 加载远程网页播放器
│   ├── LoadingOverlay          # 加载中提示 + 播放提示
│   ├── ErrorOverlay            # 加载失败提示 + 重试
│   └── ProgressBar             # 顶部加载进度条
├── SettingsActivity            # 系统设置入口：主题 / WebView / Cookie 管理
├── NEApplication / AppPrefs    # 日夜间模式持久化（system/light/dark）
├── CookieStore                 # 登录状态、Cookie 导出与清除
├── WebViewSupport              # 当前 WebView 提供程序/版本检测与系统选择器跳转
├── WebViewVersionPolicy        # Chromium 版本解析、最低版本与提供程序分类
├── PlayerPolicy                # UA、URL 判断、Cookie 判断、SPA 检测脚本
└── CookieManager               # WebView Cookie 会话与 flush()
```

系统设置入口对应 Android 的 `android.intent.action.APPLICATION_PREFERENCES`，可从系统「设置 → 应用 → 网易云网页播放器 → 应用设置」进入。

页面内的 API 请求、同源 XHR/fetch、登录验证都由网页自身在 WebView 内发起；应用层不引入 OkHttp，不手动改写 Cookie 或请求头。`network_security_config.xml` 仅对网易域名放行明文流量，以兼容网页内可能出现的旧 HTTP 资源，其余域名保持 HTTPS-only。

## 构建

环境要求：

- JDK 17 或 21
- Android SDK Platform 36
- Gradle Wrapper（仓库自带）

本地构建：

```bash
./gradlew assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`。本仓库的编译与单元测试由 GitHub Actions（`.github/workflows/android.yml`）在推送和 PR 时执行：

```bash
./gradlew --stacktrace assembleDebug assembleRelease test
```

Release APK 未签名，发布前请自行签名。

## 测试

纯 JVM 单元测试覆盖 Cookie 判定、播放器 URL 判定、UA 与 SPA 检测脚本：

```bash
./gradlew test
```

## 翻译

界面文案使用 Android string resources，英文在 `values/strings.xml`、简体中文在
`values-zh/strings.xml`，`res/xml/locales_config.xml` 声明支持的语言（Android 13+
可在系统「应用语言」中切换）。Weblate 组件配置、新增语言步骤和本地校验见
[`docs/TRANSLATING.md`](docs/TRANSLATING.md)。

## 许可证

本项目采用 **MITNC-1.0（MIT + NO CLAUDE License）**，SPDX 标识符 `LicenseRef-MITNC-1.0`。完整条款见 [`LICENSE`](LICENSE)。

> 注意：MITNC-1.0 是 source-available 许可证，不是 OSI 认可的开源许可证；`NC` 指 **No Claude / No Capture**，不是 NonCommercial。除 Anthropic 及其关联方等 Excluded Party 外，其他人均可自由使用、修改、分发和商用。
