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


## 2026-12-11 本轮：GetUserHuman 调用方与登出对象生命周期

固定源码：legend176/LegendOfMir2_VC，commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮读取并核对 UserInfo.cpp、ProcessLogin.cpp、ProcessUserHuman.cpp、ObjectPlayer.cpp、ObjectPlayer.h、Global.h、GateInfo.cpp，以及 Def/List.h。新增确认：
1. GetUserHuman() 在 ObjectPlayer.cpp 中当前找到的实际调用方是 CPlayerObject::Whisper()（约第585行）。Whisper 将找到的目标玩家指针用于 AddProcess(RM_WHISPER...)。如果 GetUserHuman() 返回离线对象，则消息只是加入该对象队列；ProcessUserHuman 主循环只对 g_xUserInfoList 中 USERMODE_PLAYGAME 的 CUserInfo 调用 Operate()。因此“离线对象会收到并消费私聊”尚不能确认，需查普通登出后节点是否仍留列表、对象队列调度和登录模式变更。
2. ProcessLogin.cpp 的 USERMODE_LOGOFF 分支确实只调用 CloseUserHuman() 并从 g_xLoginOutUserInfo 移除当前节点；该片段未见对 g_xUserInfoList 的 RemoveNode。ProcessUserHuman.cpp 的 g_fTerminated 清理路径会移除 g_xUserInfoList 节点，不能误当作普通登出路径。
3. CloseUserHuman() 保存角色数据、清空玩家可见对象列表、移除地图对象、设 m_fIsAlive=FALSE、清空会话物品/魔法链表并设 CUserInfo::m_bEmpty=true；本段未见清除旧玩家对象 m_pUserInfo 或重置玩家对象 m_bEmpty。
4. 本轮尚未找到 GetDress/GetUseItem 的定义；UserInfo.cpp 中可见 CalcWearWeightEx() 调用 GetUseItem(i)，说明它是可用成员接口，但其定义可能在未定位的包含头文件/其他头文件。不得推断空链表返回行为。
5. 重新检查 Def/List.h 的 CWHList::GetNext()，它只读取传入节点 next，不依赖 this，因此此前跨列表实例调用被判为缺陷的结论继续保持撤回。

审计统计：本轮没有新增完整文件阅读，继续使用审计 JSON 的既有快照（2026-12-11T11:48:19.530641+00:00），完整阅读 425/495，理解 422/495。Android 真机验收无新增证据。


## 2026-12-11 本轮补充：登出列表路径与装备查找实现

固定源码仓库 legend176/LegendOfMir2_VC，commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮核对 ProcessLogin.cpp、SockMsg_GateComm.cpp、GameSvr.h、UserInfo.cpp、ProcessUserHuman.cpp：
1. 登录成功的 LoadPlayer(CReadyUserInfo2*, CUserInfo*) 在初始化玩家对象后执行 g_xUserInfoList.AddNewNode(pUserInfo)。
2. 普通 USERMODE_LOGOFF 路径调用 CloseUserHuman()，随后只从 g_xLoginOutUserInfo 移除节点；该分支未见从 g_xUserInfoList 移除。
3. 断开 Gate 连接的 ServerWorkerThread(dwBytesTransferred==0) 路径会遍历 g_xUserInfoList，按 m_pGateInfo 匹配，设置 CUserInfo::m_bEmpty=true、从地图移除玩家对象，并从 g_xUserInfoList 移除节点。该路径和普通 USERMODE_LOGOFF 不同，不能混为一谈。
4. 因此普通登出是否导致 g_xUserInfoList 残留，需要结合协议/调用路径确认：若普通登出没有随后触发 Gate 断开清理，则 GetUserHuman() 可能仍枚举到该 CUserInfo。GetUserHuman() 只检查 m_pxPlayerObject 非空及玩家对象 !m_fIsDead，没有检查 m_fIsAlive 或 CUserInfo::m_bEmpty。其已知调用方 CPlayerObject::Whisper() 会把 RM_WHISPER 加入目标对象队列，但离线对象队列是否继续消费仍未证实。
5. GameSvr.h 定义 CUserInfo::GetUseItem(int nPosition) 为 inline：直接调用 GetItem(m_THumanRcd.szTakeItem[nPosition])；GetDress() 调用 GetUseItem(U_DRESS)。UserInfo.cpp 的 GetItem() 遍历 m_lpTItemRcd，以 _MAKEITEMINDEX 比较装备索引；列表为空或找不到匹配记录时返回 NULL。因此装备查找的空链表/缺失项语义已确认是返回 NULL，不应解引用为有效物品。GetUseItem 的 nPosition 本身没有边界检查，调用者位置参数合法性仍需按调用点核查。
6. 本轮未完成任何新的整文件审计；审计快照仍为 2026-12-11T11:48:19.530641+00:00，完整阅读 425/495，理解 422/495。
7. Android 真机截图与连续移动测试本轮无新增证据。


