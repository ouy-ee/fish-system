# CRUD 接口联调任务

## 1. 文档目的

本文档用于指导项目第三阶段开发：在 CONNECT 和 QUERY 联调通过后，完成鱼类资料的新增、修改和删除。

本阶段目标是：

~~~text
客户端填写或选择鱼类资料
→ 客户端发送 ADD、UPDATE 或 DELETE
→ 服务器校验并修改内存中的工作数据
→ 返回统一响应
→ 客户端刷新查询结果
~~~

本阶段暂不重点实现 SAVE、备份、恢复、聊天和批注。数据持久化将在后续文件管理阶段完成。

## 2. 开始前的前置条件

开始前必须确认：

- CONNECT 接口已经通过验收。
- QUERY 接口已经通过验收。
- 服务器可以正确加载 fish_real.txt。
- 客户端可以显示鱼类列表和查询结果。
- common、server 和 client 都可以正常编译。
- Fish、Request、Response、MessageType 已经统一。
- docs/API.md 已包含 ADD、UPDATE、DELETE 协议。
- 后端使用 feature/server-dev 分支。
- 前端使用 feature/client-dev 分支。

## 3. 本阶段的接口范围

| 消息类型 | 功能 | 本阶段是否实现 |
|---|---|---|
| ADD | 新增鱼类资料 | 是 |
| UPDATE | 修改鱼类资料 | 是 |
| DELETE | 删除鱼类资料 | 是 |
| QUERY | 操作成功后刷新列表 | 继续使用 |
| SAVE | 保存到文件 | 暂不重点实现 |
| BACKUP | 数据备份 | 后续阶段 |
| RESTORE | 数据恢复 | 后续阶段 |

## 4. 统一业务规则

### 4.1 id 规则

- id 不能为空。
- id 必须唯一。
- 新增时不能使用已存在的 id。
- 修改时必须使用已经存在的 id。
- 修改资料时不能修改 id。
- 删除时必须使用已经存在的 id。

### 4.2 字段规则

- nameCn 不能为空。
- scientificName、family、habitat、sourceRef 和 description 可以按照项目约定允许为空。
- maxLengthCm 可以为空。
- maxLengthCm 不为空时必须是合法数字。
- 体长不能是负数。
- 字符串字段需要去除首尾空格。
- 服务器必须再次校验，不能只依赖客户端校验。

### 4.3 数据规则

- 服务器维护唯一的当前工作数据。
- ADD、UPDATE、DELETE 成功后修改服务器内存数据。
- 操作失败时不能改变原数据。
- 本阶段重启服务器后，尚未 SAVE 的修改可能丢失。
- 客户端操作成功后应重新执行 QUERY 刷新列表。
- 服务器处理共享数据时必须保证线程安全。

## 5. ADD，新增鱼类

### 5.1 客户端请求

~~~json
{
  "type": "ADD",
  "data": {
    "fish": {
      "id": "F0011",
      "nameCn": "示例鱼",
      "scientificName": "Example fish",
      "family": "示例科",
      "habitat": "近岸",
      "maxLengthCm": 20.0,
      "sourceRef": "https://example.com",
      "description": "示例描述"
    }
  }
}
~~~

### 5.2 新增成功响应

~~~json
{
  "code": 200,
  "message": "新增成功",
  "data": {
    "id": "F0011"
  }
}
~~~

### 5.3 编号重复响应

~~~json
{
  "code": 409,
  "message": "鱼类编号已存在",
  "data": null
}
~~~

### 5.4 新增处理流程

~~~text
客户端打开新增表单
→ 用户填写资料
→ 客户端进行基本校验
→ 发送 ADD
→ 服务器再次校验
→ 检查 id 是否重复
→ 加入服务器当前工作数据
→ 返回成功
→ 客户端重新 QUERY
~~~

## 6. UPDATE，修改鱼类

### 6.1 客户端请求

~~~json
{
  "type": "UPDATE",
  "data": {
    "fish": {
      "id": "F0011",
      "nameCn": "修改后的名称",
      "scientificName": "Example fish",
      "family": "示例科",
      "habitat": "礁区",
      "maxLengthCm": 25.0,
      "sourceRef": "https://example.com",
      "description": "修改后的描述"
    }
  }
}
~~~

### 6.2 修改成功响应

~~~json
{
  "code": 200,
  "message": "修改成功",
  "data": {
    "id": "F0011"
  }
}
~~~

### 6.3 资料不存在响应

~~~json
{
  "code": 404,
  "message": "鱼类资料不存在",
  "data": null
}
~~~

### 6.4 修改处理规则

- id 必须存在。
- id 只能用于定位资料，不能被修改。
- 修改失败时原资料保持不变。
- 修改成功后应记录操作时间和操作人。
- 客户端修改表单应自动加载当前选中资料。
- 修改成功后重新查询并刷新表格。

## 7. DELETE，删除鱼类

### 7.1 客户端请求

~~~json
{
  "type": "DELETE",
  "data": {
    "id": "F0011"
  }
}
~~~

