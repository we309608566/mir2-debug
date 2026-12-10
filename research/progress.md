# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T16:48:00Z
- 文件清点：495/495
- 常规完整阅读：275/495（55.56%）
- 源码理解完成：203/495（41.01%）
- 已读但理解未完成：72
- 尚未完整阅读：220
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增4个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameGate/GameGate.dsp` | 227 | `c4ad925aebf8a2e584d648c6f1a9aecad0806ce1` |
| `GameGate/GameGate.rc` | 173 | `ee0026bf775e9d25d360c507d0f11a9edc0436f1` |
| `GameGate/RESOURCE.H` | 52 | `2061f7819249d96b6c847bb9e23e9beb4659428a` |
| `GameGate/ReadMe.txt` | 24 | `38d36f647b3bc6dd2bee7d30ad049e3480257135` |

### 分析结论

- DSP确认GameGate的Win32 x86工程依赖闭包：网络收发、协议编解码、注册表配置、线程函数和同步对象均编入工程。
- RC资源脚本定义韩国语菜单、配置对话框、图标和工具栏；资源语言/字体与Android UI需要解耦。
- 资源ID按资源类型复用；菜单Exit资源值与RESOURCE.H中的IDM_EXIT定义不一致，需核对窗口消息路径。
- ReadMe旁证服务线程模型为一个Accept线程、每CPU两个IOCP Worker线程；仍以线程创建实现为准。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameGate/ServerSockMsg.cpp`
- 源SHA：`40b12227a32985dfb1724e506230c0dbdd49155e`
- 请求区间：121–280；实际返回94行，文件在第214行结束。
- 本轮新增唯一覆盖：121–214，共94行，无重复。
- 与上一轮1–120合计专项覆盖1–214，共214行，已到EOF。

### 本段分析

- Accept线程完成会话字段部分初始化、将socket关联IOCP、投递首次Recv，并向上游发送GM_OPEN。
- CloseSession把会话槽标为空并关闭socket，但没有显示等待/取消该会话所有挂起IOCP操作。
- ServerWorkerThread对完成字节数为0的情况直接发送GM_CLOSE并关闭会话；未检查GetQueuedCompletionStatus的BOOL返回值及OVERLAPPED指针有效性。
- 接收分支把完成字节数累加到bufLen，再按`!`拆包，分配发送队列节点并投递上游队列；未见bufLen与DATA_BUFSIZE的充分边界验证。
- 投递下一次Recv失败后直接CloseSession；IOCP完成通知与槽位复用之间存在竞态风险。
- 该线程循环没有展示发送完成分支；需检查是否依赖其他文件/消息队列发送路径。ReadMe所称每CPU两倍worker线程仍需从初始化函数核验。

## 下一步

- 常规线：继续阅读GameGate项目剩余资源/工程元数据及Def网络处理实现，核对IOCP线程创建、socket清理和配置入口。
- 大文件线：ServerSockMsg.cpp专项已到EOF；转向GameGate线程/通信实现，或对其与Def/ServerSockHandler进行调用链交叉分析。
- 优先核验：IOCP完成事件错误路径、零字节断开、CloseSession与会话槽复用竞态、异步发送缓冲区生命周期。
