# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T18:02:00Z
- 文件清点：495/495
- 常规完整阅读：297/495（60.00%）
- 源码理解完成：225/495（45.45%）
- 已读但理解未完成：72
- 尚未完整阅读：198
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增5个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameSvr/ProcessUserMsg.cpp` | 4 | `3a5c53a1ad2b8cee2195aad872ff9ebe9b7645f1` |
| `GameSvr/SockMsg_LogSvr.cpp` | 33 | `75a626cb9a9533a7a9c542196822cd8c032b3ea7` |
| `GameSvr/ObjectScripter.cpp` | 49 | `d5623d0281d8a59c824f10265d848d59c62f898f` |
| `ManConsole/ConsoleSocket.cpp` | 35 | `92a818f2252c6a8631882795b73f37905027b43c` |
| `LoginGate/IOCPFunc.cpp` | 53 | `9eb864ad467c232187e144edfedc9247619ccbf7` |

### 分析结论

- ProcessUserMsg.cpp只有协议标记宏，没有消息处理逻辑。
- SockMsg_LogSvr.cpp的FD_READ路径未处理recv错误及满缓冲区，存在负索引/越界写风险；收到数据目前没有解析。
- ObjectScripter会随机行走或构造聊天/GM命令，经6-bit编码后进入玩家说话处理入口；需要核验GM权限边界、编码长度和地图对象生命周期。
- ManConsole的ConsoleSocket.cpp仅有空构造/析构，没有实际socket处理。
- LoginGate的IOCP辅助代码仅实现旧Windows版本判断；工作线程创建函数被注释，版本结构初始化及API返回值检查不足。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/LoginSvr/LoginSvr.cpp`
- 源SHA：`9e227fa370471b113b09c9ac29eb4485d6819eba`
- 请求范围：1–500；实际返回284行，确认EOF为284行。
- 本轮唯一覆盖：1–284，共284行，无重复；专项文件完成。

### 分析要点

- WinMain执行窗口类注册、窗口创建及消息循环；IOCP可用性检查代码被注释。
- InitInstance初始化OLE、公共控件、主窗口、工具栏、状态栏、日志ListView和Winsock，再初始化数据库管理器。
- 数据库初始化硬编码使用`Mir2_Account`、`sa`、`prg`，属于严重凭据配置风险；初始化结果没有检查。
- WNDCLASS未清零，字段完整性依赖逐项赋值；窗口/工具栏/ListView创建结果没有统一检查。
- WSAStartup失败直接返回，前面已创建的OLE/窗口控件资源没有回滚；后续也未见WSACleanup/OleUninitialize。
- 日志列表最多保留50项，但InsertLogMsgParam使用`_stprintf`写入固定256字符缓冲区，格式串和参数长度可能造成溢出。
- InsertLogMsg对长度判断使用`<=256`，而缓冲区容量为256字符时应保证最大有效长度不超过255且有终止符。
- InitInstance的GetDBManager()->Init硬编码凭据和返回值未处理，需追踪DBManager实现与退出清理顺序。

## 下一步

- 常规线：继续GameSvr事件/用户消息处理和LoginSvr网络消息实现，确认空壳文件是否由其他模块承载实际逻辑。
- 大文件线：继续阅读LoginSvr/MainWndProc.cpp并交叉追踪服务启动、停止、socket关闭和数据库清理。
- 优先风险：登录服务器recv边界、硬编码数据库凭据、日志格式化缓冲区、脚本对象GM命令入口权限。


## 2026-12-10 本轮源码阅读进度（15:01 UTC）

### 常规完整阅读新增
- `LegendOfMir2_Server/GameSvr/ProcessNPC.cpp`：完整覆盖1–119行；源SHA `e24a52ada2fe0b02ff212a46dc7ed2d21708537f`。理解脚本定时调度、商人/事件处理、NPC周期运行与视野搜索、昼夜状态更新、线程CPU耗时统计及状态栏刷新。风险包括全局终止标志/对象链表跨线程同步、遍历回调期间对象生命周期、工作线程同步SendMessage引发退出死锁，以及句柄/系统调用错误检查不足。

### 最新审计统计（以audit JSON逐项计数）
- 常规完整阅读：298/495（60.20%）。
- 理解完成：226/495（45.66%）。
- 已读但理解未完成：72；尚未完整阅读：197；partial：0。
- Android独立复刻可执行度：0%（本轮无Android实现、构建及模拟器/设备验收证据）。


## 2026-12-10 本轮源码阅读进度（15:35 UTC）

