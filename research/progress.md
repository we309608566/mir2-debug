# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T16:08:00Z
- 文件清点：495/495
- 常规完整阅读：259/495（52.32%）
- 源码理解完成：187/495（37.78%）
- 已读但理解未完成：72
- 尚未完整阅读：236
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规完整阅读新增6个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `Def/dbmgr.cpp` | 272 | `63c93809594f783f9ad5e56598d6d793360bb3c9` |
| `Def/List.h` | 256 | `5612e85c2e3af8b58cd9383a1c4271e7337b2f1c` |
| `Def/List.cpp` | 236 | `3ae90eeaa8a4ae6ad391fd27cf59ed152ae236ef` |
| `Def/StaticArray.h` | 80 | `0f6a9f65aae58a7ba95e9c9edeee1a268e72cfd4` |
| `Def/TableColumn.h` | 14 | `32d652367dd4030d4dda1790c15699193867d1b0` |
| `Def/ServerSockHandler.h` | 42 | `859ef3f2702f1ac83ffa283b46fa368f0057d529` |

### 关键发现

- `dbmgr.cpp`的数据库管理器连接指针初始化/空值处理不足，记录集锁存在失败路径无法释放风险；SQL构造存在缓冲区溢出和注入风险。
- `List.h`与`List.cpp`是接口不匹配的两套实现，且模板实现放在cpp；链表并发保护在头文件版中被注释。
- `StaticArray.h`游标没有模数组长度回绕，且下标访问无边界检查、默认浅拷贝会造成重复释放风险。
- `ServerSockHandler.h`的IOCP异步结构与平台绑定，且头文件线程创建函数签名和cpp内部实现不一致。
- `TableColumn.h`是数据库字段名宏集合，不是独立业务逻辑。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/GameSvr/ObjectPlayerAdminSaid.cpp`
- 源SHA：`7e587812410bbe1dc108c5742bf4bcd084ddbc4f`
- 请求1–500，实际返回347行；确认EOF为346行。
- 唯一覆盖：1–346，共346行，无重复。
- 内容：加载AdminCmd.DLL资源命令表、解析以@开头的管理员聊天指令，按资源ID分派到怪物生成、移动、等级、地图、物品、技能、职业、性别、染色、发型、录制和脚本对象等处理。
- 风险：命令表字符串分配长度按TCHAR字节数计算后又作为char缓冲区，UNICODE场景容量偏大但计算模型混乱；LoadString失败未处理；命令匹配memcmp使用命令长度，缺少输入剩余长度/终止边界；参数分割原地改写消息且最多四段，无引号/空格转义；m_pUserInfo/m_pMap等依赖对象未统一判空；等级仅限制上界40，负数未处理；地图消息memcpy缺少目标缓冲区容量和终止符；录制文件fopen失败仍可进入关闭路径，fclose空句柄风险；布尔状态用按位取反而非规范bool赋值。
- Android移植意义：管理员聊天命令应从普通聊天解析器中隔离，使用明确权限、命令白名单、类型化参数和范围验证；资源字符串应由本地化层提供，不依赖DLL资源模块；脚本/召唤等操作应统一走服务端授权接口。

## 下一步

- 常规线：继续阅读GameGate的ClientSockMsg.cpp、ServerSockMsg.cpp及线程处理文件，梳理Gate网络收发链。
- 大文件线：下一候选转向GameGate/ClientSockMsg.cpp或GameSvr中尚未专项覆盖的大文件，先核对路径、源SHA和已有覆盖。
- 交叉核验：追踪List.cpp、DynamicArray.cpp、Queue.cpp是否在项目文件中实际编译，确认头文件版与cpp旧版的有效性。
