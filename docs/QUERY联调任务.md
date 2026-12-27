# QUERY 接口联调任务

## 1. 文档目的

本文档用于指导项目第二阶段开发：在 CONNECT 联调通过后，完成鱼类数据读取、查询接口和客户端列表展示。

本阶段目标是：

~~~text
服务器读取 fish_real.txt
→ 客户端发送 QUERY
→ 服务器执行查询
→ 返回 Fish 列表
→ 客户端使用 JTable 展示结果
~~~

本阶段暂不实现新增、修改、删除、保存、聊天和批注。

## 2. 开始前的前置条件

开始前必须确认：

- CONNECT 接口已经通过验收。
- 客户端可以连接服务器。
- common、server 和 client 都可以正常编译。
- common 中的 Fish、Request、Response、MessageType 可以正常使用。
- docs/API.md 已包含 QUERY 的请求和响应格式。
- 双方使用同一份 data/fish_real.txt。
- 后端使用 feature/server-dev 分支。
- 前端使用 feature/client-dev 分支。

## 3. QUERY 协议

### 3.1 客户端请求

~~~json
{
  "type": "QUERY",
  "data": {
    "keyword": "鲷",
    "family": "",
    "habitat": "",
    "sortField": "maxLengthCm",
    "sortOrder": "ASC"
  }
}
~~~

字段说明：

| 字段 | 类型 | 说明 |
|---|---|---|
| keyword | String | 匹配中文名、学名或描述；空字符串表示不限制 |
| family | String | 所属科；空字符串表示不限制 |
| habitat | String | 生境；空字符串表示不限制 |
| sortField | String | 排序字段，当前阶段可以支持 maxLengthCm |
| sortOrder | String | ASC 表示升序，DESC 表示降序 |

### 3.2 查询成功响应

~~~json
{
  "code": 200,
  "message": "查询成功",
  "data": [
    {
      "id": "F0002",
      "nameCn": "真鲷",
      "scientificName": "Pagrus major",
      "family": "鲷科",
      "habitat": "礁区",
      "maxLengthCm": 100.0,
      "sourceRef": "https://example.com",
      "description": "鱼类描述"
    }
  ]
}
~~~

### 3.3 没有结果

~~~json
{
  "code": 200,
  "message": "没有符合条件的记录",
  "data": []
}
~~~

没有结果属于正常查询结果，不属于服务器错误。

### 3.4 查询参数错误

~~~json
{
  "code": 400,
  "message": "查询参数错误",
  "data": null
}
~~~

## 4. 后端任务

### 4.1 建议创建或完善的文件

在 server/src/main/java/com/fish/server/ 下完善：

~~~text
com/fish/server/
├── ServerApplication.java
├── network/
│   └── ClientHandler.java
├── service/
│   └── FishService.java
├── repository/
│   ├── FishRepository.java
│   └── FishFileRepository.java
└── util/
    └── ServerLogger.java
~~~

如果 common 中还没有查询条件类，可以增加：

~~~text
common/src/main/java/com/fish/common/
└── model/
    └── QueryCondition.java
~~~

是否增加 QueryCondition，应由前后端共同确认。不能让前端和后端分别定义两套查询字段。

### 4.2 读取鱼类文件

服务器启动时读取：

~~~text
data/fish_real.txt
~~~

文件格式：

~~~text
id|nameCn|scientificName|family|habitat|maxLengthCm|sourceRef|description
~~~

解析要求：

- 使用 UTF-8。
- 第一行作为表头读取。
- 每条数据必须解析为八个字段。
- 使用 split("\\|", -1) 保留空字段。
- maxLengthCm 为空时保存为 null。
- id 必须唯一。
- 文件读取失败时记录日志并给出明确错误。
- 数据全部读取成功后，才能替换服务器当前资料。
- 不能读取一半就覆盖原有工作数据。

解析示例：

~~~java
String[] fields = line.split("\\|", -1);

String id = fields[0];
String nameCn = fields[1];
String scientificName = fields[2];
String family = fields[3];
String habitat = fields[4];

Double maxLengthCm = fields[5].isBlank()
        ? null
        : Double.parseDouble(fields[5]);

String sourceRef = fields[6];
String description = fields[7];
~~~

### 4.3 FishRepository

FishRepository 负责定义数据读取接口，例如：

~~~java
public interface FishRepository {
    List<Fish> findAll();
    void load() throws IOException;
}
~~~

本阶段可以先实现文件版本：

~~~text
FishFileRepository
~~~

后续如果改用数据库，只需要替换 Repository 实现，尽量不改变 FishService 和客户端协议。

### 4.4 FishService

FishService 负责：

- 保存服务器当前的鱼类资料。
- 返回全部鱼类。
- 根据 QueryCondition 过滤数据。
- 对查询结果排序。
- 保证查询过程不会修改原始工作数据。
- 处理空值和非法查询参数。

