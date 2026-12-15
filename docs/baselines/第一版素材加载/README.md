# 第一版素材加载

> 不可变基线快照。此目录用于保存本轮场景引擎重构前的素材加载现状；后续开发不得直接覆盖本目录。

## 基线来源

- 仓库：`we309608566/mir2-debug`
- 分支：`main`
- 基线提交：`a9591e27f4a41f807a6d40dc3d6cca2e314ac894`
- 快照建立时的工作树：上述提交，不包含本次新增快照文件。
- 当前运行配置原件：`app/src/main/assets/ui/post-login-flow.json`
- 本目录中的 `post-login-flow.json` 是该文件在基线提交中的逐字节副本。

## 当前运行时加载入口与源码指纹

| 文件 | 基线 Git blob SHA | 当前职责 |
|---|---|---|
| `app/src/main/java/com/mir2/android/NativeGameActivity.kt` | `1f9407fbddc70710a40f1db01de54c1f7d966490` | 登录、选区、公告、删除确认、角色选择、创建角色的帧加载入口及界面流程 |
| `app/src/main/cpp/native_engine.cpp` | `328972b17fd984184a8b3e1245dd5f7eb158a738` | WIL/WIX 解码、纹理、原生绘制与命中检测、地图加载 |
| `app/src/main/java/com/mir2/android/VirtualCanvasTransform.kt` | `3fdf91d8d568b066ca2fb063a259f25ded369498` | 800×600 虚拟画布到 Android View 的统一变换 |
| `app/src/main/java/com/mir2/android/Mir2FlowOverlayView.kt` | `2d1fd028983d942c185434177458e93830194444` | 登录后流程覆盖层、文本及配置热区 |
| `app/src/main/assets/ui/post-login-flow.json` | `eae218858a0e29df5fe6aa6f127872c32494f9bb` | 登录后流程的 JSON 配置 |
| `app/build.gradle.kts` | `110166f68f8e6fc44a6a7f09c76d31f95704277d` | 基线版本信息（0.0.34 / versionCode 34） |

如需恢复完整源码基线，应检出提交 `a9591e27f4a41f807a6d40dc3d6cca2e314ac894`；本目录不是对上述源码的另一次复制，而是通过提交号和 blob SHA 精确锁定原始内容。

## 已知素材加载映射（基线记录）

### 登录界面（现有正常效果，后续作为保护基准）

- 背景：`ChrSel.wil[22]` → slot 0，位置 (0,0)。
- 登录面板：`Prguse.wil[60]` → slot 1，位置 (252,173)。
- 登录场景编号：0。
- 登录输入框由 Android EditText 叠加在虚拟画布映射位置。

### 选区界面

- 背板：`Prguse2.wil[256]` → slot 16，自动居中。
- 按钮正常帧：`Prguse2.wil[286]` → slots 17、18。
- 按钮按下帧：`Prguse2.wil[287]` → slots 20、21。
- 关闭按钮：`Prguse.wil[64]` → slot 22。
- 两个选区按钮按当前适配代码使用面板局部坐标 (65,100)、(65,145)。

### 公告与删除确认

- 公告面板：`Prguse.wil[380]` → slot 20；确认帧 `Prguse.wil[361]` → slot 21。
- 删除确认面板：`Prguse.wil[360]` → slot 20；按钮帧 363、367、365 → slots 21–23。

### 角色选择

- 背景：`Prguse.wil[65]` → slot 2。
- 左右选择：帧 66、67 → slots 3、4。
- 选择确认：帧 68 → slot 5。
- 创建、删除、退出：帧 69、70、72 → slots 6、7、8。
- 当前代码中的坐标以 800×600 虚拟坐标记录，详见基线提交中的 `loadCharacterSelectionUi`。

### 创建角色

- 面板：`Prguse.wil[73]` → slot 19。
- 职业帧：74、75、76 → slots 9–11。
- 性别帧：77、78 → slots 12、13。
- 名称相关帧：51、52 → slots 14、15。
- 选择高亮：55–57、58–59 → slots 16、17。
- 当前面板位置由创建槽位选择为 x=469 或 x=87，y=63。

## 基线边界与已知限制

1. 当前引擎实际使用 Android `GLSurfaceView + OpenGL ES 2.0`，不是 Canvas 2D。
2. 当前原生解码实现是 WIL/WIX；WZL/WZX 尚未在此基线中实现。十周年资源格式需通过真实文件头、索引和帧数据验证后再适配。
3. 当前虚拟画布记录为 800×600。640×480 与 800×600 的关系尚未完成原版/十周年客户端证据核验。
4. 此快照记录的是“当前加载现状”，不代表这些映射、坐标或解析逻辑已经全部正确。
5. 后续重构应以本基线作对照：登录现有效果不得退化；新的原版场景加载链路需逐界面替换旧实现，并保持可回滚。

## 变更规则

- 不修改本目录中的文件。
- 新的加载方案另建版本化配置或代码，不覆盖“第一版素材加载”。
- 任何映射修正应记录来源、证据、旧值、新值和验证结果。
