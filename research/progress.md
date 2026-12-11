# MIR2 源码研究自动化状态

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T00:13:00+00:00
- 文件清点率：100%（495/495）
- 完整阅读率：85.86%（425/495）
- 理解率：83.03%（411/495）
- 独立复刻可执行度：0%（尚无 Android 运行验收证据）
- 下一批队列：10 个文件

本工作流只清点文件、校验 Blob SHA、维护审计记录和生成队列；不会自动标记阅读/理解，也不执行无人值守 AI 分析。

## 2026-12-11 00:13 UTC 本轮推进

- 常规逐文件线：`WeatherEffect.cpp` 与 `WeatherEffect.h` 完成理解闭环；新增理解2项。与 `GameProc.cpp` 核验后确认CMist在主流程被初始化、创建并按m_bShowMist绘制；CAirWave在GameProc.cpp中没有调用点，属于当前主流程未接入的实现；雨雪类整段注释。识别RenderAirWave边界读取越界、查表索引和源采样坐标未限幅等风险。
- 大文件专项线：重新分段核验 `ObjectEngine.cpp` 2801–3344 行，深化范围魔法/治疗/防御/隐身/亡灵技能及SendSocket发送封包。确认MagDefenceUp设置状态、重算玩家能力并排队RM_ABILITY，却固定返回FALSE；MagMakeDefenceArea返回受影响人数但声明BOOL；SendSocket在超长包早退时未释放已分配的_T SENDBUFF（原源码类型名为`_TSENDBUFF`），且未检查PushQ结果，需沿Gate队列所有权继续核验。
- 大文件行覆盖：ObjectEngine.cpp原已完整覆盖3344/3344，本轮无新增覆盖行；属于既有区间深化。
- 当前统计：记录495；完整阅读425；理解完成411；已读待理解14；未完整阅读70。
- Android独立复刻可执行度仍为0%，本轮没有APK、模拟器截图或移动验收证据。


## 新增第三阶段任务：服务端全量源码研究（2026-12-11 UTC）

- **启动条件**：客户端所有可读源码文件完成逐文件阅读与理解，并完成审计记录核验后，正式启动服务端全量研究。
- **独立统计**：服务端单独建立文件清单、阅读率、理解率、已读待理解数、未读数和超大文件行覆盖率；不得与客户端495条记录混算。
- **研究方法**：逐文件记录固定仓库版本、路径、SHA、文件类型和行数；普通文件完整阅读，大文件按连续行区间分段阅读；阅读与理解分别判定。
- **理解标准**：梳理类/函数职责、调用关系、数据结构、状态迁移、资源所有权、线程同步、异常路径和业务闭环；关键结论必须有源码证据。
- **核心专题**：登录与角色生命周期、角色数据持久化、地图与移动、战斗与技能、物品与装备、怪物与NPC、数据库、网络协议、并发与对象回收。
- **客户端—服务端联查**：对消息编号、结构布局、编码/解码、字段语义、请求响应、失败路径逐项双向核验。
- **仓库边界**：服务端原仓库只读；所有研究记录及未来复刻代码仍只允许写入独立的 `mir2-debug` 工作仓库。
- **当前状态**：计划已登记，尚未启动服务端全量统计；客户端研究尚未完成。不得把计划登记当作服务端已阅读进度。


## 2026-12-11 00:25 UTC 本轮进度

- 常规逐文件线：本轮核对14个已读待理解条目对应源码和头文件。完成10项理解闭环：ChgPwd.cpp/.h、BMWnd.cpp/.h、LoginProcess Common define.h/typedef.h、LoginAvi.cpp/.h、服务端EnDecode.cpp、Protocol.h。重点确认登录窗口类职责、AVI状态切换、登录UI结构与协议结构边界，以及6bit编码/解码的容量风险。
- 常规统计：495条记录；完整阅读425；理解完成421；已读待理解4；未完整阅读70。理解完成率84.85%。
- 仍待理解：CharacterProcess.cpp、WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp。服务端两份超大文件仍属于已读待理解，继续作为常规线和大文件专项的共同研究对象，但两条统计不合并。
- 大文件专项：本轮重新读取并核对ObjectEngine.cpp（3344行）与ObjectPlayer.cpp（3211行）整文件SHA及内容；既有行覆盖范围不变，本轮新增行覆盖0。下一轮继续优先闭环这两份服务端大文件的待理解事项，再推进客户端剩余两项。
- Android复刻可执行度维持0%，本轮没有APK、模拟器截图或连续移动验收证据。


## 2026-12-11 00:40 UTC 本轮进度

- 常规线：重新读取`CharacterProcess.cpp`完整886行，确认有效代码、注释旧实现、角色列表文本解析、创建/删除/选角状态机，并与DBSvr角色查询和GameGate转发路径对照。已将其理解闭环：客户端期望斜线文本角色列表，服务端发送`_TQUERYCHR`二进制结构数组，GameGate不转换负载，确认固定源码快照存在协议不兼容。理解完成数增加1。
- 最新统计：总记录495；完整阅读425；理解完成422；已读待理解3；未完整阅读70。理解率85.25%。
- 剩余待理解：LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp、LegendOfMir2_Server/GameSvr/ObjectEngine.cpp、LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp。
- 大文件专项：本轮重读ObjectEngine.cpp（3344行）、ObjectPlayer.cpp（3211行）、WHDXGraphic.cpp（6295行）分段内容并核对SHA；既有完整覆盖不变，本轮新增行覆盖0。继续逐功能组闭环，不因重读提高覆盖率。
- Android复刻可执行度维持0%，没有新APK或截图/移动验收证据。


## 2026-12-11 01:05 UTC 本轮研究

- 常规统计：495条文件记录；完整阅读425；理解完成422；已读待理解3；未完整阅读70。本轮没有将WHDXGraphic.cpp提前标为理解完成，常规统计不变。
- WHDXGraphic.cpp再次核对设备创建/重置、DirectDraw surface生命周期、3D设备枚举回调和颜色混合裁剪分支。确认CreateDXG/ResetDXG多处把HRESULT与BOOL混用，主surface创建失败和设备重建失败的判断逻辑无效；设备枚举回调对固定10项数组缺容量保护；模式枚举扩容分配未检查；Present遇SurfaceLost后Restore结果未检查；部分颜色混合函数右边界裁剪路径通道移位与其他分支不一致。
- 大文件新增行覆盖仍为0：文件早已全量覆盖1–6295，本轮属于定向复核和理解深化，不重复计数。
- Android复刻可执行度仍为0%，无新APK/截图/移动测试证据。


## 2026-12-11 01:35 UTC 本轮研究

- 常规统计：495条记录；完整阅读425；理解完成422；已读待理解3；未完整阅读70。本轮仍不提前完成三个待理解文件。
- 追踪`_TPROCESSMSG`的`pCharObject`裸指针、`pszData`堆缓冲及普通/延迟队列消费者。确认`AddProcess`先分配消息结构再判断Ghost，Ghost路径未入队且未释放，形成可达泄漏路径；延迟队列当前生产调用均传NULL字符串，不能据此声称已有延迟字符串泄漏。
- 对照`ProcessLogin::LoadPlayer`与`CUserInfo::CloseUserHuman`确认：PlayerObject槽被设为`m_bEmpty=false`，正常登出流程只把UserInfo设空，没有恢复PlayerObject槽的`m_bEmpty`。若无外部回收点，玩家槽位存在累计耗尽风险。CloseUserHuman另有未判空的`m_pMap->RemoveObject`调用。
- 本轮新增行覆盖0；均为既有已读文件的跨文件生命周期核验。Android复刻可执行度保持0%。


## 2026-12-11 02:05 UTC 本轮研究

- 审计统计保持：{"total":495,"read":425,"understood":422,"pending":3,"unread":70}；没有新增文件阅读覆盖，也没有将待理解项提前标记完成。
- `ObjectPlayer::IsProperTarget`完整函数复核：HAM_ALL/HAM_PEACE有实现，HAM_GROUP/HAM_GUILD/HAM_PKATTACK主体均被注释，返回值默认FALSE；`_SKILL_KILLUNDEAD`调用该函数，故这三种攻击模式下该技能目标检查必失败。
- 交叉核验正常登出和Gate异常断线：前者只恢复UserInfo空槽；后者只标空UserInfo、地图移除并摘在线列表，不调用CloseUserHuman，也未置PlayerObject死亡/空闲。已扫描的GameSvr源文件中未找到PlayerObject槽释放点，槽位耗尽结论提升为高置信，但仍待排除GameSvr目录外全局引用。
- WHDX ToMem两个函数输出紧密(width*height) WORD阵列，无stride/容量参数，调用方必须提供足量缓冲并传入有效RLE帧；混合交叠路径按面积分配临时数组，但未检查new、Lock HRESULT、ToMem返回值或Unlock结果；最终回写按lPitch寻址。大文件行覆盖不变。
- Android复刻可执行度仍0%。


## 2026-12-11 02:35 UTC 本轮研究

- 重新读取审计：{"total":495,"read":425,"understood":422,"pending":3,"unread":70}，常规覆盖统计不变；本轮没有新文件/新行覆盖。
- 找到并读取真实队列头文件`Def/_OrzEx/queue.h`、`Def/Queue.h`和`Def/_OrzEx/list.h`，纠正此前“析构未知”的判断：CWHQueue析构调用ClearAll默认删除队列数据指针，但不会释放_TPROCESSMSG内嵌pszData；队列剩余消息的静态删除类型为BYTE*而实际new类型为_TPROCESSMSG*，存在delete类型不匹配候选。
- Operate消费路径区分：普通队列释放pszData及消息结构；延迟队列到期只释放消息结构。当前延迟生产调用点传NULL，但AddDelayProcess接口允许非NULL，故接口级所有权不闭合。
- AddProcess/AddDelayProcess忽略PushQ返回值，节点分配失败时消息对象/字符串无所有者；GetCount继承CList直接读取m_nCount不加锁，而PushQ/PopQ修改时有锁，Operate count快照存在数据竞争候选。
- Android复刻可执行度保持0%。


## 2026-12-11 03:10 UTC 本轮研究

- 最新审计统计：{"total":495,"read":425,"understood":422,"pending":3,"unread":70}；常规文件覆盖无新增，理解深化不虚增文件数。
- 对WHDX ToMem/Blend上游资源边界进行交叉核验：WIL/WIX SetIndex缺少索引和偏移边界；NewSetIndex先访问索引数组后检查上界；WIX/WIL ReadFile实际字节数未验证；帧dwImageLength未进入ToMem显式容量契约。WHWilTexture按Surface pitch写入正确，但压缩源无容量参数、Lock结果未检查且Restore吞掉复制失败。
- BMP辅助压缩XOptimize临时行缓冲仅width*2 WORD，编码最坏情况可能超过容量，记录为风险候选；不混同WIL正式数据路径。
- 服务端全量研究仍未启动，需等客户端可读源码审计完成；Android复刻可执行度0%。


## 2026-12-11 03:25 UTC：源码范围审计与覆盖口径校准