### 常规完整阅读新增
- `LegendOfMir2_Server/GameSvr/ProcessEvents.cpp`：完整覆盖1–99行；源SHA `b93f190dab2ad7f4d05df2d3b02f8024a9ddd744`。理解事件调度、关闭事件延迟销毁、结界对象和关联事件清理流程；风险集中在回调重入、链表节点有效性和裸指针所有权。
- `LegendOfMir2_Server/GameSvr/ProcessMerchants.cpp`：完整覆盖1–81行；源SHA `1a09d7a7f952cd797a7dfc64cb84a3f90596e45a`。理解商人首次创建、地图登记、全局列表维护及周期性视野/赛跑处理；风险包括创建/插入结果未检查、配置字段长度、初始化竞态和失败后不重试。

### 最新审计统计
- 常规完整阅读：300/495（60.61%）。
- 理解完成：228/495（46.06%）。
- 已读但理解未完成：72；尚未完整阅读：195；partial：0。
- Android独立复刻可执行度：0%（本轮没有Android实现、构建和模拟器/设备验收证据）。


## 2026-12-10 本轮源码阅读进度（16:05 UTC）

### 常规完整阅读新增
- `LegendOfMir2_Server/Def/ServerSockHandler.cpp`：完整覆盖1–284行；源SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`。分析线程创建、Socket监听/连接、IOCP worker初始化与错误处理。主要风险：启动失败时Socket/IOCP/worker资源回滚不足，连接失败残留句柄，线程关闭句柄但未等待线程结束。
- `LegendOfMir2_Server/GameSvr/GameSvr.cpp`：完整覆盖1–292行；源SHA `ae2e86f52de8aef3b8f902a70bbb868106c86234`。分析服务入口、窗口/UI初始化、Winsock、注册表、数据库连接与日志控件。主要风险：初始化回滚缺失、数据库连接结果未检查、硬编码凭据、GDI画刷泄漏、格式化日志缓冲区越界和Win32句柄宽度问题。

### 最新审计统计
- 常规完整阅读：302/495（61.01%）。
- 理解完成：230/495（46.46%）。
- 已读但理解未完成：72；尚未完整阅读：193；partial：0。
- Android独立复刻可执行度：0%（本轮无Android实现、构建及模拟器/设备验收证据）。


## 2026-12-10 本轮源码阅读进度（16:25 UTC）

### 常规完整阅读新增
- `LegendOfMir2_Server/GameSvr/ObjectPlayerSaid.cpp`：完整阅读，源SHA `520cd0e3e33fd987eaabc8d14765beb3e2a1d9f0`。理解命令列表生命周期、6-bit聊天解码、管理员命令/喊话/私聊/普通聊天分流。重点风险：解码长度边界、固定聊天缓冲区越界、AddRefMsg是否复制栈缓冲区。
- `LegendOfMir2_Server/GameSvr/ObjectScripter.h`：完整阅读，源SHA `9f1690e7963734eda8daab0a94bf223183c0a2a3`。明确脚本角色继承、FILE句柄及运行时字段；具体行为需结合实现文件。
- `LegendOfMir2_Server/GameSvr/StdAfx.cpp`：完整阅读，源SHA `bf3b856feb6fcd40141b50b0fe7aa2fd700cb22d`。确认其仅承担预编译头编译单元职责，无业务逻辑。

### 最新审计统计
- 常规完整阅读：305/495（61.62%）。
- 理解完成：233/495（47.07%）。
- 已读但理解未完成：72；尚未完整阅读：190；partial：0。
- Android独立复刻可执行度：0%（本轮没有新增Android实现、构建或模拟器/设备验收证据）。


## 2026-12-10 本轮源码阅读进度（最新复核）

### 常规完整阅读新增
- `LegendOfMir2_Server/GameSvr/Handler_CommonDB.cpp`：完整覆盖1–553行；源SHA `579daf57c2173dc5c084684c9f8fe77fd88cfbe3`。理解公共数据库配置加载链：地图元信息、普通/特殊物品、怪物刷新与种族/掉落、商人、魔法、地图移动事件及查询辅助函数。主要风险：数据库记录集创建/执行/读取失败路径不完整；多处strcpy固定数组；InitMonItemInfo的怪物索引缺少下界检查且允许等于数量；GetMagicInfo先按外部ID直接索引数组再检查，存在越界风险；掉落数量/索引与随机取模边界需校验。

### 最新审计统计（逐文件JSON计数）
- 常规完整阅读：306/495（61.82%）。
- 理解完成：234/495（47.27%）。
- 已读但理解未完成：72；尚未完整阅读：189；partial：0。
- Android独立复刻可执行度：0%（本轮没有新增Android实现、构建或模拟器/设备验收证据）。


## 2026-12-10 本轮源码阅读进度（本次新增）

### 常规完整阅读新增
- `LegendOfMir2_Server/GameSvr/Handler_Item.cpp`：完整覆盖1–346行；源SHA `535128404c6e7c95ab5963425b03ad5d3feedfb1`。分析物品标准字段转换、强化随机属性生成、武器/防具/饰品属性合成及角色附加能力累计。风险：随机模数nRandom为0、物品名称复制边界、客户端记录指针和用户物品指针未检查、强化属性数组容量/初始化依赖、能力累计溢出。

### 最新审计统计（逐文件JSON计数）
- 常规完整阅读：307/495（62.02%）。
- 理解完成：235/495（47.47%）。
- 已读但理解未完成：72；尚未完整阅读：188；partial：0。
- Android独立复刻可执行度：0%（无新增Android实现、构建或设备验收证据）。


## 2026-12-10 本轮源码研究新增

### 常规逐文件阅读
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp`：完整阅读1–752行，源SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`。梳理地图文件加载、地图格、对象列表、阻挡/事件/门、对象查询及掉落位置。重点风险：FreeMapData先清空地图头再计算释放循环长度；IsValidObject疑似错误覆盖输入对象指针；路径拼接无边界；地图文件读取长度/尺寸未充分验证；对象列表锁被注释并发风险。
- `LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp`：完整阅读1–349行，源SHA `4620b39f686b840d3dc2b2699454b556471de7b6`。梳理DB服务器协议拆包、认证校验、人物与物品/魔法/坐骑数据解码、制装回包及连接事件。重点风险：FD_READ收包后缓冲区越界、残包拼接长度未充分约束、全局残包状态并发隔离、nRecog裸指针反解引用、报文长度与记录数量不匹配、线程启动失败处理不足。

### 最新审计统计
- 完整阅读：309/495（62.42%）。
- 理解完成：237/495（47.88%）。
- 已读待理解：72；未完整阅读：186；部分阅读：0。
- Android独立复刻可执行度：0%（本轮无新增Android实现、APK构建或模拟器/设备验收证据）。


## 2026-12-10 本轮源码研究新增

### 常规逐文件阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.h`：完整阅读1–334行，源SHA `4a03a5aeb32d2c6b7c2ae4b60a0a235eaaa90c9c`。理解怪物种族ID、基类AI状态/计时字段、行为虚函数以及鸡、祖玛、蜂后、双斧、闪电僵尸、沙怪、白骨、喷吐蜘蛛、神兽等派生类型的声明关系。
- `LegendOfMir2_Server/GameSvr/ObjectPlayerAdmin.cpp`：完整阅读1–303行，源SHA `a0672969cdc802d5e29310ea6bb66f0180575e84`。理解管理员命令对装备前缀、地图传送、怪物/宝宝召唤、物品生成、职业/技能修改和外观设置的处理。