## 2026-12-11 本轮：GM_CLOSE 后列表残留与会话槽复用链

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮核对 SockMsg_GateComm.cpp、ProcessLogin.cpp、ProcessUserHuman.cpp、UserInfo.cpp、GameSvr.h、Def/StaticArray.h、ObjectPlayer.cpp。

新增静态证据链：
1. SockMsg_GateComm.cpp 的 GM_CLOSE 分支将对应 CUserInfo::m_btCurrentMode 设为 USERMODE_LOGOFF，并加入 g_xLoginOutUserInfo；之后只发送 CloseOpenedUser 响应，没有在该分支从 g_xUserInfoList 删除节点。
2. ProcessLogin.cpp 的 USERMODE_LOGOFF 分支调用 CloseUserHuman()，再从 g_xLoginOutUserInfo 移除节点；CloseUserHuman() 最后把 CUserInfo::m_bEmpty 设 true，但没有清空 m_pxPlayerObject，也没有从 g_xUserInfoList 删除。
3. CUserInfo::IsEmpty() 直接返回 m_bEmpty；CStaticArray::GetFreeKey() 用 IsEmpty() 选择可复用会话槽。因此登出后的 CUserInfo 槽会重新成为可分配槽。
4. 新连接的 CGateInfo::OpenNewUser() 通过 GetFreeKey() 复用该槽，并把 m_pxPlayerObject 设为 NULL；新角色 LoadPlayer() 又会将同一个 CUserInfo* 加入 g_xUserInfoList。旧列表节点是否会在槽复用前被其他清理路径移除，当前普通 GM_CLOSE/USERMODE_LOGOFF 路径中未见处理。
5. GetUserHuman() 遍历 g_xUserInfoList，只检查 m_pxPlayerObject 非空和 !m_fIsDead，不检查 CUserInfo::m_bEmpty、m_fIsAlive 或 m_btCurrentMode。由此形成“普通GM_CLOSE登出后旧列表节点保留；会话槽标空并可能复用；同一CUserInfo地址被再次加入列表”的高置信静态生命周期缺陷候选。是否产生重复节点、错误查找或具体用户可见后果仍取决于运行时线程交错和后续清理，尚未动态复现。
6. Gate socket真正断开（ServerWorkerThread收到dwBytesTransferred==0）时会按m_pGateInfo从g_xUserInfoList移除匹配会话；这是独立清理路径。普通GM_CLOSE只调用CloseOpenedUser，并未在同一分支关闭Gate socket，因此不能假定它必然紧接触发该断开清理。
7. Whisper() 将消息加入 GetUserHuman() 返回对象的队列；ProcessUserHuman只对列表中USERMODE_PLAYGAME会话调用Operate()。离线消息消费、旧对象队列处理仍未证明。

常规审计快照未改动：2026-12-11T11:48:19.530641+00:00。未读70项全部为非源码/辅助文件（扩展名统计见审计清单），待处理C/C++/Pascal等代码文件为0；因此源码文件阅读覆盖已完成，剩余工作重点转向辅助工件分类、理解深化和缺陷链验证。理解完成422/495；未新增完整文件阅读或理解标记。


## 2026-12-11 本轮追加：GM_CLOSE列表残留复核与消息队列消费路径

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮读取 UserInfo.cpp 910–1030、GateInfo.cpp 1–90、ProcessLogin.cpp 225–270、ProcessUserHuman.cpp 全文相关调度段、SockMsg_GateComm.cpp 80–130，以及 ObjectEngine.cpp 1–110/990–1140、ObjectPlayer.cpp 2135–2270/3170–3211。

会话槽问题进一步核实：CloseUserHuman()在保存角色数据、清理可见对象/地图对象、释放物品和魔法记录后，将m_bEmpty=true，但不把m_pxPlayerObject置NULL、不把m_pUserInfo反向引用清空，也不删除g_xUserInfoList节点。OpenNewUser()复用槽时清空m_szCharName并将m_pxPlayerObject置NULL；后续LoadPlayer成功才将pUserInfo加入g_xUserInfoList。GM_CLOSE的CloseOpenedUser()是向Gate发送关闭该用户连接的GM_CLOSE消息；它不等于GameSvr Gate socket断开。真正Gate socket断开时，ServerWorkerThread按m_pGateInfo遍历并移除g_xUserInfoList中匹配节点。因此旧列表节点在Gate保持连接时可能残留到槽复用；复用后同一会话地址可能出现多个列表节点。具体线程交错/重复节点及副作用尚未动态复现。

