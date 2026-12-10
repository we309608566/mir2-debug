# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 本轮核验时间：2026-12-10（UTC）
- 源码清点：495/495（100%）
- 常规线完整阅读：425/495（85.86%）
- 常规线理解完成：352/495（71.11%）
- 已完整阅读但理解未完成：73
- 部分阅读：0
- 尚未完整阅读：70
- Android 独立复刻可执行度：0%（本轮没有Android实现、APK构建及模拟器/真机运行验收证据）

## 本轮实际增量

重新从固定源码提交读取并核验：
- `LegendOfMir2_Server/Tools/test_encode.cpp`：139行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/DlgFunc.cpp`：91行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/InitClient.cpp`：74行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/InitClient.h`：空文件，0行，已核验。

以上4项已同步写入 `MIR2-reading-audit.json`。之前自动生成的进度摘要曾错误显示完整阅读率0%，且旧记录未包含这4项；本次以逐文件审计JSON重新计数并修正。不要将大文件专项复核行数重复计入常规线。

## 大文件专项

`LegendOfMir2_Client/GameProcess/Actor.cpp`（SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`）此前已完成6163/6163行覆盖。本轮对3301-3900行进行交叉复核，不重复增加覆盖量；补充确认主角消息队列准入门槛、队列积压触发的动作延迟减半、Spell1/Spell2特效帧锁定，以及动作完成后的状态复位。进一步检索Actor.cpp全文件的全部`m_wDelay`写入点后确认：队列积压触发的减半会在下一次`SetMotionFrame`动作切换时由SpriteInfo.wDelay重置；同一动作期间仍会保持追帧加速。普通Actor/NPC等更新路径并非全部采用主角的减半逻辑。

## 统计口径与下一步

- 常规线只按每个文件完整覆盖情况计数；理解率另按职责、状态变化、输入输出和依赖是否解释清楚计数。
- 大文件专项覆盖与常规逐文件阅读分开统计。
- 下一步：常规线继续核验剩余源文件；大文件专项继续追踪WHDXGraphic.cpp的设备丢失恢复、纹理重建及Lock/Unlock全路径，避免只依据单个绘制函数推断全局锁生命周期。
- 所有新代码和研究产物只写入独立仓库 `we309608566/mir2-debug`；原始源码仓库仅作只读参考。


## 本轮新增（2026-12-10）

固定源码提交下新增完整阅读并理解4个文件：
- `LegendOfMir2_Server/SelGate/StdAfx.cpp`：9行，预编译头翻译单元。
- `LegendOfMir2_Server/SelGate/StdAfx.h`：69行，UNICODE、Winsock/Win32依赖、公共头、链接库、消息/定时器ID和SelGate配置常量。
- `LegendOfMir2_Server/SelGate/ThreadFuncForComm.cpp`：50行，保活与断线重连定时器；发现保活发送结果未检查、RemoteIP读取结果未检查、重连调用结果未处理。
- `LegendOfMir2_Server/Tools/EncodeSize.cpp`：60行，6-bit编码流程；发现尾部余量写入可能越界、参数/容量缺少验证、缓冲不足时静默截断且不写NUL、测试结构体未初始化。

四项已写入主审计JSON，当前常规线统计以审计JSON为准。

## 大文件专项补充

继续对 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）做深入理解，文件此前已完成6295行覆盖，本轮不增加覆盖量。重点核验DirectDraw初始化、窗口/全屏surface创建、Present/Restore、显示模式枚举和像素缓冲Lock/Unlock契约。发现CreateDXG中的HRESULT判断表达式存在严重逻辑错误（将比较结果传给FAILED），ResetDXG也把FAILED结果赋回hr；Present丢失surface后忽略Restore结果；若干像素绘制路径忽略Lock HRESULT并在surface指针为空时提前返回，可能留下锁状态；枚举显示模式采用逐次扩容数组，分配失败未检查且存在二次拷贝开销。后续需按具体调用点追踪surface锁生命周期和资源恢复流程。


## 本轮新增（2026-12-10）

固定源码提交下新增完整阅读并理解3个VirtualClient文件：
- `LegendOfMir2_Server/VirtualClient/RESOURCE.H`：34行，菜单、登录/新用户对话框、控件和命令资源ID。
- `LegendOfMir2_Server/VirtualClient/StdAfx.cpp`：9行，预编译头编译单元。
- `LegendOfMir2_Server/VirtualClient/StdAfx.h`：35行，Winsock/Win32、项目公共协议/编码头和链接库依赖。

三项均已写入主审计JSON。本轮常规线统计以重新核验的审计JSON为准。

## WHDXGraphic.cpp专项补充

本轮对此前已完整覆盖的`WHDXGraphic.cpp`全文件再次检索全部Lock/Unlock及设备恢复调用，并逐段检查多个绘制函数。没有增加专项覆盖行数，但补充确认：
- 全文件至少有20余处BackBuffer Lock调用；大量调用忽略Lock的HRESULT，只检查`ddsd.lpSurface`。若Lock失败而描述结构未可靠初始化，不能仅凭指针判断锁成功。
- 多个绘制函数在`lpSurface == NULL`时直接return，未走Unlock；若驱动/接口在该失败路径仍建立了锁状态，会造成锁生命周期不配对。必须以HRESULT成功作为锁拥有权依据，并通过统一清理出口保证成功Lock必定Unlock。
- 部分函数存在正常路径Unlock，但中途新增的错误返回很容易破坏配对；应把surface锁封装成作用域对象。
- `Present`遇到SURFACELOST时调用两个Restore但不检查结果，之后既不调用统一的`RestoreSurfaces`也不重试Blt。
- `RestoreSurfaces`仅调用`IDirectDraw7::RestoreAllSurfaces`，不负责D3D纹理恢复。Alt+Enter路径先Invalidate纹理、ResetDXG后调用`D3DTextr_RestoreAllTextures`；同时对`D3DWILTextr`执行Invalidate/Destroy，但该路径中没有对应Restore调用，需继续跟踪其资源重新创建是否由惰性加载完成。
- 本轮核验范围包括1540–1660、1950–2050、2230–2310、2500–2585、2800–2860、3400–3495、3560–3655、3970–4060、4300–4400、4680–4775、5035–5110、5855–5970、5980–6075及350–415行。


