package com.dongyi.mir2;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public final class LegacyAssetCatalogTest {
    @Test
    public void matchesDefaultDelphiClientLibraryLayout() {
        assertFalse(LegacyAssetCatalog.CUSTOM_LIBRARY_LAYOUT);
        assertEquals("Prguse.wil", LegacyAssetCatalog.MAIN_LIBRARY);
        assertEquals("ChrSel.wil", LegacyAssetCatalog.CHARACTER_SELECT_LIBRARY);
        assertEquals("Hum.wil", LegacyAssetCatalog.HUMAN_LIBRARY);
    }

    @Test
    public void gateFramesUseOriginalIndicesTimingAndDesignOffset() {
        assertEquals(22, LegacyAssetCatalog.LOGIN_BACKGROUND_INDEX);
        assertEquals(23, LegacyAssetCatalog.GATE_FIRST_FRAME_INDEX);
        assertEquals(10, LegacyAssetCatalog.GATE_FRAME_COUNT);
        assertEquals(300L, LegacyAssetCatalog.GATE_FRAME_INTERVAL_MS);
        assertEquals(252, LegacyAssetCatalog.GATE_DRAW_OFFSET_X);
        assertEquals(106, LegacyAssetCatalog.GATE_DRAW_OFFSET_Y);
    }

    @Test
    public void characterSelectUsesOriginalMainLibraryBackground() {
        assertEquals(65, LegacyAssetCatalog.CHARACTER_SELECT_BACKGROUND_INDEX);
    }
}
