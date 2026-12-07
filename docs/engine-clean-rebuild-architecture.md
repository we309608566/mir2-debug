# 东夷蛮荒 Android 引擎清洁重构方案

## 分支与保护边界

- 工作分支：`engine-clean-rebuild`
- 完整封存分支：`archive/pre-clean-rebuild-complete-2026-12-07`
- 原始参考源码、十周年客户端资源及其目录保持只读，不删除、不改写。
- 素材预览模块及映射档案位于 `archive/resource-preview/`。
- 本轮只重构底层引擎；Android Activity/权限/应用身份作为平台壳保留，待新 JNI 接口稳定后再清理旧适配层。

## 新架构的职责边界

```
Android Host / GLSurfaceView
          |
          v
Android JNI Adapter (仅参数转换与生命周期转发)
          |
          v
EngineRuntime
  |-- ResourceCatalog / ResourceRoot + Generation
  |-- DecodeScheduler (有限队列、去重、代次隔离)
  |-- AssetStore (WIL/WIX/MAP/Hum 原始与解码数据)
  |-- GpuResourceRegistry (仅 GL 线程创建/更新/释放)
  |-- World (地图、地块、遮挡、相机)
  |-- Actors (角色状态、移动、碰撞、动画)
  |-- SceneGraph (场景、窗口、控件、输入命中)
  |-- RenderPipeline (有预算的上传、绘制与缓存淘汰)
```

## 必须遵守的线程模型

1. 文件读取与 CPU 解码在有限数量的工作线程执行。
2. 解码结果必须携带资源根目录代次；切换资源目录后，旧代次结果不可发布。
3. 解码结果队列必须有上限；队列满时按明确策略丢弃/延后，不允许无限占用内存。
4. 所有 GLES 对象的创建、更新、删除只允许发生在 GL 渲染线程。
5. 每帧 GPU 上传有字节/时间预算；不在首帧同步解码全库或一次性上传全部纹理。
6. Activity 暂停、GL Context 丢失、资源目录切换、场景退出均有明确生命周期处理。

## 重构阶段

### A. 基础设施（当前阶段）
- 独立实现有界 DecodeScheduler。
- 独立实现 GL 线程资源注册表。
- EngineRuntime 统一持有资源代次、解码器与 GPU 资源生命周期。

### B. 资源层
- 从旧 NativeEngine 拆出 WIL/WIX Archive、帧解码、MAP reader、Hum action reader。
- 对 WIL/WIX 两种头部布局分别建立测试样本。
- 预览器和游戏运行时共用同一解码核心，不保留两份解析器。

### C. 渲染层
- Renderer 只消费已解码数据与 GPU handle。
- 分批上传、纹理缓存预算、LRU/引用计数、Context 恢复。
- 地图视口邻域预加载与远端淘汰。

### D. 世界与场景层
- 地图图层、前景遮挡、角色深度排序依原版源码实现。
- 角色移动、八方向动作、碰撞与相机更新使用固定时间步/可控 delta。
- 场景树保留父子局部坐标、绘制顺序、命中测试、事件分发。

### E. 接口切换与验收
- JNI 逐项切换到 EngineRuntime，不保留旧全局状态作为第二套真源。
- 每个模块先有可重复测试，再接入整机。
- 构建通过只代表编译；不代表设备素材加载验收。用户已关闭模拟器测试，实际设备验证另行记录。

## 当前明确不做的事

- 不再优先修补登录界面外观。
- 不猜测 UI 素材编号或控件坐标。
- 不删除原始参考源码、用户资源或素材预览档案。
- 不把空类/包装类计作完成重构。
