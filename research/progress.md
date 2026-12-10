# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T17:02:00Z
- 文件清点：495/495
- 常规完整阅读：279/495（56.36%）
- 源码理解完成：207/495（41.82%）
- 已读但理解未完成：72
- 尚未完整阅读：216
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增4个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `Def/RegstryHandler.cpp` | 82 | `d61fcfa8af9bf18f90bb3b3c146390db85a6fd1f` |
| `GameSvr/capture.txt` | 10 | `11f62aecaf27fc52de1ae9a9a41c674bad84e23e` |
| `GameSvr/DataHandler.h` | 106 | `76d69f3e9b96835214d6381cdedd477923b2a7ea` |
| `GameSvr/FrontEngine.h` | 38 | `6bcabfd04860134ced392418b48f6a65064732a6` |

### 分析结论

- 注册表适配层缺少调用方缓冲区容量参数，读取结果未完整检查；Android应替换为明确容量与类型约束的配置存储接口。
- capture.txt是数字记录与韩文聊天样例，不应脱离解析代码推断字段协议。
- DataHandler.h定义地图文件头、瓦片/格子记录及地图对象查询接口；地图格子按`x * height + y`索引，文件结构有明确pack布局。
- FrontEngine.h展示角色加载准备结构，包含8096字节固定缓冲和多个计数；序列化长度、对象指针所有权需继续核验。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/Def/ServerSockHandler.cpp`
- 源SHA：`877461768c7f6c2ae1e554f1529f657b9e0152b0`
- 请求区间：1–400；实际返回284行，确认EOF为284行。
- 本轮唯一覆盖：1–284，共284行，无重复；专项文件完成。

### 分析要点

- InitThread使用_beginthreadex创建线程后立即关闭线程句柄；线程仍继续运行，但调用方无法等待该线程退出或取得退出码。
- InitServerSocket在bind/listen/IOCP线程初始化任一步失败时，没有统一关闭已创建socket和回滚资源。
- IOCP工作线程数量按处理器数乘nThread创建，线程创建中途失败时没有回收已创建的线程/IOCP。
- ConnectToServer先关闭旧socket，再创建新socket；创建失败和异步连接失败路径不够严谨，部分路径返回值语义不一致。
- ClearSocket设置linger为零后立即关闭，属于强制式关闭语义；调用方需理解未发送数据可能被丢弃。
- CheckSocketError通过WSAGETSELECTERROR解释异步选择事件；其错误码覆盖面较广，但默认返回TRUE会将未列举错误视为无错误。
- 交叉核验GameGate：ServerSockMsg的Accept/Worker线程正是此处创建的IOCP线程入口；CreateIOCPWorkerThread(1)实际为每CPU一个worker，而ReadMe描述每CPU两倍worker，存在文档与实现差异。需进一步核验其他初始化入口是否另有线程池配置。

## 下一步

- 常规线：继续GameSvr启动、全局状态和地图/角色加载相关头文件，逐个完整阅读。
- 大文件线：继续分析GameSvr核心初始化与网络处理调用链，核验GameGate/Def socket封装和游戏服线程模型差异。
- 重点风险：IOCP初始化失败回滚、线程句柄生命周期、固定缓冲区容量、注册表读取安全、地图二进制布局与坐标索引一致性。