- 对495条清单按扩展名重新分组：C++源文件`.cpp` 187个、头文件`.h` 160个，共347个；347个均已完整阅读。其中文件理解完成数按审计字段分别统计，待理解仍为3个（客户端WHDXGraphic.cpp、服务端ObjectEngine.cpp/ObjectPlayer.cpp）。
- 原统计中未完整阅读的70项全部是非源码：IDE/构建元数据（.ncb/.opt/.plg/.positions/.suo/.aps/.scc）、二进制资源（.ico/.bmp/.cur）及编译产物（.exe/.obj）。已在审计清单为这些文件添加`scope=excluded_non_source`和逐类排除原因，避免把二进制/IDE缓存混作源码未读。它们仍保留在495条仓库文件记录中，不伪报为已阅读源码。
- C++/头文件阅读覆盖率为347/347（100%）；理解完成数与客户端完成条件仍以逐文件understood标记为准，不能据此提前启动服务端全量研究。
- 本轮没有新增源代码行覆盖；本轮工作为覆盖范围审计、分类和口径修正。Android复刻可执行度0%。


## 2026-12-11 本轮研究：ObjectPlayer丢弃物品响应分支复核

- 复核服务端`ObjectPlayer.cpp` 2475–2506行及`Def/EnDecode.cpp`的`fnDecode6BitBufA`实现，固定源码SHA分别为`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`、`dfe61f20ac882cb5fa17b432fcddf5481af818d0`。
- 新增发现：CM_DROPITEM在pszData为空时虽构造失败响应，但仍无条件把未初始化的`szDecodeData[16]`前12字节编码并发送，构成条件性栈数据外发路径；仍需从Gate/消息入口确认空负载请求的可达性。
- 同时纠正旧风险判断：6bit解码函数返回实际写入长度且受12字节上限保护，后续NUL写入位置在16字节数组范围内，不能认定此处越界。短/非法输入导致空串时，业务层校验仍待核验。
- 常规源码覆盖仍为347/347；理解完成仍为344/347；待理解3项（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）。本轮新增文件阅读0、新增行覆盖0，属于已覆盖源码的理解深化；不提前标记ObjectPlayer理解完成。
- 大文件专项：三个重点文件行覆盖仍分别为WHDXGraphic 6295/6295、ObjectEngine 3344/3344、ObjectPlayer 3211/3211；本轮无新增覆盖行。
- Android独立复刻可执行度仍为0%，本轮没有APK、模拟器截图或连续移动验收证据。


## 2026-12-11 本轮研究：CM_DROPITEM网络入口可达性复核与风险结论纠正

- 固定源码快照：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 实际读取并串联`SockMsg_GateComm.cpp`的ServerWorkerThread GM_DATA分支、`GateInfo.cpp`的HasCompletionPacket/ExtractPacket、`UserInfo.cpp`的ProcessUserMessage、`ObjectEngine.cpp`的AddProcess及`ObjectPlayer.cpp`的CM_DROPITEM处理。
- **纠正上一轮误报**：ServerWorkerThread在ExtractPacket返回的包尾写入NUL；GM_DATA对已登录用户调用ProcessUserMessage；该函数CM_DROPITEM分支始终传入`pszPacket + sizeof(_TDEFAULTMESSAGE)`，即使无业务负载，该值仍是指向包尾NUL的非空指针。AddProcess复制空串，玩家队列消费时pszData非空，解码输出长度0并将szDecodeData[0]置NUL。因此，之前关于“正常GM_DATA入口可令CM_DROPITEM的pszData为NULL并外发未初始化栈内容”的结论不成立，撤销该漏洞判断。
- **新增待核验风险**：GM_DATA分支调用ProcessUserMessage前未在该处检查外层nLength是否至少覆盖完整`_TDEFAULTMESSAGE`；ProcessUserMessage直接读取wIdent/nRecog等字段。需继续查找长度下限是否由其他协议层强制，并检查短包时completionPacket固定结构访问边界。当前只记录为风险候选，不定性为已证实漏洞。
- 本轮新增文件阅读0、行覆盖0；属于跨文件网络入口和负载所有权核验。常规源码完整阅读347/347，理解完成344/347，待理解3项不变。大文件覆盖不变：WHDXGraphic 6295/6295、ObjectEngine 3344/3344、ObjectPlayer 3211/3211。
- Android独立复刻可执行度仍为0%，无APK、模拟器截图或移动验收证据。


## 2026-12-11 本轮研究：GM_DATA短包边界继续核验

- 固定参考源码仍为`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 继续读取`Def/ServerSockHandler.h`（SHA `859ef3f2702f1ac83ffa283b46fa368f0057d529`），确认Gate接收缓存`DATA_BUFSIZE=8192`；读取`Def/Protocol.h`（SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`）核对协议命令定义。
- 重新逐段核对`GateInfo::HasCompletionPacket/ExtractPacket`与`ServerWorkerThread`：HasCompletionPacket只判断缓存字节数是否达到`sizeof(_TMSGHEADER)+nLength`；ExtractPacket据nLength复制完整外层包；GM_DATA随后直接传`completionPacket+sizeof(_TMSGHEADER)`给ProcessUserMessage。当前可见Gate链未发现对`nLength >= sizeof(_TDEFAULTMESSAGE)`的下限检查。
- `CUserInfo::ProcessUserMessage`入口不接收实际长度参数，直接把指针转为`_LPTDEFAULTMESSAGE`并读取固定字段。因此若外层nLength可小于默认消息结构长度，存在短包固定结构读取越界候选。但消息结构声明尚未定位，且仍需检查Gate上游是否已限制长度；当前不将其标记为已证实漏洞。
- 本轮新增源码文件阅读0（均已在审计清单中）；新增覆盖行0（此前已有完整文件覆盖），属于跨文件边界复核。常规C++阅读347/347、理解344/347、待理解3；大文件行覆盖不变。Android复刻可执行度仍0%，无APK/模拟器截图/连续移动验收证据。


## 2026-12-11 本轮研究：ObjectPlayer装备槽边界与物品持久化

- 继续逐段重读ObjectPlayer.cpp 446–565、1285–1508、2380–2510，并核对UserInfo.cpp ProcessUserMessage、Protocol.h装备槽及物品结构声明。
- **新增已证实边界缺陷候选**：客户端CM_TAKEONITEM/CM_TAKEOFFITEM消息中的wParam经ProcessUserMessage原样传入玩家队列，ObjectPlayer将lParam2转WORD后直接作为wWhere索引。ServerGetTakeOnItem、ServerGetTakeOnGenItem和ServerGetTakeOffItem均直接访问`m_THumanRcd.szTakeItem[wWhere]`，未见索引范围检查；Protocol.h定义槽位0..8，数组为10项。输入wWhere>=10会越过该数组边界。需进一步评估结构后果与客户端/网关输入可达性，但索引可控链已闭合。
- CheckTakeOnItem在访问`g_pStdItemSpecial[lpTItemRcd->nStdIndex]`前未检查nStdIndex范围；记录是否安全取决于角色物品DB载入校验，待核验。
- UpdateItemToDB的THROW/PICKUP/UPDATE SQL格式参数映射均跳过`btValue[4]`并重复传入`btValue[5]`，导致物品属性列映射异常候选；仍需DB列与读取路径交叉验证。
- 新物品DB分支构造并填充`_TMAKEITEMRCD tMakeItemRcd`，但编码时传入的是`lpMakeItemRcd`，长度参数却为`sizeof(_LPTMAKEITEMRCD)`（指针typedef大小，而非结构体大小）；局部tMakeItemRcd未被编码。需继续核验DB接收端DB_MAKEITEMRCD2。
- 本轮新增文件阅读0、行覆盖0；属于ObjectPlayer既有完整覆盖文件的理解深化。常规C++统计仍347/347阅读、344/347理解、3待理解。大文件覆盖仍为WHDXGraphic 6295/6295、ObjectEngine 3344/3344、ObjectPlayer 3211/3211。


## 2026-12-11 本轮深化：物品DB协议两端核验

本轮继续沿固定快照读取并核对 GameSvr/ObjectPlayer.cpp、DBSvr/ServerCommSockMsg.cpp、DBSvr/ProcessDBMsg.cpp、GameSvr/UserInfo.cpp 和 Def/Protocol.h。没有新增源码文件阅读，新增理解证据来自跨服务进程协议和数据库读写链。

1. **DB_MAKEITEMRCD2长度不一致已闭环**：GameSvr新物品分支构造完整`_TMAKEITEMRCD tMakeItemRcd`，但编码调用传入`lpMakeItemRcd`，长度却是`sizeof(_LPTMAKEITEMRCD)`（指针大小）。Protocol.h在pack(1)下的_TMAKEITEMRCD为23字节。DBSvr/ServerCommSockMsg.cpp收到DB_MAKEITEMRCD2时分配23字节并解码完整结构；ProcessDBMsg.cpp随后将缓冲区解释成_TUSERITEMRCD再重组_TMAKEITEMRCD。因此发送端只编码指针大小、接收端按完整结构解码，且刚构造的tMakeItemRcd没有被编码。已升级为高置信协议序列化缺陷；运行时具体字段破坏程度尚未验证。
2. **btValue写入错位在GameSvr与DBSvr两端重复出现**：UpdateItemToDB的THROW/PICKUP/UPDATE活动SQL和DBSvr::MakeNewItem的INSERT都把FLD_VALUE5写成btValue[5]，FLD_VALUE6也写成btValue[5]，遗漏btValue[4]。DB读取端则将FLD_VALUE1..14顺序映射到btValue[0..13]。这能确认第五属性丢失、第六属性重复写入的持久化问题。
3. **VALUE14加载缺失**：DBSvr::GetHumanItemRcd分配新_TUSERITEMRCD后仅赋值btValue[0..12]，未给btValue[13]赋值，也没有整体清零；只有szPrefixName单独ZeroMemory。该记录后续可能携带未初始化的第14属性，需追踪其完整序列化和使用路径。
4. 装备槽wWhere越界链、标准物品索引上游校验仍保持上一轮状态。本轮新增文件阅读0、行覆盖0；理解深化有明确的DB发送/接收、SQL写入/读取证据。


## 2026-12-11 物品VALUE14缺失的跨进程传输链

进一步核对DBSvr/ProcessDBMsg.cpp的GetHumanItemRcd、GetLoadHumanRcd，GameSvr/SockMsg_DBSrv.cpp解码路径，以及ObjectPlayer.cpp::SendBagItems：
- 数据库表SQL明确包含FLD_VALUE14，创建/更新路径将其写自btValue[13]。
- 读取路径GetHumanItemRcd仅读取FLD_VALUE1至FLD_VALUE13，未读取FLD_VALUE14；分配_TUSERITEMRCD后也没有整体清零，btValue[13]保持未初始化。
- GetLoadHumanRcd对完整sizeof(_TUSERITEMRCD)做6-bit编码；GameSvr接收端按完整结构解码并入列表，故未初始化字节确实跨DBSvr→GameSvr传递。
- SendBagItems将该记录交给GetUpgradeStdItem构造客户端物品，再序列化_TCLIENTITEMRCD。已确认该未初始化字节到达客户端物品构造逻辑的输入，但尚未定位GetUpgradeStdItem实现，故不宣称客户端必然收到该字节或必然显示错误。
- 修正此前笔记中“读取VALUE1..14”的说法：实际仅读取VALUE1..13，VALUE14完全漏读；写入侧VALUE5/VALUE6仍存在btValue[5]重复映射。

