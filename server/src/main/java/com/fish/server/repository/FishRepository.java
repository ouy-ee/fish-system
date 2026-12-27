package com.fish.server.repository;

import com.fish.common.model.Fish;

import java.io.IOException;
import java.util.List;

/**
 * 鱼类数据读取接口。
 * 后续如果改用数据库，只需要替换 Repository 实现，尽量不改变 FishService 和客户端协议。
 */
public interface FishRepository {

    /**
     * 返回当前已加载的全部鱼类资料。
     */
    List<Fish> findAll();

    /**
     * 从数据源重新加载全部鱼类资料。
     * 只有全部数据读取成功后，才替换当前资料，不能读取一半就覆盖原有数据。
     *
     * @throws IOException 数据源读取或解析失败
     */
    void load() throws IOException;
}