建议查询步骤：

~~~text
获取完整工作数据
→ 根据 keyword 过滤
→ 根据 family 过滤
→ 根据 habitat 过滤
→ 按 sortField 和 sortOrder 排序
→ 返回新的结果列表
~~~

### 4.5 查询规则

keyword 查询范围：

- nameCn
- scientificName
- description

查询时建议不区分大小写。中文匹配按照包含关系处理。

多个条件同时填写时使用 AND：

~~~text
keyword 条件满足
且 family 条件满足
且 habitat 条件满足
~~~

排序规则：

- maxLengthCm 按数值排序。
- ASC 表示从小到大。
- DESC 表示从大到小。
- maxLengthCm 为空的记录始终放在最后。
- 查询结果排序不能改变服务器原始列表顺序。

### 4.6 ClientHandler 增加 QUERY

ClientHandler 在 CONNECT 之后增加 QUERY 分支：

~~~text
读取一行 JSON
→ 解析 Request
→ 判断 type
→ type 为 QUERY
→ 解析 keyword、family、habitat、sortField、sortOrder
→ 调用 FishService
→ 返回 Response<List<Fish>>
~~~

异常要求：

- 参数错误返回 code 400。
- 查询过程中发生服务器异常时记录日志。
- 不把 Java 堆栈发送给客户端。
- 查询失败不能导致服务器线程退出后无法继续服务其他客户端。

## 5. 前端任务

### 5.1 建议创建或完善的文件

在 client/src/main/java/com/fish/client/ 下完善：

~~~text
com/fish/client/
├── network/
│   └── SocketClient.java
├── service/
│   └── ClientFishService.java
├── ui/
│   ├── MainFrame.java
│   ├── panel/
│   │   ├── FishListPanel.java
│   │   └── FishQueryPanel.java
│   └── model/
│       └── FishTableModel.java
└── util/
    └── DialogUtil.java
~~~

如果不单独创建 FishQueryPanel，可以将查询条件放到 FishListPanel，但查询逻辑不能直接堆积在 MainFrame 中。

### 5.2 查询界面

至少包含：

- 关键词输入框
- 所属科输入框或下拉框
- 生境输入框或下拉框
- 排序字段选择框
- 升序或降序选择框
- 查询按钮
- 清空按钮
- 鱼类结果表格
- 当前结果数量显示
- 查询状态提示

建议布局：

~~~text
关键词：[              ] 所属科：[        ] 生境：[        ]
排序字段：[最大体长] 顺序：[升序] [查询] [清空]

查询结果：共 10 条

编号 | 中文名 | 学名 | 所属科 | 生境 | 最大体长
------------------------------------------------
F0001| 大黄鱼 | ...  | ...    | ...  | 80.0
~~~

### 5.3 FishTableModel

JTable 使用 FishTableModel 显示查询结果。

建议显示列：

| 列 | 字段 |
|---|---|
| 1 | id |
| 2 | nameCn |
| 3 | scientificName |
| 4 | family |
| 5 | habitat |
| 6 | maxLengthCm |

sourceRef 和 description 可以在后续详情功能中显示，本阶段可以不放入表格。

要求：

- 不要在客户端重新定义 Fish。
- FishTableModel 直接使用 common.Fish。
- 查询成功后替换表格数据。
- 查询结果为空时清空表格并显示提示。
- maxLengthCm 为空时显示为空或“未知”，不能显示异常文本。

### 5.4 查询线程

查询按钮监听器不能直接阻塞 Swing 主线程。

推荐流程：

~~~text
点击查询
→ 读取界面条件
→ 禁用查询按钮
→ 后台线程发送 QUERY
→ 读取服务器响应
→ SwingUtilities.invokeLater 更新 JTable
→ 恢复查询按钮
~~~

收到结果后使用 SwingUtilities.invokeLater：

~~~java
SwingUtilities.invokeLater(() -> {
    tableModel.setFishList(resultList);
    resultCountLabel.setText("共 " + resultList.size() + " 条");
    queryButton.setEnabled(true);
});
~~~

服务器未连接时：

- 不发送请求。
- 提示“请先连接服务器”。
- 界面保持可操作。

## 6. 前后端分工

| 角色 | 本阶段负责内容 | 完成标志 |
|---|---|---|
| 后端 | 文件读取、FishRepository、FishService、QUERY 处理 | 能返回正确的 Fish 列表 |
| 前端 | 查询界面、SocketClient 查询方法、FishTableModel | 能发送条件并显示 JTable |
| 共同 | 核对字段、请求格式、排序和查询结果 | 查询验收标准全部通过 |

## 7. 实施顺序

### 后端顺序