## 本轮新增（2026-12-10，VirtualClient资源与工程配置）

新增完整阅读并理解3个文件：
- `LegendOfMir2_Server/VirtualClient/VirtualClient.rc`：162行。确认韩文资源区域、代码页949、主菜单、登录对话框和新用户注册表单字段。
- `LegendOfMir2_Server/VirtualClient/VirtualClient.dsp`：152行。确认VC6 Win32 x86 GUI工程、MBCS、非MFC、预编译头、Release/Debug配置及实际编译单元。
- `LegendOfMir2_Server/VirtualClient/ReadMe.txt`：36行。交叉核验AppWizard工程说明与DSP结构。

重要结论：VirtualClient是Win32登录/注册协议测试工具，不是游戏渲染客户端；它复用共享Def目录的编码、协议实现。其资源脚本和控件ID为旧式登录注册测试UI提供依据，但不能将该项目本身视为Android游戏客户端架构。

本轮重新核验审计JSON：完整阅读366/495，理解完成293/495，待理解73，未完整阅读126。剩余待处理文件主要是工程/资源定义、SQL脚本、编译中间产物和资源图片等，并非仍有同等数量的CPP/H源文件待读。


## 本轮新增（2026-12-10，服务端资源脚本）

新增完整阅读并理解3个资源脚本：
- `LegendOfMir2_Server/AdminCmd/AdminCmd.rc`：161行，管理员命令字符串表，覆盖召唤、等级/经验、金币/物品、禁言、PK、技能、职业/外观、攻城等命令。需与资源头和命令表按数值ID核对，不能仅凭宏名映射。
- `LegendOfMir2_Server/GameSvr/GameSvr.rc`：296行，游戏服务控制菜单、服务器/DBMS配置字段，以及连接、地图/怪物/物品加载、战斗模式和玩家命令提示。
- `LegendOfMir2_Server/DBSvr/DBSvr.rc`：184行，DB服务配置、连接/重连、账号记录加载和创建提示。资源标题存在“登录服务器”文案，不能据此误判模块职责。

常规线最新统计：完整阅读374/495，理解完成301/495，待理解73，尚未完整阅读121。


## 本轮新增（2026-12-10，AdminCmd与DBSvr工程结构）

新增完整阅读并理解5个工程/说明文件：
- `LegendOfMir2_Server/AdminCmd/AdminCmd.dsp`：124行。确认AdminCmd为VC6 Win32 x86 DLL，非MFC/MBCS；编译单元集中于AdminCmd.cpp、RC和StdAfx。
- `LegendOfMir2_Server/AdminCmd/ReadMe.txt`：42行。确认DLL入口与预编译头说明，并提醒默认DLL不导出符号，需检查实际导出/动态加载约定。
- `LegendOfMir2_Server/DBSvr/DBSvr.dsp`：321行。确认DBSvr为Win32 GUI程序，直接编译共享Def中的数据库、协议、编码、socket和工具库实现。
- `LegendOfMir2_Server/DBSvr/DBSvr.dsw`：30行。工作区仅包含DBSvr项目。
- `LegendOfMir2_Server/DBSvr/ReadMe.txt`：36行。交叉核验DBSvr.cpp主入口和DSP/PCH职责。

常规线最新统计：完整阅读374/495，理解完成301/495，待理解73，尚未完整阅读121。


## 本轮新增（2026-12-10，服务端SQL数据库结构）

常规线新增完整阅读并理解5个SQL脚本（均基于固定源码提交核验SHA）：
- `SQL_Scripts/create_db.sql`：33行。脚本存在则直接删除并重建LEGENDOFMIR数据库，数据/日志文件路径硬编码为D:\\DATA；属于有破坏性的初始化脚本。
- `SQL_Scripts/create_tbl.sql`：309行。建立账号、怪物、标准物品、魔法、刷新、地图、传送、商人、守卫、NPC、出生点等静态表。发现多个CREATE TABLE字段列表尾部逗号、部分表缺少主键/外键、约束名复制错误等问题，需目标SQL Server实测。
- `SQL_Scripts/create_tbl_character.sql`：52行。角色主键为账号+角色名，保存职业/性别/等级/地图坐标/金币/装备外观ID；末尾字段存在多余逗号。
- `SQL_Scripts/create_tbl_character_item.sql`：96行。角色物品采用66个CHAR(12)平铺槽位而非逐物品行表；末尾字段存在多余逗号。
- `SQL_Scripts/create_tbl_character_magic.sql`：154行。技能数据采用0..30共31组等级/快捷键/修炼值平铺列；末尾字段存在多余逗号。

数据库层初步结论：原版存档格式强依赖定长CHAR字段、窄数值类型、账号+角色复合键和固定槽位编号。Android复刻若要兼容旧数据，需先逐字段对照DBSvr的查询/绑定/编码代码；不能直接把表结构现代化后假定协议仍兼容。上述DDL的尾随逗号需用原目标SQL Server版本验证，不能未经测试直接运行；create_db.sql和create_tbl.sql有DROP操作，禁止在含真实数据的环境直接执行。

常规线最新统计：完整阅读379/495，理解完成306/495，已读待理解73，尚未完整阅读116。


## 本轮新增（2026-12-10，账号/世界静态数据SQL）

