package com.dongyi.mir2;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.Environment;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalGameServerService extends Service {
    public static final int PORT = 17666;
    private static final String TAG = "Mir2LocalServer";

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final ExecutorService clients = Executors.newCachedThreadPool();
    private volatile boolean stopping;
    private ServerSocket serverSocket;
    private GameDatabase database;
    private final Map<String, MapGrid> loadedMaps = new ConcurrentHashMap<>();
    private Thread acceptThread;

    private static final class Session {
        final long accountId;
        volatile long selectedCharacterId;
        Session(long accountId) { this.accountId = accountId; }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "SERVICE_CREATED");
        database = new GameDatabase(this);
        loadDefaultMap();
        startListener();
    }


    private void loadDefaultMap() {
        try {
            loadMap("0");
        } catch (Exception e) {
            File resourceRoot = new File(Environment.getExternalStorageDirectory(), "mir2");
            Log.w(TAG, "MAP_MISSING_OR_INVALID path=" + new File(resourceRoot, "Map/0.map").getAbsolutePath()
                    + " reason=" + e.getMessage());
        }
    }

    private MapGrid loadMap(String mapId) throws Exception {
        if (mapId == null || !mapId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("地图编号格式无效");
        }
        File resourceRoot = new File(Environment.getExternalStorageDirectory(), "mir2");
        File mapDirectory = findChildIgnoreCase(resourceRoot, "Map");
        File mapFile = findChildIgnoreCase(mapDirectory, mapId + ".map");
        if (mapFile == null) {
            throw new IllegalStateException("地图文件不存在：Map/" + mapId + ".map");
        }
        MapGrid parsed = MapGrid.load(mapFile);
        loadedMaps.put(mapId, parsed);
        Log.i(TAG, "MAP_LOADED map=" + mapId + " size=" + parsed.getWidth() + "x" + parsed.getHeight());
        return parsed;
    }

    private File findChildIgnoreCase(File parent, String name) {
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) return child;
        }
        return null;
    }

    private void startListener() {
        acceptThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket();
                serverSocket.setReuseAddress(true);
                serverSocket.bind(new InetSocketAddress(
                        InetAddress.getByName("127.0.0.1"), PORT), 32);
                Log.i(TAG, "LISTENING 127.0.0.1:" + PORT);
                while (!stopping) {
                    Socket socket = serverSocket.accept();
                    Log.i(TAG, "CLIENT_ACCEPTED");
                    socket.setSoTimeout(20_000);
                    clients.execute(() -> handleClient(socket));
                }
            } catch (Exception e) {
                if (!stopping) Log.e(TAG, "Listener stopped unexpectedly", e);
            }
        }, "mir2-local-listener");
        acceptThread.start();
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket;
             BufferedReader reader = new BufferedReader(new InputStreamReader(
                     s.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                     s.getOutputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                JSONObject response;
                try {
                    response = dispatch(new JSONObject(line));
                } catch (Exception e) {
                    Log.e(TAG, "REQUEST_FAILED", e);
                    response = new JSONObject().put("ok", false)
                            .put("error", safeMessage(e));
                }
                writer.write(response.toString());
                writer.write("\n");
                writer.flush();
            }
        } catch (Exception e) {
            Log.w(TAG, "Client connection closed: " + e.getMessage());
        }
    }

    private JSONObject dispatch(JSONObject request) throws Exception {
        String action = request.optString("action", "");
        Log.i(TAG, "REQUEST action=" + action);
        JSONObject data = request.optJSONObject("data");
        if (data == null) data = new JSONObject();

        switch (action) {
            case "ping":
                return ok(new JSONObject().put("status", "pong")
                        .put("server", "mir2-android-local")
                        .put("protocol", 1));
            case "reload_map": {
                String mapId = data.optString("mapId", "0");
                MapGrid map = loadMap(mapId);
                return ok(new JSONObject().put("mapId", mapId)
                        .put("width", map.getWidth())
                        .put("height", map.getHeight()));
            }
            case "register": {
                long accountId = database.register(data.optString("username"), data.optString("password"));
                return ok(new JSONObject().put("accountId", accountId));
            }
            case "login": {
                long accountId = database.authenticate(data.optString("username"), data.optString("password"));
                String token = UUID.randomUUID().toString();
                sessions.put(token, new Session(accountId));
                return ok(new JSONObject().put("sessionId", token).put("accountId", accountId));
            }
            case "create_character": {
                Session session = requireSession(data);
                JSONObject character = database.createCharacter(
                        session.accountId, data.optString("name"), data.optInt("job", 0));
                return ok(character);
            }
            case "list_characters": {
                Session session = requireSession(data);
                return ok(new JSONObject().put("characters", database.listCharacters(session.accountId)));
            }
            case "select_character": {
                Session session = requireSession(data);
                long characterId = data.optLong("characterId", -1);
                JSONObject character = database.readCharacter(session.accountId, characterId);
                session.selectedCharacterId = characterId;
                return ok(character);
            }
            case "move": {
                Session session = requireSession(data);
                if (session.selectedCharacterId <= 0) {
                    throw new IllegalArgumentException("请先选择角色");
                }
                int direction = data.optInt("direction", -1);
                JSONObject selected = database.readCharacter(session.accountId, session.selectedCharacterId);
                String mapId = selected.optString("mapId", "0");
                MapGrid map = loadedMaps.get(mapId);
                return ok(database.move(session.accountId, session.selectedCharacterId, direction, map)
                        .put("movementModel", "delphi-map-grid")
                        .put("collisionReady", true));
            }
            default:
                throw new IllegalArgumentException("未知指令: " + action);
        }
    }

    private Session requireSession(JSONObject data) {
        String token = data.optString("sessionId", "");
        Session session = sessions.get(token);
        if (session == null) throw new IllegalArgumentException("登录状态已失效，请重新登录");
        return session;
    }

    private JSONObject ok(JSONObject data) throws Exception {
        return new JSONObject().put("ok", true).put("data", data);
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? "请求处理失败" : message;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.i(TAG, "SERVICE_START_COMMAND");
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopping = true;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) { }
        clients.shutdownNow();
        if (database != null) database.close();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
