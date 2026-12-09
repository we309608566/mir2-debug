# MIR2 大型源码专项研究记录

- 研究源：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 目标：对大文件采用函数索引、功能分组和跨模块阅读，不将整文件下载/索引误算为已阅读。

## 大型源码清单（按源码树字节数）

| 文件 | 字节数 | 行数 | 优先级/理由 |
|---|---:|---:|---|
| `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp` | 233,623 | 待逐段核验 | 旧 DirectX 图形封装，移植时需辨别底层 API 与游戏语义 |
| `LegendOfMir2_Client/GameProcess/Actor.cpp` | 178,879 | 6,163 | 最高：角色、移动、动作帧、绘制、特效、主角输入 |
| `LegendOfMir2_Client/GameProcess/GameProc.cpp` | 129,251 | 4,208 | 最高：游戏主循环、场景渲染、输入、服务端消息分发 |
| `LegendOfMir2_Server/GameSvr/ObjectPlayer.cpp` | 100,395 | 3,211 | 高：服务端玩家行为、战斗/物品、向客户端广播动作包 |
| `LegendOfMir2_Server/GameSvr/ObjectEngine.cpp` | 83,514 | 3,344 | 高：服务端角色基类、寻路/移动/攻击/魔法/可见对象 |
| `LegendOfMir2_Client/GameProcess/Particle.cpp` | 58,001 | 1,912 | 中高：天气、粒子、雷电/爆炸等特效 |
| `LegendOfMir2_Client/GameProcess/Interface.cpp` | 53,843 | 1,960 | 高：UI窗口栈、焦点、鼠标命中和事件分发 |

## Actor.cpp 本轮分段阅读

已读范围：1-964、1736-2146、2545-2683、2899-3183、3478-3696、4117-4390。

**状态：部分阅读，尚不计入完整阅读或理解率。**

已形成的可核验理解：
1. `CActor::Create` 按角色性别/类型选择图像组；用动作首帧、外观编号、方向和每方向帧数计算动作帧区间，并设置帧延迟。
2. `SetMotionFrame` 负责切换动作/方向对应帧区间，重置当前帧和延迟；怪物与NPC存在特殊方向映射。
3. `SetMoving` 按八方向将逻辑瓦片移动转换为逐帧像素偏移；斜向同时改变X/Y，移动速度参与偏移。
4. 普通Actor的移动更新在动作接近末帧时调用 `SetMoved` 提交逻辑位置；动画完成后清理偏移并回到站立状态。
5. `DrawActor` 将世界瓦片位置映射到视口像素坐标，叠加视口滚动偏移和逐帧偏移；通过WIL帧元数据取得锚点、尺寸、阴影参数，再绘制阴影、主体、颜色/透明效果和特效。
6. `CHero::UpdateMove` 覆盖步行、跑步、骑马移动、冲刺和击退等动作；移动完成后依据骑马/战斗状态切回对应站立动作。
7. 服务端动作包（如 WALK/RUN/TURN/RUSH/BACKSTEP/DEATH）更新主角动作帧、方向、外观/状态，并驱动移动插值。
8. `CMyHero::UpdatePacketState` 在可接受状态下从队列取包，优先处理死亡包；普通动作包有队列积压加速逻辑。主角移动/击退还会触发地图滚动。
9. 主角点击输入根据鼠标屏幕坐标换算目标瓦片，查询地图可通行性，决定走/跑/攻击/转向；这为 Android 摇杆移植提供了输入到逻辑方向的边界，但还需完整核验SetMotionState与服务端权威位置更新。

## 下一批单独研究顺序

1. `GameProc.cpp`：先读 Init/Load/RenderScene/RenderObject/窗口输入/ProcessPacket。
2. `ObjectEngine.cpp`：读移动、碰撞/可达位置、攻击和可见对象。
3. `ObjectPlayer.cpp`：读玩家动作请求、服务端处理和广播消息，逐条对照客户端包处理函数。
4. `Interface.cpp`：读窗口列表、焦点、命中测试和鼠标事件。
5. `WHDXGraphic.cpp`：先分离纯 DirectX 设备/表面封装与上层图像合成规则，不把底层 API 当作必须照搬的逻辑。

## 统计纪律

- 函数索引或脚本扫描不算源码阅读。
- 分段已读但有缺口的文件只记为 partial。
- 完整阅读需要覆盖全部有效源码行；理解需要解释职责、状态变化、输入输出及关键依赖。
- Android 可执行度必须由实现和真实运行验证支撑。