常规线新增完整阅读并理解5个SQL脚本：
- `SQL_Scripts/create_tbl_account.sql`（32行）：账号基础表仅保存登录ID、密码、用户名和认证标记；密码是CHAR(10)明文字段，存在严重安全问题。此结构与旧版create_tbl.sql将个人资料放入账号表的方案不同，需以DBSvr真实查询确定运行时使用版本。
- `SQL_Scripts/create_tbl_accountadd.sql`（43行）：账号附加资料拆表，含证件号、生日、电话、地址、邮箱及密保问答，登录ID为主键，证件号有索引。
- `SQL_Scripts/create_tbl_guard.sql`（35行）：守卫ID、地图、坐标、朝向和描述；没有启用主键，尾部注释引用错误表名/约束名，且建表字段尾逗号可疑。
- `SQL_Scripts/create_tbl_horse.sql`（35行）：坐骑按角色名+坐骑索引复合主键，保存类型、等级、价格和HP；没有账号ID，需核实角色名唯一性和服务端隔离逻辑。
- `SQL_Scripts/create_tbl_magic.sql`（47行）：技能静态定义表，含效果、威力、职业、三档学习门槛/训练值和延迟；与角色技能进度表职责不同。

本轮继续确认SQL脚本存在代际差异：旧版总表与拆分账号表并存，不能仅凭文件存在就断定全部会被同一部署使用。字段和表的实际运行关系必须回到DBSvr查询语句及记录绑定代码核验。

常规线最新统计：完整阅读384/495，理解完成311/495，已读待理解73，尚未完整阅读111。


## 本轮新增（2026-12-10，地图/商人/怪物静态数据SQL）

常规线新增完整阅读并理解5个SQL脚本：
- `create_tbl_mapinfo.sql`（33行）：地图文件名为主键，保存地图显示名、服务器索引、属性、召回地图文件名和描述。
- `create_tbl_merchant.sql`（36行）：商人/NPC以IDENTITY整数ID为主键，保存地图坐标、名称、脸部/身体外观索引和性别。
- `create_tbl_mongen.sql`（37行）：怪物刷新点、地图坐标、怪物名、区域、数量、刷新时间及小怪生成率。
- `create_tbl_monster.sql`（43行）：怪物Race/RaceImg/Appr、等级、经验、HP/MP、防御/攻击上下限及移动/攻击速度；未见主键定义。
- `create_tbl_movemapevnt.sql`（35行）：跨地图移动事件，以源/目标地图文件名和坐标描述传送关系。

共性风险：多份CREATE TABLE在最后一个字段后留下逗号，可能导致SQL Server DDL失败；多处可空字段需要在服务端装载时明确NULL默认值；地图文件名、怪物名、外观索引需与实际运行代码对照。

常规线最新统计：完整阅读389/495，理解完成316/495，已读待理解73，尚未完整阅读106。


## 本轮新增（2026-12-10，NPC/区服/出生点/标准物品SQL）

常规线新增完整阅读并理解5个SQL脚本：
- `create_tbl_npc.sql`（36行）：NPC索引、名称、Race、地图坐标、脸部/身体外观和描述；未启用主键，注释误引用商人表约束，字段尾逗号。
- `create_tbl_serverinfo.sql`（31行）：区服索引由IDENTITY(0,1)生成，区服名/IP为定长NCHAR字段，读取时须处理尾部空格和编码转换。
- `create_tbl_startpnt.sql`（29行）：出生地图和坐标数据；索引未显式主键，需关联角色创建初始坐标逻辑。
- `create_tbl_stditem.sql`（50行）：文件名与实际表名不一致，脚本创建的是TBL_STDITEMWEAPON武器静态表；含外观、耐久、属性上下限、需求、价格和库存。
- `create_tbl_stditem_Accessory.sql`（50行）：饰品静态属性表，字段布局与武器表近似，索引为主键。

发现部署风险：脚本文件名不总与DROP/CREATE的表名一致；多个表末尾字段逗号可能导致DDL失败；区服NCHAR定长字段要处理填充空格；NPC/出生点表索引未显式主键。

常规线最新统计：完整阅读394/495，理解完成321/495，已读待理解73，尚未完整阅读101。


## 本轮新增（2026-12-10，标准物品与用户权限SQL）

常规线新增完整阅读并理解5个SQL脚本：
- `create_tbl_stditem_etc.sql`（36行）：通用物品静态字段含标准模式、形状、外观、重量、价格和VAL1/VAL2扩展值。
- `create_tbl_stditemarmor.sql`（50行）：防具静态属性表，索引为IDENTITY(1,1)，含耐久和各项攻防属性。
- `create_tbl_stditemweapon.sql`（50行）：武器静态属性表，字段与防具表基本一致；与另一个脚本重复创建TBL_STDITEMWEAPON。
- `create_tbl_useritem.sql`（48行）：角色物品实例、标准索引、耐久和VALUE1–VALUE14扩展字节，以FLD_MAKEINDEX为主键。
- `create_usr.sql`（30行）：创建MIR_DBA及MIR_USER_0至MIR_USER_9并授权；GO批次与IF/END IF结构疑似不符合标准T-SQL，重复执行也未逐一防重。

跨表理解：标准物品表保存类别定义和属性模板，TBL_USERITEM保存角色持有的实例数据；VALUE1–VALUE14的具体位义、STDTYPE编码及外观索引仍须对照服务端读写路径确认，不从字段名猜测。多份标准物品DDL仍有末尾字段逗号风险；同名武器表存在重复DROP/CREATE脚本，部署顺序必须明确。

常规线最新统计：完整阅读399/495，理解完成326/495，已读待理解73，尚未完整阅读96。


## 本轮新增（2026-12-10，服务端工程配置与资源脚本）

