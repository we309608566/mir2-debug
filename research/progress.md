# MIR2 源码研究进度核验（人工源码阅读记录）

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10 本轮更新ndroid独立复刻可执行度：0%（本轮没有Android实现、构建或模拟器/真机验收证据）

**统计口径：** 只按逐文件人工审计的`status=read`与`understood=true`计数；自动化文件清点和哈希校验不计入阅读/理解成果。

## 上一轮常规线新增（2026-12-10 12:08 UTC）ndOfMir2_Client/WindHorn/WHImage.h` | `61688aecd162cbc8acb6c5bb81367f1a5ef619ee` | 1–40 | 40 |
| `LegendOfMir2_Client/WindHorn/WHImage.cpp` | `68c5993d5f34b54d16be75e870780e0ad7e704f9` | 1–465 | 465 |
| `LegendOfMir2_Client/WindHorn/WH3DInit.h` | `0725ba840b0533b87a1e22585734ed48050b12e2` | 1–43 | 43 |
| `LegendOfMir2_Client/WindHorn/WH3DInit.cpp` | `107b7a157c57edebd6aa71782b97119bf55b2a60` | 1–57 | 57 |

### 图像与渲染初始化理解

`CWHImage`是独立BMP图像解码/预处理类：24bpp BMP转RGB565、透明边界裁剪和行压缩；其`XOptimize`编码格式包含0xC0透明跳过、0xC1白色特殊段、0xC2字面像素段。该格式与前面WIL纹理路径中的0xC0/0xC1解释器不能未经核对就视为同一协议。

`C3DInit`从全局DX窗口取得设备，按固定800x600坐标设置世界/视图/投影矩阵和基础渲染状态：无背面剔除、关闭Z、Gouraud着色、纹理与漫反射调制、点采样过滤。它是设备级渲染初始状态设置，不负责WIL资源读取。

### 新核实风险

- `CWHImage::DeleteImage`及`XOptimize`使用标量delete释放new[]数组；BMP句柄判断、短读、尺寸/偏移边界校验不足。
- `Optimize`对全透明图像没有有效边界默认值；裁剪宽度补齐到4时可能越过源图行边界。
- `XOptimize`循环条件先解引用后判断X边界，可能越界读取；行缓冲容量缺乏最坏长度证明。
- 资源版BMP读取没有用资源总大小`dwSize`约束内存复制。
- `C3DInit`仅用assert检查设备窗口，设备指针在Release构建可能为空；D3D状态调用均未检查HRESULT；设计尺寸固定800x600。

### 累计统计

- 常规完整阅读：177/495（35.76%）ndroid独立复刻可执行度：0%。

## 下一步

常规线继续核对CWHImage与WIL压缩格式的调用关系、资源类别编号和BMP加载调用者；专项线继续复读ObjectPlayer的经验、等级、攻击速度及属性更新相邻代码，并追踪对应客户端消息处理。


## 本轮常规线新增（2026-12-10 UTC）

本轮完整阅读并理解2个文件，共105行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/RegHandler.h` | `3fa9ebc10f912b075d86d322a2becb4b8a3e9b0e` | 1–23 | 23 |
| `LegendOfMir2_Client/WindHorn/RegHandler.cpp` | `d61fcfa8af9bf18f90bb3b3c146390db85a6fd1f` | 1–82 | 82 |

### 注册表辅助模块理解

该模块封装HKLM下的注册表键创建/写值、键打开/查询值和子键枚举。头文件声明没有传入目标缓冲区容量的参数；`jRegGetKey`先查询数据大小，再把值写入调用方缓冲区，但第二次查询的返回值未检查，可能在实际读取失败时仍返回TRUE。写操作请求KEY_ALL_ACCESS，权限范围偏大；枚举函数每次调用都重新打开并关闭注册表键。

### 本轮常规线风险

- `jRegGetKey`没有容量参数，调用者必须自行保证缓冲区足够；第二次RegQueryValueEx未检查返回值。
- `jRegSetKey`对HKLM使用KEY_ALL_ACCESS，部署权限和最小权限原则需重新设计。
- 该注册表逻辑属于WindHorn工具模块，Android端不应直接移植Windows注册表依赖，应抽象为配置存储接口。

### 当前累计

- 常规完整阅读：177/495（35.76%）。
- 理解完成：105/495（21.21%）。
- 已读但理解未完成：72；待完整阅读：318；partial：0。
- 本轮常规新增：2个文件、105行。
- 本轮专项新增：ObjectPlayer.cpp 251–550，共300行（只计专项）。
- Android独立复刻可执行度：0%。


## 本轮新增（2026-12-10T11:51:16.056Z）

### 常规逐文件阅读

新增完整阅读并理解2个WindHorn过程基类文件，共104行：

| 文件 | SHA | 行范围 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/WHDefProcess.h` | `5ca76f7b93e4ccbc68f5c18a9f1ee178a4b074f5` | 1–31 | 31 |
| `LegendOfMir2_Client/WindHorn/WHDefProcess.cpp` | `fecae75552594090d2688d317fae628514e8f29c` | 1–73 | 73 |

理解结论：`CWHDefProcess`是WindHorn渲染/场景过程抽象基类，提供图形窗口引用、背景清屏、FPS显示、默认窗口消息转发；连接服务器和消息接收由派生类实现。构造函数依赖全局图形窗口已创建；Release构建没有空指针保护。FPS使用共享静态计数器，`ShowStatus`使用`sprintf`写入TCHAR缓冲区，UNICODE配置需要核对。

### 大文件专项复读

本轮复读 `GameSvr/ObjectPlayer.cpp` 851–1150，共300行（该文件常规线已完整阅读，本段只计专项）。进一步核实装备附加属性合并、隐身/光照状态同步、技能快捷键同步、魔法列表和背包物品编码、职业等级成长公式。编码缓冲区边界、前缀名复制、标准物品索引和窄类型属性溢出仍是后续重点。

### 最新累计（495个审计文件）

- 常规完整阅读：179/495（36.16%）。
- 源码理解完成：107/495（21.62%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：316；partial：0。
- 本轮常规新增：2个文件、104行。
- 本轮大文件专项新增：300行（独立统计，不计入常规线）。
- Android独立复刻可执行度：0%，本轮无Android代码实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读并理解2个WindHorn窗口封装文件，共352行（按最终复读行数核对）：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/WHWindow.h` | `e237f56ba1cc6e289baf703172c30dfb9675fe18` | 1–61 | 61 |
| `LegendOfMir2_Client/WindHorn/WHWindow.cpp` | `a63279ee7e91559f58147035224beca0f1aa6705` | 1–291 | 291 |

理解结论：`CWHApp`保存HINSTANCE并提供虚拟窗口消息处理；`CWHWindow`在其上封装窗口类注册、窗口创建和销毁。全局`g_pWHApp`由构造函数设置，静态WndProc通过它分发消息；窗口使用固定_SCREEN_WIDTH/_SCREEN_HEIGHT并通过系统边框/标题栏指标计算尺寸，WM_DESTROY时PostQuitMessage。

风险：全局单例指针没有空值/生命周期保护，多个CWHApp实例会覆盖；RegisterClassEx的WNDCLASSEX未清零，虽显式赋值常用字段但保留字段可能未初始化；类注册失败未区分已注册错误；CreateWindowEx使用固定分辨率和旧式Win32窗口样式；注册窗口后未在此函数中ShowWindow/UpdateWindow，显示职责在调用者；消息过程若g_pWHApp为空会崩溃。Android应保留应用窗口/场景消息职责语义，但不移植Win32全局WndProc机制。

### 当前累计（审计文件总数495）

- 常规完整阅读：181/495（36.57%）。
- 源码理解完成：109/495（22.02%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：314；partial：0。
- 本轮常规新增：2个文件、352行。
- Android独立复刻可执行度：0%，本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读并理解2个WindHorn预编译头文件，共26行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/StdAfx.cpp` | `41a1bd2162fe9c378f6e106724d981f4241b6bbb` | 1–6 | 6 |
| `LegendOfMir2_Client/WindHorn/StdAfx.h` | `ac7712566ce46a2c71ef6fda6785f05245aa32c5` | 1–20 | 20 |

理解结论：`StdAfx.cpp`只包含`StdAfx.h`以生成预编译头；`StdAfx.h`通过include guard、MSVC条件编译和`WHEngine.h`集中引入WindHorn引擎依赖。它没有业务逻辑，但表明WindHorn编译单元依赖统一的引擎头入口。`WIN32_LEAN_AND_MEAN`目前被注释，Windows头文件裁剪没有启用。

### 当前累计（审计文件总数495）

- 常规完整阅读：183/495（36.97%）。
- 源码理解完成：111/495（22.42%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：312；partial：0。
- 本轮常规新增：2个文件、26行。
- 本轮大文件专项复读：`GameSvr/ObjectPlayer.cpp` 2051–2350，实际300行，单独统计。
- Android独立复刻可执行度：0%，本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

完整读取并分析 `LegendOfMir2_Client/Mir2Ei.ini`，共18行，源SHA `5c3935c75a831c15fd94e53b665668fd1865634b`。文件包含[Initial]启动参数及[Server]服务器列表：ServerAddr为空、Param1为7001、Param2/Param3分别指向注册与修改密码页面、ServerCount为4并定义四组服务器caption/name。部分本地化字段当前显示为乱码/字符集异常，未对其内容作猜测。

### 大文件专项复读

读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 2351–2650，实际返回300行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。该文件已完成常规线全文件阅读，本段只计专项复读。补全Operate普通消息队列的命令分派：CM_RIDE调用DoRideHorse并回传成功/失败及tick；CM_SAY转入聊天处理；CM_SPELL调用SpellXY并回传结果；CM_SITDOWN按死亡状态返回；装备穿脱、查询用户名/背包、吃物品、快捷键变更、丢弃、拾取、剥取等命令进入对应处理函数。RM_LOGON发送地图、角色Feature/FeatureEx及地图名；聊天类RM消息统一编码文本；RM_TURN/RM_WALK广播其他角色的位置、方向、外观与附加外观数据。

专项风险：多个6-bit解码路径直接以返回值写入固定数组终止符，未见对负值/容量上限的统一校验；多处编码后直接写 `szEncodeMsg[nPos]`，需要证明编码器返回值始终不超过缓冲区；RM_LOGON、RM_TURN等直接解引用消息中的角色对象指针，依赖消息生命周期与对象销毁同步；CM_PICKUP只在玩家当前坐标与消息坐标相等时执行拾取；CM_RIDE虽有命令分派，但此前已确认DoRideHorse恒返回FALSE，当前版本服务端骑马请求实际失败。

### 当前累计（以本轮更新后的审计文件为准）

