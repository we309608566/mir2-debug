# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T17:16:00Z
- 文件清点：495/495
- 常规完整阅读：283/495（57.17%）
- 源码理解完成：211/495（42.63%）
- 已读但理解未完成：72
- 尚未完整阅读：212
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增4个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameSvr/Handler_Magic.cpp` | 45 | `0b6d9fd533f0c9df7f4231f441b483220e21b524` |
| `GameSvr/GameSvr.h` | 204 | `30cc2a95b456c817df0755420814051208446d5c` |
| `GameSvr/Global.h` | 84 | `c81a2afa5beb627ee6ee1c01a63315ac58206f40` |
| `GameSvr/ObjectNPC.cpp` | 9 | `8f9451b831984d322ada9c10f1e5bb9315410f53` |

### 分析结论

- Handler_Magic.cpp：技能升级由训练经验阈值触发，扣除阈值、提升等级并安排延迟处理；随机防御计算存在随机模数差值边界风险。
- GameSvr.h：明确Gate双重OVERLAPPED操作槽、接收缓冲区、发送队列和用户对象组成；固定容量、异步操作生命周期及裸指针所有权是关键风险。
- Global.h：服务器大量依赖进程级全局可变状态；Android客户端应抽离服务上下文，不应复制这套Win32全局组织。
- ObjectNPC.cpp：只设置NPC运行周期、搜索周期和灯光，没有实现AI行为，后续需要追踪调用链。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameSvr/GameSvr.cpp`
- 源SHA：`ae2e86f52de8aef3b8f902a70bbb868106c86234`
- 请求范围：1–500；实际返回292行，确认EOF为292行。
- 本轮唯一覆盖：1–292，共292行，无重复；专项文件完成。

### 分析要点

- WinMain依次执行InitApplication、InitInstance，再进入Win32消息循环。
- InitApplication注册服务端主窗口类；InitInstance初始化OLE、公共控件、主窗口、工具栏、状态栏、日志ListView及子类窗口过程。
- 网络启动通过WSAStartup(MAKEWORD(2,2))；随后初始化随机数种子。
- 配置通过HKLM注册表读取Installed和Device；数据库连接使用固定的Mir2_Common/sa/prg及配置数据库名/sa/prg。
- ODBC诊断回调将多字节错误状态/描述转换为TCHAR后写日志。
- 日志窗口最多保留500项；InsertLogMsgParam使用_stprintf格式化固定缓冲区，存在格式串/长度控制风险。
- InitInstance中WSAStartup成功后，若后续配置/数据库初始化失败，缺少统一回滚；OleInitialize、Winsock、窗口及数据库对象的销毁需在MainWndProc/退出路径核验。
- jRegGetKey调用未提供缓冲区长度，Device读取到固定wszDatabase缓冲区但底层接口无法验证容量；读取结果也未检查。
- 数据库连接凭据硬编码在程序中，部署与安全边界较弱。
- 该文件只呈现GUI进程入口和基础服务环境；真正的地图、玩家、线程和socket服务启动还需沿MainWndProc及消息命令继续追踪。

## 下一步

- 常规线：继续GameSvr初始化、主窗口消息处理、地图/玩家数据加载相关源码。
- 大文件线：继续GameSvr/MainWndProc.cpp或核心消息处理文件，追踪服务真正启动与关闭顺序。
- 重点风险：异步收发缓冲区生命周期、OVERLAPPED槽位复用、固定缓冲区、全局状态并发和初始化失败回滚。
