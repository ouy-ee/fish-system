package com.fish.client.util;

import javax.swing.ImageIcon;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * 按服务器返回的受控相对路径加载鱼类图片。
 *
 * <p>docs/API.md 约定：GET_DETAIL 响应附带 imagePath（例如 images/F0001.jpg），
 * 图片不存在时为 null；客户端不得传入任意绝对路径。本工具只接受位于 images 目录内的
 * 安全相对路径，或在未提供 imagePath 时按安全 fishId 拼接受控路径。
 * 图片不存在、格式不支持或读取失败时返回 null，由界面显示“暂无图片或图片加载失败”，
 * 不影响其他字段显示，也不会导致客户端崩溃。</p>
 */
public final class ImageLoader {

    public static final String PLACEHOLDER = "暂无图片或图片加载失败";
    public static final String UNSUPPORTED_FORMAT = "图片格式不支持";
    private static final String IMAGE_DIR = "images";
    private static final String EXTENSION = ".jpg";
    private static final String SAFE_FILE_NAME = "[A-Za-z0-9_-]+\\.(?i:jpg|jpeg|png|gif|bmp)";

    private static final List<Path> BASE_DIRS = List.of(
            Path.of("."),
            Path.of(".."),
            Path.of("client"),
            Path.of(System.getProperty("user.dir", ".")));

    private ImageLoader() {
    }

    /** 校验 fishId 并返回受控相对路径 images/{id}.jpg；非法 id 返回 null。 */
    public static String imagePath(String fishId) {
        String id = fishId == null ? "" : fishId.trim();
        if (!id.matches("[A-Za-z0-9_-]+")) {
            return null;
        }
        return IMAGE_DIR + "/" + id + EXTENSION;
    }

    /**
     * 校验服务器返回的 imagePath 是否为位于 images 目录内的安全相对路径。
     *
     * <p>拒绝绝对路径、盘符、路径穿越（..）以及 images 目录以外的路径。</p>
     */
    public static boolean isSafeRelativeImagePath(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return false;
        }
        String normalized = imagePath.trim().replace('\\', '/');
        if (normalized.startsWith("/") || normalized.contains(":") || normalized.contains("..")) {
            return false;
        }
        String prefix = IMAGE_DIR + "/";
        if (!normalized.startsWith(prefix)) {
            return false;
        }
        String fileName = normalized.substring(prefix.length());
        return fileName.matches(SAFE_FILE_NAME);
    }

    /** 加载服务器返回的受控图片路径；路径不安全、图片缺失或加载失败时返回 null。 */
    public static ImageIcon loadByPath(String imagePath, int maxWidth, int maxHeight) {
        if (!isSafeRelativeImagePath(imagePath)) {
            return null;
        }
        return loadRelative(imagePath.trim().replace('\\', '/'), maxWidth, maxHeight);
    }

    /** 加载服务器返回的受控图片路径（默认尺寸）。 */
    public static ImageIcon loadByPath(String imagePath) {
        return loadByPath(imagePath, 320, 240);
    }

    /**
     * 按安全 fishId 加载图片：images/{id}.jpg。
     * 仅在服务器未提供 imagePath（例如 QUERY 结果列表）时作为受控兜底。
     */
    public static ImageIcon load(String fishId, int maxWidth, int maxHeight) {
        String relative = imagePath(fishId);
        if (relative == null) {
            return null;
        }
        return loadRelative(relative, maxWidth, maxHeight);
    }

    /** 加载默认尺寸图片，用于详情或对比展示。 */
    public static ImageIcon load(String fishId) {
        return load(fishId, 320, 240);
    }

    private static ImageIcon loadRelative(String relative, int maxWidth, int maxHeight) {
        Path image = resolveImage(relative);
        if (image == null) {
            return null;
        }
        try {
            BufferedImage source = ImageIO.read(image.toFile());
            if (source == null) {
                return null;
            }
            Image scaled = scale(source, maxWidth, maxHeight);
            return new ImageIcon(scaled);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Path resolveImage(String relative) {
        for (Path base : BASE_DIRS) {
            Path baseAbs = base.toAbsolutePath().normalize();
            Path imageDir = baseAbs.resolve(IMAGE_DIR).normalize();
            Path candidate = baseAbs.resolve(relative).normalize();
            if (!candidate.startsWith(imageDir)) {
                continue;
            }
            if (Files.isRegularFile(candidate) && Files.isReadable(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static Image scale(BufferedImage source, int maxWidth, int maxHeight) {
        if (maxWidth <= 0 || maxHeight <= 0) {
            return source;
        }
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= maxWidth && height <= maxHeight) {
            return source;
        }
        double ratio = Math.min((double) maxWidth / width, (double) maxHeight / height);
        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));
        return source.getScaledInstance(targetWidth, targetHeight, Image.SCALE_SMOOTH);
    }
}
