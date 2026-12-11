# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T08:12:00Z
- 源码文件清点率：100%（495/495）
- 常规完整阅读：85.86%（425/495）
- 常规理解完成：85.25%（422/495）
- 已阅读但尚未标记完全理解：3 个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）；这些文件正在进行独立大文件专项分段研究，专项研究不替代整文件理解标记。
- 未完成审计阅读：70 个；当前清单中主要为 IDE 缓存/工程辅助文件、图标位图及少量编译产物，不能简单等同于70个待读 C++ 源文件。
- C/C++ 源码子集：347/347 已阅读，344/347 已标记理解完成。
- Android 独立复刻可执行度：0%（本记录没有新的 Android APK 实机安装、截图和连续移动验收证据）。

## 统计口径与数据源

逐文件统计以 research/MIR2-reading-audit.json 为唯一权威来源：status=read 计入完整阅读；understood=true 计入理解完成。不得使用本文件或自动工作流的汇总数字反向覆盖逐文件审计数据。

自动清点/哈希校验工作流只负责清单、Blob SHA、审计数据和队列维护，不代表后台自动阅读或 AI 理解。大文件专项分段研究单独记录在 research/large-file-analysis.md，不自动改变上述唯一文件计数。

## 近期新增专项结论

- ObjectEngine.cpp：补查 CCharObject::AddProcess / AddDelayProcess，发现两处生产端的 m_cs 临界区保护调用均被注释；二者分别 PushQ 到 m_ProcessQ / m_DelayProcessQ。
- ObjectPlayer.cpp：Operate 分别 PopQ 消费延迟队列和即时队列；即时队列 PopQ 周围的临界区调用也被注释。生产端与消费端存在共同缺少显式锁保护的静态证据；是否构成运行时数据竞争，仍需核对队列内部同步语义、对象调度线程和所有调用者。
- 该专项发现不改变常规阅读/理解计数。

## 已知审计问题

此前自动生成的 progress.md 曾将完整阅读率错误写为 0.00%（0/495），与逐文件审计 JSON 中的 425 个 read 状态冲突。本文件现按 JSON 重新计算并更正；后续需修复汇总生成逻辑，避免再次覆盖正确统计。
