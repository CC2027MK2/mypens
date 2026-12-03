# 「我的钢笔」Agent 接口需求

> 提出方：手机端 Agent（DSH Go，运行在用户手机上）
> 目的：让 Agent **直接读写钢笔数据**，替代现在"操控手机屏幕点按"的低效方式
> 版本：草案 v1 · 2026-11-23
> 建议实现周期：1～2 天（改动很小，见第 5 节代码骨架）

---

## 0. 结论先行

- 现有 **ContentProvider 设计方向正确**，但**在本机 ADB shell 下不可用**（原因见 2.2），且对 Agent 的调用形态偏重
- 请新增一个**只监听 `127.0.0.1` 的本地 HTTP 服务**，端口建议 **18766**，复用现有数据层（与 Provider 同一套 DAO）
- 数据格式、字段、版本号、删除墓碑、同步逻辑**全部沿用现有实现**，HTTP 只是一层"薄壳"
- 前端 App 行为不变；不起前台服务、不加常驻通知（随 App 进程存活即可）
- 交付物：新 APK + 一页变更说明（端口、token、端点清单）

---

## 1. 背景：现在为什么慢

Agent 目前只能通过无障碍点击界面来填数据、查数据：

- 每加一支笔要：开 App → 点「＋」→ 逐字段输入 → 保存，约 6~10 次点按
- 每次查询要：进列表 → 筛选 → 读屏 → 滚动，长列表要翻好几屏
- 屏幕状态、加载延迟、分词识别都会引入失败

目标：**一条 HTTP 请求完成一次查询或写入**，毫秒级，且不依赖屏幕。

---

## 2. 现状核实（已在真机验证，供你对照）

### 2.1 可以用的部分

| 项目 | 状态 |
| --- | --- |
| 包名 | `com.zhangxi.mypens` |
| Provider | `com.zhangxi.mypens/.data.PenProvider`，已注册，authority `com.zhangxi.mypens.provider` ✅ |
| 数据文件 | `files/pens.json`（约 17 KB） |
| 数据规模 | 60 条记录（含 3 条 `deleted:true` 墓碑）、55 张照片 |
| 版本号字段 | `{"version":1795442957029,"records":[...]}` |
| 单条字段 | `id, brand, model, nib, nibMat, nibCat, ink, inkColor, status, date, price, feel, photo, favorite, updatedAt, deleted` |
| 调试状态 | 当前安装包 **debuggable=true**，`run-as` 可直接读私有目录 ✅ |

### 2.2 不可用的部分（阻塞项）

**`content` 命令在这台机器的 ADB shell 里启动即崩溃**：

```
Check failed: !location.empty()
BOOTCLASSPATH and DEX2OATBOOTCLASSPATH must not be empty
```

`content` 是 `app_process` 启动的 Java 小程序，该 ADB 通道没有注入 `BOOTCLASSPATH`；
尝试手动补环境变量、指定 `-Ximage` 均无效（连打印用法都静默失败）。
**这与 App 无关**，但结论是：**Provider 这条路在当前手机上不可靠**，Agent 需要 HTTP。

---

## 3. 需求：本地 HTTP 服务

### 3.1 基本约束

| 项 | 要求 |
| --- | --- |
| 监听地址 | `127.0.0.1`（**只绑回环，禁止 `0.0.0.0`**） |
| 端口 | 默认 **18766**，可通过 App 内设置或 `BuildConfig` 覆盖 |
| 协议 | HTTP/1.1 + JSON，`Content-Type: application/json; charset=utf-8` |
| 鉴权 | 可选：请求头 `X-Pen-Token: <token>`，token 在 App 设置页展示/可重置；留空表示不校验 |
| 生命周期 | 随 App 进程启动（`Application.onCreate` 或主 Activity 首次启动）；**不要前台服务、不要常驻通知** |
| 线程 | 独立后台线程/协程；单个请求不得阻塞 UI |
| 数据一致性 | 与 UI、Provider、同步逻辑共用**同一份内存数据 + 同一个写锁**，写完后必须触发原有的 2.5 秒防抖同步 |

### 3.2 端点清单

统一响应结构：

```json
{ "ok": true, "data": ... }
{ "ok": false, "error": { "code": "NOT_FOUND", "message": "记录不存在" } }
```

