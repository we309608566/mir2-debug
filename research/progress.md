# MIR2 源码研究进度

- 来源仓库：legend176/LegendOfMir2_VC
- 固定提交：23a64e435468ccbb198eff9c31d6dfcbc0c236ad
- 审计时间（UTC）：2026-12-10T17:53:33.369640+00:00
- 文件清点：495 / 495（100%）
- 常规线完整阅读：425 / 495（85.86%）
- 常规线理解完成：358 / 495（72.32%）
- 已完整阅读但理解未完成：67
- 尚未完整阅读：70
- 大文件专项：WHDXGraphic.cpp（6,295行）全行覆盖；Actor.cpp（6,163行）全行覆盖、理解待交叉验证；D3DTextr.cpp（1,031行）本轮完成分段全行阅读并形成设备重置/恢复结论。
- Android 独立复刻可执行度：0%（本轮没有Android实现、APK运行截图或移动验收证据）。

## 统计口径与校验

统计以 research/MIR2-reading-audit.json 的逐文件记录为准：status=read 计入常规线完整阅读，understood=true 计入理解完成。当前495条记录路径唯一。旧版进度文件中的“完整阅读率0.00%”与审计记录冲突，已在本文件更正；不得将工作流清点/哈希核验误算为阅读或理解。

## 本轮新增研究（2026-12-10）

- 完整分段阅读 LegendOfMir2_Client/WindHorn/D3DCommon/d3dtextr.cpp，1–1,031行，Blob SHA：cbbc634cbe55f6482e8b89a308a0589c7956bb08；同时核对 d3dtextr.h，SHA：a52dc2007dbf40c6e8d2aae071ad199be16da5cb。
- 发现普通纹理恢复接口 D3DTextr_RestoreAllTextures 遍历全部容器，但忽略每个 D3DTextr_Restore 的HRESULT，函数最终无条件返回 S_OK。单个纹理恢复失败会留下空Surface，却被整体成功码掩盖。
- TextureContainer::Restore 先释放旧Surface；设备GetCaps失败、纹理格式枚举失败或CreateSurface失败都会提前返回。获取RenderTarget和DirectDraw接口的HRESULT/指针未检查，存在失败后解引用风险。
- TGA CPU像素数据保存在 m_pRGBAData，理论上可在设备重建时重传；但 CopyRGBADataToSurface 用目标Surface的 ddsd.dwWidth 作为源数据行跨度，而源缓冲按原始 m_dwWidth*m_dwHeight 紧密排列。设备要求纹理宽度补齐为2的幂、或最大纹理尺寸截断时，源行寻址可能错位或越界。此结论来自代码静态路径，尚未在旧DirectX运行环境复现。
- LoadTargaFile 未检查TGA头读取长度、像素读取EOF、RLE包像素数是否越过当前行/图像边界；宽高乘积分配也未做溢出/上限校验。
- D3DTextr_RestoreAllTextures 与WIL专用纹理链路不同：普通纹理容器保留在全局链表中，Invalidate只释放Surface，Restore遍历容器重建；因此不能把WIL二级缓存的旧指针问题直接套用到普通纹理链表。仍需继续核验ResetDXG调用顺序和普通纹理消费者是否缓存Surface裸指针。

## 下一步

1. 继续交叉核验ResetDXG前后普通D3DTextr资源的创建、失效、恢复及Surface消费者；重点追查调用者是否保存裸Surface指针。
2. 继续检查未完整阅读的70条记录，只把真正可读的源码/配置列入阅读，不将二进制、缓存、日志计为源码阅读。
3. 角色移动、地图遮挡、WIL/WIX、UI输入分发继续按模块建立跨文件证据链。
