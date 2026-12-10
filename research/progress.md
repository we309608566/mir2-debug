# MIR2 源码研究进度（人工核验基准）

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 研究仓库：`we309608566/mir2-debug`，分支`main`
- 审计文件：`research/MIR2-reading-audit.json`，495条记录、495个唯一路径。
- 常规完整阅读：425/495（85.86%）；理解完成：372/495（75.15%）；已读待理解53；未完整阅读70。
- 本轮没有新增常规完整阅读或理解完成文件；本轮为已读文件的跨文件深入核验，不重复计数。
- Android独立复刻可执行度：0%（没有新增Android实现、APK和设备验收证据）。
- 注意：自动化清点/队列工作流不负责AI阅读或理解标记。不得将其自动生成的0/495阅读率覆盖人工审计统计；本文件此前尾部的0/495状态区块已被本轮替换，以审计文件为唯一统计依据。


## 本轮补充（2026-12-10：IOCP完成包与GateInfo生命周期）

- 固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：AcceptThread为每个Gate创建CGateInfo，将socket关联IOCP，随后提交一次Recv；CGateInfo内嵌两个OVERLAPPED，索引0为接收，索引1为发送。ServerWorkerThread收到完成包后先检查`dwBytesTransferred==0`，在此之前没有检查`GetQueuedCompletionStatus`的BOOL返回值，也没有先区分接收/发送操作类型；该分支会移除Gate并delete pGateInfo。
- `LegendOfMir2_Server/GameSvr/GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`：CGateInfo把`OverlappedEx[2]`直接内嵌在对象中，完成包的OVERLAPPED地址因此指向GateInfo对象内部。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：Recv把OverlappedEx[0]提交给WSARecv；Send/xSend使用OverlappedEx[1]提交WSASend。删除GateInfo时没有可见的CancelIoEx/CancelIo/等待所有完成包排空步骤。
- `LegendOfMir2_Server/Def/ServerSockHandler.h` SHA `859ef3f2702f1ac83ffa283b46fa368f0057d529`：_TOVERLAPPEDEX结构将OVERLAPPED和缓冲区放在同一对象中；但GameSvr实际使用的是GameSvr.h内的OVERLAPPEDEX定义。
- 由上述结构可确定一个待验证的IOCP生命周期风险：同一Gate的接收和发送操作各有独立OVERLAPPED；若一个完成包触发零字节分支并删除GateInfo，而另一个已提交操作仍会产生完成包，后续worker可能收到指向已释放GateInfo内部OVERLAPPED的地址。当前没有运行时复现，且Windows关闭socket后挂起I/O完成包的具体时序需要实测，因此定性为高优先级UAF候选，不写成已证实UAF。
- ServerWorkerThread对`GetQueuedCompletionStatus`返回值未作判断；当API因失败返回FALSE但仍提供非NULL OVERLAPPED时，代码仍可能沿`dwBytesTransferred==0`分支把I/O错误当作连接关闭。需要后续区分`lpOverlapped==NULL`的completion-port退出包、失败完成包和正常零字节接收。
- `LegendOfMir2_Server/Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`：CWHList节点统一为同一LINKEDLIST布局，`GetNext(pListNode)`只把参数转换为LINKEDLIST并返回该节点的next指针；因此ProcessUserHuman中对Gate列表节点调用另一CWHList实例的GetNext，虽然风格可疑，但不构成已证实错误，撤销此前将其列为可疑缺陷的判断。
- 同一List.h中CWHList所有临界区保护代码均被注释。Gate worker、AcceptThread和ProcessUserHuman等线程并发读写`g_xGateList`、`g_xUserInfoList`时没有该容器自身的同步保障。需进一步核实上层锁覆盖范围；不能仅凭此断言必然竞争，但它放大了Gate删除、列表摘链和UserInfo槽复用的并发审计优先级。
- 本轮没有增加审计文件的完整阅读/理解计数。审计仍为495条/495唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读。


## 本轮补充（2026-12-10：Gate实际发送调用链）

- 在固定参考提交`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`中，确认`ProcessUserHuman.cpp`每轮遍历Gate列表并调用`CGateInfo::xSend()`，循环末尾`SleepEx(1, TRUE)`；`ObjectEngine.cpp`把待发送消息放入Gate发送队列，直接`Send()`调用被注释。
- `xSend()`在没有检查前一异步发送是否完成的情况下，周期性复用同一`OverlappedEx[1].Buffer`和`OverlappedEx[1].Overlapped`提交WSASend，构成高优先级异步缓冲区/OVERLAPPED重入风险候选；尚未动态复现。
- 因此修正上一轮“Send标志卡住导致全局队列停滞”的表述：当前主路径为xSend，核心候选问题是没有单发送在途门闩，而非Send标志必然卡住。
- 本轮常规阅读与理解计数未增加：495条记录、495个唯一路径；完整阅读425、理解372、待理解53、未完整阅读70。Android独立复刻可执行度仍为0%，没有新增Android实现/APK/设备验收证据。
- 详细源码证据与风险边界见`research/large-file-analysis.md`的“Gate实际发送调用链与单OVERLAPPED重入风险”。


## 本轮补充（2026-12-10：Gate 活动发送路径复核）

- 复核固定参考提交中的 `GateInfo.cpp`、`SockMsg_GateComm.cpp`、`ProcessUserHuman.cpp`，记录其文件SHA与异步发送链路结论，详见 `research/large-file-analysis.md` 对应章节。
- 新增结论：活动xSend路径每轮主循环都可能再次提交；没有发送在途门闩；WSASend返回值被忽略；pending时存在复用同一Buffer/OVERLAPPED的条件性风险；立即失败时消息已出队释放而无恢复路径。
- Gate断开时未见等待其它已提交I/O完成后再释放GateInfo的流程，保留为条件性生命周期风险，未动态复现。
- 本轮常规完整阅读/理解计数不变：425/495完整阅读、372/495理解完成、53待理解、70未完整阅读。
- Android独立复刻可执行度仍为0%：没有新增Android代码、APK、模拟器或真机验收证据。


