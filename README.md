# SMT 周报看板 · 红米安卓电视 APP

一个只做一件事的安卓 APP：**全屏显示周报看板，30 秒自动轮播，每 30 分钟自动拉最新报表，开机自启**。
装到红米电视后，不需要再单独配一台电脑投屏。

APP 本身不含数据，只加载线上报表页的看板模式，报表发布后电视端自动同步：

```
https://smt-report-xzt.app.workbuddy.host/?sharecode=3UGIYDPXMX&kiosk=1
```

其中 `kiosk=1` 让网页打开即进入全屏轮播，不需要用遥控器点任何按钮；每次定时刷新也会自动回到全屏。

---

## 一、打包成 APK

有两种方式，任选其一。**方式 A 在线打包不用在本机装任何软件，推荐**。
生成一次终身可用，以后报表更新不需要重新打包（数据是从线上拉的）。

### 方式 A：在线打包（GitHub Actions，免费，无需装软件）

云端帮你编译，本地只需要浏览器。工程里已配好自动构建脚本 `.github/workflows/build-apk.yml`。

1. **注册 GitHub**：打开 github.com 注册免费账号（已有则跳过）。
2. **新建仓库**：右上角 `+` → `New repository`：
   - Repository name 填 `smt-tv-board`（任意英文名）
   - 选 **Public**（公开仓库的 Actions 完全免费）
   - **不要**勾选 “Initialize this repository with a README”
   - 点 `Create repository`
3. **上传工程**：在仓库页面点 `uploading an existing file`，把 `android-tv-app` 目录里的**全部内容**拖进去，点 `Commit changes`。
   > 注意：必须包含隐藏的 `.github` 文件夹，否则不会自动构建。Windows 需在资源管理器「查看」里勾选「隐藏的项目」才能看到它；也可以直接用随附的 `smt-tv-app-source.zip`，解压后全选上传。
4. **等待构建**：点仓库顶部 `Actions` 标签 → 左侧点最新的「打包 SMT 周报看板 APK」→ 进入运行详情。绿色对勾表示成功（约 5～10 分钟）；红色叉号点进去看日志。
5. **下载 APK**：运行页面最下方 `Artifacts` 区，点 `smt-tv-board-apk` 下载 zip，解压得到 `smt-tv-board.apk`。拷到 U 盘装电视即可（见第二节）。

> 以后想重新打包：进 `Actions` → 点最新一次运行 → 右上角 `Re-run all jobs`；或随便改点内容再提交，都会自动重新构建。
> 如果 GitHub 访问不便，告诉我，我再给你一份 Gitee（码云）流水线的配置。

### 方式 B：Android Studio 本地打包

1. 安装 Android Studio（官网 developer.android.com/studio），安装时会自动下载 Java(JDK) 和 Android SDK，一路默认即可。
2. 打开 Android Studio → `File` → `Open`，选中本目录 `android-tv-app`。
3. 首次打开会提示 Gradle 同步，等它自动下载依赖完成（需联网，可能几分钟）。
4. 打包：
   - 顶部菜单 `Build` → `Build Bundle(s) / APK(s)` → `Build APK(s)`；
   - 或用右侧 Gradle 面板：`app` → `tasks` → `build` → `assembleDebug`。
5. 完成后按提示 `locate`，找到：
   `android-tv-app/app/build/outputs/apk/debug/app-debug.apk`
6. 把这个 `app-debug.apk` 拷到 U 盘。**debug 包可直接安装自用，无需正式签名。**

> 若要正式签名包：`Build` → `Generate Signed Bundle / APK` → APK → 新建 keystore（记住密码）→ 选 release。
> 自用电视装 debug 包已足够，建议先用在线包验证。

---

## 二、安装到红米电视

任选一种，按你电视能用的方式：

### 方法 1：U 盘安装（最常用）

1. 把 `app-debug.apk` 拷进 U 盘根目录，插到电视 USB 口。
2. 电视上打开「文件管理 / 媒体中心」→ 找到 U 盘 → 打开 APK → 安装。
3. 若提示「禁止安装未知来源」：到 `设置 → 安全 / 应用 → 安装未知应用`，
   给「文件管理 / 媒体中心」开启允许安装未知应用，再重试。

### 方法 2：当贝市场 / 应用商店辅助

电视装「当贝市场」→ 用它自带的「文件管理 / 安装包管理」打开 U 盘里的 APK 安装。

### 方法 3：ADB 安装（电脑直连电视，需电视开启开发者模式）

1. 电视：`设置 → 关于本机` 连点「版本号」7 次开启开发者模式；
   再进 `设置 → 开发者选项` 打开「ADB 调试 / USB 调试」。