消息队列消费边界补充：ProcessUserHuman线程只对m_btCurrentMode==USERMODE_PLAYGAME的会话调用CUserInfo::Operate()；因此普通登出后即使旧玩家对象仍有消息队列，也不能据此断言队列继续被消费。CPlayerObject::Operate()先处理延迟队列，再处理普通队列；普通队列消息在switch后会释放pszData再delete消息，RM_WHISPER通过普通队列投递，正常消费路径会释放复制字符串。延迟队列分支当前代码在switch后直接delete消息，没有释放pszData；但本文件中已检索到的AddDelayProcess调用均传NULL，暂未形成该分支字符串泄漏的实际调用证据。消息结构pCharObject仍是裸指针，消费分支有直接解引用，需继续核验对象存活时序。

常规阅读与理解审计保持不变：425/495完整阅读，422/495理解完成；未读70项仍全部为非代码辅助文件，代码源文件待读数为0。未新增完整文件阅读或审计状态变更。


## 2026-12-11 本轮追加：重复用户列表节点已可由容器实现与调用链闭环

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮读取 Def/List.h、UserInfo.cpp、GateInfo.cpp、ProcessLogin.cpp、ProcessUserHuman.cpp、SockMsg_GateComm.cpp，并复核 ObjectPlayer.cpp Whisper。

新确认：
1. Def/List.h::CWHList<T>::AddNewNode()不检查lpData是否已存在，每次都分配并追加一个新LINKEDLIST节点。因此同一CUserInfo*可以合法地被加入同一个g_xUserInfoList多次；RemoveNodeByData虽存在，但当前GameSvr引用搜索未发现对g_xUserInfoList调用它。
2. 普通GM_CLOSE流程：Gate消息处理将CUserInfo设为USERMODE_LOGOFF、加入g_xLoginOutUserInfo，并向Gate回发CloseOpenedUser()消息（消息标识GM_CLOSE）；ProcessLogin后续调用CloseUserHuman()，末尾仅设置m_bEmpty=true并从g_xLoginOutUserInfo移除。该流程没有从g_xUserInfoList删除节点。
3. Gate服务器Socket断开（GetQueuedCompletionStatus返回dwBytesTransferred==0）才按m_pGateInfo遍历g_xUserInfoList并RemoveNode；这是Gate服务器连接断开，不等同于单个用户GM_CLOSE。
4. 新用户OpenNewUser通过GetFreeKey复用m_bEmpty槽位，设置m_pGateInfo为当前Gate、清空用户名/角色名、m_pxPlayerObject=NULL，并将相同CUserInfo*加入g_xLoginOutUserInfo；新角色LoadPlayer成功后又AddNewNode到g_xUserInfoList。旧列表节点若仍存在，便与新节点持有同一CUserInfo*。
5. 重复节点后果可进一步具体化：CryCry()逐节点遍历g_xUserInfoList，对满足地图/坐标条件的节点逐次AddProcess，因此重复节点可能把同一广播消息投递多次。GetUserHuman()遇到第一个匹配项即return，因此Whisper查找不会因为重复节点而逐个返回多个对象，但列表重复仍会影响其他全量遍历者。该广播重复效果是从确定代码结构推出的条件性后果，尚无动态复现。
6. Gate断开清理遍历列表并按m_pGateInfo删除匹配节点；若重复节点都指向同一CUserInfo且其m_pGateInfo已更新为新Gate，则理论上同一次断开清理会逐个移除这些节点。
7. CloseUserHuman末尾设置m_bEmpty=true；它清理物品/魔法记录并关闭账号，但未将m_pxPlayerObject置NULL。OpenNewUser随后会置NULL，故复用时旧玩家对象指针从会话槽消失；旧CPlayerObject自身m_pUserInfo反向指针仍可能指向复用槽。该反向指针风险与旧列表节点重复是两个相关但不同的问题，需继续追查对象生命周期和并发。

本轮无新增完整文件审计；当前审计快照仍425/495已读，422/495理解完成。70项未读均为非代码辅助文件，源代码待读为0。未改变审计JSON。


## 2026-12-11 本轮追加：重复列表节点对广播与服务终止清理的影响

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮按 Git tree 列出 GameSvr 目录 49 个 C/C++ 文件，并读取关键文件核对 g_xUserInfoList 的实际引用点：ProcessLogin.cpp 添加节点；ProcessUserHuman.cpp 遍历、CryCry、服务终止时移除节点；SockMsg_GateComm.cpp 在 Gate socket 断开时按 m_pGateInfo 移除节点。正常 USERMODE_LOGOFF 分支仍没有显示同步从 g_xUserInfoList 移除。

