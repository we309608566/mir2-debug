package com.dongyi.mir2;

import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class ResourceInspector {
    private static final int MAX_DEPTH = 5;
    private static final int MAX_SAMPLES = 20;
    private static final String LFS_PREFIX = "version https://git-lfs.github.com/spec/v1";

    private ResourceInspector() { }

    static JSONObject scan() throws Exception {
        File root = ClientResourcePaths.root();
        JSONObject report = new JSONObject();
        report.put("path", root.getAbsolutePath());
        report.put("exists", root.isDirectory());
        report.put("readable", root.canRead());
        File dataDir = ClientResourcePaths.childIgnoreCase(root, "Data");
        File mapDir = ClientResourcePaths.childIgnoreCase(root, "Map");
        File graphicsDir = ClientResourcePaths.childIgnoreCase(root, "Graphics");
        report.put("Data", dataDir != null);
        report.put("Map", mapDir != null);
        report.put("Graphics", graphicsDir != null);
        report.put("rootFixed", true);
        report.put("note", "资源只从 /storage/emulated/0/mir2 读取，不自动切换到其他目录。");

        JSONObject counts = new JSONObject();
        for (String ext : new String[]{"wil", "wix", "map", "dat", "idx"}) counts.put(ext, 0);
        counts.put("emptyFiles", 0);
        counts.put("lfsPointers", 0);
        JSONArray samples = new JSONArray();
        JSONArray pointerSamples = new JSONArray();
        if (root.isDirectory() && root.canRead()) {
            walk(root, root, 0, counts, samples, pointerSamples);
        }
        report.put("counts", counts);
        report.put("samples", samples);
        report.put("lfsPointerSamples", pointerSamples);
        report.put("scanDepth", MAX_DEPTH);
        report.put("lfsPointerWarning",
                counts.optInt("lfsPointers") > 0
                        ? "发现 Git LFS 指针文件；它们不是可解码的 WIL/WIX 素材本体。"
                        : "未在本次扫描范围内发现 Git LFS 指针。");
        return report;
    }

    static JSONObject verifyHumWilSample() throws Exception {
        File root = new File(Environment.getExternalStorageDirectory(), "mir2");
        File data = ClientResourcePaths.requireChild(root, "Data");
        File wil = ClientResourcePaths.requireChild(data, "Hum.wil");
        File wix = ClientResourcePaths.requireChild(data, "Hum.WIX");
        if (wil == null || wix == null) {
            throw new IllegalStateException("缺少官方 Data/Hum.wil 或 Data/Hum.WIX");
        }
        if (wil.length() <= 256 && isLfsPointer(wil)) {
            throw new IllegalStateException("Hum.wil 当前是 Git LFS 指针，不是真实图片库本体");
        }
        try (WilLibrary library = WilLibrary.open(wil, wix)) {
            JSONObject result = new JSONObject();
            result.put("wilBytes", wil.length());
            result.put("wixBytes", wix.length());
            result.put("imageCount", library.getImageCount());
            int limit = Math.min(library.getImageCount(), 512);
            for (int i = 0; i < limit; i++) {
                WilLibrary.DecodedImage image = library.getImage(i);
                if (image != null) {
                    result.put("sampleIndex", i);
                    result.put("width", image.bitmap.getWidth());
                    result.put("height", image.bitmap.getHeight());
                    result.put("offsetX", image.offsetX);
                    result.put("offsetY", image.offsetY);
                    result.put("decoded", true);
                    return result;
                }
            }
            throw new IllegalStateException("Hum.wil 前 512 个索引中没有可解码图片");
        }
    }

    private static File findChildIgnoreCase(File parent, String name) {
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) return child;
        }
        return null;
    }

    private static void walk(File root, File current, int depth,
                             JSONObject counts, JSONArray samples,
                             JSONArray pointerSamples) throws Exception {
        if (depth > MAX_DEPTH) return;
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                if (!child.getName().startsWith(".")) {
                    walk(root, child, depth + 1, counts, samples, pointerSamples);
                }
                continue;
            }
            String name = child.getName();
            int dot = name.lastIndexOf('.');
            if (dot < 0) continue;
            String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (counts.has(ext)) counts.put(ext, counts.optInt(ext) + 1);
            if (child.length() == 0) counts.put("emptyFiles", counts.optInt("emptyFiles") + 1);

            if (("wil".equals(ext) || "wix".equals(ext)) && child.length() <= 256
                    && isLfsPointer(child)) {
                counts.put("lfsPointers", counts.optInt("lfsPointers") + 1);
                if (pointerSamples.length() < MAX_SAMPLES) {
                    pointerSamples.put(relativePath(root, child));
                }
            }
            if (samples.length() < MAX_SAMPLES) {
                samples.put(relativePath(root, child) + " (" + child.length() + " bytes)");
            }
        }
    }

    private static boolean isLfsPointer(File file) {
        byte[] buffer = new byte[128];
        try (FileInputStream in = new FileInputStream(file)) {
            int length = in.read(buffer);
            if (length <= 0) return false;
            String header = new String(buffer, 0, length, StandardCharsets.UTF_8);
            return header.startsWith(LFS_PREFIX);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String relativePath(File root, File child) throws Exception {
        return root.toURI().relativize(child.toURI()).getPath();
    }
}