- 常规完整阅读：184/495（37.17%）。
- 源码理解完成：112/495（22.63%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：311；partial：0。
- 本轮常规新增：1个文件、18行。
- 本轮大文件专项新增：ObjectPlayer.cpp 2351–2650，300行（独立统计，不计入常规线）。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读并理解2个文件，共51行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/ReadMe.txt` | `ade79eaa4af0275166bd92080b4a715fd1ef87a7` | 1–35 | 35 |
| `LegendOfMir2_Client/resource.h` | `d1d3896154a10c9825265fdfc8b50574c9c2d32e` | 1–16 | 16 |

理解结论：ReadMe是VC AppWizard模板说明，指出Mir2Ex.cpp为主程序源文件、Mir2Ex.dsp为工程文件、StdAfx.h/.cpp用于预编译头；resource.h仅定义IDI_ICON=102和AppStudio自动生成资源/命令/控件/符号ID的默认起始值，不包含游戏素材编号或WIL索引。

### 大文件专项复读

读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 2651–2950，实际返回300行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`。该文件常规线此前已完整阅读，本段仅计专项复读。补全了RM_RUN等移动广播以及RM_BUTCH、RM_HIT、RM_LONGHIT、RM_WIDEHIT、RM_FIREHIT、RM_POWERHIT、RM_SPELL/RM_SPELL2、RM_MAGICFIRE等动作消息的客户端协议映射；还涉及受击后的HP/外观状态、击退/冲刺消息（当前发送路径部分注释）、消失/清空对象、换地图、开门、能力值、死亡/骷髅/升级和生命魔法变化等通知。

专项风险：大量消息编码后直接以返回值写NUL，需核验编码器边界契约；多条RM消息直接解引用pCharObject，需确保队列对象生命周期；RM_RUSH/RM_PUSH的区分发送逻辑被注释但仍无条件SendSocket，DefMsg可能沿用未初始化或上一个分支的内容，需检查循环内初始化位置；RM_MAGICFIRE将DWORD原始字节编码，客户端协议端必须按同一字段宽度和字节序解释。

### 当前累计（495个审计文件）

