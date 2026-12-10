# MIR2 源码研究自动化状态

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-10T03:49:08+00:00
- 文件清点率：100%（495/495）
- 完整阅读率：16.77%（83/495）
- 本轮新增：完整阅读并分析 MirMsgBox.cpp/.h 与 MsgBox.cpp/.h（共 633 行），厘清消息框基类状态流、派生类图像/按钮布局、文本分行和点击结果映射，并记录待进一步验证的字符串边界及覆盖返回语义风险。
- 当前未完整阅读：412 个文件；已读未理解：27 个文件。

本工作流只清点文件、校验 Blob SHA、维护审计记录和生成队列；不会自动标记阅读/理解，也不执行无人值守 AI 分析。


## 本轮新增（2026-12-10）
- 完整阅读并分析 `LegendOfMir2_Client/Common/MirMsgBox.cpp`（381 行）、`MirMsgBox.h`（54 行）、`MsgBox.cpp`（112 行）、`MsgBox.h`（86 行）。
- 理解基类状态流、派生类图像/按钮布局、消息文本分行和绘制/点击结果映射；记录字符串缓冲区、双字节分行、派生覆盖返回语义等待进一步验证风险。
- 当前常规阅读 58/495（11.72%），理解 43/495（8.69%），已读未理解 15，未完整阅读 437，部分 0。

## 本轮新增（2026-12-10）
- 完整阅读并分析 `LegendOfMir2_Client/Common/MirMsgBox3D.cpp`（318行）与 `MirMsgBox3D.h`（47行），共365行，源文件SHA已写入审计JSON。
- 梳理3D消息框继承关系、窗口创建与纹理准备、消息文本/按钮布局、焦点透明度、3D矩形绘制、鼠标拖动状态。
- 发现待核验点：RenderBox对设备状态仅部分恢复；Load/CreateWnd/Destroy之间的纹理资源生命周期；按钮命中依赖基类事件处理，需继续交叉核验。
- 常规完整阅读：60/495（12.12%）；理解完成：45/495（9.09%）；已读未理解15；未完整阅读435；部分0。
- 大文件专项统计未变：351–700行已有记录，701–1050行待完成。Android独立复刻可执行度仍为0%，本轮没有Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10）
- 完整阅读并分析 `LegendOfMir2_Client/Common/NoticeBox.cpp`（317行）与 `NoticeBox.h`（63行），共380行。
- 梳理公告框WIL帧加载/居中、消息分行、确认按钮发送 `SendNoticeOK`、窗口拖动、底图与文本绘制。
- 风险记录：8196字节消息缓冲区使用无界 `strcpy`；旧式双字节字符串拆分需边界用例验证；消息行动态分配内存的释放责任需继续追踪。
- 常规完整阅读：62/495（12.53%）；理解完成：47/495（9.49%）；已读未理解15；未完整阅读433；部分0。
- 大文件专项未新增，351–700行已有记录、701–1050行仍待推进。Android独立复刻可执行度仍为0%，没有新增实现或运行验收证据。

## 本轮新增（2026-12-10）
- 完整阅读并分析 `LegendOfMir2_Client/Common/NPCTxtAnalysis.cpp`（1103行）与 `NPCTxtAnalysis.h`（63行），共1166行。
- 梳理NPC对话文本从分隔符/尖括号标签解析为CMText行与CTextButton交互项的流程；涵盖颜色标签、按钮参数、0x01换行、像素宽度测量及旧式双字节拆行。
- 记录风险：字符串提取函数输出容量边界不严；单条消息解析重载存在new[]/delete不匹配；FindChr返回匹配后计数而非零基位置；标签命令和中心对齐行为需用实际NPC脚本样本核验。
- 常规完整阅读：64/495（12.93%）；理解完成：49/495（9.90%）；已读未理解15；未完整阅读431；部分0。
- 大文件专项记录未新增（351–700行已有记录，701–1050行仍待推进）。Android独立复刻可执行度仍为0%，本轮无Android实现、构建或设备验收。

## 本轮新增（2026-12-10）
- 完整阅读并分析 `LegendOfMir2_Client/Common/Queue.cpp`（87行）与 `Queue.h`（26行），共113行。
- 确认其为基于指针数组的临界区保护环形队列：数组槽位100，预留一格区分满/空，实际最多存99个指针；PushQ/PopQ在临界区内更新读写位置与计数。
- 风险：三个内联状态访问器无锁读取，不能保证并发快照一致；队列仅保存指针，未定义负载释放/所有权；NULL负载与空队列返回值混淆；析构必须确保没有并发访问。
- 常规完整阅读：66/495（13.33%）；理解完成：51/495（10.30%）；已读未理解15；未完整阅读429；部分0。
- 超大文件专项本轮未新增；351–700行已有记录，701–1050行仍待完成。Android独立复刻可执行度仍为0%，本轮无Android实现、构建或设备验收。

## 本轮新增（2026-12-10）
- 完整阅读 `LegendOfMir2_Client/Common/Typedeftxt.h`（25行）及 `LegendOfMir2_Client/Define.h`（1080行，分段核读1–1080），共1105行。
- Typedeftxt.h明确NPC文本节点CMText与文本按钮CMTxtBtn的数据布局、裸指针生命周期和70字节固定字段约束。
- Define.h梳理了图像资源索引、角色/怪物/NPC动作编号、地图tile/cell尺度、视口尺寸、窗口布局、特效技能编号、CM/SM网络消息编号和登录状态机。记录到需调用点核验的重复/冲突宏：CM_CLICKNPC重复定义、SM_DOOROPEN/SM_OPENDOOR_OK同值、SM_GOLDCHANGE/SM_GOLDCHANGED同值、_SKILL_SNOWWIND/_SKILL_JUMPSHOT同值，以及SM_CHANGEFACE尾随分号等。
- 常规完整阅读：68/495（13.74%）；理解完成：53/495（10.71%）；已读未理解15；未完整阅读427；部分0。
- 超大文件专项本轮未新增；351–700行已有记录，701–1050行仍待完成。Android独立复刻可执行度仍为0%，本轮无Android实现、构建或设备验收。


## 2026-12-10 继续阅读（04:54 UTC）
- 常规线完整阅读 `LegendOfMir2_Client/Extern.h`（25行，源SHA `1743ffaaa50687bcd86b36d8f14bfac7704d46a0`），覆盖1–25行。
- 该头文件是客户端全局依赖声明清单：图形窗口、登录/选角/游戏过程、精灵、聊天编辑框、Socket、声音对象，以及流程状态、认证码、账号ID、服务器IP/端口、角色名和版本号。它不创建对象，也不定义生命周期；初始化/销毁顺序与线程安全必须回到定义点和启动入口核验。
- 常规完整阅读：69/495（13.94%）；理解完成：54/495（10.91%）；已读未理解：15；未完整阅读：426。
- 超大文件专项本轮补读701–1050行，分别覆盖ObjectEngine.cpp、ObjectPlayer.cpp、WHDXGraphic.cpp；详见专项报告。本轮不改变常规阅读统计。
- Android独立复刻可执行度仍为0%，本轮无Android代码、构建或设备验收证据。


## 2026-12-10 继续阅读（05:12 UTC）
- 常规线完整阅读 `LegendOfMir2_Client/GameProcess/ChatPopWnd.cpp`（179行，SHA `1726cd6964a3371018fba3672a313e9f58b61d77`）和 `LegendOfMir2_Client/GameProcess/ChatPopWnd.h`（50行，SHA `a0e41ccb4de6cb1f9b1506ab8e26f1607c1f5fdf`），均覆盖完整文件。
- 理解结论：聊天弹窗缓存带颜色的分行字符串，MsgAdd执行StringDivide并将结果拆成最多5个片段；ShowChatPopWnd按当前起始行遍历链表，但聊天文字绘制代码被注释，当前代码路径不会实际绘制聊天内容。按钮绘制仍执行；鼠标释放时重定位全局聊天编辑框。
- 风险：输入使用无界strcpy复制到MAX_PATH缓冲；sscanf目标数组同样缺少宽度限制；滚动上界需检查短列表边界；聊天绘制调用被注释需确认是否由其他层补绘。
- 常规完整阅读：71/495（14.34%）；理解完成：56/495（11.31%）；已读未理解：15；未完整阅读：424。
- 本轮尚未推进Android代码、构建或设备验收；独立复刻可执行度仍为0%。


