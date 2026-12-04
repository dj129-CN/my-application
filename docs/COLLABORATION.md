# 天气与多人协作

本阶段为主应用加入联网能力；伴生模块仍不联网、不保存业务数据，只从主应用 ContentProvider 读取天气、待办、主题和协作进度。

## 1. 天气

- 固定城市：杭州。
- 数据源：`https://wttr.in/Hangzhou?format=j1`，无需 API Key。
- `WeatherApi` 解析当前温度、湿度、天气、最高/最低温与今明两天预报。
- `WeatherStore` 把网络结果写入主应用缓存；网络失败时保留上次缓存，无缓存则使用确定性模拟降级。
- `WeatherSyncWorker` + WorkManager 每 3 小时刷新，并在启动时立即排一次。
- 主应用通过 `content://<todoAuthority>/weather` 暴露给伴生模块；字段包括城市、天气、温度、湿度、高低温、预报、数据源、更新时间。

## 2. 本地协作服务

服务代码：[server/collab_server.py](../server/collab_server.py)，仅使用 Python 标准库。

```powershell
python server/collab_server.py
```

默认监听 `0.0.0.0:8080`；模拟器地址 `http://10.0.2.2:8080`，真机使用电脑局域网 IP。

API：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/rooms` | 创建房间 |
| POST | `/rooms/{code}/join` | 加入房间 |
| GET | `/rooms/{code}` | 房间快照（成员、共享待办、进度、revision） |
| POST | `/rooms/{code}/todos` | 新增共享待办 |
| PATCH | `/rooms/{code}/todos/{id}` | 更新完成状态/标题 |
| POST | `/rooms/{code}/leave` | 离开房间 |

内存存储，服务重启清空；适合课堂演示。

## 3. 主应用协作页

`CollaborationFragment`：

- 天气卡片：当前天气、湿度、高低温、今明预报、数据源；手动刷新。
- 协作表单：服务器地址、昵称、房间码；创建/加入/离开。
- 房间视图：成员、共享待办复选框、协作进度条、添加共享待办、手动刷新。
- 4 秒轮询房间快照；每次 revision 变化后写入 `CollaborationSnapshotStore` 并通知 `/collaboration`，避免无变化时重复通知。
- 服务器/网络错误在状态区提示，不崩溃。

## 4. Provider 四类数据

| URI | 数据 |
| --- | --- |
| `/todos` | 待办 |
| `/weather` | 天气缓存 |
| `/theme` | 主题 |
| `/collaboration` | 协作进度快照 |

四类数据都由主应用持有；伴生 `MainDataResolver` 只读。

## 5. 伴生显示

- `MainDataResolver.loadState()` 一次读取四类数据。
- `CompanionActivity` 分别注册四个 `ContentObserver`（200ms 防抖），主应用通知后重新读取。
- 配置页展示：连接状态、当前待办数、天气、主题、协作进度、最近待办。
- 未安装/权限不足/待办为空仍有独立提示；伴生 Manifest 不声明 INTERNET，不做网络请求。

## 6. 安全与限制

- 主应用为本地 HTTP 协作服务启用 `usesCleartextTraffic`；生产应改为 HTTPS。
- 协作服务无鉴权，仅限本地/课堂演示。
- 多设备需在同一局域网，且电脑防火墙放行 8080。
