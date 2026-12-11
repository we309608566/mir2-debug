# MIR2 源码研究自动化状态

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T11:48:19.530641+00:00
- 文件清点率：100%（495/495）
- 完整阅读率：85.86%（425/495；按审计 JSON 的逐项 status 重新计算）
- 理解率：85.25%（422/495）
- 独立复刻可执行度：0%（尚无 Android 运行验收证据）
- 下一批队列：10 个文件

本工作流只清点文件、校验 Blob SHA、维护审计记录和生成队列；不会自动标记阅读/理解，也不执行无人值守 AI 分析。\n\n> 统计口径说明：本文件顶部的完整阅读率以同一提交的 `MIR2-reading-audit.json` 为准。2026-12-11 本次复核逐项统计得到 `status=read` 425 项、`understood=true` 422 项、`status=partial` 0 项、其余未完成 70 项。旧版顶部曾误写为 0/495，现已修正。


## 2026-12-11 旧玩家消息队列与发送链路的边界核验

- 固定源码版本：legend176/LegendOfMir2_VC commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
- 新核验 `CCharObject::SendSocket()`：它直接通过 `m_pUserInfo` 读取 `m_nUserGateIndex`、`m_nUserServerIndex`、`m_sock`，并通过 `m_pGateInfo` 把数据推入发送队列。因此若旧玩家对象上的消息处理确实执行，残留指针可能不仅影响装备记录，还会把响应路由到复用后 CUserInfo 中的新会话 gate/socket 信息。
- 但本轮未证明旧玩家对象的普通消息队列在登出后仍会被调度消费，也未证明具体 `RM_DURACHANGE`/`RM_FEATURECHANGED` 会走到 `SendSocket()`；这部分必须保留为条件性后续链路，不能报告为已确认跨会话消息已发送。
- `CUserInfo::Operate()` 通过 `m_pxPlayerObject->Operate()` 驱动玩家对象；登出流程 `CloseUserHuman()` 将玩家对象 `m_fIsAlive=FALSE`，但没有把玩家对象 `m_bEmpty` 置true，也没有清空其 `m_pUserInfo`。GateInfo::OpenNewUser() 在复用 CUserInfo 槽时把 CUserInfo 自己的 `m_pxPlayerObject` 置NULL。
- `CUserInfo::CloseUserHuman()` 清空旧会话物品/魔法链表并将 CUserInfo 标记空闲；新会话重新加载记录后，旧对象的 `StruckDamage()` 仍可能沿旧 `m_pUserInfo` 访问该槽。装备记录清空后的 GetDress/GetUseItem 空结果处理仍需检查 UserInfo.h/声明定义，不能仅根据本轮片段推断完整安全性。
- `CCharObject::AddProcess()` 把消息入队到接收对象自己的 `m_ProcessQ`；这解释了为什么必须继续确认旧玩家对象 Operate/消息消费调度，而不能把“AddProcess调用”直接等同于客户端收到消息。
- 本轮未新增完整文件阅读，审计统计不变：425/495完整阅读，422/495理解完成（审计JSON生成时间2026-12-11 10:59:32 UTC）。大文件仍全行覆盖但深层理解未闭环；Android实机验收无新证据。
\n\n## 2026-12-11 本轮审计一致性复核\n\n- 重新读取 `MIR2-reading-audit.json` 并逐项统计 495 条记录：`read=425`、`understood=true=422`、`partial=0`、其余未完成 70。\n- 发现并修正本文件顶部“完整阅读率 0.00%（0/495）”与审计 JSON 不一致的问题；正确值为 85.86%（425/495）。\n- 本轮未取得参考源码仓库的新源码正文（GitHub连接端对该参考仓库路径返回404，代码搜索也未返回匹配）；因此不增加源码阅读/理解计数，也不声称本轮完成了新的源码链路核验。\n- 大文件专项统计保持原状；Android实机验收没有新增证据。\n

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


## 2026-12-11 本轮源码恢复与调度/遍历核验