## 2026-12-10 大文件专项续读（1051–1400行）
本轮继续复读 ObjectEngine.cpp、ObjectPlayer.cpp、WHDXGraphic.cpp 各350行，发现消息队列节点生命周期、换图失败回滚、背包序列化容量、职业属性公式、旧式双字节拆行和格式化缓冲区等待核验点。专项记录已写入 large-file-analysis.md；不计入常规逐文件阅读率，Android独立复刻可执行度无变化。


## 2026-12-10 常规线继续阅读：ClientSysMsg

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完整读取：

| 文件 | SHA | 覆盖 | 理解状态 |
|---|---|---:|---|
| `LegendOfMir2_Client/GameProcess/ClientSysMsg.cpp` | `b39ce7e76cf715d68eafd2ffb8ea36aa84129f95` | 1–104 | 待链表/调用点核验 |
| `LegendOfMir2_Client/GameProcess/ClientSysMsg.h` | `a324d1d5b8c80b1814471706e74f3cc9dfc3567d` | 1–31 | 待链表/调用点核验 |

`ClientSysMsg`管理最多10条客户端系统提示：追加时淘汰链表头旧消息，绘制时按队列顺序逐行输出；消息较多时缩短显示周期，延时达到阈值后移除头部消息。已确认固定`MAX_PATH`文本数组配合无界`strcpy`的越界风险；`WORD`延时累加`INT`帧时长存在溢出/窄化风险；绘制函数有局部变量遮蔽。由于`CPDLList`所有权、实际调用频率和消息来源尚未交叉核验，本轮两文件只计完整阅读，不计理解完成。

### 本轮统计（审计JSON更新后）
- 常规完整阅读：73/495（14.75%）。
- 理解完成：56/495（11.31%）。
- 已读未完成理解：17；待完整阅读：422。
- Android独立复刻可执行度仍为0%：本轮没有Android代码、构建或模拟器/真机验收证据。


## 2026-12-10 常规线继续阅读：ExchangeWnd

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完整逐行读取：

| 文件 | SHA | 覆盖 | 理解状态 |
|---|---|---:|---|
| `LegendOfMir2_Client/GameProcess/ExchangeWnd.cpp` | `e50702e377a1520f3052d3e714fce3b2cf2bbb6b` | 1–74 / 74 | 类内职责已梳理，待调用链核验 |
| `LegendOfMir2_Client/GameProcess/ExchangeWnd.h` | `3c33cbf30c71f4a3bb0f6a401b6eda0b47ff54eb` | 1–29 / 29 | 待调用链核验 |

分析结论：`CExchangeWnd`只是继承`CGameWnd`的交换窗口壳，创建一个`CGameBtn`，使用图像帧280/281，按钮位置由窗口左上角加偏移(567,413)确定；鼠标事件转发给按钮。类本身不持有交易物品模型、交易状态或网络协议字段，因此不能把该窗口误当成完整交易系统。按钮析构/资源释放、调用方和按钮事件消费点仍待交叉核验，本轮不增加理解完成数。

### 本轮统计
- 常规完整阅读：75/495（15.15%）。
- 理解完成：56/495（11.31%）。
- 已读未完成理解：19；待完整阅读：420。
- Android独立复刻可执行度：0%，本轮无Android实现/构建/设备验收证据。


## 2026-12-10 常规线继续阅读：GameBtn

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮新增完整阅读：

| 文件 | SHA | 行数 | 状态 |
|---|---|---:|---|
| `LegendOfMir2_Client/GameProcess/GameBtn.cpp` | `95a7a8d944f5e7d2067d75b49212412c8e28b52d` | 283 | 已读，待窗口分发核验 |
| `LegendOfMir2_Client/GameProcess/GameBtn.h` | `0852c9d8348ddc8a380870abe71466a754a2e973` | 131 | 已读，待窗口分发核验 |

本轮梳理了按钮状态机：按下命中切换CLICK，抬起先复位NORMAL并返回抬起位置是否命中；按钮借用WIL图像指针，不拥有资源。滚动条维护0..1比例，支持拖动与按页点击。已发现`ShowScrlBar`以`nCounter-1`作除数，计数不大于1时存在除零/无效比例风险；拖动只更新比例，滑块矩形要等后续绘制刷新。`CreateGameBtn`等函数对图像指针直接解引用，依赖调用方确保资源有效。本轮只计阅读，不计理解完成，待追踪窗口事件捕获、滚动条调用和资源生命周期。

### 当前统计
- 常规完整阅读：77/495（15.56%）。
- 理解完成：56/495（11.31%）。
- 已读未完成理解：21；待完整阅读：418。
- Android独立复刻可执行度：0%，本轮没有Android实现、构建或设备验收证据。


## 本轮新增（2026-12-10）
- 常规线完整阅读`LegendOfMir2_Client/GameProcess/GameWnd.cpp`（209行）与`GameWnd.h`（62行），合计271行；均登记完整行范围和Blob SHA，暂不计入理解完成。
- 梳理窗口图像帧、活动/焦点/可拖动状态、抓取偏移、图像尺寸与窗口矩形更新、绘制路径及资源纹理注册。发现空指针/帧索引失败路径和`ResetWndImg`尺寸坐标表达式需进一步核验。
- 大文件专项线完成`ObjectEngine.cpp`、`ObjectPlayer.cpp`、`WHDXGraphic.cpp`各2451–2800行，共1050行；补充范围攻击/束缚事件、服务器事件到协议消息序列化、压缩图像裁剪染色路径分析。
- 当前常规完整阅读79/495（15.96%），理解完成56/495（11.31%），已读未理解23，未完整阅读416，部分0。
- Android独立复刻可执行度仍为0%：本轮无Android实现、APK构建或设备验收证据。


## 本轮新增（2026-12-10）
- 常规线完整阅读`LegendOfMir2_Client/GameProcess/GroupPopWnd.cpp`（61行）和`GroupPopWnd.h`（31行），共92行。该类继承CGameWnd并持有5个按钮，但当前cpp中的鼠标接口为空/返回FALSE，按钮与滚轮操作定义尚待追踪，因此仅登记完整阅读，不计理解完成。
- 大文件专项线完成`ObjectEngine.cpp`、`ObjectPlayer.cpp`、`WHDXGraphic.cpp`各2801–3150行，共1050行。补充剑气/半月攻击目标搜索、群体伤害/治疗/防御状态、内部消息到客户端协议的映射，以及压缩图像BackBuffer混合公式。
- 混合公式核验：`(bOpa*(dst-src)+100*src)/100`，bOpa=0时结果为源像素，bOpa=100时结果为目标像素；参数名容易与通常alpha语义混淆。
- 当前常规完整阅读81/495（16.36%），理解完成56/495（11.31%），已读未理解25，未完整阅读414，部分0。
- Android独立复刻可执行度仍为0%：本轮没有Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10）
- 常规线完整阅读LegendOfMir2_Client/GameProcess/GroupWnd.cpp（135行）和GroupWnd.h（34行），共169行。确认允许组队状态切换会发SendGroupMode；创建/添加/删除成员命令的目标名当前硬编码为mandul，属于明显占位/测试实现；滚轮接口声明但本cpp未见实现。
- 大文件专项复读本轮实际新增952行：ObjectEngine.cpp 3151–3343（193行，文件到EOF），ObjectPlayer.cpp 3151–3209（59行，文件到EOF），WHDXGraphic.cpp 3151–3850（700行）。不能将请求的1050行全部记为实际阅读。
- 新增服务端风险：SendSocket超长包错误返回路径疑似泄漏已分配发送缓冲；亡灵控制函数将目标强转怪物对象，需调用方先保证类型。
- 新增渲染风险：阴影绘制Lock失败后未见Unlock；亮色染色函数右边界分支疑似红/蓝通道移位顺序与其他分支不同，需像素样本验证。
- 当前常规完整阅读83/495（16.77%），理解完成56/495（11.31%），已读未理解27，未完整阅读412，partial 0。
- Android独立复刻可执行度仍为0%：本轮没有Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 07:35 UTC）
- 常规线完整阅读HorseWnd.cpp（75行）和HorseWnd.h（34行），共109行、2个文件。CHorseWnd与CGuildMasterWnd结构相似：单按钮WIL帧630/631、窗口偏移(567,413)、鼠标事件转发、移动时更新按钮矩形；类内没有马匹/骑乘业务状态或网络命令，滚轮接口未见实现，按钮业务动作需查外部事件消费点。
- 大文件专项新增读取WHDXGraphic.cpp 4900–6295，共1396行，确认6295为文件末行。覆盖压缩图像解码到内存、两图交集裁剪与混合、BackBuffer灰阶、Present与DirectDraw/D3D设备枚举。
- 重要风险：交集混合函数未检查临时缓冲分配和解码返回值；需证明源/目标交集宽高一致才能共用同一循环索引；灰阶BackBuffer锁定异常返回路径未见Unlock；设备枚举无模式分支可能遗留模式数组，设备数组容量需核验。
- WHDXGraphic.cpp专项复读已到EOF；连续区间3151–6295累计3145行。本文件后续工作转为跨函数核验，不再报告有未读尾段。
- 常规完整阅读累计89/495（17.98%）；理解完成56/495（11.31%）；已读未理解33；未完整阅读406；partial 0。
- Android独立复刻可执行度仍为0%：本轮没有Android实现、APK构建或设备验收证据。

