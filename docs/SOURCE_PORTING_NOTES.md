# 源码移植笔记（MIR2 + HTML5）

本文仅记录已读取源码可证实的结构与约束。参考项目均为 MIR2；不包含 MIR3。

## 1. HTML5 项目的本地一体化价值

参考仓库：<https://github.com/jootm2/jootm2>

关键文件：

- `src/main/java/com/jootm2/server/Main.java`
- `src/main/java/com/jootm2/server/net/NettyServer.java`
- `src/main/java/com/jootm2/server/service/GameService.java`
- `src/main/java/com/jootm2/server/db/Database.java`
- `src/main/java/com/jootm2/server/net/ws/WebSocketFrameHandler.java`

已核对的启动链：

1. 读取服务端配置并定位项目目录。
2. 初始化 SQLite 数据库、导入模板数据。
3. 创建 GameService / GameWorld。
4. 生成资源索引。
5. 启动 Netty 网络入口。
6. 启动固定周期的游戏 Tick 和玩家定时存档。
7. 关闭时保存玩家、停止调度器与网络服务并关闭数据库。

Netty handler 只负责接收 WebSocket 文本帧并交给 GameService；游戏状态变更集中在服务层，并通过世界锁串行化。这是本 Android 版本借鉴的关键：生命周期集中管理、网络适配层与游戏规则层分离、SQLite 持久化。

HTML5 项目的 WebSocket JSON 协议不是 Delphi 原版二进制协议。本项目当前使用 TCP 回环上的换行 JSON 作为最小连通性协议，也不是原版协议；后续会按功能逐步映射原版命令和数据结构，不能宣称两种协议天然兼容。

## 2. MIR2 客户端源码映射

参考仓库：<https://github.com/lzxsz/MIR2>

客户端目录：`GameOfMir/Client/`

重点文件：

- `mir2.dpr`：初始化主窗体与场景对象，调用 `InitObj()` 后进入消息循环。
- `Grobal2.pas`：方向编号、命令编号、地图与角色基础常量。
- `ClMain.pas`：登录、选角、运行服连接、消息分发与移动指令。
- `Actor.pas`：人物/怪物动作表与动作帧节拍。
- `MapUnit.pas`：地图头、瓦片结构、地图块读取与移动格数据。
- `WIL.pas`、`wmUtil.pas`：WIL 图片库、IDX 偏移表、调色板和图像元数据。
- `PlayScn.pas`：地图表面、对象表面、雾效与灯光缓冲等场景绘制数据。

### 方向与地图单位

`Grobal2.pas` 中方向编号：

| 编号 | 方向 |
|---:|---|
| 0 | 上 |
| 1 | 右上 |
| 2 | 右 |
| 3 | 右下 |
| 4 | 下 |
| 5 | 左下 |
| 6 | 左 |
| 7 | 左上 |

源码常量包括：

- `LOGICALMAPUNIT = 40`
- `UNITX = 48`
- `UNITY = 32`
- `HALFX = 24`
- `HALFY = 16`

### 动作帧节拍

`Actor.pas` 的人物动作表 `HA`：

| 动作 | 起始帧 | 帧数 | skip | 帧间隔 | usetick |
|---|---:|---:|---:|---:|---:|
| 站立 | 0 | 4 | 4 | 200 ms | 0 |
| 行走 | 64 | 6 | 2 | 90 ms | 2 |
| 跑步 | 128 | 6 | 2 | 120 ms | 3 |

Android 动画系统必须保留动作各自的帧范围、跳帧和移动节拍。跑步不是把行走动画简单加速。

`PlayScn.pas` 使用独立的地图表面和对象表面：先绘制可见地图，再按地图行组织地面物品/实体等对象，随后绘制主角、目标、魔法效果、掉落物文字，并在末段合成雾效/灯光与最终场景。Android 渲染器要保留地图与对象分层及按 Y 深度排序，不能把所有对象简单按创建顺序叠画。

### .map 文件

`MapUnit.pas` 定义：

- 文件头 `TMapHeader` 为 packed record，52 字节：宽、高、16 字符短字符串标题、日期和保留字段。
- `TMapInfo` 每格 12 字节：三个 Word 图层索引（背景/中层/前景）和六个 Byte（门索引、门偏移、动画帧、动画节拍、区域、灯光）。
- 文件数据按列组织。读取坐标 (x,y) 的瓦片偏移为：

```
52 + x * mapHeight * 12 + y * 12
```

不能误按普通 row-major 的 `y * width + x` 读取。

地图逻辑单位 40 与画面瓦片尺寸 48×32 是两套不同概念；相机和渲染坐标换算必须分开处理。

阻挡位也已对照原版客户端与服务端核实：

