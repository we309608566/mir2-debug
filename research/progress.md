# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 审计时间（UTC）：2026-12-10T18:23:27.729Z
- 文件清点：495 / 495（100%）
- 常规线完整阅读：425 / 495（85.86%）
- 常规线理解完成：372 / 495（75.15%）
- 已完整阅读但理解未完成：53
- 尚未完整阅读：70
- 大文件专项：WHDXGraphic.cpp（6,295行）全行覆盖；Actor.cpp（6,163行）全行覆盖、理解待交叉验证；D3DTextr.cpp（1,031行）全行阅读；本轮继续交叉核验ResetDXG后普通纹理消费者与WIL缓存持有者。
- Android 独立复刻可执行度：0%（本轮没有Android实现、APK运行截图或移动验收证据）。

## 统计口径与校验

统计以 research/MIR2-reading-audit.json 的逐文件记录为准：status=read 计入常规线完整阅读，understood=true 计入理解完成。当前495条记录路径唯一。旧版进度文件中的“完整阅读率0.00%”与审计记录冲突，已在本文件更正；不得将工作流清点/哈希核验误算为阅读或理解。

## 本轮新增研究（2026-12-10）

- 完整分段阅读 LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.cpp，1–1,031行，Blob SHA：cbbc634cbe55f6482e8b89a308a0589c7956bb08；同时核对 d3dtextr.h，SHA：a52dc2007dbf40c6e8d2aae071ad199be16da5cb。
- 发现普通纹理恢复接口 D3DTextr_RestoreAllTextures 遍历全部容器，但忽略每个 D3DTextr_Restore 的HRESULT，函数最终无条件返回 S_OK。单个纹理恢复失败会留下空Surface，却被整体成功码掩盖。
- TextureContainer::Restore 先释放旧Surface；设备GetCaps失败、纹理格式枚举失败或CreateSurface失败都会提前返回。获取RenderTarget和DirectDraw接口的HRESULT/指针未检查，存在失败后解引用风险。
- TGA CPU像素数据保存在 m_pRGBAData，理论上可在设备重建时重传；但 CopyRGBADataToSurface 用目标Surface的 ddsd.dwWidth 作为源数据行跨度，而源缓冲按原始 m_dwWidth*m_dwHeight 紧密排列。设备要求纹理宽度补齐为2的幂、或最大纹理尺寸截断时，源行寻址可能错位或越界。此结论来自代码静态路径，尚未在旧DirectX运行环境复现。
- LoadTargaFile 未检查TGA头读取长度、像素读取EOF、RLE包像素数是否越过当前行/图像边界；宽高乘积分配也未做溢出/上限校验。
- D3DTextr_RestoreAllTextures 与WIL专用纹理链路不同：普通纹理容器保留在全局链表中，Invalidate只释放Surface，Restore遍历容器重建；因此不能把WIL二级缓存的旧指针问题直接套用到普通纹理链表。仍需继续核验ResetDXG调用顺序和普通纹理消费者是否缓存Surface裸指针。

## 下一步

1. 继续交叉核验ResetDXG前后普通D3DTextr资源的创建、失效、恢复及Surface消费者；重点追查调用者是否保存裸Surface指针。
2. 继续检查未完整阅读的70条记录，只把真正可读的源码/配置列入阅读，不将二进制、缓存、日志计为源码阅读。
3. 角色移动、地图遮挡、WIL/WIX、UI输入分发继续按模块建立跨文件证据链。

## 本轮补充（2026-12-10）

- 重新统计剩余70条未完整阅读记录的扩展名：cur 1、ico 10、ncb 10、opt 10、plg 11、positions 5、suo 1、aps 11、scc 1、bmp 6、exe 2、obj 2。剩余集合均为IDE元数据/日志、图标位图、光标、可执行文件或目标文件；本轮未发现可直接计入源码阅读的新增项。495是仓库树文件总数，不应误称为495份源码文件。
- 普通D3DTextr消费者核验：Particle.cpp和Water.cpp在绘制时通过纹理名称调用D3DTextr_GetSurface，而不是长期保存Surface裸指针；其纹理容器在Invalidate后仍保留，可由RestoreAllTextures重建，消费者下一次绘制重新查表。因此目前没有证据表明这两处因ResetDXG而持有旧Surface地址。
- WIL缓存消费者核验：Magic.cpp在创建魔法动画时把ImageHandler::GetTextrImg返回的Surface指针写入m_lpddsMagicTextr数组，后续绘制直接使用该数组；Actor.cpp效果绘制则每次通过ImageHandler::GetTextrImg取Surface。结合Alt+Enter中DestroyAllTextures只清理全局WIL容器、不清理ImageHandler二级列表，前者会保留旧裸指针，后者会命中旧列表节点。这进一步强化WIL二级缓存失效结论；仍属于静态代码推导，未在Windows运行环境复现。

## 本轮补充（2026-12-10，魔法对象纹理指针生命周期）

- 重新检查 Magic.cpp（SHA 24542eb7d73a3494119744ecdaa3cdf9e97c32f5，1,225行）、Magic.h（SHA 2397e47b62dd15371159d37c04aabe615acae598，约260行）及 GameProc.cpp（SHA 08160d7c150f58b2a0b597f02b4b21c5fb6c43e7，4,208行）相关范围。
- CMagic::CreateMagic 在逐帧调用 ImageHandler::AddTextr/GetTextrImg 后，将Surface指针写入 m_lpddsMagicTextr[60]；CMagic::DrawMagic 后续直接从数组读取并SetTexture，不重新查表。
- CMagic::~CMagic 与 CMagic::DestoryMagic 均为空实现，不刷新该数组。GameProc.cpp魔法更新循环在对象结束时从链表摘除并delete对象，但Alt+Enter显示模式切换路径不会因为设备重建而销毁所有活动魔法对象。
- 因此设备切换期间若存在活动魔法对象，Magic对象成员数组可能继续持有被D3DWILTextr_DestroyAllTextures释放的Surface指针。此为静态生命周期推导，实际DirectX运行时表现未复现。
- 常规线仍为425/495完整阅读、358/495理解完成；本轮属于专项交叉理解，不修改审计JSON计数。剩余70项分类仍为IDE元数据、资源和构建产物，未发现可计入新增源码阅读的文件。

## 本轮补充（2026-12-10，Alt+Enter与进程清理边界）

- 再次核验 GameProc.cpp（SHA 08160d7c150f58b2a0b597f02b4b21c5fb6c43e7）126–190、880–940行及 WHDXGraphic.cpp（SHA 4e5c144e0f6e4723ff04b7af0a52777b4799f38e）350–420行。
- 更精确的边界：CGameProcess::DeleteProc确实清空m_xMagicList/m_xGroundMagicList等对象链表，但Alt+Enter的CWHDXGraphicWindow::OnSysKeyDown不调用DeleteProc；DeleteProc属于进程销毁/流程切换清理，不可用它证明Alt+Enter会删除活动魔法。
- Alt+Enter顺序为D3DTextr_InvalidateAllTextures、D3DWILTextr_InvalidateAllTextures、D3DWILTextr_DestroyAllTextures、ResetDXG、D3DTextr_RestoreAllTextures。普通纹理有恢复调用；WIL纹理没有对应的全局恢复调用。
- GameProc逐帧循环继续更新和绘制未结束的m_xMagicList对象；Magic对象持有的m_lpddsMagicTextr数组没有被Alt+Enter重置流程刷新。该证据链支持活动魔法旧Surface风险。
- ImageHandler::GetTextrImg命中索引后直接返回TEXTUREFILE.lpddsTextr；DelAllTextrFileList只在显式调用时清理二级列表，Alt+Enter代码段没有调用它。此前“新节点追加在旧节点之后，头部遍历先命中旧节点”的推导继续成立。

## 本轮补充（2026-12-10，修正Alt+Enter二级缓存清理结论）

