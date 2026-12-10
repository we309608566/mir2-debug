# MIR2 源码研究进度核验（人工源码阅读记录）

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 统计时间（UTC）：2026-12-10T12:08:00+00:00
- 文件总数：495
- 常规完整阅读：175/495（35.35%）
- 源码理解完成：103/495（20.81%）
- 已完整阅读但理解未完成：72
- 尚未完整阅读：320
- partial：0
- Android独立复刻可执行度：0%（本轮没有Android实现、构建或模拟器/真机验收证据）

**统计口径：** 只按逐文件人工审计的`status=read`与`understood=true`计数；自动化文件清点和哈希校验不计入阅读/理解成果。

## 本轮常规线新增（2026-12-10 12:08 UTC）

本轮完整阅读并理解4个文件，共605行：

| 文件 | SHA | 覆盖 | 行数 |
|---|---|---:|---:|
| `LegendOfMir2_Client/WindHorn/WHImage.h` | `61688aecd162cbc8acb6c5bb81367f1a5ef619ee` | 1–40 | 40 |
| `LegendOfMir2_Client/WindHorn/WHImage.cpp` | `68c5993d5f34b54d16be75e870780e0ad7e704f9` | 1–465 | 465 |
| `LegendOfMir2_Client/WindHorn/WH3DInit.h` | `0725ba840b0533b87a1e22585734ed48050b12e2` | 1–43 | 43 |
| `LegendOfMir2_Client/WindHorn/WH3DInit.cpp` | `107b7a157c57edebd6aa71782b97119bf55b2a60` | 1–57 | 57 |

### 图像与渲染初始化理解

`CWHImage`是独立BMP图像解码/预处理类：24bpp BMP转RGB565、透明边界裁剪和行压缩；其`XOptimize`编码格式包含0xC0透明跳过、0xC1白色特殊段、0xC2字面像素段。该格式与前面WIL纹理路径中的0xC0/0xC1解释器不能未经核对就视为同一协议。

`C3DInit`从全局DX窗口取得设备，按固定800x600坐标设置世界/视图/投影矩阵和基础渲染状态：无背面剔除、关闭Z、Gouraud着色、纹理与漫反射调制、点采样过滤。它是设备级渲染初始状态设置，不负责WIL资源读取。

### 新核实风险

- `CWHImage::DeleteImage`及`XOptimize`使用标量delete释放new[]数组；BMP句柄判断、短读、尺寸/偏移边界校验不足。
- `Optimize`对全透明图像没有有效边界默认值；裁剪宽度补齐到4时可能越过源图行边界。
- `XOptimize`循环条件先解引用后判断X边界，可能越界读取；行缓冲容量缺乏最坏长度证明。
- 资源版BMP读取没有用资源总大小`dwSize`约束内存复制。
- `C3DInit`仅用assert检查设备窗口，设备指针在Release构建可能为空；D3D状态调用均未检查HRESULT；设计尺寸固定800x600。

### 累计统计

- 常规完整阅读：175/495（35.35%）。
- 理解完成：103/495（20.81%）。
- 已读但理解未完成：72；待完整阅读：320；partial：0。
- 本轮新增常规阅读：4个文件、605行。
- Android独立复刻可执行度：0%。

## 下一步

常规线继续核对CWHImage与WIL压缩格式的调用关系、资源类别编号和BMP加载调用者；专项线继续复读ObjectPlayer的经验、等级、攻击速度及属性更新相邻代码，并追踪对应客户端消息处理。