## 本轮新增（2026-12-10 08:05 UTC）
- 常规线完整阅读：Interface.h 127行、InventoryWnd.cpp 1391行、InventoryWnd.h 93行，共3个文件、1611行。三者均记为read但understood=false，因窗口/协议调用链和二进制存档兼容仍需交叉核验。
- InventoryWnd职责：背包与6格快捷带、物品格位、拖放共享状态COMMONITEMSET、本地.itm布局保存恢复、数字键1–6使用物品；使用物品走CM_EAT，卸装走CM_TAKEOFFITEM。
- 发现疑点：SetBeltFromCommon以sizeof(LPCOMMONITEMSET)清零疑似只清指针大小；OnLButtonDown快捷带占用检查误用nInventoryNum索引m_stBeltItem；若nInventoryNum为-1则可能越界。CheckItemPos/SaveItemPos未检查实际读写长度；数组索引入口普遍未做范围保护。
- Interface.h确认CInterface统一拥有游戏内所有主要窗口，并提供Z序/焦点/键鼠入口。与Interface.cpp专项复读交叉印证：初始化加载gameinter.wil/interfacec2.wil，按600像素基准布置主界面、聊天区和16个按钮，创建各窗口实例。
- 常规完整阅读累计92/495（18.59%）；理解完成56/495（11.31%）；已读未理解36；未完整阅读403；partial 0。
- 专项线本轮复读Interface.cpp 1–350，共350行；此前常规已读全文件1960行，本轮不重复计入常规阅读。
- Android独立复刻可执行度仍为0%：本轮无Android实现、构建或设备验收证据。

## 本轮新增（2026-12-10 08:35 UTC）
- 常规线完整阅读Item.cpp 584行、Item.h 76行，共2个文件660行；均记为read、understood=false，物品模式/装备槽仍需与服务端标准物品表和使用协议交叉核验。
- Item.cpp职责：物品模式映射装备槽；根据wLooks选择WIL帧绘制背包/装备图标；按bStdMode显示物品名称、耐久、重量、攻魔道、防御、准确、攻速、幸运、诅咒、职业/等级需求和消耗品描述。
- Item.h定义#pragma pack(1)的STANDARDITEM（名称15字节）/CLIENTITEMRCD/GROUNDITEM，后恢复pack(8)。这是Android物品数据模型和二进制兼容的关键约束。
- 发现高优先级代码疑点：ShowItemStatus读取szName[20]但字段仅定义15字节，越界访问；装备类型判断多处使用同字段不可能同时相等的条件（19&&20、22&&23、24&&26），分支不可达；SetItem不重置m_bAttr可能残留旧装备槽；DrawItem无论实际绘制成功与否都返回TRUE；多处固定缓冲sprintf/strcpy缺少长度保护。
- 专项线复读Interface.cpp 351–700共350行。确认窗口Z序链表驱动窗口Show调用顺序；RenderInterface图层顺序为窗口→鼠标物品→快捷带→主界面→聊天→状态→按钮→滚动条→系统消息→消息框→快捷技能；快捷带动画每帧推进10像素，展开高度46；HP/MP/经验/负重条由角色状态比率驱动。
- 常规阅读累计94/495（18.99%）；理解完成56/495（11.31%）；已读未理解38；未完整阅读401；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或设备验收证据。

## 本轮新增（2026-12-10 09:05 UTC）
- 常规线完整阅读LightFog.cpp 466行、LightFog.h 48行，共2个文件514行；均记为read、understood=false。
- CLightFog职责：构建屏幕光照网格顶点和三角形索引；维护当前/基准光色；按环形、圆形、椭圆范围计算逐格RGB衰减；通过Direct3D固定功能管线和乘色混合绘制光照遮罩。
- 风险：半径/椭圆轴半径为零时存在除零；坐标换算输出指针未校验且可落在负格；颜色参数未限幅；D3D设备状态设置/恢复未检查返回值；RGB通道累加映射疑似交换，需验证视觉意图。
- 专项线复读Interface.cpp 701–1050共350行。确认状态栏绘制等级、地图名/坐标、AC和职业专属属性；战士/法师/道士分别使用图标帧64/65/66及属性图帧122/124/123；快捷技能提示使用70–77帧。
- 窗口命中从Z序链表尾部反向遍历，首个矩形命中窗口即为最上层目标；WindowActivate通过链表添加/删除窗口并先关闭所有窗口焦点。
- 状态栏风险：HP/MP/经验/负重非零时分别除以最大值，当前段未见最大值为零保护；未知职业或昼夜状态可能导致图像索引变量未初始化。
- 常规阅读累计96/495（19.39%）；理解完成56/495（11.31%）；已读未理解40；未完整阅读399；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。

## 本轮新增（2026-12-10 09:35 UTC）
- 常规线完整阅读Magic.cpp 1225行、Magic.h 156行，共2个文件1381行；Magic.cpp分四段核验，均记录完整范围；understood=false，仍需与SpriteInfo效果表、ImageHandler纹理引用计数和GameProc效果队列交叉验证。
- CMagic职责：按技能/怪物效果定义解析起点、目标和方向，配置固定/移动、循环/一次性、光照、帧区间、混合/透明度；通过ImageHandler加载特效帧纹理；更新阶段推进动画、跟踪目标、判断碰撞并切换爆炸效果；绘制阶段用D3D四顶点Billboard及Blend/材质状态绘制。
- 派生效果：CElecMagic负责电弧类效果；CMagicStream支持延迟启动和沿格偏移重复绘制；CRepeatMagic由事件ID和持续时间管理持续效果。
- 风险：纹理数组固定60项但帧范围写入未校验；非_MAGIC/MONMAGIC的wImgIdx可能使wFileType未初始化；帧区间、资源索引、方向索引未充分边界检查；DestroyMagic为空，纹理释放依赖外部引用管理；D3D状态调用多未检查。
- 专项线复读Interface.cpp 1051–1400共350行。确认WindowActivate处理窗口Active及聊天输入框迁移；MoveTopWindow只移动Z序尾部窗口；点击窗口时WindowFocusChangedAndSetReadyMove会重排Z序、设置Focused并准备拖动；AllWindowsFocusOff逐个清除焦点。
- 确认窗口Active、Focused、拖动准备是独立状态，不应在Android实现中合并为一个visible标记。
- 常规阅读累计98/495（19.80%）；理解完成56/495（11.31%）；已读未理解42；未完整阅读397；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。