新增影响分析：
1. ProcessUserHuman.cpp::CryCry() 对列表逐节点遍历；每个匹配地图、未死亡、坐标范围的玩家节点都会调用 AddProcess。ObjectEngine.cpp 当前可见的直接调用点是行会战比分广播。因此若同一 CUserInfo* 重复入列且满足条件，同一玩家可能被重复投递该广播。
2. ProcessUserHuman() 的 g_fTerminated 清理分支对每个列表节点调用 CloseUserHuman()，再移除节点。若重复节点尚存，同一 CUserInfo* 可能被重复调用 CloseUserHuman()。
3. UserInfo.cpp::CloseUserHuman() 在第一次调用后仍未把 m_pxPlayerObject 置 NULL；第二次调用时会再次进入玩家对象分支，再次保存角色、再次调用地图 RemoveObject、再次设置 m_fIsAlive=FALSE，并再次调用 CloseAccount；物品/魔法链表因第一次已清空，第二次通常为空。由此确认重复调用路径存在，但是否导致DB副作用、地图结构破坏或账号异常，仍需追踪 SaveHumanToDB/CloseAccount/地图 RemoveObject 的幂等性与线程时序，不能直接断言必然崩溃。
4. 对 CryCry 的仓库搜索结果为空，不能据此证明全仓调用只有一个；直接源码核对 ObjectEngine.cpp 可见一处实际调用，后续仍需检查其它目录和语言文件。

常规审计未变：425/495完整阅读、422/495理解完成；三个超大文件仍为完整阅读、深入理解未完成。未新增完整文件审计标记。


## 2026-12-11 本轮追加：重复 CloseUserHuman 的数据库/账号/地图副作用边界

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮读取 UserInfo.cpp::CloseUserHuman/SaveHumanToDB/CloseAccount、GameSvr.h 声明、Handler_Map.cpp::CMirMap::RemoveObject/AddNewObject，并复核 ProcessUserHuman.cpp 的终止清理循环。

新确认：
1. CloseUserHuman()保存角色时调用 SaveHumanToDB()；该函数每次都会构造 DB_SAVEHUMANRCD 消息并调用 SendRDBSocket()。若因重复列表节点导致同一 CUserInfo* 在终止清理中重复调用 CloseUserHuman，代码层面会重复发送保存请求。DB服务端是否幂等、重复保存是否覆盖或产生其他副作用尚未核验。
2. CloseAccount()构造账号关闭协议并直接 send(g_clsock,...); 函数内部没有已关闭标记或去重。重复调用会重复发送账号关闭协议。认证服务端如何处理重复关闭尚未核验，不能断言会造成账号错误。
3. CMirMap::RemoveObject()遍历指定地图格对象链表，找到第一个 pObject 与 btType 同时匹配的节点后立即移除并返回TRUE；找不到返回FALSE。CloseUserHuman()忽略该返回值。若同一玩家对象重复CloseUserHuman，第一次通常移除地图格节点，第二次若没有其它代码重新加入，则返回FALSE；这本身不证明地图损坏。
4. CloseUserHuman()第一次执行后仍不清空 m_pxPlayerObject，也不把玩家对象 m_pMap 清空；所以第二次调用仍会再次进入玩家保存/移除/CloseAccount分支。物品和魔法链表已在第一次清空，第二次相应清理循环则为空。

风险分级：重复列表节点可导致终止清理对同一会话指针重复执行CloseUserHuman，是代码结构直接支持的条件路径；重复数据库保存与账号关闭消息是已确认的直接调用后果；数据库/认证服务端的最终影响仍未知；地图RemoveObject重复调用的第二次失败是可预期结果，尚无证据证明造成破坏。常规审计仍为425/495完整阅读、422/495理解完成；未新增完整文件审计标记。三个超大文件专项状态未变，本轮工作集中在会话清理闭环。

## 2026-12-11 本轮追加：DB_SAVEHUMANRCD重复写入语义与CloseAccount通道疑点

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮读取 DBSvr/ProcessDBMsg.cpp 的 ProcessDBMsg、SaveHumanRcd、SaveHumanMagicRcd、SaveGenItemRcd，以及 GameSvr/MainWndProc.cpp、Global.cpp、SockMsg_LogSvr.cpp、LoginSvr/GateCommSockMsg.cpp、LoginSvr/GateInfo.cpp、LoginGate/ServerSockMsg.cpp。