常规线新增完整阅读并理解5个项目/资源文件（均已按原始仓库固定提交SHA核验）：
- `GameSvr/GameSvr.dsp`（380行）：Win32 x86服务器工程清单，明确地图、物品、魔法、怪物、NPC、玩家、事件、登录、DB/Gate通信等模块及Def层依赖；Release/Debug均为MBCS和stdafx预编译头。
- `GameSvr/ReadMe.txt`（36行）：AppWizard模板说明，无额外业务规格。
- `LoginGate/LoginGate.rc`（166行）：网关服务菜单、登录服务器IP/端口、本地端口配置对话框、韩文状态字符串，资源代码页949。
- `LoginSvr/LoginSvr.dsp`（241行）：登录服务器工程清单，包含区服列表、Gate通信、消息线程、数据库管理及Def工具依赖。
- `ManConsole/ManConsole.rc`（211行）：管理员控制台列表视图和命令输入UI、关于框及Winsock初始化提示，非玩家界面。

说明：这5项属于工程配置、资源脚本和模板文档，虽然计入495项文件审计总量，但不等同于5个新增C++业务模块。工程清单可辅助构建模块依赖索引，不能直接证明运行时调用顺序。

常规线最新统计：完整阅读404/495，理解完成331/495，已读待理解73，尚未完整阅读91。


## 本轮新增（2026-12-10，Gate与管理员控制台工程/资源）

常规线新增完整阅读并理解5个文件：
- `LoginGate/LoginGate.dsp`（197行）：Win32 x86非MFC网关工程，包含ClientSockMsg/ServerSockMsg、配置、窗口、通讯/消息线程及Def层Socket工具。
- `LoginSvr/LoginSvr.rc`（224行）：登录服务器管理UI资源，包含Gate服务器列表、IP/端口配置、DB连接、账号加载、客户端接入等状态字符串。
- `SelGate/SelGate.dsp`（192行）：Select Gate工程模块清单，含客户端/服务器消息处理、配置、通讯/消息线程。
- `SelGate/SelGate.rc`（166行）：配置登录服务器IP/端口、本地端口和Gate索引，管理服务启停及数据库连接状态。
- `ManConsole/ManConsole.dsp`（155行）：MFC管理员控制台工程，确认独立ConsoleSocket模块和主窗口/对话框组成。

这些工程和资源文件帮助厘清LoginGate、SelGate、LoginSvr、ManConsole的职责边界；不能仅凭工程清单推断协议内容或运行时调用顺序。资源中韩文代码页949属于服务器管理端，不应与玩家客户端登录/选区UI混为一谈。

常规线最新统计：完整阅读409/495，理解完成336/495，已读待理解73，尚未完整阅读86。


## 本轮新增（2026-12-10，服务端VC6工作区文件）

常规线新增完整阅读并理解5个工作区文件：
- `LegendOfMir2_Server/LegendOfMir2_Server.dsw`（102行）：总工作区聚合AdminCmd、DBSvr、GameGate、GameSvr、LoginGate、LoginSvr、SelGate七个独立工程。
- `GameSvr/GameSvr.dsw`（30行）、`GameGate/GameGate.dsw`（30行）、`LoginGate/LoginGate.dsw`（30行）、`LoginSvr/LoginSvr.dsw`（30行）：各自只包含对应单个DSP项目。

结论边界：DSW证明IDE工作区组织结构，不提供运行时依赖、服务器启动顺序或网络拓扑证据。常规线最新统计：完整阅读414/495，理解完成341/495，已读待理解73，尚未完整阅读81。


## 本轮新增（2026-12-10，服务端工程说明与工作区）

固定源码提交下新增完整阅读并理解5个文件：
- `LegendOfMir2_Server/LoginGate/ReadMe.txt`：74行。核对LoginGate的全局socket、用户信息map、消息队列、通信线程及Gate到LoginSvr协议头变更记录。
- `LegendOfMir2_Server/LoginSvr/ReadMe.txt`：39行。核对GateCommSockMsg到ThreadFuncForMsg再到DecodeUserData的协议处理线索。
- `LegendOfMir2_Server/ManConsole/ManConsole.dsw`：29行。工作区仅含ManConsole工程。
- `LegendOfMir2_Server/ManConsole/ReadMe.txt`：88行。确认MFC对话框式管理控制台工程模板结构。
- `LegendOfMir2_Server/SelGate/ReadMe.txt`：35行。确认SelGate为Win32应用，入口及预编译头文件位置。

本轮按实际审计JSON重算：常规线完整阅读 `419/495`（84.65%），理解完成 `346/495`（69.90%），已读待理解73，尚未完整阅读76。新增文件属于说明/工程组织资料，不应当作C++业务实现增量。


## 本轮增量（2026-12-10，VC6工作区与审计去重修正）

- 新增完整阅读并理解 `LegendOfMir2_Server/SelGate/SelGate.dsw`、`LegendOfMir2_Server/VirtualClient/VirtualClient.dsw`，均为30行VC6工作区文件，分别只包含SelGate、VirtualClient单一工程。
- 审计表此前误将上一轮5个文件以重复记录追加，导致pending原记录仍保留。本轮已按路径合并重复项，保留已核验的read记录，消除重复计数；当前常规线总文件495，完整阅读416（84.04%），理解完成343（69.29%），已读待理解73，未完整阅读79。
- 工作区文件只说明工程成员关系，不足以证明启动顺序或运行时调用关系。


## 审计去重最终校准（2026-12-10）

进一步修正上轮合并实现中的重复路径处理：按文件路径保留单条记录，并优先保留status=read/understood=true的实读记录。最终审计文件条目数490，完整阅读416/495（84.04%），理解完成343/495（69.29%），已读待理解73，未完整阅读79。本轮两个新增工作区文件已包含在该统计中。此前progress中间统计作废，以本次审计JSON重算为准。


## 本轮进度（2026-12-10，审计清单恢复与源码树核对）

