# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T10:59:32Z（与最新审计 JSON 对齐）
- 源码文件清点率：100%（495/495）
- 常规完整阅读：85.86%（425/495）
- 常规理解完成：85.25%（422/495）
- C/C++源码阅读：100%（347/347）
- C/C++源码理解标记：99.14%（344/347）
- 已读但尚未标记完全理解：3个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）
- 未完成审计阅读：70个；当前清单主要为IDE缓存/工程辅助文件、图标/光标资源及少量编译产物，不应误称为70个未读C++源码。
- 本轮新增完整文件阅读：0；新增函数级/跨文件理解核验：3个大型文件（图像绘制、战斗伤害、装备与技能消息链）。
- Android独立复刻可执行度：0%（没有新的Android APK实机安装、截图和连续移动验收证据）。

## 本轮实际研究增量

1. ObjectEngine.cpp：补齐普通/延迟消息去重和入队语义、AddRefMsg广播缓存、SearchViewRange可见集合差分，以及步行/跑步的门事件与格子占位流程。新增发现缓存刷新扫描±12格而复用过滤≤11格，且缓存复用条件使用赋值表达式更新对象地图指针，需结合地图切换生命周期进一步核验。
2. ObjectPlayer.cpp：与ObjectEngine.cpp::IncHealthSpell交叉核验，确认RestoreHealSpell的增量魔法恢复达到阈值分支错误将魔法恢复量累加到HP而非MP；更正此前关于死亡角色仍进入增量恢复分支的推断，死亡分支已提前return。
3. WHDXGraphic.cpp：补齐DirectDraw资源销毁/初始化依赖，确认FAILED(hr == CreatePrimarySurface())是错误HRESULT判断，无法检测surface创建失败；同时纠正对相邻SUCCEEDED/FAILED赋值表达式的过度定性。

## 统计纪律

- 只有完整覆盖有效源码行才增加逐文件阅读数；本轮没有新增完整文件阅读。
- 函数级复读和跨文件核验只增加理解证据，不冒充新文件阅读。
- 70个未完成审计项主要是非源码/工程辅助二进制文件，仍保留在495总清单内，不从总数中静默剔除。
- 大文件专项与常规逐文件审计独立统计，不互相替代。
- 自动清点/哈希校验不代表后台自动阅读或AI理解。


## 追加研究增量（2026-12-11 后续核验）

- ObjectPlayer.cpp：完成CPlayerObject::Operate命令分发后半段复核；确认移动/攻击/魔法命令由服务端权威执行并返回GOOD/FAIL及服务器tick，Walk/Run客户端坐标路径已注释，服务端按当前方向重算目标格。该结论直接约束Android摇杆适配方式。
- 检查ObjectEngine.cpp与ObjectPlayer.cpp全部可见AddDelayProcess调用点，均传NULL pszData，暂未发现延迟消息字符串负载泄漏的实际调用实例。
- 新增CM_DROPITEM缺陷候选：pszData为空时仍编码未初始化的szDecodeData栈缓冲区前12字节；待确认消息入口可达性。
- 本轮完整文件阅读增量仍为0；理解证据增加，但understood仍维持344/347。


## 后续续读记录（本轮）

- WHDXGraphic：补读基础像素绘制、RLE压缩图像合成、alpha混合、Present与surface恢复。
- ObjectEngine：补读物理/魔法减伤、命中与攻击节流、技能加成、武器/装备耐久和战斗延迟消息。
- ObjectPlayer：补读消耗品持续恢复、装备穿脱属性检查、技能分派与延迟命中队列。
- 发现的整数除法精度风险暂列待核候选，不计入已确认缺陷。
- 本轮仍未完成三份文件的全局理解闭环，阅读与理解统计保持不变。


## 2026-12-11 本轮继续核验