### 最新审计统计
- 完整阅读：311/495（62.83%）。
- 理解完成：239/495（48.28%）。
- 已读待理解：72；未完整阅读：184；部分阅读：0。
- Android独立复刻可执行度：0%（本轮无新增Android实现、APK构建或模拟器/设备验收证据）。


## 2026-12-10 新增源码阅读

### 常规逐文件线
- `GameSvr/ObjectPlayerAdminSaid.cpp`：完整阅读1–347行。理解管理员聊天命令的动态加载、参数拆分、命令匹配及GM功能分派。发现命令前缀匹配、参数边界、录制文件句柄和脚本对象创建等风险。
- `GameSvr/ProcessMonster.cpp`：完整阅读1–213行。理解怪物派生类工厂、区域刷新函数、刷新周期和怪物AI调度线程。发现怪物种族索引/地图指针未校验、寻路结果未检查、AI列表循环疑似越界、对象删除与地图/主人引用清理需核验等风险。

### 审计统计（本次核验）
- 完整阅读：313/495（63.23%）；理解完成：241/495（48.69%）。
- 已读待理解：72；未完整阅读：182；部分阅读：0。
- Android独立复刻可执行度：0%（本轮无实现、构建或设备验收证据）。


## 2026-12-10 新增源码阅读

### 常规逐文件线
- `LoginSvr/LoginSvr.cpp`：完整阅读1–285行。理解登录服务器GUI入口、窗口/工具栏/状态栏/日志列表初始化、Winsock启动和DBManager初始化；发现硬编码数据库凭据、初始化回滚与资源字符串格式化风险。
- `LoginGate/LoginGate.cpp`：完整阅读1–258行。理解登录网关GUI入口、IOCP可用性检查、窗口控件初始化、Winsock启动及首次运行注册表配置对话框；后续需阅读MainWndProc和服务网络模块。

### 审计统计
- 完整阅读：315/495（63.64%）；理解完成：243/495（49.09%）。
- 已读待理解：72；未完整阅读：180；部分阅读：0。
- Android独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）。


## 2026-12-10 新增源码阅读

