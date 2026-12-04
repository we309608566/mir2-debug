# 十周年客户端登录资源目录实测记录

> 检查对象：只读访问 `we309608566/mir2` 的当前 `main` 资源目录。此处 Git 仓库中的 `.wil` 文件受 Git LFS 管理；GitHub 展示的 131/133 字节内容是 LFS pointer，不是可解码的图片库本体。手机 `/storage/emulated/0/mir2` 中的文件仍需在真实设备启动时重新检查。

## 1. ChrSel.WIX 实测

- `Data/ChrSel.WIX` 实际大小：1,168 bytes。
- 文件标识：`#INDX v1.0-WEMADE Entertainment inc.`。
- 头部索引数量：280。
- 索引表长度关系：48 + 280 × 4 = 1,168，完全匹配。
- 第一张图偏移：1,080。
- 最后一张图偏移：18,830,136。
- `Data/ChrSel.wil` 在 Git 中是 LFS pointer，声明真实对象大小 18,830,145 bytes，OID SHA-256 为 `4bac812aae60e0638b9ff38518f3fcdb6c284efbe55430f5aef737cf2c8e6b4d`。
- WIX 索引 22..32 均有非零偏移，分别为：
  - 22: 1,432,064
  - 23: 1,912,072
  - 24: 2,091,136
  - 25: 2,270,200
  - 26: 2,449,264
  - 27: 2,628,328
  - 28: 2,807,392
  - 29: 2,986,456
  - 30: 3,165,520
  - 31: 3,344,584
  - 32: 3,523,648

## 2. 与 Delphi 登录场景映射

`GameOfMir/MirClient/IntroScn.pas`：
- 登录背景：在非 CUSTOMLIBFILE 分支使用 `g_WChrSelImages.Images[102-80]`，即 ChrSel 图像索引 22。
- 开门帧：非 CUSTOMLIBFILE 分支使用 `g_WChrSelImages.Images[103 + m_nCurFrame - 80]`，对应索引 23..32。
- 构造函数将 `m_nMaxFrame := 10`，动画从 `m_nCurFrame := 0` 开始。
- `OpenLoginDoor` 记录起始 tick、隐藏登录输入框并播放石门音效；`PlayScene` 每超过 300ms 推进一帧，播放至索引 32 后执行淡出并切换选角场景。

因此：这份 MIR2 源码的登录背景/石门图号与当前仓库可见 ChrSel.WIX 索引表相互吻合，且索引 22..32 全部存在。**但这仍不等于已经看到图片**：WIL 本体在 GitHub 中只有 LFS pointer；必须读取手机真实 `ChrSel.wil` 本体，解码图 22..32 并核对尺寸、内容、偏移和帧视觉顺序后，才能做画面验收。

## 3. 对 Android 解码器的实际影响

- 启动扫描必须识别 LFS pointer 特征文本（`version https://git-lfs.github.com/spec/v1`），将其报告为“非图片库本体”，不能按普通 WIL 打开。
- 对手机真实文件，校验文件长度与索引表末偏移；ChrSel 目标对象长度预期为 18,830,145 bytes，但设备本地校验仍以实际文件与 WIX 索引为准。
- 资源加载器必须支持按索引随机读取 22..32，不必预先解码 280 张图。
- 在完成本体解码验证前，不允许用纯色面板、临时门图或手绘动画替代。
