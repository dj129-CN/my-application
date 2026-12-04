# NoteFlow 本地协作服务

零依赖 Python 协作服务，供主应用“多人协作”页面使用。伴生模块不联网，只从主应用 ContentProvider 读取协作进度。

## 启动

```powershell
python server/collab_server.py
# 或
$env:PORT=8080; python server/collab_server.py
```

默认监听 `0.0.0.0:8080`。

- Android 模拟器：`http://10.0.2.2:8080`
- 真机（同一局域网）：`http://<电脑局域网IP>:8080`，例如 `http://192.168.1.20:8080`

## API

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/health` | 健康检查 |
| POST | `/rooms` | 创建房间，body `{"memberName":"我"}` |
| POST | `/rooms/{code}/join` | 加入房间，body `{"memberName":"我"}` |
| GET | `/rooms/{code}?memberId=...` | 查询房间快照 |
| POST | `/rooms/{code}/todos` | 新增共享待办，body `{"memberId":"...","title":"..."}` |
| PATCH | `/rooms/{code}/todos/{todoId}` | 更新完成状态/标题 |
| POST | `/rooms/{code}/leave` | 离开房间 |

数据保存在内存中，服务重启后清空；适合课程演示。生产环境应替换为持久化数据库、鉴权与 HTTPS。

## 联调

1. 电脑运行服务。
2. 主应用进入「天气与多人协作」。
3. 一台设备点「创建房间」，另一台输入房间码加入。
4. 任意一端新增/勾选共享待办，另一端 4 秒内轮询同步。
5. 主应用会把房间进度写入 ContentProvider，伴生模块配置页可看到协作进度。
