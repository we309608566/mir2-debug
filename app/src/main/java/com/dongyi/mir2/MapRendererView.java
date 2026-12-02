package com.dongyi.mir2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Native renderer for the original MIR2 ground, middle, object and player layers.
 * It reads only the user's original MAP/WIL/WIX resources.
 */
final class MapRendererView extends View {
    private static final int VIEW_WIDTH = 800;
    private static final int VIEW_HEIGHT = 445;
    private static final int TILE_WIDTH = 48;
    private static final int TILE_HEIGHT = 32;
    private static final int HUMAN_FRAME_COUNT = 600;
    private static final String TAG = "Mir2MapRenderer";

    private final Paint paint = new Paint();
    private final ExecutorService preloadExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean preloadQueued = new AtomicBoolean();
    private final Set<Integer> failedObjectGroups = new HashSet<>();

    private volatile MapGrid map;
    private volatile WilLibrary tiles;
    private volatile WilLibrary smallTiles;
    private volatile WilLibrary human;
    private volatile ObjectLibrarySet objects;
    private volatile int playerX;
    private volatile int playerY;
    private volatile int playerDirection = 4;
    private volatile int playerDress;
    private volatile int preloadedDirection = -1;
    private volatile int preloadedLeft = -1;
    private volatile int preloadedTop = -1;
    private volatile boolean hasAnimatedForeground;
    private volatile boolean shutdown;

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
        // Keep the default hardware-accelerated View canvas; software rendering is
        // substantially slower for the many original sprite bitmaps in a map scene.
        setContentDescription("官方传奇地图画面");
    }

    synchronized void setScene(MapGrid map, WilLibrary tiles, WilLibrary smallTiles, WilLibrary human,
                  File dataDirectory, int x, int y, int direction, int dress) {
        closeScene();
        this.map = map;
        this.tiles = tiles;
        this.smallTiles = smallTiles;
        this.human = human;
        this.objects = dataDirectory == null ? null : new ObjectLibrarySet(dataDirectory);
        this.playerX = x;
        this.playerY = y;
        this.playerDirection = clamp(direction, 0, 7);
        this.playerDress = Math.max(0, dress);
        preloadedLeft = -1;
        preloadedTop = -1;
        preloadedDirection = -1;
        hasAnimatedForeground = false;
        failedObjectGroups.clear();
        invalidate();
    }

    void setPlayerPosition(int x, int y, int direction) {
        playerX = x;
        playerY = y;
        playerDirection = clamp(direction, 0, 7);
        invalidate();
    }

    /** Decode the visible original tile, object and human frames off the UI thread. */
    synchronized void preloadVisible() throws IOException {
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

        ObjectLibrarySet currentObjects = objects;
        boolean animated = false;
        if (currentObjects != null) {
            for (int y = firstY; y <= lastY; y++) {
                for (int x = firstX; x <= lastX; x++) {
                    int image = currentMap.getForegroundImage(x, y) & 0x7FFF;
                    if (image <= 0) continue;
                    int animation = currentMap.getAnimationFrame(x, y);
                    if ((animation & 0x7F) > 0) animated = true;
                    int group = currentMap.getArea(x, y);
                    int imageIndex = objectImageIndex(currentMap, x, y, 0L);
                    int animationFrames = animation & 0x7F;
                    int doorOffset = currentMap.getDoorOffset(x, y);
                    int doorFrameOffset = ((doorOffset & 0x80) != 0)
                            ? (doorOffset & 0x7F) : 0;
                    int frameLoads = Math.max(1, animationFrames);
                    try {
                        // Decode the visible object's complete animation cycle once when it
                        // enters the viewport; frame rendering must never perform disk I/O.
                        for (int frame = 0; frame < frameLoads; frame++) {
                            currentObjects.getImage(group, imageIndex + frame);
                        }
                        if (doorFrameOffset > 0) {
                            currentObjects.getImage(group, (currentMap.getForegroundImage(x, y) & 0x7FFF)
                                    - 1 + doorFrameOffset);
                        }
                    } catch (IOException e) {
                        int reportGroup = group < 0 || group > 14 ? 0 : group;
                        if (failedObjectGroups.add(reportGroup)) {
                            Log.w(TAG, "官方 Objects 图库组 " + reportGroup + " 暂不可用：" + e.getMessage());
                        }
                    }
                }
            }
        }

        WilLibrary currentHuman = human;
        if (currentHuman != null) {
            for (int frame = 0; frame < 4; frame++) {
                currentHuman.getImage(playerDress * HUMAN_FRAME_COUNT + direction * 8 + frame, true);
            }
        }
        preloadedLeft = left;
        preloadedTop = top;
        preloadedDirection = direction;
        hasAnimatedForeground = animated;
    }

    private int objectImageIndex(MapGrid currentMap, int x, int y, long animationTick) {
        int image = currentMap.getForegroundImage(x, y) & 0x7FFF;
        if (image <= 0) return -1;
        int animation = currentMap.getAnimationFrame(x, y);
        int frameCount = animation & 0x7F;
        int frameOffset = 0;
        if (frameCount > 0) {
            int tick = currentMap.getAnimationTick(x, y);
            long cycle = (long) frameCount * (tick + 1L);
            frameOffset = (int) ((animationTick % cycle) / (tick + 1L));
        }
        int doorIndex = currentMap.getDoorIndex(x, y);
        int doorOffset = currentMap.getDoorOffset(x, y);
        if ((doorOffset & 0x80) != 0 && (doorIndex & 0x7F) > 0) {
            frameOffset += doorOffset & 0x7F;
        }
        return image - 1 + frameOffset;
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

    private void scheduleAnimatedPreload() {
        if (shutdown || !preloadQueued.compareAndSet(false, true)) return;
        preloadExecutor.execute(() -> {
            try {
                preloadVisible();
            } catch (Exception e) {
                Log.w(TAG, "动画帧预载失败：" + e.getMessage());
            } finally {
                preloadQueued.set(false);
                postInvalidate();
            }
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(android.graphics.Color.BLACK);
        MapGrid currentMap = map;
        WilLibrary currentTiles = tiles;
        WilLibrary currentSmallTiles = smallTiles;
        if (currentMap == null || currentTiles == null || currentSmallTiles == null) return;

        long animationTick = SystemClock.uptimeMillis() / 50L;

        // Keep the original 48x32 pixel scale and the classic 800x445 map viewport.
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

        // Original PlayScn.DrawTileMap: opaque base tiles on even map cells.
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                if ((x & 1) != 0 || (y & 1) != 0) continue;
                int image = currentMap.getBackgroundImage(x, y) & 0x7FFF;
                if (image <= 0) continue;
                WilLibrary.DecodedImage decoded = currentTiles.getCachedImage(image - 1, false);
                if (decoded == null) continue;
                canvas.drawBitmap(decoded.bitmap, mapScreenX(x, left), mapScreenY(y, top), paint);
            }
        }

        // Original PlayScn.DrawTileMap: transparent middle tiles.
        for (int y = firstY; y <= lastY; y++) {
            for (int x = firstX; x <= lastX; x++) {
                int image = currentMap.getMiddleImage(x, y);
                if (image <= 0) continue;
                WilLibrary.DecodedImage decoded = currentSmallTiles.getCachedImage(image - 1, true);
                if (decoded == null) continue;
                canvas.drawBitmap(decoded.bitmap, mapScreenX(x, left), mapScreenY(y, top), paint);
            }
        }

        ObjectLibrarySet currentObjects = objects;
        // Original PlayScn first object pass: 48x32 objects are drawn before tall objects.
        if (currentObjects != null) {
            for (int y = firstY; y <= lastY; y++) {
                for (int x = firstX; x <= lastX; x++) {
                    int image = currentMap.getForegroundImage(x, y) & 0x7FFF;
                    if (image <= 0) continue;
                    int group = currentMap.getArea(x, y);
                    int index = objectImageIndex(currentMap, x, y, animationTick);
                    WilLibrary.DecodedImage decoded = currentObjects.getCachedImage(group, index);
                    if (decoded == null || decoded.bitmap.getWidth() != TILE_WIDTH
                            || decoded.bitmap.getHeight() != TILE_HEIGHT) continue;
                    canvas.drawBitmap(decoded.bitmap, mapScreenX(x, left), mapScreenY(y, top), paint);
                }
            }
        }

        // Original PlayScn second object pass: tall/blended objects, then actors in Y order.
        boolean playerDrawn = false;
        WilLibrary currentHuman = human;
        for (int y = firstY; y <= lastY; y++) {
            if (currentObjects != null) {
                for (int x = firstX; x <= lastX; x++) {
                    int image = currentMap.getForegroundImage(x, y) & 0x7FFF;
                    if (image <= 0) continue;
                    int group = currentMap.getArea(x, y);
                    int index = objectImageIndex(currentMap, x, y, animationTick);
                    WilLibrary.DecodedImage decoded = currentObjects.getCachedImage(group, index);
                    if (decoded == null) continue;
                    boolean blend = (currentMap.getAnimationFrame(x, y) & 0x80) != 0;
                    if (blend) {
                        canvas.drawBitmap(decoded.bitmap,
                                mapScreenX(x, left) + decoded.offsetX - 2,
                                mapScreenY(y, top) + decoded.offsetY - 68, paint);
                    } else if (decoded.bitmap.getWidth() != TILE_WIDTH
                            || decoded.bitmap.getHeight() != TILE_HEIGHT) {
                        float drawY = mapScreenY(y, top) + TILE_HEIGHT - decoded.bitmap.getHeight();
                        canvas.drawBitmap(decoded.bitmap, mapScreenX(x, left), drawY, paint);
                    }
                }
            }

            if (y == playerY) {
                drawPlayer(canvas, currentHuman, left, top, animationTick);
                playerDrawn = true;
            }
        }
        if (!playerDrawn) drawPlayer(canvas, currentHuman, left, top, animationTick);

        if (currentHuman != null || hasAnimatedForeground) postInvalidateDelayed(50);
        canvas.restore();
    }

    private float mapScreenX(int x, int left) {
        // Delphi PlayScn: defx = -UNITX*2 + AAX + 14 - shiftX; AAX = 16.
        return (x - left) * (float) TILE_WIDTH - 66f;
    }

    private float mapScreenY(int y, int top) {
        // Delphi PlayScn: defy = -UNITY*2 - shiftY; actor/map row origin is defy - UNITY.
        return (y - top - 3) * (float) TILE_HEIGHT;
    }

    private void drawPlayer(Canvas canvas, WilLibrary currentHuman,
                            int left, int top, long animationTick) {
        if (currentHuman == null) return;
        int frame = (int) ((SystemClock.uptimeMillis() / 200L) % 4L);
        int imageIndex = playerDress * HUMAN_FRAME_COUNT + playerDirection * 8 + frame;
        WilLibrary.DecodedImage body = currentHuman.getCachedImage(imageIndex, true);
        if (body != null) {
            canvas.drawBitmap(body.bitmap,
                    mapScreenX(playerX, left) + body.offsetX,
                    mapScreenY(playerY, top) + body.offsetY, paint);
        }
    }

    synchronized void closeScene() {
        ObjectLibrarySet current = objects;
        objects = null;
        if (current != null) current.close();
    }

    void shutdown() {
        shutdown = true;
        preloadExecutor.shutdownNow();
        closeScene();
    }
}