- 进一步核验 GameProc.cpp 1797–1820行：CGameProcess::OnSysKeyDown在调用图形窗口切换后，会重建10帧物品闪光纹理并更新m_lpddsShineTextr[10]，随后调用m_xImage.DelAllTextrFileList()清空ImageHandler二级列表。因此此前“整个Alt+Enter流程完全不清理二级列表”的表述应修正：图形窗口子流程不清理，但上层游戏进程处理函数在恢复后会清理。
- GameProc.h定义m_lpddsShineTextr[10]；GameProc.cpp绘制时直接使用该数组。Alt+Enter上层处理函数会逐帧重建并更新该数组，闪光纹理有专门恢复路径。
- Actor.cpp（SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8）1533–1568行显示角色效果初始化时预先对全部帧调用AddTextr；绘制时仅GetTextrImg，不再次AddTextr。Alt+Enter后上层清空二级列表，但未见角色效果对象的批量重新AddTextr，因此活动角色特效可能在恢复后GetTextrImg返回NULL，表现为特效不显示，而不是必然继续命中旧TEXTUREFILE节点。
- Actor.cpp护盾ShowShield路径则每次绘制前调用AddTextr，再GetTextrImg，和普通角色效果路径不同；清空列表后它可以按帧重新建立条目。
- CMagic对象仍是另一类：其CreateMagic阶段把Surface指针保存到m_lpddsMagicTextr数组，Alt+Enter没有清空或重建这些活动对象的数组。二级列表清空不能自动修复对象内部旧指针，仍存在旧Surface指针风险。
- 因此需将恢复后表现拆分为三类：GameProc闪光纹理有显式重建；Actor常规效果缓存列表清空后缺少显式重载路径，可能取到NULL；CMagic活动对象数组保留旧裸指针。运行时表现均待Windows DirectX环境实测。


## 2026-12-10 本轮复核

- 重新读取固定提交中的 `GameProc.cpp`、`Magic.cpp`、`Magic.h`，确认魔法对象逐帧缓存Surface到 `m_lpddsMagicTextr[60]`，绘制时直接使用；析构及 `DestoryMagic` 为空。
- 修正Alt+Enter清理链路描述：窗口层销毁WIL容器后，`CGameProcess::OnSysKeyDown` 会重建10张闪光纹理并调用 `DelAllTextrFileList` 清空二级列表；但活动魔法对象自己的Surface数组没有同步刷新证据。
- 本轮未新增常规线完整阅读文件。当前审计统计：完整阅读 425/495（85.86%），理解完成 358/495（72.32%），已读待理解 67，未完整阅读 70。统计来自逐文件JSON，不以专项阅读替代常规线。
- Android独立复刻可执行度仍为0%：本轮没有新增Android代码、APK构建或移动端运行验收证据。


## 2026-12-10 本轮：常规线模块理解补齐（按钮与系统消息）

本轮有意停止继续重复深挖纹理恢复单一问题，转向三个基础模块并完成交叉核验：

- `Common/Button.cpp/.H`：确认CTextButton负责文本按钮数据创建、可见行过滤、滚动窗口坐标换算、点击/按下/抬起状态以及按钮列表清理。识别出AddButton的无界strcpy、GetButton的边界判断缺陷，以及其依赖CPDLList多节点链路错误的影响。
- `Common/DblList.h`：梳理节点/游标/计数模型和插入、删除、遍历、清理语义。确认非空AddNode把新节点的pNextNode指向自身，后续从head遍历无法抵达新节点；ClearAllNodes仍按计数跟随head链，可能重复访问已释放节点。这是按钮、系统消息等多个模块的共享基础风险。
- `GameProcess/ClientSysMsg.cpp/.h`：理解系统消息最多10条、尾部追加、按3000ms/1000ms周期淘汰最旧消息、逐条绘制的行为；确认DeleteCurrentNodeEx只释放链表节点，调用方显式释放消息对象。识别无界strcpy及WORD计时窄化风险，并把底层链表缺陷向上追踪。

上述5个文件均已完整阅读，本轮根据已核实的职责、状态、数据所有权及缺陷，将审计中的理解标记更新为完成；不是单纯因为读过就勾选。仍保留未解决问题：DblList.cpp复制构造函数实现和实际调用点需要独立核验，CPDLList缺陷需结合构建/运行验证。

### 统计（以逐文件审计JSON为准）
- 仓库审计记录：495条，唯一路径：495。
- 常规线完整阅读：425/495（85.86%）。
- 理解完成：363/495（73.33%）。
- 已读待理解：62；未完整阅读：70。
- 本轮理解完成新增5项；完整阅读新增0项（这5项此前已读，本轮是完成理解状态核验）。
- Android复刻可执行度仍为0%，没有新增Android实现、APK或移动端验收证据。


## 2026-12-10 本轮：链表模板与网络收发模块理解核验

本轮先核对上轮遗留的复制构造函数问题，再横向研究网络层，避免继续只围绕图形资源展开。

- `Common/DblList.cpp`：完整核对复制构造函数，发现形参/局部变量标识符错乱（PDLList与DLList/DDList、tempT与tempt），还调用接口不存在的`Current()`，循环内没有推进源游标。按当前文本无法正确编译/实例化；模板定义放在.cpp还带来可见性/链接风险，是否进入工程和是否被调用待查。
- `Common/DLinkedList.cpp/.h`：确认另一套`CDLList`循环双向链表同样存在复制构造函数标识符错误；头文件内AddNode追加时把新节点next指向自身、未正确闭合head/tail循环，破坏多节点链表；删除、遍历和清理均依赖该环结构。空表调用MovePreviousNode/GetCurrentData也缺少保护。
- `Common/ClientSocket.cpp/.h`：梳理WinSock TCP + WSAAsyncSelect窗口消息驱动，发送统一入口、默认消息与6bit正文编码、登录/角色/游戏命令组包，以及FD_CONNECT/FD_READ/FD_CLOSE处理。发现域名解析判空、connect错误处理、recv返回值/分片循环、登录接收缓冲区边界、sprintf固定缓冲区、send部分发送、选服硬编码等风险。
- `Common/Queue.cpp/.h`：确认全局PacketQ是最多99项的线程临界区保护指针环形队列，不复制/释放包数据；网络接收端分配的包指针转交队列，消费者需负责释放；PushQ满队列失败当前调用端未处理，可能泄漏。计数/索引内联读取不加锁。
- `Common/Protocol.h`：本轮与Socket组包路径交叉核验消息标识、登录/角色响应码和结构布局；文件此前已理解，不重复计数。

### 统计（逐文件审计JSON）
- 总记录/唯一路径：495/495。
- 常规线完整阅读：425/495（85.86%），本轮新增完整阅读0项。
- 理解完成：366/495（73.94%）。
- 已读待理解：59；未完整阅读：70。
- 本轮将3个链表模板文件的理解状态补齐；网络/队列文件的既有理解记录补充了具体收发调用链和风险边界，不重复计算为新增理解项。
- Android复刻可执行度仍为0%，本轮没有Android实现、APK或设备验收证据。


## 2026-12-10 本轮：主角移动、动作帧与服务端确认闭环

本轮重点从网络协议进入用户最关心的角色移动，按固定源码提交交叉复核客户端、服务端和地图对象占位，不把旧有阅读状态重复计数。

### 已核实的移动闭环
1. 输入入口：`CMyHero::OnLButtonDown`将屏幕坐标换算成目标瓦片，计算8方向，先检查动作锁/输入锁和待处理包；再通过`CMapHandler::GetNextTileCanMove`做本地预检查。键盘技能入口另由`OnKeyDown`处理。
2. 动作请求：`SetMotionState(_MT_WALK/_MT_RUN...)`保存旧坐标/方向，置`m_bMotionLock`与`m_bInputLock`，发送`CM_WALK/CM_RUN`，随后立即设置本地动作帧、移动速度和地图滚动，属于预测式表现而非直接写入最终坐标。
3. 服务端权威判定：`CPlayerObject::Operate`消费命令；`CM_WALK`调用`CCharObject::WalkTo(dir)`，`CM_RUN`调用`RunTo(dir)`。服务端不使用客户端传来的目标坐标作为权威终点，而按角色当前坐标和方向计算路径。
4. 路径规则：`WalkTo`通过`WalkNextPos`计算单格目标后进入`WalkXY`；`WalkXY`检查门事件、`CanMove`及`MoveToMovingObject`占位转移，成功后更新服务端坐标/方向并排入`RM_WALK`广播。普通跑步逐格检查2格，骑马跑步检查3格，最后通过`RunXY`一次提交终点并广播`RM_RUN`。
5. 确认与回滚：服务端命令结果以`+GOOD/`或`+FAIL/`短文本返回。客户端`OnProcPacketNotEncode`收到GOOD清除动作锁；FAIL调用`SetOldPosition`恢复旧坐标/方向、重设待机帧并清除动作锁/输入锁。
6. 其他玩家表现：服务端的`RM_WALK/RM_RUN`只向可见的其他玩家广播；客户端将其放入对应Actor队列，由`CActor::UpdatePacketState`在待机时消费。主角本人并不依赖自己的广播消息完成位置确认。
7. 动画与坐标：`SetMoving`按8方向和当前帧算像素偏移；`UpdateMove`按移动节拍推进动画帧，在动作接近末尾时调用`SetMoved`提交逻辑格；视口滚动/地图缓存更新另行处理。逻辑格、像素插值和视口中心必须分开建模。

