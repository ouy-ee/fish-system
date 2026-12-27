package com.fish.server.repository;

import com.fish.common.model.Fish;
import com.fish.server.config.ServerConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 基于文本文件的鱼类数据读取实现。
 * 文件格式：id|nameCn|scientificName|family|habitat|maxLengthCm|sourceRef|description
 * 第一行为表头，每行八个字段，maxLengthCm 为空时解析为 null。
 */
public class FishFileRepository implements FishRepository {

    private final Path filePath;

    /** 当前已加载的鱼类资料，load 成功后整体替换；所有访问方法加锁保证线程安全 */
    private List<Fish> fishes = new ArrayList<>();

    public FishFileRepository() {
        this(Paths.get(ServerConfig.DATA_FILE));
    }

    public FishFileRepository(Path filePath) {
        this.filePath = filePath;
    }

    @Override
    public synchronized List<Fish> findAll() {
        return new ArrayList<>(fishes);
    }

    @Override
    public synchronized void load() throws IOException {
        List<Fish> loaded = new ArrayList<>();

        try (BufferedReader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                // 第一行是表头
                if (firstLine) {
                    firstLine = false;
                    continue;
                }
                // 跳过空行
                if (line.isBlank()) {
                    continue;
                }
                loaded.add(parseFish(line));
            }
        }

        // id 必须唯一
        Set<String> ids = new HashSet<>();
        for (Fish fish : loaded) {
            if (!ids.add(fish.getId())) {
                throw new IOException("鱼类 id 重复：" + fish.getId());
            }
        }

        // 数据全部读取成功后，才能替换当前资料
        fishes = loaded;
    }

    @Override
    public synchronized boolean existsById(String id) {
        return findIndex(id) >= 0;
    }

    @Override
    public synchronized void add(Fish fish) {
        fishes.add(fish);
    }

    @Override
    public synchronized boolean update(Fish fish) {
        int index = findIndex(fish.getId());
        if (index < 0) {
            return false;
        }
        fishes.set(index, fish);
        return true;
    }

    @Override
    public synchronized boolean deleteById(String id) {
        int index = findIndex(id);
        if (index < 0) {
            return false;
        }
        fishes.remove(index);
        return true;
    }

    /**
     * 按 id 查找资料在列表中的位置，不存在返回 -1。
     */
    private int findIndex(String id) {
        if (id == null) {
            return -1;
        }
        for (int i = 0; i < fishes.size(); i++) {
            if (id.equals(fishes.get(i).getId())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 将一行文本解析为 Fish，每行必须包含八个字段。
     * split 使用 -1 保留空字段。
     */
    private Fish parseFish(String line) throws IOException {
        String[] fields = line.split("\\|", -1);
        if (fields.length != 8) {
            throw new IOException("字段数量不正确（应为 8 个，实际 " + fields.length + " 个）：" + line);
        }

        Fish fish = new Fish();
        fish.setId(fields[0]);
        fish.setNameCn(fields[1]);
        fish.setScientificName(fields[2]);
        fish.setFamily(fields[3]);
        fish.setHabitat(fields[4]);

        // maxLengthCm 为空时保存为 null
        Double maxLengthCm = null;
        if (!fields[5].isBlank()) {
            try {
                maxLengthCm = Double.parseDouble(fields[5]);
            } catch (NumberFormatException e) {
                throw new IOException("体长格式错误：" + line, e);
            }
        }
        fish.setMaxLengthCm(maxLengthCm);

        fish.setSourceRef(fields[6]);
        fish.setDescription(fields[7]);
        return fish;
    }
}
