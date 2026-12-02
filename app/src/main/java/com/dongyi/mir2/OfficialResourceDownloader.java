package com.dongyi.mir2;

import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Downloads official files from the user's private original MIR2 repository. */
final class OfficialResourceDownloader {
    private static final String OWNER = "we309608566";
    private static final String REPOSITORY = "mir2";
    private static final String BRANCH = "main";

    private OfficialResourceDownloader() { }

    static File ensureMap(String mapId, String readOnlyToken) throws Exception {
        if (mapId == null || !mapId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("地图编号格式无效");
        }
        File root = ClientResourcePaths.requireRoot();
        File mapDir = ClientResourcePaths.childIgnoreCase(root, "Map");
        if (mapDir == null) mapDir = new File(root, "Map");
        if (!mapDir.isDirectory() && !mapDir.mkdirs()) {
            throw new IllegalStateException("无法创建地图目录：" + mapDir);
        }
        File target = new File(mapDir, mapId + ".map");
        if (target.isFile()) {
            try {
                MapGrid.load(target);
                return target;
            } catch (Exception invalid) {
                File broken = new File(mapDir, mapId + ".map.invalid");
                if (broken.exists()) broken.delete();
                if (!target.renameTo(broken)) {
                    throw new IllegalStateException("本地地图损坏且无法移走：" + target);
                }
            }
        }

        if (readOnlyToken == null || readOnlyToken.trim().isEmpty()) {
            throw new IllegalArgumentException("本地地图缺失；私有仓库下载需要仅授予 mir2 仓库 Contents: Read 权限的只读令牌");
        }

        // Use the authenticated GitHub Contents API for private repositories.
        // raw.githubusercontent.com is not the canonical authenticated API surface.
        String rawUrl = "https://api.github.com/repos/" + OWNER + "/"
                + REPOSITORY + "/contents/Map/" + mapId + ".map?ref=" + BRANCH;
        File temp = new File(mapDir, mapId + ".map.download");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(rawUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(60000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Authorization", "Bearer " + readOnlyToken.trim());
            connection.setRequestProperty("Accept", "application/vnd.github.raw");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            connection.setRequestProperty("User-Agent", "DongYiManHuang-Android");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("官方仓库下载失败，HTTP " + status
                        + "；请检查只读令牌权限、地图文件路径和网络连接");
            }

            long declaredLength = connection.getContentLengthLong();
            if ((declaredLength >= 0 && declaredLength <= 52)
                    || declaredLength > 128L * 1024L * 1024L) {
                throw new IllegalStateException("官方地图文件长度异常：" + declaredLength);
            }
            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(temp, false)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                long total = 0;
                while ((read = in.read(buffer)) != -1) {
                    total += read;
                    if (total > 128L * 1024L * 1024L) {
                        throw new IllegalStateException("地图文件超过安全大小限制");
                    }
                    out.write(buffer, 0, read);
                }
                out.getFD().sync();
                if (declaredLength >= 0 && total != declaredLength) {
                    throw new IllegalStateException("地图下载不完整：期望 "
                            + declaredLength + " 字节，实际 " + total);
                }
            }
            // Validate official MAP header and cell payload before replacing/using it.
            MapGrid.load(temp);
            if (target.exists() && !target.delete()) {
                throw new IllegalStateException("无法替换旧地图文件");
            }
            if (!temp.renameTo(target)) {
                throw new IllegalStateException("地图下载完成但无法移动到正式目录");
            }
            return target;
        } finally {
            if (connection != null) connection.disconnect();
            if (temp.exists()) temp.delete();
        }
    }
}
