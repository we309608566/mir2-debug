package com.dongyi.mir2;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.View;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.File;

public final class MainActivity extends Activity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService resourceLoading = Executors.newSingleThreadExecutor();
    private final LocalGameClient client = new LocalGameClient();
    private final ScheduledExecutorService movement = Executors.newSingleThreadScheduledExecutor();

    private TextView status;
    private TextView positionStatus;
    private LinearLayout root;
    private LinearLayout gameControls;
    private ScheduledFuture<?> movementTask;
    private volatile int joystickDirection = -1;
    private volatile boolean characterSelected;
    private volatile boolean mapReady;
    private TextView log;
    private EditText username;
    private EditText password;
    private EditText characterName;
    private EditText mapIdInput;
    private EditText repositoryTokenInput;
    private Button permissionButton;
    private MapRendererView mapView;
    private volatile MapGrid clientMap;
    private volatile WilLibrary tileLibrary;
    private volatile WilLibrary smallTileLibrary;
    private volatile WilLibrary humanLibrary;
    private volatile JSONObject selectedCharacter;
    private String sessionId;
    private boolean serverStarting;
    private boolean serverReady;
    private boolean permissionSettingsLaunched;
    private boolean appUiBuilt;
    private boolean startupResourceScanStarted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildPermissionGateUi();
        append("启动检查：优先申请“管理所有文件”权限；授权前不启动服务、不扫描资源。");
        ensureStoragePermission();
    }

    private void buildPermissionGateUi() {
        LinearLayout gate = new LinearLayout(this);
        gate.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        gate.setPadding(pad, pad * 2, pad, pad);
        TextView title = new TextView(this);
        title.setText("东夷蛮荒");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        gate.addView(title);
        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, pad, 0, pad);
        gate.addView(status);
        permissionButton = new Button(this);
        permissionButton.setText("允许管理所有文件");
        permissionButton.setVisibility(View.GONE);
        permissionButton.setOnClickListener(v -> openStorageSettings());
        gate.addView(permissionButton);
        setContentView(gate);
    }

    private void buildUi() {
        appUiBuilt = true;
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 24);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("东夷蛮荒 · Android 本地服务端核心");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setText("本地服务端：尚未启动");
        status.setTextSize(15);
        status.setPadding(0, 18, 0, 18);
        root.addView(status);

        permissionButton = new Button(this);
        permissionButton.setText("前往授权客户端资源访问");
        permissionButton.setVisibility(View.GONE);
        permissionButton.setOnClickListener(v -> openStorageSettings());
        root.addView(permissionButton);

        username = new EditText(this);
        username.setSingleLine(true);
        username.setHint("账号（3–24 位字母、数字或下划线）");
        root.addView(username);

        password = new EditText(this);
        password.setSingleLine(true);
        password.setHint("密码（至少 6 位）");
        password.setInputType(129);
        root.addView(password);

        characterName = new EditText(this);
        characterName.setSingleLine(true);
        characterName.setHint("角色名称（2–12 个字符）");
        root.addView(characterName);

        addButton(root, "扫描手机 mir2 资源目录", v -> inspectResources());
        addButton(root, "验证官方 Hum.wil/WIX 解码", v -> inspectHumWil());

        mapIdInput = new EditText(this);
        mapIdInput.setSingleLine(true);
        mapIdInput.setText("0");
        mapIdInput.setHint("地图编号，例如 0");
        root.addView(mapIdInput);

        repositoryTokenInput = new EditText(this);
        repositoryTokenInput.setSingleLine(true);
        repositoryTokenInput.setHint("mir2 私有仓库只读令牌（仅本次使用，不保存）");
        repositoryTokenInput.setInputType(129);
        root.addView(repositoryTokenInput);
        addButton(root, "检查并下载缺失的官方地图", v -> downloadOfficialMap());
        addButton(root, "检查本地 Socket 连接", v -> probeServer());
        addButton(root, "注册账号", v -> register());
        addButton(root, "登录账号", v -> login());
        addButton(root, "创建战士角色", v -> createCharacter());
        addButton(root, "读取角色列表", v -> listCharacters());
        addButton(root, "选择列表中的第一个角色", v -> selectFirstCharacter());

        TextView gameTitle = new TextView(this);
        gameTitle.setText("游戏移动控制");
        gameTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        gameTitle.setTextSize(18);
        gameTitle.setPadding(0, 24, 0, 8);
        root.addView(gameTitle);

        gameControls = new LinearLayout(this);
        gameControls.setOrientation(LinearLayout.VERTICAL);
        gameControls.setVisibility(View.GONE);
        gameControls.setPadding(0, 8, 0, 8);

        FrameLayout gameSurface = new FrameLayout(this);
        mapView = new MapRendererView(this);
        int mapViewHeight = getResources().getDisplayMetrics().widthPixels * 360 / 800;
        gameSurface.addView(mapView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, mapViewHeight));

        VirtualJoystickView joystick = new VirtualJoystickView(this);
        float density = getResources().getDisplayMetrics().density;
        int joystickSize = Math.min((int) (190 * density), (int) (mapViewHeight * 0.55f));
        FrameLayout.LayoutParams joystickParams = new FrameLayout.LayoutParams(
                joystickSize, joystickSize,
                android.view.Gravity.BOTTOM | android.view.Gravity.LEFT);
        int joystickMargin = (int) (8 * density);
        joystickParams.setMargins(joystickMargin, 0, 0, joystickMargin);
        gameSurface.addView(joystick, joystickParams);
        joystick.setListener(this::onJoystickDirectionChanged);
        gameControls.addView(gameSurface);

        TextView controlHint = new TextView(this);
        controlHint.setText("拖动左下方摇杆控制八方向；进入中心死区或松开摇杆时停止");
        controlHint.setTextSize(12);
        gameControls.addView(controlHint);

        positionStatus = new TextView(this);
        positionStatus.setText("角色尚未进入游戏");
        positionStatus.setTextSize(14);
        gameControls.addView(positionStatus);
        root.addView(gameControls);

        TextView logTitle = new TextView(this);
        logTitle.setText("运行日志");
        logTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        logTitle.setPadding(0, 22, 0, 8);
        root.addView(logTitle);

        log = new TextView(this);
        log.setTextSize(13);
        log.setTextIsSelectable(true);
        root.addView(log);

        setContentView(scroll);
    }

    private void addButton(LinearLayout root, String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        root.addView(button);
    }

    private void ensureStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            status.setText("启动需要先允许管理所有文件，才能检查 /storage/emulated/0/mir2。");
            permissionButton.setVisibility(View.VISIBLE);
            append("启动即申请：正在打开系统“允许管理所有文件”授权页面。");
            openStorageSettings(true);
            return;
        }
        enterApplicationAfterPermission();
    }

    private void openStorageSettings() {
        openStorageSettings(false);
    }

    private void openStorageSettings(boolean automaticRequest) {
        if (Build.VERSION.SDK_INT < 30) {
            enterApplicationAfterPermission();
            return;
        }
        if (automaticRequest) {
            if (permissionSettingsLaunched) return;
            permissionSettingsLaunched = true;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            append("已跳转到本应用专属授权页：请开启“允许管理所有文件”。");
            Log.i("Mir2LocalClient", "ALL_FILES_ACCESS_SETTINGS_OPENED mode=app");
        } catch (Exception appSpecificError) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                append("已跳转到系统全部文件访问设置页，请找到“东夷蛮荒”并允许访问。");
                Log.i("Mir2LocalClient", "ALL_FILES_ACCESS_SETTINGS_OPENED mode=system");
            } catch (Exception settingsError) {
                permissionButton.setVisibility(View.VISIBLE);
                status.setText("无法自动打开系统授权页，请点击下方按钮重试。");
                append("打开授权页面失败：" + settingsError.getMessage());
                Log.e("Mir2LocalClient", "Unable to open all-files access settings",
                        settingsError);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (status == null || Build.VERSION.SDK_INT < 30) return;
        if (Environment.isExternalStorageManager()) {
            permissionButton.setVisibility(View.GONE);
            append("系统授权回检通过：MANAGE_EXTERNAL_STORAGE=true");
            Log.i("Mir2LocalClient", "ALL_FILES_ACCESS_GRANTED_ON_RESUME");
            enterApplicationAfterPermission();
        } else if (permissionSettingsLaunched) {
            status.setText("尚未获得“管理所有文件”授权；请在系统设置开启后返回，或点击按钮重试。");
            permissionButton.setVisibility(View.VISIBLE);
            append("授权回检未通过：暂不启动资源读取流程。");
        }
    }

    private void enterApplicationAfterPermission() {
        if (!appUiBuilt) {
            buildUi();
            append("授权完成：进入客户端资源检查阶段，资源根目录固定为 "
                    + ClientResourcePaths.ROOT_PATH);
        }
        if (!startupResourceScanStarted) {
            startupResourceScanStarted = true;
            append("正在自动扫描固定资源目录 " + ClientResourcePaths.ROOT_PATH);
            io.execute(() -> {
                try {
                    JSONObject report = ResourceInspector.scan();
                    runOnUiThread(() -> append("启动资源扫描完成：" + report.toString()));
                } catch (Exception e) {
                    runOnUiThread(() -> append("启动资源扫描未通过：" + e.getMessage()));
                }
                runOnUiThread(() -> {
                    if (!serverReady && !serverStarting) startLocalServer();
                });
            });
        } else if (!serverReady && !serverStarting) {
            startLocalServer();
        }
    }

    private void startLocalServer() {
        if (serverStarting || serverReady) return;
        serverStarting = true;
        startService(new Intent(this, LocalGameServerService.class));
        status.setText("本地服务端启动中：127.0.0.1:" + LocalGameServerService.PORT);
        append("服务启动请求已发出，等待 TCP 监听端口就绪。");
        io.execute(() -> {
            Exception last = null;
            for (int i = 0; i < 25; i++) {
                try {
                    JSONObject pong = client.request("ping", new JSONObject());
                    runOnUiThread(() -> {
                        serverStarting = false;
                        serverReady = true;
                        status.setText("本地服务端已监听：127.0.0.1:" + LocalGameServerService.PORT);
                        append("Socket 握手成功：" + pong.toString());
                        Log.i("Mir2LocalClient", "Socket handshake succeeded: " + pong.toString());
                    });
                    return;
                } catch (Exception e) {
                    last = e;
                    try { Thread.sleep(200); } catch (InterruptedException ignored) { }
                }
            }
            Exception failure = last;
            runOnUiThread(() -> {
                serverStarting = false;
                status.setText("本地服务端连接失败");
                append("连接失败：" + (failure == null ? "未知错误" : failure.getMessage()));
            });
        });
    }

    private JSONObject credentials() throws Exception {
        return new JSONObject()
                .put("username", username.getText().toString().trim())
                .put("password", password.getText().toString());
    }

    private void register() {
        runRequest("register", credentialsSafe(), data ->
                append("账号创建成功，accountId=" + data.optLong("accountId") + "。现在可以登录。"));
    }

    private JSONObject credentialsSafe() {
        try { return credentials(); } catch (Exception e) { return new JSONObject(); }
    }

    private void login() {
        runRequest("login", credentialsSafe(), data -> {
            sessionId = data.optString("sessionId");
            append("登录成功，已建立本地会话。");
        });
    }

    private void createCharacter() {
        if (!requireLogin()) return;
        JSONObject data = new JSONObject();
        try {
            data.put("sessionId", sessionId);
            data.put("name", characterName.getText().toString().trim());
            data.put("job", 0);
        } catch (Exception ignored) { }
        runRequest("create_character", data, result ->
                append("角色创建成功：" + result.toString()));
    }

    private void listCharacters() {
        if (!requireLogin()) return;
        JSONObject data = new JSONObject();
        try { data.put("sessionId", sessionId); } catch (Exception ignored) { }
        runRequest("list_characters", data, result ->
                append("角色列表：" + result.optJSONArray("characters")));
    }

    private void selectFirstCharacter() {
        if (!requireLogin()) return;
        JSONObject data = new JSONObject();
        try { data.put("sessionId", sessionId); } catch (Exception ignored) { }
        io.execute(() -> {
            try {
                JSONObject result = client.request("list_characters", data);
                JSONArray chars = result.optJSONArray("characters");
                if (chars == null || chars.length() == 0) throw new IllegalStateException("当前账号没有角色");
                long id = chars.getJSONObject(0).getLong("id");
                JSONObject select = new JSONObject().put("sessionId", sessionId).put("characterId", id);
                JSONObject selected = client.request("select_character", select);
                characterSelected = true;
                mapReady = false;
                stopContinuousMovement();
                selectedCharacter = selected;
                prepareMapScene(selected);
            } catch (Exception e) {
                runOnUiThread(() -> append("选角失败：" + e.getMessage()));
            }
        });
    }



    private void prepareMapScene(JSONObject character) {
        WilLibrary loadedTiles = null;
        WilLibrary loadedSmallTiles = null;
        WilLibrary loadedHuman = null;
        try {
            String mapId = character.optString("mapId", "0");
            File rootDir = ClientResourcePaths.requireRoot();
            File mapDir = ClientResourcePaths.requireChild(rootDir, "Map");
            File dataDir = ClientResourcePaths.requireChild(rootDir, "Data");
            File mapFile = ClientResourcePaths.requireChild(mapDir, mapId + ".map");
            MapGrid loadedMap = MapGrid.load(mapFile);
            loadedTiles = WilLibrary.open(
                    ClientResourcePaths.requireChild(dataDir, "Tiles.wil"), ClientResourcePaths.requireChild(dataDir, "Tiles.WIX"));
            loadedSmallTiles = WilLibrary.open(
                    ClientResourcePaths.requireChild(dataDir, "SmTiles.wil"), ClientResourcePaths.requireChild(dataDir, "SmTiles.WIX"));
            try {
                loadedHuman = WilLibrary.open(
                        ClientResourcePaths.requireChild(dataDir, "Hum.wil"), ClientResourcePaths.requireChild(dataDir, "Hum.WIX"));
            } catch (Exception humanError) {
                Log.w("Mir2LocalClient", "Hum.wil 暂不可用：" + humanError.getMessage());
            }
            final WilLibrary tiles = loadedTiles;
            final WilLibrary smallTiles = loadedSmallTiles;
            final WilLibrary human = loadedHuman;
            runOnUiThread(() -> {
                closeLibrary(tileLibrary);
                closeLibrary(smallTileLibrary);
                closeLibrary(humanLibrary);
                clientMap = loadedMap;
                tileLibrary = tiles;
                smallTileLibrary = smallTiles;
                humanLibrary = human;
                mapView.setScene(loadedMap, tiles, smallTiles, human, dataDir,
                        character.optInt("x"), character.optInt("y"),
                        character.optInt("direction", 4), character.optInt("dress", 0));
                mapReady = true;
                gameControls.setVisibility(View.VISIBLE);
                updatePosition(character);
                append("官方地图与 Tiles/SmTiles 图片库已打开，正在预载可视区域。");
            });
        } catch (Exception e) {
            closeLibrary(loadedTiles);
            closeLibrary(loadedSmallTiles);
            closeLibrary(loadedHuman);
            runOnUiThread(() -> {
                // Do not expose game controls or claim entry into the world until
                // the official map and required image libraries have loaded.
                mapReady = false;
                stopContinuousMovement();
                gameControls.setVisibility(View.GONE);
                if (positionStatus != null) {
                    positionStatus.setText("地图资源未就绪：尚未进入主城，移动已禁用");
                }
                if (status != null) {
                    status.setText("地图资源加载失败：请检查官方 MAP/WIL/WIX 文件");
                }
                append("地图场景资源加载失败：" + e.getMessage()
                        + "；已阻止进入游戏场景，摇杆与移动控制保持隐藏。"
                        + "请检查官方 MAP/WIL/WIX 文件是否完整且不是 LFS 指针。");
            });
        }
    }

    private void closeLibrary(WilLibrary library) {
        if (library == null) return;
        try { library.close(); } catch (Exception e) {
            Log.w("Mir2LocalClient", "关闭图片库失败：" + e.getMessage());
        }
    }

    private void onJoystickDirectionChanged(int direction) {
        joystickDirection = direction;
        if (direction < 0) {
            stopContinuousMovement();
            append("摇杆松开：停止移动。");
            return;
        }
        if (!characterSelected || !mapReady || sessionId == null) return;
        startContinuousMovement();
    }

    private synchronized void startContinuousMovement() {
        if (!characterSelected || !mapReady || sessionId == null) return;
        if (movementTask != null && !movementTask.isDone()) return;
        // Preliminary walk cadence; do not infer run mode before the original timer mapping is complete.
        long interval = 180L;
        movementTask = movement.scheduleWithFixedDelay(() -> {
            int direction = joystickDirection;
            if (direction < 0 || !characterSelected || !mapReady || sessionId == null) return;
            try {
                JSONObject request = new JSONObject()
                        .put("sessionId", sessionId)
                        .put("direction", direction);
                JSONObject result = client.request("move", request);
                runOnUiThread(() -> updatePosition(result));
            } catch (Exception e) {
                runOnUiThread(() -> append("移动请求失败：" + e.getMessage()));
                joystickDirection = -1;
                stopContinuousMovement();
            }
        }, 0, interval, TimeUnit.MILLISECONDS);
    }

    private synchronized void stopContinuousMovement() {
        if (movementTask != null) {
            movementTask.cancel(false);
            movementTask = null;
        }
    }

    private void updatePosition(JSONObject character) {
        if (positionStatus != null) {
            positionStatus.setText("地图 " + character.optString("mapId", "0")
                    + "  坐标 (" + character.optInt("x") + ", "
                    + character.optInt("y") + ")  方向 "
                    + character.optInt("direction", character.optInt("dir", 4)));
        }
        selectedCharacter = character;
        if (mapView != null && clientMap != null) {
            mapView.setPlayerPosition(character.optInt("x"), character.optInt("y"),
                    character.optInt("direction", 4));
            resourceLoading.execute(() -> {
                try {
                    mapView.preloadVisible();
                    runOnUiThread(mapView::invalidate);
                } catch (Exception e) {
                    runOnUiThread(() -> append("地图资源预载失败：" + e.getMessage()));
                }
            });
        }
    }

    private void inspectResources() {
        io.execute(() -> {
            try {
                JSONObject report = ResourceInspector.scan();
                runOnUiThread(() -> append("资源目录扫描：" + report.toString()));
            } catch (Exception e) {
                runOnUiThread(() -> append("资源目录扫描失败：" + e.getMessage()));
            }
        });
    }

    private void inspectHumWil() {
        append("开始检查官方 Hum.wil/WIX 索引与首张可解码图片。");
        io.execute(() -> {
            try {
                JSONObject report = ResourceInspector.verifyHumWilSample();
                runOnUiThread(() -> append("Hum.wil 解码样本通过：" + report.toString()));
            } catch (Exception e) {
                runOnUiThread(() -> append("Hum.wil 解码检查失败：" + e.getMessage()));
            }
        });
    }

    private void downloadOfficialMap() {
        String mapId = mapIdInput.getText().toString().trim();
        String token = repositoryTokenInput.getText().toString();
        append("开始检查官方地图 " + mapId + "；有效本地文件将直接复用。");
        io.execute(() -> {
            try {
                File map = OfficialResourceDownloader.ensureMap(mapId, token);
                long size = map.length();
                JSONObject loaded = client.request("reload_map", new JSONObject().put("mapId", mapId));
                runOnUiThread(() -> {
                    repositoryTokenInput.setText("");
                    append("官方地图就绪：" + map.getAbsolutePath() + "（" + size
                            + " 字节）；本地服务端已重新加载：" + loaded.toString());
                });
                JSONObject selected = selectedCharacter;
                if (selected != null && mapId.equals(selected.optString("mapId", "0"))) {
                    prepareMapScene(selected);
                }
            } catch (Exception e) {
                runOnUiThread(() -> append("官方地图准备失败：" + e.getMessage()));
            }
        });
    }

    private void probeServer() {
        io.execute(() -> {
            try {
                JSONObject pong = client.request("ping", new JSONObject());
                runOnUiThread(() -> append("Socket 探测成功：" + pong.toString()));
            } catch (Exception e) {
                runOnUiThread(() -> append("Socket 探测失败：" + e.getMessage()));
            }
        });
    }

    private boolean requireLogin() {
        if (sessionId != null && !sessionId.isEmpty()) return true;
        append("请先注册或登录。");
        return false;
    }

    private interface ResultHandler { void onResult(JSONObject data); }

    private void runRequest(String action, JSONObject data, ResultHandler handler) {
        if (!serverReady) {
            append("服务端尚未就绪，请先检查本地连接。");
            return;
        }
        io.execute(() -> {
            try {
                JSONObject result = client.request(action, data);
                runOnUiThread(() -> handler.onResult(result));
            } catch (Exception e) {
                runOnUiThread(() -> append(action + " 失败：" + e.getMessage()));
            }
        });
    }

    private void append(String message) {
        if (log != null) log.append("• " + message + "\n");
    }

    @Override
    protected void onDestroy() {
        joystickDirection = -1;
        stopContinuousMovement();
        movement.shutdownNow();
        io.shutdownNow();
        resourceLoading.shutdownNow();
        if (mapView != null) mapView.shutdown();
        closeLibrary(tileLibrary);
        closeLibrary(smallTileLibrary);
        closeLibrary(humanLibrary);
        super.onDestroy();
    }
}
