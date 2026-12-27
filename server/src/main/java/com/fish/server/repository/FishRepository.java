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
     * 返回当前已加载的全部鱼类资料（副本，调用方修改不影响内部数据）。
     */
    List<Fish> findAll();

    /**
     * 从数据源重新加载全部鱼类资料。
     * 只有全部数据读取成功后，才替换当前资料，不能读取一半就覆盖原有数据。
     *
     * @throws IOException 数据源读取或解析失败
     */
    void load() throws IOException;

    /**
     * 用一份已校验的数据整体替换当前工作数据。
     * 用于打开文件和恢复备份：只有新数据校验成功后，调用方才可以调用本方法。
     */
    void replaceAll(List<Fish> fishes);

    /**
     * 判断 id 是否存在。
     */
    boolean existsById(String id);

    /**
     * 新增一条鱼类资料到当前工作数据。
     * 调用方必须在同一临界区内先确认 id 不重复。
     */
    void add(Fish fish);

    /**
     * 按 id 替换一条已有资料。id 只用于定位，不会被修改。
     *
     * @return true 表示替换成功，false 表示 id 不存在
     */
    boolean update(Fish fish);

    /**
     * 按 id 删除一条资料。
     *
     * @return true 表示删除成功，false 表示 id 不存在
     */
    boolean deleteById(String id);
}