## 本轮补充（2026-12-10：Actor移动与主角输入状态机）

- 继续读取固定源码提交中的`Actor.cpp`（SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`）行段1–2520、3600–5600，以及完整`Actor.h`（SHA `2ba7996fa943e437e0fa07c488bc75744132ba48`）。Actor.cpp总长6163行，中间2521–3599尚未读，不能标记全文件完成。
- 已串联OnWalk→SetMotionFrame→SetMoving→UpdateMove→SetMoved→Map.ScrollMap/SetMovedTileBuffer的逻辑；确认格坐标和格内像素偏移分离，服务器动作包与客户端插值/地图滚动协同。
- 新发现Run/HorseRun完成分支疑似参数笔误：SetMovedTileBuffer第二参数传m_shShiftTileX而非m_shShiftTileY；待核MapHandler消费逻辑和八方向动态测试。
- 主角MotionLock超时只清MotionLock，SetOldPosition回滚调用被注释；移动完成分支才清InputLock并提交移动缓冲。需继续验证超时/丢包/断线状态，不提前判定永久卡锁。
- 70条常规未读审计记录经类型复核均为IDE元数据/缓存、日志、版本辅助文件、图标/位图、EXE/OBJ二进制，本轮未发现遗漏源码；因此常规统计不变。
- 常规阅读：425/495（85.86%）；理解：372/495（75.15%）；待理解53；未完整阅读70。Android独立复刻可执行度0%，本轮没有Android实现/APK/设备验收证据。
- 本轮Actor分段阅读及详细分析见`research/large-file-analysis.md`对应章节。


## 本轮补充（2026-12-10：Actor 主角移动输入/锁状态复核）

- 复核 `Actor.cpp` 主角移动输入、动作状态、动画推进、包队列消费与地图缓存同步，新增结论详见 `research/large-file-analysis.md` 对应章节。
- 重点风险：移动动作锁超时仅释放`m_bMotionLock`，不同时释放`m_bInputLock`；跑步结束缓存偏移调用重复X坐标，需运行时验证是否引发全量地图缓存重载。
- 摇杆移植应保留离散移动请求、服务器确认/失败回滚、地图通行检测、队列背压和持续按压节奏；不可在触摸事件中直接每帧发包。
- 常规统计未变：425/495完整阅读、372/495理解完成、53待理解、70未完整阅读；Android独立复刻可执行度0%。


## 本轮补充（2026-12-10：MapHandler地图缓存与装载链路核验）

- 新读并分析 `MapHandler.cpp`（SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，1–1400行）和完整`MapHandler.h`（SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`）。
- 证实Actor.cpp跑步结束分支传给SetMovedTileBuffer的第二参数重复X；MapHandler声明和实现均明确第二参数为Y，缓存平移会按两个轴分别计算。
- 新发现LoadMapHandler先InitMapHandler、LoadMapData、LoadMapImage；而LoadMapData内部先调用LoadNewMapBuffer。InitMapHandler将m_pxTileImg置空，LoadNewMapBuffer在有效tile项上解引用该数组，形成高优先级空指针候选。真实调用和MAP复现尚待确认。
- 新发现GetNextTileCanMove未在本函数边界检查目标坐标，GetTileAttribute也未检查X/Y范围；地图边缘移动存在条件性数组越界风险，需核对所有调用者是否先做边界判断。
- 视口像素滚动与逻辑Tile起点/缓存平移是分离状态；Android需保留该分层，并在地图加载时先绑定素材组再构建图像缓存。
- 常规审计统计按当前审计文件实测：425/495完整阅读，372/495理解完成，53已读待理解，70未完整阅读；唯一记录路径495。本轮新增MapHandler专项理解，不改变文件审计计数。
- Android独立复刻可执行度仍0%，没有新增Android实现、APK或设备验收证据。


## 本轮补充（2026-12-10：MapHandler 初始化顺序二次核验）

- 补读MapHandler.cpp第1–100行，确认InitMapHandler把视口起点归零并清空全部m_pxTileImg指针。
- LoadMapHandler顺序为InitMapHandler→LoadMapData→LoadMapImage→LoadNewMapBuffer→SetStartViewTile；LoadMapData内部在LoadMapImage之前再次调用LoadNewMapBuffer。
- 首次缓冲调用在tile图像组尚未绑定时运行；若(0,0)可见区域含有效Tile索引，会在m_pxTileImg[nFileIdx]->NewSetIndex处解引用NULL。第二次缓冲仍在SetStartViewTile(nX,nY)之前，因此按0,0构建后才设置出生视口，存在初始缓冲与出生位置不一致候选。实际触发依赖真实MAP数据和后续首帧调用，尚未动态复现。
- 建议将LoadNewMapBuffer从LoadMapData移出，在资源绑定及SetStartViewTile之后统一构建；仍需追踪其它调用方确认兼容性。
- 当前常规统计经审计文件实测：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一路径495；本轮不增加常规阅读计数。
- Android独立复刻可执行度仍为0%，本轮无Android代码、APK或设备验收证据。


## 本轮补充与前次结论修正（2026-12-10：实际地图加载入口）