DB保存链新增确认：
1. DBSvr::ProcessDBMsg() 的 DB_SAVEHUMANRCD 分支依次调用 SaveHumanRcd、SaveHumanMagicRcd、SaveGenItemRcd；不是单一事务函数。
2. SaveHumanRcd执行按角色名WHERE条件的UPDATE；SaveHumanMagicRcd先DELETE该角色全部魔法记录，再逐条INSERT当前快照；SaveGenItemRcd先DELETE该角色全部通用物品记录，再逐条INSERT当前快照。
3. 因而对完全相同的角色快照顺序重复处理，角色字段UPDATE与魔法/通用物品的DELETE+INSERT在最终数据层面通常趋于幂等（最后状态重建为同一快照），不能简单定性为重复保存必然破坏数据。但各步骤没有在这几段代码中体现统一事务；若中途SQL失败，魔法/通用物品表可能留下已删除但未完整重建的状态。若两份快照不同，后处理请求会覆盖前一份状态。DB线程是否可能并行、数据库层事务隔离和执行失败细节仍待核验。

账号关闭通道新增疑点：
1. CUserInfo::CloseAccount()发出的协议形态为 `%S<loginID>/<certification>$`。
2. LoginSvr/GateCommSockMsg.cpp 的 case 'S' 调用 CGateInfo::ReceiveServerMsg()；该函数将收到的字符串按斜杠分割，然后执行 UPDATE TBL_ACCOUNT SET FLD_CERTIFICATION=<cert> WHERE FLD_LOGINID='<loginID>'。所以它的可见语义是更新账号认证编号，不是直接删除账号或清理会话。
3. 但 GameSvr/MainWndProc.cpp 当前启动路径中，DBServer连接使用 g_csock；LoginSvr连接 g_clsock 的 ConnectToServer 行被注释。Global.cpp 将 g_clsock 初始化为 INVALID_SOCKET；SockMsg_LogSvr.cpp 只处理该socket事件，没有显示连接建立逻辑。本轮尚未穷尽全仓对 g_clsock 的赋值，故结论是“当前可见启动连接路径未建立该通道”，而不是断言所有运行配置下必然无效。需继续全仓检查是否有其它赋值或动态重连路径。
4. LoginGate/ServerSockMsg.cpp 中的 `%X` 处理为客户端socket断开通知；这与 `%S` 认证编号更新协议是不同通道，不能混为一谈。

常规审计未新增完整文件：仍为425/495完整阅读、422/495理解完成。三个大文件仍完整阅读、深入理解未完成；本轮对WHDXGraphic.cpp仅复核了绘制函数目录，没有将其专项理解进度上调。

## 2026-12-11 本轮追加：DB保存串行消费与角色对象队列复核

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮从Git tree定位并回读 GameSvr/Global.cpp、GameSvr/GameSvr.cpp、GameSvr/SockMsg_LogSvr.cpp、GameSvr/ObjectEngine.cpp（全文件及队列函数段）、DBSvr/ProcessDBMsg.cpp（保存函数与工作线程段）。

DB保存线程的新证据：DBSvr::ProcessDBMsg()是一个消费g_DBMsgQ的工作线程函数，循环中每次PopQ一个消息，按wIdent同步执行对应处理，再delete pSendBuff，然后SleepEx(1)。当前代码显示单个该worker内DB_SAVEHUMANRCD请求顺序处理；因此不能再把“同一DB队列被多个ProcessDBMsg worker并行消费”当作已知风险。仍需检查线程创建处是否启动多个ProcessDBMsg实例，且数据库连接/外部写入仍可能有其他并发来源。

DB_SAVEHUMANRCD的三个步骤在worker内按顺序调用：SaveHumanRcd→SaveHumanMagicRcd→SaveGenItemRcd。新核验到SaveHumanRcd返回FALSE时，调用方没有检查返回值，仍继续保存魔法和通用物品。由此确认一个更具体的部分失败窗口：角色主记录UPDATE失败时，魔法与通用物品仍可能被更新为新快照，形成跨表数据版本不一致。魔法/通用物品各自DELETE后逐条INSERT，也未见事务回滚；单条失败会记录日志但继续后续记录。

对象队列专项复核：ObjectEngine.cpp的AddProcess会复制pszData并压入m_ProcessQ；AddDelayProcess同样复制数据并压入m_DelayProcessQ，但不会检查m_fIsGhost。AddProcess在m_fIsGhost时不入队，但其new _TPROCESSMSG发生在判断之前，若对象为Ghost则该新分配消息结构没有释放，构成静态可见的泄漏路径（分配成功且m_fIsGhost为TRUE时）。本轮未能在ObjectEngine.cpp中定位CCharObject::Operate定义；该消费函数实际位于其它源文件，后续应从头文件声明/调用点定位，不以未命中误判为不存在。

