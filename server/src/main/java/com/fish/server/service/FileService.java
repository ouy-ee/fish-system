package com.fish.server.service;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.Fish;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.repository.FileFormatException;
import com.fish.server.repository.FishFileRepository;
import com.fish.server.util.FileNameValidator;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 服务器文件操作服务。
 * 负责打开、保存、另存为、备份、恢复和导出数据文件，
 * 管理当前工作文件路径和未保存状态。
 *
 * 所有文件操作都以服务器为准：先读入内存校验、成功后才替换工作数据；
 * 保存采用先写临时文件再替换目标文件的原子策略，失败时不产生半截文件。
 * 文件操作与 FishService 的增删改共享 repository 锁，保证数据与状态一致。
 */
public class FileService {

    /** 导出范围：导出当前查询结果（数据由客户端提供） */
    public static final String SCOPE_CURRENT_RESULT = "CURRENT_RESULT";
    /** 导出范围：导出服务器全部资料 */
    public static final String SCOPE_ALL_DATA = "ALL_DATA";

    private static final DateTimeFormatter BACKUP_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final FishFileRepository repository;
    private final Path dataDir;
    private final Path backupDir;
    private final Path exportDir;

    /** 当前工作文件名（相对 data 目录），打开、保存或另存为成功后更新 */
    private String currentFileName = "fish_real.txt";

    /** 未保存状态：CRUD 或恢复后为 true，保存成功后才清除 */
    private volatile boolean dirty = false;

    public FileService(FishFileRepository repository) {
        this.repository = repository;
        this.dataDir = Paths.get(ServerConfig.DATA_DIR);
        this.backupDir = Paths.get(ServerConfig.BACKUP_DIR);
        this.exportDir = Paths.get(ServerConfig.EXPORT_DIR);
    }

    /**
     * 创建 data、backup、export 目录。目录创建失败时服务器不能启动。
     */
    public void init() throws IOException {
        Files.createDirectories(dataDir);
        Files.createDirectories(backupDir);
        Files.createDirectories(exportDir);
    }

    public String getCurrentFileName() {
        return currentFileName;
    }

    public boolean isDirty() {
        return dirty;
    }

    /**
     * 标记有未保存修改。由 FishService 在增删改成功后调用，
     * 恢复成功后也会标记，等待用户确认保存。
     */
    public void markDirty() {
        dirty = true;
    }

    /**
     * 打开 data 目录下的数据文件。
     * 文件全部校验成功后才替换当前工作数据，失败时保留原数据。
     */
    public Response<?> open(String fileName, String operator) {
        String error = FileNameValidator.validate(fileName);
        if (error != null) {
            ServerLogger.warn("打开文件请求参数错误 operator=" + operator + " 原因：" + error);
            OperationLogService.log(operator, "OPEN", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, error, null);
        }

        Path target = dataDir.resolve(fileName);
        if (!Files.isRegularFile(target)) {
            ServerLogger.warn("打开文件不存在 operator=" + operator + " fileName=" + fileName);
            OperationLogService.log(operator, "OPEN", fileName, "FAILED");
            return new Response<>(ServerConfig.NOT_FOUND, "文件不存在", null);
        }

        synchronized (repository) {
            try {
                // 全部读取并校验成功后才替换当前工作数据
                List<Fish> loaded = repository.readFile(target);
                repository.replaceAll(loaded);
                currentFileName = fileName;
                dirty = false;
                DataVersionService.getInstance().recordChange(operator);
                ServerLogger.info("打开文件成功 operator=" + operator + " fileName=" + fileName + " 共 " + loaded.size() + " 条");
                OperationLogService.log(operator, "OPEN", fileName, "SUCCESS");
                return new Response<>(SystemConstants.SUCCESS, "打开文件成功", new FileData(fileName, loaded.size()));
            } catch (FileFormatException e) {
                // 格式错误：原工作数据保持不变，返回明确提示
                ServerLogger.warn("打开文件格式错误 operator=" + operator + " fileName=" + fileName + " 异常：" + e.getMessage());
                OperationLogService.log(operator, "OPEN", fileName, "FAILED");
                return new Response<>(ServerConfig.BAD_REQUEST, "文件格式错误", null);
            } catch (IOException e) {
                ServerLogger.error("打开文件失败 operator=" + operator + " fileName=" + fileName, e);
                OperationLogService.log(operator, "OPEN", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "文件读取失败", null);
            }
        }
    }

