# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 本次核验时间（UTC）：2026-12-11
- 统计依据：research/MIR2-reading-audit.json（495项文件记录）
- 常规完整阅读：425/495（85.86%）
- 常规理解完成：422/495（85.25%）
- C/C++文件：完整阅读347/347；理解完成344/347
- 未读70项：均为IDE状态/编译缓存、图标图片、可执行文件/目标文件及Patch.lst等非源码辅助文件。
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


## 本轮补充核验：线程启动条件与怪物循环实际内容

重新读取固定提交 `SockMsg_DBSrv.cpp` 第278-350行、`ProcessMonster.cpp` 第118-214行、`ProcessUserHuman.cpp` 第1-90行及相关循环：

1. `FD_CONNECT`成功后，只有`ProcessLogin`的`_beginthreadex`返回句柄被作为if条件检查；`ProcessUserHuman`、`ProcessMonster`、`ProcessNPC`三次创建没有分别检查返回值。随后不论后三个线程是否成功创建，代码都会继续初始化游戏监听Socket并显示Ready。因此“启动调用存在”已确认，但“每个处理线程必然成功启动”不成立。
2. 四次创建共用局部`hThreadForMsg`，后续返回值覆盖前值；函数离开后没有保存线程句柄用于等待。此处也未看到关闭句柄。
3. `ProcessMonster.cpp`的怪物重生代码整体处于块注释中（`/* Generate Monster ... */`），当前有效循环执行的是怪物AI遍历、`Operate()`及Ghost超时删除；不能把注释中的`RegenMonster()`路径当作当前运行逻辑。
4. 当前有效怪物AI循环按`for (int i = 0; i < g_nNumOfMonGenInfo + 1; i++)`访问`g_pMonGenInfo[i]`。是否存在越界取决于`g_nNumOfMonGenInfo`的计数语义和数组分配长度；本轮GitHub代码搜索没有返回定义/分配命中，故暂记为待核验边界疑点，不定性为越界缺陷。
5. `FD_CLOSE`分支仅关闭数据库Socket、置为INVALID_SOCKET并记录断开日志；该分支本身不设置重连定时器，也不重启处理线程。失败的`FD_CONNECT`分支才设置10秒重连定时器。完整重连状态机仍需追踪`OnTimerProc`及连接初始化路径。
6. 本轮没有执行构建或动态测试；常规整文件审计计数保持424/495完整阅读、422/495理解完成，三个超大文件专项进度不变。


## 本轮新增：数据库重连入口与初始化时序

固定源码版本核对 `ThreadFuncForComm.cpp`、`MainWndProc.cpp`、`Global.h`：

1. `OnTimerProc()`只处理`_ID_TIMER_CONNECTSERVER`。定时器触发且`g_csock == INVALID_SOCKET`时，重新读取DB服务器IP/端口并调用`ConnectToServer()`。
2. `FD_CONNECT`成功后会`KillTimer(..._ID_TIMER_CONNECTSERVER)`，再尝试启动处理线程；`FD_CONNECT`失败则关闭socket、置为`INVALID_SOCKET`并设置10秒重连定时器。
3. `FD_CLOSE`分支只关闭socket、置无效并写日志，没有在该分支直接设置重连定时器。因此“连接失败重试”路径存在，“已建立连接后断开自动重连”在当前分支未见直接安排；仍需确认其他事件/窗口流程是否补上。
4. `InitializingServer()`加载地图后调用`ConnectToServer()`。停服命令则直接设置`g_fTerminated=TRUE`并释放多个全局数据数组；初始化线程句柄没有被保存或等待。若用户在初始化线程尚未完成时停止服务，初始化线程仍可能继续加载数据并发起连接，形成另一条待验证的启动/停止竞态。
5. `Global.h`确认`g_pMonGenInfo`和`g_nNumOfMonGenInfo`为全局指针/计数；但本轮GitHub搜索未定位`InitMonsterGenInfo()`定义及分配语句，因此`ProcessMonster`循环上界`< g_nNumOfMonGenInfo + 1`是否匹配实际分配长度仍未定论。
6. 本轮未执行Android构建或动态测试；常规审计数维持424/495完整阅读、422/495理解完成；三份超大文件完整阅读行数维持6295、3344、3211，深入理解未完成。


## 本轮新增：怪物生成数组边界疑点已闭环

在固定源码提交的 `LegendOfMir2_Server/GameSvr/Handler_CommonDB.cpp` 找到此前缺失的 `InitMonsterGenInfo()` 定义（约175-225行）：

1. 先从数据库执行`SELECT COUNT(*) AS FLD_COUNT FROM TBL_MONGEN`，将记录数写入`g_nNumOfMonGenInfo`。
2. 分配语句是`new CMonsterGenInfo[g_nNumOfMonGenInfo + 1]`。
3. 数据填充循环只初始化索引`0 .. g_nNumOfMonGenInfo-1`。
4. `ProcessMonster()`的有效AI循环是`i < g_nNumOfMonGenInfo + 1`，访问索引`0 .. g_nNumOfMonGenInfo`。
5. 因此，就数组容量与循环上界而言，额外的第`g_nNumOfMonGenInfo`项有明确分配空间，之前提出的`+1`越界疑点可解除；但额外项是否依赖`CMonsterGenInfo`默认构造/哨兵语义，需要继续核对该类型构造函数及其列表成员初始化。此结论仅解决容量边界，不代表怪物生成逻辑正确。
6. 若数据库COUNT查询失败，计数保持初始值0，仍会分配1项；之后AI循环仍会访问第0项。该项是否安全同样取决于类型构造初始化，列为待查。
7. 本轮整文件阅读统计不变；没有Android构建或实机验收。


## 本轮新增：怪物生成哨兵元素的初始化语义

继续核对固定主源码提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`：

- `Tables.h` 中 `CMonsterGenInfo` 没有显式构造函数；它包含普通数值/字符字段，以及 `CWHList<CMonsterObject*> xMonsterObjList`。
- `new CMonsterGenInfo[count + 1]` 会对元素执行默认初始化；隐式默认构造会构造其 `CWHList` 成员，但类内普通标量/字符数组字段没有显式初始化。
- `Def/List.h` 的 `CWHList<T>::CWHList()` 明确将head/tail置NULL、count置0。因此额外第count项的 `xMonsterObjList.GetCount()` 当前可安全得到0；`ProcessMonster()`有效AI循环在该哨兵项上只读取该列表的GetCount/GetHead等成员，并不会在此路径读取未初始化的坐标、地图名或怪物索引。
- 原怪物重生代码整体位于块注释中，当前不执行，所以额外项不会经该注释代码读取未初始化的生成字段。
- 若将来启用重生代码，原循环索引逻辑只在`0 .. count-1`间轮转；仍需单独审查重生启用后的初始化与边界。数据库COUNT查询失败时count可能保持0，分配一个哨兵元素，当前有效AI循环访问该元素的空列表；该路径从列表初始化角度看是安全的，但数据库连接/recordset失败处理仍需另查。

本轮未增加整文件完整阅读数；未进行Android构建或实机验收。


## 本轮新增：DB连接断开后的重连路径核验

固定源码提交：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新对照 `SockMsg_DBSrv.cpp`、`ThreadFuncForComm.cpp`、`MainWndProc.cpp` 的完整相关分支：

1. 初次启动由 `InitializingServer()` 调用 `ConnectToServer()`，注册 `FD_CONNECT|FD_READ|FD_CLOSE`。
2. `FD_CONNECT`失败分支关闭客户端Socket、设为`INVALID_SOCKET`，并设置`_ID_TIMER_CONNECTSERVER`，间隔10000ms。
3. 定时器回调检查Socket为`INVALID_SOCKET`后，读取注册表DB地址并再次调用`ConnectToServer()`。
4. `FD_CONNECT`成功分支会取消该重连timer。
5. **已建立连接随后收到`FD_CLOSE`时，代码只关闭Socket、设为`INVALID_SOCKET`并记录断线日志；该分支没有设置重连timer。** 在本次核对的这些源码路径中，没有看到其他事件为这次FD_CLOSE补设timer。因此当前可确认：连接建立后的断线，不会由这个FD_CLOSE分支自身触发自动重连；若无其他外部调用补设timer，连接将停留在无效Socket状态。
6. `FD_CONNECT`成功后每次都会进入四个处理线程创建代码。当前没有已核实的成功路径防重入标志或线程存活检查；但尚未证明Windows消息流程会对同一连接重复派发成功事件，因此“重复启动”仍是待验证风险，不写成已发生。
7. 初始化线程句柄仅存于局部变量，函数返回前没有等待；停止服务立即释放全局数据，没有等待初始化线程或四个处理线程退出。此为代码可见的生命周期缺口，竞态尚未动态复现。

本轮没有新增整文件完整阅读；没有Android构建、模拟器截图或实机移动测试。


## 本轮新增：连接函数自身的失败返回值未被调用方处理

继续检查 `LegendOfMir2_Server/Def/ServerSockHandler.cpp` 的 `ConnectToServer()`，并对照两处调用方（`MainWndProc.cpp::InitializingServer()`、`ThreadFuncForComm.cpp::OnTimerProc()`）：

1. `ConnectToServer()`在创建Socket、注册`WSAAsyncSelect`失败，或`connect()`遇到非`WSAEWOULDBLOCK`错误时，会返回FALSE。
2. 初次连接和10秒重试定时器中的调用均没有检查这个BOOL返回值。
3. 因此，若连接函数在本地立即失败、没有产生后续`FD_CONNECT`通知，调用方不会据返回值安排下一次重试；而重试定时器触发后也不会自动续设下一轮timer。此为代码路径可见的额外重试缺口。实际是否触发取决于具体socket/网络错误，尚未动态复现。
4. `ConnectToServer()`若`WSAAsyncSelect`失败，会直接返回FALSE，但当前函数没有在该分支关闭刚创建的Socket并复位为`INVALID_SOCKET`；这会留下一个已创建但未成功注册事件的Socket句柄状态。由于调用方忽略返回值，后续timer检查`g_csock == INVALID_SOCKET`时也不会尝试重连。该句柄状态风险已由函数控制流确认，未动态复现。
5. 已读`FD_CLOSE`分支依旧只关闭Socket、置无效、记日志；没有安排timer。初次连接失败（有FD_CONNECT错误通知）与连接函数同步失败（无通知）是两条不同路径，不应混为一谈。

本轮仍未完成新的整文件阅读；未执行Windows服务端动态网络故障测试，也没有Android构建或实机验收。


## 本轮新增：游戏服务监听Socket初始化失败未被检查

在固定源码版本中对照 `Def/ServerSockHandler.cpp::InitServerSocket()` 与 `GameSvr/SockMsg_DBSrv.cpp::FD_CONNECT` 成功分支：

1. DB连接成功后，GameSvr调用`InitServerSocket(g_ssock,...)`，但没有检查BOOL返回值。
2. 紧接着无条件记录`IDS_STARTSERVICE`并将状态栏显示为`Ready`。因此监听Socket即使初始化失败，界面仍可能报告Ready。
3. `InitServerSocket()`在`bind()`、`listen()`、`WSAAsyncSelect()`失败时直接返回FALSE；这些失败分支没有统一关闭刚创建的Socket，也没有把引用参数`s`恢复为`INVALID_SOCKET`。这会留下失败的Socket句柄状态；若再次调用，函数因`s != INVALID_SOCKET`而直接返回FALSE，形成无法通过该函数自行重试的状态。
4. 当前配置分支下还会调用`CreateIOCPWorkerThread(1)`，但其返回值未检查；之后`InitThread(AcceptThread)`结果有检查。该IOCP worker初始化失败的影响还需追踪实现及调用者。
5. 这与前轮发现的DB客户端连接重连问题不同：本项是游戏服务器对外监听Socket的初始化失败被忽略，以及Ready状态可能误报。尚未动态注入bind/listen失败验证。

本轮再次核对线程退出循环：`ProcessUserHuman`、`ProcessNPC`、`ProcessMonster`均有终止标志检查（具体检查粒度与每轮内部操作仍需分析）；本轮未完成线程等待/句柄管理修复，也未做Android构建或实机验收。


## 本轮新增：IOCP worker 创建失败的部分初始化状态

继续读取`Def/ServerSockHandler.cpp::CreateIOCPWorkerThread()`及其GameSvr调用点，确认上一轮的待查项：

1. `CreateIOCPWorkerThread(1)`先创建IOCP端口，再按`dwNumberOfProcessors * nThread`循环创建worker线程。
2. 任意一次`_beginthreadex(ServerWorkerThread)`失败时，函数立即返回`-1`；此前已经成功创建的worker线程仍在运行，函数没有回滚已创建线程，也没有关闭IOCP端口。
3. `InitServerSocket()`调用该函数时完全忽略返回值，随后继续执行`InitThread(AcceptThread)`。因此worker线程创建部分失败时，Accept线程仍可能启动，监听初始化函数也可能最终返回TRUE；服务端随后照常显示Ready。
4. `InitThread(AcceptThread)`自身只在线程创建失败时返回FALSE；线程句柄成功后立即`CloseHandle`，不保存供后续等待。关闭句柄不终止线程。
5. 另外，`InitServerSocket()`没有检查`socket()/WSASocketA()`是否返回`INVALID_SOCKET`，而是继续执行bind/listen等操作；错误会在后续调用中表现，错误处理不够分层。
6. 本轮确认的是初始化失败控制流和部分启动状态风险；未进行线程创建故障注入或Windows运行时验证。

线程管理相关旁证：`OnCommand(IDM_STARTSERVICE)`启动`InitializingServer`时把线程句柄保存在局部变量后没有关闭或等待；`IDM_STOPSERVICE`设置终止标志后立即调用`UnInitializingServer()`和`UnInitAdminCommandList()`。这继续支持停服与仍在运行的初始化/worker线程之间存在条件性竞态，但尚未动态复现。


## 本轮新增：IOCP worker 与 Accept 线程的停服唤醒缺口

依据固定版本的`GameSvr/SockMsg_GateComm.cpp`、`Def/ServerSockHandler.cpp`、`GameSvr/MainWndProc.cpp`：

1. `ServerWorkerThread()`调用`GetQueuedCompletionStatus(..., INFINITE)`。只有该调用返回后才检查`g_fTerminated`。当前核对的停服路径只设置终止标志并调用`UnInitializingServer()`、`UnInitAdminCommandList()`，未见向IOCP投递退出完成包或关闭IOCP以唤醒worker。因此worker在无完成包时可能无限阻塞，无法及时观察终止标志。
2. `AcceptThread()`阻塞在`WSAAccept(g_ssock,...)`，同样是在accept返回后才检查`g_fTerminated`。当前停服路径没有关闭/清理`g_ssock`，也没有其他已核对的唤醒动作；因此无新连接时Accept线程可能持续阻塞。
3. `InitThread(AcceptThread)`成功后立即`CloseHandle`，没有保存线程句柄用于停服等待。文件虽声明全局`g_hAcceptThread`，但当前实现实际通过`InitThread`创建线程，未将该句柄保存到该全局变量。
4. `CreateIOCPWorkerThread()`创建的每个worker句柄也立即关闭，且没有保存线程句柄供停服等待。
5. 由此，停服时的风险不只是“没有WaitForSingleObject”：当前退出条件可能根本无法及时被阻塞线程观察。由于`UnInitializingServer()`会释放全局数据，若网络worker仍处理完成包，存在并发访问已释放全局数据的条件性风险。
6. 本轮证据支持“阻塞线程缺少明确唤醒/等待路径”；尚未运行Windows停服动态测试，不能宣称已复现线程永久挂起或UAF。

Android方面本轮没有构建、截图或移动测试；常规阅读审计与三个超大文件专项行数没有变化。


## 本轮新增：Gate 接入失败与 IOCP 完成状态检查缺口

根据固定提交的`GameSvr/SockMsg_GateComm.cpp`：

1. `AcceptThread()`调用`WSAAccept(g_ssock,...)`后，没有检查返回值是否为`INVALID_SOCKET`，而是无条件分配`CGateInfo`并把该返回值赋给`m_sock`。
2. 随后无条件调用`CreateIoCompletionPort((HANDLE)m_sock,...)`，其返回值也未检查；若Gate列表节点添加成功，继续设置socket选项并调用`Recv()`。
3. 因此accept失败可能被当成一个Gate对象继续初始化，后续无效socket关联/收发错误处理存在缺口。失败时是否一定进入列表取决于内存分配与节点添加成功，不能说必然。
4. `ServerWorkerThread()`调用`GetQueuedCompletionStatus(..., INFINITE)`后没有检查BOOL返回值，直接检查终止标志、完成字节数，并在接收/发送分支使用`lpOverlapped`及`pGateInfo`。当API因非正常完成而返回FALSE时，`lpOverlapped`可能为NULL；当前代码没有先区分失败完成包与正常完成包，存在空指针解引用风险。需进一步确认每种失败条件及pGateInfo值，尚未动态复现。
5. `AcceptThread()`在`WSAAccept`返回后才检查`g_fTerminated`，故之前发现的阻塞唤醒缺口仍成立。
6. `CGateInfo::Recv()`设置OVERLAPPED接收标志、缓冲区长度与偏移，然后直接调用`WSARecv()`；调用方初始接收时未检查返回值，worker后续重投递接收时仅在SOCKET_ERROR且错误码不是ERROR_IO_PENDING时记日志，不关闭Gate或回收会话。该错误恢复路径还需继续检查。

本轮没有完成整文件阅读，也没有Windows网络故障注入；Android构建、截图及实机移动验收均未执行。


## 本轮新增：Gate 异步收发与帧长校验

固定版本的`GameSvr/GateInfo.cpp`和`GameSvr/SockMsg_GateComm.cpp`进一步核对：

1. `CGateInfo::Recv()`将`DATA_BUFSIZE - bufLen`作为接收长度，缓冲区指针偏移为`Buffer + bufLen`，并将同一`OverlappedEx[0]`作为异步OVERLAPPED。调用方需要确保单一接收操作未完成前不重复投递；当前worker处理完RECV完成包后才再次调用Recv，主路径符合这一顺序。
2. `HasCompletionPacket()`在收到完整消息头后直接信任网络消息的`nLength`，只判断当前缓冲区长度是否达到`sizeof(header)+nLength`，没有看到对`nLength`相对`DATA_BUFSIZE`的上限检查。若对端声明超过缓冲区可容纳范围的长度，帧无法被提取，接收缓冲区可能被耗尽，协议解析进入停滞；这是拒绝服务/解析状态风险，不是已复现崩溃。
3. `ExtractPacket()`按消息头中的`nLength`计算packetLen，再复制并压缩剩余缓冲区。其安全性依赖`HasCompletionPacket()`先确认bufLen足够；但前者未校验协议长度上限，无法保证超大长度报文能恢复处理。
4. `Recv()`调用`WSARecv()`后直接返回结果。worker对重投递接收仅记录非`ERROR_IO_PENDING`错误，没有在该分支关闭socket、移除Gate节点或释放Gate对象；初始接收调用也未检查返回值。故接收失败的会话回收路径未闭环。
5. `CGateInfo::Send()`存在一个待核查候选：函数内部声明`int nRet = WSASend(...)`遮蔽外层`nRet`，外层函数最终仍返回初始值0；且在调用后无条件置`m_fDoSending=TRUE`。但当前代码检索未能可靠确认该函数是否有实际调用点，因此暂列为局部实现缺陷候选，不把它认定为活跃运行路径。
6. `ServerWorkerThread()`的发送完成分支中，重置`m_fDoSending=FALSE`及继续发送队列的代码处于注释块内；但是否影响实际发送流程，仍需先确认当前活跃发送入口，不能仅凭此断言队列永久堵塞。

本轮没有完成整文件阅读；常规阅读与三个超大文件专项统计不变。没有Windows网络故障注入、Android APK构建或实机验收。


## 2026-12-11 17:10 UTC 审计队列纠偏与角色选择/AVI链复核

本轮重新按审计JSON的真实状态逐项核对，而不是照搬旧的next-batch列表：

- 固定源码基线仍为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
- 审计总条目495；状态read为425，understood=true为422。
- 按源码/代码类扩展名（CPP、H、RC、SQL等）筛选，共395项；395项均为read，其中392项understood=true。
- 3项已全文阅读但尚未完成深入理解：`WHDXGraphic.cpp`、`ObjectEngine.cpp`、`ObjectPlayer.cpp`。
- 剩余70项pending全部是非源码/构建或资源类文件（ICO/BMP/CUR、APS、NCB/OPT/PLG/SUO、positions、SCC、EXE/OBJ等）。因此旧的`next-batch.json`把已读的角色选择文件重新列为待读，是过期队列，不应再据此重复计数。

本轮重新读取并核对AVI与角色选择目录的文件内容和SHA。没有新增常规完整阅读数量；以下是新增的语义核验结论：

1. `CBackGround::Render/SetRenderState`构成独立的背景状态机：角色选择静态背景、创建角色AVI进入、创建角色静态背景、AVI退出、开始游戏AVI；创建角色使用`CreateChr.avi`，进入游戏使用`StartGame.avi`。这些是背景转场动画，不应误认为十帧石门资源。
2. `CCharacterProcess::RenderScene`把角色选择控件状态11/12分别映射到创建角色/开始游戏转场；背景AVI结束后才切换流程，开始游戏转场完成后调用`SetNextProc`加载`GameProc`。
3. 当前有效创建角色鼠标抬起路径存在功能断裂：原先按职业按钮、读取角色名、发送创建角色请求的代码被整段注释；活动分支不论点击位置都将流程设为`PRG_CREA_TO_SEL`并播放退出动画。故这份固定源码快照中的创建角色交互不能视为可用实现。
4. `CCreateChr`的按钮抬起/鼠标移动处理目前是空实现或注释旧逻辑；Render只按当前职业/性别索引绘制预览角色。
5. 角色列表消息链仍有此前已记录的协议不匹配：客户端活动解析路径按斜线文本解析角色字段，服务端DBSvr返回固定结构数组；GameGate只转发payload，没有看到格式转换。此问题不因本轮复读而改变状态。
6. AVI播放核心由Video-for-Windows解码器、DirectDraw系统内存Surface和可选DirectSound缓冲组成；ReadDatas按帧率推进，ReadFrame解码帧，DrawBuffer处理倒序扫描行复制，Draw/DrawFast将Surface贴到BackBuffer。反向播放初始索引设置为`m_nFrames`，而ReadFrame只在`Frame < m_nFrames`时解码，初始首帧请求会被跳过，需在真实AVI播放/调用点验证可见影响。
7. AVI错误路径仍有待核验点：Create对格式尺寸/帧率/读取结果的校验不足；多处失败直接返回但对象已部分初始化；析构函数本身不调用ReleaseAvi，依赖外层显式释放；临界区初始化与销毁依赖调用时序。均为静态路径观察，未做运行时复现。

本轮没有Android APK构建、模拟器截图、石门十帧动画验证或摇杆移动测试。Android验收状态不变。


## 2026-12-11 17:12 UTC WHDXGraphic.cpp 专项复核：压缩像素绘制与表面呈现

本轮重新读取固定源码快照 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 中 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`，文件SHA为`4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，共6295行。此次是对已全文阅读的大文件做专项语义深化，不增加常规阅读文件数。

### A. 绘制数据格式（已由多个绘制入口交叉确认）

- 压缩图像数据按行组织：每行先读取一个WORD行数据长度，随后遍历该行命令流；行结束后跳过行分隔/长度字并定位下一行。
- `0xC0`：透明跳过段，后接WORD像素数；只推进当前行横向游标，不写目标像素。
- `0xC1`：普通像素段，后接WORD像素数，再跟随该数量的原始像素WORD。
- `0xC2` / `0xC3`：两类选色/染色像素段，后接WORD像素数和源像素WORD；按调用参数的两种目标颜色与像素通道比例进行着色。
- 同一命令语义在`DrawWithImageForComp`、`DrawWithImageForCompMemToMem`、`DrawWithABlendCompDataWithBackBuffer`、`DrawWithABlendCompDataWithLightedColor`及阴影绘制路径中反复出现。由此可以把它作为Android端压缩帧解码器的核心兼容格式，而不是把资源先转成普通透明PNG再丢失染色语义。

### B. 裁剪与内存布局

- 目标Surface通过`Lock`取得`lpSurface`，目标行步长使用`lPitch >> 1`个WORD，而不是简单假设pitch等于画面宽度。
- 内存目标缓冲区路径使用调用方给定的`nDstXSize`作为行跨度；这与DirectDraw Surface路径必须区分。
- 图像源游标按每行长度跳过被顶部裁掉的压缩行，再解析可见行；水平裁剪时仍需解析run长度并跳过不可见像素，不能直接按矩形裁剪源字节块。
- `DrawWithImage`的普通非压缩路径把WORD值0当透明；压缩路径则通过C0透明run表达透明区域。Android实现需要区分这两种输入布局。

### C. 绘制效果语义

- C2/C3并非普通透明色键，而是两个独立可配置的颜色映射/染色run。
- `DrawWithABlendCompDataWithBackBuffer`在解码run时同时读取背景像素并按`bOpa`做通道插值；公式等价于源颜色与背景颜色的百分比混合。调用时的参数含义必须保留，不能把bOpa简单当成“源alpha”而不确认约定。
- `DrawWithShadowABlend`复用压缩run语义，但按阴影类型49/50改变目标投影位置/行采样；类型48直接不绘制。阴影不是单独的普通精灵贴图。

### D. DirectDraw生命周期与呈现

- 窗口模式建立Primary FrontBuffer + Offscreen BackBuffer；全屏分支创建带一个BackBuffer的Flip Complex Surface，但`Present()`当前实际代码统一使用FrontBuffer.Blt(BackBuffer)，Flip分支已注释。
- `Present()`遇到`DDERR_SURFACELOST`只调用Front/Back Surface的`Restore()`，随后循环重试；单独的`RestoreSurfaces()`调用`RestoreAllSurfaces()`。纹理资源恢复还依赖其他纹理管理代码，不能认为恢复BackBuffer就自动恢复全部纹理。
- `ResetDXG()`先销毁旧图形对象再重建，Alt+Enter路径另外执行纹理Invalidate/Destroy/Restore；Android不应照搬DirectDraw对象模型，但必须复刻“设备丢失后重建目标Surface并重新上传纹理”的生命周期思想。

### E. 待核验缺陷候选（暂不升级为已复现缺陷）

- 多个绘制入口忽略`Lock()`的HRESULT，只检查`lpSurface`；错误路径的锁定状态和资源恢复行为需要结合DirectDraw实现验证。
- `DrawWithABlendForIntersectCompData()`分别按源/目标交集尺寸分配两个暂存数组，但后续双重循环的边界主要采用源交集尺寸，同时以目标交集宽度计算目标索引；如果调用方允许源/目标裁剪交集尺寸不同，可能出现目标暂存数组越界或错位。需要核对所有调用点是否严格保证两侧交集同尺寸，再定性。
- 压缩run解析普遍信任资源内的行长度、run长度及源缓冲区大小，没有在这些热路径中看到显式的剩余字数/行宽上限检查。正常客户端资源或许保证格式正确，但Android读取用户本地资源时应在解码器边界增加长度、run累计宽度和缓冲区剩余量校验，防止损坏资源导致越界读取/写入。

### F. Android复刻的直接落地顺序

1. 先实现纯CPU的逐行RLE解码器，输出带透明信息和C2/C3染色标记的中间像素/命令表示。
2. 以原版规则实现裁剪、颜色映射、混合和阴影投影，并用固定小样本做逐像素对照。
3. 将目标缓冲区抽象为显式stride的RGBA8888或RGB565 surface；禁止假设stride等于width。
4. 再接入地图、角色动作帧和UI精灵；最后做GPU纹理缓存与设备重建。
5. 资源解码器必须做输入边界校验，避免将原版代码中对可信资源的隐式假设原样带入移动端。

本轮只完成源码静态语义核验；未做Windows动态运行、原资源逐像素差分、Android构建或设备截图。因此不更新395/395阅读和392/395理解统计，也不更新Android验收状态。


## 2026-12-11 17:15 UTC ObjectEngine.cpp × Handler_Map.cpp：移动/占格/碰撞链深化

本轮固定基线仍为 `legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。重新读取 `GameSvr/ObjectEngine.cpp` 中移动相关函数（WalkNextPos、WalkTo、RunTo、WalkXY、RunXY、GetNextPosition、GetAvailablePosition），并读取 `GameSvr/Handler_Map.cpp` 中地图占格实现（CanMove、CheckDoorEvent、MoveToMovingObject、RemoveObject、AddNewObject）。本轮为已读大文件专项理解深化，不增加常规完整阅读文件数。

### A. 移动请求与坐标推进

- 八方向步行由`WalkNextPos`计算单格目标，`WalkTo`将坐标交给`WalkXY`。
- `WalkXY`先调用`CheckDoorEvent`；若返回`_DOOR_OPEN`，向引用消息队列添加`RM_DOOROPEN`，随后再检查目标格`CanMove`，成功后调用`MoveToMovingObject`，发布`RM_WALK`，更新服务端坐标/朝向，并扣减`m_dwHealthTick` 20。
- 跑步`RunTo`按方向逐格推进临时坐标，普通角色检查2格，骑马角色检查3格；每个中间格均调用`CanMove`，任一格不可走即拒绝整次跑步。全部通过后才调用`RunXY`一次性把对象占格移动到终点，发送`RM_RUN`并更新坐标/朝向；另扣减Health/Spell tick并减少每周期恢复计数。
- 因此服务端的Run不是逐格发多个Walk消息，而是逐格预检、一次终点占格提交。Android客户端摇杆应持续发方向/跑步意图，但服务端最终位置仍应以服务端消息为准，客户端本地平滑应做预测与校正而非自行决定碰撞结果。

### B. 地图可行走与动态占格规则

- `CMirMap::CanMove`先由`GetMapCellInfo`取得格子；只有地图静态标志`m_chFlag & 0x01`成立才可走。
- 对格子对象列表，若存在`OS_MOVINGOBJECT`，且角色指针有效、未死亡、非监察对象、非隐藏模式，则默认`fFlag=FALSE`时阻止通行；死亡、监察或隐藏角色不会按普通活体占格阻挡。该规则意味着“地图静态可走”与“动态角色占格”是两个判定层。
- `CheckDoorEvent`通过`m_sLightNEvent`位域识别门事件，提取事件编号；若附带地图切换事件，返回前/后向地图移动标志，否则返回`_DOOR_OPEN`。WalkXY仅在普通开门标志时广播`RM_DOOROPEN`，不能把所有门事件都等同于单纯开门。

### C. 发现的移动提交风险（静态证据）

- `MoveToMovingObject`的活跃实现先从原格`RemoveObject`，再向目标格`AddNewObject`；若目标添加失败，它只返回FALSE，没有把对象恢复到原格。此时调用方只有在返回TRUE时才更新`m_nCurrX/Y`，因此存在“格子对象列表已移除、角色逻辑坐标仍停在原地”的不一致风险。需要内存分配失败或目标格失效等条件才能触发，未动态复现。
- `CanMove`、`RemoveObject`、`AddNewObject`中对应的临界区保护调用均处于注释状态；`MoveToMovingObject`也没有在一个原子临界区内完成源格移除与目标格插入。多线程同时操作地图格时，预检与提交之间可能发生竞争，甚至两名角色同时通过同一格的预检。线程调度和地图对象更新粒度需结合主循环进一步确认，当前只记录并发风险候选。
- `MoveToMovingObject`本身不调用`CanMove`；它依赖WalkXY/RunTo上游预检。若其他调用方直接调用，必须自行保证目标合法。
- `RunTo`逐格预检但未逐格调用`CheckDoorEvent`；当前观察到的普通Walk路径会触发门事件，Run路径没有同样处理。需核对是否有其他跑步门事件处理者/设计意图，暂列行为差异。
- `GetAvailablePosition`在原坐标不可走时，按`g_SearchTable`附近候选位置查找，搜索候选数为`4*nRange*(nRange+1)`；表容量和nRange边界需从定义/调用方核验，当前不定性为越界。

### D. 对Android复刻的直接启示

1. 客户端运动表现可做连续插值，但权威逻辑应按服务端八方向格坐标推进。
2. 步行每次占一格；普通跑步两格、骑马跑步三格，跑步需对路径中每格做阻挡预检。
3. 静态地形阻挡、动态角色占格、死亡/隐身/监察状态对占格的影响应分层实现。
4. 门事件不是单一阻挡标志，需区分开门广播与地图切换事件。
5. Android端应为本地资源/地图数据增加明确边界检查；网络多人模式还需对移动提交与占格更新做原子化，避免照搬源码中临界区被注释的非原子实现。

本轮为固定源码静态分析，没有运行Windows服务端、并发故障注入或Android移动测试；常规统计仍为代码类395/395已读、392/395理解完成，三个核心文件专项理解尚未闭环。没有新增APK、截图或实机验收证据。


## 2026-12-11 17:31:08.022 UTC ObjectPlayer.cpp 专项理解推进（未闭环）

源码基线：`legend176/LegendOfMir2_VC` / `master`  
文件：`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`  
源码 blob SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`  
文件长度：3,211 行。

### 已核对的核心路径

- `Initialize()`从用户角色记录恢复地图名、格坐标和方向，取得地图对象并登记动态占格；随后发送登录/转向消息，按等级与装备重算能力值，并排入能力、子能力、昼夜、已装备物品和魔法列表的初始化消息。
- `RecalcLevelAbilitys()`按战士/法师/道士分别计算基础HP、MP、负重、攻防属性；等级变化后会重新计算最大经验和等级属性，并经`RecalcAbilitys()`叠加装备属性。
- `RecalcAbilitys()`聚合装备加成、负重、隐身状态、武器光照、抗性、攻击/速度点数与HP/MP上限，并广播角色状态变化。Android角色面板和服务端角色属性必须区分基础属性与装备后的有效属性。
- `MakeFeature()`把性别、衣服、头发、武器及扩展坐骑外观组装为角色外观结构；`RM_LOGON`、`RM_WALK`、`RM_RUN`等广播会把外观/状态编码给观察者。
- `Operate()`是玩家命令队列的主要执行分派：`CM_WALK`和`CM_RUN`活跃路径只取方向并调用`WalkTo/RunTo`，旧的客户端坐标式`WalkXY/RunXY`调用被注释；执行后回传`+GOOD/`或`+FAIL/`及服务器tick。摇杆应持续发方向意图，由服务器格移动结果校正，而不是客户端直接提交任意坐标。
- `Run()`先处理恢复/死亡检查和召唤物列表清理，再进入基类运行逻辑；`Operate()`另行处理延迟消息队列和普通消息队列。
- `SpellXY/DoSpell`把快捷键映射到魔法记录，校验技能/魔法点数，发出表现消息，并将部分伤害/治疗效果排入延迟处理；这意味着技能表现时间与实际效果结算不是同一层。
- `DoRideHorse()`当前活跃实现恒返回FALSE，旧骑马切换代码被注释；不能仅凭存在坐骑外观字段就认为服务端骑乘功能已启用。
- `IsProperTarget()`当前活跃分支只实现`HAM_ALL`和`HAM_PEACE`两种目标筛选；组队、行会和PK模式的核心判定代码处于注释块中，复刻时应按实际活跃逻辑与产品目标分别处理。

### 待继续核验

- 尚未逐项闭环该文件全部物品数据库更新分支、装备穿脱副作用、完整技能效果分支和消息队列尾部处理；本次只记录已核对的关键调用链，**不把ObjectPlayer.cpp标记为整文件深入理解完成**。
- `PickUp()`普通物品路径在移除地图物品后，只有`UpdateItemToDB()`返回非零才进入成功隐藏/删除分支；失败时是否存在其他恢复路径需继续追踪，暂列潜在物品丢失风险，不认定已复现。
- `MakeSlave()`中等级、数量上限和归属时长设置的旧逻辑位于注释块；需继续核对当前召唤物初始化和生命周期责任归属。
- 本次为固定源码静态阅读，无服务端运行、网络回放或Android实测。

### 统计口径

本次新增的是`ObjectPlayer.cpp`的专项阅读与局部深入分析记录；由于尚未完成全文件函数/调用链闭环，常规源码深入理解仍维持`392/395`，超大文件专项深入理解仍维持`4/7`。完整阅读基线仍为代码类`395/395`。没有新增APK、截图或实机验收证据。


## 2026-12-11 17:32:16.003 UTC ObjectPlayer.cpp 第二轮：拾取、装备与技能路径核验

源码：`legend176/LegendOfMir2_VC` / `master`  
文件：`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`（3,211行，blob SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）

### 新增核验结果

- `PickUp()`的金币路径在`IncGold()`失败时会把地图物品重新放回；普通物品路径在`RemoveObject()`成功后调用`UpdateItemToDB()`，但返回0时没有对应的`AddNewObject()`回滚分支。静态代码显示普通物品可能从地图摘除后未恢复；还需确认数据库失败和后续清理/重试流程，未动态复现。
- `UpdateItemToDB()`对普通已持久化物品执行数据库UPDATE，只有SQL执行成功且影响行数大于0才返回2；数据库执行失败或未命中行返回0。对于生成索引中的日期和序号均为0的临时物品，它发送`DB_MAKEITEMRCD2`异步请求后立即返回1。因此拾取逻辑存在同步持久化与异步新建两种结果，不能把返回1和返回2混为同一条背包提交路径；异步响应端还需跨文件追踪。
- `UpdateItemToDB()`的THROW/PICKUP/UPDATE SQL参数列表均把`btValue[5]`连续传给`FLD_VALUE5`和`FLD_VALUE6`，跳过`btValue[4]`。看起来像字段映射疑点；需要对照表结构、其他写入/读取路径确认后才能定性为数据错位缺陷。
- `CheckTakeOnItem()`验证装备类型、性别、手持/穿戴重量、等级或主属性需求；穿戴时还把同槽已有装备重量纳入检查。装备成功后写入角色装备索引、更新衣服/武器外观、重算能力值并广播属性和外观；卸下时清空槽位并执行同样的重算/广播。该函数没有在此路径中直接调用`UpdateItemToDB()`，持久化责任需继续追踪用户记录保存流程。
- `SpellXY()`负责按快捷键取技能记录、检查魔法信息和MP、扣除法力、计算朝向并发技能表现消息，再进入`DoSpell()`；部分技能在`DoSpell()`中将命中/治疗排入延迟队列，`Operate()`到期后才结算。
- 技能分支覆盖单体雷电、火球延迟命中、直线穿透、范围爆炸、治疗/群疗、护盾/隐身、召唤等不同执行方式。Android端应把“施法输入/表现消息/延迟效果/服务端权威结算”分层，不宜将所有技能做成即时本地扣血。
- `ServerGetTakeOnItem()`检查背包物品索引并做资格校验；`ServerGetTakeOffItem()`仅在装备槽索引匹配时清槽。装备的物品实例仍由用户物品记录管理，装备槽是引用/索引关系，不应误做成装备时从背包列表删除。

### ObjectPlayer.cpp 专项闭环状态

已深入核对：角色初始化、属性重算、外观构造、方向移动命令、拾取/数据库更新、装备穿脱、快捷键施法、延迟效果队列、召唤物创建的关键路径。  
仍待核验：`DB_MAKEITEMRCD2`异步响应如何把新建物品落入背包、装备/耐久保存的最终写入入口、剩余技能分支和消息队列尾段，以及所有相关结构/数据库字段定义。故该文件仍**未达到整文件深入理解闭环**。

### 统计口径

本轮是`ObjectPlayer.cpp`的第二轮专项分析，新增多个函数和跨函数调用链的源码证据；但审计JSON尚未更新，本记录不擅自把常规理解计数从392/395上调，也不把大文件专项完成数从4/7上调。源码基线仍为代码类395/395已读。无运行复现、APK、截图或Android实机验收证据。


## 2026-12-11 17:34:13.282 UTC ObjectPlayer 异步拾取入包跨服务追踪与持久化字段核验

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮跨文件核验了：
- `GameSvr/ObjectPlayer.cpp` blob `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `GameSvr/SockMsg_DBSrv.cpp` blob `4620b39f686b840d3dc2b2699454b556471de7b6`
- `DBSvr/ServerCommSockMsg.cpp` blob `54c831e23ddd369d663fbedc228f0bc5119a2875`
- `DBSvr/ProcessDBMsg.cpp` blob `7a866757276d25428950114be6df3db989ea7ba3`
- `DBSvr/ProcessDBMsg.cpp`中`MakeNewItem/ProcessDBMsg`路径、`GameSvr/UserInfo.cpp`物品链表及`Def/Protocol.h`结构定义。

