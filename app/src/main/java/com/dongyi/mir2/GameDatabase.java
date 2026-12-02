package com.dongyi.mir2;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class GameDatabase extends SQLiteOpenHelper {
    private static final String DB_NAME = "dongyi_mir2.db";
    private static final int DB_VERSION = 1;
    private static final int HASH_ITERATIONS = 120_000;
    private static final int HASH_BITS = 256;

    GameDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE accounts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "username TEXT NOT NULL UNIQUE," +
                "password_hash TEXT NOT NULL," +
                "salt TEXT NOT NULL," +
                "created_at INTEGER NOT NULL," +
                "last_login INTEGER)");
        db.execSQL("CREATE TABLE characters (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE," +
                "name TEXT NOT NULL UNIQUE," +
                "job INTEGER NOT NULL DEFAULT 0," +
                "level INTEGER NOT NULL DEFAULT 1," +
                "map_id TEXT NOT NULL DEFAULT '0'," +
                "x INTEGER NOT NULL DEFAULT 0," +
                "y INTEGER NOT NULL DEFAULT 0," +
                "dir INTEGER NOT NULL DEFAULT 4," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_characters_account ON characters(account_id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Schema changes will be added as explicit, data-preserving migrations.
    }

    synchronized long register(String username, String password) throws Exception {
        String user = username == null ? "" : username.trim();
        if (!user.matches("[A-Za-z0-9_]{3,24}")) {
            throw new IllegalArgumentException("账号须为 3–24 位字母、数字或下划线");
        }
        if (password == null || password.length() < 6 || password.length() > 72) {
            throw new IllegalArgumentException("密码长度须为 6–72 位");
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derive(password, salt);
        ContentValues values = new ContentValues();
        values.put("username", user);
        values.put("password_hash", Base64.encodeToString(hash, Base64.NO_WRAP));
        values.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP));
        values.put("created_at", System.currentTimeMillis());
        try {
            return getWritableDatabase().insertOrThrow("accounts", null, values);
        } catch (SQLiteConstraintException e) {
            throw new IllegalArgumentException("账号已存在");
        }
    }

    synchronized long authenticate(String username, String password) throws Exception {
        try (Cursor c = getReadableDatabase().query(
                "accounts", new String[]{"id", "password_hash", "salt"},
                "username=?", new String[]{username == null ? "" : username.trim()},
                null, null, null)) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("账号或密码错误");
            long id = c.getLong(0);
            byte[] expected = Base64.decode(c.getString(1), Base64.NO_WRAP);
            byte[] salt = Base64.decode(c.getString(2), Base64.NO_WRAP);
            byte[] actual = derive(password == null ? "" : password, salt);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new IllegalArgumentException("账号或密码错误");
            }
            ContentValues update = new ContentValues();
            update.put("last_login", System.currentTimeMillis());
            getWritableDatabase().update("accounts", update, "id=?", new String[]{Long.toString(id)});
            return id;
        }
    }

    synchronized JSONObject createCharacter(long accountId, String name, int job) throws Exception {
        String characterName = name == null ? "" : name.trim();
        if (characterName.length() < 2 || characterName.length() > 12) {
            throw new IllegalArgumentException("角色名长度须为 2–12 个字符");
        }
        if (job < 0 || job > 2) throw new IllegalArgumentException("职业编号无效");
        ContentValues values = new ContentValues();
        values.put("account_id", accountId);
        values.put("name", characterName);
        values.put("job", job);
        values.put("map_id", "0");
        values.put("x", 289);
        values.put("y", 618);
        values.put("dir", 4);
        values.put("created_at", System.currentTimeMillis());
        try {
            long id = getWritableDatabase().insertOrThrow("characters", null, values);
            return readCharacter(accountId, id);
        } catch (SQLiteConstraintException e) {
            throw new IllegalArgumentException("角色名已被使用");
        }
    }

    synchronized JSONArray listCharacters(long accountId) throws Exception {
        JSONArray result = new JSONArray();
        try (Cursor c = getReadableDatabase().query(
                "characters",
                new String[]{"id", "name", "job", "level", "map_id", "x", "y", "dir"},
                "account_id=?", new String[]{Long.toString(accountId)}, null, null, "id ASC")) {
            while (c.moveToNext()) result.put(characterFromCursor(c));
        }
        return result;
    }

    synchronized JSONObject readCharacter(long accountId, long characterId) throws Exception {
        try (Cursor c = getReadableDatabase().query(
                "characters",
                new String[]{"id", "name", "job", "level", "map_id", "x", "y", "dir"},
                "id=? AND account_id=?",
                new String[]{Long.toString(characterId), Long.toString(accountId)},
                null, null, null)) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("角色不存在或不属于当前账号");
            return characterFromCursor(c);
        }
    }

    synchronized JSONObject move(long accountId, long characterId, int direction,
                                  MapGrid map) throws Exception {
        if (direction < 0 || direction > 7) throw new IllegalArgumentException("方向必须为 0–7");
        if (map == null) throw new IllegalStateException("地图 0 未加载，无法进行安全移动校验");
        // 原版八方向编号：上、右上、右、右下、下、左下、左、左上。
        final int[] dx = {0, 1, 1, 1, 0, -1, -1, -1};
        final int[] dy = {-1, -1, 0, 1, 1, 1, 0, -1};
        int currentX = readInt(accountId, characterId, "x");
        int currentY = readInt(accountId, characterId, "y");
        int nextX = currentX + dx[direction];
        int nextY = currentY + dy[direction];
        if (!map.canMove(nextX, nextY)) {
            throw new IllegalArgumentException("目标格不可通行（地图阻挡或关闭的门）");
        }
        ContentValues values = new ContentValues();
        values.put("x", nextX);
        values.put("y", nextY);
        values.put("dir", direction);
        int changed = getWritableDatabase().update(
                "characters", values, "id=? AND account_id=?",
                new String[]{Long.toString(characterId), Long.toString(accountId)});
        if (changed != 1) throw new IllegalArgumentException("角色不存在");
        return readCharacter(accountId, characterId);
    }

    private int readInt(long accountId, long characterId, String column) throws Exception {
        try (Cursor c = getReadableDatabase().query(
                "characters", new String[]{column}, "id=? AND account_id=?",
                new String[]{Long.toString(characterId), Long.toString(accountId)},
                null, null, null)) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("角色不存在");
            return c.getInt(0);
        }
    }

    private JSONObject characterFromCursor(Cursor c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", c.getLong(0));
        o.put("name", c.getString(1));
        o.put("job", c.getInt(2));
        o.put("level", c.getInt(3));
        o.put("mapId", c.getString(4));
        o.put("x", c.getInt(5));
        o.put("y", c.getInt(6));
        o.put("direction", c.getInt(7));
        return o;
    }

    private byte[] derive(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, HASH_ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
