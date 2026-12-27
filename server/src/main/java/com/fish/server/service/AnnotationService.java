package com.fish.server.service;

import com.fish.common.constant.SystemConstants;
import com.fish.common.model.Annotation;
import com.fish.common.protocol.Response;
import com.fish.server.config.ServerConfig;
import com.fish.server.repository.FishRepository;
import com.fish.server.util.OperationLogService;
import com.fish.server.util.ServerLogger;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 鱼类批注服务。
 * 批注按 fishId 关联保存在服务器内存中，多客户端并发添加时线程安全。
 * 添加前校验 fishId 存在和 content 非空，并记录操作日志。
 */
public class AnnotationService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final FishRepository repository;

    /** fishId -> 该鱼类的批注列表，读多写少使用 CopyOnWriteArrayList */
    private final ConcurrentHashMap<String, List<Annotation>> annotationsByFish = new ConcurrentHashMap<>();

    public AnnotationService(FishRepository repository) {
        this.repository = repository;
    }

    /**
     * 为指定鱼类添加一条批注。
     * 校验 fishId 必须存在、content 不能为空；createdAt 为空时由服务器生成。
     * 成功后返回该鱼类全部批注。
     */
    public Response<?> addAnnotation(String fishId, String nickname, String content, String createdAt, String operator) {
        fishId = normalize(fishId);
        if (fishId == null) {
            OperationLogService.log(operator, "ANNOTATION", null, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "鱼类编号不能为空", null);
        }
        if (!repository.existsById(fishId)) {
            ServerLogger.warn("添加批注鱼类不存在 operator=" + operator + " fishId=" + fishId);
            OperationLogService.log(operator, "ANNOTATION", fishId, "FAILED");
            return new Response<>(ServerConfig.NOT_FOUND, "鱼类资料不存在", null);
        }
        content = normalize(content);
        if (content == null) {
            ServerLogger.warn("添加批注内容为空 operator=" + operator + " fishId=" + fishId);
            OperationLogService.log(operator, "ANNOTATION", fishId, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "批注内容不能为空", null);
        }
        nickname = normalize(nickname);
        if (nickname == null) {
            OperationLogService.log(operator, "ANNOTATION", fishId, "FAILED");
            return new Response<>(ServerConfig.BAD_REQUEST, "作者不能为空", null);
        }
        if (createdAt == null || createdAt.trim().isEmpty()) {
            createdAt = TIME_FORMAT.format(LocalDateTime.now());
        }

        Annotation annotation = new Annotation();
        annotation.setFishId(fishId);
        annotation.setNickname(nickname);
        annotation.setContent(content);
        annotation.setCreatedAt(createdAt.trim());

        // 按 fishId 保存，不同鱼类的批注互不混合
        annotationsByFish.computeIfAbsent(fishId, key -> new CopyOnWriteArrayList<>()).add(annotation);

        ServerLogger.info("添加批注成功 operator=" + operator + " fishId=" + fishId + " nickname=" + nickname);
        OperationLogService.log(operator, "ANNOTATION", fishId, "SUCCESS");
        return listResponse(fishId);
    }

    /**
     * 查询指定鱼类的全部批注。
     * fishId 不存在时返回 404，保证批注只关联存在的鱼类资料。
     */
    public Response<?> listAnnotations(String fishId, String operator) {
        fishId = normalize(fishId);
        if (fishId == null) {
            return new Response<>(ServerConfig.BAD_REQUEST, "鱼类编号不能为空", null);
        }
        if (!repository.existsById(fishId)) {
            ServerLogger.warn("查询批注鱼类不存在 operator=" + operator + " fishId=" + fishId);
            return new Response<>(ServerConfig.NOT_FOUND, "鱼类资料不存在", null);
        }
        return listResponse(fishId);
    }

    /**
     * 组装批注查询响应：data 包含 fishId 和该鱼类的全部批注。
     */
    private Response<?> listResponse(String fishId) {
        List<Annotation> annotations = annotationsByFish.getOrDefault(fishId, List.of());
        return new Response<>(SystemConstants.SUCCESS, "批注操作成功", new AnnotationData(fishId, annotations));
    }

    /**
     * 批注响应数据：鱼类编号和批注列表。
     */
    private static class AnnotationData {
        private final String fishId;
        private final List<Annotation> annotations;

        AnnotationData(String fishId, List<Annotation> annotations) {
            this.fishId = fishId;
            this.annotations = new ArrayList<>(annotations);
        }
    }

    /**
     * 去除首尾空白，空字符串返回 null。
     */
    private String normalize(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