### 常规逐文件线
- `LoginSvr/MainWndProc.cpp`：完整阅读1–292行。理解登录服务器启动/停止服务消息、从数据库加载区服列表、构造区服列表字符串、创建网关通信socket及窗口退出清理。发现固定数组strcpy/strcat越界风险、数据库记录集未检查、线程句柄遮蔽和跨线程直接操作UI等问题。
- `SelGate/LoginGate.cpp`：完整阅读1–257行。理解选区网关Win32入口、宏控制的IOCP检查、UI与日志初始化、Winsock启动及首次运行配置流程；注意该文件属于SelGate，不能与LoginGate工程混淆。

### 审计统计
- 完整阅读：317/495（64.04%）；理解完成：245/495（49.49%）。
- 已读待理解：72；未完整阅读：178；部分阅读：0。
- Android独立复刻可执行度：0%（本轮无新增Android实现、构建或设备验收证据）。


## 2026-12-10 本轮源码研究新增（15:27 UTC）

### 常规逐文件阅读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：本轮新增分段覆盖1–780行（1–260、261–520、521–780），源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。该文件总字节数233,623，尚未读至EOF，因此仅计partial，不计完整阅读。已梳理DirectDraw图形窗口构造/创建、窗口消息与活动标志、显示设备选择、DirectDraw/Direct3D对象创建销毁、显示模式Reset、主/后台表面与clipper初始化。
- 已识别关键错误：Create把`SUCCEEDED(...)`布尔值赋给HRESULT后再判断；CreateDXG使用`FAILED(hr == CreatePrimarySurface())`，把HRESULT比较结果传入FAILED；ResetDXG同样把`FAILED(CreateDXG())`结果赋给hr；DestroyDXGObjects在检查m_pDD之前调用RestoreDisplayMode。以上均需结合完整调用链复核，但属于明确的控制流/错误检查缺陷。

### 审计统计（本轮写入JSON后复核）
- 完整阅读：317/495（64.04%）；理解完成：245/495（49.49%）。
- 已读待理解：72；部分阅读：1；尚未开始：177。
- 本轮未新增Android实现、APK构建或模拟器/设备验收证据，可执行度仍为0%。


## 2026-12-10 本轮源码研究新增（15:31 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/GameSvr/MainWndProc.cpp`：完整覆盖1–280行，源SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`。理解GameSvr主窗口的服务启停、数据库配置初始化、地图加载线程、GM命令表、DB服务器连接、配置释放与socket消息分发。重点风险：初始化失败返回值被当作地图指针传入线程；线程句柄未检查/等待/关闭；停止时可能在线程仍使用配置数组前释放资源；searchTable读取长度未核验；注册表路径复制拼接无边界；WM_SIZE控件检查不完整。

### 本轮大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：本轮续读781–2340行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。累计专项覆盖1–2340行，文件尚未到EOF，仍为partial。新增分析DirectDraw表面创建收尾、ZBuffer/D3D状态、字体和GDI文本、字符串处理、RGB mask转换、绘图/裁剪、压缩像素流绘制及染色逻辑。发现CreateGameFont可能使用未初始化nYsize；StringPlus和vsprintf缺容量限制；GetDC/Lock失败路径处理不足；压缩像素流缺少长度/宽度验证；颜色通道比例有零分母风险。

### 审计统计（JSON复核）
- 完整阅读：318/495（64.24%）；理解完成：246/495（49.70%）。
- 已读待理解：72；部分阅读：1；尚未开始：176。
- Android独立复刻可执行度：0%（本轮无新增Android实现、构建或设备验收证据）。


## 2026-12-10 本轮源码研究新增（15:36 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/LoginGate/ConfigDlgFunc.cpp`：完整覆盖1–75行，源SHA `9ac0e65ca27ca7d79e6272e60a90c53238323f24`。理解配置对话框的注册表读取/保存、登录服务器IP及端口、本地监听端口配置。发现IDOK缺少break导致保存后落入IDCANCEL并统一返回取消；GetWindowText长度参数字节/字符单位错误；端口没有数值/范围校验；注册表读写和控件句柄结果未检查。

### 大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：本轮新增2341–3380行，累计连续覆盖1–3380行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。尚未到EOF，仍为partial。新增分析裁剪压缩像素绘制、alpha混合绘制、两类投影阴影生成；明确0xC0透明run、0xC1复制run、0xC2/0xC3染色run，以及bOpa混合和阴影类型48/49/50行为。风险：BYTE通道差值下溢、bOpa范围未校验、阴影源指针未判空、Lock失败/空surface时未Unlock、压缩数据缺长度验证、阴影memcpy依赖源长度、投影坐标和pitch边界需继续核验。

### 审计统计（JSON复核）
- 完整阅读：319/495（64.44%）；理解完成：247/495（49.90%）。
- 已读待理解：72；部分阅读：1；尚未开始：175。
- Android独立复刻可执行度：0%（本轮无新增Android实现、APK构建或模拟器/真机验收证据）。


