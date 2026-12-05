# LyoCrystal Android 单机版移植工作区

本仓库用于在独立工作区验证并构建 LyoCrystal 原有 Android 客户端，不复制或修改上游仓库。

## 固定源码基线

- 上游：`https://github.com/AndrewChien/LyoCrystal`
- 提交：`f37f0f6543f05bc06b8b4e4eac1cda696cc50e9f`
- Android 工程：`Client_MonoGame.Android/Client_MonoGame.Android.csproj`
- Shared 工程：`Client_MonoGame.Shared/Client_MonoGame.Shared.csproj`
- 目标：`net11.0-android` / `android-arm64`

## 实施原则

1. 直接复用原 MonoGame + MAUI Android 客户端、原场景、资源解析、地图、角色、动画和触摸控制。
2. 单机化只在网络传输边界注入本地 Packet；PC/真实 TCP 路径保持不变。
3. 关闭单机启动中的远程预登录更新、心跳、重连和微端下载调用；保留本地 Bootstrap 资源准备。
4. 资源根优先探测手机共享存储中的 `/storage/emulated/0/mir2`，不可读时回退应用私有目录；不盲目申请 MANAGE_EXTERNAL_STORAGE。
5. CI 只构建 APK，不上传用户的 `mir2` 资源目录。

## 工作流

`.github/workflows/android-build.yml` 会固定检出上述上游提交，配置 .NET Android workload 并生成 ARM64 APK。初始阶段先验证上游基线能否在 CI 构建；随后叠加单机补丁并重复构建验证。

> 交付包中给出的单机模拟器示例仍需按基线源码核对 Packet 字段、启动顺序和 Android 条件符号，不能将未编译的示例视为已验证实现。
