# MIR2 大型源码专项研究记录

- 研究源：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 目标：对大文件采用函数索引、功能分组和跨模块阅读，不将整文件下载/索引误算为已阅读。

## 大型源码清单（按源码树字节数）

| 文件 | 字节数 | 行数 | 优先级/理由 |
|---|---:|---:|---|
| `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` | 233,623 | 待逐段核验 | 旧 DirectX 图形封装，移植时需辨别底层 API 与游戏语义 |
| `LegendOfMir2_Client/GameProcess/Actor.cpp` | 178,879 | 6,163 | 最高：角色、移动、动作帧、绘制、特效、主角输入 |
| `LegendOfMir2_Client/GameProcess/GameProc.cpp` | 129,251 | 4,208 | 最高：游戏主循环、场景渲染、输入、服务端消息分发 |
| `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` | 100,395 | 3,211 | 高：服务端玩家行为、战斗/物品、向客户端广播动作包 |
| `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` | 83,514 | 3,344 | 高：服务端角色基类、寻路/移动/攻击/魔法/可见对象 |
| `LegendOfMir2_Client/GameProcess/Particle.cpp` | 58,001 | 1,912 | 中高：天气、粒子、雷电/爆炸等特效 |
| `LegendOfMir2_Client/GameProcess/Interface.cpp` | 53,843 | 1,960 | 高：UI窗口栈、焦点、鼠标命中和事件分发 |

## Actor.cpp 本轮分段阅读

已读范围：1-964、1736-2146、2545-2683、2899-3183、3478-3696、4117-4390。

**状态：部分阅读，尚不计入完整阅读或理解率。**

已形成的可核验理解：
1. `CActor::Create` 按角色性别/类型选择图像组；用动作首帧、外观编号、方向和每方向帧数计算动作帧区间，并设置帧延迟。
2. `SetMotionFrame` 负责切换动作/方向对应帧区间，重置当前帧和延迟；怪物与NPC存在特殊方向映射。
3. `SetMoving` 按八方向将逻辑瓦片移动转换为逐帧像素偏移；斜向同时改变X/Y，移动速度参与偏移。
4. 普通Actor的移动更新在动作接近末帧时调用 `SetMoved` 提交逻辑位置；动画完成后清理偏移并回到站立状态。
5. `DrawActor` 将世界瓦片位置映射到视口像素坐标，叠加视口滚动偏移和逐帧偏移；通过WIL帧元数据取得锚点、尺寸、阴影参数，再绘制阴影、主体、颜色/透明效果和特效。
6. `CHero::UpdateMove` 覆盖步行、跑步、骑马移动、冲刺和击退等动作；移动完成后依据骑马/战斗状态切回对应站立动作。
7. 服务端动作包（如 WALK/RUN/TURN/RUSH/BACKSTEP/DEATH）更新主角动作帧、方向、外观/状态，并驱动移动插值。
8. `CMyHero::UpdatePacketState` 在可接受状态下从队列取包，优先处理死亡包；普通动作包有队列积压加速逻辑。主角移动/击退还会触发地图滚动。
9. 主角点击输入根据鼠标屏幕坐标换算目标瓦片，查询地图可通行性，决定走/跑/攻击/转向；这为 Android 摇杆移植提供了输入到逻辑方向的边界，但还需完整核验SetMotionState与服务端权威位置更新。

## 下一批单独研究顺序

1. `GameProc.cpp`：先读 Init/Load/RenderScene/RenderObject/窗口输入/ProcessPacket。
2. `ObjectEngine.cpp`：读移动、碰撞/可达位置、攻击和可见对象。
3. `ObjectPlayer.cpp`：读玩家动作请求、服务端处理和广播消息，逐条对照客户端包处理函数。
4. `Interface.cpp`：读窗口列表、焦点、命中测试和鼠标事件。
5. `WHDXGraphic.cpp`：先分离纯 DirectX 设备/表面封装与上层图像合成规则，不把底层 API 当作必须照搬的逻辑。

## 统计纪律

- 函数索引或脚本扫描不算源码阅读。
- 分段已读但有缺口的文件只记为 partial。
- 完整阅读需要覆盖全部有效源码行；理解需要解释职责、状态变化、输入输出及关键依赖。
- Android 可执行度必须由实现和真实运行验证支撑。


## Actor.cpp 专项阶段性结论（2026-12-09）

- 文件：`LegendOfMir2_Client/GameProcess/Actor.cpp`
- 固定源文件 SHA：`c48e1469fca7c528b8d6a12bd1f35d32610c01d8`
- 行数：6,163
- **完整阅读：已完成，1–6,163 行覆盖核验无缺口。**
- **理解状态：部分理解，暂不标记为完全理解。** 原因是需要与 `Actor.h`、`MapHandler.cpp`、`GameProc.cpp`、协议定义及服务端移动处理交叉验证。

### 已读懂的主要职责与链路

1. **资源与动作帧**：角色外观、性别/类型、动作、方向共同决定WIL图像组和帧区间；帧元数据提供锚点、尺寸和阴影参数。
2. **角色移动**：逻辑位置是地图瓦片坐标，动画过程另有像素偏移；移动帧推进时更新插值，在指定帧调用 `SetMoved` 提交逻辑位置，结束时清除移动偏移。
3. **玩家输入**：屏幕位置换算成目标瓦片，计算八方向并检查地图通行性；普通步行通常逐格，右键跑步会检查连续可走的2格（骑马3格），再生成走/跑/转向动作请求。
4. **客户端/服务端同步**：`SetMotionState` 发送 `CM_WALK`、`CM_RUN`、`CM_TRUN` 等请求；服务端回传的动作包进入角色队列，由 `UpdatePacketState` 在允许的动作状态下消费。
5. **视口跟随**：主角移动时调用地图滚动，移动结束时校准主角与视口中心位置并重建地图缓冲。
6. **绘制合成**：角色主体、头发、武器、坐骑按帧元数据分别取帧，武器绘制前后顺序由动作帧的武器层级表决定；随后处理阴影、透明/颜色效果、魔法特效和光照。
7. **其他角色**：普通Actor、NPC、主角分别有不同的消息队列消费与动作更新规则；NPC主要响应转向、受击和状态信息。

### 仍需交叉核验

- `Actor.h` 中动作常量、状态字段、锁与移动参数的完整定义。
- `MapHandler::SetMoved`、`ScrollMap`、`SetMovedTileBuffer` 对瓦片坐标、像素偏移和地图缓存的精确提交时序。
- `GameProc.cpp` 如何接收/分发服务端消息并更新Actor队列。
- 服务端 `ObjectEngine.cpp` / `ObjectPlayer.cpp` 对移动目标、碰撞、跑步距离和广播动作包的权威规则。
- Android摇杆应替换输入采样层，而不是绕过 `SetMotionState`、地图通行性和服务端权威同步。

### 结论

`Actor.cpp` 已从“分段未完成”推进到“完整阅读、理解待交叉验证”。这不代表角色系统已完全理解，也不代表Android移动已经实现或验收。


## GameProc.cpp 专项阅读启动（2026-12-09）

- 文件：`LegendOfMir2_Client/GameProcess/GameProc.cpp`
- 固定源文件 SHA：`08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`
- 行数：4,208
- **当前状态：部分阅读。** 已读区间1–2,400及3,901–4,208；中间区间仍未覆盖，不计完整阅读。

### 首轮已确认的结构

1. `Init/Load/DeleteProc`管理游戏过程对象生命周期：初始化图像、界面、主角、地图、光照、天气粒子；Load阶段加载图像/接口、连接服务器、初始化地图图像并启动临时定时消息处理。
2. `RenderScene`是游戏帧驱动入口：按循环耗时生成移动节拍，更新主角动作，绘制地图缓存，更新Actor映射与自动目标，再绘制地图对象、角色、魔法、天气、光照、血条、名字和UI。
3. `CheckMappedData`把视口内Actor、地面魔法和掉落物按地图瓦片放入`MEMMAPPEDID`二维表，并执行角色动画更新与鼠标命中目标识别。
4. `RenderObject`按瓦片遍历地图，先处理48×32短对象，再处理大尺寸对象；随后按瓦片插入地面物品、主角、其他角色和地面魔法，构成场景遮挡顺序。
5. 鼠标点击先交给UI命中测试；若UI未消费，则处理丢弃/拾取物品、NPC交互、目标Actor攻击或主角移动。键盘事件再转发给UI和主角。
6. `ProcessPacket`将主角消息与其他Actor消息分流：主角换图/死亡等走特殊队列；其他角色根据首包中的Feature创建Hero/NPC/Monster对象，再把动作包放入对应Actor队列。
7. `OnSvrMsgLogon`创建本地主角、绑定地图、播放入场魔法并查询背包；`OnSvrMsgNewMap`加载新地图、设置视口/昼夜光照并开放渲染。

### 后续必须补齐

- 2,401–3,900：网格调试绘制、消息包解析、完整消息ID分派及默认包队列处理。
- 交叉核对`Actor.cpp`的Actor消息队列、`MapHandler.cpp`地图缓冲与`Protocol.h`消息结构。
- 继续梳理场景遮挡顺序、长对象与角色重叠、鼠标命中目标和输入事件的完整路径。


## GameProc.cpp 专项阶段性结论（2026-12-09，第二阶段）

- 固定源文件 SHA：`08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`
- 行数：4,208
- **完整阅读：已完成，1–4,208行分段覆盖，无缺口。**
- **理解状态：部分理解，暂不计完全理解。**

### 本阶段补齐的功能

1. `CommandAnalyze`处理调试命令：切换Cell/Tile/Obj1/Obj2/阻挡点网格、FPS、天气/状态显示和角色动作延迟。
2. `RenderMapTileGrid`将地图数据层可视化：Cell格、2×2 Tile索引、Obj1/Obj2文件索引与帧号、不可行走格及未打开的门；屏幕位置由视口起始瓦片与像素滚动偏移换算。
3. `DefMainWndProc`是Win32消息入口，将鼠标/键盘/定时器/窗口移动/Socket事件分派到对应处理函数；Android需要替换平台事件入口，但保留其语义路由。
4. `OnMessageReceive`处理Socket收到的文本帧：以`!`切出消息，以`#`识别后续帧，并处理`*`确认字符；随后调用消息解码分派。
5. `OnProcPacketNotEncode`处理未编码控制消息：GOOD解除移动锁，FAIL恢复旧位置，其他短码切换角色能力状态。
6. `OnSocketMessageRecieve`先解出默认消息头，再按消息ID处理角色能力/经验/技能、背包与装备、地面物品、地面持续魔法、天气昼夜、聊天/NPC/商店、金币负重、骑马、门状态、HP/MP和角色名称等；不在即时处理分支中的动作消息进入待处理队列。
7. `ProcessDefaultPacket`负责DISAPPEAR/CLEAROBJECT：先清空对应Actor动作队列，再按Hero/NPC/Monster类型移除对象；`ProcessPacket`则将本地主角包与其他Actor包分流，主角死亡包优先处理，换图包更新逻辑坐标、视口并加载新地图。

### 对复刻架构的意义

- 应将“传输帧拆分/协议解码”“服务器消息语义处理”“Actor动作队列”“UI/地图状态更新”分层，不应把原版一个巨型switch直接照搬到Android。
- Android摇杆产生的方向输入不能直接改主角坐标；应经移动意图层进入原版等价的移动请求/地图约束/服务端确认路径。
- 场景可视化调试层值得保留：Cell、Tile、Obj1、Obj2、阻挡格、门状态的叠加开关有助于定位地图解析和碰撞错误。

### 尚待交叉核验

- `GameProc.h`队列、计时器和状态字段的生命周期。
- `Protocol.h`中消息头布局、消息ID和变长数据约束。
- `Actor.cpp/Actor.h`对动作包队列的消费顺序、锁与坐标提交时机。
- `MapHandler.cpp`的门状态、地图属性、视口缓冲和换图加载。
- 服务端实际发送路径，尤其是文本帧边界、控制短码和角色动作包的编码方式。

### 统计修正

本次完成后，GameProc.cpp从partial转为read；完整阅读计数增加1，理解计数不变。此前报告中的“中间区间未覆盖”已过期，以审计JSON最新记录为准。


## 2026-12-09 专项续读与跨文件核验（21:xx UTC）

### 最新已核验状态

| 文件 | 完整阅读 | 理解状态 | 源SHA |
|---|---:|---|---|
| `Actor.cpp` | 6,163/6,163 | 已完成跨文件理解 | `c48e1469fca7c528b8d6a12bd1f35d32610c01d8` |
| `Actor.h` | 482/482 | 已理解 | `2ba7996fa943e437e0fa07c488bc75744132ba48` |
| `GameProc.cpp` | 4,208/4,208 | 已完成跨文件理解 | `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7` |
| `ObjectEngine.cpp` | 3,344/3,344 | 完整阅读，理解待补 | `528852b610026b1a718c7427f510c9d2015885a8` |
| `ObjectPlayer.cpp` | 3,211/3,211 | 完整阅读，理解待补 | `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162` |

### 客户端主角移动：已由源码闭环确认

1. `CMyHero::SetMotionState`对步行/跑步先检查本地地图通行与门状态，保存旧瓦片坐标和方向，设置动作锁/输入锁，发送`CM_WALK`或`CM_RUN`，并立即启动本地移动动画和视口滚动。
2. 服务端`CUserInfo::ProcessUserMessage`从默认消息头中提取方向、目标坐标等字段，转成`CPlayerObject::AddProcess`队列项；`CPlayerObject::Operate`消费队列时，步行/跑步实际只按方向调用`WalkTo`/`RunTo`，不采信客户端给出的终点坐标。
3. 服务端`WalkTo`/`RunTo`经`CMirMap::CanMove`检查地图格与对象占位，再由`MoveToMovingObject`从旧格移除对象并加入目标格；成功回`+GOOD`，失败回`+FAIL`并附服务器tick。
4. 客户端`CGameProcess::OnProcPacketNotEncode`收到GOOD只解除动作锁；收到FAIL调用`SetOldPosition`恢复旧坐标/方向并清除锁。也就是说主角采用本地先行动画、服务端权威校验、失败回滚的预测式流程。
5. 服务端的`RM_WALK`/`RM_RUN`再由周边玩家的消息队列转成`SM_WALK`/`SM_RUN`广播给其他可见客户端；当前玩家自身通过GOOD/FAIL确认，不靠自己的广播包提交位置。
6. 普通走路提交1格；普通跑步检查2格，骑马跑步检查3格，客户端`m_bMoveSpeed`、`SetMoved`和视口滚动必须与服务端格数一致。动画像素插值、逻辑瓦片提交和地图缓存移动是三个独立步骤。

### 服务端移动与调度证据

- `ObjectEngine.cpp`全3344行完成阅读；`WalkXY`检查门事件/通行后更新地图占位、逻辑坐标并发出RM_WALK；`RunTo`逐格检查2/3格路径，随后一次提交终点格并发出RM_RUN。
- `ObjectEngine.h`核对了角色坐标、地图指针、普通/延迟消息队列、可见对象表和移动接口。
- `Handler_Map.cpp`已核对关键实现：`CanMove`先看地图可行走标志，再按对象类型/死亡/隐身/管理员状态判断占位；`MoveToMovingObject`通过RemoveObject与AddNewObject完成格子注册转移。
- `ObjectPlayer.cpp`全3211行完成阅读；`Operate`处理动作命令与业务消息，`Run`处理定时角色状态和延迟消息，`RM_WALK/RM_RUN`广播编码给其他玩家。
- `UserInfo.cpp`、`SockMsg_GateComm.cpp`、`GateInfo.cpp`、`ProcessUserHuman.cpp`、`ThreadFuncForComm.cpp`和`ObjectPlayer.h`已完整阅读并纳入审计：IOCP收包→Gate包校验→UserInfo解码/入队→玩家循环消费→Gate发送队列聚合发送。

### 对Android摇杆实现的直接约束

- 摇杆应持续产生方向/移动意图，但不能直接改`m_wPosX/m_wPosY`或地图占位。
- 客户端应有本地通行性预检查和门状态处理，随后走移动请求/预测动画路径；服务端仍负责最终碰撞与坐标权威提交。
- GOOD/FAIL必须与请求序列关联，防止连续摇杆请求时旧确认解除新动作锁或错误回滚；这是Android重构时需要比旧版更健壮的部分。
- 普通走/跑格数、动画位移速度、视口偏移、瓦片缓存更新必须使用同一套方向/距离定义。

### 当前仍未完成

- `ObjectEngine.cpp`与`ObjectPlayer.cpp`虽然完整阅读，但尚不把它们计为完全理解；仍需把其全部业务函数组与服务端地图/队列/线程模型逐一对照，避免仅凭移动主链就认定整文件全懂。
- `Particle.cpp`、`Interface.cpp`、`WHDXGraphic.cpp`仍未完成专项阅读。
- 本次源码理解不等于Android实现完成；独立复刻可执行度仍需以真实代码、构建和设备/模拟器运行证据计算。


## 2026-12-09 后续专项：Interface.cpp 与 Particle.cpp

### Interface.cpp

- 源文件：`LegendOfMir2_Client/GameProcess/Interface.cpp`
- SHA：`a176e4f964187bb27afb3b0aa2764fe7ef14643d`
- 阅读：1,960/1,960 行完整覆盖；并核对 `Interface.h` SHA `1c00bc87e95eabd803d3f944f8ba0273d1a5adcd`。
- 状态：**完整阅读、理解完成（CInterface调度层）**。

已核实的职责：
1. 创建/销毁HUD资源，加载 `gameinter.wil`、`interfacec2.wil`，构建背包、状态、商店、交易、行会、组队、聊天、NPC、任务、选项、坐骑等子窗口。
2. 负责16个主界面按钮、主HUD背景、HP/MP/EXP/负重条、等级、地图坐标、职业图标/攻击防御数值、聊天行、滚动条和快捷键提示。
3. `m_xWndOrderList`是活动窗口/Z顺序表；尾节点为最上层。绘制按列表顺序，命中测试从顶层往下，点击按消息框/滚动条/主按钮/子窗口的优先级消费。
4. 点击子窗口未被控件消费时，切换焦点、提升Z顺序并进入拖动准备；鼠标移动时移动顶层窗口，鼠标抬起结束拖动。
5. 鼠标移动、滚轮、双击、键盘和文本输入按当前窗口路由；共享拖拽物品由 `COMMONITEMSET` 在背包/状态窗口间传递并跟随鼠标显示。
6. 子窗口内部物品槽位、交易/行会业务仍由各自独立窗口源码实现，不把它们误算为本文件职责。

Android移植要保留窗口Z顺序、事件消费优先级、命中测试、拖动状态、共享拖拽物品和HUD绘制顺序；Win32输入与旧绘图调用需替换为触控与渲染抽象。

### Particle.cpp

- 源文件：`LegendOfMir2_Client/GameProcess/Particle.cpp`
- SHA：`304f17bb8fa30daeffa458fea38df812e1db92d8`
- 阅读：1,912/1,912 行完整覆盖；并核对 `Particle.h` SHA `d8639baab152380a6cccf0776254c36422781915`。
- 状态：**完整阅读、理解完成**。

已核实的系统：
- 基类 `CParticleSystem` 管理粒子数组、环境力/空气阻力、速度加速度积分、边界反弹；`CParticle`保存生命周期、位置、速度、质量、尺寸、颜色和动画帧状态。
- 派生效果包括雪、雨/雨滴、飞行发光粒子、爆炸、飞行尾迹、烟雾和网格闪电；各自有发射/重生规则、生命周期、尺寸/颜色曲线和纹理帧序列。
- GameProc在帧循环中按天气开关更新雪雨，并持续更新/绘制飞行尾迹和烟雾；闪电网格类在GameProc中的直接调用目前被注释，技能闪电另由CElecMagic绘制。
- 原版每种粒子效果的RenderSystem自行BeginScene、设置材质/混合状态、矩阵和纹理并提交四边形/索引网格；Android应复用粒子模拟语义，改为统一GPU批次和纹理管理，避免逐效果重复场景/状态切换。

### 本轮统计变化

- 完整阅读：37 → 39 个文件。
- 完全理解：28 → 30 个文件。
- 两项均已写入 `research/MIR2-reading-audit.json`；本报告记录专项结论。


## 2026-12-09 后续专项：WHDXGraphic.cpp 图形底层阶段记录

- 参考仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源文件：`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`
- 源文件 SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`
- 行数：6,295
- 本轮读取覆盖：1–6,295，分四段完整读取；后续又针对设备初始化、绘制路径、表面恢复和枚举代码做定点复读。
- **状态：完整阅读；图形设备与资源链路已形成阶段性理解；像素算法及全部调用关系尚未核验，不标记为完全理解。**

### 已从源码确认的图形职责

1. **显示模式与设备初始化**：窗口模式设置普通协作级别；全屏模式进入独占协作级别并设置显示模式。创建前后缓冲表面，并在窗口模式下将后缓冲内容复制到前缓冲。
2. **3D设备状态**：初始化路径包含视口、Z缓冲及纹理阶段/渲染状态设置。设备切换与销毁流程涉及纹理失效和纹理对象释放，随后需要重建相关图形资源。
3. **Present与表面恢复**：显示提交路径检测表面丢失并尝试恢复前后缓冲；另有DirectDraw整体表面恢复入口。设备恢复不等同于只重画当前帧，还必须使依赖设备的纹理资源重新有效。
4. **绘制职责**：该文件集中封装Surface/纹理绘制及裁剪、透明色、阴影和颜色效果等底层操作；游戏主循环通过图形窗口接口调用这些能力。
5. **资源边界**：该文件不是WIL/WIX文件解析器本身。WIL/WIX索引解析、图片数据解码、纹理缓存和底层图形绘制分属相邻模块，不能把它们混成一个加载步骤。

### 已建立的跨文件资源链

```text
WIL + WIX
   ↓
CWHWilImageData（索引/图片数据访问）
   ↓
WHWilTexture（纹理缓存与图形资源衔接）
   ↓
WHDXGraphic（Surface、纹理绘制与合成）
   ↓
游戏场景绘制调用
```

交叉核对文件：`WHDXGraphic.h`、`WHWilTexture.cpp/.h`、`WHWilImage.cpp`、`WHSurface.cpp`，并回看 `GameProc.cpp` 的场景绘制调用。已确认WIX用于索引/偏移定位，WIL承载图像数据；纹理缓存以WIL文件与图片编号为关键检索维度。旧资源路径还存在压缩/染色标记处理，不能假设所有WIL帧都是可直接上传GPU的普通RGBA位图。

### 对Android实现的约束

- 将WIL/WIX解析、图片解码、CPU侧缓存、GPU纹理缓存、渲染提交和设备上下文恢复分层。
- 设备丢失/上下文重建后，GPU纹理必须可重建；不能把已上传纹理当成永久有效资源。
- 保留原版透明色、裁剪、阴影、染色和像素混合语义；不能仅以“能画出一张图片”判定兼容。
- Android侧不应照搬DirectDraw/Direct3D对象，但必须实现等价的资源生命周期、绘制顺序、混合规则与恢复机制。

### 尚待核验

1. 逐个确认透明色、阴影、染色/亮度等像素算法的输入格式、边界、混合公式及其实际调用者。
2. 继续追踪WIL压缩标记到CPU解码输出、纹理上传格式的完整路径。
3. 对照设备创建/重置/释放时所有Surface、纹理缓存和WIL对象的引用关系，核验是否存在遗漏恢复或重复释放路径。
4. 将裁剪、锚点、颜色键和混合状态与实际地图、角色、UI绘制调用逐一对应。

### 统计口径

本次记录只更新大文件专项报告，不修改整体审计JSON：虽然WHDXGraphic.cpp已完整读取，但其算法与调用关系尚未全部核验，因此暂不增加“已理解”文件数。整体完整阅读39/495、理解30/495保持不变；Android独立复刻可执行度仍为0%，因为本次没有新增Android实现或设备/模拟器验收证据。


## 2026-12-09 批量阅读：Common UI 控件与聊天输入

参考仓库：`legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮完整读取以下6个文件，均从第1行覆盖到末行，SHA与审计清单一致：

| 文件 | SHA | 行数 | 阅读 | 理解 |
|---|---|---:|---|---|
| `LegendOfMir2_Client/Common/Button.cpp` | `756b5a642d39d4fc5fd520878a53fe0653ce72b7` | 254 | 完整 | 待调用链核验 |
| `LegendOfMir2_Client/Common/Button.H` | `1bec103dd4089c59a3547105706f2a4c84df3ea8` | 35 | 完整 | 待调用链核验 |
| `LegendOfMir2_Client/Common/ChatEditBox.cpp` | `aadbbf5678003105d376e22b4b8bd86469ba18f6` | 271 | 完整 | 完成 |
| `LegendOfMir2_Client/Common/ChatEditBox.h` | `8ad6ad8427fdd2b885941efc623269f9716ac5c4` | 49 | 完整 | 完成 |
| `LegendOfMir2_Client/Common/MirButton.cpp` | `fd58f36c37a15b03558e4ed0f8591d14e2f74c5b` | 80 | 完整 | 完成（类内状态机） |
| `LegendOfMir2_Client/Common/MirButton.h` | `354edd4f8ae2819bba9911160a5e3efe0423c7f8` | 55 | 完整 | 完成（类内状态机） |

### 分析结论

1. **CTextButton** 是文本区域内的行按钮管理器。按钮记录 `CMTxtBtn` 保存主/副文本、颜色、行号、矩形、参数和点击状态；可见行范围由当前顶行和最大显示行控制；命中坐标由窗口原点、起始偏移、行高/行距和按钮矩形共同计算。ClickCheck切换点击态，ButtonDown/Up分别设置按下/释放状态。已核对 `Typedeftxt.h` 的结构定义；绘制调用者、Param消费位置和滚动列表实际接线仍待核验，故不标记完全理解。
2. **CChatEdit** 是Win32 EDIT子窗口封装，使用全局当前实例指针转发WndProc。创建时设置字体、输入长度并隐藏；Enter取文本、清空、隐藏并将输入通过 `_WM_USER_MSG_INPUTTED` 交回主窗口；以首字符 `@` 区分命令。F1–F8、Escape和Tab转发给主窗口。已与 `Define.h` 消息定义及 `GameProc.cpp` 的消息处理、命令分析和聊天发送路径交叉核验。
3. **CMirButton** 是轻量矩形按钮状态对象，保存ID、父窗口、矩形和UP/ON/DOWN状态。矩形边界包含左右/上下边界；按下命中置DOWN，移动命中置ON，抬起无条件置UP。当前 `ChangeBtnRect` 为空，鼠标移出不主动复位状态；已理解类内行为，外部调用者仍待追踪。
4. 移植注意：Android聊天输入不应照搬Win32子窗口，但需保留输入缓冲、命令/普通聊天分流、回车提交、快捷键转发语义；按钮控件需保留命中区域、可见行偏移和按下/释放状态，不可仅画出按钮贴图。
5. 源码风险观察：`ChatEditProc` 中 `if (m_szInputMsg)` 检查的是数组地址而非内容，恒为真；移植时必须改为长度或首字符判断。销毁窗口和字体句柄也应做空句柄防护。

### 本轮统计

- 完整阅读：39 → 45 / 495（9.09%）。
- 理解完成：30 → 34 / 495（6.87%）。
- 本轮新增：完整阅读6个文件；理解完成4个文件；另2个文件保留待核验状态。
- 独立复刻可执行度仍为0%，本轮没有Android实现构建及设备/模拟器验收证据。


## 2026-12-09 本轮大文件专项增量
- ObjectEngine.cpp：本轮重新读取并复核第1–350行（源SHA 528852b610026b1a718c7427f510c9d2015885a8）。该段覆盖CCharObject构造/析构、目标选择、前后方向坐标、基础目标/友方判定；观察到部分旧Delphi逻辑保留为注释，当前IsProperTarget实现直接返回TRUE，IsFriend仅覆盖部分人类攻击模式。
- ObjectPlayer.cpp：本轮重新读取并复核第1–350行（源SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162）。该段覆盖玩家对象初始化、攻击模式目标过滤、技能书学习、消耗品处理、物品数据编码发送及拾取逻辑起始；发现攻击模式分支存在大量注释掉的规则，需继续核对是否由其他层实现。
- WHDXGraphic.cpp：本轮重新读取并复核第1–350行（源SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e）。该段覆盖DX窗口构造/销毁、窗口创建、窗口消息分发、活动状态与边界更新；本段尚未触及完整纹理像素解码及设备恢复路径。
- 本轮属于专项文件的定点复读/交叉分析，不重复计入大文件首次完整阅读率；大文件理解状态不因此自动标记完成。


## 2026-12-10 继续阅读与专项复核

### 常规线新增完整阅读

参考仓库：`legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

| 文件 | SHA | 阅读覆盖 | 理解状态 |
|---|---|---:|---|
| `LegendOfMir2_Client/Common/DLinkedList.cpp` | `d463172518fc500202ed0789c31955d0ec5cfe17` | 1–20 / 20 | 待核验 |
| `LegendOfMir2_Client/Common/DLinkedList.h` | `34b45762b415f76dce5a341deadd09aa874af509` | 1–246 / 246 | 待核验 |

分析发现：CDLList追加节点时将新节点的next指向自身且没有同步更新head的prev，破坏多节点循环双向链结构；空表调用MovePreviousNode/GetCurrentData存在空指针风险。复制构造函数实现还存在DLList/DDList、tempT/tempt等标识符不一致，以及模板实现放在.cpp导致的可见性/链接风险。上述问题需要继续查调用者和编译配置，故只登记完整阅读，不计入理解完成。

### 大文件专项第351–700行复核

以下均为定点专项复读，不改变首次完整阅读率：

- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）：复核状态位打包、HP/MP自然恢复、持续治疗计时、掉落物创建和角色状态计时。发现恢复逻辑中MP增量分支写入nHP的可疑赋值，以及自然恢复/持续治疗的条件优先级需要对照原始Delphi语义核验。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）：复核地面物品拾取、地图对象移除、物品数据库更新、背包加入、物品更新SQL、重量通知、私聊与经验计算。数据库更新失败时地图对象回滚路径需核验；SQL参数拼接与物品属性字段映射存在风险点。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）：复核Alt+Enter模式切换、纹理失效/恢复、设备枚举、设备对象销毁/创建与ResetDXG。发现CreateDXG中`FAILED(hr == CreatePrimarySurface())`疑似把HRESULT比较结果传给FAILED，而非检查CreatePrimarySurface返回值；DestroyDXGObjects全屏分支在检查m_pDD空指针前调用RestoreDisplayMode，需核验调用前提。

### 本轮统计

- 完整阅读：49 → 51/495（10.30%），新增2个文件。
- 理解完成：36 → 36/495（7.27%），本轮不增加理解完成数。
- 尚未完整阅读：444；已阅读但理解未完成：15。
- Android独立复刻可执行度仍为0%，本轮没有新增Android代码、构建或设备验收。

### 历史统计说明

此前报告曾出现39/495、45/495等阶段性旧数；均为历史快照。当前权威统计以 `research/MIR2-reading-audit.json` 本次更新为准。旧版 `progress.md` 曾误写0/495，本次已修正为审计JSON实际计数。


## 2026-12-10 大文件专项续读：701–1050行（04:54 UTC）

本轮按固定参考提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，对三份大型源码分别补读701–1050行。以下均为专项分段复读，不增加常规逐文件阅读数，也不代表这些文件专项阅读已完成。

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- 本段结束角色状态变化处理：状态位变化后重算角色状态并广播 `RM_CHARSTATUSCHANGED`；属性需重算时调用玩家属性重算并排入 `RM_ABILITY`。
- `Die` 先清空持续治疗/生命/魔法增量计时，记录死亡tick，按对象类型加入死亡消息并设置死亡状态；后续原版PK惩罚、掉落、战斗积分和日志等大段Delphi代码被注释，当前可执行C++逻辑明显较精简，不能把注释块当成运行行为。
- `GetAvailablePosition`先检查目标格，再按 `g_SearchTable` 的范围顺序寻找可走格，失败时恢复输入坐标；搜索次数为 `4*nRange*(nRange+1)`，要求搜索表长度与nRange配置一致。
- `GetNextPosition`按八方向计算指定距离的目标格并检查地图边界；若结果仍等于对象当前坐标返回FALSE。注意此函数仅检查边界/方向位移，未在此处调用CanMove做碰撞验证。
- `GetNextDirection`由起点与目标点的相对象限确定八方向；随后可与寻路调用者核对其对坐标差阈值的特殊处理。
- 延迟队列更新函数会扫描现有队列，按消息ID及参数匹配删除旧消息，再追加新消息；普通队列更新按消息ID去重。此段出现队列出队、释放负载再重入队的所有权路径，后续应与Queue类及消息结构析构规则对照。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 经验分配收尾显示组队经验按附近存活成员等级权重分摊，并应用人数奖励系数；无有效组队成员时由当前玩家独自获得。
- `HasLevelUp`更新升级所需经验上限、重算等级属性与总属性，并排入等级提升消息。
- `RecalcHitSpeed`先重置技能指针与基础命中/速度，再遍历已学技能记录，按技能等级建立特定技能指针并叠加命中、连击概率/计数等参数。
- `RecalcAbilitys`重置附加属性，遍历装备槽累计装备属性/重量，计算背包重量，处理隐身状态变化与角色状态广播，计算手持光源等级、抗性/恢复/命中/速度等加成，并合成HP/MP/AC/MAC/DC/MC/SC最终属性；最后通过队列更新角色状态消息。
- `SendMyMagics`和`SendBagItems`把服务端技能/物品记录编码为客户端消息。物品序列化使用固定栈缓冲区和逐条编码，必须继续核验编码函数是否严格尊重剩余容量、每条追加分隔符是否留足空间，以及字符串字段是否保证终止符。
- 本段在 `SendBagItems` 中间结束，后续逻辑必须从1051行继续，不能将本函数理解为完整。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 本段创建窗口模式的主/后缓冲表面，或全屏翻转主表面并取得BackBuffer；随后创建Clipper并绑定窗口句柄。
- `UpdateBoundsWnd`将窗口客户区换算为屏幕坐标，全屏时使用系统屏幕尺寸。
- `CreateZBuffer`根据设备能力判断是否需要Z缓冲，枚举深度格式、创建并附加ZBuffer，再设置RenderTarget。
- `Init3DDeviceObjects`设置世界/视图/投影矩阵、材质、基础RenderState及纹理阶段Point过滤状态。代码先调用 `m_pd3dDevice->GetCaps` 和材质设置，后检查设备指针是否为空，存在空指针检查顺序风险。
- 字体路径通过后缓冲DC计算字体高度并创建GDI字体；`StringPlus`使用 `strcpy` 拼接可变参数字符串且没有目标容量参数，存在明显越界风险；`PutsHan`通过Surface DC绘制文字，需检查GetDC失败及资源释放路径。

### 专项累计状态
- ObjectEngine.cpp：本轮新增701–1050段，专项连续复读累计推进到1050行（是否覆盖中间段仍以专项记录为准）。
- ObjectPlayer.cpp：本轮新增701–1050段，专项连续复读累计推进到1050行（本段末尾函数未结束，下一段从1051行续读）。
- WHDXGraphic.cpp：本轮新增701–1050段，专项连续复读累计推进到1050行；后续继续追踪设备/表面及像素绘制算法。
- 上述专项阅读不计入常规完整阅读和理解完成率。Android独立复刻可执行度无变化。


## 2026-12-10 大文件专项续读：1051–1400行（本轮）

本轮按固定参考仓库提交继续分段复读三个大型文件。专项复读不计入常规完整阅读率；分段内容未覆盖文件剩余部分，不能据此标记专项完成。

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- `AddProcess`/`AddDelayProcess`分配消息节点、复制可选字符串负载并压入即时/延迟队列；`AddProcess`在Ghost对象上不入队，但当前分支已先分配节点，Ghost路径未释放该节点，疑似泄漏。
- 两个入队函数复制字符串使用`memlen`，需要确认其是否包含终止符；分配长度与复制长度一致，但未见分配失败后的完整处理。
- `AddRefMsg`按角色周围矩形格搜索可见人类对象，将消息投递到附近角色；缓存按tick复用，缓存路径重新检查对象距离与Ghost状态。其观察范围、缓存刷新周期及地图对象列表并发安全需结合Map与队列代码验证。
- `SpaceMove`先从旧地图移除对象，清理可见对象列表，再切换地图和坐标并重新插入，成功后排入清理/换图消息并广播空间移动；如果新地图插入失败，本段未显示回滚到旧地图的逻辑。
- `UpdateVisibleObject/Item/Event`以对象指针查找现有条目，命中时标记可见，否则分配新节点并加入可见列表；`SearchViewRange`先把旧可见项标记为不可见，再扫描视野区域，后续段应追踪标记回收/删除流程。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 完成`SendBagItems`后半段：普通装备与通用物品均编码为客户端记录并以斜线分隔，最终发送`SM_BAGITEMS`；固定缓冲区追加编码结果和分隔符时，仍需确认剩余空间是否包含终止符预留。
- `RecalcLevelAbilitys`按职业（战士/法师/道士）和等级计算HP、MP、负重、穿戴/手持重量及攻防魔道属性；超过新上限的当前HP/MP会被截断。
- `Initialize`从用户记录恢复地图、坐标、方向和名字，插入地图对象，发送登录/转向消息，重算等级和装备属性，并排队发送能力、昼夜、装备、技能等初始化消息；若地图查找失败，本段不会继续注册对象。
- `DoRideHorse`当前直接返回FALSE，原骑马消息逻辑已注释，说明此分支功能并未实现。
- `MakeFeature`从用户数据构造性别、衣服、头发、武器和马匹外观字段。
- `CheckTakeOnItem`校验装备性别、手持/穿戴重量和职业属性需求；后续需检查调用端是否校验标准物品索引、装备槽索引及物品记录指针。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 完成文字绘制辅助函数：Surface获取DC、选择字体、绘制单行/居中文字、恢复字体并释放DC；但`GetDC`返回值未被有效检查，失败时仍可能使用未初始化DC。
- `GetStrLength`用固定1024字节缓冲区执行无界`vsprintf`，存在格式化溢出风险；同样未检查Surface的GetDC结果。
- `StringDivide`按逐字节/旧式双字节字符规则测量文本像素宽度，超宽时在输出中插入反引号作为换行分隔符；输入字符集假设与Android UTF-8不同，移植时不能照搬字节判断，应先确定客户端实际编码并实现字符边界安全的测量/拆行。
- `StringDivide`循环中反复调用`strlen`和`GetStrLength`，长字符串开销偏高；输出数组容量由调用方隐式保证，函数签名没有输出容量参数。
- `GetRGBMaskInfoIN16Bits`读取Surface像素格式并计算RGB掩码的移位和位宽；若掩码为0，当前循环的移位查找可能越界/无终止条件，需要在格式有效性上增加保护。

### 专项进度
- ObjectEngine.cpp、ObjectPlayer.cpp、WHDXGraphic.cpp本轮均新增1051–1400行的分段复读。后续从1401行继续，且需补齐每个文件末尾和调用链。


## 2026-12-10 大文件专项续读：1401–1750行

本轮对三份大文件继续分段复读；本项只计专项覆盖，不计入常规完整阅读率。

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- 继续完成`SearchViewRange`可见性标记的收尾：旧可见对象若本轮未重新出现，则排入`RM_DISAPPEAR`并从可见链表释放；新出现的人物排入`RM_DEATH`或`RM_TURN`，物品/事件分别排入显示/隐藏消息。
- `Disappear`从地图移除角色并广播消失；`MakeGhost`设置Ghost状态与时间后调用消失；`TurnTo`/`TurnXY`广播转向并更新方向。
- `WalkNextPos`定义八方向单格偏移；`WalkTo`在成功移动后处理固定隐身状态。`RunTo`按方向预先计算2格（骑马3格），逐格调用`CanMove`，全部可走后才调用`RunXY`；`WalkXY`检查门事件、可走性和地图移动成功后广播`RM_WALK`并更新坐标/方向及生命tick。
- 当前片段中`RunTo`未见逐格触发门事件，且`WalkNextPos`对非法方向没有默认坐标赋值，调用方需保证方向范围。继续从后续行核验`RunXY`和移动/碰撞语义。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 装备穿戴入口通过用户物品索引取记录，再校验职业/性别/重量/属性需求，写入装备槽、更新衣服或武器外观、重算属性并向客户端发送穿戴成功和外观变化消息。
- 脱装备入口按槽位中保存的制作索引与请求索引比较，相同才清空槽位、更新外观、重算属性并发送成功；本段未见对`wWhere`范围的防护，需核验消息入口是否已校验，避免数组越界。
- `SendMapName`/`SendNewMap`对地图名做6-bit编码并发送地图描述/换图消息；输出缓冲为256字节，需结合编码函数确认容量与返回值边界。
- `DayBright`把亮度状态映射为客户端三态；`Run`清理已死亡/Ghost/失去主人关系的召唤物引用后调用基类Run。
- `ServerGetButch`限制目标距离和地图对象有效性，只允许对非骷髅的死亡动物处理肉质/皮革耐久；耗尽时切换骨架外观并广播。`SpellXY`按已学技能和魔法信息处理特殊技能开关、MP扣减、方向计算、技能效果消息和具体DoSpell分派；后续需继续核验每种技能目标/范围与服务端校验。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- `DrawWithGDI`在Surface上获取DC后创建画笔/画刷绘制线、边框或填充，并恢复/释放GDI对象；GetDC有错误检查，但CreatePen/CreateSolidBrush/SelectObject返回值未充分检查。
- `DrawWithImage`和`DrawWithImagePerLineClipRgn`自行计算屏幕裁剪范围，锁定BackBuffer后逐像素绘制或按行memcpy；两者调用Lock后主要检查`lpSurface`，未见检查Lock HRESULT，且失败/空表面路径可能未Unlock。第一种以0像素为透明色，第二种整行复制，不同透明语义必须保留。
- `DrawWithSurface`裁剪源/目标矩形后调用Blt并启用源色键；当前未检查Blt HRESULT。内存到内存绘制函数按目标尺寸裁剪，后续需核验源缓冲区尺寸/步幅及色彩替换边界。
- Android复刻不能把这些CPU像素路径简单替换为普通纹理贴图：透明键、逐像素裁剪、行复制、Surface步幅和混合行为均是兼容性要求。


## 2026-12-10 大文件专项续读：1751–2100行

以下为三份大型源码的专项分段复读，不计入常规逐文件完整阅读率或理解完成数。

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- 补读`RunXY`收尾及生命/魔法变化、伤害结算路径。`IncHealthSpell`分别把HP/MP限制在各自最大值；`DamageSpell`正负值分别扣减/恢复MP；`DamageHealth`正值扣血、负值回血。
- `GetMagStruckDamage`和`GetHitStruckDamage`从MAC/AC高低字节区间随机取防御，扣减后再应用魔法气泡防御减伤。
- `StruckDamage`对护甲/八个装备槽随机扣耐久，耐久归零时清空装备槽、排入耐久和外观变化消息，并在需要时重算玩家属性；随后扣除HP。
- `DoDamageWeapon`处理武器耐久，归零时重算属性、清空武器并排入耐久变化消息。`_Attack`按攻击模式处理蓄力/火焰/刺杀/半月等攻击加成与范围攻击分支。
- 需要后续核对随机数边界、装备对象有效期（清空装备槽前仍读取耐久字段）、`DamageHealth`后续死亡触发是否统一由消息队列处理，以及不同攻击模式的目标合法性。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 补读玩家施法分派的后段：治愈/群体治愈、雷电、火球、火风、火墙/穿透直线技能、护盾、地狱火、爆裂/冰雪风、隐身/群体隐身、召唤骷髅/神兽、困魔与电光等技能分支。
- 技能分支混合直接效果和延迟消息（例如`RM_DELAYMAGIC`），并通过`AddRefMsg(RM_MAGICFIRE,...)`广播施法；技能训练在等级条件满足时增加熟练度。
- 部分旧Delphi目标校验逻辑被注释；个别分支（如`_SKILL_TAMMING`）当前为空；`_SKILL_KILLUNDEAD`周围存在缩进/花括号可读性问题，需编译器语法树及调用路径进一步核验。施法目标、射程、反魔和阻挡校验不能仅根据注释推定已经生效。
- `MakeSlave`创建怪物并设置主人指针、加入从属对象链表；后续需追踪数量上限、所有权释放及主人离线/死亡时的清理逻辑。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 深入复读`DrawWithImageForComp`及相邻压缩图像绘制逻辑。源数据按行记录长度，并以`0xC0/0xC1`编码跳过/复制像素段，以`0xC2/0xC3`标记两种染色段；染色段按目标颜色与源像素各通道比例计算混合后写入16位目标Surface。
- 裁剪分支分别处理左边界、右边界和完整像素段；输出地址使用目标Surface的`lPitch >> 1`作为每行WORD步幅，这是必须保留的行跨度语义。
- `DrawWithImageForComp`的锁定路径检查`lpSurface`后若为空直接返回，当前片段未见对应Unlock；同时未检查Lock HRESULT。压缩行长度、段长度、源缓冲区边界和掩码通道分母均需严格验证，尤其不能允许掩码通道为0导致除零。
- 该格式不是普通RLE贴图：它同时包含跳过、复制和按源像素亮度/通道比例染色的段控制码。Android解码器应先解析成明确的像素/命令语义，再选择CPU解码或GPU shader实现，且以原版截图做像素级对照。


## 2026-12-10 大文件专项续读：2101–2450行

三份大文件各新增350行专项复读，不计入常规阅读率。

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- `_Attack`成功造成伤害后调用目标`StruckDamage`，安排延迟`RM_STRUCK`表现消息；非玩家目标还额外入即时队列。攻击命中时扣减攻击者生命/魔法恢复tick，并广播对应攻击动作。
- `HitXY`包含600ms连击节流计数、方向与目标判定；半月技能按等级扣MP，攻击成功后选择目标并调整恢复tick；烈火剑法计数到点时设置强化标志并发`+PWR`。
- `DoPushed`、`DoMotaebo`和`CharPushed`通过地图移动接口实现击退/冲撞，移动成功后更新坐标并广播`RM_PUSH`/`RM_RUSH`。`CharPushed`逐格检查可移动性并返回实际推进格数。
- `DoShowHP`以随机条件开启目标血量显示并安排3秒延迟消息；`MakeOpenHealth`/`BreakOpenHealth`切换扩展状态并广播开关消息。
- 待核验：`HitXY`节流计数与技能计数边界；`DoMotaebo`连续推挤时目标指针/坐标更新；`CharPushed`在循环中未见更新方向向量的显式赋值，需结合`GetFrontPosition`对方向成员的依赖核对。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- `Operate`先处理火焰技能超时、地图事件换图和基类Run，再轮询延迟队列；未到投递时间的消息重新入队，到期后处理魔法经验、受击广播、开血量、治疗累积、延迟魔法伤害、隐身和召唤等消息，最后释放消息节点。
- 延迟魔法会重新检查目标、魔法防御与施法时记录的位置/范围；符合范围才向目标投递`RM_MAGSTRUCK`。召唤消息通过`MakeSlave`生成从属怪物。
- 即时队列将`CM_TURN/CM_WALK/CM_RUN/CM_HIT/CM_SPELL`等客户端命令分派到角色逻辑，并回送GOOD/FAIL与tick；`CM_WALK`和`CM_RUN`当前实际调用`WalkTo/RunTo`，旧式带坐标的`WalkXY/RunXY`调用被注释。
- 装备穿脱消息解码6-bit数据后调用装备处理函数；解码结果长度写入`szDecodeData[nPos]`，需要核验解码函数保证`nPos`不超过数组容量。
- 重要架构结论：服务端命令入口、延迟队列、即时队列和邻近玩家广播是分层的；Android本地单机模拟若要兼容协议，应将输入命令、逻辑执行、延迟效果和广播事件分离。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 继续复读压缩图像裁剪染色路径：每行先读行长度，再按`0xC0`跳过、`0xC1`原色复制、`0xC2/0xC3`两类目标色染色命令推进源流；x方向裁剪时跳过不可见段，仅对可见交集执行复制或通道比例染色。
- 目标像素地址按`ddsd.lPitch >> 1`计算，说明必须使用Surface实际stride而非图像宽度。
- `DrawWithImageForComp`在Lock后只检查`lpSurface`，若为空直接返回且未见Unlock；Lock HRESULT也未检查。压缩数据段长度和源数组边界没有显式参数保护，畸形数据可能越界。
- 染色通道除数来自RGB掩码最大值，若像素格式掩码不完整/为零会发生除零；代码重复大量通道提取和混合计算，Android实现可抽出统一的像素格式描述与安全解码器，但必须保持16位取整行为。


## 本轮新增专项复读（2026-12-10，2451–2800）

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- `MagPushArround`遍历可见对象，仅处理自身周围1格、非死亡且等级低于施法者的对象；按技能等级和等级差随机判定，再经`IsProperTarget`过滤并调用`CharPushed`。
- `MagPassThroughMagic`沿起点至目标方向最多检查12格；每格取地图对象，合法目标通过抗魔随机判定后排入600ms延迟受击消息；攻击亡灵时伤害乘1.5。移动下一格依赖`GetNextDirection/GetNextPosition`。
- `MagBubbleDefenceUp`仅在状态计时为0时激活，更新时间戳/状态并广播状态变化；受击会按3单位衰减剩余时间。
- `MagMakeFireCross`在中心及上下左右五格分别检查事件占用并创建火焰事件。
- `MagMakeHolyCurtain`对周围可控怪物筛选等级/主人条件，执行束缚并创建八个边界事件；代码初始化循环重复写`Event[0]`，但后续写入`Event[0..7]`，数组长度与初始化意图需要核验。
- `DirectAttack`排除人类目标，合法目标通过速度点随机命中后立即扣血并排入受击消息。待核验随机数模数为0的风险、地图边界、事件对象释放和主人引用生命周期。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 即时消息分派将背包、吃物品、改技能快捷键、丢弃、拾取、剥取等命令路由至用户数据/角色操作函数；拾取命令还校验请求坐标等于角色当前位置。
- `RM_LOGON`先发送新地图，再构造并发送角色登录消息、外观扩展数据、附近用户名查询和地图名。
- `RM_HEAR/RM_CRY/RM_WHISPER/RM_SYSMESSAGE/RM_GROUPMESSAGE/RM_GUILDMESSAGE`等按消息类型映射不同服务器消息号和颜色，再编码文本发送。
- `RM_TURN/RM_WALK/RM_RUN`等邻近对象事件会序列化角色特征、状态和扩展外观后发送；多数只向其他玩家发送，不向消息所属的自身连接重复广播。攻击/施法事件同样由消息层映射协议号。
- 风险：6-bit解码写入固定16字节缓冲后以返回长度终止，需验证解码函数长度上限；若丢弃数据缺失仍会编码局部缓冲，需检查失败分支初始化；协议序列化长度及对象指针有效期需要跨函数追踪。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 继续核对`DrawWithImageForCompClipRgnBase`：先按目标矩形裁剪，再逐行读取压缩行长度；`0xC0`跳过、`0xC1`复制、`0xC2/0xC3`按两种目标色做通道比例染色。水平裁剪通过跳过源段前缀/后缀，仅处理与裁剪区间相交的像素。
- 目标写入仍按`ddsd.lPitch >> 1`计算行跨度，最后Unlock；但Lock HRESULT未检查，`lpSurface`为空时直接返回且未Unlock。裁剪边界比较使用左右端点混合闭/开区间，需用样本图逐像素核验；源数据缺少长度参数，不能抵御畸形压缩流。
- 染色代码在三种裁剪情形中重复，通道比例除数依赖掩码非零；RGB掩码为零会除零。Android解码器应统一实现安全的行/段解析与stride写入，并保留16位色通道量化行为。


## 本轮新增专项复读（2026-12-10，2801–3150）

### ObjectEngine.cpp（SHA `528852b610026b1a718c7427f510c9d2015885a8`）
- `SwordLongAttack`向当前朝向两格位置查找目标；目标合法且伤害为正时执行直接攻击并选择目标。
- `SwordWideAttack`按当前方向偏移三个相邻方向搜索，命中第一个合法目标后直接攻击并返回；并非对扇形内所有目标逐个结算。
- `MagElecBlizzard`取周围半径2对象，对怪物按生命属性分别投递完整或十分之一威力的延迟受击消息；`MagBigExplosion`按指定中心和范围筛选合法目标并排队受击；`MagBigHealing`半径1内对友方且未满血者排入800ms延迟治疗。
- `MagDefenceUp`更新状态持续时间、时间戳，输出系统消息；人类角色重算属性并排入能力更新消息。注意函数即使成功更新也最终返回FALSE，调用方不能简单用返回值判断是否施加成功。
- `MagMakeDefenceArea`遍历方形范围地图格，找到非Ghost移动对象且为友方者施加防御状态；SEH的`__try/__finally`中finally为空，未见异常恢复动作。边界和对象列表并发/生命周期需进一步核验。

### ObjectPlayer.cpp（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）
- 本段延续角色内部消息到客户端协议的映射：推/冲、消失、清理对象、换地图、开门、能力/副能力、死亡/骷髅、升级、HP/MP变化、装备/技能同步、昼夜变化等。
- `RM_CHANGEMAP`发送地图切换坐标、亮度/系列及编码后的地图名，再发送地图名；`RM_ABILITY`将基础能力结构6-bit编码，`RM_SUBABILITY`将抗魔、命中、速度、毒抗/恢复等打包进消息参数。
- `RM_MAGSTRUCK`与`RM_MAGSTRUCK_MINE`在消息处理层计算魔法受击伤害，执行扣血、HP/MP同步并排入后续受击表现消息；因此逻辑伤害和表现广播存在消息层衔接。
- `RM_DEATH`按参数选择普通/立即死亡消息，并附带目标外观和状态；发送前直接解引用消息对象指针，要求队列保证对象在处理期间存活。
- 仍需检查6-bit编码返回长度是否总小于目标缓冲容量、消息参数中指针转整数的32位假设，以及消息队列对象引用的生命周期。

### WHDXGraphic.cpp（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）
- 本段进入`DrawWithABlendCompDataWithBackBuffer`，将压缩图像的原色段与已有BackBuffer逐通道混合；混合公式为`(bOpa*(dst-src)+100*src)/100`，其中bOpa=0时完全取源像素，100时保留目标像素，语义是源图覆盖比例为(100-bOpa)%。
- 染色段先按源像素通道比例缩放选择色，再与目标BackBuffer按同一不透明度公式混合；裁剪仍分左交界、右交界和完全位于裁剪区三条路径。
- 目标像素行地址使用`ddsd.lPitch >> 1`。Lock HRESULT仍未检查，Surface指针为空直接返回未Unlock；函数没有源压缩缓冲区长度参数，行长度/段长度均不能在函数内验证，存在越界风险。
- 变量`bOpa`命名容易误读：它实际越大越保留背景目标，而不是越透明度越高；移植时必须通过像素测试固定参数语义，不能按常见alpha直觉反向实现。


## 本轮新增专项复读（2026-12-10，3151–3850及文件尾段）

### ObjectEngine.cpp（SHA 528852b610026b1a718c7427f510c9d2015885a8）
- 文件实际结束于3343行，本轮请求3151–3500，实际读取3151–3343共193行；继续分析群体隐身、亡灵控制与网络发送。
- MagMakeGroupTransparent遍历指定坐标半径1内友方对象，仅对当前未隐身者排入800ms延迟隐身消息。
- MagTurnUndead将目标强制转换为怪物对象后检查亡灵属性；符合等级条件时随机判定直接将怪物HP置0并设置最后攻击者。调用前必须保证目标类型确为怪物，否则存在错误类型访问风险。
- SendSocket组装网关消息头、默认消息及可选字符串包，将发送缓冲压入网关队列。包长限制仅在默认消息和字符串同时存在的分支检查；其他分支也写入末尾NUL，需结合_TSENDBUFF容量验证边界。超过8096字节时分配的发送缓冲没有释放，存在泄漏；错误路径亦需核验队列/缓冲所有权。
- GetQueryUserName编码角色名并以SM_USERNAME发送；目标颜色和对象指针被放入协议参数。

### ObjectPlayer.cpp（SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162）
- 文件实际结束于3209行，本轮请求3151–3500，实际读取3151–3209共59行。
- 继续覆盖RM_ITEMUPDATE、RM_USERNAME、RM_CHANGEFACE到对应客户端消息的编码发送；消息处理后释放pszData动态数组并删除消息对象，表明该路径承担消息负载回收责任。
- 需核验6-bit编码函数返回值是否可能等于缓冲容量，当前调用随后直接写szEncodeMsg[nPos]='\\0'；还需确认pszData的分配方式始终与delete[]匹配。

### WHDXGraphic.cpp（SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e）
- 本轮读取3151–3850，共700行，覆盖两类阴影绘制和带亮色染色绘制。
- DrawWithShadowABlend按阴影类型49/50构造斜投影或矩形阴影；压缩段仍使用C0跳过、C1/C2/C3像素段，阴影色可直接覆盖或按bOpa与背景混合。第二个重载根据角色在格子中的偏移计算阴影中心，并按隔行/投影偏移绘制。
- 阴影函数的BackBuffer Lock失败路径只检查lpSurface，未见Unlock；类型49/50的裁剪路径有大量重复分支，部分边界分支为空；需要像素样本确认其意图和实际输出。
- DrawWithABlendCompDataWithLightedColor对源像素通道做约0.3强度的非线性提亮，再按C2/C3替换色进行比例染色。通道掩码最大值作为除数，掩码为0时有除零风险。
- 在右边界裁剪分支，写回表达式疑似把蓝色分量左移RShift、红色分量左移BShift，与常规分支顺序相反；需用原始位掩码与截图/像素样本确认是否为源码缺陷或特殊格式处理。部分坐标写入使用nYCnt+nY及nLastWidth+nX，需检查与裁剪偏移的对应关系。
- 本轮三个大文件实际复读合计952行（ObjectEngine 193、ObjectPlayer 59、WHDXGraphic 700），不是按请求上限1050行计数；前两个文件已到EOF。


## 本轮超大文件专项复读（2026-12-10，3851–4899）
- 源文件：LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp，SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e；本轮读取3851–4899，实际1049行。
- 继续分析DrawWithABlendCompDataWithLightedColor后半段，以及DrawWithImageForCompClipRgnColor多个重载和DrawWithImageForCompClipRgnGray。
- 这些函数共用压缩图像行格式：每行以宽度字计数，C0跳过透明区，C1携带普通像素段，C2/C3携带两种指定颜色段；渲染时按裁剪左边界、右边界或完整段分支定位源和目标。
- DrawWithImageForCompClipRgnColor提供焦点态提亮（rbLightRate=0.6）和可选背景混合（固定50/100混合权重）；wColor为0时根据源像素亮度生成灰阶，否则按指定颜色与源像素通道比例生成状态色。
- 带两个选择色参数的重载将C2/C3映射到wChooseColor1/2，再执行通道比例着色；灰阶重载固定RGB565风格的通道范围（蓝/红5位、绿6位），通过加权亮度转灰。
- 风险：多个函数对Lock返回值不作显式HRESULT判断，只看lpSurface；空Surface直接return，若Lock已成功但指针异常可能没有Unlock。裁剪分支中for循环有WORD计数器与sizeof(WORD)混合，部分地方虽化简后等价于像素数，仍需逐分支核对。多个重载重复手写裁剪逻辑，左/右边界坐标、源偏移和目标偏移可能出现分支不一致；灰阶及指定颜色算法依赖RGB565通道假设，与通用mask字段混用，需检查实际像素格式是否固定。
- 本轮专项实际新增1049行；本轮专项复读总量包括上轮3151–3850的700行，累计1749行（不同轮次分别记录，不重复计数）。


## 本轮超大文件专项复读（2026-12-10，4900–6295，文件尾）
- 源文件：LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp，SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e；本轮实际读取4900–6295，共1396行，确认6295为文件末行。
- 继续分析压缩图像到内存的解码：DrawWithImageForCompColorToMem将透明C0段写零，将C1/C2/C3段按颜色/灰阶逻辑展开；DrawWithImageForCompToMem复制普通C1像素并将C2/C3按两种选择色染色。输出为rcWanted宽高的连续WORD缓冲，行间按目标宽度寻址。
- DrawWithABlendForIntersectCompData先分别计算源/目标裁剪矩形，再用IntersectRect求交集；把两张压缩图像分别解码到临时缓冲后逐像素混合，支持两侧独立染色或单色化、焦点提亮和bOpa背景混合。此处需要重点核验源/目标交集宽高是否必然相等，以及pwSrcSave/pwDstSave分配失败、解码函数失败时是否有可靠回滚；当前代码没有检查new结果和解码返回值。
- DrawWithGrayBackBuffer直接锁定BackBuffer并原位灰阶化；Lock后只检查lpSurface，空指针直接return，未Unlock。其循环固定处理800x500，需要确认实际BackBuffer尺寸和pitch是否总满足。
- Present将BackBuffer Blt到FrontBuffer，遇SURFACELOST时Restore两个Surface，WASSTILLDRAWING时循环重试；Restore结果未检查，SetClipper与Blt结果之外的设备丢失恢复策略较简化。
- DXGDriverEnumCallbackEx枚举DirectDraw驱动、显示模式和D3D设备；DXGEnumDisplayModeCallback逐次扩容模式数组；DXG3DDeviceEnumCallback按设备支持的16/24/32位深过滤模式。需核验设备数组g_stDXGEnumDeviceInfo容量、设备数边界，以及无可用模式时分配的pddsdModes是否释放；当前看到无模式分支直接返回，疑似留下该数组。
- 至此WHDXGraphic.cpp专项阅读覆盖到EOF（6295行）；本轮新增1396行，前两轮专项连续覆盖3151–4899，三轮累计3151–6295共3145行。专项线到此文件尾，后续转为跨函数/调用链和像素验证，不再虚报该文件有后续行。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 1–350）
- 源文件：LegendOfMir2_Client/GameProcess/Interface.cpp，SHA a176e4f964187bb27afb3b0aa2764fe7ef14643d；本轮读取1–350，共350行。
- Init初始化聊天首行、快捷带状态、共享鼠标物品、系统消息、图像资源、窗口实例、主界面按钮、滚动条和窗口Z序链表；Destroy逐项释放并重新Init。
- CreateInterface加载gameinter.wil与interfacec2.wil，主界面区域按600像素基准计算，聊天区域固定(224,471)-(578,545)，创建背包、状态、商店、交换、公会、公会主窗口、组队、聊天弹窗、选项、任务、马匹、NPC等窗口，并按帧索引配置16个主界面按钮。此处建立了前轮Guild/Horse窗口空壳与统一界面管理器之间的明确实例关系。
- MsgAdd先将消息转发聊天弹窗，再按聊天区域宽度切分最多5行，使用sscanf写入5个MAX_PATH缓冲，strcpy到CHAT结构；聊天链表达到50条时从头删除。风险：StringDivide/sscanf字段数和输入长度未充分校验，CHAT pszChat长度与strcpy源长度需核对。
- ShowWndList从窗口Z序链表取ID并switch调用各窗口Show方法；本段只见到库存、状态、商店、交换、公会、公会主窗口等分派的开头，后续渲染顺序和事件路由仍需继续读。
- 本轮专项复读新增350行；Interface.cpp此前常规完整阅读1960行且理解完成，但专项复读独立统计，不重复计入常规线。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 351–700）
- 源文件SHA：a176e4f964187bb27afb3b0aa2764fe7ef14643d；实际读取351–700，共350行。
- ShowWndList按窗口Z序链表依次调用各窗口Show函数，明确覆盖Inventory、Status、Store、Exchange、GuildMaster、Guild、Group、GroupPop、ChatPop、NPCChat、Quest、Option、Horse等窗口；窗口层绘制顺序由链表顺序控制。
- ShowChatList从m_nFstLine偏移开始绘制，最多显示_MAX_CHATLINE条，每行纵向间隔15像素。
- RenderInterface的顺序为：窗口列表→鼠标携带物品→快捷带→主界面底图→聊天→角色状态→16个按钮→聊天滚动条→系统消息→消息框→快捷技能提示。这是Android重建原版UI层级/遮挡关系的重要证据。
- ShowBeltItem以每次10像素推进/收回，最大高度46；只有状态非STAY时绘制快捷带背景和6格物品，快捷带物品坐标与主界面固定布局绑定。
- ShowGameStatus读取主角职业、等级、AC/DC/MC/SC、昼夜、HP/MP、负重、经验；按昼/暮/夜/晨选择130–133帧，HP/MP/经验/负重比率绘制对应填充条。当前只读到函数中段，后续文字、职业图标和防零保护仍需继续核验。
- 本轮专项新增350行；Interface.cpp专项累计1–700共700行，常规全文件1960行的既有理解状态不变，专项数字独立统计。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 701–1050）
- 源文件SHA：a176e4f964187bb27afb3b0aa2764fe7ef14643d；实际读取701–1050，共350行。
- ShowGameStatus后半段绘制角色等级、地图名与坐标、AC以及职业专属DC/MC/SC数值；职业图标帧分别为战士64、法师65、道士66，对应属性图帧122/124/123；主界面状态图标和文本区域均使用固定坐标。
- ShowMagicKey在m_bShowKey为真时循环绘制70–77号帧，横向按图像宽度排列。
- GetWindowInMousePos从窗口Z序链表尾部向前遍历，按各窗口矩形做PtInRect命中，返回最上层命中的窗口ID；窗口ID覆盖背包、状态、商店、交换、公会、公会主窗口、组队、组队弹窗、聊天弹窗、NPC、任务、选项和马匹。
- AddWindowToList/删除函数操作窗口链表；WindowActivate先关闭所有窗口焦点，再按窗口当前Active状态执行链表增删和Active切换，后续窗口类型分支仍未读完。
- 发现状态绘制潜在风险：ShowGameStatus以当前HP/MP/EXP/负重非零作为除法入口，但未见相应最大值为零保护；未知职业或昼夜枚举可能使wJobIcon/wImgNum未初始化。需结合角色初始化和状态协议确认最大值是否恒正。
- 本轮专项新增350行；Interface.cpp专项累计1–1050共1050行，常规完整阅读1960行且understood=true的既有状态不变。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 1051–1400）
- 源文件SHA：a176e4f964187bb27afb3b0aa2764fe7ef14643d；实际读取1051–1400，共350行。
- WindowActivate后续分支覆盖Option、Horse、GuildMaster、Guild、Group、GroupPop、ChatPop和NPCChat等窗口；ChatPop激活时移动系统编辑框到弹窗内并设置焦点，关闭时将编辑框移回主窗口位置。
- MoveTopWindow只移动Z序链表尾部的最上层窗口，并按窗口ID分派MoveGameWnd；聊天弹窗移动时隐藏原生编辑框。
- WindowFocusChangedAndSetReadyMove先关闭所有窗口焦点，再将被点击窗口从链表删除并追加到尾部，设置m_bMoveFocusedWnd，并为具体窗口设置Focused与SetReadyMove(ptMouse)；由此可见点击窗口既改变Z序，也建立拖动起始状态。
- AllWindowsFocusOff遍历当前窗口链表，逐一清除各窗口Focused状态。
- 这段进一步证实原版窗口管理至少有三种独立状态：Active（显示/存在于窗口链表）、Focused（键鼠焦点）、MoveFocusedWnd/ReadyMove（拖动准备）；不能把它们合并为一个visible布尔值。
- 本轮专项新增350行；Interface.cpp专项累计1–1400共1400行，常规完整阅读1960行的既有理解状态不变。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 1401–1750）
- 源文件SHA：a176e4f964187bb27afb3b0aa2764fe7ef14643d；实际读取1401–1750，共350行，并以1401–1575、1576–1750两个区间复核。
- IsTopWindow直接检查窗口Z序链表尾部ID。
- OnLButtonDown优先处理模态消息框，其次聊天滚动条、主界面按钮，再按GetWindowInMousePos命中的窗口ID分派各窗口鼠标按下；窗口未消费事件时进入WindowFocusChangedAndSetReadyMove；点击空白区域清除全部窗口焦点。
- OnLButtonUp先清除拖动标志；模态消息框拦截普通界面输入。主界面按钮抬起事件负责打开任务/选项/坐骑/交易/队伍/聊天弹窗/背包、请求公会主页、切换技能栏、展开快捷带、退出确认和状态窗口的技能/装备页；随后按命中窗口分派窗口自身OnLButtonUp。
- 发现GuildMaster窗口OnLButtonUp返回TRUE时却调用WindowActivate(_WND_ID_EXCHANGE)，与其他窗口关闭自身的分派不一致，疑似复制粘贴错误，需追踪实际返回语义。
- OnMouseMove开头先MoveTopWindow，再处理聊天滚动条，后续主界面按钮和窗口移动/悬停路由尚待下一段。
- 本轮专项新增350行；Interface.cpp专项累计1–1750共1750行，常规完整阅读1960行的既有understood状态不变。


## 本轮超大文件专项复读（2026-12-10，Interface.cpp 1751–1960）
- 源文件SHA：a176e4f964187bb27afb3b0aa2764fe7ef14643d；实际读取1751–1960，共210行，完成Interface.cpp专项复读1–1960。
- OnMouseMove在命中窗口时按窗口ID转发悬停事件；未命中窗口时重置状态、背包、聊天弹窗、公会主窗口、选项、任务、坐骑和交易按钮状态。
- OnScrollDown/Up按顶层窗口优先分派给背包、状态、NPC对话；否则滚动主聊天或聊天弹窗。滚轮事件无论是否实际滚动均返回TRUE。
- OnLButtonDoubleClick仅在背包为顶层窗口时转发双击，并始终返回TRUE；OnKeyUp只转发背包键盘事件。
- OnKeyDown处理F9打开背包、F11打开状态窗口并切换技能页；随后根据鼠标位置命中状态窗口并转发按键。OnSysKeyDown切换状态窗口装备页（注释指向F10）。OnMsgInputted仅转发NPC输入完成事件。
- Interface.cpp专项累计复读1–1960，共1960行，已到EOF；常规全文件既有理解状态不变。后续如需深化，转为跨函数事件链和子窗口实现核对，不再声称该文件有未读尾段。


## 本轮跨函数专项核验（2026-12-10，Interface窗口事件与子窗口接口）
- Interface.cpp专项复读已于上一轮完成1–1960全文件。本轮不重复计入行数，转为对其窗口事件分派与子窗口实现做跨文件核对。
- 已确认OptionWnd是薄窗口壳：只转发一个关闭按钮，未实现设置项；其滚轮方法在头文件声明但OptionWnd.cpp未定义。是否由其他翻译单元提供定义尚待全仓符号搜索。
- GuildMaster窗口在Interface的鼠标抬起分支中，OnLButtonUp返回TRUE后激活_EXCHANGE；此路由与GuildMasterWnd本身仅持有一个按钮的结构存在明显不一致，但仍需结合OnLButtonUp返回含义及交易窗口状态调用验证，当前保持“疑似路由错误”而非定论。
- 本轮专项线新增复读行数为0；新增的是跨文件接口核验结论，不冒充大文件专项复读行数。Interface.cpp专项累计复读仍为1960/1960。


## 本轮跨窗口类对照（2026-12-10 10:50 UTC）
- 新读QuestWnd.cpp/.h并与已读GuildMasterWnd、HorseWnd对照：QuestWnd同样只有一个CGameBtn，使用WIL帧630/631和(+567,+413)偏移；三者均未在各自类内实现对应的任务/公会主控/骑乘业务状态与协议。
- QuestWnd滚轮方法在头文件声明但当前cpp未实现；需要全仓定义搜索，不能直接认定链接缺失。
- 本轮没有追加大文件专项分段复读行数；专项累计Interface.cpp 1–1960保持不变。


## 本轮跨模块资源映射核验（2026-12-10 11:05 UTC）
- SprDfn把逻辑动作映射到资源帧区间/帧数/延迟；效果表进一步绑定图像类型、效果编号、光照半径/颜色、魔法染色、混合模式和透明度。它是Actor/魔法/特效播放层的重要配置数据源，不是资源文件解码器。
- SetWeaponOrder从weapon.ord读取固定长度帧排序数组，但未检查ReadFile返回的实际字节数；CSprite::InitSpriteInfo没有清空m_bWOrder。Android移植应将文件读取长度校验、默认排序策略和动作配置数据分离，避免未初始化字节影响装备帧映射。
- 本轮常规阅读新读2个文件；大文件专项新增复读行数0，Interface.cpp专项累计仍为1960/1960。


## SpriteInfo 与 SprDfn 配置层交叉分析（2026-12-10 11:20 UTC）
- SpriteInfo提供人物/怪物的基础动作帧布局：人物3类、每类2640帧、33动作；怪物5类、每类约400/480帧区间、9动作。每项保存起始帧、帧数、跳帧、延迟和反向标记。
- SprDfn则提供另一套CSprite动作/效果表，涵盖更多英雄/怪物/NPC、武器帧排序及特效属性。两者职责重叠但数据模型不完全相同，必须追踪实例与调用方，不能直接合并或认定其中一个是另一个的替代。
- SpriteInfo::Init清零怪物数组时错误使用人物数量3，而怪物数组实际有5项；后2项不会被清零。后续SetMonSpriteInfo会写入5种怪物配置，但在配置完成前可能暴露未初始化字段。
- 本轮大文件专项复读新增0行；继续保留Interface.cpp专项1–1960/1960完成状态。常规阅读新读2文件，不计入专项复读。


## ObjectPlayer.cpp 专项复读（2026-12-10，1401–1750）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取1401–1750，共350行。该范围不在此前专项记录的1–350、701–1400、2451–3211已读区间中；不把请求范围外行数计入。
- ServerGetTakeOnItem验证物品并检查槽位，写入角色装备索引，更新衣服/武器外观，重算能力，排队RM_ABILITY/RM_SUBABILITY，向客户端回SM_TAKEON_OK并广播RM_FEATURECHANGED；失败分支区分物品不存在与槽位不合法。ServerGetTakeOffItem仅在槽位索引匹配时清空装备、重算属性并回包。
- SendMapName/SendNewMap把地图文字名6bit编码后发SM_MAPDESCRIPTION/SM_NEWMAP；DayBright将内部亮度状态映射为0/1/2。Run先检查持续治疗副作用，再清理失效召唤物，最后调用CCharObject::Run。
- ServerGetButch验证目标距离和地图对象，再对死亡动物扣减肉质/皮革耐久，耐久归零时设置骨骼状态并广播RM_SKELETON，最后广播RM_BUTCH。
- SpellXY根据快捷键查找角色技能记录和CMagicInfo，处理长攻击/半月/烈火等切换技能，再检查MP、扣除法力、更新方向并广播RM_SPELL/RM_SPELL2，随后进入DoSpell效果分派。本段DoSpell跨越函数主体，需后续续读。
- 本轮大文件专项新增350行；该数独立于常规线，不改变文件完整阅读或理解率。


## ObjectPlayer.cpp 专项复读（2026-12-10，1751–2100）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取1751–2100，共350行。
- 本段处于DoSpell技能分派主体中段，覆盖治疗、强击/雷电、火球、火风/火焰穿透、护盾、地炎/爆裂、符咒消耗类技能、召唤神兽、杀 undead 和电光暴风等分支。技能分支根据技能等级、SC/MC属性和魔法配置计算威力；调用MagBigHealing、AddDelayProcess、MagPassThroughMagic、MagBubbleDefenceUp、MagMakeFireCross、MagBigExplosion、MagMakeDefenceArea、MagMakePrivateTransparent、MagMakeGroupTransparent、MagMakeHolyCurtain、MakeSlave等效果接口。
- 多个符咒技能先经CanUseBujuk校验，再扣除耐久并通过RM_DURACHANGE同步；召唤技能检查可用坐标或前方位置。DoSpell末尾发送RM_MAGICFIRE，并在技能等级未满时根据角色等级门槛增加训练值；TrainSkill支持快速训练倍率。
- 观察到需后续核验的逻辑点：多个技能分支对pTargetObject/目标合法性的检查不一致；火球分支此处直接排入延迟魔法，目标有效性可能在延迟消息处理中二次校验；杀不死系技能调用MagTurnUndead后无条件设置fTrain；技能训练阈值访问sNeed[btLevel]依赖等级索引范围；召唤兽race 94/161为硬编码ID。
- 本轮专项新增350行，独立于常规完整阅读统计；DoSpell函数及后续MakeSlave等函数尚未全部读完。


## ObjectPlayer.cpp 专项复读（2026-12-10，2101–2450）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取2101–2450，共350行。
- MakeSlave主体确认：AddCreatureSysop创建怪物后设置m_pMasterObject并加入主人召唤物链表；成功返回TRUE，失败返回FALSE。当前可见片段没有完成注释掉的等级/能力/生命补正和主人所有权时长设置，后续需核验创建函数默认值和召唤物清理逻辑。
- Operate先处理火焰攻击技能超时、地图事件传送，再调用Run；随后按延迟队列到期时间分派RM_MAGIC_LVEXP、RM_MAGHEALING、RM_DELAYMAGIC、RM_TRANSPARENT、RM_MAKESLAVE等。RM_DELAYMAGIC会在延迟生效时重新取目标、计算抗魔伤害并检查目标与施法坐标距离后发RM_MAGSTRUCK，解释了部分技能在Spell阶段未完全做目标距离验证的原因。
- 再处理玩家命令队列：CM_TURN/WALK/RUN/HIT/RIDE/SPELL均检查死亡状态并回GOOD/FAIL及tick；CM_TAKEONITEM/TAKEOFFITEM解码6bit数据后调用装备服务端处理函数。Walk/Run走WalkTo/RunTo；技能走SpellXY。
- 风险待核验：延迟消息中的pCharObject/pTargetObject生命周期及空指针；队列PopQ与PushQ并发同步；6bit解码返回长度写入szDecodeData前未见范围检查；Operate中某些命令消息字段/缓冲长度依赖上游约定；MakeSlave召唤物寿命参数在当前片段传入但未看到实际应用。
- 本轮专项新增350行，独立于常规阅读统计。


## ObjectPlayer.cpp 专项复读（2026-12-10，2451–2800）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取2451–2800，共350行。
- Operate队列后续覆盖吃药、快捷键变更、丢弃/拾取物品、屠宰；RM_LOGON向客户端发送角色登录、外观扩展、地图名和地图描述；聊天消息按不同RM类型映射为SM_HEAR/WHISPER/SYSMESSAGE/GUILDMESSAGE等，并将文本6bit编码。
- 观察者广播链路：RM_TURN/WALK/RUN向其他玩家发送移动消息和角色外观/状态；RM_HIT等攻击消息广播攻击者与坐标/动作；RM_SPELL/RM_SPELL2发送施法目标/效果和MagicID；RM_MAGICFIRE发送魔法效果位置/参数；RM_STRUCK/RM_STRUCK_MAG同步生命与受击信息。自身对象通常通过pCharObject!=this过滤，避免把自己的动作作为他人广播。
- 待核验：多处6bit解码/编码返回长度直接用于数组终止位置；发送缓冲区容量与消息长度依赖编码函数契约；CM_PICKUP要求角色坐标与请求坐标完全相同；BackBuffer/对象指针生命周期仍需跨模块检查。
- 本轮专项新增350行，独立于常规完整阅读统计。


## ObjectPlayer.cpp 专项复读（2026-12-10，2801–3150）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取2801–3150，共350行。
- 继续确认服务端广播消息：RM_RUSH/RM_PUSH对应冲刺/后退，但生成消息的核心分支被注释，当前路径仍SendSocket当前DefMsg，需核实DefMsg是否此前赋值，存在潜在未初始化/复用旧消息风险。RM_DISAPPEAR、RM_CLEAROBJECTS、RM_CHANGEMAP、RM_DOOROPEN分别同步对象消失、清除对象、地图切换与石门打开。
- 属性与状态同步包括RM_ABILITY、RM_SUBABILITY、RM_DEATH/RM_SKELETON、RM_LEVELUP、RM_HEALTHSPELLCHANGED、RM_FEATURECHANGED、RM_OPEN/CLOSEHEALTH、RM_SENDUSEITEMS、RM_SENDMYMAGIC、RM_DAYCHANGING、RM_CHARSTATUSCHANGED、RM_CHANGELIGHT等；物品展示/隐藏、耐久、负重、金币、经验、事件显示/隐藏也各自映射协议消息。
- RM_MAGSTRUCK/RM_MAGSTRUCK_MINE计算伤害并更新生命魔法值，再加入RM_STRUCK_MAG消息形成受击同步链。
- 待核验：RM_RUSH/RM_PUSH注释分支后DefMsg初始化来源；多处消息对象指针解引用；6bit编码长度及输出缓冲容量；地图切换时SendMapName与地图数据消息先后次序；对象清理与客户端生命周期。
- 本轮专项新增350行，独立于常规阅读统计。


## ObjectPlayer.cpp 专项复读（2026-12-10，3151–3209）
- 源文件SHA：b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162；本轮实际读取3151–3209，共59行，为文件尾部。
- 该尾段继续处理延迟/进程消息队列，包含RM_ITEMUPDATE（SM_ITEMUPDATE）、RM_USERNAME（SM_USERNAME）和RM_CHANGEFACE（SM_CHANGEFACE）等协议映射；文本/结构数据经6bit编码后发送。
- 每条消息处理结束时释放pszData并删除lpProcessMsg，体现该队列消息对象及其动态字符串由消费端负责清理的所有权约定。RM_CHANGEFACE还从角色对象读取Feature与Status构造CharDesc。
- 风险：编码函数返回nPos后直接写szEncodeMsg[nPos]='\\0'，需确认返回值在输出缓冲区范围内；RM_CHANGEFACE依赖pCharObject有效；队列清理路径需核验异常/提前退出时是否仍能释放。
- 本轮专项新增59行，独立于常规阅读统计；ObjectPlayer.cpp本轮专项尾段至EOF覆盖完成，但不代表整文件理解完成。


## Actor.cpp 专项分段复读（2026-12-10，965–1250）
- 源文件SHA：c48e1469fca7c528b8d6a12bd1f35d32610c01d8；本轮实际读取965–1250，共286行，属于此前专项未覆盖区间。
- 本段核验Actor收到角色描述包后解码CHARDESC，提取FEATURE和状态位，更新是否显示血条并调用ChangeFeature；用户名包解码名字并根据协议参数映射名字颜色；角色外观变化包拆分FEATURE并更新。
- 移动/动作消息：SM_WALK读取方向和光照、更新角色描述、切换怪物走路帧并启动移动；SM_TURN同步坐标/方向并处理特定怪物石化姿态；挖出/钻地动作设置反向帧与特殊魔法效果；死亡消息更新坐标/死亡状态并按怪物外观触发专属死亡魔法；后退消息反转移动方向并启动后退动画；受击消息更新HP比例、解码攻击者FEATURE并触发受击动作/怪物专属效果。
- 风险：OnHealthSpellChanged与OnStruck对MAXHP直接作除数，需防0；OnUserName以解码返回值写终止符，需核验解码长度上限；多个动作包依赖FEATURE/方向/帧配置有效；魔法对象new后加入列表的释放责任需追踪。
- 本轮专项新增286行，独立于常规阅读统计；该区间此前未覆盖，本轮不计入常规阅读/理解数量。


## Actor.cpp 专项分段复读（2026-12-10，1251–1550）
- 源文件SHA：c48e1469fca7c528b8d6a12bd1f35d32610c01d8；本轮实际读取1251–1550，共300行。
- 继续核验怪物受击后专属特效、攻击目标消息解码及动画触发；OnLighting/OnFlyAxe根据怪物外观编号创建不同魔法对象并设置攻击动作；OnHit按怪物外观创建死亡/攻击特效。
- StruckMsgReassign在角色包队列中清除旧SM_STRUCK受击包，避免过时伤害动画积压；UpdatePacketState仅在当前动作处于站立状态时弹出一条消息，按消息ID分派死亡、行走、转向、挖出/钻地、外观、血条、名字、受击、攻击、飞斧、闪电和骷髅动作，处理后释放消息包。
- LoadEffect从SpriteInfo取效果图像索引、帧区间、光照半径/颜色，并按方向偏移帧范围；需继续阅读函数尾部及调用方。
- 风险：UpdatePacketState对未知消息直接忽略但仍释放；StruckMsgReassign清理受击包可能影响视觉反馈顺序；魔法对象new后的生命周期依赖列表；解码目标坐标/ID需要校验。
- 本轮专项新增300行，独立于常规阅读统计。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：1551–1850（300行）

- `LoadEffect`尾部按效果图像类型（MAGIC/MONMAGIC）和帧区间逐帧调用纹理管理器 `AddTextr`，成功后返回TRUE。
- `DrawEffect`仍直接依赖Direct3D 7：BeginScene/EndScene、保存并恢复WORLD矩阵、按当前效果帧选WIL图像、构建平移/缩放矩阵、取纹理并绘制TRIANGLESTRIP；混合状态通过SetBlendRenderState/ResetBlendenderState控制。
- 普通效果与剑气效果分别计算动态光环半径，并写入LightFog；渲染失败返回E_FAIL。移植时需把场景/矩阵/纹理/混合状态纳入统一GPU渲染批次，避免Actor内部BeginScene破坏单一渲染窗口的批处理边界。
- `UpdateMotionState`按nLoopTime累计帧延迟；死亡动画锁定末帧；移动期间优先UpdateMove并处理消息；非移动期间推进动作帧、播放动作音效、清理位移/特效状态并回到站立帧；石化状态下对指定外观触发特殊出现帧。
- `UpdateMove`在本段开头处理WALK/PUSHBACK，按bIsMoveTime决定推进；函数尚未读完，下一轮从1851继续。
- 待核验：效果帧与动作帧差值是否可能越界；纹理缓存缺失时的绘制行为；DrawEffect的设备场景嵌套/状态恢复风险；UpdateMove插值终止与坐标提交。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：1851–2150（300行）

- `UpdateMove`在移动动画帧达到 `m_dwEndFrame-m_bMoveNextFrmCnt` 且尚未提交位置时调用 `SetMoved`，通过 `m_bIsMoved`防止重复提交；帧推进受后退帧数及消息加速标志影响。动作结束时清理像素/格偏移、特效帧和后退状态，重置移动标志并切回站立动作；动作未结束时按普通移动或击退分别调用 `SetMoving`/`SetBackStepMoving`。
- `DrawActor`可根据地图视口起点、视口像素偏移、逻辑格坐标和动作插值偏移计算屏幕坐标；根据反向/后退状态映射当前动画帧；从WIL帧元数据读取绘制偏移、尺寸、阴影类型和阴影偏移。
- Actor可见区域矩形 `m_rcActor`同时决定目标命中区域 `m_rcTargetRgn`，大于格尺寸时将目标区域收缩居中，说明点击/攻击命中不是简单使用逻辑格矩形。
- 阴影优先尝试独立怪物阴影资源（图像索引加 `_MAX_MONSTER_IMAGE`）；缺失时由主精灵帧和阴影参数计算阴影。支持AlphaBlend、死亡阴影、焦点透明度变化；角色主体经 `DrawWithEffected` 绘制，随后调用 `DrawEffect`。
- `DrawHPBar`使用界面WIL索引2/3绘制底条和按百分比裁切的血量条；`DrawName`按Actor矩形中心对齐名字并绘制黑色描边。
- 风险：透明度范围判断写成 `<0 && >100`，逻辑上永远不成立；HP百分比通过FLOAT转换后除以100，当前代码不是整数除法；独立阴影索引越界/资源缺失路径；Actor矩形与命中矩形的像素边界规则需Android输入命中一致复刻。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：2151–2450（300行）

- 玩家聊天气泡按文本宽度拆行，持续时间超过3000ms后清空聊天内容与分行缓存；单行居中，多行按固定14像素行距排布。
- 聊天气泡底板使用Direct3D 7单独BeginScene/EndScene，保存/恢复WORLD矩阵，设置材质透明度与Alpha混合状态绘制四边形，再用BackBuffer文字绘制各行。与Actor特效绘制相同，存在在对象内部开启场景、改变全局设备状态的架构耦合。
- `CNPC::DrawActor`按地图视口、格坐标和像素偏移计算NPC屏幕位置；从WIL帧元数据取得精灵偏移、尺寸、阴影类型与阴影偏移；由实际精灵矩形居中收缩出目标命中矩形。
- NPC绘制支持阴影、透明渐变、焦点透明度变化和DrawWithEffected主体绘制；透明度边界检查仍使用 `<0 && >100`，条件永远不成立。
- `CNPC::OnTurn`读取坐标、方向和光照大小后刷新角色描述并切站立帧；`OnHit`更新坐标并切受击帧。
- `CNPC::UpdatePacketState`从站立状态开始处理消息，本段到函数分发逻辑中段，下一轮继续。
- 风险：聊天文本分割后的sscanf目标数组长度/终止符依赖上游；聊天底板改变D3D全局状态；NPC帧索引和阴影元数据缺失路径；透明度检查逻辑错误；NPC命中矩形需与Android触控/选中逻辑一致。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：2451–2750（300行）

- `CNPC::UpdatePacketState`在消息队列非空时弹出一条消息；队列积压达到3条设置加速标志；按SM_OPENHEALTH、SM_CLOSEHEALTH、SM_CHANGELIGHT、SM_USERNAME、SM_CHANGENAMECOLOR、SM_HEALTHSPELLCHANGED、SM_TURN、SM_HIT分发，处理后释放消息对象。
- `CNPC::UpdateMotionState`按延迟推进当前帧，调用UpdatePacketState，并在到达末帧后回绕到起始帧，行为与玩家Actor的移动/消息优先逻辑不同。
- `CHero::InitActor`先调用基类初始化，再清空扩展外观、头发/武器/坐骑图像指针、动作帧和矩形状态。
- `CHero::Create`先调用CActor::Create，随后当前代码强制把坐骑置0、服装颜色和头发颜色设为0xFF；FEATUREEX的memcpy被注释。按性别选择男女头发与武器图像组，校验头发/武器/坐骑编号后绑定对应图像资源。
- `PlayActSound`按受击动作帧、武器编号、性别、攻击动作类型及半月/二段剑气状态映射音效编号；说明动作帧事件与音效并非独立定时，而是由当前动作帧驱动。
- 风险：NPC队列每次只处理一条且拥塞时改变动作推进节奏；消息释放必须覆盖未知消息；CHero::Create忽略传入FEATUREEX并强制外观扩展值，可能导致坐骑/染色数据无法还原；性别值非法会在创建部分资源后返回FALSE，需确认调用方回收；音效映射需按帧同步移植。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：2751–3350（600行）

- 2751–约2850：补齐CHero动作音效映射；当前实际播放Actor音效的调用被注释。ShowShield依据状态位选择护盾帧（受击850系/普通853系），从Magic图像组取帧、加入纹理缓存并通过D3D billboard绘制，随后重置混合状态。
- CHero::UpdateMove按动作类型分别推进普通/骑马行走奔跑、冲刺和后退帧；在动作到达移动触发帧时SetMoved；动作结束时清空位移偏移和技能特效状态，按是否骑马/战斗模式切回站立或攻击待机。
- OnCharDescPacket/OnFeatureChanged/OnCharStatusChanged解码6bit角色描述或FEATURE，更新状态位、血条显示和外观；OnRush/OnBackStep直接更新坐标并设置冲刺/击退动作。
- OnDeath、OnWalk、OnRun、OnTurn根据消息字段和6bit编码更新坐标、方向、光照、FEATURE、坐骑动作及死亡状态。OnTurn还可解析扩展外观和名字颜色。
- OnStruck更新HP/最大HP/百分比、受击动作及部分怪物专属命中特效；OnHit按协议消息ID选择半月、烈火、刺杀等攻击动作并预加载对应技能特效。
- OnMagicFire按技能ID创建雷电或火焰投射物/魔法流，目标ID由6bit数据解码；火焰路径按8方向计算逐格推进。
- 风险：HP百分比计算存在最大HP为0的除零风险；OnTurn使用strlen判定编码尾部长度，需核对协议缓冲区终止符；ShowShield改变设备材质/混合状态，需确保统一状态恢复；OnMagicFire需核对魔法对象失败路径、目标ID长度及投射物生命周期；移动触发帧、位移偏移清理和骑马状态切换必须与帧数据同步移植。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：3351–3650（300行）

- `CHero::OnMagicFire`按技能ID创建雷电、火焰、护盾及普通魔法对象；火焰/雷电流根据8方向计算逐格目标，分别加入普通魔法列表或地面魔法列表；当前魔法ID写入角色状态。
- `CHero::OnSpell`读取目标格与技能ID，计算朝向，按技能类型加载有方向或无方向效果，配置部分技能效果帧长度，设置战斗/特效状态，并将动作切为SPELL1或SPELL2。
- `CHero::UpdatePacketState`仅在站立、攻击待机、骑马站立或特定SPELL1末段允许弹出消息；按协议ID分派坐下/砍伐、外观、状态、血条、光照、名字、冲刺、后退、死亡、行走、奔跑、转向、受击、攻击、魔法和施法。每次最多处理一条并释放消息。
- `CHero::UpdateMotionState`推进战斗计时、混合计时、护盾帧和动作帧；死亡后锁定死亡末帧；UpdateMove优先处理移动，否则按动作延迟推进帧、播放动作音效、推进施法特效；消息积压时临时将动作延迟减半；施法效果未完成时会将角色动作帧回退到倒数帧等待效果完成。
- 风险：技能ID从编码字符串直接atoi，需校验非法值；UpdatePacketState在动作门控状态下处理消息可能造成队列延迟；m_wDelay减半策略及何时恢复需结合动作切换路径核验；SPELL1/SPELL2等待特效时回退动作帧，移植时不可只按固定帧率线性播放；魔法对象创建后加入不同列表，必须保持各列表生命周期和更新顺序。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：3651–3950（300行）

- 技能动作结束时清空当前效果帧、效果起止帧、特效启用标志及剑气标志，恢复默认施法帧计数，并按是否骑马/战斗模式切回站立、攻击待机或骑马站立。
- `CHero::ChangeFeature`先调用基类更换主体外观，再保存FEATUREEX；对头发、武器、坐骑编号做范围回退；按性别选择男女头发和武器图像组，按装备编号绑定图像资源指针。非法性别返回FALSE。
- `CHero::DrawActor`先将格坐标、视口起点、视口像素偏移及角色ShiftPixel合成为屏幕坐标；按当前动作帧计算坐骑、武器、主体和头发各自独立的WIL帧索引，并读取每帧元数据偏移/宽高/阴影信息。
- 主体精灵矩形用于绘制；目标命中矩形会在精灵过宽/过高时居中收缩到格子范围加容差，说明点击/选中区域不等于完整透明精灵矩形。
- 绘制阴影前先准备装备各层矩形；武器、坐骑和主体分别调用带阴影Alpha混合的绘制路径，死亡状态下武器不画阴影、坐骑阴影使用偏移坐标。当前段落在主体阴影绘制中途结束，下一段继续分析主体、头发、武器、坐骑最终合成次序。
- 风险：坐骑矩形SetRect的right参数误用m_shScrnPosX + shPY + width（应高度方向/坐标需核对）；外观切换非法性别返回前已覆盖FEATUREEX及部分状态；图像索引公式依赖资源帧布局常量和装备编号分组；命中区域收缩规则需原样复刻；阴影绘制改变混合状态和颜色需检查恢复。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：3651–3950（300行）

- 技能动作结束时清空当前效果帧、效果起止帧、特效启用标志及剑气标志，恢复默认施法帧计数，并按是否骑马/战斗模式切回站立、攻击待机或骑马站立。
- `CHero::ChangeFeature`先调用基类更换主体外观，再保存FEATUREEX；对头发、武器、坐骑编号做范围回退；按性别选择男女头发和武器图像组，按装备编号绑定图像资源指针。非法性别返回FALSE。
- `CHero::DrawActor`先将格坐标、视口起点、视口像素偏移及角色ShiftPixel合成为屏幕坐标；按当前动作帧计算坐骑、武器、主体和头发各自独立的WIL帧索引，并读取每帧元数据偏移/宽高/阴影信息。
- 主体精灵矩形用于绘制；目标命中矩形会在精灵过宽/过高时居中收缩到格子范围加容差，说明点击/选中区域不等于完整透明精灵矩形。
- 绘制阴影前先准备装备各层矩形；本段后续代码确认主体阴影、坐骑、武器、主体、头发按不同条件合成，武器绘制层级由`m_bWOrder`逐帧决定；随后绘制特效与护盾，并按角色光照半径写入LightFog。由此可知装备层序是逐帧数据驱动，不可固定成“武器永远在角色前/后”。
- 风险：坐骑矩形SetRect的right参数疑似误用`m_shScrnPosX + shPY + width`，应高度方向/坐标核验；外观切换非法性别返回前已覆盖FEATUREEX及部分状态；图像索引公式依赖资源帧布局常量和装备编号分组；命中区域收缩规则需原样复刻；主体阴影透明度判断存在`<0 && >100`永不成立的条件缺陷；阴影绘制改变混合状态和颜色需检查恢复。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：3951–4250（300行）

- 本段继续确认`CHero::DrawActor`的最终合成：坐骑先画；武器是否先于主体绘制由当前帧的`m_bWOrder`决定；随后主体、头发、另一层武器依次绘制；最后绘制技能特效与护盾，并将角色光照半径写入LightFog。
- `CMyHero::InitActor`在基类初始化后清空旧坐标/方向、战斗与移动锁计时、魔法延迟、职业/金币字段、输入锁/动作锁/战斗模式和地图指针，并清零能力结构。
- `CMyHero::DestroyActor`先销毁基类Actor，再逐个弹出并释放优先消息队列中的残留包，最后重新初始化；`Create`先清空能力数据，再委托`CHero::Create`创建角色资源。
- `SetMapHandler`保存地图处理器指针；`OnHealthSpellChanged`开始更新HP、最大HP、MP及HP百分比，本段末尾尚未完整覆盖后续逻辑。
- 风险：DrawActor透明度边界条件`bOpaRate < 0 && bOpaRate > 100`永远不成立；能力/状态清零顺序需确保重入时无遗留；消息队列清理只释放弹出成功的对象；HP百分比计算必须处理最大HP为0。


## 本轮专项复读（2026-12-10 UTC）

### GameProcess/Actor.cpp：4251–4550（300行）

- `CMyHero::UpdatePacketState`先检查优先消息队列，死亡消息可绕过普通动作门控立即处理；普通消息队列仅在站立、攻击待机、骑马站立或特定SPELL1末段消费，每帧最多处理一条。队列积压达到3条时启用消息加速标志。
- `SM_STRUCK`更新HP/最大HP并触发受击；`SM_RUSH`、`SM_BACKSTEP`保存旧坐标/方向，执行动作后检查角色是否仍处于地图视口中心，不在中心则调整地图起点并加载新地图缓冲。
- `SetOldPosition`回滚位置和方向，并根据是否骑马恢复站立帧，成功后解除输入锁和动作锁。
- `CheckMyPostion`将主角逻辑坐标与视口中心格比较；`AdjustMyPostion`通过`SetStartViewTile`和`LoadNewMapBuffer`移动地图视口。
- `SetMotionState`处理玩家走/跑：先检测下一步路径上的门，必要时发送开门请求；随后发送CM_WALK/CM_RUN，锁定输入与动作，保存旧位置/方向，设置动作帧和移动速度并滚动地图。由此可见本地移动是服务器请求驱动，动作和地图滚动在请求发出后立即开始，失败/回滚另走旧坐标恢复路径。
- 风险：优先队列只特殊处理死亡包，其他优先包在本段路径需确认是否会丢弃；走跑门检测循环与最终发送目标`lpptPos`之间的关系需要核验；`m_pxMap`空指针保护未见；滚屏距离依赖当前帧差与速度，Android应保留逻辑格移动与像素插值分离。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：4551–4850（300行）

- 主角攻击分支在可命中目标且CanNextHit()成立时锁定动作/输入，保存旧坐标与方向并开启战斗模式；按技能状态选择ERGUM远程剑气、烈火、野蛮/强化攻击、半月或普通攻击，分别加载特效并发送CM_LONGHIT、CM_FIREHIT、CM_POWERHIT、CM_WIDEHIT或CM_HIT。
- SPELL1/SPELL2分支向服务端发送施法消息，保存旧位置/方向并锁定输入/动作；根据技能ID加载对应特效资源，设置部分技能的效果帧计数，再设置动作帧。动作帧与效果帧存在等待/同步关系，不能只以动画帧播放完成作为施法结束。
- 坐下动作保存旧状态并发送CM_SITDOWN；角色站立/骑马站立时若方向变化则发送CM_TRUN并锁定输入。
- UpdateMotionState累计动作锁、战斗模式和混合延迟；死亡动作到末帧后置死并锁定；UpdateMove优先于普通动作帧推进，移动时处理消息后返回；非移动时推进护盾动画、角色动作帧、音效及施法特效帧。
- 风险：攻击技能发送前依赖目标格指针与CanNextHit；各技能MP门槛和技能计数必须与服务端协议一致；发送包后动作锁定需结合后续确认/回滚逻辑验证；死亡状态直接固定末帧；移动更新优先级会影响消息队列处理时机。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：5151–5450（300行）

- `CMyHero::UpdateMove`在冲刺/后退/走路/跑步动作结束时，提交地图移动瓦片缓冲，清除移动速度、像素偏移与瓦片偏移，检查主角是否仍处于视口中心，不满足则调整地图视口；随后根据仍按住的鼠标键重新触发移动/攻击输入。
- 普通走路和跑步均由动作帧推进决定何时调用`SetMoved`，移动中每帧通过`ScrollMap`计算视口偏移；冲刺/后退使用各自的帧计数推进。
- 发现跑步结束分支调用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二个参数重复传入X而不是Y，疑似明确坐标参数错误；需与地图函数定义和运行效果交叉验证。
- `CMyHero::DrawActor`将主角屏幕坐标固定为角色中心偏移，再按是否怪物委托`CActor::DrawActor`或`CHero::DrawActor`，形成主角居中、地图滚动的显示策略。
- 风险：移动结束直接清除偏移前必须保证地图缓冲已提交；重复输入依赖鼠标持续按下状态，Android触控需改为持续指针状态而非逐帧伪造点击；跑步瓦片缓冲Y参数疑似误传。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：4851–5150（300行）

- 补齐主角与怪物两套UpdateMotionState的动作结束状态机：动作末帧根据当前动作类型清理输入锁/动作锁、技能效果帧和剑气标志；普通玩家站立/骑马站立恢复后重新读取鼠标持续按下状态并派发移动或攻击。
- SPELL1/SPELL2在动作末段会等待效果帧达到技能要求后才允许结束；技能动作未完成时回退到倒数帧等待。动作锁超时只清除motion lock，旧坐标恢复调用仍被注释，说明本地预测动作的回滚并非此处自动完成。
- `UpdateMove`按玩家/怪物、走跑/骑马/冲刺/击退分别推进动作帧；移动触发帧调用`SetMoved`，地图滚动与逻辑格位移由动作帧驱动。该函数在本段进入玩家移动分支，后续收尾在5151–5450。
- 风险：动作锁超时不执行SetOldPosition；输入持续状态依赖Win32鼠标键轮询，Android需用触摸按压状态机替代；技能效果帧差使用无符号帧计数，需确保起止帧初始化与清零完整。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：5451–5750（300行）

- `CalcDirection`依据目标相对主角的X/Y差计算向量长度，再按四个象限与cos阈值细分为8方向；方向映射顺序为上、右上、右、右下、下、左下、左、左上。
- `GetPosMouseToTile`用地图视口起始瓦片坐标、视口起点偏移和单元格宽高将屏幕坐标换算为地图瓦片坐标；需注意函数在地图指针为空时未初始化返回POINT。
- `CanNextHit`以角色等级、攻击速度和手部负重计算攻击间隔；`CanWalk`受上次施法时间和PK延迟约束；`CanRun`还检查当前HP和最近受击时间。
- `OnLButtonDown`先让界面处理点击，再检查混合延迟、动作锁、输入锁和待处理消息；随后计算目标瓦片/方向，按Shift强制攻击、Alt切割、目标距离、目标ID与地图可通行性决定攻击、走路、骑马走路或站立；遇障碍时遍历方向寻找可走路径。
- Android触控适配需拆分UI命中测试、世界坐标到瓦片换算、方向量化、路径选择和动作请求；摇杆应输出持续方向/目标，而不是把每帧触摸当成鼠标点击。风险包括空地图指针、POINT未初始化，以及OnLButtonDown路径中多处依赖m_pxMap非空。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：5751–6050（300行）

- 延续左键输入的障碍绕行逻辑：枚举八方向，筛选可通行相邻瓦片，选择与点击目标距离较小的方向，再发起一格步行动作。
- `OnRButtonDown`先检查动作混合延迟、动作锁/输入锁和待处理网络消息；将鼠标位置转换为目标瓦片并计算方向。目标在邻近范围时只转向；否则按奔跑许可、是否骑马和地图通行性选择步行/跑步/骑马步行/骑马奔跑。普通角色跑步前方需连续两格可通行，骑马需连续三格；受阻时退化为邻格方向搜索。
- `SetMagic`根据当前技能ID分组：突进类使用专门动作并受上次突进时间限制；一组技能进入SPELL1，另一组进入SPELL2，并更新施法时间/魔法延迟；火剑、半月、烈火剑法等部分技能通过客户端Socket直接发送施法消息。
- 对Android触控的意义：左键点击式寻路与右键跑步是离散命令，不足以直接形成虚拟摇杆；应复用八方向/可通行判断，但由触摸持续向量驱动方向与连续移动请求，并统一处理锁、队列和技能动作冲突。
- 待核验：障碍搜索中比较距离的局部变量是否在每次候选遍历前正确重置；跑步的连续瓦片通行检查与目标瓦片输出是否一致；技能动作本地播放与网络施法消息的先后顺序。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：6051–6350（300行）

- `SetMagic`尾部按技能类别更新`m_dwLastMagicTime`，用于攻击施法期间限制断线；当目标是玩家角色时，设置随机的PK动作延迟（300–1400ms区间）。
- `OnKeyDown`将F1–F8映射为数字技能快捷键，从状态窗口按键位取技能；先检查施法冷却，再根据鼠标/当前目标位置计算八方向，检查MP是否满足`10 + bDefSpell`，满足后设置当前技能ID并调用`SetMagic`，不足则显示魔法不足提示。
- 空格键轮换多种近战攻击动作类型（单手/双手/长枪/旋风/踢击等），循环回初始动作。
- Android移植应将键盘快捷键改为可配置触控技能栏，将施法冷却、MP校验、目标选择、朝向和技能动作作为独立步骤；攻击动作选择应成为角色战斗配置状态，而非依赖PC空格键。
- 待核验：`m_dwLastMagicTime`在断线判定中的实际消费点；技能键位与UI快捷栏存储映射；技能释放消息是否有统一的服务端确认/失败回包。



## 专项行数核验更正（2026-12-10 UTC）

重新按精确行区间核验 `Actor.cpp`：请求6051–6163实际返回112行；请求6164–6276返回空内容，说明文件在该处已结束（可读尾段为6051–6162，共112行）。此前把6051–6350登记为300行是错误的，本次更正为**112行**，不得计作300行。该段包含SetMagic尾部与OnKeyDown快捷键施法逻辑。此前专项累计应相应扣减188行；其余区间仍以各自实际回传行数为准。


## 2026-12-10 06:07 UTC 专项区间复核（不重复累计）

### LegendOfMir2_Client/GameProcess/Actor.cpp：6051–6162

本轮重新从参考仓库读取该区间，实际返回112行，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。与此前更正一致：文件在6162行结束，6051–6162是可读尾段；6163行以后无内容。复核确认本段覆盖SetMagic尾部的攻击施法断线延迟/玩家目标PK动作延迟，以及OnKeyDown的F1–F8技能快捷键、冷却检查、目标方向、MP门槛和SetMagic调用。此为已读区间复核，不作为新增专项行数，避免重复计数。


## 2026-12-10 06:10 UTC 专项复读：GameSvr/ObjectPlayer.cpp 2801–3100

本轮从参考仓库重新读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 指定区间，源文件SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，覆盖2801–3100，共300行。该文件此前已完成常规线全文件阅读；本次属于独立专项复读，不改变常规阅读/理解计数。

本段主要是玩家对象内部消息到客户端协议的序列化/发送分派：
- RM_RUSH/RM_PUSH映射为SM_RUSH/SM_BACKSTEP；RM_DISAPPEAR、RM_CLEAROBJECTS、RM_CHANGEMAP、RM_DOOROPEN分别发送对应场景消息。
- RM_ABILITY/RM_SUBABILITY发送角色基础/次级属性；RM_DEATH/RM_SKELETON携带角色外观与状态；RM_LEVELUP连续发送升级、属性和次级属性。
- RM_HEALTHSPELLCHANGED、RM_FEATURECHANGED、RM_OPENHEALTH/CLOSEHEALTH、RM_SENDUSEITEMS、RM_SENDMYMAGIC等负责状态、外观、装备和技能同步。
- RM_MAGSTRUCK在伤害大于0时扣减并更新HP/MP，再入队RM_STRUCK_MAG；RM_DIGUP/DIGDOWN、RM_ITEMSHOW/HIDE、RM_DURACHANGE、RM_WEIGHTCHANGED、RM_GOLDCHANGED、RM_WINEXP等负责动作与物品/经济状态广播。

专项关注：多个分支把结构体编码为6-bit文本并写入固定szEncodeMsg，必须核对编码函数的返回值是否可能超过缓冲区、是否保证终止符空间；RM_CHANGEMAP直接访问m_pMap成员，调用前置条件必须确保地图对象有效；死亡/挖矿/物品展示等分支从消息对象取指针和字符串，需追踪消息节点生命周期与pszData所有权。当前片段只确认分派和序列化语义，不据此推断完整服务端状态处理已理解。


## 2026-12-10 06:14 UTC 专项复读：GameSvr/ObjectPlayer.cpp 3101–3209

本轮从参考仓库读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。请求区间3101–3211，但工具实际返回109行，因此只登记实际覆盖的3101–3209，不把请求范围差额计入。该文件已在常规线完整阅读，本段只计专项复读。

本段补全消息分派尾部：RM_HIDEEVENT发送SM_HIDEEVENT；RM_CHANGENAMECOLOR从角色对象读取名字颜色；RM_FLYAXE/RM_LIGHTING把目标坐标/标签编码到MsgBodyWL并发送；RM_ITEMUPDATE/RM_USERNAME编码pszData字符串；RM_CHANGEFACE组合角色Feature与Status发送SM_CHANGEFACE。switch结束后统一delete[] pszData并delete消息节点，确认此分派路径对pszData采用数组释放约定。

风险：多处分支将编码返回位置nPos直接写入szEncodeMsg[nPos]，未见本段对负值或容量边界的防护；RM_CHANGENAMECOLOR、RM_CHANGEFACE等直接解引用pCharObject，部分仅检查lParam而未检查pCharObject；RM_FLYAXE/RM_LIGHTING将lParam3解释为角色指针，需核对消息生产者是否始终传入有效对象；pszData统一delete[]要求所有生产者均以new[]分配，必须追踪跨线程消息所有权。


## 2026-12-10 06:20 UTC 专项复读：GameSvr/ObjectPlayer.cpp 1451–1750

本轮从只读参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 重新读取该区间，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。该文件已完成常规线全文件阅读，本次仅计专项复读。

本段覆盖玩家装备卸下、地图描述/新地图发送、玩家周期Run与召唤物清理、剥取尸体、玩家技能施放：
- ServerGetTakeOffItem按装备槽与物品索引清空装备记录，更新衣服/武器外观，重算属性并发送成功/失败响应，同时排入属性和外观同步消息。
- SendMapName/SendNewMap仅在m_pMap有效时发送地图描述/地图名、玩家坐标、亮度与地图系列。
- Run检查恢复治疗是否导致死亡，清理已死亡、幽灵或失去主人关系的召唤物，再调用基类Run。
- ServerGetButch在范围与地图对象有效性检查通过后处理尸体肉质/皮革耐久，耗尽后转骷髅并广播RM_SKELETON。
- SpellXY按快捷键取得技能记录与技能配置；部分技能切换远程/半月/火剑开关并发送命令，其余技能先扣MP、更新HP/MP，确定目标方向和Spell/Spell2动作，再调用DoSpell；DoSpell按技能ID分派治疗、探测等具体效果。

专项关注：ServerGetTakeOffItem直接以wWhere索引装备数组，需核对调用方范围约束；ServerGetButch解引用m_pMap前仅在对象有效性调用处间接依赖地图存在，需确认生命周期；SpellXY将整数nTargetObj强转为CCharObject指针，协议/调用者必须保证指针来源与有效期；技能流程在执行具体DoSpell前已扣MP，失败分支是否返还资源需继续核对。

## 2026-12-10 07:34 UTC 专项复读：GameSvr/ObjectPlayer.cpp 1151–1450

本轮从只读参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 读取`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 1151–1450，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。该文件已在常规线完整阅读，本段只计超大文件专项复读，不计常规新增文件/行数。

- 玩家对象初始化从角色记录恢复坐标、方向和地图；地图有效时将对象加入地图，排入登录、转向、基础/次级属性、昼夜、装备和技能同步消息，并重算等级与能力。
- `DoRideHorse`当前实现直接返回FALSE，骑马状态切换在此服务端对象路径中未实现（旧逻辑被注释）。
- `MakeFeature`从用户角色记录组装性别、衣服、头发、武器和坐骑外观字段。
- `CheckTakeOnItem`按装备槽校验性别、负重和等级/攻击/魔法/道术需求；`ServerGetTakeOnGenItem`与`ServerGetTakeOnItem`按物品索引查找物品，将索引写入角色装备槽，重算属性并排队属性与外观同步，向客户端返回成功/失败消息。
- 风险：装备槽参数`wWhere`直接用于`szTakeItem[wWhere]`，本段未见范围检查；`nStdIndex`直接索引标准物品表，依赖上游合法性；对象初始化仅在地图查找成功后排入登录和属性消息，地图缺失时后续对象状态如何处理需追踪调用方；骑马接口当前恒失败，不能把客户端骑马动作视为服务端已支持。


## 2026-12-10 11:33 UTC 专项复读：GameSvr/ObjectPlayer.cpp 851–1150

参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。读取`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`第851–1150行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。该文件已在常规线完整阅读，本段只计专项复读，不计常规新增文件/行数。

- 本段前半部分是玩家属性重算尾部：遍历装备槽读取标准物品属性、累加手持/穿戴负重和武器强度；根据隐身状态切换角色状态消息；根据右手物品耐久更新照明范围；合并装备附加属性与基础HP/MP/AC/MAC/DC/MC/SC，并应用防御/魔防状态加成。
- `ServerGetMagicKeyChange`按魔法ID遍历角色魔法列表并更新快捷键。
- `SendMyMagics`将角色魔法列表编码为6-bit消息负载，构造`SM_SENDMYMAGIC`后发送。
- `SendBagItems`分别遍历普通物品和通用物品，生成客户端物品结构并6-bit编码，以斜杠分隔，最终发送`SM_BAGITEMS`；消息参数包含玩家对象指针值和普通/通用物品总数。
- `RecalcLevelAbilitys`按职业（道士、法师、战士）和等级计算最大HP/MP、负重、穿戴/手持负重以及DC/MC/SC/AC/MAC成长，并将当前HP/MP限制到新上限。

专项风险：装备记录的`nStdIndex`直接索引标准物品表；`SendBagItems`对编码器返回长度和每次追加分隔符/终止符的剩余容量保护不足，需核验编码器是否保证永不超界；`SendMyMagics`也依赖编码器对4096字节缓冲的容量约束；`SendBagItems`对前缀名使用strcpy，目标字段容量依赖数据源约束；属性累加存在BYTE/WORD字段溢出可能，需结合结构体类型和服务端数值范围继续核验。


## 2026-12-10 12:08 UTC 专项复读：GameSvr/ObjectPlayer.cpp 551–850

参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。读取`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`第551–850行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。本文件已在常规线完整阅读，本段只计专项复读。

- `WeightChanged`从用户记录重算背包重量并排队重量变化消息。
- `Whisper`按目标角色名查找玩家，构造“发送者=>消息”后向目标对象排队私聊；目标不存在时生成系统提示。此实现未见旧Pascal逻辑中的玩家是否在线、是否屏蔽私聊等完整策略。
- `CalcGetExp`按玩家与目标等级差削减经验，经验最低为1。
- `WinExp`累计经验，达到升级阈值后扣除一次MaxExp、等级加1并调用HasLevelUp；若一次经验跨越多个等级，本段只看到单次if而非while，需要结合调用约束确认是否可能漏升多级。
- `HasLevelUp`更新MaxExp、重算等级属性与总属性，并排队等级提升消息。
- `RecalcHitSpeed`重置攻击技能指针和攻击参数，遍历玩家魔法记录，按技能等级登记烈火、半月、刺杀、攻杀等技能指针与攻击增益；道士职业基础速度加3。
- 本段末尾进入`RecalcAbilitys`，后续属性重算细节位于下一段。

风险：`Whisper`将发送者名和消息拼接进512字节栈缓冲区，未见长度上限；目标不存在分支的memmove长度依赖输入字符串；`WinExp`只用if处理升级一次，跨级经验可能不完整；`RecalcHitSpeed`中的攻击技能计数由技能等级计算后用于rand取模，需确认技能等级范围保证计数非零。


## 2026-12-10 UTC 专项复读：GameSvr/ObjectPlayer.cpp 251–550

参考仓库：`legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮实际读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 251–550，共300行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。该文件常规线此前已完整阅读，本段只计大型文件专项复读。

- 前段补全消耗物品后的技能状态开放：若角色拥有ERGUM或Banwol技能记录且对应开关未启用，则开放远程/范围攻击并向客户端发送`+LNG`/`+WID`控制短码；随后发送`SM_EAT_OK`或`SM_EAT_FAIL`。
- `SendAddItem`根据MakeIndex首字符区分普通装备与通用物品，分别从标准物品表生成客户端结构，复制MakeIndex、耐久和前缀名，再进行6-bit编码并发送`SM_ADDITEM`。
- `PickUp`从当前地图格取地面物品。金币路径先从地图移除，再增加金币；增加失败时重新放回地图。普通物品路径检查背包空间、移除地图对象、调用`UpdateItemToDB(_ITEM_ACTION_PICKUP)`，成功后发送隐藏地面物品消息并将物品记录加入背包。
- `UpdateItemToDB`根据MakeIndex判断临时/未编号物品并走DB消息通道；已编号物品按CREATE/THROW/PICKUP/UPDATE拼装SQL更新语句。当前CREATE SQL主体被注释，其他更新语句使用`sprintf`拼接字符字段和物品属性。

专项风险：
1. `SendAddItem`把6-bit编码返回值直接作为`szEncodeMsg[nPos]`终止符位置，需确认编码器在输出不足时如何报告，且是否保证nPos小于256。
2. `PickUp`在数据库更新失败时，普通物品分支没有看到将已移除的地面物品重新放回地图的恢复路径；需核对UpdateItemToDB的返回语义及失败处理是否由外层承担。
3. `UpdateItemToDB`多处使用固定1024字节SQL缓冲区和`sprintf`，且UPDATE分支直接拼接角色名/前缀名等字符串；需验证字段长度、转义与数据库执行接口的边界。
4. 6-bit编码后追加用户ID、角色名和斜杠时，未见对`szEncodeMsg2`剩余容量进行显式校验；复制/拼接长度依赖输入字段上限。
5. MakeIndex和标准物品索引直接参与数组访问/记录更新，依赖上游数据完整性。

本段补齐了玩家拾取的“地图对象移除→数据库归属更新→客户端隐藏/背包新增”主链，但数据库更新失败时的物品回滚语义仍需追踪，不能据此认定拾取事务已完全理解。


## 2026-12-10T11:51:16.056Z 专项复读：GameSvr/ObjectPlayer.cpp 851–1150

参考仓库：`legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。实际读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 851–1150，共300行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。该文件已在常规线完整阅读，本段仅计专项复读。

- 属性重算尾部遍历装备槽，累计装备附加属性、手持/穿戴重量和武器强度；按隐身状态变化发送角色状态消息；依据右手物品耐久设置照明范围；合并装备附加属性与基础属性，并应用防御/魔防状态加成。
- `ServerGetMagicKeyChange`按魔法ID遍历魔法记录并更新快捷键。
- `SendMyMagics`调用`EncodeMyMagic`编码魔法列表，发送`SM_SENDMYMAGIC`。
- `SendBagItems`分别遍历普通物品和通用物品，生成客户端物品结构，6-bit编码并用斜杠分隔，发送`SM_BAGITEMS`。
- `RecalcLevelAbilitys`按道士、法师、战士职业及等级公式计算HP/MP上限、负重和DC/MC/SC/AC/MAC，最后将当前HP/MP限制在新上限内。

专项风险：
1. `SendMyMagics`和`SendBagItems`依赖编码函数返回位置和容量语义；SendBagItems追加分隔符及末尾NUL时需保留额外空间，当前片段未显式保护所有边界。
2. `SendBagItems`对前缀名使用strcpy，依赖标准结构体字段和数据库字段长度约束。
3. 装备标准索引直接用于标准物品数组，需确认角色记录加载阶段已经校验索引范围。
4. 属性累加写入BYTE/WORD等窄类型字段，需检查装备叠加与等级成长极值下是否溢出。
5. 属性重算中角色状态变更消息、光照变化消息和最终属性消息存在不同发送路径，客户端应按消息顺序处理，后续需与客户端状态更新代码交叉核验。


## 2026-12-10 UTC 专项复读：GameSvr/ObjectPlayer.cpp 1751–2050

参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 1751–2050，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。该文件常规线已完整阅读，本段仅计大文件专项复读。

本段聚焦玩家施法分支的具体效果：
- 治疗术选择目标；未指定目标时以自身为目标，按道术能力与技能等级计算治疗量，并排入延迟治疗消息；大治疗术调用区域治疗逻辑。
- 雷电术检查目标合法性与抗魔随机判定，针对怪物识别亡灵属性并提高伤害，再排入延迟魔法消息；火球/高级火球也按魔法攻击能力计算伤害并延迟结算。
- 火焰风、火剑/穿透类技能按角色朝向取得前方格与射程终点，沿路径调用穿透魔法处理；护盾、地火、爆裂/冰风等调用各自区域效果函数。
- 隐身、群隐、抗魔、地援、火符、结界、骷髅召唤等一组技能先检查护身符类物品耐久，扣除耐久并排队耐久变化，再按技能ID执行具体效果；神兽召唤另扣5点耐久并检查可用位置。
- 召唤亡灵技能调用亡灵转换函数；驯服术分支在本段为空；雷花技能调用电系范围效果。

专项风险与待核验：
1. 多个技能把目标对象指针转换为整数消息参数，延迟消息执行时必须确认对象生命周期与指针有效性。
2. 火符/召唤等技能在效果成功与失败之间存在耐久先扣除的路径；需要核对失败是否退还耐久，以及消息队列延迟执行时的事务语义。
3. 多个技能的射程、方向与目标格依赖GetNextPosition/GetAvailablePosition和地图状态，需与地图碰撞/阻挡实现交叉验证。
4. 驯服术分支为空，不能据技能枚举存在就认定服务端实现完整。
5. 伤害计算使用MC/SC高低字节拆分和随机区间，Android客户端只应展示服务端权威结果，不自行推演伤害数值。


## 2026-12-10 UTC 专项复读：GameSvr/ObjectPlayer.cpp 2051–2350

参考仓库 `legend176/LegendOfMir2_VC` 固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 2051–2350，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，实际返回300行。该文件已完成常规线完整阅读，本段只计大文件专项复读。

本段分析：
- DoSpell尾部发送RM_MAGICFIRE引用消息；技能训练按等级门槛推进，TrainSkill在快速训练状态下将训练增量乘3。
- MakeSlave从怪物种族表创建召唤物，设置主人指针并加入玩家召唤物列表。
- Operate先处理火剑技能超时（20秒）、移动地图事件，再调用Run。
- 延迟消息队列按当前队列数量处理；未到投递时间的消息重新入队。RM_MAGHEALING累积持续治疗，RM_DELAYMAGIC读取目标指针、计算受击结果并校验目标与指定坐标的距离，再向目标排入RM_MAGSTRUCK。
- 随后处理普通消息队列，已读到CM_TURN、CM_WALK、CM_RUN等移动请求：检查角色死亡状态，调用TurnXY/WalkTo/RunTo，并向客户端返回成功/失败短码及GetTickCount值。本段末尾进入攻击消息分支，后续需继续读以补全命令队列分派。

专项风险：
1. 延迟队列中的pCharObject及lParam3目标指针被直接解引用；需追踪对象销毁时是否同步清除队列引用，避免悬空指针。
2. 未到期消息通过PopQ后PushQ回队，需核对队列容量与并发生产者/消费者语义。
3. 普通消息队列PopQ周围的EnterCriticalSection/LeaveCriticalSection被注释；若其他线程同时入队，需确认队列自身是否线程安全。
4. 到期判断采用`GetTickCount() < dwDeliveryTime`，需核对32位计时器回绕时的时间比较正确性。
5. RM_DELAYMAGIC使用坐标差与半径参数判断命中范围，需与施法端参数编码保持一致；客户端只应表现最终服务端结果。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp：2351–2650（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。实际返回2351–2650共300行；该文件常规线此前已完整阅读，本段只计大文件专项复读。

- 补全Operate普通消息队列命令分派：CM_RIDE调用DoRideHorse并返回成功/失败与tick；CM_SAY转入ProcessForUserSaid；CM_SPELL调用SpellXY；CM_SITDOWN按死亡状态返回；CM_TAKEONITEM/CM_TAKEOFFITEM解码物品标识并调用装备处理；CM_QUERYUSERNAME/CM_QUERYBAGITEMS、CM_EAT、CM_MAGICKEYCHANGE、CM_DROPITEM、CM_PICKUP、CM_BUTCH分别处理查询、吃物品、技能快捷键、丢弃、拾取和剥取。
- RM_LOGON发送新地图、登录角色Feature/FeatureEx、查询附近用户名和地图名；聊天类RM消息按消息类型设置协议与颜色，再对文本做6-bit编码；RM_TURN/RM_WALK为其他角色构造位置、方向、光照、外观及玩家扩展外观数据并发送。
- CM_PICKUP还检查当前玩家坐标与消息坐标匹配后才调用PickUp；CM_RIDE虽然存在消息分派，但此前已确认DoRideHorse实现恒返回FALSE，因此不能据客户端命令存在就认定服务端骑马可用。

风险：多个6-bit解码路径将返回值直接作为固定数组的NUL终止位置，缺少本段可见的负值/容量校验；多个编码路径直接写`szEncodeMsg[nPos]`，需要核对编码器容量契约；RM_LOGON、RM_TURN/RM_WALK直接解引用消息中的角色对象指针，依赖消息生产者与对象销毁同步；聊天文本长度与编码输出必须受缓冲区容量约束；命令处理与广播共享Operate线程上下文，需继续追踪消息队列所有权及异常命令处理策略。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp：2651–2950（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。实际读取2651–2950共300行；该文件常规线已完整阅读，本段只计大文件专项复读。

- 补全RM_RUN：对非自身角色构造SM_RUN，携带坐标、方向/光照和角色Feature/Status；玩家角色追加FeatureEx。
- RM_BUTCH、RM_HIT、RM_LONGHIT、RM_WIDEHIT、RM_FIREHIT、RM_POWERHIT分别映射对应客户端动作消息；RM_SPELL/RM_SPELL2传送技能效果和MagicID；RM_MAGICFIRE将消息中的DWORD字段进行6-bit编码。
- RM_STRUCK/RM_STRUCK_MAG构造SM_STRUCK，携带受击对象当前HP/MaxHP、Feature、Status及附加标记；自身受击时重置自动回血/回魔计时并扣减相关计数。
- RM_RUSH/RM_PUSH原本用于映射冲刺/后退动作，但区分两种消息的条件代码被注释，当前片段仍会发送DefMsg，需确认DefMsg此前是否初始化或保留旧值。
- 继续处理RM_DISAPPEAR、RM_CLEAROBJECTS、RM_CHANGEMAP（发送地图名）、RM_DOOROPEN、RM_ABILITY、RM_SUBABILITY、RM_DEATH、RM_SKELETON、RM_LEVELUP、RM_HEALTHSPELLCHANGED、RM_FEATURECHANGED、RM_OPENHEALTH等通知。

风险：大量编码路径将编码器返回值直接作为NUL下标，边界安全依赖编码器契约；多条RM消息直接解引用pCharObject，依赖队列中对象生命周期；RM_RUSH/RM_PUSH分支注释掉了DefMsg构造逻辑，却保留无条件SendSocket，可能发送未初始化/旧消息；RM_MAGICFIRE按DWORD原始内存字节编码，客户端必须与服务端保持字段宽度和字节序一致；角色动作消息中Feature/FeatureEx/Status的组合方式需与客户端解析和动画状态机交叉核对。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp：2951–3211（实际259行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。请求2951–3211，工具实际返回259行，文件末行为3211；该文件常规线此前已完整阅读，本段只计大文件专项复读。

- 补全Operate普通消息队列尾部处理：RM_CLOSEHEALTH、RM_SENDUSEITEMS、RM_SENDMYMAGIC、RM_DAYCHANGING、RM_MAGSTRUCK/RM_MAGSTRUCK_MINE、RM_CHARSTATUSCHANGED、RM_CHANGELIGHT、RM_MAGIC_LVEXP。
- 继续覆盖RM_DIGUP/RM_DIGDOWN、RM_ITEMSHOW/RM_ITEMHIDE、RM_DURACHANGE、RM_WEIGHTCHANGED、RM_GOLDCHANGED、RM_WINEXP、RM_SHOWEVENT/RM_HIDEEVENT、RM_CHANGENAMECOLOR、RM_FLYAXE、RM_LIGHTING、RM_ITEMUPDATE、RM_USERNAME、RM_CHANGEFACE。
- 每条消息处理后，若pszData非空则delete[]并置空，最后delete消息对象；这一所有权约定要求所有消息生产者以new[]分配pszData且消息只释放一次。

风险：RM_FLYAXE/RM_LIGHTING将lParam3解释为CCharObject指针取坐标，同时又把它作为整数拆分到消息字段，必须确认参数确实是编码后的有效指针/句柄而非其他标识；RM_MAGSTRUCK将pCharObject继续放入新消息，需确保目标对象在后续消费前存活；RM_ITEMSHOW/RM_ITEMUPDATE/RM_USERNAME等对pszData做6-bit编码并直接使用返回长度写NUL，需核验最大输入长度、空指针和编码失败语义；循环尾部delete[] pszData要求生产者/消费者约定严格一致；应继续检查队列清理、线程退出和异常路径是否也释放所有消息。

本段到ObjectPlayer.cpp文件EOF 3211，已完成该文件大文件专项分段覆盖的末尾区间。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：1–300（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取1–300共300行。该文件常规线此前已完整阅读，本段只计大文件专项复读。

- CActor构造/析构调用InitActor/DestroyActor；InitActor初始化位置、方向、HP/MP、动作与特效帧、移动延迟、透明混合、聊天、名称颜色、光照半径等状态，并建立角色板面的四个D3D顶点。
- DestroyActor按当前包队列计数逐个PopQ并SAFE_DELETE，再调用InitActor重置对象。
- GetCharState按m_nState的多个高位标志映射颜色状态；DrawWithEffected依据状态调用颜色剪裁、透明混合或普通合成绘制。
- Create根据性别选择男/女/怪物素材类别，按动作、服装和方向计算动画帧范围与延迟；男/女分支直接将传入FEATURE的bHair改写为2。

风险/疑点：
1. GetCharState先把m_wStateClr设为_STATE_NOTUSED，随后再判断其是否为ABLEND/SHIELDUSE，条件恒不成立，可能是遗漏了原先保存状态的逻辑。
2. DrawWithEffected中的bOpa为BYTE，`bOpa < 0`恒为假；`bOpa < 0 && bOpa > 100`也不可能同时成立，透明度越界保护无效。
3. Create中的bDir等无符号字段使用`>=0`冗余判断；bDress/bMtn的`<0 && >=上限`范围判断逻辑不可能成立，存在素材数组越界风险。
4. Create直接改写调用者传入的FEATURE.bHair为2，改变调用方角色外观数据；需核验是否是原版正式逻辑或遗留调试修改。
5. DestroyActor清队列时只读取一次GetCount，需结合队列锁和并发生产者检查销毁期间是否仍可入队。

本段在Create性别分支中间结束，不能视为Create函数完整分析；后续专项阅读从301行继续，避免重叠。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：301–600（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取301–600共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- 补全Create的怪物/NPC路径：怪物按Dress选择图集组、子类帧、方向和动作延迟；特定怪物Dress值覆盖方向；NPC将方向先加1再除3映射到有限朝向。随后复制Feature、保存位置和动作帧，并取得对应图像列表指针。
- CheckFeatureValidate对人物/怪物外观类别作判断，但Dress边界判断采用不可能成立的`<0 && >=上限`。
- ChangeFeature重建图集索引、动作帧区间和延迟；人物分支再次把发型强制设为2；怪物分支调用SetMonFrameInfo。
- SetMotionFrame按角色性别选择Hero/Monster/NPC动画表，设置动作帧范围、方向、当前帧、延迟和移动帧阈值；八方向列表中特定方向阈值为2，其余为5。

风险：
1. CheckFeatureValidate、ChangeFeature、SetMotionFrame中多个无符号字段的`<0 && >=上限`校验恒为假；SetMotionFrame的bMtn上限检查还被注释，数组访问缺少有效边界保护。
2. Create/ChangeFeature按m_bActorImgIdx索引图像数组，需确认Dress→图集组映射与资源实际加载范围一致。
3. 怪物特殊Dress的switch存在fall-through：31/67/73/104先进入一个标签，随后落入106标签把bDir改成1；104原本赋0也会被覆盖。需结合原始动画素材验证是否为有意行为。
4. ChangeFeature与Create都覆盖人物Feature.bHair=2，可能改变调用方传来的外观信息。
5. 本段只读到PlayActSound函数开头，音效触发时机与动作帧同步仍待后续区间分析。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：601–899（实际299行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求601–900，工具实际返回299行，按实际内容登记601–899；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- PlayActSound通过100项怪物声音映射表，将怪物Dress编号、动作类别与当前动画帧组合为声音编号；人物受击声音按武器类型分组。但实际PlayActorWav调用处于注释状态，本函数当前只计算编号，不执行播放。
- SetMoving按八方向计算X/Y偏移，以当前动画帧在动作帧范围内的进度插值移动像素；SetBackStepMoving使用反向帧计数执行类似插值。
- 本段末尾进入SetMoved，尚未读取其完整函数体。

风险：
1. 条件`m_bCurrMtn == _MT_MON_STAND || _MT_MON_WALK`把枚举常量当布尔值，若_WALK非0，条件将恒真；疑似遗漏第二个相等比较。
2. nActorSndTbl以Dress直接索引100项数组，未见范围检查；表项-1仍参与音效编号运算。
3. PlayActorWav调用被注释，不能据此认定声音播放链路已启用。
4. SetMoving的wFrmCnt及SetBackStepMoving的m_bBackStepFrameCnt作为除数，必须确保非0；还需检查帧索引上下界。
5. 整数除法与逐帧插值可能带来舍入误差和速度不均；Android复刻应验证格位移闭合、八方向速度一致及帧率变化下的连续性。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：900–1199（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取900–1199共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- SetMoved按八方向将m_bMoveSpeed换算为格坐标偏移，累加到m_wPosX/m_wPosY，并清零像素偏移。由此可区分格内像素插值（SetMoving/SetBackStepMoving）与格坐标提交（SetMoved）。
- OnCharDescPacket解码CHARDESC并更新Feature/状态/血条开关；OnWalk读取方向与光照、刷新角色描述、设置走路动作/速度并开始像素移动；OnTurn直接设置格坐标并切换站立动作。
- OnDigup/OnDigDown处理钻出/钻入动画和怪物特殊方向/反向表现；部分怪物会创建魔法特效对象加入全局列表。
- OnDeath区分玩家死亡和怪物死亡；特定怪物创建各自的死亡/爆炸特效。
- 同段还包含姓名/颜色/光照/血条开关/外观变更/HP与MP更新处理器。

风险/待核验：
1. OnUserName把fnDecode6BitBuf返回值直接作为m_szName的NUL终止下标，需验证负值与容量边界。
2. OnHealthSpellChanged以m_wMAXHP作除数，未见零值保护。
3. OnCharDescPacket未见解码长度/成功校验，随后直接读取CHARDESC。
4. OnDigDown不调用OnCharDescPacket，依赖当前Feature与状态，需核对消息协议预期。
5. OnDeath创建CMagic并加入全局列表，需核对列表所有权、并发访问与Actor销毁时序。
6. SetMoved以m_bMoveSpeed作为格坐标增量，须结合速度常量、服务端消息频率及坐标协议确认实际单位。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：1200–1499（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取1200–1499共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- OnBackStep从服务端消息更新格坐标和方向，反转方向180度作为移动方向，设置走路速度与6帧后退计数，调用SetBackStepMoving。
- OnStruck更新HP/MaxHP、解码Feature、切换受击动作；部分怪物按Dress创建受击特效，随后清空m_stHitter。
- OnLighting/OnFlyAxe解码目标坐标和ID，按怪物Dress创建僵尸、双斧、暗黑、魔弓等攻击特效。
- OnHit切换攻击动作并触发怪物专属攻击特效；部分怪物走单独的剑光帧区间。
- StruckMsgReassign在队列多于一条时丢弃SM_STRUCK，其余消息重新入队。
- UpdatePacketState仅在当前动作处于STAND时从队列取一条消息并分派到各消息处理器；队列长度达到3时设置m_bMsgHurryCheck。本段结束时该函数尚未完整读取。

风险/待核验：
1. OnStruck对MaxHP直接相除，未见零值保护。
2. OnLighting/OnFlyAxe解码目标字段后直接使用，未见解码长度/成功检查。
3. StruckMsgReassign用一次GetCount作为循环上限并同时Pop/Push，需核对并发访问和队列线程安全。
4. UpdatePacketState只在站立状态消费消息，需继续追踪动作结束后重新调度、积压队列和急速处理机制。
5. SM_SKELETON复用OnWalk处理，需结合服务端消息结构确认字段兼容。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：1500–1799（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取1500–1799共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- UpdatePacketState后半段继续分派消息、释放已处理消息；对当前动作不允许处理的消息则重新入队，维护动作状态与网络消息的时序约束。
- LoadEffect从SpriteInfo取得图集索引、首末帧、方向偏移和灯光参数，并逐帧AddTextr预加载效果纹理。
- DrawEffect通过D3D场景、世界矩阵、纹理、材质和混合状态绘制效果，并更新环形动态灯光；普通效果和剑光效果有不同帧/光照计算路径。
- UpdateMotionState按nLoopTime累加延迟，处理动作混合、死亡、移动更新、动画帧推进、动作音效和消息消费；消息积压标志会将m_wDelay减半。本段结束于该函数重置效果状态的中段，未读完函数。

风险：
1. LoadEffect只对_MAGIC和_MONMAGIC设置wFileType，其他图集索引可能令其未初始化即被使用。
2. 方向帧偏移bDir*10需与SpriteInfo实际帧布局核对，防止越界。
3. DrawEffect未逐个检查D3D调用结果，纹理Surface为空时仍继续设置纹理。
4. DrawEffect材质/混合/世界矩阵恢复路径需验证失败分支是否污染后续绘制状态。
5. m_wDelay减半需检查最小值，防止变成0导致异常帧推进。
6. 消息队列消费与动作帧更新耦合，需结合GameProc主循环确认单帧消息消费上限和队列饥饿可能。

## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：1800–2099（300行）

参考仓库固定提交 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad，源SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。实际读取1800–2099共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- 补全UpdateMotionState尾部：移动动作交由UpdateMove；普通动作按延迟推进帧并播放动作音效；动作结束时清理位移偏移、特效帧状态与反向标志并恢复站立动作；石化/钻入状态有额外处理。
- UpdateMove在走路/后退动作期间推进帧；到达指定提交帧时调用SetMoved提交格坐标，后续帧继续像素插值；动作结束时清理偏移、特效和后退计数并恢复站立动作。
- DrawActor根据地图视口、格坐标和像素偏移计算屏幕坐标；按反向/后退状态映射动画帧，读取WIL帧锚点、阴影和尺寸，计算角色矩形与目标命中区域，绘制阴影、透明混合本体和特效。

风险：
1. UpdateMove结束时重置帧并恢复站立动作，需确认SetMotionFrame同步重置帧区间及移动标志。
2. 阴影图集索引m_bActorImgIdx+_MAX_MONSTER_IMAGE需验证边界及玩家/怪物分类。
3. DrawActor透明度判断 bOpaRate < 0 && bOpaRate > 100 对BYTE不可能成立，疑似逻辑错误；焦点偏移可能引发无符号溢出/下溢。
4. 目标命中矩形基于角色图像尺寸与格尺寸裁剪，应与选取/攻击命中逻辑核对。
5. DrawActor调用DrawEffect的渲染场景边界、状态恢复和线程约束仍需确认。

## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：2100–2399（300行）

参考仓库固定提交 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad，源SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。实际读取2100–2399共300行；该文件常规线此前已完整阅读，本段仅计专项复读。

- DrawHPBar按HP百分比绘制血条底图和填充。
- DrawName根据角色包围矩形和文字尺寸居中绘制名称，采用偏移描边效果。
- ChatMsgAdd按聊天框宽度拆行并写入固定数组；ShowMessage累计显示时长，超过3秒清除消息，使用Direct3D绘制半透明底板，再将分行文本绘制到BackBuffer。
- CNPC::DrawActor计算NPC屏幕位置、WIL帧锚点、角色矩形和目标命中矩形，并绘制阴影与透明混合NPC图像。其结构与普通Actor类似，但阴影和帧获取路径有差异。

风险：
1. ChatMsgAdd使用sscanf写入固定数组但格式未限定字段宽度，可能缓冲区溢出；StringDivide输出容量和行数需核验。
2. ShowMessage循环索引m_szChatMsgArg依赖m_nDividedChatLine，必须保证行数不超过数组容量。
3. 聊天底板绘制修改多项D3D状态，需确认状态恢复及BeginScene/EndScene配对。
4. CNPC::DrawActor未检查NewSetIndex返回值即访问当前WIL帧数据，空帧/越界可能访问无效数据。
5. NPC和Actor命中矩形代码重复，Android可抽取统一包围盒/命中区域规则，但保留阴影策略差异。

## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：2400–2699（300行）

参考仓库固定提交 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad，源SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。实际读取2400–2699共300行；该文件常规线此前已完整阅读，本段仅计大文件专项复读。

- 补完CNPC::DrawActor的角色本体绘制，使用DrawWithEffected按焦点/透明度/状态参数绘制当前WIL帧。
- CNPC::OnTurn提取坐标、方向、灯光大小，更新描述并设置站立动作；OnHit更新坐标并切换攻击动作。
- CNPC::UpdatePacketState每次从队列取一条消息，处理血条开关、灯光、名字、名字颜色、生命/魔法状态、转向和攻击，然后释放消息；未按当前动作状态限制消费。
- CNPC::UpdateMotionState按延迟推进帧、循环回起始帧，并每次调用UpdatePacketState。
- CHero初始化/销毁头发、武器、坐骑图像引用和附加动作状态。Create按性别、头发、武器编号选择对应图集，但强制将FEATUREEX坐骑和服装/头发颜色设为默认值，没有复制传入pstFeatureEx；PlayActSound开始按武器编号与动作帧选择音效。

风险：
1. NPC队列消息在动作中也会消费，快速连续转向/攻击是否覆盖动画需验证协议预期。
2. CHero::Create忽略pstFeatureEx并强制默认外观字段，可能禁用坐骑和颜色表现，需查找其他写入路径。
3. 武器编号到图集索引的换算需验证编号范围及资源列表边界。
4. 性别非法时基类Create已执行后直接失败，需确认是否正确清理。
5. NPC队列每次只消费一条消息，未见Actor的积压加速机制，需对比消息积压行为。

## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：2700–2999（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。实际读取2700–2999共300行；该文件常规线此前已完整阅读，本段仅计专项复读。

- PlayActSound按武器类别、攻击动作帧和服装类型选择音效编号；法术音效通过31项魔法ID映射表转换，并对魔法ID上限作检查。
- PlayMoveSound覆盖步行、跑步、骑马和后退等移动动作，但实际播放调用被注释，不能视为当前可用功能。
- ShowShield按角色状态选择护盾帧，加载魔法WIL图像，设置D3D世界矩阵、纹理、材质和混合状态绘制护盾，再恢复部分状态。
- CHero::UpdateMove推进走路/跑步/骑马/后退/特殊移动动画，在指定帧调用SetMoved提交格坐标；移动结束清理像素偏移、特效和后退状态，按战斗模式/坐骑切换站立动作。

风险：
1. ShowShield只恢复部分渲染状态，需明确调用方对纹理/材质/混合状态的约定。
2. D3D Get/SetTransform、SetTexture、SetMaterial、DrawPrimitive结果未检查。
3. NewSetIndex成功后GetTextrImg返回值未见空检查。
4. UpdateMove的结束帧减移动提交帧计算需保证不会无符号下溢。
5. PlayMoveSound中的脚步声调用被注释，不能按函数名认定已实现。

## Actor.cpp 专项覆盖累计复核（2026-12-10 UTC）

本次重新解析本文件所有专项区间记录，按行号去重。已登记区间的并集为 **1–6162，共6162个唯一行号**，连续覆盖整个Actor.cpp（总6162行）。计算时排除历史上错误登记的越界区间6051–6350，使用实际核验的6051–6162（112行）；重叠区间只计一次。此统计只代表专项分段复读覆盖，不代表新的常规阅读文件数，也不等同于Android功能实现。


## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：3000–3299（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive区间3000–3299，实际返回300行，首行 `CHARDESC stCharDesc;`，末行进入 `CHero::OnMagicFire` 函数体。

- 角色状态/外观变化消息解码CHARDESC、FEATURE，更新血条显示状态并调用ChangeFeature。
- OnFeatureChanged从wParam/wTag组合恢复FEATURE；OnCharStatusChanged更新攻击速度与状态位。
- OnRush/OnBackStep/OnDeath/OnWalk/OnRun/OnTurn设置角色坐标、方向、移动速度和动作帧；Walk/Run中FEATUREEX解码代码被注释，Turn则会解码FEATUREEX及名称/颜色。
- OnStruck更新HP与最大HP、受击动画，并按怪物外观创建专属魔法效果。
- OnHit根据SM_WIDEHIT/SM_POWERHIT/SM_FIREHIT/SM_LONGHIT等消息选择挥砍动作与剑气效果。

风险：
1. OnStruck将wTag作为最大HP分母计算浮点HP比率，未见零值保护；结果转换BYTE前需验证范围。
2. 多处fnDecode6BitBuf依赖szEncodeData长度，需追踪协议包长度验证是否在上游统一完成。
3. Walk/Run注释FEATUREEX解码，可能保留旧外观扩展字段，需核对ChangeFeature与服务器包版本。
4. OnStruck创建CMagic后未检查CreateMagic返回状态；AddNode的失败与所有权约定需核对。
5. OnDeath使用m_dwEndFrame-1，需保证死亡动作帧区间非空。



## 本轮专项复读（2026-12-10 UTC）

### LegendOfMir2_Client/GameProcess/Actor.cpp：3300–3599（300行）

参考仓库固定提交 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求区间3300–3599，实际返回300行，首行 `POINT ptPos;`，末行位于CHero::UpdateMotionState函数中段。该文件此前常规线已完整阅读，本段仅计专项复读。

- OnMagicFire解析目标格、魔法ID和目标身份；针对闪电/火焰等技能生成直线流动特效或普通魔法对象，骷髅技能直接返回。
- OnSpell根据魔法ID计算施法方向、加载效果素材，设置部分技能的效果帧长度，并按技能类别选择施法动作。
- OnButch切换切割动作。
- CHero::UpdatePacketState仅在站立、攻击模式、骑马站立或特定施法帧窗口消费一条队列消息；队列积压达到3条时设置加速标志，再按消息ID分发到对应On*处理函数。
- UpdateMotionState开始推进战斗状态计时、动作混合、死亡状态、移动更新、护盾帧与动作延迟；移动更新期间仍尝试消费允许的消息。

风险：
1. OnMagicFire创建多个魔法对象后未检查CreateMagic结果，AddNode所有权与失败路径需核验。
2. OnSpell对szEncodeData直接atoi，需确认协议文本终止及合法魔法ID范围。
3. OnMagicFire对解码目标身份返回长度nPos未在本段使用，需检查解码失败处理。
4. UpdatePacketState对消息消费有动作窗口约束；Android需复刻此状态机而非简单立即处理全部网络消息。
5. UpdateMotionState的死亡帧使用m_dwEndFrame-1，需确保动作帧区间非空；后续动作时间累加和队列处理尚待继续专项阅读。



## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：施法动作、外观切换与DrawActor起始段

参考仓库固定文件SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。
- 请求3600–3749，实际返回149行；首行 `{`，末行为 `}`。
- 请求3750–3899，实际返回150行；首行为空行，末行仍处于武器阴影绘制参数列表中。
- 本轮实际取得299行内容；因第一段少1行且第二段截断在函数中间，不宣称完整覆盖3600–3899。

分析要点：
1. 施法动作在效果帧未播放完时会回退角色动作帧，等待特效追上；效果结束后清零特效状态并按坐骑/战斗模式恢复站立动作。
2. ChangeFeature在基础FEATURE更新成功后复制FEATUREEX，检查头发/武器/坐骑编号上限，再按性别选择头发和武器图集。
3. DrawActor开始阶段先计算屏幕坐标，再按当前动作帧选择坐骑、武器、角色和头发帧，计算各自矩形及角色目标命中区域。

风险与待核验：
- 动作帧/效果帧的无符号差值及`m_bEffectFrameCnt-2/-5`边界。
- 坐骑矩形SetRect的right参数疑似以屏幕Y坐标为基准，需与后续绘制位置核对，暂不定性为缺陷。
- NewSetIndex成功后直接解引用帧信息，需确认接口成功语义。
- DrawActor图层叠放、阴影、颜色染色及状态恢复尚未读完；下一轮应从函数中断位置续读并先补齐本轮未覆盖部分。



## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：DrawActor绘制顺序与CMyHero生命周期（3900–4199）

参考文件SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 3900–4199，实际返回300行；首行延续武器阴影绘制参数，末行位于DestroyActor的队列清理循环中。

分析：
1. DrawActor绘制坐骑和角色阴影；按`m_wABlendDelay`与反向标记计算透明度；再绘制坐骑、按帧序标记决定前后层的武器、角色、头发、技能效果和护盾。
2. 角色主体使用`wDressColor/wHairColor`染色，装备/头发通过`DrawWithEffected`统一处理透明混合和状态效果。
3. 根据`m_bLightSize`和屏幕坐标更新LightFog圆形光源；非屏幕坐标时使用固定中心(400,242)。
4. CMyHero初始化先调用CHero::InitActor，再初始化输入锁、动作锁、战斗模式、地图指针、能力数据和多个计时器；DestroyActor先销毁父类Actor，再清理优先消息队列。

明确风险：
- `BYTE bOpaRate`的判断`bOpaRate < 0 && bOpaRate > 100`永远不成立；前面的减20/加20可能无符号回绕。Android应使用有符号中间值并clamp到0..100。
- 上一段坐骑矩形SetRect的bottom参数使用`m_shScrnPosX + shPY + height`，应与其他图层一致性核对，极可能应为Y坐标基准。
- 帧序数组`m_bWOrder`使用当前动作帧偏移作为索引，需确认动作帧永远处于数组范围。
- 淡入淡出计算除数有非零保护，但输出范围缺少可靠钳制。
- 消息队列销毁依赖GetCount与PopQ稳定一致，需核验队列同步策略。



## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：CMyHero创建、网络状态队列与移动输入入口（请求4200–4499）

源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 4200–4499，工具实际返回299行（不足请求300行）；首行是DestroyActor清理逻辑尾部，末行位于SetMotionState步行分支更新旧坐标/方向处。保留实际返回数，不将其标记为完整300行覆盖。

本段确认：
1. CMyHero::Create先清空能力数据，再调用CHero::Create；SetMapHandler仅保存地图指针。
2. OnHealthSpellChanged从协议字段更新HP/MaxHP/MP并计算HP百分比；最大HP为0时存在除零风险。
3. UpdatePacketState先处理优先队列中的死亡消息；普通队列只在站立、攻击模式、骑马站立或施法动作特定帧窗口消费。队列积压不少于3条时设置加速标记。
4. Rush/BackStep保存旧位置和方向，处理服务器移动消息，必要时调整地图视口并滚动地图。
5. SetOldPosition用于回滚到旧坐标/方向并恢复站立动作，成功后清除动作锁和输入锁。
6. SetMotionState步行/骑马步行分支会检查路径下一格是否有未开启的门，先发开门请求，再发送CM_WALK并锁定输入/动作。

风险：
- `wMaxHP`为0时OnHealthSpellChanged除零。
- `m_pxMap`由外部设置，移动消息处理直接解引用，需在进入移动状态前确保有效。
- 普通消息队列的动作窗口和死亡优先队列顺序是客户端行为语义，Android需要保留。
- Rush/BackStep对动作帧差和地图滚动参数有隐式范围假设。
- 本次工具实际返回299行，区间精确覆盖需结合后续行号读取继续核验，不声称请求区间完整。


## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：SetMotionState动作命令与UpdateMotionState计时入口（请求4500–4799）

源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 4500–4799，实际返回300行。首行处于步行分支动作帧设置，末行进入UpdateMotionState死亡动作判断。

本段确认：
1. 玩家步行/骑马步行、跑步/骑马跑步分别发送CM_WALK/CM_RUN，记录旧坐标和方向，设置动作锁/输入锁，并调用地图ScrollMap。
2. 跑步分支按速度检查前方路径的门状态；当前代码发现门后只跳出内层速度循环，外层方向循环仍继续，可能对多个方向重复发开门消息。
3. 攻击分支按攻击模式、远程剑气、烈火、刺杀、半月等技能状态选择协议命令并加载特效；普通攻击使用CM_HIT。
4. 施法分支发送Spell消息、设置锁与战斗模式，并按特定技能覆盖效果帧计数。
5. 坐下/挖肉与转向分别发送对应动作消息；怪物分支将玩家动作映射为怪物动作。
6. UpdateMotionState开头以nLoopTime累加动作锁、战斗模式和透明混合计时，并检查死亡动作是否到达末帧。

风险与复刻提示：
- 跑步开门检查的break只退出内层循环，可能重复发开门请求。
- 怪物攻击分支使用`lpptPos->x/y`，当前分支未显示空指针保护，调用契约需要继续核验。
- 技能ID、MP消耗、动作类型、效果资源和效果帧数耦合，Android应拆分状态决策与资源呈现，但保持协议/动作语义一致。
- 先发送网络动作，再设置输入/动作锁和本地帧状态的顺序是原客户端行为，需防止连续摇杆输入造成重复命令。
- 死亡动作末帧判断使用`m_dwEndFrame-1`，需保证帧区间非空。


## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：UpdateMotionState帧推进、动作结束与UpdateMove入口（请求4800–5099）

源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 4800–5099，实际返回300行。

本段确认：
1. 死亡状态切换到玩家/怪物死亡动作，将当前帧设为`m_dwEndFrame-1`并保持输入锁，然后直接返回。
2. 正常玩家流程先调用UpdateMove；如果正在移动则处理网络包后返回，否则按nLoopTime累计动作延迟并推进帧。
3. 施法动作在角色动作帧接近末尾时等待特效帧达到目标数量，必要时把角色帧回退到倒数位置。
4. 动作完成后按CUT、STAND、ATTACKMODE及其他动作类别分别释放输入/动作锁、清理技能效果、恢复站立或攻击姿态。
5. 怪物分支独立推进帧并处理怪物站立/动作结束；玩家和怪物站立状态都通过旧鼠标轮询触发点击。
6. 运动锁超时会清零计时并解除动作锁；原本调用SetOldPosition的代码被注释，不能假设超时必然位置回滚。
7. 本段末尾进入UpdateMove函数。

风险与复刻提示：
- `m_dwEndFrame-1/-3/-4`、`m_bEffectFrameCnt-2/-5`可能发生无符号下溢，需保证动作/特效帧数合法。
- 动作帧计时使用严格大于比较，边界帧推进节奏需要保持一致。
- 死亡分支优先级高并直接return；Android更新循环需保留这一控制流。
- 鼠标轮询是Win32输入耦合点，Android可替换触摸输入，但应调用同一动作决策/命令层。
- SetOldPosition当前为注释状态，不能把其回滚行为误当成原客户端现行逻辑。


## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：UpdateMove移动帧、逻辑坐标提交与地图缓冲同步（请求5100–5399）

源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 5100–5399，实际返回300行。

本段确认：
1. 玩家步行/跑步、骑马移动、推退和MOODEPO分别推进动作帧；推退有独立的BackStep帧计数。
2. 当动作帧到达`endFrame-m_bMoveNextFrmCnt`时调用SetMoved，只提交一次逻辑瓦片移动。
3. 动作未结束时调用ScrollMap，以方向、当前帧差和移动速度推进地图视觉偏移；推退使用独立帧计数。
4. 动作结束时清除输入锁、移动标志和移动偏移，将瓦片偏移提交到地图缓冲，调用CheckMyPostion核验坐标，不一致时AdjustMyPostion。
5. 玩家步行/跑步结束后恢复站立或攻击模式，并可能依据鼠标按键立即触发下一动作；怪物步行结束后恢复怪物站立。
6. MOODEPO/PUSHBACK有独立清理路径；移动锁超时会解除动作锁，但SetOldPosition仍是注释代码。

风险与复刻提示：
- RUN/HORSERUN结束路径使用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，X偏移被传入两次，疑似Y参数错误，必须结合地图接口和历史行为进一步核实。
- `m_pxMap`在移动结束和ScrollMap路径被直接解引用，调用前需保证地图实例有效。
- `m_dwEndFrame-m_bMoveNextFrmCnt`在无符号类型下可能下溢。
- SetMoved负责逻辑格提交，ScrollMap负责连续像素/视口滚动；两者时序不一致会导致移动跳格、滑步或画面抖动。
- CheckMyPostion/AdjustMyPostion构成移动后的坐标校正闭环，不能在Android实现中省略。
- 鼠标轮询是平台耦合层，替换为触摸后仍需保持移动结束时动作可衔接的语义。


## 本轮专项复读（2026-12-10 UTC）

### Actor.cpp：UpdateMove收尾与CMyHero::DrawActor入口（请求5400–5450）

源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。请求1-based inclusive 5400–5450，实际返回50行，实际覆盖5400–5449；与已记录的5451起始区间衔接，不将未返回的5450计入。

分析要点：
1. UpdateMove在移动/非移动分支之后继续检查WarMode计时，超时后清零计时并关闭战斗模式，随后返回TRUE；函数外层无匹配分支时返回FALSE。
2. CMyHero::DrawActor先把主角屏幕位置固定为角色中心常量减去偏移量（X减24、Y减16）。
3. 如果当前对象是怪物，委托CActor::DrawActor；否则委托CHero::DrawActor，并传递地图指针、焦点、阴影混合、屏幕坐标和阴影绘制参数。
4. 被委托绘制函数返回TRUE时，当前函数立即短路返回TRUE。

复刻提示：
- 主角固定屏幕锚点与地图滚动是分离设计：移动时地图/视口滚动而不是让主角无限偏离屏幕中心；Android相机和摇杆移动需保持该关系。
- DrawActor本身是按对象类型分派的薄层；底层角色/怪物绘制应保留独立职责，不宜将装备、怪物和主角绘制硬塞进单一流程。
- 请求的5450行未被工具返回，故只记录实际50行5400–5449；不声称该行已覆盖。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：DirectDraw窗口创建、设备生命周期与模式切换（请求1–600）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。两次请求1–300、301–600，各实际返回300行，合计600个连续行号，无重叠。

分析要点：
1. CWHDXGraphicWindow构造时初始化DirectDraw/Direct3D、字体、设备和表面指针，保存分辨率/BPP，设置窗口/设备模式、清空矩形和掩码信息，并将自身赋给静态单例指针。
2. 析构调用FreeDXGEnumModeResources与DestroyDXGObjects，清空默认处理器及静态窗口指针。
3. Create先创建基类Win32窗口，再枚举DirectDraw设备，调用CreateDXG，成功后设置ready标记并创建默认字体。
4. MainWndProcDXG将系统按键、移动、大小、销毁、光标消息分派到专用处理函数。
5. Alt+Enter切换窗口/全屏前先使窗口不可用、使纹理失效并销毁WIL纹理，再ResetDXG，最后恢复D3D纹理。
6. FindDriverAndDevice根据主设备/硬件加速标志挑选设备；DestroyDXGObjects负责显示模式、协作级别、设备、表面、D3D对象和字体清理；CreateDXG建立DirectDraw、主表面、D3D接口、设备和Viewport。

明确风险：
- Create中把SUCCEEDED宏结果存进HRESULT，导致原始失败码丢失，后续无法诊断具体错误。
- `FAILED(hr == CreatePrimarySurface())`先执行HRESULT相等比较再调用FAILED，比较结果是0/1，FAILED宏无法按预期识别创建失败；且调用结果未赋给hr。
- 全屏销毁路径在检查m_pDD空值前调用RestoreDisplayMode，可能空指针解引用。
- Release引用计数仍大于0时提前返回，清理可能中断；成员指针归零顺序和幂等性需核验。
- 设备枚举数为0或FindDriverAndDevice返回越界索引时，CreateDXG会直接索引数组；需显式校验。
- 反向设备枚举循环使用CHAR计数器，类型符号性和边界行为依赖编译器定义，宜使用有符号整型。
- UsedAndFreeMemoryCheck不检查m_pDD，调用方必须保证设备生命周期。

Android复刻提示：此模块的职责是窗口/图形设备生命周期与资源失效恢复，不是游戏场景逻辑。Android应将Surface生命周期、GPU设备/上下文重建、纹理缓存失效与资源恢复分离实现；Alt+Enter本身是Win32交互，不应照搬，但模式切换前后资源恢复语义必须保留。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：ResetDXG与表面/Z缓冲初始化（请求601–900）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 601–900，实际返回300行，连续无重叠；与此前1–600段相接。本文件总行数尚未在本轮重新完整确认，故不报告全文件专项覆盖比例。

分析要点：
1. CreateDXG尾部在D3D模式下创建ZBuffer，随后读取16位RGB mask信息并调用Init3DDeviceObjects。
2. ResetDXG先比较显示/设备模式参数；参数变化时销毁旧DXG对象，更新分辨率和模式标志，调整窗口样式，再调用CreateDXG并重建默认字体。
3. CreatePrimarySurface区分窗口模式（独立前后缓冲表面）和全屏模式（带flip的主表面及attached backbuffer），随后创建clipper并关联窗口。
4. UpdateBoundsWnd按窗口/全屏模式计算屏幕边界。
5. CreateZBuffer查询设备能力和表面尺寸，枚举深度格式，创建并附加ZBuffer，设置render target。
6. Init3DDeviceObjects初始化固定800×600投影参数、材质和世界/视图/投影矩阵。

风险：
- `if ( hr = FAILED(CreateDXG()) )`将bool写入HRESULT，判断可能有效但丢失原始错误码。
- CreatePrimarySurface在SetHWnd/SetClipper失败时释放clipper但未统一清空成员指针；重试与析构路径需核验所有权和幂等性。
- CreateZBuffer未检查GetCaps、GetSurfaceDesc、AddAttachedSurface、SetRenderTarget等返回值，且依赖设备和表面指针有效。
- Init3DDeviceObjects在检查m_pd3dDevice空值前调用SetMaterial，存在空指针解引用风险。
- ResetDXG失败后没有看到明确恢复旧模式/窗口样式的回滚；后续需追踪调用方如何处理半初始化状态。
- 固定800×600投影纵横比，Android适配屏幕时需保留逻辑坐标系与实际视口的映射，而不是直接改动原始逻辑比例。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：渲染状态、字体和文本绘制（请求901–1200）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 901–1200，实际返回300行。与已记录的601–900段相邻衔接；本文件其他区间尚有缺口，不报告全文件覆盖比例。

分析要点：该段完成Init3DDeviceObjects中的render state与texture stage state设置；实现CreateGameFont/CreateDefFont、StringPlus、IntToStr、PutsHan两个重载及GetStrLength。文本绘制通过DirectDraw surface GetDC进入GDI，设置背景/字体/文字颜色，调用TextOut或DrawText，再恢复字体并ReleaseDC。

风险：
- CreateGameFont仅在backbuffer非空时赋值nYsize；backbuffer为空时仍调用CreateFont，nYsize未初始化。
- GetDC的HRESULT未检查，失败后仍使用hDC；GetStrLength同样存在该问题。
- StringPlus使用strcpy向szResult追加，没有目标容量参数，且依赖调用方事先NUL初始化。
- GetStrLength使用vsprintf写入固定1024字节szBuf，格式化输入可导致栈缓冲区溢出。
- PutsHan在非默认字体时主动DeleteObject，要求调用者交付可销毁字体句柄；字体所有权边界不清晰。
- 多处GDI/DirectDraw状态设置和释放调用未检查返回值。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：字符串分行、16位色掩码与GDI绘图（请求1201–1500）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 1201–1500，实际返回300行；与901–1200连续。专项复读并非全文件阅读，本文件仍有大量未覆盖区间。

分析要点：`StringDivide`按测量文本宽度插入反引号作为分行标记；`GetRGBMaskInfoIN16Bits`读取DirectDraw像素格式并计算RGB mask的shift/count；`ConvertColor24To16`按mask位宽缩放并打包颜色；`DrawWithGDI`通过surface GetDC创建画笔/画刷执行线条、边框和填充。

风险：
- StringDivide输出参数没有容量参数，虽限制内部索引到MAX_PATH，仍无法保证调用者缓冲区大小；多字节字符按signed char和奇偶计数判断，依赖本地代码页，不适合UTF-8。
- GetRGBMaskInfoIN16Bits忽略GetPixelFormat失败；RGB mask为0时最低置位扫描可能无限移位，连续位计数也缺少位宽上限。
- ConvertColor24To16依赖mask shift/count有效，未校验为0或超出16位范围。
- DrawWithGDI未检查CreatePen/CreateSolidBrush返回值；本段末尾尚在函数内部，需后续区间确认全部分支和返回语义。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：裁剪绘制与内存图像绘制（请求1501–1800）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 1501–1800，实际返回300行；与1201–1500连续。

分析要点：本段结束DrawWithGDI并进入DrawWithImage、DrawWithImagePerLineClipRgn、DrawWithSurface、DrawWithImageForCompMemToMem。前两者将源WORD像素写入DirectDraw backbuffer并按屏幕/指定区域裁剪；DrawWithSurface通过Blt和源色键绘制；内存绘制函数根据每行宽度表扫描RLE数据，处理0xC0透明跳过、0xC1等标记并执行颜色替换。

风险：Lock HRESULT未直接检查；DrawWithSurface忽略Blt结果；输入源图指针及尺寸没有容量参数，无法在函数内证明行索引安全；RLE行宽表与命令字读取需要额外源长度约束。后续需读完CompMemToMem的解码循环并核对RLE协议，当前不能仅凭片段确定每种标记的全部语义。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：RLE图像绘制与染色（请求1801–2100、2101–2400）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。两个请求均为1-based inclusive，各实际返回300行，连续覆盖1801–2400，无重叠。

分析要点：继续追踪DrawWithImageForCompMemToMem、DrawWithImageForComp等函数。确认压缩图像绘制命令：0xC0后跟长度，表示透明跳过；0xC1后跟长度和原始像素，直接复制；0xC2/0xC3后跟长度及像素数据，分别使用两种选择色对原像素RGB分量进行比例着色。解码器根据累计行宽与裁剪矩形边界决定跳过、部分复制或整段复制/染色；每行末尾通过宽度表进入下一行。

风险：RLE源数据指针没有配套总长度，命令、长度及像素数据读取缺少边界证明；颜色掩码右移后的分母未验证非零；Lock HRESULT未直接检查；目标地址计算依赖裁剪结果和surface pitch；多个函数复制了相近解码逻辑，容易出现修复不一致。以上是本段代码静态分析，尚需与实际WIL/WIX解码输出及资源样本交叉验证。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：裁剪区域RLE绘制（请求2401–2700）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 2401–2700，实际返回300行，与此前2400行连续。

分析要点：继续分析DrawWithImageForCompClipRgnBase，绘制可见边界使用wClipWidth/wClipHeight，RLE控制码仍为0xC0透明跳过、0xC1原像素复制、0xC2/0xC3按选择色进行RGB分量比例染色；不同裁剪交界处分别跳过不可见源像素或只处理可见部分。

风险：裁剪矩形坐标、源图偏移和目标surface坐标需要逐分支验证；源RLE没有总长度参数，无法在函数内证明命令及像素读取安全；RGB通道mask分母可能为零；Lock HRESULT检查不足；不同分支的x推进量需结合完整循环确认没有漏读或重复读。当前仅记录静态分析，尚未以真实素材做像素级验证。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：压缩图像混合绘制（请求2701–3000）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 2701–3000，实际返回300行，与前一区间连续。

分析要点：DrawWithABlendCompDataWithBackBuffer对压缩源图与backbuffer目标像素执行逐通道混合。RLE仍处理0xC0透明跳过、0xC1原像素段和0xC2/0xC3染色段，并根据wClipWidth/wClipHeight裁剪。混合公式为 `(bOpa*(dst-src)+100*src)/100`。按公式推导，bOpa=0得到源像素，bOpa=100得到目标背景，参数更像背景权重/反向alpha而非通常的源图不透明度，需查调用点验证。

风险：bOpa没有显式限制在0..100；BYTE源/目标通道参与减法时的整数提升及负数转换需要按实际编译器验证；Lock HRESULT未检查；RLE源数据无总长度边界；裁剪偏移和pitch寻址需要继续逐分支检查。本段函数尚未结束，后续继续读取。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：染色混合与阴影绘制（请求3001–3300）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 3001–3300，实际返回300行，与上一段连续。

分析要点：继续核对染色分支的混合公式 `(dst-wanted)*bOpa/100+wanted`，bOpa=0时输出wanted色，bOpa=100时保留目标背景，因此bOpa不是通常直觉中的源图不透明度，更接近背景保留权重。随后进入DrawWithShadowABlend：shadow type 48直接跳过；49绘制斜向压缩投影，隔行跳过并按行偏移x/y；50绘制矩形投影；投影颜色来自pwShadowClrSrc[0]；bBlend控制纯色投影与混合绘制路径。

风险：pwShadowClrSrc未见空指针检查；未知shadow type下目标坐标可能未初始化；Lock HRESULT与失败后的Unlock路径需核对；RLE源数据边界未校验；bOpa未限幅；投影边界和裁剪逻辑尚未读完，待下一段继续。


## 本轮专项重复复核（2026-12-10 UTC；不增加唯一覆盖量）

### WindHorn/WHDXGraphic.cpp：阴影RLE绘制后半段（请求3301–3600）

参考源码SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，请求1-based inclusive 3301–3600，实际返回300行。此区间与本文件此前记录的3151–6295重叠，故仅登记为重复复核，不重复累计专项唯一行数。

分析要点：本段收束前一阴影/混合绘制逻辑，完整复核`DrawWithShadowABlend`的RLE行宽表读取、隔行投影、横向裁剪及两种绘制分支；随后开始`DrawWithABlendCompDataWithLightedColor`。

新增风险确认：
1. `pwShadowClrSrc[0]`在检查`pwShadowClrSrc`是否为空之前读取，存在空指针解引用风险。
2. BackBuffer Lock后若`ddsd.lpSurface`为空，函数直接return，没有Unlock；需确认DirectDraw锁失败时的资源状态与后续调用影响。
3. blend分支对左侧/右侧相交的RLE片段有条件分支但分支体为空；与完整落在裁剪区内的片段形成对照，可能导致跨界片段被整段跳过，而非按可见范围裁剪。
4. RLE宽度表、命令字、长度字和像素数据均没有总源缓冲区长度参数，无法在函数内证明读取不越界。
5. 非blend路径按`nCntCopyWord`执行`memcpy`，但函数签名没有表达`pwShadowClrSrc`可读容量，调用端必须保证至少对应数量的WORD。
6. 混合路径仍沿用`bOpa`百分比通道公式，未见范围约束；目标像素地址依赖裁剪判断和`lPitch`，需用边界样本验证。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：窗口与DirectDraw初始化（请求1–300）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 1–300，实际返回300行。与已记录的601–3300区间及3151–6295区间不重叠，本次新增唯一覆盖300行。

分析要点：文件开头声明DirectDraw设备枚举回调和静态设备信息数组；`CWHDXGraphicWindow::m_pxDXGWnd`为全局静态窗口指针，`GetDXGWindowPtr`直接返回。构造函数初始化DirectDraw/Direct3D设备、Z/前后缓冲、clipper、显示参数、掩码、窗口活动/ready状态、显存计数和默认进程指针，并把this写入全局指针。析构调用FreeDXGEnumModeResources和DestroyDXGObjects，随后清空默认进程及全局窗口指针。`Create`先建基类Win32窗口，调整窗口样式，调用DirectDrawEnumerateEx枚举设备，再调用CreateDXG，成功后设ready并创建默认字体。MainWndProcDXG处理系统键、窗口移动/尺寸/销毁、光标消息，其余交给基类。

风险：
1. `hr = SUCCEEDED(DirectDrawEnumerateEx(...))`以及内层对CreateDXG的相同写法，把布尔值写入HRESULT而非保留实际HRESULT，错误诊断信息丢失；分支虽可按0/1判断成功，但类型表达误导。
2. 基类窗口创建成功后若DirectDraw枚举或CreateDXG失败，当前片段未见销毁窗口/回滚已创建资源；需继续跟踪调用者与后续清理。
3. 静态单例指针在构造时无条件覆盖、析构时无条件置空；若意外创建多个实例，先构造实例可能被覆盖，任一实例析构又会清空另一个仍存活实例的入口。
4. `UsedAndFreeMemoryCheck`直接解引用m_pDD且忽略GetAvailableVidMem结果，设备未初始化或丢失时存在崩溃/旧计数风险。
5. 窗口样式修改、DirectDraw设备枚举回调及默认字体创建仍需结合后续实现核查错误处理与资源所有权。


## 本轮专项复读（2026-12-10 UTC）

### WindHorn/WHDXGraphic.cpp：窗口状态与DirectDraw对象生命周期（请求301–600）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 301–600，实际返回300行。该段填补此前1–300与601–900之间的空档，新增唯一覆盖300行。

分析要点：本段包含OnMove/OnDestroy、系统键处理（Enter触发窗口/全屏模式切换）、FindDriverAndDevice、DestroyDXGObjects、FreeDXGEnumModeResources和CreateDXG。全屏切换前先使窗口not-ready并失效/销毁纹理，ResetDXG后调用D3DTextr_RestoreAllTextures；设备选择按primary标志、GUID及硬件3D能力遍历枚举数组；DestroyDXGObjects恢复显示模式、释放D3D设备、前后/Z缓冲、clipper、D3D及DD对象和字体；CreateDXG创建DirectDraw对象、协作级别/显示模式、主表面、D3D接口/设备和viewport。

风险：
1. `OnSysKeyDown`在ResetDXG失败后只弹出错误框，仍继续RestoreAllTextures并将m_bIsWindowReady设TRUE，可能把失效设备状态重新暴露给渲染循环。
2. `FindDriverAndDevice`使用CHAR作为递减索引，正确性依赖设备数量小于CHAR可表示范围以及枚举数组计数有效；设备数为0时返回默认索引0，CreateDXG未验证索引是否有效。
3. `DestroyDXGObjects`在fullscreen分支中先调用`m_pDD->RestoreDisplayMode()`，之后才检查m_pDD是否为空；空指针时会崩溃。多个FAILED分支直接return，可能跳过其余COM对象释放。
4. `CreateDXG`中的`FAILED(hr == CreatePrimarySurface())`把HRESULT相等比较的布尔结果传给FAILED宏，比较结果为0/1，FAILED判断永远为false，主表面创建失败检测失效。
5. CreateDXG后续QueryInterface/CreateDevice/SetViewport失败时直接return，未在当前函数中回滚此前创建的DirectDraw、surface和D3D对象；需检查外层失败清理是否覆盖。


## 本轮专项重复复核（2026-12-10 UTC；不增加唯一覆盖量）

### WindHorn/WHDXGraphic.cpp：压缩图像亮度增强绘制（请求3601–3900）

源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。请求1-based inclusive 3601–3900，实际返回299行（请求范围内实际返回299行；按内容计数，不将缺失行补算）。该段落在此前large-file-analysis.md记录的3151–6295专项复读范围内，因此只登记为重复复核，不增加唯一覆盖行数。

分析要点：复核`DrawWithABlendCompDataWithLightedColor`，按RLE 0xC0透明跳过、0xC1原像素、0xC2/0xC3指定颜色染色路径读取源数据；对RGB通道提取、归一化和亮度增强，fBright为0.3，再写入backbuffer。不同横向裁剪情况使用不同循环分支。

风险：
1. 右边界裁剪分支写回像素时，蓝通道左移使用`bRShift`、红通道左移使用`bBShift`，与左边界和完整片段分支的通道shift对应关系不一致，疑似红蓝通道交换；必须用实际RGB565及其他掩码格式做像素级样本验证后才能定性为确定缺陷。
2. 多处按`mask >> shift`作为通道最大值分母，没有检查结果是否为0，异常掩码配置可能产生除零/无效浮点结果。
3. RLE源缓冲区仍没有显式总长度参数，宽度表、命令字、计数和像素段无法在函数内证明不越界。
4. BackBuffer Lock后仅检查`ddsd.lpSurface`，空指针时直接return；没有看到对应Unlock，需结合DirectDraw锁失败语义和调用约束确认。
5. 目标写入地址依赖裁剪坐标、nX/nY和lPitch，必须通过负坐标、边界贴合、窄裁剪和奇数pitch样本测试。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1–300）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 1–300，实际返回300行，新增专项覆盖300行。

分析：文件开头定义八方向5×5的g_SpitMap命中格模板；构造函数初始化怪物移动/搜索节拍、目标和经验归属指针、死亡/隐身/分身/逃跑/禁攻/任务/束缚等状态；MakeClone按种族信息调用AddCreatureSysop，复制主人、能力、状态、目标、最后击中者和方向，并登记召唤物列表；IsProperTarget按是否有主人判断可攻击目标；GetCharName拼接主人名字；WalkTo先检查束缚和逃跑怪物安全行走，再执行WalkXY；Die开头向最后击中者结算经验。

风险：`g_pMonRaceInfo[nMonRace]`无索引范围验证，取地址后的非空判断不能防越界；克隆复制多个对象指针，可能形成悬挂引用；召唤物列表登记返回值未检查；GetCharName使用无容量参数的strcpy/strcat拼接，可能溢出；WalkTo依赖地图指针及路径辅助函数有效；Die仅覆盖经验结算起始部分，掉落、对象清理和消息广播仍待续读。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求301–600）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 301–600，实际返回300行，新增专项覆盖300行。

分析：Die续接经验结算；当最后击杀者为怪物且其有玩家主人时，给主人计算并发放经验，随后散落物品、清空Master并调用基类Die。ScatterBagItems遍历怪物携带物品，调用DropItemDown(item,3,FALSE)后移除节点。Initialize从种族配置复制名称、亡灵属性、能力、经验、速度、攻击间隔、逃跑阈值、视野及外观。MakeGenItem生成普通物品索引字符串；MonGetRandomItems遍历怪物掉落表，生成金币、装备及其他物品。

风险：dynamic_cast得到pPlayerObject后未检查空指针即访问；DropItemDown返回值被忽略，节点仍被移除，失败时可能造成掉落丢失；Initialize反复直接索引全局种族表无范围检查；MakeGenItem使用sprintf写固定字段；装备掉落new后未判空；m_wCount为0时rand()%m_wCount除零；物品索引未验证即访问全局标准物品数组；AddNewNode返回值未检查。后续还需继续追踪掉落节点的数据所有权和DropItemDown失败语义。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求601–900）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 601–900，实际返回300行，新增专项覆盖300行；ObjectMonster.cpp累计专项覆盖1–900行，尚未完成全文件常规阅读。

分析：SearchViewRange先清零已有可见对象标志，再按搜索表遍历地图格，发现移动对象后更新可见对象，最后删除未重新出现的可见对象；SetLastHiter记录最后攻击者和经验归属者；Wondering随机转向或移动；GotoTargetXY依据目标坐标计算方向，必要时重新选择目标并尝试绕行；Struck选择合法攻击者并调整攻击间隔；Operate开始处理延迟消息队列。

风险：SearchViewRange依赖m_pMap、g_SearchTable长度及m_nViewRange/坐标有效；pOSObject->pObject的C风格转换依赖btType数据契约；删除不可见对象前delete，必须核验列表节点和对象的所有权；目标追踪仅优先检查可见列表首项，可能受插入顺序影响；攻击者与经验归属者均保存裸指针，生命周期需验证；Operate队列处理后续仍待阅读。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求901–1200）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 901–1200，实际返回300行，新增专项覆盖300行；该文件专项累计覆盖1–1200行。

分析：Operate先处理延迟队列，未到期消息重新入队，到期消息处理开血、物理受击和魔法受击；再处理普通消息队列，更新攻击者、伤害、生命魔法状态并解除圣光束缚，随后调用Run。MonsterNormalAttack按可见列表顺序选择目标；TargetInAttackRange判断周围八格；TargetInSpitRange使用5×5吐息模板；Attack广播命中；AttackTarget维护攻击节拍和目标地图一致性；Think开始处理分身模式。

风险：消息内裸指针生命周期未验证；普通队列Pop后未检查空指针即解引用；RM_MAGSTRUCK把对象指针转换成int存入lParam3，32/64位ABI可能截断；TargetInSpitRange和Attack依赖调用者先检查m_pTargetObject；目标选择依赖可见列表顺序；延迟队列Pop/Push失败语义待核对。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1201–1500）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 1201–1500，实际返回300行，新增专项覆盖300行；该文件专项累计覆盖1–1500行。

分析：InheritedRun在恢复治疗法术返回成功时触发Die，随后调用基类Run。CMonsterObject::Run先检查并清理死亡、幽灵、超距离或过期目标；处理圣光束缚、Think、攻击节拍、任务点、主人跟随、逃跑计时和目标移动。主人距离过远时SpaceMove到主人地图。ComeOut/ComeDown处理显形隐藏；ComeDown清理可见对象。CheckComeOut判断附近是否存在合法可见目标。普通怪物定期重新搜索敌人；鸡没有Run行为；雕像初始石化，MeltStoneAll唤醒附近同类石像。

风险：目标、主人、地图等裸指针依赖外部生命周期；SpaceMove/GetObject缺少本地空值/坐标保护；ComeDown删除可见对象后移除节点，所有权需确认；CheckComeOut未检查pVisibleObject->pObject；MeltStoneAll依赖_OBJECT_MONSTER标志与CMonsterObject类型一致；InheritedRun调用Die后仍调用基类Run，需验证死亡态安全性。


## 本轮大文件专项复读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1501–1800）

源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 1501–1800，实际返回300行，新增专项覆盖300行；该文件专项累计覆盖1–1800行。

分析：CScultureObject在石化状态下定时检查目标并群体唤醒；CScultureKingObject按血量危险等级召唤奴仆、解除石化并清理死亡/幽灵奴仆；CBeeQueen按攻击节拍生成延迟孵化消息，Operate处理RM_ZEN_BEE并创建蜜蜂；CDualAxeObject开始实现飞斧伤害、延迟受击消息及飞斧广播。

风险：石像王HP/MaxHP计算可能MaxHP为0且整数除法失真；奴仆列表GetData结果未判空；CallSlave依赖种族索引有效；蜂后PushQ返回值未检查；多个消息参数将对象指针转int，在64位下可能截断；FlyAxeAttack未检查目标指针；飞斧命中延迟对X/Y距离采用不对称公式，需核验意图。


## 本轮大文件专项续读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1801–2100）
源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 1801–2100，实际返回300行，新增唯一覆盖300行；该文件专项累计覆盖1–2100行。

分析：双斧怪物在目标距离与攻击节拍满足条件时执行连击飞斧，并在目标离开同地图时清空目标；闪电僵尸在未死亡、未幽灵且未中毒石化时按周期搜敌，靠近目标时调整退避位置并施放闪电穿透攻击；CRonObject收集周围地图对象执行范围攻击；小努玛、欧玛等怪物使用各自的搜敌间隔；石像人和食人草依据隐藏状态及周围目标显隐。

风险：
1. 多处将目标对象指针强转为int放入消息参数，64位进程存在截断风险。
2. 闪电伤害计算使用HIBYTE(DC)作为rand取模上界，若高字节为0则可能除零。
3. LightingAttack中第二次GetNextPosition的返回值未检查，坐标可能未被有效写入。
4. AroundAttack临时列表遍历时RemoveNode返回新节点，需确认列表节点和对象数据所有权，避免误删共享对象。
5. 多种Run实现直接解引用m_pTargetObject，安全性依赖目标生命周期和地图对象移除时清理逻辑。



## 本轮大文件专项续读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求2101–2400）
源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。请求1-based inclusive 2101–2400，实际返回300行，新增唯一覆盖300行；该文件专项累计覆盖1–2400行。

分析：食人草延续隐藏/显形及攻击流程；沙怪按血量阈值、显形持续时间和目标距离决定潜回地下；白骨怪首次运行时出土并重置移动时间；精灵及精灵战士支持首次出场、战斗触发变身、克隆另一形态并发送显隐/换脸消息；本段末尾开始CSpitSpiderMonster的吐息攻击实现。

风险：
1. 多处Run逻辑依赖m_pTargetObject、m_pMasterObject裸指针，需核对对象删除时的引用清理。
2. CElfWarriorMonster通过RM_CHANGEFACE把this和克隆对象指针强转int，64位存在截断风险。
3. MakeClone失败、KickException自我销毁/移除以及后续基类Run的先后关系需要结合对象管理器核实。
4. 沙怪距离判断使用X和Y同时超过阈值才潜回，需确认是否为有意的矩形距离定义。
5. 蜘蛛SpitAttack仅读到函数开头，伤害计算、路径、广播和目标有效性检查留待后续。



## 2026-12-10 专项续读：ObjectMonster.cpp 尾段（2401–2491）

- 文件：`LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源文件 SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 本轮请求：2401–2700；实际返回：2401–2491，共91行。文件在2491行结束，未返回2492行以后内容。
- 专项唯一新增覆盖：91行；结合此前连续覆盖1–2400，专项累计覆盖1–2491，无重叠。
- **状态：该文件专项分段已到EOF；不因此自动计入常规完整阅读或理解完成。**

### 本段行为理解

1. **蜘蛛吐息范围攻击**：按DC高/低字节生成基础伤害；伤害不大于0则退出。先广播RM_HIT，再按方向对应的`g_SpitMap`扫描以当前坐标为中心的4×4区域。
2. **目标筛选与命中**：对每个格子调用地图`GetObject`，排除自身并用`IsProperTarget`筛选；目标`m_btSpeedPoint`非零时，以随机值和攻击者`m_btHitPoint`比较决定是否命中。
3. **伤害与延迟反馈**：命中后经`GetMagStruckDamage`计算伤害，调用目标`StruckDamage`，再加入延迟`RM_STRUCK`消息，参数包括伤害、当前HP、最大HP、攻击者指针强转的整数值及300延迟。旧版中毒逻辑仅留注释，没有实际执行。
4. **AttackTarget**：目标在吐息范围内且超过下一次攻击间隔时，更新攻击/目标关注tick，执行吐息并解除神圣束缚；目标离开范围时，若目标不在同一地图则刷新目标坐标，若仍在同地图则清除目标指针并把目标坐标置为-1。

### 风险与待核验

- `AddDelayProcess(..., (int)this, ...)`将对象指针压入int参数，64位构建存在截断风险；应核查延迟消息参数的实际类型和消费位置。
- `nDamage`在扫描循环中被`GetMagStruckDamage`结果覆盖，后续命中目标是否继续使用已修正的伤害值，需结合该函数实现确认；若其结果依赖目标抗性，可能导致同一次群攻不同目标之间错误串用伤害。
- `g_SpitMap`扫描区域与地图边界检查依赖`GetObject`内部保证；需要确认越界坐标是否安全返回空对象。
- `m_btSpeedPoint`非零判断避免了取模0，但命中概率边界、`m_btHitPoint`取值范围及随机数分布仍需结合属性初始化核对。
- `AttackTarget`在同地图但超出吐息范围时直接清除目标，而跨地图时保留指针并仅刷新坐标；这一区别需要结合怪物寻敌/跨地图对象生命周期确认是否符合预期。

### 专项阶段结论

ObjectMonster.cpp 本轮完成剩余尾段阅读，专项覆盖推进至EOF。该文件包含多种怪物AI/技能实现，完成分段阅读不代表已理解全部怪物行为；后续应按函数族交叉核验对象生命周期、地图占位、目标指针和延迟消息队列。


## 2026-12-10 专项续读：ObjectPlayer.cpp 起始段（1–300）

- 文件：`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源文件 SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- 本轮请求及实际返回：1–300，共300行。
- 与既有专项区间251–3211重叠：251–300，共50行重复核对；新增唯一覆盖1–250，共250行。
- 合并后专项唯一覆盖：1–3211，连续完整到达EOF。此专项覆盖仍独立于常规完整文件审计状态。

### 本段行为理解

1. **玩家对象初始化**：构造函数委托`Constructor()`，初始化玩家对象类型、视野范围12、搜索tick、死亡/管理员/捕获标志、灯光和最后哭喊时间等状态。
2. **攻击目标模式**：`IsProperTarget`读取用户攻击模式。当前有效实现仅明确实现HAM_ALL（排除NPC）与HAM_PEACE（仅动物）；HAM_GROUP、HAM_GUILD、HAM_PKATTACK的旧规则留在注释中，当前分支直接返回FALSE。其后原有安全区、PK等级、地图移动保护、召唤物主人关系等规则同样是注释，不可当作当前生效逻辑。
3. **学习技能书**：`ReadBook`检查用户信息、技能是否已学、技能职业和等级要求；分配技能记录并加入用户技能链表，重算能力，再组装`SM_ADDMAGIC`客户端记录，经6-bit编码后发送。
4. **消耗品**：`EatItem`依据标准物品模式/形状增加生命、魔法或临时增益；`ServerGetEatItem`依据物品模式处理普通药品和技能书，移除成功消耗的物品，可能开放远程/半月技能，并发送成功/失败消息。
5. **消息编码**：技能记录复制效果、效果类型、需求、训练、默认法术和延迟字段，固定使用256字节编码缓冲区。

### 风险与待核验

- `IsProperTarget`仅判空目标指针，却直接解引用`m_pUserInfo`；无用户信息的构造路径（`CPlayerObject()`）若调用该函数可能空指针访问。
- 当前攻击模式中组队、行会、PK攻击模式实现被注释，不能假设原版完整规则仍在运行；应追踪调用方是否另有保护逻辑。
- `GetCharName`使用`strcpy`，接口没有容量参数；调用方必须保证目标缓冲区足够。
- `EatItem`未自行检查`m_pUserInfo`，且通过标准索引访问`g_pStdItemEtc`，索引有效性依赖调用者。
- `ServerGetEatItem`使用外部传入`nItemIndex`索引物品表，未见本函数内边界检查；需核对消息入口的索引校验。
- `ReadBook`将技能记录加入链表后假设`AddNewNode`成功且拥有该对象；若加入失败或异常，所有权/泄漏行为需核验。
- `fnEncode6BitBufA`返回的`nPos`直接用于写终止符，需确认编码失败/缓冲区不足时返回约定，防止`szEncodeMsg[nPos]`越界。
- 本段`SendAddItem`仅出现开头，后续消息组装位于下一段；不可根据当前片段推断完整物品同步流程。

### 专项进展

ObjectPlayer.cpp此前已专项覆盖251–3211；本轮补读开头1–300，重复核验251–300，现可合并为1–3211连续唯一覆盖。该专项线对此文件到达EOF，但常规逐文件完整阅读审计仍需单独完成。


## 2026-12-10 专项阅读：Handler_Map.cpp 全文件（1–752）

- 文件：`LegendOfMir2_Server/GameSvr/Handler_Map.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源文件 SHA：`a9db48abfd692d0e5fcae6cc77a6920c0c309a96`
- 请求区间及实际返回：1–300（300行）、301–600（300行）、601–900（实际601–752，共152行）。文件在752行结束。
- 专项唯一覆盖：752行，连续1–752，无重复。
- 本文件专项到EOF；不自动代表常规完整阅读已完成。

### 模块职责与执行语义

1. **地图对象与地图加载**：`LoadMap`从`CMapInfo`复制地图文件名/显示名、系列值，生成`.map`文件名并调用`LoadMapData`。地图加载从注册表取得MapFileLoc，读取MAPFILEHEADER，跳过TILEINFO区，读取CELLINFO数组，将格子阻挡标记和Light/Event字段复制到运行时`CMapCellInfo[]`，最后把地图对象加入全局地图列表。
2. **地图查询**：`GetMap`遍历全局地图链表按地图名查找；`GetMapCellInfo`由地图坐标映射格子；`CanMove`先检查格子0x01可走标志，再检查占格的活动对象，按fFlag决定是否允许穿越。
3. **门与事件**：`CheckDoorEvent`从LightNEvent位域解析门事件编号和前/后向地图移动类型；`CheckEvent`提取事件编码。
4. **对象占位**：`AddNewObject`为可占位格创建对象列表节点，保存对象类型、裸指针和加入tick；`RemoveObject`按对象指针+类型移除；`GetObject/GetMapObject/GetAllObject/GetDupCount`查询格子内移动对象；`GetItem/GetEvent`按类型检索物品和事件对象。
5. **移动与安全格**：`MoveToMovingObject`先移除旧格对象，再向新格插入；`GetDropPosition`用搜索表寻找没有地面物品的格子；`CanSafeWalk`检查格子内事件伤害值。

### 高风险缺陷与证据

- **FreeMapData 清理尺寸错误**：函数开头先对`m_stMapFH`执行`ZeroMemory`，随后再以`m_stMapFH.shWidth * shHeight`作为释放对象列表的循环上限，结果始终为0；因此各格子`m_xpObjectList`不会逐个delete，随后只释放数组本身，格子列表泄漏。应先保存尺寸再清零头信息，或把分配数量作为独立成员保存。
- **LoadMapData 文件校验不足**：未验证文件头ReadFile实际字节数、宽高合法性、乘法溢出、跳过TILEINFO后的偏移范围和CELLINFO读取长度；损坏/恶意地图可能触发超大分配、越界或使用未完整初始化数据。
- **LoadMapData 失败路径泄漏**：CELLINFO临时数组分配成功但运行时格子数组分配失败时，临时数组的delete位于后续成功分支内；该失败路径可能泄漏临时数组。读取失败也没有完整清理/检查。
- **LoadMap路径缓冲区风险**：`szFullName[15]`接收文件名加`.map`，未验证nLen最大值；空字符串时`memlen()-1`可能下溢。LoadMapData的路径由128字符注册表缓冲区与256字符文件路径拼接，注册表返回值、终止符和总长度均未检查。
- **GetMap前缀匹配**：用请求名长度执行memcmp，没有检查两个字符串长度完全相等，较短请求名可能命中更长地图名的前缀。
- **IsValidObject疑似逻辑错误**：`if (pCharObject = (CCharObject*)pOSObject->pObject)`是赋值而非与传入参数比较；只要对象指针非空就返回TRUE，传入的pCharObject参数被覆盖，函数语义需核对是否原意为对象存在性或排除自身。
- **对象插入失败不回滚**：`MoveToMovingObject`先成功RemoveObject再AddNewObject；新格不可用或内存分配失败时旧格已删除，地图对象占位丢失，缺少事务式回滚。
- **AddNewObject分配检查不完整**：若格子列表new失败，后续仍可能通过空指针调用AddNewNode；节点分配成功但AddNewNode失败时没有释放节点。
- **并发保护缺失**：CMapCellInfo构造/析构中的临界区初始化与销毁，以及多个读写函数的Enter/LeaveCriticalSection均被注释。若对象管理和地图查询跨线程并行，链表遍历、增删可能竞争甚至悬空访问；实际线程模型需追踪后判断。
- **对象指针有效性**：GetObject/GetMapObject/GetAllObject等从列表取裸指针后直接读取死亡/幽灵标志，依赖对象销毁前先从所有格子列表移除；必须核验对象生命周期顺序。
- **GetDropPosition搜索表边界**：循环次数`4*nRange*(nRange+1)`依赖`g_SearchTable`长度及nRange上限，当前函数没有范围校验。
- **CanSafeWalk返回值**：在函数返回BOOL的上下文中，格子不可占位时返回NULL（数值等价FALSE），虽可编译但语义不清；事件指针也未显式判空。

### Android移植意义

地图运行时数据模型至少需要区分：静态地图格子属性（阻挡、门/事件位域）、动态对象占位列表、地面物品/事件对象，以及地图坐标到格子索引的转换。不能只解码MAP图像就视为地图系统完成。Android端应以明确尺寸和边界校验解析MAP文件，以稳定对象ID/句柄代替裸指针跨队列传递，并为格子对象增删提供原子/事务式更新；线程保护策略需根据实际更新线程模型制定。


## 2026-12-10 专项阅读：Handler_CommonDB.cpp（本轮1–553）

- 文件：`LegendOfMir2_Server/GameSvr/Handler_CommonDB.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源文件 SHA：`579daf57c2173dc5c084684c9f8fe77fd88cfbe3`
- 请求区间与实际返回：1–300（300行）、301–600（实际253行）；累计唯一覆盖1–553，无重复。本轮请求601–900返回空，确认文件在553行结束；专项已到EOF。

### 已读模块与语义

1. `InitMapInfo`：先COUNT再分配地图信息数组，再逐条读取地图文件名、显示名、属性与系列字段。
2. 标准物品装载：`InitStdItemEtcInfo`与`InitStdItemSpecial`分别装载杂项物品和主物品表，字段由SQL文本转为整数/窄整数。
3. 怪物生成与掉落：`InitMonsterGenInfo`读取地图、怪物名、刷新周期、数量和坐标/区域；刷新分钟乘60000写入DWORD。 `InitMonItemInfo`按怪物索引构造掉落条目并挂入怪物物品链表。
4. 怪物种族：`InitMonRaceInfo`读取种族属性、生命魔法、攻防、速度、经验、元素抗性等，完成后调用InitMonItemInfo。
5. 商人、魔法、地图移动事件：分别加载NPC位置外观、技能效果/职业/等级训练需求，以及地图传送源/目的坐标和开关状态。
6. 查询函数：`GetMagicInfo`先尝试索引直达再线性查找；怪物生成和种族信息按名称长度及memcmp精确匹配。

### 风险与待核验

- 多个Init函数COUNT结果仅在Execute/Fetch成功时赋值，但之后仅判断计数小于0；初值若为0或旧全局值残留，失败可能被当作空数据或沿用旧计数继续分配。
- 计数为0时仍new[0]，不一定是逻辑错误，但调用者必须识别空表；数组分配结果多数未判空，后续直接写入。
- COUNT与SELECT分两条查询，期间数据库记录变化会导致实际Fetch行数与预分配计数不一致；循环忽略Fetch提前失败，数组尾部可能保持未初始化状态。
- 多个数据库文本字段直接strcpy到固定数组（地图名、物品名、怪物名、NPC名、地图文件名等），没有目标容量检查；字段NULL时传给strcpy/atoi也可能出错。
- `atoi`不报告格式错误、溢出或NULL，随后再窄化到BYTE/WORD/SHORT可能截断；需对照DB schema和结构体字段范围。
- `InitMonItemInfo`检查`nMonIndex <= g_nNumOfMonRaceInfo`但未检查下界，且若数组按0..count-1分配，等于count仍越界；还未检查AddNewNode结果。怪物条目分配成功但索引无效时未释放，存在泄漏。
- `InitMapInfo`和其他数组装载函数对第二次初始化的旧全局数组释放/替换策略尚未在本段确认。
- `GetMagicInfo`在扫描前直接读取`g_pMagicInfo[nMagicID]`，未验证指针、负数或上界；只有命中快速索引才安全，否则首个访问本身可能越界。
- `GetMonGenInfo`/`GetMonRaceInfo`使用`memlen()-1`，对NULL或空字符串可能产生无效长度；全局数组/计数一致性依赖初始化成功。
- 刷新分钟乘60000后写入DWORD，需核验字段宽度和上限；负数或过大输入可发生转换/溢出。

### Android移植意义

这部分是服务器侧公共静态数据的数据库装载层，不应直接照搬ODBC或Win32全局数组。Android单机/局域网架构应将表数据转换为有版本、有长度校验的资源包或本地数据库模型；装载阶段验证行数、字段范围、索引闭区间与字符串编码，并以不可变快照替换全局数据，避免半加载状态被游戏逻辑读取。


### EOF核验补记（2026-12-10）

再次请求`Handler_CommonDB.cpp`第601–900行，源码服务返回空内容；结合此前1–300返回300行、301–600返回253行，确认文件实际末行553。专项唯一覆盖为1–553行，已经到EOF；SHA仍为`579daf57c2173dc5c084684c9f8fe77fd88cfbe3`。该文件专项阅读现标记完成，但其常规逐文件审计状态仍需由audit独立决定。


## 2026-12-10 专项阅读：Handler_Item.cpp 全文件（1–346）

- 文件：`LegendOfMir2_Server/GameSvr/Handler_Item.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源 SHA：`535128404c6e7c95ab5963425b03ad5d3feedfb1`
- 请求与实际返回：1–300（300行）、301–600（实际46行）；601–900返回空，确认末行346。
- 专项唯一覆盖：1–346，共346行，无重复，已到EOF。该专项覆盖不替代常规文件审计。

### 职责与数据语义

1. `CItem::GetUpgrade`：按连续成功的随机判定累加强化点，首次失败即停止；概率呈几何递减。
2. `CStdItem::GetStandardItem`与`CStdItemSpecial::GetStandardItem`：将服务器标准物品字段转换为客户端物品记录，窄化模式、形状、重量、外观、耐久、来源、需求等级与价格等字段。
3. `GetUpgradeStdItem`：依据btType=武器/防具/首饰，把用户物品btValue中的随机属性叠加到基础属性，组合为WORD高低字节；默认分支清零部分属性。
4. `UpgradeRandomItem`：为武器、防具、首饰生成不同概率的DC/MC/SC/AC/MAC、命中/攻速、耐久和来源强化值；耐久上限限制到65000。
5. `ApplyItemParameters`：将装备附加属性累加到角色能力。武器映射命中、攻速、幸运/诅咒；防具叠加AC/MAC；首饰依据wStdMode进一步映射抗毒、恢复、命中、敏捷等属性；最后统一叠加DC/MC/SC。

### 风险与核验点

- `GetUpgrade(nCount,nRandom)`未检查nRandom为0，存在模零；nCount为负则静默返回0。rand()%nRandom有模偏差且共享全局PRNG状态。
- 客户端标准物品结构的szName容量未在本文件验证，CStdItem使用strcpy；特殊物品用memcpy(memlen(szName))，同样依赖源字符串终止与目标容量。
- 多处DWORD/WORD/UINT/BYTE窄化可能截断；装备基础属性与强化增量通过MAKEWORD组合，需确认字段范围及高低字节协议约定。
- `GetUpgradeStdItem`未检查lpClientItemRcd、lpUserItemRcd是否为空；btValue[0..7]的有效长度由结构定义约束，本函数未验证。
- `UpgradeRandomItem`接收btValue裸指针并写入多个固定索引，没有长度参数；调用方必须保证至少8字节并明确初始化旧值，否则未命中的随机分支不会清零旧强化数据。
- `ApplyItemParameters`未检查能力对象指针；MAKEWORD/累加可能发生BYTE/WORD回绕，负攻速或极端属性值的语义需要结合角色属性定义核验。
- 注释掉的旧实现与当前btType分支不同，不能把注释代码当作运行逻辑；btType default分支只清零若干属性，其他字段保留调用前值。
- 随机概率由每次调用消耗多次rand决定，调用顺序变化会改变后续随机序列；Android复刻若要求结果一致，需确定随机数算法、种子与调用顺序，而不能简单替换成平台默认随机源。

### Android移植意义

该文件属于服务端物品属性/强化逻辑，不是WIL/WIX图像资源解析。Android单机模拟服务端若要复刻强化显示和角色面板，必须明确服务器物品基础字段、用户btValue强化字节、客户端物品记录的字段映射，并在协议层固定字节宽度与符号/溢出规则。属性映射应由统一纯函数实现并配套边界测试，避免UI显示与角色计算采用两套不同规则。


## 2026-12-10 专项阅读：SockMsg_DBSrv.cpp 全文件（1–349）

- 文件：`LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源 SHA：`4620b39f686b840d3dc2b2699454b556471de7b6`
- 请求与实际返回：1–300（300行）、301–600（49行）；601–900返回空，确认EOF为349行。
- 专项唯一覆盖：1–349，共349行，无重复，已到EOF。

### 职责与处理流程

1. `ProcReceiveBuffer`将上次残留数据与本次recv数据拼接，按'#'起始、'!'结束拆分消息帧。
2. 从帧内提取认证值和6-bit编码消息，利用认证值异或0xAA及消息长度生成校验字段，匹配尾部校验后调用`fnDecodeMessageA`解析基础消息头。
3. `DBR_LOADHUMANRCD2`创建待装载角色节点，解码人物记录并保存附加数据。
4. `DBR_LOADHUMANRCD`恢复人物、普通物品、魔法、装备及坐骑记录，随后初始化玩家对象并切换到游戏模式。
5. `DBR_MAKEITEMRCD`和`DBR_MAKEITEMRCD2`恢复新物品，构造客户端物品属性记录，再编码为6-bit数据通过玩家套接字发送`SM_ADDITEM`。
6. `OnClientSockMsg`处理FD_CONNECT/FD_CLOSE/FD_READ；连接成功后启动登录、玩家、怪物、NPC处理线程并初始化服务端监听套接字。

### 风险与核验点

- 接收缓冲区拼接未检查`g_nRemainBuffLen+nRecv+1`是否超过`DATA_BUFSIZE`；`g_szRemainBuff`同样是固定容量，未见残包长度上限检查。
- `szBuff`局部数组写入时未检查本次recv长度、负值和累计长度；`memmove`复制`nRecv+1`字节，要求调用者额外提供终止符，但FD_READ的recv缓冲区只按8096字节接收，且随后执行`szPacket[nRecv]='\\0'`，当nRecv等于缓冲区容量时越界；recv返回SOCKET_ERROR或0也未在写终止符前妥善分支处理。
- 帧拆分逻辑依赖'#'和'!'分隔符，未见转义/长度字段；恶意或损坏数据可能造成扫描边界、拼帧状态和校验处理异常。
- 校验字段计算与`memlen(pszDevide)-1`依赖分隔符和终止符布局，未对解码输入长度、nPos返回值或解码失败作完整检查。
- 多处从`DefMsg.nRecog`强转对象指针并立即解引用，协议字段与进程内指针绑定，跨进程/跨架构不安全；必须核对这些消息是否仅在同一进程内部转发，及指针是否可能在异步期间失效。
- 人物/物品/魔法/坐骑解码时未统一校验数据剩余长度是否足够；计数来自wParam/wSeries，未明确与实际帧长度、容器上限对应。
- 多处new后只检查单个指针，但列表插入结果、解码返回长度、后续索引范围未检查；异常中断时已分配节点可能泄漏或造成部分恢复状态。
- `g_pStdItemSpecial[lpTItemRcd->nStdIndex]`未在此处校验索引范围；`tClientItemRcd`在普通物品分支可能只写入部分字段，需追踪标准物品填充路径确认未初始化字段风险。
- FD_CONNECT启动多线程仅以第一个线程创建成功作为门槛，后续线程句柄覆盖且未见关闭；某些线程创建失败未回滚已启动线程。
- FD_READ调用recv后未先处理错误码/零字节关闭；FD_CLOSE仅关闭socket，需核对残留缓冲和工作线程停止/重连状态。
- `ProcReceiveBuffer`使用全局残包缓存和长度，若多个套接字/线程并发进入，缺少连接级隔离与同步，可能串包或数据竞争。

### Android移植意义

Android客户端/单机模拟层不能照搬把指针塞入消息字段的进程内协议做法。应将消息改为固定宽度字段与显式对象ID，使用长度前缀帧、连接级增量解码器和有界缓存；先验证帧长度、计数、索引和编码返回值，再构造不可变角色快照。物品/魔法/坐骑恢复应有事务式提交，避免部分解码后角色状态处于半初始化状态。


## 2026-12-10 专项阅读：ObjectPlayerAdmin.cpp 全文件（1–303）

- 文件：`LegendOfMir2_Server/GameSvr/ObjectPlayerAdmin.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源 SHA：`a0672969cdc802d5e29310ea6bb66f0180575e84`
- 请求与实际返回：1–300（300行）、301–600（实际3行）；601–900返回空，确认EOF为303行。
- 专项唯一覆盖：1–303，共303行，无重复，已到EOF。

### 职责与行为

该文件主要实现`CPlayerObject`的GM/管理员命令处理：装备前缀修改并写DB、随机地图坐标传送、指定坐标传送、按名称召唤怪物、坐标批量召唤、生成物品、职业切换、技能等级提升、输出附近怪物详细属性、修改头发/衣服颜色与发型，以及召唤并登记奴仆怪物。

### 风险与依赖

- `CmdRandomSpaceMove`根据地图高度选择边缘距离，随后以`width-edge-1`和`height-edge-1`作为rand模数；窄地图可能导致零或负模数。调用`GetAvailablePosition`仅检查一次候选点，需确认其搜索边界与失败回滚。
- `CmdFreeSpaceMove`把字符串转整数后直接传给CanMove；坐标范围、解析失败与地图边界依赖CanMove内部防护。
- `CmdCallMakeMonster`和`CmdCallMakeSlaveMonster`使用输入数量循环，未在本文件统一限制；坐标版仅将数量上限设为500，但负数/零语义未明。
- `CmdChangeItemPrefix`对GM传入前缀直接strcpy到装备记录，未见长度检查；并使用装备标准索引访问全局数组。
- `CmdChangeJob`使用LoadString的资源长度和WideCharToMultiByte转换，存在代码页依赖；用输入长度比较前缀，可能接受名称前缀而非完整相等。
- `CmdMakeFullSkill`通过技能名称前缀匹配，等级仅限制上限3而未限制下限；技能记录找到后修改并排队同步，持久化依赖后续消息处理。
- `CmdSendMonsterLevelInfos`使用固定1024字符缓冲和wsprintf格式化多字段，名称/地图名长度和最终输出长度缺乏显式容量约束。
- 染色/发型命令直接写入特征字段并广播RM_TURN，未见颜色/发型取值范围检查。
- 奴仆召唤将对象指针放入从属列表并设置master指针，必须核验对象销毁、主人离线及列表清理时的双向生命周期。
- GM权限检查不在这些成员函数内部；必须继续追踪命令解析入口，确认非管理员无法直接调用。

### Android复刻意义

这些命令不是客户端UI逻辑，而是服务端管理功能。Android单机模拟若保留GM功能，应把命令参数解析、权限、范围验证与游戏状态变更分层；所有生成对象/物品操作应走统一状态事务，并同步地图对象列表、角色属性与持久化快照。普通玩家控制界面不应直接暴露这些接口。


## 2026-12-10 专项阅读：ServerSockHandler.cpp 全文件（1–283）

- 文件：`LegendOfMir2_Server/Def/ServerSockHandler.cpp`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`877461768c7f6c2ae1e554f1529f657b9e0152b0`
- 请求与实际返回：1–300（实际284行）；301–600、601–900均为空，确认EOF为283行。
- 专项唯一覆盖：1–283，共283行，无重复。

### 职责与结构

1. `InitThread`通过_beginthreadex启动线程并立即关闭线程句柄，线程继续运行但调用方不再持有等待/取消句柄。
2. `InitServerSocket`创建TCP监听socket，绑定INADDR_ANY和端口，listen后根据编译宏选择WSAAsyncSelect或IOCP路径，并启动AcceptThread。
3. `ClearSocket`设置SO_LINGER为立即关闭，再closesocket并置INVALID_SOCKET。
4. `ConnectToServer`关闭旧socket、创建新socket、转换IP地址、注册异步事件并调用connect。
5. `CheckSocketError`将Winsock错误映射为日志文本或资源提示。
6. IOCP路径通过CreateIoCompletionPort建立完成端口，并按CPU数量乘线程系数启动ServerWorkerThread。

### 风险与待核验

- InitServerSocket在socket/bind/listen/WSAAsyncSelect或线程创建失败时，多条路径直接返回，没有统一关闭已创建socket/IOCP资源；调用方重试可能遗留句柄。
- ConnectToServer的返回语义值得重点核对：connect立即成功后函数仍落到FALSE；仅WSAEWOULDBLOCK返回TRUE；其他失败也返回FALSE。调用者必须依赖异步FD_CONNECT才能区分状态，否则容易误判。
- ConnectToServer在WideCharToMultiByte和inet_addr处未检查转换失败；szIP固定24字节，IPv4文本尚可但输入异常/IPv6不支持。
- lpServerIP为空时，dwIP字节重排依赖调用者提供的DWORD字节序约定，必须用测试向量核验。
- CreateIOCPWorkerThread对g_hIOCP的状态判断使用INVALID_HANDLE_VALUE，但初始值是NULL；创建失败和部分worker创建失败时没有完整回滚，已创建worker继续运行。
- worker线程数量按处理器数量乘nThread，缺少资源上限；线程句柄立即关闭，后续无法join或检查退出码。
- InitThread将函数指针强转为_beginthreadex签名，要求回调调用约定与返回类型完全一致；错误签名可能导致ABI问题。
- ClearSocket采用linger=0，属于abortive close，可能丢弃未发送数据；是否符合各Gate/Server协议关闭语义需调用点核验。
- CheckSocketError只根据WSAGETSELECTERROR取错误，返回TRUE代表未命中列举错误，不等于socket操作成功；调用者必须结合事件类型处理。
- 多种编译宏分支(_SOCKET_ASYNC_IO/_SOCKET_OVERLAPPED_IO/IOCP)并存，必须确认正式工程实际定义哪一条，不能将未编译路径当作实际运行架构。

### Android移植意义

Android网络模块不应复刻Win32窗口消息驱动的WSAAsyncSelect或IOCP接口表面。应抽象监听/连接/读写/关闭状态机，统一异步成功与进行中语义，按连接隔离接收缓存，并用有界执行器处理业务消息。网络传输层只交付字节流，帧解码层处理边界，业务层不持有socket平台对象。


## 2026-12-10 专项阅读：ObjectPlayerAdminSaid.cpp 全文件（1–346）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`7e587812410bbe1dc108c5742bf4bcd084ddbc4f`
- 请求1–500，实际返回347行；确认EOF为346行。
- 唯一覆盖1–346，共346行，无重复。

### 职责与处理流程

1. `InitAdminCommandList`从AdminCmd.DLL按连续资源ID读取管理员命令文本，转换为ANSI并保存到全局链表。
2. `UnInitAdminCommandList`遍历命令表，释放命令字符串并移除节点。
3. `ProcessForAdminSaid`只处理首字符为@的聊天文本；先切分命令名，再逐项匹配资源命令表。
4. 命令参数按空格原地切成最多四段，switch按资源ID调用具体GM逻辑。
5. 实际启用的功能包括怪物生成、随机/自由移动、等级修改、查看地图名/怪物等级、生成物品、技能全修、职业/性别修改、召唤奴仆、染发染装、发型、物品前缀、录制开关和脚本对象创建；许多枚举命令仅保留空case。

### 风险与待核验

- `InitAdminCommandList`的nLen按TCHAR长度乘sizeof(TCHAR)计算后分配char[]，在UNICODE下虽通常偏大，但字符编码转换的实际输出长度和失败仍未核验；LoadString失败可能留下未初始化字符串。
- 命令匹配使用memcmp比较输入命令前缀长度，缺少输入字符串剩余长度保护，也没有要求命令名后必须是空格或字符串结尾，存在前缀误匹配/边界风险。
- 参数解析直接修改原始聊天缓冲区，最多拆四段；不支持引号、转义、连续空格和参数内空格，且参数指针生命周期绑定输入缓冲区。
- 管理命令函数依赖m_pUserInfo、m_pMap等对象，调用前未统一验证空指针/角色状态。
- 等级设置使用`_MIN(40, value)`只限制上界，没有明确限制下界；AnsiStrToVal的非法输入和溢出语义也不可靠。
- 地图消息拼接通过memcpy复制地图名但没有检查目标szMsg剩余容量，也未显式追加终止符。
- 录制开关在fopen失败后仍然打开逻辑状态；关闭时未检查m_hCaptureFile是否有效，可能fclose空指针或无效句柄。
- 管理命令列表初始化/释放依赖全局链表线程安全和所有权约定；资源DLL必须在命令文本复制完成后才能卸载。
- bool字段用按位取反翻转，依赖BOOL式存储约定；若成员真为C++ bool，行为和意图不一致。
- 管理命令入口是否经过管理员权限认证未在本文件中体现，必须追踪聊天消息路由和服务端角色权限。

### Android/服务端复刻意义

不要把GM命令直接混入普通玩家聊天命令处理。应采用权限检查、命令注册表、类型化参数解析、范围校验和审计日志；GM功能由服务端授权后执行。客户端仅显示允许的提示，不能成为权限判定主体。资源字符串由本地化资源表加载，避免依赖Windows DLL资源。


## 2026-12-10 专项阅读：GameGate/ClientSockMsg.cpp 全文件（1–343）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`909963c13bf33fe41c1b3ef7dc8c04fe29f825d2`
- 请求1–500，实际返回343行，确认EOF为343行。
- 专项唯一覆盖1–343，共343行，无重复。

### 职责与数据路径

1. `ProcMakeSocketStr`将内部GM_DATA消息转换为`#...!`格式，写入目标会话的SendBuffer。
2. `ProcReceiveBuffer`把网络收到的数据与全局残包拼接，扫描内部消息头`0xAA55AA55`，按GM标识分派心跳、用户索引、确认和数据包。
3. `OnClientSockMsg`处理FD_CONNECT，启动消息处理线程和基于WSA事件的客户端接收线程。
4. `ClientWorkerThread`提交重叠WSARecv，等待事件完成后把字节流交给ProcReceiveBuffer，再提交下一次接收。

### 风险与待核验

- `g_szRemainBuff`与`g_nRemainBuffLen`是全局单份缓存，不按socket/连接隔离；多连接或重连残留会串包。
- `ProcReceiveBuffer`使用`szBuff[DATA_BUFSIZE]`，但拼接前没有验证`g_nRemainBuffLen+nRecv+1`上限，可能越界。
- 读取消息头后先用有符号`nLength`判断完整性，后续推进却使用`abs(nLength)`；负长度包的判定不一致，`INT_MIN`取绝对值还可能溢出。
- 无效消息头采用逐字节滑动，缺少扫描上限和错误帧策略，恶意输入可造成高CPU消耗。
- `ProcMakeSocketStr`未在所有路径验证SendBuffer剩余容量；编码返回值、负长度取绝对值和最终终止符位置均需边界校验。
- `ClientWorkerThread`没有完整检查等待与重叠结果函数的返回值；接收缓冲区写终止符要求接收长度严格小于缓冲容量。
- WSA事件、线程句柄、断线事件和socket重连清理路径不完整；旧FD_CLOSE/FD_READ路径被注释，需确认实际断线处理位置。

### Android移植意义

以每个连接独立的FrameDecoder维护残包，先验证消息头、长度符号、最大帧长和消息类型，再解码业务包。发送侧使用有界队列和明确的部分写状态机；连接断开时统一取消任务、清理缓存和释放资源。不能将WinSock事件/IOCP结构直接搬入Android。


## 2026-12-10 专项阅读：GameGate/ServerSockMsg.cpp（1–120）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`40b12227a32985dfb1724e506230c0dbdd49155e`
- 请求区间1–120，实际返回120行；本轮新增唯一覆盖120行，尚未读到EOF。

### 本段结构

- 建立GameGate会话数组`g_UserInfoArray`和发往上游的队列`g_SendToServerQ`。
- `UpdateStatusBar`以原子增减方式更新在线会话数。
- 两个`SendSocketMsgS`重载将消息头、数据块拼入1024字节栈缓冲，再调用`WSASend`发送至上游socket。
- `AcceptThread`循环accept客户端，分配会话槽，初始化部分字段，关联IOCP并投递首次接收，随后发送GM_OPEN通知上游。

### 风险

- 两个发送重载没有验证消息头加数据长度是否超过1024字节；还在栈缓冲末尾额外写NUL。
- `WSASend`使用局部栈缓冲区且没有等待/持有缓冲区直到异步发送完成；部分发送和错误也未处理。
- `accept`失败后没有先检查INVALID_SOCKET；会话分配结果、IOCP关联结果和首次Recv结果需要完整检查。
- 会话字段初始化不完整，需结合构造函数与接收线程核对；会话槽复用和异步完成通知可能存在竞态。


## 2026-12-10 专项阅读：GameGate/ServerSockMsg.cpp（121–214，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`40b12227a32985dfb1724e506230c0dbdd49155e`
- 请求121–280，实际返回94行，确认EOF为214行。本轮唯一新增覆盖121–214共94行；累计覆盖1–214，共214行，专项完成。

### 本段结构与调用路径

- Accept线程为会话设置登录标志、发送缓存长度，将socket关联IOCP，投递首次Recv，更新会话计数，并向上游发送GM_OPEN及客户端地址。
- `CloseSession`释放会话槽、关闭socket并减少在线计数。
- `ServerWorkerThread`等待IOCP完成事件；零字节完成时向上游发送GM_CLOSE并关闭会话；接收完成时累加bufLen、提取完整包、分配队列节点并压入发往上游的队列，最后重新投递Recv。

### 风险与待核验

- `GetQueuedCompletionStatus`的BOOL返回值未检查，错误完成、空OVERLAPPED和退出通知没有区分。
- 零字节断开分支未检查会话指针有效性；重复完成/重复关闭可能导致重复释放或计数错误。
- `bufLen`累加缺少可见的容量上限检查；`ExtractPacket`也没有目标缓冲区容量参数。
- CloseSession没有在本函数中取消/排空挂起I/O；会话槽被立即复用时，旧IOCP完成包可能引用已重置的会话结构。
- Worker只处理接收完成标志；发送队列的实际发送线程/完成路径需继续从ThreadFuncForMsg及ServerSockHandler追踪。


## 2026-12-10 专项阅读：Server/Def/ServerSockHandler.cpp（1–284，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`877461768c7f6c2ae1e554f1529f657b9e0152b0`
- 请求1–400，实际返回284行，确认EOF为284行；本轮唯一覆盖1–284，共284行，无重复。

### 实现结构

- `InitThread`用_beginthreadex创建线程并立即关闭句柄。
- `InitServerSocket`创建监听socket、bind/listen，并按编译宏选择异步消息或IOCP工作模式。
- `ClearSocket`设置SO_LINGER后关闭socket。
- `ConnectToServer`创建客户端socket、转换IP地址并注册WSAAsyncSelect后发起连接。
- `CheckSocketError`将Winsock错误码映射为日志消息。
- `CreateIOCPWorkerThread`创建IOCP并按处理器数乘线程参数启动Worker。

### 关键风险与交叉核验

- InitThread丢弃线程句柄，调用方不能等待线程结束或检查退出码。
- InitServerSocket失败时缺少统一回滚，socket可能在bind/listen/线程创建失败后泄漏。
- IOCP创建成功但中途线程创建失败时，既有线程和IOCP缺少回收路径。
- ConnectToServer的socket创建、异步注册及connect失败处理不一致；部分失败路径未关闭socket。
- CheckSocketError未列举的错误码默认返回TRUE，调用方可能把未知错误当成功。
- GameGate的ServerSockMsg线程入口由该模块创建；这里调用CreateIOCPWorkerThread(1)，意味着按每CPU一个worker创建，与ReadMe中“每CPU两倍worker”的说明存在差异，后续需核对其他宏分支/启动入口。


## 2026-12-10 专项阅读：GameSvr/GameSvr.cpp（1–292，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`ae2e86f52de8aef3b8f902a70bbb868106c86234`
- 请求1–500，实际返回292行，确认EOF为292行；本轮唯一覆盖1–292，共292行，无重复。

### 初始化与运行结构

- WinMain依次调用InitApplication、InitInstance，再进入Win32消息循环。
- InitApplication注册服务端主窗口类；InitInstance创建主窗口、工具栏、状态栏、日志ListView，并替换日志窗口过程。
- 网络初始化使用WSAStartup 2.2；随机数种子使用当前时间。
- 配置从HKLM注册表读取Installed和Device；ODBC连接使用固定公共数据库名与配置数据库名。
- ODBC诊断回调把多字节错误文本转换为TCHAR并写入日志。

### 风险与待追踪点

- InitInstance在Winsock、OLE、窗口和数据库初始化中途失败时，没有在本文件中体现完整统一回滚。
- jRegGetKey没有目标缓冲区容量参数，Device读取结果也未检查。
- 数据库连接账号/口令硬编码在客户端程序中，存在安全和部署耦合问题。
- InsertLogMsgParam使用固定栈缓冲区与_stprintf，格式串和参数长度必须受控。
- 日志ListView限制为最多500条，属于展示层截断，不应误认为服务端日志持久化。
- 服务的真正启动/关闭路径还需沿MainWndProc的菜单/命令消息继续追踪；当前文件不能证明地图、玩家和线程服务已启动。


## 2026-12-10 专项阅读：GameSvr/MainWndProc.cpp（1–280，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`
- 请求1–500，实际返回280行，确认EOF为280行；本轮唯一覆盖1–280，共280行，无重复。

### 启动与停止调用链

- InitDataInDatabase依次初始化魔法、怪物刷新、怪物种族、特殊/普通物品、商人、地图移动事件数据，随后读取ServerNumber并调用InitMapInfo。
- IDM_STARTSERVICE同步执行InitDataInDatabase，随后创建InitializingServer线程；线程句柄未保存，创建结果未检查，菜单立即显示服务运行状态。
- InitializingServer读取searchTable.tbl、加载地图、加载GM命令列表、检查Installed配置并连接DB服务器。
- IDM_STOPSERVICE设置终止标志后立即释放各类标准数据数组与GM命令列表，但没有等待初始化线程结束。

### 高风险问题

- InitDataInDatabase失败返回FALSE（空指针），调用方仍启动线程；InitializingServer按地图数量解引用pMapInfo，可能空指针崩溃。
- 停止服务与InitializingServer并发：后台可能仍在LoadMap或访问标准数据，前台已delete[]释放，存在Use-after-free竞态。
- _beginthreadex返回句柄未保存、未检查，无法Join线程或确认启动成功。
- searchTable.tbl的ReadFile未核对实际读取字节数；文件缺失/短读时全局表可能未初始化。
- 地图路径使用lstrcpy/lstrcat写入固定256字符缓冲区，缺少容量限制。
- 本文件没有展示地图、socket、用户和事件对象的完整销毁顺序；需继续沿LoadMap与消息处理/线程退出路径核验。
- WM_CLOSE通过工具栏按钮状态判断服务状态，UI状态与真实线程状态可能不同步。


## 2026-12-10 专项阅读：GameSvr/ProcessMonster.cpp（1–213，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`e2e77e5e43c071bff4c65f2e05b91d63836fff37`
- 请求1–500，实际返回213行，确认EOF为213行；本轮唯一覆盖1–213，共213行，无重复。

### 怪物创建与AI调度

- AddCreature按怪物种族表的wRaceIndex选择具体派生怪物类，设置坐标/方向/地图/种族，调用Initialize后加入地图并广播转向。
- RegenMonster在刷新区域随机取坐标，尝试创建nCount个怪物，单次执行超过3秒就提前退出。
- ProcessMonster线程遍历怪物刷新信息，活动怪物按运行周期执行视野搜索和Operate；幽灵怪物超过3分钟则删除并从刷新列表摘除。
- 原有周期刷新/补足怪物数量代码整段注释，当前线程主要承担已有怪物AI调度，不负责正常刷新生成。

### 风险与调用链待核验

- AddCreature以nMonRace直接索引g_pMonRaceInfo，没有检查索引范围；GetMap返回值未检查。
- ProcessMonster循环条件为`i < g_nNumOfMonGenInfo + 1`，额外访问一个数组元素；需核对分配时是否存在哨兵槽。
- 幽灵删除前本文件没有显式从地图对象表摘除，需核验幽灵状态转换是否已先移除地图登记。
- g_fTerminated是跨线程共享终止标志，本文件未展示原子/锁保护；线程退出等待及句柄管理要沿创建代码追踪。
- RegenMonster超过3秒提前返回TRUE，调用方可能把部分成功误认为完整刷新；生成失败时刷新时间更新策略也需确认。
- 全局rand在多线程环境中的线程安全/序列确定性需要平台级核验。


## 2026-12-10 专项阅读：LoginSvr/LoginSvr.cpp（1–284，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`9e227fa370471b113b09c9ac29eb4485d6819eba`
- 请求1–500，实际返回284行，确认EOF为284行；本轮唯一覆盖1–284，共284行，无重复。

### 启动与窗口

- WinMain执行窗口类注册、主窗口创建和消息循环；IOCP可用性检查已注释。
- InitInstance初始化OLE、公共控件、窗口、工具栏、状态栏、日志ListView和Winsock，随后初始化数据库管理器。
- WNDCLASS未整体清零；窗口和控件创建结果未统一检查。
- WSAStartup失败时直接返回，未见对已初始化OLE及窗口资源的回滚；本文件也未展示WSACleanup/OleUninitialize。

### 数据库与日志风险

- 数据库初始化参数硬编码为`Mir2_Account`、`sa`、`prg`，存在凭据暴露与部署配置风险；Init返回值未检查。
- 日志列表最多保留50条；InsertLogMsgParam通过`_stprintf`向256字符缓冲区写格式化内容，没有安全长度限制。
- 文本长度判断允许`<=256`，但固定缓冲区必须为终止符保留空间。
- 需继续追踪DBManager初始化失败处理、数据库连接关闭和服务退出清理顺序。


## 2026-12-10 专项阅读：LoginSvr/MainWndProc.cpp（1–292，EOF）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`c191ecb554ea12cf6c7bac7a02bb7b102628a68b`
- 请求1–400，实际返回292行并到达EOF；本轮新增专项覆盖1–292，292行，无重复。

### 服务生命周期与消息处理
- `LoadAccountRecords`先清理账号认证计数，再从数据库读取游戏区列表并拼接全局服务器列表，随后启动消息线程并创建Gate通信Socket；数据库记录字符串直接复制到固定数组，列表拼接使用`strcat`且未见容量约束。
- 启动命令将`g_fTerminated`置FALSE并创建`LoadAccountRecords`线程，但线程句柄保存在局部变量且未检查创建失败；全局`g_hThreadForMsg`与本次线程变量关系需核对。
- 停止命令仅调用`ClearSocket(g_gcSock)`并切换菜单状态；本文件没有等待后台线程退出、关闭线程句柄或确认Socket回调停止的逻辑。
- 关闭窗口时调用停止命令，随后立即`CoUninitialize`、`WSACleanup`并退出消息循环；若工作线程/Socket回调仍在运行，可能访问已清理的Winsock/UI资源。
- `SwitchMenuItem`直接操作主窗口菜单、工具栏并插入日志；若从后台线程调用，需要核验UI线程封送与线程安全。
- `WM_SIZE`用窗口矩形/客户区尺寸重排工具栏、状态栏和日志列表，并重设状态栏分段；未检查子窗口句柄及尺寸异常。
- 配置属性页结构体未整体清零，部分可选字段未初始化；`LoadString`的长度参数以`sizeof(szText)`传入，若TCHAR为宽字符则单位应为字符数而非字节数。
- `SetFontColor`/`SetBackColor`改变日志列表颜色；服务端启动/停止菜单仅切换界面状态，不等价于确认后台线程已安全停止。

### 关键后续核验
1. 沿`InitServerThreadForMsg`和Socket回调追踪消息线程停止/等待与句柄释放。
2. 核验`ClearSocket`是否会同步阻断回调，以及关闭时工作线程是否可能继续访问DBManager、g_hMainWnd和Winsock。
3. 对服务器名称/IP字段和`g_szServerList`增加长度约束，确认数据库字段最大长度与缓冲区布局。


## 本轮大文件专项阅读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求901–1200）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 请求1-based inclusive 901–1200，实际返回300行；新增专项覆盖901–1200，共300行。该区间与此前1–900专项区间不重叠。

分析要点：
- Operate续接处理延迟消息队列：未到投递时间的消息重新入队；到期后按消息类型执行回血、转发受击表现或追加魔法受击处理，再释放消息对象。
- 处理普通受击消息时设置最后攻击者、执行Struck并重置回血/施法计时与计数，解除圣域束缚。
- 魔法受击分支计算伤害、更新生命/魔法状态、广播受击消息并记录最后攻击者。
- MonsterNormalAttack遍历可见对象，过滤死亡、非法目标、监察/隐身对象后选定目标。
- TargetInAttackRange计算八方向相邻攻击位置；TargetInSpitRange借助方向命中模板判断远程吐息范围；Attack/AttackTarget执行攻击节拍、更新目标坐标或清空跨地图目标。
- Think每隔3秒检查地图重叠数量并调整重复模式，同时重新校验目标合法性；后续仍需继续读取Think余下分支和AI状态机。

风险：
1. 延迟消息中保存的`pCharObject`裸指针在投递前可能已失效；读取前未见统一生命周期校验。
2. 延迟队列在消息未到期时Pop再Push，队列顺序与单轮处理上限需核验，可能影响公平性或形成忙循环。
3. 魔法消息将指针强转为int放入消息参数，32/64位平台存在指针截断风险，Android移植不能沿用此表示。
4. TargetInSpitRange未先检查`m_pTargetObject`非空；方向索引`nTargetDir`需保证在0–7范围内。
5. AttackTarget等函数反复解引用目标裸指针，目标销毁/换图与AI线程并发时需有统一对象生命期机制。
6. Think直接依赖`m_pMap`有效，地图切换和怪物回收顺序仍待核验。


## 本轮大文件专项阅读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1201–1500）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 请求1-based inclusive 1201–1500，实际返回300行；新增专项覆盖1201–1500，共300行，无重复。

分析要点：
- CMonsterObject::Run负责目标失效清理、圣域束缚超时、Think优先级、攻击/任务目标/主人跟随、召唤物远离主人时的SpaceMove，以及逃跑状态超时。
- ComeOut/ComeDown广播钻出/钻入动作；ComeDown同时释放可见对象列表节点。
- CheckComeOut判断附近是否存在合法可攻击对象。
- CGenneralMonObject定期搜索敌人后调用基类AI；鸡类Run为空；雕像类构造时进入石化状态，MeltStone/MeltStoneAll负责解除石化并影响周围雕像。
- 专项累计覆盖ObjectMonster.cpp的1–1500行，仍未声称常规完整阅读完成。

风险：
1. Run对`m_pTargetObject`和`m_pMasterObject`多次直接解引用；仅部分路径检查状态，缺乏明确的引用计数/锁保护，目标或主人销毁时存在悬挂指针风险。
2. 主人跟随分支的邻近判断使用`(abs(dx)<=2) || (abs(dy)<=2)`，可能应为AND；当前OR会在仅一个轴接近时触发阻挡判断，需按原始设计确认。
3. ComeDown释放可见对象节点时逐项delete，需确认列表节点和对象的所有权唯一，避免双重释放或其他观察者继续引用。
4. MeltStoneAll依赖地图查询结果和怪物类型转换，需核验查询列表对象生命周期及坐标/地图有效性。
5. AI各分支依赖m_pMap和目标对象状态，Android复刻应以单线程逻辑快照或明确对象句柄/代际校验替代裸指针跨线程访问。


## 本轮大文件专项阅读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1501–1800）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 请求1-based inclusive 1501–1800，实际返回300行；新增专项覆盖1501–1800，无重复。

分析要点：
- 石化雕像怪物在玩家靠近时解除石化，周边雕像可联动苏醒；祖玛教主解除石化后按危险等级召唤多种随从，随从死亡/幽灵化后从跟踪列表移除。
- 蜂后通过延迟消息队列生成蜜蜂，创建成功后登记从属并继承当前目标；周期攻击并触发造蜂。
- 双斧骷髅/弓系怪物的飞斧攻击计算物理伤害、应用目标减伤、写入延迟受击消息并广播飞斧表现。
- 专项累计连续覆盖ObjectMonster.cpp 1–1800行。

风险：
1. 祖玛教主的血量阈值表达式`HP / MaxHP * 5`若为整数运算，会产生量化误差；需核对字段类型和预期阈值。
2. 召唤随从时将AddCreatureSysop结果强转为CMonsterObject*，依赖返回类型/对象类型约定。
3. 随从列表保存裸指针，Run中读取死亡/幽灵标志；必须确认对象销毁和列表摘除顺序。
4. 蜂后延迟生成消息将`this`作为消息对象并延迟处理，必须确保排队期间蜂后不会销毁；同理目标指针的有效期也需确认。
5. 飞斧受击消息把对象指针强转int写入参数，64位移植存在指针截断风险；延迟表达式`600 + MAX(...)*50`也需检查单位和整数溢出。


## 本轮大文件专项阅读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（请求1801–2100）

- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 请求1-based inclusive 1801–2100，实际返回300行；本轮新增专项覆盖1801–2100，共300行，无重复。ObjectMonster.cpp专项累计连续覆盖1–2100行。

分析要点：
- 覆盖双斧骷髅攻击链尾段、闪电僵尸寻敌/后撤/闪电攻击、Ron范围攻击、下级努玛与欧玛系列基础Run，以及岩石人/食人草潜伏与现身行为。
- 闪电僵尸在目标进入距离阈值后触发LightingAttack；Ron通过GetMapObject收集周边对象并逐个执行攻击，再移除临时列表节点。
- 岩石人潜伏时周期检测周边目标并ComeOut，无目标时重新潜伏；食人草按步行节拍检查现身条件。

风险与待核验：
1. LightingAttack将m_pTargetObject转int写入AddRefMsg，64位移植存在指针截断；GetNextPosition第二次调用未检查返回值。
2. 闪电攻击伤害计算使用rand()%HIBYTE(DC)，需验证HIBYTE(DC)不会为0，否则触发除零。
3. Ron::AroundAttack依赖m_pMap有效及临时列表GetData/RemoveNode契约正确；逐目标攻击前需确认目标对象生命周期。
4. 多种Run反复解引用m_pTargetObject，缺少统一句柄/生命周期校验。
5. 岩石人将m_dwWalkTime设为GetTickCount()+1000，而基类按当前tick差判断，需结合基类Run核验节拍语义及计时回绕。
6. 食人草现身/隐藏状态与基类Run调用顺序需结合后续代码继续核对。


## 本轮大文件专项阅读（2026-12-10 UTC）

### GameSvr/ObjectMonster.cpp（续读至EOF）
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`
- 新增覆盖2101–2491（391行）；重新获取完整源文件核实总行数2491，确认文件EOF。专项连续覆盖已达到1–2491行，文件完整覆盖；理解状态仍保留为待交叉核验，不把逐行覆盖等同于所有调用契约均已证明。
- 分析内容：沙怪潜伏/现身及低血量撤退；白骨首次掘出；精灵与精灵战士的相互变身、克隆和变脸消息；蜘蛛按g_SpitMap范围模板喷吐并延迟处理受击。
- 重点风险：变身/喷吐延迟消息将对象指针转换int，64位截断；延迟消息携带裸指针的生命周期；怪物Run对地图和目标对象的依赖；HP阈值整数截断；克隆失败后的状态清理；喷吐范围模板和地图边界匹配。


## 本轮大文件专项研究（2026-12-10 UTC）

### GameSvr/SockMsg_DBSrv.cpp
- 固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`4620b39f686b840d3dc2b2699454b556471de7b6`
- 分段阅读：1–250（250行）及251–349（99行），全文件349行覆盖完成。
- 处理链：DB文本帧边界识别与认证、6-bit解码、人物记录/普通物品/生成物品/魔法/坐骑组装、制装结果回发、DB连接与游戏线程启动。
- 高优先级风险：recv返回值未经检查即写终止符；满缓冲接收越界；残包与新包拼接可能溢出；残包缓存为全局单例；记录计数和数据偏移没有逐帧长度边界校验；nRecog指针来自协议字段需验证来源；连接后多个_beginthreadex结果未分别检查。

### GameSvr/Handler_Map.cpp
- 源SHA：`a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，完整阅读1–752行。
- 重点分析地图文件二进制读取、地图格与对象列表、移动阻挡、门/事件位域、对象查询和删除、掉落位置。
- 高优先级风险：FreeMapData先清零头部导致nMapSize为0；IsValidObject输入对象指针疑似被覆盖而非比较；地图对象列表缺少有效同步；文件路径拼接和地图尺寸/读入长度校验不足。


## 本轮大文件专项研究（2026-12-10 UTC）

### GameSvr/ObjectPlayerAdmin.cpp
- 固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`a0672969cdc802d5e29310ea6bb66f0180575e84`
- 文件总长303行；分段覆盖1–180、181–303，确认EOF，全文件连续覆盖。
- 分析范围：GM/管理员命令入口，地图随机/指定坐标传送，召唤怪物与宝宝，物品生成，职业/技能等级修改，怪物属性查询，角色外观参数更新。
- 风险：前缀字符串无边界复制；随机传送模数边界；部分召唤数量无上限；前缀匹配歧义；负技能等级转BYTE；外观值未校验；装备修改后DB持久化与本地状态一致性待核。

### GameSvr/ObjectMonster.h（常规线声明核对）
- 源SHA：`4a03a5aeb32d2c6b7c2ae4b60a0a235eaaa90c9c`，完整阅读1–334行。
- 将怪物基类状态字段与派生类接口对应到已专项覆盖的ObjectMonster.cpp，标记声明理解完成；种族常量与实际怪物配置映射仍需跨文件核验。


## 2026-12-10 大文件专项新增

### GameSvr/ProcessMonster.cpp
- 固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；源SHA：`e2e77e5e43c071bff4c65f2e05b91d63836fff37`。
- 文件总长213行，完整覆盖1–213行，确认EOF。
- 专项理解：RaceIndex到具体怪物派生类的工厂映射；Initialize/地图注册/广播顺序；刷新区域随机采样及3秒时间预算；AI线程按RunNextTick调度视野搜索和Operate；幽灵对象超时删除。
- 重要发现：怪物刷新主代码整段注释，当前线程主体只执行怪物AI调度；`i < g_nNumOfMonGenInfo + 1`疑似数组越界；删除怪物的地图格、刷新列表、主人列表和延迟消息引用清理必须结合析构与移除流程核验；缺少明显的刷新列表同步保护。

### GameSvr/ObjectPlayerAdminSaid.cpp（常规线）
- 源SHA：`7e587812410bbe1dc108c5742bf4bcd084ddbc4f`，完整覆盖1–347行。
- 理解管理员命令从DLL资源表加载、@命令参数拆分、命令匹配和功能分派；识别参数边界、前缀误匹配、capture文件句柄及脚本对象创建风险。


## 2026-12-10 大文件专项新增

### LoginSvr/LoginSvr.cpp
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`9e227fa370471b113b09c9ac29eb4485d6819eba`
- 完整覆盖1–285行，分段1–150（150行）、151–285（134行），确认文件EOF。
- 专项理解：登录服务进程入口、Win32窗口生命周期入口、控件与日志UI建立、Winsock 2.2启动、DBManager初始化及日志格式化路径。
- 重点风险：数据库凭据硬编码；OLE/Winsock初始化缺少本文件内对称清理；窗口/控件创建错误检查不足；GetMessage错误分支缺失；日志格式串与参数类型依赖资源定义，存在缓冲区风险。窗口消息分发和注册表配置函数需结合MainWndProc.cpp/配置实现核验。


## 2026-12-10 大文件专项新增

### LoginSvr/MainWndProc.cpp
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`c191ecb554ea12cf6c7bac7a02bb7b102628a68b`
- 完整覆盖1–292行，确认EOF。
- 专项理解：服务启停UI状态、账号认证计数清理、数据库读取游戏区列表、区服列表序列化、网关通信socket初始化、工作线程启动和窗口关闭清理。
- 重点风险：区服名称/IP写入固定字段无长度保护；g_szServerList拼接无容量边界；记录集/线程创建结果检查不足；工作线程直接更新UI；停止服务时线程退出与socket清理顺序不明确；窗口关闭流程注释掉部分断连清理。


## 本轮大文件专项新增（2026-12-10 15:27 UTC）

### Client/WindHorn/WHDXGraphic.cpp（分段续读）
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`
- 文件大小：233,623 bytes；本轮实际覆盖1–780行，分段1–260、261–520、521–780。尚未确认EOF，不能标记专项完成；下一次从781行继续，累计区间不可重复。
- 当前已理解：DirectDraw窗口对象初始化；创建窗口及枚举驱动；窗口/全屏样式调整；窗口消息转发、最小尺寸、活动状态和边界更新；Enter切换显示模式前失效纹理、重建设备并恢复纹理；设备选择；DirectDraw/D3D对象销毁；CreateDXG创建协作级别、显示模式、主/后台surface、D3D设备与ZBuffer；ResetDXG及窗口模式主surface初始化。
- 当前识别的高优先级缺陷：`Create`将`SUCCEEDED(DirectDrawEnumerateEx(...))`的BOOL写入HRESULT；`CreateDXG`对`CreatePrimarySurface()`使用`FAILED(hr == ...)`，表达式错误；`ResetDXG`将`FAILED(CreateDXG())`布尔值赋给hr；`DestroyDXGObjects`在判空m_pDD之前可能调用RestoreDisplayMode；多处失败返回前没有统一释放已创建的DirectDraw/D3D资源；clipper设置失败分支释放对象但未清空成员指针。后续需继续核验设备枚举数组边界、COM引用计数、surface丢失恢复、ZBuffer及D3D状态对象创建/释放。
- 本专项与常规逐文件线同步记录，但两条统计仍独立：当前该文件均为部分覆盖，不能将780行等同于全文件完成。


## 本轮大文件专项续读（2026-12-10 15:31 UTC）

### Client/WindHorn/WHDXGraphic.cpp（续读）
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`
- 本轮实际新增覆盖781–2340行；按260行分段读取。累计专项连续覆盖1–2340行；尚未确认EOF，下一段从2341行继续。
- 新增理解：DirectDraw surface与clipper初始化收尾；窗口显示区域更新；ZBuffer格式枚举/创建/附加；D3D视图、材质、渲染状态和纹理状态初始化；字体创建与默认字体替换；GDI文本输出/测量；字符串拼接和数字转换；RGB像素mask提取与24→16位颜色转换；GDI线框/矩形绘制；普通像素图、逐行裁剪、surface Blt；压缩像素流的透明/复制/染色段处理（0xC0/0xC1/0xC2/0xC3）。
- 新增风险：CreateZBuffer和Init3DDeviceObjects未检查多项COM调用结果；Init3DDeviceObjects在判空m_pd3dDevice前已调用SetMaterial；CreateGameFont在backbuffer为空时nYsize未赋值；StringPlus的strcpy无目标容量参数；GetStrLength用vsprintf写固定1024字节数组；PutsHan/GetStrLength未可靠检查GetDC结果；绘图Lock未检查HRESULT，lpSurface为空时可能直接返回而不Unlock；Unlock结果未检查；压缩像素流缺少源长度、每行宽度和命令长度校验，染色通道分母依赖RGB mask非零；DirectDraw pitch、裁剪坐标、源/目标缓冲容量之间需要建立统一边界约束。


## 本轮大文件专项续读（2026-12-10 15:36 UTC）

### Client/WindHorn/WHDXGraphic.cpp（续读）
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 源SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`
- 本轮实际新增覆盖2341–3380行；累计连续覆盖1–3380行，尚未确认EOF，下一段从3381行继续。
- 新增模块：带裁剪区域的压缩图绘制；压缩像素流alpha混合；投影阴影绘制。解码控制标记：0xC0透明run、0xC1复制run、0xC2/0xC3两种染色run；alpha混合通道公式以bOpa控制目标/背景权重；阴影类型48不绘制、49斜向压缩投影、50矩形投影，支持直接着色或混合。
- 新增风险：BYTE通道差值可能在无符号运算阶段下溢；bOpa未约束0..100；pwShadowClrSrc未判空即读取首元素；surface Lock HRESULT未检查，lpSurface为空的早退路径未Unlock；压缩流每行长度和命令数据长度无校验；阴影memcpy的源数据长度依赖调用者；裁剪宽高、目标surface实际尺寸、pitch和投影坐标边界仍需验证。


## 本轮大文件专项续读（2026-12-10 15:42 UTC）

### Client/WindHorn/WHDXGraphic.cpp（续读）
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；源SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。
- 本轮新增3641–3900行；累计连续覆盖1–3900行，尚未确认EOF，下一段从3901行继续。
- 新增模块：`DrawWithABlendCompDataWithLightedColor`对压缩图像RGB通道做0.3系数的亮度增强，沿用0xC0透明run、0xC1复制run、0xC2/0xC3染色run和裁剪逻辑。
- 可疑点：个别路径写目标像素时蓝色通道使用RShift、红色通道使用BShift，可能是红蓝通道移位交叉，需结合完整函数与mask定义确认。
- 风险：RGB mask最大值为零时比例除零；增强后先转BYTE可能回绕，后续钳制不足；Lock HRESULT与空surface早退清理；压缩流长度、裁剪坐标和pitch边界校验不足。


## 本轮大文件专项续读（2026-12-10 15:48 UTC）

### Client/WindHorn/WHDXGraphic.cpp
- 源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，固定参考commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 新增3901–4420行；累计连续覆盖1–4420行，未确认EOF；下一段从4421行开始。
- 继续分析亮度增强压缩图函数的左右裁剪路径；分析两个`DrawWithImageForCompClipRgnColor`重载：焦点状态下将图像灰度化并增加亮度，或按指定颜色和源像素比例染色；支持50%目标缓冲混合和直接覆盖。
- 可疑问题：部分像素打包语句中蓝通道使用RShift、红通道使用BShift，可能通道交叉；需确认实际像素mask/shift定义。
- 风险：BYTE截断后钳位无效、颜色mask最大值零导致除零、Lock HRESULT与surface空指针路径、压缩流命令长度/行边界及目标pitch校验不足。


## 本轮大文件专项续读（2026-12-10）

### Client/WindHorn/WHDXGraphic.cpp
- 固定参考commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。
- 新增4421–4940行，累计连续覆盖1–4940行；尚未确认EOF，下一段从4941行继续。
- 分析`DrawWithImageForCompClipRgnGray`：普通压缩图像按源RGB计算灰度并重组；C2/C3段分别按两种指定颜色染色。
- 新发现：若干右边界裁剪循环以`sizeof(WORD)*(rc.right-nLastWidth)`作为WORD索引上限，疑似将像素数乘2，可能源数据越读、目标缓冲区越界写；与其他裁剪分支的循环上限不一致，需要后续核验。
- 其他待核验风险：通道临时变量复用、BYTE截断、颜色mask除零、DirectDraw Lock/Unlock路径及压缩流长度边界。


## 本轮大文件专项续读（2026-12-10）

### Client/WindHorn/WHDXGraphic.cpp
- 源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，固定参考commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 新增4941–5720行，累计连续覆盖1–5720行，未确认EOF；下一段从5721行继续。
- 分析灰度压缩图后段、`DrawWithGrayBackBuffer`、`DrawWithImageForCompColorToMem`、`DrawWithImageForCompToMem`。ToMem按C0透明run、C1复制run、C2/C3颜色染色run，将解码结果写入目标矩形。
- 新风险：灰度背景函数固定800x500，未核验surface尺寸；Lock成功但lpSurface为空时直接返回，未Unlock；ToMem输出游标跨run/行边界需要核验；发现`nCheck==17`调试残留；压缩流边界和颜色通道除零仍需核验。


## 本轮大文件专项续读及完整覆盖（2026-12-10）

### Client/WindHorn/WHDXGraphic.cpp
- 源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，固定参考commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 新增5721–6295行；额外请求6296–6400为空，确认EOF为6295行。专项阅读连续覆盖1–6295行，文件已完整阅读；理解状态仍待跨函数复核。
- 阅读`DrawWithABlendForIntersectCompData`、`Present`、`RestoreSurfaces`和DirectDraw/Direct3D枚举回调。混合函数先裁剪求交，将压缩图像解码至临时WORD缓冲，再对非透明像素按opacity混合；Present执行FrontBuffer Blt，surface lost时尝试恢复；设备枚举收集显示模式、设备能力和Z-buffer格式。
- 风险：临时new[]分配失败未检查；源/目标交集宽高与临时缓冲索引需验证；Lock后lpSurface为空直接返回可能漏Unlock；Present Restore结果未检查；设备枚举动态数组分配未检查，g_stDXGEnumDeviceInfo数组索引缺容量检查。


## 新的大文件专项：Client/GameProcess/Actor.cpp（2026-12-10）

- 固定参考commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；本轮实际读取1–900行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，后续从901行继续。
- 1–300：CActor构造/析构、InitActor/DestroyActor状态初始化与包队列清理、状态颜色选择、特效绘制、Create按性别/怪物/NPC类型计算图集索引和帧区间。
- 301–600：Create收尾、CheckFeatureValidate、ChangeFeature、SetMotionFrame。发现多个判断采用`value < 0 && value >= max`，对BYTE字段恒不成立，范围检查失效；怪物特殊外观case设置方向后fall-through至106分支，将方向改写为1；ChangeFeature依赖当前动作索引有效。
- 601–900：PlayActSound的怪物声音编号映射、SetMoving与SetBackStepMoving的八方向像素位移插值。风险：声音表以`bDress`直接索引100项；动作帧数`wFrmCnt`和后退帧数`m_bBackStepFrameCnt`用作除数但缺少零检查；整数除法可能导致逐帧位移量化；需继续追踪移动状态和帧更新如何保证计数器范围。


## Actor.cpp 跨函数复核补充（本轮）

本轮复核901–1500行，不增加此前完整6163行的覆盖统计：
- `SetMoved`把方向向量乘以`m_bMoveSpeed`后累加到逻辑坐标，并清零像素偏移，说明像素插值结束与格坐标提交是分离步骤。
- `OnBackStep`把当前方向反转180度，设步行速度，并固定6帧执行`SetBackStepMoving`；该路径将分母初始化为6，降低了前段通用函数的除零风险，但仍依赖状态未被并发/异常修改。
- `UpdatePacketState`只有在`m_bCurrMtn == _MT_MON_STAND`时才弹出并处理一个消息，意味着动作未结束时消息积压，队列达到3条以上设置`m_bMsgHurryCheck`供后续加速逻辑使用；需要与帧更新函数确认清队策略。
- `OnStruck`用当前HP/最大HP计算百分比，未检查最大HP为0；多个消息处理器调用`fnDecode6BitBuf`后未验证解码长度；创建CMagic后未检查CreateMagic/AddNode结果；`StruckMsgReassign`重排队列时PushQ失败可能丢包。


## Actor.cpp 专项复核补充（1501–2100行）

- `LoadEffect`根据效果表设置图像索引、帧区间、光照半径/颜色，并逐帧调用`AddTextr`预热纹理；当效果图像索引既非_MAGIC也非_MONMAGIC时，`wFileType`未赋值仍传给`AddTextr`，存在未初始化值风险。纹理加载结果未检查。
- `DrawEffect`在3D设备上BeginScene，选择效果帧并设置世界变换、纹理、材质、混合状态后绘制；调用大量D3D接口但几乎不检查结果。`wFileType`同样依赖图像索引恰好属于两个枚举，否则未初始化；纹理指针也未判空。恢复材质/混合/世界矩阵只在帧索引成功的分支中执行，失败/异常路径需确保设备状态一致。
- `UpdateMotionState`先处理ABlend计时和死亡锁定，再调用`UpdateMove`；移动动作由专门路径更新，非移动动作按累计时间推进帧。消息队列在动作更新后尝试消费；当帧积压达到阈值时通过`m_bMsgHurryCheck`缩短帧延迟/加快动作推进。动作结束清理像素/格偏移、特效标记并切回站立。
- `UpdateMove`在步行动作或推回动作中推进帧，移动时间到达且帧接近末尾时调用`SetMoved`提交逻辑坐标；后退/推回每次推进两帧，普通移动可受消息积压加速；结束时清偏移和后退计数并切回站立。该状态机解释了“视觉插值完成前预先提交格坐标”的时序。
- `DrawActor`根据逻辑格坐标、地图视口起点/偏移和像素插值计算屏幕坐标；根据动作反向和后退状态选择帧，构建角色矩形与目标命中区域，先绘制怪物专用阴影或计算阴影，再绘制角色和特效。两个`bOpaRate < 0 && bOpaRate > 100`检查在BYTE变量上不可能成立，透明度越界保护失效；影子图像索引和图像数据指针缺边界/空值保护。


## Actor.cpp 专项交叉核验补充（2101–2400行）

本次读取该区段用于理解角色绘制、名称/聊天气泡及NPC绘制路径；这是跨函数专项核验，不计入此前连续覆盖区间。
- `DrawName`按角色矩形中心计算名字位置，先画深色偏移描边再画名字颜色。
- `ChatMsgAdd`用`StringDivide`按聊天宽度拆分文本，再以`sscanf`按反引号分隔写入固定的5个参数缓冲；格式串没有各目标数组宽度限制，输入内容/分行数超预期可能溢出，返回字段数也未检查。
- `ShowMessage`以3000ms清除聊天消息，绘制半透明聊天底板时修改D3D材质、混合、纹理阶段和世界变换，结束后手动恢复部分状态；多处D3D调用结果未检查，若中途失败可能污染后续绘制状态。`m_nDividedChatLine`用作数组索引和循环上限，需确保不超过5。
- `CNPC::DrawActor`与普通角色共享屏幕坐标、图像元数据、命中区域和阴影逻辑，但直接调用`NewSetIndex`后不检查返回值，随后立即解引用当前图像信息；存在无效帧/资源时的空指针风险。NPC绘制不使用传入的`bUseScrnPos`来控制坐标计算。


## Actor.cpp 专项交叉核验补充（2401–2700行）

- `CNPC::UpdatePacketState`中原本限制仅站立时处理消息的条件被注释，实际每次更新最多消费一条队列消息，不等待当前NPC动作结束；这与普通Actor消息消费策略不同，可能造成NPC动作被新消息覆盖，需结合协议事件预期验证。
- `CNPC::UpdateMotionState`按累计时间推进当前帧、消费一条消息，并在达到结束帧时重置到首帧；`bIsMoveTime`参数未使用。动作帧推进与消息处理顺序是NPC表现的重要时序。
- `CHero::InitActor`初始化头发/武器/坐骑图像指针、动作帧、特效计数和矩形；`DestroyActor`先销毁基类资源再调用InitActor清空派生状态。
- `CHero::Create`先调用基类Create，但随后把`m_stFeatureEx.bHorse`强制设为0，服装色/头发色强制设为0xFF；从而忽略传入`pstFeatureEx`的外观扩展数据（原memcpy被注释）。性别只接受男/女，武器和头发索引有上限回退；图像处理器指针及资源列表索引仍依赖调用方有效性。
- 本段末尾进入`CHero::PlayActSound`，按武器编号映射攻击音效；后续需继续追踪声音编号边界及动作帧触发时机。


## Actor.cpp 专项交叉核验补充（3301–3900行，2026-12-10）

固定源码commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，文件SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本次读取3301–3900行，属于专项完整覆盖后的交叉核验，不增加覆盖总量。

- `CHero::UpdatePacketState`允许在站立、攻击待机、骑马站立及部分Spell1末帧消费一条队列消息；队列计数达到3则设置`m_bMsgHurryCheck`，后续动作帧推进时缩短`m_wDelay`。因此消息消费门槛和移动状态机的额外帧推进共同构成网络动作追帧机制。
- `CHero::UpdateMotionState`以`nLoopTime`推进延迟计时，按动作帧调用`PlayActSound`；Spell1/Spell2可为特效完成而回退/停留在末段帧；动作完成后清理特效状态并依据坐骑/战斗模式切换普通站立、攻击待机或骑马站立。`m_wDelay`被队列追帧逻辑减半后，后续恢复原延迟的路径需进一步核对，存在动画速度持续变化风险。
- `CHero::ChangeFeature`在基础外观切换成功后复制`FEATUREEX`，并对头发/武器/坐骑索引做上界回退；性别非法则返回FALSE。图集数组索引仍依赖外观编号与资源表容量一致。
- `CHero::DrawActor`按当前动作帧分别计算马、武器、角色、头发图集索引，再依据图像偏移构建绘制矩形及目标命中区域。马的`SetRect`第四参数使用`m_shScrnPosX + shPY + height`，疑似X坐标误用，应与原版构建版本或相邻实现交叉核验。
- `OnMagicFire`对部分技能创建多个延迟`CMagicStream`；new/CreateMagic/AddNode未检查失败。方向向量只处理0–7方向，非法方向可能保持零向量。`OnSpell`直接`atoi`技能ID，缺少字符串合法性/范围检查。
- Android复刻应将消息队列准入条件、动作帧时钟、追帧加速、特效帧锁定及动作结束回待机统一为可测试状态机；资源索引必须先做边界检查，绘制矩形必须使用各自轴向坐标。


## Actor.cpp 专项交叉复核（2026-12-10，本轮）

- 源文件 SHA：`c48e1469fca7c528b8d6a12bd1f35d32610c01d8`
- 本轮复核范围：3301-3900行（600行）；文件此前已完成6163/6163行专项覆盖，因此本次不重复增加覆盖统计。
- `CHero::UpdatePacketState`只在站立、攻击待机、骑马站立，以及Spell1接近末帧时消费队列消息。消费前读取队列长度；长度达到3时设置`m_bMsgHurryCheck`，并按消息ID分派移动、受击、死亡、魔法等处理函数。
- `CHero::UpdateMotionState`在动作帧推进后若发现`m_bMsgHurryCheck`，将`m_wDelay`直接减半并清除标记。该段未见延迟恢复；需全文件搜索所有赋值点，核对是否仅在切换动作帧时由`SetMotionFrame`重置。若没有稳定恢复机制，积压后可能改变后续动作节拍。
- Spell1/Spell2在特效帧未达到要求时会把角色动作帧回退到末段前的保持帧；动作真正结束后清空特效帧、效果计数和标志，再根据坐骑/战斗状态回到骑马站立、攻击待机或普通站立。
- `CHero::ChangeFeature`先调用基类更换主体外观，再复制扩展外观并限制头发、武器、坐骑编号；性别非法时失败。图像组数组容量仍需由常量和资源装载清单共同保证。
- `CHero::DrawActor`按当前动作帧分别计算坐骑、武器、角色和头发图集索引，并由WIL元数据的锚点/尺寸生成绘制矩形。坐骑矩形的bottom参数使用`m_shScrnPosX + shPY + height`，而其余图层使用Y坐标；这是明确的疑似X/Y笔误，应通过原版截图或运行结果核验后再决定修复。
- 魔法创建路径对`new`、`CreateMagic`和列表插入失败缺少检查；`OnSpell`使用`atoi`读取技能ID，没有验证字符串完整性和技能ID范围。方向向量只覆盖八方向分支，异常方向可能留下零向量。

### 本轮对复刻的约束

Android端应把网络动作队列准入、动作时钟、积压追帧、技能特效帧锁定和动作结束复位实现为可测试状态机。动作延迟恢复点必须通过全文件赋值点与调用顺序核验；角色各图层的索引和绘制矩形必须独立做边界/轴向检查，不能照搬坐骑矩形中的疑点。


### Actor.cpp 动作延迟恢复路径核验（同日追加）

对全文件6163行的`m_wDelay`引用进行逐项检索，并读取`CActor::SetMotionFrame`及各派生类更新函数附近源码后，修正上一条“可能持续变慢”的疑点：

- `m_wDelay`在构造/初始化时清零；角色、怪物、NPC动作帧设置时从对应SpriteInfo的`wDelay`重新赋值。
- `CActor::SetMotionFrame`不仅重算动作首末帧，还会重置`m_wDelay`、当前帧和当前帧计时。因此，主角在队列积压时减半的延迟会在下一次动作切换/重设帧时恢复到资源表基准值，并非永久污染所有后续动作。
- 但如果同一动作状态持续、且没有再次调用`SetMotionFrame`，减半后的值会继续影响该动作剩余帧；这属于该动作期间的追帧加速机制。仍需测试队列积压后是否会因重复积压多次减半，以及主角/普通Actor/怪物不同更新路径的节拍差异。
- `CNPC::UpdateMotionState`与部分普通Actor路径没有主角相同的`m_bMsgHurryCheck`减半逻辑；不能把主角队列追帧行为泛化到所有Actor类别。

本次全文件检索用于核验恢复机制，不新增专项行覆盖。


## WHDXGraphic.cpp 深入核验：DirectDraw生命周期与缓冲区锁（2026-12-10）

- 固定来源：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，全文件此前已完成6295/6295行覆盖；本轮是已覆盖内容的理解深化，不增加行覆盖。
- `CreateDXG`在创建DirectDraw后设置窗口/全屏协作级别、显示模式、主surface、可选D3D设备和ZBuffer。但主surface错误判断写成`FAILED(hr == CreatePrimarySurface())`：先比较两个HRESULT得到BOOL，再传给FAILED宏，不能正确检测CreatePrimarySurface失败；而且没有把调用结果写回hr。应视为真实代码缺陷，不是一般风格问题。
- `ResetDXG`先销毁旧设备，再修改模式与窗口样式；随后写成`if ( hr = FAILED(CreateDXG()) )`，将FAILED返回的BOOL赋给hr，虽然0/1仍可用于当前分支，但丢失真实HRESULT错误码，诊断信息不可用。销毁阶段如果中途失败，会留下部分资源/模式状态，后续恢复路径需要单独核验。
- `DestroyDXGObjects`在释放D3D设备前要求释放后的引用计数为0，否则提前返回；之后释放surface/clipper/D3D对象。DirectDraw Release的非零返回只写入调试变量而不失败。对象空指针保护并不一致：全屏RestoreDisplayMode发生在检查`m_pDD`之前，需确认调用约束保证非空。
- `CreatePrimarySurface`分别创建窗口模式的Primary+Offscreen backbuffer，或全屏Primary+Flip链；随后创建clipper并绑定窗口。失败分支释放clipper但surface释放依赖外层Destroy，初始化失败后需确认对象状态可以安全重试。
- `Present`当前实际始终执行FrontBuffer Blt（Flip分支被注释）。对`DDERR_SURFACELOST`分别调用两个surface的Restore，但不检查Restore结果，也没有重建/重新绑定clipper；随后仍按原始Blt HRESULT判断并返回，恢复成功与否都没有显式重试一次呈现。只对`DDERR_WASSTILLDRAWING`循环，且使用忙等。
- `RestoreSurfaces`调用`RestoreAllSurfaces`，但纹理恢复由另一路`D3DTextr_RestoreAllTextures`负责；应核验设备丢失时两者调用顺序和资源重建完整性。
- 典型像素绘制路径（约1550–1660行）调用BackBuffer Lock后只检查`ddsd.lpSurface`，忽略Lock HRESULT；若锁失败但surface字段残留/未初始化，可能错误访问；若锁成功但surface为空则直接返回，没有Unlock。像素步长按`lPitch >> 1`计算，依赖16-bit目标surface，必须核对实际像素格式。
- 显示模式枚举回调每收到一个模式都new一个更大的数组、memcpy旧数据、删除旧数组，复杂度近似O(n²)；new失败未检查。设备枚举回调也没有验证模式数组分配成功后再qsort。
- 本轮检查区段：430–520、540–900、1550–1660、5860–5965、5965–6163行。

### Android复刻启示

不要移植DirectDraw接口形状，而要保留其明确的资源生命周期语义：Surface/纹理设备丢失状态、恢复结果、重新绑定渲染目标、CPU/GPU同步边界、锁成功与解锁配对、pitch/像素格式。Android端应以RAII或作用域锁保证每次成功锁定必定解锁；呈现失败需分类处理，不可忙等；设备恢复后必须重建失效纹理与渲染状态。


## WHDXGraphic.cpp 锁配对与设备恢复路径复核（2026-12-10，续）

全文件检索所有`Lock`/`Unlock`调用，并抽查多个绘制实现、灰度缓冲处理、窗口/全屏切换路径后，得到以下更细结论：

1. 多数BackBuffer绘制方法调用`Lock`后忽略HRESULT，仅检查`ddsd.lpSurface`。例如约1540–1660行的普通图像复制/逐行裁剪方法，在空指针时直接返回；没有统一清理出口。必须以HRESULT成功作为“持有锁”的判断，不能用lpSurface是否非空替代。
2. 同类早退模式出现在压缩图像、颜色混合、阴影、灰度等多种绘制路径。部分方法在正常结束时调用Unlock，但空surface或后续错误返回可能跳过Unlock。具体是否已形成驱动层锁泄漏取决于Lock失败时驱动的状态，但当前代码没有建立可证明的锁/解锁配对不变量。
3. `DrawWithShadowABlend`有显式边界早退并调用Unlock，说明部分函数已手工维护锁释放；然而不同绘制函数风格不统一，维护时容易漏掉分支。
4. `DrawWithGrayBackBuffer`也忽略Lock HRESULT，空surface时直接返回；其正常路径使用Unlock。所有这类代码应迁移到统一的作用域锁封装，封装只在Lock成功后标记持有，并在析构/退出时Unlock。
5. `Present`的surface丢失恢复只调用front/back两个surface的Restore，忽略返回值；不执行Blt重试，也不调用统一的纹理恢复入口。当前实现对`DDERR_WASSTILLDRAWING`采用忙等循环。
6. `RestoreSurfaces`只调用`RestoreAllSurfaces`，不负责D3D纹理。Alt+Enter路径先Invalidate普通D3D纹理，再ResetDXG，最后调用`D3DTextr_RestoreAllTextures`；与此同时对`D3DWILTextr`执行Invalidate和Destroy，但此路径没有显式Restore，需确认后续是否靠惰性加载重建，避免WIL纹理在模式切换后失效。
7. 因此设备恢复不是单一的surface Restore：至少包含DirectDraw surfaces、D3D纹理、WIL纹理缓存、clipper/窗口绑定和渲染状态。Android移植需定义统一的GraphicsDeviceLost -> RecreateTargets -> ReuploadTextures -> RebindState -> ResumePresent状态序列。

本轮仍属已覆盖文件的理解深化，不增加6295行专项覆盖总数。


## WHDXGraphic.cpp 初始化/重置错误路径复核（2026-12-10，续）

继续读取固定SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e` 的400–900行，重点检查FindDriverAndDevice、DestroyDXGObjects、CreateDXG、ResetDXG、CreatePrimarySurface与CreateZBuffer。

1. **CreateDXG中的Primary Surface错误判断是确定性逻辑缺陷**：代码写作 `if ( FAILED(hr == CreatePrimarySurface()) )`。这里先执行HRESULT相等比较，结果变成0/1，再传给FAILED；无论CreatePrimarySurface返回S_OK还是负数失败码，比较结果均为非负值，因此FAILED恒为false。创建Primary/BackBuffer失败会被漏检，后续仍可能继续QueryInterface/CreateDevice或Init3DDeviceObjects，造成空surface被继续使用。正确形式应是 `if (FAILED(hr = CreatePrimarySurface()))`。
2. **ResetDXG错误码表达式也不规范**：`if ( hr = FAILED(CreateDXG()) )` 将FAILED布尔值写入HRESULT变量，分支可检测失败，但丢失CreateDXG的原始HRESULT；调用方只能收到统一E_FAIL，诊断信息被抹平。应分开保存真实HRESULT并检查FAILED(hr)。
3. **DestroyDXGObjects有释放前空指针风险**：全屏路径在检查 `m_pDD` 是否为空之前调用 `m_pDD->RestoreDisplayMode()`；如果对象部分初始化或前次创建失败后进入清理，可能空指针解引用。其后SetCooperativeLevel才有非空检查。
4. **CreateZBuffer/Init3DDeviceObjects的依赖顺序需保持**：ZBuffer创建依赖有效D3D device和BackBuffer；Init3DDeviceObjects在判定 `m_pd3dDevice` 非空之前已经调用SetMaterial，空指针检查顺序本身无保护价值。CreateDXG当前错误分支会使上游surface创建失败状态更容易流入这些后续函数。
5. **Android移植落点**：资源/目标创建必须采用逐步状态推进，每步保留原始错误码；任何Surface/Device未创建成功都应阻断后续阶段；销毁流程对每个对象独立判空，支持部分初始化回滚。不能照搬旧代码的HRESULT布尔赋值模式。

本轮专项继续理解深化，不增加WHDXGraphic.cpp此前已完整覆盖的6295行计数。核验行段：400–520、520–650、650–780、780–900。


## WIL纹理缓存与恢复链专项追踪（2026-12-10续）

通过 `WHEngine.h` 的包含链确认 `WHWilTexture.h/.cpp` 才是 `D3DWILTextr_*` 接口定义处；此前按符号搜索未命中不能据此推断定义不存在。核验固定源码提交下的 `WHWilTexture.h`（SHA `c6e239b0b90c6d63170f19ad5ccc2c1025c9dc0e`，54行）、`WHWilTexture.cpp`（SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，694行）、`WHWilImage.h`（SHA `21f7adcf30a1df09478dd7896f3fb0b50e74bd4a`，118行）和 `WHWilImage.cpp`（SHA `3046ecefd9a88bfe16c1d796d71161838e0e82b8`，250行）。这些文件已在常规审计中完整阅读，本轮属于跨模块专项深化，不重复计入常规文件数。

### WIL纹理管理机制
1. `WILTextureContainer` 以全局单链表管理纹理，查找键为大小写不敏感的WIL文件名加图片索引；节点保存尺寸、flags、原始WORD像素数据指针和DirectDraw Surface。
2. `D3DWILTextr_CreateEmptyTexture` 只登记图片尺寸与外部传入的 `pwData` 指针，Surface延迟到 `Restore(pd3dDevice)` 时创建。因此这条路径的原始像素数据必须在纹理节点生命周期内持续有效；接口没有复制数据，也没有明确所有权协议。
3. `Restore` 根据设备Caps处理纹理尺寸：必要时扩为2次幂、受设备最大尺寸限制、按SquareOnly调整；HAL设备选择managed纹理，其他设备选择system memory；像素格式搜索目标固定为16bpp且不使用Alpha。
4. **全局恢复存在确定性循环条件缺陷**：`D3DWILTextr_RestoreAllTextures` 的循环条件是 `while (ptcWILTexture && ptcWILTexture->m_pddsSurface)`。但 `D3DWILTextr_InvalidateAllTextures` 会先把所有节点的Surface释放并置空。因此在正常的“先InvalidateAll，再RestoreAll”场景下，链表头节点Surface为NULL，RestoreAll循环一次也不执行；若链表中间节点Surface为空，也会提前终止，后续节点全部跳过。这比单纯“Reset路径未显式调用恢复”更严重：即便补上RestoreAll调用，按当前实现仍无法从全失效状态恢复。循环应以节点是否存在为条件，并逐节点尝试Restore、累计并报告失败。
5. `WILTextureContainer::Restore` 忽略 `GetRenderTarget`、`GetDDInterface`、`CopyDataToSurface/CopyDataToSurfaceToSurface` 和 `DDSetColorKey` 的返回结果；数据复制失败时仍可能向上返回S_OK，造成“纹理对象已创建”但内容未上传的假成功。
6. `CopyDataToSurface` 忽略Lock HRESULT，仅检查 `lpSurface`；空指针分支直接返回而不走Unlock。 `CopyDataToSurfaceToSurface` 对临时Surface Lock只循环等待 `DDERR_WASSTILLDRAWING`，没有检查其他失败码，再继续访问 `lpSurface`；Blt/Unlock结果也未检查。两条路径都假设16-bit像素和 `lPitch >> 1`。
7. 构造函数对固定80字符文件名使用无界 `lstrcpy`。静态管理器析构只对链表头执行一次delete，而节点析构只摘链、不递归释放后续节点；若程序退出前没有显式DestroyAllTextures，剩余节点和Surface可能泄漏。

### WIL文件读取结构补充
- `WHWilImage.h` 定义旧/新WIL头与图像元数据，以及WIX索引表；结构使用 `#pragma pack(1)`，随后恢复pack(8)。旧格式含40字节临时头和图像数，图像元数据含宽高、偏移PX/PY及数据长度；新格式另含压缩/版本/标题和阴影偏移字段。
- `CWHWilImageData::Load/NewLoad` 通过替换扩展名生成WIX路径，读取索引数和位置数组，再将WIL文件映射到内存或整体读入。当前实现对路径使用strcpy、对文件句柄有效性判断不统一（CreateFile失败应比较INVALID_HANDLE_VALUE而非NULL），对ReadFile字节数、索引数量和索引偏移缺少充分校验。
- `SetIndex` 未先检查索引范围与位置数组有效性；`NewSetIndex` 虽有范围条件，但先读取 `pnPosition[dwIndex]` 再检查 `dwIndex < nIndexCount`，检查顺序反了，越界索引可能先发生越界访问。此处是WIL/WIX加载安全和崩溃风险的重要边界。

### Android复刻要求
将WIL文件索引解析、图片像素解码、GPU纹理缓存拆成独立层；纹理缓存保存可重建的CPU侧资源句柄/数据来源，而不是仅保存失效GPU对象。设备恢复需遍历完整缓存链，对每个纹理逐一重建、上传并记录失败；对外部像素数据明确复制或所有权契约。WIL/WIX解析必须验证文件长度、索引数量、偏移范围、图像宽高和压缩数据边界。

本轮为WHDXGraphic专项关联模块深化，不增加WHDXGraphic.cpp的6295行覆盖量，也不把已经常规阅读过的WHWilTexture/WHWilImage文件重复计数。


## DirectDraw绘制路径的Lock契约复核（2026-12-10续）

复核 `WHDXGraphic.cpp` 中两个CPU写BackBuffer的裁剪绘制函数（本轮读取1540–1660行）。它们都调用 `m_pddsBackBuffer->Lock(...)` 后不检查HRESULT，只检查 `ddsd.lpSurface`。若Lock失败且Surface描述结构未提供有效指针，函数直接返回FALSE；但如果底层Lock已成功、返回描述异常或后续处理失败，代码也没有统一的Unlock清理出口。更关键的是，Lock失败不应仅通过lpSurface推断：必须先检查HRESULT，成功后才允许访问像素，并用单一清理路径保证每次成功Lock恰好Unlock一次。

第一种透明像素逐点写入路径按 `ddsd.lPitch >> 1` 计算目标行跨度，并以源宽度索引源缓冲；第二种整行memcpy路径同样使用目标pitch，但拷贝宽度由裁剪矩形决定。两者都隐含16bpp假设，裁剪边界和负坐标计算需要防止有符号整数溢出及源/目标越界。该发现与前述纹理上传路径的Lock/Unlock契约问题一致，Android实现应统一封装像素缓冲锁定、行跨度、格式和异常回滚。

本轮仍属于 `WHDXGraphic.cpp` 的深入理解，不增加该文件此前6295/6295行的覆盖量。


## DirectDraw设备初始化与图像裁剪复核（2026-12-10续）

本轮复读 `WHDXGraphic.cpp` 850–1050、5700–5900、6100–6295行，作为专项深化，不增加此前6295行的覆盖量。

- `Init3DDeviceObjects` 在检查 `m_pd3dDevice` 是否为空之前就调用 `SetMaterial`，设备为空时存在直接空指针解引用；后续多个SetTransform/SetRenderState/SetTextureStageState也未检查HRESULT。
- 复核图像交叠/裁剪混合函数时再次看到BackBuffer Lock结果未检查，随后仅检查lpSurface；在Lock成功后分配两个临时WORD数组，但new失败未处理。裁剪坐标、宽高和乘积分配大小需做溢出/边界验证；目标行跨度需结合pitch而不能默认紧密排列。
- 显示模式枚举回调每发现一个模式就分配N+1数组、复制旧数组并释放旧数组，复杂度近似O(n²)，且未检查new失败；设备枚举又按驱动模式数预分配并过滤色深，需验证零模式和分配失败路径。

设备恢复专项仍有待完成的关键问题：本轮尚未从调用点证实 `D3DWILTextr_InvalidateAllTextures` 与 `D3DWILTextr_RestoreAllTextures` 的完整调用次序，不能将推断写成已验证调用链。已确认的恢复循环空指针提前终止缺陷仍然成立，后续继续定位调用者。


## DirectDraw初始化、模式枚举与裁剪缓冲区专项复核（2026-12-10续）

本轮专项读取 `WHDXGraphic.cpp` 的850–1050、5700–5900、6100–6295行，均属于此前已覆盖的6295行范围，本轮只增加理解证据，不增加覆盖行数。

- `Init3DDeviceObjects`：设备空指针检查位于首次 `SetMaterial` 之后，检查顺序存在确定的空指针解引用风险；后续Transform/RenderState/TextureStageState调用也未检查HRESULT。
- 图像交叠混合/裁剪路径：BackBuffer Lock未检查HRESULT，只检查lpSurface；锁定后临时数组分配失败未处理；裁剪交集宽高乘积可能在分配尺寸计算时溢出；逐行目标地址应考虑surface pitch，不能假设宽度紧密排列。
- DirectDraw显示模式枚举：每新增一个模式都分配N+1数组并复制旧内容，呈O(n²)扩容；未检查分配失败。设备枚举按色深过滤并将结果写入全局设备数组，需进一步核实全局数组容量和零模式/异常返回处理。
- 本轮用代码搜索尝试定位 `D3DWILTextr_InvalidateAllTextures` 与 `D3DWILTextr_RestoreAllTextures` 调用者，但仓库搜索未返回匹配项；因此没有新增调用链结论，后续应从纹理容器接口的实际引用文件逐个追踪。


## GDI Surface文字绘制路径专项复核（2026-12-10续）

本轮继续阅读 `WHDXGraphic.cpp` 1050–1270行，属于此前全覆盖6295行内的深入分析，不增加覆盖行数。

- `PutsHan` 两个重载和 `GetStrLength` 调用 `pSurface->GetDC(&hDC)` 后没有检查HRESULT，随即对hDC调用SetBkMode/SelectObject/DrawText或GetTextExtentPoint32；GetDC失败时可能使用未初始化/无效HDC。
- `GetStrLength` 使用固定1024字节栈缓冲区和无界 `vsprintf`，格式化参数长度超限可造成栈缓冲区溢出；之后以strlen计算长度，依赖格式化结果存在NUL终止符。
- 三个函数均调用ReleaseDC，但未检查GetDC成功与否；PutsHan中SelectObject返回值也未验证，字体对象生命周期需要确认调用约定，避免删除仍被选中的字体或删除共享默认字体。
- 这组路径表明旧客户端的文字绘制也存在独立于DirectDraw纹理系统的GDI资源与格式化安全问题；Android复刻应抽象文字绘制接口，不应移植这些固定缓冲区和GDI句柄管理方式。


## 字符串换行与16位颜色掩码专项复核（2026-12-10续）

本轮继续阅读 `WHDXGraphic.cpp` 1270–1500行，仍属于此前全覆盖6295行的理解深化，不增加专项覆盖行数。

- `StringDivide` 逐字节累积字符串并反复调用 `GetStrLength` 测量宽度，按负signed-char字节推断双字节字符边界；该算法依赖旧式本地代码页/字符编码，不能直接用于Android UTF-8文本。宽度测量每个字符前缀都会重新格式化并测量，长字符串可能产生明显重复工作。
- `GetRGBMaskInfoIN16Bits` 忽略 `GetPixelFormat` HRESULT，随后对R/G/B掩码逐位右移寻找最低有效位；若调用失败或掩码为0，首个寻找循环因0右移仍为0而无法终止，存在无限循环风险。应先检查HRESULT、DDPF_RGB标志和每个掩码非零，再计算shift/bit count。
- `ConvertColor24To16` 使用此前缓存的掩码位数和位移将RGB分量量化成16位像素；其正确性依赖掩码信息已成功初始化且格式确为预期16位布局。Android实现应从实际目标像素格式构建转换参数，并对RGB565等格式显式验证。
- `DrawWithGDI` 路径会检查GetDC HRESULT，但CreatePen/CreateSolidBrush及SelectObject结果未检查；后续LineTo/FrameRect/FillRect使用可能无效的GDI对象。该段与前面PutsHan/GetStrLength未检查GetDC形成对照，说明错误检查在同一图形层内不一致。


## CPU像素绘制与Surface Blt路径复核（2026-12-10续）

本轮继续阅读 `WHDXGraphic.cpp` 1500–1730行，属于此前全覆盖6295行内的理解深化，不增加覆盖行数。

- `DrawWithImage` 和 `DrawWithImagePerLineClipRgn` 对BackBuffer调用Lock后忽略HRESULT，只检查 `ddsd.lpSurface`；Lock失败时可能读取未初始化描述结构，若lpSurface为空则直接返回而没有与潜在成功Lock配对Unlock。
- 两个函数在裁剪计算中使用 `nX+nXSize-1`、`nY+nYSize-1` 等有符号INT运算，极端输入可能溢出；源图指针 `pwSrc`、尺寸与源缓冲容量未在函数入口验证。
- 像素写入按 `lPitch >> 1` 计算目标行跨度，正确考虑了目标Surface pitch；但假设像素格式为16位WORD且pitch可整除2，需与Surface格式约束对应。
- `DrawWithImage` 以0作为透明色，逐像素分支写入；`DrawWithImagePerLineClipRgn` 则直接逐行memcpy，不做透明色判断。两者语义不同，Android复刻不能将其合并成同一种blit而丢失透明处理差异。
- `DrawWithSurface` 使用带源色键的DirectDraw Blt进行裁剪拷贝，但忽略Blt HRESULT，调用方无法区分绘制失败和成功。

复刻建议：建立统一裁剪矩形与显式像素格式/stride接口，区分透明逐像素绘制、整行拷贝和Surface色键Blit；锁定/解锁使用RAII式配对，检查所有HRESULT并验证输入尺寸乘法溢出。


## DrawWithImage与Surface Blt错误路径复核（2026-12-10续）

本轮继续分析 `WHDXGraphic.cpp` 1500–1730行（同此前覆盖区间，不增加全文件覆盖行数）。进一步整理：

- 两个CPU写BackBuffer函数均调用Lock后不检查HRESULT；仅看 `lpSurface` 是否为空，无法区分锁定失败原因，也没有用可靠的成功锁定状态保证Unlock配对。
- 目标写入使用 `lPitch >> 1` 作为WORD行跨度，这是尊重Surface pitch的正确方向，但仍隐含16bpp假设；需验证pitch非负、按2字节对齐及Surface像素格式。
- 裁剪时对源图保持原始行跨度 `nXSize`，对目标使用Surface pitch；透明逐像素函数把像素值0视为透明，而逐行memcpy版本不执行透明判断，两者不可互换。
- `DrawWithSurface` 忽略Blt结果，且接口参数源Surface未在函数入口判空；失败时仍返回TRUE，调用方得不到可靠结果。
- Android复刻应将绘制结果状态向上传递，分离源缓冲stride和目标Surface stride，并对源Surface空指针、矩形边界、像素格式及锁失败进行显式处理。


## WIL RLE像素流与染色绘制路径（2026-12-10续，1730–1950行）

本轮核对同一文件SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，读取1730–1950行。该段处理带行索引的压缩像素流，并将普通像素段与染色段写入目标缓冲：

- 行索引先通过逐行累加 `pwSrc[nWidthStart]` 跳过裁剪区外数据，再按当前行长度解析压缩指令。
- `0xC0` 分支跳过指定数量像素；`0xC1` 分支从源流复制指定像素数；`0xC2/0xC3` 分支分别选取两种染色基色，并依据源像素RGB通道比例调制目标颜色。
- 染色通道比例分母来自颜色掩码右移后的最大通道值。若掩码无效/为零会发生除零；掩码非连续或非标准布局也会使通道提取假设失效。该段还依赖前面初始化的 `m_stBitsMaskInfo`。
- 裁剪逻辑以 `nCurrWidth`、`nLastWidth` 与 `rc.left/right` 比较，再分别跳过源像素或写入局部片段。边界使用混合的严格/非严格比较，需用左边界、右边界刚好落在RLE段起止处的测试向量验证是否漏绘/多绘。
- 对压缩流缺少可见的源缓冲总长度参数，读取命令字节、计数和像素负载时无法在本函数内证明不会越界；Android解析器应接收显式字节长度，并在每条命令前验证剩余字节数、行像素累计值不超过行宽。
- 目标寻址采用 `(y*nDstXSize)+x` 的紧密行宽公式，而非独立目标stride；这与前面DirectDraw Surface pitch路径不同，移植时需确认目标缓冲确实紧密排列，不能统一假设Surface pitch等于宽度。
- 当前截取段从函数中部开始，染色和RLE控制字的完整格式仍需结合调用点、解码器和前后函数定义交叉核验；不将本段单独视为完整格式规格。

Android复刻建议将RLE命令解码与绘制分离：先进行有长度约束的命令解析/行宽校验，再按显式stride和像素格式执行裁剪与染色；染色前验证掩码有效、通道范围非零，并对所有加法/乘法做溢出检查。


## WHDXGraphic.cpp专项补充（2026-12-10，1950–2200行）

- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮分段读取1950–2200行，文件此前已完成6295行全覆盖，本轮不重复增加覆盖行数。
- 深入检查压缩WIL图像合成函数 `DrawWithImageForComp`。其输入压缩流按行头长度及0xC0跳过段、0xC1普通像素段、0xC2/0xC3染色像素段解析；普通段通过memcpy写入，染色段按目标色与源像素通道比例逐像素合成。
- 函数调用BackBuffer Lock后忽略HRESULT，只检查 `ddsd.lpSurface`；空指针分支直接return FALSE，没有统一Unlock出口。应以Lock成功作为锁所有权判据，并用作用域清理保证成功Lock必定Unlock。
- RLE解析直接读取 `pwSrc` 及后续长度/像素字，不接收源缓冲区总长度；行头长度、段长度与像素载荷缺少可证明的剩余容量检查，损坏或截断资源可能导致越界读取。
- 目标像素写入使用 `ddsd.lPitch >> 1` 计算行跨度，体现Surface pitch意识，但仍假设16位WORD像素且pitch可按WORD整除；Android移植必须显式处理像素格式、字节stride和目标容量。
- 染色路径以通道最大值作除数，依赖有效RGB掩码；掩码为零或格式不受支持时可能除零或错误映射。应先验证格式和三个通道掩码。
- 裁剪分支围绕 `rc.left/rc.right` 切分RLE段，有多处分支及长度偏移；需用左边界命中、右边界相等、单像素段、跨边界染色段等测试验证边界约定。
- Android复刻建议把RLE扫描器实现为有界解析器，先产出经过验证的行/段，再执行裁剪和合成；普通复制与染色合成分开测试。


## WHDXGraphic.cpp专项补充（2026-12-10，2200–2450行）

- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮读取2200–2450行。该文件6295行全覆盖此前已完成，本轮只增加理解证据。
- 本区段继续 `DrawWithImageForComp` 的RLE染色合成：C2/C3段先读取长度，再逐像素从源WORD中提取RGB通道，按目标染色通道比例缩放后重新组合写入目标Surface。
- 多处分支对 `nCurrWidth`、`nLastWidth`、`rc.left/right` 做差后直接作为循环次数、memcpy字节数或源指针偏移；如果RLE长度/裁剪范围异常，负值转换、越界读取或错误写入风险会叠加。应先在宽整数中验证段起止、长度与交集，再转成指针偏移。
- 目标寻址使用 `(nYCnt+nY)*(ddsd.lPitch>>1)+(x+nX)`，但 `nX/nY` 与裁剪坐标的组合缺少显式目标surface边界校验；Android端应在统一裁剪后确保目标矩形完全落在buffer内。
- 普通段memcpy与染色段逐像素循环存在不同性能特征。移植可保留普通段批量复制，但必须保证源/目标字节范围先通过检查；染色段可优化查表或整数运算，但需通过像素级基准图验证颜色一致性。
- 下一步重点：继续检查函数后续清理与错误返回路径，并对照同类压缩绘制函数，抽取统一的RLE格式规范与边界测试集。


## WHDXGraphic.cpp专项补充（2026-12-10，2450–2700行）

- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；读取2450–2700行，文件此前6295行全覆盖，本轮增加理解深化而非覆盖行数。
- 本区段完成 `DrawWithImageForComp` 染色段末尾逻辑，并进入 `DrawWithImageForCompClipRgnBase`。后者与前一函数共享RLE行头、C0跳过、C1普通复制、C2/C3染色结构，但裁剪边界由传入的 `wClipWidth/wClipHeight` 决定。
- 两个函数都在Lock后不检查HRESULT，并在 `lpSurface` 为空时直接返回，缺少可靠锁释放路径。ClipRgnBase的裁剪矩形由输入坐标/尺寸与clip宽高推导，`nX+nXSize-1`、`nY+nYSize-1` 存在有符号整数溢出风险。
- RLE流以裸 `WORD* pwSrc` 解析，没有源容量参数；裁剪只减少目标写入范围，并不能保证跳过行或压缩段时源指针不越界。应把源长度检查置于解析层。
- `wClipWidth/wClipHeight` 与实际BackBuffer尺寸是否一致由调用者保证，函数内部未见交叉校验；Android端应以目标buffer真实宽高作为最终裁剪边界。
- 原版存在多个近似RLE绘制函数，区别在裁剪来源、目标尺寸和染色方式。Android复刻应抽取有界RLE扫描器与统一clip交集算法，再通过策略区分普通复制、染色和不同clip坐标系。


## WHDXGraphic.cpp专项补充（2026-12-10，2700–3200行）

- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；实际读取2700–3200行。全文件6295行此前已覆盖，本轮增加理解深度，不重复累计覆盖行数。
- `DrawWithABlendCompDataWithBackBuffer`沿用同一RLE结构：C0透明跳过、C1普通像素、C2/C3染色像素；分别对源像素或染色后的目标颜色与BackBuffer逐通道混合。普通像素路径以源像素为混合色，染色段先按源像素亮度比例缩放选定染色颜色，再混合。
- 混合式为 `(bOpa*(dst-src)+100*src)/100`，代数等价于 `(bOpa*dst+(100-bOpa)*src)/100`。因此bOpa=0时输出源色，bOpa=100时输出目标缓冲区原色；变量名容易让移植者误把它当作标准source-alpha。必须通过调用点确认实际传值范围和语义。
- `bOpa`是BYTE，函数体未见将其限制在0..100；若调用者传入大于100的值，公式成为外插，结果转BYTE可能回绕。Android端应先在接口层验证/钳制范围，但最终约束值须由调用点证据确定。
- 混合运算对R/G/B分别处理，并在16位像素掩码提取后计算；需确保掩码通道最大值非零、像素格式与位移匹配。与前述函数相同，裸RLE指针没有源容量参数，Lock HRESULT未检查，lpSurface空时提前返回且未统一Unlock。
- 本区段末尾进入 `DrawWithShadowABlend`，注释明确nX/nY为中心点坐标；影子类型48直接不绘制。该函数后续需专门分析中心点到目标矩形的坐标变换、阴影源数据编码与混合开关。


## WHDXGraphic.cpp专项补充（2026-12-10，3200–3700行）

- 文件SHA仍为 `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮连续读取3200–3700行，专项覆盖总量仍为此前已完成的6295/6295，本轮只增加理解深度。
- 第一种 `DrawWithShadowABlend` 重载按 `bShadowType` 区分投影几何：49型将影子压扁并隔行绘制，50型按原宽高投影；48型在函数入口直接跳过。49型X位置还随剩余行数偏移，Y位置采用压缩映射，说明影子不是普通sprite平移，而是地面投影变换。
- 非混合模式下，完整落在clip内的段直接从 `pwShadowClrSrc` memcpy；边缘段逐像素判断范围。混合模式则从影子颜色与BackBuffer取RGB通道后按同一bOpa公式混合。影子RLE中C0跳过，其他段统一按长度消费，不保留C1/C2/C3之间的颜色语义。
- 第一重载对源阴影颜色缓冲 `pwShadowClrSrc` 没有长度参数；整段memcpy按RLE段长度读取，源容量无法在函数内证明。坐标表达式含 `nX+nHeight/2+nWidth`、`nDstXPos+nCntCopyWord` 等有符号加法，极端输入可能溢出。裁剪边界仍只使用传入clip宽高。
- 第二种重载通过 `nX,nY,nPX,nPY` 推导屏幕中心点与影子中心点，定义半格常量24x16；按隔行采样生成菱形/斜向投影。它对部分跨左右边界的段采用空分支，直接不绘制，而不是像第一重载那样逐像素裁剪；因此两种阴影重载不能简单共用同一坐标裁剪逻辑。
- 第二重载中BackBuffer Lock仍未检查HRESULT；`pwSrc`和`pwShadowClrSrc`均为裸指针，无容量参数。Y越界时有显式Unlock后返回，但若Lock失败且返回的lpSurface非空/未定义，仍缺少可靠错误路径。RLE逐行跳过时只根据行头长度推进指针，未校验行头与数据段剩余长度。
- 本区段进入 `DrawWithABlendCompDataWithLightedColor`：初始亮度系数 `fBright=0.3f`，后续继续核对其C1/C2/C3分支与颜色映射。该函数与前述染色/混合函数有相似RLE框架，但亮色映射策略独立，需保留独立语义。
- Android移植建议：将影子类型49/50的几何投影策略独立建模；阴影源色带与RLE源分别携带显式容量；裁剪使用宽整数计算并与真实帧缓冲尺寸求交；混合权重语义统一命名为destinationWeight/sourceWeight，避免bOpa歧义。


## WHDXGraphic.cpp专项补充（2026-12-10，3700–4450行）

- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮连续读取3700–4450行，覆盖亮色增强函数 `DrawWithABlendCompDataWithLightedColor` 的主体与后续函数入口。全文件6295行此前已覆盖，本轮不重复增加覆盖行数。
- 该亮色增强函数将源像素按RGB通道归一化到各自通道最大值，再以 `src + src*rate*fBright` 提亮，初始 `fBright=0.3f`，并钳制到各通道最大值。C2/C3段先将源像素亮度比例映射到调用者选择的颜色，再执行同样的亮化；因此它不是简单的全图加亮，而是保留纹理明暗的选色染色。
- `bBlend=true` 时使用固定权重 `(50*dst + 50*stateColor)/100`，即与BackBuffer颜色和状态颜色各占一半；不是前一函数的可变bOpa权重。Android端需区分可变混合和固定50/50混合。
- 发现明确的通道位移不一致：在该函数的右边界裁剪分支（C1普通段与C2/C3选色段均可见），重组目标像素时将蓝色写为 `bBlue << bRShift`、红色写为 `bRed << bBShift`；而左边界分支、完整段分支及后续同类函数均使用 `bBlue << bBShift`、`bRed << bRShift`。这是高置信度的复制/粘贴缺陷候选，会导致右边界裁剪路径的红蓝通道映射错误，建议用RGB565测试向量分别覆盖左裁、右裁和不裁剪三种情况。
- 该函数仍以裸 `WORD* pwSrc` 解析行头和RLE段，无输入容量；BackBuffer Lock HRESULT未检查，只看 `lpSurface` 是否为空；空指针时直接返回FALSE，缺少可靠Unlock配对。clip宽高来自调用参数，且 `nX+nXSize-1` 等INT表达式存在溢出风险。
- 同一函数中RGB通道最大值来自掩码右移结果，若像素格式掩码未初始化或某通道掩码为零，归一化存在除零风险。其当前逻辑隐含16-bit packed RGB格式，不能直接假设Android Surface格式与之相同。
- 后续进入 `DrawWithImageForCompClipRgnColor`，其焦点状态路径根据源像素亮度生成灰度/状态色，且可选择与BackBuffer做固定50/50混合；下一轮继续研究选色段、裁剪和边界路径。


## 本轮增量（2026-12-10，WHDXGraphic亮化与焦点色绘制）

- 固定基准文件 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA核验仍为 `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮连续检查3700–4450行，未把重复读取计入覆盖行数。
- 深入分析 `DrawWithABlendCompDataWithLightedColor`：C1普通像素按各通道归一化亮度率执行自增亮，系数初值为0.3；C2/C3先分别选用两种目标色，再按源像素通道亮度缩放目标色，最后再施加同一亮化项。由此可见C2/C3不是直接替换色，而是保留源图明暗层次的染色高亮。
- 亮化计算分别使用通道最大值作为分母；若掩码/位移配置导致通道最大值为0，会发生浮点除零。通道中间量先转BYTE再做上限比较，存在窄化时机问题；输出像素在多个裁剪分支中出现红蓝位移疑似互换（写入表达式对Blue使用bRShift、Red使用bBShift），需结合真实像素掩码配置和可视化样本确认，不能先验认定所有分支都错。
- 该函数多个分支重复实现相同公式，裁剪左边界/右边界/完全位于内部的路径容易出现公式或通道位移不一致；Android复刻应抽取统一的像素变换函数，并以RGB565/RGB555等实际格式建立逐像素金样测试。
- 后续 `DrawWithImageForCompClipRgnColor` 开始处理焦点/状态颜色：`bFocused` 时亮化率0.6；`wColor==0`走灰度提取并重建偏绿色的状态色，非零颜色则按源像素亮度比例调制指定色；可选混合分支再将状态色与BackBuffer按固定系数混合。下一段将继续检查C1/C2/C3差异及另一重载的颜色映射。
- 安全与稳定性观察：这些绘制入口仍以裸 `WORD*` 和外部尺寸描述压缩流，没有显式源缓冲容量；行头、段长和像素区间均依赖数据可信。Lock成功状态主要通过 `lpSurface` 是否为空间接判断，失败路径存在未Unlock/状态不一致风险；裁剪计算仍使用窄整数坐标表达式。


## WHDXGraphic.cpp专项补充（2026-12-10，4450–4950行）

- 固定文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮实际读取4450–4950行。此前全文件6295行覆盖已完成，本轮不重复累计覆盖行数。
- 深入核对 `DrawWithImageForCompClipRgnColor`：C1路径从源像素计算灰度亮度，再与指定颜色通道做按位与，随后按RGB565式通道上限裁切；C2/C3分别选择 `wChooseColor1/2`，读取源像素并按各通道最大值归一化，得到目标颜色的明暗调制值。
- **高风险缺陷候选得到更强证据：** C2/C3路径的亮度计算使用 `bsRedColor`，但该路径刚读取并计算的是 `bRedSrc`；`bsRedColor`属于函数外层局部变量，在当前C2/C3路径内没有赋值。若该RLE行首先出现C2/C3段，或前面没有经过会写入 `bsRedColor` 的C1像素路径，该值可能未初始化；即使之前有C1，也可能沿用旧像素的红通道。亮度公式还将 `bsRedColor` 与当前的 `bGreenWantedColor`、`bBlueWantedColor`混合，明显与同函数灰度公式的“当前像素RGB”模式不一致。建议把它列为高优先级缺陷，验证时用C2/C3开头的RLE行和连续不同颜色像素。
- C2/C3分支的输出打包顺序为Red/Green/Blue各自使用对应shift，与前述部分亮化函数右裁路径的可疑红蓝位移交换不同；不能把前一函数的缺陷推断套用到本函数。
- 本轮继续进入 `DrawWithImageForCompClipRgnGray`：它把普通C1源像素转换为灰度值，绿色通道使用约两倍亮度（`temp<<1`），并把C2/C3选色结果再次转为灰度/绿色状态效果。此函数使用固定的4/5/4位常量（0x0f/0x1f/0x0f）作为颜色掩码，和当前像素格式掩码配置之间存在需核对的一致性问题；后续继续分析灰度函数剩余分支。
- 与前述相同，两个函数都以无长度参数的 `WORD* pwSrc` 解析RLE行头和段内容；Lock HRESULT未检查，clip尺寸与真实BackBuffer尺寸未在本函数内核对，窄整数边界表达式可能溢出。


## WHDXGraphic.cpp专项补充（2026-12-10，4700–5450行）

- 固定文件SHA仍为 `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮读取4700–5450行，继续分析灰度绘制及压缩图像解码到内存的入口。
- `DrawWithImageForCompClipRgnGray`：C1普通像素按 `(R + G/2 + B)/3` 计算灰度，再生成R=B=temp、G=2*temp的偏绿色像素；C2/C3先按所选色与源像素RGB通道比例调制，再以同一公式灰度化。该函数有右边界C1裁剪循环上界写成 `sizeof(WORD)*(rc.right-nLastWidth)`，但循环变量 `i` 是像素索引且 `pwSrc[x+i]`/目标索引均按像素递增；与左边界及完整段路径的像素计数写法不一致，可能多处理一倍像素并跨出当前RLE段/裁剪区域。属于高置信度边界缺陷候选，需用右裁C1段验证。
- `DrawWithGrayBackBuffer`：直接对BackBuffer原位逐像素灰度化，但裁剪矩形硬编码为800x500，没有读取Surface真实宽高；若实际BackBuffer更小，会越界写入；若更大则只处理固定区域。Lock HRESULT不检查，仅以 `lpSurface`判定，失败路径没有Unlock配对。
- `DrawWithImageForCompColorToMem`：开始将RLE压缩图像的选定矩形转换到目标内存；C0透明段以memset清零，C1/C2/C3进入统一像素路径。函数只验证矩形非负、右下界不小于左上界及目标指针非空，没有源缓冲长度、目标容量和图像总宽高参数；调用方必须保证目标内存大小及RLE数据完整性，否则存在读写越界风险。后续需继续核对各段对目标行偏移和裁剪长度的计算。
- Android移植建议：所有RLE循环的计数统一使用像素单位，不把 `sizeof(WORD)` 混入像素索引上界；目标内存接口增加源/目标容量及显式stride；灰度BackBuffer操作使用实际Surface尺寸并先求交裁剪矩形。


## WHDXGraphic.cpp专项补充（2026-12-10，5450–6295行）

- 固定SHA仍为 `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`；本轮继续读取5450–6295行，覆盖 `DrawWithImageForCompColorToMem`、`DrawWithImageForCompToMem`、`DrawWithABlendForIntersectCompData` 及DirectDraw设备枚举回调。
- 两个RLE解码到内存函数按C0透明段清零、C1原像素复制、C2/C3选色调制的方式输出紧密排列的矩形像素。它们以 `nNewCurrWidth` 作为每行写入游标，并在每行结束重置；目标行基址另乘目标矩形宽度。接口仍无源/目标容量参数，且对RLE行头、段类型、段长度及行累计宽度没有显式边界校验。C2/C3路径按当前显示像素格式通道掩码归一化，分母若掩码通道最大值为0会产生除零风险（依赖像素格式初始化约束）。
- `DrawWithABlendForIntersectCompData`：先将源与BackBuffer目标的相交矩形分别解码到临时数组，再逐像素进行透明混合；Focused状态先将源颜色按自身通道比率增亮并把透明参数改为40。混合公式为 `(bOpa*(dst-src)+100*src)/100`。调用两个解码函数时没有检查返回值；临时数组分配后若解码失败，后续仍读取数组，可能使用未初始化数据。BackBuffer Lock HRESULT未检查；Lock后若临时数组分配抛出异常则没有Unlock/清理保护。源/目标交集尺寸在后续双数组索引中被假定完全相同，应加入断言/显式尺寸核对。
- `DXGEnumDisplayModeCallback` 每发现一种显示模式就重新分配 `dwNumModes+1` 个元素、复制旧数组并释放旧数组，属于逐项扩容，枚举模式多时产生O(n²)复制开销；分配失败也未处理。
- `DXG3DDeviceEnumCallback` 将设备写入全局 `g_stDXGEnumDeviceInfo[g_bNumDevices]`，本回调未见容量参数或上限检查；需追踪全局数组声明及调用初始化处，确认最大设备数约束。设备模式数组按驱动模式数分配，再仅写入支持的色深项。
- 文件末尾DirectDraw枚举回调对DirectDraw/Direct3D创建和QueryInterface失败有释放处理；但GetCaps返回值未检查。设备枚举结束后释放模式数组和COM接口。
- Android移植建议：RLE解码器改为显式输入长度、输出stride和输出容量；解码返回值必须检查；临时内存使用RAII并保证Surface锁的作用域配对；设备枚举改用几何增长容器而非逐项扩容。


## WHDXGraphic.cpp跨函数核验补充（2026-12-10）

- 回查 `WHDXGraphic.cpp` 文件头与 `WHEngine.h`：全局设备数组为 `g_stDXGEnumDeviceInfo[_MAX_DEVICES]`，`g_bNumDevices` 为BYTE；`_MAX_DEVICES` 明确定义为10。此前设备枚举回调 `DXG3DDeviceEnumCallback` 在 `g_bNumDevices++` 前没有检查数组容量，因此若回调产生超过10个有效设备条目，会在 `g_stDXGEnumDeviceInfo[g_bNumDevices]` 处越界写入。该风险从“容量待核验”升级为有明确上限依据的缺陷候选。
- 同一回调先将设备信息写入数组，筛选显示模式并在 `dwNumModes==0` 时返回；只有存在受支持色深模式时才增加全局计数。故触发条件是累计超过10个通过模式筛选的设备，不是简单的回调次数超过10。
- `FindDriverAndDevice` 以 `g_bNumDevices` 遍历数组；次级设备路径使用有符号 `CHAR bCnt` 逆序计数。由于数组容量常量为10，当前计数上限范围内CHAR可表达；主要风险仍在枚举写入前缺少容量保护。
- `DrawWithABlendForIntersectCompData` 的源/目标交集矩形分别通过相同屏幕坐标偏移映射得到。对正常矩形平移映射，两者宽高理论上相同，因此不把此前“交集尺寸可能不一致”直接定为缺陷；更合适的是添加调试断言验证映射不变量。已确认的风险仍是临时数组分配/解码返回值未检查，以及BackBuffer锁定后的异常清理缺少RAII保障。
- 类头文件声明 `DrawWithImageForCompToMem` 与 `DrawWithImageForCompColorToMem` 均只接收 `WORD* pwSrc/pwDst` 和矩形，没有缓冲容量或stride参数，确认源/目标内存边界无法由函数接口自证，调用方必须额外承担约束。


## DirectDraw/Direct3D枚举与创建链跨函数核验（2026-12-10）

- 固定参考源码 WHDXGraphic.cpp SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e，并读取同目录 WHDXGraphic.h（SHA 58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a）及 WHEngine.h（SHA c7caa5f9bad12f3e09fec8a6918f034d54ea3401）。
- 新发现：DXG3DDeviceEnumCallback 在写入全局设备数组前没有检查 g_bNumDevices < _MAX_DEVICES；此外，设备经像素深度筛选后若 dwNumModes==0，回调直接返回，但此时已分配 pDeviceInfo->pddsdModes。全局计数未增加，FreeDXGEnumModeResources 仅遍历已计数条目；后续同一槽位被 ZeroMemory 覆盖，故该分支会泄漏该模式数组。需确认Direct3D枚举是否可能给出不支持任何模式的设备；代码路径本身确定存在未释放分配。
- DXGEnumDisplayModeCallback 每个模式重新分配 dwNumModes+1 数组、复制旧数组并释放旧数组，且未检查new失败；当模式数量较多时是O(n²)复制并有空指针写入风险。
- 新发现高优先级HRESULT判断错误：CreateDXG 中写成 if ( FAILED(hr == CreatePrimarySurface()) )，比较运算先把HRESULT转换为BOOL，FAILED再作用于0/1，结果恒为FALSE。因此Primary Surface创建失败不会进入错误处理，后续仍会继续使用可能为空的Surface指针。正确形式应为 if (FAILED(hr = CreatePrimarySurface()))。
- ResetDXG 中 if ( hr = FAILED(CreateDXG()) ) 虽可用BOOL判断失败，但把BOOL存入HRESULT变量，丢失原始HRESULT错误码；建议改为 if (FAILED(hr = CreateDXG()))，保留诊断信息。
- 设备枚举链：DXGDriverEnumCallbackEx 为每个驱动构造临时 DXG_ENUM_DEVICEINFO，枚举显示模式后调用 EnumDevices；设备回调复制驱动信息、筛选32/24/16位支持模式并将有效设备放入全局数组；FindDriverAndDevice 选择设备；CreateDXG 依据设备GUID创建设备。发现 CreateDXG 未在使用选择索引前验证 g_bNumDevices>0 或选中项是否有效，空枚举时可能使用默认槽位中的空GUID指针。
- Android复刻含义：设备枚举应在资源收集阶段先构造临时对象，验证有效后再加入有界容器；失败路径统一释放模式数组；Surface创建失败必须立即中止后续D3D初始化；错误码沿调用链保留。


## WIL纹理恢复与Surface写入链核验（2026-12-10）

参考文件：LegendOfMir2_Client/WindHorn/WHWilTexture.cpp，固定源码SHA 5f09fc611de63fe70805662e5449fcc02be6c196；WHWilTexture.h SHA 目前未纳入审计；WHSurface.cpp SHA d2e3884ebe4b2f34e3fc92c8c9b703d405a4a3d7。

- Restore() 获取RenderTarget、从RenderTarget获取DirectDraw接口、创建纹理Surface的步骤均未检查GetRenderTarget/GetDDInterface HRESULT或返回指针；pddsRender/pDD未初始化，失败后仍解引用。创建Surface后调用CopyDataToSurface/CopyDataToSurfaceToSurface，但不检查返回值，最终可能在纹理数据没有成功写入时仍返回S_OK。
- CopyDataToSurfaceToSurface() 获取DirectDraw接口未检查；临时Surface Lock只循环处理DDERR_WASSTILLDRAWING，没有对其他失败结果作分支检查，也没有先把lpSurface置空。之后立即读取ddsd.lPitch/lpSurface并解码写入；错误路径可能使用未定义/无效指针。CreateSurface失败分支释放pDD，但成功路径的Unlock/Blt结果也未检查。
- CopyDataToSurface() 对Lock只检查ddsd.lpSurface是否为空，不检查HRESULT；空指针时返回NULL（数值为0，等同S_OK），调用者又忽略其返回值。成功写入时按lPitch计算目标行步长，但RLE数据源边界、目标容量和每行解码宽度没有显式校验。
- D3DWILTextr_RestoreAllTextures() 的循环条件是“链表节点存在且该节点Surface非空”。InvalidateAllTextures() 会把所有节点的Surface释放为空；因此在典型的设备丢失恢复顺序（先InvalidateAllTextures，再RestoreAllTextures）下，链表头Surface为空，循环一次也不进入，所有纹理都不会恢复。并且函数无论中途Restore失败与否均返回S_OK。
- D3DWILTextr_CreateEmptyTexture() 把调用方传入的pwData直接保存到m_pwData；WILTextureContainer析构只释放Surface并摘链，不释放m_pwData。由当前文件无法确认该指针由谁拥有，暂列为所有权契约缺失，不能直接判定泄漏。
- CWHSurface::CopyImageToSurface() 用dwSrcWidth*dwSrcHeight连续复制WORD数据，没有按锁定Surface的lPitch逐行复制；当Surface行跨度大于源行宽时，目标行布局可能错位。该路径还未验证m_pDDS非空，也未验证源数据和目标Surface容量。
- Android复刻启示：纹理缓存需显式状态机（CPU数据已就绪/纹理待上传/已上传/失效），设备恢复必须遍历所有缓存条目而非依赖旧GPU句柄存在；上传函数应返回可区分的错误结果，并使用pitch-aware逐行拷贝及锁定RAII。


## WIL/WIX索引与原始图像数据生命周期上游核验（2026-12-10）

参考源码固定提交 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。新增核验文件：WHWilImage.cpp SHA 3046ecefd9a88bfe16c1d796d71161838e0e82b8，WHWilImage.h SHA 21f7adcf30a1df09478dd7896f3fb0b50e74bd4，WHWilTexture.cpp SHA 5f09fc611de63fe70805662e5449fcc02be6c196，WHWilTexture.h SHA c6e239b0b90c6d63170f19ad5ccc2c1025c9dc0e。

- WIL/WIX格式结构：WIX头部包含索引数量及后续INT偏移数组；WIL数据区按偏移定位WILIMAGEINFO/NEWWILIMAGEINFO，图像头提供宽高、偏移、图像数据长度；压缩标志决定图像数据起始偏移采用完整头大小或减去DWORD字段大小。该结构明确了Android读取器至少需校验索引计数、索引表字节长度、每个偏移、图像头长度、图像数据长度与文件总长度。
- `CWHWilImageData::Load/NewLoad` 读取WIX头和索引表时均不检查ReadFile返回值/实际读取字节数；索引计数未经负数/上限/文件剩余长度校验就用于 `new INT[nIndexCount]`。WIL文件整块读取路径也忽略GetFileSize错误、分配失败和ReadFile实际字节数。WIX句柄检查写成 `if (hWixFile)`，但Win32 CreateFile失败值是 `INVALID_HANDLE_VALUE`（非NULL），失败时仍会进入读取分支。WIL句柄分支正确使用 `!= INVALID_HANDLE_VALUE`。
- `SetIndex(INT)` 直接访问 `pnPosition[nIndex]`，没有索引范围检查，也没有确认偏移落在WIL文件范围内。`NewSetIndex(DWORD)` 的条件表达式先访问 `pnPosition[dwIndex]`，再检查 `dwIndex < nIndexCount`，检查顺序颠倒，越界索引会先发生数组越界读；其 `dwIndex>=0` 对无符号DWORD恒为真。即使索引有效，也未验证偏移和图像头/数据段是否在文件边界内。
- `Destroy()` 负责解除内存映射或释放整块文件缓冲，并释放两个索引数组；纹理容器的 `m_pwData` 则由 `D3DWILTextr_CreateEmptyTexture` 外部传入。当前已读代码只能确认它是外部借用/传入指针，不能确认具体调用者与所有权，因此不判定泄漏。纹理容器析构不释放该指针；这意味着Android移植必须明确区分借用视图和拥有型解码缓存，避免悬空引用或双重释放。
- `D3DWILTextr_RestoreAllTextures` 的错误遍历条件和WIL/WIX加载边界问题共同说明：纹理缓存恢复不能依赖GPU Surface句柄；CPU端图像数据/映射文件的生命周期必须由独立资源对象管理，并在失效后仍可重建纹理。
- 本轮尚未定位 `D3DWILTextr_CreateEmptyTexture` 的真实调用者，故 `m_pwData` 的具体来源/持有者仍是未决项；WindHorn目录三个候选初始化/窗口文件中未发现直接调用，后续需从全客户端调用关系继续检索。


## WIL纹理管理器调用点检索与恢复遍历复核（2026-12-10）

- 重新读取 WHWilTexture.cpp 末段（固定SHA 5f09fc611de63fe70805662e5449fcc02be6c196），确认 `D3DWILTextr_InvalidateAllTextures()` 无条件遍历链表并逐项 `SAFE_RELEASE(m_pddsSurface)`；`D3DWILTextr_RestoreAllTextures()` 却以 `ptcWILTexture && ptcWILTexture->m_pddsSurface` 作为循环条件。二者组合后，只要链表头Surface已失效，恢复函数便完全不遍历链表。`D3DWILTextr_RestoreAllTextures()` 内部也不检查每次恢复的HRESULT，最后固定返回S_OK。该控制流问题可由同一文件内的两个函数直接证明。
- `D3DWILTextr_DestroyAllTextures()` 在删除当前节点前先保存 `m_pNext`，随后析构函数从全局链表摘链；该遍历方式避免删除当前节点后丢失后继指针。当前没有发现需要将该销毁循环列为缺陷的证据。
- 尝试用GitHub代码搜索API检索 `D3DWILTextr_CreateEmptyTexture`、`D3DWILTextr_RestoreEx`、`D3DWILTextr_InvalidateAllTextures` 等精确符号，API均返回0条。该结果只能说明代码搜索服务未返回匹配，不能据此证明仓库中不存在调用点；`m_pwData` 实际调用者及所有权仍保持未决，不将搜索零结果写成“没有调用者”。后续需通过逐文件检索/可用源码镜像继续核对。


## WIL图像到纹理缓存：调用链与销毁顺序复核（2026-12-10）

### 原始源码证据

- `LegendOfMir2_Client/Common/ImageHandler.cpp`：SHA `71239961b0fd58afacdee6306c820eb315986d72`，360行；本轮复核200–330行。
- `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp`：SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，695行；本轮复核520–635行。
- `LegendOfMir2_Client/WindHorn/WHWilImage.cpp`：SHA `3046ecefd9a88bfe16c1d796d71161838e0e82b8`，251行；本轮复核125–185行。

### 已核实的调用关系

1. `CImageHandler::AddTextr(wFileType,wFileIdx,wImgIdx)` 检查文件类型后调用 `m_xImageList[wFileIdx].NewSetIndex(wImgIdx)`。成功后将WIL图像宽高及 `(WORD*)m_pbCurrImage` 传给 `D3DWILTextr_CreateEmptyTexture`。
2. 创建纹理容器成功后，立即调用 `D3DWILTextr_RestoreEx`，再创建 `TEXTUREFILE` 节点保存文件索引、图像索引和返回的Surface，加入 `m_xTextrFileList[wFileType]`。源码没有检查 `new TEXTUREFILE` 是否成功，也没有在RestoreEx返回NULL时阻止节点入链。
3. `D3DWILTextr_CreateEmptyTexture` 将传入的 `pwData` 直接赋给纹理容器 `m_pwData`，是借用指针而非复制像素数据。数据有效期因此依赖对应WIL图像数据对象。
4. `CImageHandler::DelTextr` 先调用全局纹理容器的Invalidate/Destroy，再从ImageHandler侧链表删除对应TEXTUREFILE节点。
5. `CImageHandler::DeleteAllImage` 的实际顺序是：先对所有 `m_xImageList` 调用 `Destroy()`，再清空魔法计数，最后清理所有 `m_xTextrFileList` 节点。此处存在需要继续验证的生命周期风险：WIL图像映射/缓冲先销毁，而全局WILTextureContainer是否仍保留并可能引用 `m_pwData`，必须检查其析构与调用顺序，不能仅凭此处认定一定发生UAF。
6. `DelAllTextrFileList` 只清空ImageHandler侧的TEXTUREFILE链表；它本身没有调用全局 `D3DWILTextr_DestroyAllTextures`，不能视为全局纹理容器销毁。

### 设备丢失恢复缺陷（再次确认）

- `D3DWILTextr_InvalidateAllTextures` 遍历所有容器节点并释放Surface。
- `D3DWILTextr_RestoreAllTextures` 的循环条件是 `ptcWILTexture && ptcWILTexture->m_pddsSurface`。若失效后链表头Surface为空，循环立即终止，后续节点也不会恢复。
- 单项 `D3DWILTextr_Restore` 的HRESULT未被检查，批量函数最终固定返回 `S_OK`，因此调用者得不到恢复失败信息。

### 进一步核验项

- 检查 `WILTextureContainer` 析构、`DestroyAllTextures`、`D3DWILTextr_DestroyTexture` 是否访问 `m_pwData`，确定 `DeleteAllImage` 的释放顺序是否构成实际悬空引用。
- 从全局源文件列表中逐项核对 `D3DWILTextr_RestoreAllTextures`、`InvalidateAllTextures`、`DeleteAllImage` 的调用者和设备丢失事件顺序。代码搜索服务本轮对这些符号均无结果，不能将无搜索结果解释为不存在调用点。
- Android实现应让WIL解码数据和GPU纹理句柄具有独立、显式的所有权与状态；设备丢失时保留CPU数据，遍历全部纹理条目重建GPU资源，并传播逐项错误。


## WILTextureContainer析构与m_pwData所有权复核（2026-12-10）

源码：`LegendOfMir2_Client/WindHorn/WHWilTexture.cpp`，SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，本轮读取1–140及125–220行。

- `WILTextureContainer` 保存 `WORD* m_pwData`，字段注释说明它用于Surface加载时的数据指针。
- 构造函数将 `m_pwData` 初始化为NULL；`D3DWILTextr_CreateEmptyTexture` 随后把调用方传入的WIL图像数据指针直接赋给该字段。
- 析构函数只执行 `SAFE_RELEASE(m_pddsSurface)` 并从全局链表摘链，没有释放或读取 `m_pwData`。因此析构本身不解引用借用指针，不能仅凭ImageHandler先Destroy图像数据、后清理TEXTUREFILE节点，就认定析构期间必然UAF。
- 但纹理容器在WIL数据释放后仍持有旧地址；若之后执行Restore/CopyDataToSurface/绘制上传，就可能访问失效内存。必须追踪设备恢复、图像数据重载和纹理清理的先后顺序。
- 静态对象 `CD3DWILTextureManager g_StaticWILTextureEngine` 的析构函数在全局链表非空时执行 `delete g_ptcWILTextureList`。单个 `WILTextureContainer` 析构只摘除当前节点，不递归释放后继节点；但 `D3DWILTextr_DestroyAllTextures` 已有显式逐节点循环，静态析构路径是否存在剩余链表节点，需继续检查程序退出时的调用顺序。

当前结论：借用指针所有权边界已明确；实际悬空访问与静态退出清理问题均列为时序待核验，不扩大为已证实故障。


## 全局纹理链表销毁与静态析构路径（2026-12-10）

源码：`LegendOfMir2_Client/WindHorn/WHWilTexture.cpp`，SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，复核1–130、570–640行。

### 两种销毁路径的差别

- `D3DWILTextr_DestroyAllTextures()` 显式保存当前节点的 `m_pNext`，再 `SAFE_DELETE(ptcWILTexture)`，然后推进到已保存的下一个节点。此循环能逐节点清空整个全局纹理链表。
- 静态对象 `g_StaticWILTextureEngine` 的析构函数只有 `if (g_ptcWILTextureList) delete g_ptcWILTextureList;`，仅删除链表头节点一次。
- `WILTextureContainer::~WILTextureContainer()` 在头节点析构时会将全局头指针改为 `m_pNext`，但不会递归删除后继节点。因此若进程退出时链表仍有多个节点，静态析构只删除第一个，后续节点和它们持有的Surface不会由该析构函数释放，形成条件性退出泄漏。若此前 `D3DWILTextr_DestroyAllTextures` 已清空链表，则没有该问题。
- 目前尚未找到足够证据证明退出前一定调用 `D3DWILTextr_DestroyAllTextures`，所以结论限定为“退出时链表非空且包含多个节点时会泄漏”，不宣称每次退出必然泄漏。

### 设备恢复缺陷再次确认

`D3DWILTextr_InvalidateAllTextures` 将每个节点Surface置空；`D3DWILTextr_RestoreAllTextures` 却以 `ptcWILTexture && ptcWILTexture->m_pddsSurface` 作为循环条件。因此紧接InvalidateAllTextures调用时，若链表头Surface为空，恢复函数不进入循环。另其循环体调用单项Restore但不检查返回值，最终固定返回S_OK。

### Android启示

全局资源管理器必须有明确的、幂等的全链表清理入口；析构函数不能假设头节点析构会递归清理链表。设备恢复必须遍历所有缓存记录，而不能以旧GPU句柄是否仍有效作为遍历条件。


## CGameProcess退出清理调用链核验（2026-12-10）

原始源码固定基准提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`：

- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，读取1–125、120–190、1680–1735行。
- `LegendOfMir2_Client/GameProcess/GameProc.h` SHA `03ad8dbf494469e093a777f8387b528aa4e19f67`。
- `LegendOfMir2_Client/Mir2Ex.cpp` SHA `d6feaa3ef96874415e414d7126d3e1663e5d3df7`。

### 真实调用关系

1. `Mir2Ex.cpp` 定义全局对象 `CGameProcess g_xGameProc`。
2. `CGameProcess::~CGameProcess()` 直接调用 `DeleteProc()`。
3. `DeleteProc()` 先清空两个等待包队列，然后依次调用 `D3DWILTextr_InvalidateAllTextures()` 和 `D3DWILTextr_DestroyAllTextures()`。
4. 纹理容器全链表销毁后，才调用 `m_xImage.DeleteAllImage()` 释放WIL图像数据；随后清理地图、界面、角色、雾/雨雪等对象并断开连接。
5. `CGameProcess::OnDestroy()` 只保存背包位置，没有调用DeleteProc或纹理清理函数。因此WM_DESTROY消息处理本身不是资源释放入口，析构函数才是当前源码中明确的清理入口。

### 对静态析构疑点的修正

`CD3DWILTextureManager` 静态析构只delete链表头节点的实现仍然存在；但全局 `g_xGameProc` 的析构路径会调用 `DeleteProc`，其中显式执行逐节点的 `D3DWILTextr_DestroyAllTextures`。所以不能再将“静态析构只删头节点”直接描述为正常退出时必然泄漏。正常CGameProcess析构清理路径的顺序是先销毁全局纹理容器，再释放WIL图像数据，所有权时序合理。异常终止、析构未执行或清理中途异常的路径尚未核验。

### 设备丢失恢复问题仍成立

退出清理先Invalidate再Destroy是有意的资源销毁流程；它不能修复此前指出的RestoreAllTextures循环条件缺陷。若运行时设备丢失后调用InvalidateAllTextures，RestoreAllTextures仍会因链表头Surface为空而无法进入循环。退出路径DestroyAllTextures与运行时恢复路径必须分开分析。


## Alt+Enter模式切换造成WIL纹理缓存与容器脱节（2026-12-10）

### 源码证据

- `WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`：全文件6295行分段扫描，关键路径330–410行。
- `ImageHandler.cpp` SHA `71239961b0fd58afacdee6306c820eb315986d72`：关键235–310行。
- `WHWilTexture.cpp` SHA `5f09fc611de63fe70805662e5449fcc02be6c196`：关键500–635行。
- `Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`；`Magic.cpp` SHA `24542eb7d73a3494119744ecdaa3cdf9e97c32f5`。

### 实际显示模式切换流程

`CWHDXGraphicWindow::OnSysKeyDown(VK_RETURN)`：
1. 将 `m_bIsWindowReady=FALSE`。
2. 调用普通 `D3DTextr_InvalidateAllTextures()`。
3. 调用 `D3DWILTextr_InvalidateAllTextures()`。
4. 调用 `D3DWILTextr_DestroyAllTextures()`，逐节点删除全局WIL纹理容器。
5. 调用 `ResetDXG` 切换窗口/全屏并重建图形设备。
6. 只调用 `D3DTextr_RestoreAllTextures(m_pd3dDevice)`，未调用WIL专用恢复函数；该路径也未调用 `CImageHandler::DelAllTextrFileList` 或 `DeleteAllImage`。
7. 恢复窗口ready标志。

### 两级缓存失效机制

- `CImageHandler::AddTextr`：创建全局WIL纹理容器后，调用 `D3DWILTextr_RestoreEx` 取得 `LPDIRECTDRAWSURFACE7`，把指针存进 `TEXTUREFILE.lpddsTextr`，并将TEXTUREFILE加入 `m_xTextrFileList[wFileType]`。
- `CImageHandler::GetTextrImg`：仅按文件索引和图像索引查找ImageHandler链表，命中即直接返回 `pstTexFile->lpddsTextr`，不向全局WIL纹理容器重新查询Surface有效性。
- `D3DWILTextr_DestroyAllTextures`：删除所有WILTextureContainer；其析构释放持有的Surface。ImageHandler侧TEXTUREFILE列表不由该函数管理。
- Alt+Enter路径没有同步清空ImageHandler侧列表。因此缓存中先前保存的Surface地址在容器删除后仍留在TEXTUREFILE中，后续GetTextrImg可继续返回旧指针。Actor特效绘制、Magic动画缓存和护盾绘制存在GetTextrImg消费点，因而存在将失效Surface指针再次交给D3D设备的风险。

这是由调用链直接支持的代码级缓存失效缺陷；实际驱动层表现（黑图、绘制失败、设备错误或崩溃）尚需原版Windows环境复现，不能声称已完成运行时验证。

### 对恢复函数分析的修正

`D3DWILTextr_RestoreAllTextures` 确有“while条件要求Surface非空”的逻辑缺陷，但本轮扫描到的Alt+Enter路径不调用它，而是DestroyAllTextures后调用普通 `D3DTextr_RestoreAllTextures`。因此本轮不将WIL RestoreAllTextures描述为Alt+Enter直接触发的失败点。优先问题应是全局WIL容器删除与ImageHandler二级缓存未同步清空。

### 修复设计建议（研究结论，尚未改动原始仓库）

1. 资源容器销毁前，先统一清空/失效所有ImageHandler侧TEXTUREFILE缓存；或让缓存仅保存稳定资源ID，不长期保存Surface裸指针。
2. 设备重建后通过统一资源管理器按需重新创建WIL纹理，并原子更新缓存项。
3. `AddTextr` 应检查已有条目并更新/替换，而非在缓存失效后简单追加重复节点；`GetTextrImg` 应验证容器状态。
4. Android移植采用CPU资源缓存与GPU句柄分离的状态机，避免DirectDraw旧Surface指针模式。


## WIL缓存重建仍被旧链表节点遮蔽；地图CPU路径与3D纹理路径分离（2026-12-10）

### 新增证据

- `Common/DblList.h` SHA `99624ff11c4d589907a60b8c52a1a9972a6f9ff6`：CPDLList的AddNode将节点追加到尾部；MoveCurrentToTop定位头节点；MoveNextNode顺序向后；GetTextrImg从头开始按计数遍历。
- `Common/ImageHandler.h`：`m_xTextrFileList`类型为 `CPDLList<TEXTUREFILE>`。
- `Common/ImageHandler.cpp` SHA `71239961b0fd58afacdee6306c820eb315986d72`：AddTextr在创建全局WIL容器成功后将TEXTUREFILE加入列表；GetTextrImg从头开始匹配并直接返回lpddsTextr；DelTextr删除匹配项；DelAllTextrFileList清空全部节点；DeleteAllImage也在销毁图像后清空所有TEXTUREFILE列表。Alt+Enter不调用这些清理函数。

### 二次验证：新条目不会覆盖旧条目

Alt+Enter销毁全局WIL纹理容器后，旧TEXTUREFILE仍留在ImageHandler链表头部。后续AddTextr因全局容器已不存在，可成功创建新容器并追加新TEXTUREFILE到尾部。但GetTextrImg从链表头开始遍历，遇到旧的同索引TEXTUREFILE就立即返回其旧lpddsTextr，因而新节点被旧节点遮蔽。除非先DelTextr删除旧匹配项，或DelAllTextrFileList/InitAllImage/DeleteAllImage清空列表，否则简单重新AddTextr不能可靠修复。

这使问题从“设备重置后旧裸指针可能被读”进一步明确为“即使重建新WIL纹理，旧缓存节点仍可能优先命中”。具体驱动层故障仍需Windows原版环境验证。

### 地图CPU资源路径与3D Surface缓存分离

`MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，读取90–190、258–310、430–480行：
- LoadMapImage将m_pxTileImg[]指向ImageHandler中的CWHWilImageData对象。
- LoadNewMapBuffer/DrawBaseTile调用NewSetIndex，从WIL解出CPU图像数据，再调用DrawWithImageForCompMemToMem合成进m_wSavedMapBuffer。
- 此路径依赖WIL图像数据对象和CPU缓冲，不依赖TEXTUREFILE.lpddsTextr，也不依赖全局WIL TextureContainer Surface。因此Alt+Enter单独销毁WIL TextureContainer不会直接令MapHandler的图像对象指针失效；若调用DeleteAllImage或资源重载则另当别论。

Particle.cpp SHA `304f17bb8fa30daeffa458fea38df812e1db92d8` 与Water.cpp SHA `0b1f7537be55f3ec0135a007e81556b49b7c5821`的抽查显示，粒子/水面3D纹理通过普通 `D3DTextr_GetSurface` 获取，与WIL ImageHandler二级Surface缓存是不同资源管理路径。后续需单独核对普通D3DTextr在ResetDXG中的失效/恢复策略。

### Android架构启示

地图底图适合保留CPU解码缓存并通过CPU tile buffer/GPU upload管线更新；角色/魔法WIL纹理需要稳定资源键和可重建GPU对象，缓存表不能保存无法验证的裸GPU指针。普通特效纹理与WIL纹理应共用生命周期状态机接口，但保留各自的源资源解码器。


## 2026-12-10 大文件专项续读：WHDXGraphic.cpp 601–1200行（本轮）

- 固定源码：`legend176/LegendOfMir2_VC` @ `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。
- 本轮实际复读区间：601–900、901–1200；专项复读，不增加常规完整阅读率，也不表示整份WHDXGraphic.cpp已理解。

### 设备重置与表面建立
1. `ResetDXG`先调用`DestroyDXGObjects`，再更新分辨率/色深/窗口模式和设备模式，重建`CreateDXG`，最后重建默认字体。若请求参数与当前配置完全一致则返回E_FAIL；调用者必须把“无变化”与真正重置失败区分开。
2. 窗口模式创建独立PrimarySurface与Offscreen BackBuffer；全屏模式创建带FLIP/COMPLEX的主表面并取得附属BackBuffer。两种模式的Present路径和窗口裁剪语义不同。
3. `CreatePrimarySurface`还创建Clipper并绑定窗口句柄，再将Clipper附加到FrontBuffer。创建失败分支存在资源清理不完全风险：例如SetHWnd/SetClipper失败只释放Clipper，但成员指针是否归零需核验。
4. `CreateZBuffer`读取设备能力，支持ZBUFFERLESSHSR时跳过；否则枚举Z格式、创建ZSurface、附加BackBuffer并重设RenderTarget。
5. `Init3DDeviceObjects`设置世界/视图/投影矩阵、材质、RenderState和Point采样纹理阶段。函数先通过`m_pd3dDevice`调用GetCaps/SetMaterial，后检查指针是否为空，空指针检查顺序不安全；多个Direct3D调用返回值未逐一检查。

### GDI文字辅助路径
1. `CreateGameFont`从BackBuffer的DC读取DPI并换算字体高度；当BackBuffer为空时局部变量`nYsize`没有赋值便传入CreateFont，存在未初始化值风险。
2. `PutsHan`两种重载均在Surface上GetDC、设背景模式/颜色、选择字体、TextOut或DrawText、恢复字体并ReleaseDC；GetDC HRESULT未检查，失败时仍继续使用HDC。
3. `GetStrLength`使用固定1024字节缓冲区执行无界`vsprintf`，存在栈缓冲区溢出风险；GetDC同样缺少错误检查。
4. `StringPlus`以`strcpy`把可变参数逐段追加到结果缓冲区，调用者必须预先清空并保证足够容量，但函数接口没有容量参数，无法自我防护。

### 对Android移植的含义
- DirectDraw表面、Clipper、GDI字体和Direct3D设备重置属于平台实现，不应原样搬入Android；但窗口/全屏尺寸变更、设备丢失后的GPU资源重建、CPU图像数据保留、纹理/字体重新上传等生命周期语义必须由Android渲染层明确承接。
- 旧版像素算法和设备初始化错误不能混为一谈；后续需继续阅读1201行之后的CPU像素合成函数，区分必须兼容的色键/裁剪/混合语义与应替换的DirectX调用。

### 同轮常规线交叉核验
- `CharacterProcess.cpp`仍保持“已完整阅读、理解待完成”：已与`SelectChr.cpp`、`ClientSocket.cpp`和角色选择`define.h`交叉核验客户端流程，但服务端响应字段和TCP文本帧边界仍待核验。
- 发现`SM_QUERYCHR`路径清空角色矩形列表却没有同步清空角色数据列表，重复查询可能残留旧角色；`CSelectChr`为每个按钮单独分配对象但析构只释放指针数组，按钮对象可能泄漏。均为静态源码风险，尚未运行时复现。


## 2026-12-10 大文件专项续读：WHDXGraphic.cpp 1201–3000行（本轮）

- 固定源码：`legend176/LegendOfMir2_VC` @ `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`（6295行）。
- 本轮实际读取：1201–1500、1501–1800、1801–2100、2101–2400、2401–2700、2701–3000；专项阅读覆盖累计推进至3000行。该记录不代表整个文件已理解。

### 文本断行与像素格式
1. `StringDivide`按字节逐步扩展候选字符串，每次调用`GetStrLength`测量宽度；用有符号CHAR的负值判断双字节字符，再通过`nWordCheck`奇偶状态避免在双字节字符中间断开。超出宽度时插入反引号作为断行标记。实现依赖旧Windows代码页和有符号char语义，Android UTF-8不能直接照搬；应先确认资源/文本实际编码，再以Unicode码点或字素边界实现等价断行。
2. `GetRGBMaskInfoIN16Bits`从Surface像素格式取得RGB掩码，并逐位计算各通道移位与位宽；`ConvertColor24To16`按目标掩码位宽缩放24位颜色并打包成16位像素。此处是设备像素格式适配，不等于资源WIL本身固定采用某一种16位通道布局。
3. `DrawWithGDI`通过Surface DC创建画笔/画刷并执行线段、矩形边框或填充；这属于调试/界面辅助绘制，不是地图WIL图像解码。

### DrawWithImage与逐行压缩数据
1. `DrawWithImage`直接读取固定宽高的WORD像素阵列，像素值0视为透明，其余直接覆盖目标BackBuffer；目标寻址使用Surface的`lPitch >> 1`，正确考虑了目标行跨度，而不是假定屏幕紧密排列。
2. `DrawWithImagePerLineClipRgn`仍按固定宽度源像素读取，但允许调用者指定裁剪宽高，并以逐行memcpy复制；与前者的关键差别是无逐像素透明色判断，调用者需保证源行数据语义适用。
3. `DrawWithImageForCompMemToMem`、`DrawWithImageForComp`、`DrawWithImageForCompClipRgnBase`等函数消费逐行压缩的WORD流：每行开头先给出该行压缩数据长度；行内通过控制字和run长度描述透明跳过、原样像素复制以及按指定颜色着色的像素段。当前可从消费者代码确认的控制字语义：
   - `0xC0`：读取后续run长度，推进目标x坐标但不写目标像素（透明/跳过段）。
   - `0xC1`：读取run长度，随后复制对应数量的原始WORD像素。
   - `0xC2` / `0xC3`：读取run长度及像素数据，分别选择调用方传入的两种替换颜色，再按源像素各RGB通道强度调制目标颜色。
4. 这些函数先按目标裁剪矩形确定源数据中需要消费的行段/像素段，避免无关像素写入；压缩流仍必须被正确扫描，透明段和被裁剪掉的段也要推进源游标。Android实现应先写独立、带边界检查的行RLE解码器，再由统一合成器执行透明、复制、着色和裁剪，避免在每个绘制函数里重复维护脆弱的游标逻辑。
5. 着色路径通过目标Surface掩码解出源像素各通道比例，再乘调用方选择颜色的通道值，最后重新打包。此语义不是简单纯色替换，而是保留原始图像的亮度/颜色强度信息；移植时需要以像素级样本验证。
6. `DrawWithABlendCompDataWithBackBuffer`按通道对源像素和BackBuffer像素做百分比插值：`(bOpa * (dst - src) + 100 * src) / 100`。因此参数0时输出源像素，参数100时保留目标BackBuffer；其数值方向与常见“source opacity”命名直觉相反，Android接口应明确命名为背景保留比例或按原式定义，避免误用。

### 本段源码风险与待核验项
- 多个绘制函数调用Surface Lock后只检查`ddsd.lpSurface`，未检查Lock HRESULT；若失败路径返回时没有Unlock，则需在真实DirectDraw行为下确认是否可能留下锁状态。
- `GetRGBMaskInfoIN16Bits`的掩码位扫描默认掩码非零且连续；零掩码时移位扫描可能越界/不终止，格式异常时也没有检查GetPixelFormat结果。
- RLE消费代码没有携带源缓冲区总长度参数，无法在函数内部证明行长度、控制字、run长度及像素段不会越界；Android解码器必须以显式span长度和逐行剩余字数做严格验证。
- 多个Comp绘制函数之间大量复制粘贴，裁剪边界、行跨度和着色公式容易发生分叉；Android侧应共享一个经过测试的解码/合成核心。

### 与常规线的协议交叉核验
- 复读 `SelGate/ClientSockMsg.cpp`、`SelGate/ServerSockMsg.cpp`、`LoginGate/ClientSockMsg.cpp`、`LoginGate/ServerSockMsg.cpp`、`LoginSvr/GateCommSockMsg.cpp`。网关层并不解释角色选择命令，而是将客户端数据包装为内部 `%A<socket>/<packet>$` 消息向上游转发；连接建立/关闭分别使用 `%O`、`%X`，登录服务器接收后再分派到GateInfo。
- IOCP网关在收到数据后累加 `bufLen`，循环调用 `HasCompletionPacket()` / `ExtractPacket()`，说明其设计目标是处理TCP分段和一次接收多个完整包；但当前仍未读取这些函数的实现，也未定位最终处理角色选择命令的业务服务器，因此不能据网关层断言 `SM_QUERYCHR` 的响应字段或最终帧格式已经核实。
- GitHub代码搜索未命中 `SM_QUERYCHR`、`SM_STARTPLAY`、`CM_SELCHR` 字面量，下一步需从客户端命令常量定义、GameSvr会话入口及DB/角色数据处理调用链继续追踪，而不是把网关转发代码误当业务处理。


## 2026-12-10 常规线继续理解：客户端选角协议与服务端入口边界核验

### 客户端消息格式证据

源码：`LegendOfMir2_Client/Common/ClientSocket.cpp` SHA `cef64015f3f15c76f1b54c187dd000cdffea0148`，重点复核93–145、272–345、412–447行。

- `SendQueryChr`（调用处对应CM_QUERYCHR）将用户ID和认证码拼成 `userID/certification`，交给`SendPacket`。
- `SendSelChr`以 `userID/characterName` 作为CM_SELCHR负载；创建角色请求负载为 `name/hair/job/sex`，删除角色则传角色名。
- `SendPacket`先将默认消息结构编码，再将可选文本负载追加，最终以 `#<sync><encoded-message><body>!` 形式发送；同步编号循环使用有限小范围值。
- 选角/登录阶段的FD_READ数据进入`m_szBuff`并交给`m_pxDefProc->OnMessageReceive`，返回未消费尾部后保留到下一次接收；游戏阶段则把收到的数据块放入PacketQ，转交游戏消息队列路径。两个阶段的接收处理并不相同。

### 服务端入口边界

源码：
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`。
- `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`。
- `GameGate/ClientSockMsg.cpp` SHA `909963c13bf33fe41c1b3ef7dc8c04fe29f825d2`。

1. GameGate负责把内部`_TMSGHEADER`协议与客户端的`#...!`文本包互相转换：`ProcReceiveBuffer`按内部header的`nLength`拆包并保留不完整尾部；`ProcMakeSocketStr`将GM_DATA负载中的默认消息重新编码为客户端文本协议。
2. GameSvr的IOCP入口按内部header的`nLength`拆包，GM_DATA在玩家已经处于USERMODE_PLAYGAME时调用`CUserInfo::ProcessUserMessage`；该函数处理移动/转向/攻击/拾取/施法等游戏态命令。尚未进入游戏的用户则进入`DoClientCertification`，解析客户端`**user/character/certification/version/...`认证串并切换USERMODE_LOGIN。
3. `ProcessLogin.cpp`随后根据用户ID+角色名匹配已从DB返回的ReadyUserInfo并创建在线PlayerObject。它是已选定角色后的档案载入阶段，不是角色列表查询和选角命令处理器。
4. 因而目前已经证实客户端CM_QUERYCHR/CM_SELCHR负载、客户端与GameGate协议转换、GameSvr认证和已选角色载入阶段的边界；但还没有定位谁真正生成SM_QUERYCHR角色列表、验证CM_SELCHR并返回SM_STARTPLAY。不能把GameSvr的ProcessLogin或Gate层误标成这两个命令的业务实现。

### TCP帧边界风险的限定

- 客户端选角阶段把接收缓冲交给`OnMessageReceive`，并通过返回尾部保留未消费数据；GameGate和GameSvr内部IOCP链路则显式按长度字段拆分并保留不完整帧。
- 当前未读到`OnMessageReceive`具体实现和选角命令最终业务处理模块，因此仍不能对客户端选角阶段所有拆包/粘包情形给出完整结论。下一步优先追踪`OnMessageReceive`实现、客户端处理器基类，以及LoginSvr/DBSvr/角色选择相关服务的实际命令分派。


## 2026-12-10 大文件专项续读：WHDXGraphic.cpp 3001–4200行

- 固定源码：`legend176/LegendOfMir2_VC` @ `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 文件SHA：`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。
- 本轮实际读取：3001–3300、3301–3600、3601–3900、3901–4200。专项分段阅读累计推进到4200/6295行（66.7%），并非整文件理解完成。

### 阴影绘制和着色合成
1. `DrawWithShadowABlend`有两类入口：一类从压缩WIL像素流中取每行透明/实色run，生成地面阴影；另一类根据角色在等角网格中的中心点、宽高和偏移，隔行跳过并向右/下投影阴影，使用固定阴影色或与BackBuffer做通道混合。
2. 阴影类型49使用斜向/半高投影，类型50使用矩形投影；类型48直接不绘制。它们不是同一种“半透明黑影”，Android侧应先还原几何投影规则，再统一应用像素混合。
3. `DrawWithABlendCompDataWithLightedColor`、`DrawWithImageForCompClipRgnColor`等路径会从源像素取亮度/颜色比例，再乘用户指定色；焦点状态额外增加亮度，bBlend路径再与目标BackBuffer按固定比例混合。该语义用于选中/高亮态，不应简化为整张图统一加Alpha。
4. 发现一处需专项核验的可疑通道打包表达式：在`DrawWithABlendCompDataWithLightedColor`一条路径中，写回表达式把蓝分量左移`bRShift`、红分量左移`bBShift`，而同文件相邻路径普遍是红用RShift、蓝用BShift。需核对该函数的变量赋值/目标像素格式，判断是局部通道交换缺陷还是源码约定，不能未经像素样本测试就修正。
5. 着色、亮度增强和混合代码高度重复，且大量使用FLOAT转BYTE截断。Android复刻必须固定通道归一化、整数舍入/截断、混合方向和颜色掩码，以像素黄金样本回归，不能仅凭视觉相似。

### 对照发现的实现风险
- 多个阴影绘制函数在BackBuffer Lock后只判断`lpSurface`，未验证Lock HRESULT；若出现失败或异常返回，应明确是否需要Unlock及如何保证锁状态一致。
- 多个路径的源压缩数据没有显式缓冲区总长度，无法本地证明逐行长度、控制字、run计数和像素负载安全；Android解码层必须引入严格边界。
- 斜投影路径混合了角色屏幕坐标、等角格中心点和阴影投影坐标，容易出现半格偏移；移植应先把几何坐标计算提取为纯函数，再做逐像素测试。
- 多个函数对目标矩形边界采用不同的右边界包含/不包含写法；Android统一裁剪时需确认Rect采用半开区间，并逐个对照原版边界行为。

### Android架构落点
- 资源层输出规范化的逐行RLE span（透明段、原色段、着色段），不直接依赖DirectDraw Surface。
- 合成层实现：普通拷贝、颜色键透明、指定色调制、背景混合、焦点高亮、阴影几何投影；所有路径共用pitch/stride与裁剪工具。
- 渲染层只接收已经解码/规范化的像素或GPU纹理，设备重建时不丢失CPU资源真值。
- 保留原始算法的特殊规则，但把源码中疑似RShift/BShift交换等问题列为待原版像素对照项，不静默复制也不擅自“修正”。


## 2026-12-10 大文件专项/功能组深化：WHDXGraphic 3001–5400与ObjectPlayer移动/角色功能

### WHDXGraphic.cpp 3001–5400行定向复核

固定源SHA仍为`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，本轮复读3001–3300、3301–3600、3601–3900、3901–4200、4201–4500、4501–4800、4801–5100、5101–5400。

1. `DrawWithShadowABlend`两个重载消费与普通图像相同的逐行压缩流，但阴影投影坐标不同：一种按影子类型把源行压缩到地面投影（例如奇偶行跳过、x偏移随y变化），另一种依据角色屏幕位置与锚点偏移计算真实影子中心。支持不混合时写固定阴影颜色/影子源像素，以及混合时按RGB通道与BackBuffer混色。
2. `DrawWithImageForCompClipRgnColor`、`DrawWithImageForCompClipRgnGray`对普通压缩图像实施裁剪、颜色调制、焦点高亮和灰阶转换。灰阶路径用源通道组合计算亮度，再映射到目标像素格式；聚焦状态提高亮度。两种颜色run仍保留RLE控制字和run长度语义。
3. `DrawWithImageForCompColorToMem`不直接写Surface，而是把裁剪后的解压像素输出到调用者缓冲区，透明run写零，非透明run按指定颜色与源亮度调制。这是地图/对象CPU合成可复用的关键候选路径：它将RLE解码与最终屏幕Surface分离。
4. 发现待验证疑似通道移位错误：`DrawWithImageForCompClipRgnColor`约4326行写回表达式中blue通道左移`bRShift`、red通道左移`bBShift`，与常规打包顺序相反；相邻Gray函数和同文件其他打包路径使用BShift/RShift常规顺序。需通过掩码样本确认是否局部笔误或变量命名反向，不直接当成已复现缺陷。
5. 多个Surface绘制函数在Lock后仅检查lpSurface，未检查Lock HRESULT；lpSurface为空直接return的分支没有Unlock。源RLE数据和输出内存仍无显式长度参数，Android实现必须补足源长度、目标容量、每行run剩余量和目标pitch验证。

### ObjectPlayer.cpp 功能组深化（非新增完整阅读）

固定源SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，本轮定向复读1–1500及2118–2900行。

1. `RecalcHitSpeed`从玩家技能列表重建命中/攻击技能引用和被动参数；`RecalcAbilitys`以基础能力为基线，遍历装备计算附加属性、重量、武器强度、抗性/恢复/速度/命中/光照，并把隐身状态变化写入角色状态消息。由此可知属性面板不是简单读取单一角色记录，而是基础属性、装备与状态的派生结果。
2. `SendMyMagics`与`SendBagItems`把服务端魔法记录、普通装备和通用物品转换为客户端专用结构，再经6bit编码及分隔符组织批量消息；客户端资源/界面层必须按客户端结构解码，不能直接展示服务端数据库记录布局。
3. `SpellXY`按快捷键找技能、检查魔法资料和MP、扣除魔法值、更新朝向、广播施法动作并调用`DoSpell`；`DoSpell`负责技能类型分派，部分效果即时执行，部分用延迟队列触发（如延迟爆炸/召唤），并可能消耗符咒耐久、增加技能训练值。
4. `Operate`每轮先执行定时事件、生命/魔法恢复与延迟过程队列，再消费普通ProcessQ。CM_TURN/CM_WALK/CM_RUN由服务器调用TurnXY/WalkTo/RunTo并返回`+GOOD/<tick>`或`+FAIL/<tick>`；RM_WALK/RM_RUN负责向其他可见玩家序列化动作和角色特征，和本玩家请求确认是不同消息职责。
5. 这进一步确认服务端移动是权威格坐标逻辑，客户端收到的不是单纯“按键状态”，而是动作/坐标/方向/时间确认与可见对象广播。Android摇杆应持续产生方向输入，但需受服务器节拍、步进确认、阻挡失败和动画状态约束，不能把摇杆位移直接等同世界坐标连续平移。

### 理解状态边界

- ObjectPlayer仍不标记完全理解：尚有装备数据库更新、所有技能目标/伤害分支、状态计时、延迟队列对象所有权及网络序列化边界待逐项核验。
- WHDXGraphic仍不标记完全理解：虽然文件已全量读取，但多条像素处理路径存在大量重复实现，需要统一比较每个函数的源游标、裁剪边界、目标pitch和颜色打包公式，并用样本验证。


## 2026-12-10 本轮继续：角色业务链路闭环核验与WHDXGraphic末段复核

### 角色查询/创建/选择：从Gate分发追到DBSvr业务实现

固定参考提交仍为`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮新增完整阅读/交叉阅读：
- `LegendOfMir2_Server/DBSvr/ProcessGateMsg.cpp`（75行，SHA `5d519db59014797f5215ab251085753c58d6f591`）
- `LegendOfMir2_Server/DBSvr/GateInfo.cpp`（409行，SHA `e73ba2eae8c2c7dc6e8e287d3825e5e6ed81458c`，重点核验111–409行）
- `LegendOfMir2_Server/DBSvr/DBSvr.h`（129行，SHA `9a795554cb328c538c4fe61c3e2cc5d6133103b3`）
- `LegendOfMir2_Server/Def/Protocol.h`（493行，重点核验430–455行，SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`）
- `LegendOfMir2_Server/LoginSvr/ThreadFuncForMsg.cpp`（79行，SHA `1ff0ebe6a520ac885984caff7dcdc702e784136a`）
- `LegendOfMir2_Client/CharSelectProcess/CharacterProcess.h`（129行，SHA `02c8ecb8cf6823584445bb43aab8946ac39f5ea4`）及`CharacterProcess.cpp` 360–500行。

已确认的业务链：DBSvr的`ProcessGateMsg`从Gate消息队列取`#...!`帧，解码消息ID后把`CM_QUERYCHR/CM_NEWCHR/CM_DELCHR/CM_SELCHR`分派到`CGateInfo`对应方法。角色查询从`TBL_CHARACTER`按`FLD_LOGINID`检索，最多读取3条记录；创建角色时写角色基础记录、通用物品，并通过`MakeNewItem`加入初始衣服和木剑；删除角色时清理角色、通用物品、装备和魔法记录。选择角色时按游戏服务器`connCnt`挑选连接数最低的服务器，增加其计数，读取角色记录并回传`SM_STARTPLAY`及服务器IP。

### 发现客户端/服务端角色列表协议明显不一致

服务端`Protocol.h`定义`_TQUERYCHR`为`btClass, btGender, btLevel, szName[20]`，`GateInfo::QueryCharacter`将`_TQUERYCHR[nCnt]`结构数组直接做6bit编码后附在`SM_QUERYCHR`消息体中。客户端`CharacterProcess::OnSocketMessageRecieve`解码后却把消息体当成斜杠分隔文本，依次读取角色名、职业、外观、等级、性别，并支持`*`默认角色标记；当前服务端查询代码既没有按此文本格式组装，也没有设置`*`标记。除非存在未找到的中间转换或仓库快照存在版本混合，否则这两端协议无法直接互通。另服务端`if (nCnt > 0 && nCnt < 3)`才发送成功，恰好三名角色会走失败响应；创建角色数量SQL又以`FLD_CHARNAME`筛选而非账号ID，疑似限制逻辑错误。上述问题都需要在复刻实现中明确处理，不能假定源代码本身完全一致。

`GetSelectCharacter`还存在边界风险：未检查`g_xGameServerList`是否为空便使用`pBestServer`，未检查`g_xServerList`是否有节点便使用`pServerInfo`；连接计数的临界区被注释，可能出现并发竞争。创建/查询/删除SQL均通过`sprintf`拼接输入字段，存在SQL注入和缓冲区风险。

### WHDXGraphic.cpp 5401–6295行专项复核

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。本轮覆盖5401–5700、5701–6000、6001–6295：

1. `DrawWithImageForCompToMem`与`DrawWithImageForCompColorToMem`将行RLE图像按请求矩形裁剪并解码到连续WORD目标内存；透明run写零，普通run复制原像素，着色run按源亮度调制指定颜色。此类CPU解码接口可用于Android纹理上传前的像素准备，但必须新增显式源/目标容量和错误状态。
2. `DrawWithABlendForIntersectCompData`先分别裁剪源和目标矩形，求交集，再将双方RLE数据解压到临时缓冲，对两侧非透明像素按通道混合；焦点状态会增强源颜色并改变混合权重。这是两张角色/特效图层合成的路径，不应与普通单图alpha混合混为一谈。
3. `Present`将BackBuffer Blt到FrontBuffer；遇`DDERR_SURFACELOST`时尝试Restore；`RestoreSurfaces`封装`RestoreAllSurfaces`。末尾还有DirectDraw驱动、显示模式、D3D设备和ZBuffer格式枚举逻辑。
4. 新增风险：源/目标交集缓冲区分配未检查；混合循环按源交集宽高索引目标缓冲，需验证两交集尺寸必然相等；Surface Lock失败或空指针分支有资源未释放/未Unlock路径；Present中Restore结果未检查，非`WASSTILLDRAWING`错误直接返回；设备枚举数组缺少显式容量校验。

### 本轮状态

- 常规源码线：已定位到角色查询、创建、删除、选角的真实DBSvr业务实现，但因客户端与服务端`SM_QUERYCHR`负载格式不一致，客户端角色选择流程仍保持`understood=false`，待继续追踪中间转换/版本错配。
- 大文件线：`WHDXGraphic.cpp` 1–6295行专项阅读已覆盖；本轮再复核5401–6295行。整文件理解仍未完成，继续进行跨函数像素公式、缓冲区边界与裁剪语义统一核验。


## 2026-12-10 追加核验：选角协议有效路径、可见对象机制与RLE着色变量

### 选角协议冲突已从“疑似”提升为源码快照中的确定不一致

重新阅读`CharacterProcess.cpp` 382–505、500–690行后确认：有效`OnMessageReceive`负责拆分`#...!`帧并调用`OnSocketMessageRecieve`；有效`SM_QUERYCHR`分支把6bit解码后的body当作斜杠文本，解析角色名/职业/外观/等级/性别，并识别可选`*`默认标记。文件后半段另有旧的`CHRINFO[]`二进制结构解码版本，但整段位于`/* ... */`块注释内，不参与编译执行。

服务端`GateInfo::QueryCharacter`则把`_TQUERYCHR[]`（`btClass, btGender, btLevel, szName[20]`）直接6bit编码后作为`SM_QUERYCHR` body。GameGate`ProcMakeSocketStr`在GM_DATA路径只编码默认消息头，随后将内部消息体剩余字节原样memmove到客户端发送缓冲，不做角色列表格式转换。因此在当前固定源码快照中，客户端有效解析器与服务端发送体确实不匹配；不能再把它仅描述为“也许存在Gate转换”。仍保留的唯一外部可能性是实际部署端DBSvr/客户端二进制并非该仓库同一快照版本，或存在本次未覆盖的其他业务代理。

### ObjectEngine.cpp：可见对象列表与步进移动语义补充

固定源SHA `528852b610026b1a718c7427f510c9d2015885a`，复读1200–1800行：

1. `SearchViewRange`以玩家坐标为中心，在X/Y各正负`m_nViewRange`的方形格范围内扫描地图对象；不是欧氏圆形距离。分别维护可见角色、地面物品、地图事件三张列表，并用标记0/1/2表达本轮未见、仍可见、新出现。
2. 新出现的角色会向玩家队列加入`RM_TURN`或`RM_DEATH`以建立初始外观；消失角色加入`RM_DISAPPEAR`；物品出现/消失分别加入`RM_ITEMSHOW/RM_ITEMHIDE`；事件出现/消失加入`RM_SHOWEVENT/RM_HIDEEVENT`。这说明可见性变化是服务端按帧差分生成的消息，不是客户端自行扫描整个地图对象列表。
3. `WalkNextPos`定义8方向单格位移。步行`WalkXY`先处理门事件，再检查`CanMove`，最后通过`MoveToMovingObject`原子提交格子占位并更新角色坐标/方向。
4. 跑步`RunTo`普通角色检查同方向连续2格，骑马检查3格；每一格均调用`CanMove`，全部通过后一次性调用`RunXY`提交最终位置并广播`RM_RUN`。跑步与步行的门事件处理路径不同；不能假定跑步沿途触发与步行完全相同的门事件语义。
5. 对Android客户端的含义：摇杆应持续输出方向意图，但世界坐标仍按服务器确认的离散格步进推进；跑步应按连续2/3格的路径可通行性规则处理。远端对象的可见/消失与地面物品、事件变化应由消息队列驱动。

### WHDXGraphic.cpp 着色通道复核：撤销一个误报，提出更精确风险

复读`WHDXGraphic.cpp` 4260–4700行后，撤销此前“约4326行红蓝移位反置”的疑似问题：该行附近属于前一个函数尾部，其像素写回按B/G/R各自mask shift正常打包；`DrawWithImageForCompClipRgnColor`后续着色写回也按RShift/GShift/BShift正确组合，当前没有证据证明通道移位颠倒。

但在该函数的C2/C3颜色run分支中，计算亮度的表达式使用`bsRedColor`；该局部变量在普通C1 run路径中才会被赋值，C2/C3分支自身没有给它赋值，存在读取未初始化值或前一run残留值的风险。该路径应以C2/C3作为首run、C1与C2/C3不同排列的WIL资源样本进行验证。另保留原有裁剪宽度单位混用、源数据无长度参数、Surface Lock HRESULT未检查等风险。


## 2026-12-10 本轮追加：ObjectEngine战斗/魔法分支与RLE着色状态读取

### 常规源码线：ObjectEngine.cpp 2401–3000行

固定源SHA `528852b610026b1a718c7427f510c9d2015885a8`。本轮阅读2401–3000行并对关键函数复核：

- `MagPassThroughMagic`沿起点到目标方向最多扫描12格，对路径上的合法目标按抗魔概率判断，成功时排入600ms延迟`RM_MAGSTRUCK`；不等同于只命中终点的直线技能。
- `MagBubbleDefenceUp`设置状态持续秒数及时间戳，更新角色状态消息；`DamageBubbleDefence`受击时递减持续时间，说明此防御技能的剩余时间会受伤害消耗。
- `MagMakeFireCross`在周边格子检查地图事件后创建火焰燃烧事件，属于地图事件实体，不只是客户端粒子。
- `DirectAttack`明确拒绝玩家角色目标，并按命中点与目标速度点做概率命中；`SwordLongAttack`检查朝向前方两格，`SwordWideAttack`检查朝向两侧加前方的三个相邻方向。
- `MagElecBlizzard`对半径2范围内怪物按生命属性使用不同伤害；`MagBigExplosion`遍历指定范围内合法目标并排入即时魔法受击处理；`MagBigHealing`只对半径1范围内合法友方且未满血者排入800ms延迟治疗。

这些函数进一步说明Android复刻若只做“技能动画+本地扣血”会丢失服务端目标筛选、范围、延迟、抗魔与玩家/怪物差异。ObjectEngine仍保持未完全理解，后续还需继续核验剩余战斗分支、状态过期调度和事件对象生命周期。

### 大文件专项线：WHDXGraphic.cpp C2/C3变量问题确认

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，复核`DrawWithImageForCompClipRgnColor` 4326–4700行。函数局部声明`BYTE bsBlueColor,bsGreenColor,bsRedColor`；这三个值只在C1普通像素run路径中被赋值（约4444、4470、4495行）。C2/C3着色run分支从约4511行开始，直接使用`bsRedColor`参与亮度计算，却没有在分支内给它赋值。

因此问题不只是“可能前一run残留”：当C2/C3是当前扫描行的首个数据run，或者之前没有执行有效C1像素时，`bsRedColor`可能未初始化；若前面执行过C1，则可能错误复用普通run最后一个像素的红色通道。该变量状态读取缺陷已由局部声明和所有赋值/使用位置形成源码证据，可作为独立复刻时必须修复的兼容性/稳定性问题。尚未通过10周年客户端真实WIL样本验证其可见影响程度。

另外，`Lock`调用未检查HRESULT，仅检查`ddsd.lpSurface`是否为空；不能把非空指针当作Lock成功的充分条件。该函数仍需核验源数据长度、裁剪边界、pitch和Unlock错误路径。

### 本轮状态边界

- ObjectEngine本轮增加战斗与魔法语义理解，但文件整体仍未完全理解，审计状态不变。
- WHDXGraphic整文件此前已分段读完，本轮进一步确认一个可证明的状态变量缺陷，但重复绘制路径仍未完成统一模型与样本验证，审计状态不变。


## 2026-12-10 追加核验：伤害结算链与ToMem解压边界

### 常规源码线：ObjectEngine.cpp 1801–2400行

固定源SHA `528852b610026b1a718c7427f510c9d2015885a8`。本轮复核伤害、装备耐久与近战攻击：

1. `DamageHealth`对正伤害将HP下限裁剪到0，对负伤害（治疗）将HP上限裁剪到MaxHP；`GetHitStruckDamage`和`GetMagStruckDamage`分别从AC/MAC随机区间抽取护甲减伤，魔法盾再按等级比例减伤并消耗盾持续时间。
2. `StruckDamage`玩家受击时扣衣服耐久，并以1/8概率检查8个佩戴栏位的耐久；装备损坏会清空对应装备槽、发送耐久/外观变化消息并重算派生属性。`DoDamageWeapon`单独处理武器耐久，武器损坏时清空武器槽并重算属性。
3. `_Attack`根据攻击模式叠加技能伤害，长剑/半月技能调用独立范围攻击逻辑，再对正面目标进行合法目标及速度点闪避判定，扣除目标护甲后才应用伤害；受击消息通过550ms延迟队列处理。`HitXY`另有600ms攻击节流、半月MP消耗和攻杀技能计数。
4. 这表明战斗表现、血量变化、装备耐久和属性刷新是耦合的事件链。Android不能只根据本地动画立即扣血；至少需要区分攻击请求、服务器命中/伤害结果、装备变化与延迟表现。

### 大文件专项线：WHDXGraphic.cpp 5101–5500行

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。对`DrawWithImageForCompColorToMem`和`DrawWithImageForCompToMem`逐分支复核：

- 两个函数都检查`pwDst`，但不检查`pwSrc`；随后直接读取`pwSrc[nWidthStart]`及RLE命令/长度。函数签名没有源缓冲区容量参数，无法证明压缩流读取不会越过资源块边界。
- 目标缓冲区容量也未作为参数传入，函数无法验证`pwDst`的写入边界。虽然按裁剪矩形计算目标偏移，但调用方必须保证目标至少容纳`(right-left)*(bottom-top)`个WORD。
- `rcWanted`允许零宽或零高矩形，仍可能执行部分源行扫描；空矩形的预期语义尚未定义。
- `DrawWithImageForCompColorToMem`把`wColor==0`作为灰阶转换开关，而不是将像素替换为黑色；这是隐式哨兵约定，需继续追踪调用方确认。

### 状态边界

本轮只补充源码证据与跨函数理解，不把`ObjectEngine.cpp`或`WHDXGraphic.cpp`标记为完全理解；全文件复杂业务分支和RLE变体仍需继续核验。


## 2026-12-10 追加核验：状态效果、GM_DATA封装与交叠图混合

### 常规源码线：ObjectEngine.cpp 3001–3344行

固定源SHA `528852b610026b1a718c7427f510c9d2015885a8`。

- `MagDefenceUp`对已有防御/魔防状态只延长、不缩短持续秒数；更新状态时间戳，玩家重算属性并排入`RM_ABILITY`。
- `MagMakeDefenceArea`按方形范围逐格枚举移动对象，排除幽灵，再按`IsProperFriend`筛选目标。
- `MagMakePrivateTransparent`处理附近怪物对施法者的目标引用，并设置隐身状态及人类角色隐藏标志。
- 群体隐身对合格友方使用800ms延迟消息；`MagTurnUndead`仅对不死属性怪物执行等级差和随机概率判定。
- `SendSocket`将`GM_DATA`头、默认消息和可选附加数据封装后放入Gate发送队列；纯文本路径使用负长度标记。

状态结束/清除及队列执行时序仍需跨文件追踪，因此ObjectEngine不标记为完全理解。

### 大文件专项线：WHDXGraphic.cpp 5501–6295行

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。已完成文件尾段阅读，并复核`DrawWithABlendForIntersectCompData`：

1. 源和目标分别计算裁剪交集并解码为临时缓冲；混合循环的行列上限使用源交集尺寸，但目标缓冲索引使用目标交集宽度。若两者尺寸不一致，存在错位/越界风险。
2. 最终写回BackBuffer使用`nSrcX/nSrcY`和源交集坐标，而非目标坐标`nDstX/nDstY`与目标交集坐标；源/目标偏移不同的调用场景可能写错位置。以上均为源码结构风险，需检查调用点和真实样本才能最终定性。
3. BackBuffer Lock未检查HRESULT，仅检查`lpSurface`；异常返回路径需核验锁状态。
4. `Present`遇到`DDERR_SURFACELOST`会尝试恢复前后缓冲，但没有检查恢复结果。设备枚举回调对全局设备数组的索引也需核验容量上限。

WHDXGraphic.cpp已完成1–6295行分段覆盖，但不等于全部函数已完成语义验证。


## 2026-12-10 追加核验：状态倒计时与恢复逻辑

### 常规源码线：ObjectEngine.cpp 1–900行

固定源SHA `528852b610026b1a718c7427f510c9d2015885a`。

- `RestoreHealSpell`自然HP恢复计时阈值为1500ms，每次恢复`MaxHP/15+1`；自然MP恢复阈值800ms，每次恢复`MaxMP/18+1`。死亡超过3分钟会调用`MakeGhost()`。
- 增量生命/魔法/治疗恢复按角色等级计算节拍，并逐步消耗待恢复量。
- 疑似源码错误：`m_IncSpell`足够时把`m_btPerSpell`累加到`nHP`，而不是`nMP`；需追踪`IncHealthSpell`及Delphi原始逻辑确认后再定性。
- 条件`(!m_fIsDead && m_IncSpell>0) || m_IncHealth>0 || m_IncHealing>0`受运算符优先级影响，死亡时后两类增量仍可能进入处理。
- `Run`每秒递减有限时长状态；状态到期更新`RM_CHARSTATUSCHANGED`，防御/魔防状态到期重算属性并排入`RM_ABILITY`，泡泡防御到期清除专用标志。

这将状态应用、状态倒计时、属性重算和网络广播连接成一条链；仍需查明Run的调度频率及延迟队列消费者。

### 大文件专项线：WHDXGraphic.cpp C2/C3着色缺陷再次确认

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。在`DrawWithImageForCompClipRgnColor`的C2/C3分支中，像素通道比例取自当前`wPixel`并存入`bRedSrc/bGreenSrc/bBlueSrc`，但随后灰度计算却读取`bsRedColor`、`bGreenWantedColor`、`bBlueWantedColor`。其中`bsRedColor`等变量只在前面的C1分支赋值，C2/C3分支没有赋值。因此该分支的着色亮度依赖未初始化值或上一C1段残留值，源码层面可确认。


## 2026-12-10 追加核验：增量恢复错误与消息队列生产端

### 常规源码线：ObjectEngine.cpp 901–1850行

固定源SHA `528852b610026b1a718c7427f510c9d2015885a`。

- 已追到`IncHealthSpell(nHP,nMP)`：两个参数分别写入HP与MP。因此`RestoreHealSpell()`把`m_IncSpell`对应的`m_btPerSpell`加到`nHP`是明确错误，会把魔法恢复量计入HP，MP端不获得这部分恢复。
- `UpdateDelayProcessCheckParam1`按消息标识和`lParam1`去重延迟队列旧消息，再添加新消息。
- `UpdateProcess`按消息标识去重普通队列，再重新添加。
- `AddProcess`将消息写入`m_ProcessQ`，`dwDeliveryTime=0`；`AddDelayProcess`写入`m_DelayProcessQ`，投递时间为`GetTickCount()+nDelay`。消息还携带目标对象、参数和字符串副本。
- `SearchViewRange`维护人物、地面物品和事件的可见集合，并按进入/离开视野排入相应消息。
- 移动规则进一步核验：`WalkTo`单格；`RunTo`普通两格、骑马三格，逐格检查`CanMove`；`WalkXY`另检查门事件和对象占位；`RunXY`执行最终地图移动。

当前只确认队列生产、去重和入队，消费者、延迟消息到期处理及释放路径仍待追踪。

### 大文件专项线：WHDXGraphic.cpp 右边界裁剪颜色通道错误

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。在`DrawWithImageForCompClipRgnColor(..., bFocused, bBlend)`右边界裁剪分支，写回时蓝通道使用`bRShift`、红通道使用`bBShift`；与同函数左边界裁剪及完整段路径的通道移位相反。该错误限定在右边界裁剪路径，可能导致红蓝颜色异常，源码可确认。


### 本轮追加核验：ObjectPlayer施法入口与绘制裁剪分支

- `ObjectPlayer.cpp` 固定SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，定向复读1450–2117行。`CPlayerObject::Run`先执行恢复与召唤物列表清理，再调用`CCharObject::Run`；`SpellXY/DoSpell`按技能ID将即时效果与延迟效果分开，典型延迟包括治疗800ms、雷电1400ms、火球900ms、神兽召唤1200ms。技能切换型开关（远攻/半月/烈火）不走普通MP扣除分支。该段进一步补充延迟消息的真实生产场景。
- `WHDXGraphic.cpp` 固定SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，复读4010–4325行。`DrawWithImageForCompClipRgnColor(...,bFocused,bBlend)`的右边界裁剪分支写回时确实把蓝色移位设为`bRShift`、红色移位设为`bBShift`，而同函数左边界和完整run路径均按B/G/R各自shift写回。错误被限制在右边界run裁剪路径；仍需真实WIL样本/目标像素格式测试确定可见影响。
- 该函数调用`Lock`后只检查`ddsd.lpSurface`，没有检查HRESULT；空指针分支直接返回且未见对应Unlock。RLE扫描依赖调用者保证源数据完整，函数签名没有源长度。


## 2026-12-10 追加核验：队列消费者闭环与文本绘制安全边界

### 常规源码线：ObjectPlayer.cpp 2118–3211行

固定源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮终于定位到此前缺失的消息队列消费者：`CPlayerObject::Operate()`在`Run()`之后先处理延迟队列，再处理普通队列。

- 延迟队列按进入本轮时的`GetCount()`快照循环Pop；未到`dwDeliveryTime`的消息重新Push，已到期消息按`wIdent`分派，处理后`delete`消息结构。
- 延迟`RM_DELAYMAGIC`会检查目标对象指针和施法坐标范围，满足条件后向目标普通队列添加`RM_MAGSTRUCK`；延迟治疗消息会累计`m_IncHealing`。
- 普通队列处理`CM_TURN/CM_WALK/CM_RUN/CM_HIT/CM_SPELL`等玩家命令，并将`RM_WALK/RM_RUN/RM_SPELL/RM_STRUCK`等状态转换为客户端协议包。
- 普通消息在分派后释放`pszData`（`delete[]`）并删除消息对象；延迟消息消费者本段只`delete`消息对象，是否存在带字符串的延迟消息及其清理完整性还要结合生产端核验。
- 两条队列都按本轮开始时的数量快照处理；本轮处理过程中新入队的消息留到下一轮，避免同轮无限消费。消息中的`pCharObject`是裸指针，本段未显示通用引用计数保活，仍需查`AddRefMsg`及对象析构清理。

这补齐了“入队→到期判断→消息分派→释放”的主体路径，但对象引用生命周期仍未闭环，ObjectPlayer仍不标记完全理解。

### 大文件专项线：WHDXGraphic.cpp 1000–1350行

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。复核`PutsHan`与文本尺寸/换行逻辑：

- `GetStrLength`使用固定`CHAR szBuf[1024]`接收`vsprintf`输出，没有格式化长度上限；调用者提供过长格式化文本会越界写栈缓冲。
- 两个`PutsHan`重载调用`GetDC`后没有检查HRESULT或`hDC`，随后直接设置字体/颜色并绘制，失败路径不安全。
- `StringDivide`按旧版有符号char负值规则识别双字节字符，并用反引号作为换行标记；Android UTF-8不能沿用该字节规则，必须按编码/字素边界重做。该函数逐字节截取并反复调用`GetStrLength`，存在重复度量开销。

以上为本轮新证据；大文件仍按完整分段覆盖与语义理解分别统计。


## 2026-12-10 追加核验：对象消息队列消费者与混合绘制边界

### 常规源码线：ObjectPlayer::Operate与队列生命周期

- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，已补读2118–3211行。`CPlayerObject::Operate()`先调用`Run()`，再按当前`m_DelayProcessQ.GetCount()`快照循环取出延迟消息：未到期项重新入队，已到期项按`RM_MAGIC_LVEXP/RM_STRUCK/RM_MAGHEALING/RM_DELAYMAGIC/RM_MAGSTRUCK/RM_TRANSPARENT/RM_MAKESLAVE`等分派；随后再处理普通`m_ProcessQ`中的客户端命令`CM_TURN/CM_WALK/CM_RUN/CM_HIT/CM_SPELL/...`及服务端广播/表现消息。普通队列每项处理后释放`pszData`并删除消息结构。
- 延迟队列已到期路径只`delete lpProcessMsg`，未释放`pszData`；但全仓核对ObjectEngine/ObjectPlayer/ObjectMonster的`AddDelayProcess`调用点，当前实际调用均传`NULL`，因此当前调用路径未证明存在泄漏，只能记录为API清理缺口。
- `CCharObject::~CCharObject()`只显式清理可见对象列表；两个队列由成员析构自动清理。`CWHQueue`继承`CQueue<BYTE>`，其析构`ClearAll()`最终删除残留消息结构，但不会递归释放消息中的`pszData`。延迟消息还保存裸`pCharObject`指针，需继续检查对象销毁与队列清空时序。
- 队列执行属于`CPlayerObject::Operate()`，不是`CCharObject::Run()`；`Run()`只处理状态倒计时和属性变化。这个职责区分已由源码直接确认。

### 大文件专项线：DrawWithABlendForIntersectCompData复核

- `WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，复读5769–5971行。函数分别裁剪源、目标矩形并构建`rcSrcIntersect`和`rcDstIntersect`，分别解码到临时缓冲。
- 混合循环行列范围按源交集宽高，目标临时缓冲索引却按目标交集宽度；若两交集尺寸不相同，可能错读/越界。写回BackBuffer仍使用源坐标`nSrcX/nSrcY`及源交集，而不是目标坐标，源/目标偏移不同的调用可能写错位置。
- Lock HRESULT未检查；仅凭`ddsd.lpSurface`非空继续。临时缓冲分配未检查返回值。当前未获得有效调用点，故坐标偏移问题仍保留为待调用方验证的高风险，而非宣称已在实际画面复现。


## 2026-12-10 追加核验：对象生命周期与绘制文本路径

### 常规源码线：ObjectEngine.cpp 1–430、1060–1260

固定源SHA `528852b610026b1a718c7427f510c9d2015885a8`。

- `CCharObject`析构函数显式遍历并释放`m_xVisibleObjectList`中的`CVisibleObject`，但析构函数体内没有显式清空`m_ProcessQ`和`m_DelayProcessQ`；队列成员自身析构是否负责释放节点/消息仍需核对队列实现，不能直接认定队列泄漏。
- `AddProcess`先`new _TPROCESSMSG`，之后才判断`!m_fIsGhost`。当对象已是ghost时，分配的消息既不入队也不释放，构成源码可确认的泄漏分支。
- `AddDelayProcess`没有ghost过滤，仍然创建并加入延迟队列；这与普通队列行为不对称，需核对幽灵状态下调用者是否仍会提交延迟消息。
- `AddRefMsg`把消息广播给周围玩家对象的普通队列，并维护500ms复用的`m_xCacheObjectList`裸指针缓存。缓存复用时直接解引用缓存对象指针检查幽灵状态、地图与距离；本段未显示引用计数或同步锁。若对象销毁与缓存复用可并发，存在悬空指针风险，但需结合服务器线程模型确认可达性。
- `CCharObject`析构函数显式释放可见对象列表；消息队列成员的最终清理仍不能仅凭析构函数体断言，`CWHQueue`实现文件在当前仓库路径尝试中未成功定位。

### 大文件专项线：WHDXGraphic.cpp 900–1350

固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。

- `GetStrLength`使用固定1024字节栈缓冲区并调用无界`vsprintf`，长格式化文本可覆盖栈内存；调用`GetDC`后没有检查HRESULT或`hDC`是否有效。
- `PutsHan`两个重载同样不检查`GetDC`结果便调用GDI函数；调用者若传入临时字体，函数会在绘制后删除该字体，调用约定需要明确其所有权。
- `CreateGameFont`仅在BackBuffer存在时给局部变量`nYsize`赋值，随后无条件传入`CreateFont`；若BackBuffer为空，`nYsize`未初始化。其`GetDC`也未检查失败。
- `StringPlus`对结果缓冲区执行连续`strcpy`，没有容量参数或边界检查，且依赖调用者预先提供空终止缓冲区和以空字符串结尾的可变参数序列。
- `StringDivide`按旧版有符号char的负值识别双字节字符，并逐字符前缀反复调用`GetStrLength`；在长文本下会重复扫描和GDI度量，存在明显的高阶重复开销。Android实现应先按编码解码，再按字素/字形宽度做一次或缓存式布局。

以上仍是静态源码风险；尚未做原版运行环境复现或真实资源样本验证。


## 2026-12-10 追加核验：调度线程与对象退出路径

### 常规源码线

- `ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：工作线程遍历用户列表，只对`USERMODE_PLAYGAME`用户调用`CUserInfo::Operate()`，循环末尾`SleepEx(1, TRUE)`。
- `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：`CUserInfo::Operate()`按`m_dwSearchTick`决定是否刷新玩家视野/昼夜状态，然后调用`m_pxPlayerObject->Operate()`。这说明玩家消息消费是用户工作线程驱动的尽力循环，不是固定帧率定时器；实际节奏还受线程调度和单轮用户数影响。
- `CUserInfo::CloseUserHuman()`（约893–1020行）保存位置/方向/地图/等级经验，清理可见对象列表，从地图移除玩家并设置`m_fIsAlive=FALSE`，释放用户物品/魔法记录并关闭账号。本段未看到对`m_pxPlayerObject`执行delete，也未见显式清空它的两条消息队列；玩家对象最终释放位置仍待定位。
- `ProcessMonster.cpp` SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`：怪物由独立`ProcessMonster()`循环驱动；非鬼魂怪物按`m_dwRunNextTick`节流，按搜索计时刷新视野，再调用`Operate()`；鬼魂超过3分钟后先`delete pMonsterObject`再从刷怪列表移除。`CMonsterObject::Operate()`自身也先处理延迟队列、再普通队列、最后`Run()`。怪物销毁前的队列清理由对象成员析构负责，但消息内的外部裸对象指针是否悬空尚未证明。
- 目前可区分玩家和怪物的调度模型：玩家以用户会话工作线程逐用户调用；怪物以独立AI线程按怪物自身节奏调用。不能把二者简化成同一固定tick。

### 大文件专项线：WHDXGraphic.cpp 1349–1660附近

- 固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。`GetRGBMaskInfoIN16Bits()`调用`GetPixelFormat()`后未检查HRESULT；对RGB通道mask寻找最低置位时没有处理mask为0的情况，若驱动返回缺失通道mask（例如非RGB或异常格式），`while (!(dwMask & 1))`可持续右移并越界/形成未定义行为。调用方是否保证有效16位RGB格式仍待核验。
- `DrawWithImage()`与`DrawWithImagePerLineClipRgn()`调用BackBuffer `Lock()`后只检查`lpSurface`，不检查HRESULT；空指针失败路径直接返回而未见Unlock。`DrawWithImage()`还按16位像素、0透明规则逐像素写回，行跨度使用`lPitch >> 1`；`DrawWithImagePerLineClipRgn()`则直接逐行memcpy，不做透明色过滤，两者语义不可混用。
- `DrawWithGDI()`相对规范地检查GetDC HRESULT并在结束时ReleaseDC，可作为同文件资源锁错误处理的对照样本。


## 2026-12-10 追加核验：怪物消息队列与容器实现

### 常规源码线：ObjectMonster.cpp / CWHQueue / CList

固定源码版本 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

- `ObjectMonster.cpp`（SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`）中，`CMonsterObject::Operate()`独立消费怪物自己的延迟队列和普通队列；延迟消息按`RM_DOOPENHEALTH/RM_STRUCK/RM_MAGSTRUCK`等分派，普通消息处理受击和魔法受击后调用`Run()`。蜂后`CBeeQueen::Operate()`另行处理`RM_ZEN_BEE`召唤子蜂消息。
- 找到真正的`CWHQueue`定义：`LegendOfMir2_Server/Def/Queue.h`，SHA `bfaeba74c3e6903312b8b3730527319302050da3`。它继承`CQueue<BYTE>`与`CIntLock`。`PushQ()`和`PopQ()`各自对单次入队/出队加锁；但`GetCount()`来自`CList`，不加锁，因此队列计数快照不是原子操作。并发Push/Pop时，消费者按快照循环而未必拿到同样数量的非空消息，尤其怪物普通队列分支没有对Pop结果做空指针保护，需在实际线程调度模型下进一步评估。
- `CWHQueue::~CWHQueue()`调用`ClearAll()`；`CList::ClearAll()`默认`bClearData=true`，通过`CListNode::Clear(false)`执行`delete m_pData`。因此队列析构确实会删除残留的`_TPROCESSMSG`结构，修正此前“队列成员析构行为尚待核对”的状态；但不会递归释放`_TPROCESSMSG::pszData`，故非空字符串仍会泄漏。
- `CMonsterObject::Operate()`到期延迟消息分支也只删除消息结构，没有释放`pszData`。目前已核验的怪物延迟消息生产点（蜂后召唤、蜘蛛和飞斧受击）均传`NULL`，因此不将其描述为当前确定发生的运行时泄漏。

### 大文件专项线：WHDXGraphic.cpp

本轮继续对照RLE图像绘制的裁剪与回写逻辑，重点保留以下验证项：源/目标矩形不一致时的缓冲索引、目标坐标回写、Lock HRESULT与Unlock配对、压缩流长度缺失。未取得足够的调用点证据来宣称这些风险已在游戏场景触发；下一轮继续沿实际调用方和缓冲区契约核验。


## 2026-12-10 追加核验：玩家对象池回收与内存绘制接口

### 常规源码线

- `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：`LoadPlayer()`从`g_xPlayerObjectArr.GetFreeKey()`取得静态数组槽，将`m_bEmpty=false`，并把数组元素地址赋给`CUserInfo::m_pxPlayerObject`。玩家对象不是每次登录动态new/delete。
- `StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：`GetFreeKey()`只按元素`IsEmpty()`寻找空槽，找到后推进cursor；若无空槽返回-1。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：`CPlayerObject::Constructor()`唯一可见的`m_bEmpty=true`赋值；`IsEmpty()`直接返回此字段。`ProcessLogin::LoadPlayer()`会将其置false。
- `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：`CloseUserHuman()`退出时清理可见对象、地图引用、角色数据并标记`m_fIsAlive=false`，但没有delete静态数组对象，也未看到将玩家槽`m_bEmpty`恢复true。当前已检查的Player/UserInfo/ProcessLogin/GateInfo路径中未找到回收赋值。初步判断玩家槽可能只分配不回收，重复登录可能耗尽对象池；仍需全GameSvr范围搜索确认不存在其他赋值位置后，才升级为确定缺陷。
- 需区分`CUserInfo::m_bEmpty`与`CPlayerObject::m_bEmpty`：GateInfo可复位用户会话槽，但这不等于释放玩家对象数组槽。

### 大文件专项线：WHDXGraphic.cpp 1724–1984

- `DrawWithImageForCompMemToMem()`只检查调用者传入的`pwDst`，未见对`pwSrc`、源压缩流长度、目标缓冲区容量的校验；RLE解码过程会按流内长度持续读源数据，安全性依赖调用者保证数据和尺寸有效。
- 该函数本体没有调用BackBuffer `Lock()`，操作目标是传入的内存指针`pwDst`；但函数结尾无条件调用`m_pddsBackBuffer->Unlock(NULL)`。这是资源锁配对明显不一致：本函数未获取该锁却尝试释放BackBuffer锁，可能干扰调用者持有的锁或返回错误。尚未通过运行时复现。
- 源码检查确认只有该函数末尾一次`Unlock`，无对应`Lock`；该发现不是对前述`DrawWithImage()`锁缺陷的重复描述，而是独立的内存到内存绘制函数错误。


## 2026-12-10 追加核验：CWHList所有权与阴影裁剪

### 常规源码线：Def/List.h

- 固定源码版本 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`。
- `CWHList<T>::Clear()`循环调用`RemoveNode()`；`RemoveNode()`只`GlobalFree`链表节点，不删除节点中的`lpData`。因此它是非拥有型容器，调用方必须负责对象释放；这也解释了为何`CCharObject`析构需要逐个删除`CVisibleObject`再移除节点。
- `RemoveNodeByData()`的局部变量`next`未初始化；若遍历完整个链表仍未找到目标，函数仍返回`next`，形成确定的未命中路径未定义行为。`AddNewNode()`对`GlobalAlloc(GPTR,...)`未做空指针检查，随后直接写入`lpCD->lpData`。
- 当前仓库代码搜索未找到`RemoveNodeByData()`的调用点，因此这是已证实的通用容器缺陷，运行时可达性仍未证实。

### 大文件专项线：WHDXGraphic.cpp 3260–3650

固定文件SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。

- 在第二个`DrawWithShadowABlend(nX,nY,nXSize,nYSize,nPX,nPY,...)`重载中，RLE非透明段若跨越屏幕左边界、右边界，或完全落在左右边界之外，相关分支均为空；与第一个重载逐像素裁剪后绘制的行为不同。结果是靠屏幕水平边缘的部分阴影段被整段丢弃，而不是正确裁剪绘制。这是可由几何条件直接推导的画面缺失问题，尚未取得运行截图证明具体场景。
- 此重载仍调用BackBuffer `Lock()`后只检查`lpSurface`，不检查HRESULT；若Lock失败且表面指针为空，直接return，未见Unlock。其他相邻绘图函数也存在同类模式。
- `DrawWithShadowABlend`第二重载按每隔一行投影阴影，并以`nShadowCenterX + nLastWidth + (-nRealCenterY/2 - nYCnt/2)`计算目标X；Android重写需先明确原始阴影坐标变换，再实现统一矩形裁剪，不能照搬这些空分支。


## 2026-12-10 追加核验：玩家池容量与RLE绘制后续分支

### 常规源码线：玩家池问题升级为强证据

- 对固定提交`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`的`LegendOfMir2_Server/GameSvr/`目录46个`.cpp/.h`文件逐个抓取并检索`m_bEmpty`赋值：`CPlayerObject::m_bEmpty=true`只在`ObjectPlayer.cpp`构造函数；`false`只在`ProcessLogin.cpp`的两条`LoadPlayer()`路径。其他命中的`m_bEmpty`属于`CUserInfo`会话槽，不是玩家对象池槽。
- `Global.cpp` SHA待记录（已读内容）：`g_xPlayerObjectArr(10000)`，玩家对象池固定10000槽。`StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：`GetFreeKey()`遍历找`IsEmpty()`，没有空槽返回-1。
- `LoadPlayer()`在`GetFreeKey()<0`时返回FALSE；`ProcessLogin()`仅在成功时删除ReadyUserInfo节点，失败时不删除，外层线程循环末尾`SleepEx(1)`后继续重试。若不存在其他目录的回收入口，玩家槽会在累计10000次未回收的占用后耗尽，并导致后续角色无法进入游戏且持续重试。当前GameSvr目录证据足以判定高优先级疑似池回收缺陷，最终还要检查Server其他目录是否直接改写该字段。

### 大文件专项线：WHDXGraphic.cpp 1985–2700

- 复读`DrawWithImageForComp(…,RECT rcSrc,…)`及后续重载。DirectDraw `Lock()`调用后未检查HRESULT，仅检查`ddsd.lpSurface`；若空指针则直接return FALSE，没有Unlock，属于锁失败清理缺口。
- `DrawWithImageForCompClipRgnBase()`也采用相同的Lock/指针检查结构；需要继续追后续重载确认是否复用同样缺陷。
- 前一段`DrawWithImageForCompMemToMem()`没有Lock却在函数末尾Unlock，仍是独立的锁配对错误。当前都属于静态源码证据，未运行时复现。
- 继续检查RLE行首长度、`0xC0`透明跳过、`0xC1`原色复制、`0xC2/0xC3`着色段的裁剪分支，重点关注源矩形偏移和屏幕目标偏移是否一致，暂不根据未核实调用约定定性坐标缺陷。


## 2026-12-10 追加核验：颜色裁剪的WORD计数和通道位移错误

### 大文件专项线：WHDXGraphic.cpp 3970–4660

固定源码版本 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，文件SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。

- `DrawWithImageForCompClipRgnColor(..., WORD wColor, ...)`及带`wChooseColor1/wChooseColor2`的同名重载，右边界裁剪循环将`sizeof(WORD) * pixelCount`直接作为`WORD*`数组索引循环上限；相同函数的左边界和整段分支则按WORD像素数量（或除以2）循环。由于`pwSrc`/`pwdDst`均为`WORD*`，右边界路径循环次数翻倍，可能读取当前RLE段以外的数据并写过裁剪右边界。这里是源码中可直接确认的单位错误；具体是否造成可见破坏取决于右侧后续缓冲内容和调用参数。
- `DrawWithImageForCompClipRgnColor(..., bFocused, bBlend)`右边界分支的像素打包将蓝通道左移`bRShift`、红通道左移`bBShift`，与其左边界/整段分支以及正常RGB565通道顺序相反。右边界绘制会发生红蓝通道交换/颜色失真。
- 这些问题集中在“右边界裁剪”路径，普通路径可能正常，因此单纯在屏幕中央验证不能覆盖。Android端应建立四类几何测试：完整落入、左边界相交、右边界相交、完全在边界外，并对RGB565逐像素比对。
- 本轮读取到`DrawWithImageForCompClipRgnGray`相邻实现，但还需逐个重载检查右边界循环表达式，暂不将上述计数错误扩大到所有灰度重载。


## 2026-12-10 追加核验：玩家目标许可与混合函数坐标复算

### 常规源码线：ObjectPlayer.cpp 2250–3211

固定源码SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。

- `CPlayerObject::Operate()`普通队列分支在每条消息处理后统一`delete[] pszData`再删除消息结构；延迟队列到期分支只删除消息结构、不释放`pszData`。但本轮对照当前已观察的`AddDelayProcess`调用点，传入的字符串参数均为`NULL`，所以这是接口层清理不对称，不宣称当前调用已泄漏。
- `IsProperTarget()`的`HAM_GROUP`、`HAM_GUILD`、`HAM_PKATTACK`三个分支仅保留注释代码，当前实际执行均落到默认`FALSE`。已确认`_SKILL_KILLUNDEAD`分支会调用它作目标许可判断，因此这三种模式下该技能无法通过该许可检查。尚未确认其他调用点及这些模式的实际启用配置，不将结论扩大到全部攻击行为。

### 大文件专项线：WHDXGraphic.cpp 5101–6295

固定源码SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。

- 继续检查`DrawWithImageForCompToMem`、`DrawWithImageForCompColorToMem`：接口不接收源缓冲区长度或目标缓冲区容量，函数只检查`pwDst`，未检查`pwSrc`；RLE行长/命令/像素run均直接解引用。Android实现必须把源字节长度、目标像素容量作为显式参数并在每次读取/写入前校验。
- `DrawWithABlendForIntersectCompData`的源/目标裁剪交集是通过屏幕偏移互相平移求得；按该几何关系，两个交集的宽高应一致。最终以源交集对应的屏幕坐标回写，符合“源图层覆盖目标图层重叠区”的函数注释语义。此前将其直接判为尺寸错位/目标坐标写错的判断证据不足，已撤销为待调用点验证项。仍需关注临时数组分配失败未检查、Lock HRESULT未检查以及异常路径资源清理。
- `Present()`遇`DDERR_SURFACELOST`后调用两个Surface的`Restore()`，但未检查恢复结果；随后继续下一轮Blt。若恢复持续失败，循环行为和错误反馈需进一步验证。


## 普通 D3DTextr 纹理管理专项（2026-12-10）

- 文件：LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.cpp
- SHA：cbbc634cbe55f6482e8b89a308a0589c7956bb08
- 行数：1,031；本轮分段覆盖1–520及521–1,031，完成全文件阅读。
- 配套头文件：LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.h，SHA：a52dc2007dbf40c6e8d2aae071ad199be16da5cb，63行完整阅读。

### 容器与恢复机制

1. 普通纹理由静态单链表 g_ptcTextureList 管理；容器按名称查找，构造时插入链表头，析构时释放Surface、RGBA CPU数据和HBITMAP，并从链表摘除。
2. D3DTextr_InvalidateAllTextures 只逐个释放Surface，不删除容器及其CPU侧来源；D3DTextr_RestoreAllTextures 遍历容器并逐个调用Restore，设计上可在设备重建后重新创建Surface。
3. 错误处理缺陷：RestoreAllTextures不检查单项Restore返回值，最后无条件返回S_OK。因而设备重建后部分纹理可能Surface仍为NULL，但上层看见整体成功。
4. TextureContainer::Restore在重建开始先释放旧Surface；GetCaps失败、找不到可用纹理格式或CreateSurface失败都会返回错误。GetRenderTarget、GetDDInterface调用结果未检查，返回指针未初始化后仍可能解引用。
5. BMP容器保留HBITMAP，TGA容器保留 m_pRGBAData，设备Surface可由CPU侧数据重建；EmptyTexture没有CPU像素来源，Restore只创建空纹理Surface，是否随后填充由调用方负责。

### TGA解码与重建风险

1. TGA头部fread未检查返回数量；像素getc未检查EOF；只筛选ColormapType和ImageType，未严格验证PixelDepth、尺寸和数据长度。
2. RLE packet的PixelCount直接循环写入当前行，未限制为该行剩余像素数，损坏数据可能跨行或越过分配缓冲区。
3. 宽高乘积用于DWORD数组分配，未做乘法溢出和合理上限检查。
4. CopyRGBADataToSurface源缓冲按原图宽度紧密排列，但读取下标使用 y*ddsd.dwWidth+x。当设备要求POW2宽度补齐或设备最大纹理宽度截断，ddsd.dwWidth不等于m_dwWidth，源数据行寻址会错位；宽度补齐时还可能越过源行/缓冲区。应使用原始源stride并明确目标裁剪/填充规则。
5. 上述均为静态代码路径结论，尚无旧DirectX设备实测，不宣称已复现。

### 与WIL纹理链路的区别

普通D3DTextr容器在Invalidate后仍留在全局链表，RestoreAllTextures能够重新遍历容器；此前发现的WIL链路问题则是全局WIL容器被DestroyAll删除、ImageHandler二级TEXTUREFILE列表仍持有旧Surface指针。两者生命周期模型不同，不能混为同一故障。后续需继续检查普通纹理调用方是否缓存Surface裸指针，以及ResetDXG后是否重新查询。


## 普通纹理消费者与WIL裸指针缓存交叉核验（2026-12-10）

### 普通 D3DTextr 消费者：按名称查表

- Particle.cpp（SHA 304f17bb8fa30daeffa458fea38df812e1db92d8，1,912行）：雪、雨、飞行物、爆炸、尾迹、烟雾、电效等绘制路径在提交DrawPrimitive前通过D3DTextr_GetSurface(纹理名称)取Surface；资源初始化时CreateTextureFromFile并Restore，销毁时Invalidate和Destroy。当前检查到的这些绘制点没有把Surface指针长期缓存到对象成员中。
- Water.cpp（SHA 0b1f7537be55f3ec0135a007e81556b49b7c5821，567行）：初始化阶段创建并恢复水面纹理；绘制时通过D3DTextr_GetSurface(m_szWater[m_bCurrTexIdx])重新取Surface。没有发现长期缓存Surface裸指针。
- 因普通纹理容器在D3DTextr_InvalidateAllTextures后仍留在全局链表，RestoreAllTextures会逐项重建Surface，上述按名称查表消费者在设备恢复后下一次绘制可取得新Surface。该结论限于已检查的Particle.cpp/Water.cpp调用点，不代表全仓所有调用者均已排除裸指针缓存。

### WIL纹理消费者：裸Surface指针被缓存

- Magic.cpp（SHA 24542eb7d73a3494119744ecdaa3cdf9e97c32f5，1,225行）：在创建魔法动画时调用ImageHandler::AddTextr，然后将GetTextrImg返回值写入成员数组m_lpddsMagicTextr；后续绘制直接从数组取指针并SetTexture。Alt+Enter清理WIL全局容器后，该成员数组不会自动更新，存在继续使用已释放Surface指针的明确静态路径。
- Actor.cpp（SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8，6,163行）：普通角色效果绘制阶段按帧调用ImageHandler::GetTextrImg并立即SetTexture。它虽未在Actor成员中缓存Surface，但GetTextrImg会命中仍保留旧节点的ImageHandler二级链表，因此同样可能拿到旧Surface。
- 结合此前已核实的Alt+Enter顺序：先Invalidate WIL容器、再DestroyAllTextures，随后ResetDXG；不清理ImageHandler的TEXTUREFILE列表。新纹理若追加到链表尾部，GetTextrImg从头查找会优先命中旧同索引节点。故魔法成员缓存和Actor查表两条路径都存在旧Surface失效风险。
- 运行时故障类型尚未实测；可能表现取决于DirectX驱动和COM对象释放/引用计数行为，不在此断言必然崩溃。

### 本轮边界

本轮没有改动逐文件审计JSON，因为没有新增常规源码完整阅读项；495项中剩余70项经扩展名分类均为资源、工程元数据、日志或构建产物。统计仍为425/495完整阅读、358/495理解完成。


## CMagic 活动对象的Surface裸指针生命周期（2026-12-10）

### 证据文件

- Magic.cpp：SHA 24542eb7d73a3494119744ecdaa3cdf9e97c32f5，1,225行。
- Magic.h：SHA 2397e47b62dd15371159d37c04aabe615acae598。
- GameProc.cpp：SHA 08160d7c150f58b2a0b597f02b4b21c5fb6c43e7，4,208行。

### 指针保存与使用

1. Magic.h将`LPDIRECTDRAWSURFACE7 m_lpddsMagicTextr[60]`定义为CMagic对象的公开成员数组。
2. CMagic构造函数将数组清零；CreateMagic按动画帧范围调用ImageHandler::AddTextr，然后把GetTextrImg返回的Surface指针写入数组下标`nCnt-m_dwFstFrame`。
3. DrawMagic后续直接从`m_lpddsMagicTextr[m_dwCurrFrame-m_dwFstFrame]`取指针并SetTexture，不通过ImageHandler或WIL容器重新查询。
4. CMagic::~CMagic为空；CMagic::DestoryMagic也为空，没有在对象生命周期结束前主动释放/刷新该数组（Surface本身由纹理容器管理，重点是成员指针未置空/重取）。
5. GameProc.cpp更新循环在魔法结束时从m_xMagicList摘除节点并delete对象；但Alt+Enter重置图形设备不是通过删除全部活动魔法对象来实现。

### 与Alt+Enter路径组合后的结论

Alt+Enter调用D3DWILTextr_InvalidateAllTextures并随后D3DWILTextr_DestroyAllTextures，但不遍历活动CMagic对象刷新m_lpddsMagicTextr。故只要切换时存在仍活动的魔法对象，其数组就可能保留已经由WIL容器释放的Surface指针；后续DrawMagic直接SetTexture可能向设备提交失效对象。具体是否表现为黑图、HRESULT失败、驱动异常或崩溃取决于DirectX/COM运行时，尚未实测。

### 修复设计方向（尚未修改原始源码）

- 不应在设备Reset期间保留裸Surface缓存。可选方案是CMagic只缓存文件类型/图像索引/帧号，绘制时通过ImageHandler取得当前Surface；或提供统一OnDeviceLost/OnDeviceReset钩子，遍历活动魔法对象清空并重新填充数组。
- 仅把数组置NULL还不够：必须在恢复后重建每帧纹理引用，并处理AddTextr重复添加及ImageHandler旧TEXTUREFILE节点优先命中的问题。
- 更根本的方案是修复WIL容器与ImageHandler二级列表的一致性：销毁纹理容器前同步使二级缓存失效，恢复时按资源键重建，而不是在旧节点后追加新节点。
- 上述是复刻/修复设计建议，尚未在mir2-debug提交代码实现。


## Alt+Enter与游戏进程清理边界的再次核验（2026-12-10）

### 精确区分两个生命周期入口

- `CGameProcess::DeleteProc`（GameProc.cpp 126–190行）在游戏进程销毁/切换流程中调用：先清理WIL纹理容器，再调用`m_xImage.DeleteAllImage()`，并清空`m_xMagicList`、`m_xGroundMagicList`等对象链表。因此完整DeleteProc会销毁活动魔法对象。
- `CWHDXGraphicWindow::OnSysKeyDown(VK_RETURN)`（WHDXGraphic.cpp 366–397行）不调用DeleteProc，也不清空游戏对象链表；它仅执行普通纹理Invalidate、WIL纹理Invalidate+Destroy、ResetDXG、普通纹理Restore。
- 因此不能把DeleteProc的清理行为套用到Alt+Enter。Alt+Enter期间活动魔法对象仍然存在并继续由GameProc循环更新/绘制。

### 恢复调用差异

- Alt+Enter明确调用`D3DTextr_RestoreAllTextures(m_pd3dDevice)`恢复普通纹理。
- 同一路径没有调用`D3DWILTextr_RestoreAllTextures`或重新遍历ImageHandler资源的逻辑。
- `CImageHandler::GetTextrImg`在TEXTUREFILE列表中命中文件/图像索引后直接返回保存的`lpddsTextr`；`DelAllTextrFileList`需要显式调用，Alt+Enter路径未调用。
- 活动`CMagic`对象的`m_lpddsMagicTextr[60]`成员数组也未在该路径重建。故“WIL容器被删除、ImageHandler缓存和活动对象裸指针未同步刷新”的跨层生命周期缺口有直接调用路径证据。

### 运行时边界

上述是静态代码与调用顺序结论。尚未在Windows DirectX 7运行环境验证COM释放后SetTexture的实际结果；不将潜在悬空指针直接等同于必然崩溃。


## Alt+Enter上层处理函数的二级缓存清理与消费者差异（2026-12-10）

### 对此前结论的修正

此前只检查了`CWHDXGraphicWindow::OnSysKeyDown`，据此写成Alt+Enter流程不清理ImageHandler二级列表。继续追踪`CGameProcess::OnSysKeyDown`（GameProc.cpp 1797–1820行）后发现：图形窗口重建返回上层后，游戏进程会重建10帧物品闪光纹理并更新`m_lpddsShineTextr[10]`，随后调用`m_xImage.DelAllTextrFileList()`。因此应准确表述为：图形窗口子流程不清理；上层游戏流程在设备重建后清空二级列表。

### 三类消费者的差异

1. **物品闪光：有重建流程。** GameProc.h定义`m_lpddsShineTextr[10]`，GameProc.cpp绘制时使用该成员数组。Alt+Enter上层处理函数重新CreateEmptyTexture/RestoreEx并覆盖数组各帧指针，再清空ImageHandler二级列表。该资源有专门的设备恢复路径。
2. **Actor常规角色效果：可能丢失缓存条目。** Actor.cpp 1533–1568行的效果初始化按帧调用AddTextr；1620–1644行绘制阶段只调用GetTextrImg并SetTexture，不重新AddTextr。Alt+Enter上层处理函数清空二级列表后，若活动效果对象仍存活且没有重新执行初始化，GetTextrImg将找不到节点并返回NULL。静态代码支持“恢复后效果纹理缺失”风险；并非旧TEXTUREFILE节点继续命中。
3. **角色护盾：按需重建列表项。** Actor.cpp 2840–2855行的ShowShield每次绘制当前帧前调用AddTextr，再GetTextrImg。因此二级列表被清空后，该路径可按当前帧重新创建缓存节点。
4. **CMagic魔法对象：仍保留对象级裸指针。** Magic.cpp在CreateMagic中保存Surface到`m_lpddsMagicTextr[60]`，DrawMagic直接使用。上层清空ImageHandler二级列表不会改写CMagic对象数组；也没有发现Alt+Enter遍历活动魔法对象重建数组的代码。其旧指针风险仍成立。

### 修正后的总判断

Alt+Enter的恢复行为不是“所有WIL缓存都不清理”，也不是“所有WIL资源都恢复”。它按消费者路径分别处理：闪光纹理重建、Actor常规效果二级列表被清空但未见重载、护盾按帧懒重建、CMagic对象级Surface数组未刷新。以上静态推导仍需DirectX 7运行时验证，尤其是SetTexture传入已释放COM接口指针时的实际表现。


## 2026-12-10 补充：Alt+Enter 后活动魔法对象的纹理指针生命周期复核

本轮重新从固定源码提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 拉取并核对 `GameProc.cpp`、`Magic.cpp`、`Magic.h`：

- `CMagic::CreateMagic`（Magic.cpp 约260–300行）逐帧调用 `m_xImage.AddTextr` 和 `GetTextrImg`，将返回的 `LPDIRECTDRAWSURFACE7` 写入对象成员数组 `m_lpddsMagicTextr[60]`；`Magic.h`确认该数组属于每个魔法对象。
- `CMagic::DrawMagic`（约449–520行）按当前帧直接从成员数组取Surface并调用设备 `SetTexture`，绘制时不重新通过ImageHandler查询。
- `CMagic::~CMagic` 与 `CMagic::DestoryMagic` 当前均为空函数；魔法对象结束时由 `GameProc.cpp` 更新循环从链表删除并delete对象。对象正常结束会释放对象本身，但析构函数没有显式刷新/释放数组元素。
- `CGameProcess::OnSysKeyDown(VK_RETURN)`（GameProc.cpp约1797–1829行）先调用窗口层切换设备，随后重建10张闪光纹理并覆盖 `m_lpddsShineTextr`，再调用 `m_xImage.DelAllTextrFileList()`。这证明二级TEXTUREFILE列表确实在完整按键处理路径中清空；此前“整个Alt+Enter流程不清理二级列表”的表述已修正。
- 但该清理不会改写每个活动 `CMagic` 对象自己的 `m_lpddsMagicTextr[60]`。因此活动魔法对象在设备切换后仍可能持有旧Surface地址；魔法帧绘制路径随后仍会直接使用它。静态代码证据成立，驱动层实际后果尚未复现。
- 魔法图像CPU数据另由 `m_pxMagicImg` 指向 `m_xImage.m_xImageList` 中的WIL对象；设备切换后它是否仍可用与Surface指针是否失效是两个独立问题，后续需继续核对NewSetIndex/资源生命周期。
- 闪光纹理与魔法纹理不可混为一谈：闪光纹理有专门的10帧重建和成员数组覆盖；普通活动魔法对象目前未见等价的数组刷新入口。

**建议的Android架构映射**：不要在游戏对象中长期保存GPU纹理句柄。对象保存稳定的资源键（文件类型、文件索引、帧索引），渲染时通过可恢复的纹理资源管理器取得当前设备代次的GPU资源；设备丢失/重建时只重建GPU缓存，不改变魔法逻辑对象和动画状态。该建议是由源码生命周期推导的移植设计，不代表原版已经采用此机制。


## 2026-12-10 补充专项：主角移动预测、服务端权威判定与动作帧

固定源码基准：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 客户端输入与预测
- `Actor.cpp`：`CMyHero::OnLButtonDown`（5614–5810）把鼠标屏幕坐标映射到瓦片坐标，计算八方向，检查界面命中、动作锁/输入锁、待处理Actor包和本地地图可移动性，再调用`SetMotionState`。
- `CMyHero::SetMotionState`（4471起）在Walk/Run分支保存旧瓦片坐标和方向，向Socket发送`CM_WALK/CM_RUN`，设置动作/输入锁，然后立即切换动作帧、速度并滚动地图。此处是客户端预测表现；并非先收到服务器最终坐标再开始动作。
- `CActor::SetMoving`（约709起）依据八方向、动作帧区间、当前帧和移动速度计算像素偏移。
- `CMyHero::UpdateMove`（5085起）按移动节拍推进动作帧，在接近末帧时`SetMoved`提交逻辑移动格，动作结束时清除像素/瓦片偏移并恢复待机。逻辑格更新与像素插值分离。

### 服务端权威移动
- `ObjectPlayer.cpp`（约2305–2337）在`Operate`中处理`CM_WALK/CM_RUN`，分别调用`WalkTo(dir)`和`RunTo(dir)`，再回复`+GOOD/`或`+FAIL/`。
- `ObjectEngine.cpp`（1643–1775）中`WalkTo`通过`WalkNextPos`算单格目标并进入`WalkXY`；`WalkXY`处理门事件、`CanMove`和`MoveToMovingObject`占位转移，成功后更新权威坐标/方向并排入`RM_WALK`。
- `RunTo`按方向逐格检查路径，普通角色2格、骑马3格；随后`RunXY`一次转移到终点并排入`RM_RUN`。
- 服务端通过`RM_WALK/RM_RUN`向其他可见玩家广播，ObjectPlayer序列化角色外观/状态/方向；移动发起者依靠短文本GOOD/FAIL确认，不依靠自己的广播消息更新。

### 客户端确认与失败回滚
- `GameProc.cpp`（约1741–1760、2779–2815）从全局包队列取出字节流，追加接收缓存；`OnMessageReceive`按`!`拆帧、`#`处理连续帧、`*`确认；`+GOOD`清除主角动作锁，`+FAIL`调用`SetOldPosition`恢复旧坐标/方向并解除输入锁。
- 默认二进制消息解码后进入Socket消息分派，再按对象ID放入主角优先队列或普通Actor队列。普通Actor的动作消息主要由`CActor::UpdatePacketState`在待机时消费；主角优先队列首先处理死亡消息。

### Android移植约束与待验证点
- 触屏摇杆应生成持续方向意图，经节流后转为方向移动请求；不能每帧直接累加地图坐标。
- 将逻辑瓦片位置、移动预测、动作帧/像素偏移、相机偏移分层维护；服务端确认/拒绝应分别提交或回滚逻辑位置。
- 旧客户端短文本确认与二进制默认消息复用TCP字节流，Android需采用有界、增量、可处理粘包/拆包的帧解析器；原版在拼接处存在字符串容量保护不足风险。
- 本专项是源码静态证据，不代表Android摇杆已实现或设备移动已通过验收；超时、断线时的预测回滚和重连语义仍需补查。

 
## 2026-12-10 补充专项：连续移动门控与地图缓存平移

### 原版按住移动
`CMyHero::UpdateMotionState/UpdateMove`并非每帧发送移动包。角色处于WALK/RUN/HORSEWALK/HORSERUN动作时，按移动节拍推进动作帧；临近末帧调用`SetMoved`提交逻辑格坐标。动作完成后，只有`m_bMotionLock`已被服务器GOOD清除，才清除`m_bInputLock`、重置位移/动画并再次检查鼠标按键。按住右键或Ctrl+左键就再次调用`OnRButtonDown`；按住普通左键则再次调用`OnLButtonDown`。所以连续移动由动画完成和服务器确认双门控。

### 跑步与步行决策
- `OnRButtonDown`仅在无动作锁、无输入锁、Actor普通包队列为空时处理。
- 普通角色沿方向连续2格可走时发`CM_RUN`；骑马连续3格可走时发骑马跑步；不足时退化为1格步行。
- `m_bCanRun`限制跑步启动，失败或条件不足会回退步行；跑步能力还受HP、最近受击3秒和施法延迟影响。
- 目标第一格阻挡时，客户端遍历8方向候选格，选择离目标点击位置最近的可走格。

### 客户端地图缓存与服务端动态占位
- 客户端`GetNextTileCanMove`先检查静态瓦片属性，再遍历Actor列表检查活体占位；服务端`CanMove`重新检查地图静态标记及格子对象列表中的活体/非隐藏移动对象。
- `SetMoved`更新角色逻辑瓦片位置；`ScrollMap`更新相机像素偏移；`SetMovedTileBuffer`更新视口瓦片起点并增量移动地图像素缓存；`AdjustMyPostion`则重新定位视口并全量重载地图缓存。

### 代码疑点
- RUN/HORSERUN完成分支使用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二参数重复传X而非Y。后续`CheckMyPostion/AdjustMyPostion`可能修正视口起点，但会使前一步增量缓存平移错误并触发额外全量重绘。静态代码证据可信，画面影响仍待运行验证。
- 服务端`MoveToMovingObject`先RemoveObject旧格再AddNewObject目标格，目标格新增失败时未恢复旧格占位；分配失败或并发变化可能使对象从地图占位表消失。
- Handler_Map中格子列表临界区代码被注释，是否存在真实并发竞态取决于服务器调度方式，待追线程入口。

### Android落地约束
触摸摇杆应产生可持续方向意图，由移动调度器在“动画完成且上次请求已确认”时发送下一请求；服务端仍权威检查动态占位。角色逻辑坐标、动作帧偏移、相机偏移、地图缓存起点分离，移动结束时做一致性检查。本轮仅为静态源码研究，未实现或验证Android摇杆。

 
## 2026-12-10 补充专项：Magic.cpp 全文件效果生命周期与资源绑定

源码：`LegendOfMir2_Client/GameProcess/Magic.cpp`，SHA `24542eb7d73a3494119744ecdaa3cdf9e97c32f5`，全长1225行。已结合Magic.h、SprDfn.cpp/.h、SpriteInfo.cpp/.h、GameProc.cpp、ImageHandler和WIL纹理生命周期交叉核验。

### 继承与职责
- `CMagic`负责技能定义查询、目标解析、发射/目标坐标、帧区间、动画计时、飞行/碰撞、光照和Billboard绘制。
- `CElecMagic`复用基类技能帧和纹理初始化，额外维护电弧终点与到达状态。
- `CMagicStream`在指定延迟后把效果放到目标点/格偏移位置绘制，特殊火焰效果会按方向和格距多次绘制。
- `CRepeatMagic`在固定目标位置循环帧，达到总持续时间后切换LIGHT状态，绘制时逐帧降低颜色。
- GameProc持有魔法对象链表，主循环逐对象Update/Draw；效果结束时摘链并delete对象。魔法对象并不拥有WIL纹理Surface。

### 资源与帧数据
- `CSprite`静态表保存技能效果、飞行魔法、爆炸效果的帧范围、延迟、资源组、光照/颜色/Blend/Opacity参数；查询按ID线性扫描。
- `CSpriteInfo`另存人物3种Race与怪物5种Race的动作帧定义。
- CMagic从定义的`wImgIdx`选择WIL图像对象，逐帧调用ImageHandler AddTextr/GetTextrImg，将返回Surface保存到`m_lpddsMagicTextr[60]`；绘制时按当前帧偏移索引。
- 数组中的Surface指针是借用引用；全局纹理容器才负责Surface释放。CMagic析构/DestroyMagic为空，不应该在每个魔法对象销毁时释放全局纹理。

### 生命周期缺陷与跨模块影响
1. 创建时没有验证`dwEndFrm-dwFstFrm<=60`，超过缓存容量会越界写指针数组；当前硬编码技能定义多数短于60帧，但需把边界作为输入不变量。
2. Alt+Enter设备切换会Invalidate并Destroy全局WIL纹理容器；GameProc只对闪光纹理和ImageHandler二级列表做专项处理，活动CMagic对象的Surface数组未被刷新。对象后续DrawMagic可能访问已释放COM对象指针。Android不应让效果对象保存GPU句柄，应只保存资源ID/帧号和设备代次。
3. `m_pxTarget`与`m_pxOwner`为Actor裸指针；移动魔法每帧会读取目标坐标，目标对象若提前从ActorList删除并释放，存在悬空指针风险。需继续核验删除Actor前是否清除关联魔法。
4. `CMagicStream`和`CRepeatMagic`忽略基类CreateMagic的BOOL返回值；若效果ID查找失败，后续访问`m_pxMap`或目标坐标可空指针崩溃。CElecMagic有检查，是更安全的派生实现样例。
5. CRepeatMagic的DrawLight失败分支在音效播放逻辑注释后仍保留`nMagicSndTbl[m_bMagicNum]`读取；表长31，怪物魔法编号超范围时越界读取。
6. 纹理加载的`wFileType`只在`_IMAGE_MAGIC`或`_IMAGE_MONMAGIC`时赋值，配置表目前使用这两类资源组；应在Android配置加载时做显式枚举校验，而非依赖隐式默认值。
7. SpriteInfo::Init按人物Race数3清零怪物数组，而数组实际5项；SetMonSpriteInfo写入全部5种怪物动作，因此要保证配置初始化在任何Actor查询之前完成。

### Android复刻建议
将技能元数据转为可校验的静态表；创建效果时验证资源组、帧范围、方向、持续时间和纹理数量。效果对象只持有Actor稳定ID/弱引用，不持有原始GPU句柄；纹理管理器负责缓存、设备丢失恢复和资源代次校验。特效更新与绘制分离，生命周期由游戏主循环统一管理。

 
## 2026-12-10 补充专项：Actor删除与CMagic目标引用

交叉源码：`GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`；`Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`；`Magic.cpp` SHA `24542eb7d73a3494119744ecdaa3cdf9e97c32f5`。

- `SM_DISAPPEAR`：清理指定Actor的待处理消息队列，摘除Actor列表节点并delete角色对象。
- `SM_CLEAROBJECT`：循环清理并释放列表内全部远端Actor。
- `CMagic::CreateMagic`：按目标身份ID解析`m_pxTarget`，保存裸指针。
- `CMagic::UpdateMagic`：移动和固定效果均可能直接解引用目标指针，读取逻辑瓦片与屏幕位置。
- 两条Actor释放路径均未遍历`m_xMagicList`解除关联目标；RenderScene后续会更新仍在列表中的魔法。由此构成条件性UAF路径，动态触发时序仍待复现。

排除误判：`m_pxSavedTargetActor`在`CheckMappedData`中会与当前Actor列表逐项比对，目标不存在即清空，然后才调用`AutoTargeting`；`m_pxMouseTargetActor`每帧在CheckMappedData前重置并重新命中检测。当前不能把这两者也一并判为同等的悬空解引用风险。

Android实现必须使用稳定Actor ID/弱句柄，Actor移除时通知魔法系统失效，并为目标消失后的特效指定确定行为；不能在特效对象中长期缓存Actor裸引用。

 
## 2026-12-10 补充专项：SearchViewRange → RM_DISAPPEAR → 本地Actor释放

### 服务端视野同步
`ObjectEngine.cpp::SearchViewRange`维护每个玩家自己的`m_xVisibleObjectList`。每轮先把旧可见记录标记为0，再扫描当前视野格：已有对象标记1，新对象记录标记2。扫描结束后，未重新出现的旧对象会排入`RM_DISAPPEAR`，并从该玩家可见列表移除。该过程不从地图对象格移除目标实体，故该通知表示“离开当前玩家视野”，不是目标在世界中销毁。

### 服务端消息投递
`ProcessUserHuman`循环调用在线玩家的`CUserInfo::Operate`；后者按`m_dwSearchTick`触发`SearchViewRange`，之后立即调用`CPlayerObject::Operate`。玩家Operate将队列中的`RM_DISAPPEAR`序列化为`SM_DISAPPEAR`并发给客户端。切换地图的`RM_CLEAROBJECTS`被序列化为`SM_CLEAROBJECTS`。

### 客户端行为及魔法引用后果
客户端`ProcessDefaultPacket`收到`SM_DISAPPEAR`后从ActorList删除并delete本地Actor。目标重新进入视野时，`ProcessPacket`按同一身份ID创建新CHero/CNPC/CActor实例。活动`CMagic`的`m_pxTarget`仍指向旧对象，未发现解除或重绑路径。因此普通视野出入场即可形成条件性悬空指针风险；实际访问取决于魔法剩余生命周期和消息/渲染帧顺序，尚未动态复现。

### 协议常量核验
客户端`Define.h`使用`SM_CLEAROBJECT=633`，服务端`Def/Protocol.h`使用`SM_CLEAROBJECTS=633`。两边数值相同，属于命名差异而非协议不兼容。

### 实现建议
Android ActorRegistry应以稳定实体ID管理对象实例；视野退出事件使旧实例句柄失效并通知特效系统，重新入场生成新实例后允许魔法按ID重解析。不能让魔法对象直接长期持有Actor内存地址。


## 服务端消失消息、可见对象与地图占位专项（2026-12-10）

### 消失/清场消息的端到端路径

- 固定提交 `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a`：`CCharObject::UpdateVisibleObject`扫描当前视野对象，对已从可见集合消失的对象，调用观察者的 `AddProcess(..., RM_DISAPPEAR, ...)`，然后释放该观察者自己的可见对象记录。
- 固定提交 `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：玩家 `Operate`从延迟消息队列及普通ProcessQ取消息；普通队列的 `RM_DISAPPEAR` 分支构造 `SM_DISAPPEAR` 并调用 `SendSocket`。因此SM_DISAPPEAR是由每个观察者的消息队列逐一发送，不是被删除Actor统一广播。
- 同一文件的 `RM_CLEAROBJECTS` 分支构造 `SM_CLEAROBJECTS`。固定提交 `ObjectEngine.cpp` 中 `SpaceMove` 在清除本角色的可见对象记录后，排入 `RM_CLEAROBJECTS` 和 `RM_CHANGEMAP`；玩家消息处理再分别发送客户端清场和换图消息。
- 这条链解释了客户端为什么可能在同一服务端Actor仍然存在时收到某个观察者专属的消失消息：可见性关系变化本身就会触发该消息。尚需继续区分死亡、隐身、换图、离开视野、断线等具体业务分支的消息顺序，并将它们与客户端活动魔法目标生命周期对齐。

### 地图移动占位失败路径

- 固定提交 `Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`：`MoveToMovingObject`先调用 `RemoveObject(oldX,oldY,...)`，成功后才调用 `AddNewObject(targetX,targetY,...)`。目标格添加失败时直接返回FALSE，没有重新把对象插回旧格。
- `ObjectEngine.cpp`中的 `WalkXY`/`RunXY`只有在该函数返回TRUE时才更新 `m_nCurrX/Y`；因此插入失败时，角色字段仍指向旧坐标，但旧格链表节点已经移除，造成地图占位状态与角色坐标分离。
- `AddNewObject`对目标地图格存在且可行走位标志为真有要求，并动态分配对象节点；`RemoveObject`和 `AddNewObject`中保护地图格链表的临界区代码被注释。异常触发窗口和服务端恢复机制仍需实测/继续核验。

### 服务端调度与并发证据边界

- `ProcessUserHuman.cpp`（SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`）的 `ProcessUserHuman`是常驻循环，遍历用户列表并调用游戏态会话的 `Operate`，随后调用Gate发送队列处理并SleepEx(1)。
- `ProcessMonster.cpp`（SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`）的 `ProcessMonster`是另一常驻循环，按怪物运行节拍调用 `SearchViewRange` 与 `Operate`，同样SleepEx(1)。
- `Handler_Map.cpp`的地图对象格访问函数中，多处EnterCriticalSection/LeaveCriticalSection处于注释状态。若玩家调度与怪物AI调度并发运行，它们可同时遍历/修改相同地图格链表，存在竞态和链表失效风险。
- 目前已证实两个线程入口及无锁地图访问代码，但仍需追踪两个线程的实际启动点和生命周期管理；在该证据补齐前，只将并发问题列为条件性风险，不标记为运行时复现。

### Android移植约束

- 地图格对象占位更新应作为单个原子事务：验证目标格、取得格锁/地图写锁、移除旧占位、插入新占位，任一步失败必须回滚；更新逻辑坐标与地图索引必须在同一提交边界内完成。
- Actor可见性关系应与Actor全局生命周期分离；每个观察者维护自己的可见集合，离开视野/换图产生观察者定向事件，Actor销毁时再对所有引用者做统一失效。
- Android端不要直接照搬旧版裸指针和异步消息中的地址参数；使用稳定Actor ID/代次句柄，并在消息消费时解析存活对象。


## GameSvr启动与IOCP线程边界专项（2026-12-10）

### 服务启动与初始化线程

源码：`MainWndProc.cpp` SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`；`GameSvr.cpp` SHA `ae2e86f52de8aef3b8f902a70bbb868106c86234`。

- UI菜单 `IDM_STARTSERVICE` 将 `g_fTerminated` 设为FALSE，调用 `InitDataInDatabase` 初始化魔法、怪物刷新、怪物种族、物品、商人和地图移动事件配置并取得地图信息指针。
- 随后通过 `_beginthreadex` 启动 `InitializingServer`。该线程读取searchTable.tbl、逐项调用LoadMap、释放传入地图信息数组、初始化管理员命令、读取DB连接配置并调用ConnectToServer。
- `_beginthreadex`返回值保存在局部变量 `hThreadForMsg`，没有检查是否为0，也没有保存为全局句柄供停止路径等待或关闭。
- `IDM_STOPSERVICE`设置 `g_fTerminated=TRUE`，随后立即调用 `UnInitializingServer`释放配置数组；当前代码片段没有等待InitializingServer退出。若停止发生在地图加载/初始化线程仍读取配置期间，可能出现并发释放风险。需要确认UI状态/初始化完成信号是否在其他文件提供同步。

### Gate网络线程与世界逻辑分层

源码：`SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`。

- `AcceptThread`调用WSAAccept接入Gate socket，使用CreateIoCompletionPort将socket关联到全局IOCP，创建GateInfo并启动首次Recv。
- `ServerWorkerThread`阻塞于GetQueuedCompletionStatus，收到完成包后检查协议头并分发GM_OPEN、GM_CLOSE、GM_CHECKCLIENT、GM_DATA。
- 游戏态GM_DATA校验socket后调用 `CUserInfo::ProcessUserMessage`；非游戏态则在用户锁内调用认证处理。
- Gate断开时，worker遍历用户会话，标记空会话、从地图格移除玩家对象、移除用户/Gate节点并释放GateInfo。
- 因此至少存在网络完成处理阶段与玩家世界逻辑处理阶段的职责分离；不能把ProcessUserMessage的执行等同于玩家角色的完整移动/AI更新。

### NPC循环的真实调用关系

源码：`ProcessNPC.cpp` SHA `e24a52ada2fe0b02ff212a46dc7ed2d21708537f`；`ProcessEvents.cpp` SHA `b93f190dab2ad7f4d05df2d3b02f8024a9ddd744`；`ProcessMerchants.cpp` SHA `1a09d7a7f952cd797a7dfc64cb84a3f90596e45a`。

- `ProcessNPC`循环每轮依次执行脚本对象、`ProcessMerchants()`、`ProcessEvents()`，再遍历NPC列表并按各自节拍执行视野搜索。
- `ProcessMerchants`负责首次创建商人对象并持续执行其视野搜索/RunRace；`ProcessEvents`负责事件、关闭事件延迟回收及结界对象清理。
- 这两个函数是ProcessNPC循环内直接调用的处理步骤，不应误标为各自独立线程。

### 尚未闭合的线程创建证据

- `ProcessUserHuman`、`ProcessMonster`、`AcceptThread`、`ServerWorkerThread`的函数体/职责已读，但本轮检查的GameSvr启动路径尚未显示它们的创建调用。
- `GameSvr.cpp`的WinMain主要建立UI窗口并运行消息循环；`MainWndProc.cpp`的服务启动菜单明确启动的是InitializingServer。
- 不能由“函数存在”推断其线程一定启动，也不能由当前搜索范围未命中推断其从未启动。下一步要检查IOCP初始化、服务端socket监听初始化、项目文件入口和其他项目对这些入口的引用，确认真实线程数量、启动先后与退出同步。

### Android架构启示

将网络IO线程、会话认证/命令解析、世界模拟线程、怪物/NPC调度和渲染线程明确分层；网络线程只把验证后的命令投递到世界模拟队列，不直接修改Actor/地图状态。所有Actor、地图格和可见集合更新在明确的模拟线程或受控锁域内完成。


## 2026-12-10追加：GameSvr真实线程创建点与停止路径核验

### 线程启动调用链已闭合

新增核验文件：SockMsg_DBSrv.cpp（SHA 4620b39f686b840d3dc2b2699454b556471de7b6，重点270–350行）、ServerSockHandler.cpp（SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0，285行完整）、GameSvr.dsp（SHA cb3361588bf51159ee47dcdd1f13df39f68119f7）、Global.cpp（SHA 9243d4080a89eda83695944b173e6a761935ee94）和Global.h（SHA c81a2afa5beb627ee6ee1c01a63315ac58206f40）。

OnClientSockMsg的FD_CONNECT成功分支给出了之前缺失的真实启动链：先用_beginthreadex创建ProcessLogin；仅当ProcessLogin创建成功时，依次创建ProcessUserHuman、ProcessMonster和ProcessNPC；随后读取LocalPort并调用InitServerSocket。InitServerSocket在当前非_SOCKET_ASYNC_IO编译路径下调用CreateIOCPWorkerThread(1)，再通过InitThread(AcceptThread)启动监听接入线程。因此玩家、怪物、NPC三个循环由DB服务器连接成功回调启动。

### 线程数量、句柄与失败处理

- CreateIOCPWorkerThread(1)读取系统处理器数量，循环创建CPU核心数×1个ServerWorkerThread。每个线程创建后立即CloseHandle，线程仍继续运行，但主线程不再持有可等待句柄。
- InitThread为AcceptThread创建线程后也立即关闭句柄。
- FD_CONNECT分支连续把后三个线程的返回句柄写入同一个局部变量，不分别检查创建是否成功，也不保留句柄；仅ProcessLogin的创建结果控制是否进入整个启动分支。
- InitServerSocket返回值在调用点没有被检查；即使监听socket/IOCP/AcceptThread初始化失败，后续仍执行启动日志与Ready状态更新。
- CreateIOCPWorkerThread中IOCP句柄判断使用g_hIOCP != INVALID_HANDLE_VALUE，而全局初值为NULL；创建失败判断使用NULL。其句柄状态约定不统一，值得单独核对重复初始化/失败回滚。

### 停止与阻塞线程

- ProcessUserHuman、ProcessMonster、ProcessNPC循环会检查g_fTerminated并退出。
- AcceptThread在WSAAccept返回后才检查终止标志；阻塞中的监听线程不能仅靠标志保证及时退出。
- ServerWorkerThread阻塞于GetQueuedCompletionStatus(..., INFINITE)，同样需要完成包/关闭端口等唤醒机制才能检查终止标志。
- WM_CLOSE路径可见ClearSocket(g_ssock)、WSACleanup和CoUninitialize，但当前核验范围没有看到显式等待线程退出或关闭IOCP句柄/向IOCP投递退出包。需要进一步核对ClearSocket对监听线程的实际唤醒效果及进程退出时的资源清理。
- 因线程句柄被关闭且停止路径未见join/wait，不能保证服务停止时各线程已经完成清理；但是否导致具体UAF/死锁仍需结合停止期间资源访问时序验证，不直接宣称已复现。

### 与地图竞态研究的关系

玩家世界循环和怪物AI循环现在已由同一FD_CONNECT成功分支明确为并行启动，因此两者同时运行的可能性不再只是基于函数名的推测。结合Handler_Map.cpp中地图对象格锁代码被注释的事实，可以将“玩家与怪物线程可能并发访问同一地图格链表”提升为有明确线程启动证据支持的静态并发风险；是否实际发生链表破坏仍需动态压力测试。

### Android移植约束

Android端不应照搬多个线程无锁修改地图格链表。网络收包线程只负责帧解码和命令投递；玩家输入、怪物AI、NPC事件可由单一世界模拟线程按tick调度，或使用严格的地图/Actor锁与事务提交。停止服务/切换场景必须有明确的线程取消、唤醒、join和资源析构顺序。


## 2026-12-10追加：服务停止与程序退出的Socket/IOCP唤醒边界

### 两种停止路径并不等价

核验文件：MainWndProc.cpp（SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042）、ServerSockHandler.cpp（SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0）、SockMsg_GateComm.cpp（SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b）。

菜单IDM_STOPSERVICE路径只设置g_fTerminated并释放服务配置，没有调用ClearSocket(g_ssock)。AcceptThread在WSAAccept返回之后才检查g_fTerminated，所以仅点击停止服务并不能保证阻塞中的AcceptThread退出。相反，WM_CLOSE路径在停止服务之后调用ClearSocket(g_ssock)。ClearSocket把SO_LINGER设置为{on=1, linger=0}，执行closesocket并重置socket；监听socket关闭预计会使WSAAccept返回，随后AcceptThread看到g_fTerminated而退出。该结论是由API调用顺序推导，尚未进行运行时线程跟踪。

### IOCP worker仍缺少可见的退出唤醒

ServerWorkerThread在GetQueuedCompletionStatus上使用INFINITE等待，返回后才检查g_fTerminated。ClearSocket只关闭监听socket；在当前已核验文件中没有找到CloseHandle(g_hIOCP)、PostQueuedCompletionStatus退出包或保存worker线程句柄并等待退出的实现。因此监听Socket关闭不能证明IOCP worker退出。已确认worker句柄创建后立即CloseHandle，进一步削弱了显式join/wait的可能性，但仍应继续核验全仓库退出/全局析构路径。

### AcceptThread停止前检查顺序

AcceptThread每轮先调用WSAAccept，再检查g_fTerminated，然后才分配CGateInfo和把Accept socket关联IOCP。因此WM_CLOSE按先置g_fTerminated、再关闭监听socket的顺序执行时，若关闭导致WSAAccept返回，线程会在处理返回socket前退出。仅执行IDM_STOPSERVICE时，因监听socket未关闭，线程可能一直阻塞。

### 世界循环清理责任

ProcessUserHuman检测终止标志后遍历用户列表，对每个用户调用CloseUserHuman并移除列表节点；ProcessNPC检测标志后直接返回。ProcessMonster退出分支和怪物列表清理责任仍需进一步读取。三个循环线程句柄均未保存，停止路径没有等待其完成清理。停止服务时UnInitializingServer却立即释放多组配置数组，因此仍需按线程具体访问点验证并发释放风险。

### Android架构约束

停止场景必须是显式生命周期协议：停止接收新连接、取消或关闭监听、唤醒阻塞I/O、向工作队列发送退出信号、等待所有线程join，再释放Actor/地图/配置资源。不能把一个共享终止布尔值当作完整的线程退出机制。


## 2026-12-10追加：ProcessMonster停止分支与刷新配置释放竞态

### 已核验的关键源码

- ProcessMonster.cpp，固定提交SHA e2e77e5e43c071bff4c65f2e05b91d63836fff37，完整文件202行。
- MainWndProc.cpp，SHA 15b96bfb9f8f5eee6b8e7a8677d44304b43042，重点1–150行。
- SockMsg_DBSrv.cpp，SHA 4620b39f686b840d3dc2b2699454b556471de7b6，重点280–350行。

### 线程与释放顺序

ProcessMonster在while循环顶部检查g_fTerminated。标志为false时，随后遍历`0..g_nNumOfMonGenInfo`（包含上界），取`&g_pMonGenInfo[i]`，访问每项的`xMonsterObjList`，并对活跃怪物执行SearchViewRange和Operate。标志在这一段运行期间置位不会中断当前循环；线程必须完成整轮遍历才会回到顶部检查。

UI线程执行IDM_STOPSERVICE时，先设置g_fTerminated，再立即调用UnInitializingServer。后者直接delete[] g_pMonGenInfo并置NULL，没有等待ProcessMonster退出，也没有与该线程同步。因此若ProcessMonster已越过本轮终止标志检查，UI线程就可能在它遍历刷新项/怪物列表期间释放底层数组，形成静态可达的use-after-free竞态窗口。此处是源码证明的并发危险，不是已经动态复现的崩溃。

### 怪物对象清理责任

ProcessMonster的终止分支直接return，不遍历刷新配置中的xMonsterObjList，不删除存活怪物，也不从地图格摘除它们。函数中唯一明确的怪物delete路径，是ghost状态持续超过3分钟时删除对象并从当前刷新列表移除；这不是服务停止清理。仍需检查地图销毁/对象引擎全局清理是否负责收尾，因此当前结论限定为“ProcessMonster自身不清理”，不直接推断全局必然泄漏。

### 与其他线程的比较

ProcessUserHuman在终止分支会逐用户调用CloseUserHuman并从用户列表移除；ProcessNPC检测终止标志后直接返回。UnInitializingServer同时释放Magic、MonsterGen、MonsterRace、道具、商人和地图移动事件等数组。NPC线程在每轮调用ProcessMerchants/ProcessEvents，可能引用后几类配置；需要继续追踪这两个函数的读取点与释放顺序。线程句柄均未保留，UI停止路径没有join/wait，因而配置释放竞态不局限于怪物刷新数组。

### Android移植约束

停止世界模拟前必须先禁止新tick，再向世界线程发出停止请求并等待当前tick结束；随后由世界线程或受控清理阶段销毁怪物Actor、从地图格移除占位、清空刷新组引用，最后释放刷新配置。配置数组不能由UI线程在模拟线程可能仍读取时直接释放。


## 2026-12-10追加：NPC线程内商人初始化与事件生命周期

### ProcessMerchants的真实职责和配置依赖

`ProcessMerchants.cpp`完整82行。`ProcessNPC`每轮在脚本列表之后调用它。若`g_fInitMerchant`为FALSE，函数按`g_nNumOfMurchantInfo`遍历`g_pMerchantInfo`，查找对应地图，创建`CMerchantObject`，复制商人外观/坐标/朝向/名称，将对象插入地图格并加入`g_xMerchantObjList`；初始化循环后设置`g_fInitMerchant=TRUE`。不论是否首次初始化，函数随后都会遍历商人对象列表，按节拍执行视野搜索与`RunRace()`。

`Global.cpp`把`g_fInitMerchant`初值设为FALSE。当前检查到的`UnInitializingServer`会delete[] `g_pMerchantInfo`，但不清空`g_xMerchantObjList`也不重置`g_fInitMerchant`。因此停止发生在NPC线程已越过本轮终止检查、商人初始化尚未结束的窗口时，UI线程可能释放商人配置而NPC线程仍读取它。若商人已经初始化，常规循环后半段主要使用商人对象列表而非配置数组；但当前停止路径没有显示对象列表/地图占位清理。

服务重启方面，已确认初值只在全局静态初始化时设FALSE，ProcessMerchants将其设TRUE；尚未完成所有源文件引用穷举，故不能断言仓库不存在其他重置点。应继续核验重启时该标志是否复位、商人对象是否销毁、旧地图是否保留。若无其他复位点，进程内Stop→Start会跳过商人重建并沿用旧对象列表，是高优先级待证风险。

### ProcessEvents和事件对象生命周期

`ProcessEvents.cpp`完整100行。它遍历`g_xEventList`并对活动且到期事件调用Run；事件标记关闭后移到`g_xEventCloseList`，关闭列表对象延迟5分钟回收。随后遍历结界列表，移除失效/死亡/幽灵/脱离结界的怪物引用；结界结束时清空引用列表、调用最多8个关联事件的Close并删除结界对象。

`ObjectEvent.cpp`完整104行。`CEvent::Create`初始化计时、类型、地图、坐标和Active状态；可见事件调用地图`AddNewObject`。`Close`将事件从地图格移除并把`m_pMap`置NULL。`Run`到期时设置关闭标志并调用Close。`CFireBurnEvent::Run`在调用基类Run前使用`m_pMap`查找格内对象，并使用`m_pOwnObject`判断目标关系；其Owner指针生命周期仍需追踪。

ProcessNPC在本轮顶部检查终止标志后才调用ProcessEvents。若标志中途置位，UI释放资源时它仍可能完成本轮事件处理。停止分支直接return，当前检查的UnInitializingServer没有对事件列表、关闭事件列表或结界列表作清理；但这些是动态事件对象/列表，不等于被释放的`g_pMoveMapEventInfo`配置，不能混为同一条UAF结论。

### 工程包含关系

`GameSvr.dsp`明确包含`ProcessEvents.cpp`和`ProcessMerchants.cpp`，确认它们属于实际GameSvr工程编译单元。

### 后续验证

1. 全仓穷举`g_fInitMerchant`赋值，确认Stop→Start是否复位。
2. 查找`g_xMerchantObjList`、`g_xEventList`、`g_xEventCloseList`、`g_xHolySeizeList`的所有清理点及地图对象析构顺序。
3. 追踪`CEvent::m_pOwnObject`在玩家/怪物死亡、退出、地图切换时如何失效。
4. 追踪`g_pMoveMapEventInfo`真正读取点，确认它与地图传送事件实例的构造/运行生命周期。


## 2026-12-10追加：事件对象、可见性消息与Owner生命周期

### 事件创建及引用链

`ObjectEngine.cpp`的`MagMakeFireCross`创建最多5个`CFireBurnEvent`并加入`g_xEventList`；`MagMakeHolyCurtain`创建8个`CHolyCurtainEvent`，也加入事件列表，同时创建`CHolySeizeInfo`并加入`g_xHolySeizeList`。`CEvent::Create`保存地图、坐标、持续时间、事件类型和Owner字段；若可见则把事件对象插入地图格。`CEvent::Close`从地图格移除事件并将`m_pMap`置NULL。

### 延迟回收不是可随意删除的冗余

`ProcessEvents`发现事件关闭后，将事件从`g_xEventList`摘除并加入`g_xEventCloseList`，5分钟后才delete。`ObjectEngine.cpp::UpdateVisibleObject`对观察者维护独立的可见事件记录；事件从视野消失时会把`pEvent`地址放进`RM_HIDEEVENT`消息，再删除观察者自己的可见记录。因此关闭事件延迟回收至少为消息/观察者引用留出缓冲窗口。停止服务若要清空事件列表，必须同时清空所有观察者可见事件记录和待处理消息中的事件引用，不能只delete事件对象。

### Owner裸指针风险边界

`ObjectEvent.h`中`CEvent::m_pOwnObject`类型为`CCharObject*`。`CFireBurnEvent::Create`将施法者赋给该字段；`CFireBurnEvent::Run`后续通过`m_pOwnObject->IsProperTarget(...)`访问它。基类`Close`只处理地图格与`m_pMap`，没有清空Owner指针。现有证据确认裸指针跨事件生命周期保存，但Owner是否一定早于事件销毁、是否在销毁前关闭关联事件，仍需追踪玩家/怪物删除调用链与事件持续时间配置。当前定性为待证生命周期风险，而不是已确认UAF。

### Stop/Start对象状态

`UnInitializingServer`释放配置数组，但当前已读实现没有清理事件列表、延迟关闭事件列表、结界列表、商人对象列表或NPC对象列表；`ProcessNPC`终止分支直接return。启动分支将`g_fTerminated`设FALSE后重新加载配置，但本轮已核验的Start/Stop代码没有重置`g_fInitMerchant`或重建这些动态列表。由于尚未完成全仓引用穷举，Stop→Start状态污染仍标记待证，不提升为确定缺陷。

`g_pMoveMapEventInfo`在`Handler_CommonDB.cpp::InitMoveMapEventInfo`中分配并填充，停止时释放。本轮检查的`ProcessNPC.cpp`、`ProcessEvents.cpp`、`ProcessMerchants.cpp`、`ObjectEngine.cpp`、`Handler_Map.cpp`没有发现它的直接读取。后续需继续搜索结构成员和索引的间接使用，避免以局部未命中推断全仓无消费者。


## 2026-12-10追加：火墙事件Owner与玩家对象池

### 玩家下线并不直接销毁PlayerObject

`CUserInfo::CloseUserHuman`（UserInfo.cpp 910–1000）保存玩家位置与角色数据、清理`m_xVisibleObjectList`、从地图格移除玩家、将`m_fIsAlive`设为FALSE，然后清理用户物品和魔法数据，并将`CUserInfo::m_bEmpty`设TRUE。该函数没有`delete m_pxPlayerObject`，也没有关闭该玩家创建的事件。不能将账号下线直接视为PlayerObject销毁。

`CPlayerObject`和`CUserInfo`分别由`CStaticArray`管理；`StaticArray::GetFreeKey`通过`IsEmpty()`查找空槽，说明对象按固定数组槽管理并可复用。`CPlayerObject::IsEmpty`读取自身`m_bEmpty`，`CUserInfo::IsEmpty`读取自身`m_bEmpty`。但CloseUserHuman只明确把UserInfo槽设空，未在该函数把PlayerObject槽设空；PlayerObject何时标空、重用时是否完整重置Owner相关字段，仍待追踪。

### 火墙事件的Owner身份依赖

`ObjectPlayer.cpp`的`_SKILL_EATTHFIRE`分支调用`MagMakeFireCross`；每个`CFireBurnEvent`保存施法者`CCharObject*`到`m_pOwnObject`，运行时使用Owner的`IsProperTarget`。玩家下线路径没有解除事件Owner引用。若PlayerObject槽在事件结束前被复用，旧事件可能观察到已重置/新角色的对象状态；这属于对象池身份污染风险，是否可触发需补齐PlayerObject槽回收和重新初始化路径。

### 怪物Owner回收边界

`ProcessMonster`只在怪物进入ghost超过3分钟后执行delete并从对应刷新组链表移除；当前删除分支没有显式遍历事件列表解除Owner引用。`CEvent::m_pOwnObject`若仍指向该怪物，火墙事件后续Run存在悬空访问可能；但尚未证明怪物作为火墙Owner的情况下，事件时长能超过该回收窗口，也未追完其他清理路径，因此维持条件性待证风险，不标为动态复现。


## 2026-12-10追加：玩家对象池槽位泄漏——GameSvr全文件静态闭环

### 分配端

`Global.cpp`定义`CStaticArray<CPlayerObject> g_xPlayerObjectArr(10000)`。`ProcessLogin.cpp::LoadPlayer`有两个入口（从已缓存角色数据进入、从DB读取角色进入），两者都调用`GetFreeKey()`，取到索引后将对应PlayerObject槽的`m_bEmpty`设为`false`，设置`m_nArrIndex`和`m_pUserInfo`。`CStaticArray::GetFreeKey`只返回`IsEmpty()`为真的槽位，扫描完毕返回-1。

### 下线端

`CUserInfo::CloseUserHuman`将玩家从地图格移除、设置`m_fIsAlive=FALSE`，清理用户数据，最终将`CUserInfo::m_bEmpty=true`。该函数没有设置`m_pxPlayerObject->m_bEmpty=true`，也没有delete数组内的PlayerObject。

### 全GameSvr扫描结果

对固定提交中GameSvr全部CPP及头文件扫描`m_bEmpty`、`g_xPlayerObjectArr`和`GetFreeKey`引用：PlayerObject的`m_bEmpty=true`只在`CPlayerObject::Constructor`中作为初始值出现；运行期只有ProcessLogin两个LoadPlayer入口设置FALSE；没有找到运行期复位TRUE的代码。`CPlayerObject::IsEmpty()`直接返回`m_bEmpty`，所以槽位不会重新成为GetFreeKey可分配的空槽。

### 结论与影响

这是源码级闭环的对象池槽位泄漏：每个成功分配过的PlayerObject槽在下线后仍保持非空，且数组容量固定10000。累计使用完10000个不同槽位后，`GetFreeKey()`返回-1，`LoadPlayer`返回失败，无法继续载入玩家角色。当前证据足以定性为确定静态缺陷；尚未做运行时10000次登录/下线压力复现，报告中不声称已经动态复现。

### Android复刻约束

玩家对象不应以“用户会话结束”作为静态槽位释放的隐式副作用。建议ActorRegistry以稳定ActorId管理；登出流程必须显式从地图、可见对象、事件Owner引用、会话映射和Registry中解除关系，最后归还对象池槽位。对象池分配失败必须有容量告警和可恢复路径。


## 2026-12-10追加：CStaticArray游标越界与火墙Owner跨会话风险

### CStaticArray::GetFreeKey 游标边界

`LegendOfMir2_Server/Def/StaticArray.h`（SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`）实现中，找到空槽后执行`m_nCursor++`，即使空槽来自第二轮回绕扫描也不把游标重置到合法区间。第二轮循环条件是`nFind < m_nCursor`，不是`nFind < m_nSize`。当游标已达到容量，回绕扫描若找到空槽便将游标增至容量以上；之后若所有合法槽位再次占用，扫描将访问`m_pElements[m_nSize]`及更高索引，形成越界读/虚调用风险。该逻辑在容量满、经历至少一次回绕分配后可达；没有进行运行时压力复现。

此容器用于`g_xUserInfoArr(10000)`和`g_xPlayerObjectArr(10000)`。UserInfo槽会在GateInfo::OpenNewUser中分配、在CloseUserHuman中标空并可再次分配，故UserInfo数组具备触发“满→释放→回绕再分配→再次满”的生命周期。PlayerObject数组另有前述回收缺失，通常会在10000次不同槽分配后直接返回-1，不会通过正常登出释放槽位。

### 火墙Owner与UserInfo槽复用

`CFireBurnEvent::Create`把施法者地址写入`m_pOwnObject`。`CFireBurnEvent::Run`在持续期内每约3秒扫描地图目标，调用`m_pOwnObject->IsProperTarget()`并把Owner指针作为`AddProcess`消息来源。玩家对象`CPlayerObject::IsProperTarget`直接读取`m_pUserInfo->GetAttackMode()`。

玩家下线时，`CUserInfo::CloseUserHuman`将玩家对象从地图移除、设为不活跃并把UserInfo槽标空，但不delete静态数组内的PlayerObject，也没有清空PlayerObject的`m_pUserInfo`。之后`CGateInfo::OpenNewUser`可再次从`g_xUserInfoArr`取到同一槽并写入新会话字段。若旧火墙事件仍然活动，旧Owner PlayerObject会沿原`m_pUserInfo`地址读到复用后的UserInfo对象，产生跨会话身份串扰风险。真实触发还依赖魔法表中火墙持续时间及登出/重连时序；本轮未取得实际数据库配置值，故保留条件性风险，不称为已复现UAF。

### 证据边界修正

本轮未发现怪物调用`MagMakeFireCross`的证据；可见调用来自玩家`_SKILL_EATTHFIRE`技能分支。因此不再把怪物3分钟ghost回收直接等同火墙Owner悬空。玩家对象槽位不释放，Owner对象地址本身保持有效；当前主要风险是其`m_pUserInfo`指向的静态会话槽被重新使用，而非Owner对象被delete。


## 2026-12-10追加：商人和动态事件列表的Stop→Start残留

### 商人对象

`Global.cpp`定义`g_xMerchantObjList`和`g_fInitMerchant=FALSE`。`ProcessMerchants`仅在`!g_fInitMerchant`时遍历`g_pMerchantInfo`创建`CMerchantObject`、加入地图和商人列表，完成后把标志置TRUE。对固定提交GameSvr全部CPP/H扫描后，未发现其他位置把该标志复位FALSE。`UnInitializingServer`只delete[]并清空`g_pMerchantInfo`指针，不清理商人对象列表，也不复位初始化标志。Start再次加载配置后，ProcessMerchants因标志仍TRUE而跳过对象重建；旧列表中的商人对象继续运行。它们保存`m_nIndex`等索引，若新配置内容/数量变化，存在旧对象与新配置状态不匹配的风险。此处没有证明必然越界，只确认生命周期状态残留。

### 活动事件、关闭事件与结界列表

`ProcessEvents`把已关闭事件从`g_xEventList`移入`g_xEventCloseList`，并延迟5分钟delete；结界信息从`g_xHolySeizeList`遍历，满足结束条件时清空怪物引用、关闭最多8个关联事件、delete结界信息并摘链。GameSvr全文件扫描没有发现`UnInitializingServer`或其他Stop路径统一清空`g_xEventList`、`g_xEventCloseList`、`g_xHolySeizeList`的代码。`ProcessNPC`在循环头发现`g_fTerminated`后直接return，因此线程退出后不再执行事件清理。服务重启时新ProcessNPC会接着遍历全局旧列表。

### 线程时序限制

ProcessNPC一轮的调用顺序为脚本、ProcessMerchants、ProcessEvents、NPC对象处理。Stop标志若在一轮执行中途设置，该轮可能继续完成部分处理；若在循环头已观察到标志则直接退出。当前停止代码没有join NPC线程，因而Stop→Start之间存在旧线程退出与新线程启动/共享列表访问的潜在竞态窗口。静态证据支持“无统一清理、旧对象可能跨重启保留”，但没有动态复现，不将竞态描述为已证实崩溃。


## 2026-12-10追加：Gate断线零字节路径绕过正常会话清理

### IOCP断线分支

`SockMsg_GateComm.cpp::ServerWorkerThread`在`GetQueuedCompletionStatus`返回后检查`dwBytesTransferred==0`，将其作为Gate断开处理。分支遍历`g_xUserInfoList`，匹配`m_pGateInfo`，锁住UserInfo后直接设`m_bEmpty=true`；若有PlayerObject则从地图格移除；随后把UserInfo从全局玩家运行列表摘除。最后关闭socket、移除并delete GateInfo。

### 与正常CloseUserHuman的差异

`CUserInfo::CloseUserHuman`会保存角色记录、清除PlayerObject可见对象和地图占位、设置alive状态、删除用户物品/通用物品/魔法记录，并调用CloseAccount。Gate零字节分支没有调用该函数。`ProcessUserHuman`的停止分支只清理仍在`g_xUserInfoList`中的用户；由于断线分支已先摘链，这些会话也不会被停止清理再次处理。

### 已确认结论与限制

可以确认存在Gate TCP断开后绕过正常玩家清理、同时退出运行列表的路径。具体角色数据丢失、账号未关闭、物品/魔法节点残留等影响还需核验其他线程是否通过`g_xLoginOutUserInfo`、DB消息或Gate协议补做清理。协议级`GM_CLOSE`消息会将UserInfo加入`g_xLoginOutUserInfo`并调用`CloseOpenedUser`，但它与零字节断线分支不同；下一步要追踪登录登出队列消费者。

GateInfo对象删除时是否仍有另一个异步WSASend完成包引用其内嵌OVERLAPPED，尚未闭合，不作UAF定论。


## 2026-12-10追加：Gate异常断线与协议级GM_CLOSE清理路径对照

本节对照固定源码提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`：

- `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：IOCP worker第88行调用GetQueuedCompletionStatus，第92行判断零字节完成；第105行将UserInfo的m_bEmpty设为true，第115行从g_xUserInfoList摘链，第124行关闭Gate socket并删除GateInfo。
- `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：第223–289行消费g_xLoginOutUserInfo；USERMODE_LOGOFF分支第239行调用CloseUserHuman并移除队列节点。这证明协议级GM_CLOSE路径有正常下线消费者。
- `ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：第65–77行服务停止时只处理g_xUserInfoList中的用户。零字节断线分支已从该列表摘链，且没有加入g_xLoginOutUserInfo，因此停止兜底也不会处理它。
- `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：CloseUserHuman第910–1025行完成角色记录保存、可见对象与地图清理、用户物品/魔法清理、CloseAccount及UserInfo标空。

### 定性

已确认的是两条不同路径：协议级GM_CLOSE→g_xLoginOutUserInfo→ProcessLogin→CloseUserHuman；Gate TCP零字节断开→直接标空/移出运行列表/删除GateInfo。后者没有接入前一队列，因而绕过正常清理。可能影响包括角色最后位置/经验未按此路径保存、用户物品和魔法节点未清理、账号未执行CloseAccount；这些是被跳过的步骤，不等于每次都已观察到数据损坏。

零字节分支先把UserInfo标空并解锁，之后才从g_xUserInfoList摘链；由于UserInfo数组槽可复用，另一个Gate可能在旧Worker完成摘链前取得同一槽。旧Worker仍继续使用该UserInfo地址，形成需要并发复现的槽位重用窗口。当前未运行压力测试，不报告动态复现。

ProcessUserHuman中遍历g_xGateList却使用g_xUserInfoList.GetNext推进的调用值得检查，但在核实列表节点API前不定为缺陷。GateInfo删除与未完成WSASend完成包的关系仍待进一步证据，不定为UAF。


## 2026-12-10追加：IOCP完成包与GateInfo内嵌OVERLAPPED生命周期

固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 证据链

- `GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`：CGateInfo对象内嵌`OVERLAPPEDEX OverlappedEx[2]`；OVERLAPPEDEX本身包含OVERLAPPED、标志、WSABUF和接收缓冲区。完成包中的OVERLAPPED指针因此落在CGateInfo对象内存中。
- `GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：Recv提交`OverlappedEx[0]`；Send和xSend提交`OverlappedEx[1]`。两种I/O使用不同OVERLAPPED，但共享GateInfo对象生命周期。
- `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：worker先调用GetQueuedCompletionStatus，但不检查BOOL返回值，也不先检查lpOverlapped是否为空或nOvFlag；只要dwBytesTransferred为0便进入断开分支，摘除Gate并delete pGateInfo。
- 在该删除分支中未见CancelIoEx、CancelIo或等待该socket所有已提交I/O完成并排空完成包的逻辑。

### 风险定性

同一Gate可以同时有一个接收操作和一个发送操作在途，分别引用GateInfo内部的两个OVERLAPPED。如果一个完成包使worker删除GateInfo，而另一个已提交I/O之后仍产生完成通知，第二个完成包携带的OVERLAPPED指针将指向已释放对象内部。代码结构提供了明确的候选路径，但尚未动态验证关闭socket后所有挂起操作的完成顺序，因此标记为高优先级UAF候选，不标记为已复现缺陷。

另一个独立问题是GetQueuedCompletionStatus失败返回时，若lpOverlapped非NULL，调用者仍需按失败完成包处理；当前实现忽略BOOL结果，可能将I/O错误混同零字节断开。后续应明确区分端口退出包（lpOverlapped==NULL）、失败I/O完成和正常零字节接收。

### 列表同步补充与更正

`Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`中，CWHList的GetNext只从传入节点读取next指针，节点结构对同一模板实现统一。因此ProcessUserHuman遍历g_xGateList时调用g_xUserInfoList.GetNext，虽然写法反常，但两者共享相同节点布局，不构成确定缺陷；撤销此前的可疑缺陷标记。

CWHList的临界区代码被注释，容器本身没有线程同步。Gate列表和用户列表由多个线程访问时，仍需核实上层是否有一致的锁保护。当前只把它列为并发审计风险，不推断每个调用点必然发生数据竞争。


## 2026-12-10追加：Gate发送完成后的队列续发逻辑核验

- `GateInfo.cpp`（SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`）中，`CGateInfo::Send`先把数据加入`m_xSendBuffQ`；若`m_fDoSending`为TRUE则直接返回，否则最多聚合约4096字节并提交唯一的`OverlappedEx[1]`，随后设置`m_fDoSending=TRUE`。
- `GameSvr.h`（SHA `30cc2a95b456c817df0755420814051208446d5c`）确认GateInfo只有一个发送OVERLAPPED（数组元素1）和一个接收OVERLAPPED（元素0）。因此发送不是多OVERLAPPED并发提交，而是设计为单发送在途、队列缓存后续数据。
- `SockMsg_GateComm.cpp`（SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`）的OVERLAPPED_SEND完成分支中，原本用于将`m_fDoSending=FALSE`并调用`Send(NULL)`继续排空发送队列的代码整段被注释。按当前代码，首次Send将标志设TRUE后，完成分支不会清除此标志，也不会继续提交队列中剩余数据；后续Send调用只会入队后返回。除非另有未查明的xSend外部调用重置状态，否则这表现为发送队列可能停滞，而不只是发送吞吐问题。
- 这也细化GateInfo UAF候选：并发在途操作最多可见为一个Recv和一个Send，不能描述成多个并发Send。Recv零字节断开删除GateInfo时，若一个Send仍在途，仍需验证该Send完成包是否会在对象释放后到达。Send完成续发代码被注释并不自动消除该单个在途Send的生命周期风险。
- 当前仍未做动态复现；下一步需查找所有`m_fDoSending`写入、`xSend()`调用及Gate socket关闭后的完成包时序。常规审计计数不变。


## 2026-12-10更正：CGateInfo::xSend是独立发送入口，发送停滞结论需收窄

对`GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`重新逐行检查后发现，同一文件除`Send()`外还定义了`xSend()`：

- 构造函数第7行将`m_fDoSending=FALSE`。
- `xSend()`第127–169行从发送队列聚合最多约8192字节，使用同一个`OverlappedEx[1]`提交WSASend，但没有设置`m_fDoSending=TRUE`。
- `Send()`第171–219行聚合最多约4096字节，提交WSASend后设置`m_fDoSending=TRUE`。
- 当前可见`SockMsg_GateComm.cpp`的OVERLAPPED_SEND完成回调中，清除`m_fDoSending`并再次调用`Send(NULL)`的代码确实被注释。
- 因此若调用路径使用`Send()`，发送完成后标志可能一直为TRUE，队列后续数据不再由该入口续发；但若实际调用路径使用`xSend()`，其不设置该标志，状态机表现不同。必须找到所有xSend/Send调用点才能给出全局结论。
- GitHub代码搜索接口对本仓库的`xSend`、`m_fDoSending`查询返回空结果，不能据此证明无调用点。当前结论修正为：`Send()`路径存在发送续发状态未恢复问题；是否造成整个Gate发送队列停滞，取决于实际调用入口及混用方式，尚未完全闭环。
- 还需核对`xSend()`对WSASend返回值、队列并发访问和在途发送标志的处理。当前两入口共用同一发送OVERLAPPED，如果两个线程或调用路径在前一个发送尚未完成时分别进入xSend/Send，可能重置/复用同一OVERLAPPED及Buffer；但调用互斥与上层串行化尚未查清，暂列为并发风险候选。

本轮审计统计不变：495条/495唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读；没有新增完整行覆盖量。


## 2026-12-10追加：Gate实际发送调用链与单OVERLAPPED重入风险

固定参考源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 实际调用链核验

- `ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：世界用户线程每轮处理完用户后遍历`g_xGateList`，对每个Gate调用`pGateInfo->xSend()`，随后`SleepEx(1, TRUE)`。因此`xSend()`不是未使用的备用入口，而是当前可见主发送队列的周期性消费者。
- `GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：`xSend()`每次有队列数据便弹出并聚合，写入共享的`OverlappedEx[1].Buffer`，重置同一个`OverlappedEx[1].Overlapped`，然后提交WSASend；它没有检查前一次发送是否完成，也没有设置/检查`m_fDoSending`，且没有检查WSASend返回值。
- `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：OVERLAPPED_SEND完成分支中清除`m_fDoSending`并调用`Send(NULL)`的旧代码仍处于注释状态。由于当前主调用者是xSend，不能再将Send路径的标志卡住描述成已确认的全局队列停滞。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：对象消息构造后将`_TSENDBUFF*`入`m_xSendBuffQ`；直接调用`Send(lpSendBuff)`的语句被注释。这些消息由ProcessUserHuman线程的xSend周期发送。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：另一个直接操作Gate发送Buffer并WSASend的`CPlayerObject::SendSocket`整个函数处于块注释中，不属于当前活动调用路径。

### 新的高优先级并发候选

ProcessUserHuman每轮（末尾SleepEx(1)）都会再次调用xSend；WSASend是异步操作，代码没有保证前一发送完成后才进入下一轮。如果前一个WSASend仍在使用`OverlappedEx[1].Buffer`和`OverlappedEx[1].Overlapped`，下一轮xSend可能覆盖同一Buffer、清零并复用同一个OVERLAPPED，再提交另一个WSASend。这违反异步I/O缓冲区和OVERLAPPED在完成前必须保持稳定且不能复用的生命周期要求，属于明确的源码级重入/复用风险候选。是否在真实运行中稳定触发取决于网络发送完成时延和线程调度；尚未动态复现。

### 队列同步边界

- `Def/Queue.h` SHA `bfaeba74c3e6903312b8b3730527319302050da3`：当前活动的CWHQueue::PushQ/PopQ分别通过继承的CIntLock包裹Enqueue/Dequeue。
- `Def/_OrzEx/syncobj.h` SHA `e251277431d16eb46cd2b564358b3f28acaae03a`与`syncobj.cpp` SHA `d791a9f56470788003789c3561a78299b091ade2`：CIntLock是CCriticalSection别名，Lock/Unlock使用EnterCriticalSection/LeaveCriticalSection。
- 但xSend在调用GetCount后再PopQ，GetCount来自基类且未在CWHQueue中覆盖加锁；这可能造成观察到的计数与后续Pop结果不一致，但当前xSend的while(lpSendBuff)仍以Pop结果终止。队列节点操作自身有锁，发送Buffer/OVERLAPPED没有因此获得保护。

### 修正后的结论

当前主路径是对象线程入队→ProcessUserHuman周期调用xSend→异步WSASend→IOCP worker处理完成。发送队列不是“Send标志永久TRUE导致必然停摆”；更准确、优先级更高的问题是xSend没有单发送在途门闩，周期性重复使用同一个OVERLAPPED和Buffer。下一步应设计最小模型或Windows测试，验证两次WSASend重叠时的行为，并追踪Gate断开时仍在途发送的释放时序。

本轮未增加常规完整阅读/理解文件计数。


## 本轮补充（2026-12-10：Gate 活动发送路径复核与错误处理）

固定参考源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 复核文件与证据
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`，完整读取本次返回的文件内容。
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，完整读取本次返回的文件内容。
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，完整读取本次返回的文件内容。

### 本轮新增核验
1. `CGateInfo::xSend()`先从发送队列取出若干包，复制到同一个 `OverlappedEx[1].Buffer`，然后清零同一个 `OverlappedEx[1].Overlapped`，设置 `nOvFlag=OVERLAPPED_SEND`、WSABUF长度/指针，再调用 `WSASend`。函数没有检查 `WSASend` 的返回值，也没有检查 `WSAGetLastError()`。
2. `ProcessUserHuman()`的主循环每轮遍历Gate并调用 `xSend()`，循环末尾为 `SleepEx(1, TRUE)`。因此活动路径确实会周期性再次进入xSend，而不是依赖Send完成回调触发。
3. `ServerWorkerThread()`处理 `OVERLAPPED_SEND` 完成包时，统计发送字节；原本将 `m_fDoSending=FALSE` 并调用 `Send(NULL)` 的代码处于块注释中。活动xSend既不设置该门闩，也不等待发送完成回调，因此代码层面没有防止同一发送OVERLAPPED/缓冲区被再次提交的串行化机制。
4. Winsock overlapped发送应区分三种结果：立即成功、以 `WSA_IO_PENDING` 表示仍在进行、以及其它立即失败。当前xSend忽略返回值，无法根据结果确认操作是否仍占用缓冲区，也无法对立即失败执行队列恢复/错误处理。若返回pending，后续xSend可能在旧操作完成前覆盖Buffer并重置/复用OVERLAPPED；这是明确的高优先级生命周期风险。若立即成功，操作已同步完成，不能把该分支误说成仍在途。当前未做动态复现。
5. AcceptThread在加入Gate列表后设置发送OVERLAPPED类型并提交首次Recv；GateInfo构造函数也将两个OVERLAPPED清零。发送完成分支只计数，不驱动下一次Send。故活动发送节拍来自ProcessUserHuman循环，而非IOCP完成回调。
6. `CGateInfo::Send()`与xSend是两条不同路径：Send会检查/设置`m_fDoSending`，但其完成回调恢复和续发代码被注释；xSend不使用此标志。应分别审计，不能把Send的门闩状态直接套用到xSend。
7. 断开分支仍在收到 `dwBytesTransferred==0` 时直接关闭socket、从Gate列表移除并delete GateInfo；该分支没有检查当前是否还有另一个发送操作pending，也没有等待Gate所有已提交I/O完成包排空。结合内嵌OVERLAPPED地址属于GateInfo对象，仍构成GateInfo过早释放的高优先级候选风险，具体时序尚未动态验证。
8. 当前可见代码没有为WSASend失败做日志或重试；xSend已经从队列Pop并delete发送包后才提交WSASend，因此立即失败时该批消息不会保留在队列等待重发。这是可由静态代码确认的消息丢失路径（触发条件为WSASend立即失败），尚无运行日志证明实际发生。

### 风险分级与边界
- **高优先级、源码路径成立但待动态复现**：WSASend返回pending时，循环式xSend没有在途门闩，可能重用发送Buffer/OVERLAPPED；Gate断开时可能未等待其他I/O完成即释放GateInfo。
- **静态可确认的错误处理缺口**：xSend不检查WSASend返回值；发送数据在提交前已从队列移除并释放，立即失败时无重试恢复。
- **不作过度结论**：不能说每次xSend都会覆盖尚未完成的发送；必须以WSASend返回pending且下一次xSend先于完成为条件。未运行Windows IOCP压力测试，以上不是动态复现结论。
- 本轮没有新增常规完整阅读/理解文件计数；本轮是已读大文件/跨文件链路的追加分析。


## 本轮补充（2026-12-10：Actor.cpp角色移动帧、逻辑格提交与主角输入锁）

### 阅读范围与固定版本
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，本轮实际读取行段：1–2520、3600–5600；中间2521–3599尚未覆盖，文件总长6163行，不能标记为全文件读完。
- `LegendOfMir2_Client/GameProcess/Actor.h` SHA `2ba7996fa943e437e0fa07c488bc75744132ba48`，完整读取。确认CActor字段与CMyHero输入锁/地图/移动状态定义。

### 已建立的移动状态链
1. `CActor::OnWalk`从服务器动作包取方向（wSeries低字节）、光照大小（高字节），更新角色外观，再设走路帧、走路速度并调用`SetMoving()`。它不直接把wParam/wTag赋给位置；角色逻辑格位置在动作推进到阈值时由`SetMoved()`提交。
2. `SetMoving()`按八方向和当前帧计算`m_shShiftPixelX/Y`，将角色显示在逻辑格内的插值偏移上。它用动作帧总数`wFrmCnt=m_dwEndFrame-m_dwFstFrame`做整数除法，将`_CELL_WIDTH/_CELL_HEIGHT`分摊到帧段；Android需要保留帧进度与格内像素偏移的映射，不能只做格坐标瞬移。
3. `SetMoved()`按方向和`m_bMoveSpeed`计算`m_shShiftTileX/Y`，累加到`m_wPosX/Y`，随后清零像素偏移。它是动作中途的逻辑坐标提交点。
4. 基类`UpdateMove()`只处理Walk/Pushback：按移动节拍推进帧；达到`m_dwEndFrame-m_bMoveNextFrmCnt`且尚未移动时调用SetMoved；动作结束清偏移、复位移动标记并切回站立帧。方向8把`m_bMoveNextFrmCnt`设为2，其余方向为5，意味着逻辑格提交时机受动作帧配置与方向影响。
5. `CActor::UpdateMotionState()`先走UpdateMove；移动期间仍可消费一个排队动作包，但UpdateMove返回TRUE后本tick直接返回。非移动时按`nLoopTime`累计延迟推进普通动作帧，再消费消息队列。队列积压达到3条会设置hurry标志，在普通动作中缩短帧延迟；移动帧路径则另有独立逻辑。
6. `CMyHero::SetMotionState()`发CM_WALK/CM_RUN请求后立即设置`m_bMotionLock=m_bInputLock=TRUE`，保存旧坐标/方向，设置动作帧和移动速度，并调用Map.ScrollMap；因此本地主角的输入锁、动作锁、预测动画和地图滚动是同一动作流程的组成部分。
7. `CMyHero::UpdateMotionState()`按nLoopTime累加`m_dwMotionLockTime`；超过`_MOTION_LOCKTIME`只清`m_bMotionLock`，旧位置回滚调用`SetOldPosition()`被注释。移动动作结束时还需满足`!m_bMotionLock && m_bInputLock`，才清输入锁、提交地图移动缓冲、清偏移并校正视口位置。超时解锁与动作完成后的输入解锁是不同状态步骤。
8. `SetOldPosition()`会恢复旧坐标/方向、切站立帧、调用AdjustMyPostion并同时清两个锁；但超时分支当前没有调用它。不能把超时等同于自动回滚。
9. `CMyHero::UpdateMove()`移动帧期间通过`ScrollMap(m_bMoveDir, frameDelta, speed)`持续滚动地图；移动完成后通过`SetMovedTileBuffer`提交移动偏移并核对主角是否仍在视口固定格位，必要时`AdjustMyPostion`重设视口并加载新地图缓冲。

### 本轮确认的具体代码疑点
- `CMyHero::UpdateMove()`的Run/HorseRun完成分支调用`m_pxMap->SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二个参数重复传X偏移，和Walk/HorseWalk、Pushback、MoodEpo分支传入`(m_shShiftTileX, m_shShiftTileY)`不一致。静态源码可确认此处参数疑似笔误；影响是否显现取决于跑步时Y偏移是否非零及MapHandler如何消费参数，需继续核验MapHandler实现并做方向覆盖测试。
- `CMyHero::UpdateMotionState()`超时只释放`m_bMotionLock`，未回滚旧坐标；移动结束时才可能在输入锁仍置位的情况下走提交/清理路径。需要继续检查丢包、断线、动作队列和状态切换是否存在无法抵达完成分支的情况，当前不直接断言输入锁永久卡死。
- `SetMoving()`以`wFrmCnt`作除数，必须确认所有动作帧配置均保证帧数非零；本轮未完整核对全部SpriteInfo数据，因此保留为边界核验项，不标记为已证实除零。
- `CActor::Create/SetMotionFrame/CheckFeatureValidate`中若干范围判断写成`a<0 && a>=limit`。相关字段多为BYTE，负值条件不可成立，且两个区间条件用AND也不可能同时满足；这是独立的输入/索引校验缺陷候选，需结合结构字段无符号性和调用数据继续审计，不能把它们当成有效范围检查。

### 对Android复刻的直接约束
- 将移动状态拆成：服务器确认格坐标、当前动作方向/帧、格内像素偏移、待提交格偏移、移动/输入锁、视口滚动状态。
- 使用固定时间步或按动作帧节拍驱动状态机；渲染插值不能反向修改逻辑坐标。
- 移动确认/拒绝、超时、断线和新动作覆盖必须有明确状态转移；拒绝时使用旧位置恢复，成功时只提交一次格偏移。
- Run分支参数疑点在原版行为核实前不能照抄；应对八方向、步行/跑步/骑马逐项做坐标差分测试。

### 常规线剩余项复核
- 审计中70条未完整阅读记录均为IDE缓存/状态文件（NCB、OPT、SUO、APS、positions）、构建日志（PLG）、版本控制辅助文件（SCC）、图标/光标/位图资源、EXE/OBJ二进制；本轮清点未发现可直接作为新增源码阅读对象的遗漏。
- 因而常规阅读统计维持425/495，理解完成372/495；53条已读待理解仍需继续从模块闭环补理解。不能为了增长计数把二进制、缓存或日志标成源码已读。


## 本轮补充（2026-12-10：Actor 主角移动输入、动作锁与服务器确认）

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
文件：`LegendOfMir2_Client/GameProcess/Actor.cpp`，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。围绕 `CMyHero::SetMotionState`、`UpdateMotionState`、`UpdateMove`、`OnLButtonDown`、`OnRButtonDown`、`UpdatePacketState` 补读并核对。

### 本轮新增理解
1. 主角的输入不是“摇杆每帧直接改坐标”。`OnLButtonDown/OnRButtonDown`先要求`!m_bMotionLock && !m_bInputLock`，并优先检查普通消息队列是否积压；然后根据屏幕坐标换算瓦片、`CalcDirection`选八方向，再通过`GetNextTileCanMove`检查地图通行。
2. `SetMotionState(_MT_WALK/_MT_RUN)`会先发`CM_WALK/CM_RUN`，设置`m_bMotionLock=m_bInputLock=TRUE`，保存旧格坐标和方向，立即设置本地动作帧与速度并启动视口滚动。客户端先做预测动画，但服务器仍是最终权威。
3. `CMyHero::UpdateMove`按动画帧推进；接近动作末帧时调用`SetMoved()`提交逻辑位置，随后重置偏移。移动结束并且动作锁已释放后，才清输入锁、回待机，并检查鼠标键是否仍按住以触发下一步。连续移动由动画完成、服务端确认、持续输入三者共同驱动，而不是每帧无条件发包。
4. `OnRButtonDown`在可跑时，普通角色前方连续2格可走则发`CM_RUN`，骑马连续3格可走则发`CM_RUN`对应骑乘动作；否则退化为单格步行。跑步资格由`m_bCanRun`门控，并在启动跑步时立即清除。CanRun还受HP阈值、最近受击时间和施法延迟限制。
5. 方向被阻挡时，右键/左键逻辑会扫描8个方向可走邻格，选择与目标瓦片距离最近者；这是轻量的局部绕障，不是完整寻路。摇杆实现若只按角度移动，仍必须把地图阻挡检测和目标格占位检查接入同一输入决策。
6. `UpdateMotionState`累计`m_dwMotionLockTime`；超时只把`m_bMotionLock`清FALSE，并没有在该分支同时清`m_bInputLock`。这意味着动作锁超时本身不是完整的输入解锁机制；后续必须结合服务端`+GOOD/+FAIL`响应处理路径确认所有失败/断线分支，不能只依赖动画超时防止卡输入。
7. 普通移动结束时通过`SetMovedTileBuffer(m_shShiftTileX,m_shShiftTileY)`平移地图缓存；但`_MT_RUN/_MT_HORSERUN`结束分支调用为`SetMovedTileBuffer(m_shShiftTileX,m_shShiftTileX)`，第二参数重复X。随后执行`CheckMyPostion`，若视口起点不匹配则`AdjustMyPostion`并`LoadNewMapBuffer`。这可能把增量缓存偏移算错并触发额外全量重载；尚未通过运行时八方向跑步复现，定为高可信源码疑点。
8. `CMyHero::UpdatePacketState`优先队列优先检查死亡包；普通包只在站立、攻击模式、骑马站立及特定施法尾帧消费。普通队列积压至少3个时设置`m_bMsgHurryCheck`，后续普通Actor移动帧可加速推进以消化消息积压。移动消息消费时会维护输入锁和动作状态，不能把普通队列与优先死亡队列合并成单一FIFO。
9. `SM_RUSH/SM_BACKSTEP`会设置输入锁、保存旧坐标/方向，再由对应动作函数改变逻辑格并启动视口滚动；推/冲动作与普通Walk/Run使用不同帧推进和格提交分支。

### 复刻建议
- 摇杆触摸层只输出期望八方向和按压状态；移动控制器按服务端协议节奏发起离散的1格Walk或2/3格Run请求，不应在触摸MOVE事件里直接无限制发包。
- 将`InputLocked`拆分为动作播放锁、网络确认锁、队列背压锁和场景切换锁；每种锁有明确释放事件、超时和断线回滚策略。
- 预测层保留旧格/旧方向/预测终点；服务端确认提交，失败回滚；网络超时或断线必须显式结束待确认命令，不能只清动画锁。
- 跑步缓存平移疑点需要在原版等价测试中覆盖8方向、2格与骑马3格，并统计是否触发全量`LoadNewMapBuffer`。

### 本轮计数边界
本轮为已审计完整文件的追加理解和专项复核，不新增常规完整阅读文件计数；审计中的Actor.cpp原记录和SHA保持不变。


## 本轮补充（2026-12-10：MapHandler缓存平移、移动边界与地图装载顺序）

### 固定文件与证据
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，本轮覆盖1–1400行（返回文件实际长度约1400行）。
- `LegendOfMir2_Client/GameProcess/MapHandler.h` SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`，完整读取。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，对照此前完整阅读审计与本轮主角移动分支分析。

### 1. 跑步偏移参数疑点得到直接佐证
- MapHandler.h声明`SetMovedTileBuffer(SHORT shMovedTileX, SHORT shMovedTileY)`，两个参数语义明确分离。
- MapHandler.cpp函数入口分别执行`m_shStartViewTileX += shMovedTileX`和`m_shStartViewTileY += shMovedTileY`，随后按Y正负、X正负分四个象限计算缓存memmove和补绘区域。
- 因此Actor.cpp的Run/HorseRun分支传入`(m_shShiftTileX,m_shShiftTileX)`与函数接口和内部行为不一致；Walk等分支传入X/Y则一致。第二参数重复X是高可信源码缺陷，尤其在斜向跑步或任何Y偏移非零时会把视口Y起点按X增量修改。后续`CheckMyPostion`失败时可能触发`AdjustMyPostion/LoadNewMapBuffer`纠正视口，但不等于增量缓存平移正确；是否出现可见闪烁/额外重载仍待运行时验证。
- 缓存移动按tile偏移分支进行memmove，并只重绘新暴露的边缘区域；若偏移参数错误，错误不只是坐标显示，而会影响缓冲区保留区域和补绘方向。

### 2. 地图加载顺序存在高优先级空指针候选
- `InitMapHandler()`将整个`m_pxTileImg`指针数组ZeroMemory为NULL。
- `LoadMapHandler()`调用顺序为：InitMapHandler → LoadMapData → LoadMapImage → LoadNewMapBuffer。
- 但`LoadMapData()`在读完地图头、TileInfo和CellInfo后，自己又先调用一次`LoadNewMapBuffer()`；此时本次LoadMapHandler尚未执行LoadMapImage，`m_pxTileImg`仍为NULL。
- `LoadNewMapBuffer()`遍历视口中偶数格，若地图TileInfo中`bFileIdx != 255 && wTileIdx != 65535`，立即执行`m_pxTileImg[nFileIdx]->NewSetIndex(nImgIdx)`。只要加载区域内存在有效基础tile条目，这条初始化顺序就会解引用尚未设置的指针。
- 该调用序列在函数内部静态成立；尚未核验运行时入口是否总是调用此LoadMapHandler，也未以真实MAP文件复现。因此定为高优先级空指针候选，而不是宣称已在客户端崩溃。修复方向是移除LoadMapData内部的LoadNewMapBuffer调用，让LoadMapHandler在LoadMapImage之后统一构建一次；或先设置tile image指针再加载地图数据，并保证失败路径安全。

### 3. 移动边界检查不足候选
- `GetNextTileCanMove()`根据方向和nGap直接算目标X/Y，随后调用`GetTileAttribute()`判断通行。
- `GetTileAttribute()`只判断`m_pstCellInfo`是否非空，再按`nY + nX * mapHeight`读取`bFlag`，函数本身没有检查nX/nY是否在地图宽高范围内。
- 因此调用方若在地图边缘请求越界的1格、2格或3格移动，可能访问CellInfo数组边界外。是否所有上层调用都先做地图边界判断仍待逐一核对；当前只标记为调用契约缺口/条件性越界风险，不声称任何一次移动必然越界。
- `GetNextTileCanMove()`还会扫描Actor列表排除目标格中未死亡角色，说明地图可走标志和动态Actor占位是两层独立判定；Android应同时检查，不能只用静态地图阻挡位。

### 4. 视口滚动和坐标映射
- `ScrollMap(dir,frame,speed)`从固定的6档像素表取X/Y位移，并按8方向赋正负；`GetScrnPosFromTilePos`再减去视口像素偏移，`GetTilePosFromScrnPos`按格尺寸反算逻辑瓦片。
- 地图缓存基于逻辑视口起点，角色动画期间的平滑滚动基于像素偏移；动作结束后SetMovedTileBuffer才提交瓦片起点并重置像素偏移。Android实现应保持这两套坐标状态分离。
- `LoadMapData()`对MAP头、TileInfo、CellInfo的ReadFile返回值和实际字节数没有完整校验；宽高来自文件头并直接参与数组分配，未见文件长度/尺寸上限校验。此处属于地图输入健壮性问题，后续应结合真实MAP格式与数据边界继续审计。

### Android实现约束
- 地图装载必须严格按：解析/校验MAP头和格数据 → 绑定tile资源组 → 初始化可见缓冲 → 首帧绘制；资源未绑定时不允许构建图像缓存。
- MapViewport分别维护逻辑起点TileX/TileY和像素滚动OffsetX/OffsetY；增量平移按四象限处理，Y/X绝不混用。
- 移动目标格先做地图宽高边界，再查静态通行位，再查动态Actor占位；跑步2/3格应按路径中每一格验证，而不只检查终点。
- MAP解析必须检查精确读取字节数、宽高正值与乘法溢出、文件长度、索引范围、tile文件组索引范围。

### 本轮范围说明
本轮MapHandler.cpp覆盖1–1400，MapHandler.h全文件；Actor.cpp仅对照此前已审计文件和移动分支，不增加常规阅读计数。


## 本轮补充（2026-12-10：MapHandler 首次缓冲初始化顺序二次核验）

补充核对 `MapHandler.cpp` 第1–100行，SHA仍为 `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`。本次确认 `InitMapHandler()`将`m_shStartViewTileX/Y`设为0，并将整个`m_pxTileImg`指针数组清零为NULL。

`LoadMapHandler(szMapFile,pxImgHandler,nX,nY)`的真实顺序是：
1. InitMapHandler（Tile图像组指针清空、视口起点归零）；
2. LoadMapData；
3. LoadMapImage；
4. LoadNewMapBuffer；
5. SetStartViewTile(nX,nY)。

而LoadMapData在读取MAP头、TileInfo、CellInfo后，内部已经先调用LoadNewMapBuffer。此时m_pxTileImg仍全NULL。若从(0,0)起的可见缓冲范围内存在有效Tile条目（bFileIdx!=255且wTileIdx!=65535），该次调用会在`m_pxTileImg[nFileIdx]->NewSetIndex`解引用NULL。这使此前“高优先级空指针候选”的条件更加具体：初始化顺序确定，是否命中取决于真实MAP初始可见区域数据。

更重要的是，LoadMapHandler在LoadMapImage之后的第二次LoadNewMapBuffer仍发生在SetStartViewTile(nX,nY)之前。由于InitMapHandler已把视口起点重置为0，第二次缓冲也仍按(0,0)起点构建，之后才将视口起点改为请求的(nX,nY)，本函数内部没有在设置出生视口后再构建缓冲。因此即使第一次空指针分支没有命中，初始地图缓冲仍可能与目标出生视口不一致。是否由后续调用及时重建需追踪地图入口/首帧流程。

**修复建议（待行为验证）：** LoadMapData只负责读取和校验数据，不调用LoadNewMapBuffer；LoadMapHandler应在LoadMapImage和SetStartViewTile(nX,nY)之后仅构建一次可见缓冲。若LoadNewMapBuffer也被其它地图滚动/切换路径调用，需保留其通用职责，但确保调用者已完成Tile资源绑定与视口起点设置。

本轮新增的是初始化顺序证据；未运行真实MAP文件，故不宣称已动态复现崩溃或出生画面错误。


## 本轮补充与前次结论修正（2026-12-10：实际地图加载调用链）

### 固定源码与复核范围
- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，本轮完整读取并按行筛查全部`m_xMap.`调用；关键范围1–180、180–330、860–900、3885–3910、4080–4100。
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，本轮复核1–290、290–510、500–810、800–850、850–1120、1120–1323。
- `LegendOfMir2_Client/GameProcess/MapHandler.h` SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`。

### 必须修正的旧结论
此前记录将`LoadMapHandler()`的调用顺序问题描述为高优先级实际地图加载空指针候选，容易让人误以为当前游戏启动必然经过该封装。此次核对`GameProc.cpp`的实际调用链后，必须缩小该结论：
- `CGameProcess::Load()`先调用`m_xImage.LoadAllImage()`，随后执行`m_xMap.LoadMapImage(&m_xImage)`，然后才连接服务器等待地图消息。
- 初始地图消息`OnSvrMsgNewMap()`先更新主角逻辑坐标，再调用`SetStartViewTile(...)`，最后调用`LoadMapData(mapName)`。
- 普通切图`SM_CHANGEMAP`分支同样先更新主角坐标和`SetStartViewTile(...)`，再通过`LoadMapChanged()`调用`LoadMapData()`。
- `LoadMapChanged()`仅调用`LoadMapData()`并清空Actor映射缓存；它的已核实调用点在SM_CHANGEMAP分支，调用前已经设置视口起点。
- `LoadMapData()`内部`FreeMapData()`后读MAP文件并调用`LoadNewMapBuffer()`。在上述真实路径中，Tile图片组已经绑定，视口起点也已设置，因此此前推断的`m_pxTileImg[]`必为NULL以及按(0,0)构建出生缓冲，**不适用于这两条已核实的实际入口**。
- `LoadMapHandler()`封装自身仍有“Init清空图片组→LoadMapData提前构建缓冲→LoadMapImage绑定图片→LoadNewMapBuffer→SetStartViewTile设置出生视口”的顺序缺陷；但本轮在完整`GameProc.cpp`的调用筛查中没有发现它的调用点，GitHub代码搜索也未返回命中。由于未对仓库全部源文件做全局全文检索，不能断言全仓绝对无人调用。应将其分类为**未证实被调用的封装函数内部缺陷**，不再列为实际游戏路径的已触发风险。
- 因此，之前“实际初始地图必然在图片组未绑定时调用LoadNewMapBuffer”和“真实游戏出生缓冲可能先按(0,0)构建”的判断均撤回，改为只保留对LoadMapHandler函数自身的静态问题描述。

### 实际地图缓冲和首帧绘制闭环
- `GameProc.cpp::Load()`先完成ImageHandler加载，再把14组Tile图像指针写入MapHandler的`m_pxTileImg[0..13]`。
- `OnSvrMsgNewMap()`和`SM_CHANGEMAP`分支在读地图前设置视口起点；`LoadMapData()`读完TileInfo/CellInfo后调用`LoadNewMapBuffer()`，后者把基础Tile解码绘制到`m_wSavedMapBuffer`。
- 游戏主循环在`m_bRender`为TRUE后，先更新主角移动状态，再通过`DrawWithImagePerLineClipRgn(...,m_xMap.m_wSavedMapBuffer,...)`绘制该基础地图缓冲，之后再进行Actor/对象/地图动态Tile绘制。
- 因而实际路径的顺序是：资源加载与绑定→设置地图出生视口→读MAP结构→构建基础Tile缓冲→允许渲染→绘制基础缓冲和动态对象层。此为当前源码中可见的真实主路径。

### 本轮保留的地图风险（不受上述修正影响）
1. `GetTileAttribute(nX,nY)`仅检查`m_pstCellInfo`非空，随后直接按`nY+nX*mapHeight`索引，没有本函数内部的X/Y范围检查。
2. `GetNextTileCanMove()`按方向和gap计算目标格并直接调用GetTileAttribute；本函数也没有先校验目标坐标是否处于地图边界。
3. 这仍是条件性越界风险；需继续审计所有调用方是否预先做边界保护，不能把潜在风险表述为每次移动必然越界。
4. `SetMovedTileBuffer(X,Y)`分轴更新视口起点，并依据两个轴的正负组合执行不同memmove和边缘补绘；Actor Run/HorseRun分支重复传X的疑点仍成立，尚未动态复现。

### 本轮结论
实际主路径没有证据支持先前提出的LoadMapHandler空指针/错误出生视口风险；已撤回对实际路径的过度推断。新增的是实际加载时序闭环与风险分级修正，不增加常规文件阅读/理解计数。


## 2026-12-10 追加分析：地图加载失败传播与出生视口初始化

### 新核验源码
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，重点复读100–290、809–940行。
- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，重点复读275–315、860–900、1155–1210、3880–3950、4060–4145行。
- `LegendOfMir2_Client/GameProcess/MapHandler.h` SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`。
- `LegendOfMir2_Client/Define.h` SHA `a8a7def820c178b098689dc4d71782d735de4c80`。

### 地图初始视口
- `SetStartViewTile(INT nX, INT nY)`只把参数赋给两个SHORT视口起点并清零像素偏移；它本身不构建缓冲。
- 初始地图消息`OnSvrMsgNewMap()`的X参数写成`m_wPosX - _GAPY_TILE_CHAR_MAP`，普通切图`SM_CHANGEMAP`分支则用`m_wPosX - _GAPX_TILE_CHAR_MAP`。复核`Define.h`发现当前`_GAPX_TILE_CHAR_MAP`和`_GAPY_TILE_CHAR_MAP`都定义为12，因此当前构建配置下两条路径数值相同，不构成当前可观察的坐标差异；但初始路径的宏名疑似复制错误，后续若横纵间距独立调整会产生不一致。
- 两个真实入口均在`LoadMapData()`之前调用SetStartViewTile；`LoadMapData()`内的LoadNewMapBuffer因此使用正确出生视口。它不需要再在SetStartViewTile后调用一次缓冲重建。

### 新发现：地图加载失败未向场景状态传播
- `LoadMapData()`在CreateFile失败时返回FALSE；成功打开后才FreeMapData并读文件。
- `CGameProcess::OnSvrMsgNewMap()`和`LoadMapChanged()`调用`LoadMapData()`时均未检查返回值。初始地图消息随后无条件设置`m_bRender=TRUE`；切图分支也会继续更新光照、输入延迟等切图状态。
- 因而缺图/路径错误时，初次加载可能在没有有效MAP数据的状态下开放渲染；切图加载失败时，因FreeMapData只在文件成功打开后执行，旧地图数据仍可能保留，却已经采用新角色坐标/视口，形成“新位置+旧地图数据”的不一致状态。这里确认的是错误返回未处理和状态不一致路径，不断言一定崩溃；具体画面结果取决于初始/旧数据状态。
- 即使文件成功打开，MAP头、TileInfo、CellInfo三次ReadFile均未核对BOOL返回值和实际字节数；随后按文件头宽高分配数组并调用LoadNewMapBuffer。短文件可能留下未完整初始化的数组内容。文件尺寸乘法、分配失败和头部合理性也未见校验。
- Android加载器应采用事务式加载：先读取到临时MapData对象，逐段验证文件长度、宽高上限、数组元素数和索引引用；所有验证成功后才原子替换当前地图并启用渲染；失败时保留旧地图且明确显示加载错误，不把新坐标与旧地图混用。

### 当前地图加载链结论
真实主路径已核实：资源加载并绑定14组Tile图→服务器地图消息更新主角坐标→设置视口起点→LoadMapData读MAP并构建基础Tile缓冲→初始入口开放渲染→主循环先绘制基础缓冲再绘制动态对象层。LoadMapHandler仍有内部顺序缺陷，但未证实在GameProc实际路径被调用。

本轮仍是对已审计大文件和常规文件的跨函数深入分析，不增加常规完整阅读数或理解完成文件数。


## 2026-12-10 追加专项：地图边界调用链与门索引步长不一致

### 核验文件及SHA
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp`：`8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，本轮复核204–260、575–600、819–940行。
- `LegendOfMir2_Client/GameProcess/Actor.cpp`：`c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，复核4440–4555、5500–5585、5660–5785、5815–5985行。
- `LegendOfMir2_Client/GameProcess/GameProc.cpp`：`08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，复核315–365、610–725、1155–1210、2480–2645行。

### 边界检查：调用者核验后的分级
- `GetTileAttribute(x,y)`直接使用`nY+nX*mapHeight`，函数内只检查CellInfo指针，不检查X/Y范围。
- `GetNextTileCanMove(x,y,dir,gap)`对8个方向直接计算目标格并调用GetTileAttribute，没有目标坐标边界检查。
- Actor的鼠标左键/右键移动、绕障扫描、步行/跑步/骑马跑步(1/2/3格)均直接调用GetNextTileCanMove；GameProc的自动攻击追击/目标追踪也直接调用。未发现这些移动调用点在调用前统一验证目标X/Y范围。
- `GetPosMouseToTile()`只根据视口起点和屏幕坐标换算格坐标，不裁剪地图边界；鼠标输入因此不能作为边界保护。
- 因而当角色位于地图边缘，或gap=2/3的跑步检查跨出边界时，存在越界读取候选。由于真实地图出生点、服务端坐标约束及地图尺寸尚未用用户资源验证，风险仍标为条件性，不宣称任意普通地图必然触发。
- 可视化调试函数`RenderMapTileGrid()`在调用GetTileAttribute前明确检查X/Y小于宽高且非负；`RenderObject()`遍历光照格前也有边界判断。因此这两个绘制调用点有外围保护，不能笼统说所有调用者都无保护。
- `GetTileLightInfo()`自身无边界检查，但已核对的RenderObject调用点在循环内先做了地图边界过滤。

### 新发现：门数据索引步长与CellInfo布局不一致
- `LoadMapData()`分配`CELLINFO[width*height]`；地图常规格索引（RenderObject、RenderMapTileGrid、GetTileAttribute）采用`y+x*height`，即列主序，X轴步长为mapHeight。
- 但`GetDoor(x,y)`和`IsDoorOpen(x,y)`均采用`y+x*width`，X轴步长却为mapWidth。
- Actor移动设置`SetMotionState()`时会循环检查候选相邻格：调用GetNextTileCanMove算目标格，再调用IsDoorOpen；门未打开时再调用GetDoor取门编号并发开门请求。因此该不一致进入实际移动的门检测路径。
- 当地图宽高相等时两公式一致；非正方形地图上门查询会访问错误的CellInfo元素。若width>height，最大合法坐标代入错误步长后，索引还可能超过width*height分配长度；若height>width，通常仍在数组内但会读取另一格门信息。当前尚无真实MAP样本证明目标地图为非正方形，故标记为**非正方形地图条件下的高可信索引缺陷候选**，不是已复现崩溃。
- 应先从10周年MAP头确认实际宽高分布；Android实现统一封装CellIndex(x,y)=y+x*height，门、光照、事件、通行、对象层全部复用，避免各函数独立计算stride。

### 本轮边界研究结论
调用者核验把风险从“函数缺少边界检查”推进到“角色移动、自动追击和鼠标移动均可将边缘目标交给无边界保护的GetNextTileCanMove；绘制调试与光照绘制调用有外围保护”。同时新增门索引步长不一致的非正方形地图风险。

本轮仍为既有审计文件的跨函数深入理解，不新增常规文件完整阅读数或理解完成文件数。


## 2026-12-10 追加专项：客户端移动输入锁、GOOD/FAIL反馈与断线行为

### 核验文件与SHA
- `LegendOfMir2_Client/GameProcess/Actor.cpp`：`c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，复核4135–4420、4470–4775、4780–5065、5065–5425行。
- `LegendOfMir2_Client/GameProcess/GameProc.cpp`：`08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，复核1680–1785、2779–2875、3850–3960行。
- `LegendOfMir2_Client/Common/ClientSocket.cpp`：`cef64015f3f15c76f1b54c187dd000cdffea0148`，复核1–115、145–225、250–360行。
- `LegendOfMir2_Client/GameProcess/Actor.cpp::CActor::SetMotionFrame`：同上SHA，524–620行。

### 锁的实际职责与释放点
- `SetMotionState(_MT_WALK/_MT_HORSEWALK/_MT_RUN/_MT_HORSERUN)`先调用SendActMsg(CM_WALK/CM_RUN)，随后设置`m_bMotionLock=m_bInputLock=TRUE`，保存旧坐标/方向，切换预测动作帧并立即ScrollMap。发送结果未被检查。
- `+GOOD`由`OnProcPacketNotEncode`处理，只清`m_bMotionLock`，不清`m_bInputLock`；`+FAIL`调用`SetOldPosition()`，恢复旧坐标/方向、切站立帧、AdjustMyPostion，并在SetMotionFrame成功时同时清两个锁。
- 正常动作完成后，`UpdateMove()`在Walk/Run动画结束、且`!m_bMotionLock && m_bInputLock`时清InputLock并提交地图缓冲；`UpdateMotionState()`的动作超时只清MotionLock，注释掉的SetOldPosition不执行。之后动作自然结束仍可清InputLock。因此超时不是回滚。
- `SetOldPosition()`若站立帧设置失败会返回FALSE，且不会清锁；需关注异常资源/帧定义缺失时的失败分支。
- `SM_CHANGEMAP`处理会直接SetMotionFrame(STAND)、改坐标、改视口并LoadMapChanged，但该分支未显式清两个锁。随后锁能否释放依赖后续UpdateMotionState/动作结束流程；切图期间或动作状态异常时没有单独的切图锁重置。
- 死亡分支在`UpdateMotionState()`中持续设置`m_bInputLock=TRUE`并return，这是禁止死亡角色输入的预期行为，不应当算作普通移动锁泄漏。

### 断线与发送失败的边界
- `FD_CLOSE`只调用`DisconnectToServer()`关闭socket并置INVALID_SOCKET；没有通知CMyHero清锁、回滚预测坐标或清理移动请求。
- `CheckSocketError`失败时OnSocketMessage发PostQuitMessage；同样没有显式角色移动状态复位。
- `SendPacket()`最后直接调用send()，不检查返回值、部分发送或错误；移动请求在本地已开始预测且设置锁，即使send失败也没有即时回滚/重试路径。
- 但不能据此断言断线后InputLock必然永久卡死：若游戏主循环继续推进，MotionLock计时超时可解除MotionLock，移动动画走到结束后UpdateMove可解除InputLock。更准确的风险是**断线/发送失败没有网络层主动收敛路径，状态只能依赖本地动画与计时器继续运行**；若游戏循环停止、动作帧不再推进或SetOldPosition设帧失败，则无法依赖这条兜底。
- `+GOOD`/`+FAIL`没有携带本地请求序号与当前预测动作关联；任一GOOD清当前MotionLock，任一FAIL回滚最近保存的OldPosition。若反馈延迟/乱序或旧反馈跨动作到达，可能作用于较新的本地动作。是否实际乱序需服务端发送时序验证。
- 服务器移动结果的精确生成点与GOOD/FAIL发送顺序尚未核验，本轮仅确认客户端消费路径。

### Android复刻建议
- 移动命令建立递增requestId，维护PendingMove状态：方向、目标格、旧坐标、预测坐标、发包状态、确认截止时间。
- 网络发送必须区分成功/部分发送/失败；失败立即回滚或进入明确离线状态，不仅靠动画超时。
- GOOD/FAIL应关联请求ID；GOOD确认当前请求，FAIL只回滚对应预测；旧反馈不得修改新动作。
- 将动画播放状态、服务器确认状态、触摸输入门控、切图状态拆开；断线/重连/死亡/切图都有明确状态迁移和统一清理入口。
- 本轮为跨函数深入分析，未新增常规文件完整阅读数或理解完成数。

### 本轮统计基线
常规审计仍为425/495完整阅读、372/495理解完成、53已读待理解、70未完整阅读、495条唯一路径。本轮没有新增完整阅读文件。


## 2026-12-10 追加专项：服务端移动命令判定与GOOD/FAIL反馈闭环

### 新核验文件及SHA
- `LegendOfMir2_Server/Def/Protocol.h`：`7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`，完整493行；确认CM_WALK=3011、CM_RUN=3013，SM_WALK=11、SM_RUN=13。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，完整3211行；重点复核2260–2348、2600–2675行。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`：`528852b610026b1a718c7427f510c9d2015885a8`，完整3344行；重点复核1605–1710行。
- `LegendOfMir2_Client/GameProcess/GameProc.cpp`：`08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，复核2816–2878行。
- `LegendOfMir2_Client/Common/ClientSocket.cpp`：`cef64015f3f15c76f1b54c187dd000cdffea0148`，前轮已核实SendPacket直接send且不检查返回值。

### 完整移动确认链
- 客户端协议CM_WALK/CM_RUN分别为3011/3013；服务端回广播动作SM_WALK/SM_RUN分别为11/13。
- 服务端`CPlayerObject::Operate()`消费CM_WALK后调用`WalkTo(dir)`，CM_RUN后调用`RunTo(dir)`；若角色死亡直接判FAIL。
- 两种命令均在处理分支中立即构造`+GOOD/`或`+FAIL/`，随后把`GetTickCount()`转成字符串追加到反馈后缀并调用`SendSocket(NULL, szEncodeMsg)`。
- 客户端`OnSocketMessageRecieve()`识别以'+'开头的非编码反馈，转入`OnProcPacketNotEncode()`；只比较GOOD/FAIL前缀。GOOD仅清`m_bMotionLock`，FAIL调用`SetOldPosition()`；反馈携带的tick字符串未被解析。
- 因此反馈后缀不是已证实的请求ID，不能用来关联某一条本地预测命令。请求ID、乱序保护均不存在于已核验客户端处理逻辑。
- `WalkTo()`先根据方向计算相邻目标格，再调用`WalkXY(nX,nY,nDir)`；成功时还会处理固定隐身状态。
- `RunTo()`普通角色检查连续2格，骑马检查连续3格；逐格调用`m_pMap->CanMove()`，任何一格不可走就返回FALSE；全部通过才调用`RunXY()`。
- `ObjectPlayer.cpp`中原先按客户端坐标参数调用WalkXY/RunXY的代码被注释，活动路径使用服务器角色当前坐标与方向重新计算目标，避免直接信任客户端上报坐标。
- 本轮尚未进一步拆解`WalkXY/RunXY`中地图占位移动、可见消息广播和失败回滚；后续需与此前MoveToMovingObject失败不恢复旧占位的研究合并核验。
- 服务端反馈与动作广播的先后关系：Operate先调用WalkTo/RunTo并发送GOOD/FAIL；成功的WalkXY/RunXY内部是否已先排入RM_WALK/RM_RUN广播，需要继续从函数实现核验。因此暂不宣称客户端必然先收到GOOD再收到动作包。
- GOOD/FAIL响应携带tick字符串，但客户端不读取；且响应无明确本地动作序号。若多个命令能在服务器队列积压期间连续排队，旧响应可能作用于新动作；需继续核对服务端输入队列节流与客户端本地MotionLock是否确保同一时刻只有一个在途请求。

### Android复刻约束更新
- 客户端移动输入不能只模拟“发命令后收到GOOD”；应实现服务器权威移动验证：普通步行验证相邻格，普通跑步验证连续2格，骑马跑步验证连续3格。
- 反馈必须增加明确requestId或序列号；不能直接把原版tick后缀误当成序列号。
- 服务端成功动作广播和GOOD确认应作为不同消息类型处理：前者驱动角色动作/位置同步，后者确认本地预测请求。确认顺序和重复消息必须幂等。
- 失败需要按对应请求回滚，不得用一个全局OldPosition回滚可能已被新动作覆盖的状态。
- 服务端目前对CM_WALK/CM_RUN以方向为核心计算位置，客户端发出的坐标参数在活动代码路径中未被使用（相关WalkXY/RunXY调用已注释）。

### 本轮常规审计统计
425/495完整阅读；372/495理解完成；53已读待理解；70未完整阅读；495条唯一路径。本轮新增跨文件理解，没有把这些文件再次计入常规新增阅读/理解数量。


## 移动确认、预测锁与服务端地图占位（追加核验）
固定源码：
- `GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`
- `Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`

1. 客户端发CM_WALK/CM_RUN后置`m_bMotionLock`和`m_bInputLock`。非编码反馈处理：GOOD只清MotionLock；FAIL调用SetOldPosition回到旧坐标/方向，并在成功切站立帧后清两锁。服务器附加的GetTickCount字符串被客户端忽略。
2. Walk/HorseWalk、Run/HorseRun的UpdateMove在动作结束阶段检查`!m_bMotionLock && m_bInputLock`，满足后清InputLock、提交地图移动缓冲、清移动偏移并做位置校正。MotionLock超时只清MotionLock，回滚调用仍是注释；所以超时后要等动作结束分支才会清InputLock。
3. 服务端WalkXY先检查门事件与CanMove；MoveToMovingObject成功后先排入RM_WALK，再更新角色坐标/方向。RunXY成功后先排入RM_RUN，再更新坐标/方向。二者均在占位移动成功后才广播动作。
4. 服务端CM_WALK/CM_RUN调用WalkTo/RunTo并随后发送GOOD/FAIL文本确认；成功动作广播已在WalkXY/RunXY内部排入。两类消息用途不同，但网络实际到达先后仍取决于消息队列与发送实现，不能只凭函数调用顺序断言客户端接收顺序。
5. FD_CLOSE未见直接调用Hero回滚/解锁；但不能断言必然永久输入锁死，因为本地动作帧/超时路径仍可能继续运行。更准确的问题是断线没有显式取消在途预测、回滚坐标和统一清理锁的状态机。
6. 跑步结束分支调用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，疑似将Y偏移误传为X；步行分支传入X/Y。需动态测试不同方向确认实际后果。

Android实现约束：服务端动作广播与请求确认分离；确认增加requestId；断线、发送失败、超时和场景切换都必须进入明确的预测取消/回滚状态；输入锁、动画锁和网络确认锁分开维护。


## 观察者移动消息到Gate发送队列（追加）
固定源码SHA：
- `ObjectEngine.cpp` `528852b610026b1a718c7427f510c9d2015885a8`
- `ProcessUserHuman.cpp` `9fc896a8d16b56caf85c913d4971c69667b1e46a`
- `GateInfo.cpp` `b03512a96b5e6e0f41c02bb3a561a2993d06689e`

### 逐层链路
1. `WalkXY/RunXY`成功时调用`AddRefMsg(RM_WALK/RM_RUN,...)`。
2. `AddRefMsg`按角色当前位置周围±12格扫描地图对象，找非Ghost人类角色，对每个观察者调用观察者的`AddProcess(this,...)`。它不是直接向Gate发包，也不是对所有在线用户广播。
3. `AddProcess`复制消息字段和可选字符串，压入观察者自己的`m_ProcessQ`。外层对象锁代码被注释；队列自身同步语义要看Queue实现。
4. 观察者消息被处理后，`SendSocket`构造Gate协议头（Gate索引、用户索引、Socket等）和消息体，推入该用户所属Gate的`m_xSendBuffQ`。
5. `ProcessUserHuman`循环处理在线UserInfo，再尝试遍历Gate并调用`xSend`；`xSend`从Gate发送队列聚合数据到共享`OverlappedEx[1].Buffer`，然后提交WSASend。

### 新的遍历缺陷候选
`ProcessUserHuman.cpp` Gate循环从`g_xGateList.GetHead()`取头节点，取当前Gate数据也用`g_xGateList.GetData(pListNode)`，但循环推进错误地写成`g_xUserInfoList.GetNext(pListNode)`。这不是同一容器的迭代。若两全局列表使用不同节点链/不同节点布局，可能提前终止、错取节点或破坏遍历；需要继续核验全局列表定义和GetNext实现。不能仅凭命名断言必然崩溃，但该行是明确高优先级代码疑点。

### 与已有Gate发送风险的关联
`xSend`在每次调用时都复用同一个发送Buffer和OVERLAPPED，并且活动路径没有检查WSASend结果或设置在途门闩。ProcessUserHuman循环每轮都可能再次调用xSend，因此前次发送尚未完成时存在共享Buffer/OVERLAPPED被重置和覆盖的候选风险；仍需结合完成通知与网络时序动态验证。


## Gate遍历误判纠正与服务端容器同步语义
固定源码：Global.h SHA c81a2afa5beb627ee6ee1c01a63315ac58206f40；Global.cpp SHA 9243d4080a89eda83695944b173e6a761935ee94；Def/List.h SHA 5612e85c2e3af8b58cd9383a1c4271e7337b2f1c；Def/Queue.h SHA bfaeba74c3e6903312b8b3730527319302050da3；Def/_OrzEx/queue.h SHA 9d34c0a7bb518389294f7b7ab9ba77e10318002a；Def/_OrzEx/list.h SHA bb4eafda14cf29f05624fc48be8ce86725e818c4；Def/_OrzEx/syncobj.h SHA e251277431d16eb46cd2b564358b3f28acaae03a；syncobj.cpp SHA d791a9f56470788003789c3561a78299b091ade2。

### 撤回上一轮Gate迭代缺陷判断
Gate循环使用g_xGateList.GetHead/GetData，推进却写g_xUserInfoList.GetNext。但CWHList<T>::GetNext在List.h内联实现为：对传入节点指针转换为LPLINKEDLIST并返回该节点的next，不读取当前容器对象成员。因此只要传入的是同一个有效节点，两个实例调用GetNext的效果相同；GetData仍由GateList正确读取Gate数据。此处是风格/可维护性问题，不足以证明运行错误，撤回缺陷候选。

### 实际同步边界
1. Global.h/Global.cpp确认GateList与UserInfoList均为CWHList实例，节点结构相同但各自独立。
2. CWHList的锁成员、构造析构初始化/销毁临界区、Add/Remove/Clear等函数Enter/Leave均被注释。实际实现没有内部线程安全保障。并发遍历与删除节点时，当前迭代节点或next节点可能被释放；需再核验所有修改点线程归属与外部同步。
3. Gate发送队列CWHQueue继承CQueue<BYTE>和CIntLock。PushQ/PopQ分别Lock/Unlock；CQueue Enqueue/Dequeue操作在锁内。GetCount/IsEmpty来自CList，直接读取m_nCount，不加锁，因此只是瞬时快照；xSend随后按PopQ返回值循环，实际出队仍受锁保护。
4. CWHQueue与CWHList同步性质不同：不能把Gate发送队列Push/Pop有锁误认为Gate列表和UserInfo列表也有锁。
5. xSend共享OVERLAPPED/Buffer复用风险仍然存在，容器同步并未保护WSASend在途期间的Buffer生命周期；队列锁只覆盖单次入队/出队。

### Android设计对应
使用线程安全队列或显式Actor线程拥有列表；所有Gate/会话集合变更通过同一事件循环，避免迭代时删除；发送队列使用单发送协程/单飞行写入，Buffer必须在完成回调后才可复用。


## Gate/UserInfo列表跨线程生命周期与活跃发送路径
新增核验源码SHA：SockMsg_GateComm.cpp 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b；ProcessLogin.cpp 48460959b4948773e3a59564ca1fc00519392bcf；ProcessUserHuman.cpp 9fc896a8d16b56caf85c913d4971c69667b1e46a；GateInfo.cpp b03512a96b5e6e0f41c02bb3a561a2993d06689e；MainWndProc.cpp 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042；ThreadFuncForComm.cpp 667520ee9586d177922d42f536e508470a7b7da8。

### Gate对象生命周期
- AcceptThread负责new CGateInfo、g_xGateList.AddNewNode、CreateIoCompletionPort、Recv。
- ServerWorkerThread在dwBytesTransferred==0分支扫描g_xUserInfoList，清理该Gate关联用户并摘除用户节点；之后closesocket、g_xGateList.RemoveNodeByData(pGateInfo)、delete pGateInfo。
- ProcessUserHuman独立线程遍历g_xGateList并调用CGateInfo::xSend。
- CWHList没有内部锁。上述Gate添加、删除、遍历没有共享互斥保护，也没有引用计数/延迟释放。Gate删除线程可以在ProcessUserHuman刚取到Gate数据指针后释放对象，形成明确的并发释放/UAF候选；链表节点本身也可能在遍历时释放。尚未动态复现。

### UserInfo列表生命周期
- ProcessLogin::LoadPlayer成功后把静态数组中的CUserInfo指针加入g_xUserInfoList。
- ServerWorkerThread的Gate断线分支直接遍历g_xUserInfoList，按m_pGateInfo匹配后RemoveNode，UserInfo静态数组对象不被delete，但链表节点释放。
- ProcessUserHuman同时遍历g_xUserInfoList并调用Operate；由于列表无锁，可能与断线线程删除当前节点或next节点竞争。
- UserInfo对象自身的Lock只能保护明确包围的字段操作，不能自动保护CWHList的head/next/count或节点生命周期。

### Gate发送OVERLAPPED复用
- 活跃发送入口是ProcessUserHuman每轮对每个Gate调用xSend。
- xSend把多个队列缓冲聚合到OverlappedEx[1].Buffer，清零OverlappedEx[1].Overlapped，随后WSASend；此函数不检查m_fDoSending，也不检查WSASend返回值。
- ServerWorkerThread的OVERLAPPED_SEND完成分支中，清m_fDoSending并续发的代码整体注释掉。即使该标志被其他Send路径设置，当前xSend也不读取它。
- 因而前一次WSASend尚未完成时，ProcessUserHuman下一轮可能重写Buffer并复用同一个OVERLAPPED结构。若WSASend返回WSAEWOULDBLOCK/其他立即错误，也没有在xSend中处理队列恢复或发送状态。具体时序需要模拟/压力测试，但代码层缺少单飞行发送门闩是确定的。

### 纠正记录
上一轮对Gate循环GetNext使用另一个CWHList实例的判断已撤回：GetNext只解引用传入节点的next字段，不访问*this。当前真正的并发问题是CWHList整体无锁与Gate对象跨线程释放。

### Android设计对应
Gate连接和会话对象由单一网络事件循环拥有；跨线程只传不可变事件或稳定ID；列表修改与遍历串行化。每个Gate发送器限制单个在途写入，缓冲区直到完成回调才可复用；关闭Gate时先停止新发送、等待/取消在途I/O完成，再释放对象。


## UserInfo正常登出与在线链表生命周期专项（2026-12-10）

源码固定在`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 已核验路径

1. `SockMsg_GateComm.cpp`收到GM_CLOSE时，将对应静态数组槽中的CUserInfo设置为USERMODE_LOGOFF，并加入`g_xLoginOutUserInfo`，随后向Gate发送关闭用户响应。
2. `ProcessLogin.cpp`消费登出队列，取得CUserInfo并Lock；USERMODE_LOGOFF分支调用`CloseUserHuman()`，然后只对`g_xLoginOutUserInfo`执行RemoveNode并continue。
3. `UserInfo.cpp::CloseUserHuman()`保存角色记录、清理可见对象和地图占位、释放用户物品/普通物品/魔法记录、CloseAccount，最终`m_bEmpty=true`。函数体内未见对`g_xUserInfoList`的摘链，也未把`m_pxPlayerObject`置NULL。
4. `ProcessLogin::LoadPlayer`成功后执行`g_xUserInfoList.AddNewNode(pUserInfo)`。
5. `ProcessUserHuman`主循环遍历`g_xUserInfoList`，对USERMODE_PLAYGAME调用Operate；该处没有CUserInfo Lock/Unlock。
6. Gate异常断线则在IOCP worker中把匹配用户标空闲并直接从`g_xUserInfoList`摘链；该路径没有调用CloseUserHuman，正常登出与异常断线的资源清理并不对称。

### 当前判断与证据边界

- `CloseUserHuman`本身不摘在线列表节点，`ProcessLogin`正常登出分支只摘登出队列节点；这是已核验的局部事实。
- 如果全仓不存在别的正常登出摘链调用，静态UserInfo槽在CloseUserHuman后变为empty，可再次由OpenNewUser分配；新LoadPlayer又把同一指针AddNewNode，旧在线节点可能残留并导致重复指针入链。当前列为高优先级候选，尚未完成全仓所有Add/Remove调用点核验，不能提前定性为已证实缺陷。
- CUserInfo对象锁不等于CWHList节点锁。ProcessUserHuman无锁遍历与Gate worker摘链之间仍存在链表并发风险；CloseUserHuman内部Lock不能覆盖调用前的链表读取/遍历。
- 后续核验重点：全仓所有`g_xUserInfoList`添加/删除点、静态数组槽复用条件、m_pxPlayerObject销毁/重置点，以及CloseAccount后角色对象生命周期。



## 正常登出锁泄漏、在线链表残留与槽位重分配阻塞（2026-12-10）

源码固定在`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 证据链

1. `CUserInfo`继承`CIntLock`（GameSvr.h）。
2. `CIntLock`是`CCriticalSection`别名；`Lock/Unlock`分别调用Win32`EnterCriticalSection/LeaveCriticalSection`（Def/_OrzEx/syncobj.h/.cpp）。CRITICAL_SECTION允许同线程递归进入。
3. `ProcessLogin`遍历登出队列时先调用`pUserInfo->Lock()`。USERMODE_LOGOFF分支调用`pUserInfo->CloseUserHuman()`，随后从`g_xLoginOutUserInfo`移除节点并执行`continue`。
4. `CloseUserHuman`内部又Lock，结束时Unlock；这只释放内部递归层。ProcessLogin的continue跳过分支后统一执行的外层`pUserInfo->Unlock()`，所以外层临界区层次泄漏，CUserInfo长期保持锁定。
5. `CloseUserHuman`末尾把`m_bEmpty=true`。CStaticArray::GetFreeKey调用IsEmpty扫描槽位，但没有槽位锁；因此后续Gate连接可能重新选中这个逻辑空闲槽。
6. `CGateInfo::OpenNewUser`拿到槽位后第一步Lock，然后才初始化Socket、角色指针、账号等字段。由于前次正常登出遗留锁仍在，重分配线程会阻塞在Lock。该缺陷由确定的控制流和锁实现支持；建议动态运行确认线程挂起表现。

### 在线链表残留

- USERMODE_LOGOFF分支只移除`g_xLoginOutUserInfo`节点；`CloseUserHuman`本身不移除`g_xUserInfoList`节点。
- `ProcessUserHuman`仅在服务停止分支调用CloseUserHuman并从在线列表RemoveNode；普通运行循环只遍历/Operate。
- `SockMsg_GateComm`的Gate异常断线分支会从`g_xUserInfoList`摘除对应节点，但不会调用CloseUserHuman。
- `CWHList::AddNewNode`无重复指针检查，直接追加新节点；`RemoveNode`只释放链表节点，不释放静态数组中的CUserInfo对象。
- 因此正常登出后在线列表节点残留是已证实控制流事实。若锁泄漏修复或被旁路释放，槽位复用并再次AddNewNode会有重复指针入链的次生风险；当前代码原样运行时重分配先被遗留锁阻塞，不能把重复入链说成必然发生。

### 线程/生命周期影响与修复方向

- 正常登出路径需要保证所有锁获取都通过单一所有者释放；不要在外层持锁时调用也自行加锁的CloseUserHuman，或使用RAII/作用域锁保证continue/return异常路径释放。
- 正常登出必须从在线列表摘除用户节点，并确保摘链、停止Operate、保存角色、释放地图占位之间有明确的线程交接协议。
- 不能只修外层Unlock而不修在线列表残留；也不能只摘链而忽略ProcessUserHuman可能已经取得用户指针并进入Operate的并发访问。
- Android端采用会话状态机串行化：LOGOFF请求→停止接收新操作→从可遍历会话集合摘除/标记关闭→等待当前Operate退出→持久化和释放角色资源→归还槽位；不复用可被其他线程观察到的对象地址。



## 正常登出与角色运行循环并发清理窗口（2026-12-10）

源码固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 调用链证据

1. `SockMsg_GateComm.cpp`（SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`）的GM_CLOSE分支取得静态数组中的CUserInfo指针，直接写`m_btCurrentMode=USERMODE_LOGOFF`，并把指针加入`g_xLoginOutUserInfo`。该代码没有先Lock该对象。
2. `ProcessUserHuman.cpp`（SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`）由独立线程遍历`g_xUserInfoList`，读取模式；若为PLAYGAME即调用`pUserInfo->Operate()`。判断与调用之间没有锁保护。
3. `UserInfo.cpp`（SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`）的`CUserInfo::Operate()`直接访问`m_pxPlayerObject`并调用PlayerObject::Operate，没有Lock/Unlock。
4. 同一UserInfo.cpp中的`CloseUserHuman()`则取得CUserInfo锁，保存角色坐标/方向/地图/等级/经验，调用SaveHumanToDB，清理可见对象链表，从地图移除PlayerObject，标记角色死亡，清理物品/通用物品/魔法记录，关闭账号并将UserInfo置空闲。
5. `ProcessLogin.cpp`（SHA `48460959b4948773e3a59564ca1fc00519392bcf`）在独立线程中消费登出队列并调用CloseUserHuman。

### 结论边界

- **确定的代码事实**：模式写入没有和ProcessUserHuman的模式读取/Operate调用建立锁同步；Operate本身不取得CUserInfo锁；CloseUserHuman会销毁/摘除Operate所依赖的PlayerObject相关状态。
- **可推导的并发窗口**：若ProcessUserHuman已经通过PLAYGAME判断并进入Operate，ProcessLogin可并行进入CloseUserHuman，两个线程可能同时访问角色对象、地图占位、可见对象或角色数据。
- **未证实事项**：尚无动态压力测试证明该窗口一定导致崩溃、数据竞争或数据库记录损坏；因此记为高可信并发缺陷候选，不声称每次GM_CLOSE必然故障。
- **与锁泄漏的关系**：ProcessLogin登出分支外层Lock后调用CloseUserHuman；CloseUserHuman内部递归Lock/Unlock仅释放内层，随后ProcessLogin的continue跳过外层Unlock。Operate不取得此锁，因此外层锁泄漏不会自动串行化Operate与清理。
- **Android复刻约束**：单一会话执行器串行化Operate、网络命令和登出；登出先切换不可接收新操作的状态，再等待当前操作完成、从活动集合摘除，最后保存和释放角色资源。不能依赖一个只被部分路径遵守的对象锁。


## Gate IOCP在途操作与对象释放顺序（2026-12-10）

固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 对象与完成包关联

- `GameSvr.h`（SHA `30cc2a95b456c817df0755420814051208446d5c`）定义`CGateInfo::OverlappedEx[2]`；每个OVERLAPPEDEX含OVERLAPPED、操作类型、WSABUF、Buffer和bufLen。
- `SockMsg_GateComm.cpp`（SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`）把`(DWORD)pGateInfo`作为CreateIoCompletionPort完成键。每个完成包都将该指针还原为CGateInfo。
- AcceptThread把socket关联IOCP后，投递一次Recv；GateInfo.cpp的Recv使用`OverlappedEx[0]`。
- GateInfo.cpp的xSend使用`OverlappedEx[1]`，所以接收和发送两个OVERLAPPED可以同时挂起。

### 释放风险

ServerWorkerThread在`dwBytesTransferred==0`分支中遍历并摘除该Gate的用户，随后closesocket、从`g_xGateList`摘除pGateInfo并立即delete。该路径没有检查另一个OVERLAPPED是否仍在途，也没有完成计数、引用计数、取消后等待、延迟回收或worker确认。

因此，如果接收方向先完成为零字节而发送仍未完成，Gate对象就可能在发送完成包到达前释放；完成键和OVERLAPPED地址均指向已释放对象。这是静态可推导的UAF时序候选，尚未通过真实IOCP压力测试复现。

此外，GetQueuedCompletionStatus返回BOOL未检查；代码直接读取dwBytesTransferred、pGateInfo和lpOverlapped。失败完成和正常零字节关闭未分开处理，需检查lpOverlapped是否为空并读取GetLastError后再决定状态机分支。

### 发送单飞行缺陷

- `ProcessUserHuman.cpp`每轮遍历Gate并调用xSend。
- xSend不读取`m_fDoSending`，每次有队列数据就聚合并重置同一个`OverlappedEx[1].Overlapped`、复用同一个Buffer并调用WSASend。
- ServerWorkerThread的OVERLAPPED_SEND完成分支中，原本清除`m_fDoSending`并继续Send的代码被注释。
- 因而在前一WSASend尚未完成时，下一轮xSend仍可改写同一Buffer和OVERLAPPED。Queue内部Push/Pop锁不保护该在途缓冲。

缓冲容量校验：`ServerSockHandler.h`（SHA `859ef3f2702f1ac83ffa283b46fa368f0057d529`）定义DATA_BUFSIZE=8192；GameSvr.h中OverlappedEx Buffer为2*DATA_BUFSIZE。xSend每次复制一条最多8192字节的发送节点，然后检查累计长度是否达到8192，因此当前静态证据不足以认定该循环必然写出16384字节缓冲区；本专项不把阈值逻辑误报为已证实越界。

### Worker生命周期

`Def/ServerSockHandler.cpp`（SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`）按CPU核心数*nThread创建IOCP worker，GameSvr初始化传nThread=1；创建后立即CloseHandle线程句柄，没有保留句柄用于停止时join。服务终止时worker退出与在途IOCP完成包的收敛仍需结合停止流程继续核验。

### Android约束

Gate连接使用明确Closing状态：停止新发送/接收投递→取消或关闭底层连接→等待两个方向所有在途操作回调归零→从活动Gate集合摘除→释放对象。发送端保证单飞行写入，完成回调才释放当前Buffer并启动下一包；完成键使用稳定连接ID/代次，不使用可提前释放的裸对象指针。


## IOCP停止路径、完成失败分支与Gate发送函数分流（2026-12-10）

固定参考提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮新增源码与SHA

- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，246行。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`，257行。
- `LegendOfMir2_Server/Def/ServerSockHandler.cpp`：`877461768c7f6c2ae1e554f1529f657b9e0152b0`，285行。
- `LegendOfMir2_Server/GameSvr/MainWndProc.cpp`：`15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`，281行。
- `LegendOfMir2_Server/GameSvr/GameSvr.cpp`：`ae2e86f52de8aef3b8f902a70bbb868106c86234`，293行。

### 1. 活动发送路径与Send()分流

1. `ProcessUserHuman`主循环每轮遍历Gate并调用`CGateInfo::xSend()`。`SendGateCheck()`与`CloseOpenedUser()`构造发送节点后只Push进队列；ObjectEngine中直接调用`Send(lpSendBuff)`的代码是注释状态。
2. `xSend()`检查队列计数，Pop一批节点、复制到`OverlappedEx[1].Buffer`后delete节点，随后清零同一`OverlappedEx[1].Overlapped`并调用WSASend。它不检查`m_fDoSending`，不在提交前置位，也不检查WSASend返回值。
3. 同文件的另一个`Send()`实现确实检查`m_fDoSending`，提交后设置TRUE；但这不等于活动路径获得了该保护，因为主循环调用的是xSend。完成分支里清标志并续发的代码仍被注释。
4. 所以当前活动路径缺陷应准确表述为：xSend在前一异步发送仍在途时可能重写共享Buffer和OVERLAPPED；若WSASend立即失败，已出队并释放的节点也没有恢复队列的错误路径。静态调用链成立，是否在特定网络负载下触发仍待压力测试。

### 2. GetQueuedCompletionStatus失败路径

ServerWorkerThread直接调用`GetQueuedCompletionStatus`，没有保存/判断BOOL返回值，也没有先判断`lpOverlapped`是否为空。接下来立即按`dwBytesTransferred==0`进入Gate断线清理分支。若API因失败返回FALSE且OVERLAPPED为空，代码仍可能把错误完成当作正常零字节关闭，并使用空/无效完成键指针。正确状态机至少要区分：
- 返回TRUE且有效OVERLAPPED的成功完成；
- 返回FALSE但OVERLAPPED非空的失败I/O完成（读取GetLastError并按该操作回收）；
- 返回FALSE且OVERLAPPED为空的端口等待失败/退出信号。

当前源码未做该区分；尚未运行注入I/O错误测试。

### 3. 服务停止和线程唤醒

- `CreateIOCPWorkerThread(1)`按CPU核心数创建worker；每个线程句柄创建后立即CloseHandle，句柄没有保存用于Wait/join。
- Worker阻塞在`GetQueuedCompletionStatus(..., INFINITE)`，仅在收到某个完成包返回后才检查`g_fTerminated`。
- 菜单`IDM_STOPSERVICE`仅置`g_fTerminated=TRUE`、切菜单状态并调用`UnInitializingServer`；没有关闭监听socket，也没有关闭IOCP或向完成端口投递退出包。
- 窗口`WM_CLOSE`在停止服务后调用`ClearSocket(g_ssock)`。这会设置linger并关闭监听socket，可促使阻塞的AcceptThread从accept返回；但没有发现它会向IOCP worker投递唤醒包。
- 未发现`PostQueuedCompletionStatus`调用，也未见IOCP句柄CloseHandle。故停止菜单后worker可能仍永久等待；关闭窗口也没有明确的worker join/退出确认。不能仅凭静态代码断言进程退出一定挂死，因为进程终止会回收线程和句柄，但服务生命周期本身缺少有序停机协议。

### 4. 与Gate对象提前释放风险的合并判断

零字节分支仍然立即关闭socket、从Gate列表摘除并delete GateInfo；没有等待Recv和Send两方向已提交操作的完成通知全部回调。即使关闭socket导致挂起I/O随后完成，完成包仍可能携带原完成键和内嵌OVERLAPPED地址。因此保留“GateInfo可能早于另一方向完成包释放”的条件性UAF候选，未动态复现。

### 5. Android架构约束

连接关闭采用显式状态机：停止新投递→标记Closing→取消/关闭连接→分别等待Recv/Send操作完成或失败回调→完成计数归零→从连接集合摘除→释放资源。IOCP/协程网络循环停止时必须先停止accept，再向事件循环发停止事件，等待所有worker/actor退出后释放共享状态。发送端每连接单飞行写入，WSASend/Socket写失败时保留或明确丢弃消息并记录原因，不复用仍在途的Buffer。


## 异常断线槽位提前开放与正常登出锁泄漏的停机影响（2026-12-10）

固定参考提交：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

### 新核验文件与SHA

- ProcessLogin.cpp：48460959b4948773e3a59564ca1fc00519392bcf，298行。
- UserInfo.cpp：47a1558ae6454acf102d57ade63b22b457fce7d6，1150行。
- ProcessUserHuman.cpp：9fc896a8d16b56caf85c913c4971c69667b1e46a，123行。
- SockMsg_GateComm.cpp：3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b，246行。
- GateInfo.cpp：b03512a96b5e6e0f41c02bb3a561a2993d06689e，257行。

### 1. 异常断线先开放槽位、后清理地图对象

Gate worker在零字节断线分支对每个匹配用户执行：

1. pUserInfo->Lock()；
2. m_bEmpty=true；
3. pUserInfo->Unlock()；
4. 之后才读取m_pxPlayerObject并调用其地图RemoveObject；
5. 最后从g_xUserInfoList移除该用户节点。

CStaticArray::GetFreeKey通过IsEmpty()扫描空槽，因而在步骤3之后、步骤5之前，该静态UserInfo槽已经可能被新Gate连接选中。CGateInfo::OpenNewUser()拿到槽位后会Lock并覆盖Socket、PlayerObject指针、账号、Gate指针和模式等字段。旧worker随后读取m_pxPlayerObject，可能读到新会话的值，或在旧指针/新字段交错时对错误会话执行地图清理。该窗口由两个函数的顺序直接支持，但具体线程交错和后果尚未动态复现，定性为高优先级条件性跨会话复用风险。

这条路径还在用户锁释放后继续访问用户字段，因此仅靠CUserInfo字段锁并不能保护后续清理；必须把“标记Closing、从分配器撤出、等待当前清理完成、最后归还槽位”作为一个原子生命周期协议。

### 2. 异常断线绕过正常持久化/资源清理

对照CUserInfo::CloseUserHuman()：

- 保存当前坐标、方向、地图、等级、经验并调用SaveHumanToDB()；
- 清理角色可见对象并从地图移除；
- 删除用户物品、通用物品、魔法记录链表节点；
- 调用CloseAccount()；
- 设置m_bEmpty=true并Unlock。

Gate异常断线分支没有调用该函数，也没有调用SaveHumanToDB或CloseAccount。它直接标空闲、地图RemoveObject并摘除在线列表节点。因此异常断线会跳过正常登出的一组持久化和资源清理步骤。准确说法是“清理流程被跳过”；最后位置/数据可能不保存、资源节点可能残留，实际数据库状态及资源泄漏规模尚未动态检查，不能泛化成每次断线都损坏角色数据。

### 3. 正常登出锁泄漏如何影响服务停止

ProcessLogin的USERMODE_LOGOFF分支：
- 外层先pUserInfo->Lock()；
- 调用CloseUserHuman()，函数内部再次Lock并在结束时Unlock；
- ProcessLogin随后移除登出队列节点并continue；
- continue跳过循环尾部统一的外层pUserInfo->Unlock()。

因为临界区递归进入两次、函数内部只退出一次，外层锁层次遗留。ProcessUserHuman停止分支会遍历g_xUserInfoList，对每个用户调用CloseUserHuman()，而CloseUserHuman开头还要Lock。正常登出并未从在线列表摘除该用户节点，所以停止线程可能再次遇到它并阻塞在遗留锁上。ProcessLogin下一轮检测到g_fTerminated后直接return，没有补偿Unlock。由此形成服务停止阶段的阻塞候选；需在Windows环境通过登出后立即停止服务进行动态确认。

### 4. Android生命周期设计要求

- UserSession状态必须经过ACTIVE→CLOSING→PERSISTING→RELEASED；CLOSING后不再接收新命令。
- 异常断线和正常登出必须共享同一资源清理/持久化入口，只在持久化策略上明确区分。
- 会话槽位在清理和所有在途Operate/网络回调退出前不能重新分配。
- 会话对象从活动集合摘除、角色地图占位移除、存档完成和槽位回收必须有明确顺序。
- 服务停止先阻止新连接/新命令，再等待登出和持久化任务结束，最后释放会话集合；不得依赖遗留临界区或进程结束清理。


## UserInfo/PlayerObject回收与Actor输入锁状态机交叉核验（2026-12-10）

### UserInfo关闭路径

源码：
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`（1150行）
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`

`CloseUserHuman()`先保存角色当前格坐标、方向、地图名、等级和经验并发起SaveHumanToDB；随后清空PlayerObject可见对象链表，从地图移除PlayerObject并将其`m_fIsAlive=FALSE`；再删除UserInfo持有的物品、泛物品、魔法记录，最后CloseAccount，置`m_bEmpty=true`并Unlock。没有看到此函数把`m_pxPlayerObject`清NULL，也没有看到它释放或重新标记PlayerObject静态数组槽位。因此PlayerObject槽位回收缺失候选得到进一步支持，但仍需查全局数组所有写入和其他回收路径才能判定全仓范围。

`OpenNewUser()`在取得UserInfo空闲槽后会立即Lock，并在初始化新会话字段时设置`m_pxPlayerObject=NULL`，所以正常复用同一个UserInfo槽时会清除旧PlayerObject指针。异常断线Worker路径不同：它先将UserInfo标空并Unlock，再读取旧PlayerObject并调用地图RemoveObject，最后摘除在线列表节点；因此槽位有机会在旧Worker继续访问时被重新分配。该时序是条件性并发复用风险，未动态复现。

### Actor输入锁全文件赋值核验

源码：
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`（6163行）
- `LegendOfMir2_Client/GameProcess/Actor.h` SHA `2ba7996fa943e437e0fa07c488bc75744132ba48`

对Actor.cpp全文件搜索锁变量赋值并结合相关函数上下文：
1. InitActor将InputLock/MotionLock初始化为FALSE。
2. SetMotionState在Walk/Run、攻击、施法、转向、切割/坐下、特殊冲刺等动作请求路径设置锁；服务器动作消息处理SM_STRUCK、SM_RUSH、SM_BACKSTEP也会设置InputLock。
3. UpdateMotionState中的死亡路径持续保持InputLock TRUE；MotionLock超时只将MotionLock清FALSE，原本调用SetOldPosition回滚的语句被注释。
4. 普通动作完成分支按动作类型清锁；Walk/Run还要等待MotionLock解除后，才在UpdateMove完成分支清InputLock并提交地图偏移。MOODEPO/PUSHBACK有独立完成分支。
5. SetOldPosition可恢复旧坐标/方向并同时清两个锁，但超时分支不调用它。
6. DestroyActor调用InitActor重置锁，但需继续核验断线、切图、角色替换是否每次都经过DestroyActor；目前不能推断断线必然锁死。

### Android设计约束

- 将动作播放、服务器确认、输入节流和场景切换拆成不同状态，不用两个BOOL混合表达全部等待原因。
- 每个移动请求携带requestId；成功确认提交预测位置，失败/超时按策略回滚或重同步；断线和角色销毁统一取消未决请求。
- 服务端UserInfo会话槽与PlayerObject实体采用独立稳定ID/代次；槽释放前完成旧会话退出和对象解绑，旧回调不得访问已复用槽。


## 常规线交叉验证记录：ExchangeWnd UI壳层（2026-12-10）

本节记录一个已读待理解模块的闭环分析，不计入大文件覆盖量。

`CExchangeWnd`只有一个`CGameBtn`，创建时绑定WIL帧280/281，显示时绘制窗口和按钮，鼠标按下/抬起仅委托按钮。其所属`CInterface`负责构造/销毁、窗口Z序绘制、窗口命中及鼠标事件转发。该窗口类不拥有交易物品或交易会话，也不直接发网络协议；交易业务不能从该类推断，需在物品拖放和服务器交易消息路径另行研究。坐标在Create与OnMouseMove中分别采用+(255,291)和+(567,413)，暂列待视觉核验，不认定为缺陷。


## ObjectPlayer.cpp：组队消息消费链关联核验（2026-12-10）

固定源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮不是新增逐行覆盖区间，而是将已覆盖的`ObjectPlayer.cpp`消息/对象行为与客户端组队UI路径交叉核验：客户端`CGroupWnd::OnLButtonUp`将创建/添加/删除成员请求分别编码为CM_CREATEGROUP、CM_ADDGROUPMEMBER、CM_DELGROUPMEMBER；允许组队开关发送CM_GROUPMODE。客户端GameProc处理SM_GROUPMEMBERS时，先清空成员列表，再将6bit解码文本按斜线切分为成员名并逐项创建CGroupMember。服务端实际请求处理仍需进一步沿GameGate/玩家消息分发和ObjectPlayer队列处理追踪，当前不推断服务器对成员名单的校验策略。

重要的客户端容器风险：GroupWnd直接使用`CPDLList<CGroupMember>`。DblList.h的AddNode在第二个及后续节点把新节点`pNextNode`设为自身，而不是维持正确的循环链；因此两个以上成员时列表遍历可能反复停在第二个节点。ClearAllNodes按计数反复沿head->next释放节点，在该链结构下可能重复释放同一节点。此风险是组队UI的具体调用点证据，不是泛泛的容器理论问题。

本节属于跨文件理解补充，不增加ObjectPlayer.cpp的行覆盖计数；该文件理解状态仍为部分完成。


## GuildMasterWnd / GuildWnd / HorseWnd / QuestWnd跨文件理解（2026-12-10）

固定参考源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮复读并理解8个文件（四个窗口各自cpp/h），并与`Interface.cpp`（SHA `a176e4f964187bb27afb3b0aa2764fe7ef14643d`）的构造、绘制、鼠标和滚轮路由交叉核验。GuildMasterWnd、HorseWnd、QuestWnd均只有一个CGameBtn，按钮图像索引630/631，窗口创建时放在窗口左上角+(567,413)，窗口移动时按当前窗口位置重定位；Interface按窗口ID转发鼠标事件。GuildWnd只有基类窗口创建/绘制逻辑，头文件声明的5个按钮数组没有在该cpp初始化、显示或处理，鼠标按下/抬起恒返回FALSE。

四类窗口头文件均声明滚轮上下处理，但Interface的滚轮路由只分发给Inventory、Status、NPC和ChatPop，没有分发给GuildMaster/Guild/Horse/Quest。GuildMasterWnd内部按钮抬起返回TRUE后，Interface分支调用`WindowActivate(_WND_ID_EXCHANGE)`；这会切换至交换窗，暂不判断为bug，需结合原始交互设计确认。窗口类本身不含公会成员、坐骑状态或任务数据模型，不能把窗口壳层等同于功能完成。

此项属于常规已读文件的理解闭环，不新增大文件行覆盖计数。


## PlayerChar / OptionWnd / GFun模块理解闭环（2026-12-10）

固定参考源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮理解6个此前已完整读取但未完成理解的文件。CPlayerChar仅继承CCharacter并新增`CDLList<CItem> m_xBeltItemList`；其cpp构造/析构为空，未见腰带业务规则，需沿调用方追踪。COptionWnd仅持有一个CGameBtn，使用帧764/765，按钮锚点为窗口左上角+(220,11)；Interface.cpp负责窗口激活/关闭，OptionWnd按钮自身只更新按钮状态，不执行设置应用/保存。OnScrollDown/Up在头文件声明但cpp无实现，且Interface滚轮路由未分发给OptionWnd。GFun.cpp仅实现GetChatColor/GetUserNameColor两张索引到RGB的switch表，未命中返回0；GFun.h的TEXTUREFILE包含DirectDraw Surface裸指针，但结构本身不定义资源所有权。

Interface.cpp交叉证据SHA：`a176e4f964187bb27afb3b0aa2764fe7ef14643d`；本轮没有增加任何大文件行覆盖量。


## NPC对话与商店窗口理解闭环（2026-12-10）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完成NPCWnd.cpp/.h和StoreWnd.cpp三个文件的理解闭环，未增加大文件行覆盖。

NPCWnd：全局ScriptList解析文本/换行/按钮/标签，绘制时折行并处理FCOLOR/NPCIMG，按钮抬起直接SendNPCMessage(CM_MERCHANTDLGSELECT)。ClickCommandProcess的旧编辑框/公会战/城堡金库逻辑整段块注释，不能误认为当前按钮执行路径。确认CScriptLine析构释放文本和命令代码被注释；普通文本分配nLineLen却写入[nLineLen]终止符；按钮/标签分配容量没有包含终止符；未闭合标签可能令解析指针变NULL后再次解引用；FCOLOR索引未校验；折行临时缓冲无充分边界检查。NPC脚本链表是cpp全局状态。

StoreWnd：分类列表、详情请求和商品结构解码存在，但购买发送代码被注释，出售分类/列表函数均返回FALSE，不能将窗口外观等同于可交易功能。SetBuyItemLst中szLastMsg从Msg+nCurrLen定位，但nCurrLen却累加(szLastMsg-Msg)+1绝对偏移，第二条记录起游标跳跃过大；记录长度计算也使用Msg起始地址而非当前游标，构成确定的多记录解析错位。另有无界strcpy、空列表滚动上限为-1、二次ClickCheck未判空等风险。OnUpdateQueue每次ShowStoreWnd最多消费一个包，不匹配NPC的包重新排队。


## 背包、腰带与物品结构理解闭环（2026-12-10）

固定源码版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。常规阅读已完成InventoryWnd.cpp/.h与Item.cpp/.h四项理解闭环；这些文件此前均已完整读取，本轮不增加常规阅读数量。

InventoryWnd：背包/腰带分别是固定ITEMSET数组，拖拽中的物品放在共享COMMONITEMSET；bWaitResponse阻止服务器确认前重复操作。点击空格放入、点击有物品格交换；双击及快捷键1–6可触发CM_EAT；穿戴来源的临时物品拖回背包会发CM_TAKEOFFITEM。SaveItemPos/CheckItemPos将ITEMSET原始内存写入/读出Data\\角色.itm，未检查ReadFile/WriteFile实际字节数、版本或布局。已确认SetBeltFromCommon用sizeof(LPCOMMONITEMSET)清理而非结构体大小；OnLButtonDown腰带格占用判断误索引m_stBeltItem[nInventoryNum]，而此处应为nBeltInventoryNum，背包命中为-1时可越界。指定格Add/Extract接口均未检查索引范围。

Item：CItem按bStdMode映射装备位置，背包和装备分别使用不同WIL列表，wLooks定位帧。STANDARDITEM.szName在头文件中为15字节，但ShowItemStatus读取szName[20]，形成越界读取风险；项链/戒指/手镯说明分支分别写成互斥模式值的&&判断，条件恒假；数组名if判断恒真。DrawItem最终无条件返回TRUE，不能作为资源帧成功标志。

## ObjectPlayer装备属性专项深化（同日）

ObjectPlayer.cpp固定SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162，本轮复核700–1120、1120–1450、1450–1900段；全文件行覆盖早已完成，因此不增加覆盖行数。RecalcAbilitys遍历U_DRESS至U_RINGR穿戴槽，按标准物品表ApplyItemParameters累加装备附加能力、手持/穿戴重量与武器强度；再计算背包总重、隐身状态、攻击速度/命中/技能指针、蜡烛光照、抗性恢复和工作能力，并把防御/魔防状态增益叠加到最终值。RecalcLevelAbilitys按职业等级重建基础属性并钳制HP/MP上限。CheckTakeOnItem核验衣服性别、手持重量、穿戴重量和等级/职业主属性需求；ServerGetTakeOnItem/TakeOffItem写/清角色穿戴索引，重算能力，向本人返回成功/失败并向可见对象广播外观变化。SendBagItems将普通装备和通用物品分别取标准属性/耐久/MakeIndex编码成客户端物品记录，再用斜杠分隔发送。装备/物品DB增删、索引边界、缓冲编码容量仍需继续追踪。


## ObjectPlayer.cpp 消息回包编码与对象队列释放补充（2026-12-10 22:31 UTC）

固定源SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮复核已覆盖的尾段2801–3211行，并查看1800–2800范围；属于既有完整行覆盖文件的深化阅读，不增加覆盖行数。

在玩家对象的消息消费/发送分支中，服务端把队列中的RM_*事件转换为客户端SM_*消息：包括移动/冲刺/击退、地图切换、属性与副属性、死亡/骷髅、耐久/负重/金币、经验、掉落物显示隐藏、物品更新、名字/外观变化等；结构化正文经6bit编码后交给SendSocket。RM_CHANGEMAP发送地图名后还调用SendMapName；RM_ABILITY发送完整工作能力结构，RM_SUBABILITY则把多项抗性/恢复/命中/速度压入默认消息字段。处理完每个队列节点后，统一释放pszData并delete消息节点，说明该分支承担队列负载的最终所有权释放。

注意：RM_RUSH/RM_PUSH分支中原本限制非自身对象的if被注释，但实际SendSocket仍执行；这是当前代码路径的自回显/重复通知候选，需结合消息生产者和客户端对自身SM_RUSH/SM_BACKSTEP的处理确认影响，不能仅凭这一段定性为确定错误。多个编码调用将返回长度直接用作终止符下标，仍需核验编码失败/缓冲区不足时返回值约定及缓冲容量。ObjectPlayer.cpp理解状态继续保持部分完成。


## ObjectPlayer.cpp 技能施法与消息队列消费深化（2026-12-10 22:48 UTC）

固定SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮读取1901–2200及2201–2500行，均属于此前完整覆盖范围，**新增行覆盖为0**，只补充理解证据。

- 护符类技能（抗魔、护身、隐身、结界、召唤等）先经`CanUseBujuk()`取得通用物品记录并检查耐久，扣除耐久后投递`RM_DURACHANGE`；部分技能再施加区域防御/隐身、创建延迟爆炸或召唤生物。神兽召唤扣除5点耐久并验证可用位置后投递延迟召唤消息。
- `TrainSkill`按快速修炼标志决定训练值增加1倍或3倍；施法末尾广播`RM_MAGICFIRE`，并按技能等级与角色等级需求决定是否训练。
- `Operate`先调用Run并处理延迟队列：未到期消息重新入队，到期后分发魔法经验、受击、治疗、延迟魔法、透明状态和召唤等动作，最后释放消息节点。
- 普通消息队列中，`CM_WALK/CM_RUN`由服务端WalkTo/RunTo判定并回送GOOD/FAIL；装备穿脱、查询背包、食用、快捷键变更、丢弃物品分别进入ServerGetTakeOnItem/TakeOffItem、SendBagItems、ServerGetEatItem、ServerGetMagicKeyChange、UserDropItem/UserDropGenItem等路径。客户端传来的物品标识先经6bit解码到固定小缓冲，再传入业务处理。
- 固定小缓冲解码后以返回长度写终止符，后续仍需核对解码函数返回值是否保证不超过缓冲容量；CM_TAKEONITEM/TAKEOFFITEM/EAT/DROPITEM处理路径依赖pszData非空，但没有在此处进一步校验解码字段长度/格式。

本轮仍未完成ObjectPlayer全文件理解：物品DB增删/耐久同步的所有调用点、索引合法性、编码容量与错误返回约定仍需继续追踪。


## ObjectPlayer.cpp 观察者消息编码与事件广播补充（2026-12-10 23:00 UTC）

固定源SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮复核2501–2800行，属于已完成1–3211行覆盖范围内的深化，**新增行覆盖为0**。

- `RM_LOGON`向观察者发送对象当前坐标/方向/灯光，并将`_TOBJECTFEATURE`与玩家扩展特征`_TOBJECTFEATUREEX`连续6bit编码；随后查询附近用户名并发送地图名。
- 聊天/系统消息族按事件类型映射到不同`SM_*`消息及颜色字段，正文按`memlen(pszData)`编码；发送前检查pszData非空。
- `RM_TURN`、`RM_WALK`、`RM_RUN`均只向非自身观察者发送；正文含`_TCHARDESC`，若目标为玩家再追加扩展特征。该分支明确体现“角色动作事件→可见观察者队列→客户端SM消息”的广播边界，而非全服广播。
- 攻击、远程攻击、宽击、火击、强力攻击等同样过滤自身对象后发送对应SM事件；施法事件编码MagicID，`RM_MAGICFIRE`则将DWORD效果参数编码进消息正文。
- 多处编码返回值直接用作后续写入位置并追加NUL；缓冲容量由`szEncodeMsg`和剩余容量参数约束，但本段尚未核实编码函数在容量不足时的返回约定，因此不把边界安全判为已证实。

此项补充仍不足以完成ObjectPlayer全文件理解；物品DB增删/耐久更新、索引有效性和编码函数错误返回约定仍待核验。


## ObjectPlayer.cpp 尾段物品与状态事件编码补充（2026-12-10 23:12 UTC）

固定SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮复核2801–3211行，属于此前已覆盖范围，**新增行覆盖为0**。

- `RM_ITEMUPDATE`将事件对象、物品槽/索引参数写入SM_ITEMUPDATE默认头，并将`pszData`经6bit编码作为负载；`RM_USERNAME`同样编码名称字符串；`RM_CHANGEFACE`携带对象新外观字段及角色描述结构。
- `RM_DURACHANGE`映射为SM_DURACHANGE，默认字段依次承载物品标识、耐久相关参数（wParam、lParam2低/高字）；其生产者仍需追到所有调用点以确认字段语义和物品索引域。
- 队列分支统一在处理后释放`pszData`并delete消息节点；这确定了该消息负载的消费端所有权释放位置，但不能据此推断生产者所有路径均正确转移所有权。
- 多处6bit编码仍直接以返回长度写NUL或继续追加，容量不足/错误返回的安全语义尚待核验。


## ObjectPlayer.cpp 尾段物品/属性/状态消息序列化深化（2026-12-10 23:12 UTC）

固定SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮再次读取2801–3211行；此段原已属于完整覆盖范围，**新增行覆盖为0**。

- `RM_DURACHANGE`映射为`SM_DURACHANGE`：默认消息字段承载物品标识、位置/类型及耐久高低字节；需要和客户端处理端核对其槽位语义。
- `RM_ITEMUPDATE`映射为`SM_ITEMUPDATE`，消息正文由`pszData`按6bit编码；当前段没有在发送端验证负载结构字段范围，实际编码长度由编码函数返回。
- `RM_SENDUSEITEMS`把角色记录中的`szTakeItem`编码后发给客户端，属于穿戴物品槽状态同步；`RM_ABILITY`发送完整工作能力结构，`RM_SUBABILITY`把抗性、命中、速度和恢复参数打包进默认消息字段。
- `RM_LEVELUP`先发等级/经验，再连续发能力与副能力；`RM_CHANGEMAP`发地图名后还调用SendMapName；死亡/骷髅/状态变化/名字颜色等事件分别映射为对应SM消息。
- `RM_RUSH/RM_PUSH`原本限制非自身对象的条件整段被注释，实际构造消息后无条件SendSocket。由于此处是每个玩家对象的队列消费逻辑，需继续追AddProcess的投递对象集合以及客户端自身SM_RUSH/SM_BACKSTEP处理，才能确定是否会自回显或重复动作；当前只记为高优先级候选，不下最终结论。
- 多个6bit编码调用仍将返回长度直接用作NUL终止下标；容量不足/失败的返回约定仍待核对。

ObjectPlayer.cpp全文件理解状态仍为部分完成：物品更新/删除的完整生产链、客户端字段消费、索引合法性及编码失败边界尚未全部闭环。


## 2026-12-11 00:13 UTC：ObjectEngine.cpp 后段深化

- 源文件：`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，SHA `528852b610026b1a718c7427f510c9d2015885a8`；本轮复核2801–3344行，文件此前已完整覆盖1–3344，本轮新增行覆盖0。
- 范围技能：`MagElecBlizzard`在半径2对象集合内按动物/生命属性施加不同强度的RM_MAGSTRUCK；`MagBigExplosion`按目标合法性选目标并排队受击；`MagBigHealing`只对友方且未满HP者排入800ms延迟治疗；`MagMakeDefenceArea`逐格遍历对象列表，排除Ghost后对友方施加防御状态；群体隐身也以友方、未隐身为条件排入延迟状态。
- 状态更新：`MagDefenceUp`按剩余时长决定是否延长状态，更新状态tick；玩家对象重算能力，随后排入RM_ABILITY。但函数结尾固定`return FALSE`，与其已执行的状态修改不一致，调用方若依赖返回值可能误判。
- 隐身：`MagMakePrivateTransparent`清理附近怪物对施法者的目标引用，设置透明时长、角色状态和隐藏标志；`MagMakeGroupTransparent`对友方排入延迟透明消息。
- 亡灵技能：`MagTurnUndead`直接将目标转为CMonsterObject后读取生命属性，依赖调用方保证目标非空且类型正确；成功概率由等级差、技能等级和随机数决定。
- 发送封包：`SendSocket`构造Gate消息头并复制默认消息/负载；负载长度达到8096时记录后直接return，但此前已`new _TSENDBUFF`且未释放；发送队列`PushQ`返回值未检查，入队失败时缓冲区所有权/释放路径待核验。该处是静态可见的泄漏候选，是否触发取决于超长包或队列满/失败。
- 仍需核验：`_TSENDBUFF`实际容量与`nLen`边界、PushQ失败语义、Gate消费后释放所有权、魔法函数调用方对返回值的解释。


## 服务端全量源码研究阶段预案（2026-12-11 UTC）

此阶段在客户端所有可读源码完成阅读和理解并经审计后启动。服务端大文件同样采用固定版本+SHA+行数+连续分段范围的审计方式；每个区间记录阅读证据、理解结论、跨函数调用关系和未解决问题。重复读取已覆盖区间只增加理解证据，不增加行覆盖。客户端与服务端各自维护大文件清单及覆盖率。优先追踪服务端对象生命周期、消息队列/网络发送缓冲区所有权、角色持久化、地图移动、战斗技能、物品状态、数据库和并发同步；随后与客户端逐项对照协议。服务端原仓库只读，研究结果写入 `mir2-debug`。


## 2026-12-11 00:25 UTC：服务端协议/编码与大文件待办核对

- `EnDecode.cpp`（SHA `dfe61f20ac882cb5fa17b432fcddf5481af818d0`，208行）与`Protocol.h`（SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`，493行）完成常规理解闭环。6bit编码与解码边界、ANSI/Unicode差异及协议结构pack布局已登记在常规审计；后续需以调用点确定真实缓冲容量与兼容性。
- `ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行）和`ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行）重新核验文件完整性。二者整文件行覆盖此前已完成，本轮不新增行覆盖；仍需对消息分发、技能/物品状态和队列所有权做逐分支理解闭环。
- 服务端全量研究仍是客户端完成后的第三阶段，不提前将当前少数服务端文件研究折算成服务端全量进度。


## 2026-12-11 00:40 UTC：CharacterProcess角色列表协议闭环

- 固定源码`CharacterProcess.cpp` SHA `eb10e8c7c8b3d4711edecbb18d41f7bf96f2a21f`，完整886行。
- 客户端有效`SM_QUERYCHR`路径将6bit解码负载解析为斜线文本字段；旧的二进制`CHRINFO`解析整段被注释，不会执行。角色选择/开始/AVI切场链路已核对；创建角色按钮核心处理也处于注释代码中，当前UI状态转换不能等同于真实创建请求。
- 与服务端`DBSvr::QueryCharacter`核对：服务端编码`_TQUERYCHR`数组；`GameGate`对GM_DATA只重编码消息头并原样复制payload，不做角色字段转换。确认当前快照客户端/服务端角色列表协议不兼容。此项已理解闭环，但属于实现缺陷/版本错配，不能当作已修复。
- 另记录重复角色查询未清`m_CList`、字符串解析缺边界校验、按钮对象释放不完整等风险。


## 2026-12-11 01:05 UTC：WHDXGraphic设备生命周期复核

- 固定源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，本轮分段核对设备创建、Reset、surface创建/销毁、枚举回调、Present与颜色混合裁剪路径。
- `CreateDXG`的`FAILED(hr == CreatePrimarySurface())`把HRESULT比较结果BOOL交给FAILED，不能识别CreatePrimarySurface失败；初始化路径另有`hr = SUCCEEDED(CreateDXG())`；`ResetDXG`的`hr = FAILED(CreateDXG())`同样把BOOL写入HRESULT，失败传播逻辑不正确。
- `DXG3DDeviceEnumCallback`以全局`g_bNumDevices`直接索引固定`_MAX_DEVICES`数组，未见上限检查；`DXGEnumDisplayModeCallback`每次扩容new数组，分配失败未检查。
- `Present`遇DDERR_SURFACELOST时调用Front/Back Restore，但未检查恢复结果；部分绘制路径不检查Lock HRESULT。`DrawWithABlendCompDataWithLightedColor`右边界裁剪路径的红蓝通道移位与其它裁剪分支不一致。
- 以上为源码静态证据；实际触发条件/表现仍需在资源样本和运行时验证。WHDX理解状态保持未完成，待建立各绘制重载的RLE命令、裁剪、pitch、颜色格式及缓冲区容量矩阵。


## 2026-12-11 01:35 UTC：消息队列与玩家对象池生命周期交叉核验

- 源码固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。`ObjectEngine.h`定义`_TPROCESSMSG`含`pCharObject`裸指针、`pszData`堆字符串；`CCharObject::AddProcess`先new消息再判断Ghost，Ghost时既不PushQ也不delete，形成确定的泄漏分支。`AddDelayProcess`不检查Ghost。玩家Operate消费延迟/普通队列：普通消息统一释放字符串和结构；延迟消息只释放结构。当前已见AddDelayProcess生产点的pszData均为NULL，因此不认定已有延迟字符串泄漏。
- `CPlayerObject::Constructor`初始化`m_bEmpty=true`；ProcessLogin两条LoadPlayer路径均将槽设为false；正常`CUserInfo::CloseUserHuman`仅将UserInfo的`m_bEmpty=true`，没有恢复PlayerObject槽位。若不存在其他回收点，玩家对象池会随登出逐步耗尽。尚需全仓核验其它回收点后才能将“槽位永久占用”定为最终结论。
- `CloseUserHuman`保存阶段检查`m_pMap`，但实际`RemoveObject`调用未判空，形成空地图指针崩溃候选。
- `ObjectEngine.h`包含`../def/_orzex/queue.h`，本轮未成功获取该头文件；因此没有对队列成员析构清理语义作结论。对象缓存裸指针的500ms复用风险也仍需结合线程调度核验。
- 本轮不增加大文件行覆盖，理解状态继续保持未完成。


## 2026-12-11 02:05 UTC：ToMem解码与PlayerObject回收路径

- WHDXGraphic.cpp固定SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。`DrawWithImageForCompColorToMem`与`DrawWithImageForCompToMem`将裁剪结果输出为紧密排列WORD阵列，索引以`(row*width + rowCursor)`计算，不接受stride/容量参数；调用方须提供至少width*height WORD。源指针、RLE控制字/行头边界未校验，零宽高矩形也通过基础尺寸检查。`DrawWithABlendForIntersectCompData`按交叠面积分配两个临时数组，ToMem函数返回值忽略；new失败、BackBuffer Lock HRESULT和Unlock结果均未检查。最终surface回写使用`ddsd.lPitch >> 1`，这部分正确保留surface行距。
- ObjectPlayer：HAM_GROUP/HAM_GUILD/HAM_PKATTACK目标规则被注释，IsProperTarget默认FALSE；`_SKILL_KILLUNDEAD`依赖它，三种模式下目标判断必失败。
- 玩家对象槽：正常CloseUserHuman与Gate异常断线两条已核验路径都没有恢复PlayerObject.m_bEmpty或释放对象。异常断线只把UserInfo标空、移除地图对象并摘在线列表，不走CloseUserHuman，未清PlayerObject存活状态或UserInfo中的对象指针。GameSvr目录内已扫描文件未发现释放点；仍需核验目录外全局引用后最终定论。
- 本轮新增行覆盖0；理解状态维持未完成。


## 2026-12-11 02:35 UTC：CWHQueue析构与消息所有权闭环

- 实际头文件路径：`LegendOfMir2_Server/Def/_OrzEx/queue.h`、`LegendOfMir2_Server/Def/Queue.h`、`LegendOfMir2_Server/Def/_OrzEx/list.h`。`CWHQueue::~CWHQueue()`调用`ClearAll()`，默认`bClearData=true`，`CListNode::Clear(false)`会`delete m_pData`。所以队列析构并非不释放队列指针；但它不会释放_TPROCESSMSG内部pszData，队列销毁时剩余的非空字符串会泄漏。m_pData静态类型BYTE*，实际对象new _TPROCESSMSG，delete表达式类型不匹配为未定义行为候选。
- `CPlayerObject::Operate()`先Run，延迟队列到期后只delete消息结构；普通队列在switch后delete[] pszData并delete消息结构。当前已见延迟消息生产点传NULL，但AddDelayProcess允许非NULL参数。
- `AddProcess`/`AddDelayProcess`忽略`PushQ`返回值；CWHQueue PushQ底层Enqueue可能因new CListNode失败返回false，造成消息结构和嵌套字符串缓冲泄漏。`GetCount()`继承CList不加锁，Operate读取count与并发PushQ/PopQ存在数据竞争候选。
- 此轮是理解深化，新增行覆盖0，未标记ObjectEngine/ObjectPlayer完成。


## 2026-12-11 03:10 UTC：WIL/WIX上游边界与渲染解码容量交叉核验

- `CWHWilImageData::SetIndex`不验证索引范围、偏移范围或文件剩余长度；`NewSetIndex`先读`pnPosition[dwIndex]`后判断索引上界，检查顺序错误，失败时索引字段已更新而旧图像指针可能残留。Load/NewLoad忽略WIX头、偏移表和WIL数据ReadFile的实际字节数；索引计数直接用于数组分配；WIX句柄以`if(hWixFile)`判断而非`INVALID_HANDLE_VALUE`；旧Load无条件SetIndex(0)，无空索引保护。新NewLoad成功路径未关闭hWixFile，句柄泄漏候选。
- WIL元数据结构含dwImageLength，但WHDX ToMem接口无源长度/目标容量参数；本轮未能证明上游长度字段在所有绘制调用中得到强制校验。RLE解码对源控制字、行头和run payload缺少显式缓冲边界契约。
- `WHWilTexture::CopyDataToSurface`按`lPitch`逐行写Surface，stride处理正确；但源RLE流无长度参数，Lock HRESULT不检查，Restore忽略复制函数错误并可能仍返回S_OK。
- `WHImage::XOptimize`每行临时WORD缓冲为`width*2`，而RLE字面段和透明段混合可使编码开销超过2 WORD/像素，存在容量不足候选；BMP辅助工具路径，与WIL运行时帧解码分开记录。
- 本轮新增源码行覆盖0，属于已读文件理解深化；WHDX仍待调用方全链路与像素语义表核验，不能标记理解完成。


## 2026-12-11 03:25 UTC：源码文件范围审计

- 固定仓库快照中`.cpp` 187个、`.h` 160个，共347个C++源码/头文件，全部已完整阅读（347/347）。其中理解待闭环3个：客户端`WHDXGraphic.cpp`；服务端`ObjectEngine.cpp`、`ObjectPlayer.cpp`。
- 其余70条未阅读记录全部经扩展名核验为IDE/构建元数据、图标位图光标、exe/obj编译产物，不是可读源码。审计JSON已逐项加`scope=excluded_non_source`及排除理由。它们不计源码阅读行数，但保留在仓库清单中。
- 本轮不新增源代码行覆盖，不将范围分类等同于理解完成。


## 2026-12-11：ObjectPlayer.cpp CM_DROPITEM缺失负载分支与6bit解码边界复核

- 固定源：`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`；复核2475–2506行；`LegendOfMir2_Server/Def/EnDecode.cpp`，SHA `dfe61f20ac882cb5fa17b432fcddf5481af818d0`，完整函数`fnDecode6BitBufA`。
- **新增确认的条件性栈数据泄露路径**：CM_DROPITEM声明未初始化的`char szDecodeData[16]`。当`lpProcessMsg->pszData`非空时，解码函数最多写入12字节，随后在返回位置写NUL；但当pszData为空时，代码只构造SM_DROPITEM_FAIL，仍无条件调用`fnEncode6BitBufA((unsigned char*)szDecodeData, ..., 12, ...)`，把该栈数组前12字节编码并随失败响应发给客户端。故无负载分支读取并外发未初始化栈内容；实际触发取决于CM_DROPITEM空负载是否可由消息入口到达，入口侧需继续核验。该结论限定于此分支，不泛化到所有丢弃请求。
- **纠正此前的缓冲区风险候选**：同一Operate中的CM_TAKEONITEM/CM_TAKEOFFITEM/CM_EAT/CM_DROPITEM调用`fnDecode6BitBufA(..., szDecodeData, 12)`；服务端解码实现返回的是实际写入字节数`nDestPos`，并在每次写入前检查`nDestPos >= nDestLen`。目标数组为16字节，故返回值范围0–12，随后写`szDecodeData[nPos]='\\0'`落在数组有效范围内。不能再把这些调用的终止符下标描述为已证实越界；剩余问题是业务层对解码后字段长度/格式的验证是否充分。
- 6bit解码还会在遇到小于0x3c的输入字符时将输出长度清零并退出；此后业务代码仍继续按字符串首字符或物品ID处理空串，需在各业务函数核验空串/短串防护。
- 本轮属于已完整覆盖文件的理解深化，**新增文件数0、新增行覆盖0**；ObjectPlayer.cpp仍保持understood=false，直到物品DB更新、装备校验、所有技能分支及状态时序完成闭环。


## 2026-12-11 本轮研究：CM_DROPITEM网络入口可达性复核与风险结论纠正

- 固定源码快照：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 实际读取并串联`SockMsg_GateComm.cpp`的ServerWorkerThread GM_DATA分支、`GateInfo.cpp`的HasCompletionPacket/ExtractPacket、`UserInfo.cpp`的ProcessUserMessage、`ObjectEngine.cpp`的AddProcess及`ObjectPlayer.cpp`的CM_DROPITEM处理。
- **纠正上一轮误报**：ServerWorkerThread在ExtractPacket返回的包尾写入NUL；GM_DATA对已登录用户调用ProcessUserMessage；该函数CM_DROPITEM分支始终传入`pszPacket + sizeof(_TDEFAULTMESSAGE)`，即使无业务负载，该值仍是指向包尾NUL的非空指针。AddProcess复制空串，玩家队列消费时pszData非空，解码输出长度0并将szDecodeData[0]置NUL。因此，之前关于“正常GM_DATA入口可令CM_DROPITEM的pszData为NULL并外发未初始化栈内容”的结论不成立，撤销该漏洞判断。
- **新增待核验风险**：GM_DATA分支调用ProcessUserMessage前未在该处检查外层nLength是否至少覆盖完整`_TDEFAULTMESSAGE`；ProcessUserMessage直接读取wIdent/nRecog等字段。需继续查找长度下限是否由其他协议层强制，并检查短包时completionPacket固定结构访问边界。当前只记录为风险候选，不定性为已证实漏洞。
- 本轮新增文件阅读0、行覆盖0；属于跨文件网络入口和负载所有权核验。常规源码完整阅读347/347，理解完成344/347，待理解3项不变。大文件覆盖不变：WHDXGraphic 6295/6295、ObjectEngine 3344/3344、ObjectPlayer 3211/3211。
- Android独立复刻可执行度仍为0%，无APK、模拟器截图或移动验收证据。


## 2026-12-11 本轮研究：ObjectPlayer装备槽边界与物品持久化

- 继续逐段重读ObjectPlayer.cpp 446–565、1285–1508、2380–2510，并核对UserInfo.cpp ProcessUserMessage、Protocol.h装备槽及物品结构声明。
- **新增已证实边界缺陷候选**：客户端CM_TAKEONITEM/CM_TAKEOFFITEM消息中的wParam经ProcessUserMessage原样传入玩家队列，ObjectPlayer将lParam2转WORD后直接作为wWhere索引。ServerGetTakeOnItem、ServerGetTakeOnGenItem和ServerGetTakeOffItem均直接访问`m_THumanRcd.szTakeItem[wWhere]`，未见索引范围检查；Protocol.h定义槽位0..8，数组为10项。输入wWhere>=10会越过该数组边界。需进一步评估结构后果与客户端/网关输入可达性，但索引可控链已闭合。
- CheckTakeOnItem在访问`g_pStdItemSpecial[lpTItemRcd->nStdIndex]`前未检查nStdIndex范围；记录是否安全取决于角色物品DB载入校验，待核验。
- UpdateItemToDB的THROW/PICKUP/UPDATE SQL格式参数映射均跳过`btValue[4]`并重复传入`btValue[5]`，导致物品属性列映射异常候选；仍需DB列与读取路径交叉验证。
- 新物品DB分支构造并填充`_TMAKEITEMRCD tMakeItemRcd`，但编码时传入的是`lpMakeItemRcd`，长度参数却为`sizeof(_LPTMAKEITEMRCD)`（指针typedef大小，而非结构体大小）；局部tMakeItemRcd未被编码。需继续核验DB接收端DB_MAKEITEMRCD2。
- 本轮新增文件阅读0、行覆盖0；属于ObjectPlayer既有完整覆盖文件的理解深化。常规C++统计仍347/347阅读、344/347理解、3待理解。大文件覆盖仍为WHDXGraphic 6295/6295、ObjectEngine 3344/3344、ObjectPlayer 3211/3211。


## 2026-12-11 本轮深化：物品DB协议两端核验

本轮继续沿固定快照读取并核对 GameSvr/ObjectPlayer.cpp、DBSvr/ServerCommSockMsg.cpp、DBSvr/ProcessDBMsg.cpp、GameSvr/UserInfo.cpp 和 Def/Protocol.h。没有新增源码文件阅读，新增理解证据来自跨服务进程协议和数据库读写链。

1. **DB_MAKEITEMRCD2长度不一致已闭环**：GameSvr新物品分支构造完整`_TMAKEITEMRCD tMakeItemRcd`，但编码调用传入`lpMakeItemRcd`，长度却是`sizeof(_LPTMAKEITEMRCD)`（指针大小）。Protocol.h在pack(1)下的_TMAKEITEMRCD为23字节。DBSvr/ServerCommSockMsg.cpp收到DB_MAKEITEMRCD2时分配23字节并解码完整结构；ProcessDBMsg.cpp随后将缓冲区解释成_TUSERITEMRCD再重组_TMAKEITEMRCD。因此发送端只编码指针大小、接收端按完整结构解码，且刚构造的tMakeItemRcd没有被编码。已升级为高置信协议序列化缺陷；运行时具体字段破坏程度尚未验证。
2. **btValue写入错位在GameSvr与DBSvr两端重复出现**：UpdateItemToDB的THROW/PICKUP/UPDATE活动SQL和DBSvr::MakeNewItem的INSERT都把FLD_VALUE5写成btValue[5]，FLD_VALUE6也写成btValue[5]，遗漏btValue[4]。DB读取端则将FLD_VALUE1..14顺序映射到btValue[0..13]。这能确认第五属性丢失、第六属性重复写入的持久化问题。
3. **VALUE14加载缺失**：DBSvr::GetHumanItemRcd分配新_TUSERITEMRCD后仅赋值btValue[0..12]，未给btValue[13]赋值，也没有整体清零；只有szPrefixName单独ZeroMemory。该记录后续可能携带未初始化的第14属性，需追踪其完整序列化和使用路径。
4. 装备槽wWhere越界链、标准物品索引上游校验仍保持上一轮状态。本轮新增文件阅读0、行覆盖0；理解深化有明确的DB发送/接收、SQL写入/读取证据。


## 2026-12-11 物品VALUE14缺失的跨进程传输链

进一步核对DBSvr/ProcessDBMsg.cpp的GetHumanItemRcd、GetLoadHumanRcd，GameSvr/SockMsg_DBSrv.cpp解码路径，以及ObjectPlayer.cpp::SendBagItems：
- 数据库表SQL明确包含FLD_VALUE14，创建/更新路径将其写自btValue[13]。
- 读取路径GetHumanItemRcd仅读取FLD_VALUE1至FLD_VALUE13，未读取FLD_VALUE14；分配_TUSERITEMRCD后也没有整体清零，btValue[13]保持未初始化。
- GetLoadHumanRcd对完整sizeof(_TUSERITEMRCD)做6-bit编码；GameSvr接收端按完整结构解码并入列表，故未初始化字节确实跨DBSvr→GameSvr传递。
- SendBagItems将该记录交给GetUpgradeStdItem构造客户端物品，再序列化_TCLIENTITEMRCD。已确认该未初始化字节到达客户端物品构造逻辑的输入，但尚未定位GetUpgradeStdItem实现，故不宣称客户端必然收到该字节或必然显示错误。
- 修正此前笔记中“读取VALUE1..14”的说法：实际仅读取VALUE1..13，VALUE14完全漏读；写入侧VALUE5/VALUE6仍存在btValue[5]重复映射。

本轮新增源码文件阅读0、覆盖行0；完成了DB物品记录的DB读取→进程间编码→GameSvr解码→客户端物品构造链核验。


## 2026-12-11 物品VALUE14与客户端输出的边界澄清

本轮新增核验GameSvr/Handler_Item.cpp（SHA 535128404c6e7c95ab5963425b03ad5d3feedfb1），确认活动CStdItemSpecial::GetUpgradeStdItem仅读取武器btValue[0..7]，防具/饰品btValue[0..4]，不会读取btValue[13]，也不会将其复制到_TCLIENTITEMRCD。因此，先前“VALUE14未初始化可能影响客户端可见字段”的推测撤回：没有证据表明该字节进入客户端物品结构。

但VALUE14仍存在明确的持久化风险：DBSvr::GetHumanItemRcd漏读FLD_VALUE14，导致新分配_TUSERITEMRCD的btValue[13]未初始化；该完整结构跨进程传到GameSvr。GameSvr::UpdateItemToDB的THROW/PICKUP/UPDATE SQL均将lpMakeItemRcd->btValue[13]写入FLD_VALUE14。因此数据库加载后若物品被拾取、丢弃或更新，未初始化字节可能被写回数据库，破坏VALUE14。运行时写入值尚未实测。

进一步确认VALUE5/VALUE6错位会影响属性重建：活动GetUpgradeStdItem武器分支读取btValue[4]作为MAC低字节加成、btValue[5]作为AC高字节加成；但SQL把FLD_VALUE5与FLD_VALUE6都写自btValue[5]，因此btValue[4]无法正确持久化，重载后属性可能发生变化。

装备槽消息链精确为：客户端_TDEFAULTMESSAGE.wParam → CUserInfo::ProcessUserMessage的AddProcess lParam2 → CPlayerObject::Operate转WORD → ServerGetTakeOn/OffItem的wWhere。Protocol.h有效常量0..8，数组szTakeItem[10][12]，但入口到写数组均未见范围检查；wParam>=10可触发越界访问。标准物品nStdIndex风险仍属于上游数据完整性候选，尚未证明客户端可控。

本轮新增普通源码文件阅读0，行覆盖0；深化既有物品数据库与装备消息路径理解。ObjectPlayer.cpp继续保持understood=false。


## 2026-12-11 Gate→GameSvr网络包边界核验

新增跨文件核验ThreadFuncForComm.cpp、GateInfo.cpp、UserInfo.cpp与Protocol.h：GateInfo::HasCompletionPacket只检查已缓存字节数是否达到header+nLength，不校验GM_DATA的最小业务负载长度；ServerWorkerThread将GM_DATA包体直接传给CUserInfo::ProcessUserMessage，而ProcessUserMessage无长度参数，入口立即按_TDEFAULTMESSAGE读取多个字段。故短于_TDEFAULTMESSAGE的GM_DATA包会令处理逻辑读取协议有效负载之外的数据。是否可由客户端端到端触发仍取决于Gate前置服务器是否有严格校验，本轮尚未核验，不能直接定性远程漏洞。

另发现ExtractPacket把完整包复制到completionPacket[DATA_BUFSIZE]，调用方无条件在返回的packet末尾写NUL；当包长度恰为DATA_BUFSIZE时，NUL写到数组下标DATA_BUFSIZE，越界1字节。HasCompletionPacket只按bufLen与nLength判断，当前未见更小的包长上限；需继续核实DATA_BUFSIZE定义及Gate上游限制，暂记边界候选。

ProcessUserMessage对物品/聊天等命令将_TDEFAULTMESSAGE之后的地址作为字符串负载传给AddProcess，未传实际长度，依赖ExtractPacket在完整包末尾追加NUL；因此短包与缺失默认消息头的情况尤其需要在Gate入口统一拒绝。

本轮未新增文件完整阅读或连续行覆盖；完成网络包接收、协议头长度和业务消息解析之间的跨文件调用链核验。


## 2026-12-11 GameGate→GameSvr端到端包长链复核（风险修正）

继续读取并串联GameGate/ClientSockMsg.cpp、ThreadFuncForMsg.cpp与GameSvr/SockMsg_GateComm.cpp、GateInfo.cpp。关键修正：GameSvr的GM_DATA入口确实未检查nLength>=sizeof(_TDEFAULTMESSAGE)，ProcessUserMessage也没有长度参数；但标准客户端入口GameGate::ProcMakeSocketStr只在正数nLength>=sizeof(_TDEFAULTMESSAGE)时才构造转发消息。短于默认结构的正数负载不会进入会话发送缓冲区，ThreadFuncForMsg也就不会把它转发给GameSvr。因此此前短GM_DATA读取风险在标准客户端→GameGate→GameSvr链路上未证实外部可达，不能作为远程漏洞报告。保留ProcessUserMessage接口缺少长度契约这一内部防御性缺陷。

独立边界候选：GameSvr::GateInfo::ExtractPacket按header.nLength复制包体，ServerWorkerThread随后无条件在packet末尾写NUL；DATA_BUFSIZE=8192，接收缓冲区允许占满8192字节，HasCompletionPacket只按header+nLength判断。若packetLen恰为8192，NUL写入completionPacket[8192]之外，越界1字节。还需核对header长度字段类型/符号、对端包长控制及Gate对端可信边界，暂记高精度边界候选，不宣称已实测触发。

同时发现GameGate::ProcReceiveBuffer把残留字节和新接收数据合并到固定szBuff[DATA_BUFSIZE]，其复制操作包含nLen+1字节，累计长度/残包边界值得单独检查；本轮尚未完成证明，保持待核验。

本轮新增源码文件完整阅读0，连续行覆盖0；完成端到端调用链核验和上一轮短包可达性结论修正。


## 2026-12-11 DATA_BUFSIZE固定缓冲区终止符越界复核

Def/ServerSockHandler.h明确DATA_BUFSIZE=8192。GameGate/ClientSockMsg.cpp::ClientWorkerThread以8192字节Buffer提交WSARecv，完成后无条件写buf[dwBytesTransferred]=NUL；当WSARecv恰好返回8192时，写入下标8192，越界1字节。随后ProcReceiveBuffer也把接收长度与残留长度合并，向固定szBuff[8192]执行nLen+1字节memmove；nRecv=8192且无残留时同样复制8193字节，有残留时边界更紧。未发现接收长度预留NUL空间的检查。属于源码可证明的边界越界候选，未做运行时触发验证。

GameSvr侧也存在相同模式：completionPacket[8192]接收ExtractPacket结果后，无条件在packet末尾写NUL；packetLen恰为8192时越界1字节。是否可由Gate对端构造到该长度还要核验消息头定义与发送侧限制。

风险修正：GameSvr::ProcessUserMessage短包缺少长度参数这一接口缺陷仍存在，但GameGate/ClientSockMsg.cpp::ProcMakeSocketStr只会转发nLength>=sizeof(_TDEFAULTMESSAGE)的正数负载，短正数包在标准客户端入口不会进入GameSvr；故不报告为已证实外部可达漏洞。

源码证据SHA：ClientSockMsg.cpp 909963c13bf33fe41c1b3ef7dc8c04fe29f825d2；GameSvr/SockMsg_GateComm.cpp 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b；GameSvr/GateInfo.cpp b03512a96b5e6e0f41c02bb3a561a2993d06689e；Def/ServerSockHandler.h 859ef3f2702f1ac83ffa283b46fa368f0057d529。


## 2026-12-11 对象可见性列表析构与节点分配失败核验

新增交叉核验ObjectEngine.cpp 1–130、1000–1135、1260–1605，以及Def/List.h、Def/_OrzEx/list.h：UpdateVisibleObject/Item/Event各自new包装对象后调用CWHList::AddNewNode；三个new结果未检查，AddNewNode返回值也未检查。CWHList::AddNewNode用GlobalAlloc分配节点后未检查NULL即解引用，分配失败可直接空指针访问；若节点插入失败，调用方也没有释放刚创建的包装对象。

析构所有权进一步闭环：CWHList::~CWHList调用Clear，但Clear只释放链表节点GlobalAlloc块，不释放lpData。CCharObject::~CCharObject显式遍历并delete m_xVisibleObjectList中的CVisibleObject，却没有释放m_xVisibleItemList的CVisibleMapItem和m_xVisibleEventList的CVisibleEvent；当对象销毁时这些列表仍有条目，包装对象泄漏。正常SearchViewRange离开视野路径会delete对应包装对象，因此限定为销毁时仍留存的条目。m_xCacheObjectList保存的是借用的CCharObject*，只清节点、不delete目标对象则是正确的非拥有语义。

本轮核验行段：ObjectEngine.cpp 1–130、1000–1135、1260–1605；无新增连续行覆盖，仍在深化对象队列/视野/实体生命周期闭环。


## 2026-12-11 00:45 UTC：ObjectEngine 可见性列表所有权复核

源文件：`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）；链表模板：`LegendOfMir2_Server/Def/List.h`（SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`）。

1. `CWHList<T>::AddNewNode` 的 `GlobalAlloc` 结果未经检查，紧接着解引用写入数据，内存耗尽时存在空指针解引用。
2. `UpdateVisibleObject`、`UpdateVisibleItem`、`UpdateVisibleEvent` 均新建对应包装对象后写入字段，再调用链表AddNewNode；没有检查AddNewNode返回值。普通new的失败语义依赖编译配置，待核验。
3. 正常 `SearchViewRange` 视野退出路径会delete三类包装对象并移除节点。析构路径则不同：`CCharObject::~CCharObject` 只显式释放 `CVisibleObject`；`CWHList::~CWHList -> Clear -> RemoveNode` 只释放节点，不释放 `lpData`。因此在可见物品/事件列表尚有元素时直接销毁角色对象，会遗留 `CVisibleMapItem`/`CVisibleEvent` 包装对象。此项限定为对象提前销毁/异常退出路径，不描述为每次视野更新必然泄漏。

本轮只深化理解，不增加首次阅读文件数或大文件连续行覆盖；该大文件仍保持待理解状态，直到对象生命周期与调用方销毁时序进一步闭环。


## 2026-12-11 后续：玩家派生类析构与召唤物裸指针列表

- `ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）全文件核验未发现 `CPlayerObject` 自定义析构函数；两个构造函数均调用 `Constructor()`。玩家对象析构时会走基类 `CCharObject::~CCharObject`，因此基类仅显式delete可见角色包装对象、物品/事件列表只清节点的差异同样适用于玩家对象。
- `CPlayerObject::Run` 对 `m_xSlaveObjList` 只移除已死亡、Ghost或主人关系不符的节点；召唤时保存 `CCharObject*` 裸指针并设置被召唤对象的 `m_pMasterObject`。该列表当前按非拥有型引用处理；对象最终销毁者尚待追踪，不能仅凭删除列表节点推断对象泄漏。
- 此次为已阅读文件的跨文件生命周期深化，不增加首次阅读量或大文件行覆盖。


## 2026-12-11 后续：SearchViewRange清理阶段与召唤物双向裸指针

参考源码固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

- `CCharObject::SearchViewRange` 对可见角色/物品/事件列表先清零可见标记，再按地图扫描更新标记；后续清理阶段负责对消失项发送通知、delete包装对象并移除链表节点。正常离开视野路径因此会回收包装对象；析构函数未覆盖物品/事件包装对象的缺口只在对象销毁时列表仍有残留项才成立。
- `CPlayerObject::Run` 的 `m_xSlaveObjList` 只持有并检查 `CCharObject*`；无效关系时仅移除节点。主人与召唤对象分别保留对方的裸指针关系。仅凭这两个文件无法确定召唤实体的真正销毁者，因此不下UAF/泄漏结论，后续需追踪地图实体删除与怪物生命周期入口。
- 无新增连续行覆盖；此记录用于约束风险定性和明确后续跨模块追踪目标。


## 2026-12-11：GameProc.cpp 中段补读，完整行覆盖闭合

参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
文件：`LegendOfMir2_Client/GameProcess/GameProc.cpp`，SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，共4208行。

本轮补读此前缺失的连续区间：2401–2700、2701–3000、3001–3300、3301–3600、3601–3900，共1500行。结合此前已核验的1–2400和3901–4208，当前GameProc.cpp完整行覆盖为1–4208/4208。此项更新的是大型文件专项覆盖；不据此自动增加常规理解完成数量。

本轮新增理解要点（仍需与网络协议、窗口及角色模块交叉验证）：
1. `CommandAnalyze` 与 `RenderMapTileGrid` 提供调试视图开关：网格、地砖、Obj1/Obj2、阻挡点、FPS、天气/雾及状态显示；渲染调试叠层直接读取地图瓦片/Cell数据并按视口偏移换算屏幕矩形。
2. `DefMainWndProc` 将Win32定时器、鼠标/键盘、控件输入和Socket事件分派到各自处理函数；Socket事件再交给客户端Socket对象。
3. `OnMessageReceive` 对文本消息使用`!`、`#`、`*`分隔/确认语义；`OnSocketMessageRecieve`先解码`_TDEFAULTMESSAGE`，再按`wIdent`分派角色属性、背包、装备、地面物品、地面魔法、天气、组队/行会等消息。
4. `ProcessDefaultPacket`处理`SM_DISAPPEAR/SM_CLEAROBJECT`，清理角色动作队列并按角色性别删除对应Actor/NPC；`ProcessPacket`再将普通动作包分派给主角或其他Actor队列，并在缺失Actor时根据FEATURE创建角色/NPC/怪物实例。
5. `OnSvrMsgNewMap`更新主角瓦片坐标、视口起点、地图数据及光照；`OnSvrMsgLogon`创建主角、设置地图处理器并发起背包查询。至此，登录进入地图后的部分初始化链有了更完整的客户端证据。

待核验风险点（本轮只记录代码路径，不直接定性为可远程利用问题）：
- `SM_DROPITEM_FAIL`分支结束后没有`break`，会继续执行`SM_DURACHANGE`分支；需结合服务端发包字段确认实际副作用。
- `SM_SENDUSEITEMS`和`SM_DURACHANGE`使用消息字段作为装备数组下标，当前分支未见范围检查；需核对服务端合法槽位及数组维度。
- `SM_DELITEMS`解码物品索引后，终止符位置使用了此前物品名称解码的`nPos`，而不是索引解码返回值；需结合最大名称长度和解码函数边界进一步确认是否构成越界写。
- 多处6-bit解码结果被直接用于数组终止符下标；需统一核对`fnDecode6BitBuf`的返回值契约是否保证严格小于目标容量。

本轮首次补齐GameProc.cpp大文件专项的中间缺口；完整行覆盖由部分区间提升至4208/4208。理解状态仍为“部分理解/待跨模块闭环”，不将全行覆盖等同于完全理解。


## 2026-12-11 后续交叉核验：可见性包装对象与异步消息载荷分离

固定参考版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新核验 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）和 `GameSvr/Def/List.h`（SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`）：
- `CWHList<T>` 是非拥有型通用链表：`Clear/RemoveNode`只释放GlobalAlloc节点，不释放`lpData`。因此包装对象的释放责任必须由调用方明确承担。
- `SearchViewRange` 对三类可见包装对象采用标记→地图扫描→消失项清理的流程。角色/物品/事件包装对象在正常离开视野时均有显式delete；事件分支先移除链表节点再delete包装对象，物品分支先delete包装对象再移除节点。两者都没有把被引用的地图实体本身delete。
- 新核验 `CCharObject::AddProcess`（ObjectEngine.cpp 1067–1100）：将`pCharObject`和`lParam1..3`按值存入`_TPROCESSMSG`队列；只有`pszData`会另行分配并复制。因此RM_ITEMHIDE/RM_HIDEEVENT入队时传递的是底层地图物品/事件指针，而不是刚被释放的可见性包装对象指针。由此撤销“释放包装对象可能直接使这些消息队列悬空”的猜测；底层地图实体指针的有效期仍需结合地图事件/物品删除路径核验。
- 析构差异仍成立：`CCharObject::~CCharObject`只显式释放可见角色包装对象；列表模板析构只清节点，所以若角色对象析构时可见物品/事件包装对象仍残留，仍存在泄漏路径。正常视野清理会回收，不将其描述为常态泄漏。
- `AddProcess`中的`new _TPROCESSMSG`结果有NULL检查；但`pszData`二次分配结果没有检查，且`memlen`长度/队列所有权需另行核验，暂不扩展定性。

本轮为既有大文件的调用链深化：新增源码文件首次阅读0，新增连续行覆盖0；ObjectEngine理解状态仍为待闭环，不增加全仓库理解完成数。服务端全量研究仍未启动。


## 2026-12-11 00:53 UTC：ObjectEngine异步消息队列载荷与清理语义继续核验

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新读取 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）的1000–1185行及1185–1620行，复核 `UpdateProcess`、`UpdateDelayProcessCheckParam1`、`AddProcess`、`AddDelayProcess` 和 `SearchViewRange`：

1. `AddProcess`将 `pCharObject`、`lParam1..3`按值写入`_TPROCESSMSG`，不会复制这些指针指向的实体；只有`pszData`另行分配并复制。因此RM_ITEMHIDE/RM_HIDEEVENT队列载荷是底层地图物品/事件裸指针，实体必须至少存活到消息消费或取消。
2. `UpdateProcess`并非执行队列消息，而是删除当前队列中所有`wIdent`相同的消息，保留其他消息，再重新调用`AddProcess`入队。延迟队列的`UpdateDelayProcessCheckParam1`按`wIdent+lParam1`双键取消旧项，再调用`AddDelayProcess`。
3. `AddDelayProcess`与`AddProcess`一样保存实体指针，不复制实体；两者的`pszData`分配均未检查NULL，分配失败后memmove可能崩溃。普通AddProcess仅在`!m_fIsGhost`时入队，AddDelayProcess没有相同Ghost条件。
4. 当前已读区间尚未定位真正弹出并执行`m_ProcessQ/m_DelayProcessQ`的消费循环，也未定位地图物品/事件实体销毁的完整调用链。因此不能判断裸指针载荷是否会在消费前失效，不下UAF结论。
5. `SearchViewRange`物品超时分支直接delete`_TOSOBJECT`包装节点并从地图格链表移除，没有显式delete`pOSObject->pObject`（CMapItem实体）。实体是否由其他容器/定时清理器拥有仍未知。

本轮新增完整阅读文件0、连续行覆盖0；属于ObjectEngine既有行段的消息队列语义深化。C++专项历史统计不变（347/347阅读、344/347理解）；ObjectEngine仍待生命周期闭环，服务端全量研究未启动。


## 2026-12-11 后续：ObjectEngine战斗消息延迟与召唤物死亡解绑交叉核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增读取 `GameSvr/ObjectEngine.cpp` 1600–2500、2850–3344，及 `GameSvr/ObjectMonster.cpp` 1–500；并复核 `ObjectPlayer.cpp` 相关构造/能力更新区段。

1. `CCharObject::RunTo`按方向预检查连续2格，骑马时3格；随后统一进入`RunXY`，由地图`MoveToMovingObject`完成占位移动，成功后更新逻辑坐标并`AddRefMsg(RM_RUN,...)`。步行`WalkXY`还先检查门事件并可能排入`RM_DOOROPEN`。这补充了服务端移动权威规则，与客户端Actor步行/跑步长度相互印证。
2. `CCharObject::_Attack`命中后对目标调用`AddDelayProcess(pObject, RM_STRUCK,..., (LONG)this,...,550)`；非玩家目标还额外调用目标自身`AddProcess(...RM_STRUCK...)`。因此队列不只是保存地图物品/事件指针，也保存攻击者对象裸指针（作为lParam），延迟消费时攻击者生命周期同样需要保证。当前未定位队列消费函数，仍不能判断实际失效风险。
3. `CMonsterObject::MakeClone`将克隆的`m_pMasterObject`设为原怪物的主人，并在主人可转成`CPlayerObject`时将克隆指针加入玩家`m_xSlaveObjList`；然后复制能力、状态、目标、最后攻击者和方向。列表仍是引用关系，未见由该列表拥有/释放克隆实体。
4. `CMonsterObject::Die`先根据`m_pExpHitterObject`及其主人结算经验，再执行掉落，之后将自己的`m_pMasterObject=NULL`，最后调用`CCharObject::Die()`。这确认主人解绑发生在基类死亡流程之前；但玩家列表节点何时移除、实体何时真正析构，仍要追踪Ghost和地图对象回收。
5. `ObjectEngine.cpp` 2850–3344主要覆盖魔法区域效果及Socket发送封包，并未找到`m_ProcessQ/m_DelayProcessQ`实际消费循环。Socket发送把消息复制到发送缓冲队列，和对象处理队列是不同队列，不能混淆。

本轮没有新增完整阅读文件或连续行覆盖；新增的是服务端移动规则、延迟战斗消息载荷、克隆与死亡解绑时序理解。仍不下UAF结论。C++专项历史统计维持347/347阅读、344/347理解；大文件专项状态不变，服务端全量任务仍未启动。


## 2026-12-11 后续：拾取地图物品时消息载荷与实体释放顺序核验

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
读取 `GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）1–510行，交叉复核 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）消息入队语义，以及 `Def/List.h`（SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`）非拥有链表语义。

1. `CPlayerObject::PickUp()`拾取金币成功分支：先从地图移除`pMapItem`，再`AddRefMsg(RM_ITEMHIDE, 0, (int)pMapItem, x, y, NULL)`，随后立即`delete pMapItem`。
2. 普通物品拾取成功分支：完成数据库/物品记录更新后，同样先排入带有`(int)pMapItem`的`RM_ITEMHIDE`引用消息，再立即`delete pMapItem`。这证明消息载荷中保存的地址在消息消费前已被释放；是否形成实际UAF，取决于RM_ITEMHIDE消费者是否解引用该参数，必须找到消费者确认。至少可确定该指针不能再被安全地当作有效CMapItem对象使用。
3. 这也解释了为何不能仅凭AddRefMsg复制消息结构就判断安全：复制的只是指针数值，不是对象本身。旧Delphi注释版本也呈现先SendRefMsg后Dispose(pmi)的相同顺序，说明是移植自旧客户端/服务端语义的遗留行为，但不构成安全证明。
4. `CMonsterObject::Die()`的经验分支存在另一待核验异常：当`m_pExpHitterObject`是怪物且其`m_pMasterObject`非空时，代码dynamic_cast到`CPlayerObject*`后未检查结果即调用`CalcGetExp/GainExp`。若主人允许是非玩家怪物，该分支可能空指针解引用；需核验召唤物主人类型不变量。
5. `CWHList::AddNewNode`对GlobalAlloc结果无NULL检查的结论由原始List.h 1–90行再次确认；链表Clear/RemoveNode只释放节点，不释放lpData，仍属非拥有型容器。

本轮新增首次阅读文件0、此前文件补充阅读区间ObjectPlayer.cpp 1–510（与既有覆盖可能重叠，暂不计入新增完整覆盖）；新增理解：拾取路径在排队RM_ITEMHIDE后立即释放地图物品实体。此为明确的生命周期顺序问题，但在找到RM_ITEMHIDE消费代码前，不将其标记为已证实UAF。C++专项总数保持历史口径347/347阅读、344/347理解。


## 2026-12-11 复核修正：RM_ITEMHIDE载荷并非已证实UAF

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮交叉读取：
- `GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：`_TPROCESSMSG`将lParam1..3作为DWORD数值保存，pCharObject才是独立对象指针。
- `GameSvr/ProcessMonster.cpp` SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`：Ghost怪物超过3分钟后由AI线程delete并从刷新列表移除。
- `GameSvr/ProcessEvents.cpp` SHA `b93f190dab2ad7f4d05df2d3b02f8024a9ddd744`：关闭事件延迟5分钟后delete；HolySeize列表只保存怪物引用。
- `Def/Queue.h` SHA `bfaeba74c3e6903312b8b3730527319302050da3`：PushQ/PopQ加锁，队列保存BYTE*。
- `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：AddRefMsg向附近玩家队列投递；SearchViewRange在可见物品消失时将旧CMapItem地址作为RM_ITEMHIDE的lParam1。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：RM_ITEMHIDE消费者只把lParam1作为SM_ITEMHIDE封包数值字段发送，不解引用为CMapItem。因此PickUp先排队再delete pMapItem，单就此消费路径不是已证实UAF；撤回上一条中对该路径的UAF候选暗示。该地址更像网络对象标识，仍需核验客户端解释。

新风险线索：
1. SearchViewRange物品超时分支delete `_TOSOBJECT`包装节点并移除节点，但未显式delete底层CMapItem；疑似实体泄漏，需确认所有权。
2. AddRefMsg缓存附近玩家裸指针500ms，复用时只检查Ghost、地图和坐标；需追踪玩家退出/析构是否清空其他对象缓存。
3. ProcessMonster删除Ghost怪物时，需确认地图、玩家召唤物列表、目标/攻击者指针及可见性列表是否已解绑。
4. ProcessEvents延迟删除事件时，需核验角色可见事件包装列表是否先行清除。

本轮首次阅读文件0，新增完整行覆盖0；新增的是消息消费者与实体生命周期的跨文件闭环。风险定性以本次修正为准。


## 2026-12-11：实际队列消费路径定位及裸指针解引用边界

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
读取/复核：
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，2080–2320、2260–2700、3035–3125、3180–3211。
- `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，1138–1225、1535–1605及全文件符号定位。
- `GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`，队列及缓存成员。
- `GameSvr/ProcessMonster.cpp` SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`，怪物Ghost回收。

### 关键新证据
1. 已定位真正消费点：`CPlayerObject::Operate()`先消费`m_DelayProcessQ`，再消费`m_ProcessQ`。到期前的延迟消息重新入队；已消费消息最后delete消息结构，并释放其pszData。
2. 延迟`RM_STRUCK`分支直接调用`lpProcessMsg->pCharObject->AddRefMsg(...)`，因此该pCharObject不是单纯网络标识，而是会被解引用的攻击者对象指针。
3. 延迟`RM_DELAYMAGIC`把`lParam3`转为`CCharObject*`并调用目标对象方法、读取其坐标，属于第二种会解引用的裸指针载荷。
4. 普通队列大量动作广播（RM_TURN/RM_WALK/RM_RUN等）会读取`pCharObject`的灯光、外观、状态和对象类型。故队列对象指针有效期必须覆盖每个接收玩家的消费时刻。
5. 已核实`RM_ITEMHIDE`只将lParam1数值封入SM_ITEMHIDE；`RM_HIDEEVENT`也只把lParam1数值封入SM_HIDEEVENT，均不在这些case中解引用对应实体指针。此前关于RM_ITEMHIDE的修正同样适用于该消费分支。
6. `CCharObject::AddRefMsg`缓存附近玩家裸指针500ms；缓存刷新时Clear旧链表节点并从地图格扫描重建，缓存复用时先读取`pCharObject->m_fIsGhost`，之后才检查地图指针/坐标。是否会悬空取决于玩家对象是否可能在缓存窗口内被立即析构，以及退出流程是否先使其Ghost或清理缓存。当前未读完用户退出/析构调用链，不定性为UAF。
7. `MakeGhost`先设置Ghost标志和时间，再调用`Disappear`从地图移除对象并广播消失；怪物AI线程在Ghost超过3分钟后delete怪物。这个顺序为常规怪物引用提供了回收缓冲，但仍需确认延迟消息最大存活时间、玩家退出回收路径和跨线程同步。

### 当前风险定性
- `RM_STRUCK`的攻击者裸指针和`RM_DELAYMAGIC`的目标裸指针确实会被解引用；这是已证实的生命周期约束，不等于已证实UAF。需把消息最大延迟、Ghost/析构时间和对象类型逐一闭环。
- `AddRefMsg`缓存裸指针存在潜在失效窗口，但尚无证据证明玩家在500ms内可直接析构，暂列待核验。
- `RM_ITEMHIDE/RM_HIDEEVENT`地址载荷在对应消费case中仅作为网络标识数值使用，不应标为该处UAF。

本轮新增完整阅读文件0，新增连续行覆盖0；新增专项成果是队列消费调用链及裸指针实际解引用位置。全仓库阅读/理解计数不变。

## 2026-12-11：消息载荷进一步分类及缓存引用的析构边界

固定参考源码：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
本轮复核：
- GameSvr/ObjectPlayer.cpp SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162，2050–2265、2600–3035、3035–3211。
- GameSvr/ObjectEngine.cpp SHA 528852b610026b1a718c7427f510c9d2015885a8，1138–1225、65–105。
- GameSvr/ObjectPlayer.h（本轮读取类声明）。
- GameSvr/ObjectMonster.cpp SHA a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874，70–145。
- GameSvr/ProcessMonster.cpp SHA e2e77e5e43c071bff4c65f2e05b91d63836fff37，Ghost回收循环。

### 新增证据与风险分类
1. RM_MAGICFIRE消费分支把lParam3作为DWORD原样编码发给客户端，不将其转成服务端角色对象解引用。因此CPlayerObject::SpellXY调用AddRefMsg(RM_MAGICFIRE,...,(LONG)pTargetObject,...)时，即使目标实体随后销毁，该消费分支本身也只是发送数值地址；不能把它与RM_DELAYMAGIC的真实对象访问混为一谈。
2. RM_STRUCK与RM_STRUCK_MAG消费分支不同：当pCharObject非空时会读取其HP、MaxHP、外观与状态并调用GetFeatureToLong()，是真正的对象解引用。RM_STRUCK延迟消息链需要确保攻击者对象在接收玩家消费时仍有效。
3. RM_DELAYMAGIC消费时将lParam3转成CCharObject*，调用GetMagStruckDamage、读取坐标/名称/类型，并可能再次向目标排队RM_MAGSTRUCK。这同样是真实解引用路径。
4. RM_TRANSPARENT延迟消费时通过pCharObject调用MagMakePrivateTransparent，也是实际解引用路径。
5. RM_MAGSTRUCK延迟分支会把原消息的pCharObject重新传给AddProcess，随后普通队列RM_MAGSTRUCK消费还会读取其HP/MaxHP/外观/状态。因此这一链条跨越延迟队列与普通队列，攻击者对象需要存活到第二次消费完成，而不只是第一次出队。
6. CCharObject::~CCharObject当前可见实现只遍历并释放m_xVisibleObjectList中的包装对象；没有看到它清空m_ProcessQ、m_DelayProcessQ或其他角色的m_xCacheObjectList。ObjectPlayer.h未声明~CPlayerObject，ObjectPlayer.cpp未找到自定义析构实现。该观察只说明本轮所读析构实现未显示这些清理动作；玩家对象池/退出复用机制仍未查完，不能据此断言队列消息必然泄漏或UAF。
7. AddRefMsg的附近玩家缓存是非拥有型裸指针列表。刷新时Clear()仅释放链表节点后重扫地图；复用时先解引用缓存指针读取m_fIsGhost，然后才检查地图和坐标。若接收玩家可在缓存有效期内被直接析构且没有先从缓存地图视野中失效，这会形成潜在悬空引用；需要追踪玩家断线/踢出/对象池回收的精确时序。
8. MakeGhost先设置Ghost标记、时间，再从地图移除并广播消失；怪物AI回收线程在3分钟后delete Ghost怪物。尚未证明所有跨玩家延迟队列的消息最大寿命都短于该保留期，也尚未核验玩家队列消费与怪物AI销毁之间是否有全局锁/引用计数。因此不把三分钟缓冲当作安全证明。

### 当前结论
- 已证实真实对象解引用：RM_STRUCK、RM_STRUCK_MAG、RM_DELAYMAGIC、RM_TRANSPARENT。
- 已证实数值地址转发而非服务端解引用：RM_MAGICFIRE、RM_ITEMHIDE、RM_HIDEEVENT对应消费分支。
- RM_MAGSTRUCK存在延迟→普通队列的二段传递，延长了对象有效期约束。
- 缓存与队列均有裸指针风险面，但对象池/断线回收同步关系尚未闭环；当前没有足够证据宣布已证实UAF。

本轮新增完整阅读文件0，新增可计入的连续行覆盖0；新增的是消息类型逐项消费语义和两段式消息生命周期理解。


## 2026-12-11：WHDXGraphic DirectDraw初始化与Surface锁定缺陷审计

固定参考：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
源码文件：LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp，SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e，6295行。
本轮复核区间：472–636、637–937、1530–1723、1724–1984、5986–6295。

### 已证实的错误检查缺陷
1. CWHDXGraphicWindow::CreateDXG()主Surface初始化处（约579行）写成 if ( FAILED(hr == CreatePrimarySurface()) )。这里先计算hr == CreatePrimarySurface()，得到bool，再传给FAILED；不是检查CreatePrimarySurface返回的HRESULT。由于bool为0或1，FAILED(bool)恒为false，因此CreatePrimarySurface失败不会被这个条件正确识别，后续仍会执行UpdateBoundsWnd以及可能的D3D设备创建。应为 if ( FAILED(hr = CreatePrimarySurface()) )。这是静态代码层面可直接确认的错误；实际运行表现尚未做复现。
2. CreateDXG()在DirectDraw创建成功后，若SetCooperativeLevel、SetDisplayMode、主Surface创建或QueryInterface/设备创建失败，多条路径直接return E_FAIL，没有统一释放此前已成功创建的COM对象。调用方是否随后DestroyDXGObjects需结合调用链确认；不能直接定性为必然泄漏，但存在部分初始化失败清理不对称风险。
3. DestroyDXGObjects()在释放Direct3D device前，如果Release()返回引用计数仍大于0会直接return E_FAIL；这会提前退出，后面的Surface、D3D、DD及字体释放不会执行。若存在外部持有COM引用，这会导致部分清理被跳过；需要验证调用方是否重试或处理该状态。

### Surface绘制与锁定约束
4. DrawWithImage()和DrawWithImagePerLineClipRgn()调用m_pddsBackBuffer->Lock(...)时忽略HRESULT，只检查ddsd.lpSurface。若Lock失败但结构体中残留/未初始化字段，后续逻辑不应依赖该指针；应先判断Lock返回值。
5. 两个函数在lpSurface == NULL时直接return FALSE，没有调用Unlock。若Lock实际上成功而返回描述异常，这条路径会留下未配对的Lock；但因Lock HRESULT被忽略，具体可达条件仍需运行环境验证。更稳妥的实现应只在Lock成功后进入统一Unlock清理路径。
6. DrawWithImage()用ddsd.lPitch >> 1计算16位像素行跨度，符合以WORD寻址的意图；逐像素循环对源像素0作透明跳过。DrawWithImagePerLineClipRgn()则按行memcpy，未执行同样的透明色跳过；这是两种API的语义差异，需由调用者保证该路径使用不含透明孔洞的数据，不能当作同一绘制函数的等价替代。
7. DrawWithImageForCompMemToMem()对压缩行数据使用0xC0/0xC1/0xC2/0xC3控制码并按行游标解码，裁剪分支有多处游标和宽度累计逻辑。本轮只抽查开头，尚未对所有边界条件（行宽溢出、控制码截断、源缓冲区长度）完成审计，不做越界结论。
8. Present()在DDERR_SURFACELOST时分别调用Front/BackBuffer Restore，但忽略两次Restore的返回值，然后继续循环或返回之前Blt结果；需核验后续帧是否一定重建Surface内容和Clipper。当前列为设备丢失恢复健壮性问题，不等于已证实崩溃。

### 对Android复刻的架构启示
- 原版渲染窗口集中持有DirectDraw、Direct3D、Front/Back/Z Surface；图像绘制函数在BackBuffer上执行，最后由Present复制/翻转到前台。
- Android移植可采用单GPU渲染窗口，但应保留“资源解码/绘制命令→统一目标缓冲→Present”职责边界；不能将每个资源图像都独立创建窗口或Surface。
- Surface丢失恢复、锁定/解锁配对和部分初始化回滚必须纳入资源设备生命周期管理。

本轮新增完整文件阅读数0（该文件已有6295/6295历史覆盖）；新增连续行覆盖0。本轮新增的是对初始化、设备销毁、锁定和Present路径的缺陷审计。尚未做Windows运行复现或Android实现验收。


## 2026-12-11（续）：WHDXGraphic 压缩图像与阴影绘制路径

继续复核固定版本 WHDXGraphic.cpp（SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e），本轮读取/复核行段1985–4400，重点覆盖 DrawWithImageForComp、DrawWithShadowABlend、DrawWithImageForCompClipRgnColor 等路径。此处属于已完整覆盖文件的深入理解，不增加完整阅读文件数或连续行覆盖数。

### 解码格式与职责
- 压缩像素流按扫描行组织：每行先读取一个WORD行长度，后续以控制字区分透明跳过段（0xC0）、普通像素复制段（0xC1）、两种着色/染色段（0xC2、0xC3）。每行末尾额外跨过行分隔WORD；绘制端依据裁剪窗口跳过前部扫描行和行内像素。
- 普通段通过memcpy复制源WORD；染色段按Surface像素格式掩码提取RGB通道，将源像素亮度比例乘到目标染色值；阴影/混合路径还读取目标BackBuffer像素并按bOpa执行逐通道混合。
- 这证明WIL/WIX图像解码后的压缩像素缓冲并非普通连续RGBA位图；Android资源层必须保留行目录/控制码语义，或在解码阶段可靠展开成等价像素/遮罩，不能把压缩WORD流直接当作宽高矩形像素数组上传纹理。

### 本轮确认的风险边界
- 这些绘制API只接收WORD*，没有显式源缓冲区字节数/WORD数参数；循环读取行长度、控制字、段长度及像素时无法在函数内部验证截断数据。它们依赖上游提供结构完整、长度可信的解码缓冲区。若未来Android实现复用此格式，应由解码器携带并检查总长度、行数、每行长度和段长度，避免越界读取。
- 多个函数调用BackBuffer->Lock时忽略HRESULT，并在lpSurface为空时直接返回而未统一Unlock；这是重复出现的资源配对/错误处理模式。不能仅凭源代码断言一定发生锁泄漏，因为具体是否成功锁定需要看Lock返回值；实现时应检查HRESULT并采用RAII或单出口Unlock。
- DrawWithShadowABlend的阴影轮廓由压缩流中的非透明段生成，49/50等shadow type决定斜投影或矩形投影坐标变换；类型48直接跳过。bBlend控制直接写入阴影色或读取BackBuffer并按不透明度混合。
- 本轮没有证明压缩流中存在可被外部输入控制的恶意长度，也没有做资源文件模糊测试，因此不把“缺少长度参数”升级为已证实越界漏洞。

### Android移植要求补充
1. 解码产物需要显式表达每帧/每行边界，或在CPU端一次性展开为紧凑RGBA/索引+调色板+透明掩码。
2. 染色/阴影不应在每个像素重复走浮点通道比例计算；可将原语义转成GPU shader参数或预计算查找表，但需用原版截图做像素级回归。
3. Surface锁定生命周期对应Android的纹理更新/渲染线程同步；所有更新应进入单一渲染线程，避免资源线程直接改写正在绘制的纹理。

待继续：4401–5768灰度、透明混合和内存目标路径；并回看WHDXGraphic头文件及调用者以闭合缓冲区长度、像素格式和调用语义。本轮新增完整阅读文件0，新增连续行覆盖0。


## 2026-12-11（续）：灰度处理与离屏压缩图像展开

继续核验原始客户端 `WHDXGraphic.cpp`（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）4401–5768行。该区间属于已完整覆盖文件的深入分析，本轮新增完整文件阅读0、连续覆盖0。

### 新确认的图像处理职责
- `DrawWithImageForCompClipRgnGray`（约4401–4699）在BackBuffer上解码压缩扫描行，并在像素级执行灰度/颜色映射；0xC0段作为透明空白跳过，0xC1为普通像素段，0xC2/0xC3仍执行两种选色映射。
- `DrawWithGrayBackBuffer`（5060–5099）直接锁定BackBuffer，对固定矩形 `{0,0,800,500}` 原位逐像素灰度化。它不是压缩图像解码器，而是对当前画面缓冲做后处理。矩形固定值是否与所有显示模式匹配，需结合初始化显示尺寸/调用点核验，暂不定性越界。
- `DrawWithImageForCompColorToMem`（5126–5425）和`DrawWithImageForCompToMem`（5430–5739）不触碰DirectDraw Surface，而是把压缩WORD流按`rcWanted`展开到调用者提供的`pwDst`。输出是紧凑的16位像素矩形，行跨度使用目标矩形宽度；0xC0透明段被明确写成WORD 0，普通段复制像素，C2/C3段做颜色比例变换。前者的`wColor==0`分支采用灰度变换，非零则以指定颜色为基色做染色；后者保留双选色控制码语义。
- 这进一步确认引擎至少有三类不同目标：屏幕BackBuffer、离屏内存像素块、以及对现有BackBuffer的全画面后处理。Android复刻的渲染接口应把目标缓冲作为显式参数/目标对象，而不是把所有绘制函数硬编码为直接写屏幕。

### 输入契约与风险
- 两个`*ToMem`函数验证矩形坐标非负、right>=left、bottom>=top以及`pwDst != NULL`，但没有检查`pwSrc != NULL`，也没有源WORD总长度和目标缓冲容量参数。函数内部因此无法验证压缩行目录、控制字/段长度是否截断，也无法证明调用者分配的目标缓冲至少为`(right-left)*(bottom-top)`个WORD。当前证据说明函数依赖调用者提供可信且尺寸匹配的缓冲区；是否可由不可信资源触发越界，仍需沿调用点与资源解码分配逻辑核验。
- `DrawWithGrayBackBuffer`同样忽略Lock HRESULT，且lpSurface为空直接return而未走Unlock；这是前面多种绘制API中反复出现的锁定错误处理模式。只有确认Lock成功后再使用Surface指针，并保证单出口Unlock，才可建立明确的配对约束。
- 灰度与染色运算重复按像素提取通道、计算比例，且部分路径使用浮点运算；Android侧可以将其转换为shader或查找表，但必须保持原版16位掩码、通道位移、透明像素规则和取整行为，不能简单套用通用RGBA灰度公式。

### 后续闭环
继续读取`DrawWithABlendForIntersectCompData`及后续交叠混合函数（从5769行起），并追踪上述两个ToMem函数的调用者，核实目标缓冲分配尺寸和源压缩流长度由谁保证；随后回查显示尺寸设置，确认800×500灰度后处理矩形是否为硬编码假设。


## 2026-12-11 本轮研究：WHDX交叠混合与Direct3D设备枚举生命周期

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮实际重新读取：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 5769–6295行及1–100行；SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，文件6295行。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h`，SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`，核对设备信息结构及窗口成员。

### 新增分析结论
1. `DXG3DDeviceEnumCallback`先以全局计数器`g_bNumDevices`索引固定数组`g_stDXGEnumDeviceInfo[_MAX_DEVICES]`，再清零并写入设备信息；在该索引操作前没有看到`g_bNumDevices < _MAX_DEVICES`检查。若枚举回调次数超过容量，存在数组越界写风险。是否可达取决于驱动/设备枚举结果及宏容量，尚无运行时复现。
2. 同一回调在判断`dwNumModes==0`之前就为`pDeviceInfo->pddsdModes`分配数组；零模式分支直接返回且不释放该数组，也不增加设备计数。若随后另一个回调复用同一槽位，旧指针会被覆盖；若枚举结束，该槽位也不进入按有效设备计数的后续处理。确认存在零模式设备路径时的分配泄漏候选。
3. `DXGEnumDisplayModeCallback`每收到一种显示模式，就分配更大的数组、复制旧内容、释放旧数组，再写入新模式；没有检查`new[]`结果。分配失败时随后`memcpy`会使用空指针。该路径同时具有逐次扩容导致累计复制量约为O(n²)的性能特征，模式数量通常有限，主要记录为失败路径健壮性问题。
4. `DrawWithABlendForIntersectCompData`把源/目标矩形分别裁剪后求交，按交集面积分配两个临时WORD缓冲，再将压缩图像展开、逐像素混合并回写BackBuffer。代码未检查两次`new[]`结果，也忽略BackBuffer Lock的HRESULT；若`lpSurface`为空则直接返回而未走统一Unlock。源/目标交集在坐标变换正确时应具有相同宽高，循环用源交集尺寸索引目标临时缓冲，隐含依赖这一几何不变量；仍需用边界用例验证负坐标、部分裁剪及交叠矩形。
5. Present遇到`DDERR_SURFACELOST`时分别调用前后缓冲`Restore()`，但不检查恢复结果，随后仍以原始Blt的`hr`作为返回值；恢复失败不会被直接反馈给调用方。Android对应实现应将Surface/纹理失效视为资源生命周期事件，恢复失败时触发重建或明确错误状态。

### 本轮统计边界
- 新增完整源码文件阅读：0。
- 新增首次连续行覆盖：0；上述行段属于此前已完整覆盖的WHDXGraphic.cpp复核。
- 常规理解统计不增加；WHDXGraphic.cpp仍未标记理解完成。
- Android独立复刻可执行度仍为0%，本轮没有APK、模拟器、截图或移动验收。

### 后续
- 追查设备枚举调用方如何清理`g_stDXGEnumDeviceInfo`中的模式数组，核实零模式分支泄漏是否被外层清理覆盖。
- 用几何边界样例验证`DrawWithABlendForIntersectCompData`的源/目标交集尺寸不变量及回写坐标。
- 回查WHDX头文件及调用者，补齐ToMem目标缓冲分配容量与资源帧长度的契约。


## 2026-12-11 复核修正：WHDX设备枚举的清理边界

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。本轮重新读取5986–6295行，核验`DXGDriverEnumCallbackEx`、`DXGEnumDisplayModeCallback`与`DXG3DDeviceEnumCallback`，修正风险定性：

1. **零模式设备的分配泄漏尚不能定性为确定泄漏。** 设备回调为全局设备槽位分配`pddsdModes`，若筛选后`dwNumModes==0`则提前返回且不增加`g_bNumDevices`。外层`DXGDriverEnumCallbackEx`在`EnumDevices`返回后只释放局部驱动信息的模式数组；全局设备数组是否有其他统一清理路径尚未查明。因此暂记“槽位分配未在当前回调释放，需追踪全局数组生命周期”。
2. **设备枚举数组越界是条件性静态风险。** `DXG3DDeviceEnumCallback`先索引`g_stDXGEnumDeviceInfo[g_bNumDevices]`，没有先检查`g_bNumDevices < _MAX_DEVICES`；实际越界还取决于可枚举设备数量是否超过容量，需继续查数组定义、计数器初始化和调用路径。
3. **显示模式扩容缺少显式失败处理。** `DXGEnumDisplayModeCallback`对`new DDSURFACEDESC2[n+1]`没有显式处理分配失败。C++默认new失败通常抛出异常，不应未经编译配置核实就描述为必然NULL解引用。
4. `DXGDriverEnumCallbackEx`在`EnumDisplayModes`失败后仍继续qsort并枚举设备，未依据失败状态中止。
5. `Present()`在SurfaceLost后调用两次Restore但不检查结果，也不在本次调用内重新Blt；返回的是原始Blt HRESULT，下一帧才可能重试。

本轮新增完整源码文件阅读0；新增首次连续覆盖0（5986–6295此前已有完整覆盖，本轮为复核）。


## 2026-12-11：PlayerObject槽位复用与Gate重连边界补充核验

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

在上轮核对PlayerObject数组槽位后，本轮继续读取：
- `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`；
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`；
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`；
- `GameSvr/SockMsg_DBSrv.cpp` SHA `4620b39f686b840d3dc2b2699454b556471de7b6`；
- 另抽查ObjectPlayerClone、ObjectPlayerAdmin、ObjectPlayerSaid、ProcessUserHuman、ProcessMonster、GameSvr主程序及配置等文件中的相关字段引用。

### 新确认事实
1. `CGateInfo::OpenNewUser`从`g_xUserInfoArr`取得空UserInfo槽位后，明确将该槽位的`m_pxPlayerObject=NULL`，并将`CUserInfo::m_bEmpty=false`。因此UserInfo槽位可在断线后重用，但这不会自动回收之前关联的PlayerObject槽位。
2. `CUserInfo::CloseUserHuman`尾部将`CUserInfo::m_bEmpty=true`，但保留`m_pxPlayerObject`指针；下一次OpenNewUser才将UserInfo指针清空。它仍未重置PlayerObject自身的`m_bEmpty`。
3. 两条`LoadPlayer`路径在取得PlayerObject空槽后都将`CPlayerObject::m_bEmpty=false`并设置`m_pUserInfo=pUserInfo`。本轮抽查的GateInfo、UserInfo、ProcessLogin、SockMsg_DBSrv、玩家管理/聊天/克隆、怪物调度和GameSvr主程序相关文件，没有找到将PlayerObject的`m_bEmpty`恢复为true的赋值；但尚未逐字扫描服务端全部182个C/C++/头文件，因此结论范围仍是已检查调用路径，不声称全仓库穷尽。
4. Gate异常断开处理把UserInfo标记为空并从在线列表移除，移除玩家地图对象，但未走`CloseUserHuman`保存/清理流程，也未见设置PlayerObject的`m_fIsAlive=false`或空槽标志。随后新连接可复用同一个UserInfo槽并把`m_pxPlayerObject`清空，而旧PlayerObject仍保留指向该UserInfo槽的`m_pUserInfo`裸指针。这意味着UserInfo槽复用后，旧PlayerObject的反向指针可能指向“已被新会话占用的UserInfo对象”。目前尚未沿所有读取`m_pUserInfo`的代码证明可触发跨会话误读/写入，故列为高优先级悬空语义/跨会话引用风险，不能直接定性为已复现UAF（底层UserInfo数组对象本身并未析构）。
5. `SockMsg_DBSrv.cpp`在数据库加载完成后通过UserInfo的`m_pxPlayerObject`调用`MakeFeature/Initialize`并设`m_fIsAlive=TRUE`，说明登录完成后的玩家激活依赖当前UserInfo持有的PlayerObject指针；需继续追踪Gate重连与旧对象异步消息交错时的状态隔离。

### 更新后的判断
- PlayerObject数组容量10000，槽位可用性由`CPlayerObject::IsEmpty()`即自身`m_bEmpty`决定；目前已检查的创建路径置false，正常登出和Gate断线路径均未见对应置true。因此槽位持续占用并最终耗尽仍是高置信问题，但“整个服务端无任何复位点”尚未通过全量扫描证明。
- Gate断线不仅可能遗留PlayerObject槽位，还可能让旧PlayerObject保留指向可复用UserInfo槽位的反向裸指针。需要沿`CCharObject::m_pUserInfo`全部使用点、对象调度及消息队列继续验证。

本轮仍是既有文件的交叉深化：新增完整源码文件阅读0、首次连续行覆盖0，不改变客户端审计计数。


## 2026-12-11：旧PlayerObject反向UserInfo指针的实际解引用面

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮继续追踪上一轮发现的Gate断线后`CPlayerObject::m_pUserInfo`可能指向可复用UserInfo槽位的问题。新增读取与核验：
- `GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：基类`CCharObject`持有`CUserInfo* m_pUserInfo`。
- `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：`CCharObject(CUserInfo*)`构造时直接保存传入指针；析构函数只清理可见对象包装节点，没有重置/解绑`m_pUserInfo`。多处战斗/装备路径经该指针访问UserInfo；`CCharObject::SendSocket`在3260–3262行读取UserInfo的Gate索引、用户索引、socket，并在3312–3313行通过UserInfo的Gate指针投递发送缓冲。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：`CPlayerObject::Operate()`入口仅检查`m_pUserInfo`非空，随后读取/修改UserInfo技能状态；其普通消息处理包含背包、丢弃物品等直接调用`m_pUserInfo`的路径。文件中还大量通过该指针读取角色记录、装备、魔法、Gate和网络会话字段。
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：Gate异常断线分支将UserInfo置空、从地图移除旧PlayerObject，但没有同步清除旧PlayerObject的`m_pUserInfo`，也没有将该PlayerObject自身的`m_bEmpty`复位。
- `GameSvr/ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6`确认`m_bEmpty`是PlayerObject自身字段；`Global.h` SHA `c81a2afa5beb627ee6ee1c01a63315ac58206f40`声明全局静态数组。

### 结论更新
1. 先前的“旧PlayerObject可能保留指向被新会话复用UserInfo槽的指针”已从单纯字段残留提升为**可确认的危险解引用面**：该指针不是只用于调试/标识，CPlayerObject业务方法会大量解引用它，并可读写账号角色状态、物品/技能数据及Gate网络会话字段。若旧PlayerObject在UserInfo槽被新会话占用后仍有任何Operate/战斗/延迟消息/发送路径执行，就可能把旧角色操作映射到新会话UserInfo，或向新会话Gate/socket发送数据。
2. 目前仍不能断言该跨会话影响已经实际触发：本轮尚未证明Gate断线后旧PlayerObject是否还会被调度执行，以及哪些旧队列消息可在槽位复用后到达。应将其标为高严重度、触发条件待验证的跨会话状态混淆/错误会话投递风险，而不是已复现漏洞。
3. `CPlayerObject::Operate()`的非空检查无法防御此问题，因为旧指针仍指向有效的静态UserInfo数组地址；槽位被新会话复用后，指针地址仍有效但语义已变成另一个用户会话。
4. 槽位耗尽问题仍维持高置信：PlayerObject槽位由自身`m_bEmpty`控制，已检查的LoadPlayer置false；正常登出与Gate异常断线未见置true。当前未扫描全仓库所有服务端源文件，仍不宣称绝对不存在其他复位调用。

本轮新增完整源码文件阅读0、首次连续行覆盖0；属于既有大型文件及断线处理代码的跨文件深化。需要下一轮追查PlayerObject的调度入口、Gate异常断线后的队列处置和旧对象活性状态。


## 2026-12-11：ProcessUserHuman调度与Gate断线并发窗口

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮继续追踪旧PlayerObject在Gate断线后是否仍会被执行，读取：
- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`；
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`；
- `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`；
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`；
- `GameSvr/MainWndProc.cpp` SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`；
- `GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`。

### 调度链闭环
1. `Global.cpp`定义`g_xUserInfoArr(10000)`与`g_xPlayerObjectArr(10000)`。
2. `ProcessUserHuman()`循环遍历`g_xUserInfoList`；对列表中`m_btCurrentMode == USERMODE_PLAYGAME`的UserInfo调用`pUserInfo->Operate()`。
3. `CUserInfo::Operate()`先使用`m_pxPlayerObject`进行视野刷新/昼夜变化检查，最后调用`m_pxPlayerObject->Operate()`。此函数本身没有检查`m_bEmpty`，也没有对UserInfo整个操作过程加锁。
4. Gate异常断线位于IOCP的`ServerWorkerThread()`：对匹配Gate的UserInfo先Lock，仅将`m_bEmpty=true`后Unlock；随后从地图移除PlayerObject，再将该UserInfo从`g_xUserInfoList`摘除。它没有调用`CloseUserHuman()`。
5. `CGateInfo::OpenNewUser()`通过`g_xUserInfoArr.GetFreeKey()`寻找空槽，然后Lock该UserInfo，重设socket、`m_pxPlayerObject=NULL`、Gate指针、模式等字段并置`m_bEmpty=false`，最后Unlock。GetFreeKey的槽位判断来自IsEmpty；该分配扫描与列表调度之间没有在本轮看到统一互斥协议。

### 风险定性修正
- 上一轮“旧PlayerObject断线后会持续被ProcessUserHuman调度”的表述不能成立为常态：断线处理会把其UserInfo从`g_xUserInfoList`移除，因此在摘除完成后的后续正常循环中，旧UserInfo不再由该调度器遍历。这显著收窄了跨会话风险窗口。
- 但存在需要重点验证的并发竞态：`ProcessUserHuman`读取列表节点、检查模式并进入`CUserInfo::Operate`时，IOCP线程可并发把该UserInfo标空、摘除列表；`CUserInfo::Operate`没有持有UserInfo锁，也不检查`m_bEmpty`。与此同时，`OpenNewUser`只在重置UserInfo字段时短暂持锁，而没有等待已进入的旧Operate完成。因此，若新Gate连接在旧Operate尚未退出时复用同一个静态UserInfo槽，旧调用栈可能在字段已被重写后继续访问新的`m_pxPlayerObject`或会话数据。具体表现可能是空指针访问、对新玩家对象执行一次旧周期调度，或通过新会话字段发送数据；是否可达取决于线程交错，需要运行时/完整线程模型进一步验证。
- 这不是传统UAF：UserInfo是静态数组对象，地址未释放；核心是无生命周期隔离/无操作期同步导致的槽位复用竞态（stale logical identity / cross-session state race）。
- Gate异常断线时只在置空标志的短临界区内加锁，随后才移除地图实体与在线列表节点；OpenNewUser的GetFreeKey扫描是否也与所有断线线程/登录线程串行，需要继续审计。
- 正常登出`CloseUserHuman`会在尾部将UserInfo标空并设置PlayerObject的`m_fIsAlive=false`，但依然没有重置PlayerObject的`m_bEmpty`。Gate异常断线则既未走该完整清理流程，也未设置`m_fIsAlive=false`。两条路径需分开分析。

### 当前可确认与待验证边界
- 可确认：常规调度入口仅从`g_xUserInfoList`进入；Gate断线分支移除节点；`CUserInfo::Operate`无锁且不检查空槽标志；OpenNewUser重置槽位字段时持有锁，但没有可见的“等待旧Operate结束”协议。
- 高优先级竞态假设：旧Operate与断线/槽位复用交错，导致旧调用栈观察到新UserInfo会话字段。尚未有动态复现，不定性为已触发漏洞。
- 待追：`InitializingServer`启动的ProcessUserHuman线程数量/退出顺序；UserInfo数组GetFreeKey实现的线程安全性；所有调用Operate的入口；Gate重连及多worker并发对列表的保护；PlayerObject m_fIsAlive在各断线/登出路径的状态差异。

本轮新增完整源码文件阅读0、首次连续行覆盖0；属于既有服务端文件的调度链和并发时序深化。


## 2026-12-11：UserInfo调度并发的容器级证据与Gate遍历错误

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增核验文件：
- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`（完整123行）；
- `GameSvr/GameSvr.cpp` SHA `ae2e86f52de8aef3b8f902a70bbb868106c86234`（完整293行）；
- `GameSvr/MainWndProc.cpp` SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`（完整相关启动/停止路径）；
- `GameSvr/ThreadFuncForComm.cpp` SHA `667520ee9586d177922d42f536e508470a7b7da8`（完整30行）；
- `Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`（完整258行）。

### 进一步确认
1. `CWHList<T>`的链表结构没有启用线程同步：类中`CRITICAL_SECTION m_cs`被注释；构造/析构中的初始化和销毁被注释；`AddNewNode`、`RemoveNode`、`Clear`、`FindData`等方法的Enter/LeaveCriticalSection也均被注释。因此`g_xUserInfoList`在玩家处理线程遍历、Gate IOCP线程摘除/插入时没有容器级互斥保护。此证据使先前的“并发窗口”从仅基于调用点未加锁，提升为**链表本身明确无锁**。
2. `ProcessUserHuman`对`g_xUserInfoList`执行GetHead/GetData/Operate/GetNext；Gate worker对同一链表RemoveNode；新登录流程可能AddNewNode。无锁并发下，不仅存在UserInfo字段复用竞态，还存在链表节点释放后遍历线程继续访问节点、前后指针读写竞争的结构性风险。是否具体触发取决于线程交错，但容器实现没有提供保护。
3. `ProcessUserHuman`中遍历`g_xGateList`的循环有一个明确迭代器错误：取得`pListNode = g_xGateList.GetHead()`后，循环末尾却执行`pListNode = g_xUserInfoList.GetNext(pListNode)`，而不是`g_xGateList.GetNext(pListNode)`。当两个链表节点布局/生命周期不一致时，会从错误链表读取next，可能导致Gate遍历遗漏、越界访问已释放节点或循环异常。这是静态代码缺陷；尚未运行复现。该问题与UserInfo槽复用竞态分开登记。
4. `MainWndProc.cpp`显示Start Service只创建`InitializingServer`初始化线程；它加载地图、命令并连接DB，不是`ProcessUserHuman`启动点。Stop Service仅设置`g_fTerminated=TRUE`，立即调用`UnInitializingServer`和`UnInitAdminCommandList`，没有等待初始化线程退出的显式同步。本轮尚未找到ProcessUserHuman的创建点，说明需要继续检查Server/IOCP其它目录，而不是推测线程数量。
5. `ProcessUserHuman`本身在`g_fTerminated`时调用在线用户CloseUserHuman并摘除节点后退出；但该线程何时启动、是否与IOCP worker并发、退出前是否join，尚未从当前已读文件确认。

### 风险分层
- **确认的实现事实**：CWHList关键临界区代码全部注释；ProcessUserHuman和Gate断线代码并发读写同一在线列表；Gate列表循环错误地用UserInfo列表取Next。
- **高优先级风险推断**：在线列表遍历期间节点被其他线程释放，可能导致无效节点访问；UserInfo槽在旧Operate退出前被复用，可能造成跨会话字段混用。需要动态测试/完整线程启动链进一步确认。
- **待验证**：ProcessUserHuman线程的启动位置、worker线程数量、退出等待；Gate list具体维护路径；上述错误循环的实际运行影响。

本轮对`ProcessUserHuman.cpp`、`GameSvr.cpp`、`MainWndProc.cpp`、`ThreadFuncForComm.cpp`、`List.h`完成完整文件读取，但这些文件此前是否已在审计JSON中计为read需以JSON为准，本轮不擅自增加审计计数。首次连续行覆盖仅对原本未覆盖区间计数，未对审计记录重算，因此总新增完整阅读数不在此处宣称。服务端全量逐文件研究尚未启动。


## 2026-12-11：IOCP worker数量、静态槽分配器与Gate断线入口复核

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮完整读取/复核：
- `Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`（81行）；
- `Def/ServerSockHandler.cpp` SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`（285行）；
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`（246行）；
- `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`（257行）；
- `GameSvr/Global.h` SHA `c81a2afa5beb627ee6ee1c01a63315ac58206f40`（85行）。

### 新确认事实
1. `ServerSockHandler.cpp::CreateIOCPWorkerThread(int nThread)`读取`SYSTEM_INFO.dwNumberOfProcessors`，创建`processor_count * nThread`个`ServerWorkerThread`。`InitServerSocket`在非异步socket路径调用`CreateIOCPWorkerThread(1)`，因此该监听服务配置的IOCP worker数为逻辑处理器数（仍需把GameSvr具体监听初始化调用点完全闭合，不能泛化为所有服务线程）。每个worker句柄创建后立即CloseHandle，但线程继续运行；这不等于线程被停止或等待。
2. `ServerWorkerThread`实际定义在`GameSvr/SockMsg_GateComm.cpp`。它在同一IOCP上处理Gate连接的收发完成事件；多个worker可能同时处理不同Gate连接。Gate异常断线分支会遍历`g_xUserInfoList`、标空匹配用户并RemoveNode，确认链表无锁风险确实跨IOCP worker与ProcessUserHuman线程。
3. `CStaticArray<T>::GetFreeKey()`没有任何锁或原子操作。它读写共享`m_nCursor`并调用元素`IsEmpty()`，而`OpenNewUser`是在调用GetFreeKey之后才对选中的UserInfo加锁。因此多个IOCP worker可以同时观察到同一空槽并返回相同index；元素锁并没有保护“查找+占槽”这一完整事务。该并发重复分配风险为源码直接支持的高优先级竞态假设。
4. `GetFreeKey`成功时只执行`m_nCursor++`，没有将游标规范化到合法范围；第二轮循环上界为`m_nCursor`而不是`m_nSize`。游标在反复复用第二轮空槽后可能超过数组长度；当数组再次满载且没有空槽时，第二轮可能读取`m_pElements[m_nSize]`及更高越界位置，而不是安全返回-1。这是条件性静态越界风险，尚未动态复现。触发需要游标累计超过容量且扫描时槽位全部占用。
5. `ServerWorkerThread`对GM_DATA先调用`IsEmpty()`，再读取模式、socket并处理消息；这几个操作不是一个完整的锁保护区。GM_CLOSE直接写模式并加入登录退出链表，也没有在该分支对UserInfo加锁。后续需核对这些字段与ProcessUserHuman/CloseUserHuman的同步契约。

### 线程模型当前可证范围
- IOCP worker创建数：在`InitServerSocket`使用`nThread=1`时等于系统处理器数；GameSvr监听socket调用点尚需补齐。
- AcceptThread由`InitThread(AcceptThread)`创建，创建成功后立即CloseHandle；AcceptThread循环Accept并把Gate socket关联到IOCP。
- ProcessUserHuman的创建点仍未定位，不能报告其线程数。
- 多个IOCP worker可并发执行Gate处理；链表本身无锁，GetFreeKey本身无锁，OpenNewUser仅对选中元素短暂加锁，未覆盖分配事务。

### 风险分级
- 确认：GetFreeKey无同步；锁发生在分配之后；IOCP worker数按CPU数乘nThread创建；ServerWorkerThread在IOCP worker中处理Gate消息。
- 高优先级并发假设：多个worker并发OpenNewUser时重复分配同一空槽；槽位游标竞争；UserInfo链表并发修改。
- 条件性静态越界：m_nCursor超过m_nSize且数组满载时，GetFreeKey第二轮越界读。
- 待验证：GameSvr监听初始化调用点、ProcessUserHuman启动位置、服务停止时IOCP/AcceptThread/ProcessUserHuman的退出与join顺序。

本轮没有更新常规审计JSON；统计仍按原文件记录。此次是既有服务端源码的线程模型与槽分配器专项深化，不能把重读文件数算作新增完整审计文件。服务端全量逐文件研究仍未启动。


## 2026-12-11：槽位分配器边界复核与登录路径交叉核验

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新逐行核验`Def/StaticArray.h`（81行）、`Def/ServerSockHandler.cpp`（285行）、`GameSvr/ProcessLogin.cpp`（完整文件）、`GameSvr/MainWndProc.cpp`（281行）、`GameSvr/GameSvr.h`（205行）及`GameSvr/Global.h`（85行）。

### 修正与新增结论
1. 对`GetFreeKey`游标越界风险做了逐步状态推演：容量N，游标初始0；前N次从第一段找到空槽时游标可升到N。此后如果从第二段（0..N-1）找到已释放槽，每次仍只做`m_nCursor++`，不把游标限制在N以内。游标一旦变为N+1，而数组又没有空槽，第二段条件`nFind < m_nCursor`会让nFind走到N，访问`m_pElements[N]`，越过最后一个合法元素。确认这是**有明确可达状态序列的条件性越界读缺陷**，并非仅凭抽象可能性；尚未动态运行复现。
2. `ProcessLogin.cpp::LoadPlayer`也使用同一`g_xPlayerObjectArr.GetFreeKey()`分配玩家对象槽；先GetFreeKey，之后才对选中PlayerObject Lock并置`m_bEmpty=false`。因此无锁扫描/占槽窗口不仅存在于UserInfo的Gate OpenNewUser，也存在于PlayerObject登录分配；多个处理线程若并发进入LoadPlayer，可能选中同一空PlayerObject槽。实际调用线程与并发度还需沿DB回包/登录处理路径继续追踪。
3. `LoadPlayer`在UserInfo的`m_pxPlayerObject`和模式字段更新上，一处路径先锁UserInfo再赋值，另一处重载版本没有先锁UserInfo；两种重载需要分别核对调用方，不能将其视为统一安全路径。
4. `MainWndProc.cpp`中Start Service调用`InitDataInDatabase`后创建`InitializingServer`线程；该函数只加载地图、命令、连接DB。它不调用`InitServerSocket`，当前已检查范围内也未创建`ProcessUserHuman`。因此服务启停界面与实际GameSvr监听/玩家处理线程启动仍有代码缺口；不能把初始化线程误认为主循环线程。
5. `InitServerSocket`在IOCP模式下固定调用`CreateIOCPWorkerThread(1)`，然后创建AcceptThread。IOCP worker数为系统逻辑处理器数；但GameSvr具体哪个函数调用`InitServerSocket`仍未定位。前轮“每个GameSvr监听服务都已确认按CPU数创建worker”的措辞应限定为该函数自身行为，不应推断未定位调用点。

### 当前风险状态
- 确定实现缺陷：GetFreeKey的游标不封顶，第二段扫描边界使用游标而非数组容量；存在可达越界读状态序列。
- 高优先级并发风险：UserInfo与PlayerObject两类静态池均先无锁找空槽、后锁定元素，未形成原子分配事务。
- 待验证：LoadPlayer具体并发调用入口、GameSvr InitServerSocket调用点、ProcessUserHuman启动点、停止服务的线程等待/IOCP关闭顺序。

本轮是既有文件的专项深化，不改变常规审计JSON的425 read / 422 understood / 70 pending统计；不增加首次阅读行覆盖。服务端全量逐文件阅读仍未启动。



## 2026-12-11：WHDX设备枚举容量与零模式资源泄漏闭环

固定参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮专项核验：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，复核1–130、570–635、5650–5785、5986–6295；
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h` SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`，完整246行；
- `LegendOfMir2_Client/WindHorn/WHEngine.h` SHA `c7caa5f9bad12f3e09fec8a6918f034d54ea3401`，确认`_MAX_DEVICES=10`。

### 新确认的设备枚举缺陷
1. 设备全局数组为`g_stDXGEnumDeviceInfo[_MAX_DEVICES]`，容量10；`DXG3DDeviceEnumCallback`在写入`g_stDXGEnumDeviceInfo[g_bNumDevices]`之前没有容量检查。如果枚举到第11个满足模式筛选条件的设备，将写数组边界之外。风险依赖设备枚举结果，但容量和缺少检查均为源码直接证据。
2. 零模式资源泄漏路径闭环：回调先为`pDeviceInfo->pddsdModes`分配数组，筛选后若`dwNumModes==0`就直接返回，不增加`g_bNumDevices`。而`FreeDXGEnumModeResources`只遍历`0..g_bNumDevices-1`释放数组，因此该槽位分配的缓冲不会被统一清理；后续回调重用同一槽并`ZeroMemory`还会覆盖旧指针。该泄漏路径由分配、提前返回和清理范围三段代码共同支持。
3. `DXGDriverEnumCallbackEx`在`EnumDisplayModes`失败后仍继续qsort和EnumDevices，错误处理不完整；目前不直接定性为越界。
4. `Present()`遇到`DDERR_SURFACELOST`仅调用Front/BackBuffer的Restore，忽略恢复结果；随后返回原始`DDERR_SURFACELOST`，不会在本次调用中重新Blt。
5. `CreateDXG()`中的`FAILED(hr == CreatePrimarySurface())`是比较表达式误用，创建失败检查不成立。

### 风险归类
- 确认静态缺陷：零模式设备缓冲未进入统一清理计数，形成资源泄漏；CreateDXG检查表达式错误。
- 条件性边界风险：设备数量超过10且枚举到第11个合格设备时，固定数组越界写。
- 恢复语义问题：Present恢复后不在当前调用重试Blt，且忽略Restore结果。
- 未完成：DrawWithABlendForIntersectCompData的负坐标/部分裁剪几何推演；ToMem调用方容量契约追踪。

本轮是对已完整阅读的WHDXGraphic.cpp的专项深入，不增加完整文件阅读数或首次覆盖行数，不调整理解统计。WHDX仍为3个read-not-understood之一。


## 2026-12-11：WHDX设备枚举容量与离屏混合路径复核

固定客户端参考：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮读取/核验：
- `WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，重点复核1724–1900、4900–5065、5060–5200、5760–5990、5986–6295；
- `WindHorn/WHDXGraphic.h` SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`（246行）；
- `WindHorn/WHEngine.h` SHA `c7caa5f9bad12f3e09fec8a6918f034d54ea3401`（70行）；
- `WindHorn/WHWindow.cpp` SHA `a63279ee7e91559f58147035224beca0f1aa6705`（292行）。

### 新增确定证据
1. `WHEngine.h`定义`_MAX_DEVICES=10`；`WHDXGraphic.cpp`全局设备表为`g_stDXGEnumDeviceInfo[_MAX_DEVICES]`，计数为BYTE型`g_bNumDevices`。但`DXG3DDeviceEnumCallback`直接取`&g_stDXGEnumDeviceInfo[g_bNumDevices]`并ZeroMemory，没有在索引前检查`g_bNumDevices < _MAX_DEVICES`。如果枚举回调产生第11个有效设备，写入将越界。是否能在目标硬件驱动组合下枚举出超过10项尚未实测；这是有明确容量边界的条件性越界写风险。
2. 同一回调先给当前全局槽分配`new DDSURFACEDESC2[pDriverInfo->dwNumModes]`，再筛选该设备支持的显示模式；若筛选后`dwNumModes==0`，函数提前返回且不增加`g_bNumDevices`。下一个回调仍会复用同一索引并先`ZeroMemory`，覆盖上次分配的`pddsdModes`指针。由于`FreeDXGEnumModeResources`只按`bCnt < g_bNumDevices`清理已计数槽，这个未计数槽的数组可能丢失引用而泄漏。触发前提是某个设备有枚举到的driver mode、但过滤后没有兼容render depth，且后续仍有设备回调。
3. `DrawWithGrayBackBuffer`固定处理矩形`{0,0,800,500}`，而引擎默认屏幕尺寸在`WHEngine.h`为800×600。按默认配置它只灰化前500行，后100行不处理；若ResetDXG配置更小表面，固定范围还可能越界。当前未找到调用方和尺寸变化约束，故后者为条件性风险，前者是函数行为直接可见的尺寸不一致。
4. `DrawWithABlendForIntersectCompData`对源/目标矩形分别裁剪后，再分别转换到对方坐标系求交；两个交集均为同一屏幕交叠区在不同局部坐标系下的表示，故面积/宽高理论上应相同（仅平移差异）。但实现未检查`IntersectRect`返回值、未检查两次`new[]`分配结果，也忽略BackBuffer Lock HRESULT；若Lock后lpSurface为空直接return，未Unlock。仍需用负坐标、边缘相切、部分裁剪用例验证地址计算与解码长度契约。
5. `Present`遇到`DDERR_SURFACELOST`只调用两个Surface的Restore，然后下一轮并未重新执行Blt；循环条件只对`DDERR_WASSTILLDRAWING`重试，因此恢复后本次Present直接返回此前的SURFACELOST错误。恢复调用结果也未检查。此前“Restore后不重试Blt”的判断得到函数尾部确认。

### Android复刻启示
- 设备枚举数组应使用明确容量检查或动态容器，过滤失败路径必须释放临时mode数组；
- 灰度处理应从目标surface描述读取实际宽高与pitch，不能硬编码800×500；
- 混合离屏缓冲必须以交集实际宽高和源帧压缩流长度共同校验；
- Surface丢失恢复应在恢复成功后重新提交当前帧，锁定/解锁应由统一作用域管理。

本轮是WHDX已读大文件专项深化；首次覆盖行数为0，常规审计JSON未更新。客户端尚有3个已读待理解重点文件；服务端全量逐文件任务仍未启动。


## 2026-12-11：ObjectEngine消息队列析构与载荷缓冲生命周期

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 核验文件与结论
- `GameSvr/ObjectEngine.cpp`（3344行，SHA `528852b610026b1a718c7427f510c9d2015885a8`）：`CCharObject::~CCharObject`只在析构函数体内清理可见对象列表；两个消息队列是类成员，会在析构函数体结束后自动析构。
- `GameSvr/ObjectEngine.h`（SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`）：`m_ProcessQ`和`m_DelayProcessQ`均为`CWHQueue`。
- `Def/Queue.h`（SHA `bfaeba74c3e6903312b8b3730527319302050da3`）：`CWHQueue::~CWHQueue`调用`ClearAll()`；PushQ/PopQ分别用`CIntLock`包围Enqueue/Dequeue。
- `Def/_OrzEx/queue.h`（SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`）将队列建立在`CList<T>`之上。
- `Def/_OrzEx/list.h`（SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`）：`ClearAll`默认参数为`bClearData=true,bDeleteArray=false`，逐节点调用`CListNode<T>::Clear(false)`，其实现为`delete m_pData`，然后删除节点。
- `Def/_OrzEx/syncobj.h/.cpp`确认`CIntLock`基于CRITICAL_SECTION，Lock/Unlock为Enter/LeaveCriticalSection。

### 生命周期判断
1. 消息入队处使用`new _TPROCESSMSG`，并将`pszData`作为独立`new char[nLen]`分配。匹配删除路径显式释放载荷和消息结构体；但队列整体析构的`ClearAll`只删除队列元素指针所指的消息结构体，不会访问并释放结构体内部的`pszData`。因此若对象析构时仍有含载荷的消息留在队列，载荷缓冲会泄漏。
2. 队列以`BYTE*`存储`_TPROCESSMSG*`，默认清理最终执行`delete BYTE*`。分配类型与删除表达式静态类型不匹配，是未定义行为候选；尚未动态验证运行时表现。
3. `ClearAll`析构清理不经过`CWHQueue::Lock`。对象销毁必须先确保队列生产者/消费者停止；目前停机/对象销毁是否具备该同步屏障仍待跨线程核验。
4. 不应将`UpdateProcess`等匹配删除分支的正确载荷释放，误当作队列残留消息的析构清理保证。

### 后续核验
- 找出普通与延迟队列的实际PopQ消费点及到期调度点；
- 查明怪物/玩家/地图实体销毁时队列是否仍可能有残留消息；
- 查明服务停止、工作线程退出与对象析构之间是否有join/等待或等价同步；
- 核验队列插入失败时消息对象及载荷是否被调用方释放。

本轮为ObjectEngine已读大文件的专项深化，不增加审计JSON中的完整文件阅读数或首次覆盖行数。


## 2026-12-11：消息队列消费端与载荷释放差异

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 消费端源码证据
- `GameSvr/ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，`CMonsterObject::Operate`约891行开始：先消费`m_DelayProcessQ`，再消费`m_ProcessQ`。延迟消息未到期时PopQ后PushQ回队列；到期后switch处理并直接`delete lpProcessMsg`。普通消息消费完也直接delete结构体。两个路径均未显式释放`pszData`。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::Operate`约2154行开始：延迟队列消息到期后直接delete结构体，未释放`pszData`；普通队列消费在约3198–3205行统一检查`pszData`、执行`delete[]`后再delete消息结构体。
- `GameSvr/ObjectEngine.cpp` AddProcess/AddDelayProcess均允许复制非NULL字符串载荷；分配载荷后未检查new[]结果，队列PushQ失败时也未见调用方检查返回值并回收消息及载荷。

### 风险边界修正
1. Monster普通/延迟消费端和Player延迟消费端都缺少pszData释放，但是否形成实际泄漏取决于相应消息是否携带非NULL载荷。已逐项检查`ObjectMonster.cpp`本文件的AddProcess/AddDelayProcess调用，传入的载荷均为NULL；尚未穷尽所有跨文件投递者，因此当前标为条件性缺陷路径，而非已复现泄漏。
2. Player普通队列消费端具有明确载荷释放逻辑；不能把怪物和延迟队列结论泛化到全部队列。
3. 已检查的Player延迟消息、Monster延迟消息调用均使用NULL载荷；仍需跨文件核验所有投递点。
4. 队列析构ClearAll默认删除队列元素指针，但不会释放消息结构体内部pszData；与消费端释放差异共同构成需要统一所有权策略的证据。

### 后续工作
- 全仓库查明所有`AddProcess/AddDelayProcess`调用目标及pszData实参；
- 查明`PushQ`底层Enqueue失败时是否存在回滚；
- 追踪普通/延迟消息中裸对象指针的有效期；
- 查明对象销毁前队列排空及线程停机屏障。

本轮仅增加已读大文件的跨文件理解，不增加审计JSON阅读文件数或首次覆盖行数。


## 2026-12-11：消息队列入队失败路径

- `Def/_OrzEx/queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CQueue<T>::Enqueue`直接返回`CList<T>::Insert(pData)`结果。
- `Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：`CList::Insert`创建头/尾节点失败时返回false；只有节点创建成功才保存pData并返回true。
- `ObjectEngine.cpp`的普通与延迟消息入队调用未检查PushQ返回值，也未在失败时delete消息结构体或释放pszData。因此链表节点分配失败时，消息及载荷可能失去所有者并泄漏。这是由源码控制流支持的条件性路径，触发前提为节点分配失败；不声称已动态复现。
- 后续仍需确认CWHQueue::PushQ对Enqueue返回值的原样传递、目标编译器new失败行为，以及所有调用点是否有外围补偿（目前AddProcess/AddDelayProcess本身没有）。


## 2026-12-11：聊天消息载荷调用点与消费释放核验

- 核验 `ObjectPlayer.cpp` 的 Whisper：`szChatMsg`作为非NULL pszData传入目标玩家普通队列；该队列消费端有delete[]释放，因此正常消费闭环成立。
- 核验 `ProcessUserHuman.cpp` 的地图范围系统消息：`pszSaying`作为非NULL pszData传入玩家普通队列；玩家普通队列消费端同样有载荷释放。
- 重新明确队列所有权边界：普通玩家消息的非NULL载荷正常消费有释放；玩家延迟队列/怪物队列消费端没有释放代码，但需先证明存在非NULL载荷投递；队列析构ClearAll也不释放消息结构体内部pszData。
- AddProcess在Ghost状态分支先分配消息对象，再跳过消息字段初始化及入队，且没有delete，形成Ghost为真时的消息结构体泄漏路径。是否存在调用时Ghost状态为真的可达场景仍待验证。
- 玩家、怪物延迟队列Pop后重新Push时均未检查PushQ结果；失败可能使消息指针失去队列所有权。需进一步确认失败分支调用方无补偿及分配失败语义。
- 本轮没有首次覆盖新文件行段，常规审计JSON统计不变。


## 2026-12-11：Ghost状态下普通消息分配泄漏及玩家载荷路径复核

- `CCharObject::AddProcess`在函数开头分配消息结构体，随后仅在`!m_fIsGhost`分支内初始化并入队；Ghost分支没有释放该结构体，构成条件性泄漏。是否有稳定可达的Ghost状态调用点仍需追查。
- 玩家Whisper（`ObjectPlayer.cpp`约595行）和系统广播（`ProcessUserHuman.cpp`约49行）均向玩家普通队列投递非空字符串；玩家普通队列消费路径有`delete[] pszData`，正常消费可回收载荷。
- 玩家延迟队列消费及延迟消息未到期重新入队路径仍未检查PushQ失败；到期删除没有显式释放载荷。已检查的相关延迟消息实参为NULL，故载荷泄漏仍属条件性风险。
- 该记录属于已读源码深入分析，不增加全仓库完整阅读文件统计。


## 2026-12-11：Ghost投递可达性与显式队列取消清理

- `MakeGhost`在死亡后延时路径置位；`Disappear`调用`AddRefMsg`，而`AddRefMsg`对接收者检查`!m_fIsGhost`后才投递AddProcess。因此常规可见范围广播会过滤Ghost接收者。AddProcess的Ghost分支泄漏仍是条件性代码缺陷，但目前未证明常规广播可以触发。
- `UpdateProcess`和`UpdateDelayProcess`删除匹配消息时，会先释放非NULL的`pszData`再删除消息结构体；这与对象析构时队列ClearAll仅delete元素指针、不会释放内部pszData的路径不同。
- 两种Update函数将非匹配消息Pop后重新PushQ，未检查重新入队结果；节点分配失败时消息可能丢失所有权。
- 本轮只推进既读源码理解，不增加首次完整阅读文件数。


## 2026-12-11：GameSvr目录AddProcess/DelayProcess调用点盘点补充

- 扫描GameSvr目录主要剩余实现文件，发现更多玩家普通队列非空载荷：管理员物品前缀更新（ObjectPlayerAdmin.cpp:23）；客户端聊天、装备穿脱、吃药/丢弃物品等数据包负载（UserInfo.cpp:735,744,751）。AddProcess会复制字符串/数据到消息独立缓冲区，不保留原始网络包缓冲区地址。
- 玩家普通队列消费路径统一释放pszData；因此已列举的正常消费路径没有发现载荷未释放。队列入队失败、析构残留消息仍为单独异常路径。
- ObjectEvent.cpp:86的AddProcess调用不带非空pszData。
- 本轮枚举到的GameSvr目录AddDelayProcess调用均传NULL载荷；此结论限定于当前已检查的GameSvr目录，尚不能代表整个仓库。
- 这是既有源码调用点专项盘点，不增加全量阅读统计。


## 2026-12-11：服务端其他子系统的消息队列入口交叉检索

- 通过递归Git Trees核实服务端树含182个C/C++源文件/头文件，覆盖登录、网关、数据库、管理控制台、工具和GameSvr等子系统。
- 对GameSvr之外的主要网络消息处理文件、登录/网关消息处理文件、VirtualClient及ManConsole相关实现全文检索`AddProcess`/`AddDelayProcess`，本轮抽查文件均未命中调用。
- 因为本轮为定向检索抽样，并非逐个完整阅读所有182项，结论限定为“所检查文件未命中”，不宣称全仓库绝对不存在其他间接调用。
- 后续重点仍是队列对象析构时的残留载荷所有权，以及线程退出与对象析构的同步屏障。
- 未增加常规完整阅读文件数。


## 2026-12-11：CWHQueue实际编译实现、析构清理及服务停止时序

- 核对头文件后确认实际CWHQueue是Queue.h中的模板链表队列适配器；PushQ/PopQ使用CIntLock锁。Queue.cpp中的环形缓冲区版本在Queue.h中整段注释，不是当前类实现，之前涉及其无锁访问的推断不适用于实际代码，现予以校正。
- CWHQueue析构调用CList::ClearAll默认参数；该函数对每个节点调用CListNode::Clear(false)，即delete队列元素指针（_TPROCESSMSG结构体），但不会delete[]其成员pszData。残留非空载荷的消息因此仍有泄漏路径。
- ClearAll本身不经CWHQueue::Lock封装；析构前若还有线程并发PushQ/PopQ，会与链表清理并发。尚需通过所有对象销毁路径证明线程退出屏障。
- GameSvr Stop命令置g_fTerminated后立即做数据/命令清理；ProcessUserHuman线程在自己下一次检查到标志后才CloseUserHuman并退出。MainWndProc这条可见路径未见等待该线程退出。该证据提示停服时序缺少显式join/wait，但还需完整线程句柄/其他工作线程调用链确认具体对象生命周期风险。
- 正式全量审计统计不变；本轮只深化已读文件，不标记新文件完整阅读。


## 2026-12-11：工作线程创建句柄保存与停服等待闭环

- `SockMsg_DBSrv.cpp:291-299`在DB连接成功回调中依次创建ProcessLogin、ProcessUserHuman、ProcessMonster、ProcessNPC四个工作线程。句柄变量`hThreadForMsg`是局部变量，并在每次创建后覆盖；未见将各线程句柄保存到可供Stop路径使用的数组/全局变量。
- 四个工作线程都通过检查`g_fTerminated`协作退出，但Stop路径设置标志后立即调用数据清理函数；当前可见源码没有等待线程退出的WaitForSingleObject/WaitForMultipleObjects。
- 全局`g_hThreadForComm`虽然存在，但不是上述四个线程的句柄存储目标。
- 由于ProcessNPC、ProcessMonster、ProcessUserHuman循环会访问全局列表/对象，Stop路径同步释放/清理共享状态时存在明确的并发访问窗口。结论定为“缺少可见的确定性停服等待机制，高置信度同步缺口”；不能据此直接断言必然UAF或稳定复现，仍需动态时序验证及Socket/IOCP线程退出链完整核验。
- 常规审计计数不增加。


## 2026-12-11：IOCP worker / Accept线程生命周期补查

- `Def/ServerSockHandler.cpp`中的`InitThread`使用`_beginthreadex`创建线程，随后立即`CloseHandle`局部线程句柄，不等待线程完成。
- `InitServerSocket`在IOCP模式下先调用`CreateIOCPWorkerThread(1)`，后启动`AcceptThread`。IOCP worker按逻辑处理器数量创建，线程句柄每次创建后立即关闭；AcceptThread通过InitThread启动，句柄也随即关闭。文件声明的`g_hAcceptThread`在该实现中未见赋值。
- 关闭线程句柄不会终止线程，故不能把此行为描述为线程立即停止或线程句柄泄漏；但它意味着此处没有保留Wait句柄。需继续确认IOCP完成端口关闭、退出包投递、socket关闭及worker退出的完整协议。
- 结合GameSvr逻辑线程句柄被覆盖、Stop路径未见等待，当前更强的综合判断是：多个服务线程采用脱离式句柄管理，服务关闭缺乏可见的统一join/退出屏障。具体竞态后果仍需动态复现。
- 正式审计计数不变。


## 2026-12-11：IOCP阻塞唤醒与Accept线程停服链闭环

- `GameSvr/SockMsg_GateComm.cpp`中`ServerWorkerThread`调用`GetQueuedCompletionStatus`时超时参数为`INFINITE`，之后才检查`g_fTerminated`。仅置位标志不能唤醒已阻塞的IOCP worker。本次核对的Stop路径未见`PostQueuedCompletionStatus`退出包，也未见关闭完成端口句柄的动作。
- `AcceptThread`先阻塞调用`WSAAccept(g_ssock,...)`，返回后才检查终止标志。菜单Stop路径不关闭监听socket；只有窗口WM_CLOSE在Stop调用之后才执行`ClearSocket(g_ssock)`。因此Stop操作本身不能保证阻塞中的Accept线程及时退出。
- WM_CLOSE虽关闭监听socket，但仍未等待AcceptThread或IOCP worker结束；关闭监听socket也不能替代向完成端口阻塞worker发送退出通知。
- 当前静态证据支持“服务Stop缺少网络线程唤醒/等待闭环”，比单纯句柄未保存更具体。不能仅据静态代码断言每次退出都挂死；仍需运行时确认OS对关闭监听socket的具体唤醒表现，以及是否存在其他未发现的完成包来源。
- 本轮没有新增完整阅读文件，审计计数不变。


## 2026-12-11 01:35 UTC：IOCP Worker 唤醒与 Accept 阻塞路径

### 源码证据

- `ServerSockHandler.cpp`：`CreateIOCPWorkerThread` 创建完成端口后按逻辑处理器数创建 worker；每个worker句柄立即 `CloseHandle`。函数只返回线程数量，没有把句柄保存到可供停服等待的集合。
- `SockMsg_GateComm.cpp::ServerWorkerThread`：循环先执行 `GetQueuedCompletionStatus(..., INFINITE)`，随后检查 `g_fTerminated`。因此标志位本身不能打断空闲线程的无限等待。当前检视的文件未见对该完成端口投递专用退出包；若服务停止时没有其他IO完成事件，worker不会仅因flag置位而自行运行到检查点。
- `SockMsg_GateComm.cpp::AcceptThread`：阻塞 `WSAAccept(g_ssock,...)` 后才检查终止标志。Stop菜单命令只置位标志并调用 `UnInitializingServer`；监听socket在WM_CLOSE路径另行 `ClearSocket(g_ssock)`。这意味着菜单Stop和窗口关闭的唤醒行为并不相同。
- `MainWndProc.cpp::IDM_STOPSERVICE`：未见等待worker/Accept线程退出；WM_CLOSE路径清监听socket并调用WSACleanup，也未见IOCP worker join/wait。

### 当前判断与边界

静态证据支持“IOCP worker缺少可见的确定性唤醒/退出/等待闭环”，以及“Accept线程的终止依赖监听socket操作解除阻塞”。尚未核实 `UnInitializingServer` 内部是否间接关闭完成端口或触发所有挂起IO；因此不能断言所有停服路径必然挂死。下一步追踪该函数、g_hIOCP所有写入/关闭点、Accept socket错误处理和重启时的句柄/端口重建。


## 2026-12-11：UnInitializingServer 清理对象与网络关闭职责核验

### 直接源码事实

- `MainWndProc.cpp::UnInitializingServer` 只释放并置空若干全局数据数组：Magic、怪物生成/种族、标准物品特殊/其他数据、商人信息、移动地图事件信息。
- 该函数没有调用 `ClearSocket` / `closesocket`，没有关闭 `g_hIOCP`，没有投递 `PostQueuedCompletionStatus`，也没有 `WaitForSingleObject` / `WaitForMultipleObjects`。
- `IDM_STOPSERVICE` 的顺序是先置 `g_fTerminated=TRUE`，再调用 `UnInitializingServer`。因此服务数据数组释放并不等待逻辑线程或IOCP worker退出。

### 风险界定

这将前轮“Stop路径缺少显式网络线程唤醒”的证据链补强：被调用的清理函数明确只处理数据数组，没有承担网络关闭。对仍在执行当前迭代的worker而言，终止标志只会在下一次循环检查时生效；若其正在使用上述数组，存在释放与读取重叠的可能。尚未证明具体哪一个线程在释放后必然访问已释放数组，故记录为高优先级并发/UAF候选，而非已复现缺陷。

### 下一步

对固定提交全树清点 `g_hIOCP`、`g_hAcceptThread`、`g_ssock`、`ClearSocket`、`closesocket`、`CloseHandle`、`PostQueuedCompletionStatus` 的引用与调用点，随后追查服务重启时完成端口是否重复创建、旧worker是否残留。


## 2026-12-11：延迟消息载荷实参交叉核验（ObjectPlayer / ObjectMonster / ObjectEngine）

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮实际读取与文件指纹

- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行；完整扫描AddProcess/AddDelayProcess调用点，并复核Operate延迟队列消费区间2120–2320。
- `GameSvr/ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，2492行；完整扫描AddDelayProcess调用点，并复核Operate延迟队列消费区间约850–1020。
- `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行；完整扫描AddDelayProcess调用点，并复核UpdateDelayProcessCheckParam1、AddDelayProcess实现（约980–1135行）。
- `GameSvr/ObjectPlayerAdmin.cpp` SHA `a0672969cdc802d5e29310ea6bb66f0180575e84`，304行；未发现AddDelayProcess调用。
- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，123行；未发现AddDelayProcess调用。

### 新证据与修正

1. 已枚举的ObjectPlayer.cpp直接延迟投递点（约1763、1801、1815、1968、2012行）均显式传入`NULL`作为`pszData`。
2. 已枚举的ObjectMonster.cpp直接延迟投递点（约1674、1792、2434行）均显式传入`NULL`。
3. ObjectEngine.cpp中可见的直接业务投递点（约2155、2365、2558、2794、2983、3200行）均显式传入`NULL`。另有`UpdateDelayProcessCheckParam1`会将调用者传入的`pszData`原样转交`AddDelayProcess`；必须继续查清该包装函数的全部调用者，才能对全GameSvr延迟消息作最终结论。
4. 因此，之前“延迟队列消费端delete消息结构体但不释放pszData”的代码事实仍成立；但目前已枚举的三份核心实现文件中的直接延迟消息调用都没有非空载荷，不能据此宣称这些路径已经造成实际载荷泄漏。风险收窄为：包装函数/其他未检查投递者若传入非空pszData，消费端和析构端缺少载荷释放仍会泄漏。
5. Player与Monster的延迟队列消费路径在到期后均直接delete消息结构体；未到期时Pop后重新PushQ且未检查PushQ结果。后者是独立的消息所有权风险，与pszData是否为空无关。
6. Player普通队列消费端存在非空pszData释放逻辑；Monster普通队列消费端未见相同释放逻辑，但本轮未对所有跨文件Monster普通消息投递者完成全仓库穷尽，继续保持条件性判断。

### 下一步

- 全树追踪`UpdateDelayProcessCheckParam1`的调用者及实参；
- 追踪所有对象类型的AddDelayProcess跨文件调用，确认是否存在非空pszData；
- 对延迟队列重新入队失败路径继续核验节点分配失败后的消息对象所有权；
- 不因本轮交叉核验增加常规全仓库阅读数；这是已读大文件的专项深入记录。


## 2026-12-11：玩家移动命令的服务端权威处理链

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 文件证据

- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行。
- 本轮读取Operate中的延迟队列消费区间及普通命令队列约2280–2690行，重点核对CM_TURN、CM_WALK、CM_RUN及RM_WALK/RM_RUN广播分支。

### 已核验的请求处理

1. 玩家普通消息队列按消息标识分派命令。CM_TURN调用`TurnXY(x,y,dir)`；CM_WALK调用`WalkTo(dir)`；CM_RUN调用`RunTo(dir)`。对应处理均先检查角色是否死亡，并把成功/失败结果编码为`+...`/失败响应，再附加GetTickCount时间值发送。
2. 旧的`WalkXY/RunXY`调用被注释，当前可见路径使用方向参数驱动WalkTo/RunTo，而不是直接接受客户端指定目标坐标。这意味着Android摇杆不能把本地像素位置当成服务端权威坐标；应按八方向生成走/跑命令，并等待服务器动作/坐标广播校正。
3. 普通队列后续处理RM_TURN、RM_WALK、RM_RUN时，为附近其他玩家构造SM_TURN、SM_WALK、SM_RUN消息，携带角色对象标识、逻辑坐标、方向/光照以及外观/状态描述。RM_WALK/RM_RUN仅在消息发送者不是接收玩家自身时转发，表明本地玩家的权威确认与其他玩家的可见广播是不同路径。
4. CM_WALK/CM_RUN处理函数的成功回执只表示服务端命令处理成功/失败；角色动作广播另由对象消息队列处理。客户端移植应区分命令回执、动作广播和本地动画插值，不应把收到回执直接等同于整段移动完成。
5. 玩家普通队列处理完成后对非空`pszData`执行`delete[]`，再删除消息结构体；与此前已核验的普通聊天载荷路径相符。该结论仅适用于此处玩家普通队列消费端，不外推到怪物或延迟队列。

### 对Android复刻的直接意义

- 摇杆采样层应映射到八方向和步行/跑步意图，输入层与角色动画层分离。
- 客户端应保留服务端确认/拒绝与动作广播的异步处理，不应仅靠本地持续改变瓦片坐标制造“移动”。
- 角色移动表现需要逻辑瓦片坐标、逐帧像素偏移、方向/动作帧和视口滚动协同；服务端消息是权威状态输入。
- 尚未完整核验WalkTo/RunTo的可通行检查、步数/速度约束及底层MoveTo链，因此本条属于请求入口与广播出口已理解，完整移动算法仍待交叉核验。

本轮是已读大文件的专项深入分析，不增加常规全仓库完整阅读数，也不代表Android移动功能已经实现或验收。


## 2026-12-11：WalkTo / RunTo / WalkXY / RunXY 算法链核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 文件证据

- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行。
- 本轮读取约1590–1770行，覆盖TurnXY、WalkNextPos、WalkTo、RunTo、WalkXY、RunXY实现。

### 已核验算法

1. `WalkNextPos(dir)`将八方向映射为相邻逻辑格：上下左右各移动一格，对角方向同时改变X/Y各一格。
2. `WalkTo(dir)`先通过WalkNextPos计算单格目标，再调用WalkXY；成功后才处理固定隐身模式下的透明状态。
3. `WalkXY(x,y,dir)`先调用地图的CheckDoorEvent；若结果为`_DOOR_OPEN`，投递`RM_DOOROPEN`。随后检查`CanMove(x,y)`，再调用`MoveToMovingObject(oldX,oldY,newX,newY,this)`。成功后投递`RM_WALK`，更新逻辑坐标与方向，并将`m_dwHealthTick`减20。
4. `RunTo(dir)`默认沿方向连续计算2格；骑马时计算3格。每经过一格都调用`CanMove`，任意一格不可移动即整次Run返回失败；通过后调用RunXY。
5. `RunXY`通过`MoveToMovingObject`完成最终移动对象占位/冲突处理；成功后投递`RM_RUN`，一次性更新最终逻辑坐标和方向，并调整Health/Spell tick及药品计数。
6. `TurnXY(x,y,dir)`仅在请求坐标等于当前逻辑坐标时投递`RM_TURN`并更新方向，否则拒绝。

### 对Android实现的约束

- 逻辑坐标是地图格坐标，不是屏幕像素；方向共有八向。
- 走路一次一格；跑步一次跨2格，骑马跑步跨3格，且跑步前逐格检查CanMove，不能只检查终点格。
- 走路有门事件处理，跑步函数本身未见同样的CheckDoorEvent调用；不可擅自把两者合并成完全相同的算法。
- 服务端在成功移动后投递动作消息，再更新对象坐标；Android客户端应把服务端动作消息与本地逐帧像素过渡分开，不能用摇杆采样频率直接等同服务端格移动频率。
- WalkXY明确调用CanMove与MoveToMovingObject；RunXY直接调用MoveToMovingObject，推测后者还承担最终占位/冲突检查，但需要读取其实现才能确认，不能把推测写成事实。
- WalkNextPos对未知方向没有default分支；本轮未核实调用入口是否严格校验方向枚举，因此非法方向下目标坐标初始化安全性仍是待核验项。

### 未完成边界

尚未读取地图类中`CanMove`、`MoveToMovingObject`、`CheckDoorEvent`的定义；尚未核验客户端Actor侧动作持续时间、帧序列、移动插值和视口跟随。故此处是服务端移动算法主体已读，完整移动闭环仍未完成。

本轮只更新大文件专项理解，不增加常规完整阅读计数，也不代表Android端已实现或通过移动验收。


## 2026-12-11：地图通行性、对象占位与客户端移动插值交叉核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 文件指纹与实际读取范围

- 服务端 `GameSvr/Handler_Map.cpp`，SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，753行；读取地图加载、CanMove、CheckDoorEvent、MoveToMovingObject、RemoveObject、AddNewObject实现（约1–460行）。
- 客户端 `GameProcess/MapHandler.cpp`，SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，1323行；读取GetNextTileCanMove（约850–965行）。
- 客户端 `GameProcess/Actor.cpp`，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，6163行；读取SetMoving、SetMoved、UpdateMove（约698–970、1810–1900、2900–2975行）。

### 服务端地图规则已核验

1. `CMirMap::CanMove(x,y,fFlag)`先通过GetMapCellInfo取格子；格子不存在或`m_chFlag & 0x01`未置位时不可走。静态格标记通过后，再遍历该格对象列表；若遇到活着、非Inspector、非HideMode的移动对象，且`fFlag==FALSE`，则拒绝移动。即服务端通行性由静态格标记与动态对象占位共同决定。
2. `CheckDoorEvent`读取格子`m_sLightNEvent`位域：bit 0x02表示门事件；从`(value & 0x3FFF)>>4`提取事件号；若bit 0x08同时置位，则根据0xC000位返回地图切换方向，否则返回普通开门；没有门事件返回`_DOOR_NOT`。
3. `MoveToMovingObject`本身不是完整碰撞检测：它先RemoveObject旧格对象，再AddNewObject目标格对象。目标格静态可走标记在AddNewObject中检查，但AddNewObject不遍历目标格已有移动对象。普通WalkXY在此之前调用CanMove；RunTo在每一段路径上调用CanMove。因此移动合法性依赖上游检查，不应把MoveToMovingObject单独视为原子碰撞判定。
4. `AddNewObject`在可走格创建对象记录并调用链表AddNewNode；当前函数没有检查AddNewNode的返回结果，分配/入链失败处理需继续审计。
5. Handler_Map.cpp中多个格子对象列表的临界区Enter/Leave调用被注释；移动占位的检查与Remove/Add也不是一个可见的原子临界区。静态代码显示并发交错风险，但是否可达及运行后果需结合服务器线程调度与对象处理模型验证，不能直接断言必现重叠。
6. 额外发现一个待专项复核的释放次序问题：`FreeMapData`先ZeroMemory清空`m_stMapFH`，随后用其宽高计算nMapSize，因此循环次数为0；而`CMapCellInfo`析构函数中的临界区清理也被注释。若m_pMapCellInfo各格仍持有动态对象列表，则这些列表不会由该循环逐个delete，需结合地图关闭/析构路径确认是否造成泄漏。当前作为静态疑点，不扩展为已动态证实问题。

### 客户端地图格通行检查已核验

`CMapHandler::GetNextTileCanMove(x,y,dir,gap,target)`：

- 按八方向和gap计算目标格坐标；
- 通过GetTileAttribute判断目标格是否为`_CAN_WALK`；
- 再遍历本地Actor列表，若目标格已有非死亡角色，则拒绝；
- 只有地图属性和本地角色占位均通过才返回TRUE。
- 该方法同时承担本地预测/路径目标筛选职责，不能取代服务端最终权威检查。

### 客户端移动插值已核验

1. `CActor::UpdateMove`对_WALK、_RUN、_HORSEWALK、_HORSERUN等动作推进动画帧；每个移动时间片推进当前帧，若收到加速提示`m_bMsgHurryCheck`则额外推进帧。
2. 当当前帧达到`m_dwEndFrame - m_bMoveNextFrmCnt`且尚未移动时，调用`SetMoved()`一次，设置逻辑瓦片偏移；这意味着逻辑位置更新时点位于动作动画结束之前，而非单纯在动画结束时跳格。
3. `SetMoving()`按方向、动作帧范围和`m_bMoveSpeed`计算像素偏移；`SetMoved()`则按方向写入瓦片偏移。两套偏移分别表达格内平滑过渡与逻辑格跨越。
4. 动作帧走到终点后清零瓦片/像素偏移，重置移动标记并切回站立动作；这构成一次移动动画的闭环。
5. 具体每帧时长还需继续追踪主循环如何设置bIsMoveTime、m_wDelay和动作帧边界；本轮不推定固定毫秒数。

### Android复刻可执行设计约束（源码推导，非已实现）

- 客户端预测检查至少应考虑地图静态通行属性和本地角色占位；服务端回执/广播仍是权威修正源。
- 移动状态应同时保存逻辑格坐标、格内像素偏移、瓦片跨格偏移、方向、动作帧区间、移动速度和一次性SetMoved标记。
- 应在动作帧阈值处提交逻辑格移动，在动作结束时清除偏移并回站立；不要每个渲染帧直接累加逻辑坐标。
- 跑步路径的逐格检查与骑马速度/步数需与服务端算法保持一致。
- 门事件应独立于普通Walk/Run通行判定处理；服务端WalkXY存在CheckDoorEvent，客户端还需核验门消息与地图切换事件映射。

本轮是大文件专项深入研究；不增加常规全仓库完整阅读数，不代表Android代码已经实现或通过实机验收。


## 2026-12-11：客户端移动节拍与主循环调度核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 文件指纹与读取范围

- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，4208行；读取RenderScene约830–905行。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，6163行；读取CActor::UpdateMotionState/UpdateMove约1736–1910行，以及CHero::UpdateMove约2888–3010行。
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，1323行；读取门状态和门索引处理约540–620行。

### 主循环节拍

1. `CGameProcess::RenderScene(nLoopTime)`累计静态变量`wMoveTime += nLoopTime`。
2. 当`wMoveTime > 100`时，设置`bIsMoveTime=TRUE`并将`wMoveTime=0`。因此移动帧推进使用约100ms的节拍门控（严格判断为大于100，而非大于等于100）；渲染循环本身仍按每次RenderScene运行。
3. 每轮渲染均调用主角`UpdateMotionState(nLoopTime,bIsMoveTime)`，随后调用`CheckMappedData`更新其他角色。移动动作只有在bIsMoveTime为TRUE的循环中推进动作帧；像素偏移则在非终止帧持续由SetMoving按当前帧重新计算。
4. `CActor::UpdateMotionState`对非移动动作使用`m_wCurrDelay += nLoopTime`并与精灵动作数据中的`m_wDelay`比较推进帧；移动动作由UpdateMove接管，不走相同的普通帧延时分支。
5. `CHero::UpdateMove`覆盖步行、跑步、骑马步行、骑马跑步等动作；每个移动节拍通常推进一帧，若收到`m_bMsgHurryCheck`则额外推进一帧。到达`m_dwEndFrame-m_bMoveNextFrmCnt`且尚未提交逻辑移动时调用SetMoved一次。
6. 不能将100ms简单解释成所有移动动作的完整格子耗时：每个动作的帧数、首尾帧、MoveNextFrmCnt及每次节拍的加速标记都会影响整段动作时长。精灵资源的帧定义仍是运行时配置的一部分。

### 门状态映射边界

- 客户端MapHandler通过格子的`bDoorIdx`与`bDoorOffset`识别门和开门状态；`OpenDoor`按门索引更新邻近格子门偏移标志，`IsDoorOpen`读取门状态位。
- 服务端`CheckDoorEvent`使用地图格事件位域和事件号；客户端本地门索引字段与服务端事件号并非已证明一一相同。
- GameProc.cpp中检索到`SM_DOOROPEN`附近存在注释代码痕迹；当前不能据此认定客户端已具有完整的服务端开门消息处理闭环。门消息协议和客户端开门动画触发仍列为待核验。

### Android实现约束补充

- 应把渲染帧率与移动逻辑节拍解耦：渲染可每帧执行，逻辑移动帧按独立节拍推进。
- 不应将所有动作硬编码为100ms一帧；应读取或解析对应精灵动作帧参数，并保留首尾帧、提前提交格坐标阈值和加速帧行为。
- 若Android渲染帧率波动，应采用时间累计/固定逻辑步进的方式避免动作速度随帧率变化；但要注意原版超时后清零累计值的行为并非完整的多步追赶机制，复刻时应明确选择兼容策略。
- 本轮未核实摇杆输入采样、消息到达与移动动画排队之间的完整时序；不能把源码中的100ms移动节拍直接等同于摇杆发送命令间隔。

本轮仅增加超大文件专项理解，不增加常规逐文件阅读数，也不代表Android端已经实现。


## 2026-12-11：门事件客户端消息链与服务端地图释放次序复核

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 文件指纹与范围

- 客户端 `GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，4208行；读取约3510–3570、3640–3705行。
- 客户端 `GameProcess/MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，1323行；读取LoadMapData/FreeMapData约190–345行及门状态约588–650行。
- 客户端 `GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，6163行；读取CMyHero::SetMotionState约4450–4550行。
- 服务端 `GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，753行；读取FreeMapData约190–235、CheckDoorEvent约270–335、AddNewObject约390–425行。

### 客户端开门消息链（修正先前结论）

1. `CMyHero::SetMotionState`处理步行/骑马步行时，会扫描相邻方向的下一格；若发现门未打开，调用`SendOpenDoor(x,y,doorIndex)`，随后发送`CM_WALK`。
2. 跑步/骑马跑步分支同样检查路径格门状态，发现关闭门时调用`SendOpenDoor`，然后发送`CM_RUN`。
3. `GameProc.cpp`明确处理`SM_OPENDOOR_OK`：按消息坐标调用`GetDoor`，取得门索引后调用`OpenDoor`。
4. `SM_OPENDOOR_LOCK`显示门锁定提示；`SM_CLOSEDOOR`取得门索引并调用`CloseDoor`。
5. `MapHandler::OpenDoor/CloseDoor`在门坐标周边窗口内按低7位门索引匹配格子，并设置/清除`bDoorOffset`高位开门状态；`IsDoorOpen`据此判断。
6. 先前看到的`SM_DOOROPEN`处理分支确实被注释，但这不等于客户端没有开门消息处理。实际可见的处理路径是SM_OPENDOOR_OK、SM_OPENDOOR_LOCK和SM_CLOSEDOOR。

### 尚未闭合的门协议部分

- 本轮没有从服务端完整追到`SendOpenDoor`对应命令的接收分派、服务端门事件检查、开门成功/失败回包以及关门广播发送点。
- 因此目前能确认客户端请求和客户端回包处理端存在，但不能声称整个客户端—服务端门事件协议已经完全闭环。
- `SM_DOOROPEN`旧分支注释内容使用另一种状态/索引表达方式，不应将其直接混入现行SM_OPENDOOR_OK路径。

### 服务端FreeMapData释放次序问题（证据增强）

`CMirMap::FreeMapData()`实际先执行`ZeroMemory(&m_stMapFH, sizeof(MAPFILEHEADER))`，之后才计算`nMapSize = m_stMapFH.shWidth * m_stMapFH.shHeight`。由于宽高已被清零，后续逐格释放循环次数为0。因此，如果释放时`m_pMapCellInfo[i].m_xpObjectList`仍持有动态分配的对象列表，这些列表不会被该循环逐个delete，随后仅执行`delete [] m_pMapCellInfo`。
- 这是由函数语句顺序直接确定的循环失效缺陷；是否在运行中造成实际泄漏，仍取决于调用时各格对象列表是否非空，以及是否有其他所有权/析构机制释放列表。
- 服务端构造/加载路径存在调用FreeMapData的情况；下一步需核实调用点时地图对象列表是否可能已建立，以及类析构是否另行释放。
- 注意与客户端`CMapHandler::FreeMapData()`区分：客户端同样先清零地图头，但其当前实现直接SAFE_DELETE地图tile/cell数组指针，不依赖清零后的宽高循环释放对象列表；不可将服务端结论套用到客户端。

### Android复刻提示

- 客户端开门请求应作为移动路径中的独立交互：发现目标路径格关闭门时发开门请求，处理成功/锁定/关门消息，再根据权威状态继续移动。
- 门格索引和开门状态应按资源/地图格式解码，不能只依赖普通通行位。
- 服务端地图卸载的释放顺序属于服务端缺陷研究，不应原样移植到Android客户端；Android资源生命周期应使用明确的对象所有权和逐项释放。


## 2026-12-11：服务端门事件触发端与地图对象列表生命周期补充

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 新增文件与范围

- 客户端 `Common/ClientSocket.cpp` SHA `cef64015f3f15c76f1b54c187dd000cdffea0148`，读取约465–495行。
- 服务端 `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，读取约1138–1225、1680–1760行。
- 服务端 `GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，读取约60–235、270–335、390–425行。
- 服务端 `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，读取约1–320行。

### 客户端开门请求封包确认

`CClientSocket::SendOpenDoor(x,y,index)`明确调用：
`fnMakeDefMessage(&DefMsg, CM_OPENDOOR, nIdx, nX, nY, 0)`，随后`SendPacket`。
因此客户端发送的请求标识是`CM_OPENDOOR`，门索引放入wParam，坐标放入后续消息字段。与`CMyHero::SetMotionState`中发现关闭门后调用SendOpenDoor的行为一致。

### 服务端行走触发门事件

`CCharObject::WalkXY`在目标格先调用`CheckDoorEvent`：
- 若返回非零且等于`_DOOR_OPEN`，调用`AddRefMsg(RM_DOOROPEN, 1, m_nEvent, 0, 0, NULL)`。
- 随后再执行`CanMove`和`MoveToMovingObject`，成功才广播`RM_WALK`并更新坐标。
- `RunXY`本身未出现同样的CheckDoorEvent调用；RunTo的路径格仍执行CanMove检查，但不能据此说跑步也会触发相同开门事件。客户端跑步输入会先发CM_OPENDOOR请求，但服务端处理闭环仍需查。

`CCharObject::AddRefMsg`会在可见范围内遍历地图格对象列表，将消息通过接收者的`AddProcess`投递给非Ghost玩家对象；因此RM_DOOROPEN至少存在服务端向附近玩家投递的广播入口。接收端如何将该内部消息编码成客户端SM消息，仍需继续定位。

### 服务端地图对象列表的分配和释放条件

- `CMirMap::LoadMapData`创建`CMapCellInfo[nMapSize]`；逐格复制静态地图属性时，预分配对象列表的代码处于注释状态。
- `CMirMap::AddNewObject`在需要时才为目标格动态创建`CWHList<_LPTOSOBJECT>`，并为对象记录分配`_TOSOBJECT`，再插入链表。
- `CMirMap::FreeMapData`先清零地图头，再计算宽高乘积，因此若卸载时某些格已经动态创建对象列表，逐格delete循环会跳过这些列表；随后释放地图格数组。
- `CMirMap::~CMirMap`调用`FreeMapData`，因此析构也经过相同路径。
- 这构成有条件的对象列表泄漏路径：需地图格列表曾经被动态创建且未在卸载前由其他逻辑清空。尚未运行服务端验证泄漏规模。
- `AddNewObject`中`new CWHList`和`AddNewNode`结果处理不充分；尤其AddNewNode失败仍返回TRUE，且已分配的`_TOSOBJECT`未见回滚。这是独立的插入失败处理缺陷，失败可达性和链表接口语义待进一步核实。

### 门协议仍未闭合的部分

目前证据可连接：
客户端`SendOpenDoor -> CM_OPENDOOR`；
服务端`WalkXY -> CheckDoorEvent -> RM_DOOROPEN -> AddRefMsg/AddProcess`；
客户端收到`SM_OPENDOOR_OK/SM_OPENDOOR_LOCK/SM_CLOSEDOOR`后更新本地门状态。
但仍未找到并证明CM_OPENDOOR在服务端的接收分派，以及RM_DOOROPEN如何编码为SM_OPENDOOR_OK或其他回包。因此不能把上述三段拼成已证实的完整请求—响应协议。


## 2026-12-11：门事件消息编号别名与请求分派核验（修正协议闭环判断）

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 新增文件指纹与范围

- 服务端 `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，1150行；读取`CUserInfo::ProcessUserMessage`约689–755行。
- 服务端 `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行；读取玩家队列处理约2277–2345、广播编码约2845–2875及消息释放约3198–3204行。
- 服务端 `Def/Protocol.h` SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`，493行；读取RM_DOOROPEN定义约195–220行。
- 客户端 `Define.h` SHA `a8a7def820c178b098689dc4d71782d735de4c80`，读取CM_OPENDOOR约775–795、SM消息定义约875–930行。
- 客户端 `GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，读取约3500–3575行。
- 客户端 `Common/ClientSocket.cpp` SHA `cef64015f3f15c76f1b54c187dd000cdffea0148`，读取约465–495行。

### 关键修正：SM_DOOROPEN与SM_OPENDOOR_OK是同一数值

客户端Define.h同时定义：
- `SM_DOOROPEN = 612`
- `SM_OPENDOOR_OK = 612`
- `SM_OPENDOOR_LOCK = 613`
- `SM_CLOSEDOOR = 614`

服务端Def/Protocol.h定义`RM_DOOROPEN = 10112`。服务端`CPlayerObject::Operate`的广播队列处理在`case RM_DOOROPEN`中调用：
`fnMakeDefMessage(&DefMsg, SM_DOOROPEN, 1, (unsigned short)lpProcessMsg->lParam1, 0, 0)`并发送Socket。

客户端GameProc.cpp以`case SM_OPENDOOR_OK`处理数值612，按wParam/wTag取得门索引并调用OpenDoor。由于两个宏数值完全相同，服务端发出的SM_DOOROPEN正好命中客户端SM_OPENDOOR_OK分支。故服务端自动门事件广播到客户端门状态更新这段链路已闭合；此前“回包编码未找到”的判断应修正。SM_OPENDOOR_LOCK与SM_CLOSEDOOR在客户端有独立分支，但本轮尚未追到服务端对应发送路径。

### CM_OPENDOOR请求接收端的特殊情况

客户端`CClientSocket::SendOpenDoor`发送`CM_OPENDOOR=1002`。
服务端`CUserInfo::ProcessUserMessage`的switch对已知命令分别转换字段并AddProcess；未列出CM_OPENDOOR，因此该命令走default分支，以通用字段布局进入玩家消息队列。
服务端`CPlayerObject::Operate`处理玩家消息队列的switch包含CM_TURN、CM_WALK、CM_RUN、战斗、物品等命令，但没有CM_OPENDOOR分支。队列消息随后进入统一释放路径；没有发现该命令在此处执行开门动作。
因此静态证据显示：当前这条CM_OPENDOOR客户端请求在服务端通用投递后没有专门处理分支。不能把它描述为已实现的服务端开门请求处理器。

### 实际自动开门链路（已闭合）

1. 客户端移动逻辑检测到路径格关闭门，发送CM_OPENDOOR（此请求目前未发现服务端专门处理分支），并继续发送CM_WALK/CM_RUN。
2. 服务端CM_WALK被转换为玩家队列命令；执行WalkTo后进入WalkXY。
3. 服务端WalkXY调用CheckDoorEvent；符合普通开门条件时AddRefMsg(RM_DOOROPEN, 1, m_nEvent, 0, 0, NULL)。
4. 附近玩家收到RM_DOOROPEN内部消息。
5. 服务端玩家队列编码为SM_DOOROPEN（612）发送客户端。
6. 客户端因SM_DOOROPEN与SM_OPENDOOR_OK数值同为612，进入成功开门处理分支，GetDoor后调用OpenDoor。

限制：RunXY本身没有发现CheckDoorEvent；不能把WalkXY已确认的自动开门逻辑直接外推到跑步。客户端跑步分支会发送CM_OPENDOOR，但服务端专门处理仍未发现；需要进一步检查跑步跨门的行为是否由其他逻辑覆盖或属于原版缺陷。

### Android复刻意义

- 客户端开门成功状态应按消息数值612兼容，不能只按宏名称判断。
- 服务端自动开门广播和客户端开门状态更新有完整证据，可用于复刻门事件状态机。
- CM_OPENDOOR当前在服务端缺少专门处理分支；Android若实现本地Mock或服务端兼容层，应明确区分“客户端发出的请求”与“服务端实际执行的自动门事件”，不能凭发送函数存在就假设服务端会响应。
- 仍需追查SM_OPENDOOR_LOCK/SM_CLOSEDOOR的服务端投递路径，以及跑步跨门是否有独立处理。


## 2026-12-11：门锁/关门消息服务端投递范围复核

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮读取证据

- 服务端 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，读取玩家消息队列处理约2270–2355、广播编码约2825–2895、后续广播分支及释放逻辑约2890–3211行。
- 服务端 `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，读取 `ProcessUserMessage` 约680–765行。
- 服务端 `LegendOfMir2_Server/Def/Protocol.h` SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`，读取内部消息定义约190–225行。
- 客户端 `LegendOfMir2_Client/Define.h` SHA `a8a7def820c178b098689dc4d71782d735de4c80`，读取SM消息定义约865–935行。

### 门锁与关门响应的当前证据边界

- 客户端定义 `SM_OPENDOOR_LOCK=613`、`SM_CLOSEDOOR=614`；服务端内部协议头在本次读取的RM消息定义区间内定义了 `RM_DOOROPEN=10112`，未见对应的RM门锁或RM关门宏。
- 服务端 `CPlayerObject::Operate` 的广播消息switch中可见 `case RM_DOOROPEN`，将其编码为 `SM_DOOROPEN` 并发送；本次检查的后续分支（约2890–3211行）未发现 `RM_CLOSEDOOR`、`SM_CLOSEDOOR` 或 `SM_OPENDOOR_LOCK` 发送分支。
- 因此当前能确认的是：已发现的玩家广播编码器存在开门成功消息路径；在已检查的消息定义区段和该编码switch范围内，尚未找到门锁/关门的服务端对应投递路径。
- 这不是“整个仓库绝对不存在”的证明。仍需检查其他服务端模块是否直接调用Socket发送、是否使用其他内部消息编号或通过地图/脚本事件发出关门和门锁响应。

### CM_OPENDOOR默认投递后的清理补充

- `CUserInfo::ProcessUserMessage` 对未显式列出的命令走default分支，调用 `AddProcess(..., pszData=NULL)`。
- `CPlayerObject::Operate` 已检查的命令switch没有 `CM_OPENDOOR` 专用case；switch后统一释放非空 `pszData` 并delete消息结构体。
- 因此此前“未发现CM_OPENDOOR服务端专门执行分支”的判断得到进一步支持。当前证据显示该命令进入通用队列后没有在此switch中触发开门动作；不能排除队列之外其他外围处理，除非完成全仓库交叉检索。

### 当前待办

1. 扫描服务端所有直接构造 `SM_CLOSEDOOR`、`SM_OPENDOOR_LOCK` 或调用 `SendSocket` 的路径。
2. 检查地图、定时器、脚本事件是否会主动关闭门或拒绝开门。
3. 继续确认跑步跨门是否依赖客户端预发送请求、服务端其他状态或确属原版行为缺口。


## 2026-12-11：WalkTo/RunTo与地图对象移动链再核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮读取文件及范围

- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，读取约1580–1785行，覆盖WalkNextPos、WalkTo、RunTo、WalkXY、RunXY。
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，读取约330–470行，覆盖RemoveObject、AddNewObject及地图对象列表操作。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，读取约2270–2355行，确认CM_WALK/CM_RUN分别调用WalkTo/RunTo。

### 新增核验结论

1. `RunTo`先根据方向逐格累加目标坐标；普通角色检查两格，骑马角色检查三格。每一格都调用`m_pMap->CanMove(nX,nY)`，任何一格失败即返回FALSE，只有全部通过才调用`RunXY`。
2. `RunXY`本身没有调用`CheckDoorEvent`，只调用`MoveToMovingObject`，成功后广播`RM_RUN`并更新坐标/方向。
3. `WalkTo`计算相邻格后调用`WalkXY`；`WalkXY`先对目标格调用`CheckDoorEvent`，满足`_DOOR_OPEN`时广播`RM_DOOROPEN`，再执行`CanMove`和对象移动。
4. 因此，走路和跑步在服务端的门事件处理顺序确实不同：走路路径明确包含CheckDoorEvent；跑步路径没有。是否导致跑步无法穿过某类关闭门，仍取决于门格CanMove标志及地图数据，不能仅凭缺少该调用断言所有门都无法跑过。
5. `MoveToMovingObject`内部先RemoveObject旧格，再AddNewObject目标格。若目标格AddNewObject失败，旧格对象已经移除，函数返回失败；本轮代码片段未见将对象回滚到旧格的逻辑。该失败路径的可达性、对象残留和后续恢复仍需结合分配失败条件与调用方分析。
6. `AddNewObject`按需new对象列表、new对象记录，随后调用`AddNewNode`，但没有检查AddNewNode返回值；若链表节点分配失败，函数仍返回TRUE且新对象记录可能失去管理。还需读取CWHList实现确认失败返回与节点/数据所有权。

### 后续核验

- 读取`CWHList`/链表AddNewNode实现，确认失败返回语义与RemoveNode是否delete数据对象。
- 检查地图格的门状态位与静态通行位，判断RunTo对关闭门的CanMove结果。
- 检查MoveToMovingObject完整函数与所有调用者，确认AddNewObject失败后对象状态。


## 2026-12-11：地图对象链表所有权与移动过程泄漏核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮读取证据

- 服务端 `LegendOfMir2_Server/Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`：读取完整模板实现，重点为`CWHList<T>::AddNewNode`、`RemoveNode`、`Clear`、析构。
- 服务端 `LegendOfMir2_Server/Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：读取`CList<T>::RemoveNode`和`CListNode<T>::Clear`，确认这是不同链表实现，不能与地图使用的CWHList混淆。
- 服务端 `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`：读取CMapCellInfo构造/析构、MoveToMovingObject、RemoveObject、AddNewObject。
- 服务端 `LegendOfMir2_Server/Def/Queue.h` SHA `bfaeba74c3e6903312b8b3730527319302050da3`：核对当前CWHQueue实际继承的模板队列入口；本轮地图链表结论不依赖Queue实现。

### 关键新增结论

1. 地图格实际使用的是`CWHList<_LPTOSOBJECT>`，定义在`Def/List.h`，不是`Def/_OrzEx/list.h`中的`CList`。两套链表必须区分。
2. `CWHList::AddNewNode`使用`GlobalAlloc(GPTR, sizeof(LINKEDLIST))`分配节点，但没有检查返回值是否为NULL，就立即写入`lpCD->lpData`。因此分配失败时存在空指针解引用路径。
3. `CWHList::RemoveNode`只调用`GlobalFree(lpList)`释放链表节点，并返回节点中的数据指针；它不会释放`lpData`所指向的对象。
4. 地图`RemoveObject`调用`m_xpObjectList->RemoveNode(pListNode)`，但忽略返回的`_LPTOSOBJECT`。因此被移除节点所持有的`_TOSOBJECT`记录没有在此处释放。
5. `MoveToMovingObject`每次成功移动都会先执行`RemoveObject`，再执行`AddNewObject`。结合上述所有权语义，正常移动也会遗失旧格的`_TOSOBJECT`记录；这不是只在内存分配失败时才触发的条件性泄漏，而是代码路径上可重复发生的记录泄漏。实际累积速度取决于移动频率与运行时间，尚未动态测量。
6. `CWHList::Clear`循环调用`RemoveNode`，同样只释放节点、不释放其数据指针。若地图格析构前仍有列表项，列表析构也不会替调用方释放这些`_TOSOBJECT`记录。
7. `AddNewObject`中先`new _TOSOBJECT`，再调用`AddNewNode`；由于AddNewNode不检查GlobalAlloc结果，不能把它描述为“返回FALSE后调用者可回滚”。当前实现的分配失败路径更可能是函数内部空指针写入。
8. 之前关于MoveToMovingObject目标格插入失败后未回滚旧格的判断仍成立于其显式返回FALSE分支；但AddNewNode的GlobalAlloc失败并非可靠地返回FALSE，而可能在内部崩溃。需要将这两类失败分别描述，不能合并。

### 后续工作

- 查清地图对象记录`_TOSOBJECT`的其他释放点，确认是否有外围补偿释放；目前RemoveObject和CWHList析构均未释放该数据。
- 追踪`CMapCellInfo::m_xpObjectList`本身何时delete，以及FreeMapData清理顺序。
- 检查所有AddNewObject调用者及地图对象列表并发访问，判断节点操作的线程安全边界。


## 2026-12-11：IsValidObject 链表遍历推进缺失

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 读取证据

- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，读取 `CMirMap::IsValidObject` 完整函数（约90–130行）。

### 新增结论

- `IsValidObject` 在取得链表头后进入 `while (pListNode)`。
- 循环体读取当前节点的数据并判断 `OS_MOVINGOBJECT`；如果对象类型不是移动对象，或对象指针为空，当前循环体不会返回。
- `pListNode = GetNext(pListNode)` 实际位于 while 循环体外部，因此不会在循环迭代中执行。
- 结果是：当链表头节点不满足“移动对象且对象指针非空”时，函数会反复检查同一个节点，形成无限循环；后续节点永远无法遍历到，外层地图格扫描也无法继续。
- 若链表为空则不会进入该循环；若首节点就是有效移动对象则立即返回TRUE。因此这是与链表首节点类型/指针状态相关的条件性卡死路径，不是所有调用都会触发。
- 当前尚未找到该函数的全部调用点及其触发频率，需继续全仓追踪。静态代码证据明确，尚未动态复现。

### Android复刻意义

- 独立复刻时应使用显式迭代推进，并确保每次循环都推进节点或退出。
- 角色、地面物品等不同类型对象可能共存在同一格对象链表中，因此不能假定链表头一定是移动对象。
- 该问题应加入地图对象遍历的单元测试：首节点为物品、首节点为空对象、首节点为移动对象、后续节点才是移动对象。


## 2026-12-11：WHDXGraphic 图形设备创建链深读（阶段性）

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮实际读取范围

- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h`：完整读取类声明，确认 `CWHDXGraphicWindow` 统一持有 DirectDraw7、Direct3D7、前/后缓冲表面、ZBuffer、Clipper、窗口状态及渲染辅助方法。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：本轮重点复核构造/析构、Create、CreateDXG、CreatePrimarySurface、DestroyDXGObjects、ResetDXG、Present、RestoreSurfaces及设备枚举回调；对设备创建链做了跨函数核对。此为专项深读阶段，不代表6295行整体已理解完成。

### 已确认的渲染窗口职责结构

1. `CWHDXGraphicWindow` 是渲染设备与窗口生命周期的集中管理者，不只是一个绘图函数集合：它负责设备枚举、DirectDraw/Direct3D对象创建、窗口/全屏显示模式、前后缓冲、Clipper、ZBuffer、设备重置、纹理失效/恢复以及窗口消息转发。
2. 窗口模式下，`CreatePrimarySurface` 创建Primary Surface作为前缓冲，并另建固定尺寸的Offscreen Plain Surface作为后缓冲；`Present`通过Blt把后缓冲复制到前缓冲的窗口区域。全屏模式则创建带Flip与Complex标志的Primary Surface并取得附属BackBuffer，但当前Present实现中的Flip路径被注释，实际仍走Blt。
3. Alt+Enter路径先将窗口标记为未就绪，通知纹理系统Invalidate/Destroy，再调用ResetDXG切换窗口/全屏模式，最后恢复纹理并重新标记就绪。这表明设备重置必须与WIL纹理缓存生命周期协同，Android不能只替换底层Surface而忽略上层资源重建。
4. 窗口消息通过MainWndProc分流；若存在m_pxDefProcess则交给DefMainWndProc，否则走MainWndProcDXG。图形窗口与默认Process之间存在明确的消息处理委托关系。

### 新发现：CreateDXG的Primary Surface失败检查表达式错误

- `CreateDXG`中写成：`if ( FAILED(hr == CreatePrimarySurface()) )`。
- `CreatePrimarySurface()`返回HRESULT；但先执行了与hr的相等比较，比较结果被转换为BOOL的0或1，再传给FAILED宏。
- Windows的FAILED宏只判断HRESULT是否为负数，因此对0或1恒为FALSE。该if分支实际上无法捕获CreatePrimarySurface失败。
- 失败时函数仍可能继续执行UpdateBoundsWnd、QueryInterface、CreateDevice等步骤，并使用未成功创建的前/后缓冲表面；后续可能表现为设备初始化失败、空指针使用或错误状态，而不是按预期在Primary Surface创建处返回。
- 这是直接由表达式语义确定的静态代码缺陷；本轮未在Windows环境动态复现。

### 其他待验证边界

- `DestroyDXGObjects`在全屏标志下先调用`m_pDD->RestoreDisplayMode()`，之后才检查m_pDD是否为空；需要结合所有失败初始化与析构路径，判断空指针路径是否可达。
- `FindDriverAndDevice`在没有枚举到设备时仍返回默认索引0，而`CreateDXG`随后直接访问设备数组该索引；需继续追踪枚举失败、设备数为0以及全局枚举状态重置行为。
- `DXGEnumDisplayModeCallback`和`DXG3DDeviceEnumCallback`动态分配模式数组/设备槽位，分配失败与`_MAX_DEVICES`边界仍需核对。
- `Present`对`DDERR_SURFACELOST`调用前后缓冲各自Restore后继续循环；与AVI绘制中的表面丢失处理不同，不能把两处行为混为一谈。还需检查Restore失败后的退出条件。

### Android复刻意义

- 将设备管理抽象为RenderDevice/Surface生命周期状态机：创建、就绪、失效、重建、资源恢复、销毁；窗口消息或Activity生命周期不应绕过状态机。
- 前后缓冲职责需与原版绘制顺序保持一致，但Android可使用单一GPU渲染窗口；关键是保留“资源失效通知—设备/Surface重建—纹理重载—恢复绘制”的语义。
- 对初始化步骤逐个检查返回值，不能复刻原版错误的HRESULT比较表达式。

## 2026-12-11：压缩图像绘制尾段与玩家消息队列所有权核验

固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 本轮实际读取证据

- 客户端 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：连续读取 `DrawWithImageForCompMemToMem`（约1724–1960行），包含裁剪、逐行游标推进、C0/C1/C2/C3处理和Unlock/返回路径。
- 服务端 `LegendOfMir2_Server/Def/Queue.h`、`Def/_OrzEx/queue.h`、`Def/_OrzEx/list.h`：读取CWHQueue包装层及其底层CQueue/CList实现。
- 服务端 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`：读取 `CPlayerObject::Operate` 的延迟队列完整处理段（约2118–2265行）。
- 服务端 `LegendOfMir2_Server/GameSvr/Handler_Map.cpp`：重新核对 `IsValidObject`、`MoveToMovingObject`、`RemoveObject`、`AddNewObject` 的完整相关片段。

### 新增理解

1. `DrawWithImageForCompMemToMem` 的压缩图不是普通逐像素数组。每行先读取一个WORD行数据长度，之后遍历该行的命令流；`0xC0`读取一个长度并只推进目标横向游标（透明跳过），`0xC1`读取长度并复制随后对应数量的源WORD像素，`0xC2`和`0xC3`分别选取两种替换颜色，对后续源像素逐通道取样并乘以目标颜色通道比例后写入目标缓冲。
2. 每行结束时游标跳过行边界WORD，重置横向累计宽度，再进入下一行；函数最终Unlock BackBuffer并返回。Android资源解码/渲染不能把这些控制字当作普通颜色值，也不能只实现透明色过滤。
3. 此函数在裁剪时同时维护源游标和目标坐标，左边界、右边界、顶边界和底边界分别走不同路径。代码使用了左右边界的混合比较和长度计算；尚未通过样本图像或单元测试确认边界像素是否存在off-by-one，需专门制作完全不裁剪、左裁剪、右裁剪、双侧裁剪及单像素交界样本。
4. `CWHQueue`继承 `CQueue<BYTE>` 和 `CIntLock`；PushQ/PopQ分别在Enqueue/Dequeue外围加锁。底层 `CQueue::Dequeue` 通过 `CList::RemoveNode` 摘除节点并返回节点数据指针，不会释放消息对象本身；因此Operate处理到期消息后显式delete消息对象是所有权闭环的一部分。
5. `CWHQueue`析构调用 `ClearAll()`，而 `CList::ClearAll`默认 `bClearData=true`，会通过 `CListNode::Clear(false)` 对仍留在队列里的数据执行delete[]以外的普通delete。也就是说，队列销毁时会尝试释放尚未出队的消息对象；已出队并由Operate处理的消息则由Operate释放。
6. 延迟消息未到期时，Operate把刚出队的消息指针重新PushQ；当前调用没有检查PushQ返回值。底层Insert在节点分配失败时可返回false，因此在该失败路径上，消息指针可能已不在队列中且未被释放。是否可达以及内存压力下的实际表现仍需动态验证。
7. CWHQueue对PushQ/PopQ加锁，但GetCount来自基类CList，未经过CWHQueue的Lock包装。若GetCount与其他线程的Push/Pop并发执行，则计数读取是否存在竞态需要结合Operate调用线程和所有队列生产者继续核验，不能仅凭当前片段断言实际发生数据竞争。

### 对既有结论的纠正与限定

- 重新核对 `CMirMap::IsValidObject` 后，循环体对 `pOSObject`直接访问 `pOSObject->btType`，没有空指针保护；`GetNext(pListNode)`位于while循环体之外。因此首节点为非移动对象时会重复检查首节点；若首节点数据指针为空，则还存在直接空指针解引用路径。此前把空对象描述为“不会返回但继续循环”不准确，应修正为未保护的解引用风险。
- `CWHList<_LPTOSOBJECT>`和 `CList<T>`是两套不同容器。地图格使用前者；玩家消息队列使用后者封装的CQueue。地图对象记录泄漏结论不能直接套用到玩家消息队列。
- 本轮未找到 `MoveToMovingObject` 的其他定义版本；已在 `Handler_Map.cpp` 中核实其实现为先RemoveObject、后AddNewObject，目标插入失败时只返回FALSE，没有恢复源格对象记录的代码。

### Android复刻意义

- 建立统一的压缩帧解码器：按行长度限制读取范围，校验每个控制字和run长度，支持透明跳过、原色拷贝、两类颜色调制；解码后再交给GPU纹理/批次渲染。
- 用自动化像素对照测试覆盖四边裁剪、透明段、原色段、两种染色段和混合段；对损坏数据必须安全失败，不可越界读取或写入。
- 延迟消息队列应明确“队列持有消息对象”的所有权规则；入队失败必须由调用者处理释放或回滚，计数读取与队列操作应使用一致的同步策略。
- 地图移动应在源格移除与目标格插入之间具备事务性：目标插入失败时恢复源格状态，且对象记录与链表节点分别有明确所有者。

### 后续核验

- 从真实WIL/WIX素材提取包含C0/C1/C2/C3的压缩帧，建立与原版输出一致的逐像素测试样本。
- 查明 `CPlayerObject::Operate` 的线程归属、`m_DelayProcessQ`所有生产者以及PushQ失败处理。
- 继续核对地图对象列表的析构、清空和所有权转移路径，并将IsValidObject的空指针风险加入测试清单。

## 2026-12-11 续：纠正消息队列实现来源并核验析构/入队失败路径

### 实现来源纠正（重要）

此前查阅到的 `LegendOfMir2_Server/Def/Queue.cpp` 是旧版循环队列实现；对应的循环数组 `CWHQueue` 类定义整段位于 `Def/Queue.h` 注释块内，不是当前编译使用的实现。当前生效的定义是：

- `Def/Queue.h`：`CWHQueue : public CQueue<BYTE>, public CIntLock`。
- `Def/_OrzEx/queue.h`：`CQueue<T> : public CList<T>`，`Enqueue` 调用 `CList::Insert`，`Dequeue` 调用 `RemoveNode(m_pHead)`。
- `Def/_OrzEx/syncobj.h/.cpp`：`CIntLock` 是 `CCriticalSection` 别名，Lock/Unlock 实际使用 Win32 CRITICAL_SECTION。

因此，不能把 Queue.cpp 中旧版 `QUEUE_MAX` 固定容量、环形读写位置和旧 PushQ/PopQ 实现当成当前服务端队列行为。当前队列是链表节点队列，节点分配失败时 Enqueue 可返回 false。

### 当前实现的锁与计数

- `CWHQueue::PushQ` 和 `PopQ` 分别在 `Enqueue` / `Dequeue` 外围调用 Lock/Unlock。
- `GetCount()` 是从 `CList` 继承的方法，直接读取 `m_nCount`，不经过 `CWHQueue` 的 Lock/Unlock。
- 因而如果同一队列的生产者与消费者可能并发运行，GetCount读取与插入/摘除之间存在未受同一临界区保护的访问。是否在实际服务器线程模型中构成可触发竞态，仍须查明对象调度线程和所有调用方，当前只能标为并发风险。

### 延迟消息的真实所有权与失败路径

- `_TPROCESSMSG` 定义在 `GameSvr/ObjectEngine.h`，其中 `pszData` 是单独分配的 `char*`，没有自定义析构函数。
- `AddDelayProcess` 通过 `new _TPROCESSMSG` 创建消息，若 `pszData` 非空再通过 `new char[nLen]` 创建独立缓冲，最后调用 `m_DelayProcessQ.PushQ`；调用方没有检查 PushQ 返回值。
- `CList::Insert` 在新链表节点分配失败时返回 false，且不会接管或释放传入的数据指针。因此 PushQ 失败时，消息对象及其 pszData 缓冲都可能失去所有者。
- `Operate` 和 `UpdateDelayProcessCheckParam1` 在重新入队时同样未检查 PushQ 返回值；重新入队失败后，消息指针不再属于队列，也没有错误分支负责释放。
- `CWHQueue::~CWHQueue` 调用 `ClearAll()`。其默认 `bClearData=true`，而 `CListNode::Clear(false)` 对存储的 `BYTE*` 执行普通 `delete`。队列析构因此会尝试释放尚未出队的消息指针，但此处静态类型是 `BYTE*`，实际分配类型是 `_TPROCESSMSG*`；这是不匹配的delete类型，按C++对象生命周期规则存在未定义行为风险。
- 即使底层内存被回收，`ClearAll` 也只删除消息对象，不会先对其 `pszData` 执行 `delete[]`，所以仍在队列中的消息若持有 pszData，析构清理会遗留该独立缓冲。
- `CCharObject::~CCharObject` 函数体没有显式清理这两条消息队列；函数体结束后成员对象析构，随后触发 CWHQueue 析构清理。因此上面的问题位于隐式成员析构路径，而不是 CCharObject 析构函数体中的显式清理代码。

### 影响边界

以上是对当前源代码路径的静态所有权分析。尚未证明这些分支在实际运行中必然触发，也未做内存压力或多线程动态复现。后续需用故障注入模拟链表节点分配失败、保留含 pszData 的待处理消息后销毁角色对象，并检查实际线程调度关系。

### Android实现约束

Android重写不应照搬该容器的隐式释放方式。建议以强类型消息对象和显式队列所有权实现：
- 入队成功后队列接管消息；入队失败时调用者仍持有并负责释放。
- 消息对象使用RAII管理可选数据缓冲。
- 队列长度读取与Push/Pop使用同一同步策略，或统一限定为单线程actor模型。
- 角色销毁时显式停止生产者、排空队列并逐条销毁消息。

## 2026-12-11 续：延迟消息消费线程与队列析构路径继续核验

### 已确认的消费调度链

本轮继续读取 `GameSvr/ProcessUserHuman.cpp`、`GameSvr/UserInfo.cpp` 与 `GameSvr/ObjectEngine.cpp`：

- `ProcessUserHuman` 是一个持续循环的工作线程函数；遍历 `g_xUserInfoList`，对处于 `USERMODE_PLAYGAME` 的用户调用 `CUserInfo::Operate()`，循环末尾调用 `SleepEx(1, TRUE)`。
- `CUserInfo::Operate()` 最终调用 `m_pxPlayerObject->Operate()`。
- 因此，玩家角色的 `m_DelayProcessQ` 与 `m_ProcessQ` 的常规消费发生在 `ProcessUserHuman` 工作线程的调用链上；并非在绘制线程或每个角色各自独立的线程中消费。
- 目前仍不能据此断言所有生产者都运行在同一线程。角色方法会被多处游戏逻辑调用，需继续核对 socket/门线程、怪物处理线程及用户线程间的调用边界，才能判定队列是否真正多生产者。

### 消息清理路径的补充核验

- `UpdateDelayProcessCheckParam1` 出队后，匹配的消息会先 `delete[] pszData`，再 `delete lpProcessMsg`；不匹配的消息重新入队。
- `UpdateProcess` 对即时消息队列采取相同的“匹配则释放数据缓冲与消息对象，不匹配则重新入队”策略。
- `AddProcess` 和 `AddDelayProcess` 都通过 `new _TPROCESSMSG` 创建消息，并在传入 `pszData` 时单独分配 `new char[nLen]`。当前代码没有检查第二次分配的结果，也没有检查最终 PushQ 的返回值。
- `CCharObject::~CCharObject` 函数体只显式清理可见对象列表；队列是在成员析构阶段由 `CWHQueue::~CWHQueue` 隐式清理。
- `CListNode<BYTE>::Clear(false)` 对队列存储指针执行 `delete m_pData`，而 `m_pData` 的静态类型为 `BYTE*`。真实动态对象是 `_TPROCESSMSG`，并且消息可能拥有单独的 `pszData` 缓冲；因此析构清理不等价于逐条执行正常消息销毁流程。

### 关于线程安全结论的限定

- 已确认常规消费者线程是 `ProcessUserHuman`。
- `PushQ` / `PopQ` 各自加锁，但 `GetCount` 没有加锁；若生产者与消费者并发，计数访问存在同步不一致。
- 尚未证明 AddDelayProcess/AddProcess 的所有调用点是否都被限制在该工作线程。故当前结论为“有条件的并发风险”，不能升级为已复现的数据竞争。

### Android实现提示

可将玩家逻辑作为单线程 actor：所有角色状态变更与消息队列读写都投递到同一逻辑线程；若必须多线程生产，则统一通过线程安全消息入口提交不可变消息，并用 RAII 保证消息对象和附属数据的释放。

## 2026-12-11 续：确认玩家消息队列存在跨工作线程生产/消费

### 独立工作线程的启动证据

继续读取 `GameSvr/SockMsg_DBSrv.cpp`，数据库连接成功后分别调用 `_beginthreadex` 启动：

- `ProcessUserHuman`
- `ProcessMonster`
- `ProcessNPC`

它们是独立创建的工作线程，不是同一个循环中的三个函数调用。

### 跨线程投递的具体路径

- `ProcessMonster` 工作线程遍历怪物生成列表，并在满足运行间隔时调用 `pMonsterObject->Operate()`。
- `CMonsterObject` 派生的双斧怪物攻击路径中，`CDualAxeObject::AttackTarget()` 调用 `FlyAxeAttack(m_pTargetObject)`。
- `FlyAxeAttack` 对目标执行伤害处理后，调用目标的 `AddDelayProcess(... RM_STRUCK ...)`。
- 目标指针类型是 `CCharObject*`；当目标是玩家角色时，这条调用链会从 `ProcessMonster` 线程向玩家的 `m_DelayProcessQ` 投递消息。
- 与此同时，`ProcessUserHuman` 工作线程遍历在线用户并调用 `pUserInfo->Operate()`，最终进入玩家对象 `CPlayerObject::Operate()`，读取并消费同一延迟消息队列。

因此，至少存在一个明确的跨工作线程生产/消费场景：怪物线程生产玩家延迟消息，玩家线程消费该队列。该结论由线程启动、线程循环、怪物攻击调用链及玩家消费调用链共同支持。

### 并发风险从“条件性推测”升级为“源码路径已证实”

- 当前有效的 `CWHQueue::PushQ` 和 `PopQ` 各自对链表操作加锁。
- 但 `CPlayerObject::Operate()` 在 PopQ 循环前调用 `GetCount()`；`CList<T>::GetCount()` 直接读取 `m_nCount`，没有获取同一把锁。
- 入队的 `CList<T>::Insert()` 与出队的 `RemoveNode()` 会在队列锁内递增/递减 `m_nCount`。
- 因此，在怪物线程 PushQ 与玩家线程 GetCount 并发时，存在对同一计数成员的未同步读写；这是明确的 C++ 数据竞争风险。PushQ/PopQ 的加锁并不能保护不加锁的 GetCount。
- `CPlayerObject::Operate()` 先取一次队列数量，再按该快照循环 PopQ。并发投递的新消息可能留到下一轮处理；这本身未必是错误，但快照读取不受同步保护是独立问题。

### 证据边界与修复建议

- 本轮证明了跨线程访问路径和计数器未同步访问，不代表已经动态复现崩溃或内存破坏。
- 还需继续检查玩家对象关闭/销毁与怪物攻击投递之间的生命周期同步；即使队列内部锁安全，也不能自动保证队列所属角色对象不会在生产者持有裸指针时被销毁。
- Android复刻建议：将玩家对象状态与队列消费固定在玩家逻辑线程；其他线程只向稳定的消息入口投递不可变消息。若保留并发队列，则计数读取必须纳入同一锁或使用具备明确内存序的原子计数，并建立角色关闭屏障，防止对象销毁后继续投递。

### 玩家对象关闭与怪物线程持有引用的生命周期边界

继续核对 `UserInfo.cpp`、`ProcessLogin.cpp` 和 `Global.cpp`：

- 玩家对象不是在登录时通过 `new CPlayerObject` 动态分配，而是从全局静态数组 `g_xPlayerObjectArr(10000)` 中取得槽位，`CUserInfo::m_pxPlayerObject` 指向数组元素。
- `CUserInfo::CloseUserHuman()` 会获取 `CUserInfo` 自身的 Lock，保存玩家数据、清理可见对象列表、从地图移除玩家对象，并设置 `m_fIsAlive = FALSE`。
- 在本次读取到的 CloseUserHuman 函数范围内，没有看到它把 `m_pxPlayerObject` 置空，也没有看到它直接 delete 玩家对象；数组对象本身具有静态存储期，因此不能简单把此问题描述成“关闭时立刻释放对象导致悬空指针”。
- 但怪物对象的 `m_pTargetObject` 是指向 `CCharObject` 的裸指针。怪物线程会读取目标坐标、攻击目标并向目标队列投递消息；`CUserInfo::Lock()` 并不是玩家对象的队列锁，也没有在已检查的怪物攻击路径中看到获取该 UserInfo 锁。
- 因此，关闭期间的并发状态访问、目标失效后的行为，以及静态数组槽位重新分配时旧怪物目标指针是否会指向新会话，仍是需要继续核验的生命周期问题。当前证据不足以断言已经发生 use-after-free；更准确的风险描述是“跨线程裸指针引用与玩家会话关闭/槽位复用之间缺少已证实的统一屏障”。

后续需追踪 `CStaticArray::GetFreeKey` 的空闲标记规则、关闭后 `m_bEmpty` 的置位位置，以及怪物目标失效清理是否覆盖玩家离线和槽位复用场景。

## 2026-12-11 续：静态玩家对象池的游标越界与回收条件

### CStaticArray::GetFreeKey 的实际算法

本轮读取 Def/StaticArray.h、GameSvr/ObjectPlayer.h/.cpp、ProcessLogin.cpp：

- g_xPlayerObjectArr 是 CStaticArray<CPlayerObject>(10000)，底层通过 new T[nSize] 一次性创建对象数组。
- GetFreeKey() 从 m_nCursor 向数组尾部扫描 IsEmpty()；没找到时，再从0扫描到 m_nCursor。
- 每找到一个空槽，只执行 m_nCursor++，没有取模、没有限制到 m_nSize，也没有在游标到达数组末尾时重置为0。

### 可由代码直接推导的越界场景

当游标已经等于数组容量（10000）时，第二轮扫描范围为 [0, 10000)，索引合法。如果此时在较低索引（例如3）找到一个空槽，函数仍执行 m_nCursor++，游标变为10001。下一次调用中，第一轮扫描因起点大于容量而跳过；第二轮循环条件为 nFind < m_nCursor，会访问索引0至10000，其中10000已经越过数组最后一个合法索引9999。

因此，在“游标到达容量后又找到一个已释放的低位空槽”的条件下，下一次 GetFreeKey() 存在确定的数组越界读取风险。此处是静态代码推导，尚未动态运行复现。

### 玩家槽位是否真的会释放：证据边界

- CPlayerObject::Constructor() 将对象自己的 m_bEmpty 初始化为 true；CPlayerObject::IsEmpty() 直接返回该字段。
- 登录分配槽位后，ProcessLogin.cpp 将该玩家对象的 m_bEmpty=false。
- CUserInfo::CloseUserHuman() 末尾设置的是 CUserInfo::m_bEmpty=true，这是用户会话对象自己的字段，不是 CPlayerObject::m_bEmpty。
- 在已检查的 ObjectPlayer.cpp、ProcessLogin.cpp 与 UserInfo.cpp 生命周期路径中，没有看到玩家对象的 m_bEmpty 在退出时被重新置为 true。因此，不能把用户会话标记为空误当成玩家对象槽位已经归还。
- 尚需全仓库确认是否有其他清理路径会把 CPlayerObject::m_bEmpty 置回 true；在完成全局引用核查前，不把“玩家槽位必然可复用”作为事实。

### 对象池研究的后续问题

1. 全仓库搜索 CPlayerObject::m_bEmpty 的所有写入点，确认槽位释放是否遗漏。
2. 核对 CStaticArray::GetFreeKey() 是否在其他类型上复用；该模板算法的游标越界问题不局限于玩家数组。
3. Android复刻不照搬此对象池实现；若采用对象池，应使用有界循环扫描/位图空闲索引，并让槽位分配与回收在同一同步策略下完成。

## 2026-12-11 续：离线玩家仍可能被怪物视为有效目标

本轮继续核对 ObjectMonster.cpp 的 IsProperTarget、Run、AttackTarget 与 CDualAxeObject::FlyAxeAttack，并对照 UserInfo.cpp 的 CloseUserHuman：

- CMonsterObject::IsProperTarget() 对人类目标执行 dynamic_cast<CPlayerObject*>，并调用 IsEmpty()；若为空槽才拒绝该目标。
- CPlayerObject::IsEmpty() 返回 m_bEmpty。登录时该字段被置为 false；已检查的 CloseUserHuman() 退出路径只把 CUserInfo 自己的 m_bEmpty 置为 true，没有把玩家对象的 m_bEmpty 复位。
- CUserInfo::CloseUserHuman() 会将玩家对象 m_fIsAlive 设为 FALSE，并从地图移除，但这不是 IsEmpty() 所检查的字段。
- CMonsterObject::Run() 对现有 m_pTargetObject 的清理条件检查目标锁定超时、m_fIsDead、m_fIsGhost 和距离；在本次读取的条件中没有检查玩家对象的 m_fIsAlive。
- CDualAxeObject::FlyAxeAttack() 直接读取目标坐标，造成伤害，并调用目标 AddDelayProcess(RM_STRUCK...)。这条路径没有在函数内部再次检查玩家是否仍在线。

由此可提出一个比“悬空指针”更准确的风险：如果怪物在玩家退出前已持有该玩家对象的 m_pTargetObject，退出后玩家对象仍是静态数组中的有效内存，且 m_bEmpty 仍为 false，那么怪物目标有效性检查可能继续接受该对象；玩家对象 m_fIsAlive=false 并未在已检查的怪物目标过滤逻辑中得到使用。可能出现对离线玩家对象继续读写状态或投递延迟消息的情况。该风险依赖具体线程时序，尚未动态复现；不能称为 UAF。

另一个生命周期问题是 CUserInfo 会在 CloseUserHuman() 末尾将自身 m_bEmpty 置 true，未来可能被新的会话重用；若旧 CPlayerObject 的 m_pUserInfo 仍指向同一个 CUserInfo 槽位，则旧玩家对象可能观察到新会话状态。当前仅证实 CloseUserHuman() 未在该路径清空旧玩家对象的 m_pUserInfo，尚未证实会话槽位复用后的具体错误行为。

### 复刻启示

Android/服务端对象生命周期应区分“对象内存仍存在”“角色已离线”“对象池槽位可复用”三个状态。目标引用宜携带会话代次/稳定句柄；离线时先撤销目标引用并停止向该角色投递，再回收槽位。单一 alive/empty 布尔值不应同时承担内存占用、在线状态和对象复用语义。


## 2026-12-11 续：登录线程退出路径与会话对象复用边界

本轮进一步核对 ProcessLogin.cpp、UserInfo.cpp、ProcessLogin 的退出分支及 LoadPlayer 分配路径：

- ProcessLogin() 在处理 g_xLoginOutUserInfo 时，先取得 CUserInfo 指针并调用 pUserInfo->Lock()；当 m_btCurrentMode 为 USERMODE_LOGOFF 时，调用 CloseUserHuman()，随后从 g_xLoginOutUserInfo 移除该节点并继续遍历。
- CloseUserHuman() 自身也调用 Lock()，并在函数末尾将 CUserInfo::m_bEmpty 设为 true、Unlock()。外层 ProcessLogin() 分支在 continue 前没有显式执行对应的 pUserInfo->Unlock()；需要结合 CIntLock/CCriticalSection 的递归语义和调用栈继续核对，不能直接推断为永久锁死。
- LoadPlayer() 将 CUserInfo::m_pxPlayerObject 指向 g_xPlayerObjectArr[nIndex]，并将玩家对象的 m_pUserInfo 指向该 CUserInfo。已检查的 CloseUserHuman() 路径没有清空玩家对象的 m_pUserInfo，也没有将玩家对象 m_bEmpty 复位。
- 因而退出完成后，至少有两个独立对象池状态需要分别追踪：CUserInfo 会话槽位通过自身 m_bEmpty=true 表示可回收；CPlayerObject 槽位却未在该路径归还。若 CUserInfo 槽位被新连接复用，旧玩家对象仍保留指向该 CUserInfo 槽位的裸指针，这构成跨会话代次引用风险。尚未证明新会话复用后旧对象确实再次被访问，因此不定性为已复现故障。
- CloseUserHuman() 从地图移除玩家对象并将 m_fIsAlive=false；怪物已有目标的 Run() 路径检查目标超时、死亡、幽灵状态和距离，但当前检查片段没有检查 m_fIsAlive，也没有在每次攻击前重新调用 IsProperTarget()。IsProperTarget() 检查的是 CPlayerObject::IsEmpty()，而该字段在退出路径未复位。这使“已经被选中的目标”与“新扫描目标”的校验强度并不相同。

### 当前结论边界

确认：登录退出分支调用 CloseUserHuman() 后移除会话列表节点；CloseUserHuman() 将会话对象标为空，但没有在已读路径清除玩家对象的 m_pUserInfo，也没有复位玩家对象 m_bEmpty。  
风险推断：CUserInfo 槽位复用后，旧玩家对象可能通过残留裸指针观察到新会话；怪物可能继续使用已经离线的玩家对象目标。  
未确认：会话槽位复用后是否存在可达的实际错误访问；是否有其他线程/清理路径在此后统一撤销这些引用；退出分支的锁是否由外围设计有意保持。以上均需继续追踪，不宣称动态复现。


## 2026-12-11 追加复核：三个未完全理解文件的职责链

本次按固定源码基准 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 重新读取了三个文件的关键函数区间。此次补充的是函数职责、调用顺序和数据流理解；**不将其直接折算为文件“完全理解”或行数覆盖增加**。

### 1. WindHorn/WHDXGraphic.cpp：DirectDraw7 图形窗口与像素绘制层

复核区间：414–938、1530–1724、1985–2257、2528–2675、3999–4326、5986–6295。

- `FindDriverAndDevice()` 根据设备模式标志在枚举设备中选择驱动/设备，优先选择硬件 3D 能力设备；设备枚举由文件末尾的 DirectDraw/Direct3D 回调填充设备信息和可用显示模式。
- `CreateDXG()` 建立 DirectDraw7 对象，设置窗口/全屏协作级别和显示模式，创建主/后台 surface；若启用 D3D，则查询 Direct3D7、创建设备、设置 viewport，并按标志创建 Z buffer。
- `CreatePrimarySurface()` 在窗口模式创建 primary front surface 与独立 offscreen backbuffer；全屏模式创建带一个 attached backbuffer 的 primary flip complex surface。两种模式都会建立 HWND clipper 并绑定 front surface。
- `DrawWithImage()` 将 16-bit WORD 像素写入 backbuffer，使用 `lPitch >> 1` 作为目标行跨度，源像素值 0 被当作透明像素跳过；绘制前按显示范围裁剪源区域。
- `DrawWithImagePerLineClipRgn()` 以逐行 memcpy 写入裁剪区域，不做透明色判断；与前者的透明语义不同。
- `DrawWithImageForCompClipRgnBase()` 按行解析压缩像素流：行首 WORD 给出该行编码跨度；控制码 `0xC0` 表示跳过透明长度，`0xC1` 表示复制普通像素段，`0xC2/0xC3` 进入两种指定颜色的着色段。该路径在写入前同时处理画面边界和每行左右裁剪。
- `Present()` 当前有效路径是将 backbuffer Blt 到 frontbuffer 的窗口矩形；Flip 调用被注释。遇到 surface lost 时尝试 Restore front/back surface；`RestoreSurfaces()` 则调用 DirectDraw RestoreAllSurfaces。
- `DestroyDXGObjects()` 按设备、surface、clipper、D3D/DD 对象和字体顺序释放图形资源。失败路径是否完整回滚仍需结合调用者继续核对。

理解边界：已建立设备枚举→DirectDraw/D3D 初始化→surface 创建→CPU 像素/压缩像素写入→Present 的主链。尚未完成所有压缩绘制变体（颜色混合、灰度、内存目标）的逐分支等价分析，也未验证锁失败、surface 丢失及恢复时的实际行为。

### 2. GameSvr/ObjectEngine.cpp：角色基类状态、消息队列和移动

复核区间：668–852、995–1140、1220–1566、1643–1772。

- `CCharObject::Run()` 是角色状态周期更新：遍历状态数组，按每秒节拍递减有限时长状态；状态归零时生成角色状态变更消息，防御/魔防类状态到期还会触发玩家能力重算。
- 当前活动的 `CCharObject::Die()` 代码只清除持续恢复量、记录死亡时间、对人/动物发送死亡引用消息并设置 `m_fIsDead`。后面大段旧死亡惩罚、掉落和日志逻辑位于块注释中，不能当成当前执行逻辑。
- `UpdateProcess()` / `UpdateDelayProcessCheckParam1()` 会先扫描并删除匹配的旧消息，再插入新消息；若消息带 `pszData`，替换时显式释放旧字符串。
- `AddProcess()` / `AddDelayProcess()` 分配 `_TPROCESSMSG`，复制标量参数、调用者对象指针及可选字符串；即时消息 delivery time 为 0，延迟消息为 `GetTickCount()+nDelay`。即时消息在 ghost 状态下不入队，延迟消息路径没有同样的 ghost 判断。两处均未检查 `PushQ()` 返回值。
- `WalkTo()` 先由方向计算单格目标，再走 `WalkXY()`；`WalkXY()` 检查门事件、地图可通行性和移动对象占位，成功后发出 `RM_WALK` 并更新坐标/方向。
- `RunTo()` 按方向预计算连续两格（骑马为三格），逐格调用 `CanMove()`，再交给 `RunXY()`；`RunXY()` 通过地图移动对象操作确认移动，发出 `RM_RUN`，更新坐标/方向，并扣减恢复节拍。由此可确认服务端移动不是单纯客户端坐标设置，而是经过地图占位检查的权威状态迁移。

理解边界：消息队列的生产者/消费者关系和移动状态迁移已建立；队列底层节点所有权、并发访问与对象指针有效期仍需跨文件追踪，尤其是怪物线程生产、玩家线程消费的具体路径。

### 3. GameSvr/ObjectPlayer.cpp：玩家初始化、玩家周期与命令处理

复核区间：14–139、446–571、844–963、1146–1258、1556–1588、1636–1731、2118–2310。

- 玩家构造/空槽状态由 `Constructor()` 与 `IsEmpty()` 表达；玩家对象另有继承自 `CCharObject` 的地图/战斗状态，不能把用户会话槽位状态与玩家对象槽位状态视作同一个生命周期。
- `Initialize()` 从 `m_pUserInfo` 读取角色保存的地图、坐标、方向和名字；取得地图后排入登录处理、加入地图移动对象集合、排入转向/能力/子能力/昼夜/装备/技能等初始化消息，并根据等级及装备重新计算属性。
- `RecalcAbilitys()` 以基础能力为起点，读取穿戴物品附加能力、负重、隐身状态、武器光源、命中速度及防御状态，形成工作能力，再通过角色状态消息同步变更。
- `CPlayerObject::Run()` 清理已死亡、幽灵化或 master 关系失效的召唤对象，再调用 `CCharObject::Run()` 执行基类状态周期。
- `SpellXY()` 先通过快捷键找到玩家技能记录和魔法定义；部分技能是切换玩家开关状态，普通技能先检查并扣除 MP、生成技能表现消息，再进入 `DoSpell()` 执行具体效果。
- `Operate()` 是玩家工作循环的关键入口：先检查用户会话指针和限时火剑状态，处理地图事件传送，执行玩家 Run；随后按队列快照处理延迟消息（未到投递时间的消息重新入队），再消费即时命令队列。已复核的即时命令分支包括转向与走路，成功/失败会生成 `+GOOD/` 或 `+FAIL/` 前缀并附服务器 tick 回应。
- 延迟队列处理会解包如 `RM_STRUCK`、`RM_DELAYMAGIC` 等消息，并可能继续向目标角色投递即时消息；消息中的 `pCharObject` / `lParam3` 是裸对象指针，因此其有效期必须与对象池回收顺序共同验证。

理解边界：玩家初始化→周期更新→延迟消息→即时命令→属性/技能处理的主链已建立；`Operate()` 后续所有命令分支、数据库物品更新全路径和断线清理仍需逐段复核。本文件暂不标记为完全理解。

### 本轮结论

本次把三个文件从“仅有行覆盖记录”推进到“关键职责链已交叉阅读”：
- 图形层：已建立 DirectDraw surface 与像素绘制主链；
- 角色引擎层：已建立状态周期、消息投递和地图移动主链；
- 玩家层：已建立登录初始化、属性/技能、延迟与即时命令主链。

上述补充不代表三个文件全部分支均已理解，也不代表此前识别的并发/生命周期风险已经动态复现。常规审计的 425/495 阅读、422/495 理解统计暂不调整；大文件 12,850 行覆盖统计也不调整。


## 2026-12-11 续：ObjectPlayer::Operate 消息分派后半段（源码行 2311–3050）

本轮继续按固定基准 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 阅读 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 的 2311–3050 行。源文件 blob SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。这是对既有 Operate() 消息分派理解的新增区间；不把它折算成整个文件完全理解。

### 客户端命令分支：输入校验、业务调用和响应并不统一

- `CM_RUN` 在角色未死亡时调用 `RunTo(dir)`，根据结果写入 `+GOOD/` 或 `+FAIL/`，附加服务器 tick 后经 `SendSocket` 返回。
- `CM_HIT/CM_LONGHIT/CM_WIDEHIT/CM_FIREHIT/CM_POWERHIT` 共用命中处理分支，转调 `HitXY(...)`；死亡状态下拒绝，结果同样通过 GOOD/FAIL 和 tick 回应。
- `CM_RIDE` 转调 `DoRideHorse`，受死亡状态限制并返回 GOOD/FAIL。
- `CM_SAY` 仅在 `pszData` 非空时转调 `ProcessForUserSaid`，此分支没有统一 GOOD/FAIL 回应。
- `CM_SPELL` 在未死亡时转调 `SpellXY`，并返回 GOOD/FAIL。
- `CM_TAKEONITEM`、`CM_TAKEOFFITEM`、`CM_EAT` 从消息字符串解码 6-bit 数据，再分别调用穿戴普通/生成物品、卸下物品、使用物品的服务端业务函数。穿戴分支依据解码首字符是否为 `G` 区分生成物品路径。
- `CM_DROPITEM` 解码物品标识后调用 `UserDropGenItem` 或 `UserDropItem`；根据布尔结果构造 `SM_DROPITEM_SUCCESS/FAIL` 并发送编码后的物品数据。
- `CM_PICKUP` 只有在消息坐标与玩家当前坐标完全相等时才调用 `PickUp()`；拾取动作不接受消息携带的任意远端坐标。
- `CM_QUERYUSERNAME`、`CM_QUERYBAGITEMS`、`CM_MAGICKEYCHANGE`、`CM_BUTCH` 等分支分别转调查询、背包发送、快捷键变更和挖掘业务函数。

### 服务端消息分支：把逻辑事件转换为客户端协议包

- `RM_LOGON` 先发送新地图数据，再发送 `SM_LOGON`，附带玩家坐标、方向、光照、基础外观和扩展外观，随后查询附近玩家名并发送地图名。
- `RM_HEAR/RM_CRY/RM_WHISPER/RM_SYSMESSAGE...` 根据消息类型映射到不同客户端消息 ID 和颜色参数，再将文本内容做 6-bit 编码发送。
- `RM_TURN/RM_WALK/RM_RUN` 对非自身角色生成相应 `SM_*` 消息，序列化角色长特征、状态；人类角色还附带 `TOBJECTFEATUREEX`。这说明可见角色移动/转向的网络表现包携带的不只是坐标与方向，也包含角色外观/状态描述。
- `RM_HIT` 及远程/范围/火焰/强力攻击事件分别映射到对应 `SM_*` 表现消息；`RM_SPELL/RM_SPELL2` 额外编码魔法 ID；`RM_MAGICFIRE` 编码效果相关 DWORD。
- `RM_STRUCK/RM_STRUCK_MAG` 在伤害值有效且来源对象指针非空时构造 `SM_STRUCK`，发送来源对象当前 HP/MaxHP、特征、状态及伤害参数；若攻击来源就是自身，还重置恢复节拍并递减自动恢复计数。
- `RM_CHANGEMAP` 发送地图切换消息和地图名；`RM_DOOROPEN` 发送门开启消息；`RM_ABILITY/RM_SUBABILITY/RM_LEVELUP` 发送基础能力、次级能力和升级后的能力刷新。
- 其余已读分支还包括死亡/骷髅化、血量显示开关、装备列表、魔法列表、昼夜变化、魔法受击、角色状态变化、光照变化、魔法熟练度、挖起/挖落及地面物品显示等协议转换。

### 对 Android 客户端复刻的直接意义

1. 玩家移动不能只在本地修改坐标：服务端移动命令会经过 `RunTo/RunXY` 与地图占位检查，随后以 `RM_RUN` 等事件广播；客户端应把权威位置更新与动画表现分开处理。
2. 角色渲染至少需要同时消费移动事件、方向、光照、长特征、角色状态以及人类扩展外观；只实现一个坐标包不足以还原完整角色表现。
3. 地图切换、门开启、昼夜/光照、死亡、受击和地面物品显示均通过独立事件/协议分支传递，应作为独立渲染事件类型建模，而不是塞进单一移动状态。
4. 物品穿戴、卸下、拾取、丢弃和使用是服务端业务命令；客户端负责发送意图并消费结果/状态刷新，不应把 UI 点击等同于业务成功。

### 尚待核验的边界

- 本区间看到多个分支直接解引用 `lpProcessMsg->pCharObject` 或使用 `pszData`；其非空保证、消息对象释放顺序和指针生命周期需回到消息构造入口、队列弹出及所有生产者继续追踪，不能仅凭本段断言缺陷。
- `CM_TAKEONITEM/TAKEOFFITEM/EAT/DROPITEM` 的 6-bit 解码缓冲区长度和输入最大长度，需要核对消息字符串分配长度及解码函数的边界约定。
- 本次只完成 `Operate()` 分派区间的进一步理解；后续仍需继续读完剩余命令分支，并追踪被调用的物品、战斗、地图和网络函数实现。

本轮实际新增阅读区间为 2311–3050 行（740 行源码范围）。常规审计仍保持 425/495 阅读、422/495 理解；大文件专项既有 12,850 行覆盖统计暂不更改，待统一核对审计口径后再调整。


## 2026-12-11 续：ObjectPlayer::Operate 消息分派尾段与消息释放（源码行 3051–3240）

继续阅读固定源码版本 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 的 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 第 3051–3240 行。源文件 blob SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本段覆盖 `Operate()` 的消息分派尾段和每条消息的释放代码。

### 新确认的消息映射

- `RM_ITEMHIDE` → `SM_ITEMHIDE`：地面物品隐藏。
- `RM_DURACHANGE` → `SM_DURACHANGE`：装备耐久变化。
- `RM_WEIGHTCHANGED` → `SM_WEIGHTCHANGED`：负重、穿戴负重和手持负重刷新。
- `RM_GOLDCHANGED` → `SM_GOLDCHANGED`：金币数刷新。
- `RM_WINEXP` → `SM_WINEXP`：经验增加。
- `RM_SHOWEVENT/RM_HIDEEVENT` → 显示/隐藏场景事件。
- `RM_CHANGENAMECOLOR` → `SM_CHANGENAMECOLOR`：角色名字颜色变化。
- `RM_FLYAXE`、`RM_LIGHTING`：把关联对象的坐标/附加参数编码进扩展消息，再发送飞斧或雷电效果。
- `RM_ITEMUPDATE` → `SM_ITEMUPDATE`：发送物品更新数据。
- `RM_USERNAME` → `SM_USERNAME`：发送角色名和名字颜色。
- `RM_CHANGEFACE` → `SM_CHANGEFACE`：变更外观并附带角色特征、状态。

### 消息释放路径：本段能确认什么

完成 `switch (lpProcessMsg->wIdent)` 后，代码统一检查 `lpProcessMsg->pszData`：非空则用 `delete []` 释放并置空；随后对消息本体执行 `delete lpProcessMsg` 并置空局部指针。

这补充了前面消息队列所有权研究的一项重要证据：在该消费路径中，`pszData` 是由消息消费端单独释放的，消息结构体本身随后单独释放。因此，先前对 `CWHQueue::ClearAll/CListNode<BYTE>::Clear(false)` 在队列析构/清空时是否按 `_TPROCESSMSG` 正确析构、是否释放其 `pszData` 的疑问仍然成立为待核验点，但必须区分“正常消费路径有显式释放”与“队列被清空/析构时的清理路径”。不能再笼统描述为所有路径都没有释放 `pszData`。

### 对客户端复刻的意义

Android 协议/UI 层还需要处理装备耐久、负重、金币、经验、地面物品显隐、场景事件、名字颜色、飞斧/雷电效果、物品更新和角色改脸等独立事件。它们不是单纯角色移动数据；建议按协议事件类别分派到角色状态、背包/装备状态、地图对象层和特效层。

### 尚待核验

- `RM_FLYAXE/RM_LIGHTING` 将 `lParam3` 作为对象指针使用，当前片段仅判断非零，没有证明对象在消费时仍有效；需要追踪生产者、队列延迟和对象回收。
- `RM_ITEMUPDATE/RM_USERNAME` 对 `pszData` 调用 `memlen` 并传入 6-bit 编码函数；需核对消息构造端是否保证以 NUL 结尾、长度上限是否匹配缓冲区。
- 本段结束了当前可见的 `Operate()` 分派和消费端释放路径，但并不等于整个 `ObjectPlayer.cpp` 或其所有被调用业务函数都已理解。

本轮新增实际源码阅读范围为 3051–3240 行（190 行）。本轮累计对 `ObjectPlayer.cpp` 连续新增阅读区间为 2311–3240 行（930 行）。常规审计 JSON 尚未重算，因此常规统计仍为 425/495 阅读、422/495 理解；专项文档行覆盖统计也暂不更改，待统一审计时再调整。


## 2026-12-11 续：ObjectPlayer 前部物品/经验/能力逻辑交叉阅读（源码行 1–850）

本轮回到固定源码版本 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，阅读 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 第 1–850 行，补充 `Operate()` 之外的玩家业务逻辑。源文件 blob SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮不是重新统计整文件行覆盖，而是把此前已覆盖文件的业务职责和调用链补充到专项理解记录。

### 1. 物品使用、读技能书和客户端物品数据

- `ReadBook()`：先从 `CUserInfo` 取得技能 ID，检查是否已学；再校验职业匹配（或通用职业 99）和等级门槛。满足条件后创建 `_THUMANMAGICRCD`，加入玩家技能记录，重算能力，并把客户端技能记录（效果、效果类型、需求等级、训练值、默认法术、延迟）编码为 `SM_ADDMAGIC`。
- `EatItem()`：读取生成物品标准数据；只接受 `wStdMode == 0`。一种物品直接增加 HP/MP，另一种增加持续恢复量，并以 500 为上限条件。
- `ServerGetEatItem()`：根据物品标准模式分派；模式 0 消耗并移除物品，模式 4 作为技能书调用 `ReadBook()`，成功后移除物品，并根据已学习技能开放远程/范围攻击能力；最后发送 `SM_EAT_OK/FAIL`。
- `SendAddItem()`：普通物品和生成物品走不同标准物品表，读取标准属性/升级属性，补齐前缀名、制造索引和耐久，序列化为 `SM_ADDITEM`。

### 2. 拾取流程及数据库状态

`PickUp()` 先从玩家当前位置取地面物品。金币路径先从地图移除，增加金币成功后发送隐藏事件、刷新金币并释放地图对象；若金币增加失败，则把对象重新放回地图。

普通物品路径则先检查背包空间，再从地图移除物品，调用 `UpdateItemToDB(..., _ITEM_ACTION_PICKUP)` 更新归属。数据库更新成功后发送隐藏事件、发送物品数据、加入玩家背包列表并释放地图包装对象。

**需要重点复核的静态风险：** 普通物品路径中，若 `RemoveObject()` 成功而 `UpdateItemToDB()` 返回失败，当前可见代码没有像金币分支那样把 `pMapItem` 重新放回地图，也没有在该失败分支释放它。按本函数局部控制流，这可能造成地面物品从地图消失且对象未释放。此结论是静态代码路径推断；仍需确认 `RemoveObject`、数据库更新调用契约及外部清理机制，尚未动态复现。

### 3. UpdateItemToDB 的数据库动作

- 从制造索引拆分物品类型、日期和序号；若日期和序号均为 0，则走 `DB_MAKEITEMRCD2` 远程数据库消息路径。
- 否则按 `_ITEM_ACTION_THROW/PICKUP/UPDATE` 构造 `TBL_CHARACTER_ITEM` 更新语句；执行成功且记录数大于 0 返回 2，失败返回 0。
- `_ITEM_ACTION_CREATE` 的 INSERT 语句目前被注释，进入该 case 后不会构造有效 SQL，之后仍可能落入执行空/旧缓冲区的路径；需要核实该动作是否仍会被调用。
- **字段映射疑点：** THROW、PICKUP、UPDATE 三组 SQL 参数列表中，`FLD_VALUE5` 和 `FLD_VALUE6` 对应实参都出现 `btValue[5]`，而后续字段继续从 `btValue[6]` 开始。这看起来像复制/索引错误，导致某一属性值重复写入、另一属性值遗漏。属于明确的源码映射异常迹象，但需对照数据库字段定义、原始 Delphi 版本和结构体索引约定后才能定性为缺陷。
- SQL 由 `sprintf` 拼接；本段显示账号/角色名等字符串参与语句构造。应继续核查输入约束、字符转义和数据库接口，不在缺少调用边界证据时直接断言可利用的注入漏洞。

### 4. 经验、升级和战斗属性重算

- `WinExp()` 累加经验，更新幸运值并排队 `RM_WINEXP`；达到升级阈值时扣除升级所需经验、增加等级并调用 `HasLevelUp()`。
- `HasLevelUp()` 更新最大经验、等级属性、综合能力，并排队 `RM_LEVELUP`。
- `RecalcHitSpeed()` 重置命中/速度相关值和技能指针，再遍历角色技能记录，按技能 ID 重建烈火、半月、刺杀/远程、雷电等技能引用及相关命中/攻击参数。
- `RecalcAbilitys()` 后续开始重算毒抗、恢复等能力；本轮只读到其开头，尚不能据此总结其完整装备属性叠加规则。
- `Whisper()` 通过玩家名查找目标玩家，找到后向目标的处理队列投递 `RM_WHISPER`；未找到则向发送者回报无法找到对象。

### 5. Android 复刻的直接启示

1. 背包/物品模块需要区分标准物品与生成物品，不能只用一套静态物品字段；制造索引、耐久、升级属性、前缀名都参与序列化。
2. 技能书不是简单消耗道具：学习后要更新技能记录、重新计算能力，并向客户端推送完整技能参数。
3. 拾取是地图对象移除、数据库归属变更、背包加入、客户端物品显示/隐藏的跨层事务；Android UI 不能在点击拾取时直接假定成功。
4. 经验和升级消息是异步事件；升级时客户端需刷新等级、经验上限、能力属性和相关表现。
5. 服务端按技能记录重新构建战斗属性引用，客户端技能面板/快捷栏应消费服务端技能列表，而非自行猜测职业技能状态。

### 尚待核验边界

- `PickUp()` 的普通物品数据库失败路径需要继续核对 `CMAP::RemoveObject/AddNewObject` 的所有权语义和异常清理。
- `UpdateItemToDB()` 的字段索引疑点需与表结构、`_TUSERITEMRCD` 定义和 Delphi 对照源码交叉验证。
- `RecalcAbilitys()` 只读到函数开头；装备、属性和能力完整计算尚未分析。
- `IsProperTarget()` 的组队/行会/PK 规则在此文件中有较大段注释掉的 Delphi 逻辑，当前 C++ 实际生效分支有限；需检查是否由其他模块补足，不能把注释内容当成当前运行规则。

本轮实际阅读区间为 1–850 行（850 行范围，分段读取）。此前 `ObjectPlayer.cpp` 专项新增连续区间 2311–3240 行仍独立记录；本轮回读前部是职责理解补充，不能与先前行覆盖机械相加成无重叠的总行数。常规审计 JSON 未更新，仍记 425/495 阅读、422/495 理解。


## 2026-12-11 续：ObjectPlayer 装备能力汇总、背包同步与初始化（源码行 851–1250）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，blob SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮分段读取 851–1250 行。

### 1. RecalcAbilitys：装备属性如何汇总到战斗属性

本轮读到该函数的主体和结尾，补齐上一轮只读到函数开头的缺口：

- 清零 `m_AddAbility`，把基础 `m_Ability` 复制到工作属性 `m_WAbility`，并重置工作负重。
- 遍历装备槽 `U_DRESS` 到 `U_RINGR`，对每件装备调用标准物品表的 `ApplyItemParameters()`，累加附加能力。
- 右手/武器重量累加到 `HandWeight`，其他装备重量累加到 `WearWeight`；武器的 `dwRSource` 另作为 `WeaponStrong`。
- 背包负重来自 `CUserInfo::CalcBagWeight()`。
- 隐身状态根据固定隐身标志和透明状态决定，状态变化时生成 `RM_CHARSTATUSCHANGED`。
- 重新调用 `RecalcHitSpeed()`，再根据右手物品耐久设置角色光照等级（有耐久为 8，否则为 2），变化时生成 `RM_CHANGELIGHT`。
- 将装备附加的抗魔、命中、速度、抗毒、恢复、攻击速度等属性累加到战斗参数；工作 HP/MP 上限、AC/MAC/DC/MC/SC 则由基础值与装备附加值组合。
- 防御提升、魔法防御提升状态会额外增加对应属性。
- 最后通过 `UpdateProcess(..., RM_CHARSTATUSCHANGED...)` 通知角色状态变化。

这确认了服务器的基础属性、装备附加属性、临时状态和工作属性是分层计算的。Android 客户端若展示属性面板，应区分基础能力和实际战斗能力，不能只把装备数值直接叠加到 UI。

### 2. 技能快捷键与背包数据同步

- `ServerGetMagicKeyChange()` 遍历技能记录，找到对应技能 ID 后更新 `btUseKey`。
- `SendMyMagics()` 调用 `EncodeMyMagic()`，将技能数量放进 `SM_SENDMYMAGIC` 消息头，并发送编码后的技能列表。
- `SendBagItems()` 分别遍历普通装备物品列表和生成物品列表；普通物品从 `g_pStdItemSpecial` 取标准/升级属性，生成物品从 `g_pStdItemEtc` 取标准属性；附加制造索引、耐久等字段后以 6-bit 编码并用 `/` 分隔，最终发送 `SM_BAGITEMS`，消息数量为两类物品数量之和。
- 因此初始背包同步是两种物品记录的合并序列化，不是单一数组或统一物品模板。

### 3. 职业等级成长曲线

`RecalcLevelAbilitys()` 按 `btJob` 分支计算等级基础属性：

- 道士（job 2）：HP/MP、负重成长采用独立公式；DC/SC 随等级变化，MAC 也按等级计算。
- 法师（job 1）：MP 成长较快，HP 和负重曲线不同；同时具备 DC/MC 的等级基础值。
- 战士（job 0）：HP 和负重成长较高，MP 使用线性公式；基础 DC/AC 按等级计算。
- 最后将当前 HP/MP 限制在新计算出的最大值以内。

这部分公式是服务端等级基础属性，不应误当作装备加成或客户端绘制参数。

### 4. Initialize：角色进入地图后的服务器初始化顺序

`Initialize()` 在存在 `m_pUserInfo` 时：

1. 清理最近受击时间统计；
2. 从角色记录读取坐标、方向和地图名；
3. 复制角色名字；
4. 找到地图后，先排入 `RM_LOGON`，再把玩家加入地图移动对象集合；
5. 发送初始转向引用消息；
6. 从角色记录恢复等级和经验，计算升级经验上限；
7. 依次执行等级基础属性重算和装备/状态综合能力重算；
8. 设置当前昼夜亮度；
9. 排入 `RM_ABILITY`、`RM_SUBABILITY`、`RM_DAYCHANGING`、`RM_SENDUSEITEMS`、`RM_SENDMYMAGIC` 等初始化消息；
10. 发送攻击模式相关系统提示。

这为登录后客户端初始化提供了明确顺序证据：角色坐标/地图与入图、能力数据、昼夜状态、装备外观和技能数据是不同消息阶段。客户端场景不应在仅收到角色坐标时就假定所有 UI 数据已齐备。

### 5. 尚待核验

- `RecalcAbilitys()` 中装备槽遍历边界与左右手/武器槽的定义，需结合枚举和物品表确认是否覆盖全部槽位且无重复。
- `ApplyItemParameters()` 的具体属性映射仍需进入标准物品实现核验。
- `SendBagItems()` 的缓冲区容量与逐项编码返回值需检查是否对总长度做充分边界保护；本段代码使用剩余缓冲长度传给编码函数，但分隔符追加和最终 NUL 仍需核对编码函数返回约定。
- `Initialize()` 在地图查找失败时没有进入初始化主体；失败处理由调用方负责还是会造成半初始化对象，需向上追调用点核实。
- 初始化消息入队顺序已确认，但客户端接收、排序和场景/UI消费时机需继续追踪。

本轮新读取 851–1250 行。常规审计 JSON 未更新；本轮属于大文件专项理解补充，不改变常规阅读率，也不将前后分段机械相加为无重叠总覆盖行数。


## 2026-12-11 续：ObjectPlayer 装备穿脱、地图同步与法术分派（源码行 1251–2050）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，blob SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮分段读取 1251–2050 行，重点是装备请求、地图消息和技能效果入口。

### 1. 装备校验和穿脱流程

- `MakeFeature()` 从用户记录读取性别、衣服、头发、武器外观，并设置扩展坐骑/颜色字段。
- `CheckTakeOnItem()` 对衣服检查制造索引前缀及性别；对武器/右手物品检查手持负重，其余装备检查穿戴负重；再按需求类型检查等级、DC、MC 或 SC。
- `ServerGetTakeOnItem()` 找到背包物品并通过校验后，把制造索引写入角色穿戴槽，更新衣服/武器外观，调用 `RecalcAbilitys()`，发送能力、子能力和 `SM_TAKEON_OK`，并广播 `RM_FEATURECHANGED`。
- `ServerGetTakeOnGenItem()` 对生成物品使用另一条列表查找路径，但同样更新穿戴索引、重算能力并同步外观。
- `ServerGetTakeOffItem()` 通过穿戴槽索引匹配后清空槽位，重算能力，发送 `SM_TAKEOFF_OK` 和外观变化；不匹配则返回失败。
- 当前 `DoRideHorse()` 主体实际直接返回 FALSE，骑马切换的旧逻辑被注释。不能因为存在函数或协议消息就认定此版本服务端已经支持骑乘。

### 2. 地图名称、地图切换和昼夜亮度

- `SendMapName()` 将地图文本名 6-bit 编码后以 `SM_MAPDESCRIPTION` 发送。
- `SendNewMap()` 以 `SM_NEWMAP` 发送对象标识、当前坐标、昼夜亮度和地图系列，并附带编码地图名。
- `DayBright()` 将内部亮度值 1、3、其他值映射为客户端的 0、1、2 档。
- 对 Android 客户端而言，地图切换至少包含地图标识/坐标/地图系列/亮度与地图描述，不应仅依据一个地图文件名就完成场景切换。

### 3. 玩家 Run 与屠宰交互

- `Run()` 先检查恢复类法术是否触发死亡，再清理已死亡、幽灵或主人关系失效的召唤物，最后调用基类 `CCharObject::Run()`。
- `ServerGetButch()` 限制目标与玩家的坐标距离，并检查地图对象有效性；只对已死亡且尚未变成骨架的动物扣减肉质和皮革值，达到阈值后改变骨架状态并广播 `RM_SKELETON`，最后广播屠宰动作。
- 该函数显示“交互动画消息”和“服务端状态变化”是分开的：客户端播放动作并不意味着服务端对象状态已成功改变。

### 4. SpellXY：法术快捷键入口与 MP 扣除

- `SpellXY()` 通过快捷键查技能记录，再通过技能 ID 查 `CMagicInfo`，计算当前技能等级的法力消耗。
- 特定技能（远程攻击、半月等）在此入口中切换玩家开关，并发送 `+LNG/-LNG`、`+WID/-WID` 等控制字符串；烈火类技能单独处理。
- 普通施法分支先检查工作 MP 是否足够，随后调用 `DamageSpell()`、`HealthSpellChanged()`，更新朝向并发送 `RM_SPELL` 或 `RM_SPELL2` 表现消息，最后进入 `DoSpell()`。
- 需要留意：普通分支的法力扣除发生在 `DoSpell()` 返回之前；部分 `DoSpell()` 分支仍可能因目标、护符、位置或其他条件失败而返回 FALSE。因此“施法函数返回成功/失败”和“是否已扣除 MP”不是同一判断，需继续追踪调用方如何解释返回值及客户端反馈，不能假设失败必定退还 MP。

### 5. DoSpell：效果分派的代表性路径

本轮读到的技能分支包括：

- 治疗：目标为空时转为治疗自身；目标 HP 未满时向目标投递延迟 `RM_MAGHEALING`。
- 雷电/火球：按魔法属性、MC 和技能等级计算威力，投递带延迟的 `RM_DELAYMAGIC`。
- 火焰风、火、雷光：调用范围推开、穿透魔法等地图/目标处理函数。
- 防御/隐身类：消耗护符耐久，再调用区域防御、个人隐身、群体隐身或圣盾效果。
- 骷髅召唤、神兽召唤：检查护符耐久和可用位置，投递延迟召唤消息。
- 灭天火/其他范围效果：按技能 ID 调用各自效果实现。
- 技能训练标志 `fTrain` 由各技能效果是否实际作用决定，表明技能经验增长与施法动画不是一回事。

### 6. Android 复刻启示

1. 装备穿脱成功后，客户端需要同时更新装备外观、角色能力和子能力；不能只更新背包槽位图标。
2. 角色外观字段应拆成性别、衣服、头发、武器及扩展特征，和地图实体的绘制状态关联。
3. 地图切换消息携带地图系列与亮度，客户端场景资源选择和环境光参数应跟随服务端状态。
4. 技能系统应分离快捷键映射、技能记录、MP消耗、目标校验、效果执行、延迟效果和技能训练；不能用“播放施法动画”代替整个施法状态机。
5. 协议中出现骑乘消息或接口不等于当前实现可用；必须以当前分支的有效代码为准。

### 尚待核验

- `CheckTakeOnItem()` 对制造索引首字符 `B` 的限制需要追踪物品索引编码来源，确认哪些物品属于可穿戴普通物品。
- 穿戴校验只在当前函数中可见等级/属性/负重/性别规则；职业、绑定、耐久等限制是否在上游完成，需追调用链。
- `SpellXY()` 传入 `nTargetObj` 后直接转换为 `CCharObject*`，需核对协议解码和对象有效性验证，尤其异步效果延迟期间的对象生命周期。
- `DoSpell()` 的其余分支、函数尾部训练值更新尚未读完；本轮范围止于 2050 行，不能据此声称整个法术系统已经理解。
- `SendNewMap()` 中地图系列与客户端地图加载器的映射关系需跨到客户端协议处理代码核验。

本轮新读取 1251–2050 行。常规审计 JSON 未更新；专项记录新增分析，不调整常规阅读率。该区间是独立读取范围，不能与之前记录的行范围直接累加成无重叠总行数。


## 2026-12-11 续：ObjectPlayer 法术结算与双队列消息消费（源码行 2051–2650）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，blob SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮实际读取 2051–2650 行，重点补足 `DoSpell()` 收尾及 `CPlayerObject::Operate()` 的延迟队列/普通队列处理。

### 1. DoSpell 收尾与技能训练

- 在技能效果分派结束后，统一发送 `RM_MAGICFIRE`，参数包含技能 ID、目标坐标和目标对象指针。
- 只有技能等级小于3，且玩家等级达到 `CMagicInfo::sNeed[技能等级]` 门槛时，才调用 `TrainSkill()`。
- `TrainSkill()` 普通模式增加传入训练值；快速训练模式乘以3。
- 此处可见技能表现消息、技能效果处理和技能训练是不同步骤；不能以收到 `RM_MAGICFIRE` 就推断技能效果成功或已升级。

### 2. 召唤物创建

- `MakeSlave()` 按怪物 Race 索引取怪物配置，调用 `AddCreatureSysop()` 创建对象；成功后设置主人指针并加入玩家召唤物列表。
- 该函数本体没有在可见代码中使用传入的等级、数量和归属时长参数完成召唤物成长/期限初始化；旧 Delphi 逻辑片段中有这些步骤，但在当前 C++ 实现被注释。需继续检查怪物创建函数是否承担了其中部分职责，不能直接把注释代码当成当前行为。

### 3. Operate 的执行顺序

`CPlayerObject::Operate()` 的顺序在本轮明确为：

1. 检查玩家会话指针；
2. 检查烈火攻击技能超时，超过20秒后关闭状态并发送 `+UFIR`；
3. 处理移动地图事件，必要时调用 `SpaceMove()`；
4. 调用 `Run()`；
5. 先消费延迟消息队列 `m_DelayProcessQ`；
6. 再消费普通消息队列 `m_ProcessQ`。

这说明延迟技能结算和普通客户端事件并不是一个队列，也不是简单按单一入队顺序混排；Android 若做本地模拟，至少要保留消息类别和延迟执行语义。

### 4. 延迟队列消费

- 每轮开始先取队列计数，再按该计数循环 Pop。
- 若消息的 `dwDeliveryTime` 尚未到达，则重新 Push 回延迟队列并继续。
- 已到期消息分派包括技能等级经验、受击转发、开启生命状态、持续治疗、延迟魔法伤害、延迟魔法受击、隐身变化和召唤物创建等。
- `RM_DELAYMAGIC` 从参数中取目标对象指针，计算魔法受击伤害；伤害有效时更新目标选择，并再次按施法坐标与目标当前坐标的范围校验，满足后才向目标投递 `RM_MAGSTRUCK`。
- 本段延迟消息处理结束处使用 `delete lpProcessMsg`。在当前已读分支中没有对 `pszData` 做统一释放；需结合 `AddDelayProcess()` 的分配方式确认延迟消息是否可能携带字符串，不能简单推断一定泄漏或一定安全。
- 延迟队列以对象指针保存施法者/目标。目标在延迟到期前死亡、离图或被复用时的有效性，需要结合对象回收和队列清理进一步验证。

### 5. 普通队列：输入命令与服务端确认

- `CM_TURN/CM_WALK/CM_RUN` 分别调用 `TurnXY()`、`WalkTo()`、`RunTo()`；角色死亡时直接失败。服务端用 `+GOOD/+FAIL` 加 tick 字符串反馈。
- 攻击命令统一进入 `HitXY()`；施法进入 `SpellXY()`；骑乘调用当前实际返回 FALSE 的 `DoRideHorse()`。
- 装备、卸装、吃药、丢弃物品等命令从字符串载荷解码制造索引，再进入对应业务函数。
- `CM_PICKUP` 还会校验请求坐标是否与玩家当前坐标完全一致，再执行拾取。
- 登录入图事件 `RM_LOGON` 会先发送新地图信息，再发送角色坐标/方向/光照/外观，查询周围角色名，最后发送地图文本名。这是客户端入图初始化消息的明确顺序证据。
- 周围角色的 `RM_TURN/RM_WALK` 会带角色特征、状态、玩家扩展外观；移动消息是服务端广播，不只是本地预测动画。

### 6. Android 复刻启示

1. 移动输入应区分转向、步行、跑步，并等待服务端式成功/失败和 tick 校正；不能只把摇杆位移直接改成屏幕坐标。
2. 入图应按“地图/环境 → 自身角色 → 周围角色 → 地图描述”等消息顺序构建场景，后续再核对其他初始化消息如何接入。
3. 技能延迟结算应由独立调度机制处理，并在到期时重新校验目标位置/有效性。
4. 角色移动和战斗动作需要以服务端状态事件驱动其他实体的动画；本地输入与权威状态应分离。
5. 队列 Pop 后对消息体的释放、载荷字符串的释放、指针对象的有效期应作为单独的生命周期设计问题。

### 尚待核验

- `AddDelayProcess()` 是否允许分配 `pszData`，以及延迟队列重排时是否会出现消息计数变化/饥饿。
- 延迟消息中的 `pCharObject` 和 `lParam3` 裸指针在对象删除、地图切换和会话退出时如何保持有效。
- `m_ProcessQ` 消费循环剩余分支及其末尾消息/字符串释放逻辑尚未读完。
- 登录初始化消息后续是否在同一普通队列中继续发送能力、装备、技能和昼夜状态，需结合消息生产端与客户端接收端交叉验证。
- `GetCount()` 与 Pop/Push 并发期间的队列一致性风险仍需回到队列实现核对，不能仅由本函数单线程消费代码下结论。

本轮新增实际读取区间为 2051–2650 行。常规审计 JSON 未更新，常规阅读/理解率保持不变；专项文档仅追加本轮证据，不将其与先前覆盖行数简单相加。


## 2026-12-11 续：ObjectPlayer 普通队列广播、场景事件与状态初始化（源码行 2651–3240）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，blob SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。本轮回读 2651–3240 行，补齐普通消息队列的主要广播与末尾清理路径。

### 1. 移动、攻击与技能表现消息

- `RM_RUN` 转为 `SM_RUN`，消息带发送对象标识、坐标、方向/亮度，并编码角色特征和状态；玩家对象还追加扩展外观。
- `RM_HIT/RM_LONGHIT/RM_WIDEHIT/RM_FIREHIT/RM_POWERHIT` 分别转为对应客户端攻击消息。
- `RM_SPELL/RM_SPELL2` 转为 `SM_SPELL/SM_SPELL2`，附带坐标、效果参数和编码技能 ID。
- `RM_MAGICFIRE` 转为 `SM_MAGICFIRE`，消息体编码一个 DWORD 参数。
- `RM_STRUCK/RM_STRUCK_MAG` 在伤害值大于0且来源对象有效时，发送目标当前 HP/MaxHP、外观和状态等数据。
- `RM_RUSH/RM_PUSH` 映射到冲锋/后退步消息；当前代码把原本的“非自身对象”条件注释掉，实际发送路径不再受该条件保护，需核对客户端对自身对象消息的处理。
- `RM_DISAPPEAR`、`RM_CLEAROBJECTS` 分别发送实体消失和清场消息。

### 2. 地图切换、门与环境

- `RM_CHANGEMAP` 发送当前地图坐标、昼夜亮度、地图系列，再调用 `SendMapName()`。
- `RM_DOOROPEN` 转为 `SM_DOOROPEN`，将门索引放入消息参数。
- `RM_DAYCHANGING` 转为 `SM_DAYCHANGING`，同时发送内部亮度和客户端亮度档位。
- `RM_SPACEMOVE_SHOW` 在当前消费分支中为空操作；需要查明是否由其他消息/客户端逻辑完成空间移动表现。

### 3. 入图后角色状态初始化

普通队列中还负责：
- `RM_ABILITY` → `SM_ABILITY`，发送金币、职业和完整工作能力结构；
- `RM_SUBABILITY` → `SM_SUBABILITY`，发送抗魔、命中、速度、抗毒、恢复等子属性；
- `RM_SENDUSEITEMS` → `SM_SENDUSEITEMS`，发送穿戴槽记录；
- `RM_SENDMYMAGIC` → `SendMyMagics()`，发送技能列表；
- `RM_DAYCHANGING` → 环境亮度同步；
- `RM_LEVELUP` 会连续发送等级经验、完整能力和子能力；
- `RM_HEALTHSPELLCHANGED` 同步 HP/MP/最大 HP；
- `RM_FEATURECHANGED` 同步角色外观变化；
- `RM_OPENHEALTH/RM_CLOSEHEALTH` 控制血条显示；
- `RM_CHARSTATUSCHANGED/RM_CHANGELIGHT` 同步角色状态和光照。
  
这与前面 `Initialize()` 排入初始化消息的记录相互印证：客户端应将能力、子能力、穿戴槽、技能列表和昼夜状态视为登录入图状态的一部分，而不是等用户打开面板才临时加载。

### 4. 地面物品、事件和外观更新

- `RM_ITEMSHOW/RM_ITEMHIDE/RM_ITEMUPDATE` 分别处理地面物品显示、隐藏和更新。
- `RM_DURACHANGE/RM_WEIGHTCHANGED/RM_GOLDCHANGED/RM_WINEXP` 更新耐久、负重、金币和经验。
- `RM_SHOWEVENT/RM_HIDEEVENT` 同步地图场景事件显示/隐藏。
- `RM_CHANGENAMECOLOR` 更新角色名字颜色。
- `RM_FLYAXE/RM_LIGHTING` 读取参数中的目标对象坐标/附加数据，构造飞斧和雷电表现消息。
- `RM_USERNAME`、`RM_CHANGEFACE` 更新名字和外观。

### 5. 消息释放路径的进一步确认

- 普通队列在 switch 处理后统一检查 `pszData`；非空时使用 `delete[]` 释放并置空，然后 `delete lpProcessMsg`。
- 因此普通队列正常消费路径有明确的字符串与消息体释放。
- 延迟队列前段可见消费结束时只 `delete lpProcessMsg`，未见同样的 `pszData` 释放逻辑。是否构成资源泄漏取决于延迟消息生产端是否可能携带 `pszData`；需检查 `AddDelayProcess()` 的调用参数与分配实现后再定论。
- 普通队列中 `RM_ITEMSHOW/RM_ITEMUPDATE/RM_USERNAME` 等分支会读取 `pszData`；统一清理保证了这些正常消费路径的释放，但仍需确认编码函数返回长度是否始终小于缓冲区容量，避免越界写入终止符。

### 6. Android 复刻启示

1. 角色移动广播应带实体 ID、坐标、方向、光照、动作类别和外观/状态数据；客户端应按消息更新实体状态机，而非仅播放固定动画。
2. 地图切换后需同步地图系列、昼夜档位、门状态和场景事件。
3. 登录入图应消费能力、子能力、穿戴槽、技能列表和环境状态消息，形成可用角色快照。
4. 地面物品与场景事件应作为独立世界对象处理，有显示、隐藏、更新生命周期。
5. 服务端的消息种类可以直接转化为 Android 客户端的事件分类清单，但每种消息的字段解释仍需与协议结构、客户端处理端交叉核对。

### 尚待核验

- `AddDelayProcess()` 是否接受非空 `pszData`；如果接受，延迟队列释放路径是否存在字符串泄漏。
- `RM_RUSH/RM_PUSH` 自身对象广播条件被注释的历史原因及客户端处理兼容性。
- `RM_FLYAXE/RM_LIGHTING` 将对象指针拆成低/高字并同时解引用取坐标，需核查指针宽度假设、目标生命周期和协议字段兼容性。
- `RM_ITEMSHOW/RM_ITEMUPDATE/RM_USERNAME` 的编码长度、缓冲区边界及字符串终止保证。
- 普通队列在计数快照与并发入队/出队下的行为，需结合队列锁实现检查。
- 本轮仅完成 `ObjectPlayer.cpp` 消息消费端分析；客户端协议接收、对象动画状态机、地图事件绘制仍需跨文件验证。

本轮新增实际读取范围 2651–3240 行；常规审计 JSON 未更新，常规阅读率和理解率不变。专项行区间只作本轮实际读取记录，不与历史覆盖值机械累加。


## 2026-12-11 续：ObjectEngine 角色基础循环、生命恢复与状态计时（源码行 1–900）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。本轮实际读取 1–900 行，重点分析 `CCharObject` 的基础状态、生命/魔法恢复、持续恢复效果、状态计时、死亡处理及位置搜索。

### 1. CCharObject 基础状态与目标关系

- 构造函数初始化角色坐标、名称、生命/魔法恢复计时、状态数组、持续恢复量、命中速度、隐身/石化/粘滞状态、主人指针和目标指针。
- `SelectTarget()` 直接保存目标对象裸指针，并记录当前 tick；本函数本身没有增加目标引用计数或验证目标生命周期。
- `GetCharStatus()` 将状态数组中有效的状态位映射到高位标志，再与扩展状态低20位合并。
- 析构函数遍历可见对象链表并逐个删除 `CVisibleObject`。该处只证明可见对象包装节点的清理，不足以推断世界对象本体也由此拥有和释放。

### 2. 方向与前后位置

- `GetFrontPosition()` 根据八方向枚举计算相邻格；边界判断使用地图宽高。
- `GetBack()` 返回八方向的反方向。
- `GetBackPosition()` 按当前方向计算后退一格。
- 这些函数处理的是地图格坐标，不是屏幕像素偏移；Android 摇杆应先转换为八方向/移动命令，再由地图格移动和碰撞逻辑决定最终位置。
- 静态检查发现 `GetFrontPosition()` 的 `DR_UPRIGHT` 分支边界条件检查了 `nX > 0`，但随后执行 `nX++`；`DR_DOWNLEFT` 分支检查 `nX < width-1` 后执行 `nX--`。这两处条件与实际增减方向不匹配，可能导致边界处前向坐标不符合预期；需结合方向枚举、地图调用方和 Delphi 原版对照，尚未动态复现。

### 3. 基础生命/魔法恢复

- `RestoreHealSpell()` 用 `GetTickCount()` 与上次 tick 的差值除以20累计恢复计数，注释标明按每秒50个计数单位。
- 基础 HP 恢复阈值为1500，触发时增加 `MaxHP/15 + 1`；MP 恢复阈值为800，触发时增加 `MaxMP/18 + 1`，并封顶于最大值。
- HP/MP 有变化时调用 `HealthSpellChanged()` 通知状态变化；达到死亡超时条件时会调用 `MakeGhost()`。
- 生命和魔法计时器在达到各自阈值后归零，而不是保留超额余数；这意味着长时间卡顿后的恢复不会简单按完整累计周期无限补算。

### 4. 持续恢复效果与疑似算术错误

- 持续恢复间隔由 `600 - min(400, Level*10)` 计算，角色等级越高，触发间隔越短，最低200毫秒。
- 每次触发分别处理 `m_IncHealth`、`m_IncSpell`、`m_IncHealing`，并按每次恢复额度逐步扣减剩余量；每次结算后重设每次额度。
- 在 `m_IncSpell >= m_btPerSpell` 的分支，代码执行的是 `nHP += m_btPerSpell`，而不是 `nMP += m_btPerSpell`。这与该分支处理的是 `m_IncSpell`、前一分支将小额法力恢复计入 `nMP` 的结构不一致，属于明确的静态可疑算术错误；仍需对照 Delphi 原版和调用方 `IncHealthSpell(nHP,nMP)` 确认预期行为，未做运行复现。
- 外层条件写作 `(!m_fIsDead && m_IncSpell > 0) || (m_IncHealth > 0) || (m_IncHealing > 0)`。按 C++ 运算符优先级，死亡状态只限制第一项，后两项仍可使持续恢复分支进入；这与“死亡后停止持续恢复”的直觉不同，是否为设计行为需核验。

### 5. 状态效果计时与属性重算

- `Run()` 遍历状态数组；对大于0且小于60000的状态，每经过1000毫秒扣减一个单位。
- 防御提升和魔法防御提升到期时设置重算标志，最后调用玩家对象的 `RecalcAbilitys()` 并排入 `RM_ABILITY`；魔法泡防御到期则清除对应布尔状态。
- 状态数组发生变化时重新计算角色状态位，并排入 `RM_CHARSTATUSCHANGED`。
- 因此状态计时、状态位同步和装备/属性重算是相关但不同的阶段；Android 客户端表现层应接收状态变化，而不应自行推导服务端的属性数值。

### 6. 死亡与位置搜索

- `Die()` 对不可死亡对象直接返回；否则清除三类持续恢复量、记录死亡 tick、向动物/玩家对象发送死亡消息并置死亡标志。
- `GetAvailablePosition()` 先检查目标格能否移动；不可移动时按 `g_SearchTable` 的搜索偏移逐格尝试，尝试次数为 `4*nRange*(nRange+1)`；失败后恢复原坐标。
- `GetNextPosition()` 根据方向和距离计算直线目标格，并使用地图宽高限制边界。
- 本段 `DropItemDown()` 创建地面物品包装对象，设置外观、名称和物品指针，调用地图 `AddNewObject()` 后排入 `RM_ITEMSHOW`。但当前片段未检查 `AddNewObject()` 的返回值，也未显示失败时释放包装对象；需核对地图添加函数的返回约定和所有权规则，不能直接判定泄漏。

### 7. Android 复刻启示

1. 角色逻辑时钟应独立于渲染帧率，基础恢复、持续恢复和状态倒计时使用可测试的 tick/时间调度。
2. 状态效果到期后应更新角色状态并触发属性重算，再将状态快照交给渲染层。
3. 地图位置搜索应使用原版八方向和地图碰撞语义；摇杆方向不能直接映射为像素平移。
4. 生命/魔法恢复、持续治疗和死亡/幽灵流程需要拆分为独立逻辑，不应在动画帧回调中结算。
5. 目标对象裸指针和地面物品包装对象的生命周期仍需与地图对象容器、线程模型交叉核验。

### 尚待核验

- `GetFrontPosition()` 两个对角方向的边界条件是否为当前分支缺陷，及 Delphi 原版是否相同。
- `m_IncSpell` 大额分支将恢复量累计到 `nHP` 是否为原版遗留错误。
- 持续恢复在死亡状态下仍可能进入的行为是否有上游约束。
- `GetTickCount()` 回绕处理，以及恢复 tick 在长暂停/线程调度延迟下的精度。
- `DropItemDown()` 中 `AddNewObject()` 失败时的对象所有权和释放责任。
- `SelectTarget()` 保存的裸指针在目标死亡、离图、删除和对象槽位复用时的保护机制。
- `GetAvailablePosition()` 的搜索表容量是否始终覆盖给定 `nRange`，以及地图边界由 `CanMove()` 还是调用方负责。

本轮实际读取 `ObjectEngine.cpp` 第1–900行。常规审计 JSON 未更新，因此常规阅读率和理解率保持原值；专项研究只记录本轮实际阅读区间，不据此虚增逐文件完成数量。


## 2026-12-11 续：ObjectEngine 消息队列维护、可见对象缓存与空间移动（源码行 901–1250）

源码基准仍为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，文件 `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. 八方向前方位置与目标方向

- `GetFrontPosition()` 的对角方向分支在本段可见：`DR_UPRIGHT` 先检查 X 是否大于 `nDistance - 1`，随后执行 X 增加；`DR_DOWNLEFT` 检查 X 是否小于地图宽度减距离，随后执行 X 减少。两组检查与坐标变化方向看起来不对称，且与常见边界保护直觉相反；应结合函数完整起始部分、地图坐标原点约定及 Delphi 对照确认，暂不定性为缺陷。
- `GetNextDirection()` 通过起点和目标点的 X/Y 符号差映射八方向；代码中两个额外的“差值大于2”分支，其内部区间判断在数学上很难成立（若绝对差已大于2，则不可能同时落入目标±1范围）。这可能是遗留条件或笔误，需要对照原版和调用方测试。
- `GetFrontObject()` 先调用 `GetFrontPosition()`，再从当前地图坐标取得对象，说明前方交互依赖地图格对象查询，而非屏幕像素距离。

### 2. 延迟队列与普通队列的去重更新

- `UpdateDelayProcessCheckParam1()` 遍历延迟队列，删除同时满足 `wIdent` 与 `lParam1` 相同的旧消息；删除前释放其 `pszData`，随后重新加入一条新延迟消息。
- `UpdateProcess()` 遍历普通队列，只按 `wIdent` 去重，释放旧消息的数据缓冲，再加入新消息。它的去重粒度比延迟队列更宽。
- 这意味着同一种消息标识可能在普通队列中只保留最新一条，而延迟队列允许不同 `lParam1` 的同类消息并存。Android 消息层若统一采用“按消息类型全量覆盖”或“全部追加”，都可能改变原版语义。

### 3. 消息数据所有权

- `AddProcess()` 对非幽灵对象才创建普通消息；若带 `pszData`，按 `memlen()` 计算长度并深拷贝到新缓冲区。
- `AddDelayProcess()` 创建延迟消息，投递时间为 `GetTickCount() + nDelay`，同样深拷贝 `pszData`；本函数没有与 `AddProcess()` 相同的幽灵状态过滤。
- 因为两个队列均拥有各自的数据副本，调用者传入的临时字符串可在函数返回后释放；消费端或队列删除端必须负责释放副本。
- 两个函数对 `new _TPROCESSMSG` 的空指针检查存在，但若消息对象分配失败，传入数据没有被接管；调用方是否负责释放需追踪，不能假设所有权总是转移。

### 4. 可见对象广播缓存

- `AddRefMsg()` 以角色当前坐标为中心，扫描 `_RANGE_X/_RANGE_Y` 范围内地图格，收集非幽灵的移动对象，只向人类对象加入普通消息。
- 缓存超过 `_CACHE_TICK` 或为空时重建；未过期时复用缓存，并再次检查对象幽灵状态和坐标距离（X/Y 各不超过11）。
- 缓存重建路径通过对象类型筛选 `OS_MOVINGOBJECT`，再筛选 `_OBJECT_HUMAN`；缓存复用路径也会再次筛选人类对象。
- 缓存持有的是裸 `CCharObject*`，对象销毁或槽位复用时是否会留下悬空指针，需要结合对象删除和缓存清理路径继续核验。

### 5. 一个需要优先核查的可疑赋值

缓存复用路径出现条件表达式 `(pCharObject->m_pMap = m_pMap)`，这是赋值而不是比较。它会把缓存对象的地图指针改写为当前对象的地图指针，并以赋值结果（通常为非空指针）作为条件。可能是原作者有意同步地图指针，也可能是误将 `==` 写成 `=`；其影响涉及跨地图对象、缓存陈旧和对象地图归属，必须检查历史 Delphi 对应代码及对象迁移流程后才能判断。

### 6. 空间移动流程（本段可见部分）

- `SpaceMove()` 先从旧地图移除移动对象；成功后删除并清空可见对象列表，再更新地图指针和坐标。
- 随后尝试将对象加入新地图；成功路径开始排入 `RM_CLEAROBJECTS` 与 `RM_CHANGEMAP`，说明地图迁移需要显式清理旧可见对象并通知客户端切换地图。
- 本段返回内容在成功分支中途结束，失败回滚、旧地图移除成功但新地图添加失败时的状态一致性仍需继续读取后续源码。

### 7. Android 复刻启示

1. 普通消息与延迟消息需要不同的去重键与投递时钟；不要合并成单一队列策略。
2. 消息携带的数据要明确采用深拷贝/不可变载荷，且为队列销毁、覆盖、取消和消费定义唯一释放责任。
3. 可见对象缓存必须处理对象销毁、离图和地图迁移，建议 Android 端使用稳定对象 ID/代数句柄，而不是裸引用语义。
4. 地图切换需要清理旧可见集合、更新地图归属、重新建立可见对象，再按原版顺序同步场景。
5. `GetNextDirection()` 的疑似无效条件与 `m_pMap` 赋值表达式应优先对照 Delphi 原版，不可未经验证直接“修复”或照搬。

### 尚待核验

- `GetNextDirection()` 两个绝对差条件是否为死代码，Delphi 原版是否一致。
- `AddRefMsg()` 缓存复用中的 `m_pMap` 赋值是否为有意行为。
- `m_xCacheObjectList` 在目标对象销毁/离图时的失效与清理机制。
- `SpaceMove()` 新地图添加失败时是否恢复旧地图、旧坐标和可见对象。
- `memlen()` 是否包含终止符，以及所有消息释放路径是否统一使用 `delete[]`。
- 本段仅为 ObjectEngine.cpp 901–1250 的专项阅读，不增加常规逐文件审计的完整文件数。


## 2026-12-11 续：ObjectEngine 可见对象/地面物品/事件差异同步（源码行 1251–1600）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. SpaceMove 完成后的通知顺序

- 在前一段 `SpaceMove()` 的新地图加入成功分支中，后续依次加入 `RM_CLEAROBJECTS`、`RM_CHANGEMAP`，再调用 `AddRefMsg(RM_SPACEMOVE_SHOW, ...)`。
- 这确认地图迁移不只是改坐标：客户端先清旧对象，再切换地图，最后向周边广播新位置/方向。Android 场景切换和实体同步应保留这一顺序语义。

### 2. 可见对象、地面物品、事件采用差异标记

- `UpdateVisibleObject/Item/Event()` 都先按对象指针查找既有条目；找到则标记 `nVisibleFlag=1`，找不到则创建新条目并标记为2。
- `SearchViewRange()` 每次先把三类列表中的标记清零，再扫描视野范围内的地图格；扫描命中会将既有条目标记为1，新发现对象标记为2。
- 扫描结束后，标记0代表离开视野，标记2代表新进入视野，标记1代表仍然可见。这是一个以差异同步减少网络消息的三态集合算法。

### 3. 角色可见性过滤和新对象初始同步

- 移动对象只有在非 Inspector、非幽灵、非隐身时才进入可见对象列表。
- 对玩家观察者（`m_wObjectType & _OBJECT_HUMAN`），新进入视野的其他角色会收到初始状态消息：死亡对象发送 `RM_DEATH`，否则发送 `RM_TURN` 并携带方向、坐标和名称。
- 对象离开视野时，如果目标不是隐身状态，则加入 `RM_DISAPPEAR`，随后删除本地可见包装对象。
- 因而 Android 的“新实体出现”不能只创建一个静态精灵；至少要初始化方向、位置、名称和死亡状态，并按对象类型选择正确的初始表现。

### 4. 地面物品的过期与显隐

- 扫描发现地面物品后，如果 `GetTickCount()-dwAddTime` 超过一小时，代码直接删除对象包装并从地图格对象列表移除；否则更新可见物品集合。
- 新物品进入视野时发送 `RM_ITEMSHOW`，携带外观、物品指针、格坐标和名称；离开视野时发送 `RM_ITEMHIDE`，再释放可见包装对象。
- 物品的显示/隐藏和对象列表中的真实地面物品生命周期是两个不同层次，客户端不能把离开视野误当作物品被拾取或销毁。

### 5. 事件对象的显隐同步

- 只有 `m_fVisible` 为真的事件对象会进入可见事件集合。
- 新进入视野时发送 `RM_SHOWEVENT`，携带事件类型、指针、事件坐标及参数；离开视野时发送 `RM_HIDEEVENT` 并删除本地可见包装。
- 角色、地面物品和事件虽共用视野扫描，但各自使用不同消息协议和可见包装类型，Android 实现应保持分类。

### 6. 生命周期与安全风险（待交叉核验）

- 可见对象/物品/事件包装都保存原始对象指针；当底层对象先于下一次 `SearchViewRange()` 被销毁时，差异清理阶段仍可能解引用旧指针（例如读取隐身标记、物品坐标或事件坐标）。当前片段不足以证明实际存在悬空指针，需追踪地图对象删除顺序和每次销毁时的列表清理。
- 地面物品过期分支直接 `delete pOSObject` 并从格列表移除，但此处未显示释放 `pOSObject->pObject` 指向的 `CMapItem`；需要确认包装对象和物品数据的所有权分离方式。
- `new CVisibleObject/CVisibleMapItem/CVisibleEvent` 后未检查分配失败；需结合工程异常/分配策略判断影响。

### 7. Android 复刻启示

1. 视野系统可实现为每帧/每次位置变化时的集合差分：旧集合、新集合、持续集合分别触发离开/进入/保持逻辑。
2. 对象、地面物品、事件必须分类同步；离开视野只是隐藏，不等于销毁。
3. 新玩家实体需要初始化位置、方向、名称、死亡状态，随后再进入动画更新循环。
4. 服务端 tick 过期规则与客户端可见性规则分离，客户端不应自行按屏幕可见时间删除地面物品。
5. Android 端宜使用稳定 ID 与显式生命周期状态，避免裸指针式引用在异步差分扫描中失效。

### 尚待核验

- 地图对象删除、角色销毁、物品过期时是否同步清理各观察者的可见列表。
- `CVisibleMapItem` 保存的 `CMapItem*` 与地图格对象包装的所有权关系。
- `RM_ITEMHIDE/RM_SHOWEVENT/RM_HIDEEVENT` 对应客户端消息处理如何清理或重建资源。
- `m_nViewRange` 的动态变化、地图边缘裁剪和扫描开销。
- `SearchViewRange()` 由哪些主循环/移动分支触发，以及是否存在并发访问。
- 本段为 ObjectEngine.cpp 1251–1600 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 八方向步行/跑步、移动广播与伤害结算（源码行 1601–1950）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. 八方向单步坐标

- `WalkNextPos()` 将八方向映射为相邻格坐标：上下只改 Y，左右只改 X，对角同时改 X/Y。
- 函数未提供默认方向分支；调用者应确保方向枚举有效，否则输出坐标可能未初始化。
- Android 摇杆输入应先量化为八方向，再以格坐标目标驱动移动，不应直接把摇杆向量作为屏幕像素速度。

### 2. WalkTo / WalkXY 的单格移动语义

- `WalkTo()` 先用 `WalkNextPos()` 计算相邻格，再调用 `WalkXY()`；成功后处理固定隐身/透明状态。
- `WalkXY()` 先检查目标格门事件；若门事件状态为 `_DOOR_OPEN`，排入 `RM_DOOROPEN`。
- 随后检查 `CanMove()`，再调用地图 `MoveToMovingObject(oldX,oldY,newX,newY,this)`。只有地图对象迁移成功才广播 `RM_WALK` 并更新角色坐标/方向。
- 成功步行会将 `m_dwHealthTick` 减20，体现移动会影响恢复节奏。
- 关键顺序是先完成地图格占位迁移，再更新角色坐标并广播移动消息；客户端表现应服从权威移动结果。

### 3. RunTo 的两格/三格路径

- 普通跑步循环两格；`m_tFeatureEx.btHorse` 非零时循环三格。
- 每一格都按八方向累加目标坐标，并逐格调用 `CanMove()`；任一格不可通行则整个跑步请求失败。
- 检查通过后只调用一次 `RunXY()`，由地图对象迁移函数将对象从起点直接迁移到最终目标格，再广播单条 `RM_RUN`。
- `RunXY()` 成功后更新坐标和方向，并调整恢复计时：HP tick 减150、MP tick 减10（不低于0），`m_btPerHealth` 和 `m_btPerSpell` 各减1。
- 与步行不同，当前 `RunTo()` 片段没有逐格调用 `CheckDoorEvent()`；跑步穿越门事件的行为需结合地图移动函数和其他调用路径确认。
- 这说明跑步不是简单地连续播放两/三次走路动画，而是一个有路径预检、单次位置迁移和独立广播语义的动作。

### 4. 对 Android 摇杆和连续移动的直接启示

1. 输入层产生方向意图；移动控制器按 Walk/Run 规则请求目标格，不能自行宣布角色已到达。
2. 跑步需要逐格检查路径可通行性，且普通/骑乘步数不同；骑乘状态要由可信角色状态提供。
3. 服务端/模拟逻辑确认迁移成功后，才更新逻辑坐标并播放对应动作；动画插值只负责视觉平滑，不改变格坐标权威。
4. 连续摇杆应有输入采样、方向量化、移动节拍和请求节流，松开摇杆立即停止继续发起移动请求。
5. Walk 与 Run 对恢复计时的影响不同，逻辑时钟应与渲染帧率解耦。

### 5. 生命/魔法数值修改

- `IncHealthSpell()` 对非负 HP/MP 增量分别加值并封顶，然后统一调用 `HealthSpellChanged()`。
- `DamageSpell()` 正值扣 MP、负值恢复 MP，并限制在0到MaxMP之间。
- `DamageHealth()` 正值扣 HP、负值恢复 HP，并限制在0到MaxHP之间；此函数片段本身没有调用 `HealthSpellChanged()`，需检查调用方是否负责同步。
- `GetMagStruckDamage()` 在 MAC 上下限之间随机取防御值，先减去防御并截断到0；若魔法泡防御有效，再按等级折算伤害并消耗泡防御状态。

### 6. 装备耐久与受击

- `StruckDamage()` 受击时先计算耐久损耗量；护甲中毒状态会提高耐久损耗和伤害。
- 衣服耐久每次受击都会处理；八个使用装备槽则各自有随机概率损耗耐久。
- 装备耐久归零时清空对应装备槽，排入耐久变化和外观变化消息，并标记需要重算能力。
- 若装备失效导致属性变化，则调用玩家对象的 `RecalcAbilitys()`，最后才执行 `DamageHealth()`。
- 因此受击并非只有 HP 变化，还可能触发装备耐久、外观、属性重算和多条客户端消息。

### 7. 尚待核验

- `WalkXY()` 的门事件检查是否会改变地图门状态，以及客户端收到 `RM_DOOROPEN` 后的动画/碰撞同步。
- `RunTo()` 不检查门事件是否是有意规则，或门检查藏在 `CanMove()/MoveToMovingObject()` 中。
- `MoveToMovingObject()` 是否允许跨越中间格并如何处理其他移动对象占位。
- `DamageHealth()` 不调用 `HealthSpellChanged()` 是否由外层伤害流程统一同步。
- 受击随机耐久、泡防御和属性重算的顺序是否与 Delphi 原版一致。
- 本段为 ObjectEngine.cpp 1601–1950 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 普通攻击、受击、推挤与冲锋（源码行 1951–2350）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. 物理防御与攻击力随机区间

- `GetHitStruckDamage()` 在目标 AC 的低字节与高字节之间随机取防御值，攻击伤害减防后截断到0；魔法泡防御有效时再按泡防御等级折算伤害并消耗泡防御。
- `GetAttackPower()` 将基础 DC 低字节作为下限，以 DC 高低字节差作为随机增量；源码中幸运/厄运逻辑被注释，不能把注释里的旧 Delphi 规则当作当前执行规则。
- 这意味着复刻伤害时必须区分攻击方随机 DC、目标随机 AC、额外技能加成和泡防御，不能把面板 DC/AC 直接相减作为最终伤害。

### 2. 武器耐久与攻击结算

- `DoDamageWeapon()` 按攻击造成的耐久损耗值扣除武器耐久；耐久归零时清空武器槽、重算玩家能力并排入耐久变化消息。
- `_Attack()` 先按攻击模式处理烈火/攻杀等技能加成；隔位斩和半月弯刀分别触发范围攻击函数。
- 对单一目标先检查合法目标和命中闪避条件，再计算目标防御；攻击者武器耐久可能在目标受击前扣除。
- 伤害大于0时调用目标 `StruckDamage()`，并排入延迟550毫秒的 `RM_STRUCK`；非玩家目标另排普通受击消息。
- 因此攻击动画、伤害结算和受击表现是分离的消息阶段，客户端不应仅凭攻击动作帧直接扣目标 HP。

### 3. HitXY 的攻击节流与技能状态

- `HitXY()` 通过最近攻击时间和连续超时计数限制攻击频率；只有角色当前坐标与请求坐标一致时才继续处理。
- 半月弯刀技能会先检查 MP 并扣除魔法值；MP不足时退回普通攻击标识。
- 之后更新朝向、寻找前方对象并尝试攻击；成功攻击会调整 HP/MP 恢复计时和恢复增量。
- 玩家对象按最终攻击标识广播对应的 `RM_HIT/RM_WIDEHIT/RM_LONGHIT/RM_FIREHIT/RM_POWERHIT`。
- 攻杀技能还通过攻击计数周期性激活强化攻击状态，并向客户端发送 `+PWR`。
- 需要注意：技能MP扣除与是否命中目标并非同一条件；不能假设未命中就自动返还MP。

### 4. 推挤与冲锋位移

- `DoPushed()` 先更新朝向，再计算前方一格；地图对象迁移成功后广播 `RM_PUSH` 并更新坐标。
- `DoMotaebo()`（源码注释名含“탐기파연”段落）最多循环五次：前方有角色时先推开该角色，再尝试自身前进；前方无角色时直接连续前进。每次成功迁移都广播 `RM_RUSH`。
- 推挤/冲锋同样以地图的 `MoveToMovingObject()` 成功为坐标变更前提；客户端应把服务端/模拟逻辑的位移消息作为权威，而不是本地强行穿过阻挡对象。
- 需继续核验被推目标与施法者的消息顺序、推挤失败时的部分位移，以及地图格占位是否可能短暂冲突。

### 5. Android 复刻启示与待核验

1. 战斗模型需拆分攻击请求、合法目标/命中判定、伤害计算、耐久变化、目标受击消息和客户端动作表现。
2. 摇杆移动之外，推挤与冲锋也必须走统一地图占位迁移接口，不能直接改坐标。
3. `RM_STRUCK` 的550毫秒延迟是服务器消息节奏，不等同于固定的客户端受击动画长度。
4. 尚需追踪 `SwordLongAttack()`、`SwordWideAttack()` 的目标范围和伤害分配，以及 `RM_PUSH/RM_RUSH` 客户端接收端的插值/动画处理。
5. 本段为 ObjectEngine.cpp 1951–2350 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 推挤、范围魔法、状态防御与地图事件（源码行 2351–2750）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. CharPushed 与范围击退

- `CharPushed(nDir,nPushCount)` 按请求次数逐格计算前方位置；先检查 `CanMove(...,FALSE)`，再调用 `MoveToMovingObject()`。成功后更新坐标、排入 `RM_PUSH` 并累计实际推动格数。
- 若一格无法通行或迁移失败，循环并未在失败分支显式 break；后续循环仍可能重复尝试同一格。这与注释中的 Delphi 旧实现（失败即 break）存在可见差异，属于需要重点对照验证的潜在行为偏差。
- 完成后方向设为 `GetBack(nDir)`。Android端不能假定请求推几格就一定移动几格，应使用函数返回的实际格数。
- `MagPushArround()` 遍历可见对象，只考虑周围一格内、存活且非自身的对象；要求施法者等级更高、通过随机成功判定且目标合法，随后按技能等级决定推动格数。

### 2. 直线穿透魔法

- `MagPassThroughMagic()` 最多扫描12个位置，逐格沿起点至目标方向前进。
- 每格读取地图对象，检查合法目标和抗魔随机判定；命中后排入延迟600毫秒的 `RM_MAGSTRUCK`。
- 对不死系强化攻击会将伤害乘以1.5并四舍五入。
- 该函数按路径格逐个检查目标，不是只对终点对象结算；同一条直线上的多个合法目标可能分别收到伤害消息。

### 3. 魔法泡防御

- `MagBubbleDefenceUp()` 仅在对应状态计时为0时启用，记录持续秒数和tick起点，更新角色状态，并保存防御等级。
- `DamageBubbleDefence()` 每次受击消耗3秒状态时长；剩余不足3时保留1秒，具体到期处理仍需结合状态计时主循环核验。
- 防御状态既影响伤害计算，也影响状态标志广播；客户端需要同步状态变化而不应自行推算伤害减免。

### 4. 地面火焰与神圣结界事件

- `MagMakeFireCross()` 尝试在中心及上下左右四个格子创建火焰事件；每格已有事件则跳过，持续参数按 `nHTime*100` 转换。
- `MagMakeHolyCurtain()` 先检查目标格可用性，再收集格内对象；对符合等级、类型、未被控制等条件的怪物施加圣言/控制状态，并建立关联事件记录。
- 地面法术效果由全局事件列表管理，不是简单的角色动画特效；Android复刻需要区分地图事件对象、作用范围、持续时间和角色状态。

### 5. 尚待核验

- `CharPushed()` 与 Delphi 注释版本在失败后是否继续尝试的差异，是否为有意修改或缺陷。
- `MagPushArround()` 遍历可见列表时，击退是否会改变该列表或导致节点/对象生命周期问题。
- 直线穿透魔法在地图边缘、阻挡格、同格多对象时的完整规则。
- `DamageBubbleDefence()` 与状态tick之间的精确到期边界。
- `MagMakeHolyCurtain()` 后续事件创建、销毁及被控制怪物释放流程；本次读取区间末尾尚处于函数中段。
- 本段为 ObjectEngine.cpp 2351–2750 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 范围剑技、群体法术与防御区域（源码行 2751–3150）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. 圣结界事件完成与生命周期

- `MagMakeHolyCurtain()` 在成功控制目标后创建8个周边结界事件，记录在 `CHolySeizeInfo::Event[0..7]`，并把控制信息加入全局 `g_xHolySeizeList`。
- 控制目标列表与事件列表由独立对象持有，后续必须追踪事件到期、目标释放和列表清理，避免把控制状态简单等同于一个定时动画。

### 2. 剑技目标选择

- `SwordLongAttack()` 只检查朝向前方第2格的单一目标；目标必须合法，且目标不是玩家人类对象（`DirectAttack()` 明确拒绝 `_OBJECT_HUMAN`）。
- `SwordWideAttack()` 按当前方向偏转的三个相邻方向逐格检查，但找到第一个符合条件的目标后立即返回；不是无条件同时攻击三名目标。
- `DirectAttack()` 使用目标速度点与攻击者命中点进行随机命中判定，命中后直接调用受击结算并排入550毫秒延迟 `RM_STRUCK`。
- 两个剑技函数在调用 `DirectAttack()` 后都会 `SelectTarget()`；即使随机命中未成功，也可能已经选择目标。

### 3. 群体雷电、爆炸与治疗

- `MagElecBlizzard()` 搜索施法者周围半径2格对象，仅对动物类目标处理；按生命属性决定使用完整威力或十分之一威力，排普通 `RM_MAGSTRUCK` 消息。
- `MagBigExplosion()` 按指定中心和范围收集对象，对合法目标选择目标并排入普通魔法受击消息。
- `MagBigHealing()` 搜索指定坐标周围1格，仅治疗合法友方且HP未满者，排入800毫秒延迟 `RM_MAGHEALING`。
- 群体技能是按地图对象集合逐个筛选和排队，不是一个范围伤害包；客户端显示与实际结算仍应由消息驱动。

### 4. 防御状态与区域增益

- `MagDefenceUp()` 仅当新持续时间大于当前剩余时间时延长状态；新状态则直接设置持续时间，并重置tick基准。
- 对玩家会调用 `RecalcAbilitys()`，随后排入 `RM_ABILITY`。
- 值得核验：该函数声明返回BOOL，但当前函数末尾固定 `return FALSE`，即使状态已设置、能力已重算；调用方若依赖返回值，可能出现语义不一致。
- `MagMakeDefenceArea()` 遍历以中心点和半径构成的方形区域，逐格读取移动对象，只对非幽灵且属于友方的角色施加防御状态。

### 5. Android 复刻启示与待核验

1. 剑技的目标几何范围、目标过滤和随机命中必须分层实现，不能把动画覆盖区域等同于伤害范围。
2. 群体雷电、爆炸、治疗均需按对象逐一结算并保持各自消息时序。
3. 防御区域是方形扫描范围（坐标区间），不是圆形半径；需保留地图边界格检查。
4. 核验 `MagDefenceUp()` 的固定 FALSE 是否为历史遗留/调用约定，并追踪所有调用方。
5. 继续读取 `MagMakePrivateTransparent()` 后续，梳理隐身的目标范围、状态广播与到期恢复。
6. 本段为 ObjectEngine.cpp 2751–3150 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 隐身、群体隐身、不死系即死与网络封包（源码行 3151–3550）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。

### 1. 个人隐身状态收尾

- `MagMakePrivateTransparent()` 在前段扫描周围对象并处理其目标指针关系后，将自身 `STATE_TRANSPARENT` 设为持续时间。
- 随后重算角色状态 `GetCharStatus()`，广播 `RM_CHARSTATUSCHANGED`，并设置 `m_fHumHideMode` 与 `m_fFixedHideMode`。
- 当前片段没有在这里看到直接的 `RM_ABILITY`；隐身视觉/状态更新主要走角色状态消息，状态到期清理仍需追踪。

### 2. 群体隐身

- `MagMakeGroupTransparent(x,y,nHTime)` 查询指定坐标周围1格对象。
- 仅对合法友方且当前未隐身者排入800毫秒延迟 `RM_TRANSPARENT`，并返回是否至少找到一个可处理目标。
- 注意这是延迟消息，不应在 Android 端收到施法输入时就立即把范围内所有人物强制切换状态；应按服务端消息时序表现。

### 3. 亡灵系技能

- `MagTurnUndead()` 先确认目标生命属性为不死系，再调用目标 `Struck(this)` 并选择目标。
- 目标等级需满足施法者等级与随机等级门槛，且目标等级低于50；随后再按技能等级与等级差进行概率判定。
- 成功时设置最后攻击者并直接把目标HP设为0。注释中的逃跑逻辑已被注释，不能作为当前执行行为。

### 4. Socket 封包

- `SendSocket()` 构造网关消息头，区分带默认消息头的消息、默认消息加字符串负载，以及纯字符串负载；最终将发送缓冲压入网关发送队列。
- 发现一个需核验的资源释放问题：函数一开始分配 `_TSENDBUFF`，但带默认消息头且字符串包长达到上限时直接返回，当前路径未释放刚分配的缓冲对象，疑似泄漏。
- 该函数体现了客户端/服务端复刻时不可忽略的封包长度、消息头、字符串编码和网关队列边界；不能只复刻消息ID。

### 5. 待核验

1. `STATE_TRANSPARENT` 到期时如何清理 `m_fHumHideMode/m_fFixedHideMode`，以及向周围观察者发送什么消息。
2. 群体隐身的延迟消息执行路径及目标在延迟期间离开地图/死亡时的安全性。
3. `MagTurnUndead()` 直接设置HP为0后，死亡流程是否由后续tick统一触发，是否有特殊掉落/归属处理。
4. `SendSocket()` 长包返回路径是否由其他封装层承担缓冲释放；在核对调用约定前不直接判定为确定泄漏。
5. 本段为 ObjectEngine.cpp 3151–3550 专项阅读，不增加常规逐文件审计完成数。


## 2026-12-11 续：ObjectEngine 消息生产、可见对象同步与移动（源码行 901–1800）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。本轮实际读取 901–1800 行，覆盖坐标方向计算、消息队列生产/合并、周围对象广播、可见列表更新、移动和恢复值调整。

### 1. 路径方向与距离

- `GetNextPosition()` 按八方向和距离计算目标格，并在地图宽高范围内限制坐标；若结果仍等于当前坐标则返回 FALSE。
- `GetNextDirection()` 根据起点与目标点的相对位置选取八方向；代码中对横纵轴距离的特殊判断较绕，需要用坐标样例和原版客户端/服务端约定进一步验证。
- `GetFrontObject()` 使用前向格坐标查询地图对象。

### 2. 延迟队列更新与载荷所有权：重要补充

- `UpdateDelayProcessCheckParam1()` 遍历当前延迟队列快照，删除满足 `wIdent` 和 `lParam1` 相同的旧消息；删除前明确释放旧消息的 `pszData`，随后释放消息体，再重新加入新延迟消息。
- `AddDelayProcess()` 与 `AddProcess()` 一样，若传入非空 `pszData`，会用 `memlen()` 计算长度、分配新字符数组并复制内容；所以延迟队列在结构上确实允许携带字符串，不是“延迟消息必定没有 pszData”。
- 先前读到的延迟队列正常到期消费路径在 switch 后只释放消息体，没有看到统一释放 `pszData`。结合本轮确认的生产端确实会复制字符串，存在潜在载荷泄漏路径；但尚未证明实际哪些 `RM_*` 延迟消息调用时传入非空字符串，也未检查所有分支是否另行释放。当前结论应为“生产端允许字符串，正常消费端释放不对称，需查调用点确认可达性”，而不是无条件断言每条延迟消息泄漏。
- `UpdateProcess()` 对同一 `wIdent` 的普通队列消息进行合并替换，替换旧消息前同样释放旧 `pszData`；之后再调用 `AddProcess()` 插入最新消息。
- `AddProcess()/AddDelayProcess()` 都没有检查 `PushQ()` 返回值；若队列入队失败，刚分配的消息和载荷可能缺少回收路径，需核对队列容量与失败约定。

### 3. AddRefMsg 周围广播与缓存

- `AddRefMsg()` 以角色当前位置为中心，按约12格范围寻找地图对象；约500毫秒更新一次缓存，缓存为空时也会重新扫描。
- 首次扫描遍历地图格的对象列表，只对非幽灵移动对象中的玩家对象调用其 `AddProcess()`，将当前事件排入观察者的普通队列。
- 缓存复用时再检查对象是否仍在同一地图、与广播者横纵坐标差不超过11格、且不是幽灵，然后向玩家对象投递消息。
- `m_fInspector` 为真时直接停止广播。
- 这说明原版服务端事件传播并非客户端直接共享世界对象；它通过附近玩家各自的消息队列投递事件。Android 本地模拟时也应将“世界状态变更”和“观察者收到事件”分开。

### 4. SpaceMove 与可见对象列表

- `SpaceMove()` 先从旧地图移除移动对象；清空当前角色的可见对象包装列表；更新地图指针和坐标；成功加入新地图后，向自身队列加入 `RM_CLEAROBJECTS`、`RM_CHANGEMAP`，再向周围广播 `RM_SPACEMOVE_SHOW`。
- `UpdateVisibleObject/Item/Event()` 以对象指针识别既有可见项；已有项将标志置为1，新项创建包装节点并置为2。
- `SearchViewRange()` 每次重建可见状态前，先把角色、地面物品和事件的可见标志清零，再扫描当前视野格子；扫描完成后根据标志区分新出现、持续可见和消失对象。
- 玩家视野内的新角色：死亡对象投递 `RM_DEATH`；存活对象投递 `RM_TURN` 并附带名称。
- 新地面物品投递 `RM_ITEMSHOW`；离开视野的物品投递 `RM_ITEMHIDE`。
- 新事件投递 `RM_SHOWEVENT`；消失事件投递 `RM_HIDEEVENT`。
- 视野内地面物品若存在超过一小时，会从地图对象列表移除并删除对应对象包装。
- 该机制是原版“视野差量同步”的关键：客户端应维护可见实体集合，并根据出现/持续/消失事件创建、更新和回收显示对象，而不是每帧全量重建整个场景。

### 5. 行走、跑步和恢复节奏

- `WalkNextPos()` 把八方向转换为相邻地图格坐标。
- `WalkTo()` 调用 `WalkXY()`，成功后按固定隐身状态更新透明状态计数。
- `WalkXY()` 先检查门事件，门可开启时广播 `RM_DOOROPEN`；随后检查地图可移动性和 `MoveToMovingObject()`。成功后广播 `RM_WALK`，更新坐标与方向，并把 HP 恢复计时减少20。
- `RunTo()` 普通角色按两格计算跑步目标，带马外观时按三格；每一格都检查 `CanMove()`，任意一格阻塞则失败，最后由 `RunXY()` 尝试一次地图移动。
- `RunXY()` 成功后广播 `RM_RUN`、更新坐标方向，并调整 HP/MP 恢复计时及每次持续恢复额度。
- 因此跑步不是简单地连续发送两次步行：服务端先验证整段路径，再执行一次目标位置移动并广播跑步事件。Android 复刻应保留“输入方向—路径验证—移动结果—动画事件”的边界。

### 6. 对前一轮恢复逻辑分析的交叉确认

- `IncHealthSpell(nHP,nMP)` 分别将非负 HP/MP 增量加到对应当前值，并分别限制最大值，最后统一调用 `HealthSpellChanged()`。
- 这进一步支持前一轮发现的 `RestoreHealSpell()` 中 `m_IncSpell` 大额分支写入 `nHP` 是高度可疑的变量误用：函数参数明确区分 HP 与 MP。但仍需对照 Delphi 原版确定是否为移植时错误。
- `WalkXY()` 与 `RunXY()` 对恢复计时的不同调整，也说明移动行为会影响角色自然恢复节奏，不应把移动与生命恢复逻辑完全割裂。

### 7. Android 复刻启示

1. 实现独立的观察者消息队列；地图事件发生后向视野内玩家投递，而不是直接修改所有客户端对象。
2. 建立可见实体差量系统：新出现、持续存在、消失分别处理角色、地面物品和场景事件。
3. 地图切换时先清理旧视野，再切换地图与坐标，随后加载新视野对象。
4. 步行与跑步采用不同移动规则；跑步应先验证整段路径是否可行，再提交移动结果。
5. 将延迟队列载荷的创建、替换、到期消费和销毁纳入统一所有权约定，尤其防止字符串载荷漏释放。
6. 将移动对恢复节奏的影响放在逻辑模拟层处理，不由动画帧率决定。

### 尚待核验

- 延迟消息调用点中哪些会传入非空 `pszData`，以确认潜在载荷泄漏是否可达。
- 队列 `PushQ()` 失败的返回语义及调用端资源回收。
- `AddRefMsg()` 缓存列表中的对象在删除/离图时是否有失效指针保护。
- `SearchViewRange()` 扫描过程中删除超过一小时地面物品时，地图对象列表节点和底层对象的所有权边界。
- `SpaceMove()` 在旧地图移除成功、新地图加入失败时的回滚/恢复行为。
- 跑步两格/三格路径的碰撞检查与 `MoveToMovingObject()` 的原子性。
- `GetNextDirection()` 的特殊坐标阈值判断是否符合原版方向选取规则。

本轮实际读取 `ObjectEngine.cpp` 第901–1800行。常规审计 JSON 未更新，因此常规阅读率和理解率不变；专项研究区间仅记录本轮实际阅读，不机械累加历史覆盖行数。


## 2026-12-11 续：ObjectEngine 伤害结算、攻击与范围技能（源码行 1801–3000）

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；文件 `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，blob SHA `528852b610026b1a718c7427f510c9d2015885a8`。本轮实际读取 1801–3000 行。

### 1. HP/MP 变化与伤害计算

- `DamageSpell()` 处理魔法值扣减；`DamageHealth()` 处理HP伤害或治疗并封顶/归零。
- `GetMagStruckDamage()` 和 `GetHitStruckDamage()` 分别按 MAC/AC 的低高字节区间随机抽取防御值，再扣减攻击伤害；若魔法泡防御有效，还会按技能等级缩减伤害并消耗防御持续时间。
- `StruckDamage()` 在实际HP扣减前处理装备耐久：衣服每次受击扣耐久，其他穿戴装备按概率扣耐久；装备损坏后清空装备槽、发耐久/外观消息，并可能重算能力。
- `DoDamageWeapon()` 在攻击方武器耐久下降到零时重算能力、清空武器槽并发送耐久变化。
- `GetAttackPower()` 当前执行实现是基础攻击加随机区间；幸运值影响的旧逻辑被注释，不能当成现行算法。

### 2. 普通攻击与延迟受击消息

- `_Attack()` 先计算攻击力，再按强力、烈火等模式应用额外加成；远程剑气/半月攻击在主体近战命中判定之外另行分派。
- 若有目标，先通过 `IsProperTarget()` 和目标速度点进行命中判断；随后按目标 AC 结算伤害、扣武器耐久、扣目标HP。
- 玩家攻击目标后，向目标延迟队列投递 `RM_STRUCK`，延迟550毫秒；怪物目标还会收到普通队列的即时 `RM_STRUCK`。
- `HitXY()` 对攻击频率做600毫秒窗口检查，验证命令坐标等于玩家当前位置，设置朝向后获取前方对象并调用 `_Attack()`；玩家角色再向观察者广播相应攻击动作。
- 这里再次看到延迟消息调用传入的 `pszData=NULL`，因此这一代表性攻击路径不会触发前述字符串载荷泄漏疑点；仍需遍历其他调用点才能完成可达性判断。

### 3. 受击推开和范围技能

- `DoPushed()`、`CharPushed()` 使用地图移动函数改变目标格坐标，并广播 `RM_PUSH`；`CharPushed()` 可按推开次数逐格移动。
- `MagPushArround()` 遍历可见角色，仅处理周围一格内、未死亡且等级较低的合法目标，按等级差与技能等级计算推开概率和距离。
- `MagPassThroughMagic()` 沿施法方向逐格搜索，最多检查12格；合法目标通过魔法回避判定后收到600毫秒延迟 `RM_MAGSTRUCK`。
- `MagBigExplosion()` 在指定范围查询对象，对合法目标投递普通 `RM_MAGSTRUCK`。
- `MagBigHealing()` 在指定范围查询友方目标；目标HP未满时投递800毫秒延迟 `RM_MAGHEALING`。
- `MagElecBlizzard()` 查询周围范围内怪物，按生命属性差异投递不同伤害值的普通消息。
- `SwordLongAttack()` 与 `SwordWideAttack()` 通过方向/目标格选择远处或侧向目标，调用 `DirectAttack()`；当前 `DirectAttack()` 明确拒绝玩家目标，只对合法怪物目标进行命中和伤害结算。

### 4. 延迟消息字符串风险的阶段性收敛

- 已确认延迟消息生产函数支持非空字符串，但本轮抽查的 `_Attack()`、`MagPassThroughMagic()`、`MagBigHealing()` 等代表性延迟调用均传入 `NULL`。
- 因此不能把“生产端支持字符串 + 消费端未见释放”直接升级为已确认泄漏。需要逐一枚举所有 `AddDelayProcess()` 调用点，查找非空字符串参数；如果所有调用均为NULL，当前正常到期路径的字符串泄漏疑点就没有可达的生产来源（仍需核对其他封装/直接构造消息路径）。

### 5. Android 复刻启示

1. 将攻击输入、命中判定、伤害结算、装备耐久、受击表现和观察者广播拆开。
2. 不同技能使用各自的目标搜索范围、友敌筛选、回避判定、延迟时序和伤害消息，不能统一成一个“范围伤害”函数。
3. 服务端攻击表现与HP数值变化存在消息时序差异；客户端应按事件顺序播放攻击、受击、血条变化，而不是在触摸输入时立即伪造结算。
4. 装备耐久损坏会影响能力与外观，应由逻辑状态变化驱动装备栏和角色外观更新。
5. 推开、穿透和范围技能均使用地图格/对象集合语义，不能按屏幕像素距离实现。

### 尚待核验

- `DamageSpell()` 在魔法值不足、刚好为零和负值输入下的完整边界行为。
- `DamageHealth()` 负伤害治疗路径是否所有调用方都保证非负范围。
- `StruckDamage()` 装备指针在清空装备槽后继续读取 `lptDress/lptUseItem` 的字段是否安全；当前代码在置空槽后仍可能读取指针字段计算耐久档位，需确认底层物品记录不会同步释放。
- `_Attack()` 中 `pObject->m_btSpeedPoint` 是否保证非零，避免取模零。
- `DirectAttack()` 与玩家/怪物攻击分支的设计差异及 Delphi 原版对照。
- 所有 `AddDelayProcess()` 调用点的字符串参数完整清单。
- 多目标范围技能中对象列表节点移除和对象本体所有权的边界。

本轮实际读取 `ObjectEngine.cpp` 第1801–3000行。常规审计 JSON 未更新，因此常规阅读率/理解率不变；专项进展仅登记实际分析区间。


## 2026-12-11 续：WIL/WIX 索引装载与纹理上传边界复核

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮实际重新读取并交叉核对：
- `LegendOfMir2_Client/WindHorn/WHWilImage.cpp`，源 blob SHA `3046ecefd9a88bfe16c1d796d71161838e0e82b8`，251行；
- `WHWilImage.h`，源 blob SHA `21f7adcf30a1df09478dd7896f3fb0b50e74bd4a`，119行；
- `WHWilTexture.cpp`，源 blob SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，695行。

### 1. WIL/WIX索引装载的可确认问题

- `Load()`与`NewLoad()`均用`if (hWixFile)`判断`CreateFile`结果；Win32失败值是`INVALID_HANDLE_VALUE`，不是NULL。失败句柄因此可能被当作有效句柄继续执行`ReadFile`。
- 两个装载函数均未校验WIX头部和索引表`ReadFile`实际读取字节数；按头部的`nIndexCount`直接分配`new INT[nIndexCount]`，没有对负数、异常大计数或文件剩余长度作边界校验。
- `SetIndex(INT)`先把当前索引设为传入值，再直接访问`pnPosition[nIndex]`，没有索引范围、偏移范围或WIL文件长度检查。
- `NewSetIndex(DWORD)`的if条件先访问`pnPosition[dwIndex]`，后判断`dwIndex < nIndexCount`；检查顺序导致越界索引仍会先发生越界读取。由于参数是DWORD，`dwIndex >= 0`恒为真，不能提供有效保护。
- `NewSetIndex()`在验证前就更新`m_nCurrImageIdx`；失败时返回FALSE，但没有清除旧的`m_lpstNewCurrWilImageInfo`与`m_pbCurrImage`，调用者若忽略返回值可能继续使用旧帧指针并误以为索引已切换。
- `NewLoad()`成功路径关闭了WIL句柄，但未关闭此前打开的WIX句柄；与旧版`Load()`成功路径对照，后者关闭两个句柄。故NewLoad成功加载一次会遗留WIX文件句柄。
- `NewLoad()`调用`NewSetIndex(0)`后不检查返回值，仍直接返回TRUE；空索引表或第0项偏移无效时，装载函数可能报告成功但当前图像索引未有效建立。
- 两种装载函数都没有验证WIL文件的实际读取长度；内存映射路径没有把映射文件长度保存为后续索引校验边界。

### 2. 文件头和元数据结构对资源解析的约束

- 头文件使用`#pragma pack(1)`定义旧版WIL帧头`WILIMAGEINFO`：宽、高、锚点PX/PY和`dwImageLength`；新版`NEWWILIMAGEINFO`额外包含阴影标记与阴影偏移，再含`dwImageLength`。
- WIX索引表只保存帧数据偏移；帧宽高、锚点和帧长度在WIL帧元数据中。索引有效性至少需要同时验证索引表条目、WIL偏移、对应元数据头长度以及`dwImageLength`是否落在文件剩余区间内。
- 当前`CWHWilImageData`接口把当前图像数据暴露为裸指针，未把帧长度作为受约束视图传递给后续RLE解码器。因此上游读取到的`dwImageLength`并未自然形成下游解码边界；仍需沿调用链确认是否有其他层保存并使用该长度。

### 3. 纹理上传路径的额外风险

- `WILTextureContainer::Restore()`创建纹理Surface后调用`CopyDataToSurface()`或`CopyDataToSurfaceToSurface()`，但忽略这两个函数的HRESULT，之后仍设置颜色键并返回`S_OK`。数据解码/上传失败可能被包装成恢复成功。
- `CopyDataToSurface()`调用`Lock()`后只检查`ddsd.lpSurface`，没有检查Lock的HRESULT；若surface为空直接返回，未见对应Unlock。
- `CopyDataToSurfaceToSurface()`对临时Surface的Lock只循环等待`DDERR_WASSTILLDRAWING`，没有对其他失败码作显式处理，也未检查最终`lpSurface`是否有效；之后直接解析RLE并写入。
- 纹理上传的RLE扫描依赖每行长度和`0xC0/0xC1`控制段，循环读取`m_pwData`，但该函数接口没有源缓冲区容量参数，也没有在每次控制字/像素run读取前验证剩余长度。
- `CopyDataToSurfaceToSurface()`按目标Surface的`lPitch >> 1`计算行跨度，这是必要的pitch处理；临时缓冲按Surface描述的行距写入，而不能简单假设Surface每行紧密排列。

### 4. Android资源加载器的直接设计要求

1. 解析WIX时先校验文件头、索引数量和索引表字节数，再允许索引访问；任何索引访问都必须先验证`0 <= index < count`。
2. 每个帧视图应同时携带数据起始位置和`dwImageLength`，RLE解码器只能在该长度范围内读取；行头、控制字和run像素数均需做剩余长度检查。
3. 索引切换应采用先验证、后提交：成功时原子替换当前帧视图，失败时清空或保留旧视图但明确返回状态，不能先改索引再留下旧指针。
4. 文件句柄、映射视图、索引数组应有单一明确的所有权与失败回滚路径；NewLoad成功路径必须关闭WIX句柄。
5. 纹理/Surface上传失败必须向上返回，不能在数据复制失败后仍报告资源恢复成功；Android侧应把资源解析错误与GPU上传错误分层报告。

### 尚待核验

- `SAFE_DELETE`宏对`new[]`索引数组是否使用`delete[]`；需查宏定义后才能判断数组释放是否存在分配/释放形式不匹配。
- 所有`SetIndex/NewSetIndex`调用方是否先检查索引范围，是否会在失败后继续访问当前帧指针。
- `dwImageLength`是否被其他包装层读取并传递给WHDX解码器；目前确认的是本类接口未提供长度约束，不能据此断言所有上层调用都完全没有长度信息。
- `WILTextureContainer::Restore()`的调用方是否会检查其返回值，以及忽略CopyData HRESULT是否已在其他层补偿。
- RLE解码器在每个控制段的源指针推进量、行宽累计量与帧长度之间的完整不变量。

本轮为跨文件边界核验，不改变常规审计JSON中的已读/已理解计数；也不把此前WHDXGraphic全文件覆盖重复计为新阅读文件。


## 2026-12-11 续：WHDXGraphic 多路径RLE解码语义交叉分析

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`，blob SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，6295行。本轮再次读取完整文件并抽取多个RLE处理区段交叉比较，重点范围：1791–1830、2063–2166、3250–3344、4078–4168、5165–5225、5469–5529。

### 1. RLE不是单一解码入口，而是多个绘制路径内联解释

- 多个绘制函数各自扫描`pwSrc`，先逐行读取行长度，再在行内解释控制字；不是先统一解码为RGBA位图后再绘制。
- `0xC0`分支读取一个run长度并推进输出横向位置，但不从源流复制像素，表现为空白/透明run。
- `0xC1`分支读取run长度，再从源流复制对应数量的WORD像素，属于字面像素run。
- 在带颜色替换/着色的绘制路径中，`0xC2`与`0xC3`也读取长度和像素数据，但分别选取两个替换颜色，对源像素颜色通道做比例调制后写入目标Surface；不能简单视为与C1完全相同的普通像素复制。
- 阴影路径`DrawWithShadowABlend()`将C1/C2/C3统一视为占据宽度的run，再根据阴影类型和透明混合参数绘制阴影；这说明相同控制码在不同绘制操作中可能共用run结构，但像素载荷解释随操作变化。
- 部分路径支持C2/C3，另一些只支持C1；Android解析器应区分“流结构解码”和“绘制效果解释”，不要将某个函数中的控制码集合误认为全部格式定义。

### 2. 行布局与裁剪语义

- 每行先读`pwSrc[nWidthStart]`作为行内压缩数据长度，随后推进到行数据起点；行结束再额外推进一个WORD并将下一行起点设为行尾之后的位置。故源流包含逐行长度信息，不能仅按宽高顺序连续解码。
- `nCurrWidth`按run长度累计每行输出宽度；透明run和有像素run都会推进横向坐标，行结束时重置为0。
- 裁剪路径会先跳过垂直方向不需要的行，再按run与裁剪矩形的交集决定跳过、部分复制或完整复制像素；裁剪改变的是源指针推进量和目标写入区间，不改变原图的run横向坐标语义。
- Surface目标写入使用`lPitch >> 1`作为WORD行跨度；写入目标时必须遵循实际pitch，不能假设目标缓冲区宽度等于pitch。

### 3. 安全性与兼容性边界

- 本文件中的多个内联扫描循环只依据行长度决定行内结束位置，但读取控制字、run长度和像素载荷时没有显式的源缓冲区剩余长度参数；若上游传入损坏或截断帧，存在越界读取风险。此为静态边界风险，尚未通过构造坏帧动态复现。
- 部分裁剪分支会按裁剪交集只复制部分像素，并相应跳过剩余run；移植时需逐一验证左边界、右边界、run恰好落在边界、透明run跨边界等情况，不能仅照搬完整帧解码。
- `DrawWithImageForCompClipRgnToMem()`文档注释明确其目的为将压缩源图像按指定区域解压后复制到内存；这是可供Android侧抽象“裁剪解码输出”的重要语义，但仍要检查函数完整实现及输入尺寸约束。
- 本轮未在`WHDXGraphic.cpp`命中`dwImageLength`、`SetIndex`或`NewSetIndex`标识，说明该文件主要接收已准备好的`pwSrc`指针并负责渲染级RLE解释；帧索引/帧长度的衔接需要继续追踪其调用方，不能据此断言整个客户端从未传递帧长度。

### 4. Android复刻建议

1. 将帧元数据解析与绘制操作分离：解析层输出有界的逐行run视图，绘制层分别实现普通贴图、双颜色调制、阴影、灰度/颜色化和裁剪。
2. 逐行run模型至少保留透明run、普通像素run、C2/C3调制run三类信息；绘制效果可以按用途消费，但不应丢失控制码差异。
3. 每行必须验证行长度不越过帧剩余字节，控制码后必须验证run长度字段存在，像素run必须验证像素载荷足够，且累计输出宽度不能超过帧宽。
4. 用同一份解码结果对照旧客户端各绘制入口，建立普通绘制、颜色替换、阴影、裁剪和灰度处理的像素级测试样例。
5. 先实现CPU端安全解码与黄金样本截图一致，再接入Android Canvas/纹理路径，避免把DirectDraw Surface行为和资源格式解析耦合在一起。

### 尚待核验

- 逐一定位传入`pwSrc`的上游函数，确认其指针起点对应WIL帧头之后的哪一段，以及`dwImageLength`是否在调用链中保留。
- 对照`WILIMAGEINFO/NEWWILIMAGEINFO`确定行长度单位（WORD数还是字节数）及每行尾部额外WORD的确切格式含义。
- 全面列出所有RLE绘制函数及各自支持的控制码，尤其C2/C3在不同绘制模式中的颜色算法差异。
- 用真实十周年客户端帧样本验证C0/C1/C2/C3控制码语义与行长度不变量；当前仍是源码静态推导。
- 验证裁剪函数在零长度run、恰好边界、异常run长度和宽高不匹配时的行为。

本轮属于WHDXGraphic已有文件的专项深入分析，不改变常规逐文件审计计数；也不把本次重复读取全文件计作新阅读文件。


## ObjectPlayer.cpp 专项补读：851–1250行（2026-12-11）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，文件 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，本次补读范围851–1250。该范围此前未列入已完成的专项分段；本次只记录实际返回并检查的代码，不改变常规逐文件审计计数。

### 1. 装备属性重算与角色工作属性

- 重算开始时清零 `m_AddAbility`，将基础 `m_Ability` 复制到 `m_WAbility`，并将工作属性中的背包重量、手持重量、穿戴重量清零。
- 遍历装备槽 `U_DRESS` 至 `U_RINGR`；每件装备通过 `g_pStdItemSpecial[nStdIndex].ApplyItemParameters(&m_AddAbility)` 累加附加能力。
- 右手与武器槽重量计入 `HandWeight`，其他装备计入 `WearWeight`；武器槽另外从标准物品的 `dwRSource` 读取 `WeaponStrong`。
- 背包重量由 `m_pUserInfo->CalcBagWeight()` 单独计算。
- 隐身状态重算会比较旧/新 `m_fHumHideMode`；状态切换时更新 `m_nCharStatus` 并广播 `RM_CHARSTATUSCHANGED`。固定隐身模式与透明状态计数共同影响隐身标记。
- 右手物品耐久大于0时将光照设为8，否则（无右手物品或耐久耗尽）设为2；光照变化时广播 `RM_CHANGELIGHT`。
- 装备附加属性合并到工作属性：HP/MP上限、AC/MAC/DC/MC/SC的低高字节分别相加；防御提升和魔法防御提升状态再叠加等级相关的高字节加成。
- 最后通过 `UpdateProcess(..., RM_CHARSTATUSCHANGED, ...)` 合并/更新角色状态消息。
- Android复刻应保留“职业基础属性 → 装备附加属性 → 临时状态修正 → 工作属性”的计算顺序，并分别维护手持重量、穿戴重量和背包重量。

### 2. 技能快捷键与技能列表编码

- `ServerGetMagicKeyChange()`遍历玩家技能记录，按技能ID匹配后只更新对应记录的 `btUseKey`，未发现该函数在此处直接发送更新消息。
- `SendMyMagics()`使用4096字节缓冲区，调用 `EncodeMyMagic(buffer, sizeof(buffer), nPos)`，在 `nPos` 处写NUL，再发送 `SM_SENDMYMAGIC`；消息参数包含编码返回的 `nCnt`。
- 编码函数实现未在本次源码范围内，因此尚不能确认其对容量不足、返回长度与 `nPos` 的契约。

### 3. 背包序列化

- `SendBagItems()`分别遍历普通物品列表 `m_lpTItemRcd` 和生成物品列表 `m_lpTGenItemRcd`。
- 普通物品从 `g_pStdItemSpecial` 读取标准属性与升级属性，再复制制造索引、当前/最大耐久，并按前缀名是否为空决定复制或清空标准物品名前缀。
- 生成物品从 `g_pStdItemEtc` 读取标准属性，复制制造索引和耐久；两类物品都使用 `fnEncode6BitBufA` 编码为6-bit文本，并在每条记录后追加斜杠分隔符。
- 最终发送 `SM_BAGITEMS`，数量参数为普通物品数与生成物品数之和。
- 编码调用传入剩余缓冲区容量 `sizeof(szEncodeMsg)-nPos`，这是容量保护的一个正面迹象；但调用方未检查编码返回值是否表示失败/截断，也未在追加斜杠和末尾NUL前显式检查剩余容量。由于编码函数实现尚未取得，当前只能列为待核验的边界风险，不能断言已发生溢出。
- Android实现应保持普通物品与生成物品来源表的区别，并为每条记录和最终分隔符/NUL（若采用文本协议）统一做容量或动态缓冲区管理。

### 4. 职业等级基础属性公式

- `RecalcLevelAbilitys()`按 `m_THumanRcd.btJob` 分职业计算基础HP/MP、负重上限和攻击/防御属性；代码分支为道士(job 2)、法师(job 1)、战士(job 0)。
- 道士：HP约按 `14 + ROUND((Level/6 + 2.5)*Level)`，MP按 `13 + ROUND((Level/8)*2.2*Level)`；DC/SC随等级每7级增长，MAC随每6级增长。
- 法师：HP按 `14 + ROUND((Level/15 + 1.8)*Level)`，MP按 `13 + ROUND((Level/5 + 2)*2.2*Level)`；DC/MC按每7级增长。
- 战士：HP按 `14 + ROUND((Level/4 + 4)*Level)`，MP按 `11 + int(Level*2)`；DC和AC按等级分段计算。
- 三个职业分别计算最大背包、穿戴和手持重量；函数末尾只把当前HP/MP的上限裁到MaxHP/MaxMP，没有在本函数内把负值归零。
- 这些公式属于当前C++实现证据；是否与目标十周年客户端/Delphi版本完全一致仍需对照，不能把职业名称的翻译差异当作规则差异。

### 5. 玩家初始化顺序

- `Initialize()`先检查 `m_pUserInfo`，恢复攻击计时、坐标、方向、地图指针和角色名。
- 找到地图后，先排入 `RM_LOGON`，再调用地图 `AddNewObject(..., OS_MOVINGOBJECT, this)`，之后排入 `RM_TURN`。
- 随后读取等级和经验、计算MaxExp，依次执行职业基础属性重算和装备属性重算。
- 再设置昼夜亮度，并排入 `RM_ABILITY`、`RM_SUBABILITY`、`RM_DAYCHANGING`、`RM_SENDUSEITEMS`、`RM_SENDMYMAGIC`等初始化消息，最后发送攻击模式提示文本。
- 需要注意：本段可见代码没有检查 `AddNewObject()` 的返回值；地图加入失败后的恢复/回滚需查该函数契约和调用路径。消息队列的排入顺序也不等于客户端最终收包/处理顺序，仍需检查队列消费与网络发送层。

### 6. Android复刻启示与待核验

1. 角色属性模型至少区分职业基础值、装备附加值、状态修正值和最终工作值；装备变化应触发统一重算。
2. 背包物品需保留普通物品与生成物品两种数据源、制造索引、耐久、升级属性和前缀名。
3. 入图初始化需要按地图/角色/属性/装备/技能等阶段组织事件，避免仅靠单个“进入游戏”回调一次性拼接状态。
4. 继续取得 `EncodeMyMagic`、`fnEncode6BitBufA` 的实现，确认长度返回值、截断策略、NUL与斜杠分隔符容量要求。
5. 核验 `AddNewObject` 失败语义，以及 `RM_LOGON` 在玩家已加入地图前排队是否有依赖假设。
6. 对照Delphi原版与十周年资源客户端核验三职业成长公式、属性字节高低位含义和等级边界。

本次属于ObjectPlayer.cpp大文件专项补读；不改变495项常规审计文件统计，也不将本次补读误计为新增常规阅读文件。


## ObjectEngine.cpp 延迟消息字符串载荷调用点核验（2026-12-11）

源码基准：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮分段复核 `ObjectEngine.cpp` 全文件（1–900、901–1800、1801–3000、3001–3344），并复查 `CCharObject::AddDelayProcess()` 的实现及 `CPlayerObject::Operate()` 的延迟队列消费代码。

### 1. 本文件内的实际延迟消息生产调用

逐段检索并核对调用上下文后，在 `ObjectEngine.cpp` 中找到6处实际业务调用，参数中的 `pszData` 全部为 `NULL`：

- `RM_STRUCK`：受击延迟550ms；
- `RM_DOOPENHEALTH`：开启生命状态延迟3000ms；
- `RM_MAGSTRUCK`：穿透类魔法受击延迟600ms；
- `RM_STRUCK`：普通攻击对目标延迟受击550ms；
- `RM_MAGHEALING`：范围治疗延迟800ms；
- `RM_TRANSPARENT`：隐身状态延迟800ms。

本文件内没有发现业务生产调用向延迟队列传入非空字符串。

### 2. 生产函数与消费函数的所有权关系

- `CCharObject::AddDelayProcess()`在 `pszData` 非空时，按 `memlen(pszData)` 分配新数组并复制；为空则将消息的 `pszData` 置为NULL。随后将消息指针推入 `m_DelayProcessQ`。
- `CPlayerObject::Operate()`延迟队列到期消费switch结束后执行 `delete lpProcessMsg`，在该消费路径没有看到与普通消息路径相同的 `delete[] lpProcessMsg->pszData`。
- 因此，若未来或其他调用方传入非空字符串，正常到期消费路径存在载荷未释放的风险；但对本轮核验的 `ObjectEngine.cpp` 六个业务生产点而言，均传NULL，不会由这些调用点触发该字符串载荷泄漏。
- `UpdateDelayProcessCheckParam1()`会把接收的 `pszData` 转发给 `AddDelayProcess()`，所以它是可传递字符串的封装路径；其调用者及其他源文件中的 `AddDelayProcess()` 调用仍需全仓库核验。

### 3. 结论范围与Android复刻启示

- 将此前“延迟队列字符串泄漏”表述收敛为：**消费端释放不对称已确认；ObjectEngine.cpp内六个业务生产调用均为NULL，因此本文件调用点当前没有可达的非空字符串来源；跨文件调用者尚未排除。** 这不是已复现的运行时泄漏。
- Android实现应让延迟消息载荷拥有明确的类型和所有权；若消息不需要字符串，应采用无载荷消息类型；若需要载荷，应在到期、取消、队列清空和对象销毁的所有路径统一释放。
- 仍需核验其他源文件中的继承方法调用、`UpdateDelayProcessCheckParam1()`调用者，以及队列Push失败后的消息/载荷回收。

本轮为ObjectEngine既有专项分析的调用点核验，不增加常规逐文件阅读统计，也不把重复分段读取计作新增文件。


## 2026-12-11 续：延迟消息生产者跨文件抽查（GameSvr核心文件）

源码基准仍为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮通过仓库递归Git tree确认GameSvr目录包含49个C/C++头源文件，并从中读取/检索了核心业务源文件的调用点；本轮实际抽查的文件包括ObjectPlayer、ObjectEngine（此前已读）、ObjectMonster、ObjectPlayerAdmin、ObjectPlayerAdminSaid、ObjectPlayerClone、ObjectPlayerSaid、ObjectEvent、ProcessEvents、ProcessLogin、ProcessMerchants、ProcessMonster、ProcessNPC、ProcessUserHuman、ProcessUserMsg、UserInfo、Handler_CommonDB、Handler_Item、Handler_Magic、Handler_Map、Global、GameSvr等。代码搜索接口对符号查询没有返回命中，因此本轮改为逐文件读取文本检索，不能把未检索的整个仓库说成已完成全量调用点审计。

### 新增跨文件命中

- `ObjectMonster.cpp:1674`：`RM_ZEN_BEE` 延迟500ms，载荷参数为 `NULL`。
- `ObjectMonster.cpp:1792`：`RM_STRUCK` 延迟时间按攻击者与目标坐标差计算（表达式为600加距离相关项），载荷参数为 `NULL`。该调用位于双斧对象攻击目标的伤害路径。
- `ObjectMonster.cpp:2434`：`RM_STRUCK` 延迟300ms，载荷参数为 `NULL`，位于怪物/角色攻击伤害路径。
- `Handler_Magic.cpp:34`：`UpdateDelayProcessCheckParam1(... RM_MAGIC_LVEXP ..., NULL, 800)`，用于延迟技能经验消息，载荷参数为 `NULL`。这确认该封装路径的一个真实调用点也没有传入字符串。

### 当前收敛结论

- 本轮新读取的ObjectMonster三处AddDelayProcess调用均传入NULL；Handler_Magic的一处UpdateDelayProcessCheckParam1调用同样传入NULL。
- 与前轮ObjectEngine.cpp的六处业务调用合并，已核对的代表性调用点均未发现非空字符串参数。
- 消费端对非空`pszData`缺少统一释放仍是所有权不对称；但目前没有证据证明已核对的这些业务调用能触发字符串泄漏。
- 本轮只抽查了GameSvr核心文件集合，不代表49个文件全部完成调用点检索，也不代表整个仓库调用点审计完毕。仍需继续检查剩余GameSvr文件、其他服务端目录及宏/包装调用路径。

本轮新增的是跨文件调用点证据，不改变常规审计JSON文件阅读/理解计数；ObjectMonster.cpp和Handler_Magic.cpp的局部读取不等于对这两个文件完成常规逐文件理解审计。


## 2026-12-11 续：GameSvr延迟消息调用点审计扩展

源码版本固定为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。在上一轮已检查的核心文件基础上，本轮继续读取以下GameSvr文件并逐行检索 `AddDelayProcess(` 与 `UpdateDelayProcessCheckParam1(`：

- `ObjectPlayerAdmin.cpp`、`ObjectPlayerAdminSaid.cpp`、`ObjectPlayerClone.cpp`、`ObjectPlayerSaid.cpp`、`ObjectEvent.cpp`、`ProcessUserMsg.cpp`；
- `ThreadFuncForComm.cpp`、`SockMsg_DBSrv.cpp`、`SockMsg_GateComm.cpp`、`SockMsg_LogSvr.cpp`、`MainWndProc.cpp`、`ConfigDlgFunc.cpp`；
- `DataHandler.h`、`FrontEngine.h`、`ItemHandler.h`、`MagicHandler.h`、`ObjectEngine.h`、`ObjectPlayer.h`。

### 本轮结果

- 上述新增读取的业务源文件和头文件中，除 `ObjectEngine.h` 的两个函数声明外，没有发现新的直接调用点。
- `ObjectEngine.h:285`声明 `UpdateDelayProcessCheckParam1(..., char *pszData, int nDelay)`；`ObjectEngine.h:288`声明 `AddDelayProcess(..., char *pszData, int nDelay)`。这再次确认接口允许字符串载荷，但声明本身不代表实际调用传入非空字符串。
- 结合此前核验的 `ObjectEngine.cpp`、`ObjectMonster.cpp`、`Handler_Magic.cpp`，当前已查明的业务生产调用仍均传入 `NULL`。
- 本轮新增文件检索没有发现其他字符串生产点；但GameSvr目录49个C/C++文件尚未全部逐个读取完，且其他目录、宏展开、函数指针/别名调用仍未排除。故不能将当前结果称为整个服务端的全量调用点证明。

### 当前技术结论

延迟队列消费端的载荷释放不对称仍然是已确认的静态代码事实；目前检索到的实际业务生产调用均使用NULL，所以“存在可触发的非空字符串泄漏”仍未被证明。后续应优先补完GameSvr剩余文件，再扩大到服务端其他目录，并检查PushQ失败、队列清空和析构路径中的对象所有权。

本轮为跨文件静态检索，不改变常规逐文件审计JSON中的文件阅读与理解统计；局部读取不计作对应文件完整理解。


## 2026-12-11 续：核实CWHQueue实际生效实现及消息队列所有权

源码固定版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮沿 `ObjectEngine.cpp` 的消息队列调用继续追到服务端基础容器，读取：

- `LegendOfMir2_Server/Def/Queue.h`（SHA `bfaeba74c3e6903312b8b3730527319302050da3`）
- `LegendOfMir2_Server/Def/_OrzEx/queue.h`（SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`）
- `LegendOfMir2_Server/Def/_OrzEx/list.h`（SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`）
- `LegendOfMir2_Server/Def/_OrzEx/syncobj.h`（SHA `e251277431d16eb46cd2b564358b3f28acaae03a`）
- `LegendOfMir2_Server/Def/_OrzEx/syncobj.cpp`（SHA `d791a9f56470788003789c3561a78299b091ade2`）
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`，重点复读995–1145行）

### 1. 更正队列实现识别

- 当前生效的 `CWHQueue` 在 `Queue.h` 中继承 `CQueue<BYTE>` 与 `CIntLock`。
- `PushQ()` 对 `Enqueue()` 加锁，`PopQ()` 对 `Dequeue()` 加锁。
- `CQueue<T>` 实际继承 `CList<T>`，使用双向链表节点；并非头文件下方注释掉的旧版百万槽环形队列。
- `CWHQueue::~CWHQueue()`调用 `ClearAll()`，默认参数为 `bClearData=true, bDeleteArray=false`。
- 因而此前若将注释区的环形队列实现当作当前生效实现，是不准确的；本节以活动的链表实现为准。

### 2. 消息载荷的确定性释放缺口

- `CListNode<T>::Clear(false)`对节点数据执行普通 `delete m_pData`；队列元素类型为 `BYTE`，实际传入的是强制转换后的 `_TPROCESSMSG*`。
- 清空链表时会释放消息对象的存储，但没有访问并释放消息对象内部的 `pszData`。因此若队列析构/清空时仍有带字符串的消息，字符串缓冲区会遗失。
- 该清理路径不是完全不释放消息体，而是没有执行消息类型级析构/载荷清理。把 `_TPROCESSMSG*` 转成 `BYTE*` 再以 `delete BYTE*` 删除非BYTE对象，按C++对象删除规则属于不匹配的删除类型风险（对象不是BYTE数组或BYTE对象）；实际ABI下内存释放行为可能看似可用，但不能作为定义良好的C++所有权实现。
- `ClearAll(false)`会只释放链表节点、不释放消息对象；当前 `CWHQueue` 析构调用的是默认 `ClearAll()`，即清数据路径。

### 3. 入队失败导致消息与载荷泄漏

- `CList<T>::Insert()`先分配链表节点；节点分配失败返回false，且不会接管或释放传入的`pData`。
- `CWHQueue::PushQ()`返回`Enqueue()`的bool结果。
- 但 `CCharObject::AddProcess()` 与 `AddDelayProcess()` 都先分配 `_TPROCESSMSG`，可选分配并复制 `pszData`，随后调用 `PushQ()`，没有检查返回值。
- 因此当链表节点分配失败时，消息对象及其可选字符串缓冲区没有回收路径。这是由调用/容器契约直接推出的失败路径泄漏；触发需要节点分配失败，尚未动态注入故障复现。
- `UpdateDelayProcessCheckParam1()`和`UpdateProcess()`在遍历时将未匹配消息重新PushQ，也未检查PushQ失败；失败时同样可能丢失仍被本地指针持有的消息及其载荷。

### 4. GetCount并未获得队列锁保护

- `PushQ()/PopQ()`内部加锁，但 `CWHQueue`没有重写`GetCount()`。
- `GetCount()`继承自`CList<T>`，直接读取普通整数`m_nCount`，没有加锁。
- `UpdateDelayProcessCheckParam1()`、`UpdateProcess()`等调用者先在锁外读取`GetCount()`，再循环执行独立的Pop/Push操作。
- 如果同一队列确实由多个线程并发访问，锁外读取与锁内修改`m_nCount`构成数据竞争风险；是否每个具体队列实例均存在跨线程并发，需要结合对象线程归属继续确认。不能仅凭接口可并发就认定每个调用点都发生竞争。

### 5. Android复刻约束与后续验证

1. 队列必须存放拥有明确析构语义的消息对象，而不是将结构体裸指针擦除成`BYTE*`。
2. 入队返回失败时，生产者必须回收消息及载荷；重新入队失败也必须有明确的回退/销毁策略。
3. 清空/析构应逐条执行消息析构，释放字符串、缓冲区和其他拥有型字段。
4. 队列长度查询必须在同一同步保护下完成，或使用具备明确内存序的原子计数。
5. 为验证失败路径，应对链表节点分配注入失败，并检查消息对象、字符串载荷和队列节点是否全部回收。

本轮把此前“队列清空/析构可能只用delete释放BYTE指针”的疑点进一步落实为活动容器路径的所有权问题，并发现PushQ失败未处理这一独立风险。以上均为固定源码版本的静态分析，未进行动态故障注入。


## 2026-12-11 续：玩家消息队列跨线程访问证据闭环（线程启动点仍待定位）

源码固定版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮继续核对队列计数数据竞争的调用上下文，读取：

- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp`（SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`）
- `LegendOfMir2_Server/GameSvr/ProcessMonster.cpp`（SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`）
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`（SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`）
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）

### 1. 玩家队列消费循环

- `ProcessUserHuman()`是`UINT WINAPI`线程入口形式的循环函数；在未终止时遍历`g_xUserInfoList`，对处于`USERMODE_PLAYGAME`的用户调用`pUserInfo->Operate()`。
- `CUserInfo::Operate()`先可能调用玩家对象的`SearchViewRange()`并投递昼夜消息，随后直接调用`m_pxPlayerObject->Operate()`。
- `CPlayerObject::Operate()`分别读取`m_DelayProcessQ.GetCount()`和`m_ProcessQ.GetCount()`，然后循环Pop并消费两条队列。
- 因此玩家对象的延迟队列和普通队列消费者位于ProcessUserHuman处理路径中。

### 2. 怪物AI生产消息的独立处理循环

- `ProcessMonster()`同样是`UINT WINAPI`循环函数，遍历怪物生成器及怪物对象。
- 对非Ghost怪物，在运行tick到期时执行`SearchViewRange()`，随后调用怪物对象的`Operate()`。
- `ObjectMonster.cpp`此前已核验多个怪物攻击路径会向目标角色调用`AddDelayProcess(RM_STRUCK...)`；怪物对象也继承`CCharObject`，可通过基类消息投递接口向玩家对象队列生产消息。
- `CCharObject::AddRefMsg()`在视野广播路径中对玩家对象调用`AddProcess()`；怪物AI执行视野搜索与攻击时可能进入该消息广播链路。
- 两个函数均具有独立线程入口形态和各自循环，但本轮尚未定位到它们被`_beginthreadex/CreateThread`启动的确切代码位置。因此“由不同线程实际同时运行”的最终启动证据仍待补齐；当前已建立清晰的消费者路径和跨对象生产路径。

### 3. 对GetCount无锁读取结论的精确分级

- 已确认：`CWHQueue::PushQ/PopQ`在`CIntLock`内执行；继承的`CList::GetCount()`不加锁，直接读取`m_nCount`。
- 已确认：玩家Operate在消费队列前读取`GetCount()`；怪物AI路径存在向玩家消息队列投递的调用点。
- 高可信风险：若ProcessMonster与ProcessUserHuman线程确实并行运行，则同一玩家队列的`m_nCount`存在无锁读/锁内写数据竞争；`GetCount()`后再执行多次Pop/Push的快照循环还可能与并发生产者交错，导致本轮处理数量不是稳定快照。
- 尚待最终闭环：定位`ProcessUserHuman`和`ProcessMonster`的实际线程创建位置、线程句柄与停止/等待顺序；核对服务停止时是否先终止线程再销毁队列及玩家对象。
- 因此本轮不将数据竞争描述为已动态复现，也不把“函数是线程入口”单独等同于已证明它们必然同时运行。

### 4. Android复刻启示

- 玩家逻辑队列应明确采用单线程Actor/消息循环模型，其他系统只向线程安全邮箱投递；队列长度、批量Drain和关闭操作必须在同一同步语义内。
- 不要将`GetCount()`与随后的多次Pop视为原子快照；可提供一次性Drain批次，或在锁内移动队列节点到本地批次。
- 停机流程先阻止新生产者，再停止并Join工作线程，最后销毁队列与角色对象，避免退出期间悬空投递。

本轮增加了玩家消费循环与怪物AI生产路径之间的静态证据关联；线程启动点尚未定位，故并发结论仍保留条件限定。

## 2026-12-11 续：GameSvr启动/停止流程与初始化线程生命周期风险

源码固定版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮复核MainWndProc.cpp（SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042，1–70、60–125、120–220、220–281）、ProcessUserHuman.cpp（SHA 9fc896a8d16b56caf85c913d4971c69667b1e46a）和ProcessMonster.cpp（SHA e2e77e5e43c071bff4c65f2e05b91d63836fff37）。

### 1. 已找到的启动线程不是玩家/怪物循环线程

- OnCommand(IDM_STARTSERVICE)先清除g_fTerminated，调用InitDataInDatabase()，随后以_beginthreadex(..., InitializingServer, pMapInfo, ...)启动初始化线程。
- hThreadForMsg和线程ID均是OnCommand()局部变量；线程句柄没有保存到全局服务状态，也没有在此处关闭或等待。
- InitializingServer()负责加载地图、删除传入的地图信息数组、初始化管理命令列表，并发起数据库/网关连接；它不是ProcessUserHuman或ProcessMonster的启动点。
- 本轮仍未找到ProcessUserHuman、ProcessMonster实际启动代码。不能把初始化线程误认成玩家/怪物逻辑线程，也不能把入口函数形式当成已证明的线程启动事实。

### 2. 启动/停止之间存在初始化竞态风险

- IDM_STARTSERVICE在_beginthreadex启动初始化线程后立即调用SwitchMenuItem(TRUE)，将停止服务菜单/工具栏设为可用。
- IDM_STOPSERVICE只设置g_fTerminated=TRUE，随后立即调用UnInitializingServer()释放全局数据，再调用UnInitAdminCommandList()；没有等待初始化线程结束的代码。
- InitializingServer()执行地图加载循环时没有检查g_fTerminated；其后还继续初始化管理命令和连接服务。
- 因此若初始化尚未结束就触发停止，停止路径可能与初始化线程并发：全局怪物/魔法/物品/商人/移动地图事件等数组可能在初始化线程或其后续路径仍使用时被释放。线程句柄未保存/等待使得当前停止函数没有显式同步屏障。
- 这是源码可达的生命周期竞态风险；是否必然触发取决于用户操作时机、加载耗时及后续函数对全局数据的访问，尚未动态复现。

### 3. 菜单状态不是初始化完成状态

- SwitchMenuItem(TRUE)发生在初始化线程刚启动之后，而非InitializingServer()完成之后。
- 因此“停止服务”菜单可用仅说明启动命令已发起，不能证明地图、管理命令及服务连接初始化完成。
- SwitchMenuItem(FALSE)在停止请求后立即调用，也不等于后台线程已经退出或全局对象已安全释放。

### 4. 与消息队列线程并发问题的关系

- 已确认玩家队列消费者路径为ProcessUserHuman → CUserInfo::Operate → CPlayerObject::Operate；怪物AI入口为ProcessMonster，怪物路径可向玩家队列投递消息。
- 本轮定位到的_beginthreadex仅启动InitializingServer，尚未找到两个逻辑循环的创建点。可能存在其他启动机制或入口位于尚未定位的调用单元；在找到之前，队列GetCount()数据竞争仍按条件性高可信风险记录。
- 下一步需要核查项目工程文件、计时器/窗口消息调度、初始化完成回调及其他服务模块，确认玩家/怪物循环究竟由何处驱动；同时追踪服务停止是否等待这些工作单元退出。

### 5. Android复刻启示

1. 服务状态必须区分STOPPED / STARTING / RUNNING / STOPPING，不能在后台初始化刚启动时就向UI宣称服务已完全启动。
2. 初始化任务持有的资源应有明确生命周期；停止请求取消或等待初始化任务完成后，再释放共享数据。
3. 所有后台任务句柄必须由服务管理对象持有，Stop流程先禁止新任务和新消息，再取消/停止任务、Join所有工作线程，最后释放资源。
4. 初始化阶段和运行阶段使用不同的资源访问权限，避免停止时全局数组被后台任务并发释放。

本轮新确认的是GameSvr初始化线程与服务停止路径之间缺少显式等待/Join屏障；没有确认ProcessUserHuman/ProcessMonster的启动点，也没有进行动态竞态复现。

## 2026-12-11 续：NPC循环线程与事件/商人调度归属辨析

源码固定版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮读取：
- LegendOfMir2_Server/GameSvr/ProcessNPC.cpp，SHA e24a52ada2fe0b02ff212a46dc7ed2d21708537f，完整120行。
- LegendOfMir2_Server/GameSvr/ProcessEvents.cpp，SHA b93f190dab2ad7f4d05df2d3b02f8024a9ddd744，完整100行。
- LegendOfMir2_Server/GameSvr/ProcessMerchants.cpp，SHA 1a09d7a7f952cd797a7dfc64cb84a3f90596e45a，完整82行。
- LegendOfMir2_Server/GameSvr/GameSvr.cpp，SHA ae2e86f52de8aef3b8f902a70bbb868106c86234，完整293行。
- LegendOfMir2_Server/GameSvr/GameSvr.dsp，SHA cb3361588bf51159ee47dcdd1f13df39f68119f7，完整380行。
- 同时复核MainWndProc.cpp的服务启动/停止片段。

### 1. 新确认的NPC逻辑循环

- ProcessNPC.cpp定义UINT WINAPI ProcessNPC(LPVOID)，内部为while(TRUE)循环。
- 每轮先检查g_fTerminated；为TRUE则return 0L，说明它具有合作式退出条件。
- 循环中执行脚本对象定时Operate、ProcessMerchants()、ProcessEvents()、NPC对象视野搜索及昼夜时间更新，末尾SleepEx(1, TRUE)。
- 因此ProcessNPC是NPC/商人/事件/脚本调度循环的候选线程入口；但本轮仍未找到它被_beginthreadex/CreateThread实际启动的位置。

### 2. ProcessEvents与ProcessMerchants不是独立线程入口

- ProcessEvents定义为void WINAPI ProcessEvents()，直接遍历事件列表、关闭列表和圣域对象列表，处理事件运行、延时销毁及圣域状态。
- ProcessMerchants定义为void WINAPI ProcessMerchants()，负责首次生成商人对象，之后更新商人视野和RunRace。
- ProcessNPC在自己的循环中直接调用这两个void函数。当前证据支持它们是ProcessNPC循环中的同步子步骤，而不是独立线程入口。
- 这意味着事件、商人和NPC对象的这些更新逻辑在同一ProcessNPC循环上下文中执行；但仍不能推断其与玩家/怪物循环的线程并发关系，除非找到线程创建点。

### 3. 工程文件核对结果

- GameSvr.dsp确认ProcessNPC.cpp、ProcessMonster.cpp、ProcessUserHuman.cpp、ProcessEvents.cpp、ProcessMerchants.cpp和MainWndProc.cpp都被编入GameSvr工程。
- 工程文件只列出编译单元，不提供这些函数的线程启动调用关系。
- GameSvr.cpp的WinMain只建立窗口并运行消息循环；InitInstance负责窗口、数据库连接初始化。本轮未在该文件中找到逻辑循环的线程启动调用。
- MainWndProc的IDM_STARTSERVICE目前可见的_beginthreadex仍只启动InitializingServer。

### 4. 当前线程图（证据分级）

- 已确认线程入口函数：InitializingServer、ProcessNPC、ProcessMonster、ProcessUserHuman。
- 已确认启动调用：当前只定位到OnCommand(IDM_STARTSERVICE)启动InitializingServer。
- 已确认循环退出条件：ProcessNPC循环每轮检查g_fTerminated；ProcessMonster和ProcessUserHuman的循环细节已在此前分析中记录。
- 未确认：ProcessNPC、ProcessMonster、ProcessUserHuman分别由谁创建、是否在初始化完成回调中启动、句柄保存位置及Join顺序。
- 因此玩家队列GetCount无锁读与怪物线程生产者之间的并发风险仍是条件性结论；NPC/事件/商人处理逻辑的线程归属也仅能确认到ProcessNPC循环内部。

### 5. 下一步

- 继续检查GameSvr工程其他源文件中是否存在间接启动/回调注册/线程包装器；尤其是数据库/网关连接成功后的消息处理路径。
- 对照所有逻辑循环的停止标志检查，确认退出后谁等待线程结束、谁负责释放角色、地图、队列和事件列表。
- 不把工程文件列出某个CPP文件等同于其线程已启动。

## 2026-12-11 续：逻辑工作线程真实启动点已定位（DB连接成功回调）

源码固定版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮关键文件：
- LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp，SHA 4620b39f686b840d3dc2b2699454b556471de7b6，完整350行；重点1–35、276–330。
- LegendOfMir2_Server/GameSvr/ProcessLogin.cpp，SHA 48460959b4948773e3a59564ca1fc00519392bcf，完整298行；重点200–298。
- LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp，SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b，完整246行；重点1–110。
- 复核ProcessNPC.cpp、ProcessMonster.cpp、ProcessUserHuman.cpp的线程入口及退出标志。

### 1. 找到真正的启动位置

在SockMsg_DBSrv.cpp的OnClientSockMsg()处理FD_CONNECT成功分支中：
1. 检查数据库服务器连接结果。
2. KillTimer关闭数据库连接重试定时器。
3. 调用_beginthreadex启动ProcessLogin。
4. 只有ProcessLogin线程句柄非零时，才继续依次启动ProcessUserHuman、ProcessMonster、ProcessNPC。
5. 随后初始化服务监听socket，并更新服务状态栏。

这就闭环了之前一直缺失的三个核心逻辑循环启动证据：ProcessUserHuman、ProcessMonster、ProcessNPC均在数据库连接成功事件回调中被直接创建。它们不是仅仅“具有线程入口形式”，而是有明确的_beginthreadex调用点。

### 2. 启动次序与线程句柄问题

- 启动顺序是ProcessLogin → ProcessUserHuman → ProcessMonster → ProcessNPC；线程创建调用连续发出，不能推断它们按该顺序完成初始化或开始执行。
- hThreadForMsg与dwThreadIDForMsg均为OnClientSockMsg()局部变量；每次_beginthreadex后hThreadForMsg被覆盖。
- 代码只检查ProcessLogin的线程创建返回值；后续三个线程创建返回值没有分别检查。
- 四个工作线程句柄没有存入服务级集合，也没有看到CloseHandle或等待/Join。
- 因此服务停止路径无法通过这些局部句柄显式等待所有工作线程退出；这与MainWndProc.cpp停止时立即UnInitializingServer()释放全局资源的证据结合，构成更明确的停止/销毁竞态风险。

### 3. 玩家队列并发风险从条件推断升级为实际线程拓扑证据

- ProcessUserHuman和ProcessMonster现在都已确认由同一个数据库连接成功回调分别创建为独立线程。
- ProcessUserHuman路径消费玩家普通/延迟消息队列。
- ProcessMonster路径执行怪物AI；此前已确认怪物攻击/广播路径会向玩家对象投递消息。
- CWHQueue::PushQ/PopQ内部锁保护；继承的CList::GetCount()直接读取m_nCount且无同一锁。
- 因而怪物线程对玩家队列生产消息与玩家线程读取/消费队列计数之间确实存在跨线程并发拓扑。GetCount()无锁读与Push/Pop锁内修改m_nCount构成真实的数据竞争风险，而不再只是“假设它们可能并发”。
- 仍需区分：静态源码已经证明两个独立线程和生产/消费路径存在；尚未用ThreadSanitizer、故障注入或压力测试动态捕获具体竞态，也未证明每次运行必然触发。

### 4. ProcessLogin与服务停止

- ProcessLogin同样是独立线程入口；每轮检查g_fTerminated，随后处理登出、登录和用户数据加载。
- ProcessUserHuman、ProcessMonster、ProcessNPC也具有合作式停止检查（各自循环内检查g_fTerminated，已在对应入口分析）。
- 但当前已定位的启动代码不保留线程句柄，MainWndProc停止流程设置g_fTerminated后立即释放共享全局数据，没有等待这些线程实际返回的屏障。
- 各循环在检查停止标志之前/之后可能仍持有局部对象指针；只设置布尔标志不等于线程已经退出。
- 因此“停止请求与工作线程清理并发”风险进一步得到支持。仍待追查socket/IOCP工作线程及所有对象销毁次序，确定完整停止协议。

### 5. 结论修订

此前记录“尚未找到ProcessUserHuman/ProcessMonster/ProcessNPC的实际启动点”已由本轮源码证据更新为“已找到：SockMsg_DBSrv.cpp的OnClientSockMsg() / FD_CONNECT成功分支”。此前队列并发判断由条件性拓扑假设升级为静态源码确认的跨线程生产/消费拓扑；数据竞争本身仍未动态复现。

### 6. Android复刻启示

1. 线程/任务句柄必须由统一服务管理对象保存，不得用一个局部句柄反复覆盖。
2. 每个工作任务启动失败必须回滚已经启动的任务，不能只检查第一个线程。
3. Stop先切换STOPPING并阻止新连接/新消息，再停止IOCP/网络生产者和逻辑消费者，等待所有线程Join，最后销毁玩家、怪物、地图、队列与全局数据。
4. 玩家逻辑队列建议Actor化：由玩家所属单一执行器消费，其他线程只向安全邮箱投递；计数与批量Drain必须受一致同步协议保护。

## 2026-12-11 续：网关 Accept / IOCP 工作循环的退出阻塞点

源码固定版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮复核：
- LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp，SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b，完整246行，重点1–110、100–246。
- LegendOfMir2_Server/GameSvr/MainWndProc.cpp，SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042，重点115–205。
- LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp，SHA 4620b39f686b840d3dc2b2699454b556471de7b6，重点276–325。
- LegendOfMir2_Server/GameSvr/Global.cpp，SHA ae2e86f52de8aef3b8f902a70bbb868106c86234，重点全局变量定义区。

### 1. 两个网络工作循环的退出条件

- AcceptThread()在while(TRUE)中先调用WSAAccept(g_ssock,...)；只有WSAAccept返回后才检查g_fTerminated。
- 若服务停止时没有新连接、监听socket也没有被关闭或以其他方式解除阻塞，AcceptThread可能停留在阻塞式WSAAccept内，无法及时观察停止标志。
- ServerWorkerThread()在while(TRUE)中调用GetQueuedCompletionStatus(..., INFINITE)，只有该函数返回后才检查g_fTerminated。
- 若IOCP没有新的完成包或退出包，工作线程可能持续阻塞，无法仅靠设置g_fTerminated唤醒。
- 本轮所读代码没有看到AcceptThread和ServerWorkerThread内部在退出时自行关闭监听socket、投递IOCP退出包或进行线程Join的逻辑。

### 2. IOCP初始化/启动位置仍待闭环

- SockMsg_GateComm.cpp定义了AcceptThread与ServerWorkerThread，并在接受网关连接时将socket关联到g_hIOCP。
- Global.cpp定义了g_hThreadForComm与g_hSvrMsgEvnt全局句柄。
- 但本轮没有找到创建IOCP、启动AcceptThread/ServerWorkerThread、设置g_hThreadForComm或关闭IOCP的完整调用点。
- 因此不能据此声称AcceptThread和ServerWorkerThread在当前服务启动流程中已实际启动；目前只确认其入口实现和阻塞式等待语义。
- GitHub代码搜索对这些符号未返回结果；需要继续从其他目录、工程文件、消息初始化函数及相关通信源文件中定位调用者。

### 3. 与此前工作线程停止问题的关系

- 已确认四个逻辑线程ProcessLogin、ProcessUserHuman、ProcessMonster、ProcessNPC由SockMsg_DBSrv.cpp的FD_CONNECT成功分支创建。
- 这四个句柄被同一局部变量覆盖，未保存到服务级句柄集合。
- MainWndProc.cpp停止流程设置g_fTerminated后立即UnInitializingServer()释放共享全局数组，没有等待逻辑线程退出。
- 网络循环若确实启动，还存在WSAAccept/GetQueuedCompletionStatus阻塞点；仅设置停止标志不足以保证它们及时退出。
- 当前仍未形成完整的网络线程创建、停止唤醒、Join、socket/IOCP关闭和对象释放顺序证据图。

### 4. 静态风险与未证实事项

已确认的静态事实：两个循环分别可能阻塞于WSAAccept与无限等待的GetQueuedCompletionStatus；停止标志检查位于阻塞调用之后。
风险推断：若停止流程不关闭监听socket、不投递IOCP退出完成包且不等待线程，则网络线程可能在停止请求后继续阻塞，导致资源释放与线程生命周期脱节。
尚未确认：这些循环是否实际启动、具体线程句柄由谁持有、外部是否有关闭socket/投递退出包/Join操作、运行时是否能稳定复现挂起。

### 5. Android复刻启示

1. 网络Accept与IOCP/事件循环必须具有显式取消或唤醒机制。
2. Stop时先关闭接入、拒绝新会话，再向所有阻塞工作循环发送退出信号。
3. 等待网络线程和逻辑线程全部结束后，才能释放连接对象、玩家对象、地图与消息队列。
4. 服务状态机要确保STOPPING阶段不会并发销毁仍被工作线程引用的资源。

## 2026-12-11 续：网关 Accept 与 IOCP 工作线程启动位置闭环

源码固定版本：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增关键文件：
- LegendOfMir2_Server/Def/ServerSockHandler.cpp，SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0，完整285行。
- LegendOfMir2_Server/Def/ServerSockHandler.h，SHA 859ef3f2702f1ac83ffa283b46fa368f0057d529，完整44行。
- 复核GameSvr/SockMsg_DBSrv.cpp，SHA 4620b39f686b840d3dc2b2699454b556471de7b6。
- 复核GameSvr/SockMsg_GateComm.cpp，SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b。
- 复核GameSvr/GameSvr.dsp，SHA cb3361588bf51159ee47dcdd1f13df39f68119f7。

### 1. 启动链现已闭环

- OnClientSockMsg()在数据库连接成功后创建四个逻辑线程，然后调用InitServerSocket(g_ssock, ..., _IDM_SERVERSOCK_MSG, nPort, 1)。
- InitServerSocket()定义在Def/ServerSockHandler.cpp。
- 默认构建分支（未定义_SOCKET_ASYNC_IO且未定义_SOCKET_OVERLAPPED_IO）中：
  1. 创建WSASocketA(..., WSA_FLAG_OVERLAPPED)；
  2. bind与listen；
  3. 调用CreateIOCPWorkerThread(1)；
  4. 调用InitThread(AcceptThread)。
- CreateIOCPWorkerThread(1)创建IOCP，再按GetSystemInfo().dwNumberOfProcessors * 1创建对应数量的ServerWorkerThread。
- InitThread(AcceptThread)通过_beginthreadex启动AcceptThread。
- 因此在默认IOCP构建路径下，AcceptThread与ServerWorkerThread并非未启动：它们由数据库连接成功后InitServerSocket()间接启动。之前“尚未找到启动位置”的结论已修订。
- 条件边界：这条链依赖宏分支。若编译定义_SOCKET_ASYNC_IO或_SOCKET_OVERLAPPED_IO，InitServerSocket()走其他分支，不能把IOCP启动路径无条件套用到所有构建配置。

### 2. 线程句柄生命周期问题得到直接证据

- InitThread()把_beginthreadex返回句柄保存在局部变量hThreadForMsg，成功后立即CloseHandle(hThreadForMsg)，没有把句柄存入全局g_hAcceptThread。
- CreateIOCPWorkerThread()对每一个ServerWorkerThread也在创建成功后立即CloseHandle(ThreadHandle)。
- 关闭线程句柄本身不会终止线程；线程继续执行，但服务管理器失去通过该句柄等待其结束的直接手段。
- Global.cpp声明的g_hAcceptThread并未在本轮读取的ServerSockHandler.cpp初始化路径中赋值；该文件中只见全局定义/声明，没有将实际AcceptThread句柄保存进去。
- g_hThreadForComm与g_hSvrMsgEvnt是全局变量，但当前核验到的ServerSockHandler.cpp实现没有使用它们管理上述线程。

### 3. IOCP退出与资源清理

- CreateIOCPWorkerThread()创建IOCP句柄g_hIOCP，但本文件没有对应的CloseHandle(g_hIOCP)、退出完成包投递或工作线程Join路径。
- AcceptThread()在WSAAccept()返回后才检查g_fTerminated。
- ServerWorkerThread()在GetQueuedCompletionStatus(..., INFINITE)返回后才检查g_fTerminated。
- ClearSocket()可以设置linger并closesocket()监听socket，但本轮尚未定位停止服务流程调用ClearSocket(g_ssock)或等效关闭操作。
- MainWndProc.cpp的IDM_STOPSERVICE仍只是设置g_fTerminated、切换菜单并立即调用UnInitializingServer()及UnInitAdminCommandList()；没有看到它等待上述线程。
- 线程句柄被立即关闭、循环在阻塞API后才检查停止标志、停止流程不等待线程这三项静态事实共同表明，默认IOCP路径存在较强的线程失管与停止竞态风险。
- 仍需检查工程编译宏、全仓库其他清理调用点和实际运行时关闭顺序；静态证据不能替代动态复现。

### 4. 更新后的线程启动拓扑

默认IOCP配置下：
- DB连接成功回调启动：ProcessLogin、ProcessUserHuman、ProcessMonster、ProcessNPC。
- 同一回调调用InitServerSocket。
- InitServerSocket启动：1个AcceptThread，以及CPU逻辑处理器数 × 1个ServerWorkerThread。
- AcceptThread负责接收网关连接，并把socket关联到g_hIOCP。
- ServerWorkerThread通过GetQueuedCompletionStatus消费完成包。

### 5. Android复刻启示

1. 所有网络与逻辑线程句柄都应由服务级生命周期管理器保存，不能创建后立即丢弃唯一句柄。
2. 启动失败需要逐线程检查并回滚已启动组件。
3. Stop时先关闭监听socket并停止新会话，再投递IOCP退出包/取消待处理I/O，等待所有网络工作线程退出，随后停止逻辑线程。
4. 所有工作线程Join完成后，才能释放网关连接、玩家会话、玩家对象、地图、队列和全局数据。
5. 线程管理应有明确状态机和失败回滚，而不是仅依赖一个全局布尔停止标志。

## 2026-12-11 续：停止入口与监听/IOCP唤醒路径补充核验

固定源码仍为 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增/复核证据：
- GameSvr/MainWndProc.cpp，SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042，复读120–280行。
- GameSvr/SockMsg_GateComm.cpp，SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b，完整245行。
- GameSvr/GateInfo.cpp，SHA b03512a96b5e6e0f41c02bb3a561a2993d06689e，完整256行。
- Def/ServerSockHandler.cpp，SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0，复读1–110及240–285行。
- GameSvr/Global.cpp，SHA 9243d4080a89eda83695944b173e6a761935ee94，完整144行。
- GameSvr/Global.h，SHA c81a2afa5beb627ee6ee1c01a63315ac58206f40，完整84行。

### 1. 修正监听socket关闭结论

- IDM_STOPSERVICE本身只设置g_fTerminated、切换菜单、调用UnInitializingServer()与UnInitAdminCommandList()；没有调用ClearSocket(g_ssock)。
- 但程序退出路径WM_CLOSE在调用OnCommand(IDM_STOPSERVICE)之后，会调用ClearSocket(g_ssock)，然后WSACleanup()并PostQuitMessage(0)。
- 因此应准确表述为：用户通过停止菜单停止服务时，监听socket不会在该停止处理函数内关闭；只有随后关闭整个主窗口/程序的WM_CLOSE路径才明确调用ClearSocket(g_ssock)。
- ClearSocket()设置SO_LINGER后调用closesocket并把句柄置为INVALID_SOCKET。关闭监听socket可能解除AcceptThread中阻塞的WSAAccept，但当前代码没有等待AcceptThread退出的Join；仅凭静态代码不声称具体操作系统调度结果。

### 2. IOCP工作线程仍缺少显式退出唤醒

- WM_CLOSE中的ClearSocket只针对监听socket g_ssock；本轮核验路径没有看到对g_hIOCP调用CloseHandle，也没有看到PostQueuedCompletionStatus投递专用退出包。
- AcceptThread接受连接后，将每个网关socket关联到g_hIOCP；随后调用CGateInfo::Recv()投递WSARecv。
- ServerWorkerThread从GetQueuedCompletionStatus取回完成包；当dwBytesTransferred==0时，会移除对应会话、关闭该网关socket、从网关列表移除并删除CGateInfo。
- 这说明已连接网关socket的关闭/断连完成事件会走每连接清理分支；但WM_CLOSE只关闭监听socket，并不遍历关闭所有已接受网关socket。
- 若当时没有待处理I/O完成包，工作线程仍可能阻塞在INFINITE等待；当前已检查的停止路径没有显式IOCP退出完成包或Join。是否另有未检查的外部退出机制仍需全仓库确认。

### 3. IOCP创建失败与启动失败回滚风险

- InitServerSocket()调用CreateIOCPWorkerThread(1)时没有检查其返回值，随后继续尝试启动AcceptThread。
- CreateIOCPWorkerThread()先创建IOCP，再按CPU逻辑处理器数量循环创建worker；如果中途某个_beginthreadex失败，立即返回-1，但此前已创建的worker线程和IOCP没有回滚。
- InitServerSocket()也没有在CreateIOCPWorkerThread返回-1时停止启动AcceptThread或清理监听socket/IOCP。
- 因此存在静态可证明的“部分启动失败后仍继续”的错误处理缺口；具体触发及后续影响未动态复现。
- CreateIOCPWorkerThread()的入口判断是g_hIOCP != INVALID_HANDLE_VALUE，而全局初值是NULL；NULL与INVALID_HANDLE_VALUE不同，因此首次调用会进入创建分支。函数中没有看到成功后关闭旧IOCP或防止重复创建的生命周期保护。

### 4. 线程停止结论更新

已确认：
- 默认IOCP配置启动AcceptThread和CPU逻辑处理器数量对应的ServerWorkerThread。
- AcceptThread句柄与每个worker句柄创建后立即CloseHandle，不交由服务生命周期对象持有。
- 停止菜单只设置全局停止标志并释放部分共享服务数据。
- 退出WM_CLOSE随后关闭监听socket，但没有看到关闭所有已接受网关socket、投递IOCP退出包、关闭IOCP句柄或等待线程的完整步骤。
- ServerWorkerThread对断连完成包有清理逻辑，但没有显式专用退出包分支。

风险边界：
- 可以确认线程句柄管理、停止入口与显式IOCP退出协议存在缺口。
- 监听socket关闭可能使Accept阻塞调用返回；这不等于线程已经退出。
- 不应把“没有在已检查的路径中找到退出包”扩大成“整个仓库绝对不存在退出包”。后续还需检查所有目录的调用者、宏分支和其他构建配置。
- 所有潜在挂起、竞态、部分启动残留仍属于静态风险判断，尚无动态复现记录。

## 2026-12-11 续：网关断连完成包与服务关闭边界复核

固定源码：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮读取：
- Def/ServerSockHandler.cpp，SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0，重点96–285行。
- Def/ServerSockHandler.h，SHA 859ef3f2702f1ac83ffa283b46fa368f0057d529，完整44行。
- GameSvr/SockMsg_GateComm.cpp，SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b，完整245行。
- GameSvr/GateInfo.cpp，SHA b03512a96b5e6e0f41c02bb3a561a2993d06689e，完整256行。
- GameSvr/ThreadFuncForComm.cpp，SHA 667520ee9586d177922d42f536e508470a7b7da8，完整约30行。
- GameSvr/MainWndProc.cpp，SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042，复核服务停止与WM_CLOSE路径。

### 1. 网关断连完成包是“每连接清理”，不是“服务退出协议”

- ServerWorkerThread取得IOCP完成包后，若dwBytesTransferred==0，会扫描g_xUserInfoList，标记该网关下用户为空并从地图移除玩家；随后关闭该网关socket、从g_xGateList移除CGateInfo并delete对象。
- 这是连接断开时的会话清理路径，不等价于服务级线程退出信号。
- AcceptThread接受连接后立即将新socket关联到g_hIOCP，并调用CGateInfo::Recv()投递WSARecv；完成包与每个socket的OVERLAPPED结构关联。
- 监听socket g_ssock与已接受网关socket是不同对象。WM_CLOSE中的ClearSocket(g_ssock)只关闭监听socket，不会自动遍历g_xGateList关闭每个已接受socket。
- 当前代码片段没有显示服务停止时统一关闭g_xGateList内全部socket的循环。

### 2. 服务退出的可见调用链

- IDM_STOPSERVICE：设置g_fTerminated，切换菜单，调用UnInitializingServer()和UnInitAdminCommandList()；没有显式关闭g_ssock、遍历g_xGateList、关闭g_hIOCP或等待工作线程。
- WM_CLOSE：若工具栏状态表明服务仍在运行，先调用OnCommand(IDM_STOPSERVICE)；随后调用ClearSocket(g_ssock)、WSACleanup()和PostQuitMessage(0)。
- 因此服务菜单停止和进程退出是两个不同层次：前者释放服务数据但未关闭监听socket；后者再关闭监听socket并清理Winsock库。
- 线程循环的停止标志检查位于阻塞API返回之后；仅设置g_fTerminated不保证阻塞中的线程立即醒来。
- 关闭已接受socket可能导致对应I/O完成事件进入IOCP并由worker执行每连接清理，但本轮没有找到服务退出时主动关闭所有已接受socket的实现，也没有找到服务级IOCP退出包和Join。

### 3. 其他线程文件排查

- GameSvr/ThreadFuncForComm.cpp只有OnTimerProc()，处理数据库连接重试定时器并调用ConnectToServer()；它不是Accept/IOCP worker的停止管理器。
- Def/ServerSockHandler.h声明了socket结构、OVERLAPPED标志和InitServerSocket/ClearSocket接口；未提供线程生命周期管理对象。
- 对PostQueuedCompletionStatus、CloseHandle g_hIOCP、g_hAcceptThread、WSACancelBlockingCall、CancelIoEx等符号的GitHub代码搜索未返回命中。由于代码搜索索引可能不完整，零命中仅作为线索，不能单独证明全仓库不存在。
- 当前最可靠结论仍限于已读的ServerSockHandler.cpp、SockMsg_GateComm.cpp、MainWndProc.cpp和相关调用链：这些可见路径没有构成完整的服务级IOCP退出协议。

### 4. 仍待核验

1. 其他目录/文件是否有关闭g_xGateList所有socket的隐藏调用。
2. 所有构建配置的宏定义，确认默认IOCP分支是否为实际发行配置。
3. UnInitializingServer()完整释放清单与网络线程共享对象的交叉引用。
4. CGateInfo对象及其发送队列在断连时的未完成异步I/O所有权；需要核对结构定义和异步完成顺序。
5. 在可运行Windows环境中验证关闭监听socket、关闭网关socket、设置停止标志后的线程退出时序。

以上均为静态源码审计；没有动态复现或运行日志，不把风险推断写成已发生故障。


## 2026-12-11 专项补充：服务停止资源清单与 IOCP 初始化失败路径

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮实际重新读取并交叉核对：
- `LegendOfMir2_Server/GameSvr/MainWndProc.cpp`，SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`，完整281行。
- `LegendOfMir2_Server/Def/ServerSockHandler.cpp`，SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`，完整285行。
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp`，SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，完整246行。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp`，SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`，完整257行。
- `LegendOfMir2_Server/GameSvr/Global.cpp`，SHA `9243d4080a89eda83695944b173e6a761935ee94`，完整145行。
- `LegendOfMir2_Server/GameSvr/GameSvr.cpp`，SHA `ae2e86f52de8aef3b8f902a70bbb868106c86234`，完整293行（入口/初始化辅助代码，不包含服务清理函数）。

### 1. UnInitializingServer() 的实际释放范围

`MainWndProc.cpp` 中的 `UnInitializingServer()` 逐项释放并置空以下全局数组：
- `g_pMagicInfo`
- `g_pMonGenInfo`
- `g_pMonRaceInfo`
- `g_pStdItemSpecial`
- `g_pStdItemEtc`
- `g_pMerchantInfo`
- `g_pMoveMapEventInfo`

函数本身没有关闭监听 socket、遍历并关闭 `g_xGateList` 中的已接受 socket、关闭 `g_hIOCP`、投递 worker 退出包或等待网络线程。随后 `IDM_STOPSERVICE` 还调用 `UnInitAdminCommandList()`。不能据此断言地图、NPC、事件等所有对象都没有其他清理路径；本结论严格限定于该函数直接执行的操作。

### 2. 线程停止时序的共享数据风险更具体

`IDM_STOPSERVICE` 的顺序为：设置 `g_fTerminated=TRUE` → 更新菜单 → `UnInitializingServer()` → `UnInitAdminCommandList()`。而 `ServerWorkerThread()` 只有在 `GetQueuedCompletionStatus(..., INFINITE)` 返回后才检查停止标志；`AcceptThread()` 只有在 `WSAAccept()` 返回后才检查停止标志。

因此，若工作线程仍在处理完成包或尚阻塞，服务停止路径会先释放上述业务数据，而不是先确认网络线程退出。由此构成共享资源并发访问/生命周期脱节风险。尚无动态复现，不能描述为已发生的崩溃。

### 3. IOCP 创建失败与调用方忽略返回值

`InitServerSocket()` 在默认 IOCP 分支中调用 `CreateIOCPWorkerThread(1)`，但不检查其返回值，随后继续调用 `InitThread(AcceptThread)`。

`CreateIOCPWorkerThread()` 的具体行为：
- 创建 IOCP 失败返回 -1。
- 获取系统处理器数量后，循环创建 `dwNumberOfProcessors * nThread` 个 worker。
- 任一 `_beginthreadex(ServerWorkerThread...)` 失败即返回 -1；此前已创建的 worker 句柄已经被关闭，函数没有在失败分支设置退出信号、关闭 IOCP 或等待已创建 worker。
- 每个 worker 成功创建后立即 `CloseHandle(ThreadHandle)`；这只是关闭句柄，不会终止线程。
- `InitServerSocket()` 忽略 -1 仍可能启动 AcceptThread。接受连接时 `CreateIoCompletionPort((HANDLE)socket, g_hIOCP,...)` 的返回值也未检查，随后仍将 GateInfo 加入列表并调用 Recv。

静态风险：IOCP初始化部分失败时，系统可能进入“监听线程已启动，但完成端口/worker池未完整就绪”的半初始化状态；部分 worker 也缺少回滚路径。尚未进行故障注入验证。

### 4. Accept 错误返回未检查

`AcceptThread()` 在 `WSAAccept()` 返回后先检查 `g_fTerminated`，但没有检查 `Accept == INVALID_SOCKET` 或对应的 `WSAGetLastError()`。若不是停止请求导致的失败，它仍继续分配 `CGateInfo`、将返回值赋给 `m_sock`、尝试关联 IOCP并加入 Gate 列表。需要结合错误重试策略和运行环境验证其影响；静态上存在错误 socket 被继续处理的路径。

### 5. GateInfo 发送队列所有权的局部证据

`GateInfo.cpp` 中 `SendGateCheck()`、`OpenNewUser()`、`CloseOpenedUser()` 将新分配的 `_TSENDBUFF*` 转为 `BYTE*` 入队；`xSend()/Send()` 在成功出队并拼接到 OVERLAPPED 发送缓冲区后执行 `delete lpSendBuff`。这说明正常发送消费路径释放已出队缓冲对象。

但本轮没有获得 `CGateInfo` 类声明/析构实现，也没有找到发送队列析构、未完成 WSARecv/WSASend 取消后的所有权闭环。因此不能据此断言 GateInfo 销毁时队列残留缓冲一定被释放，或 OVERLAPPED 缓冲区一定安全。后续需要找到准确头文件路径并检查队列类型析构语义。

### 6. Android 复刻要求

- 将服务/网络状态建模为 STARTING、RUNNING、STOPPING、STOPPED；初始化失败必须回滚已创建资源。
- 停止时先禁止新连接和新消息，关闭/取消监听及已接受 socket，唤醒 IOCP worker，再 Join 所有网络线程，最后释放地图、角色、队列及共享数据。
- 网络接入失败必须检查 socket、IOCP 关联和异步投递返回值；失败连接不得进入正常 Gate 列表。
- 发送队列与异步发送缓冲必须有明确单一所有权和完成回调释放规则。

本节所有问题均为固定版本源码静态审计结果；没有Windows动态复现、故障注入或线程检测器结果。


## 2026-12-11 追加：CGateInfo 声明、网关列表删除与发送队列析构语义

固定源码基准：`legend176/LegendOfMir2_VC`，`master` 对应审计 commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本节补齐此前未找到的 `CGateInfo` 声明，并追踪网关对象的常规断连删除路径。

### 1. CGateInfo 的准确声明位置与析构

- 准确声明位于 `LegendOfMir2_Server/GameSvr/GameSvr.h`，不是此前猜测的 `GateInfo.h`。文件 SHA：`30cc2a95b456c817df0755420814051208446d5c`。
- 类包含 `m_sock`、`m_fDoSending`、`CWHQueue m_xSendBuffQ` 和内嵌数组 `OVERLAPPEDEX OverlappedEx[2]`。
- 类声明只有 `CGateInfo()`，没有声明显式析构函数；`GateInfo.cpp` 也只定义构造函数，没有 `CGateInfo::~CGateInfo()`。因此销毁对象时会调用编译器生成的隐式析构函数，并析构成员 `m_xSendBuffQ`。
- 构造函数只初始化 `m_fDoSending=FALSE` 并清零 `OverlappedEx`；构造函数本身没有建立额外的异步 I/O 生命周期管理。

### 2. 发送队列析构的实际语义

- `GameSvr.h` 中 `m_xSendBuffQ` 的实际类型为 `CWHQueue`。
- `Def/Queue.h` 当前启用的实现是 `CWHQueue : CQueue<BYTE>`，析构函数调用无参数 `ClearAll()`。
- `Def/_OrzEx/queue.h` 中 `CQueue<T>` 继承 `CList<T>`；`Def/_OrzEx/list.h` 的 `ClearAll(bool bClearData=true, bool bDeleteArray=false)` 默认会对每个节点调用 `Clear(false)`，随后删除节点。
- `CListNode<BYTE>::Clear(false)` 执行 `delete m_pData`，即按静态类型 `BYTE*` 删除队列数据指针；而 `GateInfo.cpp` 的生产者分配的是 `new _TSENDBUFF`，再将其转换为 `BYTE*` 入队。正常发送消费路径会先将指针恢复为 `_LPTSENDBUFF` 并 `delete lpSendBuff`，但对象析构时残留队列项走的是 `BYTE*` 删除表达式。
- 因此，队列并非简单丢弃残留指针：它会尝试释放残留数据；但分配类型与析构删除时的静态指针类型不一致，属于需要修正/验证的类型安全问题。不能将其描述为已证明的“队列残留必然泄漏”。
- 当前启用的 `CWHQueue` 是链表队列，不是文件中注释掉的百万槽循环队列。

### 3. 网关列表节点与 CGateInfo 对象的所有权

- `Global.cpp` 定义 `CWHList<CGateInfo*> g_xGateList`；`Global.h` 声明该全局列表。
- `Def/List.h` 中 `CWHList<T>::RemoveNodeByData()` 只从链表摘除匹配节点并 `GlobalFree(lpNode)`，不删除节点中的 `lpData` 指针。
- 常规断连路径位于 `GameSvr/SockMsg_GateComm.cpp` 的 `ServerWorkerThread()`：收到 `dwBytesTransferred==0` 后执行 `closesocket(pGateInfo->m_sock)`、`g_xGateList.RemoveNodeByData(pGateInfo)`，随后 `delete pGateInfo`。因此在这条路径上，列表节点与网关对象是分别释放的；此前不能把“RemoveNodeByData”本身说成会释放 GateInfo。
- `CWHList<T>::Clear()`/析构只逐个移除并释放链表节点，不删除其中保存的对象指针。若全局列表在进程退出时仍含 GateInfo 指针，列表自身析构不会替调用方删除这些对象；但本轮没有证明正常运行期间一定存在未清理节点。

### 4. 尚未闭合的异步 I/O 生命周期风险

- `CGateInfo` 将两个 `OVERLAPPEDEX` 对象内嵌在自身内存中，因此其生命周期与 GateInfo 对象绑定。
- 断连处理在零字节完成包分支中关闭 socket 并立即删除 GateInfo；本轮尚未完整核验同一 socket 是否可能仍有另一个未完成的发送/接收操作，以及其完成通知是否可能稍后到达并引用已释放的 `OVERLAPPEDEX` / completion key。
- 因此目前只能记录为需要追踪的潜在 use-after-free 生命周期风险，不能仅凭当前片段断言已发生 UAF。下一步需完整检查 `Recv()`、`Send()`、`xSend()` 的重叠操作投递、完成包分支和错误返回路径，并确认是否有取消/排空/引用计数机制。

本节为固定 commit 的静态源码阅读结果；未做 Windows 运行时断连压力测试、IOCP 完成顺序故障注入或内存检测器验证。


## 2026-12-11 追加：GateInfo 重叠收发提交与完成处理审计

固定源码基准仍为 `legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完整读取 `GateInfo.cpp` 的收发实现，以及 `SockMsg_GateComm.cpp` 中 IOCP worker 的接收/发送完成分支。

### 1. 接收路径

- `CGateInfo::Recv()` 使用内嵌的 `OverlappedEx[0]` 发起 `WSARecv`，缓冲区指向 `Buffer + bufLen`，长度为 `DATA_BUFSIZE - bufLen`，然后清零 OVERLAPPED 并返回 WSARecv 的返回值。
- IOCP worker 收到 `OVERLAPPED_RECV` 完成包后，将 `dwBytesTransferred` 累加到 `bufLen`，按完整消息循环提取并分发，然后再次调用 `Recv()`。
- 重投递接收若返回 SOCKET_ERROR 且错误不是 `ERROR_IO_PENDING`，当前代码仅写日志，没有关闭 socket、摘除 GateInfo 或进入统一失败回收状态。此处是明确的错误处理缺口；不能据此断言一定泄漏或 UAF。
- worker 在接收完成处理中直接使用 completion key 对应的 `pGateInfo`，并访问其内嵌 OVERLAPPED 缓冲区。因此对象必须至少存活到所有相关完成包都处理结束。

### 2. 发送路径

- `CGateInfo::Send()` 将新缓冲入队；若 `m_fDoSending` 已为 TRUE 就直接返回。否则从队列取出多个缓冲，拼接到内嵌 `OverlappedEx[1].Buffer`，释放已出队的 `_TSENDBUFF`，随后调用 `WSASend`。
- 当前代码在调用 `WSASend` 后无条件将 `m_fDoSending=TRUE`，没有按返回值区分同步失败、立即完成或 `WSA_IO_PENDING`。因此发送投递失败时也可能留下“正在发送”的状态；需要验证具体错误路径与后续恢复行为。
- `CGateInfo::xSend()` 也会从队列取数据、拼接缓冲并调用 `WSASend`，但该函数没有检查 WSASend 返回值。
- `ServerWorkerThread()` 的 `OVERLAPPED_SEND` 完成分支目前只更新发送流量统计；原本重置 `m_fDoSending=FALSE` 并调用 `Send(NULL)` 继续发送队列的代码整段被注释掉。
- 由此可以确认：在走 `Send()` 的队列续发机制时，发送完成后没有执行该段续发逻辑；若队列中仍有待发数据，存在队列不再被自动推进的风险。是否所有生产者都走该入口、`xSend()` 是否另有调用，需要继续做全仓调用点核验。

### 3. 与 GateInfo 释放风险的关系

- `OVERLAPPED_RECV` 与 `OVERLAPPED_SEND` 分别内嵌于 `CGateInfo`；IOCP completion key 也保存 GateInfo 指针。
- 零字节完成分支关闭 socket 后立即从列表摘除并 delete GateInfo。当前已读代码没有展示等待另一个方向 I/O 完成、取消后排空 completion packet、或引用计数归零后释放的步骤。
- 因此“一个方向先完成并触发删除，而另一个方向仍有挂起 I/O”是必须验证的潜在生命周期竞争；仅凭已读片段还不能确认 Windows 实际完成顺序下必然发生 UAF。下一步需检查 socket 关闭产生的所有完成通知处理、错误完成包、以及其他工作线程并发处理同一 GateInfo 的保护。

### 4. 当前可确认与待核验边界

可确认：Recv 重投递失败只记录日志；Send 无条件设置发送中标志；发送完成分支中原续发代码已注释；发送和接收 OVERLAPPED 均嵌入 GateInfo。

待核验：`Send()`/`xSend()` 的全仓调用点、`xSend()` 是否实际可达、发送完成后队列是否由其他路径触发、socket 关闭后多个完成包的顺序及 GateInfo 的安全回收协议。

以上为固定版本静态源码审计，未进行 Windows IOCP 运行时测试或故障注入。


## 2026-12-11 追加：网关发送队列生产端与发送入口可达性

继续核对固定源码版本 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 中 `CGateInfo` 的声明、构造及三个网关消息生产函数。

### 1. 三个生产函数只入队，没有启动发送

- `SendGateCheck()` 分配 `_TSENDBUFF` 后调用 `m_xSendBuffQ.PushQ()`；原本的 `Send(lpSendBuff)` 调用已注释。
- `OpenNewUser()` 在建立用户信息后同样将 `_TSENDBUFF` 放入队列；紧接着的 `Send(lpSendBuff)` 调用已注释，旧式直接 WSASend 代码块也整体注释。
- `CloseOpenedUser()` 构造 GM_CLOSE 缓冲后只调用 `PushQ()`，没有调用 Send。
- 因此这三个已核验的主要消息生产点，只能证明缓冲被放入队列，不能证明已提交任何异步发送。

### 2. 发送路径当前呈现的断裂

- `Send()` 和 `xSend()` 都是 `CGateInfo` 公有成员；但当前已检查的生产函数均没有调用它们。
- `ServerWorkerThread()` 的发送完成分支中，继续清除 `m_fDoSending` 并调用 `Send(NULL)` 的代码被注释。
- 这构成两层需要闭合的路径断点：生产端入队后没有从本函数触发发送；即便有其他入口触发一次 Send，完成后也没有启用原本的队列续发逻辑。
- 目前没有通过完整仓库调用点枚举证明 `xSend()` 绝对无调用，因此“xSend不可达”仍不能下结论；应继续检查其他源文件、条件编译分支和间接调用。

### 3. 本轮结论边界

可以确认 `SendGateCheck()`、`OpenNewUser()`、`CloseOpenedUser()` 三个函数自身只入队；它们原有的直接发送调用已注释。不能据此直接断言网关完全无法发送，因为仍需排查仓库其他位置是否显式调用 `Send()` 或 `xSend()`，以及不同宏配置是否启用另一套发送实现。

本节为固定版本静态代码审计，尚未运行 Windows 服务端验证实际网络发送。


## 2026-12-11 追加：确认 xSend 调用入口及同一 OVERLAPPED 重用风险

本轮在固定源码版本 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 中找到此前未覆盖的调用点，并修正“xSend 是否可达尚不明确”的状态。

### 1. xSend 有实际调用入口

- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` 的 `ProcessUserHuman()` 主循环，在遍历 `g_xGateList` 时对每个非空 `CGateInfo*` 调用 `pGateInfo->xSend()`。
- 该线程在每轮逻辑处理后调用 `SleepEx(1, TRUE)`，因此这不是仅声明或注释掉的函数调用，而是实际周期性调度入口。
- 由此修正前一节的边界：不能说 xSend 无调用；已确认它由 ProcessUserHuman 周期驱动。

### 2. xSend 没有串行发送保护

- `CGateInfo::xSend()` 从发送队列取出数据，复制到 `OverlappedEx[1].Buffer`，随后对同一个 `OverlappedEx[1].Overlapped` 清零并发起 `WSASend`。
- 该函数没有检查 `m_fDoSending`，也没有在投递后将其设置为 TRUE。
- 若一次 WSASend 尚未完成时，另一个生产者又向队列放入消息，ProcessUserHuman 下一轮便可能再次进入 xSend；它会重写同一发送 Buffer 和同一个 OVERLAPPED 结构，再次提交 WSASend。
- 因而存在同一 OVERLAPPED / 缓冲区被未完成 I/O 重用的高风险。此结论是由控制流和对象复用关系推导出的静态风险，尚未通过 Windows IOCP 运行时压力测试确认具体故障表现。

### 3. 发送完成分支没有恢复 xSend 状态

- IOCP 的 `OVERLAPPED_SEND` 完成分支当前只统计发送字节；原来用于重置 `m_fDoSending` 和调用 `Send(NULL)` 的代码被注释。
- 对 `xSend()` 而言，`m_fDoSending` 本身并未被该函数维护，因此这段被注释代码也不会构成 xSend 的发送互斥保护。
- 当前结构没有展示“一个 GateInfo 同时最多一个未完成发送”的有效状态机或缓冲区双缓冲机制。

### 4. Gate 列表迭代器细节

- `ProcessUserHuman()` 遍历 `g_xGateList` 时，下一节点调用写成 `g_xUserInfoList.GetNext(pListNode)`，而不是 `g_xGateList.GetNext(pListNode)`。
- 本版本 `CWHList<T>::GetNext(PLISTNODE)` 是 inline 实现，只读取传入节点的 `next` 指针，不依赖列表实例状态，因此在当前容器实现下不能仅凭这处对象名不一致就断言遍历错误；但它是明显的维护性/类型语义错误，建议复刻时改为对称且明确的 gate-list 调用。

### 5. 已确认的调用拓扑

- Gate 消息生产端：`SendGateCheck()`、`OpenNewUser()`、`CloseOpenedUser()` 只将消息入队，函数内原本直接调用 `Send()` 的位置已注释。
- Gate 发送调度端：`ProcessUserHuman()` 周期遍历 Gate 列表并调用 `xSend()`，因此消息实际发送由该线程驱动。
- 发送完成端：IOCP worker 收到 `OVERLAPPED_SEND` 后没有执行队列续发状态逻辑。
- 由此形成更准确的链路：生产者 PushQ → ProcessUserHuman 周期调用 xSend → WSASend → IOCP 完成通知。主要缺陷不是 xSend 不可达，而是 xSend 对同一 OVERLAPPED/Buffer 缺少在途保护与完成状态管理。

本节为固定源码版本静态审计；尚未运行 Windows 服务端、构造并发生产压力或使用内存检测器/网络故障注入。


## 2026-12-11 追加：g_xGateList 无锁并发修改与遍历生命周期

固定源码基准：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮逐段读取 `Def/List.h`、`GameSvr/SockMsg_GateComm.cpp`、`GameSvr/ProcessUserHuman.cpp`，确认 Gate 列表存在跨线程无锁访问。

### 1. CWHList 的锁机制没有启用

- `CWHList<T>` 的 `CRITICAL_SECTION m_cs` 成员声明被注释。
- 构造函数中的 `InitializeCriticalSection`、析构中的 `DeleteCriticalSection` 被注释。
- `AddNewNode`、`RemoveNode`、`RemoveNodeByData`、`Clear`、`FindNode`、`FindData` 中的 `EnterCriticalSection/LeaveCriticalSection` 均被注释。
- `GetHead()`、`GetNext()`、`GetCount()`、`GetData()` 是直接读写链表指针/计数的 inline 方法，没有任何同步。
- 因此不能把 CWHList 当作线程安全容器；它的锁代码只是残留注释，不会在当前构建中保护链表。

### 2. g_xGateList 的并发访问者

- `AcceptThread()` 接受新 Gate 后调用 `g_xGateList.AddNewNode(pGateInfo)`，是列表写入者。
- IOCP `ServerWorkerThread()` 在零字节完成分支调用 `g_xGateList.RemoveNodeByData(pGateInfo)`，是并发删除者；随后立即 `delete pGateInfo`。
- `ProcessUserHuman()` 周期调用 `GetCount()`、`GetHead()`、`GetData()`、`GetNext()` 遍历 Gate 列表，并对对象调用 `xSend()`。
- 这些代码运行在 Accept、IOCP worker、ProcessUserHuman 不同线程中；当前列表没有互斥保护。

### 3. 可推导的竞态类别

- 链表结构竞态：AddNewNode 与 RemoveNodeByData 并发修改 head/tail/prev/next/count，读者可能观察到不一致结构。
- 节点悬空：ProcessUserHuman 保存当前节点指针后，worker 可并发 GlobalFree 该节点；随后 GetData/GetNext 可能解引用已释放节点。
- GateInfo 对象悬空：ProcessUserHuman 从节点取得 pGateInfo 后，worker 可从列表摘除并 delete；ProcessUserHuman 随后调用 xSend 可能访问已释放对象。
- 计数竞态：GetCount 直接读取 m_nCount，与 AddNewNode/RemoveNode 并发写入之间没有同步。
- 以上是由实际线程拓扑和容器实现得出的静态并发风险；尚未在 Windows 运行时压力测试中复现具体崩溃。

### 4. 额外发现：列表遍历调用了另一张列表的 GetNext

- `ProcessUserHuman.cpp` Gate 列表循环的下一节点语句是 `g_xUserInfoList.GetNext(pListNode)`，不是 `g_xGateList.GetNext(pListNode)`。
- 当前两者都实例化相同的 `CWHList<T>` 模板，且 `GetNext` 仅从传入节点读取 next 指针，所以该行在当前实现下不必然改变结果；但表达的容器归属错误，容易掩盖类型和生命周期问题。应修正为 `g_xGateList.GetNext(pListNode)`。

### 5. Android 复刻约束

- Gate 注册表必须采用明确的并发策略：单线程事件循环/actor 管理，或读写锁保护遍历与增删。
- 不能在持有列表锁时执行可能阻塞的网络发送；可在锁内取得受引用计数保护的对象句柄快照，解锁后投递发送。
- Gate 对象不能只因从注册表摘除就立即释放；必须等所有发送/接收完成回调和遍历快照引用归零后回收。
- 对列表节点和 Gate 对象采用不同生命周期：节点移除与对象销毁不能隐式绑定成不安全的裸指针流程。

本节为固定源码版本静态审计，没有 Windows 多线程压力测试、PageHeap/Application Verifier 或 AddressSanitizer 实测。


## 2026-12-11 追加：GateInfo 发送完成、错误返回与部分发送处理

固定源码基准仍为 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮重新逐段读取 `GameSvr/GateInfo.cpp`（257行）与 `GameSvr/SockMsg_GateComm.cpp`（IOCP worker 完成处理）。

### 1. 当前实际使用的 xSend 忽略 WSASend 返回值

- `CGateInfo::xSend()` 从 `m_xSendBuffQ` PopQ 一批消息，复制进 `OverlappedEx[1].Buffer`，随后立即 delete 每个 `_TSENDBUFF`。
- 拼接完成后清零同一个 `OVERLAPPED`，设置 `OVERLAPPED_SEND` 和 `WSABUF`，调用 `WSASend()`。
- 调用返回值没有保存，也没有检查 `SOCKET_ERROR`、`WSAGetLastError()` 或 `ERROR_IO_PENDING`。
- 因此若 WSASend 在提交阶段同步失败，队列消息已经出队并释放，没有重试、回滚或明确失败记录；可确认存在发送消息丢失路径。具体哪些错误场景实际发生仍需运行时注入验证。

### 2. IOCP 发送完成分支没有处理剩余字节

- `ServerWorkerThread()` 的 `OVERLAPPED_SEND` 分支只累计 `dwBytesTransferred` 并更新状态栏。
- 原本的 `m_fDoSending = FALSE` 与 `pGateInfo->Send(NULL)` 续发逻辑整体处于注释状态。
- 当前完成分支不保存本次提交长度、发送偏移或尚未发送的数据区间，也不在完成后推进队列。
- 若一次成功完成只报告部分字节，当前分支没有补发剩余部分的逻辑；是否会在目标环境触发部分完成需动态测试，静态代码已足以确认没有显式处理机制。

### 3. 两套发送实现并存但行为不一致

- `xSend()` 是 ProcessUserHuman 当前调用的发送路径：没有检查 `m_fDoSending`，也不设置它。
- `Send(_LPTSENDBUFF)` 旧路径会检查 `m_fDoSending`，提交后设置 TRUE；但其完成回调中负责清零并再次 Send 的代码被注释。
- 生产端 `SendGateCheck()`、`OpenNewUser()`、`CloseOpenedUser()` 当前将消息 PushQ；不是直接调用旧 Send 路径。
- 因此不能把旧 Send 的状态标志当成 xSend 的保护，也不能认为 IOCP 完成分支会自动续发。

### 4. 目前可以明确的发送链路问题

1. 无在途保护：同一 `OverlappedEx[1]` 可在前一发送未完成时再次被写入并提交。
2. 提交失败丢消息：xSend 忽略 WSASend 立即返回错误，消息已经出队释放。
3. 完成后不续发：IOCP 完成分支中的队列续发代码被注释。
4. 部分完成无补发：完成分支没有维护偏移或剩余长度。
5. GateInfo 并发释放：前节已确认列表无锁，IOCP 断连分支可能 delete 对象，而 ProcessUserHuman 仍持有裸指针调用 xSend。

以上均为静态源码证据，不声称已在 Windows 环境复现数据截断、消息丢失或崩溃。

### 5. Android 复刻发送器设计要求

- 每个连接使用单一串行发送队列，最多一个 in-flight write。
- 将消息保留到发送完成确认；异步提交失败必须把错误反馈给连接状态机，不能静默丢弃。
- 跟踪 buffer、总长度、当前偏移；部分写完成后只提交剩余区间。
- 连接关闭时取消或等待未完成写操作，并确保回调引用仍能安全访问连接状态。
- 完成回调必须驱动下一次发送，不能依赖无锁轮询同时复用同一个底层缓冲区。


## 2026-12-11 追加：玩家注册表与登出队列同样存在跨线程无锁访问

固定源码基准：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮读取 `ProcessLogin.cpp`、`ProcessUserHuman.cpp`、`SockMsg_GateComm.cpp` 对玩家注册和断线清理的完整相关区段，并与前节 `Def/List.h` 的 CWHList 实现交叉核对。

### 1. g_xUserInfoList 的跨线程拓扑

- `ProcessLogin.cpp` 的玩家加载流程在 `LoadPlayer(...)` 中调用 `g_xUserInfoList.AddNewNode(pUserInfo)`（约179行），生产者是 ProcessLogin 线程。
- `ProcessUserHuman.cpp` 的主循环通过 GetCount/GetHead/GetData/GetNext 遍历同一列表并调用玩家 `Operate()`，是持续读取者。
- `SockMsg_GateComm.cpp` 的 IOCP worker 在断线清理分支遍历同一列表，匹配 `m_pGateInfo` 后调用 `RemoveNode()`，是另一个删除者。
- `ProcessUserHuman.cpp` 在服务停止分支也遍历并 RemoveNode；该路径可能与尚未退出的 IOCP worker 同时访问列表。
- `CWHList` 的锁成员、初始化和每个增删查操作的 Enter/LeaveCriticalSection 均被注释，因此上述操作没有容器级互斥保护。

### 2. g_xLoginOutUserInfo 的跨线程拓扑

- IOCP worker 在收到 GM_CLOSE 时向 `g_xLoginOutUserInfo` AddNewNode；断线清理也会把玩家状态置空并从 `g_xUserInfoList` 移除。
- ProcessLogin 线程通过 GetCount/GetHead/GetData 遍历登出队列，根据玩家模式调用 CloseUserHuman，并 RemoveNode。
- 列表容器本身无锁；因此 IOCP 插入与 ProcessLogin 遍历/删除可并发发生。
- ProcessLogin 在处理玩家字段时调用 `pUserInfo->Lock()`，但这是玩家对象级锁，不保护 `g_xLoginOutUserInfo` 的 head/tail/next/count，也不能防止节点被其他线程释放。

### 3. 可确认的静态风险

- 玩家列表节点被 IOCP worker 删除时，ProcessUserHuman 或其他遍历者可能仍保存该节点地址，后续 GetData/GetNext 有释放后访问风险。
- ProcessLogin 添加新节点时，其他线程可能正在读取链表结构或计数，存在结构竞态。
- IOCP worker 对登出队列添加节点时，ProcessLogin 可能同时遍历或移除节点，存在相同类别的结构竞态。
- 停止分支中的 ProcessUserHuman 清理与 IOCP worker 断线清理可能争抢同一玩家节点；即使玩家对象字段有锁，也不能保护节点链表操作。
- 当前静态证据不证明竞态每次都会触发，也未动态复现崩溃或玩家状态损坏。

### 4. 结论范围

Gate 列表、玩家列表和登出列表都使用同一 `CWHList` 模板，锁机制在当前源码中被整体注释。当前已确认至少三个全局核心列表存在多线程访问拓扑，不能把风险限定为 Gate 列表。下一步需要继续逐个核对 ready-user、login-out、event、NPC、merchant 等列表的生产者、消费者和对象释放位置，并区分“对象字段锁”与“容器结构锁”。

### 5. Android 复刻约束

- 登录、玩家逻辑、网络断线处理不应直接跨线程增删共享裸链表；优先让单一逻辑线程拥有玩家注册表。
- 网络线程将登录完成/断线事件投递到玩家逻辑线程，由其串行更新注册表和玩家状态。
- 若必须共享容器，使用受控锁或不可变快照，并为节点/对象设置可验证的生命周期引用。
- 停服必须先停止新事件，再排空或取消在途事件，等待线程退出后统一清理玩家和列表。

本节为固定源码版本静态审计；未进行 Windows 运行时并发压力测试、PageHeap 或 Application Verifier 验证。


---

## 2026-12-11 继续分析记录：图形后端、角色坐标与可见性广播（固定源码版本）

**源码基线：** `legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮按指定行区间重新读取，不把这些重复读取计作新的唯一文件覆盖；本节记录的是新增交叉分析。

### 1. `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`

- `CreateDXG()`（约 540–615 行）：先枚举/选择设备，再创建 DirectDraw7；窗口模式设置 `DDSCL_NORMAL`，全屏模式设置独占全屏并调用 `SetDisplayMode`；随后创建主/后台表面、可选 D3D7 device、viewport 和 Z-buffer，最后初始化设备状态。
- **确认一个高风险条件判断错误**：主表面创建处写成 `FAILED(hr == CreatePrimarySurface())`，而不是 `FAILED(hr = CreatePrimarySurface())`。比较表达式只会产生 0 或 1，`FAILED` 检查 HRESULT 是否小于 0，因此该失败分支实际上无法捕获 `CreatePrimarySurface()` 的失败。后续仍可能继续使用未成功创建的表面。这是源码静态结论，尚未做运行时复现。
- `CreatePrimarySurface()`（约 680–785 行）：窗口模式创建 primary front surface + 指定宽高的 offscreen back surface；全屏模式创建带一个 backbuffer 的 flip/complex primary surface，并取得 attached backbuffer。两种模式最后都创建 clipper 并绑定窗口。
- `Init3DDeviceObjects()`（约 890–920 行）：设置世界/视图/投影矩阵；关闭 Z-buffer，关闭背面剔除，使用 solid fill；纹理颜色采用 texture 与 diffuse 调制，min/mag filter 为 point，mipmap filter 关闭。对 Android 复刻而言，这支持“保留像素画最近邻采样、明确控制深度/绘制顺序”的判断；不能直接套用平滑双线性缩放。
- Android 架构含义：把旧 DirectDraw/D3D7 的设备创建与资源生命周期抽象为 Renderer/Surface backend；但保留逻辑 backbuffer、窗口/全屏目标尺寸、clip/viewport、设备丢失后的资源重建语义。不能只把每个素材直接画到屏幕而丢失原有帧缓冲与呈现边界。

### 2. `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`

- `CCharObject::Run()`（约 668–725 行）：本段处理状态持续时间递减、状态结束后的状态广播，以及必要时玩家能力重算；它不是完整的角色移动主循环，不能把它误当作移动实现。
- `GetAvailablePosition()`（约 840–873 行）：先用 `CMirMap::CanMove(x,y)` 检查目标格；若不可走，则围绕目标坐标按 `g_SearchTable` 搜索候选格，搜索失败会恢复原坐标并返回 false。
- `GetNextPosition()`（约 875–940 行）：根据八方向枚举和步长计算目标格，同时受地图宽高边界限制；若结果仍等于当前坐标则失败。方向是离散的八向格移动，不是连续像素坐标运动。
- `GetNextDirection()`（约 943–978 行）：通过起点与目标点的 X/Y 相对关系映射到八方向；这是方向选择，不等于寻路算法，也不保证找到可通行路径。
- `AddRefMsg()`（约 1138–1215 行）：以角色当前位置为中心构建约 12 格范围的对象缓存；缓存过期阈值为 `_CACHE_TICK=500ms`，向附近真人角色投递消息。缓存复用时再次检查同地图以及 X/Y 距离不超过 11 格。它是区域事件广播/可见对象同步机制，不是简单的全服广播。
- `SpaceMove()`（约 1220–1255 行）：从旧地图格移除对象，清空当前可见对象列表，更新地图指针和格坐标，再插入新格；成功后给自身排入清理对象、地图切换消息，并向周边广播 `RM_SPACEMOVE_SHOW`。因此跨地图/瞬移不是只改坐标，还必须同步对象注册与客户端场景状态。
- Android 复刻含义：移动逻辑至少要拆成输入方向、离散目标格、地图可行走校验、角色方向/动作状态、格坐标提交、可见范围增删与场景消息几个阶段。摇杆可以提供连续输入，但落地仍需遵循原版八方向和地图碰撞语义；插值动画只负责视觉过渡，不能替代格逻辑。

### 3. `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`

- `CPlayerObject::Initialize()`（约 1145–1190 行）：从用户角色记录恢复地图名、X/Y 坐标和方向；复制角色名；将玩家注册到地图的 moving-object 集合；排入登录、转向、能力、子能力、昼夜、已装备物品和魔法列表等初始化消息。由此确认登录进入地图是“恢复持久化位置 + 地图注册 + 初始化消息序列”，而不是客户端单方面显示一张地图。
- 本轮同时看到紧邻初始化代码后的一段旧 `SendSocket()` 实现处于注释块内。**不能把注释代码中的共享 OVERLAPPED 缓冲区写入当作当前活动发送路径证据**；活动发送实现必须继续沿调用点和当前网络发送队列追踪。
- Android 复刻含义：本地 Mock 登录也应走与服务端一致的角色初始化状态序列：地图/坐标/方向、实体注册、初始角色属性、装备和魔法数据，再进入可交互场景。否则容易出现地图先显示、人物状态随后补齐造成的闪烁或状态不一致。

### 4. 本轮范围与未完成项

本轮实际复核了上述文件的局部区间，形成了图形表面生命周期、八向格移动、区域广播和玩家入图初始化的交叉理解，并发现一个 DirectDraw 初始化条件判断问题。三个文件仍未达到完整理解标准；本记录不修改逐文件审计 JSON 中的 `understood` 标记，也不提升常规阅读/理解百分比。仍需继续检查完整函数调用链、后续移动/攻击处理和资源恢复/呈现代码，并对静态风险做适当验证。


---

## 2026-12-11 追加分析：玩家指令队列、走/跑提交与延迟消息（固定源码版本）

**源码基线：** `legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮重新读取 `ObjectPlayer.cpp` 2110–2460、`ObjectEngine.cpp` 1640–1770，以及 `WHDXGraphic.cpp` 530–790。以下是新增调用链分析，不增加唯一文件覆盖计数。

### 1. 玩家操作队列的执行时序：`CPlayerObject::Operate()`

- 每次 `Operate()` 先检查玩家资料指针，再处理限时技能、地图事件；之后调用基类 `Run()`。
- 随后先处理 `m_DelayProcessQ`：只处理本次开始时记录的队列长度；尚未到 `dwDeliveryTime` 的消息重新压回队尾；到期消息按消息 ID 执行，如延迟魔法、受击转发、治疗和召唤。
- 再处理 `m_ProcessQ`，同样按开始时的队列长度逐条弹出。玩家移动/动作命令在这里被串行分派：`CM_TURN -> TurnXY`、`CM_WALK -> WalkTo(dir)`、`CM_RUN -> RunTo(dir)`、攻击命令 -> `HitXY`、施法 -> `SpellXY`。
- 对 TURN/WALK/RUN/攻击/施法，服务端将操作结果编码为 `_MSG_GOOD` 或 `_MSG_FAIL`，附加当前 `GetTickCount()` 后通过 `SendSocket` 回应。由此可见客户端发起的命令不是本地坐标直接生效；服务端处理结果和周围对象广播共同构成权威状态。
- 关键实现边界：`Operate()` 是消费队列和执行状态变更的玩家逻辑入口；网络收包线程应只负责解析/投递消息，不能绕过此队列直接并发改写玩家位置。具体投递函数和线程调度仍需沿网络处理文件继续核对。

### 2. 走路与跑步并非同一套移动规则：`CCharObject::WalkTo/RunTo/WalkXY/RunXY`

- `WalkTo(dir)`：用 `WalkNextPos` 计算一个相邻格，再交给 `WalkXY`。成功后还会处理固定隐身状态。
- `WalkXY`：先检查门事件；若门可开则广播 `RM_DOOROPEN`；之后检查 `CanMove`，再通过 `MoveToMovingObject(old,new,this)` 原子式地尝试地图对象移动。成功后先广播 `RM_WALK`（消息参数仍包含旧格坐标），再更新对象的 X/Y/方向字段。
- `RunTo(dir)`：普通角色预先检查两个连续格，骑马角色检查三个连续格；任一中间格不可走则整次跑步失败；全部通过后调用 `RunXY`。
- `RunXY`：通过 `MoveToMovingObject` 移动到最终格，广播 `RM_RUN`，再更新坐标/方向，并扣减跑步相关的生命/魔法恢复 tick 和周期计数。
- 一个重要差异：从当前函数可见，跑步路径逐格检查 `CanMove`，但没有像 `WalkXY` 那样调用 `CheckDoorEvent` / 触发开门消息；不要在 Android 逻辑中未经证据就把走路与跑步实现合并成完全相同的规则。最终目标格仍由 `MoveToMovingObject` 做对象占位/地图移动校验。
- 对 Android 操控的含义：摇杆输入可持续采样，但应按方向和动作节奏生成 WALK/RUN 意图；逻辑位置每次走一格，跑步按原版两格/骑马三格的规则验证；客户端动画在服务端/模拟权威结果确认后播放或回滚。视觉插值不能让角色穿越不可走格，也不能把八方向离散逻辑改成自由像素坐标。

### 3. 延迟消息与即时动作必须分层

- `m_DelayProcessQ` 以 `dwDeliveryTime` 判断是否到期；这为魔法命中、治疗等动作提供延时语义。
- `m_ProcessQ` 则消费输入和即时动作请求。两队列分开意味着 Android 复刻应把“输入命令队列”和“定时游戏事件队列”区分开，不应把所有动作都塞入一个立即执行的 UI 回调。
- 队列在每次 Operate 开始时快照当前长度，处理期间新入队的消息通常留到后续轮次；这一点会影响同一 tick 内事件顺序和延迟。

### 4. 对上一条 DirectDraw 判断的精确修订

重新逐行核对 `CreateDXG()` 的原始代码：

`if (FAILED(hr == CreatePrimarySurface()))`

这不只是“把 HRESULT 比较结果当作 HRESULT”：表达式还读取了尚未在该函数中初始化的局部变量 `hr`，并与 `CreatePrimarySurface()` 的返回值比较。因而这里同时存在**未初始化变量读取/未定义行为**，且 `FAILED` 接收到的仍是比较表达式的布尔结果，不能正确检查表面创建 HRESULT。应改为先赋值再检查，例如 `if (FAILED(hr = CreatePrimarySurface()))`。这是源码层面的确定缺陷判断，仍未声称已在原版运行时复现。
- 同一文件的 `ResetDXG()` 另有 `if (hr = FAILED(CreateDXG()))`：这里把布尔结果赋给 HRESULT 类型变量，虽然以 0/1 作为 if 条件可工作，但类型/表达式写法混乱；应优先直接写 `if (FAILED(hr = CreateDXG()))` 以保留真实 HRESULT，方便诊断。

### 5. 本轮范围与待核验

本轮补齐了玩家队列消费和走/跑逻辑之间的调用关系。尚未完整核对网络命令进入 `m_ProcessQ` 的入口、Operate 的实际调度频率、客户端收到 `RM_WALK/RM_RUN` 后如何选动作帧/插值，以及移动确认失败时客户端如何恢复。因此不能据此宣称 Android 移动链路已经完整复刻；这些是下一轮要追踪的接口。


---

## 2026-12-11 追加分析：网络命令入队、服务端逻辑调度与客户端动作帧确认

**源码基线：** `legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮交叉读取 `UserInfo.cpp`、`SockMsg_GateComm.cpp`、`ProcessUserHuman.cpp`、`ObjectEngine.cpp`、`ObjectPlayer.cpp`、`GameProc.cpp`、`Actor.cpp`。这是本轮新完成的调用链分析；没有增加唯一文件覆盖数，也不把局部复读算成新文件阅读。

### 1. 客户端命令如何进入服务端玩家逻辑队列

- Gate IOCP 收到 `OVERLAPPED_RECV` 完成后，`SockMsg_GateComm.cpp` 解析完整 Gate 数据包；`GM_DATA` 且用户处于 `USERMODE_PLAYGAME` 时，验证 socket 后调用 `CUserInfo::ProcessUserMessage()`。
- `CUserInfo::ProcessUserMessage()` 将 `CM_TURN/CM_WALK/CM_RUN` 等操作统一转换为 `m_pxPlayerObject->AddProcess(...)`。方向放在 `wParam`，输入消息中的目标坐标字段经 LOWORD/HIWORD 拆出作为参数传递；移动处理最终以方向调用 `WalkTo/RunTo`，旧的直接 `WalkXY/RunXY` 调用已注释。
- `CCharObject::AddProcess()` 分配并填充 `_TPROCESSMSG`，将其压入 `m_ProcessQ`。当前代码中该队列的 Enter/LeaveCriticalSection 调用被注释，因此不能声称其线程安全。
- `ProcessUserHuman()` 的循环遍历用户列表，对处于游戏状态的玩家调用 `Operate()`；循环末尾 `SleepEx(1, TRUE)`。这表示代码采用一个轮询工作线程驱动玩家逻辑，而不是每名玩家各有独立固定频率 tick。实际每次 Operate 间隔还受遍历耗时、线程调度和 APC 影响，不能把 SleepEx(1) 简化为严格 1ms tick。
- `CPlayerObject::Operate()` 先运行基础状态处理，再按进入队列时的消息数量快照逐条消费 `m_DelayProcessQ`，随后快照并消费 `m_ProcessQ`。新入队消息通常留待下一轮，不会无限递归地在同一轮全部处理。

### 2. 服务端逻辑确认与周边广播

- `CM_WALK` 在 `Operate()` 中调用 `WalkTo(dir)`；`CM_RUN` 调用 `RunTo(dir)`。角色死亡时返回失败。服务端随后发送 `_MSG_GOOD` / `_MSG_FAIL` 与 tick 字符串作为命令响应。
- 角色成功移动时，`WalkXY/RunXY` 更新服务端地图对象格位置，并通过 `AddRefMsg(RM_WALK/RM_RUN,...)` 向附近玩家投递动作消息。因此至少存在两种不同语义的数据：发给操作者的成功/失败响应，以及广播给可见玩家的实体动作事件；不能把两者混成同一个“坐标确认包”。
- `AddRefMsg()` 将事件加入可见范围内其他真人玩家的处理队列；其范围缓存与前文记录的 500ms 缓存策略一致。周边客户端的 Actor 动画来自这些广播事件。

### 3. 客户端为何能做到格坐标移动与像素平滑同时存在

- 网络接收线程将完整协议消息放入 `PacketQ`；游戏主循环每轮取包、解析消息，再运行 `ProcessPacket()` 和 `ProcessDefaultPacket()`。这把 socket 接收与场景/Actor 状态处理分开。
- `ProcessPacket()` 根据实体 identity 找到或创建 Actor，再把实体动作消息放入对应 Actor 的 `m_xPacketQueue`。Actor 不会在 socket 回调里直接绘制或即时改写全部状态。
- `CHero::UpdatePacketState()` 只在站立/攻击待机等允许状态时取下一条消息；队列积压达到 3 条会启用 `m_bMsgHurryCheck`，后续动作帧更新会加速。这是原版缓解网络消息积压的机制之一。
- `OnWalk()` / `OnRun()` 根据方向、骑乘状态选择 `_MT_WALK/_MT_RUN/_MT_HORSEWALK/_MT_HORSERUN` 动作帧并设置速度；这些处理没有直接写入新格坐标（对应坐标更新代码被注释）。
- `UpdateMove()` 随动画帧推进，在接近动作末尾的 `m_bMoveNextFrmCnt` 阈值处只调用一次 `SetMoved()`；`SetMoved()` 再按八方向和移动速度更新逻辑格坐标 `m_wPosX/m_wPosY`，同时清零像素偏移。与此同时 `SetMoving()` 根据当前帧、方向、帧总数和速度计算 `m_shShiftPixelX/Y`，形成格与格之间的逐帧视觉插值。
- 因此原版移动不是“持续改变像素坐标”，而是：服务端权威格移动 + 客户端动作消息队列 + 动作帧时间轴 + 到阈值时提交格坐标 + 帧内像素偏移。Android 摇杆应持续采样方向意图，但以逻辑格移动事件驱动动画；不能只在每个触摸 move 事件上直接累加屏幕像素。

### 4. 对 Android 移植的直接实现约束

1. 输入层：摇杆只输出八方向/走跑意图，并带节流和按键状态；不要直接改 Actor 世界坐标。
2. 命令层：将输入转换成可排队的移动意图，区分本地模拟服务端确认和未来真实网络响应。
3. 逻辑层：每次移动先按原版地图格、门事件、碰撞和占位规则校验；成功后提交逻辑格。
4. 动画层：每个移动事件选择对应方向和步行/跑步帧序列；通过动作帧进度计算格间像素偏移。
5. 同步层：区分本地玩家命令响应与周边 Actor 的 `RM_WALK/RM_RUN` 广播；队列积压时要有明确策略，但不要机械照搬原版的“队列 >= 3 就加速”而忽略设备帧率和网络抖动。
6. 线程层：Android 应采用单一游戏状态线程/Actor mailbox 或明确锁保护队列；网络线程只投递事件，不直接修改渲染对象。

### 5. 本轮证据边界

本轮已从 Gate 收包、用户消息解析、玩家命令入队、Operate 轮询、Walk/Run 服务端处理、周边广播、客户端 PacketQ、Actor 消息队列、动作帧推进和格坐标提交串起主要链路。仍未完全解释客户端发起本地玩家移动命令的全部入口、`_MSG_GOOD/_MSG_FAIL` 的解析/重试行为，以及完整渲染调用链中的相机滚动与角色偏移合成。因此移动链路的主干已有源码证据，但尚不能声称整个客户端运动系统已完整理解或已在 Android 实现。

---

## 2026-12-11 追加分析：本地玩家输入、乐观移动动画与格坐标校正

**源码基线：** legend176/LegendOfMir2_VC，commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮逐段读取 GameProcess/Actor.cpp 的本地角色输入、CMyHero::SetMotionState()、UpdateMotionState()、UpdateMove() 和 CheckMyPostion/AdjustMyPostion 周边代码，并与 GameProc.cpp 消息处理入口交叉核对。

### 1. 本地移动不是等待服务端确认后才播放，而是先行启动动作

- CMyHero::SetMotionState() 在步行/跑步分支中先调用 SendActMsg(CM_WALK/CM_RUN,...)；随后立即设置 m_bMotionLock、m_bInputLock，保存旧坐标/旧方向，设置本地动作帧和移动速度，并调用地图滚动逻辑。
- 因此原版操作者本地采用一种**乐观预测式表现**：输入触发后立即播放移动动画并锁住进一步输入，不是先等待 _MSG_GOOD 才开始移动。周边其他玩家则通过服务器广播的 SM_WALK/SM_RUN 驱动 Actor 动画。
- 本轮尚未在客户端代码中完整定位 _MSG_GOOD/_MSG_FAIL 的具体解码/回滚处理；不能把本地动作锁的解除或位置校正直接等同于收到某一种响应包。

### 2. 客户端先做路径预检，但服务端仍是最终地图规则执行者

- 本地跑步输入在非骑乘状态下先检查目标方向连续第 1、2 格是否可走；两格均可走才发 CM_RUN，否则退化为一格 CM_WALK。骑乘跑步检查第 1、2、3 格；不满足三格条件时尝试一格骑行步行。
- 本地步行还会检查前方门状态，必要时先发送开门请求；随后发送移动命令。
- 这只是客户端预测/预检，服务端仍会独立检查 CanMove、对象占位和跑步跨格规则。客户端预检不能替代服务端验证。

### 3. 动作帧结束时的逻辑坐标提交与校正

- CMyHero::UpdateMove() 只在移动动作帧达到 m_dwEndFrame - m_bMoveNextFrmCnt 阈值时调用一次 SetMoved()，随后标记 m_bIsMoved，防止同一动作重复提交。
- 动作帧到末尾后，在输入锁解除/动作锁允许的条件下，清除移动速度与像素偏移，并调用 CheckMyPostion()；若检查失败则调用 AdjustMyPostion()。这证明原版存在移动完成后的格位置核验/调整路径。
- 普通步行/跑步的动作收尾还会结合 m_bMotionLock 与 m_bInputLock 状态决定何时清锁、何时允许下一次动作；不能简单按固定毫秒数清除所有锁。

### 4. 对 Android 复刻的修订建议

1. 本地摇杆可以采用预测动画，降低输入延迟；但必须保存移动前格坐标和目标格，提供服务端/Mock 权威结果的确认、拒绝与校正状态。
2. 预测移动与实体广播必须区分：本地玩家自己的命令响应不等于周边 Actor 的 SM_WALK/SM_RUN。
3. 动作结束时要做目标格一致性校验；失败时停止当前插值并回到权威格，不能让角色永久停在视觉位置与逻辑位置不一致的状态。
4. 连续摇杆输入应在当前动作/输入锁解除后再生成下一条格移动意图；可缓冲最新方向，但不应在每个触摸事件里无节制地发送网络包。

### 5. 证据边界

本轮补齐了客户端本地输入到 CM_WALK/CM_RUN 发送、即时动作预测、格坐标提交和动作结束校正的主路径。_MSG_GOOD/_MSG_FAIL 的准确协议映射、响应时序以及拒绝时如何恢复仍未完整定位；该缺口保留为后续专项，不作推断。本轮只增加大文件专项分析记录，不增加唯一文件阅读数，也不更改常规审计 JSON 的理解标记。

---

## 2026-12-11 追加分析：GOOD/FAIL 移动确认协议与位置回滚；修正相机校验解释

**源码基线：** legend176/LegendOfMir2_VC，commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。新增核对 ClientSocket.cpp 的 FD_READ、GameProc.cpp 的 OnMessageReceive/OnSocketMessageRecieve/OnProcPacketNotEncode、Actor.cpp 的 SetOldPosition/CheckMyPostion/AdjustMyPostion。

### 1. 移动成功/失败响应已经找到明确入口

- CGameProcess::OnMessageReceive() 按 `!` 切分协议帧，逐条调用 OnSocketMessageRecieve()；若消息未完整到达，会把未完成尾部留给下一次接收拼接。
- OnSocketMessageRecieve() 对首字符为 `+` 的非编码消息走 OnProcPacketNotEncode()，而不是解码成 _TDEFAULTMESSAGE。
- OnProcPacketNotEncode() 识别 GOOD 与 FAIL：GOOD 清除本地玩家 m_bMotionLock；FAIL 调用 CMyHero::SetOldPosition()。
- SetOldPosition() 恢复 m_wOldPosX/m_wOldPosY/m_bOldDir，切回站立或骑马站立动作，调用 AdjustMyPostion()，随后同时清除 m_bMotionLock 和 m_bInputLock。由此确认失败响应具备明确的位置回滚和输入解锁路径。
- 本轮定位到的是客户端处理逻辑。服务端发送 GOOD/FAIL 的完整条件、具体网络时序，以及连续多个移动响应是否可能乱序，仍需结合服务端发送点和消息序号机制继续核验。

### 2. 一个必须纠正的前述解释：CheckMyPostion 不是服务端位置校验

- CheckMyPostion() 比较玩家逻辑坐标与地图视口起始格加上角色屏幕中心偏移，检查的是角色是否仍处于地图视口预期锚点位置。
- AdjustMyPostion() 通过 SetStartViewTile() 将地图视口重新定位到角色格坐标附近，并调用 LoadNewMapBuffer()。
- 因此这两个函数属于**相机/地图视口锚点同步**，不能称为服务端权威格坐标验证，也不能据此推断它会校验碰撞或回滚服务器拒绝的移动。真正的移动失败回滚是 OnProcPacketNotEncode(FAIL) -> SetOldPosition()。
- 之前把 CheckMyPostion/AdjustMyPostion 描述成一般性的移动位置核验/校正，语义不够准确；本节明确修正该表述。

### 3. Socket 接收与游戏逻辑处理分层

- ClientSocket 的 FD_READ 读取当前可用字节，将游戏过程数据放入 PacketQ；GameProc 的主循环取出数据，交给 OnMessageReceive() 解析协议帧。
- OnMessageReceive() 处理 `#...!` 帧边界和可能跨 socket read 的残留数据；收到 `+GOOD`/`+FAIL` 这类非编码控制消息时走专门分支。
- 普通实体消息则构造成 PACKETMSG，放入 m_xWaitPacketQueue；后续 ProcessPacket() 再按 nRecog 分配到本地 Hero 或其他 Actor 的动作队列。
- 由此可区分两条消息路径：本地玩家控制确认（GOOD/FAIL）直接改变本地锁/回滚；实体动作广播（例如 SM_WALK/SM_RUN）进入 Actor 消息队列并驱动动作帧。

### 4. Android 复刻约束更新

1. 将本地移动响应作为独立控制消息处理，不要把 GOOD/FAIL 混入普通 Actor 动画队列。
2. GOOD 只解除源码中明确解除的 motion lock；仍需核对 input lock 在正常动作收尾中的释放时机，不要擅自把 GOOD 解释为所有锁都解除。
3. FAIL 必须恢复移动前逻辑格和方向，切回正确站立动作，并同步相机锚点；同时释放输入/动作锁，防止摇杆卡死。
4. 相机锚点校正与服务器移动拒绝回滚应实现为两个不同操作：前者调整 viewport，后者恢复角色权威逻辑状态。
5. 网络层应保留帧边界和残留字节处理能力；TCP read 边界不等于游戏协议消息边界。

### 5. 尚待核验

- 服务端具体在哪些移动分支发送 `+GOOD` / `+FAIL`，是否所有 CM_WALK/CM_RUN 都有响应。
- `GOOD` 解除 m_bMotionLock 后，m_bInputLock 由哪个动作完成分支释放；是否存在响应丢失导致本地锁超时路径。
- FD_READ 读取循环对 recv 返回 0 或 SOCKET_ERROR 的处理是否健壮；当前片段没有看到错误分支，需结合窗口消息/断线处理继续检查。
- SendPacket() 直接调用 send()，本轮未核验部分发送、WSAEWOULDBLOCK 与发送缓冲区生命周期；不能据当前片段宣称网络写路径可靠。


## 2026-12-11 补充：主角正常移动的双锁释放时序（Actor.cpp 4855–4953、5097–5285）

本轮固定读取源码基线 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，复核完整 `LegendOfMir2_Client/GameProcess/Actor.cpp`（6163行，blob `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`），重点追踪 `CMyHero::UpdateMotionState` 与 `CMyHero::UpdateMove`：

1. 本地 WALK/RUN 输入在 `SetMotionState()` 中发送 `CM_WALK/CM_RUN` 后，同时置 `m_bMotionLock` 和 `m_bInputLock`。两把锁职责不同，不能合并成一个“移动中”布尔值。
2. 主角动作状态更新中，`m_dwMotionLockTime > _MOTION_LOCKTIME` 时只清 `m_bMotionLock`；紧邻源码中的 `SetOldPosition()` 调用仍是注释，不能把该超时路径描述为自动回滚。
3. 普通 WALK/HORSEWALK/RUN/HORSERUN 动作到达末帧时，只有 `!m_bMotionLock && m_bInputLock` 才进入收尾：清 `m_bInputLock`、清移动像素/瓦片偏移、提交地图移动缓冲、切回对应站立动作并检查视口锚点。因此正常路径是**服务器 GOOD 先解除动作锁（或动作锁计时器超时解除），动画走到末帧后再解除输入锁**。如果动画先到末帧而动作锁仍在，源码将帧保持在末帧前一帧等待，不会提前解输入锁。
4. `FAIL` 路径不同：`SetOldPosition()` 恢复旧格坐标/方向并直接同时清除两把锁。Android 应区分正常成功收尾与拒绝回滚。
5. `m_bInputLock` 也用于受击、冲锋/后退等动作，不只是本地摇杆移动；移植时应按动作状态机处理，避免一个通用定时器错误地提前解锁。
6. **新确认的高可信代码疑点**：RUN/HORSERUN 收尾调用 `SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二个参数重复使用 X 偏移而不是 Y（同一函数 WALK 分支传入 X、Y）。需验证是否为原版缺陷及其对纵向/斜向跑步地图缓存平移的影响；先列为静态疑点，不宣称已复现画面故障。

### 对 Android 移植的直接约束

- 将 `motionLock` 与 `inputLock` 分开建模。
- GOOD 只对应解除 motion lock；动作帧完成条件满足后，才按 WALK/RUN 状态收尾并解除 input lock。
- FAIL 执行旧坐标/方向回滚、站立状态恢复和两锁释放。
- 对动作锁超时仅按源码证据解除 motion lock；不可擅自添加位置回滚。
- 为 RUN/HORSERUN 地图缓存平移加入八方向、普通跑步/骑马跑步的差分测试，特别检查纵向偏移参数。

本补充是已完整阅读并标记理解的 `Actor.cpp` 的专项二次核验，不增加常规唯一文件阅读数或理解数；常规审计计数保持不变。


### RUN/HORSERUN 缓冲偏移疑点的签名核验

继续读取同一源码基线下的 `MapHandler.h`（blob `def62b22cc33f092a03b9e2e9be2d1be6469a902`）和 `MapHandler.cpp`（blob `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`）：函数签名明确为 `SetMovedTileBuffer(SHORT shMovedTileX, SHORT shMovedTileY)`，实现分别执行 `m_shStartViewTileX += shMovedTileX` 与 `m_shStartViewTileY += shMovedTileY`。因此 Actor.cpp 的 RUN/HORSERUN 第二实参重复传 X 已不只是命名猜测，而是与被调函数的 Y 参数及其实际更新字段直接冲突。仍需通过八方向跑步验证其画面/缓存影响，故结论是**已确认参数传递错误，运行时影响待实测**。


## 2026-12-11 继续核验：图形初始化、服务端方向移动与玩家命令队列

本轮按固定源码基线 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，重新读取三个待深化文件中的关键函数。以下是定点函数核验，不代表已完成三个超大文件的全部理解；常规审计理解数仍保持 344/347。

### 1. WHDXGraphic.cpp：DirectDraw / Direct3D 初始化链

- `CWHDXGraphicWindow::Create()`：先创建 Win32 窗口、设置窗口模式，再调用 `DirectDrawEnumerateEx` 枚举设备，随后调用 `CreateDXG()`；成功后设置 `m_bIsWindowReady` 并创建默认字体。
- `CreateDXG()`：按选定设备调用 `DirectDrawCreateEx(IID_IDirectDraw7)`；窗口模式设 `DDSCL_NORMAL`，全屏模式设独占/全屏协作级别并设置显示模式；创建主/后备表面；可选查询 Direct3D7、创建 D3D 设备、设置 viewport 和创建 Z-buffer；最后初始化位掩码信息与 3D 设备对象。
- `CreatePrimarySurface()`：窗口模式分别创建 primary front surface 与指定宽高的 offscreen back surface；全屏模式创建带 flip/complex 标志的 primary surface，再取得 attached backbuffer。此处明确了客户端传统 2D/3D 绘制的表面依赖。
- **确认的初始化错误**：`CreateDXG()` 使用 `if ( FAILED(hr == CreatePrimarySurface()) )`。比较运算先把 HRESULT 比较成 bool，传给 `FAILED` 后不再检查真正的 HRESULT；0/1 都不是失败 HRESULT，因此 primary surface 创建失败可能被错误地当作成功继续执行。应检查 `FAILED(hr = CreatePrimarySurface())`。
- `Create()` 中把 `SUCCEEDED(DirectDrawEnumerateEx(...))` 和 `SUCCEEDED(CreateDXG())` 的布尔结果赋给 HRESULT 变量；`ResetDXG()` 也把 `FAILED(CreateDXG())` 的布尔结果赋给 HRESULT。当前条件分支仍按 0/1 工作，但丢失了原始 HRESULT，诊断信息不足。与上一个主表面检查错误区分：这些属于错误码保留/可诊断性问题，不宜描述成同等严重的逻辑失效。
- 本轮只核验初始化与表面建立链；设备丢失恢复、present/blit、lock/unlock 和资源释放的全路径仍待补读。

### 2. ObjectEngine.cpp：方向坐标、走跑校验与可见广播

- `GetNextPosition()`：按八方向与距离计算目标格，并在最终位置未变化时返回 FALSE。核对八方向分支发现 **DR_UPRIGHT 与 DR_DOWNLEFT 的边界条件和坐标增量方向相反**：
  - DR_UPRIGHT 实际执行 `x += distance; y -= distance`，但检查的是 `x > distance-1` 与 `y < height-distance`；按坐标边界语义，前者应检查右边界、后者应检查上边界。
  - DR_DOWNLEFT 实际执行 `x -= distance; y += distance`，但检查的是 `x < width-distance` 与 `y > distance-1`；按坐标边界语义，前者应检查左边界、后者应检查下边界。
  - 这是函数内部条件/增量不一致的静态缺陷候选。尚未证明该 helper 在实际业务路径中的调用频率，也未做边界地图运行测试；不能声称已复现越界或移动失败。
- `WalkTo()` 先由 `WalkNextPos()` 求相邻格，再进入 `WalkXY()`。后者先检查门事件并在需要时发 `RM_DOOROPEN`，再检查 `CanMove` 与 `MoveToMovingObject`；成功时广播 `RM_WALK`，随后更新逻辑坐标/方向。
- `RunTo()` 普通角色逐格检查 2 格，骑马角色检查 3 格；任一中间格 `CanMove` 失败即拒绝整次跑步，全部通过后调用 `RunXY()`。与走路不同，`RunXY()` 通过 `MoveToMovingObject` 检查最终移动，再广播 `RM_RUN` 并更新坐标/方向；此路径没有 WalkXY 中的门事件处理。
- `AddRefMsg()` 以角色当前格为中心扫描 X/Y 各 12 格范围，缓存附近移动对象；缓存有效期由 `_CACHE_TICK=500ms` 控制，复用缓存时再以 X/Y 各不超过 11 格筛选，并向可见的人类对象加入处理消息。
- `SpaceMove()` 成功移除旧地图对象后，清空旧可见对象列表，替换地图和坐标，重新加入对象；成功后向自身队列加入清理对象/切换地图消息，并广播 `RM_SPACEMOVE_SHOW`。

### 3. ObjectPlayer.cpp：命令队列与 GOOD/FAIL 响应

- `CPlayerObject::Operate()` 先处理事件传送与基础 `Run()`，再处理延迟队列 `m_DelayProcessQ`，最后处理即时队列 `m_ProcessQ`。
- 即时队列中 `CM_WALK` 调 `WalkTo(dir)`，`CM_RUN` 调 `RunTo(dir)`；角色存活且移动函数成功则准备 `+GOOD/`，否则准备 `+FAIL/`，随后附加 `GetTickCount()` 并调用 `SendSocket`。
- 这确认了服务端移动确认是在对应移动处理之后发出；死亡角色的走/跑请求直接走 FAIL 分支。
- 队列 Pop 周围的 `EnterCriticalSection/LeaveCriticalSection` 仍为注释状态；是否构成实际并发风险需结合生产者线程、队列实现和调度路径继续核验，不能仅凭本函数断言必然发生数据竞争。

### 本轮未完成项

- 尚未完成 WHDXGraphic.cpp 的设备丢失恢复、Present/Blt、Lock/Unlock 与释放路径。
- 尚未追完 GetNextPosition 的所有调用点，也未做八方向边界运行测试。
- 尚未把 ObjectPlayer 的消息生产线程、队列实现、GameSvr 主循环与发送队列消费端完整闭环。
- 本轮为三个已标记待理解文件的定点深入阅读；不更新常规审计理解标记，不把定点片段冒充整文件完全理解。


## 2026-12-11 复核更正：ObjectEngine::GetNextPosition 的调用场景与方向边界

固定源码基线 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，重新读取 `ObjectEngine.cpp` 第 876 行附近的四参数 `CCharObject::GetNextPosition(int nSX, int nSY, int nDir, int nDistance, int& nX, int& nY)`，并核验其调用点：

- 文件内已定位到该四参数重载的实际调用点为 `MagPassThroughMagic()`（约第 2569 行），用于沿魔法穿透方向逐格推进起点并检查沿途对象；因此不能把它描述成通用寻路主循环或普通角色 WALK/RUN 的直接移动入口。
- `DR_UPRIGHT` 分支执行 `nX += nDistance; nY -= nDistance;`，但边界判断却要求 `nX > nDistance - 1` 且 `nY < height - nDistance`。按坐标增量，正确的边界方向应分别限制右边界与上边界，即 X 应小于宽度减距离，Y 应大于距离减一。
- `DR_DOWNLEFT` 分支执行 `nX -= nDistance; nY += nDistance;`，但边界判断却要求 X 小于宽度减距离、Y 大于距离减一；这与左/下方向增量相反。
- 因此，前述“DR_UPRIGHT / DR_DOWNLEFT 条件与坐标增量方向不匹配”的静态疑点经完整函数与调用点复核后仍成立；影响范围应限定为调用此重载的魔法穿透路径。普通走跑使用 `WalkNextPos/RunTo` 等独立逻辑，不能由此推断其边界移动同样有错。
- 本轮仅确认静态条件错误及已找到的调用场景；尚未构造边界坐标/地图实测，实际是否造成魔法穿透提前终止或越界仍待测试。

本补充是对前一轮定点分析的范围修正：此前将该调用泛称为路径循环不够准确，现明确为魔法穿透逐格追踪。常规唯一文件阅读/理解计数不变。


## 2026-12-11 继续专项：WHDXGraphic.cpp 设备重置、表面恢复与释放路径

固定源码基线 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad，继续读取 WHDXGraphic.cpp 的 OnSysKeyDown、ResetDXG、DestroyDXGObjects、CreateDXG、CreatePrimarySurface、Present、RestoreSurfaces 及绘图 Lock/Unlock 片段。文件 blob：4e5c144e0f6e4723ff04b7af0a52777b4799f38e。

### 已确认的生命周期关系

- Alt+Enter (WM_SYSKEYDOWN/VK_RETURN) 先将窗口 ready 标志清 FALSE，失效 Direct3D/WIL 纹理缓存并销毁 WIL 纹理；随后调用 ResetDXG 在窗口/全屏模式间切换，最后恢复 Direct3D 纹理并将 ready 置 TRUE。
- ResetDXG 的正常顺序是 DestroyDXGObjects -> 更新尺寸/模式 -> CreateDXG -> CreateDefFont。相同设备模式、分辨率和 BPP 会直接返回 E_FAIL。
- 窗口模式使用 primary front surface + offscreen back surface；全屏模式使用带 flip/complex 的 primary surface 并取得 attached backbuffer。D3D device 创建在 backbuffer 上，Z-buffer 可选附着到 backbuffer。
- Present 当前实际使用 front->Blt(backbuffer)，Flip 路径被注释。遇到 DDERR_SURFACELOST 时分别调用 front/back Restore，但不检查 Restore 返回值；本次 Present 仍以原始 Blt 的 hr 返回（因为之后只对 DDERR_WASSTILLDRAWING 做循环判断）。因此调用方必须处理 surface-lost 并在资源恢复后重新绘制/Present；不能认为 Present 已在本函数内可靠恢复成功。
- RestoreSurfaces() 另有独立实现：检查 m_pDD 后调用 RestoreAllSurfaces，并正确传播失败 HRESULT。

### 新确认的高风险清理问题 / 待验证项

- DestroyDXGObjects() 在检查 m_pDD 是否为空之前，若当前模式为全屏就先调用 m_pDD->RestoreDisplayMode()。若初始化中途失败、对象已部分清理或重复清理时 m_pDD 为 NULL，此处存在空指针解引用路径。当前是静态控制流确认，是否可达取决于生命周期调用顺序。
- CreateDXG() 在多个中间步骤失败时直接 return E_FAIL（协作级别、显示模式、表面、D3D interface/device、viewport、ZBuffer）；Create() / ResetDXG() 的失败分支没有在本函数内统一回收已经创建的部分 COM 对象。需要结合调用者退出/重试路径确认泄漏是否实际发生；现阶段记为部分初始化失败清理不完整风险。
- CreatePrimarySurface() 创建 front/back surface 或 clipper 的中途失败会留下先前成功创建的成员对象；某些失败分支只 Release clipper 而没有将成员指针置 NULL。后续 DestroyDXGObjects 若可靠执行可回收部分资源，但其 fullscreen/null 检查顺序使异常路径仍需谨慎验证。
- Present() 对两个 Restore() 调用均未检查 HRESULT；如果恢复失败，返回的仍是最初 Blt 的 DDERR_SURFACELOST。上层需要明确处理，而不能仅依赖本函数的 Restore 调用。

### 直接影响 Android 移植的架构结论

Android 不应照搬 DirectDraw COM 对象，但需保留其生命周期语义：窗口/Surface 尺寸变化或前后台切换时暂停提交帧、使 GPU 纹理/缓冲资源失效、重建渲染目标和纹理缓存、恢复 ready 状态；任何重建中途失败都必须可回滚或进入明确错误状态，不能继续使用半初始化资源。帧提交失败应区分 surface/context lost 与普通绘制失败，并由上层安排重建后重绘。

本轮属于 WHDXGraphic.cpp 的分段专项深入，不将该文件标记为整文件完全理解；常规审计仍 347/347 源码已读、344/347 源码已理解。


## 2026-12-11 继续专项：角色消息队列生产端与消费端锁保护核验

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

核验文件及 Blob：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，Blob `528852b610026b1a718c7427f510c9d2015885a8`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，Blob `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。

### 生产端

- `CCharObject::AddProcess()`（ObjectEngine.cpp 约1067行）分配并填充 `_TPROCESSMSG`，设置 `dwDeliveryTime=0`，最终调用 `m_ProcessQ.PushQ()`。
- `CCharObject::AddDelayProcess()`（约1104行）同样构造消息，设置 `dwDeliveryTime=GetTickCount()+nDelay`，最终调用 `m_DelayProcessQ.PushQ()`。
- 两个函数入口和出口处的 `EnterCriticalSection(&m_cs)` / `LeaveCriticalSection(&m_cs)` 均为注释代码。即这两个生产路径没有通过该对象临界区显式保护队列 PushQ。
- `AddRefMsg()` 会遍历可见对象并调用目标角色的 `AddProcess()`，因此消息生产者不局限于目标角色自身的 Operate 调用栈；具体由哪些线程触发，仍需继续追调用者和调度循环。

### 消费端

- `CPlayerObject::Operate()`（ObjectPlayer.cpp 约2118行）先读取延迟队列数量并 PopQ；未到投递时间的消息会重新 PushQ，已到期消息则分派处理并 delete。
- 随后读取即时队列数量，并循环 PopQ 分派消息；该 PopQ 周围的 `EnterCriticalSection(&m_cs)` / `LeaveCriticalSection(&m_cs)` 也为注释代码。
- 走/跑请求在即时队列分派分支处理：调用 `WalkTo/RunTo`，按结果准备 `+GOOD/` 或 `+FAIL/`，然后通过发送路径返回客户端。

### 当前可以下的结论与边界

- 已有源码证据证明：队列 PushQ 生产路径与 PopQ 消费路径周围原本预留的同一对象临界区调用均被注释。不能再只描述为消费端缺少锁。
- 这构成明确的并发审查风险，但**尚不能直接断言已发生数据竞争或队列损坏**：还需要检查 `PushQ/PopQ/GetCount` 的队列实现是否自带同步、Operate 的执行线程、AddProcess/AddDelayProcess 的全部调用线程及对象销毁时序。
- 延迟队列在 Operate 中存在 Pop 后按时间条件重新 Push 的行为；若队列非线程安全且生产者并发写入，风险不只涉及即时移动消息，也可能影响延迟消息的重排。
- `SendSocket()` 的网络发送缓冲区和 Overlapped 生命周期属于另一条异步 I/O 所有权问题，不能与本次队列锁问题混为一谈；后续应独立追查。

本次为跨两个大文件的定点专项补读，不将两个文件标记为整文件完全理解，不改变常规审计计数（425/495 阅读、422/495 理解）。


## 2026-12-11 专项更正：CWHQueue 实际提供 PushQ/PopQ 内部互斥

对上一节队列并发风险结论进行必要更正。固定源码基线仍为 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验文件：
- `LegendOfMir2_Server/Def/Queue.h`，Blob `bfaeba74c3e6903312b8b3730527319302050da3`。
- `LegendOfMir2_Server/Def/_OrzEx/queue.h`，Blob `9d34c0a7bb518389294f7b7ab9ba77e10318002a`。
- `LegendOfMir2_Server/Def/_OrzEx/syncobj.h`，Blob `e251277431d16eb46cd2b564358b3f28acaae03a`。
- `LegendOfMir2_Server/Def/_OrzEx/syncobj.cpp`，Blob `d791a9f56470788003789c3561a78299b091ade2`。
- `LegendOfMir2_Server/Def/_OrzEx/list.h`，Blob `bb4eafda14cf29f05624fc48be8ce86725e818c4`。

### 已确认的实际同步实现

- `ObjectEngine.h` 将 `m_ProcessQ` 与 `m_DelayProcessQ` 声明为 `CWHQueue`。
- 服务端 `Def/Queue.h` 的 `CWHQueue` 继承 `CQueue<BYTE>` 与 `CIntLock`。
- `CWHQueue::PushQ()` 执行 `Lock(); Enqueue(); Unlock();`；`PopQ()` 执行 `Lock(); Dequeue(); Unlock();`。所以此前仅凭调用点外围的 m_cs 临界区代码被注释，就推断队列 PushQ/PopQ 无锁，是错误的。此处已明确撤回。
- `CIntLock` 是 `CCriticalSection` 的 typedef；其构造/析构分别调用 `InitializeCriticalSection` / `DeleteCriticalSection`，Lock/Unlock 分别调用 `EnterCriticalSection` / `LeaveCriticalSection`。
- 因此普通 `PushQ/PopQ` 的链表结构修改由队列自身的临界区保护。Windows 临界区为同进程线程间互斥机制；Microsoft 文档说明同一线程可递归进入，需对应次数 Leave。参考 Microsoft Learn: Critical Section Objects。

### 仍然存在的精确审查点

- `CWHQueue` 没有覆写 `GetCount()`；该方法继承自 `CList<T>`，直接返回普通整型成员 `m_nCount`，没有获取 CWHQueue 的锁。
- `CPlayerObject::Operate()` 在调用 `m_DelayProcessQ.GetCount()` 与 `m_ProcessQ.GetCount()` 时，没有先显式调用 `Lock()`。因此若此时有其他线程执行 PushQ/PopQ 并修改 m_nCount，读取与写入之间没有共同锁保护，存在真实的数据竞争候选；是否在运行时触发仍取决于线程调度与并发调用路径。
- 即时队列和延迟队列的 PopQ/PushQ 本身均通过 CWHQueue 内部锁保护；应把风险限定为 GetCount 等未加锁的继承读取接口，以及对象销毁/清空时的生命周期同步，而不是泛称整个队列没有锁。
- `CWHQueue::~CWHQueue()` 在析构体内直接调用继承的 `ClearAll()`，该清空过程本身不取锁。通常对象析构应保证没有并发使用者；仍需核验角色回收与工作线程退出顺序，不能直接认定存在析构竞争。
- `CWHQueue::PushQ/PopQ` 使用手工 Lock/Unlock 而非 RAII；当前底层 Enqueue/Dequeue 正常路径无显式异常处理。异常安全性需按项目异常模型评估，不把它直接等同于已发生死锁。

### 修正后的结论

原结论“生产端和消费端均没有显式同步，因此队列本身可能被并发破坏”不成立，予以撤回。更准确的结论是：队列入队/出队已有包装锁；Operate 对队列计数的读取没有同一锁保护，可能与并发计数修改构成数据竞争，需追踪真实线程关系与运行时行为。常规审计数字不变。


## 2026-12-11 专项续查：队列计数读取与用户调度入口

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验：
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`，Blob `47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `LegendOfMir2_Server/GameSvr/MainWndProc.cpp`，Blob `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，固定基线文件；重点复核 `CPlayerObject::Operate()`。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h`，Blob `93a6a31cc18694a03dd99c8defea681f3b96d09d`。

### 新确认的调用关系

- `CUserInfo::Operate()` 每次先按 `m_dwSearchTime/m_dwSearchTick` 检查是否执行 `SearchViewRange()`；必要时更新昼夜状态并向角色队列 `AddProcess(RM_DAYCHANGING,...)`；随后无条件调用 `m_pxPlayerObject->Operate()`。
- `CPlayerObject::Operate()` 的延迟队列和即时队列处理都先调用各自 `GetCount()` 取快照，再按该数量循环 PopQ。
- `MainWndProc.cpp` 的服务启动命令创建 `InitializingServer` 线程；该线程负责加载地图数据并连接 DB Server。此证据只证明初始化线程存在，不证明它就是角色 Operate 的调度线程。
- 目前在 GameSvr 目录已定位到 UserInfo.cpp 与服务端窗口消息分发入口，但尚未找到稳定、完整的所有用户 Operate 调用者/调度循环。不能据此宣称 GetCount 数据竞争已在运行时成立。

### 并发结论细化

- 队列 PushQ/PopQ 由 CWHQueue 内部临界区保护，这是已确认事实。
- `GetCount()` 继承自 CList，读取普通 `m_nCount` 时不加锁；`Operate()` 在调用前也没有围绕该读取持有 CWHQueue 的同一把锁。故若任何其他线程同时对队列 PushQ/PopQ，则存在计数读取与写入的数据竞争候选，并且 nCount 快照还可能与随后实际可 Pop 数量变化不一致。
- 当前未证明这种并发调用实际发生：还缺少所有 CUserInfo::Operate 调用点、用户对象调度循环、服务停止/回收与析构顺序的闭环证据。
- 这项专项研究只补充函数级证据，不修改常规阅读/理解审计状态。


## 2026-12-11 专项续查：角色 Operate 的实际执行循环

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验文件：
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp`，Blob `9fc896a8d16b56caf85c913d4971c69667b1e46a`。
- `LegendOfMir2_Server/GameSvr/MainWndProc.cpp`，Blob `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`，Blob `47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `LegendOfMir2_Server/GameSvr/Global.h`，Blob `c81a2afa5beb627ee6ee1c01a63315ac58206f40`；`Global.cpp`，Blob `9243d4080a89eda83695944b173e6a761935ee94`。

### 新确认的执行模型

- `ProcessUserHuman(LPVOID)` 是独立的线程入口函数：主体是持续循环；当 `g_fTerminated` 为真时遍历 `g_xUserInfoList`，逐个调用 `CloseUserHuman()`、移除节点并退出；正常运行时遍历用户列表，对 `USERMODE_PLAYGAME` 用户调用 `pUserInfo->Operate()`；每轮末尾执行 `SleepEx(1, TRUE)`。
- 因此，角色处理并非只在 UI 主窗口消息循环中顺带执行；至少存在一个专门负责用户角色更新的循环线程入口。这一发现补上了之前调用链缺失的关键一环。
- `CUserInfo::Operate()` 调用 `CPlayerObject::Operate()`；后者执行两个队列的 `GetCount()` 快照和 PopQ 消费。
- `MainWndProc.cpp` 的 `InitializingServer` 只负责地图加载、管理命令初始化和连接 DB Server；目前不能把它误认为 `ProcessUserHuman` 的创建者。已确认主窗口启动流程创建 InitializingServer，但 ProcessUserHuman 的创建位置尚未定位。

### 并发风险结论更新

- 现已确认消费者路径：`ProcessUserHuman` 循环线程 -> `CUserInfo::Operate` -> `CPlayerObject::Operate` -> `GetCount/PopQ`。
- `PushQ/PopQ` 的链表操作仍由 CWHQueue 内部临界区保护。
- 由于 `ProcessUserHuman` 是专用循环线程，而 `AddProcess` 的生产者可能来自网络消息处理、门/服务线程或其他角色事件，GetCount 未锁读与 PushQ/PopQ 的写操作是否并发仍需查明各生产者线程归属。当前证据加强了“存在跨线程并发可能”的理由，但仍不足以断言已发生数据竞争。
- 停服路径在该循环线程内调用 `CloseUserHuman()` 后移除用户列表节点；仍需确认该线程退出后谁负责释放 `CUserInfo/CPlayerObject` 静态数组槽位，以及列表操作是否有外部锁。
- 本次发现补全了执行循环，不代表已定位线程创建点或对象销毁闭环。常规审计计数不变。


## 2026-12-11 专项续查：IOCP 网络生产者与角色队列消费者闭环

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验文件及 Blob：
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `LegendOfMir2_Server/Def/List.h`：`5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`。

### 队列生产者证据链

- `ServerWorkerThread()` 通过 `GetQueuedCompletionStatus()` 获取 IOCP 完成包。
- 处理 `GM_DATA` 时，检查用户模式和 socket 后调用 `pUserInfo->ProcessUserMessage(...)`。
- `CUserInfo::ProcessUserMessage()` 对 CM_WALK、CM_RUN、CM_TURN、CM_SAY、CM_SPELL、拾取/丢弃/装备等客户端命令调用 `m_pxPlayerObject->AddProcess(...)`。
- `CPlayerObject::AddProcess()` 将消息写入即时处理队列（普通 AddProcess 路径）；延迟消息由 AddDelayProcess 写入延迟队列。
- 消费者路径为 `ProcessUserHuman()` 循环 -> `CUserInfo::Operate()` -> `CPlayerObject::Operate()` -> `GetCount()/PopQ()`。

因此，源码明确给出了 IOCP 网络处理路径作为角色消息生产者、专门用户处理循环作为消费者的架构关系。若两类线程按各自入口并行运行，则队列 PushQ/PopQ 由 CWHQueue 内部锁保护，但 GetCount() 读取普通 m_nCount 不使用该锁，存在真实的跨线程数据竞争条件。由于本轮尚未定位 ProcessUserHuman 与 ServerWorkerThread 的创建代码/线程数量配置，结论仍写作“代码结构具备并发条件、风险高度具体”，不虚称已运行复现。

### 额外观察：用户列表同步

- `ProcessUserHuman()` 遍历 `g_xUserInfoList` 并调用用户 Operate。
- `ServerWorkerThread()` 在 Gate 断连完成包（dwBytesTransferred==0）处理中遍历同一列表，按 Gate 指针匹配用户后调用 `RemoveNode()`。
- `SockMsg_GateComm.cpp` 的 IOCP GM_OPEN 路径通过 `CGateInfo::OpenNewUser()` 将用户节点加入登录列表；登录流程完成后 `ProcessLogin.cpp` 又把用户节点加入 `g_xUserInfoList`。
- `Def/List.h` 的 CWHList 模板实现中，AddNewNode/RemoveNode 周围的 EnterCriticalSection/LeaveCriticalSection 均为注释状态；GetHead/GetNext/GetCount 直接读链表字段。因此如果这些调用确实经由该头文件模板实例化，跨线程遍历与 RemoveNode/AddNewNode 存在更广泛的链表并发风险候选。
- 仍需核对 List.cpp 的模板实现是否参与实际实例化、工程编译单元选择、列表实例类型与所有列表锁策略；本条先作为待核实风险记录，不下最终缺陷定论。

### 本轮未闭环事项

- `ProcessUserHuman`、`ServerWorkerThread`、`AcceptThread`、`ProcessLogin` 的创建点和数量配置。
- CWHList 实际编译/实例化实现路径，以及用户列表迭代和删除之间的同步协议。
- 用户下线后 CloseUserHuman、PlayerObject 槽位回收与可能正在执行的 Operate 之间的生命周期保护。
- 本轮没有完整阅读审计文件，不增加常规阅读/理解统计。


## 2026-12-11 专项续查：用户槽位分配与角色循环列表迭代

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验文件及 Blob：
- `LegendOfMir2_Server/Def/StaticArray.h`：`0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`。
- `LegendOfMir2_Server/GameSvr/Global.cpp`：`9243d4080a89eda83695944b173e6a761935ee94`。
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp`：`9fc896a8d16b56caf85c913d4971c69667b1e46a`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`。

### 新发现一：CStaticArray::GetFreeKey 的游标越界风险

- `Global.cpp` 定义 `g_xUserInfoArr(10000)` 与 `g_xPlayerObjectArr(10000)`。
- `StaticArray.h` 的 `GetFreeKey()` 在找到空槽后仅执行 `m_nCursor++`，没有对数组容量取模或限制游标上界。
- 当游标已超过数组长度、数组之后又处于全满状态时，第二轮循环条件为 `nFind < m_nCursor`，可能访问 `m_pElements[m_nSize]`，构成越界读取候选。
- 可达示例：游标先达到容量；列表满时一次扫描返回 -1；随后某个较低下标槽位释放并再次成功分配，游标递增到容量+1；若数组再次全满，下一次扫描会访问下标等于容量的位置。
- 这是静态控制流证明的边界缺陷候选；尚未进行服务端运行时复现。需检查调用方是否可能在容量耗尽/槽位反复释放重用时触发，以及是否存在其他构建版本修正。

### 新发现二：ProcessUserHuman 的 Gate 列表迭代器来源错误

- `ProcessUserHuman.cpp` 的 Gate 列表循环以 `g_xGateList.GetHead()` 开始，并以 `g_xGateList.GetData(pListNode)` 取 Gate 数据。
- 但循环推进语句使用 `g_xUserInfoList.GetNext(pListNode)`，而不是 `g_xGateList.GetNext(pListNode)`。
- 两个列表的节点由各自链表分配，不能把一个列表的节点安全地交给另一个列表的迭代器语义。该代码可能造成 Gate 遍历错误或跨链表节点访问。
- 这是明确的对象来源不一致；具体运行后果取决于两个链表节点布局/生命周期，尚未动态复现。

### 新核验：CloseUserHuman 与槽位生命周期

- `ProcessUserHuman` 在停服分支中对列表用户调用 `CloseUserHuman()`，随后移除用户列表节点。
- `CloseUserHuman()` 保存角色数据、清理可见对象和物品/魔法记录、从地图移除玩家、关闭账号，并最终将 `m_bEmpty=true`。
- `CStaticArray` 是固定数组，`GetFreeKey()` 通过 `IsEmpty()` 寻找可复用槽位；未见每次下线后释放 CUserInfo/CPlayerObject 对象内存的逻辑，槽位复用由空标记控制。
- 仍需核实 PlayerObject 槽位何处被标记为空、CloseUserHuman 与网络断线删除/Operate 是否有互斥保护，以及普通断线是否走同一清理路径。

### 统计边界

以上属于大文件/生命周期专项补读，不更新 `MIR2-reading-audit.json` 的常规逐文件阅读和理解数字。


## 2026-12-11 专项续查：PlayerObject 槽位空闲标记未见回收

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

新增核验文件及 Blob：
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。
- `LegendOfMir2_Server/GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`。
- `LegendOfMir2_Server/GameSvr/Global.cpp`：`9243d4080a89eda83695944b173e6a761935ee94`。

### 已确认的分配与释放字段关系

- `Global.cpp` 创建固定数组 `g_xPlayerObjectArr(10000)`。
- `CPlayerObject::Constructor()` 将 `m_bEmpty=true`；`CPlayerObject::IsEmpty()` 直接返回该字段。
- `LoadPlayer()` 调用 `g_xPlayerObjectArr.GetFreeKey()` 分配槽位，随后将目标对象的 `m_bEmpty=false`，设置 `m_nArrIndex` 和 `m_pUserInfo`。
- `CPlayerObject::Initialize()` 不重置 `m_bEmpty`。
- `CUserInfo::CloseUserHuman()` 将角色从地图移除并置 `m_fIsAlive=FALSE`，最终将 UserInfo 自身的 `m_bEmpty=true`；在该函数所核验的完整代码范围内，没有将 `m_pxPlayerObject->m_bEmpty` 重新置为 true。
- 因此，已核验的角色下线清理路径释放了 UserInfo 槽位标记，但没有看到对应 PlayerObject 槽位的空闲标记复位。若不存在其他未检索到的复位路径，PlayerObject 槽位将不能被 `GetFreeKey()` 再次分配，最终可能耗尽 10000 个槽位。这是比“对象是否 delete”更具体的资源生命周期问题。
- 目前已检查 ObjectPlayer.cpp 的全部 `m_bEmpty=` 赋值点，只有构造时 true；已检查的 ProcessLogin.cpp 负责置 false。尚未完成 GameSvr 全部编译单元的全局赋值点扫描，也未运行验证，故结论限定为“已核验路径未见复位，疑似槽位泄漏”，不能宣称全仓库绝无其他复位。

### UserInfo 与 PlayerObject 标记必须区分

- `SockMsg_GateComm.cpp` 断连路径中出现的 `pUserInfo->m_bEmpty=true` 是 CUserInfo 空闲标记，不是 PlayerObject 的 `m_bEmpty`。
- 不应把 UserInfo 槽位释放误当成 PlayerObject 槽位也已释放。

### 统计边界

本项为专项生命周期研究，不修改常规审计 JSON 的逐文件阅读/理解统计。


## 2026-12-11 专项续查：Gate 断线路径与 PlayerObject 生命周期

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增核验文件：
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp`：Blob `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp`：Blob `47a1558ae6454acf102d57ade63b22b457fce7d6`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`：Blob `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.h`：Blob `efdb7948191daf0255caf9db3ac3a3730c90b3f6`。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp`：Blob `b03512a96b5e6e0f41c02bb3a561a2993d06689e`。

### 新确认：Gate socket 断线清理不等于 CloseUserHuman

`ServerWorkerThread` 的 `dwBytesTransferred == 0` 分支遍历 `g_xUserInfoList`，对属于断开 Gate 的用户执行：
- 锁定 CUserInfo 并将其 `m_bEmpty=true`；
- 若 `m_pxPlayerObject` 非空，直接从地图移除对应移动对象；
- 从 `g_xUserInfoList` 删除用户节点；
- 关闭 Gate socket 并移除/删除 Gate 对象。

该分支已核验代码没有调用 `CUserInfo::CloseUserHuman()`，也没有显式将 PlayerObject 的 `m_bEmpty=true` 或 `m_fIsAlive=FALSE`。因此断线分支与停服/显式角色清理的生命周期处理不完整一致。它至少证明 UserInfo 空闲标记释放与 PlayerObject 空闲标记释放不能混为一谈；可能遗留 PlayerObject 的占用标记和其他角色状态。地图对象移除已发生，但是否还存在其他异步清理路径需继续核对。

### 与正常清理路径对照

- `CUserInfo::CloseUserHuman()` 会保存角色数据、清理可见对象及物品/魔法列表、从地图移除角色、设置 `m_fIsAlive=FALSE`，最终释放 UserInfo 的 `m_bEmpty`。
- 该函数已核验范围内仍未看到 `m_pxPlayerObject->m_bEmpty=true`。
- `CPlayerObject::Constructor()` 设置 `m_bEmpty=true`；`LoadPlayer()` 设置 `m_bEmpty=false`；`CPlayerObject::IsEmpty()` 直接返回该字段。
- 本轮核验 `ObjectPlayer.cpp` 全文件的 `m_bEmpty=` 命中，只有构造时赋 true。跨整个 GameSvr 编译单元的全局赋值点扫描仍未完成，GitHub 代码搜索本轮没有返回结果。

### 当前结论等级

有两条已核验的清理路径（CloseUserHuman 与 Gate socket 断线）都没有在所检查代码中同步复位 PlayerObject 的空闲标记；Gate 断线分支还没有执行 CloseUserHuman 的完整角色清理。PlayerObject 固定数组容量为10000，若无其他复位/重建机制，存在槽位耗尽风险。仍属静态路径分析，尚未动态复现，也未排除其他编译单元的复位入口。

### 统计边界

专项续查不更新常规逐文件审计 JSON 的阅读/理解数字。


## 2026-12-11 再核对：PlayerObject 有两条独立分配入口

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮实际读取/核对：
- `GameSvr/ProcessLogin.cpp` Blob `48460959b4948773e3a59564ca1fc00519392bcf`，重点行 77-93、168-180、190-203。
- `GameSvr/UserInfo.cpp` Blob `47a1558ae6454acf102d57ade63b22b457fce7d6`，重点行 910-1024。
- `GameSvr/SockMsg_GateComm.cpp` Blob `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，重点行 85-115。
- `GameSvr/GateInfo.cpp` Blob `b03512a96b5e6e0f41c02bb3a561a2993d06689e`，重点行 36-74。
- 同时检查 `ObjectPlayerAdmin.cpp`、`ObjectPlayerClone.cpp`、`ProcessUserMsg.cpp`、`GameSvr.cpp`、`Global.cpp` 中相关标记命中。

### 新确认：LoadPlayer 有两个分配入口

`ProcessLogin.cpp` 中存在两个不同的 `LoadPlayer` 重载：
1. `BOOL LoadPlayer(CReadyUserInfo2*, CUserInfo*)`：调用 `g_xPlayerObjectArr.GetFreeKey()`，绑定 UserInfo，设置 PlayerObject `m_bEmpty=false)，后续 `Initialize()` 并置 `m_fIsAlive=TRUE`。
2. `void LoadPlayer(CUserInfo*)`：同样调用 `GetFreeKey()`，绑定 UserInfo，并设置 `m_bEmpty=false)，随后发起 `LoadHumanFromDB`。

因此 PlayerObject 的分配/占用入口至少有两条，不能只追踪带 ReadyUserInfo 参数的重载。两条分配路径都依赖同一个固定数组的空槽搜索。

### 清理路径细节更正/补充

`CloseUserHuman()` 在保存数据、移除可见对象和地图对象后，会将 PlayerObject 的 `m_fIsAlive=FALSE`，但最后设置的是 UserInfo 自身的 `m_bEmpty=true`；在该函数内仍未看到 PlayerObject 的 `m_bEmpty=true`。这两个字段代表不同对象的生命周期状态，不能混同。

Gate 断线分支直接将 UserInfo `m_bEmpty=true`、从地图移除 PlayerObject 并删除用户列表节点，没有调用 `CloseUserHuman()`；已检查的分支没有显式将 PlayerObject `m_bEmpty` 复位或 `m_fIsAlive` 置 FALSE。

本轮额外检查的 `ObjectPlayerAdmin.cpp`、`ObjectPlayerClone.cpp`、`ProcessUserMsg.cpp`、`GameSvr.cpp` 未发现上述字段/数组的直接赋值命中；这只是有限文件检查，不是完整 49 文件全局证明。GitHub code search 对这些符号仍返回零结果，不能当作扫描证据。

### 当前结论

分配端已定位至少两个入口，均把 PlayerObject 标记为非空；已核验的正常关闭路径和 Gate 断线路径仍没有同步复位 PlayerObject 的空闲标记。槽位泄漏风险进一步具体化，但全 GameSvr 49 个源文件赋值点穷尽、完整调用时序和运行时复现仍未完成。

常规审计数字不变；本专项补读不并入常规逐文件统计。Android 实机验收没有新证据，仍为 0%。


## 2026-12-11 本轮专项续读：可见性队列、恢复计时与DXG生命周期

### ObjectEngine.cpp（固定SHA 528852b610026b1a718c7427f510c9d2015885a8）
- 补齐 UpdateProcess / UpdateDelayProcessCheckParam1 的去重规则，以及 AddProcess / AddDelayProcess 的字符串复制和队列入队语义；锁调用被注释，PushQ失败返回值未检查。
- 补齐 AddRefMsg 周边玩家广播缓存：刷新时扫描±12格，缓存复用时过滤≤11格；刷新/复用的边界半径不一致。缓存复用条件中的 pCharObject->m_pMap = m_pMap 是赋值，需核验是否会把缓存对象地图指针改写。
- 补齐 SearchViewRange 的可见集合差分：角色、地面物品、事件分别生成SHOW/HIDE/DISAPPEAR类队列消息；超过1小时的地面物品被移除；新进入视野的角色根据死亡状态生成RM_DEATH或RM_TURN。
- 再核WalkXY/RunTo：步行包含门事件检测和单格占位迁移；跑步先逐格检查普通2格/骑马3格，再一次性提交终点占位及坐标。

### ObjectPlayer.cpp（固定SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162）
- 与 ObjectEngine.cpp::IncHealthSpell 对照确认 RestoreHealSpell 的增量魔法恢复错误：不足阈值时加到nMP，达到阈值的else分支却加到nHP，且仍扣减m_IncSpell。属于已确认逻辑错误。
- 更正此前对死亡分支的推断：死亡分支在进入增量恢复条件前已return，因此运算符优先级问题不会令死亡角色执行该段增量恢复。
- Run先处理恢复/死亡，再从召唤列表摘除死亡、幽灵或失去主人引用的对象节点，最后调用基类Run；本函数不直接delete召唤对象。
- Operate调度顺序为地图事件→Run→延迟队列快照→普通队列快照。

### WHDXGraphic.cpp（固定SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e）
- 补齐DestroyDXGObjects、FreeDXGEnumModeResources、CreateDXG的资源生命周期和初始化依赖。
- 确认 FAILED(hr == CreatePrimarySurface()) 将HRESULT比较结果BOOL传给FAILED，永远无法检测该调用失败；属于确定错误。
- 更正：Create/ResetDXG中把HRESULT覆盖为SUCCEEDED/FAILED宏的BOOL，虽然丢失原始HRESULT，但当前if分支本身仍能区分成功/失败，不能误报为完全无法检测失败。

本轮没有增加文件完整阅读数；三份文件此前已全量覆盖，本轮增加的是函数语义和跨文件理解证据，understood标记暂不提前改为true。


## 2026-12-11 后续专项续读：玩家命令执行与服务器权威移动

### ObjectPlayer.cpp：CPlayerObject::Operate（固定SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162）
- 完整复核延迟队列和普通队列的快照消费机制：每轮只消费开始时的GetCount数量；未到期延迟消息重新入队，避免在同一轮无限处理新入队消息。
- 检索ObjectEngine.cpp与ObjectPlayer.cpp所有AddDelayProcess调用点，当前可见调用全部传NULL pszData；因此延迟队列处理只delete结构体的现状，尚未发现实际字符串负载泄漏调用实例。
- 确认移动和战斗命令由服务端权威执行：CM_TURN→TurnXY，CM_WALK→WalkTo，CM_RUN→RunTo，攻击→HitXY，魔法→SpellXY；成功/失败均通过结果消息附服务器tick反馈。CM_WALK/CM_RUN分支中客户端坐标执行路径已注释，服务端根据方向和自身当前坐标重新计算目标格。这是Android输入适配必须遵循的权威同步边界。
- 周边玩家动作消息RM_TURN/RM_WALK/RM_RUN由Operate编码为SM_*并发送角色坐标、方向、光照、外观和状态；登录进入视野时发送地图、角色登录描述、用户名和地图名。
- 新确认缺陷候选：CM_DROPITEM在pszData为空时构造失败响应，但仍将未初始化的栈数组szDecodeData前12字节编码并发送。需继续核验消息入口能否产生空pszData；修复应清零缓冲区或避免失败分支编码该数组。

此轮新增函数语义理解与协议链核验，不增加完整文件阅读数；C/C++ understood计数维持344/347，待三个文件完成剩余专项后再更新。


## 2026-12-11 本轮续读：图像绘制、战斗结算与技能消息

### WHDXGraphic.cpp
- 继续核验DrawWithImage：16位WORD目标像素、0透明键、按DirectDraw pitch寻址，屏幕裁剪后逐像素拷贝。
- DrawWithSurface通过Blt + DDBLT_KEYSRC；RLE合成路径使用0xC0/0xC1/0xC2/0xC3控制码解析行内透明/像素/选色段。
- 混合函数按RGB通道和bOpa对源/目标像素插值；Present执行FrontBuffer Blt，遇SURFACELOST尝试Restore，遇WASSTILLDRAWING重试；RestoreSurfaces检查RestoreAllSurfaces HRESULT。
- Lock调用的HRESULT未被直接检查，失败路径的Unlock配对仍需结合DirectDraw契约和调用方继续审查，暂列风险候选。

### ObjectEngine.cpp
- GetAttackPower为基础值加[0,nVal]随机增量；旧源码注释中的Luck修正已停用。
- 物理攻击按AC区间随机减伤，魔法攻击按MAC区间随机减伤；魔法护盾另按等级比例减伤并消耗护盾耐久。
- _Attack覆盖PowerHit/FireHit增伤、LongHit/WideHit范围副攻击、目标合法性/命中点、武器耐久损耗、目标受伤和延迟表现消息；HitXY还处理600ms攻击节流、位置校验和连击技能计数。
- 候选数值问题：GetMagStruckDamage护盾减伤表达式中nDamage/100为整数除法，低于100的伤害可能先截断为0；设计意图待核，不作为已确认缺陷。

### ObjectPlayer.cpp
- EatItem区分即时补给和持续恢复池，持续恢复累计值有500上限条件。
- CheckTakeOnItem核验性别、负重和属性需求；穿脱成功后更新装备索引、角色外观、能力值并向客户端发送消息。
- DoSpell按技能ID分派治疗/攻击/范围/穿透效果，攻击法术多经延迟队列结算。
- Operate到期处理RM_DELAYMAGIC时重新核验目标与施法点范围，再将RM_MAGSTRUCK投递给目标队列；技能效果与受击表现分为两个队列阶段。

本轮为已有完整阅读文件的函数级复核，不增加常规完整文件阅读数，也暂不将三份大文件的理解标记提前改为完成。


## 2026-12-11 后续核验：装备报文边界、伤害算术与图形错误传播

### ObjectPlayer.cpp
- 从UserInfo.cpp网络消息分派追到ObjectPlayer::Operate：CM_TAKEONITEM/CM_TAKEOFFITEM报文中的槽位参数经AddProcess后被直接转WORD传入穿脱函数；所查链路没有显式范围校验。
- ServerGetTakeOnItem、ServerGetTakeOnGenItem、ServerGetTakeOffItem均直接用wWhere访问szTakeItem数组；CheckTakeOnItem未先校验槽位。确认缺少显式边界验证，存在越界访问风险；数组精确容量及更上游封包验证仍待查。
- 普通装备穿戴路径检查性别、负重和等级/DC/MC/SC需求；通用物品穿戴路径直接写槽位并重算能力值，需继续比较其设计约束。
- DoSpell按技能ID处理治疗、攻击、范围、穿透、护盾、护符消耗和召唤；攻击效果通过延迟队列二阶段结算。

### ObjectEngine.cpp
- GetHitStruckDamage和GetMagStruckDamage的护盾减伤表达式都对int nDamage先做/100整数除法；低于100的伤害在后续乘法前归零。算术行为已确认，设计意图尚未确认，保留为数值逻辑候选。
- _Attack链路：DC随机值/技能加成→目标合法性及命中点判断→AC减伤→攻击者武器耐久→目标HP伤害→延迟受击消息。HitXY校验坐标与服务端当前位置一致，并做600ms节流计数。

### WHDXGraphic.cpp
- DrawWithSurface忽略Blt HRESULT且只要BackBuffer存在便返回TRUE，确认失败状态无法向调用方传播。
- 两个PutsHan重载忽略GetDC HRESULT，随后使用hDC调用GDI；失败路径可能使用未初始化句柄。
- CreateGameFont在BackBuffer为空时nYsize未赋值却仍传入CreateFont；调用时序保证仍待核。
- Lock路径虽然未检查HRESULT，但先将lpSurface置NULL并在使用前检查，因此不把它误报为直接空指针解引用；RLE源流缺少显式缓冲区长度参数，需核验上游解码器是否先行做完整边界校验。

本轮仍为函数级/调用链级复核，未新增完整文件阅读；三份大型文件的理解状态暂不提前改为完成。


## 2026-12-11 补充：丢弃物品报文解码与回包缓冲区

### ObjectPlayer.cpp / UserInfo.cpp / EnDecode.cpp
- UserInfo::ProcessUserMessage对CM_DROPITEM把默认消息头之后的负载指针交给AddProcess；AddProcess复制以memlen计长的字符串。
- ObjectPlayer::Operate的CM_DROPITEM分支仅在pszData非空时调用fnDecode6BitBufA，但无论解码是否成功，后续都会将局部szDecodeData固定12字节编码并回发。
- fnDecode6BitBufA对空字符串返回0；遇非法字符时也会将输出位置重置为0；它只写实际解码字节，不负责清空整个目标缓冲区。调用方只设置szDecodeData[nPos]='\\0'，未清零其余区域。
- 因此空/非法编码负载时，回包会将未初始化栈缓冲区的剩余字节送入6-bit编码，构成条件性栈数据泄漏风险。仍需在模拟器/服务端构造空与非法CM_DROPITEM报文做运行时确认，不把静态路径描述成已完成动态利用验证。
- 装备槽位参数路径已从UserInfo消息分派追到Operate及三个穿脱函数：报文nRecog作为wWhere，函数直接访问szTakeItem[wWhere]；所查路径没有显式范围检查。尚未找到szTakeItem数组容量定义，暂不宣称精确越界范围。



## 2026-12-11 装备槽位边界：结构体容量与协议字段映射（修正）

- `Def/Protocol.h`中`_THUMANRCD.szTakeItem`明确为`char[10][12]`，数组物理下标范围0..9；装备槽位常量仅定义0..8，9未见命名常量。
- 客户端/服务端`EnDecode.h`均定义默认消息字段顺序：`nRecog, wIdent, wParam, wTag, wSeries`；`fnMakeDefMessage`按同样顺序赋值。
- 客户端`SendTakeOnOffItem`把`bEquipNum`写入报文`wParam`；服务端`UserInfo::ProcessUserMessage`将`lpDefMsg->wParam`映射为`AddProcess`的`lParam2`，`ObjectPlayer::Operate`再将`lParam2`转为`WORD wWhere`传入穿脱函数。
- **更正此前字段归因**：槽位参数不是`nRecog`，而是消息`wParam`。服务端当前穿脱处理链未见`wWhere < 10`的显式校验；`wWhere >= 10`存在数组越界路径。客户端正常函数的参数类型为BYTE，但协议字段为WORD，不能代替服务端校验。`wWhere=9`虽在数组物理范围内，却未见对应命名槽位常量。
- 风险目前是静态边界确认，尚未进行动态报文测试；应继续核对Gate消息解析和上游长度/身份验证，但这些机制不等价于装备槽位范围检查。


## 2026-12-11 装备槽位后续调用链核验

- `CM_TAKEONITEM`按解码物品索引首字符分流：`G`通用物品进入`ServerGetTakeOnGenItem`，其他进入`ServerGetTakeOnItem`。
- 普通装备路径调用`CheckTakeOnItem`，通用物品路径不调用该检查函数；通用物品路径直接写入`szTakeItem[wWhere]`。
- `ServerGetTakeOffItem`在比较物品索引前直接访问`szTakeItem[wWhere]`。三个路径均未见本地`wWhere < 10`检查。
- `CalcWearWeightEx`只循环`i=0..7`，但`U_RINGR=8`；右戒指槽现有物品重量不会计入该函数的负重计算。`RecalcAbilitys`则遍历0..8，说明两处槽位循环边界不一致。
- 数组第9下标在物理上合法，但不属于已定义槽位常量0..8，也未被`RecalcAbilitys`循环处理。其用途未明，不做设计意图推断。
- Gate的`ProcMakeSocketStr`重编码默认消息头并原样附加后续负载；该函数中未见`wParam`槽位范围检查。完整网络入口审计尚未完成。


## 2026-12-11 CM_DROPITEM 客户端发包与接收入口核验

- 客户端`CClientSocket::SendPacket`：`pszData`非空时用`strlen`计算明文长度后6-bit编码并附在默认消息头后；空指针则仅发送默认消息头。`SendItemIndex`当前在`InventoryWnd.cpp`的已核调用点用于`CM_EAT`，`SendTakeOnOffItem`用于装备穿脱；当前检查的InventoryWnd未找到`CM_DROPITEM`发包调用，服务端该消息的正常客户端触发路径仍待查。
- Gate `ThreadFuncForMsg.cpp`解析文本帧body长度后构造GM_DATA转发；GameSvr `SockMsg_GateComm.cpp`的GM_DATA分支检查UserInfo索引、游戏状态和socket匹配后直接调用`ProcessUserMessage`，未在该分支按GM_DATA长度核验CM_DROPITEM的最小payload长度。
- `UserInfo::ProcessUserMessage`对CM_DROPITEM无条件传`pszPacket + sizeof(_TDEFAULTMESSAGE)`；零长度消息体时这仍是非NULL尾后指针。`CCharObject::AddProcess`遇非NULL指针调用`memlen`后复制，因此是否造成越界扫描/复制取决于上游接收缓冲区是否额外NUL终止及分配/清零方式，仍需核验。
- `ObjectPlayer::Operate`的CM_DROPITEM分支若`pszData == NULL`，仍将未初始化`szDecodeData[16]`的前12字节编码回传；若非NULL但6-bit解码返回0/非法，同样未清零剩余字节。条件性未初始化栈数据回传静态路径明确，触发可达性和动态泄漏尚未验证。


## 2026-12-11 消息队列析构、嵌套负载与裸指针生命周期

- 沿 GameSvr/StdAfx.h 确认实际包含 Def/Queue.h；CWHQueue 继承 CQueue<BYTE>，析构调用 ClearAll()。
- Def/_OrzEx/queue.h 的 Dequeue 只摘除节点并返回 BYTE*；Def/_OrzEx/list.h 的 ClearAll 默认 bClearData=true、bDeleteArray=false，最终由 CListNode<BYTE>::Clear(false) 对队列数据指针执行 delete。
- ObjectEngine.h 的 _TPROCESSMSG 含独立 char* pszData；ObjectEngine.cpp 的 AddProcess/AddDelayProcess 对非空 pszData 单独 new char[nLen] 并复制。队列 ClearAll 不会释放 _TPROCESSMSG::pszData。
- 因此对象析构时若队列残留带非空 pszData 的消息，外层消息内存虽被队列清理，但内部字符串分配会泄漏。已发现真实非空负载入队调用：ObjectEngine.cpp 的 AddRefMsg 转发 m_szName / 地图物品 szName，ObjectPlayer.cpp 的 RM_WHISPER 使用 szChatMsg。是否在销毁瞬间仍残留，需进一步追踪对象销毁与队列排空时序；当前结论限定为条件性泄漏风险。
- CWHQueue 锁住 PushQ/PopQ，但析构 ClearAll 未加锁；对象析构期间是否仍有并发生产者/消费者，需结合玩家对象销毁线程和调度停止顺序核验。
- _TPROCESSMSG::pCharObject 是裸指针，队列本身未提供引用计数；延迟事件在目标对象销毁后是否可能解引用，仍需核对实体移除/销毁路径。
- 本轮仅新增函数/跨文件理解核验；不增加常规完整文件阅读计数。三个大型文件仍保持 read=true、understood=false。


## 2026-12-11 玩家对象池与队列生命周期专项

### 玩家对象池回收
- `Global.cpp` 定义容量10,000的 `g_xPlayerObjectArr`；`Def/StaticArray.h` 的 `GetFreeKey()` 仅通过元素 `IsEmpty()` 判断空闲。
- `CPlayerObject::Constructor()` 将 `m_bEmpty` 置true；`ProcessLogin.cpp::LoadPlayer` 在两条加载路径中占用槽位并置false。
- `CUserInfo::CloseUserHuman()` 保存角色数据、清理可见对象、从地图移除并将 `m_fIsAlive` 置false；它没有复位玩家对象的 `m_bEmpty`。Gate断线的 `ServerWorkerThread` 置true的是 `CUserInfo::m_bEmpty`，并从 `g_xUserInfoList` 摘除用户，不是 `CPlayerObject` 的池槽标志。
- 静态证据指向玩家对象池槽位在正常登出/断线流程中未回收；若全仓库不存在其他写回true的路径，长期运行会耗尽10,000个玩家对象槽位。需要继续全仓库枚举 `m_bEmpty` 写点以排除遗漏。

### 消息队列和对象生命周期
- `ProcessUserHuman` 工作线程遍历活动用户并调用 `CUserInfo::Operate()`；Gate完成端口线程处理断线时会并行设置用户空闲标记、从地图移除对象并摘除活动用户节点。已查看的调用路径未显示 `Operate()` 与断线清理使用同一把锁，竞态仍待动态/全调用点核验。
- 玩家对象来自静态数组，普通登出不析构玩家对象；因此队列析构的嵌套 `pszData` 泄漏不应归因于每次登出。对象池元素最终析构时仍需审查残留消息的内部负载释放。
- 怪物对象在 `ProcessMonster` 的Ghost超时路径存在直接 `delete pMonsterObject`；`_TPROCESSMSG::pCharObject` 是裸指针，其他对象的延迟队列若保留指向该怪物的消息，存在悬空引用风险候选。尚未证明删除时刻确有未消费引用，需继续追踪怪物Ghost状态转换、队列快照消费与所有 AddDelayProcess 目标来源。

本专题只增加了对象池/生命周期语义证据；不增加常规完整文件阅读数，也不提前将 ObjectEngine.cpp 或 ObjectPlayer.cpp 标记为 fully understood。


## 2026-12-11 对象池回收与Ghost怪物销毁补充

- 全量检查GameSvr 49个C++/头文件的m_bEmpty赋值点，CPlayerObject字段只在构造时置true、两条LoadPlayer路径置false，没有发现登出/断线回收时复位。CUserInfo::CloseUserHuman的m_bEmpty=true属于用户会话对象，不能混同玩家实体对象。
- g_xPlayerObjectArr是容量10,000的全局静态对象池，GetFreeKey只看CPlayerObject::IsEmpty。普通CloseUserHuman不析构玩家对象，也不释放对象池槽位；累计成功加载的玩家实体达到10,000后，后续加载可能因无空槽失败。固定基准提交下该静态路径已确认。
- 怪物MakeGhost先设置Ghost标志和时间，再Disappear从地图移除；ProcessMonster线程对Ghost停止Operate，超过3分钟后delete怪物并从生成列表移除。
- AddRefMsg向玩家队列发送的_TPROCESSMSG保存发送者this裸指针；因此玩家队列中可能存在指向Ghost怪物的pCharObject，怪物随后会被销毁。是否构成可触发UAF尚待消息处理分支和队列排空时序验证。
- 后续核验重点：UpdateProcess/UpdateDelayProcessCheckParam1消费时的pCharObject使用、Ghost广播消息分支、队列在玩家断线/对象复用时是否被清空。


## 2026-12-11 队列消费端裸指针解引用

- `CPlayerObject::Operate()` 消费延迟队列和普通队列时，没有对 `_TPROCESSMSG::pCharObject` 做统一存活验证。延迟 `RM_STRUCK`、`RM_TRANSPARENT` 以及普通 `RM_TURN/RM_WALK/RM_RUN`、`RM_STRUCK`、`RM_OPENHEALTH`、`RM_CHANGELIGHT`、`RM_USERNAME` 等分支均直接读取或调用发送者对象。
- `CMonsterObject::Operate()` 的延迟 `RM_STRUCK` 分支也直接读取发送者的 `m_wObjectType`；魔法伤害路径继续把发送者指针传入攻击者/仇恨逻辑。
- 结合Ghost怪物3分钟后delete的确定路径，如果玩家队列在删除后仍保存早先入队的怪物发送者指针，则消费时会发生悬空指针解引用。代码没有显示全局队列清理/指针存活校验；实际触发仍取决于3分钟后残留消息或并发时序，不能宣称必现。
- 这将风险从“消息结构保存裸指针”推进到“存在明确的消费者解引用点”。后续应列出各类会把怪物作为发送者的消息及其最长可能滞留时间，并核验线程停顿、队列饥饿与Ghost删除之间的同步。


## 2026-12-11 AddProcess Ghost 分支分配泄漏

- `CCharObject::AddProcess()` 在检查接收对象 `this->m_fIsGhost` 之前先分配 `_TPROCESSMSG`。若接收对象是Ghost，初始化和入队代码完全跳过，函数退出前没有delete该消息块。
- 因此对Ghost接收者调用AddProcess时，只要new成功就会泄漏一个消息结构体。AddRefMsg枚举接收者时会过滤Ghost对象，所以不能据此说常规视野广播必然触发；其他调用点是否能把Ghost作为接收者仍待穷尽核验。
- AddDelayProcess没有相同Ghost过滤，成功分配后会正常入队；Ghost对象停止Operate后其延迟队列与最终析构的关系仍需核验。


## Ghost 销毁路径：队列消费与析构边界补充（2026-12-11）

固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

1. `ProcessMonster` 只对非Ghost怪物调用 `Operate()`；Ghost对象在三分钟等待期间不会继续消费其普通队列和延迟队列。
2. `CCharObject::~CCharObject()` 显式清理可见对象列表，但未显式释放消息结构体内部的 `pszData`。队列析构处理BYTE节点/外层消息指针，不会自动释放嵌套的 `new char[]`。
3. 因此Ghost对象停止Operate后若仍有带非空pszData的积压消息，最终析构可能泄漏内部负载。需要继续确认怪物对象非空字符串负载入队的真实调用实例和析构成员顺序。
4. `MakeGhost` 设置Ghost标志后执行 `Disappear` 并广播RM_DISAPPEAR；该消息自身不等同于UAF证据。UAF重点仍是Ghost之前已入其他玩家队列、随后会解引用发送者的消息。
5. `AddProcess` 对Ghost接收者的分配泄漏仍是“分支成立则确定、调用可达性未穷尽”；`AddRefMsg` 的常规广播会过滤Ghost接收者。

该增量属于函数级专项理解，不改变完整阅读统计；Android实现与真机验收状态不变。


## 非空消息负载来源收敛（2026-12-11）

- 逐条检查 `ObjectMonster.cpp` 中可见的 `AddRefMsg` 调用：启用调用均传NULL；唯一传入字符串的怪物说话调用处于注释代码。故不能把基类字符串负载路径直接认定为怪物必然触发。
- 基类 `CCharObject::TurnTo/TurnXY` 会以 `m_szName` 发出RM_TURN，但本轮未证明Monster AI实际调用这两个函数，暂不计为真实怪物非空负载来源。
- `CMonsterObject::InheritedRun` 调用基类Run；怪物Walk/Run移动路径发出RM_WALK/RM_RUN时pszData为NULL。
- CCharObject成员中的两个队列在析构函数体结束后按逆序析构；外层消息指针会由队列节点清理，内部pszData没有独立析构释放路径。
- Ghost怪物字符串负载泄漏因此继续保留为条件性风险，待确认可达的非空负载生产者；不可将玩家RM_WHISPER的字符串消息外推为怪物队列消息。
- 本轮只增加调用点分类和继承路径理解证据，不增加完整文件阅读数。


## 怪物目标指针跨玩家登出生命周期（2026-12-11）

固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

1. `CMonsterObject::MonsterNormalAttack()`、`GotoTargetXY()` 等路径会把可见对象的 `pObject` 传给基类 `SelectTarget()`；`CCharObject::SelectTarget()` 直接保存裸指针到 `m_pTargetObject`。
2. `CMonsterObject::Run()` 检查目标时验证焦点时间、`m_fIsDead`、`m_fIsGhost` 和坐标距离，没有验证玩家 `m_fIsAlive`。同地图分支会继续读取目标坐标。
3. `CMonsterObject::Think()` 的周期性检查调用 `IsProperTarget()`；玩家目标分支调用 `CPlayerObject::IsEmpty()`。但 `IsEmpty()` 返回对象池字段 `m_bEmpty`，该字段登出时没有复位：构造时true、LoadPlayer占槽时false，CloseUserHuman未写回true。
4. `CUserInfo::CloseUserHuman()` 将玩家从地图移除并设置 `m_fIsAlive=FALSE`，但没有将玩家实体设为dead/Ghost，也没有扫描并清理怪物持有的目标指针。玩家对象是静态对象池元素，普通登出不delete实体。
5. 因而目前更有证据支持陈旧目标/登出状态清理缺陷，而非玩家实体立即释放造成的UAF：怪物可能继续把离线玩家当作有效目标。是否能造成实际伤害、状态修改或其他副作用，需要继续核对攻击路径是否尊重 `m_fIsAlive`，以及离线对象从地图移除后的攻击逻辑；目前是静态路径推断，未动态复现。
6. 地图移除会阻止后续常规地图广播把该玩家列为接收者，但并不会自动改写已经保存在怪物 `m_pTargetObject` 中的指针；两者生命周期不同。

该发现与“怪物Ghost销毁后其他对象消息队列可能UAF”是两类问题：前者是玩家实体静态存活但会话已结束的陈旧目标；后者是怪物实体最终delete后的潜在悬空发送者指针。不能混为一谈。


## 离线玩家目标仍进入怪物攻击伤害路径（2026-12-11）

固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

- CMonsterObject::Attack() 调用 _Attack(CM_HIT, m_pTargetObject)。
- CCharObject::_Attack() 在目标存在且 IsProperTarget(pObject) 返回true后，继续执行伤害计算，并直接调用 pObject->StruckDamage(nPower)；该路径没有检查目标玩家的 m_fIsAlive。
- CMonsterObject::Run() 对当前目标只检查目标焦点时间、dead/Ghost标记和坐标距离；Think()/IsProperTarget() 对玩家目标使用的 IsEmpty() 读取 m_bEmpty，而登出流程没有复位该对象池标志。
- CUserInfo::CloseUserHuman() 仅从地图移除玩家并设置 m_fIsAlive=FALSE，不将玩家实体标记为dead/Ghost，也不清除怪物已保存的目标指针。玩家实体来自静态池，不会因普通登出立即释放。

因此静态调用链成立：如果怪物在玩家登出前已持有其目标指针，且后续AI攻击条件满足，离线玩家对象仍可能通过目标校验并进入 StruckDamage()。这比单纯陈旧目标更具体，但尚未进行运行时复现；也尚未证明HP变化会被保存到数据库或影响重登后的角色数据。继续核验伤害状态写入和UserInfo重用风险。


## StruckDamage 的UserInfo依赖与登出后的指针残留（2026-12-11）

固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

### 伤害处理
CCharObject::StruckDamage() 不只是扣除HP：它在 m_pUserInfo 非空时会通过 GetDress()/GetUseItem() 读取装备记录、降低耐久、必要时移除装备记录并排入属性变化消息；最后调用 DamageHealth() 扣除实体HP。DamageHealth() 没有检查 m_fIsAlive。

### 登出清理
CUserInfo::CloseUserHuman() 保存角色数据后，清理并释放该会话的物品、普通物品和魔法记录，随后把 CUserInfo::m_bEmpty 设为true。没有看到它将玩家实体的 m_pUserInfo 置空，也没有重置玩家实体的 m_bEmpty。玩家对象的 m_pUserInfo 仍是指向该 CUserInfo 对象的裸指针。

### 风险边界
- 若怪物在玩家登出后继续攻击该静态池对象，StruckDamage() 仍可能沿残留 m_pUserInfo 访问会话记录。记录刚被清空时，访问是否安全取决于 GetDress/GetUseItem 等查找函数如何处理空链表；若 CUserInfo 对象之后被复用于另一个会话，旧玩家对象可能间接访问新会话数据，存在跨会话访问/误修改装备耐久的风险候选。
- 目前尚未核实 CUserInfo 对象的复用/分配策略，也未证明跨会话污染可达，因此不能将其写成已确认的数据泄露或串号漏洞。
- CloseUserHuman() 的 SaveHumanToDB() 发生在登出清理和 m_fIsAlive=false 之前。后续怪物攻击造成的HP内存变化没有自动再次保存数据库的证据，因此不应声称它必然污染重登HP。

该结论把“离线玩家仍可被攻击”进一步拆分为实体HP内存变化、装备耐久/UserInfo依赖和数据库持久化三个不同层次；目前仅前两者存在静态路径，持久化影响未证实。


## CUserInfo静态池复用导致旧玩家对象跨会话引用（2026-12-11）

固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

### 静态池复用证据
- Global.cpp 定义 g_xUserInfoArr 为 CStaticArray<CUserInfo>(10000)，g_xPlayerObjectArr 为 CStaticArray<CPlayerObject>(10000)。
- GateInfo.cpp::OpenNewUser() 调用 g_xUserInfoArr.GetFreeKey() 分配会话槽，随后设置 CUserInfo::m_bEmpty=false。
- Def/StaticArray.h::GetFreeKey() 通过元素 IsEmpty() 寻找空槽；CUserInfo::CloseUserHuman() 末尾设置自身 m_bEmpty=true，故登出后的用户信息槽可被重新分配。
- 玩家对象池独立管理。CPlayerObject::Constructor() 置 m_bEmpty=true，LoadPlayer() 将实际使用的对象置false；CloseUserHuman() 未把玩家对象 m_bEmpty 置true，因此旧玩家对象槽仍被视为占用。

### 指针跨会话连接
CloseUserHuman() 未将 CUserInfo::m_pxPlayerObject 置NULL，也未将旧 CPlayerObject::m_pUserInfo 置NULL。GateInfo::OpenNewUser() 在复用 CUserInfo 槽时会把该槽自己的 m_pxPlayerObject 置NULL，但无法清除旧玩家对象中指向该槽的反向裸指针。新 LoadPlayer() 又会将同一 CUserInfo* 赋给新玩家对象。

因此同一 CUserInfo 槽复用后，旧玩家对象与新玩家对象可能同时持有同一个 CUserInfo*。若怪物保留旧玩家对象指针，怪物攻击旧对象时，旧对象 StruckDamage() 会沿其 m_pUserInfo 访问已复用的新会话容器；该函数会查找新会话装备记录并可能扣耐久、清空装备栏位、发送属性变化消息及重算属性。这构成有条件的跨会话装备数据误访问/误修改路径。

### 风险边界
该结论是静态路径连接，尚未动态复现。前提是怪物保留旧目标且后续攻击成功进入StruckDamage；还需核验是否存在未检索到的目标清理或 m_pUserInfo 重置路径，以及 AddProcess 发消息时对新会话连接字段的影响。不能将其描述成已证实的线上串号事故。


## 2026-12-11 跨会话风险的消息消费与网络发送边界

新增静态证据：`CCharObject::SendSocket()` 直接从 `m_pUserInfo` 读取 Gate索引、用户槽索引、socket，并使用 `m_pGateInfo` 发送队列；因此若旧玩家对象的消息消费链在登出后仍运行，复用后的 CUserInfo 指针可能影响消息路由。`CCharObject::AddProcess()` 则只是把消息压入接收对象自己的普通队列，不能据此推断消息已经消费或发出。`CUserInfo::Operate()` 以 `m_pxPlayerObject->Operate()` 驱动玩家对象；登出后 CUserInfo 的 `m_pxPlayerObject` 会在新连接初始化时被置NULL，旧玩家对象本身的 `m_fIsAlive` 置FALSE，但对象槽的 `m_bEmpty` 和 `m_pUserInfo` 未复位。

结论分级：跨会话 CUserInfo 裸指针复用及旧对象访问新会话装备数据仍是已连接的条件性静态路径；跨会话消息实际出队、调用 SendSocket 并被新 socket 接收尚未证实。后续优先追踪 ProcessPlayer/Operate 队列消费与消息处理分支，以及 UserInfo.h 中 GetDress/GetUseItem/SetEmpty* 的具体实现。


## 本轮补充核验：普通登出后的用户列表与旧对象队列调度边界

固定源码：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 已确认的调度事实

1. `ProcessLogin.cpp` 的 `USERMODE_LOGOFF` 分支调用 `CUserInfo::CloseUserHuman()`，随后只从 `g_xLoginOutUserInfo` 删除节点；该分支没有同步从 `g_xUserInfoList` 删除同一个 `CUserInfo*`。
2. `CloseUserHuman()` 负责保存角色数据、清理可见对象列表、从地图移除玩家、设置玩家对象 `m_fIsAlive=FALSE`，释放会话物品/普通物品/魔法记录，最后将 `CUserInfo::m_bEmpty=true`。没有看到它清除旧玩家对象 `m_pUserInfo` 或将旧玩家对象 `m_bEmpty` 复位。
3. `ProcessUserHuman.cpp` 的循环遍历 `g_xUserInfoList`，仅当 `m_btCurrentMode == USERMODE_PLAYGAME` 时调用 `CUserInfo::Operate()`；而 `CUserInfo::Operate()` 才会调用当前 `m_pxPlayerObject->Operate()`。
4. `GateInfo.cpp::OpenNewUser()` 分配空闲 `CUserInfo` 时会先把该槽的 `m_pxPlayerObject=NULL`，再设置新的 socket/gate 信息与 `USERMODE_NOTICE`。这与旧玩家对象自身残留的反向裸指针 `m_pUserInfo` 是两个不同字段。
5. 因此普通登出后，旧玩家对象的 `m_ProcessQ`/`m_DelayProcessQ` 没有已证实的持续消费入口。此前“旧对象消息排队后会继续通过新会话 socket 发送”的推断必须降级为未证实，不能作为已确认路径。
6. 但怪物攻击旧玩家对象时，`CCharObject::StruckDamage()` 会直接沿该对象的 `m_pUserInfo` 调用 `GetDress()`、`GetUseItem()`，并在装备耐久变化时把 `RM_DURACHANGE`、`RM_FEATURECHANGED` 放入旧玩家对象自己的队列。装备访问/修改发生在入队之前，因此“旧对象指针访问复用后的 CUserInfo 数据”仍是独立的条件性静态风险；只是入队消息是否被消费、发送尚未证实。
7. `ProcessUserHuman.cpp::GetUserHuman()` 按 `g_xUserInfoList` 搜索角色名时检查 `!m_fIsDead`，没有检查 `m_fIsAlive`；普通登出后若节点仍留在该列表，存在把已离线但未死亡的玩家对象作为结果返回的候选路径。尚需逐一核验调用方是否可能在登出状态命中它。

### 当前结论修订

- 已确认：普通登出从 `g_xLoginOutUserInfo` 移除，但当前代码片段未见同步从 `g_xUserInfoList` 移除；`ProcessUserHuman` 只调度 PLAYGAME 状态的 `CUserInfo`。
- 已确认：`StruckDamage` 对装备记录的访问/修改是同步直接操作，发生在消息入队前。
- 未确认：旧对象的消息队列在登出后仍被消费；跨会话消息实际送达新 socket；调用方实际利用离线玩家 `GetUserHuman` 结果。
- 风险仍是静态条件路径，不代表已运行时复现。
- 本轮未新增完整文件阅读；审计仍以 `MIR2-reading-audit.json` 的 `2026-12-11T11:48:19.530641Z` 快照为准：425/495完整阅读（85.86%），422/495理解完成（85.25%），3项已读未理解，70项未读。大型文件专项理解状态不变。
- Android实机验收没有新证据；独立复刻可执行度仍为0%。


## 2026-12-11 本轮补充：用户循环与网关循环的源码核验

固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮重新读取 ProcessUserHuman.cpp、ProcessLogin.cpp、ObjectPlayer.cpp 的相关正文。ProcessUserHuman 主循环仅调度 USERMODE_PLAYGAME 的 CUserInfo::Operate()；因此旧玩家对象消息队列登出后持续消费仍未证实。GetUserHuman() 按名字搜索 g_xUserInfoList，仅判断 !m_fIsDead，没有检查 m_fIsAlive；普通登出后对象若仍在列表中，可能被返回为离线角色，调用方路径待核验。

另发现 ProcessUserHuman() 中网关发送循环以 g_xGateList.GetHead() 取得节点，却使用 g_xUserInfoList.GetNext(pListNode) 推进。该代码存在明显跨链表迭代器使用错误候选。由于尚未读取两种列表的底层实现并做动态复现，目前只能记录为高优先级静态缺陷候选，不能宣称已确认崩溃或漏发结果。

ObjectPlayer.cpp 两条 LoadPlayer() 路径均把玩家对象槽标记为非空并赋予 m_pUserInfo；本轮仅读取相关片段，不新增完整文件阅读。GetDress/GetUseItem 的定义尚未定位，空链表安全性未结论。


## 2026-12-11 重要更正：CWHList::GetNext 的跨实例调用

此前把 ProcessUserHuman.cpp 中 g_xGateList 遍历时调用 g_xUserInfoList.GetNext(pListNode) 标为跨链表迭代器错误候选。本轮读取 Def/List.h 后撤回该判断：CWHList<T>::GetNext(PLISTNODE) 是 inline 实现，只执行 ((LPLINKEDLIST)pListNode)->next，不访问 this 指针中的列表头尾或计数。由于两个列表使用相同 LINKEDLIST 节点布局，该调用在此处等价于读取当前节点 next；不能单凭调用对象不同认定缺陷。应将此前对应风险结论标为已撤回，而不是保留为未证实漏洞。

同时复核 GetUserHuman()：名称匹配后只检查 !m_fIsDead，没有检查 m_fIsAlive。CloseUserHuman() 会将玩家对象 m_fIsAlive=FALSE；若登出后对应 CUserInfo 仍在 g_xUserInfoList，则可能返回离线角色。需要继续确认列表生命周期和调用方。

UserInfo.cpp 真实路径为 GameSvr/UserInfo.cpp；树中未发现 GameSvr/UserInfo.h，故 GetDress/GetUseItem 定义尚未定位，不能假定空链表处理行为。


## 2026-12-11 本轮补充：GetUserHuman 实际调用方

在 ObjectPlayer.cpp 中定位到当前已知 GetUserHuman() 调用方为 CPlayerObject::Whisper()。其取得目标玩家指针后调用目标对象 AddProcess(RM_WHISPER...)。但入队不等于消费：ProcessUserHuman 主循环只对 USERMODE_PLAYGAME 的 CUserInfo 调用 Operate()。因此离线目标收到并消费私聊的实际影响仍需先确认普通登出后用户节点是否留在 g_xUserInfoList，以及其 m_btCurrentMode 的状态。

ProcessLogin.cpp 的 USERMODE_LOGOFF 分支调用 CloseUserHuman() 后只从 g_xLoginOutUserInfo 移除当前节点；当前代码片段未见同步从 g_xUserInfoList 移除。ProcessUserHuman.cpp 的终止清理循环会移除 g_xUserInfoList，但这是服务终止路径，不是普通登出路径。

CloseUserHuman() 会把玩家对象 m_fIsAlive 置 FALSE，清理其会话物品和魔法记录，并将 CUserInfo::m_bEmpty 置 true；本函数片段未见把旧玩家对象 m_pUserInfo 清空或将玩家对象 m_bEmpty 置 true。GetDress/GetUseItem 定义尚未定位，空链表语义保持未结论。


## 2026-12-11 本轮补充：装备查找与离线目标条件

GameSvr.h 中 CUserInfo::GetUseItem(int nPosition) 是 inline 包装，调用 GetItem(m_THumanRcd.szTakeItem[nPosition])；GetDress() 只是 GetUseItem(U_DRESS)。UserInfo.cpp::GetItem() 遍历 m_lpTItemRcd，匹配 _MAKEITEMINDEX；列表为空或未匹配返回 NULL。GetUseItem 的数组位置未做边界检查，调用点仍需核验。

普通 USERMODE_LOGOFF 只从 g_xLoginOutUserInfo 移除节点；Gate socket 断开清理则会从 g_xUserInfoList 移除匹配节点。这两条路径不同。LoadPlayer() 登录成功路径会向 g_xUserInfoList 添加用户。GetUserHuman() 对列表中角色对象只检查 !m_fIsDead，未检查 m_fIsAlive / CUserInfo::m_bEmpty。当前可形成普通登出后潜在残留对象被查找的条件链，但是否可达取决于登出协议后是否紧接 Gate 断开，以及对象是否仍可被调度。Whisper 的 AddProcess 仅证明入队，尚未证明消费。


## 2026-12-11 本轮：GM_CLOSE—CUserInfo复用—GetUserHuman 生命周期链

静态证据：SockMsg_GateComm.cpp::GM_CLOSE设置USERMODE_LOGOFF并加入g_xLoginOutUserInfo，不从g_xUserInfoList移除；ProcessLogin.cpp::USERMODE_LOGOFF调用CloseUserHuman后仅移除g_xLoginOutUserInfo节点；CloseUserHuman最终将CUserInfo::m_bEmpty置true，却未清空m_pxPlayerObject或移除g_xUserInfoList节点。CUserInfo::IsEmpty返回m_bEmpty，CStaticArray::GetFreeKey按IsEmpty分配槽位；新Gate的OpenNewUser复用槽后将m_pxPlayerObject置NULL，后续LoadPlayer再将同一CUserInfo*加入g_xUserInfoList。GetUserHuman不检查m_bEmpty/m_fIsAlive/m_btCurrentMode，只检查对象非空及非dead。由此形成高置信的列表残留/会话槽复用生命周期候选；具体重复节点和可见后果依赖线程交错，尚未动态复现。

真正Gate socket断开路径会在ServerWorkerThread(dwBytesTransferred==0)中按m_pGateInfo移除g_xUserInfoList节点；GM_CLOSE本身只发送CloseOpenedUser响应，当前代码片段未显示它必然关闭Gate socket。Whisper消息入队与离线消费仍须区分：调度器仅对USERMODE_PLAYGAME会话调用Operate()。


## 2026-12-11 本轮追加：对象消息队列消费与会话登出边界

核验CPlayerObject::Operate的两个队列：延迟队列先弹出，未到期则重新入队；到期后分发消息并delete消息对象。随后普通m_ProcessQ按入队时快照数量逐条弹出，分发CM_WALK/CM_RUN/CM_HIT等客户端命令以及RM_*通知；普通队列switch之后统一delete[] pszData（若非空）再delete消息。因此RM_WHISPER通过普通队列投递时，正常消费路径会释放其复制字符串。延迟队列消费分支在switch后直接delete消息，没有对应pszData释放；但ObjectPlayer.cpp中检索到的AddDelayProcess调用均传NULL，当前没有证明该文件该路径可产生非空字符串负载。

调度边界：ProcessUserHuman仅对USERMODE_PLAYGAME会话调用Operate()。普通GM_CLOSE先切换USERMODE_LOGOFF，CloseUserHuman清理会话并将m_bEmpty设true，但未清除列表节点；因此“登出后队列仍然继续消费”不能成立为当前证据结论，需撤回此类推断。更准确的风险是Gate连接仍在时列表节点/静态会话槽复用；旧玩家对象的裸指针和队列仍需单独做可达性分析。

本轮也重新确认CCharObject::~CCharObject仅显式清理m_xVisibleObjectList；普通/延迟队列成员随后由成员析构，但CWHQueue底层元素是BYTE消息指针，默认清理只能释放节点数据的外层指针，不自动释放消息内部pszData。该析构期风险仅在对象销毁时队列仍有非空字符串消息的条件下成立。


## 2026-12-11 本轮追加：CWHList允许重复数据指针，广播重复投递后果

Def/List.h中CWHList<T>::AddNewNode每次无条件分配新LINKEDLIST并追加lpData，不检查同一数据指针是否已经存在；因此同一个CUserInfo*可在g_xUserInfoList中对应多个节点。GM_CLOSE→USERMODE_LOGOFF→CloseUserHuman的普通路径不删除g_xUserInfoList节点；CloseUserHuman末尾仅将m_bEmpty=true。新OpenNewUser复用该槽并把相同CUserInfo*再次AddNewNode；若旧节点未被Gate socket断开清理移除，则同一指针重复入列。

后果区分：GetUserHuman遇到第一个匹配项即返回，不能据此声称Whisper会重复投递；CryCry按列表逐节点遍历，满足条件时每个节点都AddProcess，因此重复节点可能对同一玩家重复排入同一广播。该后果由容器与调用路径静态推出，尚无动态复现。真正Gate socket断开路径会按m_pGateInfo删除匹配节点，与单用户GM_CLOSE不同。

CUserInfo复用时OpenNewUser会将m_pxPlayerObject置NULL，但旧CPlayerObject的m_pUserInfo反向裸指针未在CloseUserHuman中清空；这是另一条需独立证明可达性的对象生命周期风险。


## 2026-12-11 本轮追加：ObjectEngine消息队列入队端与生命周期边界

固定源码 ObjectEngine.cpp@528852b610026b1a718c7427f510c9d2015885a。本轮回读AddProcess（约1067行）、AddDelayProcess（约1104行）及SendSocket（约3252行）。

- AddProcess先new _TPROCESSMSG，再判断!m_fIsGhost；仅非Ghost对象填充消息字段、复制pszData并PushQ到m_ProcessQ。若分配成功但对象为Ghost，函数直接跳过入队且没有delete该消息结构，形成条件性泄漏路径。
- AddDelayProcess不检查m_fIsGhost，分配成功后设置dwDeliveryTime=GetTickCount()+nDelay、填充参数、复制可选pszData并压入m_DelayProcessQ。
- SendSocket通过m_pUserInfo读取Gate索引、用户槽索引、socket，并把发送缓冲区压入m_pUserInfo->m_pGateInfo->m_xSendBuffQ；因此旧对象若保留指向已复用CUserInfo槽的m_pUserInfo，存在将消息头字段绑定到当前槽状态的静态可能，但仍需结合旧对象是否会产生/消费该消息及Gate指针更新时序验证，不能仅凭此断言消息已发出。
- 本轮在ObjectEngine.cpp中未发现CCharObject::Operate定义；全文件共3344行，AddProcess/AddDelayProcess属于生产端，尚未闭合消费端。下一步定位Operate实际定义、m_ProcessQ/m_DelayProcessQ的清空/析构行为和所有AddDelayProcess调用参数。

同时核验DBSvr/ProcessDBMsg.cpp：ProcessDBMsg工作循环每次PopQ一个DB消息并同步执行，再释放消息；目前看到的是单worker函数的串行消费语义。DB_SAVEHUMANRCD调用SaveHumanRcd后不检查其BOOL返回值，仍执行SaveHumanMagicRcd和SaveGenItemRcd；所以主角色UPDATE失败时，附属表仍可能被更新，形成跨表快照不一致。SaveHumanMagicRcd与SaveGenItemRcd均先删除该角色所有对应行，再逐条插入，代码片段未见事务包裹。


## 2026-12-11 本轮追加：CPlayerObject::Operate队列消费与字符串释放对照

固定源码 ObjectPlayer.cpp@b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162、ObjectMonster.cpp@a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874、ObjectEngine.cpp@528852b610026b1a718c7427f510c9d2015885a。

- 消费端定位：CPlayerObject::Operate定义在ObjectPlayer.cpp约2118行。先Run，再处理延迟队列，最后处理普通队列；两队列均按进入循环时GetCount()快照限制本轮消费数。
- 延迟队列：未到期消息Pop后重新Push并continue；到期消息执行switch后只delete _TPROCESSMSG，没有delete[] pszData。若未来或当前存在非空延迟负载生产者，则对应字符缓冲区泄漏。已定位的ObjectPlayer.cpp所有AddDelayProcess调用传NULL；已定位的ObjectMonster.cpp调用也传NULL，故实际触发尚未证实。
- 普通玩家队列：switch结束后显式检查pszData，非空时delete[]并置NULL，再delete消息对象。因此普通队列数据负载有释放闭环。
- CMonsterObject::Operate（ObjectMonster.cpp约891行）延迟队列同样只delete消息对象而不释放pszData；普通队列释放策略尚需与其生产者一起核查。
- 该结论仅适用于当前读取到的玩家/怪物Operate实现；不能把所有CCharObject子类统一概括为同一种队列释放策略。

理解边界：已定位玩家队列消费端，但尚未穷尽所有AddDelayProcess调用点，也未检查全部怪物普通队列生产者；故专项理解仍未完成。


## 2026-12-11 本轮追加：延迟队列负载调用来源穷尽核验；WHDXGraphic职责边界

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

GameSvr目录共49个条目，其中48个C/C++源文件及头文件分批读取并检索AddDelayProcess。业务调用点共14处：ObjectEngine.cpp 6处、ObjectMonster.cpp 3处、ObjectPlayer.cpp 5处；逐处参数均传NULL作为pszData。其余匹配为函数定义、声明，以及UpdateDelayProcess将原pszData转交给AddDelayProcess的转发，不是新的独立业务调用点。结论：延迟队列消费端确实缺少对非空pszData的delete[]，但在本次穷尽的GameSvr调用点中未找到非空负载，因此现有业务路径未证明触发该泄漏。

WHDXGraphic.cpp全文件6295行关键字扫描和局部源码回读显示，该文件职责是CWHDXGraphicWindow显示设备与Surface绘制：例如DrawWithImage接收WORD* pwSrc像素缓冲区，锁定BackBuffer后逐像素拷贝（0值作为透明像素），最后Unlock。文件内未发现RLE/WIL/WIX解析、资源文件读取入口。故此文件是渲染输出层，不是Mir资源包解码器；资源解码研究应转向WindHorn目录内资源管理/纹理加载文件，并追踪pwSrc上游来源。


## 2026-12-11 纠正与追加：WHDXGraphic.cpp确实包含RLE像素流解析

**纠正上一条“WHDXGraphic.cpp未发现RLE/WIL/WIX解码”的判断。** 该文件没有RLE字符串标签，但大量函数用0xC0/0xC1/0xC2/0xC3控制码遍历压缩像素流。特别是DrawWithImageForCompMemToMem（约1718行起）：按每行长度表定位行数据，0xC0读取跳过宽度并推进行像素坐标；0xC1读取长度并复制后续WORD像素；0xC2/0xC3读取像素段并以两个指定颜色之一做颜色调制。多个函数实现不同裁剪、混色、阴影/状态变体。此前将WHDXGraphic描述为纯Surface显示层的结论撤销。

资源链：ImageHandler::LoadAllImage加载一组预定义WIL文件并调用CWHWilImageData::NewLoad；NewLoad读取同名WIX头及偏移表，再打开/映射WIL；NewSetIndex按索引偏移定位NEWWILIMAGEINFO和帧数据；Actor绘制代码把m_pbCurrImage送入WHDXGraphic的压缩绘制函数。纹理路径另由AddTextr→D3DWILTextr_CreateEmptyTexture→RestoreEx→CopyDataToSurface处理，后者也实现C0跳过、C1拷贝。

已确认新格式头字段包括尺寸、绘制偏移、阴影标志/阴影偏移、数据长度；WIX包含图像计数与偏移数组。待进一步核验文件读取长度、句柄检查/释放、索引边界检查、压缩数据长度和输出尺寸边界，以及C2/C3在不同函数族中的一致语义。上述静态风险尚未动态复现。



## 2026-12-11 本轮补充：WIL/WIX索引边界、资源释放与压缩绘制函数族对照

固定源码：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮通过仓库递归Tree确认文件路径，再按固定commit读取 `WHDXGraphic.cpp`、`WHWilTexture.cpp`、`WHWilImage.cpp/.h`、`WHEngine.h`。

### 新增源码证据

1. `WHDXGraphic.cpp` 中确认多个压缩绘制函数族都解析同一类行长度表与C0-C3流：`DrawWithImageForCompMemToMem`（约1724行）、`DrawWithImageForComp`两种重载（约1985、2257行）、`DrawWithImageForCompClipRgnBase`（约2528行）、ClipRgnColor/Gray变体（约3999、4326、4704行）、`DrawWithImageForCompColorToMem`（约5126行）、`DrawWithImageForCompToMem`（约5430行）。C0推进透明/空白跨度；C1携带原始WORD像素段；C2/C3携带像素段并分别选择两种调色颜色。裁剪函数仍需逐个完成左右边界、行跨度、目标pitch和颜色处理对照。
2. 对照 `WHWilTexture.cpp` 的 `CopyDataToSurface` 与 `CopyDataToSurfaceToSurface`：两处循环只识别C0和C1，没有C2/C3分支；而WHDX直接绘制函数存在C2/C3处理。这说明纹理复制路径与直接绘制路径不是功能完全等价的通用解码器。是否因纹理输入只会出现C0/C1、或纹理路径遗漏调色像素，必须继续追踪调用方与样本数据，当前不下结论。
3. `WHEngine.h` 定义的 `SAFE_DELETE(p)` 实际使用标量 `delete (p)`，不是 `delete[]`。因此 `WHWilImage.cpp::NewLoad` 非内存映射分支以 `new BYTE[dwFileSize]` 分配，而 `Destroy()` 使用 `SAFE_DELETE(m_pbStartData)`，形成确定的分配/释放形式不匹配（应进一步核验项目编译器/运行时行为，但源码语义上应改为数组释放）。
4. `NewLoad()` 成功打开WIX后读取头和偏移数组，成功路径只见 `CloseHandle(hWilFile)`，没有关闭 `hWixFile`；失败分支及MapView失败分支则有关闭WIX。与旧 `Load()` 的成功路径不同，NewLoad成功路径存在WIX句柄未关闭的静态资源泄漏候选。
5. `NewLoad()` 和旧 `Load()` 均用 `if (hWixFile)` 判断CreateFile返回句柄；Win32失败值为 `INVALID_HANDLE_VALUE`，不是NULL。NewLoad随后没有校验WIX头读取字节数、索引数组读取字节数；非映射分支也没有校验WIL读取字节数。以上是静态错误检查缺失，不代表已观察到文件损坏或运行时崩溃。
6. `NewSetIndex()` 的条件表达式先读取 `pnPosition[dwIndex]`，之后才检查 `dwIndex < nIndexCount`；无符号DWORD的 `dwIndex >= 0` 条件恒真。越界索引可能在检查前访问数组外部，需修正检查顺序并验证索引数量/偏移有效性。
7. `NewLoad()` 调用 `NewSetIndex(0)` 时忽略其BOOL结果，之后无论首帧索引是否有效都返回TRUE；调用者可能拿到成功状态但当前帧指针未建立。还需检查ImageHandler上层是否校验图像记录指针。
8. `NEWWILIMAGEINFO`字段包括width/height/pivot、shadow标志及shadow pivot、dwImageLength；`NEWWIXIMAGEINFO`包括标题、索引数量与偏移数组。当前仅确认结构定义，尚未从完整格式写入端核对版本、偏移单位、打包对齐和dwImageLength实际约束。

### 统计口径

本轮是针对性分段读取与跨文件核验，没有新增任何文件从第1行到末行的完整阅读审计，因此常规统计保持425/495完整阅读、422/495理解完成；三个超大文件专项仍是“完整阅读、深入理解未完成”。Android设备/模拟器无新截图或连续移动验收证据，独立复刻可执行度仍为0%。