## 2026-12-10 本轮源码研究新增（15:42 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/LoginGate/MainWndProc.cpp`：完整覆盖1–240行，源SHA `d27c2d122d27c5cfa8c6395435ec6ae394e94a21`。理解服务启动/停止、socket监听和上游连接、菜单/工具栏状态、窗口布局及退出。重点风险：socket/IOCP初始化结果未检查即宣告启动成功；线程终止与等待代码被注释，停止时直接清socket和IOCP存在竞态；LoadString长度参数字节/字符单位错误。
- `LegendOfMir2_Server/LoginGate/ThreadFuncForComm.cpp`：完整覆盖1–49行，源SHA `e6d196468ffa62f629fed81fc4e558265b5719e9`。理解保活包`%--$`发送和断线重连定时器。风险：发送/注册表结果未检查；重连默认端口5000与启动默认5500不一致；socket状态并发访问无锁。

### 大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：本轮新增3641–3900行，累计连续覆盖1–3900行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，尚未确认EOF。新增`DrawWithABlendCompDataWithLightedColor`亮度增强压缩图绘制，系数0.3，支持透明/复制/染色run及裁剪。发现部分像素通道重组时移位字段疑似红蓝交叉，需后续核对。风险包括通道比例分母零、BYTE截断溢出、Lock失败清理、压缩流边界与pitch验证。

### 审计统计（重新核验）
- 完整阅读：321/495（64.85%）；理解完成：249/495（50.30%）。
- 已读待理解：72；部分阅读：1；尚未开始：173。
- Android独立复刻可执行度：0%（本轮没有新增Android实现、APK构建或设备验收证据）。


## 2026-12-10 本轮源码研究新增（15:48 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/GameSvr/resource.h`：完整覆盖1–130行并确认EOF，源SHA `e377f2c13f6dbefa561b481b3ea2831bf4125b89`。梳理GameSvr资源字符串、图标、菜单、工具栏、对话框、控件和命令ID。发现`IDS_CONNECT_LOGINSERVER`与`IDS_FETCH_MAGICDATA`共用ID 7，需结合`.rc`确认是否有意复用；资源ID有多段跳号，也需交叉核对资源表。

### 大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：新增3901–4420行，累计连续覆盖1–4420行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，尚未确认EOF。继续分析压缩图亮度增强绘制，并阅读两个`DrawWithImageForCompClipRgnColor`重载：wColor为0时转灰度并在焦点态提升亮度0.6；非零时按源像素比例染成指定颜色；支持50%混合或直接覆盖。发现部分路径RGB打包移位疑似红蓝交叉，需结合像素格式核验；另有BYTE截断后钳位、mask除零、Lock失败清理和压缩流边界风险。

### 审计统计
- 完整阅读：322/495（65.05%）；理解完成：250/495（50.51%）。
- 已读待理解：72；部分阅读：1；尚未开始：172。
- Android独立复刻可执行度：0%（本轮无Android实现、APK构建或设备验收）。


## 2026-12-10 本轮源码研究新增（审计时间 15:33 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/GameSvr/StdAfx.h`：完整覆盖1–113行并确认EOF，源SHA `bf265937af47d0a582c4b3ec2658cdaefbd13f9c`。梳理GameSvr预编译头、UNICODE/Winsock依赖、消息ID、搜索表结构、Def层协议/容器/数据库同步头及游戏对象包含链。风险包括ROUND/_MAX/_MIN宏参数缺少括号且重复求值、宏命名冲突、重型包含链/循环依赖、UNICODE定义与工程设置不一致，以及960格搜索表与运行时访问边界需核对。

### 大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：新增4421–4940行，累计连续覆盖1–4940行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，未确认EOF。继续分析压缩图指定颜色染色，并进入灰度绘制函数：普通像素根据通道计算灰度；C2/C3段按两种指定颜色着色。右边界裁剪循环的索引上限使用`sizeof(WORD)*(像素数)`，而左边界/整段路径使用除以2或直接按像素数，疑似造成源数据越读与目标缓冲区越界写，需用编码格式和边界用例确认。

### 审计统计
- 完整阅读：323/495（65.25%）；理解完成：251/495（50.71%）。
- 已读待理解：72；部分阅读：1；尚未开始：171。
- Android独立复刻可执行度：0%（本轮没有Android实现、APK构建或设备验收证据）。


## 2026-12-10 本轮源码研究新增（审计时间 15:34 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/GameSvr/Tables.h`：完整覆盖1–138行并确认EOF，源SHA `395e09acd3c3ace2ccb34079da95d6ac68fc4d67`。梳理怪物掉落、怪物静态属性、地图刷新点、地图信息、传送事件和商人配置结构。风险：固定char[14]字段长度依赖外部约束；若结构用于二进制读写需确认packing/版本；BYTE/WORD窄字段可能截断配置；怪物列表原始指针所有权和线程安全需追踪。