### 对Android摇杆移植的直接约束
- 摇杆只输出8方向/方向持续意图，不应每帧直接改角色瓦片坐标。
- 输入层需增加按住方向的连续请求节流；沿用原版的地图阻挡/占位预检查、动作锁和服务器确认/失败回滚语义。
- 将移动预测状态、服务端权威瓦片、动画帧偏移、地图相机偏移拆成独立状态；收到确认或校正时避免把动画帧与逻辑位置混为一体。
- 本轮仅完成源码静态核验，没有实现Android摇杆、服务端模拟或实机测试，因此不能宣称移动问题已经修复。

### 本轮发现的实现风险
- 客户端接收缓冲拼接处使用`strcpy`，未在该处看到剩余容量校验；`OnMessageReceive`依赖`!`、`#`和`*`字符分帧，必须按字节流增量解析并严格限制帧长。
- 服务端移动结果的短文本与默认二进制消息共用TCP流，Android解析器必须允许短文本帧和默认消息交错。
- 客户端先行播放动作再等待服务器短确认，超时/断线策略在本轮没有完整闭环，移植时必须补充请求超时与重连状态处理。

### 统计
- 常规线完整阅读：425/495（85.86%）；本轮没有新增完整阅读文件。
- 理解完成：366/495（73.94%）；本轮没有新增理解完成文件，补充了Actor/GameProc既有理解记录的行级证据。
- 已读待理解：59；未完整阅读：70。
- 大文件专项本轮新增移动状态机跨文件闭环，不改变WHDXGraphic.cpp的全覆盖统计。
- Android复刻可执行度仍为0%，本轮没有Android实现、APK或设备验收证据。

 
## 2026-12-10 本轮：连续移动门控、跑步策略与地图缓存同步

本轮继续沿固定源码提交复核 `Actor.cpp`、`MapHandler.cpp`、服务端 `Handler_Map.cpp`，没有把重复阅读计入常规线新文件数量。

### 原版连续移动如何触发
- `CMyHero::OnRButtonDown`只有在`m_bMotionLock=false`、`m_bInputLock=false`且Actor普通消息队列无积压时才处理新方向；队列非空时先消费Actor包，不立即移动。
- 按住右键（或Ctrl+左键）会在角色移动动作结束后再次轮询鼠标状态；动画结束时还必须等服务端GOOD解除`m_bMotionLock`，才解除`m_bInputLock`并触发下一次请求。因此移动连续性由“动作动画完成 + 服务端确认”双条件门控。
- 普通左键按住会在每次单格步行结束后重复调用`OnLButtonDown`，形成单格连续步行；右键按住调用`OnRButtonDown`，优先尝试跑步。
- 右键跑步时，普通角色前方连续2格可走则发`CM_RUN`；骑马需连续3格可走才发骑马跑步。条件不足时退化为单格步行；第一格不可走时扫描8方向，选择距离点击目标最近的可走邻格。
- `m_bCanRun`由移动结束/待机逻辑重置和重新开放；跑步能力还受HP阈值、最近受击3秒和施法延迟限制。故原版跑步不是无条件持续冲刺。

### 地图与角色坐标分层
- 客户端`GetNextTileCanMove`先检查静态瓦片属性，再遍历Actor列表排除被活体角色占据的目标格；这是预测预检查，服务端仍重新权威判定。
- `CActor::SetMoved`按八方向和移动速度（步行1、普通跑2、骑马跑3）计算逻辑瓦片偏移，并提交`m_wPosX/Y`；像素偏移随后清零。
- `ScrollMap`按动作帧、方向和速度生成相机像素偏移；`SetMovedTileBuffer`在动作结束后更新视口瓦片起点、移动旧地图像素缓存并只重绘新增边缘；`AdjustMyPostion`则会重新定位视口并全量`LoadNewMapBuffer`。
- 服务端`CanMove`除静态可行走标记外，还检查格子对象列表中的活体、非隐藏移动对象；`MoveToMovingObject`通过旧格移除和目标格插入完成对象占位转移。

### 新发现的代码疑点
1. `Actor.cpp` RUN/HORSERUN动作结束分支（约5220行）调用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二个参数重复使用X，按函数签名应为Y偏移。随后`CheckMyPostion`可能发现视口中心不匹配并触发`AdjustMyPostion`全量地图缓存重载。当前将其列为高可信代码缺陷疑点：可能使跑步结束时增量缓存平移错误、额外全量重载；尚未做实际地图渲染验证，不宣称已观察到画面故障。
2. 服务端`MoveToMovingObject`先从旧格移除，再向目标格新增；若新增失败，没有把对象恢复到旧格占位。常规路径前面有CanMove预检查，但分配失败/并发变化时仍有占位丢失风险。
3. 服务端地图格对象列表临界区在源码中被注释；是否会发生并发竞态取决于对象移动、查询和地图事件的线程调度模型，需要继续追踪线程模型后再判断实际可达性。

### Android摇杆移植结论
- 应实现方向意图状态（按下/松开/方向变化），而不是每帧发包。
- 每个移动请求要有单独的动画状态与确认状态；下一步移动可在动画结束和请求确认都满足后启动，失败时回滚。
- 普通步行与跑步应按地图连续可走格数选择步数；服务端或本地模拟服务必须再次验证动态占位，不能只依赖摇杆端的瓦片属性。
- 地图相机像素偏移、地图缓存起点、角色逻辑瓦片坐标必须分离，移动结束时做一致性断言，避免跑步后不必要的整屏重载。

### 统计
- 常规完整阅读：425/495（85.86%），本轮新增完整阅读0项。
- 理解完成：366/495（73.94%），本轮新增理解完成0项；Actor/MapHandler/Handler_Map的移动分析证据已补入审计。
- 已读待理解：59；未完整阅读：70。
- 大文件专项新增连续移动双门控、跑步步数策略、缓存移动和两个服务端风险点；WHDXGraphic.cpp覆盖率不变。
- Android复刻可执行度仍为0%，没有Android实现、APK或真机截图/移动验收。

 
## 2026-12-10 本轮：魔法对象、精灵帧表与特效生命周期

### 常规线理解闭环
本轮完成6项已读文件的分析理解标记（不增加完整阅读数）：`Magic.cpp/.h`、`SprDfn.cpp/.h`、`SpriteInfo.cpp/.h`。
- `CMagic`从技能编号查找效果定义，初始化帧范围、WIL资源、纹理、方向、光照和混合参数；移动效果跟踪目标并推进屏幕坐标，命中/到达后切换爆炸效果；固定效果可附着目标或固定瓦片。
- `CElecMagic`叠加电弧；`CMagicStream`实现延迟启动和多位置绘制；`CRepeatMagic`按持续时间循环并渐隐。
- GameProc魔法链表负责对象更新、绘制、移除和delete；纹理Surface由ImageHandler/全局纹理容器拥有，魔法对象只借用指针。
- `CSprite`负责技能效果/魔法/爆炸参数和weapon.ord排序；`CSpriteInfo`是另一套人物/怪物动作帧表。两者不可混为一套配置。
- SpriteInfo::Init以人物Race数3清零怪物数组，而怪物数组长度5；SetMonSpriteInfo会显式设置5个Race，若初始化顺序正确则不会让后两项保留未初始化值，但调用顺序仍需核验。

### 本轮确认的风险
1. CMagic最多缓存60个Surface指针，帧区间写入时未检查帧数是否超过60。
2. 魔法对象保存GPU Surface裸指针；Alt+Enter路径会销毁全局WIL纹理容器，但活动魔法对象未见同步刷新指针，可能继续使用陈旧Surface。
3. Owner/Target为Actor裸指针；目标Actor被移除时需保证活动魔法不再访问该地址，尚待Actor销毁与魔法目标清理交叉验证。
4. CMagicStream::CreateMagic与CRepeatMagic::CreateMagic忽略基类CreateMagic返回值，仍继续访问m_pxMap等成员；无效魔法定义时可能空指针访问。CElecMagic正确检查返回值。
5. CRepeatMagic::UpdateMagic在DrawLight失败分支以m_bMagicNum无条件索引31项音效表，播放/停止调用虽已注释，但越界读取本身仍存在。
6. SetWeaponOrder不检查ReadFile实际读取字节数；weapon.ord缺失/短读时排序表可能未完整填充。
7. SpriteInfo::Init清零怪物数组长度3而实际长度5，但后续配置函数写入5种怪物所有帧定义；这属于确定的初始化长度错误，运行影响取决于SetSpriteInfo调用顺序。

