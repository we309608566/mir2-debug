package com.dongyi.mir2;

import java.io.File;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Resource mapping verified against lzxsz/MIR2 GameOfMir/Client/Share.pas
 * (CUSTOMLIBFILE=0) and IntroScn.pas. These are original client assets;
 * this catalog never manufactures or substitutes images.
 */
final class LegacyAssetCatalog {
    static final boolean CUSTOM_LIBRARY_LAYOUT = false;
    static final String MAIN_LIBRARY = "Prguse.wil";
    static final String CHARACTER_SELECT_LIBRARY = "ChrSel.wil";
    static final String HUMAN_LIBRARY = "Hum.wil";

    static final int LOGIN_BACKGROUND_INDEX = 22;
    static final int GATE_FIRST_FRAME_INDEX = 23;
    static final int GATE_FRAME_COUNT = 10;
    static final int CHARACTER_SELECT_BACKGROUND_INDEX = 65;

    static final int GATE_DRAW_OFFSET_X = 252;
    static final int GATE_DRAW_OFFSET_Y = 106;
    static final int DESIGN_WIDTH = 800;
    static final int DESIGN_HEIGHT = 600;
    static final long GATE_FRAME_INTERVAL_MS = 300L;

    private LegacyAssetCatalog() { }

    static JSONObject inspect(File root) throws Exception {
        File data = ClientResourcePaths.requireChild(root, "Data");
        JSONObject result = new JSONObject();
        result.put("layout", CUSTOM_LIBRARY_LAYOUT ? "Graphics/FrmMain" : "Data");
        result.put("mainLibrary", inspectPair(data, MAIN_LIBRARY));
        result.put("characterSelectLibrary", inspectPair(data, CHARACTER_SELECT_LIBRARY));
        result.put("humanLibrary", inspectPair(data, HUMAN_LIBRARY));
        result.put("loginBackgroundIndex", LOGIN_BACKGROUND_INDEX);
        result.put("gateFirstFrameIndex", GATE_FIRST_FRAME_INDEX);
        result.put("gateFrameCount", GATE_FRAME_COUNT);
        result.put("characterSelectBackgroundIndex", CHARACTER_SELECT_BACKGROUND_INDEX);
        result.put("gateFrameIntervalMs", GATE_FRAME_INTERVAL_MS);
        result.put("gateDrawOffset", GATE_DRAW_OFFSET_X + "," + GATE_DRAW_OFFSET_Y);
        result.put("ready", pairReady(data, MAIN_LIBRARY)
                && pairReady(data, CHARACTER_SELECT_LIBRARY));
        if (result.optBoolean("ready")) {
            try {
                result.put("decodedFrames", verifyOriginalFrames(data));
                result.put("decodeVerified", true);
            } catch (Exception e) {
                result.put("decodeVerified", false);
                result.put("decodeError", e.getMessage() == null
                        ? e.getClass().getSimpleName() : e.getMessage());
            }
        } else {
            result.put("decodeVerified", false);
            result.put("decodeError", "缺少 Prguse.wil/WIX 或 ChrSel.wil/WIX，跳过原版登录素材解码");
        }
        return result;
    }

    private static JSONArray verifyOriginalFrames(File data) throws Exception {
        File wil = ClientResourcePaths.requireChild(data, CHARACTER_SELECT_LIBRARY);
        File wix = ClientResourcePaths.requireChild(data, "ChrSel.wix");
        JSONArray decoded = new JSONArray();
        try (WilLibrary library = WilLibrary.open(wil, wix, 1024)) {
            int[] required = new int[]{LOGIN_BACKGROUND_INDEX,
                    GATE_FIRST_FRAME_INDEX, GATE_FIRST_FRAME_INDEX + 1,
                    GATE_FIRST_FRAME_INDEX + 2, GATE_FIRST_FRAME_INDEX + 3,
                    GATE_FIRST_FRAME_INDEX + 4, GATE_FIRST_FRAME_INDEX + 5,
                    GATE_FIRST_FRAME_INDEX + 6, GATE_FIRST_FRAME_INDEX + 7,
                    GATE_FIRST_FRAME_INDEX + 8, GATE_FIRST_FRAME_INDEX + 9};
            for (int index : required) {
                if (index < 0 || index >= library.getImageCount()) {
                    throw new IOException("ChrSel.wil 图片索引越界：" + index
                            + "/" + library.getImageCount());
                }
                WilLibrary.DecodedImage image = library.getImage(index, true);
                if (image == null || image.bitmap == null) {
                    throw new IOException("ChrSel.wil 原版素材解码失败，索引：" + index);
                }
                JSONObject item = new JSONObject();
                item.put("index", index);
                item.put("width", image.bitmap.getWidth());
                item.put("height", image.bitmap.getHeight());
                item.put("offsetX", image.offsetX);
                item.put("offsetY", image.offsetY);
                decoded.put(item);
            }
        }
        File mainWil = ClientResourcePaths.requireChild(data, MAIN_LIBRARY);
        File mainWix = ClientResourcePaths.requireChild(data, "Prguse.wix");
        try (WilLibrary library = WilLibrary.open(mainWil, mainWix, 512)) {
            if (CHARACTER_SELECT_BACKGROUND_INDEX >= library.getImageCount()) {
                throw new IOException("Prguse.wil 角色选择背景索引越界");
            }
            WilLibrary.DecodedImage image =
                    library.getImage(CHARACTER_SELECT_BACKGROUND_INDEX, true);
            if (image == null || image.bitmap == null) {
                throw new IOException("Prguse.wil 角色选择背景解码失败，索引："
                        + CHARACTER_SELECT_BACKGROUND_INDEX);
            }
            JSONObject item = new JSONObject();
            item.put("library", MAIN_LIBRARY);
            item.put("index", CHARACTER_SELECT_BACKGROUND_INDEX);
            item.put("width", image.bitmap.getWidth());
            item.put("height", image.bitmap.getHeight());
            decoded.put(item);
        }
        return decoded;
    }

    private static JSONObject inspectPair(File data, String wilName) throws Exception {
        File wil = ClientResourcePaths.childIgnoreCase(data, wilName);
        String wixName = wilName.substring(0, wilName.lastIndexOf('.')) + ".wix";
        File wix = ClientResourcePaths.childIgnoreCase(data, wixName);
        JSONObject pair = new JSONObject();
        pair.put("wil", wil == null ? JSONObject.NULL : wil.getName());
        pair.put("wix", wix == null ? JSONObject.NULL : wix.getName());
        pair.put("wilBytes", wil == null ? 0 : wil.length());
        pair.put("wixBytes", wix == null ? 0 : wix.length());
        pair.put("present", wil != null && wix != null
                && wil.isFile() && wix.isFile() && wil.length() > 0 && wix.length() > 0);
        return pair;
    }

    private static boolean pairReady(File data, String wilName) {
        try {
            JSONObject pair = inspectPair(data, wilName);
            return pair.optBoolean("present");
        } catch (Exception ignored) {
            return false;
        }
    }
}
