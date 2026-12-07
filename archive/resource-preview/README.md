# 资源预览模块封存说明

封存时间：2026-12-07
来源分支：`engine-rebuild`
来源文件：`android-engine/app/src/main/java/com/dongyimanhuang/engine/ResourcePreviewActivity.kt`

该文件为当前可用的 WIL/WIX 素材预览 Activity 原样副本。它保留：
- 自动扫描本地 mir2 资源目录及 WIL/WIX 配对检查
- 多资源库浏览、分页缩略图
- 后台解码、放大预览、显示速度控制
- 缩略图缓存/回收与异步任务代次校验
- 横屏全屏显示和 Android 管理所有文件权限入口

依赖说明：
- 预览器当前调用 `MainActivity.nativeDecodeWilImage(...)`，其 JNI 实现在原生层。
- 因此本档案同时封存原生 WIL/WIX 解码器的来源版本，完整保存在 Git 备份分支 `archive/pre-clean-rebuild-2026-12-07` 的 `NativeEngine.cpp`。
- 此副本先保持原样，重构期间不直接修改；后续如需独立编译，应将 JNI 解码入口抽成独立 ResourcePreviewBridge，而不是复制另一套解码逻辑。

映射档案：`RESOURCE_MAPPING_CONFIRMED.md`。