    /**
     * 保存当前完整工作数据到 data 目录下的指定文件。
     * 先写临时文件再替换目标文件；只有写入成功后才清除未保存状态。
     */
    public Response<?> save(String fileName, String operator) {
        String error = FileNameValidator.validate(fileName);
        if (error != null) {
            ServerLogger.warn("保存请求参数错误 operator=" + operator + " 原因：" + error);
            OperationLogService.log(operator, "SAVE", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, error, null);
        }

        Path target = dataDir.resolve(fileName);
        synchronized (repository) {
            List<Fish> snapshot = repository.findAll();
            try {
                atomicWrite(target, snapshot);
                currentFileName = fileName;
                dirty = false;
                ServerLogger.info("保存成功 operator=" + operator + " fileName=" + fileName + " 共 " + snapshot.size() + " 条");
                OperationLogService.log(operator, "SAVE", fileName, "SUCCESS");
                return new Response<>(SystemConstants.SUCCESS, "保存成功", new FileData(fileName, snapshot.size()));
            } catch (IOException e) {
                // 保存失败：保留原文件、内存数据和未保存标记
                ServerLogger.error("保存失败 operator=" + operator + " fileName=" + fileName, e);
                OperationLogService.log(operator, "SAVE", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "保存失败", null);
            }
        }
    }

    /**
     * 将当前完整工作数据另存为 data 目录下的新文件。
     * 成功后当前工作文件路径切换为新文件；不能覆盖正在编辑的当前工作文件。
     */
    public Response<?> saveAs(String fileName, String operator) {
        String error = FileNameValidator.validate(fileName);
        if (error != null) {
            ServerLogger.warn("另存为请求参数错误 operator=" + operator + " 原因：" + error);
            OperationLogService.log(operator, "SAVE_AS", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, error, null);
        }

        Path target = dataDir.resolve(fileName);
        synchronized (repository) {
            // 覆盖当前工作文件需要二次确认，本阶段协议没有确认参数，直接拒绝
            if (fileName.equals(currentFileName)) {
                ServerLogger.warn("另存为目标与当前工作文件相同 operator=" + operator + " fileName=" + fileName);
                OperationLogService.log(operator, "SAVE_AS", fileName, "FAILED");
                return new Response<>(ServerConfig.CONFLICT, "另存为目标与当前工作文件相同，请使用 SAVE", null);
            }

            List<Fish> snapshot = repository.findAll();
            try {
                atomicWrite(target, snapshot);
                currentFileName = fileName;
                dirty = false;
                ServerLogger.info("另存为成功 operator=" + operator + " fileName=" + fileName + " 共 " + snapshot.size() + " 条");
                OperationLogService.log(operator, "SAVE_AS", fileName, "SUCCESS");
                return new Response<>(SystemConstants.SUCCESS, "另存为成功", new FileData(fileName, snapshot.size()));
            } catch (IOException e) {
                // 另存为失败：当前工作文件路径不变
                ServerLogger.error("另存为失败 operator=" + operator + " fileName=" + fileName, e);
                OperationLogService.log(operator, "SAVE_AS", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "另存为失败", null);
            }
        }
    }