## 本轮新增（2026-12-10 10:05 UTC）
- 常规线完整阅读NPCWnd.cpp 775行、NPCWnd.h 56行，共2个文件831行；均记录完整范围，理解状态暂记understood=false，待与NPC文本协议、消息框及调用方交叉验证。
- NPC对话使用全局ScriptList和CScriptLine节点，分为普通文本、换行、按钮、标签；DevideScript识别反斜杠、<按钮>、{标签}；ShowNPCChatWnd负责折行、颜色标签、NPC头像、按钮热区和滚动显示；鼠标点击命中按钮后发送CM_MERCHANTDLGSELECT NPC命令。
- 风险：文本分配长度未包含NUL导致越界；按钮/标签字符串分配疑似少1；析构未释放文本/命令造成泄漏；全局脚本链表跨NPC窗口共享；未闭合标签可能令解析指针变NULL后解引用；颜色标签索引未校验；固定1024缓冲区缺少边界保护；NPC消息状态等成员初始化依赖外部。
- 专项线复读Interface.cpp 1401–1750共350行。确认鼠标按下事件优先级为模态消息框→聊天滚动条→主界面按钮→Z序命中窗口→窗口焦点/拖动准备；鼠标抬起处理模态框、主界面按钮动作及窗口事件；鼠标移动先移动顶层窗口再处理滚动条。
- 发现GuildMaster窗口抬起返回TRUE时调用WindowActivate(_WND_ID_EXCHANGE)，疑似错误路由，待核验。
- 常规阅读累计100/495（20.20%）；理解完成56/495（11.31%）；已读未理解44；未完整阅读395；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 10:20 UTC）
- 常规线完整阅读OptionWnd.cpp 74行、OptionWnd.h 34行，共2个文件108行；均记录完整范围，understood=false，待追踪选项按钮回调和外部设置状态。
- COptionWnd目前只实现一个关闭/窗口按钮（WIL帧764/765，窗口偏移+220,+11），创建、绘制、鼠标事件转发和按钮状态复位；本类未见音量、画质、控制等选项模型或持久化逻辑；滚轮函数仅在头文件声明，本cpp无实现。
- 常规阅读累计102/495（20.61%）；理解完成56/495（11.31%）；已读未理解46；未完整阅读393；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 10:35 UTC）
- 常规线完整阅读Particle.h、PlayerChar.h、PlayerChar.cpp，共3个文件；均登记完整1–EOF范围、源SHA及understood=false。
- Particle.h定义CParticle粒子状态（寿命、位置/速度/加速度/局部力、质量/尺寸、颜色透明度、帧延迟），CParticleSystem环境力/空气阻力/边界/粒子数组和更新抽象；派生雪、雨、飞行尾迹、爆炸、烟雾和电弧系统。随机宏使用rand()%1000，边界默认零值、WORD计数范围和生命周期语义需结合cpp核验；D3D7渲染接口需与Android模拟层解耦。
- PlayerChar.h显示CPlayerChar仅在CCharacter基础上增加腰带物品CDLList；PlayerChar.cpp构造/析构均为空，角色行为和列表生命周期依赖基类及成员默认行为，需追踪CCharacter与腰带列表调用点。
- 常规阅读累计105/495（21.21%）；理解完成56/495（11.31%）；已读未理解49；未完整阅读390；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 10:50 UTC）
- 常规线完整阅读QuestWnd.cpp 74行、QuestWnd.h 34行，共2个文件108行；记录完整1–EOF范围、SHA，understood=false。
- CQuestWnd与GuildMaster/Horse窗口结构相似：基类窗口+单个CGameBtn，WIL帧630/631，窗口偏移(+567,+413)；创建、绘制、鼠标事件转发和按钮状态复位。类内没有任务列表、任务数据、进度或任务命令逻辑；滚轮接口仅头文件声明，cpp无实现，待追踪外部定义/调用。
- 常规阅读累计107/495（21.62%）；理解完成56/495（11.31%）；已读未理解51；未完整阅读388；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 11:05 UTC）
- 常规线完整阅读SprDfn.cpp 637行、SprDfn.h 91行，共2个文件728行；登记完整1–EOF、源SHA，understood=false。
- CSprite集中维护英雄/怪物/NPC动作帧定义，以及技能/怪物魔法/爆炸的帧范围、延迟、资源ID、光照、颜色、混合和透明度参数。SetInfo含大量硬编码帧映射；SetMonFrameInfo按怪物编号覆盖动作时序；三个Get*Info均线性扫描固定表。
- 风险/待核验：SetWeaponOrder读取固定长度但未检查ReadFile实际读长；m_bWOrder未在InitSpriteInfo清零；头文件声明的怪物专用效果数组在本cpp未见初始化/赋值，需查全仓引用。SetMonFrameInfo部分switch存在fall-through，需确认是否仅重复写同值。
- 常规阅读累计109/495（22.02%）；理解完成56/495（11.31%）；已读未理解53；未完整阅读386；partial 0。
- Android独立复刻可执行度仍为0%，本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 11:20 UTC）
- 常规线完整阅读SpriteInfo.cpp 166行、SpriteInfo.h 169行，共2个文件335行；登记完整1–EOF、源SHA，understood=false。
- CSpriteInfo集中配置人物3类×33动作、怪物5类×9动作的图像组/帧范围/帧数/跳帧/延迟/反向参数。SetMotionInfo仅赋值；SetHumanSpriteInfo按每种人物2640帧段配置动作；SetMonSpriteInfo硬编码5种怪物帧段和动作。
- 发现可证实的初始化长度不匹配：m_stMon长度为_MAX_MON_RACE=5，但Init用_MAX_HUMAN_RACE=3作为ZeroMemory数量，后2个MONRACEINFO未被清零；需结合调用时序确认是否可观察到未初始化状态。头文件Init()未写返回类型，旧式语法需现代化。
- 常规阅读累计111/495（22.42%）；理解完成56/495（11.31%）；已读未理解55；未完整阅读384；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 11:40 UTC）
- 常规线完整阅读StatusWnd.cpp 1429行、StatusWnd.h 128行，共2个文件1557行；完整1–EOF、源SHA已登记，understood=false。
- CStatusWnd覆盖装备槽、属性页、技能列表/快捷键绑定；装备拖拽在本地维护临时状态并通过CM_TAKEONITEM等待服务端确认；技能快捷键修改发送SendMagicKeyChange。记录了槽位索引、魔法查找失败返回值、图像索引解引用和滚动边界等待核验点。
- 常规阅读累计113/495（22.83%）；理解完成56/495（11.31%）；已读未理解57；未完整阅读382；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 12:00 UTC）
- 常规线完整阅读StoreWnd.cpp 621行、StoreWnd.h 106行，共2个文件727行；登记1–EOF及源SHA，understood=false。
- CStoreWnd的NPC商店购买目录/详情列表可接收和显示，分类点击可请求详情；但实际购买发送函数SendButThisITme中的SendBuyItem代码被注释，出售列表函数SetSellKinds为空、SetSellItemLst未完成且返回FALSE。因此不能把此窗口描述成完整可用商店交易系统。
- 发现字符串长度/解析边界、商品记录解码边界、商品记录释放、图像索引空指针和滚动最大行数为0时可能变成-1等风险。
- 常规阅读累计115/495（23.23%）；理解完成56/495（11.31%）；已读未理解59；未完整阅读380；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 12:20 UTC）
- 常规线完整阅读Water.cpp 566行、Water.h 54行，共2个文件620行；登记完整1–EOF范围和源SHA，understood=false。
- CWater生成水面光照网格和三角索引，加载26张Water00.bmp–Water25.bmp纹理；用顶点颜色实现环形/圆形/椭圆局部光照衰减；ShowLightFog滚动UV并通过D3D DrawIndexedPrimitive绘制水面/雾层。注意该函数参数bShowFog在当前实现没有实际控制分支，当前纹理索引是否外部推进仍待调用链核验。
- 记录半径为0除零、坐标换算未校验、RGB通道组合疑点、D3D状态恢复范围等待核验项。
- 常规阅读累计117/495（23.64%）；理解完成56/495（11.31%）；已读未理解61；未完整阅读378；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 12:40 UTC）
- 常规线完整阅读WeatherEffect.cpp 554行、WeatherEffect.h 91行，共2个文件645行；登记完整1–EOF及源SHA，understood=false。
- 确认当前有效实现包括CMist billboard雾层与CAirWave双缓冲波场：276×185高度场、12邻点波动更新、圆形波源注入、按高度差查表偏移BackBuffer像素。CRain/CSnow的实现和头文件声明均被注释，不能当作当前可用雨雪功能。
- 风险记录：波场渲染边缘x+1/y+1、偏移采样边界、查表索引范围、x86汇编移植；CMist::Create加载纹理却返回FALSE。理解状态仍待调用链核验。
- 常规阅读累计119/495（24.04%）；理解完成56/495（11.31%）；已读未理解63；未完整阅读376；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 13:00 UTC）
- 常规线完整阅读GFun.cpp 47行、GFun.h 31行，共2个文件78行；登记完整1–EOF及源SHA，understood=false。
- GFun.cpp仅实现聊天颜色和玩家名字颜色两个枚举到RGB DWORD映射；未知枚举返回0。GFun.h定义CHAT（前景/背景色及MAX_PATH文本）和TEXTUREFILE（WIL文件/图像索引及DirectDraw Surface指针）。该模块规模小但连接UI颜色约定与旧图形资源引用类型。
- 风险：CHAT固定文本缓冲区需调用方限长；TEXTUREFILE的COM/DirectDraw指针不能直接移植Android；颜色映射需与协议色号、名字状态来源一起核验。
- 常规阅读累计121/495（24.44%）；理解完成56/495（11.31%）；已读未理解65；未完整阅读374；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。