### 1. DB_MAKEITEMRCD2 异步流程已追到回包

- `ObjectPlayer::UpdateItemToDB()`对MakeIndex日期和序号均为0的临时物品，发出`DB_MAKEITEMRCD2`，随后立即返回1。
- DBSvr的`ServerCommSockMsg.cpp`接收该消息后，解码为`_TMAKEITEMRCD`并入DB消息队列。
- `ProcessDBMsg()`把请求转换成`_TMAKEITEMRCD`后调用`MakeNewItem()`，在数据库INSERT成功时生成正式MakeIndex，并回发`DBR_MAKEITEMRCD2`。
- GameSvr的`SockMsg_DBSrv.cpp`收到回包后，解码为`_TUSERITEMRCD`，追加到`m_lpTItemRcd`，再发送`SM_ADDITEM`给客户端。由此确认临时物品不是在`UpdateItemToDB()`调用点立即进入背包，而是由DB成功回包后才正式加入服务器物品链表并通知客户端。
- `MakeNewItem()`数据库INSERT失败时直接返回FALSE；`ProcessDBMsg()`没有检查该返回值并发送失败回包。因此DB_MAKEITEMRCD2失败时GameSvr没有对应失败通知/补偿消息。结合`PickUp()`对返回1的处理：它会隐藏并删除地图物品容器，但不会立即加入背包链表；如果DB插入失败，可能出现地图物品已移除、背包未入包的丢失窗口。该结论为静态控制流分析，尚无故障注入复现。
- 回包分支把`DefMsg.nRecog`当作`CPlayerObject*`，再通过`pPlayerObject->m_pUserInfo`取得用户信息；异步请求依赖玩家对象在DB往返期间仍然有效。需要进一步追踪断线/角色销毁时的生命周期保护，目前未看到本路径携带独立会话ID或取消令牌。

### 2. 新发现：临时物品请求编码长度与接收长度不一致

- 发送端`ObjectPlayer.cpp::UpdateItemToDB()`调用`fnEncode6BitBufA(..., sizeof(_LPTMAKEITEMRCD), ...)`。协议头`Protocol.h`明确声明`_TMAKEITEMRCD, *_LPTMAKEITEMRCD`，因此`_LPTMAKEITEMRCD`是指针类型；该旧版Win32项目中`sizeof(pointer)`为4，而不是结构体字节数。
- 接收端`DBSvr/ServerCommSockMsg.cpp`对同一消息使用`sizeof(_TMAKEITEMRCD)`解码完整结构，然后DB worker也按`_TMAKEITEMRCD`解释。
- 因此发送端仅编码指针宽度的4字节，接收端却按完整`_TMAKEITEMRCD`读取；后续附加的用户ID/角色名会进入结构体剩余字段。按静态源码，这是明确的长度契约不一致，极可能破坏`nStdIndex/nDura/nDuraMax/btValue`等字段，导致临时物品创建错误。修复候选是发送端按`sizeof(_TMAKEITEMRCD)`编码真正的`tMakeItemRcd`，但还需核对接收消息边界、编码函数语义并通过DB集成测试后才能合并。
- 该处还存在发送端先构造`tMakeItemRcd`，实际编码参数却仍是原始`lpMakeItemRcd`的情况；应一起修正为编码`&tMakeItemRcd`，避免把`_TUSERITEMRCD`布局误当成`_TMAKEITEMRCD`布局。

### 3. 新发现：物品属性数组持久化存在稳定错位证据

- `ProcessDBMsg.cpp::GetHumanItemRcd()`按`FLD_VALUE1..13`依次恢复到`btValue[0..12]`，即字段序号与数组下标相差1。
- 但`MakeNewItem()`的INSERT，以及`ObjectPlayer.cpp::UpdateItemToDB()`的THROW/PICKUP/UPDATE SQL，都把`btValue[5]`同时写入`FLD_VALUE5`和`FLD_VALUE6`，跳过`btValue[4]`；其他后续值也因此整体错位一格。
- 这不只是一个可疑重复参数：读取端顺序映射已核实，写入端重复值也已核实，形成写入/读取不对称。新建或更新物品的`btValue[4]`可能丢失，`btValue[5]`被复制到两个数据库字段，重新登录后属性会变化。仍需结合物品类型定义判断哪些装备属性槽会受影响；不应把所有物品都宣称一定有玩家可见影响。
- 修复候选应统一按`btValue[i] -> FLD_VALUE(i+1)`映射，检查所有INSERT/UPDATE/THROW/PICKUP语句与DB schema；同时准备旧数据迁移/兼容策略，不能只改一条SQL。

### 4. ObjectPlayer 专项闭环状态

本轮已补齐`DB_MAKEITEMRCD2`从GameSvr发起、DBSvr插入、正式索引生成、GameSvr回包入链表、客户端`SM_ADDITEM`通知的关键链路，并发现两项高优先级协议/数据持久化风险。仍待完成：断线时异步回包对象生命周期、所有装备/耐久保存入口、物品字段schema及不同物品类型的btValue槽位定义、ObjectPlayer剩余技能和消息队列函数闭环。因此`ObjectPlayer.cpp`仍不标记整文件深入理解完成。

### 5. 统计与验收口径

本轮是新增跨文件源码证据，不改审计JSON计数：常规代码类完整阅读仍`395/395`、深入理解仍`392/395`；超大文件完整阅读`7/7`、深入理解闭环`4/7`。未做数据库故障注入、网络动态回放或Android运行测试；无APK/截图/摇杆验收证据。


## 2026-12-11 17:36:10.239 UTC 物品数据库字段、保存入口与耐久生命周期继续核验

固定基线仍为 `legend176/LegendOfMir2_VC` / `master`。本轮进一步核对SQL脚本、DB读取/插入、GameSvr保存函数和物品耐久更新点。

### 1. btValue 映射问题得到更强证据

- `SQL_Scripts/create_tbl_useritem.sql`声明`FLD_VALUE1`到`FLD_VALUE14`共14个独立TINYINT列。
- `Def/Protocol.h`的`_TUSERITEMRCD`也声明`btValue[14]`。
- `DBSvr/ProcessDBMsg.cpp::GetHumanItemRcd()`只给`btValue[0]`至`btValue[12]`赋值，未给`btValue[13]`赋值；记录通过`new _TUSERITEMRCD`分配，并未在该函数中整体清零，因此最后一个属性槽可能保持未初始化值。
- INSERT/UPDATE写入路径都包含14个数据库值列，但已核实的INSERT/THROW/PICKUP/UPDATE参数列表将`btValue[5]`重复写入VALUE5/VALUE6，遗漏`btValue[4]`；这与读取端连续映射不一致。
- 注意：仓库脚本`create_tbl_character_item.sql`定义的是66个角色物品索引槽，和`ProcessDBMsg.cpp`查询/插入的同名`TBL_CHARACTER_ITEM`字段布局明显不同；另一个`create_tbl_useritem.sql`定义14个属性字段，但表名为`TBL_USERITEM`。因此仓库内SQL脚本与当前C++访问的表名/结构存在版本或部署脚本不一致，不能仅凭该脚本断言线上实际数据库结构。需确认实际部署schema及建库脚本版本后再做迁移。
- 影响评估：至少存在VALUE5/6写入映射错误的静态证据；`btValue[13]`读回未初始化的风险也已确认。各字段对具体装备属性的影响仍需按物品类别核对，未做数据库回归测试。

### 2. 装备/耐久保存入口追踪结果

- `CUserInfo::SaveHumanToDB()`发出`DB_SAVEHUMANRCD`时，编码角色基础记录、技能记录和通用物品记录；没有序列化`m_lpTItemRcd`普通装备/特殊物品链表。
- 普通装备/特殊物品记录是独立持久化：拾取成功走`UpdateItemToDB(..., PICKUP)`，丢弃走`UpdateItemToDB(..., THROW)`。
- `UpdateItemToDB(..., UPDATE)`实现了耐久/属性更新SQL，但在当前已检查的GameSvr调用点中没有找到调用者；`ObjectPlayer.cpp`调用点为PICKUP，`UserInfo.cpp`调用点为THROW。
- 当前检索到的`nDura -= 5`发生在`ObjectPlayer.cpp`神兽召唤消耗符咒路径，变量类型为`_LPTGENERALITEMRCD`（通用物品），其状态通过`EncodeGenItem()`编码进`DB_SAVEHUMANRCD`。本轮未发现普通装备`_TUSERITEMRCD::nDura`被扣减的活跃代码路径。
- 因此不能简单说“装备耐久没有保存”：当前活跃代码未证明普通装备耐久在运行时有扣减；但如果未来或其他未检索模块修改了普通装备耐久，`UPDATE`动作没有已确认调用点，必须继续全仓搜索和追踪具体损耗入口。

### 3. 丢弃物品的数据库失败补偿风险

- `CUserInfo::UserDropItem()`先调用`DropItemDown()`创建地图掉落物，成功后调用`UpdateItemToDB(..., THROW)`，但不检查该函数返回值，随后无条件从玩家`m_lpTItemRcd`链表移除物品。
- `UpdateItemToDB(THROW)`在SQL失败或影响行数不大于0时返回0。静态控制流显示，若地图掉落成功而数据库所有权更新失败，内存中物品已从玩家链表移除、地图上已有掉落物，但数据库记录可能仍归属原角色；存在重登后重复或状态分叉风险。尚未动态注入DB失败复现。
- 这与前轮拾取失败窗口相呼应：拾取和丢弃两个方向都缺少完整的数据库失败补偿/事务式提交。

### 4. 本轮新增证据文件

- `SQL_Scripts/create_tbl_useritem.sql` SHA `c072b1746b2d1ac95a84c6b8364f4aa593b348cc`
- `SQL_Scripts/create_tbl_character_item.sql` SHA `764fd8eb91c7e766f4e6c1f34a0f4f0a5dab74ae`
- `DBSvr/ProcessDBMsg.cpp` SHA `7a866757276d25428950114be6df3db989ea7ba3`
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`

### 5. 统计与验收

本轮增加了数据库schema、普通装备持久化和丢弃补偿路径的源码证据，但没有达到`ObjectPlayer.cpp`整文件理解闭环，不更新审计计数：常规代码类阅读`395/395`、深入理解`392/395`；超大文件阅读`7/7`、深入理解闭环`4/7`。没有执行数据库故障注入、客户端/服务器动态测试或Android构建验收。


## 2026-12-11 17:38:17.726 UTC ObjectPlayer::Operate 与角色消息队列/延迟效果生命周期分析

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮继续阅读`GameSvr/ObjectPlayer.cpp`后段（2079-3211）并对照`ObjectEngine.cpp`、`ObjectEngine.h`、`ProcessUserHuman.cpp`、`ProcessLogin.cpp`、`UserInfo.cpp`。

### 1. Operate 双队列处理模型已梳理

- `CCharObject`持有`m_ProcessQ`与`m_DelayProcessQ`两条队列；`_TPROCESSMSG`包含消息ID/参数、投递时间、裸`CCharObject*`发送者/关联对象指针和可选字符串。
- `AddProcess()`创建消息并复制字符串，`dwDeliveryTime=0`；`AddDelayProcess()`以`GetTickCount()+nDelay`设定到期时间。二者均把`pCharObject`裸指针原样存入消息。
- `CWHQueue::PushQ/PopQ`通过`CIntLock`保护入队/出队操作；但调用方对`GetCount()`取快照、遍历和跨队列逻辑并没有形成整体事务锁。旧版`m_cs`临界区调用仍被注释。
- `CPlayerObject::Operate()`先处理延迟队列：未到期消息重新入队，到期消息按ID结算；随后处理普通消息队列并把动作、技能、装备、拾取、地图广播等消息分发到对应函数。每次先取队列计数，因此处理过程中新增消息通常留到下一轮。
- 延迟魔法`RM_DELAYMAGIC`把`lParam3`解释为目标`CCharObject*`，到期后直接调用目标伤害计算并向目标投递`RM_MAGSTRUCK`；`RM_STRUCK`等消息也直接解引用消息中的`pCharObject`。消息结构没有引用计数、稳定对象ID或generation校验字段。
- 因而目标在延迟到期前死亡、移除或对象存储复用时，存在过期裸指针被使用的风险。静态代码未显示该队列消息对目标对象持有引用；仍需检查怪物/玩家对象销毁策略与对象数组生命周期后才能确定可触发性。

### 2. 玩家断开清理与队列生命周期发现

- `CUserInfo::CloseUserHuman()`保存角色数据，移除地图占格，清理可见对象、普通物品、通用物品和技能链表；该函数片段没有清空`CPlayerObject`继承来的`m_ProcessQ/m_DelayProcessQ`。
- `CPlayerObject::Initialize()`初始化坐标、地图、角色能力并投递登录/属性/技能等消息，但没有清空上述两条队列。
- `CloseUserHuman()`结束时设置的是`CUserInfo::m_bEmpty`；玩家对象另有独立的`CPlayerObject::m_bEmpty`，登录分配时设为false。当前核对到的文件中未见玩家对象的对应释放赋值，需继续全仓核对静态数组管理和对象回收函数，不能据此断言玩家对象一定复用。
- `DBR_MAKEITEMRCD2`回包仍通过`DefMsg.nRecog`里的原始`CPlayerObject*`反查`m_pUserInfo`。若玩家关闭期间异步回包到达，回包处理没有看到空指针、会话代次或认证ID校验。玩家对象和UserInfo的实际存储/释放关系尚待查清，所以当前定性为高优先级生命周期风险，而非已证实UAF。

### 3. Android复刻架构启示

Android端不应照搬裸指针队列：
- 消息应携带稳定的`entityId + generation`，执行前校验实体仍存活且代次一致。
- 延迟技能应持有目标句柄或在到期时按地图/坐标/实体ID重新解析目标，不得保存可悬空的对象地址。
- 角色退出时显式取消该角色的普通/延迟消息、释放消息载荷并使会话令牌失效。
- 输入命令队列、权威模拟队列和表现事件队列分离；摇杆只产生移动意图，服务端/权威模拟决定坐标，表现层平滑插值。

### 4. 本轮范围与统计

本轮对`ObjectPlayer.cpp`的技能延迟结算、角色消息分发和队列清理路径新增了源码证据，但没有闭环整个文件；不更新审计计数：常规源码阅读`395/395`、深入理解`392/395`；超大文件完整阅读`7/7`、专项深入理解闭环`4/7`。未做并发压力、断线回包竞态、对象销毁或Android动态测试。


## 2026-12-11 17:43:00 UTC 玩家对象槽位回收路径交叉核验

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮重新读取 `ProcessLogin.cpp`、`ObjectPlayer.cpp`、`ObjectPlayer.h`、`UserInfo.cpp`，对上一轮提出的玩家对象空闲标志问题作进一步核验。

### 1. 已确认的分配与退出状态不对称

- `ProcessLogin.cpp::LoadPlayer(CReadyUserInfo2*, CUserInfo*)`通过 `g_xPlayerObjectArr.GetFreeKey()`取得槽位，然后设置该对象 `m_bEmpty=false`，并记录 `m_nArrIndex`、`m_pUserInfo`。
- 另一重载 `LoadPlayer(CUserInfo*)`也调用同一个 `GetFreeKey()`，并在启动DB加载前设置 `m_bEmpty=false`。
- `ObjectPlayer.h`确认 `CPlayerObject`继承 `CStaticArray<CPlayerObject>::IArrayData`；`ObjectPlayer.cpp::IsEmpty()`直接返回 `m_bEmpty`。
- `CUserInfo::CloseUserHuman()`在退出清理中将玩家对象 `m_fIsAlive=false`，但该函数结尾只设置 `CUserInfo::m_bEmpty=true`；在已读取的完整函数体内没有将 `m_pxPlayerObject->m_bEmpty`恢复为true，也没有将 `m_pxPlayerObject`置空。
- 因此，分配时被标记为非空的玩家对象，在该退出路径中没有对应的显式空闲标志复位；用户信息对象与玩家对象是两个独立的空闲状态字段，不能把前者复位当作后者复位。

### 2. 结论边界

- 已确认分配/退出代码存在状态不对称，是高优先级静态缺陷候选。
- `CStaticArray`实现文件在当前仓库路径检索中未能取回，因此尚未直接核实 `GetFreeKey()`是否确实只依赖 `IArrayData::IsEmpty()`，以及是否存在其他回收入口会复位 `m_bEmpty`。
- 所以目前可确认“CloseUserHuman路径没有复位玩家对象m_bEmpty”，但仍不把“玩家槽位必然永久泄漏/最终耗尽”标记为已证实。下一步必须找到容器实现或全仓对象回收调用点。
- `CloseUserHuman()`还保留 `m_pxPlayerObject`指针，且玩家对象回包路径使用对象指针回查 `m_pUserInfo`；这使断线后异步回包和对象复用问题更值得优先核验，但尚无动态复现。

### 3. 本轮源码证据

- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：两条LoadPlayer分配路径调用GetFreeKey并置m_bEmpty=false。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：Constructor初始化m_bEmpty=true，IsEmpty返回该字段。
- `GameSvr/ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6`：继承CStaticArray<CPlayerObject>::IArrayData。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：CloseUserHuman完整清理路径及退出标志赋值。

### 4. 统计与验证

本轮新增的是跨文件分配/退出状态核验，不构成新的整文件理解闭环，不改变审计计数：常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。未执行服务器运行压力测试、反复登录退出测试或Android构建/运行验收。


## 2026-12-11 17:46:00 UTC ProcessUserHuman Gate遍历链表游标核验

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮重新读取 `GameSvr/ProcessUserHuman.cpp` 的完整线程循环，并对照同一文件内用户列表和Gate列表的遍历方式。

### 1. 新发现：Gate列表遍历使用了用户列表的GetNext

在 `ProcessUserHuman()` 的常规循环中：
- 用户列表遍历从 `g_xUserInfoList.GetHead()` 开始，后续使用 `g_xUserInfoList.GetNext(pListNode)`，与当前列表一致。
- Gate列表遍历从 `g_xGateList.GetHead()` 开始，读取 `CGateInfo*`，但循环尾部却调用 `g_xUserInfoList.GetNext(pListNode)`，而不是 `g_xGateList.GetNext(pListNode)`。
- 停服分支遍历用户列表时也正确使用 `g_xUserInfoList.RemoveNode(pListNode)`。

这是源码中可直接确认的列表所有者不一致。若两个列表使用各自独立的链表节点，Gate遍历将用用户列表节点结构推进Gate节点，可能导致跳项、错误指针或访问越界；如果底层列表共享节点池或有特殊实现，具体表现需结合列表模板实现判断。因此将其定为高优先级静态缺陷候选，尚未动态复现。建议修复候选是将Gate循环尾部改为 `g_xGateList.GetNext(pListNode)`，但合并前应核实链表API语义并跑多Gate连接/断开测试。

### 2. 与玩家对象回收研究的关联边界

- 同一线程在主循环中顺序轮询用户和Gate列表，用户处理调用 `pUserInfo->Operate()`。
- 停服分支只在 `g_fTerminated` 为真时遍历用户列表并调用 `CloseUserHuman()`，然后移除用户列表节点。
- 目前未看到常规断线/会话移除路径在此函数中直接复位玩家对象的 `m_bEmpty`；对象槽位问题仍需容器实现/其他回收调用点证据。
- 本轮不把该Gate遍历问题与玩家对象空闲标志问题合并为同一个缺陷。

### 3. 证据与统计

- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：完整线程循环中用户列表与Gate列表遍历的游标调用不一致。
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：玩家对象分配时通过GetFreeKey并设置m_bEmpty=false。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：Initialize与Operate路径；Initialize未清空两条既有消息队列，Operate处理延迟队列与普通队列。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：CloseUserHuman退出清理未见清空玩家对象两条消息队列。

本轮新增跨文件控制流理解，不构成一个大文件完整专项理解闭环，审计计数保持常规源码阅读395/395、深入理解392/395；大文件阅读7/7、专项理解闭环4/7。未执行多Gate连接压力测试、链表节点复用测试或服务器运行验证。


## 2026-12-11 17:49:00 UTC CStaticArray玩家对象分配器实现闭环与游标越界缺陷

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮找到上一轮未定位的实际模板实现 `LegendOfMir2_Server/Def/StaticArray.h`，对玩家对象槽位问题完成关键闭环，并发现分配器独立的边界错误。

### 1. 玩家对象槽位无法正常回收：分配器依赖IsEmpty

`Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：
- `CStaticArray<T>::GetFreeKey()`只通过 `m_pElements[nFind].IsEmpty()`决定槽位是否空闲。
- `CPlayerObject::IsEmpty()`直接返回对象成员 `m_bEmpty`。
- `CPlayerObject::Constructor()`把 `m_bEmpty=true`作为初始空闲状态。
- 两条 `LoadPlayer()`分配路径取得槽位后均把对象 `m_bEmpty=false`。
- `CUserInfo::CloseUserHuman()`退出时将 `CUserInfo::m_bEmpty=true`，但该函数没有把 `m_pxPlayerObject->m_bEmpty`复位为true。已检查的`ObjectPlayer.cpp`中除构造函数外没有其他`m_bEmpty`写入；`ProcessLogin.cpp`只有两处分配时置false。
- 因为GetFreeKey完全依赖对象IsEmpty，而退出清理未复位对象标志，所以该玩家对象槽位在当前已核实生命周期路径下不会重新被GetFreeKey选中。与上一轮不同，这次已经找到分配器实现，故“退出后该对象槽位未被释放”从待确认风险提升为代码路径直接支持的缺陷结论。影响为反复登录登出会消耗固定数组槽位；达到容量后无法再分配玩家对象。具体容量和用户可观察错误信息仍需核实。
- 注意：这里确认的是玩家对象数组槽位回收缺陷，不代表整个服务端所有对象都不能回收。

### 2. 新发现：GetFreeKey的m_nCursor单调递增，回绕后可能越界读取

同一模板的完整实现显示：
- 构造时 `m_nCursor=0`。
- 找到空槽时，无论是在第一段还是回绕扫描段，都只执行 `m_nCursor++`，并不将游标重置为找到的下标后继，也不限制其最大值。
- 第二段循环上界是 `nFind < m_nCursor`，而不是 `nFind < m_nSize`或`min(m_nCursor,m_nSize)`。
- 当最初填满N个槽位后，游标为N；若有低位槽位释放并在第二段找到该槽，游标增加到N+1。此后如果数组处于全满状态，再调用GetFreeKey，第一段不执行，第二段会在检查完合法的0..N-1后继续访问下标N，超出`m_pElements[0..N-1]`范围，形成越界读取。即使对象释放标志问题另行修复，这个游标算法仍有独立越界缺陷。
- 此触发序列是按源码控制流推导的静态结论，尚未运行ASan/调试构建或容量边界测试。建议修复为严格有界的环形扫描，游标更新使用`(foundIndex + 1) % m_nSize`，循环总次数不超过m_nSize；同时保护分配操作的并发互斥。

### 3. 证据文件

- `LegendOfMir2_Server/Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：完整81行模板实现。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：构造函数初始化m_bEmpty=true；IsEmpty直接返回m_bEmpty。
- `LegendOfMir2_Server/GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：两条LoadPlayer分配路径GetFreeKey后设置m_bEmpty=false。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：CloseUserHuman只在结尾设置UserInfo自身m_bEmpty=true。

### 4. 统计边界

本轮完成的是跨文件分配器/对象生命周期闭环和新缺陷分析，不等于完成ObjectPlayer.cpp整文件专项理解，审计计数仍为常规源码阅读395/395、深入理解392/395；大文件阅读7/7、专项理解闭环4/7。尚未动态验证反复登录登出槽位耗尽、GetFreeKey数组越界或并发分配竞争；也没有新的Android构建/截图/移动验收结果。


## 2026-12-11 17:52:00 UTC 玩家数组容量与登录分配失败路径核验

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮读取 `Global.cpp`、`ProcessLogin.cpp`、`StaticArray.h`，继续核实玩家对象槽位耗尽后的容量和登录行为，并发现登录列表扫描游标错误。

### 1. 玩家对象数组容量为10000

- `GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`声明并定义 `CStaticArray<CPlayerObject> g_xPlayerObjectArr(10000)`，玩家对象池容量固定为10000。
- 结合前述已闭环的生命周期：`GetFreeKey()`只通过`CPlayerObject::IsEmpty()`判定槽位，LoadPlayer成功分配后置`m_bEmpty=false`，CloseUserHuman未复位该字段；若不存在其他未发现的复位写入，则每个成功分配的槽位在退出后仍被占用。长期累计到10000个成功分配后，后续玩家对象分配将失败。该数字是数组容量，不等于同时在线人数限制；若正确释放槽位，本应可复用。
- 两个LoadPlayer重载对分配失败的处理不一致：
  - `BOOL LoadPlayer(CReadyUserInfo2*, CUserInfo*)`在`GetFreeKey()<0`时返回FALSE；调用方当前会保留登录请求，后续循环仍可能重试。
  - `void LoadPlayer(CUserInfo*)`在`GetFreeKey()<0`时没有处理新建的`CReadyUserInfo`，函数退出时未见delete，存在该分配失败路径的内存泄漏候选。
- 第二个重载分配失败时没有发送明确的“玩家对象池已满”错误通知，也没有释放刚分配的`CReadyUserInfo`；需要追踪其上游调用者和连接状态确认用户可见行为。

### 2. 新发现：ProcessLogin内层Ready列表循环没有推进正确游标

`GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：
- 外层遍历`g_xLoginOutUserInfo`使用`pListNode`。
- 登录分支开始内层遍历`g_xReadyUserInfoList2`，游标变量是`pReadyListNode`（约第247行）。
- 内层循环尾部却写成`pListNode = g_xReadyUserInfoList2.GetNext(pReadyListNode)`（约第269行），而不是更新`pReadyListNode`。
- 因此，当当前ready节点与用户ID/角色名不匹配，或匹配但LoadPlayer因玩家池耗尽返回FALSE时，`pReadyListNode`保持原值，while条件始终为真，ProcessLogin线程可能在该内层循环无限循环；同时错误覆盖外层`pListNode`，但在无限循环中尚不会返回外层。
- 若第一个节点成功匹配并加载，分支会在推进语句之前break，不触发上述循环；故问题取决于ready列表头节点是否成功匹配且成功分配。
- 这是直接的控制变量错误，静态证据明确；尚未通过构造不匹配ready队列或池耗尽场景动态复现。建议把循环尾部变量改为`pReadyListNode`，并为失败路径明确移除/保留/超时处理策略。

### 3. 证据文件

- `GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`：玩家对象数组固定容量10000。
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：两个LoadPlayer重载的分配失败分支；ProcessLogin的ready列表内层游标赋值错误。
- `LegendOfMir2_Server/Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：GetFreeKey仅调用IsEmpty并使用未有界m_nCursor。

### 4. 统计边界

本轮新增容量/失败控制流与登录列表循环分析，但没有完成任何未理解大文件的整文件专项闭环。统计保持常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。未进行10000次登录登出压力测试、ProcessLogin线程挂起复现、内存泄漏检测或Android构建/运行验收。


## 2026-12-11 17:54:00 UTC 登录分配失败路径调用点复核与结论收窄

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮回看 `ProcessLogin.cpp`、`UserInfo.cpp`、`SockMsg_DBSrv.cpp`、`Global.cpp`，进一步区分活动登录路径与遗留/注释路径，避免把候选问题写成已发生故障。

### 1. 确认活动登录链使用的是CReadyUserInfo2重载

- `SockMsg_DBSrv.cpp`的`DBR_LOADHUMANRCD2`分支解码出`CReadyUserInfo2`，并将其加入`g_xReadyUserInfoList2`。
- `ProcessLogin.cpp::ProcessLogin()`从`g_xReadyUserInfoList2`查找匹配用户/角色记录，调用`LoadPlayer(CReadyUserInfo2*, CUserInfo*)`；这是当前可见的活动登录数据链。
- `UserInfo.cpp`中`LoadPlayer(CUserInfo*)`调用位于历史代码注释块内（围绕约1130行的旧账单检查逻辑），当前文件中没有活动调用点。
- 因此此前记录的该重载在对象池分配失败时未delete新建`CReadyUserInfo`，只能标记为“遗留/注释代码路径中的潜在泄漏”，不能列为当前活动登录流程的已触发内存泄漏。若后续启用该旧调用路径，需补齐失败清理；当前活动路径不应按此项计入运行缺陷。
- 活动重载在对象池分配失败时返回FALSE；`ProcessLogin()`随后仍在同一个ready节点循环中，由于循环推进变量写错而可能卡死。这是更直接的活动路径故障候选。

### 2. 登录Ready队列与错误游标影响链确认

- `Global.cpp`声明`g_xReadyUserInfoList2`为`CWHList<CReadyUserInfo2*>`。
- `SockMsg_DBSrv.cpp`把数据库加载成功的记录加入该列表。
- `ProcessLogin.cpp`遍历该列表时，游标为`pReadyListNode`，但循环末尾将`g_xReadyUserInfoList2.GetNext(pReadyListNode)`赋给外层`pListNode`，未更新`pReadyListNode`。
- 若ready队列头节点不是当前用户/角色，或匹配但活动LoadPlayer返回FALSE（例如玩家对象池耗尽），内层while将持续处理同一ready节点；ProcessLogin线程无法继续服务其余登录/登出请求。
- 这条路径是跨DB回包生产者、ready列表、登录消费者的闭环静态证据。尚未做运行时复现。

### 3. 本轮纠偏

- 将`LoadPlayer(CUserInfo*)`分配失败时的未释放问题降级为“注释/遗留路径的潜在问题”，不再把它描述成当前活动登录流程的内存泄漏。
- 玩家对象池回收缺陷、StaticArray游标越界候选，以及活动ProcessLogin ready游标错误的结论保持不变；均尚无动态压力测试证据。

### 4. 证据与统计

- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`：活动ready队列消费者与活动LoadPlayer重载。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：旧LoadPlayer(CUserInfo*)调用处在注释块内。
- `GameSvr/SockMsg_DBSrv.cpp` SHA `4620b39f686b840d3dc2b2699454b556471de7b6`：DBR_LOADHUMANRCD2构造并加入ready列表。
- `GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`：ready列表类型及玩家数组容量。

本轮为活动/遗留调用路径核验与结论纠偏，不构成新的整文件阅读或大文件专项理解闭环。统计保持常规源码阅读395/395、深入理解392/395；大文件阅读7/7、专项理解闭环4/7。未运行数据库回包/登录队列故障注入，未做Android构建或视觉验收。


## 2026-12-11 17:56:00 UTC CWHList节点推进语义复核：撤销Gate列表游标缺陷误判

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮实际读取 `LegendOfMir2_Server/Def/List.h`、`Def/List.cpp`、`GameSvr/ProcessUserHuman.cpp`，对此前Gate列表遍历问题重新核验。

### 1. 纠正此前错误结论

此前曾将`ProcessUserHuman.cpp` Gate遍历循环中的：
`pListNode = g_xUserInfoList.GetNext(pListNode);`
认定为使用了错误列表对象，可能跳项/越界。

重新核对`Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`后发现：
- `PLISTNODE`是`VOID*`。
- `CWHList<T>::GetNext(PLISTNODE pListNode)`是内联函数，函数体仅判断节点非空，然后将传入节点转换为`LPLINKEDLIST`并返回该节点的`next`字段。
- 该函数不读取调用对象的`m_lpHead`、`m_lpTail`或列表计数，也不检查节点属于哪个列表。
- `CWHList<T>::LINKEDLIST`节点布局包含`lpData/prev/next`；不同类型实例的节点结构布局一致。Gate节点传给`g_xUserInfoList.GetNext`时，仍读取的是该Gate节点自身的next字段。
- 因此，Gate循环使用`g_xUserInfoList.GetNext(pListNode)`虽然写法误导、应改为`g_xGateList.GetNext(pListNode)`以提高可读性，但在当前GetNext实现下，遍历语义相同。此前“错误列表对象导致Gate遍历损坏”的缺陷结论撤销，不应再计为已确认问题。

### 2. 证据边界与额外观察

- `Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`：模板节点定义及内联GetNext实现。
- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：Gate循环及其推进语句。
- `Def/List.cpp` SHA `3ae90eeaa8a4ae6ad391fd27cf59ed152ae236ef`：存在另一份带临界区实现的模板定义文本，但其与List.h中的实现不同；本轮未将其直接当作当前编译版本的运行行为依据，后续需检查项目文件实际编译单元与头文件包含关系。
- `List.h`中链表锁相关临界区初始化/进入/离开调用均为注释；`List.cpp`文本中则有不同的锁实现。实际编译选择需进一步核验，暂不据此对并发安全作最终结论。

### 3. 保留的其他登录循环缺陷不受此次纠正影响

`ProcessLogin.cpp`的ready队列循环将`GetNext(pReadyListNode)`结果写入外层`pListNode`，而未更新`pReadyListNode`。这与Gate遍历情况不同：这里不仅是调用对象名称不同，而是**赋值目标变量确实错误**，因此在ready节点未匹配或LoadPlayer失败时，内层游标不前进的静态结论仍成立。

### 4. 统计与纠偏

本轮纠正一个此前记录的错误缺陷判断，不增加源码阅读或理解完成数量。常规源码统计仍为395/395完整阅读、392/395深入理解；超大文件专项仍为7/7完整阅读、4/7深入理解闭环。后续报告不再把Gate遍历作为已确认缺陷，相关旧提交保留为历史研究记录，但本日志明确撤销其结论。


## 2026-12-11 17:58:00 UTC CWHList活动实现确认与Gate列表并发释放风险

在上一条Gate遍历误判纠正基础上，继续核对GameSvr项目实际编译文件、头文件包含关系和IOCP worker调用路径。本轮确认：GameSvr使用的是`List.h`中的无锁模板实现，而不是`List.cpp`文本中的另一份锁实现；并发现Gate节点并发释放风险。

### 1. 确认GameSvr实际使用的CWHList实现

- `GameSvr/StdAfx.h` SHA `bf265937af47d0a582c4b3ec2658cdaefbd13f9c`直接包含`..\\Def\\List.h`。
- `GameSvr/GameSvr.dsp` SHA `cb3361588bf51159ee47dcdd1f13df39f68119f7`将`..\\Def\\List.h`列为项目文件，并没有将`..\\Def\\List.cpp`列为编译源文件。
- `List.h`中`CRITICAL_SECTION m_cs`字段声明被注释；构造/析构中的临界区初始化销毁被注释；AddNewNode、RemoveNode、RemoveNodeByData等操作的Enter/LeaveCriticalSection也全部被注释。
- 因此当前GameSvr项目实际使用的CWHList模板没有内部同步保护。此前看到的`List.cpp`锁实现不适用于当前GameSvr项目的这份构建配置，不能据此认为全局列表已加锁。

### 2. 新发现：Gate列表存在跨线程删除与遍历竞争

证据链：
- `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`中的`ServerWorkerThread()`是IOCP worker线程；当Gate socket断开（`dwBytesTransferred == 0`）时，调用`g_xGateList.RemoveNodeByData(pGateInfo)`，随后`delete pGateInfo`。
- `ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`中的`ProcessUserHuman()`独立处理循环会遍历`g_xGateList`，从节点读取`CGateInfo*`并调用`pGateInfo->xSend()`。
- 两条路径操作同一个全局Gate列表，但当前实际CWHList实现没有锁。
- `List.h::RemoveNodeByData()`在命中后先调整链表链接，再`GlobalFree(lpNode)`释放链表节点；IOCP线程之后还会delete Gate对象。
- 如果ProcessUserHuman线程正持有该节点或Gate对象指针，IOCP worker并发删除节点和对象，遍历线程可能读取已释放节点、调用已释放的CGateInfo，或沿已释放节点推进。属于有明确并发访问证据支持的use-after-free/数据竞争风险。
- 该风险是静态并发分析，尚未通过Gate断线压力测试、PageHeap/ASan或并发调试复现。修复方向不能仅给GetNext改名；需要为Gate对象和链表节点建立统一同步/生命周期保护，例如在锁内取得稳定引用、删除时标记并延迟释放，或使用线程安全队列/快照。

### 3. Gate遍历结论最终纠偏

- `ProcessUserHuman.cpp` Gate遍历尾部调用`g_xUserInfoList.GetNext(pListNode)`，并不构成游标错误，因为`List.h`的GetNext只读取传入节点自身的next字段，不依赖调用对象的列表头尾。
- 此前“错误列表对象导致Gate遍历跳项/越界”的结论正式撤销。
- 本轮确认的真实风险是Gate列表缺少同步保护且Gate断线线程会释放正在被另一线程遍历/使用的节点和对象，两者不可混淆。

### 4. 证据文件

- `GameSvr/StdAfx.h` SHA `bf265937af47d0a582c4b3ec2658cdaefbd13f9c`：实际包含List.h。
- `GameSvr/GameSvr.dsp` SHA `cb3361588bf51159ee47dcdd1f13df39f68119f7`：项目文件列表包含List.h而非List.cpp。
- `Def/List.h` SHA `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`：无锁CWHList模板及节点释放实现。
- `GameSvr/SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`：IOCP worker断线移除Gate节点并delete对象。
- `GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：独立循环遍历Gate并调用xSend。

### 5. 统计边界

本轮未增加源码完整阅读或大文件专项理解数量。常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。此前Gate遍历游标误判已纠正；新增Gate列表并发释放风险仍为静态分析，未动态复现。没有新的Android构建、截图或移动验收结果。