- 常规完整阅读：186/495（37.58%）。
- 源码理解完成：114/495（23.03%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：309；partial：0。
- 本轮常规新增：2个文件、51行。
- 本轮大文件专项复读：ObjectPlayer.cpp 2651–2950，300行（独立统计）。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读并理解2个工程文件，共82行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/Mir2Ex.dsw` | `9c97a419422c42b166135d95b62daba60e43e5c0` | 1–52 | 52 |
| `LegendOfMir2_Client/Mir2Ex.sln` | `a90776b8d98f159a4feae5e6e4ca68e21de26879` | 1–30 | 30 |

理解结论：旧VC6 Workspace与VS Solution都把Mir2Ex主工程和WindHorn子工程组合起来，Mir2Ex依赖WindHorn；Solution中的Debug/Release均为Win32配置。由此明确WindHorn是原客户端构建依赖，不能误判为可独立替换的运行时模块；这些工程配置也不能直接视为Android构建方案。

### 大文件专项复读

读取 `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` 2951–3211。工具实际返回259行，源SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，到文件EOF 3211。该文件常规线此前已完整阅读，本段只计专项复读。

本段补全Operate消息队列尾部：关闭血条、发送使用物品/魔法列表、昼夜亮度变化、魔法受击扣血、角色状态/光照变化、挖矿动作、地面物品显示/隐藏/耐久/更新、负重金币经验变化、事件显示/隐藏、名字颜色、飞斧和雷电效果、角色变脸等消息。循环尾部统一释放消息携带的pszData（delete[]）并delete消息对象。

风险：RM_FLYAXE/RM_LIGHTING把lParam3当角色对象指针解引用，且不同字段还将其按整数拆分，需核实参数编码与指针有效期；RM_ITEMSHOW/RM_ITEMUPDATE/RM_USERNAME等对pszData编码后以返回长度写NUL，必须核验容量与空指针约束；RM_MAGSTRUCK路径从消息取攻击对象指针再排入RM_STRUCK_MAG，生命周期依赖消息队列；所有消息负载在循环末尾统一delete[]，要求生产者必须用new[]分配且不能重复持有；本段仅在循环正常处理路径释放，异常/提前退出路径需另行检查。

### 当前累计（495个审计文件）

- 常规完整阅读：188/495（37.98%）。
- 源码理解完成：116/495（23.43%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：307；partial：0。
- 本轮常规新增：2个文件、82行。
- 本轮大文件专项复读：ObjectPlayer.cpp 2951–3211，实际259行（独立统计）。至此已覆盖该文件末尾，未越过EOF。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读并理解2个文件，共37行：

| 文件 | 覆盖 | 行数 | 结论 |
|---|---:|---:|---|
| `LegendOfMir2_Server/AdminCmd/AdminCmd.cpp` | 1–13 | 13 | 仅DllMain入口，未见管理命令业务实现 |
| `LegendOfMir2_Client/WindHorn/Readme.txt` | 1–24 | 24 | WindHorn由AppWizard生成的静态库，PCH由StdAfx文件构建 |

与上一轮Mir2Ex工程文件交叉核对后，确认WindHorn是Mir2Ex构建依赖的静态库。AdminCmd.cpp本身不是管理命令逻辑主体，后续需追踪其导出接口/调用方，避免仅凭目录名推断功能。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 1–300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，实际返回300行。该文件常规线此前已完整阅读，本段只计专项复读。

本段分析：CActor构造/析构分别调用InitActor/DestroyActor；初始化角色动作、方向、HP/MP、坐标、移动/特效帧、延迟、光照、聊天和名称颜色等状态，并初始化角色四顶点板面；DestroyActor先清空包消息队列，再重置状态。GetCharState按m_nState位标志映射颜色状态；DrawWithEffected根据状态选择颜色合成、透明混合或普通剪裁绘制。Create按性别选择人物素材索引，结合动作、服装、方向计算帧起点和结束帧，并设置动作延迟；代码还强制把传入FEATURE的bHair改成2。

风险与疑点：DestroyActor只按队列当前计数清理，需核对并发入队保护；GetCharState重置m_wStateClr后再判断它是否为ABLEND/SHIELDUSE，相关条件恒不成立；DrawWithEffected中BYTE透明度与0–100范围比较，`bOpa < 0`对无符号BYTE恒为假，且`bOpa < 0 && bOpa > 100`本身不可能成立；Create中bDir等无符号值的`>=0`判断冗余，bDress/bMtn使用`<0 && >=上限`组合条件也不可能成立，导致预期范围校验失效；Create还直接改写调用者FEATURE的发型字段，需确认是否为遗留调试逻辑或正式资源兼容处理。本段在Create性别分支中间结束，不能据此声称已完整理解Create函数。

### 当前累计（495个审计文件）

- 常规完整阅读：190/495（38.38%）。
- 源码理解完成：118/495（23.84%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：305；partial：0。
- 本轮常规新增：2个文件、37行。
- 本轮大文件专项复读：Actor.cpp 1–300，实际300行（独立统计）。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 `LegendOfMir2_Client/Mir2Ex.dsp`，648行，源SHA `976d7e08789aa517ced369ebea5be0c76cb960f5`。

工程证据：VC6项目类型为Win32 x86 Application；Debug/Release均使用MBCS与stdafx预编译头，输出分别指向 `C:\\Mir2EI\\Mir2EI.exe` 与 `C:\\Mir2EI\\Mir2EIRlz.exe`。项目文件将源码按Login Process、Game Process、Common、Character Select、Sound、AVI等分组，Game Process明确列出Actor、GameProc、GameWnd、Interface、MapHandler、Magic等模块；Common列出ClientSocket、EnDecode、ImageHandler、Protocol、Queue。由此获得可核对的原版客户端模块清单和依赖边界；该文件是Win32工程描述，不是Android构建方案。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 301–600，实际300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线此前已完整阅读，本段仅计专项复读。

本段补全Create的怪物/NPC分支：怪物根据Dress选择图集组、子类帧和方向，少数怪物ID强制方向；NPC方向先加1再除3以映射有限朝向。随后保存Feature、位置、动作帧与图像列表指针。CheckFeatureValidate、ChangeFeature和SetMotionFrame分别校验外观、切换外观、切换动作/方向帧；怪物切动作时再次按特殊Dress修正方向，NPC沿用三向映射；SetMotionFrame将方向为8的动作帧切换阈值设为2，其余为5。

风险：CheckFeatureValidate、ChangeFeature、SetMotionFrame多处仍使用无符号值的`<0 && >=上限`判断，条件不可成立；SetMotionFrame对bMtn的上限检查被注释，可能越界访问HeroSpr/MonSpr/NPCSpr数组；Create/ChangeFeature通过m_bActorImgIdx索引图像数组，需确认Dress映射及资源图集加载数量；特殊怪物switch存在有意/无意fall-through（31/67/73/104最终会落到106标签把bDir设为1，104先设0再落下改成1），必须以原版动画素材验证朝向是否符合预期；ChangeFeature重复强制人类发型为2，可能覆盖服务端Feature数据；SetMotionFrame中方向检查同样是逻辑无效条件。

### 当前累计（495个审计文件）

- 常规完整阅读：191/495（38.59%）。
- 源码理解完成：119/495（24.04%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：304；partial：0。
- 本轮常规新增：1个文件、648行。
- 本轮大文件专项复读：Actor.cpp 301–600，实际300行（独立统计）。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 `LegendOfMir2_Client/StdAfx.cpp`，实际8行，源SHA `ca4b05ff0cb0bd85db57d68aeb10e6d253da93da`。该文件仅包含StdAfx.h并生成Mir2Ex.pch/StdAfx.obj，没有额外运行时逻辑；与Mir2Ex.dsp中/Yc创建、其他翻译单元/Yu使用预编译头的配置相互印证。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 请求区间601–900，工具实际返回299行（按实际内容计为601–899），源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线已完整阅读，本段只计专项复读。

本段读到PlayActSound主体及SetMoving、SetBackStepMoving主体，并进入SetMoved：
- PlayActSound用100项怪物声音映射表，将怪物外观编号、动作类别和当前动画帧映射为音效编号；人物受击声音则按武器类别分组。实际PlayActorWav调用被整段注释，因此当前函数只计算nWaveNum，不会在此处播放声音。
- SetMoving依据八方向分别计算X/Y像素偏移，使用当前动画帧在动作帧区间中的比例，将格移动拆为逐帧插值；m_bMoveSpeed参与位移倍率。
- SetBackStepMoving使用反向动作帧计数和方向计算后退位移，公式与正向移动类似，但使用m_bBackStepFrame及m_bBackStepFrameCnt。
- 本次只读到SetMoved函数开头，未覆盖其完整实现。

风险：
1. PlayActSound中条件`m_bCurrMtn == _MT_MON_STAND || _MT_MON_WALK`将枚举常量直接作为逻辑值，若_WALK常量非0，该条件几乎恒真；应核对是否本意为两个相等比较。
2. nActorSndTbl按m_stFeature.bDress直接索引100项表，缺少本段可见的范围校验；表项为-1时继续参与200+值*10的编号计算。
3. 当前音效播放调用被注释，不能把该函数当作已经接通的音效播放实现。
4. SetMoving用wFrmCnt作除数，SetBackStepMoving用m_bBackStepFrameCnt作除数；需确保动作帧区间非空、后退帧数非0，且当前帧不越界。
5. 位移公式以整数除法计算CELL_WIDTH/HEIGHT比例，帧数与移动速度组合可能产生舍入和速度不均；Android需验证每步总位移闭合、帧率变化下连续性及八方向速度一致性。

### 当前累计（495个审计文件）

- 常规完整阅读：192/495（38.79%）。
- 源码理解完成：120/495（24.24%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：303；partial：0。
- 本轮常规新增：1个文件、8行。
- 本轮大文件专项复读：Actor.cpp 601–899，实际299行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 `LegendOfMir2_Client/StdAfx.h`，实际117行，源SHA `7bb822ee32b9af5f037ebc197e46738f4289c218`。该头文件集中聚合Win32、AVI/Video for Windows、DirectShow、Winsock及WindHorn引擎依赖；并集中纳入音频、协议/图像/队列、地图/角色/魔法/窗口、登录、选区、角色创建等模块，最后引入Extern.h。定义四种处理器编号（登录、选区、角色选择、游戏）及WM_USER+1005自定义消息。它体现原客户端以预编译头和全局头文件组织跨模块依赖的方式；Android应保留模块职责与接口边界，而非复制Win32全局聚合依赖。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 请求900–1199，实际300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线此前已完整阅读，本段只计专项复读。

- SetMoved按八方向将m_bMoveSpeed转换为格坐标偏移，累加到m_wPosX/m_wPosY，并清零像素偏移；因此SetMoving/SetBackStepMoving负责格内像素插值，SetMoved负责格坐标提交与像素偏移归零。
- OnCharDescPacket对编码数据解码为CHARDESC，提取FEATURE和状态位，更新开血条状态并调用ChangeFeature。
- OnWalk从消息取方向/光照，更新角色描述，设置走路动作和速度后调用SetMoving；坐标更新并不在该处理器内直接完成。OnTurn则直接更新格坐标并设置站立动作。
- OnDigup/OnDigDown处理钻出/钻入状态、反向动画和特定怪物分支；部分怪物会创建骨骼/特效魔法对象并加入全局魔法列表。
- OnDeath区分玩家与怪物死亡表现；部分怪物死亡时创建专属爆炸/死亡魔法效果。
- 本段还读取姓名、姓名颜色、光照、开关血条、外观变化和HP/MP变化消息处理器。

风险/待核验：
1. OnUserName直接把fnDecode6BitBuf返回值作为m_szName下标写NUL，需核对返回值是否可能为负或达到缓冲区容量。
2. OnHealthSpellChanged计算HP/MAXHP比例，未见MAXHP为0的保护；需检查服务器是否保证非0。
3. OnCharDescPacket对解码结果未见长度/成功校验，随后直接使用CHARDESC字段。
4. OnDigDown没有调用OnCharDescPacket，而是沿用当前Feature/状态；需确认这是协议语义还是遗漏更新。
5. OnDeath创建CMagic后直接加入全局列表，所有权、线程安全及目标Actor销毁时序需要结合MagicList和渲染循环核验。
6. SetMoved将m_bMoveSpeed直接作为格坐标增量；必须结合速度常量、消息频率和服务端坐标协议核验，不能误将其解释为单格固定步长。

### 当前累计（495个审计文件）

- 常规完整阅读：193/495（38.99%）。
- 源码理解完成：121/495（24.44%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：302；partial：0。
- 本轮常规新增：1个文件、117行。
- 本轮大文件专项复读：Actor.cpp 900–1199，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 `LegendOfMir2_Client/WindHorn/WHEngine.h`，实际69行，源SHA `c7caa5f9bad12f3e09fec8a6918f034d54ea3401`。确认WindHorn是Win32 DirectDraw/Direct3D/DirectSound/DirectShow组合引擎：固定800×600、16bpp；定义窗口/全屏、Primary/Secondary/D3D/ZBuffer设备模式、字体样式和SAFE_DELETE/SAFE_RELEASE宏；聚合窗口、图形、WIL图像/纹理、Surface、3D初始化、注册表和D3D工具模块。Android应替换平台设备与媒体后端，但保留资源、图像、渲染职责边界。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 请求1200–1499，实际300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线此前已完整阅读，本段只计专项复读。

- OnBackStep从服务端消息读取格坐标和方向，设置走路动作；将当前方向反转180度作为移动方向，速度设为走路速度，后退帧计数固定为6，再调用SetBackStepMoving。
- OnStruck更新HP/MaxHP及血量百分比，解码受击者Feature并切换受击动作；部分怪物按Dress创建受击特效，最后清空m_stHitter。
- OnLighting/OnFlyAxe解析目标坐标和目标ID，按怪物Dress创建僵尸、双斧、暗黑、魔弓等飞行/攻击特效并切换攻击动作。
- OnHit切换攻击动作，并按怪物Dress触发对应攻击特效；部分怪物使用独立的剑光效果帧区间。
- StruckMsgReassign在角色包队列中有多条消息时删除SM_STRUCK，其余消息重新入队，体现受击消息合并/丢弃策略。
- UpdatePacketState只在当前动作是站立时取出队列消息，按消息类型分派到Walk/Turn/Death/BackStep/Struck/Hit/FlyAxe等处理器；队列积压达到3条时置m_bMsgHurryCheck。
- 本次实际区间在UpdatePacketState的switch后半段结束，函数尚未完整读完。

风险/待核验：
1. OnStruck和OnHealthSpellChanged同样以MaxHP作除数，未见零值保护。
2. OnLighting/OnFlyAxe解码后直接使用目标坐标/ID，未见解码成功长度校验。
3. StruckMsgReassign读取一次队列长度再循环Pop/Push；并发入队或出队时可能出现计数与实际队列不一致，需核对队列线程安全。
4. UpdatePacketState仅在站立状态取消息，意味着移动/攻击期间消息可能排队；需继续追踪动作结束后何时再次调度、队列积压如何处理。
5. UpdatePacketState中SM_SKELETON复用OnWalk处理，需结合服务端该消息字段确认是否语义一致。

### 当前累计（495个审计文件）

- 常规完整阅读：194/495（39.19%）。
- 源码理解完成：122/495（24.65%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：301；partial：0。
- 本轮常规新增：1个文件、69行。
- 本轮大文件专项复读：Actor.cpp 1200–1499，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 `LegendOfMir2_Client/WindHorn/WHSurface.h`，实际26行，源SHA `8edd58188ddfac1ebb1555182579377f2498b86a`。CWHSurface是DirectDraw7离屏Surface薄封装：构造时置空或创建离屏面，析构调用ReleaseSurface；支持从WORD像素缓冲或CWHImage复制图像到Surface，并提供释放和底层Surface访问接口。Android应保留离屏图像目标、像素复制和资源生命周期抽象，底层替换为Bitmap/纹理或GPU framebuffer，并强化尺寸、像素格式和创建失败检查。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 请求1500–1799，实际300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线此前已完整阅读，本段只计专项复读。

- 补全UpdatePacketState后半段：对队列消息进行类型分派，处理后释放消息；当消息不是当前动作允许处理的类型时，重新压回队列，保持动作状态与消息时序约束。
- LoadEffect从SpriteInfo取效果图集、首末帧、方向偏移和灯光参数，并逐帧调用AddTextr预加载对应纹理。
- DrawEffect在D3D BeginScene/EndScene内设置世界变换、纹理、材质与混合状态绘制效果；同步更新环形动态光照半径。效果和剑光效果使用不同的帧/光照计算路径。
- UpdateMotionState按nLoopTime累加延迟；处理动作混合结束、死亡动作完成、移动更新、动作帧推进、音效触发和消息队列消费。队列积压标志会把m_wDelay减半以加快动作帧推进。当前区间结束在UpdateMotionState重置效果状态的中段，函数未完整读完。

风险/待核验：
1. LoadEffect仅在图集索引等于_MAGIC或_MONMAGIC时赋wFileType，其他索引可能导致wFileType未初始化后传入AddTextr。
2. LoadEffect按方向以bDir*10偏移效果帧，需验证SpriteInfo区间与方向帧布局；并需核验帧末端是否越界。
3. DrawEffect在BeginScene成功后执行绘制，但未见逐个D3D调用结果检查；SetTexture取得空Surface时仍继续设置纹理。
4. DrawEffect中材质/混合/世界矩阵恢复路径依赖bIndexSetted分支，异常或提前失败时需确认状态不会污染后续绘制。
5. UpdateMotionState在m_wDelay被积压逻辑减半时，需核对最小延迟是否可能降为0以及帧推进是否仍保持稳定。
6. UpdatePacketState与UpdateMotionState的调用关系表明消息消费和动作帧更新耦合；必须结合完整函数尾部与GameProc主循环确认单帧可能消费几条消息及队列饥饿风险。

### 当前累计（495个审计文件）

- 常规完整阅读：195/495（39.39%）。
- 源码理解完成：123/495（24.85%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：300；partial：0。
- 本轮常规新增：1个文件、26行。
- 本轮大文件专项复读：Actor.cpp 1500–1799，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 LegendOfMir2_Client/WindHorn/WHSurface.cpp，实际127行，源SHA d2e3884ebe4b2f34e3fc92c8c9b703d405a4a3d7。ReleaseSurface释放DirectDraw Surface并置空；CreateOffScreenSurface创建系统内存离屏Surface；CopyImageToSurface锁定目标后按源宽高直接CopyMemory，解锁并设置黑色范围0–10的源色键。Android替代时必须考虑Bitmap/纹理的实际stride、像素格式和逐行复制，不能照搬连续内存假设。

### 大文件专项复读

读取 LegendOfMir2_Client/GameProcess/Actor.cpp 请求1800–2099，实际300行，源SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。该文件常规线此前已完整阅读，本段只计专项复读。

- 补全UpdateMotionState尾部：移动动作由UpdateMove接管；普通动作按延迟推进帧并播放动作音效；动作帧到达末尾时清理位移偏移、特效帧状态和反向标志，恢复站立动作；特定石化/钻入状态会调整最终表现。
- UpdateMove在走路或后退动作期间推进帧；达到动作指定的提交帧时调用SetMoved一次性提交格坐标，随后继续像素插值；动作结束时清理偏移和特效状态、重置后退计数并恢复站立动作。
- DrawActor根据地图视口、格坐标和像素偏移计算屏幕坐标；按反向/后退状态映射动画帧，读取WIL帧的锚点、阴影和尺寸，计算角色矩形与目标命中区域；再绘制怪物阴影、透明混合角色本体和特效。

风险/待核验：
1. UpdateMove在移动结束时把m_dwCurrFrame重置为m_dwFstFrame并设置站立动作，需确认SetMotionFrame是否同步重置动作帧区间和移动标志。
2. DrawActor阴影图集通过m_bActorImgIdx+_MAX_MONSTER_IMAGE索引图像列表，需核对索引范围与玩家/怪物分类，防止越界或错误阴影。
3. DrawActor中透明度边界检查写成 bOpaRate < 0 && bOpaRate > 100，对BYTE变量不可能成立，疑似应为范围外条件；焦点偏移还可能发生无符号下溢/溢出。
4. 目标命中矩形由角色图像尺寸裁剪到格尺寸加间隙，需与鼠标选取/攻击命中逻辑核对，Android应复用同一逻辑矩形而非只按格坐标命中。
5. DrawActor在成功设置WIL帧后直接调用DrawEffect；需验证特效绘制与角色绘制的D3D场景边界、状态恢复和渲染线程约束。

### 当前累计（495个审计文件）

- 常规完整阅读：196/495（39.60%）。
- 源码理解完成：124/495（25.05%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：299；partial：0。
- 本轮常规新增：1个文件、127行。
- 本轮大文件专项复读：Actor.cpp 1800–2099，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读 LegendOfMir2_Client/Resource.rc，实际72行，源SHA 2ec472223b4cb0a5b4e83a4ef7e62f3059991bcc。它只是VC资源脚本：定义韩文资源区域、代码页949、afxres.h/AppStudio编辑器TEXTINCLUDE，并将IDI_ICON映射到Mir2Ex.ico；没有游戏UI素材编号或场景资源映射。Android无需移植RC资源系统，图标应使用Android资源和manifest配置；韩文代码页需与客户端其他文本编码一起核对。

### 大文件专项复读

读取 LegendOfMir2_Client/GameProcess/Actor.cpp 请求2100–2399，实际300行，源SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。该文件常规线此前已完整阅读，本段只计专项复读。

- DrawHPBar读取角色HP百分比并绘制血条底图与填充区域。
- DrawName根据角色矩形和文字尺寸居中绘制名称，采用偏移描边/阴影色。
- ChatMsgAdd按聊天框宽度拆行，将分段写入固定数组；ShowMessage累计显示时长，超过3秒清除消息，并使用Direct3D绘制半透明底板、再将分行文本绘制到BackBuffer。
- CNPC::DrawActor计算NPC屏幕位置、WIL帧锚点、角色矩形和目标命中矩形，绘制阴影及透明混合NPC图像。NPC路径与普通Actor路径相似，但阴影绘制和帧获取路径存在差异。

风险/待核验：
1. ChatMsgAdd使用sscanf格式串写入多个固定长度数组，缺少字段宽度限制，输入过长可能溢出；StringDivide输出容量及分行数量需核验。
2. ShowMessage的m_nDividedChatLine作为循环上限并索引固定的m_szChatMsgArg，需确保其值不超过数组容量。
3. 聊天底板绘制修改大量D3D材质、混合和纹理阶段状态，恢复过程应与其他绘制路径统一核验；BeginScene成功后EndScene正常配对。
4. CNPC::DrawActor调用NewSetIndex后未检查返回值，直接访问当前WIL帧信息；空帧/越界时可能访问无效数据。
5. NPC与Actor的目标矩形逻辑相似但代码重复，Android应抽取一致的屏幕包围盒/命中区域规则，同时保留不同阴影策略。

### 当前累计（495个审计文件）

- 常规完整阅读：197/495（39.80%）。
- 源码理解完成：125/495（25.25%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：298；partial：0。
- 本轮常规新增：1个文件、72行。
- 本轮大文件专项复读：Actor.cpp 2100–2399，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 UTC）

### 常规逐文件阅读

新增完整阅读两个WindHorn工程文件：
- WindHorn.dsp：213行，SHA 2837747066141b17139a0b66df784815b602a349。VC6工程定义WindHorn为Win32 x86静态库，Debug/Release均非MFC并使用stdafx预编译头；编译单元包含注册表、窗口/图形、图像、离屏Surface、WIL图像/纹理及D3DCommon数学、纹理和工具模块。确认WindHorn是可独立复用的引擎层，但强依赖Win32、Direct3D和DirectDraw。Android应保留模块职责并替换平台后端。
- WindHorn.dsw：44行，SHA db7a3cd4e71d41d24c0d10e3a7e13815b6d10d0b。VC6工作区包含EngineTest和WindHorn，EngineTest显式依赖WindHorn，说明原工程已有引擎独立测试宿主。Android可借鉴此测试边界，为资源解析、帧解码、坐标变换和绘制建立独立测试模块。

### 大文件专项复读

读取 Actor.cpp 请求2400–2699，实际300行，SHA c48e1469fca7c528b8d6a12bd1f35d32610c01d8。该文件常规线此前已完整阅读，本段仅计专项复读。

- 补完CNPC::DrawActor的角色本体绘制：通过DrawWithEffected绘制当前WIL帧，并按焦点/透明度/状态参数处理。
- CNPC::OnTurn从数据包提取格坐标、方向和灯光大小，更新角色描述后设置NPC站立动作；OnHit更新位置并切换攻击动作。
- CNPC::UpdatePacketState从队列取一条消息，处理血条开关、灯光、名字、名字颜色、生命/魔法状态、转向和攻击等消息，随后释放消息。与普通CActor不同，这里没有按当前动作状态限制队列消费。
- CNPC::UpdateMotionState按延迟推进帧、循环回起始帧，并每次更新调用UpdatePacketState。
- CHero::InitActor初始化头发、武器、坐骑图像引用及附加动作状态；DestroyActor先清理基类再重置。
- CHero::Create先创建基类Actor，再根据性别、头发和武器编号选择对应WIL图像列表；但当前代码强制将坐骑、服装颜色和头发颜色等FEATUREEX字段设为默认值，传入的pstFeatureEx并未复制，属于明确的角色外观功能缺口。
- PlayActSound开始根据武器编号和动作帧选择攻击音效。

风险/待核验：
1. CNPC::UpdatePacketState不检查当前动作状态，每次UpdateMotionState均消费一条消息，需确认快速转向/攻击消息覆盖当前动画是否符合协议预期。
2. CHero::Create把FEATUREEX强制设默认值并忽略pstFeatureEx，坐骑、服装颜色等客户端显示能力可能被禁用；需查找是否由其他流程补写。
3. 根据武器编号计算图集索引(m_stFeature.bWeapon-1)/10，需核对武器编号合法范围与资源列表长度。
4. 角色性别非男/女时Create返回FALSE，但基类Create已执行，需确认失败路径是否释放已建立的图像引用或状态。
5. NPC UpdateMotionState每次只消费一条队列消息，消息积压时未见类似m_bMsgHurryCheck的加速机制，需与Actor队列策略比较。

### 当前累计（495个审计文件）

- 常规完整阅读：199/495（40.20%）。
- 源码理解完成：127/495（25.66%）。
- 已完整阅读但理解未完成：72。
- 尚未完整阅读：296；partial：0。
- 本轮常规新增：2个文件、257行。
- 本轮大文件专项复读：Actor.cpp 2400–2699，实际300行。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读

新增 `LegendOfMir2_Client/WindHorn/WHDXGraphic.h`：实际完整读取245行，源SHA `58a7a82d7c7a2ef74091d5e8018f3bba55f95f6a`。

该头文件定义 `CWHDXGraphicWindow`，继承 `CWHWindow`，集中持有Direct3D7/DirectDraw7设备、前后缓冲、Z缓冲、Clipper、显示模式/RGB掩码、字体以及默认渲染过程指针。公开设备初始化、ResetDXG、Present/RestoreSurfaces、窗口消息处理接口。绘制API分为普通WORD图像、压缩/染色图像、裁剪、内存到内存、交叉区域Alpha混合、背缓冲混合、亮化、阴影和灰度等路径，同时提供韩文字体、字符串测量和拆行能力。

Android迁移判断：必须把纯像素算法与DirectDraw设备/Surface、Win32窗口事件分离；图像合成算法可以复刻，设备创建、呈现、字体与事件层应由Android后端替换。头文件大量暴露原始设备指针，具体所有权还需结合cpp构造/析构/ResetDXG核验。

### 大文件专项复读

读取 `LegendOfMir2_Client/GameProcess/Actor.cpp` 请求2400?本轮实际为2700–2999，300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。该文件常规线此前完整阅读，本段只计专项复读。

- 补完CHero::PlayActSound：按武器类别、攻击动作帧、服装类型选择音效编号；法术音效通过31项魔法ID映射表转换，超范围ID不索引表。
- PlayMoveSound覆盖步行、跑步、骑马、后退等移动动作，但实际播放代码被注释，当前函数主体不产生移动音效。
- ShowShield在角色状态位满足条件时选择护盾动画帧，获取魔法WIL图像并建立D3D世界变换，设置纹理、材质和混合状态绘制护盾，随后恢复部分材质、混合和世界矩阵。
- CHero::UpdateMove处理走路/跑步/骑马/后退/特殊移动：推进动画帧，在指定帧调用SetMoved提交格坐标；移动结束清理偏移和特效状态，按战斗模式及坐骑状态切换站立动作；移动过程中更新角色移动/后退状态。

风险：
1. ShowShield对BeginScene成功后虽调用EndScene，但纹理、材质、混合和世界变换的恢复并非完整状态快照；需确认调用方渲染状态约定。
2. GetTransform、SetTransform、SetTexture、SetMaterial、DrawPrimitive返回值均未检查；设备丢失或资源缺失时可能造成错误状态。
3. ShowShield调用NewSetIndex成功后取纹理，但未见GetTextrImg空值检查。
4. CHero::UpdateMove以m_dwEndFrame-m_bMoveNextFrmCnt计算提交帧，需保证帧数配置不产生无符号下溢。
5. PlayMoveSound中的播放调用整段注释，不能误判为已实现脚步声。

### 本轮进度

- 常规完整阅读：200/495（40.40%）。
- 源码理解完成：128/495（25.86%）。
- 已读但理解未完成：72。
- 尚未完整阅读：295；partial：0。
- Android独立复刻可执行度：0%，没有新增Android实现、构建或设备验收证据。

### 大文件专项累计覆盖复核（2026-12-10 UTC）

重新解析 `large-file-analysis.md` 中全部 Actor.cpp 区间并按行号去重，排除已被记录明确纠正的越过EOF区间6051–6350，采用实际尾段6051–6162。当前已登记且可核验的区间并集为 **1–6162，共6162个唯一行号**，覆盖Actor.cpp全文件6162行；重复区间不重复计数。该结果仅表示专项分段复读记录覆盖，不替代常规完整文件阅读或跨模块理解验收。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ProcessGateMsg.cpp`：完整读取75行，源SHA `5d519db59014797f5215ab251085753c58d6f591`。该线程遍历全局Gate列表，逐Gate从发送队列取消息，按#...!协议帧解析消息标识，并分发角色查询、创建、删除、选择请求到CGateInfo业务方法。理解了它在Gate与DBSvr角色业务之间的消息分发职责。