- ObjectPlayer：从网络报文分派追到装备穿脱处理，定位槽位参数未见显式范围校验，多个函数直接以该参数索引装备数组；列为高风险越界访问问题，数组容量及更上游验证仍待查。
- ObjectEngine：确认物理/魔法受击减伤函数的护盾公式先对整数伤害做/100，低于100的伤害归零；设计意图待核，不直接定为缺陷。
- WHDXGraphic：确认DrawWithSurface忽略Blt HRESULT并无条件返回TRUE；PutsHan忽略GetDC HRESULT，失败路径句柄处理风险；CreateGameFont空BackBuffer时局部高度未初始化，调用前置条件待查。
- 本轮新增完整文件阅读0；新增调用链/函数语义核验3个大文件。常规阅读和理解计数不变。


## 2026-12-11 新增核验：CM_DROPITEM回包缓冲区

- 追踪UserInfo::ProcessUserMessage → CCharObject::AddProcess → CPlayerObject::Operate → fnDecode6BitBufA/fnEncode6BitBufA。
- 解码函数对空/非法负载可返回0且只写实际解码字节；调用方未清零12字节目标数组，仍固定编码并回发，形成条件性未初始化栈数据回传风险。需要后续运行时验证报文可达性和实际泄漏字节。
- 装备槽位参数仍缺少显式范围检查，数组容量尚未找到，不臆测上界。
- 本轮新增完整文件阅读0；理解标记维持344/347；Android复刻验收仍无新证据。


## 2026-12-11 装备槽位边界核验补充

- 找到`_THUMANRCD.szTakeItem`定义：`char[10][12]`，物理有效下标0..9；命名槽位常量只定义0..8。
- 核实默认消息结构体字段顺序与`fnMakeDefMessage`：客户端`SendTakeOnOffItem`把槽位放在`wParam`；服务端消息分派将其放入AddProcess的`lParam2`，ObjectPlayer再将其转为`WORD wWhere`。修正此前把`nRecog`误写成槽位来源的描述。
- 当前穿脱函数链未见`wWhere < 10`校验；静态确认`wWhere >= 10`会越界。客户端正常API的槽位参数为BYTE，但服务端协议字段是WORD，仍需服务端验证。未进行动态攻击报文验证。
- 本轮新增完整文件阅读0；理解完成统计不变；Android复刻可执行度仍无新验收证据。


## 2026-12-11 装备槽位处理分支与重量计算进一步核验

- 继续追踪`ObjectPlayer.cpp`：普通装备穿戴调用`CheckTakeOnItem`；通用物品穿戴直接调用`ServerGetTakeOnGenItem`，跳过普通装备资格/负重检查函数。两条路径都直接以`wWhere`索引`szTakeItem[10][12]`，未见局部`wWhere < 10`校验；卸下路径也在比较前直接索引。
- 新发现`CalcWearWeightEx`仅遍历0..7，而`U_RINGR`为8；右戒指槽重量不参与此负重计算。`RecalcAbilitys`则遍历0..8，循环边界不一致。
- 数组第9下标虽在物理范围内，但不在命名槽位常量0..8内，也未被装备属性重算循环覆盖；用途仍待确认。
- Gate `ProcMakeSocketStr`将消息头重新编码并原样追加payload，本函数未发现装备槽位范围检查；仍需核对完整接收入口是否另有校验。
- 本轮新增完整文件阅读0；新增函数/跨文件调用链核验；阅读与理解计数不变；Android验收无新增证据。


## 2026-12-11 CM_DROPITEM入口与缓冲区边界复核

- 客户端SendPacket对非空payload按strlen编码，空指针只发送默认消息头；在本轮检查的InventoryWnd调用点中未发现CM_DROPITEM正常发包，正常触发来源待进一步定位。
- GameSvr GM_DATA分支完成会话/socket检查后直接进入ProcessUserMessage；CM_DROPITEM把消息体尾后地址传给AddProcess。AddProcess对非NULL数据用memlen扫描并复制，空消息体时尾后指针仍非NULL，需继续查接收缓冲区NUL终止/容量规则，暂不判定为已证实越界读取。
- Operate的CM_DROPITEM分支在无数据或解码失败时仍会编码固定12字节局部缓冲区；未初始化栈数据回传静态路径成立，但报文可达性及动态泄漏未验证。
- 本轮新增完整文件阅读0；只增加函数级与跨模块入口核验，阅读/理解统计不变；Android验收无新证据。