    /**
     * 备份当前完整工作数据到 data/backup/ 目录。
     * 自动生成带时间的文件名；备份成功后不清除未保存状态。
     */
    public Response<?> backup(String operator) {
        synchronized (repository) {
            List<Fish> snapshot = repository.findAll();
            String fileName = generateBackupFileName();
            try {
                repository.writeFile(backupDir.resolve(fileName), snapshot);
                ServerLogger.info("备份成功 operator=" + operator + " fileName=" + fileName + " 共 " + snapshot.size() + " 条");
                OperationLogService.log(operator, "BACKUP", fileName, "SUCCESS");
                return new Response<>(SystemConstants.SUCCESS, "备份成功", new BackupData(fileName));
            } catch (IOException e) {
                ServerLogger.error("备份失败 operator=" + operator, e);
                OperationLogService.log(operator, "BACKUP", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "备份失败", null);
            }
        }
    }

    /**
     * 从 data/backup/ 目录的备份文件恢复数据。
     * 恢复前先完整校验文件，校验成功后才替换当前工作数据；
     * 恢复只替换内存数据并标记未保存，用户确认后执行 SAVE 才写入主文件。
     */
    public Response<?> restore(String fileName, String operator) {
        String error = FileNameValidator.validate(fileName);
        if (error != null) {
            ServerLogger.warn("恢复请求参数错误 operator=" + operator + " 原因：" + error);
            OperationLogService.log(operator, "RESTORE", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, error, null);
        }

        Path target = backupDir.resolve(fileName);
        if (!Files.isRegularFile(target)) {
            ServerLogger.warn("备份文件不存在 operator=" + operator + " fileName=" + fileName);
            OperationLogService.log(operator, "RESTORE", fileName, "FAILED");
            return new Response<>(ServerConfig.NOT_FOUND, "备份文件不存在", null);
        }

        synchronized (repository) {
            try {
                // 校验成功后才替换当前工作数据，失败时原数据保持不变
                List<Fish> loaded = repository.readFile(target);
                repository.replaceAll(loaded);
                dirty = true;
                DataVersionService.getInstance().recordChange(operator);
                ServerLogger.info("恢复成功 operator=" + operator + " fileName=" + fileName + " 共 " + loaded.size()
                        + " 条，恢复结果尚未保存，请确认后执行 SAVE");
                OperationLogService.log(operator, "RESTORE", fileName, "SUCCESS");
                return new Response<>(SystemConstants.SUCCESS, "恢复成功", new FileData(fileName, loaded.size()));
            } catch (FileFormatException e) {
                ServerLogger.warn("恢复文件格式错误 operator=" + operator + " fileName=" + fileName + " 异常：" + e.getMessage());
                OperationLogService.log(operator, "RESTORE", fileName, "FAILED");
                return new Response<>(ServerConfig.BAD_REQUEST, "文件格式错误", null);
            } catch (IOException e) {
                ServerLogger.error("恢复失败 operator=" + operator + " fileName=" + fileName, e);
                OperationLogService.log(operator, "RESTORE", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "恢复失败", null);
            }
        }
    }