2. 电脑装 ADB，查电视 IP（设置→网络），执行：

   ```
   adb connect 电视IP:5555
   adb install app-debug.apk
   ```

---

## 三、设为开机自启

APP 已内置开机自启能力，装好后多数红米电视会自动允许。若开机没自动打开：

1. 电视 `设置 → 应用管理` 找到「SMT周报看板」→ 允许「自启动 / 后台运行」。
2. 部分电视有「开机启动项管理」，把「SMT周报看板」设为开机启动。
3. 若自带桌面不支持，可用当贝桌面等第三方桌面，把 APP 设为开机首选。

> 说明：安卓 8.0 以后部分厂商限制第三方自启，个别机型需在「自启动管理」里手动放行一次，放行后长期有效。

---

## 四、日常使用与遥控器操作

- **打开**：电视桌面点「SMT周报看板」图标，或开机自启后自动进入。
- **画面**：直接进入周报看板全屏，30 秒自动切一幅；屏幕常亮不熄屏。
- **数据**：每 30 分钟自动刷新一次，刷新后自动回到全屏继续轮播，不需要人工干预。
- **退出**（维护时用）：连续按 4 次遥控器「返回」键退出。
  （防误触设计：单次返回不会退出，避免遥控器误按导致看板中断。）
- **断网**：网络断开时屏幕显示「等待网络…」，恢复后自动重新加载，无需重启 APP。

---

## 五、报表更新后电视端如何同步

报表在电脑上发布后（`republish.bat` / 发布指令），电视端会在**下一个 30 分钟刷新点**自动拉到最新数据。
若想立即刷新，退出 APP（连续 4 次返回）后重新打开即可。

APP 每次启动/刷新都会：清 WebView 缓存 → 重新预取鉴权 cookie → 用带时间戳的新网址加载。
网页内嵌 `builtAt` 数据指纹，版本变化会自动清掉本地旧数据，保证拿到最新报表。
正常情况下电视端无需手动清缓存。

### 若重开后仍显示旧界面（缓存排查）

1. 先确认装的是**最新版 APK**：本版启动会清缓存并带时间戳加载，旧版不会。
   用随附 `smt-tv-app-source.zip` 重新打包安装一次即可，之后无需再重装。
2. 电视上手动清数据：`设置 → 应用管理 → SMT周报看板 → 存储 → 清除缓存 + 清除数据`，再重开。
3. 有 ADB 时一条命令清：`adb shell pm clear com.xzt.smt.tv`。
4. 仍不行时用 `adb logcat -s SMTTV` 看日志：
   - 应出现 `启动清缓存完成`、`cookie 预取 HTTP 200 ... setCookie=yes`；
   - `页面状态: {"kiosk":true,"board":true,...}` 表示新版全屏看板已跑起；
   - 若 `kiosk:false` 或资源 403，把日志发我继续排查。

---

## 六、常见问题

| 现象 | 处理 |
|---|---|
| 打包时 Gradle 同步失败 | 确认联网；Android Studio 里 `File → Settings → Gradle` 检查 JDK；重试同步 |
| 找不到 app-debug.apk | Build 完成后看弹窗的 `locate` 提示，路径见上文方式 A 第 5 步 |
| U 盘找不到 APK | 把 APK 放 U 盘根目录（不要套多层文件夹）；用电视文件管理的「安装包」分类查 |
| 提示未知来源禁止安装 | 设置里给文件管理开启「允许安装未知应用」 |
| 开机没自启 | 应用管理里允许「自启动」，或第三桌面设为开机启动项 |
| 画面停在「正在加载」 | 确认电视联网；APP 会自动重试，也可退出重进 |
| 想改刷新频率 | 修改 `MainActivity.java` 顶部 `REFRESH_INTERVAL_MS`，重新打包（示例：15 分钟 = `15L * 60 * 1000`） |
| 想改看板网址 | 修改 `MainActivity.java` 顶部 `URL` 常量，重新打包 |

---

## 七、工程文件说明

```
android-tv-app/
├── .github/workflows/build-apk.yml                      # 在线自动打包（GitHub Actions）
├── settings.gradle / build.gradle / gradle.properties   # Gradle 构建配置
└── app/
    ├── build.gradle                                     # 应用配置（包名 com.xzt.smt.tv）
    └── src/main/
        ├── AndroidManifest.xml                          # 权限 + 开机自启 + 横屏全屏
        ├── java/com/xzt/smt/tv/
        │   ├── MainActivity.java                        # 全屏 WebView + 定时刷新 + 网络自恢复
        │   └── BootReceiver.java                        # 开机自启
        └── res/                                         # 布局、主题、图标
```