- `MapUnit.pas` 的 `TMap.CanMove` 检查 `wBkImg` 与 `wFrImg` 的 `0x8000` 最高位，并检查门标志/门偏移。
- `M2Server/Envir.pas` 建立服务端地图格时，`wBkImg & 0x8000` 设置普通阻挡，`wFrImg & 0x8000` 设置高墙标记；`btDoorIndex & 0x80` 表示门，低 7 位是门号。
- jootm2 的 `MapFileReader.java` 还把 `wMidImg & 0x8000` 计为普通阻挡。这与本次读取到的 Delphi `Envir.pas` 处理不同。Android 移植不能不加验证地照搬这一处差异；应以用户的十周年客户端版本及对应原版服务端语义为准，并用真实地图格抽样测试。

### WIL / IDX 图片库

`wmUtil.pas` 定义 WIL 头和图片元数据：

- WIL 头包含标题、图片数、颜色数、调色板大小和版本标志。
- IDX 头包含标题、索引数和版本标志，后面是每张图片的 32 位文件偏移。
- 图片元数据含宽、高、绘制偏移 px/py；像素数据使用 8-bit 调色板索引。
- `WIL.pas` 根据版本标志决定元数据读取长度；图像数据读取路径还涉及 8-bit 行对齐和自底向上的行拷贝。

因此 Android 解码器必须同时验证 WIL/IDX 版本、偏移边界、宽高、调色板和行跨度。禁止只按文件扩展名猜测格式，也不能直接把原始字节当 RGBA 位图。

### 原版移动规则

`ClMain.pas` 的移动逻辑不是每帧直接修改角色坐标：

1. 根据目标方向计算下一格。
2. 检查 `PlayScene.CanWalk` / `CanRun`。
3. 检查人物碰撞和门状态。
4. 必要时尝试相邻方向修正。
5. 通过 `CM_WALK` / `CM_RUN` 发送移动指令；无法移动时发送 `CM_TURN` 或停止。

因此 Android 摇杆应持续输出方向与走/跑状态，由客户端按原版节拍生成移动请求，服务端再用地图阻挡数据做最终校验。

## 3. Android 当前原型边界

原始素材仓库只读检查发现：多个 `Data/*.wil` 在 GitHub 中是 Git LFS 指针文本（例如 Hum.wil 指向约 52 MB 的真实对象），不是实际 WIL 文件；同一目录的 WIX 索引文件和 Map/*.map 则可见为普通文件。手机本地资源必须确认已取得 LFS 对象本体。Android 的资源扫描器因此会检查小型 WIL/WIX 文件头，识别 Git LFS 指针，避免把 100 多字节的指针误当作图片库。

当前代码已经做到：

- 一个 APK 管理客户端 Activity、本地服务端 Service 和 SQLite。
- 客户端通过 TCP Socket 连接 `127.0.0.1:17666`。
- 服务端按行读取 JSON 请求，支持 ping、账号注册/登录、角色创建/列表/选择。
- 当前 `move` 已通过原版 MAP 的 BkImg/FrImg 阻挡位与关闭门状态做目标格校验；尚未实现原版走/跑节拍、碰撞角色、门动画和路径规划。

尚未实现：

- 读取 `/storage/emulated/0/mir2/` 下真实 WIL/IDX/MAP 资源。
- WIL/IDX 完整解码、调色板透明色和缓存。
- MAP 解析、阻挡格、门状态与地图切片。
- 等距地图分层、可见区域裁剪、相机边界夹紧。
- 角色/怪物/NPC sprite、原版动作表和连续帧动画。
- 摇杆、走跑切换、服务端移动校验与坐标同步。
- 前台服务生命周期、异常恢复和断线重连的正式策略。

后续开发不得把“Socket ping 成功”“角色记录写入数据库”或“APK 编译成功”当成地图/移动验收通过。


## 十周年客户端实际 WIX 样本核对（Hum.WIX）

已从只读原始资源仓库读取到 `Data/Hum.WIX` 的完整二进制内容（58,611 字节），而对应的 `Data/Hum.wil` 在 Git 中是 LFS 指针，指向 52,464,856 字节的真实对象，不能把 133 字节指针当成图像库。

`Hum.WIX` 开头的实际字节包含 ASCII 标识 `#INDX v1.0-WEMADE Entertainment inc.`；紧随标识后的字节布局与部分网络文章描述的固定偏移/计数字段不能直接互相印证。文章中旧版样本的偏移说明可作为线索，但不能直接套到十周年资源。必须先取得对应 WIL 本体头部，核实 WIL 图像总数、WIX 索引条目数、偏移起点及空图标记，再写解码器。当前没有提交任何猜测式 WIL/WIX 解码实现。

## Android 虚拟摇杆输入

选角后启用透明触摸输入区域，不绘制摇杆贴图或自制控件美术。手指相对按下点的向量映射到原版 0–7 八方向编号，越过死区后持续发送本地 TCP 移动指令，松手立即停止。当前先按单格步进接通服务端地图校验；不擅自定义走/跑节拍，待按 Delphi 计时器和移动处理流程核准后再加入。CI 不生成或推送合成 MAP；地图/碰撞验收必须使用用户十周年客户端的官方 Map/0.map。