### 大文件专项续读
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：新增4941–5720行，累计连续覆盖1–5720行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，尚未确认EOF。完成灰度压缩图后段；阅读`DrawWithGrayBackBuffer`及两个ToMem压缩图解码函数。ToMem路径按C0透明、C1复制、C2/C3染色解码并写目标矩形。新风险：灰度背景函数固定处理800x500，未见surface尺寸核验；Lock后lpSurface为空直接返回而未Unlock；ToMem输出游标跨run/行边界需要验证；存在`nCheck==17`调试残留；颜色mask比例除零和压缩流边界检查仍需核验。

### 审计统计
- 完整阅读：324/495（65.45%）；理解完成：252/495（50.91%）。
- 已读待理解：72；部分阅读：1；尚未开始：170。
- Android独立复刻可执行度：0%（无Android实现、APK或设备验收新增证据）。


## 2026-12-10 本轮源码研究新增（审计时间 15:36 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/LoginGate/IOCPFunc.h`：完整覆盖1–4行并确认EOF，源SHA `ea41db0a92e44281e6fac3a588f06de43b657788`。文件仅声明IOCP可用性检查和工作线程创建接口；实现及线程生命周期需在调用处核验。

### 大文件专项阅读完成
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：已连续覆盖1–6295行，并请求6296–6400确认无后续内容，EOF为6295行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。完整阅读已完成，深入理解状态仍待跨函数复核。新增阅读混合绘制、Present/RestoreSurfaces及DirectDraw/Direct3D设备枚举流程。新风险：临时缓冲分配未检查；源/目标交集尺寸及索引假设需证明；Lock后空surface返回未Unlock；Present恢复结果未检查；枚举模式/设备数组分配及设备全局数组容量未检查。

### 审计统计
- 完整阅读：326/495（65.86%）；理解完成：253/495（51.11%）。
- 已读待理解：73；部分阅读：0；尚未开始：169。
- Android独立复刻可执行度：0%（本轮无Android实现、APK或设备验收证据）。


## 2026-12-10 本轮源码研究新增（审计时间 15:37 UTC）

### 常规逐文件阅读新增
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：常规线独立重新覆盖1–2491行并确认EOF，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。梳理怪物通用AI、消息队列、目标/可见列表、掉落经验及多个派生怪物行为。风险集中在裸指针与64位指针转int、配置索引越界、队列空指针、物品掉落失败后仍移除节点、缓冲区溢出和随机模零。
- `LegendOfMir2_Server/LoginGate/LoginGate.h`：1–58行完整。确认CSessionInfo接收缓冲和'!'分隔符拆包；风险为ExtractPacket对未找到的memchr结果直接做指针差、bufLen/packetLen边界未验证。
- `LegendOfMir2_Server/LoginGate/RESOURCE.H`：1–41行完整。核对登录网关资源ID映射。
- `LegendOfMir2_Server/SelGate/SelGate.cpp`：1–242行完整并确认EOF。理解选区网关GUI、日志窗口、Winsock启动及注册表初始配置；发现IOCP检查注释掉、GetMessage错误分支缺失、Unicode LoadString长度单位、创建结果检查及WSACleanup等风险。

### 大文件专项线新增
- `LegendOfMir2_Client/GameProcess/Actor.cpp`：源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，本轮新增连续覆盖1–900行。已分析Actor初始化/销毁、状态颜色与特效绘制、按角色性别/动作/方向选择精灵帧、外观切换、动作帧更新、声音编号映射、行走和后退位移插值。初步风险：多处范围判断使用`< lower && >= upper`，条件不可能同时成立，导致非法动作/外观值未被拦截；怪物外观特殊方向switch存在fall-through，多个case最终被覆盖成方向1；SetMoving按帧数除法且未检查wFrmCnt为0；BackStepMoving按m_bBackStepFrameCnt除法且缺零检查；Create/ChangeFeature对image handler和索引表容量依赖外部保证。

### 审计统计
- 完整阅读：330/495（66.67%）；理解完成：257/495（51.92%）。
- 已读待理解：73；部分阅读：0；尚未开始：165。
- Android独立复刻可执行度：0%（本轮无Android实现、APK或设备验收证据）。