g_clsock复核：Global.cpp将其初始化为INVALID_SOCKET；GameSvr.cpp当前InitInstance可见启动路径建立ODBC数据库连接，未见LoginSvr socket连接；SockMsg_LogSvr.cpp只处理FD_CONNECT/FD_CLOSE/FD_READ事件，其中FD_CLOSE关闭并重置g_clsock，文件本身没有连接创建。此前在MainWndProc.cpp看到的LoginSvr ConnectToServer路径为注释状态。尚未全仓穷尽赋值点，因此只能报告当前可见启动路径无活动连接建立证据，不能断言所有路径都不会连接。

审计数字未变：常规完整阅读425/495，理解完成422/495；C/C++完整阅读347/347、理解344/347。此轮只做已读文件的局部闭环核验，没有新增完整文件审计状态。三个超大文件仍均完整阅读、专项深入理解未完成；ObjectEngine.cpp本轮推进了队列入队端理解，但Operate消费端尚未闭环。Android实机验收无新证据。


## 2026-12-11 本轮追加：CPlayerObject延迟队列与普通队列释放路径闭环

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮从Git tree定位到真正的玩家消费函数位于GameSvr/ObjectPlayer.cpp::CPlayerObject::Operate（约2118行），而不是ObjectEngine.cpp。

1. CPlayerObject::Operate先读取m_DelayProcessQ当前数量，逐项PopQ；未到DeliveryTime则重新PushQ并continue；到期消息按wIdent执行，随后仅delete lpProcessMsg，没有释放lpProcessMsg->pszData。故延迟消息若携带非空pszData，会在消费后泄漏该字符串缓冲区。随后读取普通m_ProcessQ，按进入循环时的队列数量逐条消费；switch后若pszData非空则delete[]，再delete消息结构，普通队列字符串负载有明确释放。
2. CMonsterObject::Operate延迟队列采用同样的“未到期重入队，到期switch后delete消息结构”模式，也没有释放pszData；普通队列部分同样只看到delete消息结构，尚需检查怪物普通队列是否存在非空pszData生产者，不能直接外推玩家队列结论。
3. 已在ObjectPlayer.cpp中定位到的AddDelayProcess调用（治疗、延迟魔法、召唤等）传入的pszData均为NULL；ObjectMonster.cpp已定位的蜂后产蜂和伤害延迟调用也传NULL。因此目前证明的是“延迟队列消费端对非空pszData没有释放”，尚未证明实际调用方传入非空字符串，不能把条件泄漏表述为已发生泄漏。还需对GameSvr全体源码AddDelayProcess调用点做穷尽扫描。
4. 普通玩家队列尾部（ObjectPlayer.cpp约3198-3206行）明确先delete[] pszData再delete lpProcessMsg；这纠正并细化了此前“消息对象delete可能不释放内部字符串”的笼统说法：普通玩家队列有显式释放，延迟队列没有。
5. 调度器ProcessUserHuman仅对USERMODE_PLAYGAME会话调用CUserInfo::Operate，后者转调m_pxPlayerObject->Operate；登出切为LOGOFF后，不能仅凭队列残留推断普通/延迟队列仍会被调度消费。

常规审计未新增整文件状态：仍为425/495完整阅读、422/495理解完成。ObjectPlayer.cpp此前已完整阅读，本轮是在其基础上完成消息消费路径局部理解，不改变审计计数。ObjectEngine专项推进为“入队端已读、玩家消费端已定位并理解、非空延迟负载实际来源仍待穷尽”。


## 2026-12-11 本轮追加：GameSvr延迟消息生产者穷尽扫描与图形模块边界

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。按Git tree列出GameSvr目录49个C/C++/头文件（其中48个为实际源代码/头文件，另1个resource.h资源头），分批读取48个代码文件并检索AddDelayProcess调用。

结果：真实业务调用点集中于ObjectEngine.cpp（6处）、ObjectMonster.cpp（3处）、ObjectPlayer.cpp（5处），共14处；所有调用传入的pszData实参均为NULL。ObjectEngine.cpp中另有UpdateDelayProcess对旧消息的移除和重新调用AddDelayProcess的转发语句，以及函数定义/头文件声明，不是额外业务生产者。由此在当前固定版本的GameSvr 48个代码文件范围内，未发现非空延迟字符串负载的实际生产调用。故此前延迟队列消费后不释放pszData的代码缺陷仍存在，但目前已核验调用路径不会触发该字符串泄漏；不能再将其描述为现行调用中的已触发问题。该结论范围仅限GameSvr目录，其他项目目录或动态/外部调用仍不在本轮扫描范围。

