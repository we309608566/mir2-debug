# MIR2 源码研究进度

- 参考仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 研究记录仓库：`we309608566/mir2-debug`（仅在此仓库维护研究记录/开发修改）
- 更新时间：2026-12-10T22:35:00+00:00

## 常规逐文件阅读与理解

| 指标 | 数量 | 比例 |
|---|---:|---:|
| 清点记录 | 495/495 | 100% |
| 完整阅读 | 425/495 | 85.86% |
| 理解完成 | 386/495 | 77.98% |
| 已读待理解 | 39 | — |
| 未完整阅读 | 70 | — |

统计口径：从审计JSON的`files`逐项重算；`status=read`才计入完整阅读，`understood=true`才计入理解完成。70项未读记录主要是IDE缓存/工作区元数据、图标位图、光标、编译产物和工具二进制，不得伪记为源码阅读。495是仓库清点记录总数，不等于495个源码文件。

## 本轮实际推进

- 从47项已读待理解中完成8项窗口模块理解：`GuildMasterWnd.cpp/.h`、`GuildWnd.cpp/.h`、`HorseWnd.cpp/.h`、`QuestWnd.cpp/.h`。理解完成数增加8，待理解从47降至39；完整阅读数不增加，因为这些文件此前已完整阅读。
- 与`Interface.cpp`（SHA `a176e4f964187bb27afb3b0aa2764fe7ef14643d`）的CreateInterface、ShowWndList、鼠标事件和滚轮路由交叉核验：GuildMaster/Horse/Quest均为单按钮窗口，按钮帧630/631，定位在窗口左上角+(567,413)；GuildWnd虽声明5个按钮，但实现未初始化、绘制或响应这些按钮。
- 这四类窗口头文件声明滚轮上下接口，但Interface滚轮路由只分发给Inventory、Status、NPC和ChatPop，没有分发给GuildMaster/Guild/Horse/Quest。
- GuildMasterWnd按钮点击的Interface分支调用`WindowActivate(_WND_ID_EXCHANGE)`，即切换到交换窗口；是否是设计意图仍需结合原始UI交互确认，不直接定性为缺陷。
- 这些窗口类不包含完整公会成员、马匹或任务数据模型；窗口外观存在不等于业务功能已经实现。

## 大文件专项

- `ObjectPlayer.cpp`：固定SHA `b4c35b3bd7c30c5be73d0716ae5e8da9d4a1c162`，3211行，既有逐段覆盖1–3211无缺口；理解仍为部分完成。已厘清Run/SpellXY/DoSpell/Operate、延迟队列与普通队列消费、CM_WALK/CM_RUN反馈与RM_WALK/RM_RUN广播。装备数据库更新、属性成长、技能完整分支、队列裸指针生命周期仍待核验。
- `Actor.cpp`：6163行；已有锁字段赋值点搜索及上下文研究，但未证明全文件逐行覆盖。
- `WHDXGraphic.cpp`：6295行完整覆盖；`d3dtextr.cpp`：1031行完整覆盖。其余大文件继续按实际行段审计。

## Android复刻验收

**可执行度：0%。** 本轮没有真实Android构建、模拟器/真机截图和连续移动验收证据。

## 下一批工作

1. 从39项待理解中选取明确模块，完成源码和调用点交叉核验。
2. 70项未读继续核对类型；如果全部为非源码/二进制/IDE元数据，不强行增加阅读数。
3. 继续ObjectPlayer.cpp未闭环功能组，并独立推进Actor.cpp逐段阅读。
4. 每轮更新审计、进度和专项记录并重新fetch复核；不声称无人值守后台持续运行。
