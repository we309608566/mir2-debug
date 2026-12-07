# Android 原版启动 UI 资源接入基线

状态：源码核对完成；Android UI 资源接入尚未完成。此文件只记录已从只读参考客户端源码确认的事实，不把参考版本的索引未经十周年素材核验就当成最终值。

## 约束

- 仅在 `mir2-debug` 开发副本修改。
- `mir2`、`references/mir2-client` 等原始资源/参考目录只读。
- 使用用户设备上的十周年客户端原始 `Data/*.wil + *.wix`；不把 UI 资源转成项目专属格式。
- Android 端只替换平台层：WIL/WIX 解析、异步解码、纹理上传、800x600 逻辑坐标、触摸映射；场景流程、图像索引、锚点、热区和动作语义按客户端源码复现。

## 已确认的原版资源库

参考客户端 `GameOfMir/MirClient/Share.pas`：

- 主界面库：`Data/Prguse.wil`（配套同名 WIX）
- 主界面附加库：`Data/Prguse2.wil`、`Data/Prguse3.wil`
- 选人/石门库：`Data/ChrSel.wil`（配套同名 WIX）
- 小地图：`Data/mmap.wil`
- 其余地图/角色库沿用原版 `Tiles.wil`、`SmTiles.wil`、`Hum.wil` 等，不在此处重新定义格式。

## 已确认的启动场景素材索引（参考源码）

参考客户端 `IntroScn.pas`：

- 选人背景：`g_WMainImages.Images[65]`，即主界面库 `Prguse.wil` 的第 65 号帧。
- 石门静态底图：条件编译分支中使用主界面库第 83 帧，或选人库第 22 帧。
- 石门开启动画：主界面库从第 84 帧起，或选人库从第 23 帧起，按 `m_nCurFrame` 顺序播放。
- 角色选择动画、石化/解石化和光效使用 `ChrSel.wil` 的多个连续帧；具体职业/性别帧偏移由源码中的角色属性计算，不可用自制矩形替代。

以上索引是该参考源码的基线，必须对照十周年客户端的实际 WIL/WIX 帧尺寸、内容和帧数确认后才能启用。

## 官方 UI 控件与热区

参考客户端 `FState.pas` 声明了登录、选人、创建角色等窗口与按钮控件（例如 `DLogin`、`DLoginOk`、`DSelectChr`、`DscStart`、`DscNewChr`、`DCreateChr` 等）。窗口/按钮的具体图像索引、位置、按下/悬停状态和点击矩形来自 `FState.dfm` 的窗体定义及 `DWinCtl.pas` 的控件行为，必须逐项提取；不能用 Android 原生文字按钮的默认布局代替。

## Android 接入顺序

1. 扩展现有 WIL/WIX 解码/纹理缓存为通用 UI 图库加载，不再只加载地图对象库和 Hum。
2. 同时异步加载 `Prguse`、`Prguse2`、`Prguse3`、`ChrSel`，保留帧宽高、锚点、透明索引和原版调色板。
3. 建立 800x600 场景绘制列表：背景层、窗口层、按钮状态层、输入框层、光标/提示层。
4. 从 `FState.dfm` + `DWinCtl.pas` 导入窗口矩形、按钮图像状态和热区；触摸先反向映射到 800x600，再做原版矩形命中测试。
5. 按 `IntroScn.pas` 恢复选区/登录/选人/石门/创建角色场景状态机和声音事件。
6. 用十周年本地资源截图与原版客户端逐场景对照；帧内容、尺寸、坐标未核实前不得标记完成。

## 当前代码现状

`MainActivity.kt` 仍包含本地模拟选区/注册/登录/公告 UI，`GateAnimationView` 仍用 Canvas 矩形模拟石门。这些是临时自制流程，不是原版 UI。当前 NativeEngine 已有 WIL/WIX 解码与纹理缓存基础，但 UI 窗口、按钮状态、热区命中和启动场景状态机尚未接通。此项必须作为未完成事项保留。