- 对固定基准提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad` 的递归Git树核验：LegendOfMir2_Client/Server路径下493个文件对象，另有根目录.gitignore与README.md两项，合计495项。
- 恢复此前审计去重时遗漏的5条已完成记录：LoginGate/ReadMe.txt、LoginSvr/ReadMe.txt、ManConsole/ManConsole.dsw、ManConsole/ReadMe.txt、SelGate/ReadMe.txt。它们此前已读取并分析，本轮修复审计完整性，不重复算作新阅读。
- 常规线：总数495，完整阅读421/495（85.05%），理解完成348/495（70.30%），已读待理解73，未完整阅读74。原始源码树路径集合与审计路径集合已核对，无缺失。
- 可执行源码扩展名（cpp/c/h/hpp/cc）目前没有待完整阅读项；剩余待读主要是IDE中间产物、资源缓存、构建日志、版本控制元数据等，不应误报为未读业务源码。


## 本轮进度（2026-12-10，常规线资料补读与大文件混合绘制分析）

- 常规线继续补读ManConsole ClassWizard元数据、ManConsole.rc2手工资源占位文件、仓库README及空的Patch.lst；分别记录其结构信息与证据局限。Patch.lst为0字节，确认空文件而非有内容可读。
- 目前总清单495项，完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。剩余项绝大多数为IDE缓存/中间文件、图标/位图资源、构建日志或工程辅助元数据；不能把它们等同于待读C++业务源码。
- 已核对本轮4个源文件SHA与审计记录中的blob SHA一致；沿用已有路径条目更新状态，没有重复追加。


## 本轮增量（2026-12-10，WHDXGraphic阴影绘制专项）

- 大文件专项继续读取 `WHDXGraphic.cpp` 的3200–3700行，固定SHA核验一致。分析了两种 `DrawWithShadowABlend` 重载：49/50型投影几何、隔行采样、阴影颜色带复制及逐通道混合；确认两种重载的边界处理不同，不能机械合并。
- 常规线审计最新核验：495条记录、路径唯一（无重复）；固定源码树495项，审计缺失0项。完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。
- 当前未完成项主要是IDE中间文件、缓存、图标/位图和构建辅助资料；C/C++业务源文件此前已无待完整阅读项。此统计是文件清单覆盖率，不等于Android复刻进度。


## 本轮增量（2026-12-10，亮色增强与裁剪通道缺陷核对）

- 大文件专项读取 `WHDXGraphic.cpp` 的3700–4450行，固定SHA核验一致；重点分析 `DrawWithABlendCompDataWithLightedColor`。
- 确认亮色增强采用逐通道归一化后按 `src + src*rate*0.3` 提亮并钳制；C2/C3先按源像素亮度缩放指定颜色，再亮化；启用混合时与BackBuffer固定50/50混合。
- 新发现高置信度缺陷候选：右边界裁剪分支中蓝/红通道打包位移疑似互换，左边界与完整段路径则正常。该路径应补RGB565左右裁剪对照测试。
- 常规线统计仍以本轮重新fetch的审计JSON为准：495条、无重复；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮没有新增常规线文件，不改变该统计。


## 本轮进度（2026-12-10，常规审计复核与亮化绘制专项）

- 重新读取并核验审计JSON、进度文档和大文件分析文档：审计495条记录、路径无重复；固定基准源码树495项，审计路径完整性沿用最近一次树核对结果。
- 常规线：完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮没有新增常规线文件，不改变该统计。
- 大文件专项：固定SHA的 `WHDXGraphic.cpp` 连续检查3700–4450行；新增对C1普通像素亮化、C2/C3按明暗调制染色、焦点状态色处理的分析。专项累计覆盖仍为此前全文件6295/6295行，本轮属于深化理解而非新增覆盖。
- 本轮识别出需专项验证的疑点：部分写入分支红蓝通道位移疑似互换；通道最大值为零时归一化分母为零；多处分支重复实现可能造成裁剪路径行为不一致。上述均标记为待结合掩码配置/样本核验，不直接当作已证实缺陷。
- Android独立复刻可执行度仍为0%：本轮仅源码研究，无新增Android实现、APK构建或设备验收证据。


## 本轮进度（2026-12-10，状态色与灰度绘制专项）

- 常规线审计复核：495条记录、495条唯一路径；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮未新增常规线文件，统计不变。
- 大文件专项继续读取 `WHDXGraphic.cpp` 4450–4950行，固定SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。此前全文件6295/6295行覆盖保持不变，本轮增加的是语义理解。
- 新确认的高风险缺陷候选：`DrawWithImageForCompClipRgnColor` 的C2/C3分支计算亮度时使用外层局部变量 `bsRedColor`，而不是当前像素的 `bRedSrc`；C2/C3分支本身没有给 `bsRedColor`赋值，可能读到未初始化或前一像素残值，造成染色亮度错误。建议列入优先测试项。
- 新进入 `DrawWithImageForCompClipRgnGray`，确认C1普通像素转换为灰度/偏绿色状态色，C2/C3选色结果也会再灰度化。其硬编码通道常量需与真实像素格式配置核对。
- Android独立复刻可执行度仍为0%：本轮仅研究源码，无新增Android代码、APK、模拟器或真机验收证据。


## 本轮进度（2026-12-10，灰度路径和内存解码入口）

- 常规线：审计仍为495条唯一路径；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮未新增常规线文件，数字不变。
- 大文件专项：继续读取 `WHDXGraphic.cpp` 4700–5450行；文件SHA核验一致。此前全文件6295/6295行覆盖不变，本轮为理解深化。
- 新增缺陷候选：`DrawWithImageForCompClipRgnGray` 的右边界C1裁剪循环把像素数乘以 `sizeof(WORD)`，但循环索引及源/目标访问都以WORD像素为单位，疑似多处理一倍数据；`DrawWithGrayBackBuffer` 硬编码800x500，可能与实际Surface尺寸不符。
- 新分析入口：`DrawWithImageForCompColorToMem` 将RLE图像矩形写入目标内存，但接口没有源数据长度和目标容量参数，当前只能依赖调用方保证边界。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK或设备验收证据。


## 本轮进度（2026-12-10，RLE内存解码与相交混合）

- 常规线审计：495条记录、495条唯一路径；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮无新增常规线文件，统计不变。
- 大文件专项：继续读取 `WHDXGraphic.cpp` 5450–6295行，固定SHA核验一致；本轮覆盖到文件末尾。该文件此前已完成6295/6295行覆盖，专项重点由覆盖转为理解深化。
- 新增分析：RLE内存解码的段类型与紧密矩形输出游标；相交图像混合的Focused增亮和透明混合公式；解码返回值未检查、临时数组异常退出时BackBuffer可能未Unlock、源/目标交集尺寸依赖、设备枚举逐项扩容及设备数组容量待核验。
- Android独立复刻可执行度仍为0%：无新增Android实现、APK构建或模拟器/真机验收证据。


## 本轮进度（2026-12-10，设备枚举上限跨文件核验）

- 常规线：审计仍为495条唯一记录；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮无新增常规线文件。
- 大文件专项：完成 `WHDXGraphic.cpp` 内设备枚举全局数组与 `WHEngine.h` 宏定义的跨文件核验，确认设备数组容量为10，而回调写入前缺少上限判断；精确触发条件是超过10个通过色深筛选的设备。
- 同时校正一个先前风险表述：源/目标交集矩形由相同平移映射生成，尺寸理论上应相等，当前归类为应加断言验证的不变量，不直接定性为缺陷。
- Android独立复刻可执行度仍为0%，没有新增实现、APK或设备验收证据。


## 本轮进度（2026-12-10，图形设备枚举及Surface创建链）

- 常规线：审计495条记录且路径无重复；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮没有新增常规线文件。
- 大文件专项：从 WHDXGraphic.cpp 扩展到其头文件 WHDXGraphic.h 和引擎公共头 WHEngine.h，完成设备枚举→模式筛选→设备选择→DirectDraw/D3D创建链核验。
- 新确认风险：设备回调无数组上限保护；无受支持模式的回调分支泄漏已分配模式数组；显示模式逐项扩容且未检查分配失败；CreateDXG 的 FAILED(hr == CreatePrimarySurface()) 恒不成立，导致Surface创建失败被忽略；ResetDXG覆盖真实HRESULT；空设备枚举时缺少有效设备索引检查。
- Android独立复刻可执行度仍为0%，没有新增Android实现、APK或设备验收证据。


## 本轮进度（2026-12-10，WIL纹理恢复与Surface写入链）

- 常规线：495条唯一审计记录；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮没有新增常规线文件。剩余待处理项抽查包含VC IDE位置状态文件（.positions，二进制结构化工作区元数据）和构建日志（.plg），不计作源码阅读进度。
- 大文件专项：继续沿DirectDraw设备创建后的纹理恢复链，阅读WHWilTexture.cpp、WHWilTexture.h、WHSurface.cpp/头文件，核验纹理Surface创建、RLE上传、失效与恢复入口。
- 新确认问题：Restore未检查RenderTarget/DD接口获取结果且忽略上传返回值；纹理上传锁定失败路径不完整；RestoreAllTextures在Surface已失效为空时会直接跳过全部纹理；上传结果可能错误地报告S_OK；CWHSurface连续拷贝未按Surface pitch逐行处理。pwData所有权尚无充分证据，暂列待核验。
- Android独立复刻可执行度仍为0%，无Android实现、APK或设备验收证据。


## 本轮进度（2026-12-10，WIL/WIX索引与数据生命周期）

- 常规线：审计仍为495条唯一记录；完整阅读425/495（85.86%），理解完成352/495（71.11%），已读待理解73，未完整阅读70。本轮无新增常规线文件。
- 大文件专项：从纹理上传层继续追到WIL/WIX文件映射与索引定位层，实际读取WHWilImage.cpp/.h、WHWilTexture.cpp/.h，并抽查WHImage.cpp的BMP读取逻辑。
- 新确认问题：WIX句柄使用错误的失败值判断；WIX头/索引表及WIL文件读取不检查实际读取长度；索引计数未验证即分配；旧SetIndex缺索引边界检查；NewSetIndex先访问索引数组后检查范围，存在确定的越界读顺序问题；WIL偏移、图像头和数据长度均未验证文件边界。
- 数据所有权：纹理容器接收外部m_pwData指针但析构不释放；真实调用者尚未定位，暂定所有权契约待查，不认定泄漏。
- Android独立复刻可执行度仍为0%，无Android实现、APK、模拟器或真机验收证据。


## 本轮补充（2026-12-10，纹理恢复遍历与调用点检索）

- 进一步读取WHWilTexture.cpp末段，核实InvalidateAllTextures遍历所有节点并释放Surface，而RestoreAllTextures的循环条件却要求当前节点Surface非空；链表头Surface为空时恢复循环完全不执行。RestoreAllTextures也忽略每次Restore的返回值并固定返回S_OK。
- 检查DestroyAllTextures：删除当前节点前先保存后继指针，析构时摘链；未发现足够证据判定该循环存在问题。
- 通过GitHub代码搜索API检索多个纹理管理器符号均返回0条。该结果不等于仓库内无调用点，调用者及m_pwData所有权仍列为未决，不做无调用者结论。
- 常规线无新增文件，统计保持425/495完整阅读、352/495理解完成。
- Android独立复刻可执行度仍为0%，本轮没有Android实现或设备验收证据。


## 本轮核验修正（2026-12-10）

重新解析 `MIR2-reading-audit.json`：495条记录、495个唯一文件路径，完整阅读425项（85.86%），理解完成352项（71.11%），已读待理解73项，未完整阅读70项。此前本文件开头摘要仍保留旧统计369/495、296/495，现已按审计JSON修正；审计JSON为统计权威来源。本轮未新增常规线完整阅读项。

本轮原始源码核验：
- `LegendOfMir2_Client/Common/ImageHandler.cpp` SHA `71239961b0fd58afacdee6306c820eb315986d72`，360行。
- `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp` SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，695行。
- `LegendOfMir2_Client/WindHorn/WHWilImage.cpp` SHA `3046ecefd9a88bfe16c1d796d71161838e0e82b8`，251行。

本轮核验确认：`CImageHandler::AddTextr` 先调用 `NewSetIndex`，再把 `m_pbCurrImage` 转为 `WORD*` 传给 `D3DWILTextr_CreateEmptyTexture`，随后调用 `D3DWILTextr_RestoreEx` 并将Surface登记到按文件类型分组的纹理链表。 `DeleteAllImage` 先销毁所有WIL图像数据，再清理纹理文件链表；但该顺序是否安全取决于纹理容器/Surface销毁是否会继续访问 `m_pwData`，需结合容器析构函数确认。 `DelAllTextrFileList` 仅清理ImageHandler侧的TEXTUREFILE节点，不等同于销毁全局WIL纹理容器。 `NewSetIndex` 越界检查顺序错误仍被原始代码直接证实。

设备恢复缺陷进一步确认：`InvalidateAllTextures` 会将所有节点Surface释放为空；`RestoreAllTextures` 的循环条件却要求当前节点Surface非空，故链表头Surface为空时无法遍历恢复。该函数还忽略单项Restore返回值并固定返回S_OK。


## 本轮补充（2026-12-10，纹理容器析构与借用指针核验）

重新解析主审计JSON，统计仍为495条/495唯一路径、完整阅读425项、理解完成352项；本轮没有新增常规线完整阅读文件。

本轮读取原始源码 `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp` 第1–140行及125–220行，SHA `5f09fc611de63fe70805662e5449fcc02be6c196`。确认 `WILTextureContainer::~WILTextureContainer()` 只释放 `m_pddsSurface` 并从全局纹理链表摘链，不释放或读取 `m_pwData`。因此，`CImageHandler::DeleteAllImage` 先销毁WIL图像数据、后清理ImageHandler侧TEXTUREFILE节点，不能单凭析构过程断言发生了悬空访问；但若全局纹理容器节点在WIL数据销毁后仍被Restore/上传/绘制，保存的借用指针可能已失效。该风险取决于全局调用时序，继续待核验。

同时确认 `CD3DWILTextureManager` 是静态全局对象，其析构函数在全局纹理链表非空时执行 `delete g_ptcWILTextureList`。但当前 `WILTextureContainer` 析构函数没有递归删除后继节点；全局链表的最终清理是否完整，需继续结合 `DestroyAllTextures` 与静态析构行为核对，不能把单节点析构误认为整链表释放。

Android可执行度仍为0%，本轮没有Android实现、APK或设备验收证据。


## 本轮补充（2026-12-10，全局纹理链表最终销毁路径）

常规审计JSON重新核验：495条/495唯一路径，完整阅读425项，理解完成352项；本轮无新增常规线完整阅读项。

原始源码 `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp` SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，复核1–130及570–640行。确认 `D3DWILTextr_DestroyAllTextures` 使用保存next指针的while循环逐个SAFE_DELETE，正常调用时可遍历清理全链表。相反，静态全局对象 `g_StaticWILTextureEngine` 的析构函数只执行一次 `delete g_ptcWILTextureList`；单节点析构只将链表头推进到m_pNext，不会递归删除后继节点。因此，若程序退出前仍有两个或更多纹理容器未被DestroyAllTextures清空，静态析构只删除头节点，剩余节点及其Surface会泄漏。若全局链表已为空则无问题。该结论为条件性退出泄漏，需继续查证程序退出前是否必然调用DestroyAllTextures。

此外再次确认RestoreAllTextures的while条件依赖当前Surface非空，与InvalidateAllTextures先将所有Surface释放的行为冲突；RestoreAllTextures不能用于紧接InvalidateAllTextures后的恢复。单项恢复返回值也被忽略，批量函数固定S_OK。


## 本轮补充（2026-12-10，纹理清理真实调用链核验）

常规审计JSON仍为495条/495唯一路径，完整阅读425项（85.86%），理解完成352项（71.11%）；本轮未新增常规线完整阅读文件。剩余70条待处理项均为IDE缓存/中间文件、图标位图、工具二进制/对象文件或版本控制元数据等非普通源码材料，需分类审查，不把它们强算作可读源码。

本轮从原始仓库固定提交读取并核对：
- `LegendOfMir2_Client/GameProcess/GameProc.cpp` SHA `08160d7c150f58b2a0b597f02b4b21c5fb6c43e7`，读取1–125、120–190及1680–1735行。
- `LegendOfMir2_Client/GameProcess/GameProc.h` SHA `03ad8dbf494469e093a777f8387b528aa4e19f67`。
- `LegendOfMir2_Client/Mir2Ex.cpp` SHA `d6feaa3ef96874415e414d7126d3e1663e5d3df7`。

确认全局对象 `g_xGameProc` 在Mir2Ex.cpp中定义；CGameProcess析构函数调用 `DeleteProc()`。DeleteProc的实际顺序为：先清空等待队列，再 `D3DWILTextr_InvalidateAllTextures()`、`D3DWILTextr_DestroyAllTextures()`，随后删除画刷、调用 `m_xImage.DeleteAllImage()`，再销毁地图、界面、角色和特效系统，最后断开连接并Init。由此可确认该清理函数明确先销毁全局纹理容器，再销毁WIL图像数据，支持正常CGameProcess析构路径的资源释放顺序。

因此上一轮关于静态全局纹理管理器析构仅delete链表头节点的观察仍是代码事实，但不能据此推断正常退出必然泄漏：CGameProcess析构会显式逐节点调用DestroyAllTextures。只有在该析构/清理路径未执行或异常中断等情况下，静态析构才可能面对残留链表。尚未验证进程异常终止、部分初始化失败等非正常路径。

另确认 `CGameProcess::OnDestroy` 只保存背包位置并返回，不执行纹理清理；真正清理入口是 `CGameProcess::~CGameProcess -> DeleteProc`，不能把窗口WM_DESTROY消息处理误认为资源清理已经完成。


## 本轮补充（2026-12-10，Alt+Enter显示模式切换与WIL缓存失效）

常规审计仍为495条/495唯一路径，完整阅读425项，理解完成352项；本轮未新增常规线完整阅读文件。

原始源码固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，核验：
- `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，全文件6295行分段扫描；重点读取330–410、620–710、5960–6070。
- `LegendOfMir2_Client/Common/ImageHandler.cpp` SHA `71239961b0fd58afacdee6306c820eb315986d72`，重点235–310。
- `LegendOfMir2_Client/GameProcess/Actor.cpp` SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，重点1545–1665、2835–2870。
- `LegendOfMir2_Client/GameProcess/Magic.cpp` SHA `24542eb7d73a3494119744ecdaa3cdf9e97c32f5`，重点270–310、750–790。
- `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp` SHA `5f09fc611de63fe70805662e5449fcc02be6c196`，重点500–635。

