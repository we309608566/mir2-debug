package com.dongyi.mir2;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.LruCache;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Lazy decoder for the original MIR2 WIL/WIX 8-bit image library.
 *
 * The file layout follows the Delphi client's WIL.pas/wmUtil.pas:
 * short-string header, 256-entry RGBQUAD palette, WIX offset table,
 * four signed 16-bit image fields, then bottom-up 8-bit pixels.
 */
final class WilLibrary implements Closeable {
    private static final int SHORT_HEADER_SIZE = 56;
    private static final int FULL_HEADER_SIZE = 60;
    private static final int PALETTE_BYTES = 256 * 4;
    private static final int MAX_DIMENSION = 4096;
    private static final long MAX_PIXELS = 4_194_304L;

    static final class DecodedImage {
        final Bitmap bitmap;
        final int offsetX;
        final int offsetY;

        DecodedImage(Bitmap bitmap, int offsetX, int offsetY) {
            this.bitmap = bitmap;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }
    }

    private final RandomAccessFile wil;
    private final long[] offsets;
    private final long[] recordEnds;
    private final int[] palette;
    private final int imageInfoSize;
    private final int imageCount;
    private final LruCache<Integer, DecodedImage> cache;
    private boolean closed;

    static WilLibrary open(File wilFile, File wixFile) throws IOException {
        return open(wilFile, wixFile, 8 * 1024);
    }

    static WilLibrary open(File wilFile, File wixFile, int cacheKilobytes) throws IOException {
        return new WilLibrary(wilFile, wixFile, cacheKilobytes);
    }

    private WilLibrary(File wilFile, File wixFile, int cacheKilobytes) throws IOException {
        if (cacheKilobytes < 256 || cacheKilobytes > 16 * 1024) {
            throw new IOException("WIL 缓存预算无效：" + cacheKilobytes + " KB");
        }
        if (wilFile == null || !wilFile.isFile() || !wilFile.canRead()) {
            throw new IOException("WIL 文件不存在或不可读");
        }
        if (wixFile == null || !wixFile.isFile() || !wixFile.canRead()) {
            throw new IOException("WIX 索引文件不存在或不可读");
        }

        wil = new RandomAccessFile(wilFile, "r");
        boolean success = false;
        try {
            if (wil.length() < SHORT_HEADER_SIZE + PALETTE_BYTES) {
                throw new IOException("WIL 文件长度不足");
            }
            byte[] header = new byte[FULL_HEADER_SIZE];
            wil.seek(0);
            wil.readFully(header);
            int titleLength = header[0] & 0xFF;
            if (titleLength > 40) throw new IOException("WIL 标题字段无效");

            imageCount = readIntLE(header, 44);
            int versionFlag = readIntLE(header, 56);
            boolean shortVersion = versionFlag == 0;
            int headerSize = shortVersion ? SHORT_HEADER_SIZE : FULL_HEADER_SIZE;
            imageInfoSize = shortVersion ? 8 : 12;
            if (imageCount <= 0 || imageCount > 1_000_000) {
                throw new IOException("WIL 图片数量无效：" + imageCount);
            }
            if (wil.length() < headerSize + PALETTE_BYTES) {
                throw new IOException("WIL 调色板区域不完整");
            }

            byte[] paletteBytes = new byte[PALETTE_BYTES];
            wil.seek(headerSize);
            wil.readFully(paletteBytes);
            palette = new int[256];
            for (int i = 0; i < 256; i++) {
                int b = paletteBytes[i * 4] & 0xFF;
                int g = paletteBytes[i * 4 + 1] & 0xFF;
                int r = paletteBytes[i * 4 + 2] & 0xFF;
                palette[i] = Color.rgb(r, g, b);
            }

            byte[] wixHeader = new byte[shortVersion ? 48 : 52];
            try (RandomAccessFile wix = new RandomAccessFile(wixFile, "r")) {
                if (wix.length() < wixHeader.length) throw new IOException("WIX 文件头不完整");
                wix.readFully(wixHeader);
                int wixTitleLength = wixHeader[0] & 0xFF;
                if (wixTitleLength > 40) throw new IOException("WIX 标题字段无效");
                String wixTitle = new String(wixHeader, 1, wixTitleLength, StandardCharsets.US_ASCII);
                if (!wixTitle.startsWith("#INDX")) throw new IOException("WIX 文件标识不匹配");
                int indexCount = readIntLE(wixHeader, 44);
                if (indexCount != imageCount) {
                    throw new IOException("WIL/WIX 图片数量不一致：WIL="
                            + imageCount + "，WIX=" + indexCount);
                }
                long expectedLength = (long) wixHeader.length + (long) indexCount * 4L;
                if (expectedLength > wix.length()) {
                    throw new IOException("WIX 索引表被截断");
                }
                offsets = new long[indexCount];
                recordEnds = new long[indexCount];
                byte[] value = new byte[4];
                long previousOffset = 0;
                for (int i = 0; i < indexCount; i++) {
                    wix.readFully(value);
                    long offset = readUnsignedIntLE(value, 0);
                    if (offset != 0 && (offset < headerSize + PALETTE_BYTES
                            || offset > wil.length() - imageInfoSize)) {
                        throw new IOException("WIX 图片偏移越界，索引=" + i + "，偏移=" + offset);
                    }
                    if (offset != 0 && offset < previousOffset) {
                        throw new IOException("WIX 图片偏移顺序异常，索引=" + i);
                    }
                    if (offset != 0) previousOffset = offset;
                    offsets[i] = offset;
                }
            }

            // Precompute each record's exclusive upper bound once. This avoids
            // scanning the remaining WIX table for every decoded sprite.
            long lastOffset = -1L;
            long nextGreaterOffset = wil.length();
            for (int i = offsets.length - 1; i >= 0; i--) {
                long currentOffset = offsets[i];
                if (currentOffset == 0L) continue;
                if (lastOffset >= 0L && currentOffset < lastOffset) {
                    nextGreaterOffset = lastOffset;
                }
                recordEnds[i] = nextGreaterOffset;
                lastOffset = currentOffset;
            }

            cache = new LruCache<Integer, DecodedImage>(cacheKilobytes) {
                @Override protected int sizeOf(Integer key, DecodedImage value) {
                    return Math.max(1, value.bitmap.getByteCount() / 1024);
                }
            };
            success = true;
        } finally {
            if (!success) wil.close();
        }
    }