## 2026-12-11 消息队列析构与负载所有权核验

- 沿 GameSvr/StdAfx.h 确认实际包含 Def/Queue.h；CWHQueue 继承 CQueue<BYTE>，析构调用 ClearAll()。
- Def/_OrzEx/queue.h 的 Dequeue 只摘除节点并返回 BYTE*；Def/_OrzEx/list.h 的 ClearAll 默认 bClearData=true、bDeleteArray=false，最终由 CListNode<BYTE>::Clear(false) 对队列数据指针执行 delete。
- ObjectEngine.h 的 _TPROCESSMSG 含独立 char* pszData；ObjectEngine.cpp 的 AddProcess/AddDelayProcess 对非空 pszData 单独 new char[nLen] 并复制。队列 ClearAll 不会释放 _TPROCESSMSG::pszData。
- 因此对象析构时若队列残留带非空 pszData 的消息，外层消息内存虽被队列清理，但内部字符串分配会泄漏。已发现真实非空负载入队调用：ObjectEngine.cpp 的 AddRefMsg 转发 m_szName / 地图物品 szName，ObjectPlayer.cpp 的 RM_WHISPER 使用 szChatMsg。是否在销毁瞬间仍残留，需进一步追踪对象销毁与队列排空时序；当前结论限定为条件性泄漏风险。
- CWHQueue 锁住 PushQ/PopQ，但析构 ClearAll 未加锁；对象析构期间是否仍有并发生产者/消费者，需结合玩家对象销毁线程和调度停止顺序核验。
- _TPROCESSMSG::pCharObject 是裸指针，队列本身未提供引用计数；延迟事件在目标对象销毁后是否可能解引用，仍需核对实体移除/销毁路径。
- 本轮仅新增函数/跨文件理解核验；不增加常规完整文件阅读计数。三个大型文件仍保持 read=true、understood=false。


## 2026-12-11 玩家对象池、登出回收与队列生命周期核验

- 沿 `Global.cpp` 确认 `g_xPlayerObjectArr` 是容量 10,000 的全局 `CStaticArray<CPlayerObject>`；`CStaticArray::GetFreeKey()` 只通过元素 `IsEmpty()` 寻找空位；`CPlayerObject::IsEmpty()` 返回 `m_bEmpty`。
- `CPlayerObject::Constructor()` 初始化 `m_bEmpty=true`，两条 `LoadPlayer` 路径在占用对象槽时设为 false。当前核验的 `CUserInfo::CloseUserHuman()` 只保存角色、清理可见对象、从地图移除并设置 `m_fIsAlive=false`，没有把对应 `CPlayerObject::m_bEmpty` 复位；Gate断开路径设置的是 `CUserInfo::m_bEmpty=true`，不是玩家对象的空闲标记。
- 因此在已检查的登录/登出/断线路径中，玩家对象池槽位没有看到回收动作；若没有其他未发现的复位路径，长期运行会逐渐耗尽10,000个玩家对象槽位。该结论已由静态数组分配、GetFreeKey判定、占用赋值和登出路径交叉支持；继续全仓库搜索所有 `m_bEmpty` 写点，确认不存在别处复位后再升级为完全确认。
- `ProcessUserHuman` 线程遍历 `g_xUserInfoList` 并调用 `CUserInfo::Operate()`；Gate的 `ServerWorkerThread` 在断线时会设置用户槽为空、从地图移除玩家并从活动用户链表摘除。该处理与玩家队列消费/登出保存涉及不同线程；当前看到的 `ProcessUserHuman` 调用路径没有围绕 `Operate()` 持有同一用户锁，需进一步核验断线/登出与消息消费之间的竞态。
- 玩家对象采用10,000项静态数组，不会在普通登出时析构；因此此前队列析构时 `pszData` 嵌套负载泄漏的风险，不能描述为每次玩家登出都会触发。它仍适用于对象池元素最终析构或其他真实销毁路径；普通登出后的队列残留与对象复用问题需另行追踪。
- `_TPROCESSMSG::pCharObject` 仍为裸指针；玩家对象池静态存活降低了玩家指针立即悬空的概率，但怪物对象存在 `ProcessMonster` 在Ghost超时后直接 `delete pMonsterObject` 的真实路径。其他角色队列中的延迟消息是否可能仍引用该怪物，尚未闭环，继续核验怪物死亡/ghost切换与延迟消息投递时序。
- 本轮新增函数级/跨文件生命周期核验；没有完成新的常规逐文件审计项，也不改变425/495阅读、422/495理解统计。Android实机验收没有新证据。