- 完整读取并筛查GameProc.cpp全部m_xMap调用，核实CGameProcess::Load先LoadAllImage再LoadMapImage；OnSvrMsgNewMap与SM_CHANGEMAP均先SetStartViewTile再LoadMapData。
- LoadMapData内部LoadNewMapBuffer在实际主路径上运行时，Tile图像组已绑定、视口起点已设置。因此此前把LoadMapHandler内部错误顺序推断为实际游戏必现空指针/出生视口错误，属于过度外推，本轮明确撤回。
- LoadMapHandler自身仍有初始化顺序缺陷，但完整GameProc调用筛查没有找到其调用点，GitHub代码搜索也未命中；未做全仓所有源文件全文扫描，故只能标记为“未证实被调用的封装函数缺陷”。
- 真实主路径已建立闭环：LoadAllImage→LoadMapImage绑定14组Tile图→SetStartViewTile→LoadMapData读MAP并构建m_wSavedMapBuffer→m_bRender允许主循环绘制该缓冲及动态对象层。
- 保留风险：GetTileAttribute/GetNextTileCanMove缺少本地边界检查，条件性越界待审调用方；Run/HorseRun仍重复传X作为Y偏移，静态疑点待动态验证。
- 常规审计统计：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一记录路径495。本轮为已审计文件跨函数链路理解，不重复增加常规阅读数。
- Android独立复刻可执行度仍0%，无新Android实现/APK/设备验收证据。


## 2026-12-10 追加：地图加载失败路径和初始视口复核

- SetStartViewTile只设置SHORT视口起点并清零像素偏移，不触发缓冲重建；真实地图入口先设置出生视口，再调用LoadMapData，而LoadMapData内部构建缓冲，因此顺序正确。
- 初始OnSvrMsgNewMap用_GAPY宏计算X，切图用_GAPX；当前Define.h两宏均为12，现配置下没有坐标偏差，但初始路径宏名可疑，宏将来分离时可能出错。
- 新确认地图加载失败传播缺失：LoadMapData失败返回FALSE，但OnSvrMsgNewMap和LoadMapChanged均忽略；初次入口仍无条件m_bRender=TRUE，切图时失败可能保留旧地图数据并配上新坐标/视口。结论是状态不一致风险，不宣称必然崩溃。
- MAP头、TileInfo、CellInfo ReadFile均不核验BOOL/实际字节数；尺寸和分配也缺少充分验证。Android应采用临时对象验证、成功后原子替换的事务式加载。
- 常规审计：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一记录路径495。本轮无新增常规文件计数。
- Android独立复刻可执行度仍0%，没有新APK或设备验收证据。


## 2026-12-10 追加：地图边界调用链和门索引步长

- GetNextTileCanMove八方向按gap直接访问GetTileAttribute，函数内部无坐标边界保护；Actor鼠标左右键移动、绕障、步行/跑步/骑马跑步(1/2/3格)，以及GameProc目标追击路径直接调用，未见调用前统一边界校验。GetPosMouseToTile也不裁剪地图坐标。边缘移动存在条件性越界风险，尚待真实地图和运行时复现。
- RenderMapTileGrid在GetTileAttribute前检查地图边界；RenderObject调用GetTileLightInfo前也先过滤边界，不能笼统说所有调用者都没有保护。
- 新发现GetDoor/IsDoorOpen使用y+x*mapWidth，而CELLINFO数组常规索引使用y+x*mapHeight。Actor的SetMotionState移动准备阶段会调用门检测；非正方形地图上可能读错门格，width>height时还可能超出数组。未核实用户MAP宽高分布，暂列条件性高可信缺陷候选。
- Android地图索引必须统一为单一CellIndex(x,y)并在索引前检查边界。
- 常规审计统计：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一路径495。本轮无新增常规文件计数。
- Android独立复刻可执行度仍0%，无APK/设备验证。


## 2026-12-10 追加：移动输入锁与断线反馈路径
- CM_WALK/CM_RUN发包后，本地预测动作并同时锁Input/Motion。+GOOD只清MotionLock；+FAIL调用SetOldPosition恢复旧坐标并清两个锁。
- 正常移动动画结束时，在MotionLock已清且InputLock仍置位的条件下，UpdateMove清InputLock并提交地图缓冲；MotionLock超时只清MotionLock，不执行被注释掉的回滚。
- FD_CLOSE只关闭socket，不通知Hero清锁/回滚；SendPacket忽略send返回值。不能断言断线必然永久锁死：只要主循环和动作帧继续推进，本地计时与动画完成仍能释放锁。问题在于断线/发送失败缺少主动网络状态收敛与预测回滚。
- GOOD/FAIL未关联本地请求序号，延迟或乱序反馈可能影响较新的动作；服务端发送顺序待进一步核验。
- SM_CHANGEMAP分支改站立帧和位置但未显式重置两个锁，释放依赖后续动作更新。
- Android复刻需requestId确认、发送失败处理、断线统一回滚/清锁，分离动画锁、网络确认锁和输入锁。
- 常规统计：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一路径495。本轮无新增常规计数；Android可执行度0%。


## 2026-12-10 追加：服务端移动验证和确认包
- 服务端CM_WALK/CM_RUN在CPlayerObject::Operate中分别调用WalkTo/RunTo，成功或失败后发送+GOOD/+FAIL，附加GetTickCount文本；客户端只比较GOOD/FAIL前缀，忽略后缀，因此后缀不是已用的请求序号。
- WalkTo计算相邻格并调用WalkXY。RunTo普通角色逐格检查2格、骑马检查3格CanMove，全部通过才调用RunXY。
- 服务端活动路径按自身当前坐标和方向重新计算目标；原先直接使用客户端坐标调用WalkXY/RunXY的代码被注释。
- SM_WALK/SM_RUN是对其他观察者广播的动作消息，与发给发起者的GOOD/FAIL文本确认属于不同消息用途。二者的网络先后关系仍待追踪。
- Android应把服务器权威动作广播与本地请求确认分离，并加入真正requestId，不能把原版tick后缀误当序号。
- 常规统计：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，唯一路径495。本轮无新增常规计数，Android可执行度仍0%。