## 本轮新增（2026-12-10 13:20 UTC）
- 常规线完整阅读BMWnd.cpp 71行、BMWnd.h 52行，共2个文件123行；登记完整1–EOF及源SHA，understood=false。
- CBMWnd是登录流程窗口基类：维护active/focused/RECT状态，OpenWnd/CloseWnd切换激活状态；WPARAM/LPARAM鼠标消息拆为POINT并转发；默认鼠标、键盘处理及Render为空。IsInRect提供矩形命中检测。SetFocused仅在头文件声明，本轮未找到实现，需继续追焦点管理调用方。
- 常规阅读累计123/495（24.85%）；理解完成56/495（11.31%）；已读未理解67；未完整阅读372；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 13:40 UTC）
- 常规线完整阅读ChgPwd.cpp 256行、ChgPwd.h 47行，共2个文件303行；登记完整1–EOF和源SHA，understood=false。
- 发现文件名为ChgPwd但实现类为CLogin，实际为账号/密码登录窗口：Create建立2个输入项、3个按钮和4个图像；Enter/Tab切换账号密码并可触发OnLogin；鼠标事件管理焦点和按钮状态；Render绘制WIL素材并显示账号/掩码密码；SetFocusBefore/After在自绘状态与Win32编辑控件间同步。未见真正的修改密码逻辑，需结合调用方确认命名与流程。
- 风险：账号长度判断使用>=LIMIT_USERID，密码只判断非空；密码临时缓冲Pass[16]按输入长度填充但未显式写终止符；SetFocusBefore使用lstrcpy拷贝输入文本；输入状态索引依赖m_nUserState合法；按钮索引与按钮ID枚举映射需核验。
- 常规阅读累计125/495（25.25%）；理解完成56/495（11.31%）；已读未理解69；未完整阅读370；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮新增（2026-12-10 14:00 UTC）
- 常规线完整阅读LoginProcess/Common/define.h 169行、typedef.h 41行，共2个文件210行。
- define.h定义登录按钮ID、WIL索引、按钮尺寸/界面坐标、流程状态、连接状态、账号限制、服务端默认IP/端口和资源文件路径；typedef.h定义ServerList、登录图片信息、服务器按钮和INPUTSTATE固定数组结构。
- 跨文件核对发现LIMIT_USERID=1，CLogin账号长度判断>=1；Mir2Ei.ini文件名常量实际写为Mir3.ini；服务端地址/端口存在硬编码默认值。需要进一步追配置读取和界面素材编号调用点。
- 常规阅读累计127/495（25.66%）；理解完成56/495（11.31%）；已读未理解71；未完整阅读368；partial 0。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增：`LoginAvi.cpp`（132行）与 `LoginAvi.h`（48行），共180行；两文件已记录为完整阅读，理解状态暂不勾选。
- 登录AVI职责：`CLoginAvi`负责Intro/Logo两路AVI生命周期与状态切换；Intro播放结束切到静态登录背景；Logo的DrawBlend播放检测目前被注释，需核验调用方状态切换及AVI资源缺失路径。
- 大文件专项新增：`GameProcess/Actor.cpp` 1551–1850，共300行。读取覆盖DrawEffect、UpdateMotionState、UpdateMove开头；见专项记录。
- 本轮无Android实现、APK或模拟器/真机验收证据；Android独立复刻可执行度仍为0%。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增完整阅读：`LoginProcess.h`（120行）、`Login/Login.h`（46行），共166行；`LoginProcess.cpp`此前已在审计中标记完整阅读，本轮重新通读1105行并补齐职责分析，不重复计入新增阅读量。
- 已还原登录总控状态机：INI读取服务器配置→加载登录资源/补丁器/AVI/登录窗/选区窗→Gate连接→开场动画→账号登录→服务器列表→选服响应解析目标游戏服务器→切换角色选择进程。角色选择切换由 `SetNextProc` 删除登录资源、替换全局过程指针并调用角色选择过程Load完成。
- 风险发现：RenderIntro的静态计时累计值超过100后不归零；选服响应IP通过strcpy写入全局缓冲区；邮箱校验空指针判定顺序有问题；身份证/日期校验使用的局部字符串缓冲区缺少明确终止符。
- 大文件专项新增：`GameProcess/Actor.cpp` 1851–2150，共300行；完成UpdateMove尾部和DrawActor/DrawHPBar/DrawName/ChatMsgAdd开头分析。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK或设备验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规线：重新核验已阅读的 `Login/Login.cpp`（294行）并完成职责理解，常规完整阅读文件数不变（131/495），理解完成仍为58（本轮没有新增理解完成文件计数）。
- 登录输入细节：四按钮（登录/新用户/改密/退出）与两个输入框；账号、密码共用一个Win32 Edit控件，通过SetFocusBefore/After在原生输入控件与自绘状态之间同步；Enter/Tab切换焦点；账号至少LIMIT_USERID字符且密码非空时调用ClientSocket.OnLogin。
- 新用户/改密按钮在本类只关闭输入面板，没有直接调用注册/改密接口；需追其他进程/窗口。
- 重要风险：Pass[16]按输入长度填星号但没有显式终止符；SetFocusBefore存在lstrcpy无边界拷贝；Create未见初始化m_nUserState，需追基类/调用方初始化。
- 大文件专项新增：`GameProcess/Actor.cpp` 2151–2450，共300行；覆盖玩家聊天气泡尾部、NPC绘制、NPC转向/受击和消息分发开头。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或设备验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增：`New Account/NewAccount.cpp`（254行）与 `New Account/NewAccount.h`（47行），共301行；均完成职责理解。
- 关键结论：新用户窗口目前并非完整可用功能。Create、键盘、鼠标按钮、Render的主要实现均被块注释；有效代码仅剩少量焦点输入同步和按钮按下标志处理。头文件保留的按钮/输入状态接口不能证明注册流程实际可用。
- 风险：残留SetFocusBefore仍有lstrcpy无边界拷贝；不能把注释中的旧注册流程纳入Android复刻验收。
- 大文件专项新增：`GameProcess/Actor.cpp` 2451–2750，共300行；涵盖NPC消息处理、NPC动作帧推进、CHero初始化/创建和武器/受击音效映射。
- Android独立复刻可执行度仍为0%，本轮无Android实现、APK构建或设备验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增：`Select Srv/SelectSrv.cpp`（246行）与 `Select Srv/SelectSrv.h`（44行），共290行；均完成职责理解。
- 选区窗口按服务器链表构建按钮，8个一列；鼠标抬起命中后调用 `OnSelectServer(serverName)`。按钮文字/背景颜色表达普通、焦点和按下状态。
- 风险：服务器名称/标题使用strcpy；列表计数额外加1的哨兵语义需核对；选区窗口边框高度计算疑似错误；D3D绘制恢复WORLD矩阵但未完整恢复VIEW/PROJECTION及全部渲染状态。
- 大文件专项新增：`GameProcess/Actor.cpp` 2751–3050及3051–3350，共600行。覆盖玩家角色移动帧推进、护盾特效、角色描述/外观同步、冲刺/后退、死亡、走跑、转向、受击、攻击和魔法投射物处理。
- Android独立复刻可执行度仍为0%；本轮无Android实现、APK构建或设备验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增：`ServerSelectProcess/SvrSelProc.h`（34行），完成理解。结合此前已读的cpp确认该过程当前为空壳：Load/DeleteProc无实现，画黑屏，Enter直接进入角色选择；它不是实际选区界面。
- 重新核对已读的 `Common/ClientSocket.cpp` 选服实现：`OnSelectServer(char *pszServerName)`虽然接收服务器名参数，但实际发送固定字符串 `ktest`，完全忽略传入的服务器名称。这是客户端选区按钮与网络请求之间的明确逻辑缺陷/测试残留；不能按函数参数名推断已发送用户选中的区服。
- 大文件专项新增：`GameProcess/Actor.cpp` 3351–3650，共300行，覆盖技能施放、角色消息队列、角色动作帧更新、技能效果帧保持及死亡状态锁帧。
- Android独立复刻可执行度仍为0%；本轮无Android实现、APK构建或设备验收证据。