## 2026-12-11 玩家对象池标记全量核验与怪物幽灵销毁时序

- 对固定基准提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 下 GameSvr 的全部 49 个 C++/头文件逐个检索 `m_bEmpty` / `IsEmpty()`：`CPlayerObject::m_bEmpty` 的赋值仅见构造初始化 true、两条 ProcessLogin::LoadPlayer 路径设 false；未发现登出、断线或其他路径将玩家对象槽重新设 true。注意 `UserInfo.cpp::CloseUserHuman` 的 `m_bEmpty=true` 属于 CUserInfo 自身，不是 CPlayerObject。
- 因此玩家对象池耗尽风险从“条件性待确认”升级为“固定提交中静态路径已确认”：全局对象池容量10,000，GetFreeKey只接受IsEmpty()==true的对象；普通登出会把CUserInfo设为空，但不释放CPlayerObject槽。第10,001次累计角色加载在没有其他重置路径时将无法取得槽位。这里是累计占用槽位数，不等同同时在线人数。
- 玩家对象池元素由全局静态数组持有，普通登出并不delete CPlayerObject；CloseUserHuman会清理可见对象、从地图移除、设置m_fIsAlive=false并关闭账号，之后CUserInfo自身m_bEmpty=true。此生命周期也修正了“玩家对象登出时析构队列”的旧风险表述：普通登出不触发玩家对象析构。
- 怪物销毁路径已进一步核验：CCharObject::MakeGhost先设m_fIsGhost并记时，再Disappear从地图移除并广播RM_DISAPPEAR；ProcessMonster线程停止对Ghost执行Operate，超过3分钟后直接delete该怪物并从怪物生成列表摘除。
- AddRefMsg只向视野内非Ghost的玩家对象入队，但消息的pCharObject字段保存发送者this裸指针。因此在玩家消息队列尚未消费时，可能留有指向Ghost怪物的裸指针；怪物在3分钟后销毁。是否能形成实际悬空解引用，取决于玩家消息处理时序、消息类型对pCharObject的使用方式和队列残留情况，暂列为UAF风险候选，尚未证明可触发。
- 消息消费路径的PopQ调用位于UpdateProcess/UpdateDelayProcessCheckParam1等更新函数；下一步要确认Operate中何时清空队列、哪些消息处理分支解引用pCharObject，以及Ghost发送的消息是否在删除前必然消费。
- 本轮仍是跨文件函数级核验，未新增完整文件阅读；常规统计维持425/495阅读、422/495理解，C/C++维持347/347阅读、344/347理解。三个大文件仍完整覆盖、理解未闭环。Android真机验收没有新证据。


## 2026-12-11 队列消费者对发送者裸指针的解引用核验

