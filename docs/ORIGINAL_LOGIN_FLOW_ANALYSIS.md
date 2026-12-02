# 经典 MIR2 登录链路与协议核对

> 依据：`lzxsz/MIR2` 的 `GameOfMir/MirClient/IntroScn.pas`、`FState.pas`、`ClMain.pas`、`Grobal2.pas`；与 `jootm2/jootm2` 的前后端当前源码交叉核对。
> 注意：这是指定开源 MIR2 源码的可证实行为，不自动等同于十周年客户端的全部细节；最终需对照用户本地十周年资源与服务端配置。

## 1. Delphi 源码能证实的登录状态

`IntroScn.pas` 定义：
`stIntro → stLogin → stSelectCountry → stSelectChr → stNewChr → stLoading → stLoginNotice → stPlayGame`。

登录子状态 `TLoginState`：
`lsLogin / lsNewid / lsNewidRetry / lsChgpw / lsCloseAll`。

角色场景 `TSelectChrScene` 管理两个角色槽、选择、开始、新建、删除、退出等操作；建角包括职业、性别和发型状态。

## 2. 服务器选择与账号验证不是一个步骤

`FState.pas` 中的服务器选择窗口是独立的 `DSelServerDlg`，按钮使用主界面 WIL 图片索引配置；源码中的示例服务器按钮位置和索引不是十周年资源的保证，不能直接硬编码为最终素材索引。

`ClMain.pas` 里可核对到：
- `SendSelectServer(svname)`：发送 `CM_SELECTSERVER`，正文为编码后的服务器名称。
- `SendLogin(uid, passwd)`：发送 `CM_IDPASSWORD`，正文为编码后的 `uid/passwd`。
- `ClientGetPasswdSuccess`：从登录服务响应解出角色服务器地址、端口和认证值；关闭当前连接后，切换到角色服务器。
- 角色服务器连接成功时（`g_ConnectionStep = cnsSelChr`），调用 `LoginScene.OpenLoginDoor` 并启动角色查询等待。
- `SendQueryChr`：发送 `CM_QUERYCHR`，正文为 `LoginId/Certification`。
- `ClientGetReceiveChrs`：解析两个角色槽的名字、职业、发型、等级、性别和选中标记。
- `SendNewChr`：发送 `CM_NEWCHR`，正文包含 uid/name/hair/job/sex。
- `ClientGetStartPlay`：收到游戏服务器地址和端口后，切换连接到游戏服务器；进入游戏公告阶段。

这意味着真实私服架构可以存在不同职责的登录网关、角色服务器、游戏服务器。Android 内嵌单进程服务器可以在内部模块化模拟这些角色，但必须保留清晰的阶段、会话凭证和地址/服务器选择语义，不能把“本地 SQLite 登录成功”直接等同于进入游戏。

## 3. 石门开启动画有源码依据

`TLoginScene.OpenLoginDoor`：
1. 设置 `m_boNowOpening := TRUE`。
2. 记录开始时间。
3. 隐藏登录输入框（切换登录子状态）。
4. 播放石门开启音效。

`TLoginScene.PlayScene`：
- 以 `GetTickCount - m_dwStartTime > 300` 作为开门帧推进间隔。
- 每次推进 `m_nCurFrame`。
- 画面使用登录背景图像以及 `m_nCurFrame` 对应的门帧。
- 播完进入淡出/淡入，并切换到 `stSelectChr`。

在当前读取的这份源码中，构造函数明确设置 `m_nMaxFrame := 10`；动画从 `m_nCurFrame := 0` 开始，按约 300ms 推进，最后一帧索引为 9。也就是说，指定 Delphi 源码明确是 10 帧门动画，和用户提出的 10 帧验收要求一致。实际十周年资源中的帧内容、图号和画面尺寸仍须通过本地资源本体确认。

## 4. 关键命令编号（Grobal2.pas）