## 2026-12-11 18:01:00 UTC ObjectPlayer消息队列锁粒度、Ghost分支泄漏与延迟指针风险

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。本轮继续深入此前已完整读取但尚未完成专项理解闭环的`GameSvr/ObjectPlayer.cpp`，并联读`ObjectEngine.cpp/.h`、`Def/Queue.h`及`Def/_OrzEx/list.h`、`syncobj.h/.cpp`、`UserInfo.cpp`。

### 1. 队列入队/出队有锁，但GetCount没有锁

- `Def/Queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CWHQueue::PushQ()`和`PopQ()`分别在`Lock()/Unlock()`内调用Enqueue/Dequeue。
- `Def/_OrzEx/syncobj.h` SHA `e251277431d16eb46cd2b564358b3f28acaae03a`：`CIntLock`是`CCriticalSection`别名；`syncobj.cpp` SHA `d791a9f56470788003789c3561a78299b091ade2`确认Lock/Unlock实际调用Windows临界区。
- 但`CWHQueue`没有重写`GetCount()`，它继承`CList<T>::GetCount()`，直接读取普通整型`m_nCount`，不取得同一把锁。
- `ObjectPlayer.cpp::Operate()`先读取`m_DelayProcessQ.GetCount()`、`m_ProcessQ.GetCount()`，再按快照次数循环Pop；`ObjectEngine.cpp`中的`UpdateProcess()`和`UpdateDelayProcessCheckParam1()`也采用相同模式。
- 入队可能来自网络消息、可见对象广播、其他角色技能处理线程等不同调用路径，而队列Pop/Push由角色处理线程执行。因此GetCount与并发Push/Pop可能读写同一m_nCount而无同步，构成数据竞争/未同步快照读取风险。PushQ/PopQ本身仍有锁保护，不能笼统称整个队列完全无锁。
- 快照计数即使在加锁后读取，也只代表某一时点队列长度；若希望一次Operate只处理当时已有消息，需要在锁内取出一批稳定消息或提供原子批量快照，而不是仅给GetCount外围加锁后仍与Pop之间存在竞态。
- 静态源码结论，尚未用TSan/并发压力测试动态复现。

### 2. 新发现：Ghost对象的AddProcess分支泄漏消息对象

`ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：
- `CCharObject::AddProcess()`在函数开头先执行`new _TPROCESSMSG`。
- 随后只有在`!m_fIsGhost`时才初始化消息并加入队列。
- 当`m_fIsGhost == TRUE`时，已分配的`lpProcessMsg`既不入队，也没有delete，直接离开函数，造成每次调用泄漏一个`_TPROCESSMSG`。
- 此函数被大量角色消息投递路径调用；是否有高频Ghost对象收到这些调用、累计泄漏规模，需要结合Ghost状态切换与调用现场继续评估。
- 修复候选：先判断`m_fIsGhost`再分配，或在Ghost分支释放新对象；同时为消息体及pszData统一RAII所有权。

### 3. 延迟队列仍携带裸对象指针，退出时没有显式取消队列

- `ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`中的`_TPROCESSMSG`包含`CCharObject* pCharObject`和三个DWORD参数；`RM_DELAYMAGIC`把目标`CCharObject*`塞入`lParam3`。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`的`Operate()`在延迟到期后把`lParam3`还原为`CCharObject*`，直接调用`GetMagStruckDamage()`、读取坐标/对象类型，再向目标投递`RM_MAGSTRUCK`。
- `CUserInfo::CloseUserHuman()` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`保存玩家状态、清除可见对象并从地图移除角色，但没有显式清空`m_ProcessQ`或`m_DelayProcessQ`；`CPlayerObject::Initialize()`同样没有显式清空这两条队列。
- 因此，若对象退出后其待处理消息仍存在，并且对象存储被重用或目标对象已销毁，消息中的裸指针可能失效。当前玩家对象池回收标志缺陷恰好使玩家槽位未被正常重用，但这不能作为安全机制；修复槽位回收后，必须同步处理队列清理和代次校验。
- `CWHQueue`析构时调用`ClearAll()`，而底层`CListNode::Clear()`仅delete消息数据指针；`_TPROCESSMSG::pszData`是裸char*且结构没有自定义析构，队列销毁时若仍有带pszData的消息，字符串缓冲区也不会随消息结构自动释放。这是析构清理路径的条件性泄漏风险。
- 以上生命周期风险为静态推导，尚未通过断线/角色重登/延迟技能目标销毁测试复现。

### 4. 对Android复刻的直接约束

- 消息队列应采用线程安全队列并把队列长度读取纳入同一同步协议。
- 消息中的角色引用改为`entityId + generation`或受控强引用，禁止跨延迟队列保存裸对象指针。
- 角色退出时取消/清理其待处理消息，释放消息载荷；对象池槽位回收必须与队列生命周期作为同一事务处理。
- Ghost过滤应在分配消息对象之前完成，消息载荷采用明确所有权管理。

### 5. 证据与统计

- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：延迟消息执行及队列计数/出队处理。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：AddProcess/AddDelayProcess及Ghost分支。
- `ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：消息结构裸指针字段及两条队列成员。
- `Def/Queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：PushQ/PopQ加锁但GetCount继承基类实现。
- `Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：GetCount直接读取m_nCount，ClearAll/节点数据删除语义。
- `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：CloseUserHuman未清理玩家消息队列。

本轮是ObjectPlayer专项理解的一部分，未完成整文件闭环，故专项理解统计不增加。审计JSON无新标记：常规源码阅读395/395、深入理解392/395；大文件完整阅读7/7、专项理解闭环4/7。未进行动态并发检测、断线压力测试或Android运行验收。


## 2026-12-11 18:06:00 UTC ObjectPlayer队列析构所有权复核与Ghost调用边界

固定源码基线：`legend176/LegendOfMir2_VC` / `master`。在上一轮队列同步/生命周期分析基础上，继续复核`CWHQueue`继承关系、底层节点删除语义、`CCharObject::MakeGhost()`调用上下文及`AddRefMsg()`的接收者筛选，补充以下结论。

### 1. 队列析构的元素释放类型与消息载荷所有权不匹配

证据：
- `Def/Queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CWHQueue : public CQueue<BYTE>`；析构函数直接调用`ClearAll()`；PushQ接收`BYTE*`并交给Enqueue。
- `Def/_OrzEx/queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CQueue<T>`继承`CList<T>`，Enqueue将传入指针直接存入链表节点，Dequeue移除节点并返回该指针。
- `Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：`CListNode<T>::Clear()`使用静态类型T*执行delete；`ClearAll()`默认bClearData=true。
- `ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：队列中实际放入的是通过`(BYTE*)lpProcessMsg`转换的`_TPROCESSMSG*`，结构内另有裸`char* pszData`。
- 因此当CWHQueue析构时，底层按`BYTE*`执行delete，而对象最初按`new _TPROCESSMSG`分配，静态删除类型与实际分配类型不匹配，属于C++对象生命周期/释放类型不正确的风险；此外即使只释放了消息结构，`pszData`也没有由结构析构函数释放，队列中仍未处理的带载荷消息会遗留字符串缓冲区。
- 该路径只在队列对象析构且队列仍有元素时触发；尚未验证运行时停服是否会实际销毁带未处理消息的角色对象。应记录为条件性析构缺陷，不等同于已观察到运行时泄漏。
- 修复方向：队列应存储拥有明确析构语义的消息类型（例如消息对象智能指针/专用节点清理器），由消息析构统一释放pszData；避免把不同对象指针伪装成BYTE*后交给通用容器delete。

### 2. Ghost分支泄漏结论进一步限定了触发条件

- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：`CCharObject::AddProcess()`先分配`_TPROCESSMSG`，然后仅在`!m_fIsGhost`时初始化并入队；Ghost分支确实没有释放新分配的消息对象。
- 同文件`CCharObject::MakeGhost()`将标志设为TRUE并调用`Disappear()`，从地图移除对象。
- 同文件`AddRefMsg()`在扫描地图对象和缓存对象时都先检查接收者`!pCharObject->m_fIsGhost`，所以普通邻近对象广播路径会排除Ghost接收者；不能把每次广播都算作Ghost泄漏触发。
- `CPlayerObject::Operate()`先调用`Run()`，再继续处理已排队的延迟/普通消息；而死亡超过三分钟的路径可在Run内触发MakeGhost。若本轮后续消息处理又走到对该对象自身调用AddProcess的分支，Ghost分配泄漏才会发生。具体是否可稳定触发，仍需按消息类型和对象类别做动态验证。
- 因而静态结论保持为：Ghost状态下任何实际进入AddProcess的调用都会泄漏一个消息结构；普通AddRefMsg广播接收路径已被Ghost过滤，泄漏频率/可达性尚未动态确认。不能写成所有Ghost都会持续大量泄漏。

### 3. 本轮理解边界与下一步

- 已核实`CWHQueue`并非所有操作都无锁：PushQ/PopQ加锁；GetCount继承的读取不加锁；析构ClearAll也不持有CWHQueue临界区。
- 下一步继续从`CPlayerObject::Operate()`消息分派逐类核对哪些分支会向Ghost自身重新投递消息，并追踪延迟队列的每种目标指针参数；随后完成ObjectPlayer整文件的函数/状态闭环。
- 对象池释放/重用、Gate跨线程释放、队列同步问题均为静态分析；本轮没有动态并发测试、断线测试或Android运行验证。

### 4. 本轮证据

- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：MakeGhost、AddProcess、AddRefMsg接收者筛选。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：Operate先Run再处理消息队列；消息处理分支。
- `ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：_TPROCESSMSG及两条CWHQueue成员。
- `Def/Queue.h`、`Def/_OrzEx/queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：队列类型及析构清理。
- `Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：ClearAll与节点数据delete语义。

本轮未完成ObjectPlayer整文件理解闭环，审计统计不增加：常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。没有新的Android验收证据。



## 2026-12-11 18:08:00 UTC Ghost状态AddProcess泄漏路径可达性闭环

固定源码基线：`legend176/LegendOfMir2_VC` / `master`，HEAD `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。继续核对 `CPlayerObject::Operate()`、`CCharObject::Run()`、`CCharObject::AddProcess()`、`SpellXY()`与延迟魔法消息，确认上一轮提出的Ghost泄漏并非只有抽象条件，而存在一条源码可达调用链。

### 1. 可达调用链

- `ObjectEngine.cpp`中 `CCharObject::Run()` 在角色死亡超过三分钟时调用 `MakeGhost()`，随后从该分支返回FALSE。
- `CPlayerObject::Operate()`调用 `Run()` 后没有根据返回值提前退出，而是继续读取并处理 `m_DelayProcessQ`。
- `SpellXY()`的魔法攻击路径会把 `RM_DELAYMAGIC` 放入施法者自己的延迟队列；消息的 `lParam3` 保存被攻击目标指针。
- `Operate()`处理到期 `RM_DELAYMAGIC` 时，在命中伤害大于0的分支调用 `SysMsg(szMsg, 0)`。该调用是对象自身的内联消息投递，展开为 `AddProcess(this, RM_SYSMESSAGE, ...)`。
- 如果角色在本次Operate的Run阶段刚刚变为Ghost，而其延迟队列仍有到期且满足伤害条件的RM_DELAYMAGIC，后续SysMsg就会在 `m_fIsGhost == TRUE` 时调用AddProcess。
- `AddProcess()`先执行 `new _TPROCESSMSG`，之后只在 `!m_fIsGhost` 分支初始化/入队；Ghost分支没有释放该指针。因此这条特定调用链会实际触发每次一次消息结构泄漏。

### 2. 结论边界

- 这将Ghost泄漏从“AddProcess若被调用则泄漏”的条件性判断，提升为**存在明确可达的静态调用链**。
- 仍未做动态运行验证；实际发生次数取决于角色转Ghost时是否残留满足条件的延迟魔法消息及目标状态，不能推断每个Ghost都会泄漏或持续高频泄漏。
- 普通AddRefMsg广播过滤Ghost接收者的结论仍成立，但不影响上述对象自身延迟消息处理路径。
- 修复应将Ghost判断移到分配之前，或保证所有拒绝入队分支释放消息；更稳妥的方案是让消息对象使用RAII所有权。

### 3. 源码证据

- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：Run中的死亡超时MakeGhost分支、AddProcess先分配后判断Ghost。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：CPlayerObject::Operate先Run后处理延迟队列；RM_DELAYMAGIC命中分支中的SysMsg。
- `ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：SysMsg内联实现将消息投递到this自身的AddProcess。

本轮补齐的是ObjectPlayer消息分派与ObjectEngine Ghost分支之间的可达性证据，不代表ObjectPlayer整文件专项理解闭环完成。审计统计不变：常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。无动态复现，无新的Android构建、截图或移动验收证据。



## 2026-12-11 18:12:00 UTC ObjectPlayer延迟队列消息载荷释放路径复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。重新逐段读取 `CPlayerObject::Operate()` 延迟队列（ObjectPlayer.cpp约2118-2263行）、普通队列（约2265-3210行），并与 `ObjectEngine.cpp` 中 `AddDelayProcess()` 及其调用点对照。

### 1. 延迟队列消费路径没有释放pszData

- `AddDelayProcess()`允许调用者传入`pszData`，并在非空时分配`new char[nLen]`复制数据。
- `CPlayerObject::Operate()`处理到期延迟消息后统一`delete lpProcessMsg`，但该段没有像普通消息队列消费路径那样先`delete[] lpProcessMsg->pszData`。
- 因此若有延迟消息以非空pszData入队，消费后字符串缓冲区会泄漏；若消息因`UpdateDelayProcessCheckParam1()`被替换/删除，该函数会先释放pszData，说明作者原本也预期延迟消息载荷需要单独释放。
- 逐个核对本轮在`ObjectEngine.cpp`中找到的活动`AddDelayProcess()`调用点，当前看到的调用均传入`NULL`。因此**尚未证明现有活动调用链会以非空pszData触发泄漏**；该问题目前应记为通用接口的条件性所有权缺陷，而不是已确认的当前运行时泄漏。
- 后续仍需完成整个GameSvr目录调用点检索，确认是否有其他源文件以非空pszData调用。

### 2. 普通消息队列有释放，延迟队列不对称

- 普通队列在消息switch结束后统一检查`lpProcessMsg->pszData`，非空时执行`delete[]`，再delete消息结构。
- 延迟队列到期消费没有对应的载荷释放。
- `UpdateProcess()`和`UpdateDelayProcessCheckParam1()`在删除被替换消息时都显式释放pszData；这进一步确认到期消费路径的释放行为不对称。
- 两条队列仍共享之前记录的GetCount未同步读取问题；PushQ/PopQ自身有锁，不能概括成完全无锁。

### 3. ObjectPlayer完整理解仍未闭环

本轮覆盖了`Operate()`两个队列的主要消息分派和资源释放尾部，并补充了延迟消息载荷所有权差异；但ObjectPlayer文件还包含物品拾取/DB更新、角色属性重算、技能施放、装备穿脱、坐骑与召唤等模块，仍需逐项把调用者、状态变化和消息反馈关联起来。因此不增加整文件专项理解完成标记。

证据：
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：延迟队列消费删除消息结构的路径、普通队列尾部释放pszData的路径。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：AddDelayProcess复制pszData、UpdateDelayProcessCheckParam1删除消息时释放pszData，以及当前已检查的活动调用点均传NULL。

统计不变：常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。审计JSON生成时间仍为2026-12-11 15:51:57 UTC（425项read、422项understood），没有新的审计标记。未做动态测试、Android构建或移动验收。



## 2026-12-11 18:18:00 UTC GameSvr延迟消息调用点跨文件抽查

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。为验证上一轮`AddDelayProcess()`非空`pszData`是否存在活动调用，读取GameSvr目录树列出的49个C++/头文件中的24个C++实现文件，逐文件检索调用点；本轮没有把未扫描的25个文件当作已覆盖。

### 已检查范围与结果

- 已检查ObjectEngine.cpp（前轮）、ObjectEvent.cpp、ObjectMerchant.cpp、ObjectMonster.cpp、ObjectNPC.cpp、ObjectPlayerAdmin.cpp、ObjectPlayerAdminSaid.cpp、ObjectPlayerClone.cpp、ObjectPlayerSaid.cpp、ObjectScripter.cpp、ProcessEvents.cpp、ProcessMonster.cpp、ProcessNPC.cpp、Handler_CommonDB.cpp、Handler_Item.cpp、Handler_Magic.cpp、Handler_Map.cpp、ProcessUserHuman.cpp、ProcessUserMsg.cpp、SockMsg_DBSrv.cpp、SockMsg_GateComm.cpp、ThreadFuncForComm.cpp、UserInfo.cpp、Global.cpp、GameSvr.cpp等24个实现文件。
- 本轮在ObjectMonster.cpp找到3处活动AddDelayProcess调用：蜂王延迟召唤、蜂王/怪物延迟受击；逐项确认传入的pszData参数均为NULL。
- 之前ObjectEngine.cpp内已找到的活动调用点也均传NULL。
- 本轮其余已检查文件未找到AddDelayProcess调用。
- 因此目前抽查的活动调用点没有证明非空pszData载荷会进入延迟队列；但尚有GameSvr目录其余25个C++/头文件未完成检索，结论不能扩展为全目录无此调用。

### 结论

延迟队列消费时未释放非空pszData仍是接口所有权不对称问题，但在当前已检查调用范围内没有发现触发该条件的调用点。后续必须完成剩余文件扫描，并继续检查宏、函数指针或封装调用是否隐藏真实调用。

ObjectPlayer整文件专项理解仍未闭环；本轮是调用点覆盖扩展，不增加大文件理解计数。审计JSON仍为425项read、422项understood；常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。无动态测试及Android验收证据。



## 2026-12-11 18:24:00 UTC GameSvr目录AddDelayProcess直接调用扫描完成

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。继续完成上一轮剩余的GameSvr头文件检查，并回查ObjectEngine.cpp中的所有匹配项。

### 覆盖范围

- GameSvr目录共有33个`.cpp`和15个`.h`源文件，本次已逐文件检索全部48个源码文件；另有`resource.h`，不是C++实现/头文件，不计入源码调用扫描口径。
- 直接调用点集中在`ObjectEngine.cpp`和`ObjectMonster.cpp`。
- ObjectEngine.cpp中6处实际业务调用传入的`pszData`均为NULL；ObjectMonster.cpp中3处调用的`pszData`也均为NULL。
- ObjectEngine.h仅包含AddDelayProcess声明，没有其他头文件内联调用点。
- ObjectEngine.cpp中还存在`UpdateDelayProcessCheckParam1()`内部把形参`pszData`转交给AddDelayProcess()的转发调用。该转发说明接口允许非空载荷，但是否有上层以非空参数调用UpdateDelayProcessCheckParam1仍需单独核对，不能把9处直接业务调用的NULL参数扩大为所有间接入口都为NULL。

### 结论与边界

- **GameSvr全部33个cpp和15个h已完成AddDelayProcess字面调用检索**；目前直接业务调用的9处均传NULL，没有发现直接以非空pszData调用的活动点。
- 延迟队列消费路径缺少`delete[] pszData`仍是确定的所有权不对称；但尚未证明当前业务调用通过直接或间接入口把非空载荷送入该队列。
- 下一步单独核对`UpdateDelayProcessCheckParam1()`调用者与参数来源，之后继续ObjectPlayer物品/装备/技能及对象退出生命周期闭环。

本轮不增加源码理解审计标记。常规源码阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。审计JSON仍为425项read、422项understood。无动态测试及Android验收证据。



## 2026-12-11 19:12:00 UTC UpdateDelayProcessCheckParam1间接入口全目录核验

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。继续核对上一轮发现的`UpdateDelayProcessCheckParam1()`转发入口，逐文件检索GameSvr目录全部33个cpp和15个h，共48个源码文件。

### 调用者与参数来源

- 除ObjectEngine.cpp中的函数定义、ObjectEngine.h中的声明外，唯一活动调用点位于`Handler_Magic.cpp::CMagicInfo::CheckMagicLevelup()`。
- 该调用在角色魔法升级后更新/替换延迟队列中的`RM_MAGIC_LVEXP`消息，传入参数依次包含当前训练值、魔法等级、魔法ID，`pszData`明确传入`NULL`，延迟800毫秒。
- 全目录未发现其他`UpdateDelayProcessCheckParam1()`调用点。
- 函数内部会先遍历延迟队列，删除匹配的旧消息；删除前若旧消息`pszData`非空则`delete[]`，最后再调用`AddDelayProcess()`加入新消息。唯一活动调用传NULL，因此该入口当前不会制造非空载荷。

### 延迟队列pszData问题结论更新

- GameSvr全部48个cpp/h已完成`AddDelayProcess()`及`UpdateDelayProcessCheckParam1()`字面调用点检索。
- 9处直接业务`AddDelayProcess()`调用均传NULL；唯一间接更新入口的唯一活动调用也传NULL。
- 因此在当前固定源码基线、GameSvr目录的全部可见活动调用链中，**没有发现非空pszData进入延迟队列的路径**。此前确认的“到期消费未释放非空pszData”仍是通用接口所有权不对称，但目前应定性为当前已检索业务调用不可达的条件性缺陷，而不是已确认运行时泄漏。
- 该结论限于源码字面调用与当前目录；未覆盖外部二进制注入、运行时补丁或动态构造函数指针等源码外行为，也未进行动态验证。

### 证据与统计

- `Handler_Magic.cpp` SHA `0b6d9fd533f0c9df7f4231f441b483220e21b524`：唯一活动更新入口，pszData=NULL。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：更新函数释放旧载荷并转发到AddDelayProcess。
- GameSvr 48/48源码文件完成两类调用点检索。

本轮没有完成ObjectPlayer整文件或三个大文件的整文件理解闭环，不增加理解审计标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。审计JSON仍为425项read、422项understood。无动态测试及Android运行验收证据。



## 2026-12-11 19:20:00 UTC ObjectPlayer断线清理与角色消息队列生命周期复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。继续核对`ObjectPlayer.cpp`、`ObjectEngine.cpp/.h`与`UserInfo.cpp`中玩家对象初始化、断线清理、队列消费及析构关系。

### 源码证据

- `CCharObject::CCharObject()`初始化角色基础字段，但没有显式清空`m_ProcessQ`或`m_DelayProcessQ`；两队列是`ObjectEngine.h`中的对象成员。
- `CCharObject::~CCharObject()`只显式遍历并释放`m_xVisibleObjectList`，函数体内没有显式清空普通/延迟消息队列。
- `CPlayerObject::Initialize()`恢复坐标、地图、方向并加入登录/属性等消息；函数内没有显式清空两条消息队列。
- `CUserInfo::CloseUserHuman()`保存玩家位置和等级、调用SaveHumanToDB、删除可见对象并从地图移除玩家、设置`m_fIsAlive=FALSE`，清理用户物品/普通物品/魔法列表并将`CUserInfo::m_bEmpty=true`；没有对玩家对象的普通队列或延迟队列执行Pop/Drain/Cancel。
- `CPlayerObject::Operate()`延迟队列到期消息在switch处理后直接`delete lpProcessMsg`，没有逐消息释放`pszData`；普通队列则在删除消息结构前显式`delete[] pszData`。
- `CPlayerObject::Operate()`队列消费以当前GetCount快照循环出队；若断线清理后不再调度该对象，队列内未消费消息没有在CloseUserHuman中得到主动排空。
- `CPlayerObject::Constructor()`设置`m_bEmpty=true`；活动登录分配时设置false。此前已确认CloseUserHuman只重置CUserInfo的m_bEmpty，不重置CPlayerObject的m_bEmpty，因此该玩家对象槽位不会重新成为GetFreeKey可用槽位。

### 结论与边界

1. **断线清理没有显式取消/排空玩家对象的两条消息队列**，这是当前源码可直接确认的生命周期缺口。若断线时队列仍有未消费消息，则这些消息会滞留在玩家对象中；是否造成可观测资源累积，取决于断线时队列是否非空、对象何时析构及底层队列析构行为。
2. 该问题与玩家对象槽位退出后未复位`m_bEmpty`叠加：对象不进入正常复用路径，队列中的待处理消息也没有通过后续角色重新登录的Initialize自然清理。不能据此断言每次断线必然存在队列消息泄漏，因为队列可能为空。
3. 析构函数未显式清队列不等于成员对象完全不析构；成员队列仍会按C++成员析构顺序析构。此前对CWHQueue底层ClearAll删除类型与消息指针分配类型不匹配的分析仍需结合实际析构触发时机判断，不能把“CloseUserHuman未清队列”直接等同于“析构必然发生错误delete”。
4. 本轮没有动态断线压力测试，也没有改变审计JSON的整文件理解标记。

证据文件SHA：
- `ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `ObjectEngine.cpp`：`528852b610026b1a718c7427f510c9d2015885a8`
- `ObjectEngine.h`：`93a6a31cc18694a03dd99c8defea681f3b96d09d`

常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7。审计JSON仍为425项read、422项understood。无动态测试及Android验收证据。



## 2026-12-11 19:28:00 UTC CWHQueue析构、队列节点所有权与玩家对象池驻留复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。在上轮断线队列清理检查基础上，继续下钻`CWHQueue`、模板`CQueue/CList`和全局玩家对象池，区分运行期驻留与进程退出时析构行为。

### 已核实的底层实现

- 活动`CWHQueue`定义在`Def/Queue.h`，继承`CQueue<BYTE>`；析构函数调用`ClearAll()`。
- `CQueue<T>::Enqueue()`转发到`CList<T>::Insert()`，`Dequeue()`转发到`RemoveNode(m_pHead)`。
- `CList<T>::ClearAll()`默认参数为`bClearData=true,bDeleteArray=false`；逐节点调用`CListNode<T>::Clear(false)`，再删除链表节点。
- `CListNode<T>::Clear(false)`执行`delete m_pData`。对`CWHQueue : CQueue<BYTE>`而言，m_pData静态类型是`BYTE*`。
- 但GameSvr的`AddProcess()`与`AddDelayProcess()`实际将`new _TPROCESSMSG`得到的`_TPROCESSMSG*`强转为`BYTE*`入队。因此队列ClearAll在析构剩余消息时通过`delete BYTE*`回收最初由`new _TPROCESSMSG`分配的对象，分配/释放静态类型不匹配，属于未定义行为风险；且消息结构的`pszData`独立分配，ClearAll没有读取或释放该成员。
- `CPlayerObject`对象存储于全局`CStaticArray<CPlayerObject> g_xPlayerObjectArr(10000)`，数组构造时一次性`new T[nSize]`，正常运行期间玩家对象不是每次登录动态new、每次断线delete。
- 活动登录`LoadPlayer()`从数组取槽并设置`m_bEmpty=false`；`CloseUserHuman()`没有将玩家对象的`m_bEmpty`复位。因此已登录过的槽位不会按IsEmpty条件重新进入空闲集合，且玩家对象及其两个队列在服务器进程运行期间继续驻留。
- `CloseUserHuman()`不主动Drain两条队列。故断线时若队列仍有未消费消息，这些消息和其数据缓冲会留在静态玩家对象的队列中，至少持续到进程退出时对象数组析构；不是断线时立刻释放。
- `AddProcess()`和`AddDelayProcess()`都忽略`PushQ()`返回值。底层`CList::Insert()`在分配链表节点失败时返回false；该情况下消息对象（以及可能已分配的pszData）没有入队，也没有在调用者释放，构成内存分配失败条件下的消息载荷泄漏路径。未进行内存故障注入。

### 结论分层

1. **运行期驻留：** 断线清理未排空消息队列 + 玩家对象池槽位未复位，意味着残留队列消息不会通过后续登录复用该槽自然清理；若队列非空，消息驻留到服务器进程结束。这是由静态对象池和活动登录/登出路径共同支持的条件性结论。
2. **进程退出析构：** CWHQueue析构会ClearAll剩余节点，但通过BYTE*删除原本new _TPROCESSMSG的对象，释放类型不匹配；同时不会释放消息内部单独分配的pszData。需要把它与普通运行期消息消费的显式delete[]区分。
3. **入队失败：** CList节点分配失败时PushQ返回false，但AddProcess/AddDelayProcess忽略返回值，造成未入队消息对象泄漏；这是低内存/分配失败条件，不代表常规队列已满，因为当前活动CList是动态链表而非固定容量循环队列。
4. 不将以上静态风险报告为已动态复现；需要后续用断线队列残留测试、内存故障注入和ASan/兼容运行环境验证。

### 证据文件SHA

- `Queue.h`：`bfaeba74c3e6903312b8b3730527319302050da3`
- `_OrzEx/queue.h`：`9d34c0a7bb518389294f7b7ab9ba77e10318002a`
- `_OrzEx/list.h`：`bb4eafda14cf29f05624fc48be8ce86725e818c4`
- `StaticArray.h`：`0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`
- `Global.cpp`：全局玩家数组定义在第48行，文件SHA `9243d4080a89eda83695944b173e6a761935ee94`
- `ObjectEngine.cpp`：`528852b610026b1a718c7427f510c9d2015885a8`
- `ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`

本轮不改变整文件阅读/理解审计数字。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解闭环4/7；审计JSON仍为425项read、422项understood。无动态测试及Android验收证据。


## 2026-12-11 19:36:00 UTC DBR_MAKEITEMRCD2断线后回包生命周期追踪

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮沿上轮发现的临时装备异步创建链，追踪GameSvr请求、DBSvr转发与回包，以及断线清理的指针状态。

### 调用链证据

1. `ObjectPlayer.cpp::CPlayerObject::UpdateItemToDB()`在临时MakeIndex条件下构造`DB_MAKEITEMRCD2`，消息`Def.nRecog`直接填入`(int)this`，即当前`CPlayerObject*`。随后通过`SendRDBSocket()`异步发送请求。
2. DBSvr的`ServerCommSockMsg.cpp`识别`DB_MAKEITEMRCD2`，解码物品请求数据并放入DB处理队列。
3. `ProcessDBMsg.cpp`处理该请求时调用`MakeNewItem(..., pSendBuff->DefMsg.nRecog)`，将请求头中的`nRecog`原样传给`MakeNewItem()`。
4. `MakeNewItem()`数据库INSERT成功后构造`DBR_MAKEITEMRCD2`回包，并把同一个`nRecog`原样写回响应头；数据库失败则直接返回FALSE，没有对应失败回包。
5. GameSvr的`SockMsg_DBSrv.cpp`收到`DBR_MAKEITEMRCD2`后，将`DefMsg.nRecog`直接强转为`CPlayerObject*`并解引用，读取`pPlayerObject->m_pUserInfo`；没有验证对象是否仍处于登录态、该指针是否对应当前会话、回包是否过期，也没有检查`pUserInfo`或其`m_pxPlayerObject`是否为空。随后将新物品加入`pUserInfo->m_lpTItemRcd`，并通过`pUserInfo->m_pxPlayerObject`发送`SM_ADDITEM`。

### 与断线清理的交叉核对

- `CUserInfo::CloseUserHuman()`清理玩家物品列表并将`CUserInfo::m_bEmpty=true`，但没有把`CUserInfo::m_pxPlayerObject`置NULL，也没有把`CPlayerObject::m_pUserInfo`置NULL。
- `CPlayerObject`与`CUserInfo`均来自GameSvr全局固定数组：`g_xPlayerObjectArr(10000)`和`g_xUserInfoArr(10000)`，不是断线时立刻delete的堆对象。
- Gate断线/关闭流程在`SockMsg_GateComm.cpp`中按`wUserListIndex`取出固定数组中的`CUserInfo*`，设置LOGOFF并送入登录登出队列；处理线程调用CloseUserHuman。Gate断线分支也将用户对象标记为空并从活动列表移除。
- 因而DB回包若在CloseUserHuman清理之后到达，旧的`CPlayerObject*`及其`m_pUserInfo`地址仍可能指向固定数组内的对象；回包处理没有会话代次或登录状态校验，会把物品追加到已清理的用户物品链表，并尝试经该用户对象的玩家指针发送消息。此为静态可达的过期回包处理缺口；实际发生要求DB成功回包晚于登出清理，尚无动态时序复现。
- 如果同一`CUserInfo`固定槽位在旧回包到达前已被新会话复用，旧玩家对象的`m_pUserInfo`仍指向该槽位内存，回包有可能把旧请求的物品写入新会话的物品列表并使用新会话的`m_pxPlayerObject`发送。当前已确认固定数组地址和未清空反向指针，但尚未完整闭环Gate槽位复用与异步回包交错的时序，因此将“串会话污染”保留为待验证风险，不作为已确认发生的缺陷。
- DB失败无失败回包还会使GameSvr侧缺少明确的异步请求终结通知；需与此前已发现的拾取/入包状态窗口一起处理，但不能把失败回包缺失等同于断线UAF。

### 修复方向（研究建议，尚未改原始源码）

- 不再把进程内裸指针作为跨服务异步请求的会话标识；使用稳定玩家ID + 会话代次/请求ID。
- 回包回到GameSvr后先在受控会话表中验证请求仍属于活动会话，再修改物品列表或发客户端消息；过期回包应明确丢弃并释放载荷。
- 登出时取消或标记该会话的未完成异步请求；玩家对象和用户槽位的回收必须与异步请求生命周期协调。
- DB端必须对成功/失败都发送终结响应，GameSvr按请求ID收敛成功、失败、取消三种状态。

### 证据文件SHA

- `ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `SockMsg_DBSrv.cpp`：`4620b39f686b840d3dc2b2699454b556471de7b6`
- `ServerCommSockMsg.cpp`：`54c831e23ddd369d663fbedc228f0bc5119a2875`
- `ProcessDBMsg.cpp`：`7a866757276d25428950114be6df3db989ea7ba3`
- `UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`
- `ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`
- `Global.cpp`：`9243d4080a89eda83695944b173e6a761935ee94`

本轮是跨文件调用链理解新增，不改变常规395项及专项7个大文件的整文件审计标记；无动态断线竞态测试、无Android新构建或视觉验收证据。


## 2026-12-11 普通装备UPDATE持久化调用点全目录复核（纠正先前未发现调用者的结论）

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。为确认普通装备耐久是否存在独立UPDATE持久化路径，本轮按Git树枚举GameSvr目录49个代码/头文件条目，逐个核对全部活动CPP源文件中的`UpdateItemToDB`、`_ITEM_ACTION_UPDATE`、`_ITEM_ACTION_PICKUP`和`_ITEM_ACTION_THROW`调用。此前progress中“当前已检查GameSvr调用点没有找到UPDATE调用者”的说法需要纠正。

### 实际发现的调用点

1. `ObjectPlayer.cpp::CPlayerObject::UpdateItemToDB()`是成员实现，支持CREATE/THROW/PICKUP/UPDATE等动作。文件内直接调用为拾取路径`UpdateItemToDB(lptItemRcd, _ITEM_ACTION_PICKUP)`。
2. `ObjectPlayerAdmin.cpp::CPlayerObject::CmdChangeItemPrefix()`在修改装备`szPrefixName`后调用成员`UpdateItemToDB(lpUserItemRcd, _ITEM_ACTION_UPDATE)`，成功后向角色队列投递`RM_ITEMUPDATE`。因此UPDATE动作并非完全没有调用者；已找到的活动调用场景是GM/管理命令修改装备前缀。
3. `UserInfo.cpp::CUserInfo::UserDropItem()`在`DropItemDown()`成功后调用`m_pxPlayerObject->UpdateItemToDB(lpTItemRcd, _ITEM_ACTION_THROW)`，随后无条件从`m_lpTItemRcd`移除物品节点，没有检查DB更新返回值。这进一步支持此前关于丢弃DB失败时内存地图、内存物品链表和数据库记录可能分叉的风险。
4. 在本轮枚举并读取的GameSvr活动CPP文件中，没有发现普通装备耐久扣减后专门调用`_ITEM_ACTION_UPDATE`的路径。唯一找到的UPDATE动作调用仅由`CmdChangeItemPrefix()`触发，虽然UPDATE SQL会同时写入DURA、DURAMAX和btValue等字段，但不能因此认定耐久变化会自动持久化。当前更准确结论是：**UPDATE接口有活动调用者，但已定位调用只服务于前缀修改；尚未发现普通装备耐久变化触发该UPDATE接口的活动路径。**
5. SQL UPDATE的值映射仍存在`btValue[5]`重复填入VALUE5和VALUE6、漏掉`btValue[4]`的问题；该错位同时影响THROW/PICKUP/UPDATE路径，需结合物品属性定义继续评估实际影响。

### 本轮结论边界

- 此次检查覆盖GameSvr目录中枚举到的全部活动CPP文件；结论限于该目录当前固定源码基线，不代表外部模块或运行时注入行为。
- 没有动态数据库故障注入，也没有实际装备耐久消耗/重登对照测试。
- 对此前“没有UPDATE调用者”的说法作明确纠正：应改为“找到一个UPDATE调用者，场景为CmdChangeItemPrefix；未发现普通装备耐久变化路径调用UPDATE”。

### 证据文件SHA

