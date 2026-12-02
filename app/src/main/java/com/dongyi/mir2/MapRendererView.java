package com.dongyi.mir2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.os.SystemClock;
import android.view.View;

import java.io.IOException;

/**
 * First native renderer pass for the official MIR2 ground and middle tile layers.
 * It uses only the original Tiles.wil and SmTiles.wil libraries.
 */
final class MapRendererView extends View {
    private static final int VIEW_WIDTH = 800;
    private static final int VIEW_HEIGHT = 445;
    private static final int TILE_WIDTH = 48;
    private static final int TILE_HEIGHT = 32;

    private final Paint paint = new Paint();
    private volatile MapGrid map;
    private volatile WilLibrary tiles;
    private volatile WilLibrary smallTiles;
    private volatile WilLibrary human;
    private volatile int playerX;
    private volatile int playerY;
    private volatile int playerDirection = 4;
    private volatile int playerDress;
    private volatile int preloadedDirection = -1;
    private volatile int preloadedLeft = -1;
    private volatile int preloadedTop = -1;

    MapRendererView(Context context) {
        super(context);
        init();
    }

    MapRendererView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setDither(false);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setContentDescription("官方传奇地图画面");
    }

    void setScene(MapGrid map, WilLibrary tiles, WilLibrary smallTiles, WilLibrary human,
                  int x, int y, int direction, int dress) {
        this.map = map;
        this.tiles = tiles;
        this.smallTiles = smallTiles;
        this.human = human;
        this.playerX = x;
        this.playerY = y;
        this.playerDirection = clamp(direction, 0, 7);
        this.playerDress = Math.max(0, dress);
        preloadedLeft = -1;
        preloadedTop = -1;
        preloadedDirection = -1;
        invalidate();
    }

    void setPlayerPosition(int x, int y, int direction) {
        playerX = x;
        playerY = y;
        playerDirection = clamp(direction, 0, 7);
        invalidate();
    }

    /** Decode the visible official tile set off the UI thread before drawing. */
    void preloadVisible() throws IOException {
        MapGrid currentMap = map;
        WilLibrary currentTiles = tiles;
        WilLibrary currentSmallTiles = smallTiles;
        if (currentMap == null || currentTiles == null || currentSmallTiles == null) return;

        int left = cameraLeft(currentMap, playerX);
        int top = cameraTop(currentMap, playerY);
        int direction = playerDirection;
        if (left == preloadedLeft && top == preloadedTop
                && direction == preloadedDirection) return;
        int firstX = Math.max(0, left - 2);
        int lastX = Math.min(currentMap.getWidth() - 1, left + 19);
        int firstY = Math.max(0, top - 1);
        int lastY = Math.min(currentMap.getHeight() - 1, top + 18);

        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                if ((x & 1) == 0 && (y & 1) == 0) {
                    int image = currentMap.getBackgroundImage(x, y) & 0x7FFF;
                    if (image > 0) currentTiles.getImage(image - 1, false);
                }
            }
        }
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                int image = currentMap.getMiddleImage(x, y);
                if (image > 0) currentSmallTiles.getImage(image - 1, true);
            }
        }
        WilLibrary currentHuman = human;
        if (currentHuman != null) {
            for (int frame = 0; frame < 4; frame++) {
                currentHuman.getImage(playerDress * 600 + direction * 8 + frame, true);
            }
        }
        preloadedLeft = left;
        preloadedTop = top;
        preloadedDirection = direction;
    }

    private int cameraLeft(MapGrid currentMap, int x) {
        return clamp(x - 9, 0, Math.max(0, currentMap.getWidth() - 19));
    }

    private int cameraTop(MapGrid currentMap, int y) {
        return clamp(y - 9, 0, Math.max(0, currentMap.getHeight() - 18));
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(android.graphics.Color.BLACK);
        MapGrid currentMap = map;
        WilLibrary currentTiles = tiles;
        WilLibrary currentSmallTiles = smallTiles;
        if (currentMap == null || currentTiles == null || currentSmallTiles == null) return;

        // Keep the original 48x32 tile pixel scale; wide phone screens crop
        // the vertical map viewport instead of stretching the official artwork.
        float scale = getWidth() / (float) VIEW_WIDTH;
        if (scale <= 0f) return;
        float visibleHeight = getHeight() / scale;
        float cropY = (VIEW_HEIGHT - visibleHeight) / 2f;
        canvas.save();
        canvas.scale(scale, scale);
        canvas.translate(0f, -cropY);

        int left = cameraLeft(currentMap, playerX);
        int top = cameraTop(currentMap, playerY);
        int firstX = Math.max(0, left - 2);
        int lastX = Math.min(currentMap.getWidth() - 1, left + 19);
        int firstY = Math.max(0, top - 1);
        int lastY = Math.min(currentMap.getHeight() - 1, top + 18);

        // Original PlayScn.DrawTileMap: opaque base tiles, only on even map cells.
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                if ((x & 1) != 0 || (y & 1) != 0) continue;
                int image = currentMap.getBackgroundImage(x, y) & 0x7FFF;
                if (image <= 0) continue;
                WilLibrary.DecodedImage decoded = currentTiles.getCachedImage(image - 1, false);
                if (decoded == null) continue;
                float dx = (x - left) * TILE_WIDTH - 66;
                float dy = (y - top - 3) * TILE_HEIGHT;
                canvas.drawBitmap(decoded.bitmap, dx, dy, paint);
            }
        }

        // Original PlayScn.DrawTileMap: transparent middle tiles above the ground.
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                int image = currentMap.getMiddleImage(x, y);
                if (image <= 0) continue;
                WilLibrary.DecodedImage decoded = currentSmallTiles.getCachedImage(image - 1, true);
                if (decoded == null) continue;
                float dx = (x - left) * TILE_WIDTH - 66;
                float dy = (y - top - 3) * TILE_HEIGHT;
                canvas.drawBitmap(decoded.bitmap, dx, dy, paint);
            }
        }
        WilLibrary currentHuman = human;
        if (currentHuman != null) {
            int frame = (int) ((SystemClock.uptimeMillis() / 200L) % 4L);
            int imageIndex = playerDress * 600 + playerDirection * 8 + frame;
            WilLibrary.DecodedImage body = currentHuman.getCachedImage(imageIndex, true);
            if (body != null) {
                float dx = (playerX - left) * TILE_WIDTH - 66 + body.offsetX;
                float dy = (playerY - top - 3) * TILE_HEIGHT + body.offsetY;
                canvas.drawBitmap(body.bitmap, dx, dy, paint);
            }
            postInvalidateDelayed(50);
        }
        canvas.restore();
    }
}
