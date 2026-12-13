# Hook 清单与适配说明

面向维护者。记录 Hook 点、数据流、注入字段，以及 Car+ 版本变化时的核对方法。

## Hook 清单

| # | Hook 点 | 时机 | 行为 |
|---|---|---|---|
| ① | `android.app.Application.onCreate` | after | 结束 `com.oplus.ocar` 后台进程；懒扫描已安装应用，收集配置中勾选的应用到 `appList` |
| ② | `com.oplus.ocar.carcontrol.response.CertifiedApps.getList` | after | 修正认证应用列表并注入勾选应用 |

入口类：`top.workbuddy.carplusinjector.MainHook`（libxposed API 102）。

### Hook ② 详细行为

1. 对原列表中每个应用设置 `experimentalApp = false`；
2. 对 `com.luna.music` 额外设置 `supportCarFusion = true`（原项目保留的特判）；
3. 遍历勾选应用，若原列表中没有同名包名，则通过反射构造 `CertifiedAppInfo` 并注入。

构造器参数顺序：

```
appName, packageName, "2600", 4, 0, "", ""
```

注入后设置的字段：

| 字段 | 值 |
|---|---|
| `appType` / `secondaryAppType` | `"media"` |
| `appName` | 应用名 |
| `appVersion` | versionCode |
| `verName` | versionName |
| `doubleOpenMinVersion` | `""` |
| `displayParams` | `{"supportPortrait": true,"supportLandscape": true}` |
| `launchParams` | `{"actionName":"android.intent.action.MAIN", "categoryName": "android.intent.category.LAUNCHER","continuable":true}` |
| `supportCarFusion` / `supportCarPlusMode` / `supportDoubleOpen` | `true` |
| `experimentalApp` | `false` |

## 数据流

```
MainActivity（勾选开关）
   → SPUtils 经 libxposed service 写入 RemotePreferences
   → LSPosed 数据库（group = carplus_injector）
   → MainHook 通过 getRemotePreferences 只读读取
```

配置以包名作为 key、布尔值表示是否勾选。UI 侧在 framework 服务未连接时写入本地 SharedPreferences 作为离线兜底，服务连接后一次性回写远端；Hook 侧只读远端。

## 容错设计

为应对 Car+ 版本变化，本项目在原实现基础上增加了：

- Hook ① / ② 的安装各自包在 `runCatching` 中，单点失败不影响模块整体加载；
- 遍历原列表与注入新条目时逐项容错，某一项字段缺失不会导致整次 `getList` 失败；
- `CertifiedAppInfo` 类找不到时直接返回原列表，并写日志提示；
- Hook ② 内部任何未捕获异常都会回退到原始列表，避免 Car+ 应用列表空白。

日志标签：`CarPlusInjector`，在 LSPosed 管理器日志中查看。

## 待核对项（Car+ 版本相关）

| # | 项 | 当前假设 |
|---|---|---|
| 1 | `CertifiedApps.getList` 签名 | 无参 |
| 2 | `CertifiedAppInfo` 构造器 | `appName, packageName, "2600", 4, 0, "", ""` |
| 3 | `experimentalApp` | 存在、可写，false 生效 |
| 4 | `appType` / `secondaryAppType` | 可取 `"media"` |
| 5 | `appName` / `appVersion` / `verName` | 应用名 / versionCode / versionName |
| 6 | `doubleOpenMinVersion` | 可置 `""` |
| 7 | `displayParams` / `launchParams` | JSON 字符串可写入 |
| 8 | `supportCarFusion` / `supportCarPlusMode` / `supportDoubleOpen` | 可置 true |
| 9 | `appPackageName` | 由构造器 packageName 参数设置 |

## 核对流程

1. 获取目标 Car+ 版本的 APK；
2. 用 jadx 反编译，确认 `CertifiedApps.getList` 是否仍无参；
3. 确认 `CertifiedAppInfo` 构造器与字段名；
4. 按上表逐项比对，修改 `MainHook.kt` 并重新编译；
5. 真机 / 真车环境验证。

若类结构整体变化，需要重新定位「投屏应用列表」的构造入口，把 Hook ② 迁移到新的类/方法上。

## API 101 适配

若你的 LSPosed 只支持 libxposed API 101，做以下改动即可：

1. `app/build.gradle.kts`：
   - `compileOnly("io.github.libxposed:api:101.0.0")`
   - `implementation("io.github.libxposed:service:101.0.0")`
   - 增加 `configurations.all { resolutionStrategy.eachDependency { ... } }` 把 `kotlin-stdlib` 固定到 `2.0.21`；
2. `app/src/main/resources/META-INF/xposed/module.prop`：
   - `minApiVersion=101`
   - `targetApiVersion=101`

Hook 与 UI 的 Kotlin 代码在 API 101 / 102 下一致，无需改动。
