package com.fish.server.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 密码工具。
 * 密码只以 SHA-256 哈希形式保存和比对，任何地方都不出现明文密码。
 */
public class PasswordUtil {

    private PasswordUtil() {
    }

    /**
     * 计算字符串的 SHA-256 哈希，返回十六进制小写形式。
     */
    public static String sha256(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 是 JDK 内置算法，正常情况不会发生
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }

    /**
     * 校验明文密码与存储的哈希是否一致，忽略十六进制大小写。
     */
    public static boolean matches(String raw, String expectedHash) {
        if (raw == null || expectedHash == null || expectedHash.trim().isEmpty()) {
            return false;
        }
        return sha256(raw).equalsIgnoreCase(expectedHash.trim());
    }
}