本轮新增源码文件阅读0、覆盖行0；完成了DB物品记录的DB读取→进程间编码→GameSvr解码→客户端物品构造链核验。


## 2026-12-11 物品VALUE14与客户端输出的边界澄清

本轮新增核验GameSvr/Handler_Item.cpp（SHA 535128404c6e7c95ab5963425b03ad5d3feedfb1），确认活动CStdItemSpecial::GetUpgradeStdItem仅读取武器btValue[0..7]，防具/饰品btValue[0..4]，不会读取btValue[13]，也不会将其复制到_TCLIENTITEMRCD。因此，先前“VALUE14未初始化可能影响客户端可见字段”的推测撤回：没有证据表明该字节进入客户端物品结构。

但VALUE14仍存在明确的持久化风险：DBSvr::GetHumanItemRcd漏读FLD_VALUE14，导致新分配_TUSERITEMRCD的btValue[13]未初始化；该完整结构跨进程传到GameSvr。GameSvr::UpdateItemToDB的THROW/PICKUP/UPDATE SQL均将lpMakeItemRcd->btValue[13]写入FLD_VALUE14。因此数据库加载后若物品被拾取、丢弃或更新，未初始化字节可能被写回数据库，破坏VALUE14。运行时写入值尚未实测。

进一步确认VALUE5/VALUE6错位会影响属性重建：活动GetUpgradeStdItem武器分支读取btValue[4]作为MAC低字节加成、btValue[5]作为AC高字节加成；但SQL把FLD_VALUE5与FLD_VALUE6都写自btValue[5]，因此btValue[4]无法正确持久化，重载后属性可能发生变化。

装备槽消息链精确为：客户端_TDEFAULTMESSAGE.wParam → CUserInfo::ProcessUserMessage的AddProcess lParam2 → CPlayerObject::Operate转WORD → ServerGetTakeOn/OffItem的wWhere。Protocol.h有效常量0..8，数组szTakeItem[10][12]，但入口到写数组均未见范围检查；wParam>=10可触发越界访问。标准物品nStdIndex风险仍属于上游数据完整性候选，尚未证明客户端可控。

本轮新增普通源码文件阅读0，行覆盖0；深化既有物品数据库与装备消息路径理解。ObjectPlayer.cpp继续保持understood=false。


## 2026-12-11 Gate→GameSvr网络包边界核验

新增跨文件核验ThreadFuncForComm.cpp、GateInfo.cpp、UserInfo.cpp与Protocol.h：GateInfo::HasCompletionPacket只检查已缓存字节数是否达到header+nLength，不校验GM_DATA的最小业务负载长度；ServerWorkerThread将GM_DATA包体直接传给CUserInfo::ProcessUserMessage，而ProcessUserMessage无长度参数，入口立即按_TDEFAULTMESSAGE读取多个字段。故短于_TDEFAULTMESSAGE的GM_DATA包会令处理逻辑读取协议有效负载之外的数据。是否可由客户端端到端触发仍取决于Gate前置服务器是否有严格校验，本轮尚未核验，不能直接定性远程漏洞。

另发现ExtractPacket把完整包复制到completionPacket[DATA_BUFSIZE]，调用方无条件在返回的packet末尾写NUL；当包长度恰为DATA_BUFSIZE时，NUL写到数组下标DATA_BUFSIZE，越界1字节。HasCompletionPacket只按bufLen与nLength判断，当前未见更小的包长上限；需继续核实DATA_BUFSIZE定义及Gate上游限制，暂记边界候选。

ProcessUserMessage对物品/聊天等命令将_TDEFAULTMESSAGE之后的地址作为字符串负载传给AddProcess，未传实际长度，依赖ExtractPacket在完整包末尾追加NUL；因此短包与缺失默认消息头的情况尤其需要在Gate入口统一拒绝。

本轮未新增文件完整阅读或连续行覆盖；完成网络包接收、协议头长度和业务消息解析之间的跨文件调用链核验。


## 2026-12-11 GameGate→GameSvr端到端包长链复核（风险修正）

继续读取并串联GameGate/ClientSockMsg.cpp、ThreadFuncForMsg.cpp与GameSvr/SockMsg_GateComm.cpp、GateInfo.cpp。关键修正：GameSvr的GM_DATA入口确实未检查nLength>=sizeof(_TDEFAULTMESSAGE)，ProcessUserMessage也没有长度参数；但标准客户端入口GameGate::ProcMakeSocketStr只在正数nLength>=sizeof(_TDEFAULTMESSAGE)时才构造转发消息。短于默认结构的正数负载不会进入会话发送缓冲区，ThreadFuncForMsg也就不会把它转发给GameSvr。因此此前短GM_DATA读取风险在标准客户端→GameGate→GameSvr链路上未证实外部可达，不能作为远程漏洞报告。保留ProcessUserMessage接口缺少长度契约这一内部防御性缺陷。

独立边界候选：GameSvr::GateInfo::ExtractPacket按header.nLength复制包体，ServerWorkerThread随后无条件在packet末尾写NUL；DATA_BUFSIZE=8192，接收缓冲区允许占满8192字节，HasCompletionPacket只按header+nLength判断。若packetLen恰为8192，NUL写入completionPacket[8192]之外，越界1字节。还需核对header长度字段类型/符号、对端包长控制及Gate对端可信边界，暂记高精度边界候选，不宣称已实测触发。

同时发现GameGate::ProcReceiveBuffer把残留字节和新接收数据合并到固定szBuff[DATA_BUFSIZE]，其复制操作包含nLen+1字节，累计长度/残包边界值得单独检查；本轮尚未完成证明，保持待核验。

本轮新增源码文件完整阅读0，连续行覆盖0；完成端到端调用链核验和上一轮短包可达性结论修正。


## 2026-12-11 DATA_BUFSIZE固定缓冲区终止符越界复核

Def/ServerSockHandler.h明确DATA_BUFSIZE=8192。GameGate/ClientSockMsg.cpp::ClientWorkerThread以8192字节Buffer提交WSARecv，完成后无条件写buf[dwBytesTransferred]=NUL；当WSARecv恰好返回8192时，写入下标8192，越界1字节。随后ProcReceiveBuffer也把接收长度与残留长度合并，向固定szBuff[8192]执行nLen+1字节memmove；nRecv=8192且无残留时同样复制8193字节，有残留时边界更紧。未发现接收长度预留NUL空间的检查。属于源码可证明的边界越界候选，未做运行时触发验证。

GameSvr侧也存在相同模式：completionPacket[8192]接收ExtractPacket结果后，无条件在packet末尾写NUL；packetLen恰为8192时越界1字节。是否可由Gate对端构造到该长度还要核验消息头定义与发送侧限制。

风险修正：GameSvr::ProcessUserMessage短包缺少长度参数这一接口缺陷仍存在，但GameGate/ClientSockMsg.cpp::ProcMakeSocketStr只会转发nLength>=sizeof(_TDEFAULTMESSAGE)的正数负载，短正数包在标准客户端入口不会进入GameSvr；故不报告为已证实外部可达漏洞。

源码证据SHA：ClientSockMsg.cpp 909963c13bf33fe41c1b3ef7dc8c04fe29f825d2；GameSvr/SockMsg_GateComm.cpp 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b；GameSvr/GateInfo.cpp b03512a96b5e6e0f41c02bb3a561a2993d06689e；Def/ServerSockHandler.h 859ef3f2702f1ac83ffa283b46fa368f0057d529。


## 2026-12-11 对象可见性列表析构与节点分配失败核验

新增交叉核验ObjectEngine.cpp 1–130、1000–1135、1260–1605，以及Def/List.h、Def/_OrzEx/list.h：UpdateVisibleObject/Item/Event各自new包装对象后调用CWHList::AddNewNode；三个new结果未检查，AddNewNode返回值也未检查。CWHList::AddNewNode用GlobalAlloc分配节点后未检查NULL即解引用，分配失败可直接空指针访问；若节点插入失败，调用方也没有释放刚创建的包装对象。

析构所有权进一步闭环：CWHList::~CWHList调用Clear，但Clear只释放链表节点GlobalAlloc块，不释放lpData。CCharObject::~CCharObject显式遍历并delete m_xVisibleObjectList中的CVisibleObject，却没有释放m_xVisibleItemList的CVisibleMapItem和m_xVisibleEventList的CVisibleEvent；当对象销毁时这些列表仍有条目，包装对象泄漏。正常SearchViewRange离开视野路径会delete对应包装对象，因此限定为销毁时仍留存的条目。m_xCacheObjectList保存的是借用的CCharObject*，只清节点、不delete目标对象则是正确的非拥有语义。

本轮核验行段：ObjectEngine.cpp 1–130、1000–1135、1260–1605；无新增连续行覆盖，仍在深化对象队列/视野/实体生命周期闭环。


## 2026-12-11 00:45 UTC：ObjectEngine 可见性列表与通用链表分配失败核验

- 参考仓库固定提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 新核验文件：`GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）与 `GameSvr/Def/List.h`（SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`）。
- `CWHList<T>::AddNewNode` 使用 `GlobalAlloc` 分配节点后未检查空指针，立即写 `lpCD->lpData`；分配失败时存在明确空指针解引用路径。
- `CCharObject::UpdateVisibleObject/Item/Event` 分别创建包装对象、填字段并调用 `AddNewNode`，没有检查节点插入结果。此处还需结合编译器异常设置确认普通 `new` 失败行为；不将其与GlobalAlloc的确定性空指针问题混为一谈。
- 所有权核验修正：`SearchViewRange` 在正常视野退出路径会释放三类包装对象；但 `CCharObject::~CCharObject` 仅显式delete可见角色包装对象。物品/事件列表成员析构最终调用 `CWHList::Clear`，而Clear/RemoveNode只释放链表节点，不释放节点数据。因此实体在这两类列表仍有元素时直接销毁，存在包装对象泄漏路径；不代表正常每次视野刷新都会泄漏。
- 本轮没有新增首次完整阅读或大文件连续行覆盖；属于固定版本源码交叉核验和理解深化。客户端C++统计仍为347/347阅读、344/347理解，待理解3个文件。服务端全量逐文件研究仍未启动。