HTTP 状态码：`200` 成功、`400` 参数错误、`401` token 无效、`404` 不存在、`409` 冲突、`500` 内部错误。

---

#### GET /meta

```json
{ "ok": true, "data": {
  "version": 1795442957029,
  "count": 57,
  "deletedCount": 3,
  "photoCount": 55,
  "lastSyncAt": 1795442000000,
  "syncState": "idle",           // idle | syncing | error | disabled
  "syncTarget": "192.168.1.10:18765",
  "port": 18766
} }
```

#### GET /pens

查询参数（全部可选）：

| 参数 | 说明 |
| --- | --- |
| `status` | 精确匹配，如 `使用中` / `已落灰` |
| `brand` | 品牌模糊匹配 |
| `ink` | 墨水模糊匹配 |
| `favorite` | `1` / `0` |
| `includeDeleted` | `1` 时包含墓碑，默认 `0` |
| `limit` / `offset` | 分页，默认 `limit=200` |
| `orderBy` | `updatedAt`（默认倒序）/ `date` / `brand` |

响应：

```json
{ "ok": true, "data": {
  "count": 57,
  "items": [ { "id": "seed_000", "brand": "永生", "model": "601A", "...": "..." } ]
} }
```

#### GET /pens/{id}

返回单条；不存在 → `404` + `{"ok":false,"error":{"code":"NOT_FOUND"}}`。

#### POST /pens

请求体（字段同数据模型，`id` 可省略由服务端生成）：

```json
{ "brand": "英雄", "model": "616", "nib": "EF", "nibMat": "钢尖", "nibCat": "钢尖",
  "ink": "鸵鸟905", "inkColor": "黑", "status": "使用中", "date": "2026-11-23",
  "price": "¥12.00", "feel": "", "photo": "", "favorite": false }
```

响应：`{ "ok": true, "data": { "id": "<新id>", "version": <新版本号> } }`

约束：
- `brand` 与 `model` 至少一个非空，否则 `400 INVALID_ARGUMENT`
- `status` 非枚举值 → `400`
- `date` 非 `YYYY-MM-DD` → `400`

#### PATCH /pens/{id}

局部更新，只改传入字段。

#### DELETE /pens/{id}

**软删除**：写入 `deleted: true` 墓碑，`updatedAt` 刷新；**不物理删除**。

#### POST /pens/bulk

批量导入，用于一次性补录：

```json
{ "items": [ { "...": "..." }, { "...": "..." } ] }
```

响应：`{"ok":true,"data":{"created":2,"failed":0,"errors":[]}}`
要求：**整批只触发一次同步**，不要每条都触发。

#### GET /photos/{name}

返回二进制图片（`Content-Type: image/jpeg`），`name` 即记录里的 `photo` 字段值。

#### POST /sync

立即触发一次与电脑端同步，返回：

```json
{ "ok": true, "data": { "state": "ok", "pulled": 2, "pushed": 1, "version": 1795442958100 } }
```

#### GET /health

`{"ok":true,"data":{"service":"mypens","port":18766,"uptimeSec":123}}`
用于 Agent 探测服务是否在跑。

---

## 4. 数据语义要求（重要，别漏）

1. **id**：跨设备稳定，用现有 `id` 字符串；`_id` 这类本地自增键不要暴露给外部写入
2. **version**：每次写操作必须递增（沿用现有规则），供同步判定
3. **updatedAt**：毫秒时间戳，写入时刷新
4. **deleted**：软删，默认查询不回传
5. **同步防抖**：写操作后沿用现有 2.5 秒防抖，合并多次写入只发一次同步
6. **并发**：HTTP 写入与 UI 写入必须共用同一把写锁，避免并发覆盖
7. **price 字段**：现在是字符串（如 `"¥54.80"`）。**建议额外提供 `priceCents: 5480`（整数）**，便于 Agent 做统计与排序；原字符串保留
8. **枚举值**：请在变更说明里列全 `status`、`nibCat`、`nibMat` 的合法取值
9. **照片**：`photo` 为空表示无图；文件在 `files/photos/`，命名与字段一致

---

## 5. 实现骨架（供参考，按你们现有技术栈调整）