## 本轮追加（2026-12-10 UTC）

- 常规逐文件完整阅读新增：`LoginProcess/Patch.cpp`（693行）与 `Patch.h`（69行），共762行，均完成职责理解。
- CPatch是旧客户端WinINet FTP增量补丁器：下载补丁日期列表、版本清单，比较注册表中的Last Patch Date，再按0/1/2/3状态逐个分块下载文件；不是本地资源完整性扫描器，也不是Android热更新实现。
- 风险已记录：未初始化成员、Progress除零、版本数组越界、字符串/scanf无边界、fopen失败后fclose空指针、FTP句柄失败路径和下载校验不足等。
- 大文件专项新增：`GameProcess/Actor.cpp` 3651–3950，共300行；分析技能效果收尾、角色外观切换和CHero::DrawActor的坐骑/武器/身体/头发图像索引、绘制矩形、目标命中区域与阴影绘制顺序。
- Android独立复刻可执行度仍为0%；本轮无Android实现、APK构建或设备验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读统计（审计核验）：138/495；理解完成65/495；已读未理解73；待完整阅读357。Patch.cpp（693行）与Patch.h（69行）已在本轮重新核对其审计状态，均为完整阅读且理解完成，不重复计数。
- 新增常规完整阅读：SelGate/ClientSockMsg.cpp（119行），understood=true。该文件只负责异步Socket事件接收、保活/重连及原始消息入队；没有直接处理CM_SELECTSERVER或ktest。
- 本轮服务端选服追踪结论：目前只能确认ClientSockMsg.cpp是接收入口，不能把它当作CM_SELECTSERVER业务处理器；下一步应追消息线程/队列消费者与协议分发函数，核实客户端固定发送ktest的实际语义。
- Android独立复刻可执行度仍为0%：本轮没有Android实现、APK或模拟器/真机验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读：本轮新增 `SelGate/ThreadFuncForMsg.cpp`（141行）、`SelGate/ServerSockMsg.cpp`（217行）、`SelGate/IOCPFunc.cpp`（53行），均完整阅读并理解；累计完整阅读142/495，理解完成69/495，已读未理解73，待完整阅读353。
- 选服/网关链路阶段性结论：`SelGate/ServerSockMsg.cpp`接收客户端连接并把客户端包封装为`%A<socket>/<packet>$`发往登录服务器；`ThreadFuncForMsg.cpp`解析`%...$`帧并将登录服务器返回内容按socket转发给客户端。`ClientSockMsg.cpp`仅负责接收与队列入队。SelGate本身是转发层，不是选区业务处理层；`ktest`究竟如何处理必须继续追登录服务器的消息分发实现。
- `IOCPFunc.cpp`有效逻辑只有Windows版本能力检查，IOCP线程创建实现已整段注释。
- Android独立复刻可执行度仍为0%，本轮没有Android代码、APK或模拟器/真机验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增5个文件：`LoginGate/ThreadFuncForMsg.cpp`（138行）、`LoginGate/ServerSockMsg.cpp`（213行）、`LoginGate/ClientSockMsg.cpp`（106行）、`LoginSvr/ThreadFuncForMsg.cpp`（79行）、`LoginSvr/ServerListProc.cpp`（104行），均完整阅读并理解；本轮新增640行。
- 登录/选区链路进一步定位：LoginGate仍是Socket中继；真正业务分派在`LoginSvr/ThreadFuncForMsg.cpp`，解码消息后`CM_IDPASSWORD`进入`ProcLogin`，`CM_SELECTSERVER`进入`ProcSelectServer(pSendBuff->sock, DefaultMsg.wParam)`，`CM_ADDNEWUSER`进入`ProcAddUser`。因此服务端选服业务使用解码后的`wParam`作为参数；还需读取`ProcSelectServer`定义和GateInfo实现，确认它代表服务器索引/编号还是其他值。
- 客户端`OnSelectServer`传入服务器名称但发送端构造DefaultMsg时参数均为0并附带固定`ktest`，服务端当前已见调用仅取`DefaultMsg.wParam`。这两端存在明确的参数契约疑点；尚未足够证据解释`ktest`的协议含义。
- `ServerListProc.cpp`是服务端管理UI注册表配置列表，不是选服业务逻辑；PublicIP显示写入了与PrivateIP相同的ListView子项，疑似覆盖。
- Android独立复刻可执行度仍为0%；本轮没有Android实现、APK或模拟器/真机验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增：`LegendOfMir2_Server/LoginSvr/GateInfo.cpp`（593行），已完整阅读并完成理解；累计完整阅读147/495（29.70%），理解完成75/495（15.15%），已读未理解72，待完整阅读348。
- 选区协议关键结论已由业务实现证实：`CGateInfo::ProcSelectServer(SOCKET s, WORD wServerIndex)`按`GAMESERVERINFO.index == wServerIndex`查找区服，取其IP并编码回传；因此LoginSvr分发器传入的`DefaultMsg.wParam`确实是区服索引。客户端固定发送`ktest`且构造消息字段为0，与服务端索引契约不匹配，当前链路不能据此完成正确选区。
- `GateInfo.cpp`风险：`pServerIP`未初始化即用于判空；区服索引未命中时路径不健壮；`ParseUserEntry`的switch各case缺少break，导致每个token落入后续case并反复覆盖字段；账号SQL仍由sprintf拼接用户输入。
- 大文件专项新增：`LegendOfMir2_Client/GameProcess/Actor.cpp` 4551–4850，共300行。覆盖主角攻击/技能/动作状态分支与UpdateMotionState后续：普通攻击锁定旧坐标并发送CM_HIT；ERGUM/FIREHIT/POWERHIT/BANWOL分别发送对应协议并加载效果；SPELL1/SPELL2发施法包、保存旧位置、锁定输入并推进技能效果帧；坐下/转向也会发送动作包。需继续核对技能状态清理和服务端确认/回滚路径。
- Android独立复刻可执行度仍为0%；本轮无Android实现、APK构建或模拟器/真机验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增2个文件：`LegendOfMir2_Server/DBSvr/GateInfo.cpp`（409行）和`LegendOfMir2_Server/DBSvr/GateCommSockMsg.cpp`（137行），均完整阅读并完成理解，共546行。
- DBSvr职责结论：GateCommSockMsg是DBSvr的Gate TCP接入/帧分发入口；GateInfo负责用户会话帧、角色查询/创建/删除及角色进入游戏前的服务器分配。角色进入游戏时按游戏服务器connCnt选择最低负载节点，递增连接计数，加载角色记录并返回SM_STARTPLAY和服务器IP。
- 新发现风险：空游戏服务器列表会使pBestServer空指针解引用；空DB游戏服务器列表可能导致pServerInfo未初始化；DBSvr的多条SQL仍直接sprintf拼接用户字段；角色选择时connCnt锁被注释，负载均衡存在竞态；Gate FD_READ查找不到会话时未保护空指针，FD_CLOSE仅减计数未见释放/摘链。
- 大文件专项新增：`LegendOfMir2_Client/GameProcess/Actor.cpp` 4851–5450，共600行（连续两个300行区间）。补齐UpdateMove：移动到末帧时提交地图移动缓冲、清除像素/瓦片偏移、校验视口中心并调整地图；连续按键时在动作完成处再次派发鼠标输入；跑步分支调用SetMovedTileBuffer时第二个参数疑似误传m_shShiftTileX而非Y。随后确认CMyHero::DrawActor将主角固定在屏幕中心，再委托普通怪物/英雄绘制路径。
- Android独立复刻可执行度仍为0%；本轮无Android代码、APK或设备验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增2个客户端文件：`LegendOfMir2_Client/Mir2Ex.cpp`（153行）和`LegendOfMir2_Client/Sound/BMMP3.cpp`（283行），均完整阅读并理解，共436行。
- Mir2Ex.cpp证据：WinMain创建窗口/声音/精灵/Winsock，先后Load登录、角色选择、游戏三个过程，最终直接设置游戏过程；主循环仅按全局过程状态RenderScene并Present。此处存在明显调试残留/流程绕过疑点，需核查原版流程真实切换点。
- BMMP3.cpp证据：DirectShow初始化核心代码被注释，InitBMMp3恒返回FALSE；LoadMp3因此不能正常初始化，且函数返回值仍恒TRUE。m_hWnd赋值也处于注释块中。Android需以平台音频服务替代DirectShow。
- 大文件专项新增：`LegendOfMir2_Client/GameProcess/Actor.cpp` 5451–5750，共300行。复读确认方向计算将目标相对位置分成8方向；鼠标坐标映射为地图瓦片；CanNextHit按等级、攻击速度、手部负重计算攻击间隔；CanWalk/CanRun受技能延迟、HP与受击时间限制；OnLButtonDown先交互界面，再检查动作锁/输入锁/消息队列，按Shift强制攻击、Alt切割、目标距离、地图可通行性选择攻击/走路/站立，障碍时搜索可走方向。
- Android独立复刻可执行度仍为0%；本轮无Android实现、APK或设备验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增2个客户端声音文件：`LegendOfMir2_Client/Sound/BMMP3.h`（60行）和`LegendOfMir2_Client/Sound/Sound.cpp`（223行），共283行，均已完整阅读并理解。
- BMMP3.h确认MP3封装接口与COM/DirectShow指针状态；其中IsPlaying()实际返回m_bInited而不是m_bIsPlaying，接口语义错误。
- Sound.cpp确认DirectSound底层负责PCM设备/主缓冲、3D Listener及MIDI/Wave/AUX音量控制；发现Enable3d查询接口失败时临时缓冲未释放、Create部分失败路径保留设备接口等资源管理风险。
- 大文件专项新增：`LegendOfMir2_Client/GameProcess/Actor.cpp` 5751–6050，共300行。OnRButtonDown依据鼠标目标方向决定转向、走路或跑步；步行/奔跑根据地图通行性尝试1/2格（骑马可3格），受阻时枚举八方向选距离目标最近的可走瓦片。SetMagic按技能ID分组为突进、SPELL1、SPELL2等动作，更新施法时间与延迟；部分剑技则直接发送网络施法消息。
- Android独立复刻可执行度仍为0%；本轮没有Android实现、APK或设备验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增 `LegendOfMir2_Client/Sound/SBuffer.h`（81行）与`LegendOfMir2_Client/Sound/SBuffer.cpp`（722行），合计803行，均完整阅读并理解。
- SBuffer负责WAV文件/内存/资源加载、RIFF/WAVE解析、DirectSound缓冲创建与复制、Pan/音量/频率、3D空间音效及流式块播放；与CSound设备层、BMMP3背景音乐封装分工不同。
- 发现风险：WAV块解析缺少长度边界校验、文件路径拼接无边界保护、fread返回值未充分检查、缓冲创建失败路径资源清理不完整、部分按索引操作缺少范围校验。
- 大文件专项新增：`LegendOfMir2_Client/GameProcess/Actor.cpp` 6051–6350，共300行。SetMagic尾部按技能设置防止攻击施法期间断线的时间戳，并对攻击玩家施加随机PK延迟；OnKeyDown把F1–F8映射为技能快捷键，检查施法冷却和MP，再按目标位置计算方向并调用SetMagic；空格键轮换近战攻击动作类型。
- Android独立复刻可执行度仍为0%；本轮无Android代码、构建或设备验收证据。