## 2026-12-10 追加：移动锁释放条件与服务端占位广播顺序复核
- 客户端 `CGameProcess::OnProcPacketNotEncode`：GOOD只执行`m_bMotionLock=FALSE`；FAIL调用`CMyHero::SetOldPosition()`，恢复旧坐标/方向，并在站立帧切换成功时同时清除MotionLock/InputLock。
- 客户端`CMyHero::UpdateMove`：Walk/HorseWalk及Run/HorseRun在动画结束阶段，只有`!m_bMotionLock && m_bInputLock`时才清InputLock、提交地图移动缓冲并校正坐标。MotionLock超时分支只清MotionLock；因此超时不是InputLock的直接释放点，后续动画结束才是正常释放点。
- 服务端`CCharObject::WalkXY`：先检查门事件，再CanMove；MoveToMovingObject成功后先AddRefMsg(RM_WALK,...)，再更新服务器角色坐标/方向并返回TRUE。RunXY成功后同样先AddRefMsg(RM_RUN,...)，再更新坐标/方向。
- 因此在服务端单线程该函数内部，观察者动作消息入队发生在角色坐标字段更新之前；但这不代表客户端一定先收到动作包还是GOOD文本，两个消息走向和发送队列还需继续追踪。
- 先前“断线可能永久InputLock”的表述需要收窄：目前证据只表明FD_CLOSE没有显式调用Hero解锁/回滚；若本地主循环和动作帧仍继续推进，MotionLock超时后动画结束分支仍可释放InputLock。尚不能据此断言断线必然永久锁死。明确缺陷是缺少网络状态变化时主动取消预测/回滚/清理请求的收敛流程。
- 服务端`+GOOD/+FAIL`反馈后缀的GetTickCount仍未被客户端解析，不是请求序号。GOOD/FAIL仅以前缀匹配，缺少请求关联与乱序保护。
- Actor.cpp跑步完成分支再次核实`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`第二参数疑似误用X代替Y；步行分支使用X/Y两个独立值。仍需动态测试确认视觉影响。
- 常规审计统计不变：425/495完整阅读，372/495理解完成，53待理解，70未完整阅读，495条唯一路径。本轮为已读文件跨模块分析，无新增常规文件计数。Android独立复刻可执行度0%。


## 2026-12-10 追加：观察者动作消息队列与Gate发送遍历
- 服务端`CCharObject::AddRefMsg`扫描当前角色周围约24×24格（中心±12），通过地图对象链表筛出非Ghost的人类角色；对观察者调用其`AddProcess(this, RM_WALK/RM_RUN,...)`，消息并非直接广播给所有Gate。
- `AddProcess`分配`_TPROCESSMSG`，复制参数/可选字符串后Push进该观察者的`m_ProcessQ`；该函数周围Enter/LeaveCriticalSection均注释。队列PushQ内部是否加锁需结合Queue实现，不能把注释锁直接等同于队列无锁。
- 观察者玩家处理消息后，`CCharObject::SendSocket`组装`_TMSGHEADER`和消息体，按UserInfo的GateIndex/ServerIndex/Socket填头，再Push到对应Gate的`m_xSendBuffQ`。这是每个用户到所属Gate的发送队列。
- `ProcessUserHuman`主循环先遍历UserInfo并Operate，再遍历Gate并调用xSend。Gate循环取节点来自`g_xGateList.GetHead()`，但推进节点却调用`g_xUserInfoList.GetNext(pListNode)`，与当前迭代容器不匹配。若两链表的节点体系/节点所有权不同，这是明确的遍历错误候选，可能提前终止或传入错误节点；需核验两个全局列表实际容器类型与GetNext实现后定性。源码上下文中未见特殊适配。
- `CGateInfo::xSend`检查发送队列GetCount后弹出多条缓冲，拼入同一个`OverlappedEx[1].Buffer`，上限约8192字节，清零同一个OVERLAPPED后提交WSASend；未见活动路径的在途发送门闩/返回值处理。此处与此前单OVERLAPPED重入风险相互印证。
- 本轮只读既有文件的跨函数链路，无新增常规完整阅读或理解完成文件数；常规统计仍425/495、372/495、待理解53、未读70，495条唯一路径。Android可执行度0%。


## 2026-12-10 追加：Gate链表推进误判纠正及容器同步核验
- 撤回上一条将g_xUserInfoList.GetNext(pListNode)定性为Gate遍历错误的判断。服务端CWHList<T>::GetNext是inline：只将传入PLISTNODE转换成LINKEDLIST*并读取该节点的next字段，不访问*this的head/tail，因此对同一节点调用UserInfoList或GateList的GetNext结果相同。Gate循环当前代码虽然写法不一致，但不能据此认定遍历跳错。
- Global.h/Global.cpp确认g_xGateList为CWHList<CGateInfo*>，g_xUserInfoList为CWHList<CUserInfo*>，二者各自保存LINKEDLIST节点；GetData调用也来自GateList，因此读取Gate节点数据正确。
- CWHList实际定义在LegendOfMir2_Server/Def/List.h；所有Enter/LeaveCriticalSection及Initialize/DeleteCriticalSection均被注释，节点插入、删除、遍历、GetCount均无内部同步。列表被多个线程读写时存在节点释放/链表指针竞争风险；需要追踪实际写入线程和并发摘链时序，不能仅凭结构声明判定已发生。
- Gate发送队列CWHQueue继承CList<BYTE>并以CIntLock包裹PushQ/PopQ；底层Enqueue/Dequeue因此受同一临界区保护。但GetCount/IsEmpty来自CList且不加锁，是并发快照；xSend最终仍以PopQ结果循环，计数只用于初始判断。
- CWHList和CWHQueue是不同容器：前者无锁双链表，后者Push/Pop有锁队列。不可把Queue的锁语义套用到Gate/UserInfo列表。
- 常规阅读统计不变425/495完整阅读、372/495理解完成、53待理解、70未读，审计495条路径唯一。Android复刻可执行度仍0%。


