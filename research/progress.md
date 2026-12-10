# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T17:30:00Z
- 文件清点：495/495
- 常规完整阅读：287/495（57.98%）
- 源码理解完成：215/495（43.43%）
- 已读但理解未完成：72
- 尚未完整阅读：208
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增4个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameSvr/ConfigDlgFunc.cpp` | 94 | `5e2f293110fa70d2b510ab2f982ff251d6384ec7` |
| `GameSvr/Global.cpp` | 144 | `9243d4080a89eda83695944b173e6a761935ee94` |
| `GameSvr/ItemHandler.h` | 98 | `c8fa838ea4e712a21fae780b3152d4c2ec0cfc93` |
| `GameSvr/MagicHandler.h` | 76 | `6e5bce173b47276d391e02f5ac051f735f1169d5` |

### 分析结论

- ConfigDlgFunc：发现Unicode下GetWindowText把字节数误作字符数、REG_SZ写入长度单位错误、IDOK落入IDCANCEL、配置值缺少校验等问题。
- Global.cpp：揭示服务端进程级全局状态与大量裸指针；静态数组10000槽与头文件最大用户数5000不一致，需查清设计意图。
- ItemHandler.h：物品模型覆盖基础属性、强化、元素属性和客户端记录映射；CMapItem.pItem使用LONG承载指针，64位移植存在截断风险。
- MagicHandler.h：保留33个技能协议编号和技能参数；随机威力计算及ROUND宏的类型/范围需进一步核验。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameSvr/MainWndProc.cpp`
- 源SHA：`15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`
- 请求范围：1–500；实际返回280行，确认EOF为280行。
- 本轮唯一覆盖：1–280，共280行，无重复；专项文件完成。

### 分析要点

- InitDataInDatabase按顺序加载魔法、怪物刷新、怪物种族、特殊/普通物品、商人和地图移动事件数据，最后读取ServerNumber并构建地图信息。
- IDM_STARTSERVICE先同步加载数据库标准数据，再创建InitializingServer线程；但线程句柄未保存，线程创建失败也未检查，随后立即切换菜单为运行状态。
- InitializingServer读取searchTable.tbl、循环LoadMap、加载GM命令列表、必要时弹出配置对话框，再连接DB服务器socket。
- searchTable.tbl读取没有核验ReadFile实际字节数，失败时全局搜索表可能保持未初始化状态。
- 地图路径通过lstrcpy/lstrcat拼接到固定256字符缓冲区，没有容量限制。
- IDM_STOPSERVICE设置终止标志后立即释放魔法/怪物/物品/商人/移动事件数据并卸载GM命令，没有等待InitializingServer线程结束；若后台仍在LoadMap或使用这些数据，会发生并发释放/Use-after-free。
- InitDataInDatabase失败返回FALSE（空指针），但启动命令仍把结果传给线程；InitializingServer随后按g_nNumOfMapInfo索引pMapInfo，存在空指针风险。
- UnInitializingServer释放标准数据数组，但本文件没有展示地图、socket、队列、用户与事件对象的完整关闭链。
- WM_CLOSE通过工具栏状态推断服务是否运行，再调用停止逻辑；句柄/状态不同步时可能漏停或重复释放。

## 下一步

- 常规线：继续GameSvr对象事件、玩家会话和数据加载模块，完整阅读并逐项记录。
- 大文件线：交叉追踪InitDataInDatabase调用的InitMagicInfo、InitMonsterGenInfo、InitMapInfo、LoadMap实现，验证初始化数据的所有权和失败回滚。
- 优先风险：服务启动/停止竞态、未等待初始化线程、地图路径缓冲区溢出、数据库配置对话框Unicode长度错误。
