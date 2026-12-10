# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T15:33:00Z
- 文件清点：495/495
- 常规完整阅读：244/495（49.29%）
- 源码理解完成：172/495（34.75%）
- 已读但理解未完成：72
- 尚未完整阅读：251
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮更新

### 常规完整阅读（新增4个）
- `LegendOfMir2_Server/Def/_OrzEx/stringex.h`：71行，SHA `eb055c4501fdf442bea77116cca72a2d7effe5e8`。梳理bstr和字符串工具接口契约。
- `LegendOfMir2_Server/Def/_OrzEx/util.cpp`：65行，SHA `d7de6f762ebd330d9dddade89bc56a2e43a6d568`。分析hex转换边界与溢出。
- `LegendOfMir2_Server/Def/_OrzEx/util.h`：44行，SHA `462b33c3ad95ce5af8524f0848689103af79e9b3`。发现_abs宏错误、_swap副作用及round模板除零风险。
- `LegendOfMir2_Server/Def/_OrzEx/stringex.cpp`：375行，SHA `c6881c9179e60a6dc9f811126ff2a674802c3c76`。发现new[]/realloc/delete[]混用、扩容失败丢指针、行复制无容量参数、子串搜索边界与重叠匹配问题。

### 大文件专项阅读
- `LegendOfMir2_Server/GameSvr/ObjectPlayerAdmin.cpp`：请求1–300（300行）、301–600（实际3行）；601–900为空，确认EOF为303行。SHA `a0672969cdc802d5e29310ea6bb66f0180575e84`。
- 唯一覆盖1–303，共303行，0重复，已到EOF。
- 主要内容：GM/管理员指令处理，包括改装备前缀、地图随机/指定坐标移动、召唤怪物/奴仆、生成物品、切换职业、技能等级调整、查看附近怪物属性、染发/染装/发型修改。
- 主要风险：地图尺寸小于随机边界时rand模数可能为0或负；GM命令数值缺少统一上下界；装备/怪物/地图索引与对象指针依赖上游校验；字符串复制和本地化转换存在容量/长度单位风险；批量召唤缺少统一数量上限（仅坐标版限制500）；技能/属性命令修改后持久化与客户端同步依赖AddProcess/UpdateItemToDB链路。

## 下一步

- 常规线：继续DBSvr预编译头、字符串工具调用方和动态数组/列表基础设施。
- 大文件线：ObjectPlayerAdmin.cpp已到EOF，下一步优先ObjectPlayerAdminSaid.cpp或ServerSockHandler.cpp，先确认覆盖缺口。
- 交叉核验：跟踪GM命令入口、权限检查、参数切分和UpdateItemToDB/SpaceMove/AddCreatureSysop的后续状态变更。
