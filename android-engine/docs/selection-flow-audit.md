# 选区与登录流程接入审计（十周年客户端）

基准分支：`fix/wil-gallery-batch-loader`  
审计基准提交：`179921481e2328083edd3b599a055e1e436b6342`

## 本轮确认的原版依据

参考文件（只读）：
- `references/mir2-client/GameOfMir/MirClient/FState.pas`
- `references/mir2-client/GameOfMir/MirClient/IntroScn.pas`
- `references/mir2-client/GameOfMir/MirClient/SoundUtil.pas`

### 选区窗口（服务器选择）

Delphi `FState.pas` 的 `FormCreate` 初始化逻辑明确给出：

| 元素 | WIL 图号 | 原始坐标/布局 |
|---|---:|---|
| 登录/选区场景底图 | 83 | 全屏背景，当前 Android 代码按 FIT_CENTER 显示 |
| 选区石质面板 | 160 | 面板按素材宽高居中 |
| 关闭按钮 | 64 | x=448, y=33 |
| 服务器按钮1 | 161 | x=134, y=102 |
| 服务器按钮2 | 162 | x=236, y=101 |
| 服务器按钮3 | 163 | x=87, y=190 |
| 服务器按钮4 | 164 | x=280, y=190 |
| 服务器按钮5 | 165 | x=134, y=280 |
| 服务器按钮6 | 166 | x=236, y=280 |

以上是原版中文服务器选择布局。坐标来自原版 800×600 设计坐标系；Android 必须对背景、面板、按钮和触控区域使用同一套等比缩放及居中偏移，不能只缩放图片、不缩放触控矩形。

原版在服务器数量为 1 或 2 时会动态调整可见按钮数量和纵向位置；服务器名称来自服务器列表，不应写死为假数据。点击服务器按钮会调用 `SendSelectServer(serverName)`，随后保存当前服务器名。Android 端尚未实现这段网络协议，故 UI 接入与真实服务器通信必须分开验收。

### 角色选择窗口

| 元素 | WIL 图号 | 原始坐标 |
|---|---:|---|
| 左侧选择 | 66 | x=(SCREENWIDTH-800)/2+133, y=(SCREENHEIGHT-600)/2+453 |
| 右侧选择 | 67 | x=(SCREENWIDTH-800)/2+685, y=(SCREENHEIGHT-600)/2+454 |
| 开始 | 68 | x=(SCREENWIDTH-800)/2+385, y=(SCREENHEIGHT-600)/2+456 |
| 创建人物 | 69 | x=(SCREENWIDTH-800)/2+348, y=(SCREENHEIGHT-600)/2+486 |
| 删除人物 | 70 | x=(SCREENWIDTH-800)/2+347, y=(SCREENHEIGHT-600)/2+506 |
| 退出 | 72 | x=(SCREENWIDTH-800)/2+379, y=(SCREENHEIGHT-600)/2+547 |

### 音乐与音效

`SoundUtil.pas` 确认：
- 选区背景音乐：`wav/sellect-loop2.wav`（`bmg_select`）
- 登录背景音乐：`wav/log-in-long2.wav`（`bmg_intro`）
- 石门开启：音效编号 100
- 石质按钮：音效编号 104
- 普通按钮：音效编号 103
- 玻璃按钮：音效编号 105
- 选角时石化/融石效果：音效编号 101

音效编号只是原版逻辑映射；必须扫描手机 `/storage/emulated/0/mir2` 中的真实 wav/mp3 及声音列表配置，不能用 Delphi 示例音频或随意音频代替。

## 当前 Android 代码缺口

- `showFlowScene("region")` 目前只绘制背景和面板，没有 6 个服务器按钮、关闭按钮、触控命中区及服务器列表数据。
- `showFlowScene("login")`、`showFlowScene("character")` 等仍主要是背景/面板展示，尚未形成完整可操作流程。
- 现有 `showGateAnimation` 已按 Prguse[84..93] 播放 10 帧，但尚未接入原版石门音效。
- 现有素材浏览器应继续保持独立入口，不应混入正式登录流程。

## 实施顺序与验收

1. 实现统一的 800×600 逻辑坐标到横屏视口映射（等比缩放、居中偏移、触控反算）。
2. 接入选区面板、6 个原版按钮和关闭按钮；按钮绘制矩形与触控矩形分开记录，尺寸以解码出的真实素材宽高为准。
3. 从本地服务器配置读取服务器名称和数量；没有配置时明确显示空列表/配置缺失，不伪造服务器。
4. 接入按钮按下/点击状态与原版音效；在确认本地声音资源映射后接入选区循环音乐。
5. 接入选区后的登录/角色选择状态；网络请求仍以真实服务端协议为准。
6. 用真机横屏截图、按钮点击命中测试和音频播放测试验收。仅 Actions 构建成功不代表通过。

不得修改 `references/` 下的参考源码；所有实现仅落在本仓库 Android 工程。


## 2026-12-07 Android loader repair notes

- The Delphi reference `wmUtil.pas` places `VerFlag` after `ImageCount`, `ColorCount`, and `PaletteSize`; with the 40-character Pascal string field this is byte offset 56, not byte offset 40.
- `WIL.pas` couples WIL palette offset, WIX header size, and frame record size: `VerFlag == 0` selects compact 56/48/8-byte structures; nonzero selects full 60/52/12-byte structures.
- The Android anniversary parser now follows that coupled decision and validates offsets against the selected header size. Frame payload bounds use the nearest greater WIX offset across the entire index table, not only later frame numbers.
- The four-entry Android launcher now uses the same 800x600 logical viewport for artwork and touch hitboxes. Button rectangles are sized from decoded WIL frame dimensions instead of a guessed fixed rectangle. A missing image does not remove its clickable parent.
- Remaining acceptance is device-dependent: scan the actual phone resource directory, verify exact frame identity and anchor behavior against the local 10th-anniversary files, then capture real screenshots and tap each hitbox. A successful APK build is not visual acceptance.


## Official button hit-testing and character scene

- `DWinCtl.pas:TDControl.InRange` confirms that the default official hit test is not a plain rectangle: it checks the WIL surface pixel at the pointer and rejects palette index 0 (transparent pixels).
- Android launcher and character-selection controls now use the decoded bitmap alpha mask for hit testing, while retaining a rectangular fallback only when the image itself cannot be decoded.
- Character-selection button frame IDs and top-left coordinates are wired from `FState.pas`: 66/67/68/69/70/72 at the official 800x600 logical positions.
- The permission-return scene is restored to `mainMenu`, matching the actual startup scene instead of switching to an unfinished generic `region` scene.
- Character-selection actions that require server-provided character data remain placeholders; visual frame loading and hit testing are separate from server protocol completion.
