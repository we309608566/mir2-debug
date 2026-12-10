# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 本轮核验时间：2026-12-10（UTC）
- 源码清点：495/495（100%）
- 常规线完整阅读：356/495（71.92%）
- 常规线理解完成：283/495（57.17%）
- 已完整阅读但理解未完成：73
- 部分阅读：0
- 尚未完整阅读：139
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
- 下一步：继续核查Actor动作延迟的全部写入/恢复路径；常规线从审计中尚未完整阅读的源文件继续，避免重复上述4个文件。
- 所有新代码和研究产物只写入独立仓库 `we309608566/mir2-debug`；原始源码仓库仅作只读参考。
