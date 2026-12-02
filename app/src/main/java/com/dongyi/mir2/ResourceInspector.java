package com.dongyi.mir2;

import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Locale;

final class ResourceInspector {
    private static final int MAX_DEPTH = 5;
    private static final int MAX_SAMPLES = 20;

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
        counts.put("wil", 0);
        counts.put("wix", 0);
        counts.put("map", 0);
        counts.put("dat", 0);
        counts.put("idx", 0);
        JSONArray samples = new JSONArray();
        if (root.isDirectory() && root.canRead()) {
            walk(root, root, 0, counts, samples);
        }
        report.put("counts", counts);
        report.put("samples", samples);
        report.put("scanDepth", MAX_DEPTH);
        return report;
    }

    private static void walk(File root, File current, int depth,
                             JSONObject counts, JSONArray samples) throws Exception {
        if (depth > MAX_DEPTH) return;
        File[] children = current.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                if (!child.getName().startsWith(".")) {
                    walk(root, child, depth + 1, counts, samples);
                }
                continue;
            }
            String name = child.getName();
            int dot = name.lastIndexOf('.');
            if (dot < 0) continue;
            String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (!counts.has(ext)) continue;
            counts.put(ext, counts.optInt(ext) + 1);
            if (samples.length() < MAX_SAMPLES) {
                String relative = root.toURI().relativize(child.toURI()).getPath();
                samples.put(relative + " (" + child.length() + " bytes)");
            }
        }
    }
}
