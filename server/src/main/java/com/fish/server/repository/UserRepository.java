package com.fish.server.repository;

import com.fish.server.config.ServerConfig;
import com.fish.server.model.User;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户数据读取实现，数据来源为 data/users.json（JSON 数组，每项一个用户）。
 * 加载时校验：username 和 passwordHash 必填、role 必须为 USER 或 ADMIN、
 * username 必须唯一；全部校验成功后才替换当前用户数据。
 * 用户文件由服务器独占管理，客户端不能直接读取。
 */
public class UserRepository {

    private static final Gson GSON = new Gson();

    private final Path filePath;

    /** username -> 用户，加载成功后整体替换 */
    private volatile Map<String, User> usersByUsername = new ConcurrentHashMap<>();

    public UserRepository() {
        this(Paths.get(ServerConfig.USERS_FILE));
    }

    public UserRepository(Path filePath) {
        this.filePath = filePath;
    }

    /**
     * 从 data/users.json 加载全部用户。
     * 文件缺失、JSON 格式错误或校验失败时抛出 IOException，调用方终止启动。
     */
    public void load() throws IOException {
        if (!Files.isRegularFile(filePath)) {
            throw new IOException("用户文件不存在：" + filePath.toAbsolutePath());
        }

        String json = new String(Files.readAllBytes(filePath), StandardCharsets.UTF_8);
        Type listType = new TypeToken<List<User>>() {}.getType();
        List<User> loaded = GSON.fromJson(json, listType);
        if (loaded == null) {
            throw new IOException("用户文件内容为空或格式错误");
        }

        // 全部校验成功后才替换当前用户数据
        Map<String, User> checked = new ConcurrentHashMap<>();
        Set<String> seen = new HashSet<>();
        for (User user : loaded) {
            if (user == null || user.getUsername() == null || user.getUsername().trim().isEmpty()) {
                throw new IOException("存在缺少 username 的用户记录");
            }
            if (user.getPasswordHash() == null || user.getPasswordHash().trim().isEmpty()) {
                throw new IOException("用户 " + user.getUsername() + " 缺少 passwordHash");
            }
            if (!User.ROLE_USER.equals(user.getRole())
                    && !User.ROLE_ADMIN.equals(user.getRole())) {
                throw new IOException("用户 " + user.getUsername() + " 的角色必须为 USER 或 ADMIN");
            }
            String username = user.getUsername().trim();
            if (!seen.add(username)) {
                throw new IOException("用户名重复：" + username);
            }
            user.setUsername(username);
            checked.put(username, user);
        }
        usersByUsername = checked;
    }

    /**
     * 按 username 查找用户，不存在时返回 null。
     */
    public User findByUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            return null;
        }
        return usersByUsername.get(username.trim());
    }

    /**
     * 返回已加载的用户数量。
     */
    public int count() {
        return usersByUsername.size();
    }
}
