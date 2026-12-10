# MIR2 源码研究进度

- 来源仓库：`legend176/LegendOfMir2_VC`
- 固定提交：`23a64e435468ccbb198eff9c31d6dfcbc0c236ad`
- 本轮核验时间：2026-12-10（UTC）
- 源码清点：495/495（100%）
- 常规线完整阅读：360/495（72.73%）
- 常规线理解完成：287/495（57.98%）
- 已完整阅读但理解未完成：73
- 部分阅读：0
- 尚未完整阅读：135
- Android 独立复刻可执行度：0%（本轮没有Android实现、APK构建及模拟器/真机运行验收证据）

## 本轮实际增量

重新从固定源码提交读取并核验：
- `LegendOfMir2_Server/Tools/test_encode.cpp`：139行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/DlgFunc.cpp`：91行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/InitClient.cpp`：74行，完整阅读并理解。
- `LegendOfMir2_Server/VirtualClient/InitClient.h`：空文件，0行，已核验。

以上4项已同步写入 `MIR2-reading-audit.json`。之前自动生成的进度摘要曾错误显示完整阅读率0%，且旧记录未包含这4项；本次以逐文件审计JSON重新计数并修正。不要将大文件专项复核行数重复计入常规线。

## 大文件专项

`LegendOfMir2_Client/GameProcess/Actor.cpp`（SHA `c48e1469fca7c528b8d6a12bd1f35d32610c01d8`）此前已完成6163/6163行覆盖。本轮对3301-3900行进行交叉复核，不重复增加覆盖量；补充确认主角消息队列准入门槛、队列积压触发的动作延迟减半、Spell1/Spell2特效帧锁定，以及动作完成后的状态复位。进一步检索Actor.cpp全文件的全部`m_wDelay`写入点后确认：队列积压触发的减半会在下一次`SetMotionFrame`动作切换时由SpriteInfo.wDelay重置；同一动作期间仍会保持追帧加速。普通Actor/NPC等更新路径并非全部采用主角的减半逻辑。

## 统计口径与下一步

- 常规线只按每个文件完整覆盖情况计数；理解率另按职责、状态变化、输入输出和依赖是否解释清楚计数。
- 大文件专项覆盖与常规逐文件阅读分开统计。
- 下一步：常规线继续核验剩余源文件；大文件专项继续追踪WHDXGraphic.cpp的设备丢失恢复、纹理重建及Lock/Unlock全路径，避免只依据单个绘制函数推断全局锁生命周期。
- 所有新代码和研究产物只写入独立仓库 `we309608566/mir2-debug`；原始源码仓库仅作只读参考。


## 本轮新增（2026-12-10）

固定源码提交下新增完整阅读并理解4个文件：
- `LegendOfMir2_Server/SelGate/StdAfx.cpp`：9行，预编译头翻译单元。
- `LegendOfMir2_Server/SelGate/StdAfx.h`：69行，UNICODE、Winsock/Win32依赖、公共头、链接库、消息/定时器ID和SelGate配置常量。
- `LegendOfMir2_Server/SelGate/ThreadFuncForComm.cpp`：50行，保活与断线重连定时器；发现保活发送结果未检查、RemoteIP读取结果未检查、重连调用结果未处理。
- `LegendOfMir2_Server/Tools/EncodeSize.cpp`：60行，6-bit编码流程；发现尾部余量写入可能越界、参数/容量缺少验证、缓冲不足时静默截断且不写NUL、测试结构体未初始化。

四项已写入主审计JSON，当前常规线统计以审计JSON为准。

## 大文件专项补充

继续对 `LegendOfMir2_Client/WindHorn/WHDXGraphic.cpp`（SHA `4e5c144e0f6e4723ff04b7af0a52777b4799f38e`）做深入理解，文件此前已完成6295行覆盖，本轮不增加覆盖量。重点核验DirectDraw初始化、窗口/全屏surface创建、Present/Restore、显示模式枚举和像素缓冲Lock/Unlock契约。发现CreateDXG中的HRESULT判断表达式存在严重逻辑错误（将比较结果传给FAILED），ResetDXG也把FAILED结果赋回hr；Present丢失surface后忽略Restore结果；若干像素绘制路径忽略Lock HRESULT并在surface指针为空时提前返回，可能留下锁状态；枚举显示模式采用逐次扩容数组，分配失败未检查且存在二次拷贝开销。后续需按具体调用点追踪surface锁生命周期和资源恢复流程。