确认Alt+Enter（WM_SYSKEYDOWN / VK_RETURN）路径先将窗口ready标志置FALSE，调用 `D3DTextr_InvalidateAllTextures`、`D3DWILTextr_InvalidateAllTextures`、`D3DWILTextr_DestroyAllTextures`，然后ResetDXG，最后只调用 `D3DTextr_RestoreAllTextures(m_pd3dDevice)`，没有在该路径中重建WIL纹理缓存或清理ImageHandler侧 `m_xTextrFileList`。

进一步核实 `CImageHandler::AddTextr` 在成功创建WIL纹理后，将 `D3DWILTextr_RestoreEx` 返回的Surface指针存入 `TEXTUREFILE.lpddsTextr` 并加入ImageHandler链表；`GetTextrImg` 命中同一文件/图像索引时直接返回该缓存指针。全局 `D3DWILTextr_DestroyAllTextures` 会逐个删除WILTextureContainer，容器析构释放其Surface，但Alt+Enter没有同步清空ImageHandler链表。因此此前存入TEXTUREFILE的Surface指针在容器删除后会成为失效缓存指针，后续GetTextrImg仍可能返回它。这是由具体调用链支持的缓存失效问题。

调用点核验：Actor.cpp特效绘制每帧通过GetTextrImg取得Surface并SetTexture；Magic.cpp初始化时AddTextr后保存GetTextrImg结果到动画纹理数组；Actor.cpp护盾绘制也执行AddTextr/GetTextrImg。若切换模式后对象继续使用旧缓存，存在向D3D设备传入已释放Surface指针的风险。需要在Windows运行时复现确认具体表现；代码级结论是旧缓存指针没有在全局容器销毁时同步失效。

