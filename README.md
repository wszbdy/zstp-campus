# 火大校园（zstp-campus）

中山火炬职业技术学院学生自制的 Android 校园助手，非学校官方项目。
范围：课表、成绩/绩点、考试、四六级、宿舍电费。数据只保存在本机，无广告、无第三方统计。

当前进度：M0/M1 已完成。工程可编译安装，5 个 tab 与 CDS 设计系统骨架已搭好；
教务、电费、四六级等功能尚未接入，界面为占位状态。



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
  data/power/                 # 电费相关纯逻辑（先放格式化函数）
```

## 里程碑

- M0 工具链 + Hello Compose（完成）
- M1 骨架 + CDS token + 5 个 tab（完成）
- M2 教务：正方登录、课表整学期导入、成绩、考试
- M3 电费：学校统一认证 WebView、剩余电量、历史趋势、低余额提醒
- M4 四六级（官方查询页 WebView）+ 我的 + 测试/文档

## 免责声明

学生自制，与中山火炬职业技术学院官方无关。只读查询本人数据，不碰充值/支付。
参考了 SchedR 的设计语言和架构思路，见 `THIRD_PARTY_NOTICES.md`。
