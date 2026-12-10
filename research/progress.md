# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T17:44:00Z
- 文件清点：495/495
- 常规完整阅读：292/495（58.99%）
- 源码理解完成：220/495（44.44%）
- 已读但理解未完成：72
- 尚未完整阅读：203
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增5个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `GameSvr/ObjectEvent.cpp` | 103 | `35b334a195b9fa00157231da8f0e816012f210b6` |
| `GameSvr/ObjectEvent.h` | 62 | `4abdc1c4aa85f918c9c49d860c29d438801377fe` |
| `GameSvr/ObjectNPC.h` | 33 | `d98b241f31f8620c0347cc8b3ea3c47010a9d3d7` |
| `GameSvr/ObjectPlayerClone.cpp` | 24 | `878f89fd4fe0d7469b7af247bec769db6ea2a8d7` |
| `GameSvr/ObjectPlayerClone.h` | 11 | `355080ae6e1c617b1b1155489c8b7715639e6e8b` |

### 分析结论

- Event实现了地图事件登记/移除、持续时间关闭和火焰事件周期伤害；发现周期tick未初始化、地图/施法者指针依赖生命周期保证等风险。
- Event头文件定义六类事件；基类有虚函数但无虚析构函数，若通过基类指针删除派生事件有风险。
- NPC/商人接口存在空名称实现和strcpy无容量参数问题。
- 玩家克隆复制玩家坐标、地图、外观并登记地图，但没有空指针检查、登记失败回滚；Operate为空且继承玩家类带来额外状态耦合。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameSvr/ProcessMonster.cpp`
- 源SHA：`e2e77e5e43c071bff4c65f2e05b91d63836fff37`
- 请求范围：1–500；实际返回213行，确认EOF为213行。
- 本轮唯一覆盖：1–213，共213行，无重复；专项文件完成。

### 分析要点

- AddCreature按怪物种族索引选择具体CMonsterObject派生类，初始化位置/方向/地图/种族，调用Initialize后登记地图并广播转向消息。
- nMonRace直接索引g_pMonRaceInfo，没有范围检查；GetMap结果未判空，后续可能将空地图传入并解引用。
- RegenMonster按刷新区域随机坐标生成怪物，单次循环运行超过3秒即提前退出；生成失败不更新刷新时间，需核对调用方重试节奏。
- ProcessMonster的AI刷新代码整段注释，实际只运行已有怪物的SearchViewRange和Operate；怪物生成/刷新逻辑当前并未启用。
- AI循环使用`i < g_nNumOfMonGenInfo + 1`，多遍历一个元素；只有在全局数组额外分配哨兵元素时才安全，需核对分配代码。
- 通过m_fIsGhost区分活动与幽灵怪物；幽灵超过3分钟后delete并从刷新列表移除，需核验地图对象表是否已先移除，避免悬挂对象指针。
- 线程每轮SleepEx(1, TRUE)，终止标志g_fTerminated为共享状态；缺少同步/原子语义，退出等待与线程句柄管理需要沿启动代码核验。
- rand()由后台线程使用，若其他线程同时调用全局随机源，随机序列和线程安全需核验平台实现。

## 下一步

- 常规线：继续GameSvr的ProcessNPC、事件调度和地图对象生命周期文件，追踪事件/怪物对象的创建、删除与地图摘链顺序。
- 大文件线：继续追踪怪物生成信息数组的分配、LoadMonsterGenInfo及ProcessMonster线程创建/停止代码，核实+1边界与幽灵删除安全。
- 优先风险：事件指针生命周期、CFireBurnEvent周期初值、怪物种族索引边界、怪物列表哨兵约定和停止服务时线程退出同步。
