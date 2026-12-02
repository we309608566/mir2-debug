package com.dongyi.mir2;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/**
 * Reader for the original MIR2 52-byte MAP header and 12-byte column-major cells.
 * Walkability follows the Delphi client/server: BkImg/MidImg/FrImg high bits and door state.
 */
final class MapGrid {
    private static final int HEADER_SIZE = 52;
    private static final int CELL_SIZE = 12;
    private final byte[] bytes;
    private final int width;
    private final int height;

    private MapGrid(byte[] bytes, int width, int height) {
        this.bytes = bytes;
        this.width = width;
        this.height = height;
    }

    static MapGrid load(File file) throws IOException {
        if (file == null || !file.isFile() || !file.canRead()) {
            throw new IOException("MAP 文件不存在或不可读");
        }
        byte[] data = Files.readAllBytes(file.toPath());
        if (data.length < HEADER_SIZE) throw new IOException("MAP 文件短于 52 字节文件头");
        ByteBuffer header = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int width = header.getShort(0) & 0xFFFF;
        int height = header.getShort(2) & 0xFFFF;
        long cells = (long) width * (long) height;
        long required = HEADER_SIZE + cells * CELL_SIZE;
        if (width <= 0 || height <= 0 || cells > 4_000_000L || required > data.length) {
            throw new IOException("MAP 尺寸或文件长度无效："
                    + width + "x" + height + ", bytes=" + data.length);
        }
        return new MapGrid(data, width, height);
    }

    int getWidth() { return width; }
    int getHeight() { return height; }

    int getBackgroundImage(int x, int y) { return unsignedShort(cellOffset(x, y)); }
    int getMiddleImage(int x, int y) { return unsignedShort(cellOffset(x, y) + 2); }
    int getForegroundImage(int x, int y) { return unsignedShort(cellOffset(x, y) + 4); }
    int getDoorIndex(int x, int y) { return bytes[cellOffset(x, y) + 6] & 0xFF; }
    int getDoorOffset(int x, int y) { return bytes[cellOffset(x, y) + 7] & 0xFF; }
    int getAnimationFrame(int x, int y) { return bytes[cellOffset(x, y) + 8] & 0xFF; }
    int getAnimationTick(int x, int y) { return bytes[cellOffset(x, y) + 9] & 0xFF; }
    int getArea(int x, int y) { return bytes[cellOffset(x, y) + 10] & 0xFF; }
    int getLight(int x, int y) { return bytes[cellOffset(x, y) + 11] & 0xFF; }

    private int cellOffset(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            throw new IndexOutOfBoundsException("MAP cell out of range: " + x + ", " + y);
        }
        // Delphi MAP storage is column-major: x * mapHeight + y.
        return HEADER_SIZE + (x * height + y) * CELL_SIZE;
    }

    boolean canMove(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return false;
        int offset = cellOffset(x, y);
        int bk = unsignedShort(offset);
        int mid = unsignedShort(offset + 2);
        int fr = unsignedShort(offset + 4);

        // Match the original client/server collision flags:
        // BkImg and MidImg block normal movement; FrImg marks a high wall.
        if ((bk & 0x8000) != 0 || (mid & 0x8000) != 0 || (fr & 0x8000) != 0) {
            return false;
        }

        int doorIndex = bytes[offset + 6] & 0xFF;
        int doorOffset = bytes[offset + 7] & 0xFF;
        // Door flag set + open bit clear means a closed door.
        return (doorIndex & 0x80) == 0 || (doorOffset & 0x80) != 0;
    }

    private int unsignedShort(int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8);
    }
}