此外，`D3DWILTextr_RestoreAllTextures` 的循环条件确实要求当前节点Surface非空；但本轮确认Alt+Enter路径根本没有调用这个WIL恢复函数，而是销毁WIL容器后调用普通D3D纹理恢复。故本轮将重点从“RestoreAllTextures是否被Alt+Enter触发”调整为“ImageHandler缓存悬空/失效”，不宣称已证实全局WIL恢复函数存在运行时调用。


## 本轮补充（2026-12-10，WIL旧缓存阻断重新登记的二次验证）

常规审计仍为495条/495唯一路径，完整阅读425项，理解完成352项；本轮未新增常规线完整阅读项。

新增核验源码：
- `LegendOfMir2_Client/Common/DblList.h` SHA `99624ff11c4d589907a60b8c52a1a9972a6f9ff6`，读取完整文件；确认CPDLList::AddNode将新节点追加到尾部，MoveCurrentToTop从头节点开始，MoveNextNode顺序向后遍历；GetTextrImg因此会先遇到旧缓存节点。
- `LegendOfMir2_Client/Common/ImageHandler.h` SHA `99624ff11c4d589907a60b8c52a1a9972a6f9ff6`，确认ImageHandler持有 `CPDLList<TEXTUREFILE> m_xTextrFileList[]`。
- `LegendOfMir2_Client/Common/ImageHandler.cpp` SHA `71239961b0fd58afacdee6306c820eb315986d72`，读取1–125、155–230、230–315行。