## 2026-12-10 追加：Gate/UserInfo跨线程列表生命周期及发送重入路径
- Gate创建：SockMsg_GateComm.cpp AcceptThread创建CGateInfo，成功后AddNewNode(g_xGateList)，随后绑定IOCP并启动Recv。
- Gate删除：同文件ServerWorkerThread收到dwBytesTransferred==0时，先遍历g_xUserInfoList清理属于该Gate的用户并RemoveNode，再closesocket，随后g_xGateList.RemoveNodeByData(pGateInfo)，立即delete pGateInfo。
- Gate使用：ProcessUserHuman线程循环遍历g_xGateList并调用pGateInfo->xSend()。CWHList内部无锁，Gate删除与遍历无共同锁/引用计数；因此遍历线程可能持有即将释放的节点或Gate指针，构成明确的跨线程UAF候选。AcceptThread添加Gate也与ProcessUserHuman遍历并发，存在链表链接读写竞争。动态复现未做。
- UserInfo创建/加入：ProcessLogin.cpp LoadPlayer成功后AddNewNode(g_xUserInfoList)。
- UserInfo删除：ServerWorkerThread Gate断线路径遍历并RemoveNode(g_xUserInfoList)；ProcessLogin线程在CloseUserHuman后从g_xLoginOutUserInfo删除，但正常登出路径的g_xUserInfoList摘链位置需继续完整追踪。ProcessUserHuman持续遍历g_xUserInfoList并调用Operate。因CWHList无锁，Gate断线摘链与ProcessUserHuman遍历并发存在节点/next指针竞争；UserInfo对象本身来自静态数组，不是delete对象，但链表节点释放仍可能竞态。
- Gate发送：ProcessUserHuman每轮都调用xSend。xSend每次从有锁CWHQueue取出队列数据，复制进同一个OverlappedEx[1].Buffer，清零同一个OVERLAPPED并直接WSASend；该路径不检查m_fDoSending，也不等待上次OVERLAPPED_SEND完成。ServerWorkerThread处理OVERLAPPED_SEND完成分支中，原本清m_fDoSending并续发的代码被注释。若WSASend异步挂起且下一轮xSend再次进入，就可能覆盖在途Buffer/重用OVERLAPPED。该风险由活跃调用路径支持，仍需运行时确认具体触发。
- Gate列表Add/Remove/遍历没有互斥；Queue的Push/Pop有锁并不保护Gate列表或WSASend在途缓冲。
- 常规统计未变化：425/495完整阅读，372/495理解完成，53待理解，70未读，495唯一路径。Android复刻可执行度0%。


## 本轮补充（2026-12-10：正常登出与在线用户链表生命周期）

- 固定源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，完整文件1,150行；本轮重新核验Operate和CloseUserHuman的尾段（870–1030）。
- `CUserInfo::CloseUserHuman()`自身先Lock，保存角色坐标/方向/地图/等级/经验并SaveHumanToDB，清理可见对象、从地图移除玩家、释放物品/魔法记录，调用CloseAccount，最后设置`m_bEmpty=true`并Unlock。该函数没有清理`g_xUserInfoList`的代码，也没有把`m_pxPlayerObject`置NULL。
- `ProcessLogin.cpp`正常登出分支（USERMODE_LOGOFF）调用CloseUserHuman后，只从`g_xLoginOutUserInfo`移除当前节点；该分支本身没有从`g_xUserInfoList`摘除用户节点。
- `ProcessLogin::LoadPlayer`成功路径会把同一个`CUserInfo*`加入`g_xUserInfoList`。因此如果没有其他尚未定位的全局清理点，正常登出后旧在线链表节点可能残留；静态UserInfo槽因`m_bEmpty=true`可被复用，新登录再次AddNewNode时可能把同一对象指针重复挂入在线列表。此处先记为高优先级“残留节点/重复入链候选”，尚未完成全仓所有Add/Remove调用点排查，不能定为最终已证实缺陷。
- 异常Gate断线路径则在`SockMsg_GateComm.cpp`中直接从`g_xUserInfoList`摘除节点，但没有调用CloseUserHuman；正常登出和异常断线因此不仅清理入口不同，在线链表摘除顺序也不同。
- `ProcessUserHuman.cpp`游戏循环遍历`g_xUserInfoList`并调用Operate，没有对CUserInfo加锁；CloseUserHuman内部Lock只能保护进入该函数后的字段/资源操作，不能保护外层链表节点。CWHList自身临界区代码此前已核验为注释状态。
- 后续必须完成：全仓检索`g_xUserInfoList.AddNewNode/RemoveNode/RemoveNodeByData`；确认是否有其他正常登出摘链点；检查静态数组槽复用时旧节点是否被清除；核验m_pxPlayerObject在CloseUserHuman后如何失效/复用。
- 本轮不增加常规完整阅读/理解计数：UserInfo.cpp此前已有审计记录，本轮是生命周期交叉核验，不重复计数。


## 本轮补充（2026-12-10：正常登出锁泄漏与用户节点残留）

