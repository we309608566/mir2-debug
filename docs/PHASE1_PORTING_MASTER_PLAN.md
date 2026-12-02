# 第一阶段移植总方案：原版登录链路至比奇主城

> 状态：架构基线 / 待实施。本文记录已读取的 jootm2、Android 原型和 MIR2 移植笔记；不代表功能已经完成。
> 目标：使用用户手机 `/storage/emulated/0/mir2/` 中的十周年原版资源，按经典私服登录流程进入比奇主城并完成可控移动。

## 0. 不可变约束

1. 启动先检查并申请 Android `MANAGE_EXTERNAL_STORAGE`；未授权不得读取资源或进入客户端场景。
2. 唯一资源根目录为 `/storage/emulated/0/mir2/`。不改写、不删除、不覆盖用户资源；不制作替代游戏素材。
3. 玩家可见界面使用原版资源与原版交互语义。诊断日志、资源检查、服务端测试只作为开发/故障诊断能力，不作为玩家入口。
4. 第一阶段流程不得跳步：选区 → 登录/注册 → 登录成功后的石门开启动画 → 选角/建角 → 公告板 → 加载 → 比奇主城 → 八方向移动/走跑。
5. 只有真实十周年资源设备测试才能通过画面验收。CI 无真实资源时只能验证编译、安装、启动和不依赖素材的协议测试。
6. 不把 jootm2 1.80 风格实现、Delphi 旧版本源码或用户十周年客户端之间的资源编号/协议差异当作天然兼容。

## 1. 已核实的参考工程事实

### 1.1 jootm2

仓库：`jootm2/jootm2`。README 标明其目标为热血传奇 1.80 风格；服务端 Java 11 + Netty + SQLite，单端口 HTTP/REST/WebSocket/资源服务；前端原生 ES Modules、Canvas 2D 等距渲染和 DOM GUI。项目不分发客户端 WIL/WIX/MAP/WAV 资源。

启动链（`src/main/java/com/jootm2/server/Main.java`）：
1. 读取 `config/server.properties` 并定位 web/resources/gamedata/db 路径。
2. 初始化 SQLite、导入模板数据。
3. 创建 `GameService`（内部创建 GameWorld）。
4. 生成资源索引。
5. 启动 Netty HTTP/WebSocket 服务。
6. 独立 scheduler 运行游戏 tick（配置默认 100ms）和周期存档（默认 30s）。
7. 关闭时保存玩家、停止 scheduler、关闭 Netty 与数据库。

通信链：
- `NettyServer` 在 `/ws` 接入 WebSocket。
- `WebSocketFrameHandler` 维护 PlayerSession，并把文本帧交给 `GameService.onMessage`。
- `GameService` 在 world lock 下分发 JSON `type`，处理账号、角色、进图、移动、战斗等业务。
- `PlayerSession` 是业务层与网络连接之间的抽象边界。

前端链：
- `frontend/main.mjs`：先 `loadResources()`，再连接 `/ws`，创建 SceneManager，进入 LoginScene，启动独立 Loop。
- `Connection.mjs`：JSON `{type,...payload}` 发送与按 type 分发。
- `LoginScene.mjs`：登录/注册/改密表单；登录成功直接切 SelectCharScene；注册成功自动尝试登录。
- `SelectCharScene.mjs`：角色列表、两个角色槽、创建/删除/选择、发 enterGame。
- `NoticeScene.mjs`：公告确认后发送 noticeOk。
- `PlayScene.mjs`：地图、实体、输入、游戏 UI 和游戏循环。
- `gfx/wil.mjs` + `scheduler.mjs`：WIL/WIX 懒加载、Range 请求、纹理缓存和并发调度。

已发现的流程缺口：
- 当前 jootm2 前端入口从 LoginScene 开始，未发现独立的选区场景。
- LoginScene 登录成功直接进入 SelectCharScene；源码中没有已核实的登录后石门开门场景。
- 注册界面收集扩展字段，但 GameService.register 当前只校验并持久化 username/password；扩展资料未落库。
- NoticeScene 是已有的独立公告阶段；选角 enterGame 与 noticeOk 分两步。
因此 jootm2 是重要的整体架构和业务参考，不是完整满足用户目标的现成流程。

### 1.2 Android 原型当前状态

仓库：`we309608566/mir2-debug`，基线提交 `a839b0bdbbbf224e5569a881283f02b9925a0e6c`。

已具备：
- Android 启动检查 `MANAGE_EXTERNAL_STORAGE`，授权后回检。
- 固定资源根目录 `/storage/emulated/0/mir2`。
- 独立 Android Service 内的本地 TCP ServerSocket（127.0.0.1:17666）。
- TCP 换行 JSON 请求、SQLite 账号/角色记录。
- MAP 52-byte header / 12-byte column-major cell 读取及基础阻挡检查。
- WIL/WIX 惰性解码原型、MapRendererView、触摸方向输入原型。

