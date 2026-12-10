# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T15:02:00Z
- 文件清点率：100%（495/495）
- 常规完整阅读：239/495（48.28%）
- 源码理解完成：167/495（33.74%）
- 已完整阅读但理解未完成：72
- 尚未完整阅读：256
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮更新

1. 常规完整阅读：`LegendOfMir2_Server/Def/_OrzEx/streambf.h`，1–114行，源 SHA `1400a746d7693bb89d36daee150686cac4e3fdb6`。理解CStreamBuffer容量/使用长度、realloc扩容、尾部追加和前移删除语义，记录realloc覆盖旧指针、负长度、溢出、Remove越界及自引用Append等风险。
2. 大文件专项：`LegendOfMir2_Server/GameSvr/Handler_Item.cpp`，读取1–300（300行）、301–600（实际46行）；本轮请求601–900返回空，确认文件末行346。源 SHA `535128404c6e7c95ab5963425b03ad5d3feedfb1`，唯一覆盖1–346，已到EOF。
3. 专项分析：本文件处理装备标准属性转换、武器/防具/首饰随机强化，以及装备附加能力映射。发现随机函数模数为零风险、随机数组字段约束依赖外部结构、客户端属性记录复制边界、属性累加窄整数溢出风险。
4. 两条研究线分别计数；Android执行度保持0%。

## 下一步

- 常规线：继续pending源码文件，优先读字符串工具、动态数组、网络/协议缓冲基础组件。
- 大文件线：Handler_Item.cpp已到EOF，下一步选择SockMsg_DBSrv.cpp或ObjectPlayerAdmin.cpp，先核对专项覆盖避免重复。
- 交叉核验：对照用户物品结构、客户端物品记录和装备槽位协议，核实btValue各索引含义、数组长度及属性打包规则。