- `ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `ObjectPlayerAdmin.cpp`：`a0672969cdc802d5e29310ea6bb66f0180575e84`
- `UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`
- `ProcessUserHuman.cpp`：`9fc896a8d16b56caf85c913d4971c69667b1e46a`
- `ProcessUserMsg.cpp`：`3a5c53a1ad2b8cee2195aad872ff9ebe9b7645f1`

整文件审计数字不变：常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。该轮为已覆盖文件的跨文件调用点复核，不新增整文件阅读标记；无Android构建、模拟器截图或移动验收证据。


## 2026-12-11 装备属性槽错位与实际耐久扣减路径复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮继续核实前轮发现的SQL属性槽错位，并将GameSvr全部代码/头文件中`nDura`写入点与UPDATE持久化调用点交叉检查。

### 一、btValue[14]的实际业务语义与数据库错位

`Handler_Item.cpp::CStdItemSpecial::GetUpgradeStdItem()`与`UpgradeRandomItem()`显示：

- 武器属性：`btValue[0]`破坏/DC，`[1]`魔力/MC，`[2]`道术/SC，`[3]`幸运相关，`[4]`诅咒，`[5]`准确，`[6]`攻击速度，`[7]`强度；后续槽位还用于鉴定/附加标志等。
- 防具属性：`[0]`防御/AC，`[1]`魔防/MAC，`[2]`破坏/DC，`[3]`魔力/MC，`[4]`道术/SC。
- 首饰属性：`[0]`准确/AC附加，`[1]`敏捷/MAC附加，`[2]`破坏/DC，`[3]`魔力/MC，`[4]`道术/SC。
- `btValue`是按装备类型复用的14槽数组，不能用一种装备的索引解释所有类型。

`ObjectPlayer.cpp::UpdateItemToDB()`在CREATE、THROW、PICKUP、UPDATE四个SQL参数列表中都出现同一错误：VALUE1-4正确对应索引0-3，之后却把`btValue[5]`连续写入VALUE5和VALUE6，跳过`btValue[4]`。结果是：
- 武器诅咒槽`btValue[4]`不持久化，准确值`btValue[5]`被重复写入诅咒/准确对应的数据库槽位。
- 防具和首饰的道术槽`btValue[4]`不持久化；VALUE6也会被错误填入准确槽数据。
- 这不是单一UPDATE动作问题，CREATE、PICKUP、THROW和UPDATE都共用相同的错位参数序列；新造装备、拾取和丢弃转移均可能写坏属性值。
- SQL脚本定义14个独立TINYINT列，因此不存在数据库列数不足导致的合理省略。

### 二、普通装备耐久的真实扣减路径

本轮按Git树枚举GameSvr目录内全部49个CPP/H文件条目，逐一检查`nDura`增减赋值与`UpdateItemToDB`调用：

1. `ObjectEngine.cpp::DoDamageDress()`：受伤后扣减当前衣服耐久，耐久耗尽时清空装备槽并投递`RM_DURACHANGE`、`RM_FEATURECHANGED`；未调用`UpdateItemToDB()`。
2. 同一函数循环检查8个已装备物品槽，随机扣减其耐久；耗尽时清空装备槽并投递属性/耐久变更消息；未调用`UpdateItemToDB()`。
3. `ObjectEngine.cpp::DoDamageWeapon()`：攻击后按伤害扣减武器耐久；耗尽时清空武器槽并重算属性；只投递`RM_DURACHANGE`，未调用`UpdateItemToDB()`。
4. `ObjectPlayer.cpp`中`nDura--`和`nDura -= 5`发生在`CanUseBujuk()`取得的通用消耗品/符咒路径，属于一般物品耐久消耗，不是普通装备UPDATE调用。
5. `Handler_Item.cpp::UpgradeRandomItem()`中的nDura/nDuraMax赋值是随机装备生成时增加初始耐久，不是运行中装备损耗。
6. 全目录唯一已定位的`_ITEM_ACTION_UPDATE`调用仍为`ObjectPlayerAdmin.cpp::CmdChangeItemPrefix()`修改装备前缀；没有发现`DoDamageDress()`、`DoDamageWeapon()`或装备槽随机损耗路径触发该UPDATE。

### 三、持久化影响与结论边界

- 现有证据表明，普通装备在运行中扣减耐久后主要更新内存记录并通知客户端；这些扣减路径没有主动触发普通装备UPDATE SQL。
- 前序已核实`SaveHumanToDB()`保存角色基础、技能和通用物品记录，不序列化`m_lpTItemRcd`普通装备链表；普通装备由独立PICKUP/THROW持久化。因此在没有其他数据库更新机制的当前GameSvr调用路径下，普通装备耐久变化可能在重新登录后恢复为数据库上次保存的数值。该推断尚需动态“扣耐久—登出—重登”测试确认。
- 装备耐久耗尽时，代码清空玩家装备槽，但未在上述路径中直接将该装备从普通物品链表移除或执行数据库删除；需继续追踪`SetEmptyDress/SetEmptyUseItem/SetEmptyWeapon`的对象所有权与数据库状态同步。
- 不能把通用消耗品`CanUseBujuk()`的nDura变化误报成普通装备耐久持久化；两者属于不同物品记录/处理路径。

### 证据文件SHA

- `Handler_Item.cpp`：`535128404c6e7c95ab5963425b03ad5d3feedfb1`
- `ObjectEngine.cpp`：`528852b610026b1a718c7427f510c9d2015885a8`
- `ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `ObjectPlayerAdmin.cpp`：`a0672969cdc802d5e29310ea6bb66f0180575e84`
- `ItemHandler.h`：`c8fa838ea4e712a21fae780b3152d4c2ec0cfc93`
- `create_tbl_useritem.sql`：`c072b1746b2d1ac95a84c6b8364f4aa593b348cc`
- `ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`

本轮是已覆盖文件的属性语义和全目录写入点交叉核验，不修改整文件审计状态。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未进行重登动态验证或Android验收。


## 2026-12-11 装备耐久耗尽后的槽位、背包对象与登出保存路径闭环

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮追踪`SetEmptyDress()`、`SetEmptyUseItem()`、`SetEmptyWeapon()`的定义及调用者，并核对`CloseUserHuman()`和`SaveHumanToDB()`。

### 1. SetEmpty系列只清空角色装备索引，不删除物品记录

`GameSvr.h`中`CUserInfo`拥有三类不同数据：
- `m_THumanRcd.szTakeItem[]`：角色装备槽所保存的MakeIndex；
- `m_lpTItemRcd`：普通装备/物品记录链表；
- `m_lpTGenItemRcd`：通用物品链表。

三个内联方法只对`m_THumanRcd.szTakeItem[]`对应槽执行ZeroMemory，并将首字节设为'0'：
- `SetEmptyWeapon()`清空武器槽；
- `SetEmptyDress()`清空衣服槽；
- `SetEmptyUseItem(i)`清空指定装备槽。

它们没有从`m_lpTItemRcd`删除对应节点，也没有delete物品记录，更没有发送数据库删除或UPDATE请求。

`GetItem()`、`GetUseItem()`通过MakeIndex在`m_lpTItemRcd`中查找物品；装备槽只保存索引引用，不拥有/持有独立的装备对象副本。因此装备耐久归零后，物品记录仍留在普通物品链表中，只是失去装备槽引用。背包重量遍历也按整条`m_lpTItemRcd`计算，未排除刚刚损坏并清空装备槽的记录。

### 2. 登出保存会保存空装备槽，但不会保存普通装备最新耐久

`CloseUserHuman()`在清理对象前先调用`SaveHumanToDB()`。后者将整个`m_THumanRcd`编码发送，其中包含已经被SetEmpty系列清空的`szTakeItem[]`；因此正常执行到登出保存时，装备槽空值会进入角色记录保存请求。

但`SaveHumanToDB()`只额外编码技能和通用物品记录，没有遍历/序列化`m_lpTItemRcd`普通装备链表。普通装备由独立物品数据库路径管理。故当前静态路径表现为：
- 装备耐久耗尽：内存中耐久归零、装备槽索引清空；
- 登出保存：角色装备槽清空值写入角色记录；
- 普通装备记录本身没有在这条保存请求中删除或更新；
- 普通装备数据库记录可能仍保留旧耐久，重登后物品作为未装备物品重新加载，耐久可能恢复旧值。

### 3. 结论边界

- 已由内联方法和调用链直接确认“只清装备槽，不删除普通物品链表记录”。
- 已确认登出保存包含`m_THumanRcd`，且不包含普通装备链表序列化。
- “重登后旧耐久恢复”仍是静态数据流推断；尚未执行真实DB扣耐久、登出、重登对照测试。
- 尚需继续核对DBSvr的`DB_SAVEHUMANRCD`处理是否仅保存角色结构，以及`DB_LOADHUMANRCD2`如何按MakeIndex恢复普通物品与装备槽映射，避免把未核实的DB端行为写成运行事实。

### 证据文件SHA

- `GameSvr.h`：`30cc2a95b456c817df0755420814051208446d5c`
- `UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `ObjectEngine.cpp`：`528852b610026b1a718c7427f510c9d2015885a8`

本轮为跨文件调用/数据结构生命周期闭环，不新增整文件阅读标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未进行DB动态重登测试或Android验收。


### DBSvr侧补充核验：普通装备加载与角色装备槽保存分离

在前述闭环基础上继续读取`DBSvr/ProcessDBMsg.cpp`，补齐DB端证据：

- `SaveHumanRcd()`只执行`UPDATE TBL_CHARACTER`，写入角色属性以及10个装备槽MakeIndex字段；没有更新`TBL_CHARACTER_ITEM`普通装备表。
- `DB_SAVEHUMANRCD`分支依次调用`SaveHumanRcd()`、`SaveHumanMagicRcd()`和`SaveGenItemRcd()`，没有普通装备链表写回。
- `GetHumanItemRcd()`从`TBL_CHARACTER_ITEM`按角色名查询普通装备行，逐条恢复MakeIndex、标准索引、`FLD_DURA`、`FLD_DURAMAX`及属性槽，并放入待回传列表。
- `GetLoadHumanRcd()`在加载角色时单独读取普通装备记录，并把每条`_TUSERITEMRCD`编码回GameSvr。
- 因此“角色装备槽保存”和“普通装备记录持久化”是两个独立数据库对象/流程。装备耐久损耗没有UPDATE普通装备表时，登出只清空装备槽索引，并不会同步损坏后的耐久值；下次加载仍从`TBL_CHARACTER_ITEM.FLD_DURA`读取此前数据库值。该静态路径已跨GameSvr与DBSvr闭环，动态重登验证仍待执行。

补充证据：`DBSvr/ProcessDBMsg.cpp` SHA `7a866757276d25428950114be6df3db989ea7ba3`；此前`GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`，`UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`。


## 2026-12-11 普通装备数据库加载字段完整性复核：btValue[13]未初始化

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。在继续核对装备记录重登恢复路径时，发现此前属性映射问题之外还有一个独立的加载缺陷。

### 1. DBSvr读取普通装备记录时漏读第14个属性槽

`DBSvr/ProcessDBMsg.cpp::GetHumanItemRcd()`：
- 对每条数据库记录执行`new _TUSERITEMRCD`，不是值初始化或`ZeroMemory`。
- 逐项赋值`btValue[0]`至`btValue[12]`，对应`FLD_VALUE1`至`FLD_VALUE13`。
- 没有给`btValue[13]`赋值，也没有先清零整个结构。
- 随后将该结构加入普通装备链表，供GameSvr加载。

而GameSvr的`UpdateItemToDB()` THROW/PICKUP/UPDATE SQL参数均包含`FLD_VALUE14`，并从`lpMakeItemRcd->btValue[13]`取值。因此：
- 从DB加载的普通装备对象，其第14属性槽在C++层未初始化；
- 如果该对象随后进入会写入VALUE14的THROW/PICKUP/UPDATE路径，可能把未初始化堆内存值写入数据库；
- 该未初始化字段还可能参与后续装备属性/客户端数据处理，实际影响取决于标准装备逻辑是否读取第14槽。
- 目前没有确认第14槽是否在所有装备类别中具有可见业务语义；不应把该字段直接等同于某个具体装备属性。

### 2. 与此前btValue[4]/[5]错位是两个不同缺陷

- 写入端SQL参数序列将`btValue[5]`重复用于VALUE5、VALUE6，漏掉`btValue[4]`，影响CREATE注释实现及活动THROW/PICKUP/UPDATE参数序列。
- 读取端`GetHumanItemRcd()`只读取VALUE1-13，遗漏VALUE14，且没有清零目标结构。
- 修复时必须分别处理：正确逐槽映射0-13，以及在读取前将结构初始化为零；不能只修复索引4/5就认为完整。

### 3. DB→GameSvr加载链

- DBSvr的`GetLoadHumanRcd()`先调用`GetHumanItemRcd()`取得普通装备列表，将每条`_TUSERITEMRCD`编码到`DBR_LOADHUMANRCD2`数据块。
- GameSvr的`SockMsg_DBSrv.cpp`收到DBR_LOADHUMANRCD2后，将整块数据放入`CReadyUserInfo2::pszData`并加入ready队列。
- `ProcessLogin.cpp::LoadPlayer(CReadyUserInfo2*, CUserInfo*)`随后按数量逐条解码完整`_TUSERITEMRCD`，加入`m_lpTItemRcd`。
- 因此DB端未初始化的第14属性字节会被编码、传输并在GameSvr端完整解码，缺陷不会在传输层自动修复。

### 证据文件SHA

- `DBSvr/ProcessDBMsg.cpp`：`7a866757276d25428950114be6df3db989ea7ba3`
- `GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `GameSvr/SockMsg_DBSrv.cpp`：`4620b39f686b840d3dc2b2699454b556471de7b6`
- `GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`

本轮为跨DBSvr/GameSvr字段完整性复核，不修改整文件审计标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未进行内存检测、数据库故障注入或Android验收。


## 2026-12-11 btValue[13]业务语义边界复核（收窄未初始化字段影响判断）

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮针对上一轮发现的`GetHumanItemRcd()`未写入`btValue[13]`，继续核对结构定义、装备属性计算和随机生成代码，避免把“14槽数组中的第14字节”未经证据就称为实际业务属性。

### 1. 结构与读取/写入事实

- `Def/Protocol.h`定义`_TMAKEITEMRCD::btValue[14]`和`_TUSERITEMRCD::btValue[14]`，两者均固定包含14个BYTE。
- `DBSvr/ProcessDBMsg.cpp::GetHumanItemRcd()`只读取VALUE1-13至索引0-12；新分配的`_TUSERITEMRCD`没有整体清零，因此索引13在该加载函数中未初始化。
- `ObjectPlayer.cpp::UpdateItemToDB()`的THROW/PICKUP/UPDATE SQL参数会把索引13传给VALUE14，故未初始化字节存在被写回数据库的静态数据流。
- 该仓库SQL脚本定义了14个TINYINT列，但脚本表名为旧式`TBL_USERITEM`，当前DBSvr查询使用`TBL_CHARACTER_ITEM`；不能直接用此脚本断言部署表schema完全一致。运行代码明确引用FLD_VALUE14，足以确认代码契约预期有该列，但部署schema仍需核实。

### 2. btValue[13]是否参与装备业务属性：当前证据不足

- `Handler_Item.cpp::GetUpgradeStdItem()`中一段旧实现整体被注释；活动实现的属性合成只明确读取索引0-7，并在部分分支读取索引10作为NeedIdentify标记。
- `UpgradeRandomItem()`活动实现目前可见的随机强化写入索引0-7；没有发现对索引13的赋值。
- 本轮读取的活动装备属性生成/合成逻辑未发现索引13被直接用于攻击、防御、魔法、道术或耐久计算。
- 因此，当前可确认的是“索引13未初始化，且可沿THROW/PICKUP/UPDATE写入VALUE14”；不能确认其会直接改变角色战斗属性、装备显示或伤害计算。它可能是保留槽、扩展槽或被其他未覆盖模块使用，需全仓进一步检索后才能定性。

### 3. 重要影响分层

1. **确定问题**：DB加载结构未初始化btValue[13]，且没有从VALUE14读取。
2. **确定传播路径**：该字节随完整`_TUSERITEMRCD`跨DBSvr/GameSvr编码传输。
3. **条件性写回风险**：对象后续进入THROW/PICKUP/UPDATE SQL路径时，索引13可能被写入VALUE14。
4. **尚未证实**：该字节影响游戏属性、客户端表现或造成实际数据破坏；尚无堆内存检测、SQL记录对照或动态装备操作复现。

建议修复时仍将整个`_TUSERITEMRCD`先清零，并按部署schema逐项读取VALUE1-14；即使索引13当前没有业务消费者，也应保证协议结构初始化确定性。

### 证据文件SHA

- `Def/Protocol.h`：`7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`
- `DBSvr/ProcessDBMsg.cpp`：`7a866757276d25428950114be6df3db989ea7ba3`
- `GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `GameSvr/Handler_Item.cpp`：`535128404c6e7c95ab5963425b03ad5d3feedfb1`
- `SQL_Scripts/create_tbl_useritem.sql`：`c072b1746b2d1ac95a84c6b8364f4aa593b348cc`

本轮是已有发现的业务语义复核和结论收窄，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。无动态验证或Android验收。


## 2026-12-11 Gate用户槽位复用与DBR_MAKEITEMRCD2旧回包：串会话污染路径进一步闭环

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 1. CUserInfo槽位确实可在登出后重新分配

- `Global.cpp`定义`CStaticArray<CUserInfo> g_xUserInfoArr(10000)`。
- `GateInfo.cpp::OpenNewUser()`通过`g_xUserInfoArr.GetFreeKey()`分配槽位；分配后设置`m_bEmpty=false`，重置`m_pxPlayerObject=NULL`，并写入新socket、Gate索引、服务端索引等会话信息。
- `UserInfo.cpp::CloseUserHuman()`完成保存和清理后设置`m_bEmpty=true`，因此该CUserInfo槽位重新满足`GetFreeKey()`的可分配条件。
- `CloseUserHuman()`没有将旧玩家对象的`m_pUserInfo`置NULL；也没有把`m_pxPlayerObject`置NULL。之后新会话OpenNewUser会把同一个CUserInfo槽位的`m_pxPlayerObject`重置为NULL，再由新LoadPlayer设置为新玩家对象。

### 2. 玩家对象与用户信息之间的反向指针形成可复用的旧引用

- 活动`ProcessLogin.cpp::LoadPlayer(CReadyUserInfo2*, CUserInfo*)`从`g_xPlayerObjectArr`分配玩家对象，设置`m_bEmpty=false`、`m_nArrIndex`，并令该玩家对象的`m_pUserInfo=pUserInfo`。
- 已登录玩家对象的`m_bEmpty`在CloseUserHuman中没有复位；与此前对象池研究一致，玩家对象槽不会按IsEmpty条件重新分配。因此旧玩家对象作为固定数组对象继续存在，其`m_pUserInfo`仍指向原CUserInfo槽位。
- 新会话复用同一个CUserInfo槽位时，会分配另一个可用玩家对象，并将新玩家对象的`m_pUserInfo`也设为该同一个CUserInfo地址。旧玩家对象仍保留同一地址的反向指针。

### 3. DBR_MAKEITEMRCD2回包可将旧物品写入新会话

此前已核实：
- `ObjectPlayer.cpp::UpdateItemToDB()`发送临时物品请求时把当前`CPlayerObject*`作为`Def.nRecog`。
- DBSvr成功后将相同`nRecog`原样放入`DBR_MAKEITEMRCD2`回包。
- `SockMsg_DBSrv.cpp`收到回包后把该裸指针转回旧`CPlayerObject*`，取`pPlayerObject->m_pUserInfo`，向该CUserInfo的`m_lpTItemRcd`添加新物品，然后通过`pUserInfo->m_pxPlayerObject`发送`SM_ADDITEM`。没有核验该CUserInfo槽位当前会话是否仍等于发起请求的会话，也没有核验旧玩家对象是否仍在线。

由此形成具体静态可达时序：
1. 会话A使用CUserInfo槽位U和玩家对象P发出DB_MAKEITEMRCD2，nRecog=P。
2. 会话A登出，CloseUserHuman清理U的物品链表并令U.m_bEmpty=true；P仍保留P.m_pUserInfo=U。
3. 新会话B复用U，OpenNewUser重置U.m_pxPlayerObject，LoadPlayer为B分配新玩家对象Q并设置U.m_pxPlayerObject=Q、Q.m_pUserInfo=U。
4. A的DB成功回包迟到，回包仍带P；处理代码通过P.m_pUserInfo取得U，将A的物品追加到当前U的物品链表（此时属于B），并通过U.m_pxPlayerObject即Q向B发送SM_ADDITEM。

这不再只是“潜在旧指针”抽象风险：静态代码已经闭环证明用户槽位可复用、旧玩家对象保留指向该槽位的反向指针、回包按旧玩家对象取回可复用槽位、最终发送使用槽位当前玩家对象。**因此串会话污染是可达的静态缺陷路径**。但尚未通过延迟DB回包与快速重登的动态测试确认实际运行时序；报告中不声称已经实测发生。

### 4. 并发与修复边界

- `CloseUserHuman()`自身持有`CUserInfo::Lock()`，但`SockMsg_DBSrv.cpp`的`DBR_MAKEITEMRCD2`分支没有在访问`m_pUserInfo`、插入物品链表和发送消息前获取同一用户锁；登出清理与回包处理还存在未同步并发访问风险。
- 修复不能只在登出时把旧玩家对象的`m_pUserInfo`置NULL，因为该指针和请求回包可能并发；也不能只判断`m_bEmpty`，因为槽位可能已被新会话重新占用。
- 应以稳定会话令牌（用户槽位索引+单调递增会话代次，或不可复用request/session ID）关联请求；回包必须验证令牌仍匹配当前会话，且验证与物品插入/发送在同一同步保护下完成。过期响应丢弃并释放载荷；DB失败也应有终结响应。

### 证据文件SHA

- `GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`
- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`
- `GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`
- `GameSvr/SockMsg_DBSrv.cpp`：`4620b39f686b840d3dc2b2699454b556471de7b6`
- `GameSvr/Global.cpp`：`9243d4080a89eda83695944b173e6a761935ee94`
- `Def/StaticArray.h`：`0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`

本轮为跨文件会话生命周期和异步回包路径深入复核，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。无动态并发测试、DB延迟注入或Android验收。


## 2026-12-11 DB回包线程归属与CUserInfo锁保护复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮继续验证上一轮旧DB回包串会话路径是否存在同步保护，以及数据库回包实际在哪个线程处理。

### 1. DB回包处理运行在GameSvr窗口消息线程

- `MainWndProc.cpp`将DB socket注册为`WSAAsyncSelect`消息通知，窗口消息分发中对`_IDM_SERVERSOCK_MSG`调用`OnClientSockMsg()`。
- `OnClientSockMsg()`收到`FD_READ`后同步调用`recv()`，随后直接调用`ProcReceiveBuffer()`。
- `ProcReceiveBuffer()`在当前调用栈中解析`DBR_MAKEITEMRCD2`并执行物品链表插入及客户端发送，没有把该分支投递到玩家对象队列，也没有切换到ProcessUserHuman线程。
- 因此DBR_MAKEITEMRCD2回包处理发生在GameSvr窗口消息线程；它与独立的ProcessUserHuman线程、Gate IOCP worker线程并行运行。

### 2. 登出清理有锁，但异步回包分支没有使用同一把锁

- `CUserInfo`继承`CIntLock`。
- `CUserInfo::CloseUserHuman()`在函数入口Lock，执行角色保存、普通物品链表释放、置`m_bEmpty=true`后Unlock。
- `GateInfo.cpp::OpenNewUser()`分配并初始化用户槽位时也调用该用户对象的Lock/Unlock。
- `ProcessLogin.cpp`在部分玩家对象/用户指针绑定操作中显式调用Lock/Unlock。
- 但`SockMsg_DBSrv.cpp::DBR_MAKEITEMRCD2`分支没有调用`pUserInfo->Lock()`，直接读取`m_pUserInfo`、追加`m_lpTItemRcd`节点、读取当前`m_pxPlayerObject`并发送消息。
- `ProcessUserHuman.cpp`调用`pUserInfo->Operate()`前也没有围绕整个Operate取得CUserInfo锁；该线程会访问玩家对象、装备与用户物品列表。
- 因而CloseUserHuman内部锁不能保护无锁的回包分支，也不能单凭“CloseUserHuman持锁”就排除物品链表释放与旧回包插入之间的数据竞争。

### 3. 并发结论进一步收窄

现在有两个彼此独立的风险：
1. **会话代次缺失导致的逻辑串会话**：旧玩家对象仍指向可复用的CUserInfo槽位，迟到回包可把旧物品追加到新会话并经新玩家对象发送。上一轮已完成静态时序闭环。
2. **物品链表并发读写/释放**：CloseUserHuman持锁清理物品链表，但DBR_MAKEITEMRCD2不取同一把锁；窗口消息线程回包可能与ProcessUserHuman线程Operate及登出清理并行，存在链表并发访问风险。需要核对Operate各读写路径及Gate登出队列的具体交错条件，当前不宣称已动态复现。

### 4. 证据文件SHA

- `GameSvr/MainWndProc.cpp`：本轮读取源码，需以固定基线仓库内容为准。
- `GameSvr/SockMsg_DBSrv.cpp`：`4620b39f686b840d3dc2b2699454b556471de7b6`
- `GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`
- `GameSvr/ProcessUserHuman.cpp`：本轮读取源码，需以固定基线仓库内容为准。
- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `GameSvr/GameSvr.h`：`30cc2a95b456c817df0755420814051208446d5c`
- `GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`
- `GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`

本轮为线程归属与锁保护交叉核验，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未执行并发压力测试、锁竞争检测或DB延迟注入。


## 2026-12-11 普通物品链表并发访问路径再核验：Operate无锁调用与登出释放交错

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮继续检查前述DB回包与CloseUserHuman是否共享锁，并核对游戏主循环是否会在用户锁外访问同一普通物品链表。

### 1. CUserInfo::Operate并未取得CUserInfo锁

`ProcessUserHuman.cpp`活动循环对在线用户调用`pUserInfo->Operate()`，调用前没有Lock/Unlock。
`UserInfo.cpp::CUserInfo::Operate()`直接执行可视范围刷新、时间状态更新，再调用`m_pxPlayerObject->Operate()`；整个函数没有获取`CUserInfo::Lock()`。
`ObjectPlayer.cpp::CPlayerObject::Operate()`进一步运行角色状态与延迟消息处理，且角色操作中会访问`m_pUserInfo`指向的用户数据。

### 2. 同一普通物品链表存在无锁访问者

- `UserInfo.cpp::GetItem()`遍历`m_lpTItemRcd`，没有在函数内部加锁。
- `ObjectPlayer.cpp::SendBagItems()`直接读取链表数量、获取头节点、逐节点读取`_TUSERITEMRCD`并编码发送，函数内部没有Lock/Unlock。
- `SockMsg_DBSrv.cpp::DBR_MAKEITEMRCD2`直接向`m_lpTItemRcd`追加节点，未取得用户锁。
- `CloseUserHuman()`持有用户锁，逐节点delete物品对象并从链表移除。
- `CUserInfo::Operate()`调用栈没有统一持有用户锁，因而该锁并不能自动保护Operate路径中的物品读取。

### 3. 并发风险边界

已由源码确认：
- DB回包处理运行在窗口消息线程；
- 玩家主循环运行在独立ProcessUserHuman线程；
- 登出清理在持有CUserInfo锁时释放普通物品链表；
- DB回包分支没有获取同一把锁；
- 普通物品链表的若干读取函数也没有内部加锁。

因此，旧DB回包追加节点、玩家操作读取链表、登出清理释放节点之间没有一致的同步协议。存在链表结构竞争、对象释放后继续读取等并发风险。当前是静态线程/锁路径结论，尚未动态证明某个具体指令级交错必然触发崩溃；也没有证据证明所有这些函数在每次执行时一定并发，故不把风险表述为已复现崩溃。

### 4. 建议修复

- 统一规定普通装备链表的所有权与同步策略；不要只给DB回包分支临时加锁，却让Operate和其他读写者继续无锁。
- 可选择将所有物品链表操作封装为线程安全方法，或把DB回包转换成投递到玩家所属线程的消息，让玩家线程串行修改链表。
- 登出时先使会话进入关闭状态、阻止新回包入队，再等待玩家线程退出/排空相关操作，最后释放链表。
- 配合会话代次/request ID验证，拒绝旧会话回包。

### 证据文件SHA

- `GameSvr/ProcessUserHuman.cpp`：`9fc896a8d16b56caf85c913d4971c69667b1e46a`
- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`
- `GameSvr/SockMsg_DBSrv.cpp`：`4620b39f686b840d3dc2b2699454b556471de7b6`

本轮为链表读写与线程调用路径复核，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未执行并发压力测试、ASan或PageHeap验证。


## 2026-12-11 Gate断线回收路径复核：用户槽位被提前标空但未执行完整登出清理

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮沿Gate IOCP断线分支追踪CUserInfo槽位复用前是否执行CloseUserHuman及物品链表清理。

### 1. Gate断线分支没有调用CloseUserHuman

`SockMsg_GateComm.cpp::ServerWorkerThread()`在`GetQueuedCompletionStatus`返回`dwBytesTransferred == 0`时遍历`g_xUserInfoList`，匹配断线Gate后：
- 对`pUserInfo`调用Lock，仅设置`m_bEmpty=true`，随后Unlock；
- 若存在`m_pxPlayerObject`，直接从地图移除该玩家对象；
- 从`g_xUserInfoList`移除用户节点；
- 关闭socket并删除Gate对象。
该分支没有调用`CUserInfo::CloseUserHuman()`，也没有清理普通物品链表、通用物品链表、技能链表，没有执行完整角色登出保存流程。

### 2. 槽位很快重新具备分配条件

`CStaticArray<CUserInfo>::GetFreeKey()`通过`IsEmpty()`寻找空槽。Gate断线分支已将`m_bEmpty`置TRUE，因此该槽可被后续`OpenNewUser()`分配。
`GateInfo.cpp::OpenNewUser()`随后：
- 再次Lock该用户槽；
- 把它加入`g_xLoginOutUserInfo`；
- 更新socket、用户/角色身份相关字段；
- 将`m_pxPlayerObject=NULL`；
- 重置认证和Gate索引；
- 设置`m_bEmpty=false`。
但该初始化路径没有清空`m_lpTItemRcd`、`m_lpTGenItemRcd`、`m_lpTMagicRcd`等链表，也没有释放旧节点。

### 3. 新角色载入会向旧链表继续追加

活动`ProcessLogin.cpp::LoadPlayer(CReadyUserInfo2*, CUserInfo*)`在DB加载成功后：
- 绑定新`CPlayerObject`；
- 解码DB返回的普通物品；
- 对每个物品调用`pUserInfo->m_lpTItemRcd.AddNewNode(lpTItemRcd)`；
- 对通用物品和技能链表也执行AddNewNode。
该函数没有先清理用户槽位内已有链表。由此形成静态可达路径：Gate断线将用户槽标空但留下旧链表；新连接复用该槽；新角色加载时向旧链表追加新数据。可能出现旧角色物品/技能残留、新旧数据混合、背包重量或装备索引查找异常。具体表现取决于旧链表内容和新角色数据，尚未动态验证。

### 4. 与旧DB回包问题的关联

这条断线回收路径比正常`CloseUserHuman()`路径更直接：
- 断线分支把CUserInfo标为空，但没有完整清理；
- 用户槽可被GetFreeKey再次分配；
- OpenNewUser把`m_pxPlayerObject`置NULL；
- 旧`CPlayerObject::m_pUserInfo`反向指针仍可能指向可复用的CUserInfo；
- 新登录绑定新玩家对象后，迟到DB回包仍可能沿旧玩家对象反向指针写入新会话。
因此上一轮旧回包串会话闭环在Gate异常断线场景下同样成立，且槽位残留物品链表构成额外污染面。

### 5. 修复建议

- 将Gate断线和正常登出统一进入一个幂等清理状态机；先标记会话关闭并递增会话代次，禁止旧回包提交。
- 不要仅设置`m_bEmpty=true`就把槽位交还给GetFreeKey；必须完成玩家对象解绑、链表释放/保存、地图对象清理和待处理请求终结后，才可重新分配。
- OpenNewUser应有明确的空槽不变量检查；不应依赖“上一位用户已经清理”这一未被保证的隐含前提。
- 为普通装备、通用物品、技能链表建立统一初始化/析构函数，并验证新登录前所有链表为空。

### 6. 证据文件SHA

- `GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`
- `GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`
- `GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`
- `Def/StaticArray.h`：`0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`
- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`

本轮为断线清理与槽位复用静态闭环，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未执行断线重连、DB延迟注入或真实数据库动态测试。


## 2026-12-11 Gate断线与ProcessUserHuman并发修改在线用户链表

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮继续核对Gate IOCP断线线程与ProcessUserHuman主循环对`g_xUserInfoList`的并发访问。

### 1. 在线用户链表没有内部同步

活动`Def/List.h`中的`CWHList<T>`将`CRITICAL_SECTION m_cs`成员注释；构造/析构中的Initialize/DeleteCriticalSection也注释；`AddNewNode`、`RemoveNode`、`RemoveNodeByData`以及遍历辅助函数中的Enter/LeaveCriticalSection全部注释。
`RemoveNode()`会直接修改前后节点指针、head/tail、计数，并对链表节点执行`GlobalFree(lpList)`。调用者若仍持有被删除节点指针，该指针立即失效。

### 2. 两个独立线程并发遍历/删除同一链表

- `ProcessUserHuman.cpp::ProcessUserHuman()`循环读取`g_xUserInfoList.GetCount()/GetHead()/GetData()/GetNext()`，随后对用户调用`Operate()`。
- `SockMsg_GateComm.cpp::ServerWorkerThread()`在Gate断线分支也遍历同一个`g_xUserInfoList`；找到该Gate的用户后，调用`g_xUserInfoList.RemoveNode(pListNode)`删除节点。
- 两条路径没有围绕整个遍历或节点生命周期取得同一把锁；CWHList本身也没有有效内部锁。

### 3. 静态可达的节点UAF/链表结构竞态

一种可达交错：
1. ProcessUserHuman取到节点N并从GetData取得CUserInfo*，尚未调用GetNext；
2. Gate IOCP worker遍历到同一节点，执行RemoveNode(N)，GlobalFree(N)并重连前后指针；
3. ProcessUserHuman继续对已释放节点N调用GetNext(N)，读取已释放内存中的next字段；也可能因前后节点链接已变化而跳过/重复处理节点。
另一种交错是两个线程同时读取或修改head/tail/prev/next/count，导致链表结构和遍历结果不一致。
这比单纯用户对象字段竞争更具体：链表节点在RemoveNode时确实被立即释放。当前是静态并发可达性分析，未通过压力测试、PageHeap或ASan动态复现。

### 4. 与断线清理问题的关系

Gate断线线程删除在线用户节点后，ProcessUserHuman主循环不再应继续处理该用户；但如果主循环已经取得节点/用户指针，缺少引用计数、统一锁或线程间移除协议，删除节点和玩家Operate仍可能交错。Gate断线分支还会在未等待Operate退出的情况下直接调用地图RemoveObject，并将用户槽标空，进一步放大玩家对象状态与地图占格状态的并发风险。

### 5. 修复方向

- 对`g_xUserInfoList`建立统一同步协议：遍历期间保证节点生命周期，删除方不能在其他线程仍持有节点指针时释放节点。
- 更稳妥方案是Gate线程只投递断线事件，由ProcessUserHuman所属线程在其线程上下文完成玩家下线、链表移除和资源清理；或采用锁保护的引用计数/延迟回收。
- 不能只在RemoveNode内部短暂加锁，因为调用者从GetHead到GetNext之间仍需要稳定节点；锁的范围必须覆盖遍历/使用周期，或使用安全迭代器/快照。
- Gate断线应与正常CloseUserHuman统一状态机，等待玩家Operate退出后再解绑地图、清理资源、释放用户槽。

### 6. 证据文件SHA

- `Def/List.h`：`5612e85c2e3af8b58cd9383a1c4271e7337b2f1c`
- `GameSvr/ProcessUserHuman.cpp`：`9fc896a8d16b56caf85c913d4971c69667b1e46a`
- `GameSvr/SockMsg_GateComm.cpp`：`3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`
- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`

本轮新增的是在线用户链表跨线程删除与遍历的静态UAF风险闭环，不修改整文件阅读/理解标记。常规源码完整阅读395/395、深入理解392/395；超大文件完整阅读7/7、专项理解4/7。未执行并发压力测试、PageHeap或ASan动态验证。


## 2026-12-11 复用CUserInfo时技能状态字段未重置

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮沿Gate断线后的用户槽复用继续检查普通标量字段，不重复计算整文件阅读进度。

### 1. 新确认：FireHit临时技能状态只在构造时初始化

`UserInfo.cpp::CUserInfo()`初始化：
- `m_fFireHitSkill = FALSE`
- `m_dwLatestFireHitTime = 0`
- 同时初始化`m_fLongHitSkill`、`m_fWideHitSkill`为FALSE。

`CUserInfo::AllowFireHitSkill()`在允许时将`m_fFireHitSkill=TRUE`并记录`GetTickCount()`到`m_dwLatestFireHitTime`。

核对`CGateInfo::OpenNewUser()`的完整赋值列表：它重置socket、玩家对象指针、用户ID/角色名、认证、版本、Gate/用户索引、Gate指针、模式、马匹指针及空槽标志；没有重置上述FireHit状态字段。

核对`CUserInfo::CloseUserHuman()`完整清理尾段：保存角色，移除可见对象，清理普通物品、通用物品和技能链表，关闭账号并标记空槽；也没有重置`m_fFireHitSkill`或`m_dwLatestFireHitTime`。

因此不论走Gate异常断线直接回收槽位路径，还是正常CloseUserHuman后回收槽位路径，FireHit标志和最近启用时间都可能保留到后续会话。新角色`LoadPlayer()`只替换角色记录、玩家对象及三类物品/技能链表内容，没有清除这两个字段。

### 2. 影响边界

`CPlayerObject::Operate()`每次运行都会检查`m_pUserInfo->m_fFireHitSkill`；当标志为TRUE且距记录时间超过20秒时才清除并发送超时提示。若槽位被快速复用且新会话进入游戏时旧时间尚未超过20秒，旧会话的FireHit状态可能短暂延续到新角色。具体战斗影响取决于其它攻击处理路径是否读取该标志；本轮没有确认它改变了哪种伤害计算，因此不扩大为已证实的战斗属性污染。

### 3. 其他状态字段的核对边界

`m_fLongHitSkill`、`m_fWideHitSkill`在构造函数中初始化；本轮没有完成全仓库所有读写点的闭环，不据此宣称它们必然跨会话残留。马匹指针`m_lpTHorseRcd`在OpenNewUser中明确置NULL；其旧分配对象所有权需另行追踪。物品/技能链表与数量计数的跨会话残留问题仍由Gate异常断线未调用CloseUserHuman的既有路径覆盖。

### 4. 证据文件SHA

- `GameSvr/UserInfo.cpp`：`47a1558ae6454acf102d57ade63b22b457fce7d6`
- `GameSvr/GateInfo.cpp`：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`
- `GameSvr/ProcessLogin.cpp`：`48460959b4948773e3a59564ca1fc00519392bcf`
- `GameSvr/ObjectPlayer.cpp`：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`

本轮是新增跨会话标量状态残留的静态数据流记录，不修改395项源码阅读/理解标记。未执行断线快速重连、技能触发或战斗动态测试。


## 2026-12-11 LongHit/WideHit技能开关状态跨会话残留复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 1. 新确认的状态残留

- `CUserInfo::CUserInfo()`将`m_fLongHitSkill`、`m_fWideHitSkill`初始化为FALSE。
- `CUserInfo::AllowLongHitSkill()`和`AllowWideHitSkill()`分别直接修改对应布尔开关；`ObjectPlayer.cpp`的技能快捷使用路径会切换这两个开关，学习/使用对应技能书的路径也可能自动启用开关。
- `CGateInfo::OpenNewUser()`重用用户槽时重置身份、玩家对象、模式、马匹指针等字段，但没有重置`m_fLongHitSkill`和`m_fWideHitSkill`。
- `CUserInfo::CloseUserHuman()`清理普通物品、通用物品和魔法记录链表后标记槽位为空，但没有重置这两个开关。
- 活动`LoadPlayer(CReadyUserInfo2*, CUserInfo*)`载入新角色时重建普通物品、通用物品和魔法记录链表，但没有重置LongHit/WideHit开关。

因此正常登出后复用槽位，以及Gate异常断线直接标空后复用槽位，都存在LongHit/WideHit开关继承旧会话布尔值的静态路径。与此前FireHit状态残留相比，这两个开关没有基于时间的自动超时清理；不过实际战斗影响仍需继续核对开关消费者、技能指针重建和新角色技能组合，不能仅凭布尔值残留就断言新角色一定获得对应技能效果。

### 2. 证据与边界

- `GameSvr/UserInfo.cpp` SHA：`47a1558ae6454acf102d57ade63b22b457fce7d6`（构造、开关函数、CloseUserHuman）
- `GameSvr/GateInfo.cpp` SHA：`b03512a96b5e6e0f41c02bb3a561a2993d06689e`（OpenNewUser）
- `GameSvr/ProcessLogin.cpp` SHA：`48460959b4948773e3a59564ca1fc00519392bcf`（活动LoadPlayer）
- `GameSvr/ObjectPlayer.cpp` SHA：`b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`（技能开关调用点）
- `GameSvr/GameSvr.h` SHA：`30cc2a95b456c817df0755420814051208446d5c`（字段声明）

本轮是跨文件状态字段静态数据流补充，不修改逐文件阅读/理解标记。未执行断线重连或战斗动态测试。


## 2026-12-11 LongHit/WideHit技能指针重建与实际效果边界复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮继续核对上一条LongHit/WideHit标量开关残留是否等价于新角色实际获得技能效果，避免把字段残留直接扩大为战斗缺陷。

- `CPlayerObject::RecalcHitSpeed()`会先将`m_lpTMagicErgumSkill`、`m_lpTMagicBanwolSkill`、`m_lpTMagicFireSwordSkill`等技能快捷指针置NULL，再遍历当前用户的`m_lpTMagicRcd`，按新角色实际技能记录重新绑定对应指针。
- 活动`LoadPlayer(CReadyUserInfo2*, CUserInfo*)`会为新角色解码并重建`m_lpTMagicRcd`链表，随后调用玩家对象的`Initialize()`；技能快捷指针重建路径位于`RecalcHitSpeed()`。
- 因此可确认LongHit/WideHit布尔开关没有在槽位复用时清零，但不能仅凭该标量残留断言新角色必然获得旧角色的技能能力。当前已看到技能指针会按新角色技能记录重建；仍需继续确认所有实际攻击消费者是否要求对应技能指针存在，以及开关本身是否单独改变攻击路径。
- `OpenNewUser()`明确把`m_lpTHorseRcd`设为NULL；`ProcessLogin.cpp`中马匹记录解码代码处于注释块，当前活动LoadPlayer路径未见从登录回包恢复马匹记录。旧马匹对象是否曾分配、是否存在其他分配入口及是否泄漏，尚不能由这几处代码单独定论。

证据：
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`RecalcHitSpeed()`技能指针清零及按当前技能链表重建。
- `GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`，活动角色载入及马匹解码注释块。
- `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`，用户槽复用时马匹指针置NULL。

本轮是对上一项状态残留影响范围的收窄与技能指针生命周期补充，不修改整文件阅读/理解标记；未进行战斗动态测试或马匹对象分配入口的全仓库闭环。


## 2026-12-11 LongHit/WideHit攻击消费者与技能开关影响边界

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮直接检查`ObjectEngine.cpp`中`CCharObject::_Attack()`及`HitXY()`，补全上一轮技能指针/布尔开关的实际消费者判断。

- `_Attack(CM_LONGHIT)`按`m_lpTMagicErgumSkill`是否存在选择伤害系数：存在时按技能等级计算，缺失时直接使用基础攻击力；随后调用`SwordLongAttack(nSecPwr)`。此分支没有检查`m_fLongHitSkill`。
- `_Attack(CM_WIDEHIT)`同样按`m_lpTMagicBanwolSkill`是否存在选择伤害系数；缺失时使用基础攻击力，随后调用`SwordWideAttack(nSecPwr)`。此处也没有检查`m_fWideHitSkill`。
- `HitXY()`对CM_WIDEHIT检查Banwol技能指针；若存在且MP足够则扣除技能消耗，否则把攻击模式降为普通CM_HIT。LongHit没有在此处做对应技能指针门禁。
- 因此此前“LongHit/WideHit布尔开关残留”不能直接推导为旧技能能力继承：当前找到的主要攻击消费者由攻击模式和技能记录指针决定，而不是这两个布尔开关。新角色的技能指针按新技能链表重建，显著收窄了该残留的战斗影响判断。
- 仍存在需要独立核验的问题：客户端/协议如何选择并发送CM_LONGHIT/CM_WIDEHIT，服务端是否在所有入口正确约束攻击模式；尤其LongHit在HitXY中未见技能指针门禁，需追踪消息入口和调用者后才能判断是否构成可利用或可触发行为。

证据：
- `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`_Attack()`及`HitXY()`。
- `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，技能指针重建及LongHit/WideHit开关切换。
- `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，布尔开关初始化和修改函数。

