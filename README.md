# 火大校园（zstp-campus）

中山火炬职业技术学院学生自制的 Android 校园助手，非学校官方项目。
范围：课表、成绩/绩点、四六级、宿舍电费、蓝牙水控。数据只保存在本机，无广告、无第三方统计。

当前进度：
- M0/M1 已完成：5 个 tab + CDS 设计系统 + 液态玻璃底部切换栏。
- M2 已接入（真机验证通过）：正方教务登录、整学期课表导入与周视图（HorizontalPager）、
  月份内联日历跳周、成绩绩点（按学期缓存：已出成绩的学期再进入直接读本机缓存，右上「刷新」才重新联网）。
- M3 已接入（真机验证通过）：生活页宿舍电费 —— 学校统一认证 WebView 登录 → 一卡通服务大厅
  自动点开「电费充值」→ 轮询页面文本解析剩余电量；本地按天存历史、趋势曲线、日均与预计可用天数、
  低于 10 度弹窗 + 本地通知。
- M4 已接入：四六级官方查询页内嵌 WebView + 结果解析存本机；
  我的页账号状态/退出教务登录/关于/免责声明。
- M5 已接入（待真机联调）：生活页蓝牙水控 —— 原生 Android BLE 连接常工电子蓝牙水控器
  （协议参考 waterctl，MIT），扫描设备 → 握手/密钥校验 → 开启用水 → 结束用水；
  运行中显示计时并提醒离开页面不会自动停水。
- GitHub 推送暂停，等完整开发完成后再统一推送。



```bash
./gradlew :app:assembleDebug
```

- 仓库优先走阿里云镜像，失败回退 google()/mavenCentral()。

## 构建命令

```bash
./gradlew :app:assembleDebug          # 调试包
./gradlew :app:testDebugUnitTest      # 单元测试
./gradlew :app:lintDebug              # 静态检查
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

## 目录

```
app/src/main/java/com/zstp/campus/
  MainActivity.kt
  ui/MainScaffold.kt          # 5 tab：今日课程 / 课表 / 学习 / 生活 / 我的
  ui/theme/cds/               # CDS 设计系统 token（颜色/字号/间距/圆角/动效）
  ui/common/CdsInteractions.kt# 按压缩放、路由入场、列表错峰
  ui/screens/                 # 五个 tab 页面
  data/power/                 # 电费相关纯逻辑（解析/历史/格式化）
  data/water/                 # 常工电子蓝牙水控协议 + Android BLE 客户端
  data/cet/                   # 四六级结果解析与缓存
```

## 里程碑

- M0 工具链 + Hello Compose（完成）
- M1 骨架 + CDS token + 5 个 tab（完成）
- M2 教务：正方登录、课表整学期导入、成绩、考试
- M3 电费：学校统一认证 WebView、剩余电量、历史趋势、低余额提醒
- M4 四六级（官方查询页 WebView）+ 我的 + 测试/文档
- M5 蓝牙水控：原生 BLE 连接常工电子水控器，扫描 / 握手 / 开启 / 结束用水

## 免责声明

学生自制，与中山火炬职业技术学院官方无关。只读查询本人数据，不碰充值/支付。
参考了 SchedR 的设计语言和架构思路，蓝牙水控协议移植自 waterctl（MIT），见 `THIRD_PARTY_NOTICES.md`。
