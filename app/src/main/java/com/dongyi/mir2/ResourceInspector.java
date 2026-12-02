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
        File root = new File(Environment.getExternalStorageDirectory(), "mir2");
        JSONObject report = new JSONObject();
        report.put("path", root.getAbsolutePath());
        report.put("exists", root.isDirectory());
        report.put("readable", root.canRead());
        report.put("Data", new File(root, "Data").isDirectory());
        report.put("Map", new File(root, "Map").isDirectory());
        report.put("Graphics", new File(root, "Graphics").isDirectory());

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
