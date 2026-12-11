# MIR2 源码研究状态（2026-12-11）

- 来源仓库：legend176/LegendOfMir2_VC
- 固定源码提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 审计记录：research/MIR2-reading-audit.json
- 审计记录时间：2026-12-11T07:45:23.621Z
- 文件清点率：100%（495/495）
- 已完整阅读文件：85.86%（425/495）
- 已标记理解文件：85.25%（422/495）
- 已阅读但尚未标记理解：3 个（WHDXGraphic.cpp、ObjectEngine.cpp、ObjectPlayer.cpp）
- 尚未完整阅读：70 个
- 独立复刻可执行度：0%（当前没有新增 Android APK 实机截图、安装运行或移动测试证据）

## 统计口径说明

- 阅读率只按审计 JSON 中 status=read 统计；理解率只按 understood=true 统计。
- 大文件专项分段分析单独记在 research/large-file-analysis.md，不增加唯一文件覆盖数，也不自动修改常规阅读/理解状态。
- 审计 JSON 当前统计字段更新于 2026-12-11 07:44 UTC；本次补充仅更新 Actor.cpp 专项理解备注，唯一文件阅读/理解计数保持不变。
- 495 个文件的扩展名统计：.cpp 187、.h 160、.sql 25；其余为工程配置、资源和辅助文件。
- 旧版 progress.md 中“完整阅读率 0.00%”与审计 JSON 冲突，已更正。自动化清点工作流不代表后台持续阅读或自动理解源码。

## 2026-12-11 本轮补充

- 新增移动 GOOD/FAIL 控制响应链路：OnMessageReceive -> OnSocketMessageRecieve -> OnProcPacketNotEncode；GOOD 清除 motion lock，FAIL 调用 SetOldPosition() 回滚旧格坐标/方向并释放 motion/input lock。
- 更正 CheckMyPostion/AdjustMyPostion 的含义：它们同步角色与地图视口锚点，不是服务端移动确认或碰撞校验。
- 新增接收链路分析：FD_READ -> PacketQ -> OnMessageReceive；普通实体消息进入等待队列并分发 Actor mailbox。
- 大文件专项最新提交：b50391a6eb21d6d0d8a754e61f21dcaff7793cfa；分析文件约 497,934 字符。
- 常规阅读/理解审计 JSON 未更新，本轮未增加唯一文件阅读或理解计数；当前 425/495 阅读、422/495 理解。

## 2026-12-11 新增专项核验

- 复核 Actor.cpp 4855–4953、5097–5285：主角 WALK/RUN 的 motion lock 与 input lock 是两阶段释放；GOOD/动作锁超时解除 motion lock，动作到末帧后且 motion lock 已解除才清 input lock；FAIL 的 SetOldPosition 直接回滚并清两锁。
- 确认动作锁超时只清 motion lock，SetOldPosition 调用仍为注释；不能把超时误解为自动回滚。
- 确认 RUN/HORSERUN 的 SetMovedTileBuffer 第二参数误传 X：对照 MapHandler.h/.cpp 签名与实现，第二参数明确用于 Y 方向起点偏移；这是已确认的参数传递错误，实际画面影响仍需八方向跑步实测。
- 本次更新大文件专项记录与审计 JSON；常规阅读仍425/495、理解仍422/495；Actor.cpp 已在此前常规审计中标记完整阅读和理解，本次二次核验不重复计数。

## 下一批研究重点

1. 追踪客户端 _MSG_GOOD/_MSG_FAIL 的协议解析、确认和拒绝恢复路径。
2. 继续核验客户端相机滚动、移动偏移与地图渲染合成。
3. 持续推进常规未读文件和三个未标记理解的大文件，保持两条研究线独立统计。


## 2026-12-11 继续核验补充

- 本轮实际定点重读 `WHDXGraphic.cpp`（Create/CreateDXG/CreatePrimarySurface）、`ObjectEngine.cpp`（GetNextPosition/WalkTo/RunTo/WalkXY/RunXY/AddRefMsg/SpaceMove）及 `ObjectPlayer.cpp`（Operate 的延迟/即时命令队列）。
- 新增确认：CreateDXG 的 `FAILED(hr == CreatePrimarySurface())` 先比较再检查，可能漏检主表面创建失败。
- 新增静态缺陷候选：GetNextPosition 的 DR_UPRIGHT、DR_DOWNLEFT 边界判断与坐标增量方向不匹配；调用点和运行时影响待验证。
- 补全服务端 Walk/Run 差异：WalkXY 检查门事件；RunTo 普通2格/骑马3格逐格 CanMove；Operate 在移动处理后发送 GOOD/FAIL。
- 常规阅读/理解计数不变：C/C++源码 347/347 已读、344/347 已标记理解；3个大文件仍未完成整文件级理解。专项分析新增本轮定点结果，不能据此宣称整文件完成。
- Android 实机验收仍无新增证据。


## 2026-12-11 复核补充

- 重新读取固定基线下 `ObjectEngine.cpp` 的 `GetNextPosition(nSX,nSY,nDir,nDistance,...)` 完整方向分支，并定位到文件内四参数重载的调用点 `MagPassThroughMagic()`。
- 确认 DR_UPRIGHT / DR_DOWNLEFT 的边界条件与 X/Y 增量方向不一致；影响范围目前只可指向魔法穿透逐格追踪，不能扩大为普通 WALK/RUN 或通用寻路故障。运行时影响待边界地图测试。
- 本次修正了上一轮对调用场景的宽泛描述；常规源码阅读/理解计数仍为 347/347、344/347，不增加文件完成数。Android 实机验收仍无新增证据。


## 2026-12-11 最新专项进展

- 深入读取 WHDXGraphic.cpp 的 Alt+Enter、ResetDXG、DestroyDXGObjects、CreateDXG、CreatePrimarySurface、Present、RestoreSurfaces。
- 还原窗口/全屏切换生命周期：纹理失效/销毁 -> DestroyDXGObjects -> 按模式重建 surface/device/Z-buffer -> 恢复纹理 -> ready。
- 确认 Present 对 DDERR_SURFACELOST 调用 front/back Restore 但不检查恢复 HRESULT，仍返回原始 Blt 结果；上层必须负责重绘/错误处理。
- 发现 DestroyDXGObjects 在判空 m_pDD 之前，fullscreen 分支先调用 RestoreDisplayMode，存在部分初始化/重复清理时的空指针风险；CreateDXG/CreatePrimarySurface 多个中途失败分支也需要核验部分 COM 资源回收。
- 以上是大文件专项分段分析，不代表 WHDXGraphic.cpp 整文件已理解，不增加常规文件阅读/理解计数。常规源码统计仍 347/347 已读、344/347 已理解；Android 实机验收无新增证据。
