# MIR2 源码研究进度

- 参考仓库：legend176/LegendOfMir2_VC
- 固定参考提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 研究记录仓库：we309608566/mir2-debug（仅在此仓库维护研究记录/开发修改）
- 更新时间：2026-12-10T22:48:00+00:00

## 常规逐文件阅读与理解

| 指标 | 数量 | 比例 |
|---|---:|---:|
| 清点记录 | 495/495 | 100% |
| 完整阅读 | 425/495 | 85.86% |
| 理解完成 | 406/495 | 82.02% |
| 已读待理解 | 19 | — |
| 未完整阅读 | 70 | — |

按审计JSON逐条统计；495是仓库清点记录总数，不等于495个源码文件。70项未读主要是IDE元数据、位图/图标/光标及编译产物，不将二进制假记为源码已读。

## 本轮实际推进

- 完成InventoryWnd.cpp/.h、Item.cpp/.h四个文件的理解闭环；理解完成新增4，待理解减少4，完整阅读数不变（此前已完整读取）。
- 背包与腰带使用固定ITEMSET数组；拖拽临时物品集中存放在COMMONITEMSET，服务器响应前由bWaitResponse锁定；双击物品会发送CM_EAT。
- 确认SetBeltFromCommon只清sizeof(pointer)字节、腰带点击路径索引用错导致潜在越界；物品显示实现存在szName[15]定义却读取[20]及多个互斥条件用&&的逻辑错误；DrawItem返回值不能代表绘制成功。
- 本地.itm直接保存原始ITEMSET内存布局，读写未验证字节数/版本，存在兼容性和截断文件风险。

## 大文件专项（独立于常规统计）

- ObjectPlayer.cpp：固定SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162，3211行连续覆盖1–3211；本轮深化700–1120、1120–1450、1450–1900段，继续追踪能力重算、装备穿脱校验、背包数据编码和施法分支，不新增行覆盖区间。
- RecalcAbilitys从基础能力复制工作能力，遍历穿戴槽叠加标准物品参数/重量，重新计算攻击速度、命中、恢复、抗性和手持光照；防御/魔防状态再叠加等级相关增量。RecalcLevelAbilitys按职业/等级公式重建基础属性，并将当前HP/MP限制到新上限。
- ServerGetTakeOnItem先按物品索引查找、CheckTakeOnItem校验性别、手持/穿戴负重及职业属性需求，再写入穿戴索引、重算能力并回送成功/失败；摘下物品按穿戴槽索引匹配后清零并重算。SendBagItems把普通装备与通用物品分开编码为同一客户端记录格式，按斜杠分隔并带总数量。
- Actor.cpp 6163行已完整覆盖且理解完成；WHDXGraphic.cpp 6295行、d3dtextr.cpp 1031行均完成逐段覆盖。

## Android复刻验收

**可执行度：0%。** 本轮无APK构建、模拟器/真机截图或连续移动验收证据。

## 下一批

1. 从剩余25项已读待理解文件继续闭环，优先核对GameProc.h/Interface.h与物品交互消息处理。
2. 继续ObjectPlayer.cpp装备/物品数据库更新与技能分支的交叉核验，特别检查穿戴索引、物品记录删除/耐久变化和发送编码边界。
3. 对70项未读逐类确认是否存在真正可读源码/配置，不为提升统计而虚增阅读数。
4. 每轮更新后重新拉取审计和报告复核；不声称后台无人值守持续运行。


## 本轮实际推进（2026-12-10 22:31 UTC）

- 重新拉取并核对三份研究记录；审计基线为495条、425项完整阅读、400项理解完成、25项已读待理解、70项未完整阅读。
- 本轮完成4个已读文件的理解闭环：GameProc.h、Interface.h、LightFog.cpp、LightFog.h。常规完整阅读数仍为425；理解完成由400增至404，已读待理解由25降至21。
- GameProc.h与GameProc.cpp交叉确认游戏过程对象、消息队列、场景/地图/移动/输入职责；Interface.h与Interface.cpp交叉确认UI对象集中持有、窗口Z序及事件入口。
- LightFog.cpp/h已理解顶点网格、三角形索引、基准光色、Ring/Circle/Ellipse衰减和Direct3D乘色混合路径；记录了零半径除零及坐标输出指针缺少保护等静态风险，未声称动态复现。
- 70项未读清点中，当前可见条目主要为IDE数据库/配置缓存、资源图标位图、编译产物和工具二进制；仍保留未读状态，不用它们冒充源码阅读。
- Android复刻可执行度仍为0%：本轮没有APK构建、模拟器/真机截图或连续移动验收。