### 统计
- 常规完整阅读：425/495（85.86%），本轮新增完整阅读0项。
- 理解完成：372/495（75.15%），本轮新增理解完成6项。
- 已读待理解：53；未完整阅读：70。
- 大文件专项新增Magic.cpp全1225行的生命周期/继承/资源管理交叉分析。
- Android复刻可执行度仍为0%，未实现Android特效管理器，也没有APK/设备验证。

 
## 2026-12-10 本轮补充：Actor删除与魔法目标裸指针

### 源码证据闭环
- `GameProc.cpp::ProcessDefaultPacket`处理`SM_DISAPPEAR`：遍历`m_xActorList`，清空该Actor自己的消息队列，调用`DeleteCurrentNodeEx`摘除链表节点，随后按性别delete对应CHero/CNPC/CActor。
- 同函数处理`SM_CLEAROBJECT`：对Actor列表逐个清空对象消息队列、摘链并释放对象。
- `Magic.cpp::CMagic::CreateMagic`按目标ID在Actor列表中查找对象，并将其地址保存到`m_pxTarget`。
- `CMagic::UpdateMagic`的移动目标跟踪分支直接读取`m_pxTarget->m_wPosX/Y`及屏幕坐标；固定附着分支也读取同一裸指针。
- `ProcessDefaultPacket`没有对`m_xMagicList`做目标引用解除或魔法清理。
- `RenderScene`在主循环中调用`CheckMappedData`后遍历`m_xMagicList`并更新活动魔法。若角色删除消息已处理而魔法仍在列表，目标指针就可能悬空。

### 风险定级与边界
这是已闭合的静态生命周期缺陷路径（条件：活动魔法目标Actor被SM_DISAPPEAR/SM_CLEAROBJECT删除，魔法对象未先结束）。它不是已动态复现的崩溃；需要通过消息顺序/魔法生命周期测试确认实际触发窗口。
同时区分三类引用：
- `CMagic::m_pxTarget`：目前未见删除前解除引用，属于本轮重点风险。
- `m_pxSavedTargetActor`：`CheckMappedData`会扫描Actor列表，若本帧未找到则置NULL，之后才调用`AutoTargeting`，因此有显式存活校验。
- `m_pxMouseTargetActor`：`RenderScene`每帧先置NULL，再由当前Actor绘制/命中测试重新赋值；不应将其与魔法裸指针问题混淆。`m_pxMouseOldTargetActor`主要用于地址比较及目标变化判断，尚未看到删除路径直接解引用旧值。

### Android复刻要求
- 魔法目标不保存裸Actor地址，保存稳定Actor ID，并在每帧通过ActorRegistry解析；或使用可失效的弱引用/句柄。
- Actor销毁前向特效系统发出TargetInvalidated通知；选择明确策略：转为最后已知坐标继续飞行、立即结束、或切换无目标爆炸。
- ActorRegistry删除和Magic update应在同一逻辑线程/确定的帧阶段串行化。
- 回归测试覆盖：目标被移除、清场、换图、断线、魔法自然结束与目标销毁同帧等情况。

 
## 2026-12-10 本轮：视野退出通知触发魔法目标失效

### 新确认：SM_DISAPPEAR不是实体销毁
本轮追踪到服务端真实发送链：
1. `ProcessUserHuman`循环遍历在线玩家；`CUserInfo::Operate`在搜索周期到期时先调用`SearchViewRange`，随后调用`CPlayerObject::Operate`。
2. `SearchViewRange`将既有可见对象标记为未确认，再扫描玩家当前视野；对象仍在视野就重新标记，新进入视野就加入可见列表。
3. 旧可见对象若本轮未重新出现，服务端向该玩家的ProcessQ排入`RM_DISAPPEAR`，并删除该玩家自己的可见对象记录；没有从地图对象格删除真实实体。
4. `CPlayerObject::Operate`把`RM_DISAPPEAR`编码为`SM_DISAPPEAR`发送给客户端。
5. 客户端`ProcessDefaultPacket`收到后立即从本地Actor列表摘链并delete对象。若该目标重新进入视野，`ProcessPacket`会按身份ID创建一个新的客户端Actor实例。

### 对上轮UAF风险的修正与升级
上轮以目标实体销毁为条件的风险描述不够准确。现在已确认，**目标仅仅离开本地观察者视野就会触发本地Actor释放**，而服务端实体仍可能继续存活。活动`CMagic::m_pxTarget`不会自动解除或重绑，因此常规视野出入场就可能令魔法目标指针失效；目标重入视野后也会是新分配的Actor实例。这是比“目标死亡/销毁”更常见的触发条件，但仍属于静态源码确认，尚无运行时崩溃复现。

### 协议常量交叉核验
服务端符号为`SM_CLEAROBJECTS=633`，客户端符号为`SM_CLEAROBJECT=633`。名称不一致但数值相同，不构成协议消息编号不匹配。服务端SpaceMove对本人排入RM_CLEAROBJECTS，玩家Operate发出SM_CLEAROBJECTS；客户端以数值633处理全量清理。

### 线程与调度
`ProcessUserHuman`的游戏逻辑循环调用`CUserInfo::Operate`；同一次Operate先刷新视野，再执行玩家对象消息队列。IOCP的`ServerWorkerThread`接收网络数据并交给`ProcessUserMessage`，而在线玩家的世界对象更新/视野搜索由ProcessUserHuman循环驱动。不能将整个服务器误判为单线程，但本轮视野更新和对应玩家队列消费顺序已明确。

### Android复刻要求
- 客户端“离开视野”应销毁或隐藏Actor时，必须同步通知目标引用系统。
- Actor重新出现即使身份ID相同，也应通过稳定句柄重新解析，而不是继续使用旧对象地址。
- 魔法目标失效策略需明确：按最后坐标继续、立即转爆炸、或结束效果；不得静默保留裸指针。


## 本轮补充（2026-12-10，服务端角色消失消息与地图移动占位）

- 重新核对固定源提交中的 `ObjectEngine.cpp`（SHA `528852b610026b1a718c7427f510c9d2015885a`）、`ObjectPlayer.cpp`（SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`）、`Handler_Map.cpp`（SHA `a9db48abfd692d0e5fcae6cc77a6920c0c309a96`）、`ProcessUserHuman.cpp`（SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`）和 `ProcessMonster.cpp`（SHA `e2e77e5e43c071bff4c65f2e05b91d63836fff37`）。
- 角色可见性链已闭合一段：`CCharObject::UpdateVisibleObject`发现某对象不再可见时，向该观察者的ProcessQ加入 `RM_DISAPPEAR`；玩家 `Operate` 消费该消息后调用 `SendSocket` 发出 `SM_DISAPPEAR`。观察者进入另一地图时，`SpaceMove` 清理其可见对象列表并排入 `RM_CLEAROBJECTS` 与 `RM_CHANGEMAP`，玩家处理阶段分别序列化为 `SM_CLEAROBJECTS` 和 `SM_CHANGEMAP`。这说明消失消息是按观察者会话排队发送，不是Actor析构时直接全局广播。
- `AddRefMsg`按角色周围地图格扫描可见玩家并给其ProcessQ投递消息；在缓存窗口内复用 `m_xCacheObjectList`。其扫描与地图对象链表操作同样没有有效锁保护。
- `CMirMap::MoveToMovingObject`的执行顺序是先从旧格 `RemoveObject`，再向目标格 `AddNewObject`。若目标插入失败，函数返回FALSE但没有回滚旧格；`WalkXY`/`RunXY`只在成功后更新角色逻辑坐标，因此失败路径可能出现“角色坐标仍是旧格，但旧格占位已删除”的地图索引不一致。该风险为代码路径确定，具体触发需目标格失效/插入分配失败等异常条件。
- `AddNewObject`会动态创建对象列表与 `_TOSOBJECT` 节点，但忽略 `AddNewNode` 的返回值；当前片段没有证明底层AddNewNode失败的常规条件，暂不将其单独定为已复现缺陷。
- `ProcessUserHuman`与`ProcessMonster`各自包含独立的常驻调度循环，分别调用玩家 `Operate` 和怪物 `Operate`；地图格读写函数的Enter/LeaveCriticalSection在 `Handler_Map.cpp` 中大量被注释。线程入口的实际创建/启动位置尚未完全追到，因此“这些循环同时运行时存在数据竞争”作为条件性并发风险，不夸大为已确认的运行时竞态。
- 本轮仅做跨文件交叉理解，未新增完整阅读文件数；常规线仍为425/495完整阅读、372/495理解完成、53项待理解、70项未完整阅读。Android独立复刻可执行度仍为0%。