风险：消息长度/终止符、#与!位置关系、6-bit解码输出容量在本函数未充分校验；全局Gate列表和队列并发访问的同步契约需继续追踪；SleepEx(1)轮询存在空转成本；消息缓冲区delete所有权需与入队分配点核对。

### 大文件专项复读
`LegendOfMir2_Client/GameProcess/Actor.cpp`：实际读取3000–3299，300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本文件此前常规完整阅读，本次只计专项复读。

- 角色状态/外观变更消息：解码CHARDESC与FEATURE，更新生命显示状态，并调用ChangeFeature。
- OnRush/OnBackStep/OnDeath/OnWalk/OnRun/OnTurn：更新方向、坐标、移动速度与动作帧；走跑消息中的FEATUREEX解码代码被注释，而OnTurn会解码FEATUREEX。
- OnStruck更新HP、最大HP、百分比和受击动作，并按特定怪物外观创建专属魔法效果。
- OnHit根据服务器消息标识选择不同挥砍动作及剑气效果。

风险：OnStruck以wTag作为最大HP分母，未见零值保护；HP百分比转换为BYTE需验证溢出/截断；多个消息解码函数未在本段验证缓冲区长度；Walk/Run注释了FEATUREEX解码，外观变化依赖ChangeFeature与既有状态；怪物受击特效new后未检查CreateMagic结果及AddNode所有权。