本轮是攻击调用链跨文件分析，不修改整文件阅读/理解标记。没有客户端协议动态抓包或服务端攻击模式注入测试。


## 2026-12-11 CM_LONGHIT / CM_WIDEHIT 协议入口闭环与马匹记录生命周期复核

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 1. 攻击包从客户端到服务端的入口已闭环

- 客户端 `GameProcess/Actor.cpp` 的近战输入处理会按本地开关选择攻击模式：`m_bUseErgum` 成立且目标满足长攻击距离时发送 `CM_LONGHIT`（约4571行）；`m_bUseBanwol` 成立且本地MP条件满足时发送 `CM_WIDEHIT`（约4594行）。普通攻击则走 `SendHitMsg(CM_HIT)`（约4616行）。
- 客户端 `Common/ClientSocket.cpp::SendActMsg()` 将动作标识和目标坐标/方向封装为默认消息后发送；`Define.h` 中CM_LONGHIT=3019、CM_WIDEHIT=3024。
- 服务端 `UserInfo.cpp::CUserInfo::ProcessUserMessage()` 对CM_HIT、CM_LONGHIT、CM_WIDEHIT等消息不做技能资格校验，直接将wIdent和坐标/方向参数放入玩家处理队列。
- `ObjectPlayer.cpp` 的玩家处理分支把上述攻击标识交给 `HitXY()`；`HitXY()`做攻击节流、当前坐标匹配和前方目标查找，然后调用 `_Attack()`。
- `Protocol.h` 同时定义客户端CM命令和服务端RM/SM表现消息；攻击结果由服务端发出RM_LONGHIT/RM_WIDEHIT，再由客户端Actor处理对应动画/表现。

### 2. 新确认：服务端缺少LongHit/WideHit技能资格门禁

- `HitXY()`只在“wIdent为CM_WIDEHIT且Banwol技能指针非NULL”时检查MP；若指针存在但MP不足，会降级为CM_HIT。
- 关键边界：若Banwol技能指针本身为NULL，整个条件块不会执行，wIdent仍是CM_WIDEHIT，并继续进入`_Attack()`。因此此前把“无Banwol指针”理解成降级普通攻击是不准确的；应更正为“有指针但MP不足才降级，无指针时仍保留WideHit模式”。
- LongHit在`HitXY()`没有技能指针或技能资格检查。
- `_Attack(CM_LONGHIT)`在Ergum指针不存在时直接令次级攻击力等于基础攻击力，并调用`SwordLongAttack()`；`_Attack(CM_WIDEHIT)`在Banwol指针不存在时也直接使用基础攻击力并调用`SwordWideAttack()`。
- `SwordLongAttack()`会检查前方第二格对象并尝试直接攻击；`SwordWideAttack()`会检查前方扇区相邻格并尝试直接攻击。两者不是单纯客户端动画。
- 静态结论：服务端目前可见的CM_LONGHIT/CM_WIDEHIT处理路径没有对“技能记录是否存在”建立可靠的拒绝门禁；客户端本地开关不是安全边界。该路径值得作为协议滥用/战斗规则绕过候选问题。尚未进行伪造封包或动态战斗测试，因此不声称已实测利用。

### 3. 马匹记录路径的新确认

- `SockMsg_DBSrv.cpp::DBR_LOADHUMANRCD`存在活动马匹记录解码分支：当`DefMsg.wTag`非零时分配`new _THORSERCD`并解码；随后调用玩家对象`MakeFeature()`和`Initialize()`。
- `CPlayerObject::MakeFeature()`通过`GetHorseFeatureEx()`读取马匹记录中的`btHorseType`，将其写入扩展外观，因此登录回包中的马匹记录可以影响角色外观/坐骑动画选择。
- 之前在`ProcessLogin.cpp`看到的马匹解码段确实处于注释块；但不能据此推断服务端完全没有活动马匹恢复逻辑，因为实际活动入口位于`SockMsg_DBSrv.cpp`。
- `CPlayerObject::DoRideHorse()`当前函数主体最终无条件返回FALSE，原本切换骑乘状态及发送RM_RIDE的代码处于注释状态。因此“加载出马匹外观记录”与“玩家可以执行骑乘/下马操作”是两回事；当前骑乘操作路径没有完成。
- `GateInfo.cpp::OpenNewUser()`会把`m_lpTHorseRcd`直接置NULL。当前已检查的`UserInfo.cpp`、`GateInfo.cpp`、`SockMsg_DBSrv.cpp`路径没有看到对旧马匹记录的释放；若槽位在已有马匹记录后被复用，置NULL前未释放会形成泄漏候选，仍需完整对象析构/所有权路径复核。

### 4. 本轮证据文件与行段

- 客户端 `GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`：攻击模式选择约4550-4620行。
- 客户端 `Common/ClientSocket.cpp` SHA `cef64015f3f15c76f1b54c187dd000cdffea0148`：`SendActMsg`、`SendHitMsg`。
- 客户端 `Define.h` SHA `a8a7def820c178b098689dc4d71782d735de4c80`：CM命令编号。
- 服务端 `Def/Protocol.h` SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`：CM/RM消息编号及马匹结构。
- 服务端 `GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`：`ProcessUserMessage`约700-745行。
- 服务端 `GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：攻击队列处理约2330-2360行、`DoRideHorse`约1258-1280行。
- 服务端 `GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：`_Attack`约2040-2100行、`HitXY`约2160-2230行、`SwordLongAttack`约2803行起、`SwordWideAttack`约2840行起。
- 服务端 `GameSvr/SockMsg_DBSrv.cpp` SHA `4620b39f686b840d3dc2b2699454b556471de7b6`：`DBR_LOADHUMANRCD`马匹解码约167-173行。
- 服务端 `GameSvr/GateInfo.cpp` SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`：新会话马匹指针清零约71行。

### 5. 统计与验证边界

- 本次重新解析审计JSON：495项记录，`status=read`为425项，`understood=true`为422项；未读70项。三个已读但未标记深入理解的文件仍为WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp。
- C/C++扩展名口径（.cpp/.h）为347项，347项均已完整阅读，344项理解完成；剩余3项即上述三个大文件。历史进度段落中的“395/395”属于旧统计口径，当前应以审计JSON逐项状态和明确扩展名口径为准，不将两种分母混用。
- 超大文件专项仍为7/7完整阅读、4/7深入理解完成；本轮只补充跨文件调用链证据，不增加整文件深入理解数。
- 本轮没有执行Windows伪造封包/战斗动态测试，没有Android构建、模拟器截图或真机移动验收；Android验收状态无新增证据。


## 2026-12-11 马匹记录分配/释放/槽位复用生命周期闭环

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮沿马匹记录指针 `m_lpTHorseRcd` 完成分配、会话关闭和槽位复用的静态生命周期核验：

- `GameSvr/SockMsg_DBSrv.cpp`（SHA `4620b39f686b840d3dc2b2699454b556471de7b6`）约167–173行：DBR_LOADHUMANRCD分支在 `DefMsg.wTag` 非零时，若 `m_lpTHorseRcd` 为空则执行 `new _THORSERCD`，随后将回包内容解码进该对象。
- `GameSvr/UserInfo.cpp`（SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`）约910–1020行：`CloseUserHuman()` 清理玩家可见对象、普通物品、通用物品和技能链表，随后将 `m_bEmpty=true`；函数内未释放 `m_lpTHorseRcd`。
- `GameSvr/GateInfo.cpp`（SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`）约38–73行：`OpenNewUser()` 取得可复用用户槽后，将 `m_lpTHorseRcd=NULL`，但置空前未释放旧指针。
- `GameSvr/GameSvr.h`（SHA `30cc2a95b456c817df0755420814051208446d5c`）约75–130行：`CUserInfo` 类声明了 `CUserInfo()`，未声明自定义析构函数；该类把马匹记录保存为裸指针成员。

结论：当用户槽已经通过DB回包分配马匹记录，之后执行 `CloseUserHuman()` 并再次被 `OpenNewUser()` 复用时，旧指针没有被释放便被覆盖为NULL，造成确定的条件性堆内存泄漏路径。此前“泄漏候选、所有权待核验”现可提升为“源码生命周期路径已闭环”。仍未做运行时重复登录/登出压力测试，也未证明实际部署环境中每次会话都带马匹记录；因此不报告具体泄漏字节数或增长速率。

本轮未更改整文件阅读/理解审计标记；该结论属于跨文件生命周期分析，不代表三个未完成超大文件已完成深入理解。

## 2026-12-11 ObjectPlayer 马匹功能与移动距离调用链核验

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮围绕 `ObjectPlayer.cpp` 的马匹功能继续跨函数追踪，确认“马匹记录存在”“骑乘切换请求”“移动距离”是三个不同层次：

- `GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）约1258–1270行：`CPlayerObject::DoRideHorse(int nDir, int fRideFlag)` 中原本改变骑乘状态、广播 `RM_RIDE` 的逻辑全部注释，函数实际无条件 `return FALSE`。
- 同文件约1273–1282行：`MakeFeature()` 从 `CUserInfo::GetHorseFeatureEx()` 读取马匹类型，写入 `m_tFeatureEx.btHorse`。
- 同文件约2350–2385行：收到 `CM_RIDE` 后调用 `DoRideHorse`，并根据返回值发送成功/失败文本；由于该函数始终返回FALSE，当前实现中的骑乘切换请求始终失败。
- 同文件约2590行附近：处理 `RM_RIDE` 的分支为空，不向客户端构造骑乘状态更新包。
- `Def/Protocol.h`（SHA `7a7c2ac9222fa0b7fc3ef99548c2e877cc78d968`）定义 `CM_RIDE=3031`、`RM_RIDE=10033`，并定义马匹特征字段 `btHorseType`。
- `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）约1663–1708行：`CCharObject::RunTo()` 默认预检查2格；只要 `m_tFeatureEx.btHorse` 非零，就将步数改为3格，逐格调用 `CanMove`，最后一次性调用 `RunXY` 提交终点。

静态结论：当前服务端的骑乘切换命令没有可用实现；但DB加载的马匹类型会进入角色扩展特征，并直接改变跑步距离（2格变3格）。因此“骑乘请求失败”不等于“马匹特征完全不起作用”。尚未执行客户端联机验证，不能推断客户端最终如何绘制骑乘动作，也未确认数据库中不同马匹类型对应的具体外观资源映射。

本轮仅新增跨函数/跨文件分析，不增加ObjectPlayer.cpp整文件深入理解完成数；该超大文件仍需继续完成构造/状态初始化、战斗与移动消息、对象销毁等完整模块闭环。


## 2026-12-11 CM_RUN服务端权威路径与移动步长核验

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮将角色消息分发、方向步进、地图阻挡检查和坐标提交连成一条路径：

- `GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）约2320–2350行：处理 `CM_RUN` 时调用 `RunTo(lpProcessMsg->wParam)`，使用方向参数；原先直接使用客户端坐标调用 `RunXY(x,y,dir)` 的代码被注释。因此当前活动路径不是照单全收客户端目标坐标。
- `GameSvr/ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a8`）约1663–1707行：`RunTo()` 从服务器当前坐标出发，普通角色预检查2个连续格；`m_tFeatureEx.btHorse` 非零时预检查3格；每一格都调用 `m_pMap->CanMove()`，任何一格不可通行即拒绝整次跑步。
- 同文件约1738–1762行：通过全部预检查后才调用 `RunXY()`；`RunXY()`先调用 `MoveToMovingObject(oldX,oldY,newX,newY,this)`，成功后只发送一次 `RM_RUN`，再更新角色逻辑坐标和方向。它没有在这段函数中逐格发送中间坐标/移动事件。
- 对照 `WalkTo()/WalkXY()`：普通行走只计算相邻一格，并发送 `RM_WALK`；行走还会检查门事件，成功后扣除不同于跑步的健康/法力计时量。跑步路径没有调用同一处 `CheckDoorEvent()`。

静态结论及复刻意义：

1. 服务端的跑步是“方向输入 -> 服务端计算终点 -> 沿途逐格可通行检查 -> 单次提交终点 -> 单个RM_RUN广播”，客户端提供的旧式坐标参数在当前活动CM_RUN处理分支中不作为最终移动终点。
2. 安卓端若要兼容该服务端行为，应将摇杆方向/跑步意图与服务端权威坐标分离；本地可以做预测和插值，但最终位置应以服务器确认的RM_RUN状态为准。不能简单把摇杆每帧坐标直接当成服务端最终位置。
3. 马匹特征改变的是服务端单次跑步步数（2格/3格），并非在RunTo中启用另一套独立寻路算法。
4. 这只是服务端静态调用链结论；尚未追完客户端SM_RUN接收、插值/帧动画和网络延迟校正，也没有执行联机动态测试。因此不声称已还原完整客户端移动观感。

本轮新增的是跨函数移动协议/状态路径分析，不增加整文件阅读或超大文件深入理解计数。


## 2026-12-11 客户端SM_RUN接收与逐帧位移表现核验

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮从服务端移动广播继续追到客户端角色消息队列、跑步动画和像素偏移：

- 客户端 `GameProcess/Actor.cpp`（SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`）约3470–3520行：`CHero::UpdatePacketState()` 在角色可接收下一动作的状态下，从 `m_xPacketQueue` 取消息；队列积压达到3条时设置 `m_bMsgHurryCheck`，随后按消息ID分派，`SM_RUN`进入`OnRun()`。
- 同文件约3100–3134行：`CHero::OnRun()`从`wSeries`提取方向与灯光值，解码角色描述、更新外观/状态；根据扩展特征`m_stFeatureEx.bHorse`选择`_MT_RUN`或`_MT_HORSERUN`，分别设置跑步速度，最后调用`SetMoving()`。这里原本直接从消息参数覆盖`m_wPosX/m_wPosY`的两行代码已注释；所以该处理函数不是直接把包内坐标写入逻辑位置。
- 同文件约709行起：`CActor::SetMoving()`按方向、当前动画帧、动画总帧数和`m_bMoveSpeed`计算`m_shShiftPixelX/Y`，将移动表现拆成逐帧像素偏移；这为地图滚动/角色绘制提供平滑过渡，而不是每帧改写瓦片坐标。
- 同文件约4480–4540行：本地输入处理在发出`CM_RUN`后立即设置`m_bMotionLock`和`m_bInputLock`，保存旧坐标/方向，设置跑步动画帧和速度，并开始滚屏；说明客户端具有先启动移动表现、再等待后续状态/校正的预测式流程。
- 同文件约4770行及后续状态更新：动画/移动更新持续调用`UpdateMove()`；跑步状态结束时清除移动偏移、检查位置，不匹配时调用`AdjustMyPostion()`校正。客户端并非只依赖服务端每帧发送坐标。

静态结论：

1. 服务端`RM_RUN`是一次移动结果广播；客户端`SM_RUN`处理主要负责更新角色状态/外观、选择跑步动画与速度，并调用逐帧像素位移逻辑。
2. 本地发起跑步时会先锁输入并启动动画；逻辑格坐标与屏幕像素偏移是不同状态层。复刻时应分别实现瓦片坐标、帧内像素偏移、移动结束校正，避免用逐帧改变格坐标替代动画插值。
3. 马匹扩展特征同时影响动画类型（普通跑/骑马跑）与服务端移动步数；但骑乘切换功能在当前服务端实现仍然不可用，二者不能混为一谈。
4. 当前仍未完全追完`AdjustMyPostion()/CheckMyPostion()`的网络状态来源、远端角色与本地角色的差异，也未进行客户端动态运行验证；本轮不声称移动系统已完整复原。

证据文件：客户端`GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，重点行段约709–760、3100–3134、3470–3520、4480–4540、4770–4825、5190–5335。

本轮属于客户端移动协议与动画路径的跨函数分析，不增加整文件理解审计计数。


## 2026-12-11 本轮新增：主角跑步结束时地图缓存平移参数错误的影响闭环

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新读取并交叉核对：
- `LegendOfMir2_Client/GameProcess/Actor.cpp`，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。
- `LegendOfMir2_Client/GameProcess/MapHandler.cpp`，SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`。

函数级证据（以下行号按固定提交的源码行号）：
1. `Actor.cpp:5259`，主角 `UpdateMove()` 的 `_MT_RUN/_MT_HORSERUN` 动作收尾分支调用 `SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`；同文件的 WALK/HORSEWALK 收尾分支传入的是 `(m_shShiftTileX, m_shShiftTileY)`。RUN分支第二实参重复使用X，和函数参数语义不符。
2. `MapHandler.cpp:666-674`，`SetMovedTileBuffer(SHORT shMovedTileX, SHORT shMovedTileY)` 分别将X/Y增量累加到 `m_shStartViewTileX/Y`，并清零像素视口偏移；其后按传入的X/Y增量搬移保存的地图像素缓存并补画新进入视口的基础瓦片。因此错误的第二实参会同时污染视口Y起点与缓存平移量，而不只是一个局部绘制参数。
3. `Actor.cpp:4423-4450`，移动收尾随后调用 `CheckMyPostion()`：它比较主角逻辑格坐标与地图视口起点加固定角色中心格偏移；若不一致，`AdjustMyPostion()` 会用主角当前位置重新设置视口起点，并调用 `LoadNewMapBuffer()` 全量重建可见地图缓存。
4. 因而静态控制流闭环为：RUN错误增量平移 → 位置一致性检查 → 当X/Y移动量不同则检测失败 → 重置视口起点并全量重建地图缓存。它更可能造成跑步结束时不必要的全屏地图缓存重载/帧时延，而非必然留下持续错误的地图位置；若本次跑步的X/Y增量恰好相等，则该参数错误可能不触发校正。
5. WALK/HORSEWALK路径正确传递X/Y；RUN/HORSERUN共用错误调用。当前没有执行八方向、普通跑/骑马跑的动态画面测试，因此“会发生额外全量重建”的条件性静态结论已闭环，但卡顿程度、可见闪烁及实际帧耗时仍待模拟器/实机验证。

Android复刻建议：移动结束时统一由逻辑位移 `(deltaTileX, deltaTileY)` 驱动地图缓存平移；将视口起点与角色逻辑坐标一致性作为断言/测试项。八方向测试至少覆盖纯X、纯Y、斜向，以及普通跑2格和骑马跑3格，记录是否意外触发全量地图重建。

本轮仅增加函数级跨文件理解证据，不增加整文件阅读/理解计数；没有构建APK、模拟器截图或实机移动验收。


## 2026-12-11 本轮新增：服务端地图对象移动与地图释放路径复核

固定源码版本：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮读取并交叉核对：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，SHA `528852b610026b1a718c7427f510c9d2015885a8`。
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp`，SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`。

### A. 地图格对象迁移的非原子操作风险
- `Handler_Map.cpp:316-350`：`CMirMap::MoveToMovingObject()` 先 `RemoveObject(old)`，再 `AddNewObject(target)`。目标添加失败时只返回 FALSE，没有把对象回滚到原格。
- `Handler_Map.cpp:352-392`：`RemoveObject()` 在对象链表中找到对应对象后立即删除节点；相关临界区进入/退出代码均被注释。
- `Handler_Map.cpp:393-425`：`AddNewObject()` 要求目标格有效且 `m_chFlag & 0x01`，然后分配对象节点并加入目标格链表。
- `ObjectEngine.cpp:1722-1745`：`WalkXY()` 先调用 `CanMove()`，再调用 `MoveToMovingObject()`；只有迁移成功才更新角色逻辑坐标和广播 `RM_WALK`。
- `ObjectEngine.cpp:1663-1712`、`1748-1775`：`RunTo()` 对跑步路径逐格预检查 `CanMove()`，最后 `RunXY()` 再执行格对象迁移。预检查与真正删除/添加之间不是一个原子事务。
- `Handler_Map.cpp:226-275`：`CanMove()` 遍历目标格对象列表时锁代码同样被注释。

静态结论：若目标格在预检查与迁移之间发生变化，或目标格添加失败，角色可能已从旧格列表移除、但未能进入目标格；调用者因迁移失败而不更新逻辑坐标，形成“逻辑坐标仍在旧格、地图对象链表却不在旧格”的潜在不一致。共享对象链表没有有效锁保护，扩大了并发窗口。尚未做多线程压力或故障注入，不能声称已动态复现。

### B. 新发现：地图释放时对象列表可能泄漏
- `Handler_Map.cpp:204-225`：`CMirMap::FreeMapData()` 先执行 `ZeroMemory(&m_stMapFH, sizeof(MAPFILEHEADER))`，随后才计算 `nMapSize = m_stMapFH.shWidth * m_stMapFH.shHeight`。因此循环次数必为0，原本应逐格 delete 的 `m_xpObjectList` 不会被释放。
- `Handler_Map.cpp:1-20`：`CMapCellInfo::~CMapCellInfo()` 为空，没有替 `m_xpObjectList` 释放资源。
- `Handler_Map.cpp:132-160`：`LoadMapData()` 在读入新地图前会调用 `FreeMapData()`；`CMirMap::~CMirMap()` 也调用该释放函数。因此在地图格已经创建对象列表的情况下，地图重载或析构会遗留这些列表分配。
- 这是静态资源生命周期缺陷。影响规模取决于曾创建过对象列表的格子数量和地图释放/重载频率；当前没有运行时内存计数验证。

Android/服务端复刻建议：
1. 地图对象移动应使用单一地图锁或按固定顺序锁定源格/目标格，检查并提交作为一个事务；失败必须回滚源格对象。
2. 释放地图时先保存宽高或格子总数，再遍历释放每个格子的对象列表，最后释放格子数组并清零头信息；也可将列表所有权交给 `CMapCellInfo` 析构函数，但必须明确唯一所有权。
3. 增加目标格添加失败故障注入、并发同格移动测试、地图反复加载/释放的堆内存计数测试。

本轮仅新增跨文件函数级理解证据，不改变整文件阅读/理解统计。未构建APK，未进行模拟器或实机验收。


## 2026-12-11 本轮新增：服务端移动阻挡规则与门事件处理差异

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮复核 `GameSvr/Handler_Map.cpp` 与 `GameSvr/ObjectEngine.cpp` 的 `CanMove`、`CheckDoorEvent`、`WalkXY`、`RunTo`、`RunXY`：

1. `CMirMap::CanMove(int nX, int nY, BOOL fFlag)` 先检查地图格有效且 `m_chFlag & 0x01`，再遍历目标格对象列表。对活着、非监察、非隐身的移动角色，只有 `fFlag == FALSE` 时才将该格判为不可移动；`fFlag == TRUE` 时允许与这类角色重叠。死亡、监察或隐身角色不会在该判断中阻挡。
2. `RunTo()` 对每个跑步经过格调用 `CanMove(nX,nY)`，使用默认参数 `FALSE`，因此沿途每一格都按“可见且活动角色阻挡”的规则预检查；随后 `RunXY()` 本身不再调用 `CanMove`，而是直接提交对象列表迁移。
3. `WalkXY()` 的顺序不同：先调用 `CheckDoorEvent`，再调用默认 `CanMove`，最后执行对象列表迁移。也就是说，行走和跑步都采用默认角色阻挡规则，但只有行走路径在本函数中显式查询门/地图事件。
4. `CheckDoorEvent()` 通过格子 `m_sLightNEvent` 的位标志区分门、普通事件及地图移动方向，并写入引用参数 `m_nEvent`。但当前 `WalkXY()` 对返回值只在 `_DOOR_OPEN` 时发送 `RM_DOOROPEN`；对于 `_DOOR_MAPMOVE_FRONT/BACK` 返回值没有在该函数中执行地图切换，而是继续做 `CanMove` 和普通格移动。是否由后续事件处理器读取 `m_nEvent` 完成地图切换，仍需追踪，不能据此断言地图传送功能完全失效。
5. `WalkXY()` 的 `CheckDoorEvent` 发生在 `CanMove` 之前，因此门事件消息可能先于移动阻挡结果被发出；若目标格随后被判定不可通行，当前函数仍可能已经发送 `RM_DOOROPEN`。该顺序值得在动态门格/阻挡格测试中验证。
6. `CanMove` 遍历对象链表的临界区代码仍被注释；本轮确认的是阻挡判定语义与调用差异，不新增并发缺陷的动态证据。

证据：`Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`（`CanMove`、`CheckDoorEvent`、`MoveToMovingObject`）；`ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`（`WalkTo`、`RunTo`、`WalkXY`、`RunXY`）；`ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`（`CM_WALK/CM_RUN`方向请求分派）。

本轮为跨函数语义分析，不增加整文件阅读/深入理解审计计数。尚未进行服务端运行时门事件测试、并发移动测试或Android构建/实机验收。


## 2026-12-11 本轮新增：地图移动事件的延迟执行链

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮继续闭合上一轮留下的 `m_nEvent` 地图移动事件调用链，跨文件检查 `Handler_Map.cpp`、`ObjectEngine.cpp` 与 `ObjectPlayer.cpp`：

1. `Handler_Map.cpp:279-301`：`CMirMap::CheckDoorEvent()` 先从目标格 `m_sLightNEvent` 解析事件编号写入引用参数 `nEvent`；若门事件标志存在且地图移动事件标志 `0x08` 存在，则根据高位标志返回 `_DOOR_MAPMOVE_BACK` 或 `_DOOR_MAPMOVE_FRONT`。否则返回普通 `_DOOR_OPEN`。
2. `ObjectEngine.cpp:1712-1724`：`CCharObject::WalkXY()` 在调用 `CanMove()` 之前调用 `CheckDoorEvent(nX,nY,m_nEvent)`。普通开门时排入 `RM_DOOROPEN`；地图移动返回值不在这里立即执行传送，但事件编号已经写入角色成员 `m_nEvent`。
3. `ObjectPlayer.cpp:2137-2151`：角色下一次执行 `CPlayerObject::Operate()` 时，若 `m_nEvent >= 0` 且小于 `g_nNumOfMoveMapEventInfo`，按该编号查找 `g_pMoveMapEventInfo`，取得目标地图文件名和目标坐标，调用 `GetMap()` 与 `SpaceMove()`，随后把 `m_nEvent` 重置为 -1。因此地图移动是延迟到玩家后续 Operate 周期处理，而不是在 `WalkXY()` 内同步切图。
4. `ObjectEngine.cpp:1220-1249`：`SpaceMove()` 从旧地图当前格移除角色、清空可见对象列表、切换 `m_pMap` 和逻辑坐标，再向新地图添加角色；成功后排入清除对象、地图变更和空间移动显示消息。
5. **新识别的失败路径风险（静态推断）**：`WalkXY()` 先设置 `m_nEvent`，后执行 `CanMove()`。如果目标格带地图移动事件但随后被 `CanMove()` 判定阻挡，函数返回 FALSE，却没有清除刚设置的 `m_nEvent`；玩家后续 `Operate()` 仍会消费该事件并尝试 `SpaceMove()`。这意味着“本次行走被阻挡”仍可能触发地图传送。尚未动态构造该地图格和阻挡对象验证。
6. **跑步路径差异**：`RunTo()` 只逐格调用 `CanMove()`，`RunXY()` 直接迁移终点；当前这条跑步调用链没有调用 `CheckDoorEvent()`。因此仅通过 `WalkXY()` 触发的格子地图移动事件，不会由普通跑步路径同样触发。是否有其他跑步事件机制仍需继续检查。
7. `ObjectPlayer.cpp:2845-2855` 负责把 `RM_CHANGEMAP` 编码为 `SM_CHANGEMAP` 并发送新地图名；`RM_DOOROPEN` 则编码为 `SM_DOOROPEN`。这区分了真正地图切换通知与普通开门动画/状态消息。

证据文件及 SHA：
- `Handler_Map.cpp`: `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`
- `ObjectEngine.cpp`: `528852b610026b1a718c7427f510c9d2015885a8`
- `ObjectPlayer.cpp`: `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`

本轮新增的是跨文件事件链理解证据，不改变整文件阅读/深入理解审计统计。静态路径已闭合；未运行服务器验证阻挡后传送，也未验证跑步经过地图事件的实际行为。未构建 APK、未做模拟器或实机验收。


## 2026-12-11 本轮新增：SpaceMove 跨地图迁移失败路径

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮进一步检查 `CCharObject::SpaceMove()` 与地图对象插入/释放路径，得到以下静态结论：

1. `ObjectEngine.cpp:1220-1249`：`SpaceMove()` 先从旧地图当前格调用 `RemoveObject()`；成功后清空角色可见对象列表，随后立即将 `m_pMap` 改成目标地图并覆盖 `m_nCurrX/m_nCurrY`，最后才调用新地图 `AddNewObject()`。
2. `Handler_Map.cpp:393-425`：`AddNewObject()` 只有目标格存在且 `m_chFlag & 0x01` 时才创建/插入对象节点；目标格无效、不可通行或对象节点分配失败都会返回 FALSE。
3. 因此，若旧地图移除成功但新地图添加失败，角色的地图指针和逻辑坐标已经指向目标地图/目标格，但目标地图对象列表没有该角色；旧地图列表也已移除。此时没有回滚到旧地图的代码，形成角色地图归属与格对象列表不一致的潜在严重状态。新地图加入失败时也不会排入 `RM_CLEAROBJECTS`、`RM_CHANGEMAP`、`RM_SPACEMOVE_SHOW`，客户端可能仍停留在旧地图显示。
4. `ObjectPlayer.cpp:2137-2151`：事件消费端在调用 `SpaceMove()` 后无条件将有效范围内的 `m_nEvent` 置为 -1；`SpaceMove()` 是 void，失败无法反馈给事件消费端重试或回滚。
5. 若 `GetMap()` 返回 NULL，事件消费端不会调用 `SpaceMove()`，但仍会把 `m_nEvent` 清为 -1；该事件不会在后续周期自动重试。这是另一条静态失败语义。
6. 复刻建议：先验证目标地图、目标坐标和格子可插入性，再以地图级事务/锁完成源格移除与目标格插入；插入失败必须恢复源格对象及原地图/坐标。让 `SpaceMove` 返回明确结果，事件编号仅在成功消费后清除；若失败应记录原因并按策略重试或清理。

