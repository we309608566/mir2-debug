# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T08:56:00Z
- 源码文件清点率：100%（495/495）
- 常规完整阅读：85.86%（425/495）
- 常规理解完成：85.25%（422/495）
- 已阅读但尚未标记完全理解：3 个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）。
- 未完成审计阅读：70 个；主要为 IDE 缓存/工程辅助文件、图标位图及少量编译产物，不能简单等同于70个待读 C++ 源文件。
- C/C++ 源码子集：347/347 已阅读，344/347 已标记理解完成。
- Android 独立复刻可执行度：0%（没有新的 Android APK 实机安装、截图和连续移动验收证据）。

## 统计口径

逐文件统计以 research/MIR2-reading-audit.json 为唯一权威来源：status=read 计入完整阅读；understood=true 计入理解完成。当前 JSON 生成时间为2026-12-11T08:06:17.035010Z。自动清点/哈希校验不代表后台自动阅读或 AI 理解。大文件专项不自动改变唯一文件计数。

## 最新专项结论

- CWHQueue 的 PushQ/PopQ 内部通过 CIntLock/CRITICAL_SECTION 保护链表修改；此前“队列本身无锁”的判断已撤回。
- CPlayerObject::Operate() 读取继承自 CList 的 GetCount()，直接读取普通 m_nCount，不获取队列锁。
- 消费者循环：ProcessUserHuman -> CUserInfo::Operate -> CPlayerObject::Operate -> GetCount/PopQ。
- 新确认生产者路径：ServerWorkerThread 的 IOCP GM_DATA 分支 -> CUserInfo::ProcessUserMessage -> CPlayerObject::AddProcess -> 即时消息队列。若这些 worker 按入口并行运行，则 GetCount 无锁读与 PushQ 写入具备跨线程竞争条件；创建点/线程数仍待核实，未声称已运行复现。
- 另发现 g_xUserInfoList 被 ProcessUserHuman 遍历、被 ServerWorkerThread 断连路径删除；List.h 中 CWHList 的部分临界区调用被注释。实际模板实现和工程编译路径仍需确认，暂列风险候选。
- 线程创建配置、用户对象退出回收闭环仍待查。
- 专项补读不改变逐文件审计计数。


## 2026-12-11 本轮专项核查补充

- 重新核对 GitHub main：最新研究提交仍为 `42aeb56bf98d0fdd9c1df48cf322de273c6b6d55`；审计 JSON 统计仍为 425/495 已读、422/495 已理解。统计快照时间仍为 08:56 UTC，本轮专项补读不改变数字。
- 新核实 `CStaticArray::GetFreeKey()` 游标没有容量回绕；在游标超过容量、数组再次全满的特定槽位复用序列下，可能访问数组末尾之外的下标。尚未运行复现。
- 新核实 `ProcessUserHuman.cpp` 的 Gate 列表循环从 `g_xGateList` 取头和数据，却用 `g_xUserInfoList.GetNext()` 推进，属于链表对象来源不一致的静态缺陷候选。
- 已阅读 `CloseUserHuman()` 清理路径：保存角色数据、清理可见对象/物品/魔法列表、从地图移除角色、关闭账号并置 `m_bEmpty=true`。PlayerObject 槽位释放和普通断线完整回收路径仍待核实。
- 本轮没有新增 Android APK 实机安装、截图或连续移动验收证据，可执行度仍为 0%。


## 2026-12-11 本轮续查补充：PlayerObject 槽位回收疑点

- 最新 main 已包含前一轮提交 `4951d463a48521abb5854c3de1359b288080541e` 与 `cb94f7960f8af497ed1fd45bbc4b3d5c5980c430`；审计 JSON 仍为 425/495 已读、422/495 已理解，统计快照仍停留在 08:56 UTC。
- 本轮核对 `LoadPlayer()`：通过 `g_xPlayerObjectArr.GetFreeKey()` 分配 PlayerObject，置对象 `m_bEmpty=false`。
- `CPlayerObject::Constructor()` 置 `m_bEmpty=true`，`IsEmpty()` 返回该字段；`Initialize()` 未重置该字段。
- `CUserInfo::CloseUserHuman()` 清理角色并置 UserInfo 的 `m_bEmpty=true`，但已核验的函数中没有将对应 PlayerObject 的 `m_bEmpty` 置回 true。
- 因而当前可确认“下线清理路径没有同步复位 PlayerObject 空闲标记”；若其他编译单元不存在复位逻辑，可能导致 PlayerObject 固定数组槽位逐渐耗尽（容量10000）。全 GameSvr 赋值点扫描和运行时验证仍待完成。
- 特别区分：Gate 断连代码中的 `pUserInfo->m_bEmpty=true` 释放的是 UserInfo 槽位，不等于 PlayerObject 槽位释放。
- 本轮无 Android 实机安装、截图或连续移动验收证据，可执行度仍为0%。