### 本轮统计
- 常规完整阅读：201/495（40.61%）。
- 源码理解完成：129/495（26.06%）。
- 已读但理解未完成：72。
- 尚未完整阅读：294；partial：0。
- 大文件专项本轮：Actor.cpp 3000–3299，实际300行。
- Android独立复刻可执行度：0%；无新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ProcessDBMsg.cpp`：完整读取590行，源SHA `7a866757276d25428950114be6df3db989ea7ba3`。该文件是DBSvr核心数据库消息处理模块：读取角色主记录、装备、魔法、普通物品、马匹记录；将聚合数据编码回GameServer；保存角色及魔法/普通物品；生成新物品；由ProcessDBMsg队列线程分发加载、保存和物品创建请求。

关键风险：SQL语句使用sprintf拼接用户/角色名称，存在注入和缓冲区溢出风险；多处strcpy缺少容量限制；SendSocket固定8096字节缓冲区未验证累积编码长度，且send未处理短写；Recordset和new分配结果检查不足；MakeNewItem的btValue参数映射存在疑似重复/错位；静态物品编号计数需要并发与唯一性核验；保存先删除再逐条插入缺少事务；SaveHumanRcd返回值在队列分发处被忽略。

### 本轮统计
- 常规完整阅读：202/495（40.81%）。
- 源码理解完成：130/495（26.26%）。
- 已读但理解未完成：72。
- 尚未完整阅读：293；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/GlobalUserList.cpp`：完整读取82行，源SHA `8f9c34e1b5ae05ce88145aeaaeba10c3007a0d3c`。该模块以固定内存池和哈希表维护全局用户ID到IP的映射；提供Insert/Search/Remove，并使用锁保护哈希表操作。

风险：Search解锁后返回内部节点指针，调用方使用期间若并发Remove可能形成悬空指针；输入ID/IP依赖有效NUL终止字符串；哈希比较的大小写规则需要与账号认证保持一致；固定内存池并发安全需确认。

### 大文件专项复读
继续读取 `Actor.cpp` 的角色动作更新及绘制过渡代码。参考文件SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。分两次请求：
- 请求3600–3749，工具实际返回149行（未达到请求150行）。
- 请求3750–3899，工具实际返回150行。
因此本轮实际取得299行文本，不将其误报为完整300行或声称区间连续无缺口。内容涉及施法动作帧延长、消息状态更新、技能结束后的站立/攻击/骑马站立恢复、ChangeFeature重新绑定角色/头发/武器/坐骑图集，以及DrawActor开始阶段的坐骑、武器、角色、头发帧索引和目标矩形计算。第二段末尾落在武器阴影绘制调用中间，尚需续读核验。

初步风险：施法特效帧不足时通过回退角色动作帧等待效果完成，帧计数差值需防止无符号下溢；ChangeFeature对性别和素材编号的索引边界依赖上游；坐骑SetRect的right参数看起来使用了屏幕Y坐标作为X基准，需对照后续绘制与同类矩形核验；DrawActor在NewSetIndex成功后直接解引用当前WIL帧信息，需确认成功返回必然保证非空；角色/武器/头发/坐骑图层顺序和阴影策略仍未读完。

### 本轮统计
- 常规完整阅读：203/495（41.01%）。
- 源码理解完成：131/495（26.46%）。
- 已读但理解未完成：72。
- 尚未完整阅读：292；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/GlobalUserList.h`：完整读取50行，源SHA `a67815f000bfd54a31ade4e62072257a1f019f5c`。确认全局用户列表容量20000、哈希桶1000；`CGlobalUserList`继承`CIntLock`，以`CIndexMap<CUserInfo>`索引用户，以`CFixedSizeAllocator<CUserInfo>`分配节点，ID/IP字段各32字节。结合已读实现文件，确认Search返回裸内部指针的生命周期风险；硬编码容量/桶数还需结合并发在线量与哈希冲突评估。

### 大文件专项复读
继续完整取得 `Actor.cpp` 3900–4199，共300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本段完成上一轮DrawActor中断位置的续读，覆盖坐骑、角色阴影，坐骑/武器/角色/头发的实际绘制顺序、颜色染色/透明混合、技能效果与护盾绘制、动态光照；并进入CMyHero构造、初始化和销毁队列清理。

关键发现：
- 武器会依据`g_xSpriteInfo.m_bWOrder[frame]`在角色前后切换绘制；整体顺序包括坐骑、前置武器、角色、头发、后置武器、效果和护盾。
- 角色和坐骑阴影通过DrawWithShadowABlend；角色/装备颜色和透明度由DrawWithEffected处理；末尾按角色光照等级更新LightFog。
- 淡入淡出透明度使用BYTE变量`bOpaRate`，但边界判断写成`bOpaRate < 0 && bOpaRate > 100`，对无符号BYTE而言条件不可能成立；加减20可能发生回绕。该处是明确的边界逻辑缺陷。
- 前一段坐骑矩形SetRect的bottom参数使用`m_shScrnPosX + shPY + height`，与其余矩形的Y基准不一致，属于高度疑似坐标变量误用，移植时应修正并用原版画面核验。
- `m_wABlendDelay`为非零才除法，避免零除；但计算结果写入BYTE前仍需钳制。
- `g_xSpriteInfo.m_bWOrder`帧索引没有在此处显式边界检查；依赖动作帧合法性。
- DestroyActor按队列计数逐个Pop并SAFE_DELETE，需确认GetCount与PopQ并发/队列一致性。

### 本轮统计
- 常规完整阅读：204/495（41.21%）。
- 源码理解完成：132/495（26.67%）。
- 已读但理解未完成：72。
- 尚未完整阅读：291；partial：0。
- Android独立复刻可执行度：0%；无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ServerCommSockMsg.cpp`：完整读取266行，源SHA `54c831e23ddd369d663fbedc228f0bc5119a2875`。该文件负责DBSvr网关连接接受、IOCP接收完成处理、`#...!`帧切分、6bit校验与解码，以及按消息ID投递数据库/服务器消息队列。

重点风险：
- 接收拼接的memmove复制`dwBytesTransferred+1`，比实际接收长度多1字节。
- 从`pszFirst`查找终止符时仍传入完整`nBuffLen`，长度基准可能越过接收缓冲区尾部。
- `DB_SAVEHUMANRCD`扩展长度未经非负/上限验证就分配和复制。
- 解码返回长度、附加缓冲分配结果、队列PushQ结果检查不足。
- IOCP零字节完成路径先解引用`pServerInfo`再判空；32位DWORD completion key不适合直接承载64位指针。
- 接受/关联IOCP/加入链表失败及WSARecv重投递失败的资源回收和断线处理不完整。

### 大文件专项复读
继续请求 `Actor.cpp` 4200–4499，实际取得299行（请求300行），源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。返回内容从DestroyActor收尾/创建角色逻辑进入CMyHero网络状态处理，包含Create、SetMapHandler、OnHealthSpellChanged、UpdatePacketState、SetOldPosition、CheckMyPostion、AdjustMyPostion及SetMotionState开头。因实际返回299行，记录实际返回量，不把请求长度当作已读行数。

分析要点：
- UpdatePacketState优先消费死亡消息；常规消息只在站立、攻击模式、骑马站立或施法特定帧窗口消费。
- 队列积压达到3条设置消息加速标记；Rush/BackStep更新旧坐标、触发地图滚动并在位置不符合视口中心时调整地图缓冲。
- SetMotionState的步行分支会检查下一格门状态，必要时先发开门消息，再发送CM_WALK，并锁定输入/动作。
- OnHealthSpellChanged以最大HP为分母计算百分比，需防止wMaxHP为0；SetMapHandler未保证后续m_pxMap非空，多个移动处理路径直接解引用地图指针。
- UpdatePacketState死亡消息来自优先队列，其余消息来自普通队列；需要保留原有优先级和动作窗口语义，不能把网络消息一律即时执行。
- Rush/BackStep调用ScrollMap时使用当前帧差，要求动作帧单调且不越界；位置回滚和锁释放要在后续代码中继续核验。

### 本轮统计
- 常规完整阅读：205/495（41.41%）。
- 源码理解完成：133/495（26.87%）。
- 已读但理解未完成：72。
- 尚未完整阅读：290；partial：0。
- Android独立复刻可执行度：0%；没有新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ProcessServerMsg.cpp`：完整读取，实际仅1行（`#include "stdafx.h"`），源SHA `a27b824da782d355c894b3d323d33c5c72f3bd67`。文件没有任何消息分发函数或业务实现，是空编译单元/占位文件；不能将其视为服务端消息处理功能已完成，后续需从其他文件和调用点继续追踪。

### 大文件专项复读
继续读取 `Actor.cpp` 请求4500–4799，实际返回300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本段继续覆盖CMyHero::SetMotionState的步行、跑步、攻击、施法、坐下和转向分支，并进入UpdateMotionState开头。

分析要点：
- 玩家步行/跑步会发送CM_WALK/CM_RUN，保存旧位置与方向，设置动作/输入锁，并驱动地图ScrollMap；跑步还会根据移动速度检查前方多格门状态。
- 普通攻击根据攻击模式及技能状态选择CM_HIT、CM_LONGHIT、CM_FIREHIT、CM_POWERHIT、CM_WIDEHIT，并加载对应剑气/技能效果。
- 施法会发送Spell消息、锁定输入和动作、加载对应特效，并按技能类型覆盖效果帧数。
- 转向通过CM_TRUN发送；坐下/挖肉分支另有协议请求。
- UpdateMotionState以传入nLoopTime累加动作锁、战斗状态和透明混合计时；开始处理死亡动作结束状态。

风险与迁移要求：
- 跑步检查门的双重循环遍历所有方向和速度步数，但内层发现门后只break内层循环，可能对同一动作重复发开门请求。
- 怪物分支攻击直接使用lpptPos->x/y，当前片段未见空指针保护，调用方必须保证目标点存在。
- 技能分支依赖技能ID、MP和效果资源索引一致；Android应将协议动作、动作帧和特效加载分离为可测试状态机。
- 多处移动/战斗行为先发网络消息再设置锁和本地动作，需保持先后顺序，避免摇杆重复触发。
- UpdateMotionState的死亡帧条件使用m_dwEndFrame-1，需保证end frame大于0；继续阅读后续以核实动作结束和锁释放路径。