## 本轮补充（2026-12-10：GameSvr启动、IOCP收包与世界循环线程边界）

- 复核固定源码提交中的 `GameSvr.cpp`（SHA `ae2e86f52de8aef3b8f902a70bbb868106c86234`）、`MainWndProc.cpp`（SHA `15b96bfb9f8f5eee6b8a8e7a8677d44304b43042`）、`SockMsg_GateComm.cpp`（SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`）、`ProcessNPC.cpp`（SHA `e24a52ada2fe0b02ff212a46dc7ed2d21708537f`）、`ProcessEvents.cpp`（SHA `b93f190dab2ad7f4d05df2d3b02f8024a9ddd744`）及 `ProcessMerchants.cpp`（SHA `1a09d7a7f952cd797a7dfc64cb84a3f90596e45a`）。
- 已确认服务启动入口：UI的 `IDM_STARTSERVICE` 置 `g_fTerminated=FALSE`，调用 `InitDataInDatabase()`，然后用 `_beginthreadex` 启动 `InitializingServer`。初始化线程读取searchTable、逐张加载地图、初始化GM命令并连接DB服务器；启动调用方未检查线程创建返回值，也未保存/等待/关闭该线程句柄。停止服务设置终止标志后立即调用 `UnInitializingServer`，没有在该路径等待初始化线程结束，需检查停止与地图加载/配置读取并发时是否释放仍在使用的数据。
- Gate网络IOCP链：`AcceptThread`接受Gate连接并将socket关联到IOCP；`ServerWorkerThread`通过 `GetQueuedCompletionStatus` 取完成包，按GM_OPEN/GM_CLOSE/GM_CHECKCLIENT/GM_DATA分发。游戏态GM_DATA调用 `CUserInfo::ProcessUserMessage`；因此网络命令解析与玩家世界逻辑循环是不同处理阶段。
- `ProcessNPC`循环中直接串行调用 `ProcessMerchants` 与 `ProcessEvents`，再调度NPC和Scripter；这两个函数本身不是独立线程入口，而是NPC循环中的子处理步骤。
- 当前仍未定位 `ProcessUserHuman`、`ProcessMonster`、`AcceptThread`、`ServerWorkerThread` 的实际创建点/线程池初始化位置。已确认函数定义和调度职责，但不可据此断言世界循环一定在运行或一定未启动。下一轮要继续从工程入口、IOCP初始化/线程池配置及跨项目调用位置反查。
- 统计未变化：常规完整阅读425/495、理解372/495、待理解53、未完整阅读70；本轮属于已读文件交叉理解，不新增常规完整阅读计数。Android独立复刻可执行度仍为0%。


## 本轮补充（2026-12-10：DB连接成功后的线程启动与IOCP监听链）

- 新核对固定源提交中的 SockMsg_DBSrv.cpp（SHA 4620b39f686b840d3dc2b2699454b556471de7b6）、ServerSockHandler.cpp（SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0）、GameSvr.dsp（SHA cb3361588bf51159ee47dcdd1f13df39f68119f7）、Global.cpp（SHA 9243d4080a89eda83695944b173e6a761935ee94）及 Global.h（SHA c81a2afa5beb627ee6ee1c01a63315ac58206f40）。
- 线程创建点已闭合：OnClientSockMsg(FD_CONNECT)在DB连接成功后，先启动ProcessLogin；只有该线程创建成功才继续依次启动ProcessUserHuman、ProcessMonster、ProcessNPC，随后读取LocalPort并调用InitServerSocket。因此此前“尚未定位玩家/怪物/NPC循环创建点”的结论已更新：它们由DB连接成功回调启动，而非由UI的IDM_STARTSERVICE直接创建。
- InitServerSocket在非_SOCKET_ASYNC_IO路径中执行CreateIOCPWorkerThread(1)并启动AcceptThread。IOCP worker数量为GetSystemInfo().dwNumberOfProcessors * 1；随后每个worker线程句柄立即关闭。InitThread对AcceptThread也在创建成功后立即关闭线程句柄。句柄关闭不终止线程，但意味着调用方不能通过这些句柄等待对应线程结束。
- ProcessLogin创建成功是后三个世界循环启动的门槛；后三个_beginthreadex返回值连续写回同一个局部变量，未逐项判错/保留句柄。InitServerSocket返回值在该调用点未检查。若某一线程创建失败，服务仍可能继续显示Ready并记录启动服务，实际后台组件可能不完整。
- 停止路径仍未找到对世界循环、AcceptThread和IOCP worker的join/wait；g_fTerminated由各循环检查，但AcceptThread阻塞在WSAAccept、worker阻塞在GetQueuedCompletionStatus(INFINITE)。仅设置终止标志不能保证阻塞线程及时醒来。还需检查监听socket关闭、IOCP关闭/投递退出包等是否在其他路径执行；当前已读WM_CLOSE只显示ClearSocket(g_ssock)、WSACleanup和CoUninitialize，尚未看到显式关闭IOCP句柄或等待线程退出。
- 该发现更新了线程启动证据，不改变常规线计数：425/495完整阅读、372/495理解完成、53待理解、70未完整阅读；本轮主要是已读文件跨模块调用链分析。Android可执行度仍为0%。


## 本轮补充（2026-12-10：停止服务与进程退出的Socket/IOCP清理差异）

- 固定提交复核：ServerSockHandler.cpp SHA 877461768c7f6c2ae1e554f1529f657b9e0152b0（InitServerSocket/ClearSocket）、SockMsg_GateComm.cpp SHA 3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b（AcceptThread/ServerWorkerThread）、MainWndProc.cpp SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042（IDM_STOPSERVICE/WM_CLOSE）。
- 单独点击IDM_STOPSERVICE时，MainWndProc只设置g_fTerminated、切换菜单状态、调用UnInitializingServer和UnInitAdminCommandList；该分支没有调用ClearSocket(g_ssock)。AcceptThread阻塞在WSAAccept，终止标志只有在WSAAccept返回后才检查，因此菜单停止服务路径不能保证监听线程及时退出。
- WM_CLOSE路径不同：如果服务按钮仍显示运行状态，则先调用OnCommand(IDM_STOPSERVICE)，随后调用ClearSocket(g_ssock)。ClearSocket设置SO_LINGER为零等待，调用closesocket并把socket设为INVALID_SOCKET。由此可推断监听socket关闭可使阻塞WSAAccept返回；AcceptThread紧接着检查g_fTerminated并退出。这里是代码路径推断，尚无运行时线程跟踪证据。
- ServerWorkerThread阻塞于GetQueuedCompletionStatus(..., INFINITE)。ClearSocket只关闭监听socket，不是关闭g_hIOCP，也没有看到PostQueuedCompletionStatus退出包；因此不能把监听线程的唤醒机制推广为IOCP worker也已唤醒。已检查ServerSockHandler.cpp完整285行及Gate通信循环，尚未发现IOCP关闭/退出包路径。
- AcceptThread在WSAAccept返回后先检查g_fTerminated，再分配CGateInfo；所以在WM_CLOSE先置终止标志、后关闭监听socket的顺序下，正常返回的监听调用不会继续把INVALID_SOCKET包装为Gate连接。若只是IDM_STOPSERVICE，线程仍可能停留在WSAAccept。
- 世界循环的停止行为不同：ProcessUserHuman检测g_fTerminated后逐个CloseUserHuman并从用户列表摘除节点；ProcessNPC检测标志后直接返回；ProcessMonster循环也需继续核对退出段及怪物清理责任。世界线程句柄此前均未保存，当前停止服务分支没有join/wait。
- 常规统计不变：495条审计记录、495唯一路径、425完整阅读、372理解完成、53已读待理解、70未完整阅读；本轮为跨文件调用链分析，不增加文件计数。Android独立复刻可执行度仍为0%。


## 本轮补充（2026-12-10：ProcessMonster提前返回与怪物刷新配置释放竞态）

- 固定源提交核验：ProcessMonster.cpp SHA e2e77e5e43c071bff4c65f2e05b91d63836fff37（完整202行）；MainWndProc.cpp SHA 15b96bfb9f8f5eee6b8e7a8677d44304b43042（1–150行）；SockMsg_DBSrv.cpp SHA 4620b39f686b840d3dc2b2699454b556471de7b6（280–350行）。
- ProcessMonster每轮只在循环顶部检查g_fTerminated；检查之后会遍历i=0到g_nNumOfMonGenInfo（含端点），取&g_pMonGenInfo[i]并访问每个刷新配置项中的怪物链表，逐只执行SearchViewRange/Operate。终止标志在本轮遍历期间置位时，线程不会中途退出，而会继续完成当前遍历后再回到顶部。
- IDM_STOPSERVICE在UI线程设置g_fTerminated后，立即调用UnInitializingServer；该函数直接delete[] g_pMonGenInfo并置NULL，没有等待ProcessMonster退出。由此形成具体竞态窗口：ProcessMonster可能已通过循环顶部的标志检查，正在读取g_pMonGenInfo或其中的xMonsterObjList，而UI线程并发释放整个数组。此为静态可达的释放竞态，尚无动态崩溃复现。
- ProcessMonster检测到终止标志时直接return，不遍历刷新配置的xMonsterObjList，不删除仍存活的怪物对象，也不从地图格移除它们。现有代码只在怪物ghost持续超过3分钟时delete并从刷新列表移除；这不是停止服务时的全量清理。需要继续确认地图对象和刷新列表最终由哪个生命周期统一销毁，不能仅凭当前函数断言必然泄漏到进程退出。
- ProcessUserHuman与ProcessMonster清理策略不同：前者在终止分支遍历用户列表并调用CloseUserHuman后摘链；后者无清理直接返回。ProcessNPC同样检查标志后直接返回，但UnInitializingServer释放的移动事件/商人等配置可能被NPC线程的ProcessEvents/ProcessMerchants访问，需继续逐项追踪引用关系。
- 常规统计不变：495条记录/495唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读。此轮对已完整读取的ProcessMonster与MainWndProc/SockMsg_DBSrv调用关系做专项分析，不虚增常规阅读数。Android可执行度仍为0%。


## 本轮补充（2026-12-10：NPC线程商人初始化与事件回收路径）

- 原始固定提交新增核验：ProcessMerchants.cpp SHA 1a09d7a7f952cd797a7dfc64cb84a3f90596e45a（82行）；ProcessEvents.cpp SHA b93f190dab2ad7f4d05df2d3b02f8024a9ddd744（100行）；ObjectEvent.cpp SHA 35b334a195b9fa00157231da8f0e816012f210b6（104行）；ObjectEvent.h SHA 4abdc1c4aa85f918c9c49d860c29d438801377fe（63行）；ObjectMerchant.cpp SHA 4a3554cbe6095e567181fc1eb46383f3e03445a（21行）；Global.cpp SHA 9243d4080a89eda83695944b173e6a761935ee94（145行）；GameSvr.dsp SHA cb3361588bf51159ee47dcdd1f13df39f68119f7（380行）。
- ProcessNPC在每轮顶部检查g_fTerminated，但检查后仍运行脚本列表、ProcessMerchants、ProcessEvents及NPC列表。停止标志在该轮中途置位时，UI线程可以并发执行UnInitializingServer，而NPC线程继续当前轮。
- ProcessMerchants在!g_fInitMerchant分支中遍历g_nNumOfMurchantInfo并读取g_pMerchantInfo[i]，按地图创建CMerchantObject，放入地图对象格及g_xMerchantObjList；随后置g_fInitMerchant=TRUE。每轮之后仍遍历g_xMerchantObjList并执行SearchViewRange/RunRace。Global.cpp仅可见全局初值g_fInitMerchant=FALSE，当前已读的停止函数不清空g_xMerchantObjList、不重置此标志；尚未完成全仓引用穷举，因此“是否另处重置”仍待核验。
- 因此存在一个条件性竞态：若停止时NPC线程已通过本轮终止检查，且尚未完成商人初始化，它可能在ProcessMerchants读取g_pMerchantInfo期间与UI线程delete[] g_pMerchantInfo并发。若商人初始化已完成，后续ProcessMerchants主要访问g_xMerchantObjList和商人对象，不再读取配置数组，但对象列表和地图占位在当前UnInitializingServer中也没有清理。
- `g_fInitMerchant`跨服务重启状态需要专门验证：Global.cpp初始化时设FALSE；ProcessMerchants初始化结束设TRUE；已检查的IDM_STOPSERVICE/UnInitializingServer不复位它，也不清空商人对象列表。若进程不退出而再次Start，可能跳过商人重新创建并沿用旧列表/旧地图引用；尚需全仓确认无其他重置点及地图生命周期后，才可定为确定重启缺陷。
- ProcessEvents遍历g_xEventList，执行活动事件Run；事件关闭后移入g_xEventCloseList，延迟5分钟delete；还维护g_xHolySeizeList，满足条件时清空SeizeList、关闭最多8个关联事件并delete结界信息。ProcessEvents未直接读取g_pMoveMapEventInfo；目前不能把UnInitializingServer释放该配置与ProcessEvents直接关联。
- CEvent::Create将事件加入地图格（可见时）；Close从地图格移除并置m_pMap=NULL；CFireBurnEvent::Run使用m_pMap和m_pOwnObject，随后调用基类Run。事件延迟回收依赖ProcessEvents持续运行；停止服务时ProcessNPC直接return，当前已读停止路径未看到对g_xEventList/g_xEventCloseList/g_xHolySeizeList的统一清理。事件对象和地图/Owner的最终生命周期仍需继续追踪。
- GameSvr.dsp确认ProcessEvents.cpp和ProcessMerchants.cpp均编入GameSvr项目，不是未使用孤立源文件。
- 本轮常规统计不变：495条记录/495唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读；本轮没有将专项读取重复计入常规新增文件数。Android可执行度仍为0%。


## 本轮补充（2026-12-10：事件对象延迟回收、Owner裸指针与停止服务）

- 原始固定提交新增核验：ObjectEngine.cpp SHA 528852b610026b1a718c7427f510c9d2015885a8（3344行，读取事件创建/可见性路径）；ObjectEvent.cpp SHA 35b334a195b9fa00157231da8f0e816012f210b6（104行）；ObjectEvent.h SHA 4abdc1c4aa85f918c9c49d860c29d438801377fe（63行）；ProcessEvents.cpp SHA b93f190dab2ad7f4d05df2d3b02f8024a9ddd744（100行）；ProcessNPC.cpp SHA e24a52ada2fe0b02ff212a46dc7ed2d21708537f（120行）；MainWndProc.cpp SHA 15b96bfb9f8f5eee6b8a8e7a8677d44304b43042（停止/启动与UnInitializingServer范围）。
- 事件创建调用链：CCharObject::MagMakeFireCross创建CFireBurnEvent并加入g_xEventList；MagMakeHolyCurtain创建8个CHolyCurtainEvent并加入同一列表，另创建CHolySeizeInfo加入g_xHolySeizeList。事件对象Create时可把自身插入地图格；Close从地图格移除并置m_pMap=NULL。
- ProcessEvents对关闭事件从g_xEventList摘除并加入g_xEventCloseList，延迟5分钟后才delete。延迟回收期间，玩家/观察者的可见事件记录仍可能保存pEvent地址；ObjectEngine::UpdateVisibleObject在隐藏事件时将该地址编码进RM_HIDEEVENT消息。因此延迟销毁具有保护异步可见性消息引用的作用，不可简单移除延迟期。
- CEvent包含裸指针m_pOwnObject。CFireBurnEvent::Run在事件持续期间调用m_pOwnObject->IsProperTarget；但本轮已检查的CEvent::Close只从地图格移除事件并置m_pMap=NULL，没有清空m_pOwnObject。当前尚未闭合Owner对象销毁时是否会先Close所有者事件、事件剩余时长上限及所有者销毁调用链，故记为待证裸指针生命周期风险，不宣称已确认UAF。
- 停止服务的UnInitializingServer只释放配置数组，不清空g_xEventList、g_xEventCloseList、g_xHolySeizeList、g_xMerchantObjList或g_xNPCObjList；ProcessNPC观察到终止标志后直接return。Start分支只重新调用InitDataInDatabase并启动InitializingServer，当前已核验的Start/Stop代码没有重置g_fInitMerchant，也没有显示重置上述动态对象列表。由于还未完成全仓赋值/清理点穷举，Stop→Start遗留对象/旧地图引用风险继续标为待证。
- g_pMoveMapEventInfo在Handler_CommonDB.cpp::InitMoveMapEventInfo中从TBL_MOVEMAPEVENT加载并由UnInitializingServer释放；本轮检查的ProcessNPC、ProcessEvents、ProcessMerchants、ObjectEngine和Handler_Map没有发现其读取点。不能因此断言全仓无消费者；后续继续查找类型/成员/索引的间接访问。
- 常规审计不变：495记录、495唯一路径；425完整阅读、372理解完成、53待理解、70未完整阅读。本轮新读文件在审计中原已标记read且understood=true，因此没有重复增加常规计数。Android可执行度仍0%。


## 本轮补充（2026-12-10：火墙Owner、玩家下线与对象池）

- 原始源码固定提交继续核验：ObjectPlayer.cpp SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162（3211行，抽读构造及火墙技能调用段）；ObjectMonster.cpp SHA a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874（2492行，抽读幽灵/死亡路径）；ProcessUserHuman.cpp SHA 9fc896a8d16b56caf85c913d4971c69667b1e46a（123行）；UserInfo.cpp SHA 47a1558ae6454acf102d57ade63b22b457fce7d6（1150行，重点910–1000）；StaticArray.h SHA 0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4（对象池模板）；ObjectEngine.h SHA 93a6a31cc18694a03dd99c8defea681f3b96d09d（CCharObject结构）。
- CUserInfo::CloseUserHuman的实际下线步骤：保存玩家坐标/地图/等级经验并保存DB；清空玩家的m_xVisibleObjectList；从地图格移除玩家；将CPlayerObject::m_fIsAlive设FALSE；清理用户物品/魔法数据；最后把CUserInfo::m_bEmpty设TRUE并解锁。此函数没有delete CPlayerObject，也没有关闭玩家创建的火墙事件；因此不能把下线等同于玩家对象立即销毁。
- CPlayerObject由CStaticArray<CPlayerObject>管理，CUserInfo也由CStaticArray<CUserInfo>管理。StaticArray::GetFreeKey扫描IsEmpty()返回空槽，表明这些是可复用对象槽而非每次登录都必须new/delete的独立对象。CPlayerObject::IsEmpty返回m_bEmpty，CUserInfo::IsEmpty返回m_bEmpty。当前已读CloseUserHuman将UserInfo标为空，但没有在该函数中把PlayerObject的m_bEmpty置true；玩家对象槽何时重新标空、重用时如何重置m_pUserInfo/对象字段，仍需沿LoadPlayer/登录初始化继续追踪。
- 火墙技能调用在ObjectPlayer.cpp：`_SKILL_EATTHFIRE`分支计算nHTime后调用MagMakeFireCross；后者创建CFireBurnEvent并将施法者指针保存在m_pOwnObject。CFireBurnEvent::Run在每次有效tick通过Owner执行IsProperTarget。当前证据证明事件Owner依赖持续有效的对象身份，但玩家下线只把其从地图移除/标记非存活，并未在本函数解除Owner；对象池复用可能带来旧事件绑定到被复用对象的风险，具体需核验PlayerObject槽的回收/重置和事件最大持续时间后定级。
- ProcessMonster对幽灵怪物超过3分钟时delete并从刷新组列表摘除；在当前函数该删除路径前没有看到对以怪物为Owner的事件做统一Close/Owner解除。是否会触发有效事件超过怪物生命周期，需以事件持续时间配置进一步确认，故仍标记为条件性风险。
- 常规审计计数未变：495记录/唯一路径，425完整阅读、372理解完成、53待理解、70未完整阅读；本轮是对已读文件的跨文件深入核验，没有增加文件计数。Android可执行度仍0%。


## 本轮补充（2026-12-10：玩家对象池回收路径完成全GameSvr静态扫描）

- 对固定提交`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`的GameSvr全部C++源文件及头文件逐一fetch并扫描`m_bEmpty`赋值、`g_xPlayerObjectArr`、`GetFreeKey()`引用。关键证据：Global.cpp SHA 9243d4080a89eda83695944b173e6a761935ee94定义`g_xPlayerObjectArr(10000)`；ObjectPlayer.cpp SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162的构造函数将`m_bEmpty=true`；ProcessLogin.cpp SHA 48460959b4948773e3a59564ca1fc00519392bcf在LoadPlayer两个入口把空槽取出并设`m_bEmpty=false`；UserInfo.cpp SHA 47a1558ae6454acf102d57ade63b22b457fce7d6的CloseUserHuman只设置`CUserInfo::m_bEmpty=true`，没有恢复PlayerObject槽标志。
- 本轮扫描覆盖GameSvr全部CPP与头文件（包括ObjectPlayer、ObjectEngine、ProcessLogin、ProcessUserHuman、GateInfo、SockMsg_GateComm等）；在这些文件中，PlayerObject的`m_bEmpty=true`仅见于对象构造初始化，运行期分配点只见LoadPlayer两处设FALSE，没有找到运行期重新设TRUE的回收路径。CStaticArray由Global.cpp静态构造10000个对象；GetFreeKey只返回IsEmpty()为真的槽位，否则返回-1。因此可确认：在当前GameSvr源码路径中，玩家对象槽下线后不归还；每个曾分配的槽位会持续占用，累计达到10000个不同槽位后后续LoadPlayer无法取得索引。这里是静态代码闭环，不是压测复现。
- 更精确边界：CloseUserHuman把CUserInfo槽标空，但没有把其PlayerObject槽标空；CPlayerObject对象是静态数组成员，不会在玩家下线时delete。其`m_pUserInfo`仍保留旧UserInfo地址，直到同槽再次被LoadPlayer写入，但由于PlayerObject槽未归还，正常路径也不会再复用它。这进一步支持对象池槽位泄漏结论。
- 本轮常规统计不变：495条记录、495唯一路径；425完整阅读、372理解完成、53待理解、70未完整阅读。Android可执行度仍0%。


## 本轮补充（2026-12-10：固定数组游标越界与事件Owner会话复用链）

- 新核验`LegendOfMir2_Server/Def/StaticArray.h` SHA `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4`：`GetFreeKey()`在找到空槽时无条件`m_nCursor++`；回绕扫描从0循环到`m_nCursor`，但没有将上界限制在`m_nSize`，也没有把游标模容量回绕。游标达到容量后，只要一次回绕搜索成功分配空槽，就会增至容量以上；后续在所有有效槽位都占用时，回绕循环会访问`m_pElements[m_nSize]`等越界位置。此为静态可证的边界缺陷，尚未运行时复现。
- 该通用数组同时用于`g_xUserInfoArr(10000)`与`g_xPlayerObjectArr(10000)`。GateInfo.cpp SHA `b03512a96b5e6e0f41c02bb3a561a2993d06689e`的`OpenNewUser()`从UserInfo数组取空槽并设`m_bEmpty=false`；UserInfo.cpp SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`的`CloseUserHuman()`最后设`m_bEmpty=true`，因此UserInfo确实存在回收和后续复用，能触发游标回绕路径。PlayerObject则前轮已确认运行期不归还槽位。
- 火墙Owner链进一步闭合但需按条件定性：ObjectEvent.cpp SHA `35b334a195b9fa00157231da8f0e816012f210b6`的`CFireBurnEvent::Create`保存`m_pOwnObject=pCharObject`；Run每隔约3秒扫描目标并调用Owner的`IsProperTarget`，然后将Owner作为消息来源传给目标的`AddProcess`。ObjectPlayer.cpp SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`的`CPlayerObject::IsProperTarget`直接解引用`m_pUserInfo->GetAttackMode()`。GateInfo::OpenNewUser会复用`CUserInfo`静态数组槽；旧PlayerObject不会被删除，且CloseUserHuman没有清空其`m_pUserInfo`。因此若玩家在火墙事件有效期间下线，且同一个UserInfo槽被新会话复用，旧事件Owner仍可能通过旧PlayerObject访问已被新会话重置/复用的UserInfo内容，构成会话身份串扰风险。是否能实际触发取决于火墙事件有效时间与会话复用时序；技能持续时间字段来自Magic配置表，本轮未取得真实配置值，故不声称已动态复现。
- 已纠正先前过宽表述：没有证据证明怪物通过`MagMakeFireCross`创建火墙；当前找到的调用在`ObjectPlayer.cpp`的玩家技能分支。怪物ghost 3分钟后delete与该火墙Owner路径不能直接合并成悬空指针结论。
- 常规统计仍为495条/495唯一路径、425完整阅读、372理解完成、53待理解、70未完整阅读；本轮为既有文件跨模块深入分析，不增加常规文件计数。Android可执行度仍0%。


## 本轮补充（2026-12-10：商人对象列表与事件列表的Stop→Start生命周期扫描）

- 对固定提交`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`的GameSvr全部CPP/H扫描`g_xMerchantObjList`、`g_fInitMerchant`、`g_xEventCloseList`、`g_xHolySeizeList`引用。结果：`g_fInitMerchant`只在Global.cpp初始化FALSE、ProcessMerchants.cpp首次创建完商人后设TRUE；在GameSvr全文件扫描中未找到再次复位FALSE的位置。`UnInitializingServer()`释放`g_pMerchantInfo`，但不清空商人对象列表、不delete商人对象、不复位初始化标志。Stop→Start会重新加载MerchantInfo，但`g_fInitMerchant`仍为TRUE，ProcessMerchants不会重新创建商人；旧商人对象保留并继续在地图/列表中运行，可能引用旧配置索引。此为静态可证的重启状态残留路径，是否造成具体越界取决于新旧商人配置规模和索引内容。
- `g_xEventCloseList`只在ProcessEvents.cpp将关闭事件入列、延迟5分钟delete后摘链；`g_xHolySeizeList`只在ObjectEngine.cpp创建结界信息入列、ProcessEvents.cpp检测结束条件后清理结界事件并delete结界对象。GameSvr其余文件扫描未发现Stop/UnInitializingServer统一清空这些列表的路径。`g_xEventList`活动事件也没有在UnInitializingServer中清理。ProcessNPC线程收到g_fTerminated后直接return，因此不会在停止后继续执行ProcessEvents做延迟清理。结论：停止服务并不等于这些动态事件对象被销毁；Start重新启动NPC线程后会继续处理旧列表内容。
- 商人初始化的时序边界：ProcessNPC每轮先调用ProcessMerchants再调用ProcessEvents；其退出判断在循环最前面。若Stop标志在一轮执行期间设置，该轮可能已经进入ProcessMerchants/ProcessEvents，之后才退出；若在循环判断前观察到终止标志，则不再处理旧事件。未见Stop路径等待NPC线程join，因此重启线程与旧线程退出/列表读写可能存在竞态；尚未运行复现，不扩展成确定的数据竞争结论。
- 常规统计未变化：495条记录、495唯一路径；425完整阅读、372理解完成、53待理解、70未完整阅读。本轮新增跨文件生命周期分析，不增加常规文件阅读计数。Android可执行度仍0%。


## 本轮补充（2026-12-10：Gate断线IOCP完成路径绕过正常玩家下线清理）

- 核验`SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`（246行）：`ServerWorkerThread`在`GetQueuedCompletionStatus`得到`dwBytesTransferred==0`时，遍历`g_xUserInfoList`查找`m_pGateInfo==pGateInfo`的会话；只对UserInfo加锁后将`m_bEmpty=true`，若有PlayerObject则直接从地图格移除；随后从`g_xUserInfoList`摘链、更新状态栏，关闭Gate socket、从Gate列表摘链并delete GateInfo。
- 对比`UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`的`CUserInfo::CloseUserHuman()`：正常下线会保存角色位置/地图/等级/经验并调用SaveHumanToDB；清理PlayerObject可见对象、地图占位、alive状态；逐项删除用户物品、通用物品、魔法记录；调用CloseAccount；最后才把UserInfo设为空。Gate零字节分支未调用该函数，也未执行上述大部分步骤。
- 对比`ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`：服务停止时只遍历当时仍在`g_xUserInfoList`中的用户调用CloseUserHuman并摘链。Gate断线分支已经把会话从该列表摘除，因此后续ProcessUserHuman停止清理也无法再处理这些会话。由此确认存在一条绕过正常下线清理、同时使其逃过停止兜底清理的代码路径。对角色数据是否丢失、会话数组内物品/魔法记录是否残留，需继续追踪Gate的GM_CLOSE消息和登录恢复逻辑，不能把所有字段都直接定性为泄漏。
- `GM_CLOSE`是另一条消息路径：IOCP解析消息后将UserInfo设为LOGOFF并加入`g_xLoginOutUserInfo`，再发送CloseOpenedUser回Gate；当前已读范围尚未追踪`g_xLoginOutUserInfo`的完整消费者。因此需要区分Gate TCP断开零字节路径与协议级GM_CLOSE路径，二者不能混为一谈。
- 另一个待核风险：零字节路径立即delete GateInfo，而CGateInfo内嵌OVERLAPPED接收/发送结构，可能仍有另一个方向的异步I/O完成包待处理。需要检查WSASend outstanding状态、取消完成包和IOCP关联键的后续消费后才能定性；当前只记录为待证，不报告为已确认UAF。
- 常规统计保持：495条记录、495唯一路径；425完整阅读、372理解完成、53待理解、70未完整阅读。本轮为既有大文件/跨文件专项分析，不增加常规完整阅读数。Android可执行度仍0%。


## 本轮补充（2026-12-10：Gate断线清理队列消费者闭环核验）

- 本轮继续读取并交叉核验固定源码提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`：
  - `SockMsg_GateComm.cpp` SHA `3c46eec7ac51ca2f863e1ecccc36e2fa2b0dfb8b`，重点第88–128行；
  - `ProcessLogin.cpp` SHA `48460959b4948773e3a59564ca1fc00519392bcf`，第223–289行；
  - `ProcessUserHuman.cpp` SHA `9fc896a8d16b56caf85c913d4971c69667b1e46a`，第65–118行；
  - `UserInfo.cpp` SHA `47a1558ae6454acf102d57ade63b22b457fce7d6`，第910–1025行。
