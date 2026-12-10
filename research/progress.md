# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T16:21:00Z
- 文件清点：495/495
- 常规完整阅读：265/495（53.54%）
- 源码理解完成：193/495（38.99%）
- 已读但理解未完成：72
- 尚未完整阅读：230
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增6个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameGate/ClientSockMsg.cpp` | 343 | `909963c13bf33fe41c1b3ef7dc8c04fe29f825d2` |
| `GameGate/ServerSockMsg.cpp` | 214 | `40b12227a32985dfb1724e506230c0dbdd49155e` |
| `GameGate/ThreadFuncForComm.cpp` | 47 | `5df1cd8f8d50df7d0d816b50dd1b3c825b5adb54` |
| `GameGate/ThreadFuncForMsg.cpp` | 146 | `d1a9f938b60ae08ebdf50be18f3880791058605b` |
| `GameGate/Abusive.cpp` | 72 | `edbf94ceb1f68e3ea89967722871b56a1d5a3ba2` |
| `GameGate/Abusive.h` | 14 | `b02dbb32815696e12e8d0f603fa9f1c0f19f3d4c` |

### 本轮分析结论

- GameGate客户端接收路径包含内部二进制消息头、残包缓存和`#...!`文本协议；残包缓存是全局共享，长度和帧头校验不足。
- Gate服务端使用IOCP接入客户端并转发数据；发送函数把栈缓冲区交给异步WSASend，生命周期不成立，且未处理部分发送。
- 消息线程负责队列转发、默认消息解码和CM_SAY敏感词处理；忙轮询、持锁发送、固定缓冲区和发送缓存清空策略均有风险。
- 敏感词列表固定为100项、每项10字节，加载代码存在EOF、数组越界和字符串宽度问题；当前GameGate消息线程中加载调用被注释。
- Android网络层应采用连接级帧解码器、显式长度验证、发送队列和部分发送状态机，不能照搬WinSock/IOCP接口。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameGate/ClientSockMsg.cpp`
- 源SHA：`909963c13bf33fe41c1b3ef7dc8c04fe29f825d2`
- 请求区间：1–500；实际返回343行，确认EOF为343行。
- 唯一专项覆盖：1–343，共343行，无重复。
- 专项重点：客户端到Gate的GM内部消息处理、`#...!`帧编码、残包拼接、登录连接事件、WSA事件接收线程。
- 风险：残包缓存全局共享、长度负值与abs处理不一致、缓冲区容量未校验、坏帧扫描消耗CPU、异步线程和socket清理不完整。

## 下一步

- 常规线：继续阅读GameGate的主窗口、配置、会话结构与项目文件，确认消息线程、接收线程和IOCP线程的真实启动/停止路径。
- 大文件线：继续专项阅读GameGate/ServerSockMsg.cpp，逐段核对Accept、IOCP完成事件、会话关闭和队列转发。
- 交叉核验：追踪GameGate敏感词过滤实际启用路径，并核对SendSocketMsgS的调用方与消息缓冲区生命周期。
