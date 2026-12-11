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