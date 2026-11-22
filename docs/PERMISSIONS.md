# 权限降级与本地备份

通知和存储都是可选能力。授权失败不会阻断笔记、待办、深链或桌面微件。

## 1. 通知权限

- Manifest 声明 `android.permission.POST_NOTIFICATIONS`。
- `NoteFlowApp` 启动时创建通知渠道 `sync_status`（`SyncNotification.ensureChannel`）。
- `NoteSyncWorker` 成功/失败后调用 `SyncNotification.showResult`：
  - 有权限：显示「同步完成 / 已同步 N 条笔记」或「同步未完成」。
  - 无权限：直接返回，不抛异常；手动同步本身仍然成功。
- `PermissionStatus.hasNotificationPermission` 在 API 33+ 检查运行时权限；API 26-32 视为系统默认允许。
- 设置页「权限与降级」卡片：
  - 未授权：显示「未开启 · 同步仍会执行，仅跳过完成通知」，按钮为「去开启」。
  - 已授权/低版本：显示已开启或系统默认允许，按钮打开应用通知设置。
  - 用户拒绝申请后，Snackbar 提示可通过通知设置重新开启。

验证：

```powershell
adb shell dumpsys notification --noredact | Select-String "sync_status|同步完成"
```

## 2. 存储权限与备份

### 导出策略

`BackupExporter` 生成 `noteflow_backup_yyyyMMdd_HHmmss.json`，包含：

```json
{
  "app": "NoteFlow",
  "version": 1,
  "exportedAt": 0,
  "notes": [{"id": 1, "title": "...", "content": "...", "createdAt": 0, "updatedAt": 0}],
  "todos": [{"id": 1, "title": "...", "content": "...", "createdAt": 0, "isCompleted": false, "priority": "MEDIUM"}]
}
```

写入优先级：

| 系统版本 | 首选位置 | 权限 | 回退 |
| --- | --- | --- | --- |
| API 29+ | `MediaStore.Downloads` → `Download/NoteFlow` | 无需存储权限 | 应用专属外部目录 / 内部 `files/backups` |
| API 26-28 | 公共 `Download/NoteFlow` | `WRITE_EXTERNAL_STORAGE` | 应用专属外部目录 / 内部 `files/backups` |

- API 26-28 未授权或授权被拒时，`BackupExporter` 不报错，直接写入应用私有目录。
- 公共写入失败（例如 MediaStore 不可用）同样自动回退私有目录。
- 设置页 Snackbar 会区分「备份已保存到公共目录」与「未获得公共存储权限，已保存到应用私有目录」。

### 设置页交互

- 通知权限：`ActivityResultContracts.RequestPermission` 申请 `POST_NOTIFICATIONS`。
- 存储权限：仅在 API 26-28 申请 `WRITE_EXTERNAL_STORAGE`；API 29+ 按钮显示「无需授权」。
- 存储申请被拒绝时，先提示降级行为，再自动执行私有目录导出。

## 3. 相关文件

| 文件 | 职责 |
| --- | --- |
| `util/PermissionStatus.kt` | 统一权限判断 |
| `util/SyncNotification.kt` | 通知渠道与同步结果通知 |
| `util/BackupExporter.kt` | JSON 备份、MediaStore/公共目录/私有目录三级写入 |
| `data/work/NoteSyncWorker.kt` | 同步完成后发通知 |
| `ui/todo/TodoSettingsFragment.kt` | 权限状态卡片、申请入口、导出交互 |
| `res/layout/fragment_todo_settings.xml` | 「权限与降级」卡片 |

## 4. 验证

1. API 34 安装后打开设置：通知显示「未开启」，存储显示「无需授权」。
2. 点击「导出本地备份」，检查 `Download/NoteFlow/` 下生成 JSON。
3. 到系统设置开启通知，回到设置页确认状态变为「已开启」。
4. 点击笔记列表的「同步」，等待 1 秒，检查通知栏出现「同步完成」。
5. 关闭通知权限后再次同步：同步仍完成，通知不出现，应用不崩溃。
6. API 26-28 设备上拒绝存储权限：备份仍生成到应用私有目录，Snackbar 显示降级提示。