- 重要修正：协议级 `GM_CLOSE` 并非没有正常清理消费者。IOCP消息分派在 `SockMsg_GateComm.cpp` 的GM_CLOSE分支将UserInfo模式设为 `USERMODE_LOGOFF` 并加入 `g_xLoginOutUserInfo`；`ProcessLogin.cpp::ProcessLogin` 的第223–289行消费该队列，在 `USERMODE_LOGOFF` 分支调用 `CloseUserHuman()` 并从队列摘除。因此协议级GM_CLOSE确实会进入正常下线清理。
- Gate TCP断开零字节路径则不同：`ServerWorkerThread` 第92行进入断开分支，第105行仅将 `m_bEmpty=true`，第115行从 `g_xUserInfoList`摘除；未将该会话加入 `g_xLoginOutUserInfo`，也没有调用 `CloseUserHuman()`。所以“GM_CLOSE清理路径存在”不能用来否定“异常TCP断线绕过清理”的结论。
- `ProcessUserHuman.cpp` 第65–77行的服务停止兜底只遍历当时仍在 `g_xUserInfoList` 的会话并调用 `CloseUserHuman()`。异常断线分支已先摘除会话，因此该停止兜底无法再处理它。
- `CloseUserHuman()` 第910–1025行实际保存角色数据（第935行）、清理可见对象/地图状态/物品/通用物品/魔法记录、关闭账号（第1021行），最后将UserInfo槽标空（第1023行）。零字节断线分支跳过这些步骤。静态代码足以确认清理流程差异；角色数据最终是否丢失仍取决于断线前是否已另有保存/DB请求，不能仅凭该分支断言每次必然丢档。
- 新增并列出的并发窗口：零字节分支在第105行设置 `m_bEmpty=true` 后立即Unlock（第106行），但直到第115行才从用户运行列表摘除，且没有执行CloseUserHuman的数据清理。由于 `OpenNewUser()`通过UserInfo静态数组的GetFreeKey复用空槽，另一Gate可能在该时间窗分配并重置同一UserInfo槽；旧断线处理仍持有该对象指针并继续读取其PlayerObject/列表状态。是否发生实际交错取决于线程时序，当前定性为可达的并发复用风险，尚未动态复现。
- `ProcessUserHuman.cpp` 第103–114行遍历 `g_xGateList` 时，推进语句却调用 `g_xUserInfoList.GetNext(pListNode)`。由于两个列表节点实现是否完全同构、GetNext是否只依赖节点本身仍需检查列表模板，暂列为可疑的跨列表游标调用，不提升为确定缺陷。
- GateInfo删除与另一方向未完成WSASend/IOCP完成包之间的生命周期关系仍未闭合；本轮没有足够证据认定UAF。
- 本轮为已读文件的深入交叉核验，常规审计计数不变：495条记录/495唯一路径；425完整阅读、372理解完成、53已读待理解、70未完整阅读。Android独立复刻可执行度仍为0%。