证据：
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`SpaceMove`。
- `Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，`AddNewObject`、`RemoveObject`。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`Operate` 中地图事件消费。

本轮为跨文件函数级静态分析，不改变整文件阅读/理解审计统计。尚未进行目标格插入失败故障注入、地图切换运行时测试或客户端联机验证；未构建 APK、未进行模拟器或实机验收。


## 2026-12-11 本轮新增：地图事件配置与目标地图查找约束

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮沿地图事件数据结构和目标地图查找继续核验：

1. LegendOfMir2_Server/SQL_Scripts/create_tbl_movemapevnt.sql 定义 TBL_MOVEMAPEVENT：主键 FLD_INDEX，源地图文件名/坐标（FLD_SMAPFILENAME/FLD_SX/FLD_SY），目标地图文件名/坐标（FLD_DMAPFILENAME/FLD_DX/FLD_DY），以及可空描述字段。该表结构本身没有声明目标地图/坐标外键或范围约束；仅凭DDL无法证明配置记录指向有效目标格。
2. Handler_Map.cpp:32-55 的 GetMap() 只遍历 g_xMirMapList 中已存在的地图，按地图名比较并返回指针；没有在查找失败时加载地图。因此地图事件目标地图必须事先成功加载并登记到全局地图列表，否则 GetMap() 返回 NULL。
3. Handler_Map.cpp:35-55 的 LoadMap() 创建 CMirMap 后调用 LoadMapData()，但不检查其布尔返回值；LoadMapData() 失败时会记录失败并返回 FALSE，而调用方仍未显式释放刚创建的 CMirMap。另需确认调用者是否另有清理。LoadMapData() 成功后才把地图加入 g_xMirMapList。因此地图加载失败既不会让 GetMap() 找到目标地图，也存在地图对象未释放的静态风险。
4. Handler_Map.cpp:393-425 的 AddNewObject()：目标格必须存在且 m_chFlag & 0x01；它可能先为格子创建 CWHList，再分配 _TOSOBJECT。若后者分配失败，函数返回 FALSE，但新建的空列表仍留在格子上。SpaceMove() 在调用它之前已经从源格移除角色并改写地图指针/坐标，故目标格拒绝或分配失败都落入前述无回滚窗口。
5. Handler_Map.cpp:316-350 的 MoveToMovingObject() 对普通步行也采用先 RemoveObject 再 AddNewObject 的顺序；目标添加失败同样没有重新插回源格。WalkXY() 只有在整个函数返回 TRUE 后才更新角色坐标，因此此失败情形可能让角色逻辑坐标留在源格，但源格对象节点已移除，形成另一种坐标/对象索引不一致状态。该风险与跨地图 SpaceMove() 相同根因，但发生在普通移动路径。
6. 复刻建议：启动/加载阶段先校验每条地图事件记录的目标地图是否已加载、目标坐标是否在地图范围内且可通行；地图切换和普通移动都应使用具备回滚的原子迁移接口；加载失败必须由调用方释放未登记的地图对象并暴露错误。

证据：
- Handler_Map.cpp SHA a9db48abfd692d0e5fcae6cc77a6920c0c309a96：LoadMap、GetMap、LoadMapData、MoveToMovingObject、AddNewObject。
- create_tbl_movemapevnt.sql SHA f95f4c34e45bc9177a00151d02c1af379d4b6ecc：地图移动事件配置表结构。

本轮仍是源码与DDL静态分析，不改变整文件阅读/理解审计计数。未读取到实际数据库配置数据，不能断言现网事件坐标存在错误；未动态验证内存分配失败、地图加载失败或移动失败路径。未构建 APK、未进行模拟器或真机验收。


## 2026-12-11 本轮新增：地图移动事件数据库装载与索引约束

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮继续追踪 TBL_MOVEMAPEVENT 从数据库进入运行时的完整初始化顺序：

1. Handler_CommonDB.cpp:456-499 的 InitMoveMapEventInfo() 先执行 COUNT(*)，按行数分配 CMoveMapEventInfo 数组，再执行 SELECT * ... ORDER BY FLD_INDEX；循环变量 i 直接作为数组下标，逐行写入源/目标地图名、坐标和 fIsOpen。结构体 CMoveMapEventInfo 没有保存 FLD_INDEX 字段，装载时也没有读取 FLD_INDEX 值。
2. Handler_Map.cpp:279-301 的 CheckDoorEvent() 从地图格 m_sLightNEvent 中解出事件编号 nEvent；ObjectPlayer.cpp:2137-2151 随后直接以 g_pMoveMapEventInfo[m_nEvent] 访问数组。因此运行时事件编号实际上被当作数组下标，而不是通过 FLD_INDEX 查找。
3. 由此得到一个明确的配置数据隐含约束：TBL_MOVEMAPEVENT 的 FLD_INDEX 必须恰好是从 0 开始、连续无缺口的整数序列，并且地图格编码的事件编号必须与该数组顺序一致。DDL 仅将 FLD_INDEX 声明为主键，并不保证从0开始或连续；如果数据从1开始或存在缺号，排序后的数组下标与地图格事件编号就会错配，甚至可能访问越界。未获得真实数据库数据，因此这是配置条件风险，不代表现有数据库已经违反约束。
4. 初始化顺序也已确认：MainWndProc.cpp:53-64 的 InitDataInDatabase() 先调用 InitMoveMapEventInfo()，然后读取当前 ServerNumber 并取得该服务器的地图清单；MainWndProc.cpp:74-95 的 InitializingServer() 再按该地图清单逐个调用 LoadMap()。所以移动事件配置表是全局读取的，而地图集合按 ServerNumber 过滤；事件若指向当前服务器地图清单之外的目标地图，后续 GetMap() 不会自动补载该地图。
5. Handler_CommonDB.cpp:471-499 还存在错误处理薄弱点：仅在计数小于0时返回（零条记录仍分配零长度数组）；第二次 SELECT 执行失败时不重置已分配数组/计数，也没有显式报告装载失败。记录集每次 Fetch 失败时循环继续但该数组元素没有被填充；后续事件编号访问缺少每项有效性标记。具体影响取决于数据库驱动及调用时机，需进一步运行验证。
6. 复刻建议：不要把数据库主键直接隐式映射为数组下标；建立 FLD_INDEX 到事件对象的显式映射，或启动时强制校验索引严格连续且与地图资源编码一致。并在地图加载完成后校验每条事件的目标地图和目标坐标，输出无法解析的事件清单。

证据：
- Handler_CommonDB.cpp SHA 579daf57c2173dc5c084684c9f8fe77fd88cfbe3：InitMoveMapEventInfo。
- MainWndProc.cpp SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042：InitDataInDatabase、InitializingServer。
- Tables.h SHA 395e09acd3c3ace2ccb34079da95d6ac68fc4d67：CMoveMapEventInfo 结构体无 FLD_INDEX 成员。
- Handler_Map.cpp SHA a9db48abfd692d0e5fcae6cc77a6920c0c309a96：CheckDoorEvent。
- ObjectPlayer.cpp SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162：按事件编号直接访问数组。

本轮为跨文件静态数据流分析，不改变整文件阅读/理解审计计数。未读取实际数据库行、未检查具体地图格事件编号分布，也未动态测试索引错配、越界访问或服务器初始化失败路径。未构建 APK、未进行模拟器或真机验收。


## 2026-12-11 本轮新增：客户端与服务端地图事件编号位宽差异

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮把客户端地图文件读取/事件编号提取，与服务端读取同一 CELLINFO 数据/触发事件的逻辑进行对照：

1. 客户端 MapHandler.cpp:204-225 读取 MAPFILEHEADER、TILEINFO 数组和 CELLINFO 数组；服务端 Handler_Map.cpp:132-177 跳过相同长度的 TILEINFO 区域，再读取 CELLINFO，并将每格 shLigntNEvent 原样存入 m_sLightNEvent。两端都直接使用地图文件中的格子事件字。
2. 客户端 MapHandler.cpp:850-856 的 GetEventNum() 用 `(wLigntNEvent & 0xF0) >> 4` 提取事件编号，即仅提取 bit4–7，得到 0–15 的4位编号。
3. 服务端 Handler_Map.cpp:279-301 的 CheckDoorEvent() 则用 `(m_sLightNEvent & 0x3FFF) >> 4` 提取编号，覆盖 bit4–13，结果最多10位；同时以 bit1（0x02）判断门/传送事件，以 bit3（0x08）区分地图移动事件。
4. 因此两端对同一个16位地图格字段的事件编号提取位宽不一致：客户端仅4位，服务端最多10位。若 bit8–13 在真实地图数据中可能置位，服务端可能把这些高位元数据并入事件数组下标，而客户端忽略它们。若格式约定保证 bit8–13 永远为0，则两者在有效数据范围内结果相同。当前尚未获得实际地图文件逐格数据与格式规范，故记录为协议/格式一致性风险，不能直接断言线上数据触发了错误。
5. 客户端 GetEventNum() 的无事件判断也值得单独验证：条件是 `(word == -1) && ((word & 0x07) != 3)`，只有两个子条件同时成立才返回 -1；对普通零值格，第一子条件为假，会继续提取并返回0。该函数可能依赖调用者先行筛选，必须追踪其调用点后才能判断是否造成误报。
6. 复刻建议：统一定义地图格字段的位掩码和事件编号位宽；解码后先验证事件类型标志，再取事件编号；对编号范围、数组映射和目标地图/坐标进行启动时校验。不要分别复制客户端与服务端当前不同的掩码写法。

证据：
- 客户端 MapHandler.cpp SHA 8f8f7ca6f7e1f15251139ba480eb82f882bc6838：LoadMapData、GetEventNum。
- 服务端 Handler_Map.cpp SHA a9db48abfd692d0e5fcae6cc77a6920c0c309a96：LoadMapData、CheckDoorEvent。
- 服务端 ObjectPlayer.cpp SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162：事件编号作为 g_pMoveMapEventInfo 下标使用。

本轮为客户端/服务端跨模块静态对照，不改变整文件阅读/理解审计计数。未检查实际地图文件中的 bit8–13 分布，未追踪客户端 GetEventNum() 的所有调用点，未进行事件编号边界和运行时一致性测试。未构建 APK、未进行模拟器或真机验收。


## 2026-12-11 本轮补充：GetEventNum 无事件哨兵判断存在确定的类型比较缺陷

固定源码基线：legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad。

本轮重新读取客户端 `LegendOfMir2_Client/GameProcess/MapHandler.h` 与 `MapHandler.cpp`，并纠正上一节对无事件判断的描述：

1. `MapHandler.h:43-54` 将 `CELLINFO.wLigntNEvent` 声明为 Windows `WORD`，即无符号16位整数；`MapHandler.h:140` 声明 `GetEventNum()` 返回 `BYTE`。
2. `MapHandler.cpp:850-860` 的 `GetEventNum()` 判断条件是 `(wLigntNEvent == -1) && ((wLigntNEvent & 0x07) != 3)`。在 Windows 的常见定义下，WORD 为 unsigned short；其值经整数提升为 int 后范围为0..65535，故不可能等于 -1。若作者意图检测空格哨兵，应比较 `0xFFFF`/明确的WORD最大值。当前这项哨兵判断恒为假，函数会继续执行编号提取。
3. 因为判断是恒假，而非此前所说“普通零值格第一条件为假”，上一节第5点的解释予以更正。对无事件格是否最终产生错误行为，仍取决于调用者是否在调用前过滤事件类型，以及返回值0如何使用。
4. 客户端 `GetLightInfo()`（MapHandler.cpp:838-845）对同一字段使用 `== 0` 作为早退判断，并将 bit4–13 作为光照颜色类型提取；这进一步说明该WORD字段承载多种格子属性，不能只依据单个掩码推断bit8–13的语义。
5. GitHub代码搜索未返回 `GetEventNum()` 调用点，因此本轮尚不能确定该恒假判断是否在可达业务路径上造成可见影响。后续应通过仓库完整源码检索或本地检出后检索调用点，并用0xFFFF、0x0000、带事件标志的边界值做单元测试。

证据：
- MapHandler.h SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`：CELLINFO字段类型及GetEventNum声明。
- MapHandler.cpp SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`：GetEventNum第850-860行、GetLightInfo第838-845行。
- Handler_Map.cpp SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`：服务端CheckDoorEvent第279-301行。

本轮为静态类型与调用路径核查，不改变整文件阅读/理解审计计数。未检出完整本地仓库、未确认GetEventNum所有调用点，未运行单元测试或客户端。未构建APK、未进行模拟器或真机验收。


## 2026-12-11 本轮补充：地图格WORD字段的事件/光照复用及客户端旧代码边界

继续对照客户端 `MapHandler.cpp` 的相邻函数，补充上一轮位掩码结论：

1. 活跃的 `GetTileLightInfo()`（MapHandler.cpp:838-845）在字段非零或低3位类型标志满足条件时，将 `wLigntNEvent & 0x3FF0` 右移4位作为 `cLightColorType`，即bit4–13在光照格语境下确实承载10位光照类型值；bit15–14另作为光照尺寸类型。
2. 服务端 `CheckDoorEvent()` 只有在bit1（0x02）置位时才把bit4–13解释为移动/门事件编号。因此同一WORD的bit4–13属于按低位类型标志区分的复用字段：光照格路径与门/地图事件路径不能脱离bit0–2的类型语境直接比较。上一节“高位可能是其他元数据”的表述应更精确为：客户端光照函数明确将bit4–13解释为光照类型；门事件分支则将相同位段解释为事件编号。真实地图格是否会同时设置冲突类型位，仍需样本验证。
3. 客户端 `GetEventNum()` 仍然只提取bit4–7，但本轮仓库代码搜索没有找到其调用点；搜索结果为空不能证明绝对未使用，需本地完整检索调用者。服务端的10位编号提取与客户端4位提取可能对应不同历史用途/协议分支，目前不能据此认定运行时必然不兼容。
4. 客户端 `GetDoorState()` 与 `SetDoorState()` 所在代码段以块注释结束（MapHandler.cpp约520-570行）；这段旧门状态逻辑不是当前编译执行路径，不能用其中的 `== 65535` 判断替活跃 `GetEventNum()` 的 `== -1` 作辩护。
5. 因此当前可确定的代码事实是：活跃 `GetEventNum()` 的WORD与-1比较恒假；但它的业务影响尚未闭合。另一个可确定事实是：活跃光照函数使用bit4–13作为光照类型，服务端门事件函数使用bit4–13作为事件索引，需结合低位类型标志和真实地图样本解释。

证据：
- MapHandler.cpp SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`：GetTileLightInfo第838-845行、GetEventNum第850-860行；GetDoorState/SetDoorState位于块注释代码段。
- MapHandler.h SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`：CELLINFO.wLigntNEvent为WORD。
- Handler_Map.cpp SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`：CheckDoorEvent第279-301行。

本轮仍为静态源码对照，不改变整文件阅读/理解审计计数。未取得真实地图样本、未完成GetEventNum调用点检索、未进行地图字段分布统计或运行时测试。未构建APK、未进行模拟器或真机验收。



## 2026-12-11 本轮新增：MAP二进制布局的客户端/服务端读取对照与短读风险

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮沿地图格事件字段继续向上追踪到MAP文件二进制装载入口，确认客户端和服务端对同一文件采用相同的主体布局，但读取策略不同：

1. 客户端 `LegendOfMir2_Client/GameProcess/MapHandler.cpp:204-224`：读取 `MAPFILEHEADER` 后，分配并读取 `(shWidth * shHeight) / 4` 个 `TILEINFO`，再分配并读取 `shWidth * shHeight` 个 `CELLINFO`。客户端确实把两段数组都读入内存。
2. 服务端 `LegendOfMir2_Server/GameSvr/Handler_Map.cpp:132-177`：读取同一 `MAPFILEHEADER`，计算 `nMapSize=shWidth*shHeight`，通过 `SetFilePointer` 跳过 `sizeof(TILEINFO)*nMapSize/4` 字节的瓦片区，再读取完整 `CELLINFO` 数组；随后将每格 `cFlag` 和 `shLigntNEvent` 复制到运行时地图格结构。服务端不需要加载瓦片图像索引，但依赖瓦片区长度准确，才能定位CELLINFO起点。
3. 客户端头文件 `MapHandler.h:24-54` 使用 `#pragma pack(1)`，并声明地图头、瓦片和格子记录；`CELLINFO.wLigntNEvent` 为WORD。客户端直接保留原始16位字段；服务端将文件中的 `shLigntNEvent` 原样复制进 `m_sLightNEvent`，之后由 `CheckDoorEvent()` 按位解释。事件/光照字段不是数据库初始化时生成，而是直接来自MAP文件格子记录。
4. 两端均未验证每次 `ReadFile` 的实际字节数：客户端头、TILEINFO、CELLINFO三次读取都只接收 `dwReadLen` 而不检查返回值/长度；服务端读取头和CELLINFO也未检查，跳过TILEINFO的 `SetFilePointer` 结果同样未校验。若文件被截断、头部尺寸异常或读取发生错误，后续仍可能使用未完整填充的头/数组数据。此为代码层面的健壮性风险，实际触发取决于文件与I/O情况。
5. 服务端另有一个资源失败路径：`pstCellInfo` 分配成功后才关闭文件句柄；若该分配失败，流程落到函数末尾返回FALSE，但该分支没有看到 `CloseHandle(hFile)`。这意味着分配失败时可能泄漏地图文件句柄。尚未通过内存分配故障注入验证。
6. 对Android复刻的直接要求：先校验固定头长度、宽高正值与乘法溢出，再按明确的打包结构/字节序解析；逐段检查实际读取长度，验证TILEINFO段长度和CELLINFO段边界；在完整解析成功后再发布地图对象。不要把服务端“跳过瓦片段”的方式误认为MAP文件没有瓦片段。

证据：
- 客户端 `MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`：LoadMapData第204-224行及CloseHandle第250行附近。
- 客户端 `MapHandler.h` SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`：MAPFILEHEADER/TILEINFO/CELLINFO定义与pack(1)。
- 服务端 `Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`：LoadMapData第132-190行、CELLINFO字段复制及分配失败路径。

本轮为客户端/服务端地图文件装载路径静态对照，不改变整文件阅读/理解审计统计。未读取真实10周年客户端MAP样本、未测量实际文件长度与头部字段分布，未做截断文件/分配失败故障注入，也未进行Android解析器运行测试。未构建APK、未进行模拟器或真机验收。



## 2026-12-11 本轮新增：客户端地图格数组索引步长不一致风险

固定源码基线：`legend176/LegendOfMir2_VC@23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

继续检查客户端 `CMapHandler` 对 `m_pstCellInfo` 的实际访问，发现活跃代码中存在两种不同的线性索引公式：

1. `MapHandler.cpp:821-826` 的 `GetTileAttribute(x,y)` 使用 `y + x * shHeight`。
2. `MapHandler.cpp:838-845` 的 `GetTileLightInfo(x,y)` 也使用 `y + x * shHeight`；同一文件 `GetEventNum(x,y)`（850-860）沿用相同公式。
3. 活跃门索引函数 `GetDoor(x,y)`（约579行）、`IsDoorOpen(x,y)`（约590行）、`OpenDoor/CloseDoor`（约609-629行）和 `GetDoorImgIdx(x,y)`（约640行）使用 `y + x * shWidth`。
4. 对同一块长度为 `shWidth * shHeight` 的CELLINFO数组，若约定坐标参数是(x,y)，列主序线性索引应使用 `y + x * shHeight`；行主序索引则应使用 `x + y * shWidth`。当前门函数的 `y + x * shWidth` 并不等同于标准行主序公式，且与属性/光照/事件函数采用的步长不同。若地图宽高不相等，门状态/门图像索引访问可能指向另一格，甚至在某些坐标下越界；若地图恰为正方形，两种步长数值相同，问题可能被掩盖。
5. 当前尚不能仅凭静态代码断言所有地图都会出现可见故障：还需核实地图尺寸是否始终相等、门索引函数的调用坐标范围，以及资源数据的坐标约定。注释掉的旧门事件代码也使用过另一种 `x + y * shWidth` 写法，但它处于块注释内，不是当前活跃路径，不能用它替活跃门函数背书。
6. Android复刻应集中封装唯一的 `cellIndex(x,y)`，明确采用的维度步长，并让地形阻挡、光照、事件、门索引全部调用同一实现；加入坐标边界检查。测试至少使用一个非正方形合成地图，并在四角及边缘布置不同格标记，逐函数交叉验证，避免正方形地图掩盖索引错误。

证据：
- 客户端 `MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`：`GetTileAttribute`约821-826行；`GetTileLightInfo`约838-845行；`GetEventNum`约850-860行；门索引函数约579-650行。
- 客户端 `MapHandler.h` SHA `def62b22cc33f092a03b9e2e9be2d1be6469a902`：地图头含独立的 `shWidth` 与 `shHeight`，CELLINFO按 `width*height` 分配。

本轮为客户端地图数组访问的静态索引对照，不改变整文件阅读/理解审计计数。尚未取得真实MAP样本核对宽高分布，尚未找到所有门函数调用点，未运行非正方形地图测试或Android解析/渲染测试。未构建APK、未进行模拟器或真机验收。



## 2026-12-11 本轮补充：门索引不一致已追到渲染与移动调用点

在上一节的数组步长疑点基础上，本轮继续读取调用方，确认这不是未使用的孤立函数：

1. `GameProc.cpp` 的 `RenderObject()` 以 `nXCnt`、`nYCnt` 遍历地图，并计算 `nArrayNum = nYCnt + nXCnt * shHeight`；对象绘制、格子动画及地图对象数据均使用这个CELLINFO线性索引。它与 `GetTileAttribute/GetTileLightInfo/GetEventNum` 的列步长一致。
2. 同一渲染循环在绘制门对象时，直接使用当前 `nXCnt,nYCnt` 调用 `GetDoorImgIdx()`。该函数内部却用 `y + x * shWidth` 访问CELLINFO。地图格的普通对象索引与门图像偏移索引因此可能来自不同格子。
3. `GameProc.cpp` 的地图调试/阻挡显示路径调用 `GetTileAttribute(nXCnt,nYCnt)` 和 `IsDoorOpen(nXCnt,nYCnt)`；后者使用 `y+x*shWidth`。所以同一个显示坐标的阻挡格和门状态格可能错位。
4. `Actor.cpp` 的 `CMyHero::SetMotionState()` 在发送 `CM_WALK/CM_RUN` 前，用 `GetNextTileCanMove()` 计算目标格，再调用 `IsDoorOpen(ptNext.x,ptNext.y)` 与 `GetDoor(ptNext.x,ptNext.y)`；这两者均按 `y+x*shWidth` 取格。故该差异实际进入客户端步行/跑步的自动开门请求路径，而非只影响编辑器调试显示。
5. `GameProc.cpp` 收到 `SM_OPENDOOR_OK` / `SM_CLOSEDOOR` 后，调用 `GetDoor`，再调用 `OpenDoor/CloseDoor`；这三个函数都以 `y+x*shWidth` 查找门格。开关门状态通过 `bDoorOffset` 的最高位修改，`IsDoorOpen` 再读取同一标志。该门状态机制本身的位操作闭环存在，但其CELLINFO地址步长与地图主体数据访问不同。
6. 因此可以把结论从“存在函数内部公式差异”提升为“活跃渲染与移动路径确实调用了这些差异函数”。若地图宽高不相等，存在错读门标记、门图像偏移错位、自动开门请求发错门ID的风险；若所有实际地图宽高相等，则该具体步长差异数值上被掩盖。实际地图宽高分布尚未取得，不能断言现网资源已触发。
7. 注释中的旧 `GetDoorState/SetDoorState` 与旧 doorinfo 结构不属于活跃路径；当前活跃门状态主要依赖CELLINFO内的 `bDoorIdx/bDoorOffset`，不要把注释代码当成当前数据装载流程。

证据：
- `GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`：RenderObject约1140-1220行的x/y循环、`nArrayNum`计算和`GetDoorImgIdx`调用；约2656-2688行的属性/门状态调用；约3534-3551行的开关门回包处理。
- `Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`：`CMyHero::SetMotionState`约4487-4528行的步行/跑步开门请求。
- `MapHandler.cpp` SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`：`GetDoor/IsDoorOpen/OpenDoor/CloseDoor/GetDoorImgIdx`约575-650行；`GetTileAttribute/GetTileLightInfo/GetEventNum`约819-860行。

本轮为跨文件调用链静态核验，不改变整文件阅读/理解审计计数。未获得真实MAP文件宽高样本，未构建合成非正方形地图进行动态复现，也未进行Android测试或APK验收。



## 2026-12-11 本轮新增：WHDXGraphic光照混合绘制的右边界RGB通道错位

本轮开始推进超大文件 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`（6,295行）的深入理解，沿着压缩图像RLE解码分支核对绘制目标像素写入。发现一个明确的分支级差异：

1. 函数 `CWHDXGraphicWindow::DrawWithABlendCompDataWithLightedColor()` 从约3590行开始，对压缩像素执行亮度混合并写入目标surface。
2. 在普通像素 `0xC1` 分支，完整落在裁剪范围、左边界相交的写入分别位于约3721行等处，蓝色分量写入使用 `bBShift`、红色分量使用 `bRShift`；但该run跨越裁剪右边界的分支约3752行写成 `bBlueSrc << bRShift`、`bRedSrc << bBShift`，红蓝通道移位反了。
3. 在染色像素 `0xC2/0xC3` 分支，左边界相交/完全落入范围的写入（约3865、3974行）按蓝B、红R移位；但跨越裁剪右边界的分支约3920行再次将蓝色移到R位、红色移到B位。
4. 这两个异常都局限于“压缩run与目标裁剪矩形右边界相交”的分支。若目标像素格式的红、蓝通道掩码/移位不同（典型RGB565即如此），右边缘这段像素会出现红蓝颜色互换；未跨越右边界的run不会走到这两条异常赋值。
5. 该函数内部代码对照支持这是疑似复制/手误，而不是统一的通道布局约定：同一函数其他相邻分支的赋值顺序一致地使用BShift给蓝、RShift给红。仍需用RGB565等真实surface格式构造最小图像，分别让C1、C2/C3 run跨过右边界，动态确认可见色差。
6. 本轮在若干图像封装类和游戏渲染文件中没有找到该函数的直接调用点（检索结果为空）；因此当前结论是“函数实现内存在可静态证明的通道位移不一致”，尚未证明具体游戏场景一定会调用到此函数。Android复刻不能照搬该异常分支，应统一使用通道打包函数，并覆盖四种裁剪关系测试。

证据：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`：函数定义约3590行；普通像素右边界相交写入约3728-3752行；染色像素右边界相交写入约3872-3920行；相邻正常通道打包分支约3721、3782、3865、3974行。
- 同文件 `DrawWithImageForCompClipRgnColor`（约3999行起）等绘制例程的RGB通道打包写法可作同文件交叉对照，但不替代真实像素格式测试。

本轮属于超大文件深入理解的新增静态分析，不改变整文件阅读/理解审计计数。尚未建立可运行的DirectDraw替代测试、未使用真实WIL/WIX图片样本、未进行Android渲染验证；该函数的直接调用点仍待追踪。



## 2026-12-11 本轮补充：确认光照混合函数的类内分派入口，并修正调用链表述

继续追踪上一轮 `DrawWithABlendCompDataWithLightedColor()` 的可达性，读取 `WHDXGraphic.h`：

1. `CWHDXGraphicWindow::DrawWithImageForCompClipRgn(..., BOOL bLighted=FALSE)` 是内联分派包装器（约160-168行）。当 `bLighted` 为TRUE时，它直接调用 `DrawWithABlendCompDataWithLightedColor()`；否则走 `DrawWithImageForCompClipRgnBase()`。
2. 因而上一轮“在若干图像封装类和游戏渲染文件中没有找到该函数的直接调用点”应精确表述为：没有找到游戏模块对该实现函数的直接调用；但类头文件存在明确的公开内联分派入口，且有一个布尔开关可使其执行。实际哪些资源绘制调用传入TRUE、具体游戏对象是否使用该模式，仍需全仓库调用点检索或构建期交叉引用确认。
3. 头文件注释将该分支描述为对压缩图像执行“라이팅 상태로(밝게)”的亮化绘制；这与实现中的固定 `fBright=0.3f` 及通道分量增亮运算相符。它不是普通基础压缩绘制的必经路径，而是显式选择的亮化分支。
4. 这使右边界红蓝通道错位的影响范围更明确：只影响通过该包装器并以 `bLighted=TRUE` 进入此函数、且压缩run跨越裁剪右边界的绘制；不能据此泛化为全部角色/地图贴图都有颜色错误。

证据：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h` SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`：内联包装器约160-168行，声明和注释约188-195行。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`：对应实现约3590行起。

本轮只增加函数入口与影响范围的静态证据，不改变源码审计计数。GitHub代码搜索对包装器调用表达式没有返回结果，实际bLighted=TRUE调用点仍未确认；尚无图像样本和动态像素测试。


## 2026-12-11 本轮补充：用非亮化渲染器作对照，确认通道错位是亮化分支局部异常

本轮继续对照同文件中的 `DrawWithABlendCompDataWithBackBuffer()`（约2799行起）与亮化版本 `DrawWithABlendCompDataWithLightedColor()`（约3590行起），重点核对相同RLE run在左边界、右边界和完整落入裁剪区时的像素打包。

1. 非亮化版本对普通像素 `0xC1` 的右边界相交路径，约2949-2951行仍使用红色分量移入 `bRShift`、蓝色分量移入 `bBShift`；其完整落入区域路径约2973-2975行也一致。
2. 非亮化版本对染色像素 `0xC2/0xC3` 的右边界相交路径约3084-3095行同样保持R/B正确打包；完整区域约3129-3140行亦一致。
3. 与之对照，亮化版本的 `0xC1` 右边界相交路径约3752行，以及 `0xC2/0xC3` 右边界相交路径约3920行，把蓝色分量左移到RShift、红色分量左移到BShift；相邻左边界/完整区域分支按各自掩码正确打包。
4. 因此可以排除“该项目对所有绘制路径有意交换R/B通道”的解释。更准确的静态结论是：同一渲染类的非亮化参考实现维持正常通道映射，而亮化实现仅在右裁剪相交分支出现反向移位，属于局部实现不一致。
5. 两种函数都以 `WORD* pwSrc` 接收压缩数据，函数签名未携带源缓冲区长度；内部按行头、run标签、run长度和像素数递增读取。调用方必须保证压缩流完整且结构合法，函数本身无法据签名提供可靠的源端剩余长度检查。此处是接口层健壮性限制，不代表已经发现某个真实WIL/WIX资源存在截断。
6. 两个函数均以 `ddsd.lPitch >> 1` 计算目标行步长，说明实现没有简单假设surface pitch等于可见宽度；Android复刻应保留显式stride。动态色彩复现仍待完成。

证据：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`：非亮化函数约2799-3155行，亮化函数约3590-3995行。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h` SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`：亮化分派包装器约160-168行。

本轮是静态同类函数对照；未运行DirectDraw测试、未加载真实资源样本、未在Android验证。源码审计计数不变。


## 2026-12-11 本轮新增：亮化压缩绘制在裁剪左边界处可能卡死

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。
证据文件：`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`，blob SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。

静态路径：
1. `CWHDXGraphicWindow::DrawWithABlendCompDataWithLightedColor()` 的RLE逐行解析循环为 `for (INT x = nWidthStart; x < nWidthEnd; )`，循环体必须保证每轮推进x。
2. 普通像素run（0xC1）先保存 `nLastWidth=nCurrWidth`，再令 `nCurrWidth += nCntCopyWord`。当run区间为 `[nLastWidth,nCurrWidth)`，且其末端恰好等于裁剪左边界 `rc.left`（即 `nLastWidth < rc.left && rc.left == nCurrWidth`）时，非相交判断 `rc.left > nCurrWidth || rc.right < nLastWidth` 不成立，进入相交分支；随后左边界分支 `nLastWidth < rc.left && rc.left <= nCurrWidth` 成立。
3. 该左边界分支的像素循环次数 `nCurrWidth-rc.left` 为0，跳过像素的 `x += (rc.left-nLastWidth)` 也是0；分支末尾再次执行 `x += (nCurrWidth-rc.left)`，仍为0。因此x不变，外层RLE循环再次读取同一个run标签，可能无限循环。
4. 染色run（0xC2/0xC3）复制了同样的裁剪条件与推进方式，在相同边界关系下也有同类风险。
5. 这要求某个可见/透明run边界恰好落在裁剪左边界，属于边界条件触发风险；静态分析已能证明该分支没有推进x，但尚未构造实际RLE样本或运行原客户端确认挂起表现。当前影响仅能限定到显式走亮化压缩绘制函数的调用路径。
6. 修复方向：把RLE区间与裁剪区间统一按半开区间判断；无交集时明确推进源指针；任何分支退出前断言/保证 `x > oldX`，并对run长度和行内剩余源字数做边界校验。可用run末端刚好等于clip.left、run起点刚好等于clip.right、跨越左右边界等最小用例覆盖0xC1与0xC2/0xC3。

关键行号（固定commit）：
- 3673：0xC0透明run分支；
- 3680-3725：0xC1普通像素run，左边界分支和可能零推进；
- 3790-3869：0xC2/0xC3染色run，对应的同类零推进分支；
- 3689、3809：当前非相交判断使用严格比较；
- 3696、3816：左边界分支允许 `rc.left == nCurrWidth`；
- 3725、3869：末尾推进量在该等值条件下为0。

证据类型：源码静态控制流分析；未做动态复现、真实WIL/WIX资源验证或Android测试。


## 2026-12-11 勘误：裁剪左边界等于run末端并不会导致RLE循环卡死

对上一节“亮化压缩绘制在裁剪左边界处可能卡死”的逐语句复核后，撤回该结论。先前把 `x += (rc.left-nLastWidth)` 误读为0；当 `rc.left == nCurrWidth` 且 `nLastWidth < rc.left` 时，该增量恰好等于整个run的像素数，源指针已前进到run末尾。随后 `x += (nCurrWidth-rc.left)` 为0，但并不影响此前已经完成的推进，因此不会因这一条件停留在同一run。0xC2/0xC3分支具有同样的推进方式。

因此该边界条件不是已证实的死循环缺陷；上一节只保留为已撤回的误报记录，不应作为源码缺陷或Android修复依据。本轮没有由此确认新的渲染缺陷。仍需继续检查RLE源缓冲区长度、行长度与异常run数据的健壮性，并通过最小样本做动态验证。


## 2026-12-11 本轮新增：客户端与服务端八方向阻挡检查语义对照

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- 客户端 `LegendOfMir2_Client/GameProcess/MapHandler.cpp`，SHA `8f8f7ca6f7e1f15251139ba480eb82f882bc6838`，`GetNextTileCanMove()` 约864-935行。
- 客户端 `LegendOfMir2_Client/GameProcess/Actor.cpp`，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，`CMyHero::SetMotionState()` 约4486-4525行；键盘方向移动/跑步输入分支约5890-5901行。
- 服务端 `LegendOfMir2_Server/GameSvr/Handler_Map.cpp`，SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，`CMirMap::CanMove()` 约226-270行。
- 服务端 `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，SHA `528852b610026b1a718c7427f510c9d2015885a8`，`RunTo()` 约1663-1707行、`WalkXY()` 约1712-1743行、`RunXY()` 约1746-1768行。
- 服务端 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，CM_WALK/CM_RUN处理约2300-2355行。

对照结论：
1. 客户端 `GetNextTileCanMove(x,y,dir,gap)` 对八个方向均直接计算一个目标格坐标，并只对该目标格调用 `GetTileAttribute()`；对角方向没有额外检查两个相邻正交格。
2. 服务端 `RunTo()` 按方向逐步累加目标坐标，每一步仅调用 `CMirMap::CanMove(x,y)`；服务端 `CanMove()` 检查该目标格地形标志及其对象列表，不额外检查对角相邻正交格。
3. 因此客户端和服务端在“对角移动是否检查侧边两个正交格”这一点上实现一致：均只检查对角目标格。不能把现代常见的禁止斜向切角规则擅自加入Android复刻，否则可能改变原版可通过的路线。
4. 服务端普通步行由 `WalkXY()` 先调用 `CheckDoorEvent()` 再检查 `CanMove()`；跑步由 `RunTo()` 逐格调用 `CanMove()`，随后 `RunXY()` 直接迁移终点，不经过 `CheckDoorEvent()`。客户端跑步输入同样按步长调用 `GetNextTileCanMove()`，但地图事件触发差异仍需按完整消息/地图数据链单独处理。
5. 这是一项已由客户端/服务端双端源码交叉验证的兼容性行为，不是新发现的缺陷。对Android移动实现的意义是：方向格计算、阻挡检查和跑步步数应与原版一致；地图事件则不能简单地把步行逻辑复制给跑步。

证据类型：双端静态源码交叉验证；尚未用实际地图做八方向/斜角边界运行测试，也未进行Android输入延迟或网络预测测试。


## 2026-12-11 本轮新增：服务端步行与跑步均以方向为准，忽略客户端坐标参数

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据文件：
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，固定commit源码，CM_WALK/CM_RUN消息处理约2300-2355行。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，`WalkTo()`、`RunTo()`、`WalkXY()`、`RunXY()`约1640-1770行。

静态调用链：
1. CM_WALK处理分支当前活跃代码调用 `WalkTo(lpProcessMsg->wParam)`，即只把消息方向传入服务端移动入口；原先直接使用 `WalkXY(lpProcessMsg->lParam1, lpProcessMsg->lParam2, ...)` 的坐标式调用被注释。
2. CM_RUN处理分支当前活跃代码调用 `RunTo(lpProcessMsg->wParam)`；原先直接使用客户端坐标调用 `RunXY(...)` 的代码同样被注释。
3. `WalkTo()`通过服务端角色当前坐标和方向计算下一格，再调用 `WalkXY()`。
4. `RunTo()`从服务端角色当前坐标出发，按方向逐格计算目标点并检查阻挡，最后调用 `RunXY()`。
5. 因而在这两个消息分支中，客户端消息携带的坐标参数并不决定角色最终落点；服务端按自身当前坐标和方向重新计算，构成服务端权威移动路径。客户端预测位置与服务端计算不一致时，应以服务端移动广播/确认结果为准进行校正。

Android复刻意义：
- 局域网或网络模式下，不应把客户端摇杆产生的目标坐标直接当成服务端最终坐标。
- 输入层可连续输出方向意图；服务端应从权威坐标推导步行/跑步终点，并返回/广播确认结果。
- 本地预测可以改善手感，但必须允许服务端结果校正。

证据类型：服务端静态调用链分析；未进行伪造坐标包测试、联机抓包或Android动态验证。该结论不改变文件阅读/理解审计计数。


## 2026-12-11 本轮新增：步行与跑步的服务端周期资源扣减不同

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，`CCharObject::WalkXY()` 与 `CCharObject::RunXY()`，约1712-1780行。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，CM_WALK/CM_RUN分派约2300-2355行。

静态对照：
1. `WalkXY()` 成功移动后：更新坐标/方向，并执行 `m_dwHealthTick -= 20`。
2. `RunXY()` 成功移动后：更新坐标/方向，执行 `m_dwHealthTick -= 150`、`m_dwSpellTick -= 10`，将 `m_dwSpellTick` 限制到不小于0，并分别递减 `m_btPerHealth` 与 `m_btPerSpell`。
3. 这些扣减仅发生在 `MoveToMovingObject()` 成功后；失败的移动不会走到对应扣减语句。
4. 因而原版跑步与步行不仅移动距离、阻挡检查、地图事件路径不同，成功移动后的服务端计时/周期计数也不同。不能把WalkXY的成功尾部原样复用给RunXY，或反过来。

Android复刻意义：
- 若目标是忠实复刻服务端规则，应将步行/跑步的移动成功副作用分开建模；单机模式若模拟原版节奏，也应明确是否保留不同的HP/MP周期计数推进。
- 这些字段的完整语义（tick单位、计数器消费点及最终对HP/MP恢复的影响）仍需继续追踪调用方，不能仅凭减法语句推断实际恢复量或时间比例。

证据类型：固定commit静态源码对照；未做服务器运行时计时测量或Android动态验证。审计文件阅读/理解计数不变。


## 2026-12-11 本轮新增：移动/攻击对自然恢复计时与药效分段计数的影响

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据文件：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，SHA `528852b610026b1a718c7427f510c9d2015885a8`：`RestoreHealSpell()`约378-543行；`WalkXY()/RunXY()`约1720-1765行；`HitXY()`约2165-2210行。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h`，SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：恢复计时与分段计数字段约247-260行。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：受击消息处理约2785-2810行。

追踪结果：
1. `RestoreHealSpell()`以 `(GetTickCount()-m_dwTickSec)/20` 计算经过的计时单位，并累加到 `m_dwHealthTick`、`m_dwSpellTick`；源码注释标注每秒50个单位。
2. 当HP低于上限且 `m_dwHealthTick >= HEALTHFILLTICK` 时，单次自然恢复量为 `MaxHP/15+1`；MP低于上限且 `m_dwSpellTick >= SPELLFILLTICK` 时，单次自然恢复量为 `MaxMP/18+1`。达到阈值后对应tick归零。具体阈值宏数值尚未在本轮追到，故不换算成秒数。
3. `RunXY()`成功移动后减少HealthTick 150、SpellTick 10，并减少PerHealth/PerSpell各1；`WalkXY()`成功移动后只减少HealthTick 20。故移动会改变自然HP/MP恢复进度，其中跑步对HP计时的回退远大于步行，且跑步额外回退MP计时。
4. `HitXY()`成功攻击后又减少HealthTick/SpellTick各100，PerHealth/PerSpell各2；服务端受击消息处理在自身角色受到伤害时将两个自然恢复tick清零，并递减PerHealth/PerSpell各1。因此攻击和受击也会影响这些恢复进度/分段参数，不能把移动扣减视为唯一来源。
5. `RestoreHealSpell()`在处理 `m_IncHealth/m_IncSpell/m_IncHealing` 这些待恢复量时，会按 `m_btPerHealth/m_btPerSpell/m_btPerHealing` 分批消耗，并在每次处理后按角色等级重设PerHealth/PerSpell（`5 + Level/10`）及PerHealing（5）。当分段计数小于等于0时先钳制为1，避免分批量为0或负数。
6. 这些 Per* 字段主要影响待恢复量的分批消耗；自然HP/MP tick阈值恢复使用独立的HealthTick/SpellTick。Android若只实现“跑步扣HP/MP恢复条”而不实现这些分段参数，会遗漏药效/持续恢复类行为。

边界与待核验：
- 本轮没有取得 `HEALTHFILLTICK`、`SPELLFILLTICK` 的宏定义数值，也没有测量 `RestoreHealSpell()` 实际调度频率，因此不宣称自然恢复的精确秒数。
- 静态读取发现 `RestoreHealSpell()` 中 `m_IncSpell` 的分支在某条路径将分段量加到 `nHP`，而不是 `nMP`；这是值得单独核验的疑似实现错误，本章节不将其定性为已动态复现缺陷。
- 以上均为固定commit静态调用/字段分析；未运行服务器或进行Android动态验证。审计阅读/理解计数不变。


## 2026-12-11 本轮补充：自然恢复阈值宏已定位，Run()调用入口仍待确认

源码基线仍为 `legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增证据：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，文件开头约第6-7行定义：
  - `HEALTHFILLTICK = 1500`
  - `SPELLFILLTICK = 800`