- 继续读取 `ObjectPlayer.cpp::CPlayerObject::Operate()`（约2118行起）和 `ObjectMonster.cpp::CMonsterObject::Operate()`（约891行起），确认玩家与怪物均按队列长度快照逐条PopQ消费；延迟消息未到投递时间会重新PushQ，普通消息则按wIdent分支处理。未看到队列处理前统一验证 `pCharObject` 是否仍存活的机制。
- 玩家队列消费者存在多处分支直接解引用 `lpProcessMsg->pCharObject`：延迟 `RM_STRUCK` 调用发送者的 `AddRefMsg`；`RM_TRANSPARENT` 调用发送者的 `MagMakePrivateTransparent`；普通队列中的 `RM_TURN/RM_WALK/RM_RUN` 等会读取发送者的灯光、外观和状态；`RM_STRUCK`、`RM_OPENHEALTH`、`RM_CHANGELIGHT`、`RM_USERNAME` 等也直接访问发送者字段或方法。
- 怪物队列消费者同样在延迟 `RM_STRUCK` 分支访问 `lpProcessMsg->pCharObject->m_wObjectType`，在魔法伤害分支把该指针继续传给 `SetLastHiter` 等逻辑。
- 与已确认的Ghost回收路径结合：怪物进入Ghost后从地图消失，但 `ProcessMonster` 在Ghost超时3分钟后直接delete；已入玩家队列的早先消息并无统一的指针存活检查，也没有在怪物删除前扫描所有玩家队列并移除引用的证据。因此这是具体的悬空指针解引用风险，而不只是结构体里“存在裸指针”。但实际触发仍依赖消息在3分钟后仍残留、消费者线程延迟或竞态；目前静态代码尚不能证明线上必现。
- `RM_DISAPPEAR` 自身的消费者分支主要把对象地址编码进网络消息，并不代表所有队列消息都安全；真正风险在此前入队、稍后执行且会解引用发送者的消息。
- 常规审计 JSON未变：425/495完整阅读、422/495理解；三个超大文件仍全部覆盖但未完全理解。本轮仍是函数级交叉核验，没有增加完整文件阅读数量。


## 2026-12-11 AddProcess Ghost 接收者分支分配泄漏核验

- 复读固定提交 `ObjectEngine.cpp::CCharObject::AddProcess()`：函数入口先执行 `new _TPROCESSMSG`，之后才判断接收对象 `this` 的 `m_fIsGhost`。当接收对象已是Ghost时，整个初始化/入队分支被跳过，函数尾部没有释放刚分配的 `lpProcessMsg`。
- 因而只要某条调用路径对Ghost接收对象调用AddProcess且new成功，就会泄漏一个_TPROCESSMSG分配块；若pszData非空，此分支尚未复制字符串，因此泄漏主体是消息结构体本身。
- 重要边界：`AddRefMsg()` 枚举视野对象时会先过滤Ghost接收者，所以其常规广播路径不会触发这个分支。尚未完成全GameSvr调用点的穷尽搜索，暂定为“条件成立时确定泄漏、调用可达性待核验”，不能写成每次Ghost广播都会泄漏。
- 另外，AddDelayProcess没有同样的Ghost判断，函数在成功分配后会正常初始化并入队；Ghost对象本身停止Operate后，其延迟队列如何处理仍需与最终delete路径一起核查。
- 本轮未增加完整源码文件阅读数；本审计清单中剩余70项经扩展名核对均为IDE中间文件、资源/图标、可执行文件或目标文件，不是尚未阅读的C/C++源码。常规C/C++ 347/347完整阅读的统计仍成立，但其余非源码资产的元数据/格式审计尚未完成。


## 2026-12-11 Ghost 队列停摆与析构清理进一步核验