## 2026-12-10 本轮新增（审计时间 15:39 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/LoginGate/StdAfx.cpp`：1–8行完整；仅预编译头编译单元。
- `LegendOfMir2_Server/LoginGate/StdAfx.h`：1–66行完整；核对登录网关公共头、UNICODE宏、Winsock/项目依赖和消息/定时器ID。
- `LegendOfMir2_Server/SelGate/MainWndProc.cpp`：1–245行完整；理解服务启停、7100本地监听、5100上游连接、IOCP清理、日志配置；风险包括连接/监听失败仍切换运行态、线程停止代码注释、socket/IOCP竞态、RemoteIP读取失败及Unicode长度单位。
- `LegendOfMir2_Server/VirtualClient/VirtualClient.cpp`：1–233行完整；理解虚拟客户端启动、命令行IP、7000端口连接、日志与登录/注册对话框；风险包括无界lstrcpy写15字节IP缓冲、连接结果未检查、控件创建检查不足、socket关闭路径不清晰。

### 大文件专项线交叉核验（不重复计入已完成行覆盖）
- 对`LegendOfMir2_Client/GameProcess/Actor.cpp`的901–1500行做针对性复核。`SetMoved`按方向与m_bMoveSpeed提交逻辑格位移；`OnBackStep`将方向反转并固定6帧执行后退插值；`UpdatePacketState`仅在当前动作处于站立状态时从队列取出并分派SM_WALK/SM_RUN相关及受击/死亡/魔法消息。新风险：OnStruck按MAXHP计算比例，未见零除保护；消息解码结果未验证；特效CMagic分配/创建/入链失败未处理；StruckMsgReassign在队列重排中Pop后Push失败可能丢消息。该段属于全文件理解交叉核验，不增加Actor.cpp专项已覆盖行数。

### 最新统计
- 完整阅读334/495（67.47%）；理解完成261/495（52.73%）。
- 已读待理解73；部分阅读0；尚未开始161。
- Android复刻可执行度0%，无新增实现、APK或设备验收证据。


## 2026-12-10 本轮新增（审计时间 15:40 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/LoginSvr/AddSvrListFunc.cpp`：完整1–102行。理解服务器/网关条目对话框的注册表写入流程；新增按钮为空；IDOK贯穿IDCANCEL；标题路径拼接无界、GetWindowText长度单位错误、网关字符串缓冲区偏小、端口缺校验、注册表写入结果忽略。
- `LegendOfMir2_Server/LoginSvr/ConfigDlgFunc.cpp`：完整1–64行。理解配置对话框仅创建五列ListView，Tab代码注释，IDOK与IDCANCEL执行相同结束逻辑；未实现保存，控件/资源API结果及Unicode字符串长度存在风险。

### 最新统计
- 完整阅读336/495（67.88%）；理解完成263/495（53.13%）。
- 已读待理解73；部分阅读0；尚未开始159。
- Android复刻可执行度仍为0%，本轮无Android实现、APK、模拟器或真机验收证据。


## 2026-12-10 本轮新增（审计时间 15:41 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/LoginSvr/LoginSvr.h`：完整1–120行。梳理CUserInfo、CGateInfo、游戏/网关服务器信息、IOCP接收缓冲和`$`帧尾拆包；风险包括`ExtractPacket`未验证memchr、缓冲长度边界、构造状态未初始化、固定字段写入边界，以及心跳send结果未检查且sizeof字面量包含NUL。
- `LegendOfMir2_Server/LoginSvr/resource.h`：完整1–65行。梳理字符串、窗口/菜单/工具栏、配置对话框、控件和命令资源ID；多个不同资源符号共用101/102，需与.rc交叉确认资源类型命名空间；IDC_EDIT1与IDC_PORT是同ID别名。
- `LegendOfMir2_Server/LoginSvr/StdAfx.cpp`：完整1–7行，仅预编译头编译单元。
- `LegendOfMir2_Server/LoginSvr/StdAfx.h`：完整1–62行。梳理UNICODE、Winsock/Win32/控件头、Def层协议/队列/链表依赖、登录服务窗口/注册表/消息ID；风险包括头内定义UNICODE、Winsock包含顺序和WM_USER消息冲突需核对。

### 最新统计
- 完整阅读340/495（68.69%）；理解完成267/495（53.94%）。
- 已读待理解73；部分阅读0；尚未开始155。
- Android复刻可执行度仍为0%，本轮无Android实现、APK或设备验收证据。


