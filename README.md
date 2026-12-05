# LyoCrystal Android 单机版移植工作区

本仓库的开发分支为 `android-singleplayer`。这里保存单机补丁和 CI 配置；构建时由 GitHub Actions 检出上游源码的固定提交并在 Runner 临时应用补丁，不复制或修改上游仓库。

## 固定源码与工具链

- 上游：`https://github.com/AndrewChien/LyoCrystal`
- 源码提交：`f37f0f6543f05bc06b8b4e4eac1cda696cc50e9f`
- Android 工程：`Client_MonoGame.Android/Client_MonoGame.Android.csproj`
- Shared 工程：`Client_MonoGame.Shared/Client_MonoGame.Shared.csproj`
- TFM / RID：`net11.0-android` / `android-arm64`
- .NET SDK：`11.0.100-preview.2.26159.112`（`global.json` 固定，不能让 Runner 滚动到 .NET 11 正式版；正式版不再支持此工程使用的 Mono Android runtime）
- JDK：17
- MGCB：安装 .NET 6.0.428 运行时/SDK，供 MonoGame 3.8.1 Content Builder 工具使用
- 构建宿主：Windows 2022，MGFXC 原生运行，不依赖 Wine
- MAUI：使用 NuGet 实际可还原的 `11.0.0-preview.3.26203.7`；这只更新 MAUI/Extensions 包版本，SDK 仍固定 Preview 2
- Release 保留上游 Mono/AOT/Trim 设置；不切换 NativeAOT/CoreCLR
- `MobileBootstrapAssetMode=Full`：把完整 Bootstrap/FairyGUI 离线 UI 资源纳入 APK

## 单机补丁范围

1. Android 默认开启 `SinglePlayerMode`，PC 默认关闭。
2. `Network.Connect/Enqueue/Process/Disconnect` 在 Android 单机模式下走原 Packet 队列，不创建 TCP，不发心跳、不重连。
3. 本地模拟器仅覆盖注册、登录、创建角色、`StartGame`、`UserInformation`、`MapInformation` 的进图流程；账号和角色仅保存在进程内存。
4. 关闭预登录远程更新、微端图库/声音请求和 FTP 兜底；保留本地 Bootstrap、原 MonoGame 场景、地图/图库/音频解析。
5. 地图名从本机 `Map/*.map` 实际文件自动发现，也可由 `Mir2Config.ini` 的 `SinglePlayer` 配置覆盖。
6. 对资源根和图库、地图、声音解析路径写入去重日志；不记录账号密码。

**当前不宣称已实现完整离线游戏服务端。** 移动、攻击、怪物/NPC、掉落、背包和角色持久化等非流程包尚未模拟；这部分不能以“成功进图”代替验收。

## 资源目录

优先尝试手机共享存储 `/storage/emulated/0/mir2`，也兼容可读的 `/mir2`；公共目录不可读时回退应用私有目录。Android 11+ 的公共目录读取受分区存储约束，若设备拒绝直接访问，后续需接入 SAF 选目录并持久化授权/复制到私有目录，不能靠普通存储权限假定可读。

CI 只构建 APK，不上传用户的 `mir2` 资源目录。用户资源仍需在手机端准备。

## 工作流与验收

`.github/workflows/android-build.yml` 会检出固定上游提交、应用 `scripts/apply-singleplayer-patch.py`、安装 Android workload、还原并发布 ARM64 APK，同时上传 APK 和诊断日志。

验收顺序：先确认真实编译成功并产出 APK；再在真机断网测试本地登录、角色创建、进入真实地图；最后再测试资源命中、动画、移动与音频。仅有 Actions 绿色或 APK 文件存在，不代表真机视觉验收通过。
