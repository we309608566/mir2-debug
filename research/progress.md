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

## 本轮常规线更正（2026-12-10 11:33 UTC）

本轮完整阅读并首次登记的文件为2个，共368行；另外重新读取并交叉核对了此前已读的ImageHandler两个文件，不重复计入新增阅读量。

| 文件 | SHA | 覆盖 | 行数 | 本轮统计 |
|---|---|---:|---:|---|
| `LegendOfMir2_Client/WindHorn/WHWilImage.h` | `21f7adcf30a1df09478dd7896f3fb0b50e74bd4a` | 1–118 | 118 | 新增完整阅读、理解 |
| `LegendOfMir2_Client/WindHorn/WHWilImage.cpp` | `3046ecefd9a88bfe16c1d796d71161838e0e82b8` | 1–250 | 250 | 新增完整阅读、理解 |
| `LegendOfMir2_Client/Common/ImageHandler.h` | `aadeceb048c51cba3173f5b1585a794a237cba92` | 原审计1–114 | 114 | 已读文件复核，不新增 |
| `LegendOfMir2_Client/Common/ImageHandler.cpp` | `71239961b0fd58afacdee6306c820eb315986d72` | 原审计1–360 | 360 | 已读文件复核，不新增 |

### 资源链路新增理解

`CImageHandler::LoadAllImage`按固定清单加载WIL/WIX；`CWHWilImageData::NewLoad`读取WIX索引偏移并映射/读取WIL数据；`NewSetIndex`定位新格式图像元数据与像素区；`CImageHandler::AddTextr`将尺寸和压缩像素交给`D3DWILTextr_CreateEmptyTexture`，随后调用`D3DWILTextr_RestoreEx`创建DirectDraw纹理并登记缓存；`GetTextrImg`向绘制层提供surface。由此建立了数据映射、索引定位、纹理创建和绘制的主链路。

### 本轮新核实的风险

- WIX读取未校验短读、索引数和偏移范围；旧格式`SetIndex`无索引边界检查；新格式`NewSetIndex`先访问`pnPosition[dwIndex]`再检查索引范围。
- `NewLoad`成功路径未关闭WIX句柄；非映射WIL数据用`new BYTE[]`分配却在Destroy中标量删除。
- `CImageHandler`纹理增删查路径未验证`wFileIdx`；纹理恢复返回空surface未拦截。
- `LoadAllImage`忽略单个WIL加载失败并使用固定相对路径；文件清单注释编号疑似错位，需对照资源常量表核验。
- `DrawBillBoard`在BeginScene失败后仍调用EndScene，且多项绘制调用未检查HRESULT（此项为已读文件复核确认，不作为新文件阅读成果）。
- `D3DWILTextr_SetTexturePath`在本轮代码搜索中仍未定位定义；目前只能记录“未定位”，不能认定符号必然缺失。

### 累计统计（逐文件审计JSON）

- 常规完整阅读：171/495（34.55%）。
- 理解完成：99/495（20.00%）。
- 已读但理解未完成：72；待完整阅读：324；partial：0。
- 本轮新增常规完整阅读：2个文件、368行。
- Android独立复刻可执行度：0%，本轮无Android实现、构建或模拟器/真机验收证据。

### 统计口径纠正

自动化工作流只负责清点、Blob SHA核验和生成阅读队列，不执行源码阅读或理解分析。此前自动生成摘要把完整阅读率写成0%，与逐文件审计冲突；该0%不是有效阅读统计。后续必须以逐文件审计JSON状态计算阅读率，不能用自动化清点状态覆盖人工审计。