## 本轮进度补充（2026-12-10 UTC）

- 常规完整阅读新增 `LegendOfMir2_Client/Sound/MirSound.h`（91行）与`LegendOfMir2_Client/Sound/MirSound.cpp`（1101行），合计1192行，均完整阅读并理解。
- CMirSound是游戏声音事件与底层CSBuffer/CSound/CBMMp3之间的调度层，管理WAV索引、缓存、角色空间音效、环境音、背景音乐淡入淡出和音量模式。
- 新发现：构造函数遗漏多个成员初始化；WAV列表分配数量与读取数量不一致，后续按FieldCount遍历存在越界风险；角色音效目标Y坐标错误使用Sy而非Dy；FreeNotUseBuffer遇到未播放缓冲（最后使用时间0）可能死循环；背景音乐文件名硬编码为1.mp3。
- 专项行数纠正：Actor.cpp 6051–6162实际112行，之前误记为300行；已在专项记录中更正，专项累计应扣除188行。
- Android独立复刻可执行度仍为0%，本轮无Android实现、构建或设备验收证据。


## 2026-12-10 06:07 UTC 继续阅读：Sound接口与清单类型

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完整读取并理解：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/Sound/Sound.h` | `f27e985de466e32308c59ae4cf3f825bcc90be81` | 1–65 / 65 | 65 |
| `LegendOfMir2_Client/Sound/TypeDef.h` | `86702539f7892fa887a22188ca87ecc26c79b37f` | 1–43 / 43 | 43 |

Sound.h定义DirectSound设备、3D Listener/Buffer、连续播放、设备能力和CD/DIGI/MIDI音量控制接口；TypeDef.h定义WAV清单结构，WAVELIST为16字节，WAVELISTHEADER为58字节，且结构体采用1字节packing。Android侧应显式解析packed二进制字段，避免默认结构体对齐差异；音频设备实现应隔离Windows COM指针。

专项线本轮重新从参考仓库回读Actor.cpp 6051–6162，实际112行，与既有纠错一致；这是对既有区间的核验，不重复计入新增专项行数。Actor.cpp在6162行结束，6163行以后无内容。

### 本轮核验后的累计统计
- 常规完整阅读：159/495（32.12%）。
- 理解完成：87/495（17.58%）。
- 已读未完成理解：72；待完整阅读：336；partial：0。
- 本轮新增常规完整阅读108行、2个文件；专项新增行数0（复核既有112行尾段，不重复累计）。
- Android独立复刻可执行度：0%；本轮无Android实现、构建或模拟器/真机验收证据。



## 2026-12-10 06:10 UTC 继续阅读：Direct3D数学辅助模块

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮完整阅读并理解：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dmath.h` | `1d877d5baeeeed8b51b1099a5d6b35fcf8221527` | 1–81 / 81 | 81 |
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dmath.cpp` | `af57f4ea6a29e5fd681034040b0d730986a03382` | 1–324 / 324 | 324 |

实现涵盖矩阵乘法/求逆、齐次向量与顶点变换、轴角/欧拉角/四元数互转、四元数乘法和SLERP。发现矩阵求逆未检查行列式为零；RotationFromQuaternion在零角附近存在除零风险；QuaternionFromMatrix的else分支为空，后续代码却重建并覆盖输入矩阵而非生成四元数，非正迹路径可能留下未初始化输出；SLERP未钳制点积与插值参数。矩阵约定为平移位于矩阵第4行，移植时必须明确行/列向量约定。

### 本轮统计
- 常规完整阅读：161/495（32.53%）。
- 理解完成：89/495（17.98%）。
- 已读未完成理解：72；待完整阅读：334；partial：0。
- 本轮新增完整阅读405行、2个文件。
- 大文件专项：另行复读服务端 `GameSvr/ObjectPlayer.cpp` 2801–3100，覆盖300行；该文件已在常规线完整阅读，不重复计入常规文件数。
- Android独立复刻可执行度仍为0%，本轮无Android实现、构建或模拟器/真机验收证据。



## 2026-12-10 06:14 UTC 继续阅读：Direct3D通用工具模块

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮常规线完整读取并理解：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dutil.h` | `69c6445eea6d1c0f9572a60aad9876427becdcd1` | 1–109 / 109 | 109 |
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dutil.cpp` | `bd4374b73de31d850bafaefbe4be31b14414cc2a` | 1–109 / 109 | 109 |

该模块提供Direct3D设备/表面/材质/灯光结构初始化、视图与投影矩阵、轴旋转矩阵、DXSDK媒体路径及混合渲染状态。视图矩阵对视线与up向量退化有回退；风险包括注册表媒体路径使用固定512字符缓冲并以lstrcat追加、投影矩阵参数校验不完整、任意轴旋转未防零向量归一化、Blend状态接口不检查设备指针/HRESULT且依赖调用方恢复状态。头文件内联平移矩阵再次确认平移位于第4行，与d3dmath约定一致。

### 本轮核验统计
- 常规完整阅读：163/495（32.93%）。
- 理解完成：91/495（18.38%）。
- 已读未完成理解：72；待完整阅读：332；partial：0。
- 本轮新增常规完整阅读543行、2个文件。
- 大文件专项本轮另增服务端 `GameSvr/ObjectPlayer.cpp` 3101–3209，实际回传109行；该文件常规线已读，不重复计入常规统计。
- Android独立复刻可执行度仍为0%；本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 2026-12-10 06:20 UTC 继续阅读：Direct3D纹理管理器

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮常规线完整阅读并理解：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.h` | `a52dc2007dbf40c6e8d2aae071ad199be16da5cb` | 1–62 / 62 | 62 |
| `LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.cpp` | `cbbc634cbe55f6482e8b89a308a0589c7956bb08` | 1–1025 / 1025 | 1025 |