    /**
     * 导出数据到 data/export/ 目录。
     * CURRENT_RESULT 导出客户端提供的查询结果；ALL_DATA 导出服务器当前完整数据。
     * 导出成功后不清除未保存状态。
     * 无论成功、参数错误还是写入失败都返回完整响应，不让客户端无限等待。
     */
    public Response<?> export(String scope, String fileName, List<Fish> fishList, String operator) {
        String error = FileNameValidator.validate(fileName);
        if (error != null) {
            ServerLogger.warn("导出请求参数错误 operator=" + operator + " 原因：" + error);
            OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, error, null);
        }
        if (scope == null || scope.trim().isEmpty()
                || (!SCOPE_CURRENT_RESULT.equals(scope.trim()) && !SCOPE_ALL_DATA.equals(scope.trim()))) {
            ServerLogger.warn("导出范围错误 operator=" + operator + " scope=" + scope);
            OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "导出范围必须为 CURRENT_RESULT 或 ALL_DATA", null);
        }
        scope = scope.trim();

        Path target = exportDir.resolve(fileName);
        synchronized (repository) {
            // 导出文件不能覆盖当前正在编辑的主数据文件
            if (target.normalize().equals(dataDir.resolve(currentFileName).normalize())) {
                ServerLogger.warn("导出文件不能覆盖当前工作文件 operator=" + operator + " fileName=" + fileName);
                OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
                return new Response<>(ServerConfig.CONFLICT, "导出文件不能覆盖当前工作文件", null);
            }

            List<Fish> toExport;
            if (SCOPE_CURRENT_RESULT.equals(scope)) {
                // 当前查询结果由客户端提供，服务器逐条校验后再导出
                if (fishList == null || fishList.isEmpty()) {
                    ServerLogger.warn("导出当前结果为空 operator=" + operator);
                    OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
                    return new Response<>(ServerConfig.BAD_REQUEST, "当前查询结果为空，请先查询再导出", null);
                }
                for (Fish fish : fishList) {
                    String fishError = FishValidator.validate(fish);
                    if (fishError != null) {
                        ServerLogger.warn("导出数据格式错误 operator=" + operator + " 原因：" + fishError);
                        OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
                        return new Response<>(ServerConfig.BAD_REQUEST, "导出数据格式错误：" + fishError, null);
                    }
                }
                toExport = fishList;
            } else {
                // 全部资料必须使用服务器当前完整数据
                toExport = repository.findAll();
            }

            try {
                // 导出目录在运行期间被删除时自动重建
                Files.createDirectories(exportDir);
                atomicWrite(target, toExport);
                ServerLogger.info("EXPORT success operator=" + operator + " scope=" + scope
                        + " file=" + fileName + " count=" + toExport.size());
                OperationLogService.log(operator, "EXPORT", fileName, "SUCCESS");
                String relativePath = ServerConfig.EXPORT_DIR + "/" + fileName;
                return new Response<>(SystemConstants.SUCCESS, "导出成功",
                        new ExportData(scope, fileName, toExport.size(), relativePath));
            } catch (IOException e) {
                ServerLogger.error("EXPORT failed operator=" + operator + " file=" + fileName, e);
                OperationLogService.log(operator, "EXPORT", fileName, "FAILED");
                return new Response<>(SystemConstants.ERROR, "导出失败：文件写入失败", null);
            }
        }
    }

    /**
     * 原子保存：先写入临时文件，写入成功后再替换目标文件，失败时清理临时文件。
     * 保证不产生半截文件，失败时原目标文件保持不变。
     */
    private void atomicWrite(Path target, List<Fish> fishes) throws IOException {
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            repository.writeFile(temp, fishes);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                // 文件系统不支持原子移动时退化为普通替换
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * 生成备份文件名 fish_yyyyMMdd_HHmmss.txt，同一秒内重复备份时追加序号。
     */
    private String generateBackupFileName() {
        String base = "fish_" + BACKUP_TIME_FORMAT.format(LocalDateTime.now());
        String name = base + ".txt";
        int seq = 1;
        while (Files.exists(backupDir.resolve(name))) {
            name = base + "_" + seq + ".txt";
            seq++;
        }
        return name;
    }

    /**
     * 文件操作成功响应数据：文件名和记录数。
     */
    private static class FileData {
        private final String fileName;
        private final int recordCount;

        FileData(String fileName, int recordCount) {
            this.fileName = fileName;
            this.recordCount = recordCount;
        }
    }

    /**
     * 备份成功响应数据：备份文件名。
     */
    private static class BackupData {
        private final String fileName;

        BackupData(String fileName) {
            this.fileName = fileName;
        }
    }

    /**
     * 导出成功响应数据：范围、文件名、记录数和相对路径。
     * 字段顺序与协议文档保持一致：scope、fileName、recordCount、relativePath。
     */
    private static class ExportData {
        private final String scope;
        private final String fileName;
        private final int recordCount;
        private final String relativePath;

        ExportData(String scope, String fileName, int recordCount, String relativePath) {
            this.scope = scope;
            this.fileName = fileName;
            this.recordCount = recordCount;
            this.relativePath = relativePath;
        }
    }
}