当前关键问题：
- MainActivity 玩家入口仍是调试表单，不能作为正式入口。
- 当前协议为 TCP `{action,data}` request/response，与 jootm2 的 WebSocket `{type,...}` 双向事件协议不兼容。
- Android 服务端只有 ping、账号、角色和简单移动校验，不具备 jootm2 GameWorld/GameService 的完整业务。
- 目前 CI smoke 已证明本地 socket 基本通信，但没有真实手机资源，不能证明地图/人物画面与移动。
- 现有权限入口虽已自动跳转，但授权后仍进入调试 UI；必须改为资源检查和客户端场景启动。

## 2. 架构决策：先保留业务语义，重新设计 Android 运行时

### 2.1 目标分层

```
Android Application
├── Bootstrap / PermissionGate
│   └── MANAGE_EXTERNAL_STORAGE → fixed mir2 root validation
├── Client Runtime
│   ├── Scene State Machine
│   │   ├── ServerSelectScene (补充)
│   │   ├── LoginScene / RegisterScene
│   │   ├── GateOpeningScene (补充)
│   │   ├── CharacterSelectScene / CreateCharacterScene
│   │   ├── NoticeScene
│   │   ├── LoadingScene
│   │   └── MainCityScene
│   ├── Original Resource Catalog + WIL/WIX/MAP decoders
│   ├── Render pipeline / camera / depth ordering
│   ├── Input state (touch joystick, tap-to-move, walk/run)
│   └── Client prediction + server reconciliation
├── Embedded Game Server
│   ├── Transport adapter
│   ├── Account / Character services
│   ├── GameWorld / Map / Actor / Movement
│   ├── Tick scheduler
│   └── SQLite persistence
└── Diagnostics (developer-only, never player entry)
```

### 2.2 语言与运行时

- Android 客户端：Kotlin/Java + Android SDK。保留现有 Java MAP/WIL 原型可复用的部分，但先用真实十周年 WIL/WIX 样本完成格式验证。
- 游戏业务核心：优先以纯 Java 模块实现，避免把 Android Activity、View、Bitmap、Socket 类型渗入游戏规则层。
- Android 渲染：先测量当前硬件加速 Canvas 基线；构建 immutable visible draw list、纹理缓存和深度排序后，再用真实设备帧时间/内存数据决定是否升级 GLES 3.0。不能未经测量就把“OpenGL”当成性能保证。
- 服务端：保留单独 GameWorld 与 tick 线程、持久化和 session 语义。Netty 是 jootm2 的实现选择，不等于必须把整个 Netty HTTP 静态服务器照搬进 APK。
- 本地通信：先抽象 Transport/MessageCodec，明确协议版本和消息映射；再比较 Android 本地 loopback WebSocket 与当前 TCP 的实现成本。玩家流程、客户端和服务器统一使用业务消息定义，禁止两套不兼容协议长期并存。
- 数据库：保留 SQLite，但账号密码必须使用安全密码哈希；不可沿用明文密码或简单测试认证。
- 资源 I/O、WIL 解码、网络、游戏模拟和绘制分离线程；绘制回调不得读磁盘、解码图片或等待网络。

### 2.3 资源与渲染

- 启动扫描固定 `mir2` 根目录，区分真正 WIL 本体与 Git LFS pointer 文本，核对 WIL/WIX 配对、索引数量和文件长度。
- 资源清单按实际十周年目录生成；资源文件名/索引/图像尺寸/偏移/透明色必须从实物和原版源码验证，不从 jootm2 的 1.80 资源编号推断。
- 地图绘制顺序遵循已核实的原版规则：地面层 → 地图对象层 → 按 Y 深度穿插角色/对象 → 前景遮挡 → 特效/界面。
- 只解码视口及方向预取范围；使用全局内存预算和 LRU，CPU 解码缓存与 GPU 纹理缓存分离。
- 动画由固定模拟时钟推进，不依赖屏幕刷新率。人物动作表、方向块和帧间隔需用十周年实际角色库验证。

## 3. 统一业务消息与场景门禁

先建立版本化消息目录，再实现传输。下列是目标业务事件，不表示当前 Android 已实现：

| 阶段 | 客户端 → 服务端 | 服务端 → 客户端 | 场景动作 |
|---|---|---|---|
| 连接/选区 | hello, listServers | helloResult, serverList | ServerSelectScene |
| 登录 | login | loginResult | 成功后 GateOpeningScene |
| 注册 | register | registerResult | 注册成功后按原版规则返回登录/自动登录（以确认的协议为准） |
| 角色 | listCharacters, createCharacter, deleteCharacter, selectCharacter | characterList, createCharacterResult, deleteCharacterResult | CharacterSelect/CreateCharacter |
| 进入游戏 | enterGame | notice | NoticeScene |
| 公告确认 | noticeOk | enterGame / mapSnapshot | LoadingScene → MainCityScene |
| 移动 | move(direction, run, sequence) | moveResult / move / correction | 输入持续态、服务端权威校验 |

