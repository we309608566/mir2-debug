# MIR2 源码研究进度核验（人工源码阅读记录）

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T11:33:00+00:00
- 文件总数：495
- 常规完整阅读：171/495（34.55%）
- 源码理解完成：99/495（20.00%）
- 已完整阅读但理解未完成：72
- 尚未完整阅读：324
- partial：0
- Android独立复刻可执行度：0%（本轮没有Android实现、构建或模拟器/真机验收证据）

**统计口径纠正：** 自动化工作流仅清点文件、校验Blob SHA和生成阅读队列，不会自动阅读源码，也不会自动标记理解。此前自动生成的摘要曾将完整阅读率写成0%，与逐文件审计JSON冲突；该0%不是有效阅读统计。上述数字直接按逐文件审计状态计算。今后不得用自动化清点状态覆盖人工阅读审计。

## 本轮常规线新增（2026-12-10 11:33 UTC）

固定参考提交 `23a64e435468ccbb198eff9c31d6dfcbc0c236ad`，新增完整阅读并理解4个文件，共841行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/WHWilImage.h` | `21f7adcf30a1df09478dd7896f3fb0b50e74bd4a` | 1–118 | 118 |
| `LegendOfMir2_Client/WindHorn/WHWilImage.cpp` | `3046ecefd9a88bfe16c1d796d71161838e0e82b8` | 1–250 | 250 |
| `LegendOfMir2_Client/Common/ImageHandler.h` | `aadeceb048c51cba3173f5b1585a794a237cba92` | 1–114 | 114 |
| `LegendOfMir2_Client/Common/ImageHandler.cpp` | `71239961b0fd58afacdee6306c820eb315986d72` | 1–359 | 359 |

### 本轮资源调用链理解

`CImageHandler::LoadAllImage`按固定清单加载各类WIL/WIX；`CWHWilImageData::NewLoad`读取WIX索引偏移并映射/读取WIL数据；`NewSetIndex`将指定索引定位到新格式图像元数据和像素区；`CImageHandler::AddTextr`把图像宽高和压缩像素指针交给`D3DWILTextr_CreateEmptyTexture`，随后调用`D3DWILTextr_RestoreEx`生成DirectDraw纹理并登记缓存；`GetTextrImg`向绘制层提供surface。至此，数据映射、索引定位、纹理解码/上传、按需登记与绘制的主链路已有源码证据。

### 新核实的风险

- WIX读取未校验短读、索引数和偏移范围；旧格式`SetIndex`无边界检查；新格式`NewSetIndex`先访问数组再检查索引范围。
- `NewLoad`成功路径未关闭WIX句柄；非映射WIL数据用`new[]`分配却在Destroy中标量删除。
- `CImageHandler`的Add/Del/Get只校验文件类别，不校验WIL文件索引；纹理恢复返回空surface未拦截。
- `LoadAllImage`忽略单个WIL加载失败，仍按清单继续；文件清单注释编号疑似错位，需对照资源常量定义。
- `DrawBillBoard`在BeginScene失败后仍调用EndScene，且多项绘制调用未检查HRESULT。
- `D3DWILTextr_SetTexturePath`在本轮代码搜索中仍未找到定义；目前只能记录“未定位”，不能认定符号必然缺失。

## 下一步

常规线继续查资源常量表和图像请求调用点，核实WIL文件索引/纹理文件类别映射；专项线继续复读`ObjectPlayer.cpp`技能、背包同步和属性计算相邻代码，保持与常规线独立统计。