## 2026-12-11 后续核验：CPlayerObject继承析构与召唤物列表引用语义

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- `ObjectPlayer.cpp` SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`；`ObjectEngine.cpp` SHA：`528852b610026b1a718c7427f510c9d2015885a8`；`Def/List.h` SHA：`5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`。
- 交叉检查 `ObjectPlayer.cpp` 全文件：存在两个 `CPlayerObject` 构造函数，均调用 `Constructor()`；未定义 `CPlayerObject::~CPlayerObject`，因此玩家对象最终使用继承的 `CCharObject::~CCharObject` 清理路径。此项进一步确认上条关于基类可见性列表析构行为适用于玩家对象。
- `CPlayerObject::Run` 对 `m_xSlaveObjList` 遍历时，仅在召唤对象死亡、Ghost或主人指针不再指向当前玩家时移除列表节点；没有delete被引用的对象。召唤创建路径设置 `pMonsterObject->m_pMasterObject=this` 并把裸指针加入列表。现阶段将其解释为非拥有型跟踪列表较合理，但召唤怪物的真正销毁责任仍需追到怪物/地图生命周期，不能仅凭此处断言泄漏或悬空引用。
- 因此本轮深化了对象生命周期边界，但没有新增长文件首次阅读或连续行覆盖。统计保持347/347阅读、344/347理解；ObjectEngine、ObjectPlayer、WHDXGraphic仍为三个待理解项。


## 2026-12-11 后续专项：玩家召唤物引用与可见列表清理时序

固定参考版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新读取 `ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行）及 `ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行）：

- `CCharObject::~CCharObject` 只逐项delete `m_xVisibleObjectList` 的 `CVisibleObject`，随后移除节点；没有同等遍历 `m_xVisibleItemList` 和 `m_xVisibleEventList`。
- `SearchViewRange` 的常规清理采用两阶段标记：先将现存项标记为0，再扫描地图更新标记为1/2，最后对仍为0的可见项发送消失/清理通知并delete包装对象、移除节点。故正常视野退出会释放物品/事件包装对象；析构时若仍有残留项则仍存在泄漏路径。此处进一步明确正常清理时序，避免误报常态泄漏。
- `CPlayerObject::Run` 扫描 `m_xSlaveObjList`，当从属对象死亡、Ghost或其 `m_pMasterObject` 不再指向当前玩家时，仅移除链表节点。召唤关系是双向裸指针语义：玩家列表跟踪从属对象，从属对象保存主人指针。该函数没有对象销毁动作。
- 本轮未能从已核验的两个完整文件证明召唤物最终释放责任；也未证明地图移除后对象立即销毁。因此将召唤物销毁责任保持为“待追踪”，不把裸指针列表直接定性为UAF或泄漏。
- 新增阅读文件0、理解统计不变；本轮是同一大文件内对视野清理与召唤对象关系的进一步闭环尝试。

当前C++审计基线仍为347/347阅读、344/347理解，待理解文件为 `WHDXGraphic.cpp`、`ObjectEngine.cpp`、`ObjectPlayer.cpp`。服务端全量逐文件研究尚未启动。


## 2026-12-11：GameProc.cpp大文件中段阅读完成

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 本轮补读客户端`GameProc.cpp`（SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`）此前缺失的2401–3900行，共1500行；与此前已读的1–2400、3901–4208合并后，大文件专项行覆盖达到4208/4208。
- 新增梳理调试地图叠层、Win32输入/Socket消息分派、6-bit协议消息处理、默认包/角色动作包队列、角色实体创建，以及登录/换图后的地图初始化链。
- 记录待交叉验证点：SM_DROPITEM_FAIL缺少break而落入SM_DURACHANGE；装备数组索引缺少显式范围检查；SM_DELITEMS使用物品名称解码长度作为索引字符串终止位置；多处6-bit解码返回长度直接用于NUL终止。
- 本轮为已部分阅读大文件的缺口补读，不新增源码文件首次阅读数量；不自动增加理解完成数量。GameProc.cpp目前是完整行覆盖、理解仍待跨模块闭环。
- 全仓库常规阅读/理解快照和C++专项统计口径尚未重新统一，本记录不擅自改写既有总数。


## 2026-12-11 后续交叉核验：可见性包装对象与异步消息载荷分离

固定参考版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新核验 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）和 `GameSvr/Def/List.h`（SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`）：
- `CWHList<T>` 是非拥有型通用链表：`Clear/RemoveNode`只释放GlobalAlloc节点，不释放`lpData`。因此包装对象的释放责任必须由调用方明确承担。
- `SearchViewRange` 对三类可见包装对象采用标记→地图扫描→消失项清理的流程。角色/物品/事件包装对象在正常离开视野时均有显式delete；事件分支先移除链表节点再delete包装对象，物品分支先delete包装对象再移除节点。两者都没有把被引用的地图实体本身delete。
- 新核验 `CCharObject::AddProcess`（ObjectEngine.cpp 1067–1100）：将`pCharObject`和`lParam1..3`按值存入`_TPROCESSMSG`队列；只有`pszData`会另行分配并复制。因此RM_ITEMHIDE/RM_HIDEEVENT入队时传递的是底层地图物品/事件指针，而不是刚被释放的可见性包装对象指针。由此撤销“释放包装对象可能直接使这些消息队列悬空”的猜测；底层地图实体指针的有效期仍需结合地图事件/物品删除路径核验。
- 析构差异仍成立：`CCharObject::~CCharObject`只显式释放可见角色包装对象；列表模板析构只清节点，所以若角色对象析构时可见物品/事件包装对象仍残留，仍存在泄漏路径。正常视野清理会回收，不将其描述为常态泄漏。
- `AddProcess`中的`new _TPROCESSMSG`结果有NULL检查；但`pszData`二次分配结果没有检查，且`memlen`长度/队列所有权需另行核验，暂不扩展定性。

本轮为既有大文件的调用链深化：新增源码文件首次阅读0，新增连续行覆盖0；ObjectEngine理解状态仍为待闭环，不增加全仓库理解完成数。服务端全量研究仍未启动。


## 2026-12-11：ObjectPlayer / ObjectMonster 召唤物生命周期交叉核验

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮读取并交叉核验：
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行；
- `GameSvr/ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6`，111行；
- `GameSvr/ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，2492行；
- `GameSvr/ObjectMonster.h` SHA `4a03a5aeb32d2c6b7c2ae4b60a0a235eaaa90c9c`，335行；
- `GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`，389行。

已核验事实：
1. `CPlayerObject`未声明自定义析构函数；其`m_xSlaveObjList`类型为`CWHList<CCharObject*>`。列表模板析构只清链表节点，不delete保存的召唤物指针，因此玩家列表本身不是召唤物实体所有者。
2. `MakeSlave`创建怪物后设置`pMonsterObject->m_pMasterObject=this`，再将指针放入玩家列表。怪物`MakeClone`也复制master指针，并将克隆加入对应玩家的slave列表。
3. `CPlayerObject::Run`只从列表移除死亡、Ghost或master指针不再指向当前玩家的条目，不负责delete召唤物。怪物`Die`会把自己的`m_pMasterObject`置NULL，再调用基类死亡处理；玩家下一轮Run会清除该失效关联。
4. `MakeSlave`和`MakeClone`均未检查`AddNewNode`返回值；但当前`CWHList::AddNewNode`在GlobalAlloc失败时会先解引用NULL，因此不能简单把它描述成“返回FALSE后孤儿怪物”。这是链表分配失败路径本身的崩溃候选。
5. `CPlayerObject::Run`遍历slave列表时，若节点数据指针为NULL，当前分支不会推进`pListNode`，理论上会卡在该节点形成无限循环。现有创建路径只把非NULL对象加入列表，尚未证明NULL节点可达，列为防御性健壮性问题而非已证实触发漏洞。
6. `CMonsterObject::Die`在清空master指针前，会沿`m_pExpHitterObject`及其master指针发放经验；这条路径依赖相关对象仍然存活。玩家退出/回收时是否能保证其召唤物和所有引用先解除，仍需追踪玩家对象池回收、怪物调度和断线清理流程。

理解边界：本轮补齐了玩家—召唤物双向引用的创建、克隆、死亡解绑及列表清理局部链路；尚未证明玩家销毁时所有召唤物都先行解绑，也未证明怪物销毁最终责任。ObjectPlayer仍为“深入理解中”，不将本轮跨文件核验冒充完整闭环。

统计边界：本轮是既有大文件/头文件的调用链深化；不增加全仓库首次阅读文件数，也不把3211行历史覆盖重复计入新行覆盖。客户端常规全仓库统计仍需统一审计快照；服务端全量阶段仍未启动。



## 2026-12-11 本轮研究：WHDXGraphic函数分区复核与玩家缓存/召唤物列表控制流

- 固定参考：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。
- 重新读取审计口径：495条记录；C++/头文件347/347完整阅读；理解完成344/347；待理解3项（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）；非源码排除项70。最近progress.md历史快照仍记录常规理解422/495、未完整阅读70；这两个口径不能混用。理解完成率按C++源码口径为344/347（99.14%），按全仓库文件记录口径为422/495（85.25%）。本轮没有新文件完整阅读，统计不增长。
- 重新获取WHDXGraphic.cpp完整文件，确认路径LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp，SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e，6295行。提取并复核其主要函数分区：窗口与DirectDraw设备初始化/销毁1–937；字体与文字绘制938–1360；颜色格式与GDI 1361–1529；基础图像/表面绘制1530–1723；多类透明/颜色混合绘制1724–5059；灰度与内存目标绘制5060–5768；交叠混合绘制5769–5985；Present与Surface恢复5986–6295。该文件此前已完整覆盖1–6295，本轮只做函数分区梳理，新增行覆盖0。
- ObjectPlayer.cpp 1535–1605复核发现：CPlayerObject::Run遍历m_xSlaveObjList时，若GetData返回NULL，当前if分支既不删除节点，也不更新pListNode，循环将停留在同一节点，形成条件性无限循环候选。尚未证明该列表可插入NULL数据，故记录为控制流风险候选，不标为已证实运行缺陷。
- ObjectEngine.cpp 1138–1225复核附近玩家缓存：缓存只在对象类型为_HUMAN时AddNewNode，且扫描时排除Ghost对象；复用时先读取缓存对象m_fIsGhost再检查地图和坐标。结合既有CloseUserHuman研究（玩家槽仅清空UserInfo、未回收PlayerObject槽），目前更支持玩家对象作为长期槽位对象而非立即析构；因此“缓存中的玩家裸指针在断线后立即UAF”证据不足，降级为需要确认槽位对象实际分配/释放方式的待核验项。另需区分对象指针有效与UserInfo已空：后者可能造成向离线槽位排队消息或浪费处理，但不等于UAF。
- Def/Queue.h SHA bfaeba74c3e6903312b8b3730527319302050da3，确认CWHQueue析构调用ClearAll；ClearAll具体删除元素的静态类型依赖其基类实现Def/_OrzEx/queue.h。本轮未能从当前路径读取基类文件，暂不重复定性delete类型不匹配。
- Android独立复刻可执行度仍0%，本轮没有构建、模拟器、截图或移动验收证据。服务端全量逐文件研究尚未启动，等待客户端三个待理解项闭环。


## 2026-12-11 本轮进度补记：WHDX设备枚举与交叠混合

- 本轮实际复核WHDXGraphic.cpp 5769–6295及1–100行，并核对WHDXGraphic.h。发现设备枚举回调在固定数组索引前缺少容量检查；零显示模式设备路径先分配模式数组再提前返回，存在泄漏候选；显示模式逐项扩容未检查new[]结果。
- 交叠混合函数按源/目标交集面积分配临时缓冲，忽略分配结果与Lock HRESULT；源/目标交集宽高一致是循环安全的隐含几何前提，待边界样例验证。Present恢复Surface时未检查Restore结果。
- 本轮新增完整源码文件阅读0、首次连续行覆盖0；这是既有完整覆盖文件的专项深化，不增加阅读或理解计数。
- **统计口径警告**：当前progress.md顶部快照记理解411/495，而后续审计补记记录C++/头文件理解344/347、常规快照422/495；这些记录时间/口径不一致。70项已明确为非源码排除项，不应计作未读源码。必须重新读取MIR2-reading-audit.json的实际路径并按逐条understood字段统一统计后，才能发布单一全仓库理解数字。本轮不擅自覆盖旧数字。
- 服务端全量研究尚未启动；Android独立复刻可执行度仍0%，无本轮运行验收证据。