## 下一批

1. 优先闭环CharacterProcess.cpp（角色列表协议已发现客户端/服务端编码不一致，继续核对是否存在其他转换层）及StatusWnd.cpp/h。
2. 大文件专项继续ObjectPlayer.cpp物品数据库增删、耐久更新、装备索引和消息编码容量；整文件行覆盖已经完成，后续深化不重复增加覆盖行数。
3. 继续按真实源码证据减少已读待理解数量；若没有新增完整源码行覆盖，明确报告不变。


## 本轮实际推进（2026-12-10 22:48 UTC）

- 常规线完成StatusWnd.cpp/.h两个已读文件的理解闭环；完整阅读仍为425/495，理解完成由404增至406，已读待理解由21降至19。
- StatusWnd的装备镜像、COMMONITEMSET拖拽、待服务端确认的m_stTakeOnItemSet/bWaitResponse、CM_TAKEONITEM/CM_TAKEOFFITEM以及技能列表/快捷键绑定已逐函数核对。
- 新确认风险：装备槽接口缺少索引边界检查；GetMagicByKey未命中返回最后一个技能项；技能图标NewSetIndex失败后仍解引用元数据；经验比例可能除零；技能等级直接索引训练阈值数组需限制范围。
- 大文件线本轮继续阅读ObjectPlayer.cpp 1901–2500行，深入核验技能施法与Operate队列消费：护符技能扣耐久并生成RM_DURACHANGE；部分魔法通过延迟队列触发，Operate按到期时间处理RM_DELAYMAGIC/RM_MAKESLAVE等；普通队列消费CM_WALK/CM_RUN并返回GOOD/FAIL，CM_TAKEONITEM/TAKEOFFITEM/EAT/DROPITEM分别解码物品标识后调用服务端业务函数，快捷键变化走ServerGetMagicKeyChange。本轮不增加该文件行覆盖量（3211行早已全覆盖）。
- Android复刻可执行度仍为0%，没有APK/截图/移动验收证据。

## 下一批

1. 常规线继续CharacterProcess.cpp及Particle.h等剩余待理解文件；CharacterProcess需继续核对SelectChr实现、消息协议和角色列表解析，不提前标记完成。
2. 大文件线继续ObjectPlayer.cpp的物品DB更新、删除、耐久及索引/编码边界，并与UserInfo物品记录实现交叉核验。
3. 保持常规理解与大文件专项两套独立统计；本轮没有新增大文件行覆盖区间。


## 本轮实际推进（2026-12-10 23:00 UTC）

- 再次拉取审计并按记录逐项重算：495条记录，完整阅读425，理解完成406，已读待理解19，未完整阅读70。本轮没有完成新的常规文件理解闭环，常规计数不变。
- 角色选择协议复核：重新读取CharacterProcess.cpp（886行）、DBSvr/GateInfo.cpp及ProcessGateMsg.cpp。服务端QueryCharacter构造_TQUERYCHR[3]，写入职业、性别、角色名，整体按结构体数组6bit编码；只有角色数1或2才回SM_QUERYCHR，0或3则回SM_QUERYCHR_FAIL。客户端有效分支仍按斜线文本解析name/job/face/level/sex，并读取服务端当前构造路径未生成的星号默认角色标记；ProcessGateMsg没有转换负载。协议差异得到进一步证据，CharacterProcess.cpp继续保持已读待理解，未错误标记理解完成。
- 大文件专项：重新读取ObjectPlayer.cpp 2501–2800行（固定SHA b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162）。补核RM_LOGON对象特征/扩展特征编码、聊天/系统消息编码、RM_TURN/RM_WALK/RM_RUN观察者广播与自身对象过滤，以及攻击/施法事件的SM消息转换。该区间此前已覆盖，本轮新增行覆盖仍为0；理解状态仍部分完成。
- Android复刻可执行度仍为0%：本轮没有APK构建、模拟器/真机截图或连续移动验收证据。

## 下一批

1. 继续追踪CharacterProcess协议是否存在DBSvr之外的代理转换；若无转换，保留客户端/服务端协议不兼容结论并整理最小修复映射方案，不擅自改原始仓库。
2. 常规线从其余已读待理解项中选择有可验证调用链的模块完成闭环；不为增加数字而降低理解标准。
3. 大文件线继续ObjectPlayer物品DB增删、耐久同步、MakeIndex合法性及6bit编码容量边界；不把重复复读计为新增覆盖。


## 本轮实际推进（2026-12-10 23:12 UTC）

