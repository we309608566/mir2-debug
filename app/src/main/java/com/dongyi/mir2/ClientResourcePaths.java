package com.dongyi.mir2;

import java.io.File;
import java.io.IOException;

/** Single authoritative location for the user's original client resources. */
final class ClientResourcePaths {
    static final String ROOT_PATH = "/storage/emulated/0/mir2";
    private ClientResourcePaths() { }

    static File root() { return new File(ROOT_PATH); }

    static File requireRoot() throws IOException {
        File root = root();
        if (!root.isDirectory()) {
            throw new IOException("官方客户端资源根目录不存在：" + ROOT_PATH
                    + "；请确认手机内部存储根目录下存在 mir2 文件夹");
        }
        if (!root.canRead()) {
            throw new IOException("官方客户端资源根目录不可读：" + ROOT_PATH
                    + "；请授予应用‘管理所有文件’权限");
        }
        return root;
    }

    static File childIgnoreCase(File parent, String name) {
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) return child;
        }
        return null;
    }

    static File requireChild(File parent, String name) throws IOException {
        File child = childIgnoreCase(parent, name);
        if (child == null) throw new IOException("资源文件或目录缺失："
                + (parent == null ? ROOT_PATH : parent.getAbsolutePath()) + "/" + name);
        return child;
    }
}