## 2026-12-11 审计口径重新核实：读取与理解数字统一

本轮直接读取并解析`research/MIR2-reading-audit.json`（SHA `f9f50fa2e97f1d125864ac27d8033e96b8f8ae2a`，生成时间2026-12-11T00:45:00Z），纠正此前progress.md不同段落中的历史数字冲突。逐条统计495条记录得到：
- `status=read`：425项；`status=pending`：70项。
- `understood=true`：422项；`understood=false`：73项。
- 因此准确拆分为：已完整阅读且理解422项；已完整阅读但仍待理解3项；尚未完整阅读70项。三项待读理解为WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp。70项是pending记录，不是非源码排除项；旧记录将其称作“非源码排除项70”缺乏本审计JSON支持，撤销该说法。需逐项检查pending文件类型后才能区分源码与非源码。
- C/C++源文件及头文件347项：全部status=read；其中understood=true为344项、false为3项。该专项与全仓库口径相容。
- 全仓库理解率422/495=85.25%；完整阅读率425/495=85.86%；已读文件中的理解率422/425=99.29%。
- 审计JSON的`read_ranges`记录覆盖范围，但当前记录没有可直接用于统一汇总的`line_count`字段；本轮不虚构全仓库连续行覆盖总数。三项重点大文件的逐段范围仍以各文件记录为准。

本轮没有新增源码文件阅读或新行覆盖；实际新增工作是对审计JSON逐项统计并纠正进度口径。服务端阶段仍处于planned_after_client_completion，未启动。


## 2026-12-11 本轮复核补记

本轮重读WHDXGraphic.cpp 5986–6295行，补齐设备枚举回调与Present的清理边界。零模式设备槽位分配是否泄漏仍需追踪全局数组清理；设备数组越界为条件性风险；模式扩容失败缺少显式处理，但不未经编译配置确认就断言NULL解引用。Present在SurfaceLost后调用Restore但忽略结果，且不在当前调用中重试Blt。本轮新增完整文件阅读0、首次连续行覆盖0，属于既有覆盖文件的专项复核。

## 2026-12-11 本轮：PlayerObject静态槽位回收路径交叉核验

固定参考源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮实际读取并交叉核验以下源码：
- `GameSvr/Def/StaticArray.h`（模板实现）：`GetFreeKey()`仅通过元素`IsEmpty()`判断槽位可用；找到空槽后推进游标，遍历完返回-1。
- `GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`：`g_xPlayerObjectArr`为容量10000的`CStaticArray<CPlayerObject>`。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：`CPlayerObject::Constructor()`将自身`m_bEmpty=true`；`IsEmpty()`直接返回该成员。
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：两条LoadPlayer路径取得空槽后都把`CPlayerObject::m_bEmpty=false`，设置数组索引和UserInfo指针。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：`CloseUserHuman()`执行保存、清可见对象、地图移除、设`m_fIsAlive=false`、清理用户物品/魔法，并在末尾设置的是`CUserInfo::m_bEmpty=true`；没有把`CPlayerObject::m_bEmpty`重置为true，也没有清空`m_pxPlayerObject`。
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：Gate异常断开路径设置`CUserInfo::m_bEmpty=true`、从地图移除PlayerObject并移除在线UserInfo链表节点；未调用`CloseUserHuman()`，未将PlayerObject的`m_bEmpty`重置，也未在该分支设置`m_fIsAlive=false`。

**结论（高置信，限当前固定快照及已检查生命周期路径）：** PlayerObject数组槽位的可用性由`CPlayerObject::IsEmpty()`决定；正常登出和Gate断线处理重置的是UserInfo自己的空闲标志，而不是PlayerObject的空闲标志。两条LoadPlayer路径均将PlayerObject标记为占用。当前已检查的登出/断线回收路径没有对应释放动作，因此PlayerObject槽位会持续被占用；达到10000个不同槽位分配后，`GetFreeKey()`返回-1，新玩家无法取得PlayerObject槽位。该问题比此前“疑似槽位累计耗尽”证据更完整，但仍应继续排查GameSvr目录外是否有重置PlayerObject::m_bEmpty的隐藏调用；不能声称已证明全仓库绝无其他赋值。

另一个需单独保留的问题：Gate断线路径没有走完整CloseUserHuman清理流程，除槽位不释放外，还留下玩家对象活性标志/持久化清理差异；其后果需继续沿Gate重连、UserInfo重建和对象消息队列追踪，不与槽位耗尽混成同一个结论。

本轮新增完整源码文件阅读0、首次连续行覆盖0；属于既有服务端大文件的跨文件生命周期深化。常规客户端审计基线仍为495条记录、425 read、422 understood、3项已读待理解、70项pending；C++/头文件347/347已读、344/347理解。服务端全量逐文件研究尚未启动，不能把这次服务端专项交叉核验计入服务端全量阅读进度。


## 2026-12-11 本轮续查：PlayerObject与UserInfo槽位复用

- 重新读取研究记录后确认客户端审计基线未变：495项、425项完整阅读、422项理解完成、3项已读待理解、70项pending；C++/头文件347项全部已读、344项理解完成。70项pending路径逐项显示主要为IDE元数据、图标/资源和构建产物，不是待阅读的C++源码；但总记录仍按原始审计JSON统计，不从总数中擅自删除。
- 本轮补读GateInfo.cpp、UserInfo.cpp、ProcessLogin.cpp、SockMsg_DBSrv.cpp及若干玩家/怪物/主程序文件，确认OpenNewUser可重用UserInfo槽并把m_pxPlayerObject设NULL；PlayerObject在LoadPlayer中被置为非空并记录m_pUserInfo；CloseUserHuman只重置UserInfo的m_bEmpty，不重置PlayerObject的m_bEmpty。
- Gate异常断线分支只将UserInfo置空、从地图移除玩家并摘除在线列表；未见完整CloseUserHuman清理，也未见PlayerObject的m_fIsAlive或m_bEmpty复位。旧PlayerObject的m_pUserInfo可能继续指向随后被新连接复用的UserInfo数组槽。由于UserInfo是静态数组对象而非立即释放内存，当前将其标记为跨会话陈旧反向引用风险，不直接称为UAF；还需追踪所有m_pUserInfo读取点确认可触发影响。
- 本轮抽查了若干服务端相关文件，未发现PlayerObject m_bEmpty置true路径，但没有扫描全部182个服务端C/C++/头文件，故槽位耗尽结论保持“已检查生命周期路径中无复位点”的高置信结论，不宣称全仓库穷尽。
- 本轮新增完整源码文件阅读0、首次连续行覆盖0；属于已读文件的生命周期交叉核验。服务端全量逐文件研究尚未启动。


## 2026-12-11 本轮续查：旧PlayerObject的m_pUserInfo实际解引用路径

- 审计JSON重新复算：495项记录，425 read，422 understood，3个已读待理解（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp），70 pending；无统计变化。
- 本轮读取ObjectEngine.h、ObjectEngine.cpp、ObjectPlayer.h、ObjectPlayer.cpp、Global.h、SockMsg_GateComm.cpp相关区间。确认m_pUserInfo是CCharObject持有的CUserInfo裸指针，构造时保存传入指针，析构不负责解绑。
- 关键证据：CCharObject::SendSocket通过m_pUserInfo读取Gate索引、UserInfo索引和socket，并通过m_pUserInfo->m_pGateInfo投递网络发送；CPlayerObject::Operate只检查m_pUserInfo非空，随后访问技能状态和普通消息队列；玩家对象的装备、物品、魔法、角色记录等方法也大量解引用该指针。
- Gate断线分支已确认从地图移除玩家并将UserInfo标记为空，但不清旧PlayerObject的m_pUserInfo；OpenNewUser可复用UserInfo槽并将其m_pxPlayerObject清空。旧指针仍指向有效静态数组地址，因此简单NULL检查无法识别“地址有效但会话语义已改变”。
- 风险定性更新为：高严重度、触发条件待验证的跨会话状态混淆/错误会话投递风险。若旧PlayerObject在UserInfo槽被新会话占用后仍有Operate、战斗、延迟消息或发送路径执行，可能访问新会话UserInfo或经新会话Gate/socket发包。尚未证明断线后旧PlayerObject仍被调度，因此不声称已复现。
- 下一步重点：追查CPlayerObject::Operate调度入口、Gate断线后的消息队列是否清空/冻结、旧PlayerObject的m_fIsAlive和m_pMap状态转换，以及所有PlayerObject槽位复位点。
- 本轮新增完整源码文件阅读0、首次连续行覆盖0；常规审计与理解计数不变。服务端全量逐文件研究尚未启动。


## 2026-12-11 本轮续查：玩家对象调度入口与Gate断线并发竞态

- 新读ProcessUserHuman.cpp、GateInfo.cpp及UserInfo.cpp相关区间，并复核SockMsg_GateComm.cpp、MainWndProc.cpp、Global.cpp。
- 已闭合常规调度链：ProcessUserHuman遍历在线g_xUserInfoList，模式为PLAYGAME时调用CUserInfo::Operate；后者最终调用m_pxPlayerObject->Operate。Gate异常断线会将UserInfo标空并从在线链表摘除，所以摘除完成后旧对象不会再由这个常规循环持续调度。上一轮若被理解为“断线后旧对象持续常态运行”，现予以收窄修正。
- 新发现的核心边界是并发窗口：ProcessUserHuman的列表遍历/模式检查/Operate没有UserInfo操作期锁；CUserInfo::Operate也不检查m_bEmpty。Gate IOCP线程只在设置m_bEmpty=true时短暂Lock/Unlock，随后移除地图对象和在线节点。OpenNewUser可在槽位被标空后复用同一静态UserInfo对象，短暂加锁重写m_pxPlayerObject、Gate/socket和模式字段，但没有等待旧Operate调用栈退出的可见协议。
- 因此若断线线程与玩家处理线程交错，旧Operate调用栈可能在UserInfo槽重用后继续读取新会话字段；这是高优先级并发竞态假设，不是UAF，也未动态复现。潜在表现包括空指针访问、对新玩家对象执行旧周期调度或错误会话网络发送。
- 正常CloseUserHuman路径与Gate异常断线路径不同：前者在清理末尾将m_fIsAlive=false并将UserInfo标空；后者没有调用CloseUserHuman，也未见将PlayerObject m_fIsAlive置false。PlayerObject自身m_bEmpty仍未在已检查路径中复位。
- 本轮新增完整源码文件阅读0、首次连续行覆盖0；审计统计不变。下一步检查ProcessUserHuman线程的创建数量/启动关闭顺序、CStaticArray::GetFreeKey的同步保障，以及所有Operate调用入口。


## 2026-12-11 本轮续查：链表无锁证据与Gate列表迭代器错误

