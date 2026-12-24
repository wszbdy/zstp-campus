# 下载

## v0.5.3

`app-release-v0.5.3.apk`（minSdk 26 / Android 8.0+，R8 压缩，本地 debug 证书签名，可直接覆盖旧版本安装）。

更新内容：

- 更换启动图标为新版橙猫火焰尾图标（Android 自适应图标 + 多密度图标，iOS AppIcon 同步更新）。
- README 改为居中 Logo + 徽章头部布局。

安装：`adb install -r app-release-v0.5.3.apk`。

## v0.5.2

`app-release-v0.5.2.apk`（minSdk 26 / Android 8.0+，R8 压缩，本地 debug 证书签名，可直接覆盖旧版本安装）。

更新内容：

- 教务登录失效自动续登：点「重新导入」或今日课程右上角「+」导入课表时，若登录态失效，自动用本机保存的账号密码重新登录并继续导入。
- 账号密码保存在本机（Android Keystore / iOS Keychain 加密存储）；主动退出教务登录会清除已保存密码。
- 登录弹窗自动填充已保存的账号密码；iOS 端同步该逻辑。

安装：`adb install -r app-release-v0.5.2.apk`。

## v0.5.1

`app-release-v0.5.1.apk`（minSdk 26 / Android 8.0+，R8 压缩，本地 debug 证书签名，可直接覆盖旧版本安装）。

更新内容：

- 应用名称由「火大校园」改为 `TorchCat`（同步更新桌面名称、关于页与 README）。
- 新增 `TorchCat` 橙猫火焰尾启动图标（含 Android 8.0+ 自适应图标及多密度传统/圆形图标）。

安装：`adb install -r app-release-v0.5.1.apk`。

## v0.5.0

`app-release-v0.5.0.apk`（约 1.5 MB，minSdk 26 / Android 8.0+，R8 压缩，本地 debug 证书签名，可直接覆盖旧版本安装）。

更新内容：

- 新增「生活 → 宿舍用水」：原生 BLE 扫描并连接常工电子蓝牙水控器，点选设备后自动握手并开启用水，显示计时，可一键「结束用水」。
- 成绩绩点按学期缓存到本机，已出成绩的学期再次进入不联网；右上角「刷新」才重新查询。
- 四六级：App 内嵌官方查询页，自动解析并保存笔试总分 / 口试等级。
- 电费低于 10 度：应用内弹窗 + 本地通知。
- 我的：退出教务登录（保留离线课表与成绩缓存）、关于、免责声明。

安装：`adb install -r app-release-v0.5.0.apk`。
