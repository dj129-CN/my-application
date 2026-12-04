# 伴生模块（`:companion`）独立结构与 Provider 集成

## 1. 独立工程配置

`companion` 是独立 Android Application 模块，不依赖 `:app` 的编译产物：

| 项目 | 主应用 `:app` | 伴生 `:companion` |
| --- | --- | --- |
| Debug applicationId | `com.example.noteflow.debug` | `com.example.noteflow.companion.debug` |
| Release applicationId | `com.example.noteflow` | `com.example.noteflow.companion` |
| compileSdk / minSdk / targetSdk | 34 / 26 / 34 | 34 / 26 / 34 |
| Debug 签名 | Android Debug | Android Debug（同一证书） |

- `minSdk`、`compileSdk`、`targetSdk` 统一来自 `gradle/libs.versions.toml`。
- Debug 构建显式使用 `signingConfigs.getByName("debug")`；主应用默认 Debug 签名与伴生模块相同。
- 两个 Debug APK 的证书 SHA-256 均为：
  `84d1fa8074d9dd04c5a682912eced9caec9979589ab7989761f616bb12e7e013`
- Release 发布时必须为两个模块配置同一 release keystore，否则签名权限校验会失败。

`BuildConfig` 按构建类型生成主应用包名、笔记 Provider authority、Todo Provider authority，避免 Debug/Release 交叉连接。

## 2. 极简结构

```text
companion/src/main/
├── java/com/example/noteflow/companion/
│   ├── CompanionActivity.kt          # 独立配置页
│   ├── data/CompanionProviderClient.kt # 笔记 Provider + 深链（微件使用）
│   ├── util/
│   │   ├── MainAppContract.kt        # 包名/authority/URI/安装检测
│   │   ├── MainDataResolver.kt       # 四类数据统一 ContentResolver 查询
│   │   └── CompanionThemeMode.kt     # 主题模式映射
│   └── widget/                       # 独立微件与刷新接收器
├── res/layout/activity_companion.xml # 连接状态、主题、待办数量、操作按钮
└── AndroidManifest.xml               # 独立 Launcher、Provider 权限、微件
```

## 3. MainDataResolver API

`MainDataResolver` 只持有 `ContentResolver`，不建立数据库、不联网：

```kotlin
fun loadState(): MainDataState
fun queryTodos(): List<CompanionTodo>
fun queryWeather(): CompanionWeather?
fun queryTheme(): CompanionThemeMode
fun queryCollaboration(): CompanionCollaboration?
fun insertTodo(title, content, priority): Long
fun updateTodoCompletion(todoId, completed): Int
```

Provider 端点：

| URI | 操作 | 说明 |
| --- | --- | --- |
| `content://<todoAuthority>/todos` | query / insert | 待办集合 |
| `content://<todoAuthority>/todos/{id}` | query / update / delete | 单条待办 |
| `content://<todoAuthority>/todos?completed=true|false` | query | 完成状态过滤 |
| `content://<todoAuthority>/theme` | query | `mode=light|dark|blue`、`is_dark` |
| `content://<todoAuthority>/weather` | query | 城市/天气/温度/湿度/高低温/预报/数据源 |
| `content://<todoAuthority>/collaboration` | query | 协作总待办/已完成/百分比/标签 |

权限：

```text
${applicationId}.permission.ACCESS_TODOS   # signature
```

伴生 Manifest 通过 `${mainTodoPermission}` 占位符声明同签名权限；Debug/Release 分别匹配主应用包名。

## 4. 配置页与状态

`CompanionActivity` 是独立 Launcher 配置页，展示：

- 连接状态标题与说明
- 主应用主题（浅色 / 深色 / 活力蓝）
- 当前待办数量
- 天气（城市、天气、温度）
- 协作进度（百分比、已完成/总数）
- 最近一条待办标题/备注
- 刷新、新增示例待办、全部标记完成、打开主应用

状态机：

| 状态 | 触发条件 | 页面表现 |
| --- | --- | --- |
| `Connected` | Provider 可读且待办非空 | 展示数量、主题、最近待办和操作按钮 |
| `Empty` | Provider 可读但待办为 0 | 显示「已连接，暂无待办」+ 新增入口 |
| `MainNotInstalled` | `PackageManager` 查不到主应用 | 「未安装拾光笔记」+ 重新检测 |
| `PermissionDenied` | 查询抛出 `SecurityException` | 「无法访问主应用数据」+ 签名说明 + 重新检测 |
| `Error` | 其他 Provider/IO 异常 | 「读取主应用失败」+ 重新检测 |

「新增示例待办」通过 `ContentResolver.insert` 写入主应用；「全部标记完成」通过 `ContentResolver.update` 更新主应用。伴生端不缓存写入结果。

## 5. 四类数据 ContentObserver

`CompanionActivity` 在 `onStart` 为四个 URI 分别注册独立 `ContentObserver`：

