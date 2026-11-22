# 全局动态主题与微件联动

本阶段在原有浅色/深色基础上新增「活力蓝」，形成三套内置主题，并让主应用与全部桌面微件读取同一份主题配置。

## 1. 主题模型

`ThemeMode` 只有三个持久化值：

| 模式 | `storageValue` | AppCompat 夜间模式 | 说明 |
| --- | --- | --- | --- |
| 浅色 | `light` | `MODE_NIGHT_NO` | 默认主题 |
| 深色 | `dark` | `MODE_NIGHT_YES` | 复用 `values-night` 颜色 |
| 活力蓝 | `blue` | `MODE_NIGHT_NO` | 强制浅色资源 + 蓝色品牌色覆盖 |

旧版本可能保存 `system`。`ThemePreferences.mode` 首次读取时根据系统当前明暗迁移为 `light` 或 `dark` 并写回，不需要手动清理 SharedPreferences。

## 2. 主应用应用主题

- `ThemeManager.applyActivityTheme(activity)` 在 `MainActivity`、`TodoWidgetConfigActivity` 的 `super.onCreate` 之前调用。
- 浅色/深色使用 `Theme.NoteFlow`，它继承 Material 3 DayNight；具体明暗由 AppCompat 夜间模式决定。
- 活力蓝使用 `Theme.NoteFlow.Blue`，覆盖 `colorPrimary`、`colorSurface`、`colorOnSurface` 等 Material 3 角色，并设置蓝色状态栏/导航栏。
- `ThemeManager.switchTheme(activity, mode)`：
  1. 写入 `ThemePreferences`；
  2. 发送微件主题广播；
  3. 若夜间模式变化，交给 `AppCompatDelegate` 重建；若只在浅色与活力蓝之间切换（都为 `MODE_NIGHT_NO`），显式 `activity.recreate()`。

入口有两处：待办设置页的单选组，以及笔记列表工具栏的主题对话框。

## 3. 微件色板

`WidgetTheme` 把模式映射为 RemoteViews 可用的资源，避免三个 updater 各自维护颜色判断：

| 模式 | 背景 | 主文字 | 次文字 | 强调色 | 图标 |
| --- | --- | --- | --- | --- | --- |
| 浅色 | `bg_widget_light` | `widget_light_text_primary` | `widget_light_text_secondary` | `widget_light_accent` | `*_light` / 默认 |
| 深色 | `bg_widget_dark` | `widget_dark_text_primary` | `widget_dark_text_secondary` | `widget_dark_accent` | `*_dark` |
| 活力蓝 | `bg_widget_blue` | `widget_blue_text_primary` | `widget_blue_text_secondary` | `widget_blue_accent` | `*_blue` |

RemoteViews 不支持在运行时给任意 ImageView 设置 tint，因此刷新/快捷图标使用三套矢量资源变体，由 `WidgetTheme` 选择资源 id。

三个 updater 均使用同一调色板：

- `NoteWidgetUpdater`：笔记微件背景与文字；
- `TodoWidgetUpdater`：4×1 待办微件背景、文字、刷新图标；
- `TodoQuickWidgetUpdater`：2×2 快捷微件背景、文字、三个快捷图标。

## 4. 主题切换广播链

```text
ThemeManager.switchTheme()
  -> WidgetThemeChangeReceiver.notifyThemeChanged()
  -> sendBroadcast(ACTION_WIDGET_THEME_CHANGED, package = 当前包名)
  -> WidgetThemeChangeReceiver.onReceive()
  -> WidgetRefreshManager.refreshAll()
  -> NoteWidgetUpdater / TodoWidgetUpdater / TodoQuickWidgetUpdater
  -> 读取 WidgetTheme.palette() 重新构建 RemoteViews
```

广播 action：

```text
com.example.noteflow.action.WIDGET_THEME_CHANGED
```

Receiver 在 Manifest 中 `exported=false`，仅接收应用内广播。数据变化、手动刷新和 30 分钟 WorkManager 兜底也走同一套 updater，因此任何刷新路径都会重新读取当前主题。

## 5. 文件

| 文件 | 职责 |
| --- | --- |
| `util/ThemePreferences.kt` | 三套模式、SharedPreferences、旧 `system` 迁移 |
| `util/ThemeManager.kt` | Activity 主题应用、切换与重建 |
| `res/values/themes.xml` | `Theme.NoteFlow.Blue` 颜色覆盖 |
| `res/values/colors.xml` | 蓝色 App 色与微件色板 |
| `widget/WidgetTheme.kt` | 模式到背景/文字/图标资源的统一映射 |
| `widget/WidgetThemeChangeReceiver.kt` | 接收主题广播并刷新全部微件 |
| `res/drawable/bg_widget_blue.xml` | 活力蓝微件背景 |
| `res/drawable/*_blue.xml` | 活力蓝图标变体 |

## 6. 验证

自动化：

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

结果：构建成功、8 个单元测试通过、Lint 无问题。

手动：

1. 打开待办设置页，依次切换浅色、深色、活力蓝，确认状态栏、卡片、按钮和文字即时变化。
2. 选中活力蓝后强制停止并重新启动，确认主题保持。
3. 在桌面添加 4×1 待办微件和 2×2 快捷微件。
4. 切换主题，确认两个微件的背景、文字和图标同步换色；也可点击「刷新桌面组件」手动触发。
5. 切换回浅色，确认微件恢复浅色色板。