- 完整读取ProcessUserHuman.cpp（123行）、GameSvr.cpp（293行）、ThreadFuncForComm.cpp（30行）及Def/List.h（258行），并核验MainWndProc服务启停路径。
- 新增确定事实：CWHList的CRITICAL_SECTION成员、构造/析构初始化及AddNewNode/RemoveNode/Clear/FindData内所有Enter/LeaveCriticalSection均被注释。在线g_xUserInfoList由ProcessUserHuman遍历，同时Gate worker会摘除、新登录会插入；因此链表并发访问没有容器级锁保护。此前发现的UserInfo操作期竞态还伴随节点本身可能被释放后继续遍历的结构性风险。
- 另发现ProcessUserHuman中Gate列表遍历错误：循环从g_xGateList.GetHead()开始，却在循环尾使用g_xUserInfoList.GetNext(pListNode)。这属于确定的静态代码缺陷，运行时影响尚未复现。
- MainWndProc的Start Service仅创建InitializingServer初始化线程；该线程加载地图、初始化命令并连接DB，不是ProcessUserHuman的可见启动点。Stop Service只设置g_fTerminated并调用清理函数，没有等待该初始化线程退出的显式同步。ProcessUserHuman真实启动位置和IOCP worker数量仍待从Server/IOCP其它目录查找。
- 风险定性：链表无锁是源码直接证据；遍历节点释放竞态和UserInfo槽复用是高优先级风险推断，尚无动态复现。Gate迭代器错误为静态缺陷，待运行验证。
- 本轮审计JSON未更新，统计继续保持425 read、422 understood、3 read-not-understood、70 pending；完整文件阅读计数不因本轮重读/深读自动增加。服务端全量逐文件任务仍未启动。


## 2026-12-11 本轮续查：IOCP worker与静态槽分配器风险

- 读取StaticArray.h、ServerSockHandler.cpp、SockMsg_GateComm.cpp、GateInfo.cpp、Global.h，进一步闭合Gate断线和新连接并发上下文。
- IOCP worker由CreateIOCPWorkerThread按系统处理器数乘nThread创建；InitServerSocket传入nThread=1时为每个逻辑处理器一个worker。AcceptThread单独创建并将Gate socket关联到IOCP。ServerWorkerThread定义在SockMsg_GateComm.cpp，多worker会并发处理Gate事件。ProcessUserHuman启动点仍未定位。
- CStaticArray::GetFreeKey没有同步保护；OpenNewUser先调用GetFreeKey，之后才Lock选中UserInfo。因此元素锁没有保护查找与占槽的原子事务，多个worker可能同时选中同一空槽。此为高优先级并发竞态假设。
- GetFreeKey成功时仅m_nCursor++，第二轮循环上界使用m_nCursor而不是m_nSize。游标经过反复复用可能超过数组长度；若之后数组满载，扫描可越过合法数组边界，构成条件性越界读风险，尚未动态复现。
- ServerWorkerThread处理GM_DATA时IsEmpty、模式、socket和消息处理不是一个完整锁保护区；GM_CLOSE直接写模式并添加退出链表，也需要后续同步契约核验。
- 本轮没有更新审计JSON，完整阅读/理解统计保持425/422；新增的是旧文件的线程模型深化，不计为新增审计文件。客户端审计与WHDX专项仍继续；服务端全量逐文件研究尚未启动。


## 2026-12-11 本轮续查：静态池游标越界状态推演

- 复核StaticArray.h、ProcessLogin.cpp、MainWndProc.cpp、GameSvr.h、Global.h和ServerSockHandler.cpp。
- 对GetFreeKey建立明确状态序列：容量N，初始游标0；首次分配可使游标到N；随后每次从第二段找到已释放槽仍递增游标且不封顶。当游标达到N+1且数组无空槽时，第二段循环会访问索引N，越过最后合法元素。属于条件性但可达的静态越界读缺陷，尚未动态复现。
- ProcessLogin.cpp的LoadPlayer同样通过g_xPlayerObjectArr.GetFreeKey分配静态PlayerObject槽，随后才Lock选中对象并置m_bEmpty=false；并发登录分配存在同类重复选槽窗口。不同LoadPlayer重载对UserInfo字段的锁保护也不一致，需追调用方。
- MainWndProc的InitializingServer只负责地图/命令初始化和DB连接；没有发现它启动ProcessUserHuman或调用InitServerSocket。InitServerSocket自身在IOCP模式固定创建CPU逻辑核数worker并启动AcceptThread，但GameSvr具体调用点仍未定位。
- 审计JSON未改，统计保持495条记录、425 read、422 understood、70 pending；本轮是深化而非新增完整审计文件。服务端全量逐文件任务仍未启动。



## 2026-12-11 本轮续查：WHDX设备枚举资源生命周期

- 继续专项复核WHDXGraphic.cpp，并完整核对WHDXGraphic.h、WHEngine.h。
- 新闭环：设备信息数组容量为10，DXG3DDeviceEnumCallback使用g_bNumDevices作为写入下标但没有边界检查；第11个合格设备会越界写（条件性）。
- 新闭环：DXG3DDeviceEnumCallback先分配pddsdModes，若筛选后dwNumModes为0就提前返回且不增加g_bNumDevices；FreeDXGEnumModeResources只释放0至g_bNumDevices-1，因此该缓冲不在统一清理范围，后续槽复用ZeroMemory还会覆盖指针，形成有代码证据的泄漏路径。
- Present遇SurfaceLost只调用Restore且忽略结果，随后返回旧hr、不在当前调用重试Blt；CreateDXG仍有FAILED(hr == CreatePrimarySurface())的比较表达式错误。
- 本轮属于WHDX大文件深度理解，不是新增完整文件阅读/首次行覆盖。常规审计统计保持495条、425 read、422 understood、70 pending；C/C++及头文件347项均已read，三个已读待理解仍为WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp。服务端全量逐文件研究仍未启动。


## 2026-12-11 本轮续查：WHDX设备枚举表与Surface边界

- 复核WHDXGraphic.cpp的设备枚举、Present、灰度与交叠混合函数，并读取WHDXGraphic.h、WHEngine.h、WHWindow.cpp。
- 新证据：设备枚举全局数组容量为10（_MAX_DEVICES=10），DXG3DDeviceEnumCallback索引g_stDXGEnumDeviceInfo[g_bNumDevices]前未检查容量；第11个有效枚举项会越界写，尚未在目标设备复现。
- 设备回调分配pddsdModes后若筛选结果dwNumModes为0即提前返回且不增加设备计数；后续回调复用同槽ZeroMemory可能覆盖该指针，FreeDXGEnumModeResources按g_bNumDevices清理时也跳过未计数槽，存在条件性泄漏路径。
- DrawWithGrayBackBuffer硬编码800×500，而默认屏幕尺寸800×600；默认下底部100行不参与灰化，较小Surface下有越界可能（调用约束待查）。Present遇到SURFACELOST只Restore并随后返回原错误，没有重新Blt；Restore结果未检查。
- 交叠混合函数的双交集为同一屏幕交叠区域在不同局部坐标系下的平移表示，理论宽高一致；实现仍缺少IntersectRect返回值、分配结果和Lock HRESULT检查。后续继续做几何边界和压缩流容量契约验证。
- 审计JSON不变：495条记录、425 read、422 understood、70 pending；本轮没有新增完整审计文件或首次行覆盖。客户端三个已读待理解重点仍未闭环；服务端全量逐文件研究尚未启动。


## 2026-12-11 本轮续查：ObjectEngine消息队列析构与载荷释放

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 复核 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）与 `GameSvr/ObjectEngine.h`（SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`）：`CCharObject`拥有普通和延迟两个`CWHQueue`成员；析构函数体只清理可见对象列表，没有显式清理两条消息队列。成员析构随后自动执行。
- 读取 `Def/Queue.h`、`Def/_OrzEx/queue.h`、`Def/_OrzEx/list.h`、`Def/_OrzEx/syncobj.h/.cpp`：`CWHQueue::~CWHQueue`调用默认参数的`ClearAll()`；默认`bClearData=true,bDeleteArray=false`，所以底层链表逐节点执行`delete m_pData`并释放消息结构体指针所指对象，但不会自动释放`_TPROCESSMSG::pszData`指向的独立`new char[]`缓冲。若对象销毁时队列仍含带载荷消息，存在载荷缓冲泄漏路径。
- 另一个需审慎记录的实现问题：消息以`new _TPROCESSMSG`分配，却通过`BYTE*`入队，`CList<BYTE>::ClearAll`再以`delete BYTE*`清理；静态类型与分配类型不匹配，属于不正确的释放表达式/未定义行为候选，实际运行表现未验证。
- `CWHQueue::PushQ/PopQ`使用`CIntLock`保护单次队列操作；析构中的`ClearAll`没有取得该锁。因此对象销毁必须保证生产者/消费者已停止，否则析构清理与并发队列操作之间存在竞态。当前未证明对象销毁时是否已有全局停机屏障。
- 已知`UpdateProcess`和`UpdateDelayProcessCheckParam1`匹配删除消息时会先释放`pszData`再删除结构体；这不覆盖队列残留消息的析构清理路径。
- 本轮新增的是已读大文件的跨文件深入理解，不增加常规审计JSON的完整文件阅读数或首次行覆盖；审计统计仍以JSON为准。后续需追踪队列消费入口、对象销毁时序及服务停机同步协议。


## 2026-12-11 本轮续查：普通/延迟消息队列消费端差异

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 读取 `GameSvr/ObjectMonster.cpp`（SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`）及 `GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`），定位两个类的队列消费实现。
- `CMonsterObject::Operate`先消费延迟队列，再消费普通队列；两类消息处理完均直接`delete lpProcessMsg`，未释放`pszData`。但本轮逐项检查的ObjectMonster.cpp内AddProcess/AddDelayProcess调用均传入NULL载荷，故尚不能据此断言当前怪物路径必然泄漏；需继续核验跨文件是否存在向怪物对象投递带载荷消息。
- `CPlayerObject::Operate`延迟队列消费同样直接删除消息结构体而未释放`pszData`；当前已检查的延迟消息调用均传NULL。普通队列消费则在统一尾部先`delete[] pszData`再删除消息结构体，具备载荷清理。
- 两类Operate对未到期延迟消息采用PopQ后重新PushQ，处理当前快照数量；到期消息进入switch后删除。普通队列按快照数量消费。此为当前实现的调度顺序证据。
- 因此需修正此前泛化表述：队列析构和延迟消费都存在“不释放pszData”的代码路径，但只有确认对应消息实际携带非NULL pszData时才构成可触发泄漏；普通玩家消息消费路径已经有显式释放。
- 本轮新增的是ObjectEngine既读文件的跨文件深入分析，不增加完整文件阅读数；审计JSON统计保持425 read、422 understood、3 read-not-understood、70 pending。服务端全量逐文件任务仍未启动。


## 2026-12-11 本轮续查：队列入队失败的所有权边界

