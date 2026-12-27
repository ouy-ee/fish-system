package com.fish.server.util;

import com.fish.server.config.ServerConfig;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 图片路径工具。
 * 服务器根据 fishId 生成受控相对路径 images/{id}.jpg，
 * 客户端不能传入任意路径，生成的路径保证位于 images 目录内。
 */
public class ImagePathUtil {

    private ImagePathUtil() {
    }

    /**
     * 根据 fishId 生成受控图片相对路径，例如 F0001 -> images/F0001.jpg。
     * fishId 为空或包含路径穿越字符时返回 null。
     */
    public static String getImagePath(String fishId) {
        if (fishId == null || fishId.trim().isEmpty()) {
            return null;
        }
        fishId = fishId.trim();
        if (fishId.contains("/") || fishId.contains("\\") || fishId.contains("..") || fishId.contains(":")) {
            return null;
        }
        return ServerConfig.IMAGE_DIR + "/" + fishId + ".jpg";
    }

    /**
     * 判断指定鱼类的图片文件是否存在。
     */
    public static boolean exists(String fishId) {
        String path = getImagePath(fishId);
        if (path == null) {
            return false;
        }
        Path imagePath = Paths.get(path).normalize();
        // 规范化后必须仍然位于 images 目录内
        Path imageDir = Paths.get(ServerConfig.IMAGE_DIR).normalize();
        if (!imagePath.startsWith(imageDir)) {
            return false;
        }
        return Files.isRegularFile(imagePath);
    }
}