WHDXGraphic.cpp边界复核：全文件6295行的关键字扫描未发现RLE/WIL/WIX解码、文件读取或资源包解析入口。文件主要是CWHDXGraphicWindow的DirectDraw/Direct3D设备、显示模式、Surface绘制和文本/像素处理；DrawWithImage等函数接收已经解码好的WORD像素缓冲区并写入BackBuffer。因此WIL/WIX与RLE解析闭环不在此文件，应继续从WindHorn目录树定位资源管理器/图像纹理加载模块，而不能把显示Surface绘制误当资源解码。

常规审计计数维持425/495完整阅读、422/495理解完成；本轮扫描的是已定位目录内代码文件，不能把局部搜索等同于重新审计全部495文件。超大文件专项：ObjectEngine队列调用来源已核验；WHDXGraphic专项新增模块职责边界结论，解码算法仍待定位。


## 2026-12-11 后续追加：纠正WHDXGraphic职责判断，确认其中包含RLE绘制解码

固定源码 legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。本轮读取WindHorn的WHWilImage.cpp/.h、WHWilTexture.cpp/.h、WHImage.cpp/.h、WHSurface.cpp/.h、WHEngine.h，并读取Common/ImageHandler.cpp/.h、GameProcess/Actor.cpp相关片段及WHDXGraphic.cpp多个解码区间。

重要纠正：上一条记录称WHDXGraphic.cpp未发现RLE解码，这是不完整的关键字检索造成的错误。该文件未出现RLE字样，但存在大量以0xC0/0xC1/0xC2/0xC3控制码驱动的压缩像素流解析循环。例：DrawWithImageForCompMemToMem从行长度表推进每行，0xC0分支读取跳过长度并增加当前行宽；0xC1分支读取像素数量并复制后续WORD像素；0xC2/0xC3分支读取像素段并按两个选择色之一执行颜色调制。多个绘制函数存在相似的解码/裁剪逻辑。此前“WHDXGraphic纯显示输出层、不是解码器”的结论作废。

资源加载链新证据：
1. CImageHandler::LoadAllImage在Common/ImageHandler.cpp逐个NewLoad预定义WIL列表（tiles、houses、dungeons、M-Hum、WM-Hum、武器、Magic、Mon-1..12、NPC等），默认bIsMemMapped=TRUE、bComp=TRUE；GameProc.cpp初始化流程调用m_xImage.LoadAllImage()，没有检查各文件NewLoad返回值。
2. CWHWilImageData::NewLoad在WHWilImage.cpp把.WIL路径后缀改为.WIX，读取NEWWIXIMAGEINFO固定头和INT偏移数组；随后打开WIL并选择内存映射或整文件读入，NewSetIndex(0)建立第一帧记录指针。NewSetIndex按WIX偏移定位NEWWILIMAGEINFO，图像数据指针为记录头之后（压缩模式）或头部减去DWORD（非压缩模式）。
3. 新格式记录头NEWWILIMAGEINFO字段含width/height、pivot、shadow标志/偏移和dwImageLength；NEWWIXIMAGEINFO含标题、图像数量和偏移数组。
4. CImageHandler::AddTextr调用NewSetIndex，再将m_pbCurrImage指针与记录宽高交给D3DWILTextr_CreateEmptyTexture，随后RestoreEx创建DirectDraw纹理；WHWilTexture.cpp中的CopyDataToSurface/CopyDataToSurfaceToSurface也包含0xC0跳过、0xC1像素拷贝的压缩流遍历。
5. Actor.cpp的绘制路径直接传递m_pbCurrImage到WHDXGraphic.cpp中多个ForComp类函数；其中DrawWithImageForCompMemToMem明确包含C0/C1/C2/C3分支。故WIL/WIX索引读取、帧记录定位、压缩像素流解码和最终绘制构成已部分闭环。

待核验的代码风险点（目前仅静态代码疑点，不宣称已复现）：NewLoad/Load读取头和索引数组时未检查ReadFile返回长度；以if(hWixFile)而非INVALID_HANDLE_VALUE判断WIX句柄；NewSetIndex在边界检查前先访问pnPosition[dwIndex]；LoadAllImage忽略NewLoad返回值；NewLoad成功路径关闭WIL句柄但可见代码未关闭WIX句柄；Destroy的非内存映射分支SAFE_DELETE(m_pbStartData)需确认SAFE_DELETE宏是否使用delete[]；压缩解码循环尚未对输入流长度和输出宽高做统一边界验证。本轮未检查所有调用端及实际资源文件，因此风险需进一步验证。