- 固定源码版本仍为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 复核 `LegendOfMir2_Server/Def/_OrzEx/queue.h`（SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`）：`CQueue<T>::Enqueue`只是返回`CList<T>::Insert(pData)`的结果。
- 复核 `LegendOfMir2_Server/Def/_OrzEx/list.h`（SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`）：`CList::Insert`在创建链表节点失败时返回false，尚未把pData交给链表；成功时才将pData保存到节点并返回true。
- 与`ObjectEngine.cpp`的`AddProcess/AddDelayProcess`结合：调用`m_ProcessQ.PushQ((BYTE*)lpProcessMsg)`或延迟队列PushQ后没有检查返回值，也没有失败回滚。若链表节点分配失败，消息结构体及其可能拥有的pszData都留在调用方之外、队列之外，构成明确的条件性泄漏路径（触发前提是节点分配失败）。
- 该结论比“队列插入失败未处理”的初步判断更具体：失败点是链表节点分配；失败时队列并未取得消息指针所有权。仍需注意旧版编译环境对new失败行为的配置，当前仅按源码中的NULL检查路径记录。
- 本轮仍是已读容器源码与ObjectEngine的跨文件理解，不增加常规审计文件数。服务端全量逐文件阅读尚未启动。


## 2026-12-11 本轮续查：玩家聊天载荷与队列回收路径

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 复核 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）1071–1132行：AddProcess在Ghost状态下仍先分配消息对象，随后跳过入队且没有delete；AddDelayProcess不检查Ghost，但两者都不检查PushQ返回值。字符串载荷用独立new char[]复制，入队失败时无回滚。
- 复核 `GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）580–596行：Whisper构造szChatMsg并向目标玩家AddProcess传入非NULL载荷。玩家普通队列Operate消费后在统一清理段释放pszData，因此正常消费路径具备释放。
- 复核 `GameSvr/ProcessUserHuman.cpp`（SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`）35–55行：地图范围系统消息向玩家AddProcess传入pszSaying；同样进入玩家普通队列。ProcessUserHuman主循环在PLAYGAME模式调用UserInfo::Operate，继续进入PlayerObject::Operate。
- 复核Player延迟队列（ObjectPlayer.cpp约2154–2260行）：未到期消息PopQ后PushQ，失败未处理；到期消息直接delete结构体，不释放pszData。已知当前延迟消息投递点多传NULL，但尚未完成仓库级穷尽。
- 复核Monster队列（ObjectMonster.cpp约891–970行）：延迟消息和普通消息均直接delete结构体，延迟未到期时重新PushQ且不检查返回值。仍需全仓库查找是否有非NULL载荷投递给Monster对象。
- 重要风险边界：普通玩家消息确有非NULL载荷，但对应普通队列消费会释放；不能将其误报为正常消费泄漏。队列残留析构、Ghost状态AddProcess、入队失败和延迟重新入队失败是不同路径，分别记录。
- 本轮只做已读大文件的专项跨文件分析，没有增加首次完整阅读文件数；审计JSON仍是2026-12-11T00:45:00Z版本，正式统计保持425 read、422 understood、3 read-not-understood、70 pending。服务端全量逐文件任务尚未启动。


