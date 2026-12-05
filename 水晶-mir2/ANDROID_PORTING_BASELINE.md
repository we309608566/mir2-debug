# Android 移植基线核查（2026-12-06）

## 结论

当前 `水晶-mir2/` 是 Crystal 的 Windows 桌面客户端/服务端源码副本，不是 Android / MonoGame 工程。它可作为游戏业务、场景流程和资源目录的参考实现，但不能直接作为 Android APK 的构建输入。

本文件记录已核查的事实，避免后续把不同资源格式和不同渲染后端混为一谈。

## 已核实的工程边界

- `Client/Client.csproj`：`net8.0-windows7.0`、`UseWindowsForms=true`、`PlatformTarget=x64`。
- 客户端图形层 `Client/MirGraphics/DXManager.cs`：直接依赖 SlimDX / Direct3D9。
- 客户端场景控件依赖 WinForms、GDI/System.Drawing 和 Direct3D 纹理对象。
- 当前 `水晶-mir2/` 下没有 Android、MonoGame 或 MAUI Android 项目；仓库现存 Android 构建分支使用的是另一份固定提交的 LyoCrystal MonoGame Android 源码与补丁叠加，不能误认为它已集成到本工作副本。
- `Shared/Shared.csproj` 目标为 `net8.0`，可供跨平台逻辑参考，但并不意味着 Windows Client 本身跨平台。

## 两套资源格式不可直接互换

### Crystal 工作副本

`Client/MirGraphics/MLibrary.cs` 中的 `MLibrary`：

- 扩展名为 `.Lib`，`LibVersion = 3`。
- 文件头按版本、图片数量、帧数据偏移、索引偏移表读取。
- 图片记录含尺寸、偏移、阴影/遮罩标记和压缩长度。
- 像素载荷通过 GZip 解压后上传到 Direct3D 纹理。
- `Libraries` 预先建立 ChrSel、Prguse、Title、地图和角色等库对象，并分批初始化。

因此它不是官方旧客户端的 WIL/WIX 文件读取器，不能把十周年客户端的 WIL/WIX 文件简单改名为 .Lib，也不能直接调用该 MLibrary 来读取它们。

### 官方 Mir2 参考

`references/mir2-client/GameOfMir/MirClient/WIL.pas`：

- `TWMImages.Initialize` 打开 WIL，读取图像头、调色板，并加载配套 WIX 索引。
- WIX 的索引表用于按需定位 WIL 内的图像记录。
- 官方路径区分初始化图像库与 DirectDraw 设备绑定：`ClMain.pas` 的 `FormCreate` 调用 `LoadWMImagesLib(nil)`，`DXDrawInitialize` 再调用 `InitWMImagesLib(DxDraw)`。
- 图像记录读取包含宽高、偏移和索引像素数据；DirectDraw 分支还处理行跨度、倒序行复制与透明色。不能把 Crystal 的 GZip 像素解码直接套到 WIL 数据上。
- 旧/新头部版本兼容由官方读取逻辑控制。新实现应先校验头部候选、索引数量、文件边界和图像记录边界；遇到无法唯一判定的头部必须报格式歧义，不得静默猜测。

## 官方选区流程（当前已核实的调用链）

1. `ClientGetPasswordOK` 对服务器列表响应体解码，按消息中的数量字段限制最多 6 个条目，并逐项解析服务器名与状态。
2. `ClientGetSelectServer` 隐藏登录框，调用 `FrmDlg.ShowSelectServerDlg`。
3. 用户点击服务器按钮后，客户端调用 `SendSelectServer(svname)`。
4. `SendSelectServer` 发送 `CM_SELECTSERVER`，服务器后续响应再进入角色列表阶段。

注意：官方源码中的“选区”与“选角”是两个不同阶段。Crystal 的 `SelectScene` 是角色选择场景，不能拿它直接冒充服务器选区界面。

## 实施顺序

### 阶段 A：平台无关的资源读取核心

- 在 Android/MonoGame 工程中建立独立资源层，不依赖 WinForms、SlimDX、DirectDraw 或 System.Drawing。
- 以官方 WIL/WIX 结构为目标实现只读解析：头部识别、调色板、索引表、图像元数据、原始像素读取。
- 先提供结构化诊断（文件名、识别到的版本、索引数、越界位置、失败原因），再连接 GPU 纹理上传。
- 为旧头/新头、有效索引、无效索引、空图像和截断文件建立自动化测试。
- 用十周年客户端的真实素材验证；不得用 Crystal .Lib 测试通过替代 WIL/WIX 兼容验收。

### 阶段 B：官方选区状态机

- 独立实现服务器列表模型（名称、状态、原始顺序）。
- 按官方响应数量与字段语义解析列表，最多显示协议实际提供的服务器数，不硬编码成 Crystal 的角色槽位。
- 复刻石质选区面板、按钮状态和点击反馈；点击后发送与官方语义一致的选区请求。
- 服务器选区成功后再进入角色列表，不把两个页面合并。

### 阶段 C：选角与进图

- 复用 Crystal/官方源码可验证的角色数据语义。
- 角色展示动画与石门开启动画单独核对素材索引、帧数、帧间隔和坐标。
- 地图解析、地图分层渲染和移动控制在选区/选角流程通过后接入。

## 当前不做的事情

- 不修改 `references/` 中任何源代码。
- 不向 `sjmir2`、`Suprcode/Crystal`、`lzxsz/MIR2` 或 `tensafe/LegendOfMir3_Src` 推送。
- 不将 WinForms/SlimDX 客户端伪装成 Android 工程。
- 不以 APK 构建成功、占位背景或单张静态图宣称选区/资源验收通过。

## 下一项代码工作

先在真正的 Android/MonoGame 客户端工程中确定资源层接入点，再实现 WIL/WIX 只读解析核心与单元测试。Android 工程当前仍位于既有 LyoCrystal 构建分支所检出的独立源码中；需将该工程以受控方式纳入本仓库的 `水晶-mir2/` 开发工作区，或明确建立 Android 子工程后，才进行客户端场景代码改动。