### 本轮统计
- 常规完整阅读：206/495（41.62%）。
- 源码理解完成：134/495（27.07%）。
- 已读但理解未完成：72。
- 尚未完整阅读：289；partial：0。
- Android独立复刻可执行度：0%；没有新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/MainWndProc.cpp`：完整读取207行，源SHA `630020f3541bd8de36e99dbd13c304626a6b2a57`。确认其为DBSvr服务控制与主窗口消息入口：启动时读取配置、加载TBL_GAMEGATEINFO服务器列表、初始化监听与网关通信Socket，启动ProcessDBMsg/ProcessGateMsg工作线程；停止时设置终止标志；关闭窗口时清理Socket并执行WSACleanup/CoUninitialize。

风险：数据库记录集、数据库字段复制、服务器列表插入、Socket初始化和线程创建的失败路径检查不足；服务停止仅设置标志，当前文件未见等待线程退出和完整关闭全部连接；线程句柄被覆盖且未关闭；读取LocalPort后实际监听端口仍写死6000；关闭流程只明确清理g_ssock，g_gssock需进一步追踪。

### 大文件专项复读
继续 `Actor.cpp` 请求4800–5099，实际返回300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本段覆盖UpdateMotionState角色/怪物动作帧推进与结束处理，并进入UpdateMove开头。

分析要点：
- 死亡状态会切换死亡动作、将当前帧设为末帧并保持输入锁。
- 移动更新优先于常规动作帧推进；非移动阶段按nLoopTime累加延迟，达到动作间隔才推进帧并播放动作音效。
- 施法动作会等待特效帧追上，必要时回退角色动作帧；动作完成后按动作类型清除特效、输入锁和动作锁，恢复站立/攻击模式。
- 怪物与玩家分别执行不同的动作结束处理；站立状态下旧客户端继续轮询鼠标按键并触发点击处理。
- 运动锁超时会解除m_bMotionLock，但SetOldPosition调用被注释，说明超时解锁不必然回滚位置。

风险：
- `m_dwEndFrame-1/-3/-4`及`m_bEffectFrameCnt-2/-5`存在无符号下溢/帧区间越界风险，需校验动作帧数和特效帧数。
- 动作帧延迟使用`>`而非`>=`，帧推进边界应按原始时间语义复刻。
- 运动锁超时只解锁、不回滚旧位置；不能擅自把注释掉的SetOldPosition恢复为默认行为。
- 死亡分支return会跳过后续常规消息与帧推进，Android应保留状态优先级。
- 鼠标轮询依赖Win32全局窗口，Android输入层应替换为触摸事件，但调用动作决策层的语义需保持一致。

### 本轮统计
- 常规完整阅读：207/495（41.82%）。
- 源码理解完成：135/495（27.27%）。
- 已读但理解未完成：72。
- 尚未完整阅读：288；partial：0。
- Android独立复刻可执行度：0%；没有新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ProcessDBMsg.h`：完整读取6行（包含空行），源SHA `b9e8c9791bdbf2e558109069cb4d042529306ca2`。文件仅包含`#pragma once`和`MakeNewItem(CServerInfo*, _LPTLOADHUMAN, _LPTMAKEITEMRCD, int)`声明；并非ProcessDBMsg线程实现，也没有定义消息结构。函数名和参数表明其接口涉及服务端连接、角色加载记录、物品记录及识别值，但业务细节必须由实现文件确认。

### 大文件专项复读
继续 `Actor.cpp` 请求5100–5399，实际返回300行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`。本段深入`CMyHero::UpdateMove`：移动动作在移动时间片推进帧；到达`m_dwEndFrame-m_bMoveNextFrmCnt`时调用SetMoved改变逻辑位置；移动动画未结束时按方向、帧差和速度ScrollMap；动作结束时提交地图移动缓冲、清零像素/瓦片偏移、检查服务器位置并必要时调整位置。PushBack、MOODEPO、玩家步行/跑步和怪物步行有不同结束处理。

重点发现：
- RUN/HORSERUN结束时调用`SetMovedTileBuffer(m_shShiftTileX, m_shShiftTileX)`，第二个参数重复使用X偏移，疑似应为Y偏移；这是明确需要对照原始地图缓冲接口核验的潜在坐标错误。
- 多个移动分支直接解引用`m_pxMap`，依赖外部保证地图对象存在。
- `m_dwEndFrame-m_bMoveNextFrmCnt`可能在帧数不足或计数过大时无符号下溢。
- `SetMoved`与地图像素滚动分属逻辑瓦片和视觉偏移两条更新路径，Android必须同步它们，避免人物滑步、地图滞后或重复移动。
- 移动结束后会执行CheckMyPostion并在不匹配时AdjustMyPostion；这是服务器位置校正的重要闭环。
- 旧鼠标按键轮询会在移动结束后触发下一次点击动作，Android需用触摸输入状态替代，但保留动作衔接语义。

### 本轮统计
- 常规完整阅读：208/495（42.02%）。
- 源码理解完成：136/495（27.47%）。
- 已读但理解未完成：72。
- 尚未完整阅读：287；partial：0。
- Android独立复刻可执行度：0%；没有新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/GameGateSockMsg.cpp`：完整读取2行，源SHA `716dda68f14b9fc4e8bd4c6fee02e9a21374ee46`。文件只有`#include "stdafx.h"`和空行，没有函数、类型或消息处理实现，是空实现/占位文件。不能按文件名推断其承担网关Socket消息处理；真实逻辑需在其他源文件及回调注册处追踪。

### 大文件专项复读
补齐 `LegendOfMir2_Client/GameProcess/Actor.cpp` 中UpdateMove与DrawActor之间的剩余区间：请求5400–5450，实际返回50行，源SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`，实际覆盖5400–5449。该段收束UpdateMove的WarMode计时、返回值和函数结束，并进入`CMyHero::DrawActor`。DrawActor将主角屏幕位置固定在角色中心偏移处，再按是否为怪物分别委托`CActor::DrawActor`或`CHero::DrawActor`；底层绘制返回TRUE时直接短路返回。此段与此前已覆盖的5451起始区间相接，不重复计数。

### 本轮统计
- 常规完整阅读：209/495（42.22%）。
- 源码理解完成：137/495（27.68%）。
- 已读但理解未完成：72。
- 尚未完整阅读：286；partial：0。
- Android独立复刻可执行度：0%；没有新增Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/TableList.cpp`：完整读取73行，源SHA `695e33af5be6937596a5056970a9d6f2ae5ff690`。该文件实现静态单例`CTblStartPoint`，从数据库`TBL_STARTPOINT`加载地图名、出生坐标及描述，按mapName建立可搜索链表，并通过`GetTblStartPoint()`暴露实例。

风险：数据库字符串经`strcpy`写入固定数组，没有长度约束；`Get(char *mapName)`将字符串指针强转为TABLE指针，依赖TABLE布局/首字段偏移；SQL Execute失败仍返回true；重复Init可能累积节点；new失败判断在默认抛异常的new语义下无效。该表是服务端地图出生点数据，不应与客户端地图资源索引混淆。

### 大文件专项复读
启动`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`前段专项复读：
- 请求1–300，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。
- 请求301–600，实际300行，同一源SHA。
- 合计本轮实际复读600行，区间连续，无重叠。

已确认职责：CWHDXGraphicWindow持有DirectDraw/Direct3D设备、前后缓冲和Z缓冲；构造初始化设备指针、显示参数及全局单例指针；Create创建Win32窗口、枚举设备、创建DXG并创建默认字体；窗口消息处理大小、移动、销毁和Alt+Enter模式切换；CreateDXG创建DirectDraw对象、协作级别、主表面、D3D设备及Viewport。

关键风险：
- Create中将`SUCCEEDED(...)`布尔值写入HRESULT变量，虽可作为布尔判断，但丢失真实HRESULT错误码。
- CreateDXG中`if ( FAILED(hr == CreatePrimarySurface()) )`将HRESULT与函数返回值先比较，得到bool再传给FAILED；该判断无法正确捕获CreatePrimarySurface失败，且hr未接收该调用的HRESULT。
- DestroyDXGObjects在全屏模式下先调用`m_pDD->RestoreDisplayMode()`，后面才检查m_pDD是否为空，存在空指针风险。
- DirectDraw/D3D Release返回引用计数大于0时提前返回，可能留下部分资源未清理且成员指针状态不一致。
- FindDriverAndDevice依赖设备枚举数量及数组索引有效，未见零设备/索引范围保护；反向BYTE/CHAR循环边界也需核验。
- CreateDXG直接使用FindDriverAndDevice返回值索引设备数组，需保证枚举成功且数量非零。
- UsedAndFreeMemoryCheck直接调用m_pDD，调用契约必须保证设备已创建。

### 本轮统计
- 常规完整阅读：210/495（42.42%）。
- 源码理解完成：138/495（27.88%）。
- 已读但理解未完成：72。
- 尚未完整阅读：285；partial：0。
- Android独立复刻可执行度：0%；本轮仅源码阅读与专项分析，无Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/TableList.h`：完整读取35行（保留空行），源SHA `490041751b671f538c701bf3933cd0b5dcd8974f`。定义 `CTblStartPoint::TABLE`，其中 `mapName[15]` 是首字段，后续为index、posX、posY、desc[101]；并声明链表、Init、Get和静态比较回调。与TableList.cpp交叉核对，确认Get中将mapName地址强转为TABLE*依赖mapName位于结构体偏移0。风险：固定字符数组必须校验长度并保证NUL终止；该强转仍有类型安全/严格别名风险；结构体未见跨编译器布局约束。

### 大文件专项复读
继续 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：请求601–900，实际返回300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。本段覆盖CreateDXG尾部、ResetDXG、CreatePrimarySurface、UpdateBoundsWnd、CreateZBuffer及Init3DDeviceObjects。发现：
- `if ( hr = FAILED(CreateDXG()) )`把布尔值赋给HRESULT，虽可判断成功/失败，但丢失原始HRESULT错误码。
- CreatePrimarySurface在部分失败路径Release clipper后未统一将成员指针置空，重试或析构时可能出现悬空指针/重复释放风险。
- CreateZBuffer对GetCaps、GetSurfaceDesc、AddAttachedSurface、SetRenderTarget等调用未检查返回值，并依赖设备/表面指针有效。
- Init3DDeviceObjects在检查m_pd3dDevice空值前调用SetMaterial，存在空指针风险；投影参数固定按800×600设置。

### 本轮统计（以更新后的审计JSON计数）
- 常规完整阅读：211/495（42.63%）。
- 源码理解完成：139/495（28.08%）。
- 已读但理解未完成：72。
- 尚未完整阅读：284；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/ConfigDlgFunc.cpp`：完整读取56行，源SHA `2e3e41688e3aefa53dc8e5a4fd43e2e14aa56655`。该文件实现DBSvr配置对话框：从注册表读取Device并显示，确认时写Installed与Device。发现：
- `GetWindowText` 的长度参数单位是TCHAR字符数，但传入 `sizeof(szDatabase)` 字节数；Unicode下可能越界写。
- `jRegGetKey`没有缓冲区容量参数且返回值未检查，读注册表失败时仍继续显示。
- IDOK保存后因缺少break落入IDCANCEL，最终返回IDCANCEL，调用方无法区分确认和取消。
- 注册表写入结果也未检查。此文件仅负责配置UI，不负责数据库连接或查询业务。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求901–1200，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。覆盖渲染状态/纹理阶段设置、字体创建、字符串辅助函数、PutsHan两个重载及GetStrLength。发现CreateGameFont可能在backbuffer为空时使用未初始化nYsize；StringPlus无容量参数地strcpy追加；PutsHan/GetStrLength未检查GetDC结果；GetStrLength使用vsprintf写1024字节固定缓冲区，存在溢出风险。

