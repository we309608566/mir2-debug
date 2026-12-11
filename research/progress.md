# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 统计时间（UTC）：2026-12-11T08:48:00Z
- 源码文件清点率：100%（495/495）
- 常规完整阅读：85.86%（425/495）
- 常规理解完成：85.25%（422/495）
- 已阅读但尚未标记完全理解：3 个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）。
- 未完成审计阅读：70 个；主要为 IDE 缓存/工程辅助文件、图标位图及少量编译产物，不能简单等同于70个待读 C++ 源文件。
- C/C++ 源码子集：347/347 已阅读，344/347 已标记理解完成。
- Android 独立复刻可执行度：0%（没有新的 Android APK 实机安装、截图和连续移动验收证据）。

## 统计口径

逐文件统计以 research/MIR2-reading-audit.json 为唯一权威来源：status=read 计入完整阅读；understood=true 计入理解完成。当前 JSON 生成时间为2026-12-11T08:06:17Z。自动清点/哈希校验不代表后台自动阅读或 AI 理解。大文件专项不自动改变唯一文件计数。

## 最新专项结论

- CWHQueue 的 PushQ/PopQ 内部通过 CIntLock/CRITICAL_SECTION 保护链表修改；此前“队列本身无锁”的判断已撤回。
- CPlayerObject::Operate() 读取继承自 CList 的 GetCount()，直接读取普通 m_nCount，不获取队列锁。
- 新定位到实际消费者执行循环：ProcessUserHuman 线程持续遍历 g_xUserInfoList，对 USERMODE_PLAYGAME 用户调用 CUserInfo::Operate()，循环末尾 SleepEx(1, TRUE)。CUserInfo::Operate() 再调用 CPlayerObject::Operate()。
- 因此消费者线程路径已明确；但 ProcessUserHuman 的创建点、AddProcess/PushQ 生产者的线程归属、停服后的对象释放顺序仍未闭环，尚不能断言 GetCount 数据竞争在运行时已发生。
- 大文件专项分析持续补充函数级证据，不自动修改逐文件审计计数。