约束：
- 每个场景只允许接受其状态下合法的消息；过早的 enterGame、move 等必须拒绝。
- 登录成功不等于已进入游戏；选角成功不等于已加载地图；noticeOk 后仍需加载地图与实体快照。
- 石门动画是登录成功后的独立场景/状态，必须有真实原版帧素材与帧序列证据。
- 选区服务器配置应来自明确的本地私服配置或可编辑配置；不能凭空显示“满/新/注册”状态。
- 第一阶段先跑通单机内嵌服务端的完整链路，但消息与 session 抽象要能扩展到 LAN/远程私服，不把客户端写死为仅本机账号。

## 4. 具体实施阶段与验收门槛

### P0 — 架构基线与协议差距（当前）
- 完成 jootm2 Main/Netty/WebSocketFrameHandler/GameService、前端 main/Connection/Login/SelectChar/Notice、WIL loader/scheduler 的代码映射。
- 对照 Android MainActivity/LocalGameServerService/LocalGameClient/MapGrid/WilLibrary，列出复用、替换和缺失。
- 交付：本文件；不修改用户资源，不宣称完成游戏功能。

### P1 — 运行时与协议骨架
- 建立 SceneController、SceneId、场景生命周期和消息门禁。
- 建立统一 GameMessage/Transport 接口，保留旧 TCP 实现作为临时适配器，新增兼容 jootm2 JSON 事件语义的适配测试。
- 将服务端账号/角色/世界逻辑从 Android Service 生命周期代码中分离。
- 验收：自动化测试覆盖连接、注册、登录、角色列表、建角、选角、公告、进图状态转移；非法顺序被拒绝。

### P2 — 原版登录链路与资源定位
- 资源扫描自动识别登录、选区、角色选择、建角、石门、公告相关资源候选。
- 从十周年 WIL/WIX 真实图像样本验证图像解码、偏移、透明色、调色板和缩放。
- 依原版素材构建选区、登录、注册、开门、选角、建角、公告场景。
- 验收：逐屏真实设备截图对照用户提供的四张参考图；点击和键盘输入正确；无自制替代素材。

### P3 — 主城与移动
- 验证比奇 MAP、地砖、对象库、角色身体/头发/武器资源。
- 完成视口裁剪、Y 深度排序、遮挡、相机夹紧、固定模拟步长。
- 摇杆是连续输入状态；走/跑由原版移动节拍和动作帧表驱动；服务端校验阻挡和角色占位，客户端进行预测与纠正。
- 验收：真实设备连续八方向移动、墙体阻挡、门状态、走跑动画、松手停止、相机跟随；记录帧时间、内存、解码耗时。

### P4 — 回归与交付
- CI 编译、单元测试、模拟器启动和协议流程测试。
- 有真实十周年资源的设备执行端到端视觉/移动验收；保存原始截图、logcat、性能数据。
- APK 只有在构建、安装、启动和对应验收项均有证据后交付；未验证项明确标记。

## 5. 当前明确不做的错误路线

- 不继续把调试表单作为玩家首页。
- 不将 jootm2 的 Canvas/DOM 页面直接嵌进 WebView 作为最终 Android 客户端。
- 不把 jootm2 的 1.80 资源索引/协议假定为十周年兼容。
- 不逐个照搬 PC DirectDraw/消息泵/同步磁盘读取。
- 不在没有十周年素材证据时编造石门帧、登录背景、按钮图号或服务器状态。
- 不把 ping 成功、APK build success、虚拟地图或无资源模拟器截图当成第一阶段验收通过。

## 6. 下一步具体代码工作

1. 先实现独立 `SceneController` 与启动权限/资源检查门禁，确保 Activity 只负责生命周期与系统授权。
2. 将当前 MainActivity 中的诊断表单、资源扫描按钮和日志面板移入开发诊断入口；正式入口在资源检查通过后启动场景控制器。
3. 为 Transport 抽象旧 TCP 请求/响应与 jootm2 WebSocket 事件消息，先写协议契约测试，再决定是否更换底层传输。
4. 不立即复制 jootm2 的整个 GameService（约 130KB 单体类）；先按 Account/Character/World/Movement 服务拆边界，迁移时保持行为可测。
5. 先把资源扫描结果和真实 WIL/WIX 样本验清楚，再接入登录/选区素材，避免盲目硬编码图片编号。