## 2026-12-10 本轮新增（审计时间 15:43 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/ManConsole/ConsoleSocket.h`：完整1–44行。仅MFC CAsyncSocket派生壳，没有协议回调/实现。
- `ManConsole/ManConsole.cpp`：完整1–79行。MFC应用入口初始化socket并启动模态对话框；OK/Cancel处理为空。
- `ManConsole/ManConsole.h`：完整1–48行。声明CWinApp应用类和InitInstance。
- `ManConsole/ManConsoleDlg.cpp`：完整1–169行。标准About/图标/绘制对话框；控制台业务初始化仍为TODO，没有绑定列表、编辑框或网络命令。
- `ManConsole/ManConsoleDlg.h`：完整1–48行。对话框消息接口，无业务状态。
- `ManConsole/resource.h`：完整1–22行。定义对话框、图标、socket错误字符串、列表和编辑框ID；控件在当前实现未使用。
- `ManConsole/StdAfx.cpp`：完整1–7行，预编译头编译单元。
- `ManConsole/StdAfx.h`：完整1–27行，MFC核心、扩展、自动化、通用控件和MFC socket依赖。
- `LegendOfMir2_Server/SelGate/ConfigDlgFunc.cpp`：完整1–74行。读取/保存选区网关IP和端口；IDOK贯穿IDCANCEL，注册表与控件结果缺检查，Unicode GetWindowText长度单位错误，端口缺范围验证。
- `SelGate/IOCPFunc.h`：完整1–3行，仅声明IOCP可用性检查和工作线程创建接口。
- `SelGate/RESOURCE.H`：完整1–41行。整理选区网关资源和控件ID，101/102存在不同资源符号共用编号，需结合.rc核验。
- `SelGate/SelGate.h`：完整1–55行。定义IOCP会话接收缓冲与'!'帧尾拆包；ExtractPacket未检查帧尾、目标容量和bufLen边界，构造状态未初始化，memmove长度按固定缓冲剩余容量而非有效数据长度计算。

### 最新统计
- 完整阅读352/495（71.11%）；理解完成279/495（56.36%）。
- 已读待理解73；部分阅读0；尚未开始143。
- Android复刻可执行度仍为0%，本轮没有Android实现、APK或设备验收证据。


## 2026-12-10 本轮新增（15:46 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/SelGate/StdAfx.cpp`：完整1–8行，确认EOF；仅预编译头编译单元。
- `SelGate/StdAfx.h`：完整1–66行；理解UNICODE、Winsock/Win32及Def层依赖、消息/控件/定时器ID；需核对宏污染、Winsock包含顺序和WM_USER消息冲突。
- `SelGate/ThreadFuncForComm.cpp`：完整1–49行；理解保活`%--$`与断线重连；发现心跳发送结果未检查、RemoteIP读取失败仍使用0、默认重连端口5000与其他初始化配置可能不一致、缺少重连退避和socket并发同步。
- `Tools/EncodeSize.cpp`：完整1–61行；理解6-bit编码按目标长度截断并返回写入长度；尾部剩余字符写入前缺少容量复核，负长度未校验，输出不保证NUL终止，测试结构体未初始化。

### 最新统计
- 完整阅读：356/495（71.92%）；理解完成：283/495（57.17%）。
- 已读待理解：73；部分阅读：0；尚未开始：139。
- Android复刻可执行度：0%（本轮无Android实现、APK或模拟器/真机验收证据）。


## 2026-12-10 本轮新增（15:50 UTC）

### 常规逐文件线
- `LegendOfMir2_Server/Tools/test_encode.cpp`：完整1–145行。理解6-bit编码/解码及默认消息封装测试。风险：`memlen`假设输入必定NUL终止；解码函数未验证源字符串长度/字符范围上界，`tmp`可能在首次使用前未初始化（取决于输入分组路径）；解码不返回失败状态，消息包装函数忽略解码长度；输出不保证NUL终止。
- `VirtualClient/DlgFunc.cpp`：完整1–82行。理解虚拟客户端登录/新用户对话框和SendPacket。风险：可变参数以NULL哨兵终止，调用方契约不清；`wsprintf`及`lstrcat`对2048字节缓冲区无容量保护；发送长度未检查，send部分发送/错误未处理；静态序号并发不安全。
- `VirtualClient/InitClient.cpp`：完整1–78行。理解WSAAsyncSelect连接、FD_CONNECT/FD_CLOSE/FD_READ处理。风险：socket创建结果未检查；connect非WOULDBLOCK错误仍最终返回FALSE；FD_READ的recv返回SOCKET_ERROR或缓冲区满时仍写`szMsg[nLen]`，可越界；未处理分包/粘包；FD_CLOSE不关闭socket。
- `VirtualClient/InitClient.h`：空文件，确认0行；仍按仓库源文件清单登记为完整核验，理解状态标记为已理解（无声明内容）。

### 统计（以此前已核验progress.md统计为基线）
- 完整阅读：360/495（72.73%）；理解完成：287/495（57.98%）。
- 已读待理解：73；部分阅读：0；尚未开始：135。
- Android复刻可执行度：0%，本轮无Android代码、APK或设备验收证据。

**审计一致性说明：**主审计JSON当前仍停留在15:43的352/495、279/495；此前15:46四文件增量已写入本进度文档，但主JSON更新接口失败。本轮统计是在已记录的15:46进度基线上再增加4个文件，主JSON尚未同步，不能将其描述为已完成主审计JSON同步。
