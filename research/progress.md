# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T15:18:00Z
- 文件清点：495/495
- 常规完整阅读：240/495（48.48%）
- 源码理解完成：168/495（33.94%）
- 已读但理解未完成：72
- 尚未完整阅读：255
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮更新

1. 常规完整阅读：`LegendOfMir2_Server/DBSvr/StdAfx.cpp`，1–9行，源 SHA `d980aa8f5d10a1752b0d0c2c60215259118d152a`。确认它只是预编译头包含单元，没有独立业务逻辑。
2. 大文件专项：`LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp`，读取1–300（300行）、301–349（49行）；请求601–900为空，确认EOF为349行。源 SHA `4620b39f686b840d3dc2b2699454b556471de7b6`，本轮专项唯一覆盖1–349，已到EOF。
3. 专项分析：数据库服务连接消息处理、接收缓冲拆帧、'#...!'封包、认证尾校验、6-bit数据解码、角色/物品/魔法/坐骑数据恢复，以及服务端套接字初始化。
4. 两条研究线独立统计；Android执行度保持0%。

## 下一步

- 常规线：继续pending源码文件，优先字符串处理、动态数组、列表与队列基础设施。
- 大文件线：SockMsg_DBSrv.cpp已到EOF，下一步核对ObjectPlayerAdmin.cpp或ServerSockHandler.cpp的专项覆盖情况。
- 协议核验：追踪DBR_LOADHUMANRCD/DBR_MAKEITEMRCD的结构长度、nRecog指针生命周期、6-bit编码边界及残包缓存容量。