- 同文件 `RestoreHealSpell()`约378-450行：`GetTickCount`差值除以20，源码注释为每秒50单位；分别在1500/800阈值恢复，触发后tick归零。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::Run()`约1558行调用`RestoreHealSpell()`。
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，`CMonsterObject::InheritedRun()`约1211行调用`RestoreHealSpell()`，随后调用`CCharObject::Run()`。

推导（以代码注释的50单位/秒为前提）：
- HP自然恢复计时阈值1500，对应约30秒；
- MP自然恢复计时阈值800，对应约16秒。
- 这只是计时阈值换算，不代表每个角色在所有情况下固定每30/16秒恢复；移动/攻击扣减tick、HP/MP已满时不恢复、计时归零逻辑都会影响实际节奏。
- 已知`CPlayerObject::Run()`和怪物继承Run路径执行恢复，但本轮尚未追到角色Run()的调度频率/调用者，故不将50单位/秒与Run()调用频率混为一谈。

进一步确认的疑似代码错误：
- `RestoreHealSpell()`处理`m_IncSpell`的分支，在分段量大于等于`m_btPerSpell`时执行`nHP += m_btPerSpell`，随后递减`m_IncSpell`；小于分段量的分支则加到`nMP`。这是同一MP待恢复队列在两种数量分支中写入不同输出变量，静态上高度可疑，建议后续核对历史版本或动态测试；仍不宣称已动态复现。

审计统计不变；本轮只补充研究日志，没有修改源仓库。


## 2026-12-11 本轮新增：确认持续恢复药效中 MP 分段路径误加到 HP

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::EatItem()` 约202-218行：普通非shape-1药品把 `wDuraMax` 累加到 `m_IncHealth`，把 `dwRSource` 累加到 `m_IncSpell`；shape-1则直接调用 `IncHealthSpell(HP, MP)`。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`CCharObject::RestoreHealSpell()` 约476-494行：处理 `m_IncSpell` 时，若 `m_IncSpell < m_btPerSpell`，执行 `nMP += m_IncSpell`；否则执行 `nHP += m_btPerSpell` 并从 `m_IncSpell` 扣除分段量。
- 同文件 `CCharObject::IncHealthSpell()` 约1775-1795行：`nHP` 明确加到HP，`nMP` 明确加到MP。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`，约304行声明 `IncHealthSpell(int nHP, int nMP)`。

结论：`m_IncSpell` 的来源是药品MP恢复量；其不足一个分段时进入MP，达到/超过一个分段时却进入HP。结合 `IncHealthSpell(nHP,nMP)` 的参数语义，这不是单纯变量命名歧义，而是静态数据流已闭合的分支不一致，极可能是将 `nMP += m_btPerSpell` 误写为 `nHP += m_btPerSpell`。影响条件是单次待处理MP恢复量达到当前 `m_btPerSpell` 分段值；实际运行结果仍未动态复现，也未核对历史版本，因此保留“源码高度疑似缺陷”定性。

Android复刻建议：不要无条件照搬该疑似错误；将MP持续恢复分段写入MP通道，并以原始客户端/目标版本实测确认行为。若目标是严格兼容该服务端二进制行为，应把“修复”与“兼容模式”分开。

本轮另行追踪恢复调度：`ProcessUserHuman.cpp` 主循环约88-98行对游戏用户调用 `CUserInfo::Operate()`；`UserInfo.cpp` 约893-908行再调用玩家对象的 `Operate()`；`ObjectPlayer.h` 声明了虚函数 `Operate()` 与 `Run()`，但本轮尚未找到玩家对象 `Operate()` 的具体实现/Run调度点。因此目前只能确认用户主循环的入口，不能据此推算 `CPlayerObject::Run()` 的执行频率；该调度链仍列为待查。

证据类型：固定commit静态数据流与调用入口分析；未运行服务端、未动态复现药品效果、未进行Android验证。源码审计阅读/理解计数不变。


## 2026-12-11 本轮新增：玩家自然恢复 Run 调度链已闭合

源码基线：`legend176/LegendOfMir2_VC`，`master`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，主循环约第83-100行：遍历 `g_xUserInfoList`，对 `m_btCurrentMode == USERMODE_PLAYGAME` 的用户调用 `pUserInfo->Operate()`；完成用户和Gate处理后调用 `SleepEx(1, TRUE)`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，`CUserInfo::Operate()` 约893-908行：更新视野/昼夜信息后调用 `m_pxPlayerObject->Operate()`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::Operate()` 约2118-2152行：处理技能超时和地图移动事件后，直接调用 `Run()`。
- 同文件 `CPlayerObject::Run()` 约1556-1580行：首先调用 `RestoreHealSpell()`，若返回死亡条件则执行 `Die()`；之后清理召唤对象列表，最后调用 `CCharObject::Run()`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6` 声明虚函数 `Operate()` 与 `Run()`，与上述覆盖实现一致。

结论：玩家自然恢复的静态调用链已经闭合为 `ProcessUserHuman线程循环 → CUserInfo::Operate → CPlayerObject::Operate → CPlayerObject::Run → RestoreHealSpell`。玩家对象Run不是只在移动或攻击时调用，而是挂在每轮在线玩家处理路径上。外层循环末尾有 `SleepEx(1, TRUE)`，但每轮还要遍历全部玩家、处理队列和Gate发送，因此不能把它简单等同为每个玩家固定1000Hz；真实频率取决于在线用户数量、各玩家处理耗时、线程调度与其他工作。自然恢复的50单位/秒换算仍只是GetTickCount差值算法的源码注释口径，必须结合实际循环频率/运行时采样才能确定离散恢复表现。

证据类型：固定commit静态调用链已闭合；未运行服务器、未测量线程循环周期或自然恢复实际时间分布。审计阅读/理解计数不变。


## 2026-12-11 本轮补充：未读审计项分类与MP持续恢复数据流复核

审计基线：`LegendOfMir2_VC` 固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；审计文件当前495条记录，已阅读425、已理解422、未读70；本轮未修改审计状态与计数。

### 未读项分类
重新枚举70个未读路径后，确认它们均不是`.cpp/.h`源码：
- Visual Studio工程/索引/状态类：`.aps` 11、`.ncb` 10、`.opt` 10、`.plg` 11、`.positions` 5、`.suo` 1、`.scc` 1，共49项。
- 图标/光标/位图资源：`.ico` 10、`.bmp` 6、`.cur` 1，共17项。
- 工具二进制/目标文件：`.exe` 2、`.obj` 2，共4项。

因此当前347个C/C++文件已全部完成阅读；剩余70项仍保留为未读审计项，不将工程缓存、图片资源和二进制误算成源码已理解。图标/位图若后续影响资源/UI研究，应按视觉资源另行检查；工具二进制不以源码阅读口径处理。

### MP持续恢复路径再次核对
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::EatItem()`约200-218行：非shape-1药品将`dwRSource`累加到`m_IncSpell`；shape-1药品走`IncHealthSpell(HP,MP)`直接恢复路径。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`RestoreHealSpell()`约476-494行：`m_IncSpell < m_btPerSpell`时加到`nMP`，否则加到`nHP`后递减`m_IncSpell`。
- 同文件约1775-1790行，最终分别将`nHP`和`nMP`写入HP/MP并封顶；因此当待处理MP量达到分段阈值时，错误写入HP不会在最终应用阶段自动纠正。

结论仍为静态代码证据支持的高度疑似变量写错：分段分支应进一步核验是否本意为`nMP += m_btPerSpell`。本轮只是复核数据流，没有动态运行或历史版本对照，不能宣称已复现。源码阅读/理解统计不变。

证据类型：固定commit源码片段复核与审计路径扩展名分类；无服务器动态测试、无Android验证。


## 2026-12-11 本轮新增：WHDXGraphic亮化路径已追到Actor焦点绘制调用

源码基线：`legend176/LegendOfMir2_VC`，`master`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 调用链证据
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h` SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`，约160-168行：`DrawWithImageForCompClipRgn(..., BOOL bLighted=FALSE)`在bLighted为TRUE时转调`DrawWithABlendCompDataWithLightedColor()`，否则走普通压缩裁剪绘制。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，约194-225行：`CActor::DrawWithEffected(..., BOOL bFocused,...)`在`_STATE_NOTUSED`默认分支调用`DrawWithImageForCompClipRgn(..., bFocused)`，即将焦点标志直接作为bLighted传入。
- 同文件约2069行、2402行以及4003、4013、4026、4033、4042行可见主体、马匹、武器和头发绘制调用`DrawWithEffected`并传递bFocused；因此亮化函数不是只有声明或孤立实现，而是接入角色绘制路径的条件分支。约2017行阴影绘制也将bFocused传给`DrawWithImageForCompClipRgn`。
- `WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，`DrawWithABlendCompDataWithLightedColor()`约3600-4000行：C1普通像素run和C2/C3染色run在run跨越裁剪右边界的分支中，打包目标WORD时把蓝通道移位用成RShift、红通道移位用成BShift；左边界裁剪分支和run完整落入裁剪区分支则使用各自正确的BShift/RShift。RGB565等红蓝移位不同的格式下，右边界相交像素存在红蓝通道互换风险。

### 结论与限制
此前“是否存在真实调用者传入TRUE”这一点已进一步收窄：Actor默认状态绘制明确把bFocused传入bLighted，且主体/马匹/武器/头发均经过该绘制入口；当该焦点参数为TRUE时会走亮化路径。当前片段证明参数传递链，但本轮尚未定位所有bFocused赋值来源，也未证明具体运行场景必然触发右边界交叉。该缺陷仍需用RGB565 surface构造C1、C2/C3右边界最小测试验证视觉结果。

另一个实现边界：亮化函数的`pwSrc`只有裸WORD指针，没有源缓冲区长度参数；逐行读取行长度和run长度时无法在函数内部证明源剩余数据足够。此为潜在越界读取面，需由上游资源解析器保证输入完整，Android实现应使用带长度的安全游标。

证据类型：固定commit静态实现+调用链追踪；无真实资源/运行时截图/Android动态验证。源码审计计数不变；超大文件专项仍为7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：WHDX亮化焦点标志的上游来源已追到鼠标命中检测

源码基线：`legend176/LegendOfMir2_VC`，`master`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，约第1518-1541行：绘制主角时，只有鼠标位置命中 `m_xMyHero.m_rcActor` 且当前没有 `m_pxMouseTargetActor` 时才将 `bFocused=TRUE`，并把主角设为鼠标目标；否则为FALSE。
- 同文件约第1561-1563行：绘制其他角色前，按 `pxActor == m_pxMouseTargetActor` 设置焦点标志；绘制完成后第1624行将 `bFocused` 重置为FALSE。
- 同文件约第1577、1585、1590行：该焦点标志传给玩家角色、NPC、怪物的 `DrawActor()`。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，约第194-225行：`CActor::DrawWithEffected()` 默认状态分支将 `bFocused` 传给 `DrawWithImageForCompClipRgn()` 的 `bLighted` 参数。
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.h` 声明该接口在 `bLighted=TRUE` 时进入 `DrawWithABlendCompDataWithLightedColor()`。

结论：亮化绘制的焦点参数并非任意标志，而是与鼠标命中/当前鼠标目标角色关联。主角被鼠标命中且没有其他鼠标目标时，或其他角色正是鼠标目标时，绘制链会传入TRUE，从而具备进入亮化函数的真实条件。结合前轮已定位的C1/C2/C3跨裁剪右边界红蓝通道移位不一致，已确认缺陷条件可由鼠标目标焦点状态触发；但仍不能断言每次鼠标悬停都会产生可见色偏，必须同时满足压缩run跨越绘制裁剪右边界等像素条件。

尚未做RGB565最小测试、真实WIL资源回放或运行时截图；仍属静态调用链结论。审计计数不变。


## 2026-12-11 本轮新增：WHDX亮化压缩流的行边界与run长度缺少源缓冲区约束

源码基线：`legend176/LegendOfMir2_VC`，`master`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，`DrawWithABlendCompDataWithLightedColor()`约3641-3695行：用`pwSrc[nWidthStart]`读取每行长度；垂直裁剪时按行长度推进源偏移；可见行内循环以`x < nWidthEnd`作为行终止条件。
- 同函数约3673-3688行：C0分支读取一个WORD计数并推进源游标；C1分支读取计数，再按计数访问`pwSrc[x+nCheck]`并推进游标。
- 同函数约3790-3805行及后续C2/C3处理：先读取压缩类型/染色参数和run计数，再按run计数访问后续像素数据；最终行结束时无条件推进到下一行起始位置。
- 函数接口仅接收裸`WORD* pwSrc`及图像宽高，没有源缓冲区WORD长度或结束指针；上述读取路径未见在函数内对源总长度、行头是否存在、run计数是否越过当前行剩余字数进行校验。

结论：绘制器以资源流内部的行长度和run计数控制游标，但调用接口不携带可验证的源缓冲区边界。对于完整且可信的原版资源，这可能依赖上游WIL解码器保证数据正确；对截断、损坏或构造输入，当前函数本身无法证明读取不会越过源缓冲区。Android实现不应照搬裸指针接口，建议采用带总长度的WORD游标，逐行验证行长度不超过剩余数据，逐run验证控制字、计数、调色字和像素载荷完整，并校验累计像素宽度与声明宽度相容；失败时拒绝绘制而非继续推进。

本轮仍是静态边界审查：未构造损坏WIL样本、未运行原版函数或ASan测试，不能声称已复现越界。审计阅读/理解计数不变；超大文件仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：WHDX压缩行遇到未知控制字时缺少前进/失败分支

源码基线：`legend176/LegendOfMir2_VC`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，`DrawWithABlendCompDataWithLightedColor()`约3671-3990行：行内循环条件为`x < nWidthEnd`，分支只处理`0xC0`、`0xC1`、`0xC2`、`0xC3`四种控制字；四个分支均会推进x，但该if/else-if链没有最终else处理未知控制字。
- 同文件`DrawWithABlendCompDataWithBackBuffer()`约2881-3155行的普通压缩绘制路径采用同样的四种标记分支结构，也未见未知标记兜底。
- 对亮化函数而言，若行内当前WORD既不是四种已知标记，循环体不改变x，循环条件仍成立，因而会在同一位置重复判断，形成不终止循环；如果输入为损坏/不兼容压缩流，可能卡住绘制线程。该结论以控制流静态推演成立，尚未构造未知标记样本动态验证。

格式语义进一步确认：
- C0：透明跳过，控制字后读一个WORD像素计数，不读取像素载荷。
- C1：普通像素run，控制字后读计数，随后读取对应数量的像素WORD。
- C2/C3：染色像素run，标记决定使用`wChooseColor1/2`；之后读取计数，再读取对应数量像素WORD并按所选颜色/亮化规则处理。
- 每行开头先读取一个WORD行长度，代码用该长度推进到行数据末尾；每行结束后再跨过一个WORD边界并重置累计像素宽度。行长度单位为WORD。此处仍需用真实WIL样本核对行长度是否严格等于控制流+载荷字数以及声明图像宽度是否总能对齐。

Android建议：解析器对未知控制字必须立即返回格式错误，禁止无进展循环；每次迭代都要求源游标严格前进；同时校验行剩余WORD数、run计数、像素载荷长度及累计宽度。原版兼容模式也应把未知标记处理为可诊断错误，而不是死循环。

限制：无真实资源样本、无运行时挂起复现、无Android实现测试。审计计数不变；超大文件专项仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：SpaceMove失败后调用方仍清除事件并继续Run，角色可能脱离地图对象表

源码基线：`legend176/LegendOfMir2_VC`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- 服务端`LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`CCharObject::SpaceMove()`约1220-1251行：先调用旧地图`m_pMap->RemoveObject(m_nCurrX,m_nCurrY,OS_MOVINGOBJECT,this)`；成功后清空可见对象列表，将`m_pMap`切换为目标地图并写入目标坐标；最后尝试`m_pMap->AddNewObject(...)`。若目标插入失败，函数没有回滚旧地图对象、地图指针、坐标或可见列表，也没有返回成功/失败状态（返回类型void）。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::Operate()`约2137-2150行：地图移动事件有效时调用`GetMap()`；只要目标地图指针非空就调用`SpaceMove()`；随后无条件将`m_nEvent=-1`，接着继续执行`Run()`。调用方无法获知目标格插入失败，也不会保留事件重试。
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，`CMirMap::AddNewObject()`约393-424行：只有目标格存在且`m_chFlag & 0x01`成立，并成功分配对象记录，才会插入并返回TRUE；地图外坐标、不可放置格或分配失败都会返回FALSE。

结论：地图移动事件只检查目标地图是否存在，没有在调用SpaceMove前确认目标坐标可插入。若旧地图RemoveObject成功而目标AddNewObject失败，角色的`m_pMap`和坐标已指向新地图/新坐标，但它不在新地图对象列表中；旧地图列表也已删除，且事件被调用方清除。后续Run仍会执行，角色可能成为无法被地图格对象遍历发现的“脱图对象”。这是由静态调用链和插入条件推出的失败状态，不代表已在运行服务器复现。

Android/服务端重构建议：把跨图迁移改成有结果的事务式操作；迁移前验证目标地图边界、目标格标志与占用策略，成功插入后再提交对象地图指针/坐标并清理旧状态；失败时恢复旧地图占位与可见对象状态，或保留事件并明确失败原因。需注意现有`MoveToMovingObject()`也呈现先Remove再Add且无回滚的同类非原子结构，迁移问题并非SpaceMove独有。

限制：静态源码分析，未运行服务器、未注入目标格不可放置/内存分配失败，也未验证实际地图事件配置是否存在此类目标坐标。审计计数不变；超大文件专项仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：SpaceMove与普通移动共享“先移除后插入”非原子路径；常规文件识别一项IDE元数据

源码基线：`legend176/LegendOfMir2_VC`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### 服务端移动路径补充
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`CCharObject::WalkXY()`约1712-1740行：先检查门事件与`CanMove`，再调用`MoveToMovingObject(old,new,this)`；只有返回TRUE才更新角色坐标/方向并扣除步行恢复计时。
- 同文件`RunXY()`约1742-1770行：调用同一个`MoveToMovingObject`，成功后才更新角色坐标/方向和跑步资源计时。故底层地图对象表移动失败时，WalkXY/RunXY不会提交角色坐标，但地图对象表可能已经被底层函数部分修改。
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，`CMirMap::MoveToMovingObject()`约313-343行：先`RemoveObject(old)`，再`AddNewObject(target)`；若目标插入失败，仅返回FALSE，没有把对象重新插回旧格。它与SpaceMove的跨地图迁移具有相同的“先删旧记录、后加新记录、失败不回滚”结构。
- 同文件`AddNewObject()`约393-424行：目标格需存在且`m_chFlag & 0x01`，之后分配并追加对象记录；未检查目标格是否已有其他移动对象。该函数之前的目标格对象列表非空检查代码已被注释（MoveToMovingObject约322-331行）。因此不能把它当作完整的占格互斥检查；实际是否允许叠格还需结合CanMove、上层碰撞查询和运行时对象列表验证。

结论：普通Walk/Run和SpaceMove均有对象表更新非原子风险。普通移动失败时，角色坐标保持旧值，但旧格记录可能已删除；SpaceMove失败时还可能同时留下新地图指针/坐标与缺失对象记录。Android单机/局域网服务端若重写，应采用先验证目标格、保证目标插入成功后再提交角色状态的事务式移动，并对失败回滚旧对象记录。此为静态分析，未运行服务端或注入分配失败。

### 常规逐文件阅读新增
- `LegendOfMir2_Client/Mir2Ex.positions` SHA `a3788ededdacd34b479b6d5b57fa79f483baa00f`，完整读取532字节。内容为Visual Studio WndTabs的Tab Positions工作区状态，记录IDE打开文档/窗格标签位置及本机路径片段，不是游戏运行资源或逻辑代码；已在审计表标记为read/understood。

本轮新增常规审计完成1项；C/C++文件统计不变。未进行APK构建、模拟器截图或真机移动验收。


## 2026-12-11 本轮新增：玩家消息队列的所有权、Ghost分支泄漏与队列计数同步边界

源码基线：`legend176/LegendOfMir2_VC`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，`CCharObject::AddProcess()`约1067-1100行：先执行`new _TPROCESSMSG`，随后才判断`!m_fIsGhost`。若对象已经是Ghost，刚分配的消息结构不会入队，也没有delete，调用一次泄漏一个`_TPROCESSMSG`。相邻`AddDelayProcess()`约1104-1135行没有Ghost条件，会继续分配并入延迟队列。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6`，约178-179行：普通队列和延迟队列成员均为`CWHQueue`。
- `LegendOfMir2_Server/Def/Queue.h` SHA `bfaeba74c3e6903312b8b3730527319302050da3`：`CWHQueue::PushQ/PopQ`分别在调用`Enqueue/Dequeue`前后执行`Lock/Unlock`；因此`ObjectEngine.cpp`中AddProcess和Operate外围注释掉的显式锁，并不等于Push/Pop完全无锁。
- `LegendOfMir2_Server/Def/_OrzEx/syncobj.h` SHA `e251277431d16eb46cd2b564358b3f28acaae03a`及`syncobj.cpp`：`CIntLock`是`CCriticalSection`别名，Lock/Unlock使用Windows临界区。
- `LegendOfMir2_Server/Def/_OrzEx/list.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CList::GetCount()`直接返回`m_nCount`，没有获取锁；CWHQueue没有重写GetCount。因此队列Push/Pop有锁，但`CPlayerObject::Operate()`读取队列计数的快照并非同一把锁保护。并发入队时，快照可能偏旧：本轮少处理或多尝试Pop空队列；Pop本身仍受锁保护，不能据此直接断言链表结构被并发破坏。
- 同一`list.h`：`CWHQueue::~CWHQueue()`调用`ClearAll()`；`CList::ClearAll()`默认删除每个节点所指向的`_TPROCESSMSG`对象，但不会知道并释放消息结构内部的`pszData`数组。
- `ObjectEngine.cpp` SHA同上，`AddProcess()`和`AddDelayProcess()`约1085-1130行：当`pszData`非空时另行`new char[nLen]`并复制；`ObjectEngine.h`声明的`CCharObject`析构函数由队列成员析构接管队列节点，但`CCharObject::~CCharObject()`约79-95行只显式清理可见对象列表，没有在队列清理前逐条释放消息的`pszData`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，`CPlayerObject::Operate()`约2118-2270行：先执行Run，再按进入本轮时读取的延迟队列计数逐条处理；随后读取普通队列计数并处理该批消息。处理期间新入队的消息通常留到下一轮Operate。

结论：确认至少两处有条件的消息内存泄漏路径：Ghost状态下调用AddProcess会泄漏刚分配的消息结构；对象析构时若队列里仍有带pszData的消息，队列节点清理会删除消息结构，却不会释放其独立字符串缓冲区。另有GetCount快照没有锁保护的问题，但Push/Pop本身由CWHQueue临界区保护，影响应表述为批次计数可能过期，而不是未经证明的队列链表损坏。

Android实现建议：消息对象采用RAII/托管所有权，入队失败或Ghost丢弃时立即释放；消息载荷使用自包含字节数组/不可变消息体；队列批量取消息应在同一锁内交换出队批次或提供原子Drain API，避免无锁GetCount快照。角色销毁时应明确排空并释放所有排队消息及其载荷。

限制：静态源码和容器实现交叉阅读，未运行服务器、未进行堆分析或并发压力测试；泄漏路径由分配/释放控制流推导，尚无动态复现。审计文件阅读计数不变；超大文件专项仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：延迟消息派发路径遗漏释放独立字符串载荷

源码基线：`legend176/LegendOfMir2_VC`，固定commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

证据：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp`，`CCharObject::AddDelayProcess()`约1104-1135行：分配`_TPROCESSMSG`后，若`pszData`非空，会另行`new char[nLen]`并复制载荷；消息随后进入`m_DelayProcessQ`。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`，`CPlayerObject::Operate()`约2140-2270行：按延迟队列计数Pop消息，未到投递时间时重新Push；到期后执行switch分支，随后直接`delete lpProcessMsg`。与普通队列处理尾部约3150-3200行不同，延迟队列到期路径在删除结构前没有释放`lpProcessMsg->pszData`。
- 同一`Operate()`普通队列处理末尾明确先`delete [] lpProcessMsg->pszData`并置空，再delete消息结构；因此两条队列的载荷释放策略不一致。

结论：只要某条延迟消息通过`AddDelayProcess(..., pszData, ...)`传入非空载荷，并最终到期处理，该载荷就会在消息结构被删除时失去指针，形成条件性泄漏。当前本轮尚未完整枚举所有AddDelayProcess调用点，故不推断现有业务必然已触发；这是API允许的路径与消费端释放不匹配。延迟消息若一直未到期而角色销毁，队列析构也会删除消息结构但不会释放内部pszData，构成另一条相同所有权缺口。

Android建议：延迟与普通消息统一使用RAII消息对象，载荷作为消息对象成员；任何投递、取消、替换、丢弃和队列析构路径均由同一析构函数释放。原版复刻时先枚举所有AddDelayProcess调用点，确认哪些实际传入非空pszData。

限制：静态阅读和两条队列消费代码对照；未枚举全部调用点、未运行服务端或做堆分析，尚无动态泄漏复现。审计文件计数不变；超大文件专项仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮补充：核对延迟消息载荷缺口的实际调用点，并识别延迟裸指针风险

源码基线仍为 `legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮完整读取了三个超大服务端文件并在文件文本内逐项检索：
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行。找到AddDelayProcess定义及6处直接调用（含同文件不同技能/攻击路径）；实际调用的pszData实参均为NULL。
- `ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行。找到5处调用（包括注释掉的旧Delphi参考代码；活跃调用的pszData均为NULL）。
- `ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，2492行。找到3处调用，均传NULL载荷。

因此，上一条记录的延迟队列到期时不释放`pszData`是确定的所有权缺口，但当前扫描到的活跃AddDelayProcess调用点均传NULL；目前不能声称现有技能/怪物业务已经通过此参数触发该泄漏。接口仍接受非空载荷，且`UpdateDelayProcessCheckParam1()`也会把参数转交给AddDelayProcess，所以API级风险仍然成立。队列析构时释放消息结构但不释放内部载荷的条件性问题也仍成立。

新增值得专项核查的风险：延迟消息除载荷外还保存裸对象指针。例：
- `ObjectPlayer.cpp`约1801、1815、1968行：RM_DELAYMAGIC把目标对象地址写入`lParam3`；`Operate()`约2209-2240行到期后将其转换回`CCharObject*`并解引用。
- `ObjectEngine.cpp`约2155、2794行及`ObjectMonster.cpp`约1792、2434行：延迟RM_STRUCK消息把攻击者地址存入`lParam3`；目标对象队列到期后再把相关字段传入引用消息。
- `ObjectMonster.cpp`约1775-1792行：双斧怪攻击目标时，把`this`攻击者指针延迟保存约600ms以上；攻击者生命周期若短于延迟窗口，需检查怪物销毁/退场机制是否保证队列在对象释放前清空。

目前只确认存在裸指针跨延迟窗口保存与到期解引用的结构；尚未证明对象可在队列消息未清理时被释放，也未确认是否存在运行时悬空指针。下一步应沿对象死亡、地图移除、怪物销毁和队列清空流程追查，不能把潜在UAF直接报告成已复现缺陷。

本轮方法：完整文件读取后做文本内调用点枚举，再抽取关键调用上下文。未执行服务器动态测试、堆检测或UAF复现。审计JSON不变：426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：延迟裸指针生命周期核查（尚未证实UAF）

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮沿上一轮发现的延迟消息裸指针继续检查析构、Ghost和地图移除路径：

- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，3344行。完整读取 `CCharObject::~CCharObject()`（约79-95行）：显式遍历并删除 `m_xVisibleObjectList` 中的 `CVisibleObject`，没有显式排空普通/延迟消息队列，也没有在析构函数体内扫描或解除消息中的 `lParam3` 对象指针。队列成员随后如何析构仍取决于成员类型析构逻辑；消息中的整数化裸指针不会因此自动获得引用计数或生命周期保护。
- 同文件 `Disappear()`（约1566-1573行）只从当前地图移除移动对象并排入 `RM_DISAPPEAR` 引用消息；`MakeGhost()`（约1575-1580行）设置 `m_fIsGhost=TRUE`、记录Ghost时间，再调用 `Disappear()`。因此“从地图对象列表移除”与“C++对象立即析构”是两个不同事件，不能把地图移除直接等同于对象释放。
- 同文件 `SpaceMove()`（约1220-1255行）也会先从旧地图移除对象、清理可见对象，再切换地图并尝试加入新地图；这一路径本身不释放角色对象。
- `LegendOfMir2_Server/GameSvr/Handler_Map.cpp` SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`，`CMirMap::RemoveObject()`（约352-390行）仅从地图格对象列表移除匹配记录，没有删除传入的角色对象。
- `ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6` 与 `ObjectMonster.h` SHA `4a03a5aeb32d2c6b7c2ae4b60a0a235eaaa90c9c` 已读取；目前未在这两个头文件中发现玩家/怪物专属析构声明。尚不能据此确定实际析构入口，因为基类虚析构、对象池或外部管理器仍可能负责释放。

阶段性判断：
1. 已确认延迟消息把对象地址转存到 `lParam3`，到期后会把它还原为对象指针并传递/解引用；同时，地图移除和MakeGhost本身不释放对象。
2. 目前没有找到足够证据证明目标对象会在对应延迟消息仍留队时被释放。因此这是需要继续追踪的生命周期风险，不报告为已确认UAF。
3. 下一步需追查玩家下线、怪物回收/死亡、Ghost超时清理、对象管理器/对象池的真正delete入口，以及这些入口与队列析构/排空的先后顺序。

方法与限制：静态读取析构、Ghost、地图移除路径；未运行服务端、未做ASan/堆检测或延迟消息并发复现。阅读审计计数不变；超大文件专项仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：确认怪物Ghost超时释放入口，继续收窄延迟裸指针风险

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮新增读取：
- `LegendOfMir2_Server/GameSvr/ProcessMonster.cpp` SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`，214行。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，1150行。
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，123行。
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp` SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，2492行（补读怪物初始化、死亡转Ghost代码）。

关键证据：
1. `ProcessMonster.cpp`约166-199行：怪物生成器列表遍历中，非Ghost怪物按节拍执行SearchViewRange/Operate；Ghost怪物不再执行Operate。若Ghost持续超过3分钟，代码直接`delete pMonsterObject`，随后从`xMonsterObjList`移除节点。已找到明确的怪物对象释放入口。
2. `ObjectMonster.cpp`约80-95行：`CMonsterObject::KickException()`设置死亡标志/死亡时间并调用`MakeGhost()`；`CElfMonster::Run()`和`CElfWarriorMonster::Run()`约2265、2349行一带也存在死亡后等待约2秒再MakeGhost的路径。故怪物从活跃Operate阶段转入Ghost回收阶段有明确业务路径。
3. Ghost怪物在ProcessMonster中不会继续Operate其自身消息队列；达到3分钟后被delete。基类`CCharObject::~CCharObject()`只显式清理可见对象列表，队列后续由成员析构；此前已确认队列析构删除消息结构但不释放消息结构内独立`pszData`，也不会自动管理`lParam3`里整数化保存的对象地址。
4. `UserInfo.cpp`约900-970行的`CloseUserHuman()`保存玩家数据、清理可见对象列表、从地图移除玩家并设置`m_fIsAlive=FALSE`；本函数片段没有直接delete玩家对象。玩家对象真正释放入口尚未定位，不能把下线等同析构。
5. `ProcessUserHuman.cpp`主循环对PlayGame状态用户调用`CUserInfo::Operate()`；服务端终止时调用CloseUserHuman并移除UserInfo节点。该文件未出现玩家对象delete语句。

阶段性判断：
- 怪物释放入口已定位：Ghost超过3分钟后由ProcessMonster直接delete并移出生成器列表。
- 延迟裸指针风险因此有了明确的潜在生命周期终点，但尚不能证明其他对象的延迟消息会在该怪物释放后仍被处理；常规延迟攻击消息的到期时间约550-600ms，而Ghost回收窗口为3分钟，正常调度下通常早于释放，但队列停滞、目标状态变化等边界仍需验证。
- Ghost怪物自身消息队列停止Operate，直到对象释放；这使其队列内尚未到期消息是否被丢弃、是否有安全清理成为值得单独审查的点。尚未发现可证明UAF的完整时序。
- 玩家CloseUserHuman仅确认地图移除和Alive标志变更；玩家对象生命周期仍待查。

限制：本轮为静态源码阅读与控制流分析；未运行服务端、未做ASan/堆检测或延迟队列时序复现。审计阅读/理解统计不变；超大文件仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮新增：玩家对象采用静态槽位而非逐次new/delete；发现槽位回收标志疑似未复位

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增读取：
- `LegendOfMir2_Server/Def/StaticArray.h`：`CStaticArray<T>`模板完整读取。
- `LegendOfMir2_Server/GameSvr/Global.cpp` SHA `9243d4080a89eda83695944b173e6a761935ee94`，145行。
- `LegendOfMir2_Server/GameSvr/Global.h` SHA `30cc2a95b456c817df0755420814051208446d5c`，205行。
- `LegendOfMir2_Server/GameSvr/GameSvr.h` SHA `30cc2a95b456c817df0755420814051208446d5c`（声明CUserInfo静态数组）。
- `LegendOfMir2_Server/GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`，298行。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.h` SHA `efdb7948191daf0255caf9db3ac3a3730c90b3f6`。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，1150行。

证据链：
1. `Global.cpp`约47-48行：全局定义`CStaticArray<CUserInfo> g_xUserInfoArr(10000)`和`CStaticArray<CPlayerObject> g_xPlayerObjectArr(10000)`。玩家对象不是每次登录`new`、下线`delete`，而是预先分配的固定数组槽位。
2. `StaticArray.h`：构造函数一次性`new T[nSize]`；析构时`delete[]`；`GetFreeKey()`只通过每个元素的`IsEmpty()`判断槽位是否可用，并循环扫描数组。它不会检查`m_fIsAlive`。
3. `ObjectPlayer.cpp`约14-18行：`CPlayerObject::Constructor()`把`m_bEmpty=true`。同文件全量扫描中，`m_bEmpty`赋值只出现这处true。
4. `ProcessLogin.cpp`两条LoadPlayer路径（约85行和199行附近）取得`g_xPlayerObjectArr.GetFreeKey()`后，都把`m_bEmpty=false`，并绑定`m_pUserInfo`。
5. `UserInfo.cpp`的`CloseUserHuman()`约958行只把`m_fIsAlive=FALSE`；函数结束约1023行把`CUserInfo::m_bEmpty=true`。它没有把对应`CPlayerObject::m_bEmpty`重新置TRUE。
6. `CPlayerObject::IsEmpty()`（ObjectPlayer.cpp约32-35行）只返回`m_bEmpty`。因此按当前已扫描的所有赋值点，玩家槽位登录后变为false，下线后仍保持false，`GetFreeKey()`不会把该槽位重新分配。没有发现其它文件写入该成员；本轮也扫描了ObjectPlayer.cpp完整文本确认其内部无复位写点。

阶段性结论：
- 已纠正此前对玩家对象“下线后可能delete”的猜测：玩家对象位于全局固定数组中，正常登录/下线流程并非对象释放，而是槽位复用机制。
- 静态证据强烈表明玩家槽位回收标志缺少复位：每个曾成功加载的玩家对象槽位可能永久占用；达到数组容量后，`GetFreeKey()`可能返回-1，后续玩家无法分配对象槽位。数组容量为10000。此结论仍需检查所有仓库源文件中是否存在间接复位或其他对象重置路径，并做反复登录/下线压力测试。
- 对延迟裸指针UAF问题，固定数组使玩家对象地址在进程生命周期内稳定存在；下线只改变Alive标志并清理地图可见状态，不会立刻释放该对象内存。因此玩家对象指针不应简单按下线视为悬空，但槽位重用若未来发生，旧延迟消息可能面临“地址复用指向新角色”的ABA/错投风险，需要再追踪队列是否清空和对象初始化是否清队列。
- 怪物仍是独立动态对象，Ghost超时delete路径仍是当前裸指针生命周期审计重点。

静态分析限制：未运行服务端、未做10000次登录/下线压力测试，也未检查外部注入代码或未纳入该仓库的二进制行为。阅读审计计数不变；超大文件仍7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮复核：区分玩家对象槽位标志与用户连接槽位标志，修正回收结论的证据边界

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮重新逐段核验了 `StaticArray.h`、`Global.cpp`、`ProcessLogin.cpp`、`UserInfo.cpp`、`ObjectPlayer.cpp` 和 `ObjectPlayer.h`，重点排除同名成员混淆：

- `Global.cpp:47-48` 定义 `g_xPlayerObjectArr(10000)`；`StaticArray.h:34-47` 表明数组元素由一次性 `new T[nSize]` 构造，析构时 `delete[]`。
- `StaticArray.h:51-74` 的 `GetFreeKey()` 仅检查元素的 `IsEmpty()`，找不到时返回-1。
- `ObjectPlayer.h:10` 的 `CPlayerObject::m_bEmpty` 是玩家对象槽位标志；`ObjectPlayer.cpp:14-18,32-36` 中默认构造路径的 `Constructor()` 将其置为true，`IsEmpty()` 返回该字段。
- `ProcessLogin.cpp:77-93,187-203` 两条玩家加载路径均从玩家对象数组取空槽，并将该玩家对象的 `m_bEmpty=false`。
- `UserInfo.cpp:910-1024` 的 `CloseUserHuman()` 最后执行的是 `CUserInfo::m_bEmpty=true`（该函数属于CUserInfo），不是 `m_pxPlayerObject->m_bEmpty=true`。它此前将玩家对象的 `m_fIsAlive=false`，但未见复位玩家对象槽位标志。
- `ObjectPlayer.cpp` 完整文件内对 `m_bEmpty` 的写入只见初始化为true；`ProcessLogin.cpp` 中只见两处设置为false。头文件仅声明该字段，没有内联复位实现。当前检查的相关文件中未找到登录/下线时重新调用玩家对象 `Constructor()` 的路径。

复核结论：此前“玩家对象槽位回收标志未复位”的核心推断仍成立，但需要明确：`CloseUserHuman()` 中的 `m_bEmpty=true` 是用户连接对象的标志，不能误读为玩家对象槽位已复位。玩家对象的 `m_bEmpty` 在两条登录路径被置false，而本轮核验的下线路径只复位 `CUserInfo` 标志；在没有其它写入/重建路径的前提下，玩家对象槽位会持续被占用，最终可能导致10000个槽位耗尽。

证据边界：GitHub代码搜索对该成员未返回结果，因此本轮不能把“全仓库不存在其它写入点”作为已完全证明事实；已直接完整检查 `ObjectPlayer.cpp`、`ProcessLogin.cpp`、`UserInfo.cpp` 并核对字段声明与数组实现。下一步应以仓库完整树/全部服务端源文件做一次精确赋值点枚举，并检查是否有其它初始化或内存清零路径。尚未运行登录/下线压力测试。

