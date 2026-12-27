package com.fish.server.repository;

import com.fish.common.model.Fish;
import com.fish.server.config.ServerConfig;

import java.io.BufferedReader;
import java.io.BufferedWriter;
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

    /** 数据文件标准表头，写入文件时使用 */
    private static final String HEADER = "id|nameCn|scientificName|family|habitat|maxLengthCm|sourceRef|description";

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
        // 数据全部读取成功后，才替换当前资料
        fishes = readFile(filePath);
    }

    @Override
    public synchronized void replaceAll(List<Fish> fishes) {
        this.fishes = new ArrayList<>(fishes);
    }

    /**
     * 读取并校验指定数据文件，返回解析出的鱼类列表，不修改当前工作数据。
     * 校验规则：每行八个字段、id 非空、id 唯一、maxLengthCm 为空或合法数字。
     * 校验失败时抛出 FileFormatException，IO 读取失败时抛出 IOException。
     */
    public List<Fish> readFile(Path path) throws IOException {
        List<Fish> loaded = new ArrayList<>();

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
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

        // id 必须非空且唯一
        Set<String> ids = new HashSet<>();
        for (Fish fish : loaded) {
            if (!ids.add(fish.getId())) {
                throw new FileFormatException("鱼类 id 重复：" + fish.getId());
            }
        }

        return loaded;
    }

    /**
     * 将鱼类列表写入指定文件，使用 UTF-8 编码和标准八列格式。
     * 写入失败抛 IOException，由调用方负责原子替换等策略。
     */
    public void writeFile(Path path, List<Fish> fishes) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(HEADER);
            writer.newLine();
            for (Fish fish : fishes) {
                writer.write(toLine(fish));
                writer.newLine();
            }
        }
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
    private Fish parseFish(String line) throws FileFormatException {
        String[] fields = line.split("\\|", -1);
        if (fields.length != 8) {
            throw new FileFormatException("字段数量不正确（应为 8 个，实际 " + fields.length + " 个）：" + line);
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
                throw new FileFormatException("体长格式错误：" + line, e);
            }
        }
        fish.setMaxLengthCm(maxLengthCm);

        fish.setSourceRef(fields[6]);
        fish.setDescription(fields[7]);

        // id 不能为空
        if (fish.getId() == null || fish.getId().isBlank()) {
            throw new FileFormatException("鱼类 id 不能为空：" + line);
        }
        return fish;
    }

    /**
     * 将 Fish 转为一行八列文本，空字段输出为空字符串。
     */
    private String toLine(Fish fish) {
        return join(fish.getId(), fish.getNameCn(), fish.getScientificName(), fish.getFamily(),
                fish.getHabitat(), fish.getMaxLengthCm() == null ? "" : String.valueOf(fish.getMaxLengthCm()),
                fish.getSourceRef(), fish.getDescription());
    }

    private String join(String... fields) {
        return String.join("|", java.util.Arrays.stream(fields).map(f -> f == null ? "" : f).toArray(String[]::new));
    }
}