二次确认Alt+Enter后不仅存在旧指针残留，还存在重建无法覆盖旧记录的路径：
1. Alt+Enter删除全局WIL TextureContainer，但不清空ImageHandler的m_xTextrFileList。
2. 之后AddTextr可因全局容器已不存在而成功创建新容器，并将新的TEXTUREFILE追加到链表尾部。
3. GetTextrImg每次MoveCurrentToTop，从链表头开始按文件/图像索引匹配；旧记录仍在头部，故会先返回旧的lpddsTextr，不会到达尾部新记录。
4. 只有DelTextr删除匹配节点，或DelAllTextrFileList/InitAllImage/DeleteAllImage清空整个列表，才能清除旧记录。Alt+Enter路径没有执行这些操作。

因此“重新AddTextr后即可修复旧指针”的假设不成立；若对象在切换后重新AddTextr，旧节点仍可能遮蔽新节点。此为静态代码路径推导，实际运行时表象仍待原版环境复现。

地图资源采用另一条路径：MapHandler::LoadMapImage保存指向CImageHandler::m_xImageList各个CWHWilImageData对象的指针；LoadNewMapBuffer/DrawBaseTile调用NewSetIndex后将CPU图像数据解码/合成到m_wSavedMapBuffer，再由主窗口内存绘制函数绘出。该地图路径没有使用ImageHandler的TEXTUREFILE Surface缓存，因此Alt+Enter销毁WIL TextureContainer不会直接使MapHandler的CWHWilImageData对象指针失效；前提是没有并发DeleteAllImage/重载资源。

Particle.cpp与Water.cpp的已抽查3D特效使用普通D3DTextr_GetSurface，而非D3DWILTextr_GetSurface；这类纹理属于普通D3D纹理管理路径，应与WIL ImageHandler二级Surface缓存分开审计。