## 2026-12-11 专项续查：Gate 断线也未见 PlayerObject 槽位回收

- 重新核对 `SockMsg_GateComm.cpp`：IOCP Gate 断线分支将 CUserInfo 的 `m_bEmpty=true`，把关联 PlayerObject 从地图移除，从 `g_xUserInfoList` 删除用户节点，然后关闭并删除 Gate。
- 该分支已核验代码没有调用 `CloseUserHuman()`，也没有显式复位 PlayerObject 的 `m_bEmpty` 或 `m_fIsAlive`。
- 与 `CloseUserHuman()` 对照：正常清理会保存数据、清理可见对象/物品/魔法、移除地图对象、设置 `m_fIsAlive=FALSE`，但仍未见复位 PlayerObject 的 `m_bEmpty`。
- 因此已有两条具体清理路径都未见同步释放 PlayerObject 空闲标记；若无其他编译单元复位机制，存在固定数组槽位耗尽风险。仍需全局赋值点扫描和运行时验证。
- GitHub 代码搜索本轮对 `m_bEmpty` 等关键词没有返回结果，不能视为全局扫描完成。
- 常规审计统计未改变；Android 实机验收无新增证据，可执行度仍为0%。


## 2026-12-11 专项补查：两条 PlayerObject 分配入口

- 重新读取固定基线的 `ProcessLogin.cpp`，确认存在两个 `LoadPlayer` 重载，分别接收 `(CReadyUserInfo2*, CUserInfo*)` 和 `(CUserInfo*)`；两者都调用 `g_xPlayerObjectArr.GetFreeKey()`，绑定到 UserInfo 并将 PlayerObject 的 `m_bEmpty=false`。
- 第一个重载继续执行 `Initialize()` 并设置 `m_fIsAlive=TRUE`；第二个重载异步调用 `LoadHumanFromDB`。
- 对照 `CloseUserHuman()`：会设置 PlayerObject `m_fIsAlive=FALSE`，但设置 `m_bEmpty=true` 的是 UserInfo 自身字段；不能把两者当作同一槽位释放。
- 本轮有限检查 `ObjectPlayerAdmin.cpp`、`ObjectPlayerClone.cpp`、`ProcessUserMsg.cpp`、`GameSvr.cpp`，未发现相关字段赋值命中；不等于完成 GameSvr 全49个源文件扫描。
- 当前槽位耗尽仍是有具体分配/清理路径支撑的静态风险，尚未动态复现。常规审计统计不变，Android实机验收仍无新证据。


## 2026-12-11 09:19 UTC 状态复核更正

- 本次重新核对 main 最近提交：`c700ff3a8d77d1d9fc1a89c797148c9d379c8c8c`（进度更新）、`a527d8f03dd1fe15294bc5abc95d5bf2ca3e555d`（双 LoadPlayer 分配入口专项）、`1cb2abcffb7dab1d3c5f0013486d714e9c00d0e6`、`cf58a54a48e1b2b4c1d4552dbb3c936ad4563ce8`。
- 前文“最新研究提交仍为 42aeb...”是旧快照，现以以上 main 提交链为准。
- 本轮重新读取审计 JSON：file_count=495，status=read 为425，understood=true为422；C/C++子集347个，已阅读347、已理解344。JSON生成时间仍为2026-12-11T08:06:17.035010Z，故统计快照没有刷新。
- 最新专项记录确认 ProcessLogin.cpp 存在两个 LoadPlayer 重载，两者均通过 g_xPlayerObjectArr.GetFreeKey() 分配并设置 PlayerObject m_bEmpty=false。该补充属于专项研究，不计入常规逐文件统计。
- 本轮仅做状态复核与记录更正，没有新增源码缺陷结论；PlayerObject 槽位回收疑点仍需完成 GameSvr 全部相关赋值点核查及运行时验证。
- Android 独立复刻可执行度仍为0%，没有新的 APK 实机安装、场景截图和连续移动验收证据。