| 命令 | 编号 | 源码注释 |
|---|---:|---|
| CM_QUERYCHR | 100 | 查询人物 |
| CM_NEWCHR | 101 | 新人物 |
| CM_DELCHR | 102 | 删除人物 |
| CM_SELCHR | 103 | 选择人物 |
| CM_SELECTSERVER | 104 | 选择服务器 |
| CM_LOGINNOTICEOK | 1018 | 进入游戏窗口确定按钮 |
| CM_IDPASSWORD | 2001 | 发送用户名/密码 |
| CM_ADDNEWUSER | 2002 | 新账号 |
| CM_CHANGEPASSWORD | 2003 | 更改密码 |
| CM_UPDATEUSER | 2004 | 更新账号资料 |

服务器响应定义还包括：
- `SM_QUERYCHR=520`
- `SM_NEWCHR_SUCCESS=521` / `SM_NEWCHR_FAIL=522`
- `SM_DELCHR_SUCCESS=523` / `SM_DELCHR_FAIL=524`
- `SM_STARTPLAY=525` / `SM_STARTFAIL=526`
- `SM_QUERYCHR_FAIL=527`
- `SM_PASSOK_SELECTSERVER=529`
- `SM_SELECTSERVER_OK=530`
- `SM_SENDNOTICE=658`

`ClMain.pas` 还显示用于服务器切换的控制文本 `$S<addr>/<port>%`（角色服务器）与 `$R<addr>/<port>%`（游戏服务器）。原版 TCP 封包主体通过 `EncodeMessage`、`EncodeString` / `EncodeBuffer` 发送；`TDefaultMessage` 字段为 Recog、Ident、Param、Tag、Series。该协议与 jootm2 WebSocket JSON 协议完全不同。

## 5. 与 jootm2 的准确差异

| 能力 | Delphi 源码 | jootm2 当前源码 |
|---|---|---|
| 服务器选择 | 有独立服务器选择窗口和 CM_SELECTSERVER | 前端未发现独立选区场景 |
| 账号登录 | CM_IDPASSWORD，连接阶段可切换登录/角色服务器 | WebSocket JSON login，直接在当前 session 验证 |
| 登录后开门 | OpenLoginDoor，300ms 帧间隔推进，之后切选角 | 当前 LoginScene 登录成功直接切 SelectCharScene，未发现该开门场景 |
| 角色查询 | CM_QUERYCHR + Certification，两个角色槽 | listCharacters JSON，返回角色数组 |
| 建角 | CM_NEWCHR 编码字符串 | createCharacter JSON |
| 公告 | SM_SENDNOTICE / CM_LOGINNOTICEOK | notice / noticeOk JSON |
| 游戏服务器 | SM_STARTPLAY 返回地址/端口，客户端重连 | 同一个 WebSocket/GameService session 进入世界 |

结论：jootm2 的强项是已移植的世界业务和一体化运行结构；Delphi 源码才是经典登录/选区/切换服务器/开门流程的主要行为依据。Android 要做的是明确的协议适配层和场景状态机，而不是将两套协议字段混用。

## 6. Android 目标阶段映射

1. 启动权限门禁 → 扫描 `/storage/emulated/0/mir2` → 资源目录与索引检查。
2. ServerSelectScene：服务器条目来自本地私服配置，点击后连接登录网关。
3. LoginScene：账号密码；RegisterScene：按原版字段验证与提交。
4. LoginGateway：验证账号并返回角色服务器地址/端口/短期认证凭证。
5. CharacterServer：连接成功后触发 GateOpeningScene；石门帧从十周年资源中确认并按原版节拍播放。
6. QueryCharacters：读取角色槽；创建/删除/选择操作由角色服务处理。
7. GameServer：选择角色后返回游戏服务器连接信息；模拟器内嵌部署可用内部端点代替物理重连，但状态边界保持一致。
8. NoticeScene：公告文本与确认；确认后进入 LoadingScene。
9. MainCityScene：加载比奇地图和对象/角色资源，完成主城移动验收。

第一阶段可以在同一个 Android 进程内运行 LoginGateway / CharacterService / GameWorld，但要通过独立接口和状态管理模拟角色服务器与游戏服务器边界；后续 LAN 模式再把这些服务拆成可远程部署的端点。
