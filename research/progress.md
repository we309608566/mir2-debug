# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定参考提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T15:52:00Z
- 文件清点：495/495
- 常规完整阅读：253/495（51.11%）
- 源码理解完成：181/495（36.57%）
- 已读但理解未完成：72
- 尚未完整阅读：242
- partial：0
- Android 独立复刻可执行度：0%（本轮无新增Android实现、构建或模拟器/设备验收证据）

## 本轮常规阅读新增9个文件

| 文件 | 完整行数 | SHA |
|---|---:|---|
| `DBSvr/StdAfx.h` | 65 | `3adde74b6e83cb3deb29f3ece96742b994ca02db` |
| `Def/dbmgr.h` | 70 | `06eb16c99939dc16e5d71ea1d43d5c4f1e500a31` |
| `Def/DynamicArray.h` | 158 | `c2979daabecdcedda67a1876cbba3eb572293a12` |
| `Def/DynamicArray.cpp` | 76 | `6d55063fd0d50643f3fe4ba774e62c107657b0e1` |
| `Def/EnDecode.h` | 70 | `4b09d4e1f1cc86c66951e0a393e0e01bfc8e735c` |
| `Def/Misc.h` | 18 | `b49663a77e986defb9c9337f5ba01daae5ffb9e9` |
| `Def/Misc.cpp` | 134 | `5811496c713bbb2843c377ca6804dfedf49a89b0` |
| `Def/Queue.h` | 63 | `bfaeba74c3e6903312b8b3730527319302050da3` |
| `Def/Queue.cpp` | 86 | `f8eaa6ae65c5d701dda3252e34258ece628ccd0e` |

### 关键发现

- `DynamicArray.h`存在索引上界写成`<=5000`、满表路径缺少return、索引参数未统一验证及对象所有权不清晰等问题。
- `DynamicArray.cpp`与当前模板头文件呈现两套不匹配实现，旧版扫描槽位还错误地反复检查nIndex。
- `Queue.h`是基于通用队列的加锁包装；`Queue.cpp`却是旧环形队列实现，与现头文件接口不一致，需核对工程文件是否编译它。
- `EnDecode.h`将原始结构体内存直接交给6-bit编码；结构含平台相关int和隐式对齐，Android协议层应定义明确的字节布局。
- `Misc.cpp`的数值解析、日期输出及字符串转换存在容量、溢出和线程安全问题。
- `dbmgr.h`的SQL构造器使用固定缓冲区，调用方必须严查字段和值长度，并防止拼接注入。

## 本轮大文件专项阅读

- 文件：`LegendOfMir2_Server/Def/ServerSockHandler.cpp`
- 源SHA：`877461768c7f6c2ae1e554f1529f657b9e0152b0`
- 请求1–300实际返回284行；301–600和601–900为空，确认EOF为283行。
- 唯一覆盖1–283，共283行，无重复。
- 分析内容：线程启动、服务端socket创建/绑定/监听、客户端连接、异步事件、错误码解释、IOCP worker创建。
- 风险：监听失败路径缺少socket清理；ConnectToServer的成功/非阻塞返回语义可疑；IP字符串转换未检查结果；固定线程数按CPU数量扩张但缺少上限/失败回滚；IOCP创建判断和worker生命周期不完整；InitThread关闭线程句柄但不管理线程退出；socket关闭及重连状态需核验。
- Android移植方向：以单一连接状态机管理socket，使用有界线程池/协程或Selector，明确连接成功/进行中/失败状态，统一关闭和取消，并把平台网络层与协议解码分离。

## 下一步

- 常规线：继续dbmgr.cpp、List.h/List.cpp、StaticArray.h、TableColumn.h、ServerSockHandler.h等尚未完成文件。
- 大文件线：ServerSockHandler.cpp已到EOF，下一步检查ObjectPlayerAdminSaid.cpp或GameGate/ClientSockMsg.cpp的专项覆盖。
- 交叉核验：查明DynamicArray.cpp与Queue.cpp是否列入项目编译清单，避免把陈旧源码误当运行路径。