### 7.2 删除成功响应

~~~json
{
  "code": 200,
  "message": "删除成功",
  "data": {
    "id": "F0011"
  }
}
~~~

### 7.3 删除处理规则

- 客户端点击删除后必须弹出二次确认。
- 用户取消时不能发送 DELETE。
- 服务器删除前检查 id 是否存在。
- 删除成功后从当前工作数据中移除。
- 删除失败时不能改变其他资料。
- 删除成功后客户端重新 QUERY。

## 8. 后端任务

### 8.1 建议创建或完善的文件

在 server/src/main/java/com/fish/server/ 下完善：

~~~text
com/fish/server/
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

如果使用独立校验类，可以创建：

~~~text
server/src/main/java/com/fish/server/service/FishValidator.java
~~~

校验类只负责校验，不负责读取 Socket 或修改界面。

### 8.2 FishRepository

在现有查询接口基础上增加：

~~~java
public interface FishRepository {
    List<Fish> findAll();
    void load() throws IOException;
    boolean existsById(String id);
    void add(Fish fish);
    boolean update(Fish fish);
    boolean deleteById(String id);
}
~~~

如果团队已经采用其他方法命名，以现有 common 和 server 代码为准，但前后端必须统一。

### 8.3 FishService

FishService 增加：

~~~java
public Response<?> addFish(Fish fish);
public Response<?> updateFish(Fish fish);
public Response<?> deleteFish(String id);
~~~

FishService 负责：

- 调用服务器端校验。
- 检查 id 是否重复或不存在。
- 修改当前工作数据。
- 保证失败时不改变原数据。
- 记录关键操作日志。
- 向 ClientHandler 返回统一 Response。

### 8.4 ClientHandler 增加消息分支

ClientHandler 处理流程：

~~~text
读取一行 JSON
→ 解析 Request
→ 判断 type
→ type 为 ADD：解析 Fish 并调用 addFish
→ type 为 UPDATE：解析 Fish 并调用 updateFish
→ type 为 DELETE：解析 id 并调用 deleteFish
→ 返回 Response
~~~

错误处理：

- 参数缺失返回 400。
- id 重复返回 409。
- id 不存在返回 404。
- 内部异常返回 500。
- 服务器异常记录日志。
- 不向客户端发送 Java 堆栈。
- 单个客户端请求出错不能导致服务器崩溃。

### 8.5 线程安全

多个客户端可能同时修改数据。建议：

- 由 FishService 统一管理修改操作。
- 修改操作使用 synchronized 或显式锁。
- 检查 id 和写入数据应在同一个临界区完成。
- 不要让 ClientHandler 直接修改共享 List。
- 查询可以读取当前工作数据的副本。
- 后续实现 SAVE 时，再统一处理文件写入锁。

## 9. 前端任务

### 9.1 建议创建或完善的文件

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
│   │   └── FishEditPanel.java
│   └── model/
│       └── FishTableModel.java
└── util/
    └── DialogUtil.java
~~~

### 9.2 新增和修改表单

FishEditPanel 至少包含：

- id 输入框
- 中文名输入框
- 学名输入框
- 所属科输入框
- 生境输入框
- 最大体长输入框
- 来源链接输入框
- 描述文本框
- 保存或提交按钮
- 取消按钮

修改模式下：

- 自动加载选中行的数据。
- id 显示但不可编辑。
- 用户取消时不发送 UPDATE。
- 修改成功后清空或关闭表单。

新增模式下：

- id 可以输入。
- 提交前检查 id 是否重复由服务器最终确认。
- 新增成功后刷新列表。

### 9.3 删除操作

删除按钮流程：

~~~text
用户选中一条记录
→ 点击删除
→ 弹出确认对话框
→ 用户确认
→ 后台线程发送 DELETE
→ 接收响应
→ invokeLater 更新界面
→ 重新 QUERY
~~~

未选择记录时提示：

~~~text
请先选择要删除的鱼类资料
~~~

### 9.4 ClientFishService

ClientFishService 负责封装：

~~~java
addFish(Fish fish)
updateFish(Fish fish)
deleteFish(String id)
~~~

界面类不要直接拼接 JSON。请求的组装和响应的解析统一放在 ClientFishService 或 SocketClient 中。

### 9.5 线程要求

新增、修改和删除都必须放到后台线程：

~~~text
点击按钮
→ 前端校验
→ 禁用相关按钮
→ 后台线程发送请求
→ 读取响应
→ SwingUtilities.invokeLater 更新界面
→ 重新查询
→ 恢复按钮
~~~

收到结果后必须通过 SwingUtilities.invokeLater 修改：

- JTable
- 状态标签
- 对话框
- 按钮状态
- 表单内容

网络请求不能直接写在按钮监听器中，否则界面可能卡死。

## 10. 前后端分工