- 固定源码提交仍为 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮重新读取 `ObjectEngine.cpp`、`ObjectMonster.cpp`、`ProcessMonster.cpp` 的对应函数。
- `ProcessMonster` 对非Ghost怪物才调用 `Operate()`；Ghost怪物在三分钟等待期间不再消费普通/延迟消息队列，超时后直接 `delete`。
- `CCharObject::~CCharObject()` 只清理 `m_xVisibleObjectList`，没有显式遍历并释放 `m_ProcessQ` / `m_DelayProcessQ` 中 `_TPROCESSMSG::pszData`。队列成员析构会清理BYTE节点持有的外层消息指针，但不会自动释放消息结构内部单独new[]的pszData。
- 因此若Ghost对象停止Operate时仍积压带非空pszData的消息，最终析构可能泄漏内部负载。仍需核实怪物对象非空字符串负载入队的真实调用实例及队列成员析构顺序，不能扩大为所有Ghost必然泄漏。
- `MakeGhost()` 先设置Ghost标志再调用 `Disappear()`，后者广播 `RM_DISAPPEAR`。广播筛选的是非Ghost接收者，但消息发送者指针仍是Ghost对象；RM_DISAPPEAR自身消费者主要序列化发送者地址，不足以单独证明UAF。重点仍是Ghost前已入队、稍后会解引用发送者的旧消息。
- `AddProcess()` 对Ghost接收者的分配泄漏仍是“分支成立则确定、调用可达性未穷尽”；`AddRefMsg()` 常规广播会过滤Ghost接收者。
- 本轮没有新增完整文件阅读；只增加函数级/跨文件生命周期理解证据。审计JSON未更新，累计统计仍按其生成时间2026-12-11 10:59:32 UTC：425/495完整阅读、422/495理解；C/C++ 347/347阅读、344/347理解。Android真机验收没有新证据。


## 2026-12-11 非空消息负载来源收敛

- 固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。逐条列出 `ObjectMonster.cpp` 中可见的 `AddRefMsg` 调用：实际启用的调用均传 `NULL`；唯一传入 `szTemp` 的 `RM_MONSTERSAY` 调用处于注释代码中。因此不能据基类通用字符串复制逻辑，直接认定怪物必然生成非空pszData消息。
- 进一步核对 `ObjectEngine.cpp`：基类 `CCharObject::TurnTo/TurnXY` 会用 `m_szName` 调用 `AddRefMsg(RM_TURN,...)`；但本轮未找到足够证据证明Monster AI实际走到这两个函数，暂不把它计为怪物真实非空负载调用点。
- `ObjectMonster.cpp::InheritedRun` 调用 `CCharObject::Run()`；怪物普通移动的Walk/Run路径在基类分别发出RM_WALK/RM_RUN且pszData为NULL。该路径本身不产生字符串负载。
- 因此Ghost怪物析构时嵌套pszData泄漏风险仍然是条件性：需要存在可达的怪物非空负载入队路径并在Ghost停止Operate时残留。当前确认的玩家RM_WHISPER字符串负载不能直接外推到怪物队列。
- `ObjectEngine.h` 中两个队列是CCharObject成员；析构函数体结束后成员按声明逆序析构（延迟队列先于普通队列），队列外层消息指针会由队列节点清理，但_TPROCESSMSG内部pszData仍没有析构器负责释放。
- 本轮没有新增完整文件阅读；新增的是调用点分类与继承路径核验。累计统计仍以审计JSON生成时间2026-12-11 10:59:32 UTC为准：425/495阅读、422/495理解，C/C++ 347/347阅读、344/347理解。Android验收无新证据。


## 2026-12-11 怪物目标指针与玩家登出状态交叉核验