    int getImageCount() { return imageCount; }

    synchronized DecodedImage getImage(int index) throws IOException {
        return getImage(index, true);
    }

    synchronized DecodedImage getImage(int index, boolean transparentZero) throws IOException {
        if (closed) throw new IOException("WIL 图片库已关闭");
        if (index < 0 || index >= offsets.length) return null;
        int cacheKey = (index << 1) | (transparentZero ? 1 : 0);
        DecodedImage cached = cache.get(cacheKey);
        if (cached != null) return cached;
        long offset = offsets[index];
        if (offset == 0) return null;

        wil.seek(offset);
        byte[] info = new byte[imageInfoSize];
        wil.readFully(info);
        int width = readShortLE(info, 0);
        int height = readShortLE(info, 2);
        int drawX = readShortLE(info, 4);
        int drawY = readShortLE(info, 6);
        long pixelCount = (long) width * height;
        if (width == 0 || height == 0) return null; // Original libraries may contain empty frames.
        if (width < 0 || height < 0 || width > MAX_DIMENSION
                || height > MAX_DIMENSION || pixelCount > MAX_PIXELS) {
            throw new IOException("WIL 图片尺寸无效，索引=" + index + "，尺寸=" + width + "x" + height);
        }

        long recordEnd = recordEnds[index];
        // Match the original Delphi wmUtil.WidthBytes(width):
        // (((width * 8) + 31) / 32) * 4. WIL.pas uses this aligned
        // DirectDraw path by default (g_boUseDIBSurface defaults to FALSE).
        int rowStride = (((width * 8) + 31) / 32) * 4;
        long pixelBytes = (long) rowStride * height;
        if (pixelBytes > recordEnd - wil.getFilePointer()) {
            throw new IOException("WIL 图片像素数据被截断，索引=" + index);
        }
        byte[] pixels = new byte[(int) pixelBytes];
        wil.readFully(pixels);
        int[] argb = new int[(int) pixelCount];
        for (int y = 0; y < height; y++) {
            int sourceRow = (height - 1 - y) * rowStride;
            int targetRow = y * width;
            for (int x = 0; x < width; x++) {
                int colorIndex = pixels[sourceRow + x] & 0xFF;
                argb[targetRow + x] = colorIndex == 0 && transparentZero
                        ? Color.TRANSPARENT : (0xFF000000 | (palette[colorIndex] & 0x00FFFFFF));
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
        DecodedImage decoded = new DecodedImage(bitmap, drawX, drawY);
        cache.put(cacheKey, decoded);
        return decoded;
    }

    synchronized DecodedImage getCachedImage(int index, boolean transparentZero) {
        if (closed || index < 0 || index >= offsets.length) return null;
        int cacheKey = (index << 1) | (transparentZero ? 1 : 0);
        return cache.get(cacheKey);
    }

    private static int readIntLE(byte[] data, int offset) {
        return (int) readUnsignedIntLE(data, offset);
    }

    private static long readUnsignedIntLE(byte[] data, int offset) {
        return (data[offset] & 0xFFL)
                | ((data[offset + 1] & 0xFFL) << 8)
                | ((data[offset + 2] & 0xFFL) << 16)
                | ((data[offset + 3] & 0xFFL) << 24);
    }

    private static int readShortLE(byte[] data, int offset) {
        return (short) ((data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8));
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        cache.evictAll();
        wil.close();
    }
}