### 本轮统计（以审计JSON计数）
- 常规完整阅读：212/495（42.83%）。
- 源码理解完成：140/495（28.28%）。
- 已读但理解未完成：72。
- 尚未完整阅读：283；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/DBSvr.cpp`：完整读取293行，源SHA `3050771abac12f8cbd378871ff4e5d1c58edfb11`。确认它是DBSvr管理GUI入口：创建窗口/工具栏/状态栏/ListView，启动Winsock，读取注册表配置，初始化DBManager并连接Mir2_Common读取TBL_STARTPOINT。日志列表最多保留50项。
主要风险：GetMessage未区分-1错误；多个Win32初始化/控件创建返回值未检查；失败路径未清理OLE/Winsock资源；注册表Device读取失败未检查且目标缓冲区未先清零；DBManager::Init结果未检查；Unicode下列标题LoadString传入sizeof(TCHAR数组)而非字符数；InsertLogMsgParam对未知flags使用未初始化szMsg，且_stprintf无容量限制。该文件属于数据库服务管理程序，不是客户端入口。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求1201–1500，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。覆盖StringDivide、GetRGBMaskInfoIN16Bits、ConvertColor24To16和DrawWithGDI开头。发现StringDivide输出容量契约不足且多字节字符判断依赖本地代码页；GetPixelFormat结果未检查，RGB mask为0时位扫描可能不终止；颜色转换依赖未经验证的mask位宽；DrawWithGDI未检查CreatePen/CreateSolidBrush失败。

### 本轮统计（以审计JSON计数）
- 常规完整阅读：213/495（43.03%）。
- 源码理解完成：141/495（28.48%）。
- 已读但理解未完成：72。
- 尚未完整阅读：282；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/DBSvr.h`：完整读取129行，源SHA `9a795554cb328c538c4fe61c3e2cc5d6133103b3`。定义DBSvr中的Server/User/Gate结构、接收缓存、队列、角色操作接口及异步发送结构。CGateInfo以'$'作为包结束符，Recv追加到固定缓冲区，ExtractPacket提取首包。
主要风险：ExtractPacket未自行检查memchr是否成功、输出缓冲区没有容量参数；Recv依赖调用方保证bufLen有效且处理满缓存；SendKeepAlivePacket通过sizeof发送字符串终止NUL，需确认协议兼容；固定长度账号/地址字段依赖调用方做长度与终止符校验。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求1501–1800，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。覆盖DrawWithImage、DrawWithImagePerLineClipRgn、DrawWithSurface和DrawWithImageForCompMemToMem的开头。梳理了裁剪后的DirectDraw backbuffer绘制、表面Blt以及内存RLE绘制路径。风险包括Lock/Blt返回值检查不足、源缓冲区容量未显式验证、RLE行宽表/命令读取存在潜在越界面，需继续读完函数确认。

### 本轮统计（以审计JSON计数）
- 常规完整阅读：214/495（43.23%）。
- 源码理解完成：142/495（28.69%）。
- 已读但理解未完成：72。
- 尚未完整阅读：281；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/bstree.h`：完整读取478行，源SHA `90577d32afd069bd73c2b4b382963d778af4ff33`。理解其模板二叉搜索树节点/父子链接、比较回调注入、插入/删除/查找、字符串键查找与三种遍历。发现SearchKeyString传错比较回调上下文；未初始化比较函数会空指针调用；ClearAll递归可能栈溢出且未清计数；析构为空导致未显式ClearAll时泄漏；Remove根节点单子替换时父指针未清零；Postorder为右-左-根顺序。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`：请求1801–2100与2101–2400，均实际300行，SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。进一步确认RLE命令：0xC0透明跳过、0xC1原像素复制、0xC2/0xC3使用两种选择色对源像素RGB分量按比例着色。裁剪处理分左边界、右边界及完整落入区域。风险仍包括输入RLE长度缺乏显式边界校验、RGB mask分母可能为零、DirectDraw Lock HRESULT检查不足和重复绘制实现维护不一致。

### 本轮统计
- 常规完整阅读：215/495（43.43%）。
- 源码理解完成：143/495（28.89%）。
- 已读但理解未完成：72。
- 尚未完整阅读：280；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/AdminCmd/StdAfx.cpp`：完整读取8行，源SHA `98f907871ee64e19bfd86ac1718a6107b083c99c`。文件只包含AdminCmd预编译头 `stdafx.h`，没有独立业务逻辑或运行时行为；真正依赖由头文件和工程预编译头设置决定。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求2401–2700，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。继续分析DrawWithImageForCompClipRgnBase的裁剪RLE绘制主体，确认其复用0xC0透明跳过、0xC1原像素复制、0xC2/0xC3选择色比例染色。ClipRgnBase使用wClipWidth/wClipHeight限制绘制区域。风险：裁剪坐标和源图偏移的边界关系需要逐分支验证；RLE源长度未显式约束；颜色通道分母可能为零；Lock HRESULT检查不足；不同分支x推进量需继续交叉验证。

### 本轮统计
- 常规完整阅读：216/495（43.64%）。
- 源码理解完成：144/495（29.09%）。
- 已读但理解未完成：72。
- 尚未完整阅读：279；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/database.cpp`：完整读取469行，源SHA `405b92b9137b4f11b548777da51d2c8d24d068d3`。梳理ODBC环境/连接/语句句柄生命周期、DSN枚举、SQL执行、列元数据读取、列绑定和Fetch。风险：环境属性初始化失败泄漏ENV；析构不自动清理；诊断回调是无上下文的全局函数指针，线程安全不足；Execute重复执行可能覆盖旧列数组而泄漏；Fetch将SQL_NO_DATA与错误统一返回false；列数据指针生命周期未在接口表达；ODBC只按SQL_C_CHAR绑定。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求2701–3000，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。研究DrawWithABlendCompDataWithBackBuffer：按bOpa百分比将压缩源像素与backbuffer目标像素混合，处理RLE透明/原像素/两种染色段并裁剪。观察到公式为(dst-src)*bOpa/100+src，因此bOpa=0趋向源图、100趋向背景，命名与直觉alpha含义相反，需查调用方。风险包括bOpa范围未限制、BYTE参与减法的算术转换、Lock HRESULT未检查、RLE源长度缺乏边界约束及目标地址裁剪验证。

### 本轮统计
- 常规完整阅读：217/495（43.84%）。
- 源码理解完成：145/495（29.29%）。
- 已读但理解未完成：72。
- 尚未完整阅读：278；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/database.h`：完整读取139行，源SHA `53faff3cc2f88040aa5a7a8a4bf7f487e37f4839`，并与database.cpp交叉核对。明确CDatabase、CConnection、CRecordset的工厂创建/销毁和friend所有权边界，CRecordset列元数据/数据缓冲区结构，以及SQL_C_CHAR绑定策略。风险：析构不自动Uninit，资源释放依赖调用方显式调用；Fetch的bool接口混淆SQL_NO_DATA与错误；固定列名缓冲区需要截断校验；char*列数据接口没有生命周期约束；缺少参数化查询/事务抽象。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` 请求3001–3300，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。补充核对染色段混合公式：`(dst-wanted)*bOpa/100+wanted`，bOpa=0得到wanted色，bOpa=100保留目标背景，证实其更像背景保留权重。继续进入DrawWithShadowABlend，识别48不绘制、49斜向压缩投影、50矩形投影，影子颜色取pwShadowClrSrc[0]。风险：阴影源指针未检查；未知shadow type可能留下目标坐标未初始化；锁状态/解锁路径需核查；RLE源数据长度无界；bOpa未限幅。

