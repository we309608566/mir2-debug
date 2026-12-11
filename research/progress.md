# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T08:40:00Z
- 源码文件清点率：100%（495/495）
- 常规完整阅读：85.86%（425/495）
- 常规理解完成：85.25%（422/495）
- 已阅读但尚未标记完全理解：3 个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）。
- 未完成审计阅读：70 个；主要为 IDE 缓存/工程辅助文件、图标位图及少量编译产物，不能简单等同于70个待读 C++ 源文件。
- C/C++ 源码子集：347/347 已阅读，344/347 已标记理解完成。
- Android 独立复刻可执行度：0%（没有新的 Android APK 实机安装、截图和连续移动验收证据）。

## 统计口径

逐文件统计以 research/MIR2-reading-audit.json 为唯一权威来源：status=read 计入完整阅读；understood=true 计入理解完成。当前 JSON 生成时间为2026-12-11T08:06:17Z。自动清点/哈希校验不代表后台自动阅读或 AI 理解。大文件专项不自动改变唯一文件计数。

## 最近专项结论

- ObjectEngine.cpp / ObjectPlayer.cpp 队列并发分析已更正：m_ProcessQ 和 m_DelayProcessQ 是 CWHQueue；PushQ/PopQ 内部通过 CIntLock/CRITICAL_SECTION 互斥保护。
- CPlayerObject::Operate() 读取继承自 CList 的 GetCount()；该方法直接读取普通 m_nCount，不取 CWHQueue 的锁。若与其他线程的 PushQ/PopQ 并发，存在计数数据竞争候选，但尚未证明运行时调度并发成立。
- CUserInfo::Operate() 随后直接调用 m_pxPlayerObject->Operate()；目前尚未完整定位所有用户 Operate 调用点及其线程调度闭环。
- CWHQueue 析构中的 ClearAll() 不取队列锁；需要核对对象回收是否先确保无并发使用者。
- 此前错误判断已在 research/large-file-analysis.md 明确撤回并保留更正记录。

## 审计记录不一致修复

自动工作流曾错误将完整阅读率写为0/495；正确数据以逐文件 JSON 为准。当前统计为425/495阅读、422/495理解。