- 固定源码基准：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮复读 `ObjectMonster.cpp`、`ObjectEngine.cpp`、`ProcessLogin.cpp`、`UserInfo.cpp`、`ProcessUserHuman.cpp` 的目标选择、AI运行、玩家池分配和登出路径。
- 怪物目标由 `SelectTarget(pVisibleObject->pObject)` 保存为裸指针；`CMonsterObject::Run()` 在目标存在时只检查焦点超时、`m_fIsDead`、`m_fIsGhost` 和坐标距离，没有检查玩家实体的 `m_fIsAlive` 或其所属会话是否仍在线。
- `CMonsterObject::Think()` 每约3秒调用 `IsProperTarget(m_pTargetObject)`；其玩家分支调用 `CPlayerObject::IsEmpty()`。但该方法返回 `m_bEmpty`，而此前对GameSvr全部49个C++/头文件的写点核验表明，玩家实体的 `m_bEmpty` 只在构造时置true、两条LoadPlayer路径置false，登出时没有复位。
- `CUserInfo::CloseUserHuman()` 保存玩家数据、清空该玩家自己的可见对象列表、从地图移除玩家并将 `m_fIsAlive=FALSE`；没有把玩家实体标记为dead/Ghost，没有清空玩家自身的 `m_pTargetObject`，也没有遍历其他怪物以清除指向该玩家的目标指针。玩家对象来自静态10,000项数组，普通登出并不delete该对象。
- 因此当前源码证据更支持“登出后目标指针仍指向一个存活于静态池内、但逻辑上已离线的玩家对象”的陈旧目标/状态清理缺陷，而不是立即释放导致的UAF。由于 `m_bEmpty` 仍为false、`m_fIsDead/m_fIsGhost` 未被登出流程置位，怪物的目标有效性检查可能继续通过；同地图时 `AttackTarget` 还会读取该离线对象的位置。怪物是否能进一步对离线角色执行有效伤害/状态变更，仍需继续追踪攻击函数对 `m_fIsAlive` 的使用和地图移除后的具体分支，暂不写成已动态证实。
- `CCharObject::AddRefMsg` 的广播接收者来自地图格对象列表，并过滤Ghost；玩家登出时从地图移除，后续广播通常不再把该玩家当接收者。但这不等价于清除已经由怪物保存的 `m_pTargetObject` 裸指针。
- 本轮新增跨文件生命周期理解，没有完成新的常规完整文件阅读；审计JSON未更新，累计仍按其生成时间2026-12-11 10:59:32 UTC报告：425/495完整阅读、422/495理解；C/C++ 347/347完整阅读、344/347理解。三个大文件仍是完整覆盖、understood=false。Android真机验收无新证据。


## 2026-12-11 离线玩家仍被怪物攻击的静态调用链确认

- 在上一轮“怪物目标指针跨玩家登出生命周期”基础上，继续核对 CMonsterObject::Attack()、CCharObject::_Attack() 和 CCharObject::StruckDamage() 调用链。
- CMonsterObject::Attack() 将保存的 m_pTargetObject 传入 _Attack(CM_HIT,...)；_Attack 对目标调用 IsProperTarget，成功后计算伤害并调用 pObject->StruckDamage(nPower)。本路径没有在攻击前检查目标玩家的 m_fIsAlive。
- 与 CloseUserHuman() 的行为合并：登出仅设置 m_fIsAlive=FALSE 并从地图移除，未设置dead/Ghost、未清空怪物目标指针；玩家实体静态池槽位仍保留且 m_bEmpty 未复位。怪物Run/Think的有效性检查因此仍可能把该玩家视为有效目标。
- 由此确认固定源码中存在“离线玩家对象仍可能被怪物AI作为目标并执行StruckDamage”的静态调用路径。这里的“确认”指代码路径与缺失状态检查已被交叉验证，不代表已在服务器运行时复现，也不推断离线玩家数据最终是否会被持久化覆盖；实际触发仍依赖登出瞬间怪物已持有该玩家目标且后续AI攻击条件成立。
- 仍需继续检查 StruckDamage() 对离线对象的HP/状态写入、m_pUserInfo 的会话重用影响，以及怪物是否会在地图移除后因目标坐标/地图状态最终清空目标。
- 本轮仍未新增完整文件阅读；阅读/理解审计统计不变，Android真机验收无新证据。


## 2026-12-11 追查离线伤害写入与UserInfo指针残留