- 固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`，完整298行；重点复核225–290和LoadPlayer 55–190。
- `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，完整1,150行；构造函数/IsEmpty 1–45，CloseUserHuman 910–1025。
- `GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`：CUserInfo继承CIntLock。
- `syncobj.h/.cpp` SHA分别为`e251277431d16eb46cd2b564358b3f28acaae03a`、`d791a9f56470788003789c3561a78299b091ade2`：CIntLock typedef为CCriticalSection，Lock/Unlock分别EnterCriticalSection/LeaveCriticalSection，CRITICAL_SECTION支持同线程递归进入。
- **明确锁泄漏**：ProcessLogin处理USERMODE_LOGOFF时，外层先pUserInfo->Lock()；调用CloseUserHuman()（其内部再次Lock，结束前Unlock）；随后RemoveNode(g_xLoginOutUserInfo)并continue，跳过switch之后的外层pUserInfo->Unlock()。递归临界区内层Unlock只减一层，外层锁仍保持。该分支会把CUserInfo的临界区留在锁定状态。
- **直接后果**：CloseUserHuman最后设置m_bEmpty=true；CStaticArray::GetFreeKey通过IsEmpty读取m_bEmpty，没有对槽位加锁。下一次OpenNewUser可能再次选中该槽，但GateInfo.cpp在初始化槽字段前调用pUserInfo->Lock()，因此在这把遗留锁上阻塞。属于确定的正常登出后槽位再分配卡死路径（实际线程挂起仍建议运行复现）。
- **在线链表节点残留**：正常登出分支只从g_xLoginOutUserInfo摘节点，没有从g_xUserInfoList摘除；CloseUserHuman自身也不摘g_xUserInfoList。ProcessUserHuman只有服务停止清理分支会从在线列表摘链，SockMsg_GateComm异常断线分支会摘链。当前已核验的GameSvr源文件中，正常登出没有在线链表摘除动作。
- `Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`：AddNewNode无重复数据检查，直接追加节点；RemoveNode只释放链表节点内存，不释放数据对象。因此正常登出残留节点会继续持有同一个静态CUserInfo*。不过由于上述锁泄漏，普通重登路径会先卡在OpenNewUser的Lock处；不能把“同一槽重复入链”说成当前必然发生的后续，需区分为锁泄漏修复/旁路释放后的次生风险。
- `Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`：g_xUserInfoArr和g_xPlayerObjectArr均为10000槽静态数组。
- 修正上一轮表述：旧节点残留已由正常登出控制流证实；“同一槽下一次成功重登后重复挂链”受锁泄漏阻断，不应写成无条件结果。应优先修复外层Unlock/统一锁所有权，并在正常登出路径显式从在线列表摘除。
- 本轮仍不增加常规完整阅读/理解计数；是既有文件的跨文件调用链与锁语义专项核验。


## 本轮补充（2026-12-10：正常登出与角色运行循环的并发窗口）

- 固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：GM_CLOSE分支直接写入`m_btCurrentMode=USERMODE_LOGOFF`并将CUserInfo加入`g_xLoginOutUserInfo`，该分支没有先对CUserInfo执行Lock。
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：常规线程独立遍历`g_xUserInfoList`，读取`m_btCurrentMode`并在PLAYGAME时调用`Operate()`；停止分支则遍历同一列表调用`CloseUserHuman()`并摘除节点。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：`CUserInfo::Operate()`直接调用`m_pxPlayerObject->Operate()`，没有取得CUserInfo锁；`CloseUserHuman()`内部Lock后保存角色数据、清可见对象、从地图移除PlayerObject并清理物品/魔法记录。
- `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：另一线程消费登出队列并调用CloseUserHuman；正常登出分支在外层Lock后调用CloseUserHuman，随后RemoveNode并continue，仍跳过外层Unlock。
- 由此确认：若ProcessUserHuman线程已通过PLAYGAME判断并进入Operate，ProcessLogin线程可以并行开始CloseUserHuman清理同一个PlayerObject；GM_CLOSE的模式写入也没有与读取形成受锁保护的同步。代码允许该并发窗口，但尚未动态复现具体崩溃/存档损坏，不将其表述为必然故障。
- 与已确认的递归临界区锁泄漏叠加后，登出路径同时存在“外层锁未释放”和“Operate不遵循该锁”的两个独立问题。Android复刻应由单一会话执行器串行化输入/Operate/登出清理，状态转换与对象摘除应在同一所有权边界内完成。
- 本轮没有新增常规完整阅读或理解文件数；是对既有文件的跨线程调用链核验。


## 本轮补充（2026-12-10：Gate IOCP在途操作与对象释放顺序）

- 固定源提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `LegendOfMir2_Server/GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：AcceptThread为每个Gate创建CGateInfo、关联socket到IOCP、加入Gate列表并投递一次Recv。ServerWorkerThread对GetQueuedCompletionStatus返回值未做检查；收到`dwBytesTransferred==0`时清理该Gate的用户、关闭socket、从Gate列表摘除并立即delete CGateInfo。
- `LegendOfMir2_Server/GameSvr/GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`：CGateInfo持有`OverlappedEx[2]`，分别用于接收和发送；完成键直接传CGateInfo指针。
- `LegendOfMir2_Server/GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：Recv使用OverlappedEx[0]投递WSARecv；xSend使用OverlappedEx[1]投递WSASend。二者可同时处于在途状态。断开处理未等待另一方向完成、未见CancelIoEx/完成计数/引用计数/延迟回收，再delete Gate。
- **生命周期风险**：若接收完成先以零字节报告关闭，而发送仍在途，接收worker可先释放CGateInfo；后续发送完成包仍可能携带原完成键及OverlappedEx[1]地址。源码证明释放前缺少双向I/O收敛；实际完成包时序和UAF尚未动态复现。
- ServerWorkerThread忽略GetQueuedCompletionStatus的BOOL结果，直接使用输出的字节数、完成键和OVERLAPPED指针；失败完成也可能以零字节进入断开清理分支。需将`lpOverlapped==NULL`、错误码和完成操作类型分别处理，不能把所有零字节都等价为同一种正常断开。
- `LegendOfMir2_Server/Def/ServerSockHandler.cpp` SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`：IOCP worker数量为处理器核心数乘nThread；GameSvr初始化传入1。线程句柄创建后立即CloseHandle，但线程继续运行；未保存句柄以便停止时join。
- `LegendOfMir2_Server/Def/ServerSockHandler.h` SHA `859ef3f2702f1ac83ffa283b46fa368f0057d529`：DATA_BUFSIZE=8192；结合GameSvr.h中OverlappedEx Buffer[DATA_BUFSIZE*2]，xSend按8192阈值聚合时单次循环复制的最大一包不超过8192，当前分析不据此宣称缓冲区必然越界。
- Gate发送另有独立缺陷：ProcessUserHuman调用的xSend不检查m_fDoSending；它每轮都可能重置同一OverlappedEx[1]并再次WSASend。完成分支原本清m_fDoSending并续发的代码被注释。故发送在途期间可重写同一Buffer/OVERLAPPED；需压力测试确认损坏表现。
- Android复刻：Gate会话进入Closing后停止新投递，取消或关闭socket，等待接收/发送所有在途操作完成，再释放Gate对象；每个方向独立操作令牌/缓冲，发送队列只允许一个在途写入，完成回调驱动下一包。
- 本轮未新增常规完整阅读或理解文件数；属于既有文件跨文件IOCP生命周期专项。


