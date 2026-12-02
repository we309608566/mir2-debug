package com.dongyi.mir2;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;

/** Lazy access to the original 15 MIR2 map-object WIL libraries. */
final class ObjectLibrarySet implements Closeable {
    private static final int GROUP_COUNT = 15;
    private final File dataDirectory;
    private final WilLibrary[] libraries = new WilLibrary[GROUP_COUNT];
    private final boolean[] attempted = new boolean[GROUP_COUNT];
    private final String[] loadErrors = new String[GROUP_COUNT];
    private boolean closed;

    ObjectLibrarySet(File dataDirectory) {
        this.dataDirectory = dataDirectory;
    }

    synchronized WilLibrary.DecodedImage getImage(int group, int imageIndex) throws IOException {
        WilLibrary library = library(group);
        return library == null ? null : library.getImage(imageIndex, true);
    }

    synchronized WilLibrary.DecodedImage getCachedImage(int group, int imageIndex) {
        if (closed) return null;
        int slot = normalizeGroup(group);
        WilLibrary library = libraries[slot];
        return library == null ? null : library.getCachedImage(imageIndex, true);
    }

    synchronized String getLoadError(int group) {
        return loadErrors[normalizeGroup(group)];
    }

    private WilLibrary library(int group) throws IOException {
        if (closed) throw new IOException("对象图库集合已关闭");
        int slot = normalizeGroup(group);
        if (!attempted[slot]) {
            attempted[slot] = true;
            String stem = slot == 0 ? "Objects" : "Objects" + (slot + 1);
            File wil = findChildIgnoreCase(dataDirectory, stem + ".wil");
            File wix = findChildIgnoreCase(dataDirectory, stem + ".wix");
            if (wil == null || wix == null) {
                loadErrors[slot] = "缺少官方对象图库 " + stem + ".wil/.wix";
            } else {
                try {
                    libraries[slot] = WilLibrary.open(wil, wix, 1024);
                } catch (IOException e) {
                    loadErrors[slot] = stem + "： " + e.getMessage();
                }
            }
        }
        if (libraries[slot] == null && loadErrors[slot] != null) {
            throw new IOException(loadErrors[slot]);
        }
        return libraries[slot];
    }

    private int normalizeGroup(int group) {
        return group < 0 || group >= GROUP_COUNT ? 0 : group;
    }

    private File findChildIgnoreCase(File parent, String name) {
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) return child;
        }
        return null;
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        for (WilLibrary library : libraries) {
            if (library != null) {
                try { library.close(); } catch (IOException ignored) { }
            }
        }
    }
}