## 2026-12-11 本轮续查：玩家聊天载荷与队列回收路径

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 复核 `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）1071–1132行：普通消息在Ghost状态下仍先分配`_TPROCESSMSG`，随后整个分支不入队也不delete，确认存在Ghost条件下的消息结构体泄漏；延迟消息路径不受该Ghost判断。
- 同一位置确认普通与延迟消息都在复制非空`pszData`后直接调用PushQ，未检查返回值。结合此前Queue/List源码，节点分配失败时队列不接管消息指针，调用端也不回收，形成条件性泄漏。
- 复核 `ObjectPlayer.cpp` 580–596行：Whisper构造聊天字符串并以非NULL载荷投递给目标玩家普通队列；`ProcessUserHuman.cpp` 49行也向玩家普通队列投递系统消息字符串。玩家普通队列消费路径（约3198–3205行）统一释放`pszData`，所以这两类已确认的非空载荷不会因正常消费而泄漏。
- 复核 `ObjectPlayer.cpp` 2118–2260行：玩家延迟队列消息到期后直接delete结构体，没有释放`pszData`；本段可见延迟消息分支中生成的后续消息均传NULL。延迟消息重排时PushQ失败也没有回滚处理。
- 复核 `ObjectMonster.cpp` 891–970行：怪物延迟队列到期后直接delete结构体；普通队列消费区亦需继续核对其统一删除尾段及跨文件非空载荷投递点。本轮未据局部片段推断所有怪物消息都无载荷。
- 本轮是已读文件的跨文件/路径深化，不增加审计JSON中的完整阅读数。仍需完成全仓库AddProcess/AddDelayProcess投递点盘点、队列残留消息析构与线程停机屏障核验。


## 2026-12-11 本轮续查：Ghost消息泄漏路径可达性边界

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 对ObjectEngine.cpp、ObjectPlayer.cpp、ObjectMonster.cpp、ProcessUserHuman.cpp、UserInfo.cpp全文检索`MakeGhost`及`m_fIsGhost =`：CCharObject构造时初始化FALSE；ObjectEngine.cpp的MakeGhost在死亡超过3分钟路径置TRUE；ObjectMonster.cpp的KickException、ElfMonster/ElfWarriorMonster死亡后路径也调用MakeGhost。当前检查的这些文件中未找到将其重新置FALSE的赋值点。
- 追踪`MakeGhost -> Disappear -> AddRefMsg`：Disappear从地图移除对象并调用AddRefMsg；AddRefMsg遍历附近对象时，对接收对象先判断`!pCharObject->m_fIsGhost`才调用其AddProcess。因此常见的广播消息投递路径会过滤Ghost接收者，不能据此断言Ghost状态下AddProcess泄漏在常规广播路径必然触发。
- AddProcess本身仍存在“先new消息结构体、再以`!m_fIsGhost`包住初始化/入队、Ghost分支不delete”的确定控制流缺陷；但直接调用者是否能在对象已Ghost时触达，仍需全仓库核验。当前应定为条件性潜在泄漏，不标为已复现。
- 复核UpdateProcess/UpdateDelayProcess：它们从队列取出匹配消息时会先检查并delete[] pszData，再delete消息结构体；这提供了部分队列消息的显式取消清理路径。非匹配消息会重新PushQ，返回值未检查；对象销毁时残留消息仍依赖队列析构，而队列析构不会释放结构体内部pszData。
- AddDelayProcess的已检索调用点主要传NULL载荷（攻击、治疗、显血、透明、召唤等）；玩家私聊/系统广播的非空载荷走普通AddProcess。尚未完成全仓库所有调用目标与实参审计。
- 本轮是已读大文件的可达性与消息清理路径深化，不增加常规审计完整阅读数。服务端全量逐文件任务仍未启动。


## 2026-12-11 本轮续查：服务端目录消息队列投递点盘点

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 通过GitHub Contents API列出`LegendOfMir2_Server/GameSvr`目录全部C/C++源文件及头文件，并对主要剩余实现文件逐个全文检索`AddProcess`/`AddDelayProcess`。本轮覆盖ObjectPlayerAdmin、ObjectPlayerAdminSaid、ObjectPlayerClone、ObjectPlayerSaid、ObjectScripter、ProcessEvents、ProcessLogin、ProcessMerchants、ProcessMonster、ProcessNPC、ConfigDlgFunc、GameSvr、GateInfo、Global、Handler_*、MainWndProc、ObjectEvent、ObjectMerchant、ObjectNPC、ProcessUserMsg、SockMsg_*、ThreadFuncForComm、UserInfo等文件。
- 新确认非空普通消息载荷投递点：
  - `ObjectPlayerAdmin.cpp:23`：物品前缀名称字符串投递到玩家普通队列。
  - `UserInfo.cpp:735,744,751`：客户端CM_SAY、CM_TAKEONITEM/CM_TAKEOFFITEM、CM_EAT/CM_DROPITEM等数据包负载指针传入玩家普通队列；AddProcess复制数据到独立缓冲区，不直接保存网络包指针。
  - 此前已确认`ObjectPlayer.cpp:595`私聊字符串、`ProcessUserHuman.cpp:49`系统消息字符串也走玩家普通队列。
- 上述已找到的非空载荷均进入玩家普通队列；Player普通队列消费尾段有统一`delete[] pszData`，匹配消息取消路径UpdateProcess也会释放载荷。故这些正常消费/取消路径具备载荷回收；仍需单独核验队列节点入队失败、对象析构残留队列消息等异常路径。
- 目录内新增AddProcess调用：`ObjectEvent.cpp:86`向目标对象投递`RM_MAGSTRUCK_MINE`，未传非空载荷。
- 当前已检索到的AddDelayProcess调用点（ObjectEngine、ObjectPlayer、ObjectMonster等）均以NULL作为pszData；这只覆盖已枚举的GameSvr源文件调用点，不外推到仓库其他目录，仍需全仓库复核。
- 本轮是对已读源文件的调用图/参数所有权专项核验，不增加审计JSON完整阅读数。常规统计仍为425 read、422 understood、3 read-not-understood、70 pending；服务端全量逐文件任务未启动。


## 2026-12-11 本轮续查：GameSvr之外服务端目录调用点核验

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。通过Git Trees递归接口确认服务端树共182个C/C++源文件/头文件，目录覆盖AdminCmd、DBSvr、Def、GameGate、GameSvr、LoginGate、LoginSvr、ManConsole、SelGate、Tools、VirtualClient。
- 本轮对GameSvr之外的主要消息处理实现文件全文检索`AddProcess`/`AddDelayProcess`，覆盖AdminCmd/AdminCmd.cpp；DBSvr的GameGateSockMsg、GateCommSockMsg、GlobalUserList、ProcessDBMsg、ProcessGateMsg、ProcessServerMsg、ServerCommSockMsg；GameGate的ClientSockMsg、ServerSockMsg、ThreadFuncForComm、ThreadFuncForMsg；LoginGate的ClientSockMsg、IOCPFunc、ServerSockMsg、ThreadFuncForComm、ThreadFuncForMsg；LoginSvr的AddSvrListFunc、GateCommSockMsg、GateInfo、ServerListProc、ThreadFuncForMsg；SelGate的ClientSockMsg、IOCPFunc、ServerSockMsg、ThreadFuncForComm、ThreadFuncForMsg；VirtualClient的DlgFunc、InitClient、VirtualClient；ManConsole的ConsoleSocket、ManConsole。
- 上述本轮抽查的GameSvr之外文件中未发现`AddProcess`或`AddDelayProcess`调用。由此当前已定位的对象消息队列投递入口仍集中在GameSvr对象逻辑；但这不是对182项所有文件逐项源码阅读，不能宣称整个服务端已完成调用点穷尽。
- 结合上一轮GameSvr目录盘点，当前已识别的非空载荷投递点集中于玩家普通队列，正常消费路径会释放载荷；延迟队列调用点已检索者均传NULL。仍需审查宏/函数指针/别名包装等非字面调用形式，并确认对象销毁时残留队列消息及线程停机同步。
- 本轮只做服务端已读文件的定向全文检索与调用图深化，不更新常规审计JSON，不增加完整阅读文件数。正式统计保持425 read、422 understood、3 read-not-understood、70 pending；服务端全量逐文件任务仍未启动。


## 2026-12-11 本轮续查：队列实际实现与服务停止路径校正

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。重新对照`Def/Queue.h`、`Def/_OrzEx/queue.h`、`list.h`、`syncobj.h`及`GameSvr/MainWndProc.cpp`、`ProcessUserHuman.cpp`。
- 重要校正：当前编译实际使用的`CWHQueue`定义在Queue.h中，继承模板`CQueue<BYTE>`和`CIntLock`；PushQ/PopQ分别Lock/Unlock。Queue.cpp中的环形队列实现属于Queue.h后部注释掉的旧实现，不应将其无锁特征套用到当前实际队列。
- 当前实际队列析构函数调用`ClearAll()`；CList::ClearAll默认`bClearData=true,bDeleteArray=false`，通过CListNode::Clear执行`delete m_pData`，再删除链表节点。因此它会删除队列中残留的消息结构体指针，但不会释放结构体内单独new[]分配的`pszData`。若含非空载荷的消息在队列清空前未被消费/显式取消，载荷泄漏路径成立。
- 当前CWHQueue的PushQ/PopQ有锁，但析构中的ClearAll没有取得同一把锁。对象销毁前必须确保没有并发PushQ/PopQ；源码目前尚未证明所有对象销毁点均等待相关工作线程退出。
- GameSvr停止服务路径：MainWndProc.cpp的Stop命令设置`g_fTerminated=TRUE`，随即调用UnInitializingServer和UnInitAdminCommandList；ProcessUserHuman线程在观察到终止标志后才遍历在线用户、CloseUserHuman并移除列表节点，然后退出。当前可见Stop命令没有等待该线程退出的join/wait操作；还需追查线程创建句柄保存、其他工作线程停止协议及对象队列析构发生时机，才能确认具体竞态/释放次序。
- ProcessUserHuman线程正常循环会遍历用户列表并调用Operate；终止分支CloseUserHuman后移除用户节点。该循环与Gate/登录工作线程对列表的并发修改同步仍是另一条独立风险线。
- 本轮修正先前对旧Queue.cpp环形队列实现的误套用，改以实际编译的模板队列为准。仅推进既读源码理解，不增加审计JSON完整阅读数。正式统计仍为425 read、422 understood、3 read-not-understood、70 pending。


## 2026-12-11 本轮续查：GameSvr工作线程句柄丢失与停服等待

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。在`SockMsg_DBSrv.cpp:276-307`确认DB连接成功后启动线程：先`_beginthreadex(ProcessLogin)`，若成功再依次启动`ProcessUserHuman`、`ProcessMonster`、`ProcessNPC`。
- 线程句柄变量`hThreadForMsg`是该回调内的局部变量，每次创建后被下一次创建覆盖；线程ID也复用同一个局部输出变量。未见这些线程句柄保存到全局集合或关闭/等待。
- `Global.cpp/Global.h`虽声明全局`g_hThreadForComm`，但本轮检索的GameSvr线程创建位置并未把上述四个工作线程句柄赋给它。
- `ProcessLogin`、`ProcessUserHuman`、`ProcessMonster`、`ProcessNPC`均以轮询`g_fTerminated`作为退出条件；这只是协作式退出，不等于主线程已经等待它们完成。
- `MainWndProc.cpp` Stop路径设置终止标志后继续执行`UnInitializingServer`和`UnInitAdminCommandList`；目前可见调用链没有等待上述线程退出的WaitForSingleObject/MultipleObjects。结合线程句柄未保留，当前代码没有可见的确定性join路径。此为高置信度的停服同步缺口；实际破坏取决于线程退出延迟及清理对象与工作线程访问的重叠，尚未动态复现。
- ProcessNPC在线程循环中调用ProcessMerchants、ProcessEvents并遍历多个全局对象列表；ProcessMonster/ProcessUserHuman也持续遍历全局对象/用户状态。因此停服清理与工作线程并行的风险具有明确共享数据触点，而非仅抽象猜测。
- 正式审计统计未变：495总项、425 read、422 understood、3 read-not-understood、70 pending；本轮只深化既读文件，不更新完整阅读状态。


## 2026-12-11 本轮续查：IOCP与Accept线程也采用脱离式启动

- 固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。进一步核对`Def/ServerSockHandler.cpp`。
- `InitThread`通过`_beginthreadex`启动线程，成功后立即`CloseHandle(hThreadForMsg)`并返回TRUE；这只关闭调用方句柄，不会等待线程退出，也不会终止线程。因此AcceptThread路径同样没有保留可等待句柄。
- `InitServerSocket`在IOCP模式下调用`CreateIOCPWorkerThread(1)`，然后调用`InitThread(AcceptThread)`。CreateIOCPWorkerThread按逻辑处理器数量创建ServerWorkerThread，并在每次创建后立即CloseHandle(ThreadHandle)。工作线程仍会运行，但主线程丢失了可直接Wait的句柄。
- 文件声明了`g_hAcceptThread`，但本次检索的ServerSockHandler.cpp中没有将其赋值；InitThread也使用局部句柄并立即关闭。
- 这使得“服务端网络层工作线程没有可见的统一停止/等待句柄管理”从GameSvr四个逻辑线程扩展到IOCP worker与Accept线程。当前仍未找到Stop路径对IOCP投递退出包、关闭完成端口并等待worker结束的配套流程；需继续检查完整worker实现/其他子系统是否有共享定义，不能仅因句柄关闭就断言线程终止。
- 更精确地说：关闭线程句柄本身是合法的脱离式线程管理，不等于线程泄漏；真正问题是后续缺乏可观察的完成等待与有序关闭证据，而服务停止会清理共享数据。
- 本轮再次读取审计JSON：495总项、425 read、422 understood、3 read-not-understood、70 pending；无新完整阅读文件，计数不变。


## 2026-12-11 本轮续查：IOCP worker阻塞唤醒与Accept停服行为

- 固定源码：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。完整读取`GameSvr/SockMsg_GateComm.cpp`（246行）及`MainWndProc.cpp`关闭窗口尾段。
- `ServerWorkerThread`在循环顶部调用`GetQueuedCompletionStatus(..., INFINITE)`，返回后才检查`g_fTerminated`。因此仅设置终止标志不会唤醒正阻塞在完成端口上的worker；本次未在GameSvr停止路径发现`PostQueuedCompletionStatus`退出包或关闭IOCP句柄以唤醒/结束worker。
- `AcceptThread`在循环中先执行阻塞式`WSAAccept(g_ssock,...)`，返回后才检查`g_fTerminated`。菜单Stop路径只设置标志并清理数据，没有关闭监听socket；所以线程若正阻塞Accept，单靠标志不会令它立即返回。窗口WM_CLOSE后才执行`ClearSocket(g_ssock)`，这才可能解除监听阻塞。
- WM_CLOSE顺序是：若服务运行则先调用Stop命令（设置标志并释放服务数据），随后ClearSocket监听socket，再WSACleanup。没有等待AcceptThread/IOCP workers退出的操作；IOCP worker的INFINITE等待也没有显式完成包唤醒。
- 由此可以更具体地确认：Stop菜单与进程退出的线程处理不完整；Stop时AcceptThread可能仍阻塞，IOCP worker可能永久等待完成包；关闭窗口时关闭监听socket只针对Accept路径，不能替代IOCP worker退出通知及join。需在真实运行时验证线程数量/CPU/句柄表现，但静态调用链证据明确。
- 注意：当前`SockMsg_GateComm.cpp`中的AcceptThread和ServerWorkerThread是GameSvr的Gate监听IOCP实现；不能将它们与DB连接后的四个逻辑线程混为一组。
- 正式审计JSON仍为495总项、425 read、422 understood、3 read-not-understood、70 pending；本轮深化既读文件，不提升全量逐文件计数。


## 2026-12-11 01:35 UTC 本轮追加：IOCP/Accept 停止唤醒链复核

- 固定源文件：`LegendOfMir2_Server/Def/ServerSockHandler.cpp` SHA `877461768c7f6c2ae1e554f1529f657b9e0152b0`；`SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`；`MainWndProc.cpp` SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`。
- `ServerWorkerThread` 的循环在每轮开头调用一次 `GetQueuedCompletionStatus(..., INFINITE)`，之后才检查 `g_fTerminated`。因此仅设置终止标志不能唤醒空闲 worker；必须有完成包/端口关闭等事件使阻塞调用返回。当前检查到的 GameSvr Stop 菜单路径只设置标志并调用 `UnInitializingServer`，未见显式 `PostQueuedCompletionStatus` 或关闭 `g_hIOCP`；本轮所读线程文件中也未见退出完成包协议。结论是“静态可见的唤醒/退出闭环缺失”，不是已经运行时证明永久挂死。
- `AcceptThread` 在 `WSAAccept(g_ssock,...)` 阻塞返回后才检查 `g_fTerminated`。Stop菜单路径本身没有调用 `ClearSocket(g_ssock)`；WM_CLOSE路径随后会清监听socket，但仍未见IOCP worker的join/wait。需继续查 `UnInitializingServer`、所有 socket 清理点及服务重启流程。
- 更正上一轮进度表：正式审计JSON当前仍为 495项、read=425、understood=true=422、已读未理解=3、pending=70；`progress.md`旧段落中“理解411”是历史快照，不是当前审计数。审计JSON本轮未修改，故正式计数不变。
- 本轮是既有服务端专项文件的深入核验，不增加客户端逐文件阅读数量，也不启动服务端全量逐文件阅读。
- Android独立复刻可执行度仍为0%，本轮无APK/模拟器截图/移动验收证据。


## 2026-12-11 本轮续查：UnInitializingServer 清理范围确认

- 固定源码 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。重新完整核对 `GameSvr/MainWndProc.cpp::UnInitializingServer`（函数位于文件约121-159行）。
- 函数只释放并置空 `g_pMagicInfo`、`g_pMonGenInfo`、`g_pMonRaceInfo`、`g_pStdItemSpecial`、`g_pStdItemEtc`、`g_pMerchantInfo`、`g_pMoveMapEventInfo` 等数据数组；函数体内没有 `ClearSocket`、`closesocket`、`CloseHandle(g_hIOCP)`、`PostQueuedCompletionStatus` 或线程等待。
- 因此前轮关于 Stop 菜单路径缺少 IOCP 唤醒动作的判断得到加强：Stop调用的UnInitializingServer本身确实是数据释放函数，不承担网络线程关闭/唤醒职责。Stop菜单在设置 `g_fTerminated` 后立即释放上述数组，而逻辑线程及IOCP worker尚无可见join屏障；共享数据并发访问风险有具体释放对象支撑。仍不能仅凭静态代码断言必然UAF，需核实各worker访问这些数组的时点及运行时退出时序。
- 当前在 `ServerSockHandler.cpp` 中找到 `g_hIOCP` 的创建，但所查服务器停止函数及WM_CLOSE片段没有关闭该完成端口；尚未证明全仓库不存在其他间接关闭点，下一步做全树引用清点。
- 正式审计JSON仍为495总项、425 read、422 understood、3 read-not-understood、70 pending；本轮是对已读文件的深入分析，不增加逐文件阅读计数。
- Android无新构建/截图/移动验收证据，可执行度仍为0%。