## 本轮补充（2026-12-10：IOCP停止路径与活动xSend复核）

固定参考源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

- `LegendOfMir2_Server/GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：本轮区分了两个发送函数。主循环调用的`xSend()`没有读取或设置`m_fDoSending`，每次有队列数据就重置`OverlappedEx[1].Overlapped`并复用同一Buffer提交WSASend；另一个`Send()`虽有`m_fDoSending`检查并在提交后置TRUE，但当前发送链路并不调用它（`SendGateCheck`和`CloseOpenedUser`均只入队，ObjectEngine中的直接Send调用注释）。因此活动路径的核心问题是缺少单飞行门闩，不是“Send标志卡住导致队列停止”。
- `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：`xSend()`忽略WSASend返回值。发送数据已从队列Pop并delete后，即使WSASend立即失败，也没有恢复该批数据的路径；如果异步挂起，下一轮xSend仍可能复用在途Buffer/OVERLAPPED。该风险有静态调用链证据，未做网络压力复现。
- `ServerSockHandler.cpp` SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`：IOCP worker阻塞于`GetQueuedCompletionStatus(..., INFINITE)`。线程启动后句柄立即CloseHandle，没有保留句柄供join；没有发现`PostQueuedCompletionStatus`退出包调用。
- `MainWndProc.cpp` SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`：菜单停止服务只置`g_fTerminated=TRUE`并释放服务数据，不关闭监听socket；worker只在GetQueuedCompletionStatus返回后检查终止标志，所以无新的完成包时仍可能无限阻塞。窗口关闭路径随后调用`ClearSocket(g_ssock)`，这能关闭监听socket并促使AcceptThread的阻塞accept返回，但没有证据表明它会唤醒所有已阻塞的IOCP worker；没有显式关闭IOCP句柄、投递退出包或join worker。
- `ServerWorkerThread`没有检查`GetQueuedCompletionStatus`的BOOL返回值。失败且`lpOverlapped==NULL`时，当前代码仍先检查`dwBytesTransferred==0`并进入连接关闭分支，随后可能解引用空的完成键指针；这是由错误处理缺失形成的失败路径风险，具体触发依赖API返回状态。
- 断线回收仍然在零字节分支立即delete GateInfo，没有等待Recv/Send两个方向的完成包全部归零。结合上轮证据，Gate对象提前释放风险保持为条件性UAF候选，尚未动态复现。
- 本轮不增加常规完整阅读/理解计数；当前审计仍为495条唯一记录、425项完整阅读、372项理解完成、53项已读待理解、70项未完整阅读。Android独立复刻可执行度仍为0%：没有新增Android实现、APK、模拟器或真机验收证据。
- 详细证据与边界见`research/large-file-analysis.md`的“IOCP停止路径、完成失败分支与Gate发送函数分流”。


## 本轮补充（2026-12-10：异常断线槽位提前开放与登出锁泄漏的停机影响）

固定参考源码提交：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

- SockMsg_GateComm.cpp SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b：Gate断线零字节分支遍历在线用户，匹配Gate后先Lock，设置m_bEmpty=true，随即Unlock；之后才读取m_pxPlayerObject并调用地图RemoveObject，最后从g_xUserInfoList摘链。CStaticArray::GetFreeKey以IsEmpty判断槽位，故Unlock后到摘链/地图移除之间，该槽位已可能被新OpenNewUser选中。新连接会先Lock并重写m_pxPlayerObject、Gate、Socket、账号等字段；旧断线线程随后读取这些字段，存在条件性跨会话混淆/清理错误窗口。具体交错尚未动态复现。
- 同一异常断线路径未调用CloseUserHuman()、SaveHumanToDB()或CloseAccount()，也未释放用户物品/通用物品/魔法记录链表。其影响是正常持久化和资源清理步骤被跳过；不能仅据此断言每次断线都会造成数据库损坏。静态PlayerObject槽的回收问题另见已有专项。
- UserInfo.cpp SHA 47a1558ae6454acf102d57ade63b22b457fce7d6：CloseUserHuman()末尾只设置m_bEmpty=true并Unlock，没有把m_pxPlayerObject置NULL；保存、移除地图对象、清理物品和魔法记录、CloseAccount都在该函数内完成。异常断线绕过了这套清理。
- 正常登出路径的停机影响进一步闭环：ProcessLogin.cpp（SHA 48460959b4948773e3a59564ca1fc00519392bcf）在USERMODE_LOGOFF分支外层Lock后调用内部也会Lock/Unlock的CloseUserHuman，随后RemoveNode并continue，跳过外层Unlock；ProcessUserHuman停止分支仍会遍历在线列表并再次调用CloseUserHuman。若该用户仍在列表且外层递归锁层次遗留，另一个线程的停机清理会等待同一临界区；ProcessLogin随后在循环顶部因g_fTerminated退出，也没有补偿Unlock。静态控制流支持停机阻塞候选，尚未在Windows运行时复现。
- ProcessUserHuman.cpp SHA 9fc896a8d16b56caf85c913c4971c69667b1e46a：正常运行时仅对PLAYGAME调用Operate，不取得CUserInfo锁；停止时遍历在线列表并对每个用户调用CloseUserHuman，然后RemoveNode。故其停机清理与ProcessLogin正常登出可能竞争或因遗留锁阻塞。
- 本轮未增加常规审计阅读/理解计数：495条唯一路径、425完整阅读、372理解完成、53待理解、70未完整阅读。Android独立复刻可执行度仍0%，没有Android实现/APK/设备验收证据。