```kotlin
observerUris = listOf(
    MainAppContract.todosUri to todoObserver,
    MainAppContract.weatherUri to weatherObserver,
    MainAppContract.themeUri to themeObserver,
    MainAppContract.collaborationUri to collaborationObserver,
)
observerUris.forEach { (uri, observer) ->
    contentResolver.registerContentObserver(uri, false, observer)
}
```

- 任一观察器触发后，200ms 防抖调用 `MainDataResolver.loadState()`，重新读取全部四类数据并刷新页面。
- 主应用写入待办会通知 `/todos`；天气 Worker 更新后通知 `/weather`；主题切换通知 `/theme`；协作轮询保存快照后通知 `/collaboration`。
- 深色/浅色同时通过 `AppCompatDelegate` 应用；活力蓝显示对应标签。
- `onStop` 反注册全部观察器。

## 6. 4×2 待办详情微件

`CompanionTodoWidgetProvider` + `CompanionTodoWidgetUpdater` 严格使用 RemoteViews：

- 固定 5 行 `TextView`（不依赖 RemoteViewsService/Collection），最多展示今日 5 条
- 三条 `ProgressBar` 分别对应浅色/深色/活力蓝进度色，仅显示当前主题的一条
- Header 显示「今日完成 X / Y」，右上角「＋」新增
- 条目点击 → `todo://app/detail?id={id}`；新增 → `todo://app/add`
- 空数据/主应用缺失/权限不足/Provider 异常：显示可点按重试的占位

刷新链：

```text
主应用 TodoRepository / TodoContentProvider
  -> CompanionBridge.notifyTodosChanged
  -> CompanionRefreshReceiver (REFRESH_TODO_WIDGET)
  -> CompanionTodoWidgetUpdater
  -> TodoContentProvider 查询今日待办 + /theme
  -> RemoteViews 更新
```

主题变化：

```text
ThemeManager.switchTheme
  -> CompanionBridge.notifyThemeChanged
  -> CompanionRefreshReceiver (REFRESH_THEME)
  -> CompanionTodoWidgetUpdater 重新读取 /theme
```

性能控制：

- 主应用按 note/todo/theme 分开发送定向 action，避免刷新无关微件。
- `CompanionTodoWidgetUpdater` 计算内容签名（widgetIds + theme + 今日总数/完成数 + 可见条目 id/title/完成状态）；相同签名直接跳过 `updateAppWidget`。
- 重试占位使用 `force=true`，保证手动重试不被签名跳过。
- 微件系统周期仍为 30 分钟，数据变化由广播即时补充。

边界处理：

- 今日待办 > 5：仍展示 5 行，进度和完成数按全部今日待办计算。
- 全部完成：进度 100%，完成标记全部为 ✓。
- 今日为空：显示空占位，新增按钮仍可用。
- 主应用缺失/签名不足：显示对应提示，不伪造本地数据。
- 详情 id 参数通过 Provider id 原样拼入 URI，主应用 `MainActivity` 再交给 NavController。

## 7. 无本地业务数据

- 伴生模块没有任何 Room/SQLite/SharedPreferences 业务存储。
- 待办、主题、最近笔记均来自主应用签名级 ContentProvider。
- 微件未连接时显示连接提示，不再使用本地每日灵感兜底。
- 卸载主应用后，伴生模块仍可独立启动，但只显示「未安装主应用」提示。

## 8. 验证

```powershell
.\gradlew.bat :app:assembleDebug :companion:assembleDebug
.\gradlew.bat :app:lintDebug :companion:lintDebug
```

已在模拟器验证：

- 两个 Debug APK 证书 SHA-256 一致；compileSdk=34、minSdk=26、targetSdk=34。
- 主应用 + 伴生同时安装：配置页显示「已连接」、待办数量、主应用主题。
- 主应用主题切到活力蓝后，伴生配置页读取到「活力蓝」；主应用同时发送 `REFRESH_THEME` 定向广播。
- 主应用新增 `MainFlow` 后，伴生 `CompanionRefreshReceiver` 收到 `REFRESH_TODO_WIDGET`。
- 伴生「新增示例待办」后待办数 0 → 1；主应用列表同步看到「新增示例待办」。
- 深链 `todo://app/detail?id=1` 打开主应用「编辑待办」并预填对应标题，参数未丢失。
- 通过临时 AppWidgetHost 实际渲染 4×2 微件：蓝色主题、3 条待办、今日完成 1/3、蓝色进度条；点击条目打开主应用「编辑待办」，点击「＋」打开「新建待办」。
- 卸载主应用后伴生仍可启动，显示「未安装拾光笔记」。
- 安装不同签名伴生 APK（证书 SHA-256 不同）后显示「无法访问主应用数据」权限提示，不崩溃。
- 重新安装同签名伴生后，主应用空数据库显示「已连接，暂无待办」。