1. 将 fish_real.txt 放入 data 目录。
2. 实现文件读取和 Fish 解析。
3. 启动服务器时加载数据。
4. 实现 FishRepository。
5. 实现 FishService.findAll。
6. 实现 keyword、family、habitat 过滤。
7. 实现 maxLengthCm 排序。
8. 在 ClientHandler 中增加 QUERY。
9. 使用测试客户端验证请求和响应。
10. 检查空体长、空结果和错误参数。

### 前端顺序

1. 在 MainFrame 中增加查询区域。
2. 创建或完善 FishListPanel。
3. 创建 FishTableModel。
4. 在 SocketClient 中增加 query 方法。
5. 组装 QUERY 请求。
6. 使用后台线程发送请求。
7. 使用 invokeLater 更新 JTable。
8. 增加空结果和未连接提示。
9. 测试升序、降序和组合条件。

### 联调顺序

~~~text
启动服务器
→ 服务器加载 fish_real.txt
→ 启动客户端并连接
→ 不填写条件查询全部
→ 输入关键词查询
→ 输入所属科查询
→ 输入生境查询
→ 组合条件查询
→ 测试升序和降序
→ 测试空结果
~~~

## 8. 验收标准

| 编号 | 验收内容 | 通过标准 | 状态 |
|---|---|---|---|
| QUERY-001 | 读取数据 | 服务器能正确读取 fish_real.txt | [ ] |
| QUERY-002 | 八字段解析 | 每条资料可以正确解析为八个字段 | [ ] |
| QUERY-003 | 空体长 | F0009、F0010 等空体长记录不会导致崩溃 | [ ] |
| QUERY-004 | 查询全部 | 空条件可以返回全部鱼类 | [ ] |
| QUERY-005 | 关键词查询 | 可以按中文名、学名或描述查询 | [ ] |
| QUERY-006 | 所属科查询 | 可以按 family 查询 | [ ] |
| QUERY-007 | 生境查询 | 可以按 habitat 查询 | [ ] |
| QUERY-008 | 组合查询 | 多个条件同时填写时使用 AND | [ ] |
| QUERY-009 | 升序排序 | 体长升序正确，空值在最后 | [ ] |
| QUERY-010 | 降序排序 | 体长降序正确，空值在最后 | [ ] |
| QUERY-011 | 空结果 | 无匹配数据时显示空结果提示 | [ ] |
| QUERY-012 | 表格展示 | 客户端 JTable 正确显示主要字段 | [ ] |
| QUERY-013 | 未连接处理 | 未连接服务器时提示先连接 | [ ] |
| QUERY-014 | 网络线程 | 查询时窗口不卡死 | [ ] |
| QUERY-015 | 异常处理 | 服务器异常有日志，客户端有中文提示 | [ ] |

## 9. Git 提交和合并

### 后端提交

在 feature/server-dev 分支执行：

~~~powershell
git add server common docs/API.md docs/QUERY联调任务.md
git commit -m "feat: 完成 QUERY 服务端查询"
git push
~~~

### 前端提交

在 feature/client-dev 分支执行：

~~~powershell
git add client common docs/API.md docs/QUERY联调任务.md
git commit -m "feat: 完成 QUERY 客户端查询界面"
git push
~~~

### 合并和联调

1. 后端分支合并到 develop。
2. 前端分支合并到 develop。
3. 两人都拉取最新 develop。
4. 在 develop 分支完成 QUERY 联调。
5. 验收标准全部通过后，再进入第三阶段增删改功能。

~~~powershell
git checkout develop
git pull origin develop
~~~

注意：

- common 或 API 文档有变更时，双方必须同步拉取。
- 如果一方修改了 Fish 字段，必须先通知另一方。
- 不要在没有联调的情况下直接合并到 main。

## 10. 问题排查顺序

1. 检查 data/fish_real.txt 是否存在。
2. 检查服务器当前工作目录是否正确。
3. 检查文件是否使用 UTF-8 编码。
4. 检查每行是否确实包含八个字段。
5. 检查 split 是否使用 -1 保留空字段。
6. 检查 maxLengthCm 空值是否转换为 null。
7. 检查客户端和服务器的 QUERY 字段名是否一致。
8. 检查 type 是否为 QUERY。
9. 检查返回的 data 是否为数组。
10. 检查 JTable 是否在 Swing 事件线程更新。
11. 检查空结果是否被错误地当成异常。
12. 检查服务器日志是否记录异常。

## 11. 完成记录

| 项目 | 记录 |
|---|---|
| 后端负责人 | 待填写 |
| 前端负责人 | 待填写 |
| 开始日期 | 待填写 |
| 完成日期 | 待填写 |
| 测试数据 | data/fish_real.txt |
| 联调环境 | 待填写 |
| 遗留问题 | 待填写 |
| 是否通过验收 | [ ] 是  [ ] 否 |

