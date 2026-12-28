<div align="center">
  <img src="docs/icon.png" width="200" alt="TorchCat" />

  <h1>TorchCat</h1>

  <p>
    <img src="https://img.shields.io/badge/platform-Android%20%7C%20iOS-blue?style=flat-square" alt="platform" />
    <img src="https://img.shields.io/github/downloads/wszbdy/zstp-campus/total?style=flat-square" alt="downloads" />
    <img src="https://img.shields.io/github/v/release/wszbdy/zstp-campus?style=flat-square" alt="release" />
  </p>

  <p>🌟 点一下右上角的 Star，Github 主页就能收到软件更新通知了哦~</p>

  <p>
    <a href="#功能">功能</a> |
    <a href="#下载与安装">下载与安装</a> |
    <a href="#数据来源">数据来源</a> |
    <a href="#技术栈">技术栈</a> |
    <a href="#本地构建">本地构建</a>
  </p>

  <p>中山火炬职业技术学院学生自制 Android / iOS 校园助手。<br />
  把课表、成绩、四六级、宿舍电费和蓝牙水控集中到一个 App，所有数据只保存在本机。</p>
</div>

## 功能

- **今日课程**：按当前周和今天星期列出课程，标记进行中 / 下一节 / 已结束并显示倒计时；期末所有课程结束后提示假期。Android / iOS 均支持「下一节」「今日时间线」桌面小组件（只读本机缓存）。
- **课表**：从正方教务导入整学期课表，左右滑动切周；点击学期副标题可切换学年 / 学期，查看并离线保存往期课表；登录失效时自动重新登录。
- **学习**：成绩绩点按学期展示并缓存本机；四六级内嵌官方查询页，自动解析并保存成绩。
- **生活**：宿舍电费打开 App 自动刷新（5 分钟防抖、低于 10 度提醒），下方直接连接宿舍蓝牙水控。
- **我的**：统一管理教务 / 电费自动登录方式（关闭 / 复用教务账号 / 独立账号）、关于与免责声明。

## 下载与安装

安装包统一发布在 [GitHub Releases](https://github.com/wszbdy/zstp-campus/releases/latest)：

- **Android**：下载 `app-release-vX.Y.Z.apk`（Android 8.0+，可直接覆盖旧版本安装）。

  ```bash
  adb install -r app-release-vX.Y.Z.apk
  ```

- **iOS**：下载最新的未签名 `TorchCat-vX.Y.Z-unsigned.ipa`（iOS 17+）。内含小组件扩展（App Group 共享课表快照）；未上架 TestFlight / App Store，需用爱思助手 / Sideloadly 等工具以 Apple ID 完整签署 App 与小组件（保留 App Group 权限），免费 Apple ID 7 天有效，到期重签。

## 数据来源

- 正方教务系统：<http://119.145.248.32:84/jwglxt>（课表、成绩、校历、作息）
- 一卡通服务大厅：<https://ecardhall.zstp.edu.cn/>（统一认证后进入电费页 <https://ecarduser.zstp.edu.cn/powerfee/index>）
- 四六级：<https://cet.neea.edu.cn/cet/>（全国大学英语四、六级考试官网查询页）

## 技术栈

- **平台**：Android（Kotlin + Jetpack Compose，minSdk 26）/ iOS 17+（SwiftUI 原生）
- **UI**：Material 3 + Jetpack Compose / SwiftUI，共用 CDS 设计 token 与液态玻璃底部导航；Android Glance / iOS WidgetKit 桌面小组件
- **架构与网络**：MVVM + Repository + 纯函数解析层；OkHttp（Android）/ URLSession（iOS）配合 WebView / WKWebView
- **蓝牙**：原生 BLE（Android BluetoothLeScanner / BluetoothGatt、iOS CoreBluetooth）
- **本地存储**：Android Keystore + SharedPreferences / iOS Keychain + UserDefaults（加密凭据、课表、成绩、电费历史）
- **构建**：Gradle（Kotlin DSL）+ AGP 8.13（compileSdk / targetSdk 36）；XcodeGen 生成 Xcode 工程

## 本地构建

### Android

要求：JDK 17、Android SDK Platform 36、Build-Tools 36.0.0。

```bash
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest :app:lintDebug
```

APK 输出：`app/build/outputs/apk/release/app-release.apk`（release 默认用本地 debug 证书签名，正式分发前请替换为自己的 keystore）。

### iOS

要求：macOS、Xcode 16（iOS 17 SDK）、XcodeGen（`brew install xcodegen`）。

```bash
cd ios
xcodegen generate
xcodebuild -project TorchCat.xcodeproj -scheme TorchCat \
  -destination 'platform=iOS Simulator,name=iPhone 16 Pro,OS=latest' \
  CODE_SIGNING_ALLOWED=NO test
```

也可直接 `open TorchCat.xcodeproj`，在 Xcode 中选择真机并配置签名运行。

## 数据与权限

- 教务与电费账号密码分别经 Android Keystore（AES/GCM）或 iOS Keychain 加密后仅保存在本机，用于会话过期时自动登录，不会上传；可在「我的」关闭自动登录，关闭即清除对应密文。启动探活防抖：教务 60 秒、电费 5 分钟。
- 仅查询本人账号数据；电费查询由系统 WebView 完成统一认证登录，只读，不提供充值、支付、选课或修改数据。蓝牙水控需要「附近设备」权限（Android 12+）或位置权限（Android 11 及以下），iOS 需要蓝牙权限。
- 蓝牙水控直接控制宿舍水控器开关并计费：用完请点「结束用水」，离开页面不会自动停水。

## 免责声明

学生自制的非官方项目，与中山火炬职业技术学院官方无关。使用本软件产生的一切后果由使用者自行承担。

## 许可

本项目基于 [MIT License](LICENSE) 开源；第三方组件与致谢见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