### 本轮统计
- 常规完整阅读：218/495（44.04%）。
- 源码理解完成：146/495（29.49%）。
- 已读但理解未完成：72。
- 尚未完整阅读：277；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/datatype.h`：完整读取13行，源SHA `1c21bf17b71f6b4b89f25d283ca59b7a890eb359`。确认仅定义byte/ushort/uint/ulong四个基础别名，不提供固定宽度、字节序或结构体布局保证。移植风险：`unsigned long`在Win32通常为32位、Android/Linux LP64通常为64位，跨平台协议/文件格式不可直接依赖该别名宽度，应按字段语义使用uint32_t/uint64_t并核验序列化布局。

### 大文件专项复读（重复核验，不增加唯一覆盖量）
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`请求3301–3600，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。该区间与此前专项记录的3151–6295重叠，本轮仅做重复复核，不增加唯一覆盖行数。复核DrawWithShadowABlend：读取`pwShadowClrSrc[0]`早于空指针检查；Lock后若`ddsd.lpSurface`为空直接return，未Unlock；blend分支对横向跨界片段的左右边界判断分支为空，可能整段丢弃而非裁剪；RLE源无总长度参数；非blend路径memcpy长度依赖解码计数，需核对源缓冲区容量。该函数后接DrawWithABlendCompDataWithLightedColor。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：219/495（44.24%）。
- 源码理解完成：147/495（29.70%）。
- 已读但理解未完成：72。
- 尚未完整阅读：276；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/error.h`：完整读取29行，源SHA `46366520afe1a85268f06c86385d702a15c1b3be`。并交叉读取对应`error.cpp`（23行，SHA `9c8e090800b45d801c4c89fcdfbe9595f2cf96c7`）。CError持有1024字节固定消息缓冲区，构造函数直接`strcpy`，没有输入长度/空指针保护，超长输入存在越界写风险；GetMsg返回对象内部借用指针，生命周期绑定对象；构造参数char*不必要地排除const输入。Android侧应使用有容量约束的字符串/异常对象并明确编码和生命周期。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`请求1–300，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。分析CWHDXGraphicWindow构造/析构、DirectDraw设备枚举、Win32窗口创建和消息转发。发现`hr = SUCCEEDED(...)`保存的是BOOL而非原HRESULT，丢失错误码；DXG创建失败路径未见基类窗口/部分资源回滚；静态全局窗口指针在多实例下可能覆盖/提前清空；显存查询缺少m_pDD和HRESULT检查。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：220/495（44.44%）。
- 源码理解完成：148/495（29.90%）。
- 已读但理解未完成：72。
- 尚未完整阅读：275；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/error.cpp`：完整读取23行，源SHA `9c8e090800b45d801c4c89fcdfbe9595f2cf96c7`。实现CError构造/析构/GetMsg；构造函数对error.h中的1024字节固定缓冲区直接strcpy，没有空指针、输入长度或目标容量检查，超长消息可覆盖对象内存；GetMsg返回对象内部借用指针，生命周期受对象约束。结合error.h核对接口const正确性与所有权。

### 大文件专项复读
`LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`请求301–600，实际300行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`，是此前1–300与601–900之间的真实未覆盖区间，新增唯一覆盖300行。分析窗口移动/销毁、全屏切换、设备选择、DirectDraw/D3D对象销毁及创建。发现`FAILED(hr == CreatePrimarySurface())`将比较布尔值传给FAILED宏，导致主表面创建失败检测失效；fullscreen销毁路径先解引用m_pDD再检查；多个失败路径提前return，可能泄漏已创建COM资源；ResetDXG失败后仍恢复纹理并设置ready。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：221/495（44.65%）。
- 源码理解完成：149/495（30.10%）。
- 已读但理解未完成：72。
- 尚未完整阅读：274；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/Def/_OrzEx/fsa.h`：完整读取103行，源SHA `4e8a23816bd57e95725394149d34a5160089e3c2`。分析CFixedSizeAllocator<T>固定槽位分配器：预分配CMemBlock数组，空闲单链表由ConstructFreeList构造，Alloc弹出槽位，Free回收槽位。发现容量未校验，零容量仍访问并写入`m_pMemory[0]`；普通new失败抛异常，空指针判断不起作用；Free不验证池归属和重复释放；T对象生命周期/析构语义不明确；强制类型转换依赖块与首成员地址布局；无并发保护。

### 大文件专项重复复核
`WHDXGraphic.cpp`请求3601–3900，实际299行，源SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`。此段落在已有3151–6295专项覆盖范围内，故是重复复核，不增加唯一覆盖行数。检查`DrawWithABlendCompDataWithLightedColor`的RLE亮度增强路径，发现右边界裁剪分支中蓝通道使用红色shift、红通道使用蓝色shift，与其他分支不一致，疑似红蓝通道交换；另有mask归一化分母为零风险、RLE边界缺失及Lock失败后未Unlock风险。该疑点需用真实RGB565/其他像素格式样本验证。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：222/495（44.85%）。
- 源码理解完成：150/495（30.30%）。
- 已读但理解未完成：72。
- 尚未完整阅读：273；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/Def/_OrzEx/indexmap.h`：107行，完整阅读并理解。结合`list.h`、`map.h`核对CIndexMap双结构同步。发现哈希表插入成功但列表节点插入失败会留下索引不一致；Map的IHT_UNTOUCH将容量错误设为1；未初始化比较回调或哈希桶时存在空指针/除零风险。
- `LegendOfMir2_Server/Def/_OrzEx/list.h`：402行，完整阅读并理解。双向链表；发现InsertAt漏增计数、析构不自动清理、比较回调未设置时可能空指针调用、节点接口缺少参数/归属检查。
- `LegendOfMir2_Server/Def/_OrzEx/map.h`：237行，完整阅读并理解。字符串key分桶、桶内BST；发现IHT_UNTOUCH将m_nRealSize赋为1而非需求容量，是确定的容量配置错误；初始化、key回调、桶数均缺少充分校验。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求1–300，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖怪物状态初始化、克隆、目标合法性、束缚、移动和死亡经验结算开头。发现种族索引无边界检查、复制对象指针的生命周期风险、GetCharName无输出容量保护、移动依赖地图指针有效；Die后续仍未读完。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：225/495（45.45%）。
- 源码理解完成：153/495（30.91%）。
- 已读但理解未完成：72。
- 尚未完整阅读：270；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/Def/_OrzEx/pqueue.h`：210行，完整阅读并理解。`CPriorityQueue`基于`CVector`实现二叉堆，索引0为dummy；Enqueue上滤，Dequeue下滤，DequeueIndex删除后重建堆。风险：比较回调指针未在构造函数初始化；负索引未拒绝；`operator[]`无边界检查；`ClearAll`未同步重置队列计数；构造容量和底层vector边界依赖未核验。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求301–600，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖死亡经验结算后半、掉落散落、怪物属性初始化、装备/金币/其他物品生成。发现dynamic_cast结果未检查、DropItemDown返回值忽略后仍移除节点、装备分配未检查、金币随机范围可能除零、物品索引未验证。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：226/495（45.66%）。
- 源码理解完成：154/495（31.11%）。
- 已读但理解未完成：72。
- 尚未完整阅读：269；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/AdminCmd/resource.h`：86行，完整阅读并理解。它为`AdminCmd.rc`定义管理员命令字符串资源ID（1–71）和资源编辑器默认ID；不包含命令执行逻辑。注意两个宏名存在`COMMANT`拼写异常，资源ID调整必须同步核对.rc和代码引用。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求601–900，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖可见对象搜索、攻击者/经验归属记录、怪物游荡、目标追踪、受击反应及消息队列处理入口。发现地图/搜索表边界依赖、对象列表删除所有权需核对、裸指针生命周期、目标选择受列表顺序影响等风险。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：227/495（45.86%）。
- 源码理解完成：155/495（31.31%）。
- 已读但理解未完成：72。
- 尚未完整阅读：268；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或模拟器/设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/Def/_OrzEx/queue.h`：50行，完整阅读并理解。CQueue继承CList，尾插Enqueue、头插EnqueueHead、头部Dequeue；FIFO语义依赖基类链表。风险：数据/节点所有权依赖CList契约；不检查空数据；无线程同步；继承接口可被绕过以破坏队列纪律。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求901–1200，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖Operate消息队列、怪物普通攻击/吐息攻击范围、攻击节拍及Think入口。发现消息指针生命周期风险、队列Pop未判空、把指针转int可能在64位截断、攻击辅助函数依赖调用者保证目标非空等问题。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：228/495（46.06%）。
- 源码理解完成：156/495（31.52%）。
- 已读但理解未完成：72。
- 尚未完整阅读：267；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或模拟器/设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/Def/_OrzEx/prime.cpp`：38行，完整阅读并理解。IsPrime将sqrt结果截断并遗漏平方根因子，完全平方数可能被误判为素数；n<=1和负数也被判为素数。RoundUp/RoundDown没有边界和溢出保护。
- `LegendOfMir2_Server/Def/_OrzEx/prime.h`：20行，完整阅读并理解。声明CPrime三个静态方法，无输入范围/失败语义；与实现交叉核验确认算法边界缺陷。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求1201–1500，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖怪物主循环、目标清理、主人跟随、逃跑、隐藏/显形、普通怪物重新搜索和石像唤醒。发现多个裸指针生命周期/空值检查缺口，以及隐藏时可见对象删除的所有权风险。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：230/495（46.46%）。
- 源码理解完成：158/495（31.92%）。
- 已读但理解未完成：72。
- 尚未完整阅读：265；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或模拟器/设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
- `LegendOfMir2_Server/Def/_OrzEx/stack.h`：50行，完整阅读并理解。CStack继承CList，Push尾插、PushHead头插、Pop从尾部移除，常规Push/Pop形成LIFO。风险：所有权依赖基类、空数据不检查、继承接口可绕过栈纪律、无锁，PushHead端点语义需调用方明确。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectMonster.cpp`：请求1501–1800，实际300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`。覆盖石像/石像王行为、奴仆召唤与清理、蜂后延迟孵化蜂群、飞斧攻击入口。发现MaxHP除零/整数比例精度、奴仆指针空值、消息队列Push失败未处理、指针转int在64位截断等风险。

### 本轮统计（以审计JSON为准）
- 常规完整阅读：231/495（46.67%）。
- 源码理解完成：159/495（32.12%）。
- 已读但理解未完成：72。
- 尚未完整阅读：264；partial：0。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或模拟器/设备验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/AdminCmd/StdAfx.h`：完整读取24行，源SHA `8fab6149ad84aff8cacea8f865787bc0194fa6d1`，理解完成。该文件是AdminCmd工程的预编译头，仅定义WIN32_LEAN_AND_MEAN并包含windows.h，附带VC/MFC生成的include guard和AFX插入标记，不含业务逻辑。移植Android时不可直接包含Windows头，需由平台适配层取代并梳理真实依赖。

### 大文件专项续读
`LegendOfMir2_Server/GameSvr/ObjectMonster.cpp` 请求1801–2100，实际返回300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，新增唯一覆盖300行，累计专项覆盖1–2100。
本段分析：双斧怪物追踪目标并执行连击飞斧；闪电僵尸按毒石状态、搜索节拍和目标距离决定退避/闪电攻击；CRonObject遍历周围地图对象执行范围攻击；小努玛、欧玛等使用不同的敌人重搜周期；石像人/食人草在隐藏、显形和攻击状态间切换。
风险：多处把目标指针转int传消息，64位截断；闪电伤害随机范围依赖DC高字节非零；GetNextPosition第二次返回值未检查；范围攻击临时列表的节点移除/对象所有权需核验；目标裸指针生命周期及地图对象列表一致性仍是核心风险。

### 当前统计（由审计JSON计算）
- 常规完整阅读：232/495（46.87%）。
- 源码理解完成：160/495（32.32%）。
- 已读但理解未完成：72。
- 尚未完整阅读：263；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。


## 本轮新增（2026-12-10 UTC）

### 常规逐文件完整阅读
新增 `LegendOfMir2_Server/DBSvr/resource.h`：完整读取53行，源SHA `678d8a3191c146e1d0471b0896168365127825ab`，理解完成。该文件为DBSvr.rc资源ID头文件，定义字符串资源、图标/菜单/工具栏/配置对话框、控件及菜单命令ID，并含AP Studio默认编号；不含业务逻辑。IDI_MIR2与IDR_MAINMENU同为101但属于不同资源类型，不应误认为冲突；资源改动需同步核对.rc与代码引用。

### 大文件专项续读
`LegendOfMir2_Server/GameSvr/ObjectMonster.cpp` 请求2101–2400，实际返回300行，源SHA `a4ad2a88c8ecfd65dce09d5bcb0e3a7cf785f874`，新增唯一覆盖300行，专项累计覆盖1–2400。
本段分析：沙怪按血量和目标距离在隐藏/显形间切换；白骨、精灵及精灵战士有首次出现和变身行为；精灵与精灵战士通过MakeClone切换形态；随后进入蜘蛛吐息攻击实现。
风险：多处目标/主人裸指针解引用；精灵变身消息把对象指针转int，64位截断；MakeClone返回值和主人对象状态依赖外部约束；形态切换中KickException后对象生命周期与后续Run调用顺序需继续追踪；蜘蛛攻击剩余实现尚未读完。

### 当前统计（由审计JSON计算）
- 常规完整阅读：233/495（47.07%）。
- 源码理解完成：161/495（32.53%）。
- 已读但理解未完成：72。
- 尚未完整阅读：262；partial：0。
- Android独立复刻可执行度：0%；本轮没有Android实现、构建或设备/模拟器验收证据。
