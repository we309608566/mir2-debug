# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 本次核验时间（UTC）：2026-12-11
- 统计依据：research/MIR2-reading-audit.json（495项文件记录）
- 常规完整阅读：424/495（85.66%）
- 常规理解完成：422/495（85.25%）
- C/C++文件：完整阅读347/347；理解完成344/347
- 未读71项：均为IDE状态/编译缓存、图标图片、可执行文件/目标文件及Patch.lst等非源码辅助文件。
- 三个超大文件专项：
  - LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp：6295/6295行已完整阅读，深入理解未完成。
  - LegendOfMir2_Server/GameSvr/ObjectEngine.cpp：3344/3344行已完整阅读，分段记录覆盖1-3344，深入理解未完成。
  - LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp：3211/3211行已完整阅读，深入理解未完成。
- 注意：完整阅读与深入理解分别统计；局部函数研究不增加整文件阅读数。

## 本轮新增：GameSvr游戏逻辑线程启动与停服时序

核验固定提交中的 `LegendOfMir2_Server/GameSvr/SockMsg_DBSrv.cpp`：

1. `OnClientSockMsg()` 收到数据库连接成功事件 `FD_CONNECT` 后，先创建 `ProcessLogin`；若创建成功，继续创建 `ProcessUserHuman`、`ProcessMonster`、`ProcessNPC`。因此这三个游戏处理循环确实有实际启动路径，不再属于“是否启动未知”。
2. 四次 `_beginthreadex` 共用局部变量 `hThreadForMsg`，后续赋值覆盖前一线程句柄；代码未保存句柄供停服等待，也未在此处关闭这些句柄。存在句柄丢失/泄漏及无法等待线程退出的问题。
3. `ProcessUserHuman()` 检测到 `g_fTerminated` 后，遍历在线用户执行 `CloseUserHuman()`，并从 `g_xUserInfoList` 移除节点。
4. `ProcessMonster()`、`ProcessNPC()`、`ProcessLogin()` 在循环顶部检查终止标志并返回；若标志在一轮处理过程中变更，它们会先完成当前轮中已进入的处理，再到下一轮顶部退出。
5. `MainWndProc.cpp` 的停止服务分支设置 `g_fTerminated=TRUE` 后立即执行 `UnInitializingServer()` 和 `UnInitAdminCommandList()`，没有等待上述处理线程退出。
6. `ProcessMonster()` 正在运行时会访问 `g_pMonGenInfo` 和各怪物生成列表；`UnInitializingServer()` 会释放 `g_pMonGenInfo`。因此停服过程中存在处理线程仍访问已释放全局数据的条件性竞态。源码路径已确认，尚未动态复现。
7. `CWHList<T>` 的 `List.h` 实现没有启用内部临界区。玩家处理线程会执行玩家对象 `Operate()/Run()`；怪物处理线程会执行怪物 `Operate()/Run()`。变身克隆路径会从怪物处理线程向玩家 `m_xSlaveObjList` 添加节点，而玩家运行路径会遍历/移除同一列表，形成具体的跨线程共享链表访问路径。并发风险已由实际线程启动代码支持，但尚未动态复现。

## 尚未完成

- 追踪四个处理线程的完整退出与服务重启行为，核实数据库断线/重连是否可能重复启动线程。
- 追踪IOCP AcceptThread/ServerWorkerThread的关闭和等待机制。
- 对召唤物共享列表的读写路径进一步核实锁/调用时序。
- 继续三个超大文件的深入理解，不能以完整阅读代替。
- Android APK构建、实机截图、摇杆连续移动及地图/角色/动画验收尚未在本轮执行；可执行度无新测值。
- 本轮未修改源代码。