常规审计仍维持425/495完整阅读、422/495理解完成；大文件专项：WHDXGraphic专项现在确认其核心像素压缩绘制逻辑，但仍需按函数族分段梳理C0-C3语义、裁剪、shadow/color变体和输入边界；WHWilImage与ImageHandler属于常规代码文件，本轮只是局部读取，不能计为整文件完整阅读。



## 2026-12-11 本轮补充：WIL/WIX索引边界、资源释放与压缩绘制函数族对照

固定源码：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮通过仓库递归Tree确认文件路径，再按固定commit读取 `WHDXGraphic.cpp`、`WHWilTexture.cpp`、`WHWilImage.cpp/.h`、`WHEngine.h`。

### 新增源码证据

1. `WHDXGraphic.cpp` 中确认多个压缩绘制函数族都解析同一类行长度表与C0-C3流：`DrawWithImageForCompMemToMem`（约1724行）、`DrawWithImageForComp`两种重载（约1985、2257行）、`DrawWithImageForCompClipRgnBase`（约2528行）、ClipRgnColor/Gray变体（约3999、4326、4704行）、`DrawWithImageForCompColorToMem`（约5126行）、`DrawWithImageForCompToMem`（约5430行）。C0推进透明/空白跨度；C1携带原始WORD像素段；C2/C3携带像素段并分别选择两种调色颜色。裁剪函数仍需逐个完成左右边界、行跨度、目标pitch和颜色处理对照。
2. 对照 `WHWilTexture.cpp` 的 `CopyDataToSurface` 与 `CopyDataToSurfaceToSurface`：两处循环只识别C0和C1，没有C2/C3分支；而WHDX直接绘制函数存在C2/C3处理。这说明纹理复制路径与直接绘制路径不是功能完全等价的通用解码器。是否因纹理输入只会出现C0/C1、或纹理路径遗漏调色像素，必须继续追踪调用方与样本数据，当前不下结论。
3. `WHEngine.h` 定义的 `SAFE_DELETE(p)` 实际使用标量 `delete (p)`，不是 `delete[]`。因此 `WHWilImage.cpp::NewLoad` 非内存映射分支以 `new BYTE[dwFileSize]` 分配，而 `Destroy()` 使用 `SAFE_DELETE(m_pbStartData)`，形成确定的分配/释放形式不匹配（应进一步核验项目编译器/运行时行为，但源码语义上应改为数组释放）。
4. `NewLoad()` 成功打开WIX后读取头和偏移数组，成功路径只见 `CloseHandle(hWilFile)`，没有关闭 `hWixFile`；失败分支及MapView失败分支则有关闭WIX。与旧 `Load()` 的成功路径不同，NewLoad成功路径存在WIX句柄未关闭的静态资源泄漏候选。
5. `NewLoad()` 和旧 `Load()` 均用 `if (hWixFile)` 判断CreateFile返回句柄；Win32失败值为 `INVALID_HANDLE_VALUE`，不是NULL。NewLoad随后没有校验WIX头读取字节数、索引数组读取字节数；非映射分支也没有校验WIL读取字节数。以上是静态错误检查缺失，不代表已观察到文件损坏或运行时崩溃。
6. `NewSetIndex()` 的条件表达式先读取 `pnPosition[dwIndex]`，之后才检查 `dwIndex < nIndexCount`；无符号DWORD的 `dwIndex >= 0` 条件恒真。越界索引可能在检查前访问数组外部，需修正检查顺序并验证索引数量/偏移有效性。
7. `NewLoad()` 调用 `NewSetIndex(0)` 时忽略其BOOL结果，之后无论首帧索引是否有效都返回TRUE；调用者可能拿到成功状态但当前帧指针未建立。还需检查ImageHandler上层是否校验图像记录指针。
8. `NEWWILIMAGEINFO`字段包括width/height/pivot、shadow标志及shadow pivot、dwImageLength；`NEWWIXIMAGEINFO`包括标题、索引数量与偏移数组。当前仅确认结构定义，尚未从完整格式写入端核对版本、偏移单位、打包对齐和dwImageLength实际约束。

### 统计口径

本轮是针对性分段读取与跨文件核验，没有新增任何文件从第1行到末行的完整阅读审计，因此常规统计保持425/495完整阅读、422/495理解完成；三个超大文件专项仍是“完整阅读、深入理解未完成”。Android设备/模拟器无新截图或连续移动验收证据，独立复刻可执行度仍为0%。