## 本轮补充（2026-12-10：UserInfo/PlayerObject回收与客户端输入锁全量赋值核验）

- 固定源码提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，全文件1150行；`CloseUserHuman()`位于910行起。函数在保存角色坐标/方向/地图/等级/经验并调用`SaveHumanToDB`后，清理可见对象列表、从地图移除PlayerObject、标记PlayerObject死亡、释放用户物品/泛物品/魔法记录并CloseAccount，最后仅设置`m_bEmpty=true`并Unlock。没有看到将`m_pxPlayerObject=NULL`、将PlayerObject数组槽标记为空或删除/归还PlayerObject的操作；这与此前`LoadPlayer`将PlayerObject槽标记非空、关闭路径未恢复的证据相互印证，形成PlayerObject槽位耗尽候选。需继续核对PlayerObject数组所有赋值与析构/复用入口，避免仅以单个函数作全仓结论。
- `CloseUserHuman()`保存数据发生在清理之前，但函数没有把`m_pxPlayerObject`置空。函数返回后UserInfo槽可被重用，而其PlayerObject指针仍保留旧对象地址；若后续复用流程未覆盖/重置该指针，可能造成跨会话残留引用。当前`OpenNewUser()`确实在新连接分配槽位后先设置`m_pxPlayerObject=NULL`，因此对同一个UserInfo槽的正常新分配会清掉该字段；但异常断线分支在置空闲后先访问PlayerObject再摘链，仍存在旧清理与新分配并发窗口。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，全文件6163行。对完整文件逐行搜索`m_bInputLock`和`m_bMotionLock`赋值，得到以下状态机：初始化置FALSE；步行/跑步/攻击/施法/转向/冲刺/击退/受击等动作置TRUE；死亡分支持续将InputLock置TRUE；动作帧结束分支按动作类型清除锁；移动超时只清MotionLock，`SetOldPosition()`回滚调用被注释；步行/跑步在移动结束且MotionLock已解除后清InputLock并提交地图移动偏移；推/冲动作在动作结束时清InputLock并提交地图偏移。
- 重要细节：移动输入锁并非只由网络GOOD/FAIL确认清除。它同时依赖动作帧完成、MotionLock状态和不同动作分支；超时仅清MotionLock，后续帧完成路径才可能清InputLock。死亡状态刻意保持输入锁；`DestroyActor()/InitActor()`会重置状态，但是否在每条断线/切图路径及时执行，需要继续从GameProc销毁与场景切换调用点核验。未发现本轮足以证明“断线必然永久锁死”的证据。
- Actor.h SHA `2ba7996fa943e437e0fa07c488bc75744132ba48`：`CMyHero`明确持有`m_bInputLock`与`m_bMotionLock`，声明SetMotionState、SetOldPosition、UpdateMotionState和UpdateMove；锁属于本地角色状态机，不是服务端UserInfo锁。
- 常规审计统计未变化：495条记录/495唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读。Actor.cpp此前已记录完整阅读，本轮全文件检索和局部复核属于专项分析，不重复计数。Android独立复刻可执行度仍为0%，无新增实现/APK/设备验收证据。


## 常规线新增理解完成（2026-12-10）：ExchangeWnd窗口职责闭环

本轮不再重复既有大型服务端文件，而是从审计表中选取已读待理解文件，完成`ExchangeWnd.cpp/.h`两文件及其Interface调用链核验。

- `ExchangeWnd.cpp` SHA `e50702e377a1520f3052d3e714fce3b2cf2bbb6b`，74行完整；`ExchangeWnd.h` SHA `3c33cbf30c71f4a3bb0f6a401b6eda0b47ff54eb`，29行完整。
- `Interface.cpp` SHA `a176e4f964187bb27afb3b0aa2764fe7ef14643d`，全文件读取；确认Init/Destroy管理窗口生命周期，CreateInterface创建交换窗和按钮，RenderInterface通过ShowWndList绘制，鼠标输入由Interface根据窗口ID路由到ExchangeWnd。
- ExchangeWnd的按钮只处理按下/抬起状态并返回命中；此类没有交易数据模型、物品列表、交易协议字段，也不发送交易网络消息。其职责明确为UI外壳，不能误认成完整交易实现。真实交易业务需另追物品拖放/服务器消息处理模块。
- Create时按钮初始坐标为窗口起点+(255,291)，鼠标移动时重定位为窗口左上角+(567,413)。这是需要在原版窗口资源和拖动场景中进一步实测的坐标差异，当前不据此认定必然错位。
- 已将两项审计记录从`understood:false`更新为`understood:true`，不新增read数量（此前已完整阅读）。
- 常规统计预计：完整阅读425/495不变；理解完成374/495；待理解51；未完整70。大文件专项与此独立继续。
