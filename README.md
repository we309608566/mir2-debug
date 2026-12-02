# 东夷蛮荒（Android MIR2 移植）

本仓库是全新 Android 工程。原版客户端素材仓库 `we309608566/mir2` 仅作为只读资源来源，不在本项目中修改。

## 技术目标

- 一个 APK 内包含 Android 游戏客户端与本地游戏服务端。
- 客户端通过真实 TCP loopback（`127.0.0.1`）与本地服务端通信，不以函数直调冒充网络。
- SQLite 保存账号、角色与角色坐标。
- 以 MIR2 Delphi 客户端源码为画面、地图、资源与移动规则依据。
- 参考 jootm2 的本地一体化启动、SQLite 持久化、服务层与网络层分离方式；不复制它的 HTML5 画面。
- 不使用 MIR3 源码或资源。

## 当前工程状态

当前首个原型已包含：

- 原生 Android Java 工程与 GitHub Actions Debug APK 构建。
- 启动时请求 Android“管理所有文件”权限，以便读取用户本机 `/storage/emulated/0/mir2/` 客户端资源。
- APK 内本地 TCP 服务端与客户端 Socket。
- 本地账号注册/登录、SQLite 角色创建/列表/选择。
- 基于原版 MAP 文件的八方向移动与阻挡格/关闭门校验；选角后提供无自制美术的透明八方向触摸输入区域；走/跑节拍暂不冒充原版，待按 Delphi 计时逻辑校准。
- 本机资源目录扫描（Data/Map/Graphics、WIL/WIX/MAP/DAT/IDX），并识别 Git LFS 指针文件。

**重要：** 当前移动校验已读取本地 `Map/0.map`，出生点使用 HTML5 StartPoint 数据中的比奇省坐标 (289,618)。仍未实现完整寻路、原版走跑计时、角色动画联动和游戏画面移动，不代表游戏移动验收完成；当前界面也不是最终传奇游戏画面。资源解码、地图渲染、角色动作、相机、摇杆和服务端移动校验仍是后续主线。

## 构建

环境：JDK 17、Gradle 9.6、Android SDK Platform 36 / Build Tools 36.0.0。

```bash
gradle --no-daemon assembleDebug
```

Debug APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。

GitHub Actions：仓库 Actions → Android Build and Emulator Smoke。构建产物以 `mir2-debug-apk` artifact 上传；模拟器会安装并启动应用，检查本地 TCP 监听与客户端握手。

## 目录

- `app/src/main/java/com/dongyi/mir2/`：Android 客户端、本地服务端和 SQLite。
- `docs/SOURCE_PORTING_NOTES.md`：MIR2 与 HTML5 项目的源码映射及移植约束。
- `.github/workflows/android-build.yml`：自动构建。

## 参考源码

- MIR2 Delphi：<https://github.com/lzxsz/MIR2>
- HTML5 本地客户端/服务端一体化参考：<https://github.com/jootm2/jootm2>

两套参考项目仅用于研究其代码结构与技术原理；本仓库不包含用户原版客户端素材。