该模块通过全局单链表管理具名纹理，支持BMP/TGA读取、设备像素格式枚举、DirectDraw表面创建、设备丢失后的失效/恢复、像素拷贝和格式转换。TGA支持未压缩与RLE true-color。发现高风险：纹理名及文件路径多处无边界检查；TGA短读、像素深度、尺寸乘法和RLE packet长度未校验；RGBA数组new[]与SAFE_DELETE标量delete不匹配；恢复后的纹理尺寸可能因POT/设备限制变化，而RGBA复制按目标宽度索引原始数组；多个COM接口调用未检查失败；全局管理器只删除链表头，析构函数不递归释放其余节点。此模块是Android纹理上传/资源生命周期设计的重要参考，但不能直接照搬其错误的所有权和尺寸处理。

### 本轮统计
- 常规完整阅读：165/495（33.33%）。
- 理解完成：93/495（18.79%）。
- 已读未完成理解：72；待完整阅读：330；partial：0。
- 本轮新增常规完整阅读1087行、2个文件。
- 大文件专项本轮另增服务端 `GameSvr/ObjectPlayer.cpp` 1451–1750，实际300行；该文件常规线已读，不重复计入常规统计。
- Android独立复刻可执行度仍为0%；本轮没有Android实现、APK构建或模拟器/真机验收证据。


## 2026-12-10 07:34 UTC 继续阅读：DirectDraw 与 WIL/WIX 纹理路径

参考仓库 `legend176/LegendOfMir2_VC`，固定提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`。本轮常规线完整阅读并理解：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/D3DCommon/ddutil.h` | `1f7735948824326995d87cd14ff80fc8608d761a` | 1–29 / 29 | 29 |
| `LegendOfMir2_Client/WindHorn/D3DCommon/ddutil.cpp` | `f3c4f494fde5a5a9b9c6dd1941bc9b541e1a7780` | 1–560 / 560 | 560 |
| `LegendOfMir2_Client/WindHorn/WHWilTexture.h` | `c6e239b0b90c6d63170f19ad5ccc2c1025c9dc0e` | 1–54 / 54 | 54 |
| `LegendOfMir2_Client/WindHorn/WHWilTexture.cpp` | `5f09fc611de63fe70805662e5449fcc02be6c196` | 1–694 / 694 | 694 |

合计新增常规完整阅读4个文件、1337行，均标记理解完成。

### 关键架构辨析
- `ddutil.cpp`是早期GDI/DirectDraw辅助路径：BMP资源/文件、调色板、颜色键，以及自定义surface裸数据、8位BMP、旧式WIL顺序读取；它不等同于WIL/WIX映射纹理缓存。
- `WHWilTexture.cpp`通过`CMappedWilFile`提供的图像数据建立纹理缓存，缓存键为WIL文件名+图像索引；保留外部`WORD*`压缩数据，按设备caps选择16bpp格式、POT/最大尺寸约束，解释`0xC0`透明跳过段与`0xC1`像素复制段，再写入DirectDraw surface。
- 纹理生命周期包括创建空缓存、按需Restore、Invalidate、GetSurface和Destroy；资源数据解析/映射与GPU surface创建是不同职责层。

### 已核实风险
- `ddutil.cpp`多处未检查CreateSurface/Lock/ReadFile；CreateFile句柄判断误用`if(handle)`；8位BMP路径遗漏最后一行且未按BMP行对齐规则读取，成功路径有资源泄漏；多个new[]/free不匹配；surface复制忽略lPitch。
- `WHWilTexture.cpp`文件名固定80字符并使用lstrcpy；压缩流解码缺少输入长度和目标宽度边界检查；Restore忽略部分COM接口、复制和颜色键错误；外部像素指针所有权不明确；管理器析构只释放链表头。
- `D3DWILTextr_RestoreAllTextures`循环条件是`ptcWILTexture && ptcWILTexture->m_pddsSurface`，一旦遇到第一个surface为空的节点就提前停止；若先调用InvalidateAllTextures，批量恢复将无法遍历缓存。
- 头文件声明`D3DWILTextr_SetTexturePath`，本实现文件中未见定义，需继续搜索全仓库，暂不判断其缺失。

### 累计统计（以本轮更新后的审计文件为准）
- 常规完整阅读：169/495（34.14%）。
- 理解完成：97/495（19.60%）。
- 已读但理解未完成：72；待完整阅读：326；partial：0。
- 本轮新增常规完整阅读1337行、4个文件。
- Android独立复刻可执行度仍为0%；本轮没有Android代码、APK构建或模拟器/真机验收证据。