| 角色 | 本阶段负责内容 | 完成标志 |
|---|---|---|
| 后端 | Fish 校验、Repository 增删改、FishService、ClientHandler 分支、线程安全 | 三个接口返回正确响应 |
| 前端 | 新增和修改表单、删除确认、SocketClient 方法、列表刷新 | 用户可以完成增删改操作 |
| 共同 | 字段校验、错误码、联调、数据一致性测试 | CRUD 验收标准全部通过 |

## 11. 实施顺序

### 后端顺序

1. 确认 Fish 字段和 API 请求格式。
2. 实现服务器端字段校验。
3. 实现 Repository 的 add、update、delete。
4. 实现 FishService 的三个业务方法。
5. 在 ClientHandler 增加 ADD 分支。
6. 联调新增。
7. 增加 UPDATE 分支。
8. 联调修改。
9. 增加 DELETE 分支。
10. 联调删除。
11. 测试重复 id、空字段、不存在 id 和并发修改。

### 前端顺序

1. 创建 FishEditPanel。
2. 实现新增表单。
3. 实现新增请求和成功后刷新。
4. 实现选中行加载到修改表单。
5. 实现修改请求和成功后刷新。
6. 实现删除二次确认。
7. 实现删除请求和成功后刷新。
8. 增加错误码对应的中文提示。
9. 测试网络失败时界面不卡死。

### 联调顺序

~~~text
查询全部数据
→ 新增一条 F0011
→ 查询确认 F0011 存在
→ 修改 F0011
→ 查询确认字段已改变且 id 不变
→ 删除 F0011
→ 查询确认 F0011 不存在
→ 测试重复 id
→ 测试不存在 id
→ 测试空字段和非法体长
~~~

## 12. 验收标准

| 编号 | 验收内容 | 通过标准 | 状态 |
|---|---|---|---|
| CRUD-001 | 新增成功 | 可以新增一条合法鱼类资料 | [ ] |
| CRUD-002 | 重复编号 | 重复 id 返回 409，原数据不变 | [ ] |
| CRUD-003 | 新增校验 | id 或中文名为空时有提示 | [ ] |
| CRUD-004 | 体长校验 | 非法数字或负数不能提交 | [ ] |
| CRUD-005 | 修改成功 | 可以修改已有资料 | [ ] |
| CRUD-006 | id 不变 | 修改后 id 与原资料一致 | [ ] |
| CRUD-007 | 修改不存在 | 不存在的 id 返回 404 | [ ] |
| CRUD-008 | 删除确认 | 取消确认时资料不被删除 | [ ] |
| CRUD-009 | 删除成功 | 确认后资料被删除 | [ ] |
| CRUD-010 | 删除不存在 | 不存在的 id 返回 404 | [ ] |
| CRUD-011 | 刷新列表 | 操作成功后列表显示最新数据 | [ ] |
| CRUD-012 | 失败不改数据 | 操作失败时原资料保持不变 | [ ] |
| CRUD-013 | 双客户端查询 | 另一客户端重新查询可以看到服务器最新数据 | [ ] |
| CRUD-014 | 网络线程 | 增删改时窗口不卡死 | [ ] |
| CRUD-015 | 异常日志 | 服务器异常被记录且不发送堆栈 | [ ] |

## 13. Git 提交和合并

### 后端提交

在 feature/server-dev 分支执行：

~~~powershell
git add server common docs/API.md docs/CRUD联调任务.md
git commit -m "feat: 完成鱼类增删改服务端接口"
git push
~~~

### 前端提交

在 feature/client-dev 分支执行：

~~~powershell
git add client common docs/API.md docs/CRUD联调任务.md
git commit -m "feat: 完成鱼类增删改客户端界面"
git push
~~~

### 合并和联调

1. 后端分支合并到 develop。
2. 前端分支合并到 develop。
3. 两人都拉取最新 develop。
4. 在 develop 分支完成 CRUD 联调。
5. 验收标准全部通过后，再进入文件保存、备份和恢复阶段。

~~~powershell
git checkout develop
git pull origin develop
~~~

注意：

- common 或 API 文档有变更时，双方必须同步拉取。
- 不要在没有联调的情况下直接合并到 main。
- 本阶段没有完成 SAVE 时，不要把内存修改误认为已经永久保存到文件。

## 14. 问题排查顺序

1. 检查客户端是否已连接服务器。
2. 检查请求 type 是否为 ADD、UPDATE 或 DELETE。
3. 检查 data.fish 或 data.id 是否存在。
4. 检查客户端和服务器字段名称是否一致。
5. 检查 id 是否重复或不存在。
6. 检查 maxLengthCm 空值和数字转换。
7. 检查服务器端是否再次校验参数。
8. 检查修改时是否错误改变了 id。
9. 检查删除前是否弹出确认框。
10. 检查服务器共享 List 是否使用线程安全处理。
11. 检查操作成功后是否重新 QUERY。
12. 检查客户端是否用 invokeLater 更新界面。
13. 检查 logs 目录是否记录异常。
14. 检查本阶段是否误把 SAVE 当成已实现功能。

## 15. 完成记录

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