- 固定源码基准仍为 legend176/LegendOfMir2_VC commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
- CCharObject::StruckDamage() 在伤害生效时先处理目标的装备耐久：若 m_pUserInfo 非空，会通过 GetDress()/GetUseItem() 访问用户物品记录，并可能修改耐久、移除装备记录、调用 AddProcess()；随后 DamageHealth() 直接减少实体 m_WAbility.HP。DamageHealth() 本身不检查 m_fIsAlive。
- CUserInfo::CloseUserHuman() 保存角色数据后，清理并delete该会话的物品、普通物品、魔法记录；随后只将 CUserInfo 自身 m_bEmpty=true。它没有把 m_pxPlayerObject->m_pUserInfo 置空，也没有将 m_pxPlayerObject 置空或重置玩家实体的 m_bEmpty。玩家对象上的 m_pUserInfo 因而保留指向该 CUserInfo 对象的裸指针。
- 这使上一轮攻击路径产生更深的条件性风险：怪物若在登出后仍攻击该静态池玩家对象，StruckDamage() 会继续尝试通过残留 m_pUserInfo 访问会话数据。若对应用户记录链已被CloseUserHuman清空，访问通常可能返回空；但若CUserInfo对象被重新分配给其他会话，旧玩家对象的 m_pUserInfo 就可能指向被复用的会话容器，存在跨会话数据访问/错误装备耐久修改的风险候选。必须继续核验 CUserInfo 对象池/复用策略及 GetDress/GetUseItem 在清空后和复用后的具体行为，暂不能断言已发生跨用户污染。
- 玩家对象的 HP 变化只发生在内存中的 m_WAbility.HP；CloseUserHuman() 在登出时先 SaveHumanToDB()，之后才执行地图移除和 m_fIsAlive=false。怪物在登出后造成的HP变化不会自动通过本调用链再次触发 SaveHumanToDB；因此目前没有证据证明该伤害会持久化到角色数据库或影响重登HP。
- 本轮未新增完整文件阅读；审计数字不变。Android真机验收无新证据。


## 2026-12-11 静态用户会话池复用与旧玩家对象残留指针

- 固定源码版本：legend176/LegendOfMir2_VC commit 23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
- 新追到 CUserInfo 的分配入口 GateInfo.cpp::OpenNewUser：通过 g_xUserInfoArr.GetFreeKey() 从全局 CStaticArray<CUserInfo>(10000) 取槽，写入会话信息并将 m_bEmpty=false。
- StaticArray.h::GetFreeKey() 通过元素 IsEmpty() 搜索空槽；CUserInfo::CloseUserHuman() 最后把自身 m_bEmpty=true。因此登出后的 CUserInfo 槽确实会重新进入可分配集合。该点不再只是推测。
- CloseUserHuman() 没有将 m_pxPlayerObject 置NULL，也没有把玩家对象的 m_pUserInfo 置NULL。玩家对象池另有 CStaticArray<CPlayerObject>(10000)；CPlayerObject::Constructor() 将 m_bEmpty=true，但 LoadPlayer() 把占用对象设为false，CloseUserHuman() 没有把它恢复为true。因此旧玩家对象仍作为静态池元素保留，且其 m_pUserInfo 继续指向原 CUserInfo 槽。
- 后续 GateInfo::OpenNewUser() 重新分配同一 CUserInfo 槽时，只把 CUserInfo::m_pxPlayerObject 设NULL；它不会反向清除旧玩家对象中的 m_pUserInfo。LoadPlayer() 给新玩家对象写入该 CUserInfo 指针。于是旧玩家对象和新玩家对象可能同时持有同一个已复用的 CUserInfo*。
- 怪物仍保存旧玩家对象指针时，IsProperTarget() 只用旧玩家对象的 IsEmpty()（其 m_bEmpty 未复位，仍为false）做玩家池有效性检查；攻击进入旧对象 StruckDamage() 后会通过旧对象残留的 m_pUserInfo 访问当前复用槽中的新会话数据。StruckDamage() 调用 GetDress()/GetUseItem() 并可降低装备耐久、清空装备位置、调用 AddProcess() 及 RecalcAbilitys()。因此跨会话装备数据误访问/修改的静态路径已被完整连接。
- 证据边界：这是有条件触发的静态代码路径，前提是怪物在旧玩家登出前已持有该玩家目标，且目标/攻击路径未被其他未发现机制清理；尚未运行时复现。还需继续核对同一 CUserInfo 槽复用时，旧玩家对象的 m_pUserInfo 是否可能被其他路径重置，以及 AddProcess/发消息时是否进一步访问新会话 socket/gate 指针。
- 本轮未新增完整源码文件阅读；审计 JSON不变：425/495完整阅读、422/495理解（审计生成时间2026-12-11 10:59:32 UTC）。三个大文件仍完整覆盖但深层理解未闭环；Android真机验收无新证据。
