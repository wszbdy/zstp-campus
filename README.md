# TorchCat（zstp-campus）

中山火炬职业技术学院（火炬职院）学生自制的 Android 校园助手，非学校官方项目。
把课表、成绩、四六级、宿舍电费和蓝牙水控集中到一个 App：所有数据只保存在本机，无广告、无统计、不上传。

## 功能

- **今日课程**：按课表当前选中的周次 + 今天周几列出课程，按真实时间标记「进行中 / 下一节 / 已结束」并显示倒计时与进度。
- **课表**：从正方教务一次导入整学期课表；左右滑动切周（跟手拖动 + 松手吸附），只显示当周课程，非本周有标注和「回到本周」；点击月份块展开内联小日历，左右滑月份、点日期跳到对应周。
- **学习**：成绩绩点（按学期查看总学分 / 加权均分 / 必修绩点；已出成绩的学期缓存本机，进入不重复联网，可手动刷新）；四六级内嵌官方查询页，自动解析并保存笔试总分 / 口试等级。
- **生活**：
  - 宿舍电费：学校统一认证 WebView 登录一卡通，自动打开「电费充值」页读取剩余电量；按天保存历史、趋势曲线、日均用电与预计可用天数，低于 10 度弹窗并发送本地通知。
  - 宿舍用水：原生 BLE 扫描并连接常工电子蓝牙水控器，点选后自动握手并开启用水，显示计时，可一键「结束用水」。
- **我的**：教务登录状态与退出（保留离线课表与成绩缓存）、关于、免责声明。

## 数据来源

- 正方教务系统：<http://119.145.248.32:84/jwglxt>（课表、成绩、校历、作息）
- 一卡通服务大厅：<https://ecardhall.zstp.edu.cn/>（统一认证后进入电费页 <https://ecarduser.zstp.edu.cn/powerfee/index>）
- 四六级：<https://cet.neea.edu.cn/cet/>（全国大学英语四、六级考试官网查询页）

## 技术栈

- **语言**：Kotlin 2.4
- **UI**：Jetpack Compose + Material 3 + 自建 CDS 设计 token；单 Activity 架构；液态玻璃底部导航栏
- **架构**：MVVM（AndroidViewModel + 密封接口 UI 状态）+ Repository + 纯函数解析层
- **异步**：Kotlin Coroutines / Flow
- **网络**：OkHttp（Cookie 持久化）、WebView（学校统一认证 / 四六级官方查询页）
- **蓝牙**：Android 原生 BLE（BluetoothLeScanner / BluetoothGatt，服务 0xf1f0）
- **本地存储**：SharedPreferences（会话 Cookie、课表、成绩、电费历史、四六级结果）
- **教务对接**：正方教务系统（RSA 加密登录，课表 / 成绩 / 校历 / 作息接口）
- **构建**：Gradle 8.14（Kotlin DSL）+ AGP 8.13，compileSdk / targetSdk 36，minSdk 26（Android 8.0+）
- **测试**：JUnit 4（解析器 / 节次时间 / 电费 / 水控协议固定样例）
- **混淆与压缩**：R8，release 包约 1.5 MB

## 项目结构

```
app/src/main/java/com/zstp/campus/
  data/jw/      正方教务：登录、课表、成绩、校历、节次
  data/power/   电费页面解析、历史统计
  data/water/   常工电子蓝牙水控协议 + BLE 客户端
  data/cet/     四六级结果解析与存储
  ui/screens/   今日课程 / 课表 / 学习 / 生活 / 我的
  ui/jw/        教务页面与组件
  ui/power/     电费页面
  ui/water/     蓝牙水控 UI
  ui/common/    液态玻璃底部栏、按压反馈、路由动效
  ui/theme/cds/ CDS 设计系统 token 与基础组件
```

## 构建

要求：JDK 17、Android SDK Platform 36、Build-Tools 36.0.0。

```bash
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest :app:lintDebug
```

APK 输出：`app/build/outputs/apk/release/app-release.apk`（release 默认用本地 debug 证书签名，正式分发前请替换为自己的 keystore）。

## 数据与权限

- 仅查询本人账号数据，不保存密码；不提供充值、支付、选课或修改数据功能。
- 电费查询通过系统 WebView 完成学校统一认证；蓝牙水控需要「附近设备」权限（Android 12+）或位置权限（Android 11 及以下）并开启蓝牙。
- 所有数据只保存在本机，不上传服务器。
- 蓝牙水控直接控制宿舍水控器开关并计费：用完请点「结束用水」，离开页面不会自动停水。

## 免责声明

学生自制的非官方项目，与中山火炬职业技术学院官方无关。使用本软件产生的一切后果由使用者自行承担。

## 第三方与致谢

- waterctl（MIT）：蓝牙水控协议移植自 celesWuff/waterctl。
- design-system-layouts-skill（MIT，wszbdy）：液态玻璃底部导航栏光学效果参考。

详见 `THIRD_PARTY_NOTICES.md`。

## 许可

本项目基于 [MIT License](LICENSE) 开源。