- 常规线完成Particle.h理解闭环1项：完整阅读头文件377行，并与Particle.cpp（1912行，固定SHA 304f17bb8fa30daeffa458fea38df812e1db92d8）的57个函数定义及GameProc调用交叉核验。常规完整阅读仍为425/495；理解完成由406增至407，已读待理解由19降至18。
- 明确粒子架构：CParticle保存生命周期/运动/颜色/帧状态；CParticleSystem统一粒子数组、环境力、空气阻力、积分和边界碰撞；Snow/Rain/Fly/Boom/FlyingTail/Smoke各自实现发射、生命周期与D3D7四边形绘制；CElec是独立细分网格闪电带。GameProc主循环更新/绘制雪雨（开关控制）、尾迹和烟雾，CElec当前主循环调用被注释。
- 新核验静态风险：UpdateMove质量为0可除零；UpdateCrash的z上边界误用bounding[1].y、y碰撞分段分母可能为0；零边界配置可能触发即时碰撞；CElec起终点重合时以长度作除数；InitElec的ZeroMemory长度表达式缺少括号导致清零长度不足。均为静态风险，未声称运行时复现。
- 大文件专项本轮再次核对ObjectPlayer.cpp 2801–3211尾段。此区间早已纳入3211行完整覆盖，新增行覆盖为0；补充确认RM_ITEMUPDATE/USERNAME/CHANGEFACE等事件编码、RM_DURACHANGE耐久消息字段映射、物品更新负载由队列节点携带并在统一尾部释放。编码长度返回值仍未完成容量不足语义核验。
- 当前常规统计：495条记录、完整阅读425、理解完成407、已读待理解18、未完整阅读70。Android复刻可执行度仍0%，本轮无APK/截图/移动验收。

## 下一批

1. 继续从剩余已读待理解项中核对角色选择协议与登录窗口焦点状态；BMWnd::SetFocused仅见声明，继续追调用/链接证据，不提前标记完成。
2. 大文件专项转向ObjectPlayer物品DB更新/耐久变化与UserInfo物品记录存储交叉核验；整文件行覆盖不再增加。
3. 70项未完整阅读继续按类型筛查，非源码资源/IDE/编译产物不虚报为源码已读。


## 本轮实际推进（2026-12-10 23:12 UTC）

- 重新读取最新审计后发现理解完成数已由上一轮记录的406变为407（审计文件当前值），本轮以实时审计为准；本轮再完成Water.cpp与Water.h两个已读文件的理解闭环。
- Water.cpp分段核验初始化、顶点网格/索引、Ring/Circle/Elipse局部光照、颜色备份恢复及ShowLightFog绘制；Water.h的状态与接口逐项对应。确认UV滚动、局部光照对顶点颜色和三角形索引的影响；26张纹理只创建/Restore，当前绘制只使用m_bCurrTexIdx，而本文件没有推进索引；bShowFog和m_bShowFog不控制有效绘制分支。确认零半径除零、椭圆半径比例除零、坐标指针/范围缺少校验等风险。外部调用时序和纹理索引更新仍待追踪，不将其写成已解决。
- 常规统计：完整阅读425/495，理解完成409/495，已读待理解16，未完整阅读70。本轮理解新增2项；完整阅读数量不变。
- 大文件专项：继续复核ObjectPlayer.cpp 2801–3211行尾段。补充RM_DURACHANGE字段映射、RM_ITEMUPDATE负载编码、RM_SENDUSEITEMS装备槽同步、RM_ABILITY/RM_SUBABILITY属性同步，以及RM_CHANGEMAP、RM_DEATH、RM_LEVELUP等状态事件。发现RM_RUSH/RM_PUSH中原本过滤自身对象的if被整段注释，当前分支仍无条件SendSocket，需核验每用户ProcessQ的消息生产范围及客户端自身动作处理，作为自回显/重复动作候选。该段此前已覆盖，本轮新增行覆盖仍为0。
- Android复刻可执行度仍为0%，本轮无APK、模拟器/真机截图或移动验收。

## 下一批

1. 常规线继续CharacterProcess.cpp协议不匹配的转换层排查，并从剩余待理解项选择可通过实现和调用点闭环的文件。
2. Water纹理帧索引更新与ShowLightFog调用点仍待在主渲染路径中追踪；不把局部类理解等同于整个水面系统链路完成。
3. 大文件线继续ObjectPlayer物品更新/删除/耐久消息的生产端与消费端交叉核验，特别是RM_ITEMUPDATE和RM_DURACHANGE对应的客户端字段解释。
4. 研究记录已写入后重新拉取三份文件核验计数与内容。