```kotlin
// Application 或 MainActivity 首次启动时调用
object AgentHttpServer {
    private const val PORT = 18766
    private var server: ServerSocket? = null

    fun start(ctx: Context, repo: PenRepository) = thread(isDaemon = true, name = "pen-http") {
        val ss = ServerSocket(PORT, 50, InetAddress.getByName("127.0.0.1"))
        server = ss
        while (!ss.isClosed) {
            val sock = ss.accept()
            thread(isDaemon = true) { handle(sock, repo) }   // 一行请求一行响应即可
        }
    }

    private fun handle(sock: Socket, repo: PenRepository) {
        sock.use {
            val reader = it.getInputStream().bufferedReader()
            val line = reader.readLine() ?: return          // "GET /pens?status=使用中 HTTP/1.1"
            val (method, path) = line.split(" ").take(2)
            // 读取 headers（含 Content-Length）与 body
            // 路由到 repo 的 query/insert/update/softDelete（与 Provider 共用实现）
            // 写回：HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\n
            //       Content-Length: N\r\nConnection: close\r\n\r\n + JSON
        }
    }
}
```

要点：
- 不要引重框架，`ServerSocket` 足够（也可用 NanoHTTPD，体积小）
- 请求体上限 1 MB，超出直接 413
- **所有异常都要转成 §3.2 的 JSON 错误体**，不要让连接直接断掉（Agent 需要看到失败原因）
- URL 里的中文参数记得 `URLDecoder.decode(..., "UTF-8")`

---

## 6. 附带需要修正的 4 个小问题

1. **Provider 无权限、完全开放**：本机任何 App 都能读写甚至删除数据。建议在 `query/insert/update/delete` 里加
   `Binder.getCallingUid()` 白名单（shell uid `2000` + 自己的 uid + 显式允许的包）
2. **`/pens/<id>` 语义不清**：文档没写是 `id` 还是 `_id`，建议明确用字符串 `id`
3. **插入返回值不明**：`content insert` 是否回显新记录 URI、失败时退出码是否非 0，请在文档里写死
4. **release 包请关掉 `debuggable`**：debuggable 意味着任何有 adb 权限的人都能读 App 私有目录（含照片）。调试期可以留，正式版务必去掉

---

## 7. 验收标准（我这边装好后会逐条跑）

| # | 用例 | 预期 |
| --- | --- | --- |
| 1 | `curl http://127.0.0.1:18766/health` | 200，`service=mypens` |
| 2 | `GET /meta` | `count` 与实际记录数一致 |
| 3 | `GET /pens?status=已落灰` | 只返回该状态的记录 |
| 4 | `GET /pens/{id}` 不存在的 id | 404 + `NOT_FOUND` |
| 5 | `POST /pens` 一条测试记录 | 200，返回新 id；App 列表里能看到 |
| 6 | `PATCH /pens/{id}` 改 `status` | 200，列表与文件同步更新 |
| 7 | `DELETE /pens/{id}` | 200，记录从列表消失，`pens.json` 中变墓碑 |
| 8 | `POST /pens/bulk` 5 条 | 200，5 条都出现，且**只触发一次同步** |
| 9 | `GET /photos/{name}` | 200，返回可解码的 JPEG |
| 10 | 并发：UI 编辑同时 HTTP 写入 | 无数据丢失，`version` 单调递增 |
| 11 | 无 token / 错误 token（若启用） | 分别放行 / 401 |
| 12 | 停掉 App 后请求 | 连接被拒（符合预期，不做常驻服务） |

测试记录我会用 `brand="测试-可删"` 打标，验完立即软删，不污染真实数据。

---

## 8. 交付清单

1. 新 APK（版本号请 +1）
2. 一页变更说明：端口、token 开关、端点清单、字段枚举、是否有 `priceCents`
3. 若改了数据文件结构（如 `priceCents`），请说明旧数据迁移方式

---

## 9. 待确认问题（请回复）

1. 端口 18766 可用吗？需要 App 内可改吗？
2. token 鉴权要不要做？（我建议做，成本很低）
3. `priceCents` 这次一起加吗？
4. 你们当前的 HTTP 层是自写 `ServerSocket` 还是已有库（如 Ktor/NanoHTTPD）？我按你们的习惯给例子
5. 同步服务地址从哪读（`shared_prefs/sync.xml`？）——`/meta` 里要回显，我需要确认读取位置

---

*本文档由手机端 Agent 生成，可整份转交开发。有任何字段疑问，直接在本文档上批注回传即可。*
