# Car+ 应用解锁（CarPlusInjector）

一个基于 **libxposed API 102** 的 LSPosed 模块，让手机上安装的**任意第三方应用**出现在 OPPO / 一加 ColorOS **Car+ 车联**（`com.oplus.ocar`）的应用列表中，并可从车机界面直接启动。

> 本项目在开源项目 [Car+ Unlocker（Apache-2.0）](https://github.com/hao1196561270/CarPlusUnlocker) 的基础上独立命名、重构整理而来，核心 Hook 思路来自该项目，并增加了 Car+ 版本变更时的容错保护。

---

## 它能做什么

- 扫描手机上已安装的**非系统应用**，以列表形式展示，支持搜索、下拉刷新。
- 逐个勾选想要加入 Car+ 的应用，开关状态存入 LSPosed 的 Remote Preferences（模块 UI 与 Hook 进程共用同一份配置）。
- 在 Car+ 构建认证应用列表时，把勾选的应用以 `media` 类型注入进去，使其在车机端可见、可点击启动。
- 把原本被标记为「尝鲜 / experimental」的应用取消标记。
- 一键「停止 Car+」（需要 ROOT）让配置立即生效；支持隐藏桌面图标。

## 前置要求

| 项 | 要求 |
|---|---|
| 设备 | OPPO / 一加，ColorOS，且已安装 Car+（`com.oplus.ocar`） |
| 系统 | Android 15+（minSdk 35；libxposed API 102 要求 compileSdk 37） |
| Root | KernelSU 或 Magisk |
| 框架 | 支持 libxposed API 102 的 LSPosed（1.9.x 新版本），或兼容框架 |
| 开发环境 | Android Studio（AGP 8.13.2 / Kotlin 2.0.21 / JDK 17 / Android SDK 37） |

如果你的 LSPosed 较旧、只支持 API 101，请使用文档末尾说明的 API 101 适配方式，或直接下载原项目的 `api101` 变体。

---

## 编译

用 Android Studio 打开项目根目录，等待 Gradle 同步完成，然后：

```bash
./gradlew assembleDebug      # 调试版
./gradlew assembleRelease    # 发布版（R8 压缩，约 60KB）
```

产物在 `app/build/outputs/apk/` 下。

**关于签名**：若项目根目录存在 `keystore/keystore.properties`，`release` 会使用其中的正式签名；否则自动回退到 debug 签名，保证开箱即可安装。正式分发前请配置自己的签名文件，不要使用 debug 签名。

## 本机开发环境（已配置并验证）

| 组件 | 位置 / 版本 |
|---|---|
| JDK | `C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot`（`JAVA_HOME` 已写入系统变量） |
| Android SDK | `D:\Android\Sdk`（`ANDROID_HOME` / `ANDROID_SDK_ROOT` 已写入） |
| SDK 组件 | platform-tools 37.0.3、platforms;android-37.0、platforms;android-36、build-tools 35.0.0 与 37.0.0 |
| Android Studio | `C:\Program Files\Android\Android Studio`（2026.2.3.6，自带 JBR 25） |
| Gradle | 8.13，已缓存到 `~/.gradle` |

`local.properties` 已指向 `D:/Android/Sdk`。命令行构建：

```bash
export JAVA_HOME="C:/Program Files/Microsoft/jdk-17.0.21.103-hotspot"
export ANDROID_HOME="D:/Android/Sdk"
./gradlew assembleDebug --console=plain
```

已实测 `assembleDebug` 构建通过（35 个任务，约 52 秒），产物 `app-debug.apk` 约 2.4 MB。

**国内网络说明**：`gradle/wrapper/gradle-wrapper.properties` 的发行版地址已指向腾讯云镜像；依赖下载可用项目内置的 `tools/mirror.init.gradle` 临时挂载阿里云镜像：

```bash
./gradlew assembleDebug --init-script tools/mirror.init.gradle --console=plain
```

不要把镜像写进项目内的仓库配置，保持 `settings.gradle.kts` 为标准源。若要恢复官方源，把 `distributionUrl` 改回 `https://services.gradle.org/distributions/gradle-8.13-bin.zip` 即可。

---

## 安装与使用

1. 安装编译出的 APK。
2. 打开 **LSPosed → 模块 → 勾选「Car+ 应用解锁」→ 作用域勾选「Car+ 车联」**（`com.oplus.ocar`，已在 `scope.list` 中静态声明）。
3. 打开模块 App，勾选你希望出现在 Car+ 里的第三方应用。
4. 点「停止 Car+」（需 ROOT），或手动强制停止 Car+ 后重新打开。
5. 在车机端 Car+ 的应用列表中查看效果。

> 配置会在 Car+ 下次启动时被读取。若没生效，先确认 LSPosed 模块已启用、作用域已勾选，再强制停止 Car+ 重试。

**隐藏桌面图标**：在 App 内打开开关即可。恢复方式：LSPosed 管理器 → 本模块 → 设置进入后关闭；或 `adb shell pm enable top.workbuddy.carplusinjector/.DeskIcon`。

---

## 工作原理

```
模块 UI（勾选应用）
      │  libxposed service 写入 Remote Preferences（group: carplus_injector）
      ▼
LSPosed 数据库
      ▲
      │  Hook 进程通过 getRemotePreferences 只读读取
      │
com.oplus.ocar 进程
  Hook ①  android.app.Application.onCreate
          → 结束 Car+ 后台进程，懒扫描已勾选应用
  Hook ②  com.oplus.ocar.carcontrol.response.CertifiedApps.getList
          → 取消 experimental 标记，注入勾选的应用（media 类型）
```

两个进程通过 LSPosed 数据库解耦，不需要共享文件，也不需要模块 App 常驻。

详细字段与适配方法见 [HOOKS.md](./HOOKS.md)。

---

## 版本适配（重要）

Car+ 是闭源应用，内部类名和字段名可能随版本变化。本项目做了容错：**任何一个 Hook 点或字段找不到，只会跳过对应逻辑并写日志，不会让模块整体崩溃**。

如果升级 Car+ 后模块失效，按以下顺序排查：

1. 在 LSPosed 日志里搜索 `CarPlusInjector` 标签，看是否有 `exception` 或「CertifiedAppInfo 未找到」。
2. 用 jadx / apktool 反编译目标 Car+ 版本，核对：
   - `com.oplus.ocar.carcontrol.response.CertifiedApps.getList()` 是否仍为无参方法；
   - `com.oplus.ocar.carcontrol.CertifiedAppInfo` 的构造器参数顺序；
   - 字段名 `appPackageName` / `experimentalApp` / `appType` / `displayParams` / `launchParams` 等是否仍在。
3. 按实际签名修改 `MainHook.kt` 中的类名、方法名和字段名。

## 风险与免责声明

- 本模块修改的是手机侧 Car+ 的运行逻辑，属于个人设备上的功能扩展；请确保你有权对设备做此类修改。
- 部分车企将车机/互联系统的非授权修改纳入质保免责范围，操作前请自行了解相关政策。
- **行车安全优先**：所有配置操作请在停车状态下完成，不要在驾驶过程中操作车机。
- 模块不联网、不上传数据、不修改系统分区。源码可自行审计。

## 许可

基于 Apache License 2.0。依赖 [libxposed](https://github.com/libxposed/api)（Apache-2.0）。