阅读审计计数未变化：426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。本轮为既有源码的证据复核，不增加文件阅读计数。


## 2026-12-11 本轮新增：CStaticArray游标越界风险与玩家槽位泄漏的不同触发条件

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增完整复核文件：
- `LegendOfMir2_Server/Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`，81行，完整读取。
- `LegendOfMir2_Server/GameSvr/UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，补读构造函数与下线/复位上下文。
- `LegendOfMir2_Server/GameSvr/ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，补读用户主循环与服务终止关闭路径。
- `LegendOfMir2_Server/GameSvr/ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`，补读登出处理与登录槽位分配上下文。

### A. CStaticArray游标可能越界

`StaticArray.h:34-39` 将 `m_nCursor=0`；`GetFreeKey()`（约51-74行）两轮扫描：第一轮从 `m_nCursor` 到 `m_nSize-1`；第二轮却使用 `nFind < m_nCursor`，没有将上界限制为 `m_nSize`。每次找到空槽都会执行 `m_nCursor++`，即使找到的是第二轮中较小索引的空槽，也不会把游标限制或回绕到数组容量内。

条件推演：当游标已经达到数组大小N、数组中出现一个可复用空槽时，第二轮找到它并把游标增加到N+1。若此后数组所有合法槽位均被占用，下一次调用第一轮因起点大于等于N而不访问元素；第二轮会依次访问索引0至N，其中索引N是越界访问。此路径是由循环边界直接推导的静态风险；尚未运行ASan或构造满槽复用测试。

该模板在 `Global.cpp:47-48` 至少用于 `g_xUserInfoArr(10000)` 和 `g_xPlayerObjectArr(10000)`。用户连接槽位的 `CUserInfo::CloseUserHuman()` 会将其自身 `m_bEmpty=true`（UserInfo.cpp约1023行），因此连接数组具备释放后复用空槽的路径；当游标达到容量后继续复用，再遇到全满分配请求，可能触发越界读取。玩家对象数组则另有上一轮发现的 `CPlayerObject::m_bEmpty` 未复位问题；若该缺陷成立，玩家数组在正常下线路径不会出现空槽复用，因此不能把CStaticArray游标越界的触发条件直接套用到玩家数组。

建议修正方向：第二轮上界必须限定为 `min(m_nCursor, m_nSize)`，更稳妥的是游标每次成功分配后执行有界回绕，或以 `m_nCursor = (nFind + 1) % m_nSize` 更新；同时为N=1、小容量、反复分配/释放/重新填满添加边界测试。

### B. 玩家槽位标志与连接槽位标志继续区分

`UserInfo.cpp:6-11` 显示CUserInfo构造时自己的 `m_bEmpty=true`、`m_pxPlayerObject=NULL`；`ProcessUserHuman.cpp`终止路径逐个调用 `CloseUserHuman()`；`ProcessLogin.cpp`登出路径也调用 `CloseUserHuman()`。CloseUserHuman复位的是CUserInfo的空闲标志，而不是玩家对象槽位标志。登录时LoadPlayer会重新写入 `m_pxPlayerObject` 指针并将所分配玩家对象的 `m_bEmpty=false`。

因此当前可明确区分两条问题：
1. CUserInfo连接槽位有正常复位/复用路径，但CStaticArray游标在长期分配复用后存在越界边界风险。
2. CPlayerObject玩家槽位当前看到的下线流程没有复位其空闲标志，可能逐步耗尽玩家对象数组；不能假设玩家对象槽位可正常复用来触发上述游标问题。

限制：静态源码推演；未运行服务端、ASan、满容量压力测试或登录/下线循环。审计计数不变：426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。本轮对既有文件补充理解，不增加文件阅读数量。



## 2026-12-11 本轮新增：AddProcess在Ghost对象上调用时存在确定的消息结构泄漏

源码基线：`legend176/LegendOfMir2_VC`，commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

本轮补读/复核：
- `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`，重点复核构造/析构、`UpdateDelayProcessCheckParam1`、`UpdateProcess`、`AddProcess`、`AddDelayProcess`。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`，核对队列接口声明。
- `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，复核`Operate()`延迟消息处理路径。
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`，补核Ghost状态设置入口。

### A. AddProcess的Ghost分支泄漏

`ObjectEngine.cpp:1067-1101`：
1. 函数入口先执行`new _TPROCESSMSG`；
2. 随后才判断`if (!m_fIsGhost)`；
3. 只有非Ghost分支会填充消息并Push进`m_ProcessQ`；
4. Ghost分支没有delete刚分配的`lpProcessMsg`，也没有将它交给队列所有权管理。

因此，只要对已处于Ghost状态的对象调用一次`AddProcess()`，就会泄漏一个`_TPROCESSMSG`。这是由分配和分支控制流直接确定的静态缺陷；泄漏频率取决于实际运行时是否存在Ghost对象上的调用，本轮没有运行服务器统计调用次数。

### B. AddDelayProcess与析构清理边界

`ObjectEngine.cpp:1104-1138`显示`AddDelayProcess()`没有像`AddProcess()`一样检查`m_fIsGhost`，仍会创建并推入延迟队列。其`pszData`非空时会复制出一块独立字符缓冲区。

`CCharObject::~CCharObject()`（同文件约前90-110行）显式遍历并删除可见对象列表，但析构函数本体没有显式Drain`m_ProcessQ`或`m_DelayProcessQ`。队列节点和消息载荷是否由成员队列析构完整释放，必须结合`CWHQueue`与`CList`的析构实现继续判定；不能仅凭当前析构函数就断言所有队列消息均泄漏。

`CPlayerObject::Operate()`（`ObjectPlayer.cpp:2130`起）处理到期消息时会`delete lpProcessMsg`，但本轮所读片段没有在该消费路径中释放`lpProcessMsg->pszData`。此前调用点扫描显示当前活跃`AddDelayProcess`调用均传`NULL`，所以目前不能把潜在非空载荷泄漏描述成已发生的常见运行时泄漏；应继续核对消息结构定义、所有队列消费路径和队列析构。

### C. 对复刻的工程启示

Android/Kotlin复刻不应照搬“裸指针消息+隐式队列所有权”。建议消息对象由队列明确拥有，消息载荷使用不可变值或受控缓冲区；Ghost状态下拒绝入队时不得先分配，或必须在拒绝分支立即释放。对象销毁前应明确Drain两条队列并释放载荷。对象引用宜改用稳定ID/代际句柄，避免延迟消息保存可失效的裸地址。

本轮只增加了既有大文件的控制流理解，没有新增源码文件的首次阅读计数。审计计数维持：426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。结论为静态分析，未运行服务器、ASan或泄漏检测器。



## 2026-12-11 本轮续查：消息队列析构释放节点，但不递归释放裸载荷；入队失败返回值未处理

源码基线仍为 `legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

新增核对文件：
- `LegendOfMir2_Server/Def/Queue.h` SHA `bfaeba74c3e6903312b8b3730527319302050da3`：`CWHQueue::~CWHQueue()`调用`ClearAll()`；PushQ返回bool。
- `LegendOfMir2_Server/Def/_OrzEx/queue.h` SHA `9d34c0a7bb518389294f7b7ab9ba77e10318002a`：`CQueue::Enqueue()`将指针交给`CList::Insert()`；Dequeue通过RemoveNode取回数据。
- `LegendOfMir2_Server/Def/_OrzEx/list.h` SHA `bb4eafda14cf29f05624fc48be8ce86725e818c4`：`CList::ClearAll(bClearData=true)`对每个节点调用`m_pHead->Clear(false)`，最终`delete m_pData`；`CListNode::Clear(false)`只delete单个T对象。普通`CList`析构函数本身为空，但`CWHQueue`析构显式调用ClearAll。
- `LegendOfMir2_Server/GameSvr/ObjectEngine.h` SHA `93a6a31cc18694a03dd99c8defea681f3b96d09d`：第54-67行定义`_TPROCESSMSG`，其中`pszData`是裸`char*`，结构没有自定义析构函数。
- `ObjectEngine.cpp` SHA `528852b610026b1a718c7427f510c9d2015885a8`：第1067-1138行分配消息并调用PushQ，但没有检查PushQ返回值。

### A. 对上一轮“队列析构边界”的修正

现在可以确认：`CWHQueue`析构会调用`ClearAll()`，因此仍留在队列中的`_TPROCESSMSG`结构体本身会被delete；不能再说队列节点/消息结构体在析构时无人释放。

但`_TPROCESSMSG::pszData`是独立`new char[]`分配的裸指针，`delete _TPROCESSMSG`不会自动执行`delete[] pszData`。若队列析构时仍有带非空`pszData`的消息，消息结构体会释放而载荷缓冲区不会由默认析构释放。这是条件性载荷泄漏；当前扫描到的活跃AddDelayProcess调用均传NULL，普通AddProcess仍需继续核查实际非空载荷调用与退出时队列状态。

### B. 入队失败路径是更直接的所有权缺口

`CWHQueue::PushQ()`将`CQueue::Enqueue()`的bool结果返回给调用者；`CQueue::Enqueue()`又将结果传自`CList::Insert()`。Insert在新节点分配失败时返回false。与此同时，`AddProcess()`和`AddDelayProcess()`都在创建消息、可选复制`pszData`后调用`m_ProcessQ.PushQ()`或`m_DelayProcessQ.PushQ()`，但没有检查返回值，也没有失败回收分支。

因此当队列节点分配失败、PushQ返回false时，刚创建的消息对象及其非空`pszData`载荷都失去所有权并泄漏。这是由返回值链和调用点控制流可直接证明的条件性泄漏。由于底层使用`new`并在失败时检查NULL，这还涉及该项目编译配置/异常策略；是否能在目标运行环境中以普通返回false表现，需结合编译器设置或故障注入验证。

### C. 对象生命周期结论

`CCharObject`析构时，两个`CWHQueue`成员的析构会清除仍排队的消息结构体；但载荷裸指针不被结构体析构自动释放。已出队消息的载荷释放仍需检查每个消费分支。Ghost对象上`AddProcess`先分配再拒绝入队的泄漏结论不变。

Android实现应把消息和载荷封装为一个明确拥有资源的消息对象；队列Push失败必须回收消息；队列清空和消费均应走同一释放逻辑。避免手工裸指针和跨线程不明确所有权。

本轮仅对既有文件增加理解，不增加首次阅读文件数量。审计计数仍为426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7阅读、4/7深入理解。以上均为静态分析，未运行分配失败注入、ASan或服务器压力测试。



## 2026-12-11 本轮更正与细化：普通队列消费会释放pszData；延迟队列消费未释放

本轮继续追读`ObjectPlayer.cpp`完整`Operate()`尾部，修正上一轮未读到函数末尾而产生的过早判断。

### A. 更正普通消息队列结论

`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`：
- 普通队列`m_ProcessQ`消费循环末尾（约3190行附近）明确执行：
  `if (lpProcessMsg->pszData) delete [] lpProcessMsg->pszData; lpProcessMsg->pszData=NULL; delete lpProcessMsg;`
- 因此普通消息队列正常消费路径会释放载荷。此前根据中段分支只看到`delete lpProcessMsg`而判断普通消息载荷泄漏，是不完整阅读导致的误判，现正式撤销。
- 队列析构时尚未消费的普通消息，其`pszData`仍不由`_TPROCESSMSG`默认析构释放；这是“对象销毁时队列残留消息”的条件性边界，与正常消费路径不同。

### B. 延迟队列仍存在条件性载荷泄漏

同一`Operate()`中，延迟队列消费循环（约2140-2258行）在处理每条消息后只执行`delete lpProcessMsg`，没有先释放`lpProcessMsg->pszData`。因此若延迟消息携带非空`pszData`并被正常消费，载荷会泄漏。

此前对活跃`AddDelayProcess`调用点扫描显示当前活跃调用均传`NULL`。所以缺陷路径在接口层真实存在，但尚无证据证明当前实际运行会触发非空延迟载荷；应将其标记为“条件性/潜在”，不能描述成已证实的常见运行时泄漏。

### C. 其余所有权问题保留

- Ghost对象调用`AddProcess()`：分配消息后因Ghost条件不入队，也不释放消息结构体。
- `AddProcess()`/`AddDelayProcess()`入队失败：调用点忽略`PushQ()`返回值；若底层节点分配失败返回false，消息对象及非空载荷无回收路径。需考虑目标编译器`new`失败策略和故障注入。
- 队列析构：`CWHQueue::~CWHQueue()`调用`ClearAll()`，会删除队列残留消息结构体，但裸`pszData`不会随默认结构体析构释放。

本轮结论基于静态源码追踪；未执行服务器、内存检测器或分配失败注入。没有新增首次阅读文件数；计数仍426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7阅读、4/7深入理解。



## 2026-12-11 本轮续查：延迟载荷触发条件、玩家槽位标志与普通消息载荷调用点

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 延迟消息载荷缺陷的实际触发面进一步收窄

完整读取`ObjectPlayer.cpp`（3211行，SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）后，逐条枚举该文件中`AddDelayProcess`调用：
- 1763行：`RM_MAGHEALING`，传入`NULL`；
- 1801、1815、1968行：`RM_DELAYMAGIC`，传入`NULL`；
- 2012行：`RM_MAKESLAVE`，传入`NULL`。
在本文件完整内容中未发现其他调用点。此前全仓库调用扫描的结果也显示其他已扫描文件的活跃调用传NULL。故当前已知活跃调用都不触发非空载荷泄漏；但接口仍接受`pszData`，延迟队列消费路径（Operate约2140-2258行）只delete消息结构体，未delete[]载荷。应归类为接口层条件性缺陷，不宣称当前运行已发生。

### B. 普通消息非空载荷是实际使用路径，且正常消费会释放

`UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，约735、744、751行等将网络包体指针传给`CPlayerObject::AddProcess(..., pszData)`；`ObjectPlayer.cpp`约595行还将聊天文本传入普通消息队列。普通队列消费末尾约3198-3203行统一执行`delete[] pszData`再delete消息结构体。因此普通消息正常消费的载荷释放路径完整，先前误判继续撤销。

### C. 玩家对象槽位m_bEmpty的复位疑点

- `ObjectPlayer.cpp`（3211行）中`CPlayerObject::Constructor()`约14-18行将玩家对象自己的`m_bEmpty=true`，`IsEmpty()`约34-36行返回它。
- `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf` 两条加载路径约92行、201行将玩家对象`m_bEmpty=false`。
- `UserInfo.cpp`的`CloseUserHuman()`约1023行设置的是`CUserInfo::m_bEmpty=true`，不是`CPlayerObject::m_bEmpty`；函数对玩家对象设置`m_fIsAlive=FALSE`，没有看到同步恢复玩家对象空闲标志。
- 在本轮完整读取的`ObjectPlayer.cpp`、`ObjectPlayer.h`、`UserInfo.cpp`和`ProcessLogin.cpp`中，玩家对象`m_bEmpty`写点表现为构造初始化true和登录时false；未见下线复位true。

结论：玩家对象槽位复用存在强静态疑点：下线释放的是UserInfo槽位，而PlayerObject槽位标志没有在已检查下线路径恢复。若仓库其他文件没有隐藏复位路径，玩家对象数组的槽位会逐渐耗尽。当前GitHub代码搜索接口未返回匹配结果，因此不能把本轮有限文件范围说成全仓库写点穷举；下一步仍需全仓库确认所有写点并查明对象数组是否有专门重置入口。未做反复登录/下线压力测试。

### D. 阅读统计与动态验证边界

本轮是既有C/C++文件的完整内容复核，不增加首次阅读数。审计计数仍为426/495阅读、423/495理解；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。静态源码分析，无服务器运行、ASan、故障注入或登录压力测试。



## 2026-12-11 本轮继续：Operate延迟队列调度与裸对象指针的边界

复核源码：`ObjectPlayer.cpp` 2070-2280行；`ObjectEngine.cpp` 1040-1150行；`ObjectEngine.h` 约54-68行；`StaticArray.h` 1-100行。源码固定commit仍为`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 延迟队列调度顺序确认

`CPlayerObject::Operate()`先读取`m_DelayProcessQ.GetCount()`作为本轮`nCount`快照，再最多Pop该数量的消息：
- 若当前Tick尚未到`dwDeliveryTime`，消息会重新Push回延迟队列并继续下一条；
- 到期消息才进入switch分派；
- 分派后直接`delete lpProcessMsg`，没有`delete[] lpProcessMsg->pszData`。
这再次确认延迟消息非空载荷的条件性泄漏；并且延迟消息不会因尚未到期而一直阻塞本轮队列扫描，代码会把它放回队尾。
注意：此循环使用入口时的数量快照，本轮新入队消息通常留到下一次Operate处理；这是批处理边界，不应误判为漏处理。

### B. 延迟消息携带对象地址的方式

- `RM_STRUCK`延迟分支使用`lpProcessMsg->pCharObject`调用对象的`AddRefMsg()`。
- `RM_DELAYMAGIC`分支把`lParam3`转回`CCharObject*`并调用`GetMagStruckDamage()`、读取目标位置，必要时再发出`RM_MAGSTRUCK`。
- `ObjectEngine.h`中的`_TPROCESSMSG`只存裸`CCharObject*`与整数参数，没有引用计数句柄/弱引用/代际编号，也没有消息结构析构器来管理这些对象。
因此延迟消息存在目标对象生命周期耦合：如果目标在消息到期前被销毁，消费时就可能解引用失效地址。但本轮只确认了裸指针路径，没有证明特定调用序列一定能让目标先于消息释放；仍属需动态验证的UAF风险，不能报告为已复现。

### C. 静态数组游标与玩家槽位问题的上下文

再次复核`StaticArray.h`：`GetFreeKey()`两轮扫描中，每次命中空槽都只执行`m_nCursor++`，没有模`m_nSize`回绕；第二轮条件直接是`nFind < m_nCursor`。当游标超过数组容量时，第二轮理论上可能越界。该结论是模板实现本身的边界风险；实际是否触发取决于游标状态与空槽分布。玩家对象`m_bEmpty`未在已检查下线函数复位的问题仍是独立疑点，不能把两条静态风险合并成一个已发生故障。

### D. 进度计数

本轮仍是既有文件的深度复核，不增加首次阅读数量：审计495项中阅读426、理解423；C/C++ 347/347阅读、344/347理解；7个超大文件均已完整阅读，4/7深入理解。未执行动态服务器、ASan或压力测试。



## 2026-12-11 本轮继续：CM_DROPITEM空载荷分支的未初始化缓冲区读取

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 静态问题定位

`LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）约2468-2508行的`CM_DROPITEM`分支：
- 局部数组`char szDecodeData[16]`未初始化；
- `pszData`非空分支才调用`fnDecode6BitBufA`写入解码结果；
- `pszData`为空分支只构造`SM_DROPITEM_FAIL`；
- 两条分支汇合后无条件对`szDecodeData`前12字节执行`fnEncode6BitBufA`并发送。
因此若该消息以空`pszData`进入`Operate()`，失败响应仍会读取未初始化栈缓冲区内容，可能把非确定数据编码回客户端。静态上属于未初始化内存读取/潜在信息暴露风险，不是越界写结论。

### B. 触发入口核对与限制

`UserInfo.cpp`（SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`）约755-758行的标准网络分派，对`CM_DROPITEM`与`CM_EAT`均把`pszPacket + sizeof(_TDEFAULTMESSAGE)`传给`AddProcess()`，即传入包体起始地址，而不是显式NULL。故通过这条标准入口通常会进入非空分支；但本轮尚未核验网络包长度校验、包体最短长度和其他直接调用者，不能声称外部用户已能稳定触发。
修复方向：空载荷失败分支也应将`szDecodeData`清零或直接发送不带该编码负载的失败响应；同时在网络层校验包体长度，避免`memlen`和解码器越过实际包边界。

### C. 普通消息队列尾部与其他载荷分支

完整读取`ObjectPlayer.cpp` 2280-3211行，确认普通消息消费统一在switch之后检查`pszData`并`delete[]`，然后删除消息结构体；此前“普通消息消费时载荷泄漏”的说法不成立，继续维持撤销状态。
同段发现`RM_ITEMSHOW`、`RM_ITEMUPDATE`、`RM_USERNAME`分支对`pszData`直接传给编码函数而没有NULL判断；已找到的`RM_ITEMSHOW`生产者传入地图物品名称，但本轮尚未定位后两种消息的完整生产者集合，故只记为参数契约核查项，不上升为确认缺陷。

### D. 统计和验证边界

本轮是对已读超大文件`ObjectPlayer.cpp`的专项深读，不增加首次阅读计数。仍为审计495项阅读426、理解423；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。以上为静态分析，未运行服务器、未使用内存检测器，也未构造空载荷消息动态复现。



## 2026-12-11 本轮继续：延迟消息GetTickCount回绕比较缺陷

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 新确认的计时边界风险

`ObjectEngine.cpp`约1122-1148行的`AddDelayProcess()`把`GetTickCount() + nDelay`直接写入DWORD字段`dwDeliveryTime`。`ObjectPlayer.cpp`约2168行消费时用`GetTickCount() < dwDeliveryTime`判断是否未到期。

Windows `GetTickCount()`是32位毫秒计数，会周期回绕。当前这种绝对值大小比较没有采用差值式回绕安全判断。若安排延迟任务时计数器接近回绕点，`dwDeliveryTime`可能加法溢出变成较小数值，随后同一轮就被判断为已到期，提前执行；其他跨回绕边界组合也可能造成到期判断失真。推荐使用回绕安全比较，例如将`(LONG)(GetTickCount() - dwDeliveryTime) >= 0`作为到期判定，并明确最大允许延迟小于2^31毫秒。尚未构造系统tick回绕模拟测试。

### B. 调度队列的批次语义复核

`CPlayerObject::Operate()`先读取延迟队列数量快照，再处理该批消息；未到期的消息重新入队并继续。处理完延迟队列后才读取普通队列数量快照。由此可知同一轮新加入的延迟消息通常不会在当前批次重复消费；普通队列与延迟队列分属两个阶段。该设计本身不等同于丢消息。

### C. CM_DROPITEM空载荷风险的触发限制补充

此前记录的`CM_DROPITEM`分支确有空`pszData`时使用未初始化`szDecodeData`编码发送的静态缺陷条件。但标准`UserInfo.cpp`网络分派为该消息传入包体起始指针，而不是NULL；本轮没有找到空指针的其他生产者。因此目前应归类为内部接口契约缺陷/条件性未初始化读取，不能表述为已证明可由远程客户端直接触发。仍需核验网络包长度、零长度包处理和全部调用点。

### D. 本轮阅读范围与统计

本轮重新分段读取`ObjectPlayer.cpp` 1990-3211行和`ObjectEngine.cpp` 985-1150行，属于超大文件专项深读，不增加首次阅读计数。审计495项阅读426、理解423；C/C++ 347/347阅读、344/347理解；7个超大文件完整阅读，深入理解4/7。无动态运行、无tick回绕测试、无ASan验证。



## 2026-12-11 本轮继续：延迟消息取消路径与WHDX右裁剪分支复核

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 延迟消息载荷释放结论进一步收窄

重新分段读取 `ObjectEngine.cpp` 约1000-1165行与 `ObjectPlayer.cpp` 约2135-2285行，区分了两条不同生命周期路径：

- `UpdateDelayProcess()` 在移除匹配的旧延迟消息时，会先检查 `pszData`，执行 `delete[]`，再删除消息结构体。
- `CPlayerObject::Operate()` 正常处理到期延迟消息时，switch之后只执行 `delete lpProcessMsg`，没有释放 `pszData`。
- 未到期消息会重新Push回延迟队列；这条重新入队路径不释放载荷是正确的，因为消息仍然存活。
- 因而准确结论是：**延迟消息被UpdateDelayProcess取消/替换时有载荷清理；正常到期消费时若携带非空pszData，则存在条件性泄漏。** 不能笼统说所有延迟消息删除路径都泄漏。
- 当前已定位的活跃AddDelayProcess调用点仍以NULL载荷为主；需继续完整核验调用点和非空载荷使用。

### B. WHDX亮化压缩绘制右边界通道错位再次确认

继续读取 `WHDXGraphic.cpp` 中 `DrawWithABlendCompDataWithLightedColor()` 约3590-3990行：

- C1普通像素run与右裁剪边界相交时，写回表达式将蓝分量移到RShift、红分量移到BShift；左边界相交和完整run路径使用正常对应shift。
- C2/C3染色run的右边界相交分支也出现相同的红蓝shift互换；左边界相交与完整run分支则使用正常shift。
- 因此缺陷范围应明确为该函数中右边界相交的C1/C2/C3分支，而不是所有亮化绘制像素。
- 仍需用RGB565及实际颜色掩码构造最小图像做动态验证，确认视觉结果与设备像素格式下的具体表现。
- 本轮同时读取后续 `DrawWithImageForCompClipRgnColor()` 入口，确认它是另一条压缩绘制路径，识别C1/C2/C3标记；其通道写回需独立继续审查，不能把前一函数结论直接套用。

### C. 阅读范围与进度边界

本轮对三个超大文件继续做分段复核，没有增加首次阅读计数。审计仍为495项阅读426、理解423；C/C++文件347/347阅读、344/347理解；7个超大文件完整阅读，深入理解4/7。无动态运行、无RGB565图像测试、无内存检测器验证。


## 2026-12-11 本轮继续：第二条压缩绘制函数发现同类右裁剪通道错位

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 新增确认
继续读取 `WHDXGraphic.cpp` 的 `DrawWithImageForCompClipRgnColor()`：
- 左边界相交分支写回时，蓝、绿、红分别使用BShift、GShift、RShift。
- 右边界相交分支却将蓝分量写入RShift、红分量写入BShift，绿分量仍用GShift。
- 完整run分支恢复正常shift。
- 因而至少两条压缩裁剪绘制路径都存在只在右边界相交时红蓝通道互换的问题。仍需确认实际调用点、像素格式并做图像动态验证。

### B. 队列入队失败所有权风险
读取 `LegendOfMir2_Server/Def/Queue.h`：
- `CWHQueue::PushQ()` 返回 `Enqueue()` 的bool结果；析构时调用`ClearAll()`。
- `ObjectEngine.cpp`的`AddProcess()`与`AddDelayProcess()`忽略`PushQ()`返回值。
- 若底层入队失败，刚创建的消息结构体及可能分配的`pszData`没有回收；队列析构只能清理成功入队后仍留在队列中的消息，无法回收调用方已丢失引用的消息。
- 尚未故障注入验证底层Insert失败。

### C. 进度边界
本轮继续超大文件专项深读，不增加首次阅读计数。审计495项阅读426、理解423；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。无图形动态测试、队列故障注入或内存检测器验证。


## 2026-12-11 本轮继续：WHDX右裁剪错误已追到角色特效实际调用路径

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 两个同名重载必须分开审查

`WHDXGraphic.h`第206-207行声明了两个`DrawWithImageForCompClipRgnColor()`重载：
- 重载一：参数尾部为`BOOL bFocused, BOOL bBlend`。
- 重载二：参数尾部为`WORD wChooseColor1, WORD wChooseColor2`。

此前定位的右边界红蓝shift互换属于第一个BOOL重载（`WHDXGraphic.cpp`约3999-4325行）。不能将此结论直接套用到第二个颜色选择重载（约4326行起）。

### B. 第一个重载存在明确的角色特效调用路径

读取`Actor.cpp`（6163行）约177-212行：
- `CActor::DrawWithEffected(..., bFocused, ..., wState)`按角色状态进入颜色处理分支。
- `_STATE_RED/GREEN/BLUE/YELLOW/FUCHSIA/GRAY`均调用`g_xMainWnd.DrawWithImageForCompClipRgnColor(..., wState, bFocused, TRUE/FALSE)`。
- `m_wABlendDelay`决定传入`bBlend`为TRUE还是FALSE；`bFocused`也被传入绘制函数。
- 因参数类型与声明顺序匹配，这些调用明确落到BOOL重载，而不是颜色选择重载。

因此，第一重载的右边界通道映射错误不只是一个无人调用的函数内部疑点：它处于角色状态着色/焦点绘制的实际调用链中。仍需实际游戏画面与RGB565测试确定具体可见范围；本轮没有运行客户端。

### C. 第二个重载的结论保持隔离

本轮读取第二重载开头及C1/C2/C3部分。它采用另一套颜色重映射算法，不能仅凭同名函数推定也有相同右边界shift互换。当前不把第一个重载的缺陷归因到第二个重载；需要单独完成第二重载所有右边界写回表达式及调用点核对。

### D. 统计与验证边界

本轮继续对已完整阅读的超大文件做深入调用链分析，不增加首次阅读计数。审计495项阅读426、理解423；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。无客户端运行、无RGB565动态测试、无图像对照截图。


## 2026-12-11 本轮继续：第二个颜色选择重载发现 C1 越界循环与 C2/C3 陈旧变量

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 第二个重载的 C1 右边界循环次数异常

读取 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 第4326-4511行：
- 第二个 `DrawWithImageForCompClipRgnColor(..., WORD wColor, WORD wChooseColor1, WORD wChooseColor2)` 重载的 C1 右边界相交分支位于约4464-4487行。
- 循环条件为 `i < sizeof(WORD) * (rc.right - nLastWidth)`，但每轮只读取一个 `pwSrc[x+i]`、写入一个目标WORD，i每轮加1。
- 在常见 `sizeof(WORD)==2` 的平台上，循环次数是裁剪交集像素数的两倍，可能越过当前C1 run并额外写入目标缓冲区。该分支后续却只按 `x += nCntCopyWord` 推进压缩源游标。
- 对照左边界分支约4440行，其循环上限显式除以2；完整run分支约4491行则直接按 `nCntCopyWord` 循环。该不一致构成强静态缺陷线索。
- 尚未构造最小压缩流进行动态复现，也未确定越界写在具体表面布局下的可见影响。

### B. C2/C3染色分支亮度计算读取错误变量

- C2/C3分支约4517行起计算 `bRedSrc`、`bGreenSrc`、`bBlueSrc`，并据此计算 `bRedWantedColor` 等目标通道。
- 但约4574行亮度表达式使用 `bsRedColor`：`temp = (bsRedColor + (bGreenWantedColor>>1) + bBlueWantedColor)/3`。
- `bsRedColor` 是函数级局部变量；C2/C3分支此前没有为它赋值。它可能残留自此前C1像素，也可能在首次进入C2/C3时尚未初始化。因此亮度结果可能不确定或依赖前序run。
- 这是变量定义与控制流可直接支持的静态问题；正确替代变量需要结合算法意图进一步核验，暂不臆测修复方案。

### C. 重载边界与调用点限制

- 第二个重载的C1右边界RGB写回顺序为B/G/R对应shift，与其左边界及完整run写回顺序一致；不支持把第一个BOOL重载的红蓝通道错位结论套到此处。
- 已确认 `Actor.cpp` 的 `CActor::DrawWithEffected()` 状态色路径调用的是第一个BOOL重载；该调用证据不能证明第二个颜色选择重载的实际调用点。
- 本轮GitHub代码搜索未返回该函数的全仓调用结果，因此第二个重载的真实调用者仍待通过完整调用点扫描确认。
- 本轮仅增加已读超大文件的深入分析，不增加首次阅读计数；无动态图像、越界检测或运行时验证。


## 2026-12-11 本轮继续：复核延迟队列重入队失败的消息所有权边界

源码基线仍为 `legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。

### A. 队列API的失败语义已从底层实现确认

- `LegendOfMir2_Server/Def/Queue.h`：`CWHQueue::PushQ()`在加锁后调用`Enqueue()`，将bool结果原样返回；析构函数调用`ClearAll()`。
- `LegendOfMir2_Server/Def/_OrzEx/queue.h`：`CQueue::Enqueue()`直接返回`CList<T>::Insert(pData)`。
- `LegendOfMir2_Server/Def/_OrzEx/list.h`：`Insert()`在节点分配失败分支返回false；节点的`Clear(false)`执行`delete m_pData`。
- `ObjectEngine.h`的`_TPROCESSMSG`只保存裸`char* pszData`，没有自定义析构函数。

因此，队列节点分配失败时，调用者仍需自行处理消息对象所有权；队列析构删除消息结构体时，也不会自动释放其独立的`pszData`数组。

### B. 三类PushQ失败结果均未被调用方处理

- `CCharObject::AddProcess()`与`AddDelayProcess()`创建消息及可选载荷后调用`PushQ()`，未检查返回值。
- `CPlayerObject::Operate()`处理未到期延迟消息时，将消息重新放回延迟队列，但不检查`PushQ()`返回值。
- `CCharObject::UpdateDelayProcessCheckParam1()`保留不匹配的延迟消息时，也重新入队且忽略返回值；`UpdateProcess()`普通队列的保留消息有相同模式。

若底层Insert以false返回，以上重入队路径会丢失调用方持有的消息指针；若消息带非空`pszData`，结构体和载荷都可能失去释放机会。该结论以Insert节点分配失败并返回false为条件；未进行内存压力或故障注入测试，不断言该分支在当前编译配置下可稳定触发。

### C. 延迟消息到期消费与取消路径的区别再次核实

- `CPlayerObject::Operate()`到期分派后直接`delete lpProcessMsg`，没有配套`delete[] pszData`；这是正常消费路径的条件性载荷泄漏。
- `UpdateDelayProcessCheckParam1()`删除匹配旧消息时，会先释放非空`pszData`再删除结构体；该取消路径是正确清理，不应和正常消费路径混为一谈。
- 延迟时间仍使用`GetTickCount()+nDelay`并以普通大小比较判定到期；32位计数回绕问题仍需独立模拟验证。

### D. 研究边界与统计

本轮是对已读大文件的跨文件所有权核验，没有新增首次阅读文件数，也没有执行服务端运行、故障注入或内存检测。审计统计仍为495项阅读426、理解423；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。


## 2026-12-11 本轮继续：细化第二个颜色选择重载的越界范围与陈旧通道依赖

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`；重新读取 `WHDXGraphic.cpp` 第二个 `DrawWithImageForCompClipRgnColor(..., WORD wColor, WORD wChooseColor1, WORD wChooseColor2)` 完整主体（约4326行起至函数结束）。

### A. C1右裁剪写越界范围可进一步量化

- 右边界分支循环为 `i < sizeof(WORD) * (rc.right - nLastWidth)`，每轮读取一个 `pwSrc[x+i]` 并写一个 `pwdDst[..., nLastWidth+nX+i]`。
- 循环变量是像素索引（WORD元素索引），不是字节偏移；在 `sizeof(WORD)==2` 时，目标写入数量是可见交集宽度的两倍，额外写入量等于交集宽度。
- 分支结束后源游标仍只按 `x += nCntCopyWord` 前进，故超出交集的额外读取也可能越过当前run的数据边界，随后解码位置却按原run长度推进。影响不止是裁剪区域外的写入，也包括对后续压缩源数据的越界读取风险。
- 该路径的实际边界还受 `rc.right`、`nLastWidth` 与目标surface宽度约束；当前结论是循环索引上限与像素数单位不匹配，尚未用ASan/最小压缩流动态复现。

### B. C2/C3的bsRedColor不是“始终未初始化”，而是依赖此前C1执行

- `bsRedColor` 在函数入口仅声明，函数级初始化没有赋值。
- C1分支在读取每个源像素时会赋值；C2/C3分支自身只更新 `bRedSrc` 等变量，却在亮度计算中读取 `bsRedColor`。
- 因此同一绘制调用、同一扫描行内，若C2/C3之前执行过C1，结果会依赖此前C1最后处理的像素红通道；若C2/C3是首次触及该变量的压缩run，则读取未初始化值。它不是单纯的“变量名写错”判断，而是一个由run顺序决定的跨分支状态依赖。
- C2与C3两个右/左裁剪分支以及完整run分支均可见该读取模式；修复应先确认算法期望使用当前源像素红通道还是目标色红通道，本记录不擅自指定替代变量。

### C. 调用点与验证边界

- 头文件声明确认两个重载参数签名不同；此前已核实的Actor角色状态调用传入BOOL参数，属于第一个重载，不能证明本颜色选择重载有调用者。
- 本轮再次尝试按函数名进行仓库代码搜索，未返回可用调用结果；真实调用点仍未确认。
- 本轮为静态源码复核，没有新增首次阅读文件数，没有构造压缩流、运行图形客户端或执行越界检测。

### D. 统计口径

审计仍为495项：阅读426、理解423、未读69；C/C++文件347/347已阅读、344/347已理解。7个超大文件均完整阅读，深入理解4/7。未读69项经路径检查均为IDE/构建中间产物、图标/光标/位图资源或工具二进制等非C/C++源码项；本统计不将其伪装成源码阅读完成，也不把资源解析验收算作源码理解。


## 2026-12-11 本轮继续：队列计数快照未受队列锁保护，线程安全结论需条件化

源码基线：`legend176/LegendOfMir2_VC` commit `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮交叉读取 `Queue.h`、`_OrzEx/queue.h`、`_OrzEx/list.h`、`ObjectEngine.cpp` 和 `ObjectPlayer.cpp`。

### A. 锁保护边界

- `CWHQueue::PushQ()` 与 `PopQ()` 都在 `Lock()/Unlock()` 区间内调用底层 `Enqueue()/Dequeue()`，因此链表节点插入和移除通过该包装器串行化。
- 但 `CWHQueue` 没有覆写 `GetCount()`；它继承 `CList<T>::GetCount()`，实现只是直接返回普通整数成员 `m_nCount`。
- `CPlayerObject::Operate()` 在处理延迟队列前直接读取 `m_DelayProcessQ.GetCount()`，处理普通队列前又读取 `m_ProcessQ.GetCount()`；`UpdateProcess()` 和 `UpdateDelayProcessCheckParam1()` 也使用相同的计数快照模式。

### B. 影响判断必须保留条件

- 若生产者线程可能与 `Operate()` / 更新函数并发执行，则 `GetCount()` 的读取与受锁保护的入队/出队写入没有共同同步，快照可能过期；在严格C++线程模型下还存在对普通整数成员的未同步并发访问风险。
- 目前未完成这些对象方法的全调用线程归属审计，不能断言该条件在实际服务端必然成立，也不能把它描述为已证实的链表破坏。单纯快照过期通常只会影响本轮处理批次：新增消息可能留到下一轮；被其他消费者提前取走的项会由PopQ返回NULL并被跳过（具体仍取决于消费者模型）。
- 建议后续检查线程入口/调用图；若确认跨线程生产，应增加受同一锁保护的计数快照接口，或将批次摘取操作整体封装在队列锁内。

### C. 本轮边界

- 本轮新增的是队列API锁保护范围与调用端计数快照之间的跨文件分析；没有新增首次阅读文件数。
- 未做线程动态分析、TSAN或压力测试；不把条件性并发风险升级为确定运行时缺陷。
- 最新审计统计仍为495项阅读426、理解423、未读69；C/C++ 347/347阅读、344/347理解；超大文件7/7完整阅读、4/7深入理解。