固定参考源码：legend176/LegendOfMir2_VC，commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮重新成功读取 ProcessUserHuman.cpp、ProcessLogin.cpp、ObjectPlayer.cpp 的源码正文。没有把局部读取误计为整文件阅读，审计统计保持：495项中完整阅读425、理解422、已读未理解3、未完成70；统计快照仍为2026-12-11T11:48:19.530641Z。

新增核验：
1. ProcessUserHuman.cpp::GetUserHuman() 遍历 g_xUserInfoList，以角色名匹配并仅检查 !m_fIsDead，没有检查 m_fIsAlive。若登出对象仍留在该列表，可能返回离线但未死亡的玩家对象；调用方影响仍待逐一核验。
2. ProcessUserHuman() 主循环只对 m_btCurrentMode==USERMODE_PLAYGAME 的 CUserInfo 调用 Operate()，因此不能仅凭旧对象队列有消息就断言登出后仍会消费。
3. ProcessUserHuman.cpp 的网关发送循环遍历 g_xGateList，但推进游标时调用 g_xUserInfoList.GetNext(pListNode)。这是跨链表游标使用错误的强静态候选；需进一步核对两类链表实现、节点布局、数量和线程锁条件，尚未动态复现具体崩溃/漏发。
4. ProcessLogin.cpp 的普通 USERMODE_LOGOFF 分支调用 CloseUserHuman() 后从 g_xLoginOutUserInfo 删除节点；当前已读取片段未见同步从 g_xUserInfoList 删除。
5. ObjectPlayer.cpp::LoadPlayer() 两条路径都将玩家对象 m_bEmpty=false，并将 m_pUserInfo 指向会话对象；这与登出清理是否重置反向指针仍需结合 CloseUserHuman() 全文审查。

本轮尝试 GitHub 代码搜索 GetDress/GetUseItem/GetUserHuman 均未返回命中；UserInfo.h 路径请求404，故尚未解决 GetDress/GetUseItem 的定义位置和空链表处理。未新增整文件阅读/理解计数；Android运行验收无新证据。


## 2026-12-11 纠正网关循环游标判断并补充源码定位

固定参考提交：legend176/LegendOfMir2_VC 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮通过 Git Trees API 重新定位真实文件路径，确认此前对 ProcessUserHuman.cpp 中网关循环的“跨链表迭代器错误”判断不成立，必须撤回：虽然循环以 g_xGateList.GetHead() 取节点，却调用 g_xUserInfoList.GetNext(pListNode) 推进，但 Def/List.h 中 CWHList<T>::GetNext 是 inline 的静态节点操作，仅将 PLISTNODE 转为 LPLINKEDLIST 并读取节点 next 字段，不使用 this->m_lpHead/m_lpTail/m_nCount。因此只要两张表使用同一 LINKEDLIST 节点布局，跨实例调用 GetNext 在该处等价于取当前节点 next；不能据此认定遍历错误或崩溃。该点从“缺陷候选”撤回。

新增确认：ProcessUserHuman.cpp::GetUserHuman() 遍历 g_xUserInfoList，角色名匹配后仅判断 !m_fIsDead，没有判断 m_fIsAlive。CloseUserHuman() 在 UserInfo.cpp 将玩家对象 m_fIsAlive 置FALSE，而当前普通登出路径是否仍将该 CUserInfo 节点保留于 g_xUserInfoList，仍需沿 ProcessLogin / 列表移除全路径确认。若节点仍在列表，该查询函数有返回离线角色的静态条件路径；调用方及实际利用仍待核验。

本轮读取 UserInfo.cpp 1150 行、ProcessUserHuman.cpp 123 行、ObjectEngine.h 389 行、Def/List.h 258 行、Def/_OrzEx/list.h 403 行和 GameSvr/GateInfo.cpp 257 行。均为本轮针对性读取，不计为此前未登记的整文件完整阅读；审计累计仍以 2026-12-11T11:48:19.530641Z 快照为准（425/495 read，422 understood）。

GetDress/GetUseItem 的定义尚未定位；Git Trees API 确认 GameSvr 目录中没有 UserInfo.h，说明此前猜测的头文件路径不正确，后续需从实际包含头文件/宏或其他类定义定位。Android无新增运行验收证据。
