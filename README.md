# Java 鱼类信息管理系统

## 1. 项目简介

本项目是一个基于 Java 的海洋鱼类信息管理系统，用于维护鱼类资料，并支持查询、排序、统计、文件管理和多人协作。

项目采用客户端—服务器架构：

- 客户端使用 Java Swing，负责界面展示和用户操作。
- 服务器使用 Java Socket，负责数据管理、业务处理和多客户端连接。
- common 模块保存前后端共同使用的数据模型和通信协议。

## 2. 项目功能

### 基础功能

- 打开、保存、另存为鱼类数据文件
- 数据备份和恢复
- 鱼类信息的增加、删除、修改和查询
- 查看鱼类详细信息
- 按关键词、所属科和生境进行组合查询
- 按体长等字段排序
- 统计鱼类总数以及按所属科、生境分组的数量
- 导出当前查询结果
- 查看数据来源和鱼类照片
- 选择两条鱼类资料进行对比

### 协作功能

- 多个客户端同时连接同一台服务器
- 多个客户端共享同一份鱼类资料
- 客户端刷新后查看其他用户提交的修改
- 客户端之间发送聊天消息
- 针对鱼类资料添加批注
- 保存数据操作记录

### 扩展功能

- 分角色登录
- 不同角色使用不同权限
- 服务器运行日志

## 3. 技术方案

| 项目 | 采用方案 |
|---|---|
| 编程语言 | Java |
| 客户端 | Java Swing |
| 网络通信 | Java Socket |
| 构建工具 | Maven |
| 推荐 JDK | JDK 17，或按照课程统一要求 |
| 数据存储 | fish_real.txt 文件，服务器统一管理 |
| 通信数据 | UTF-8 JSON |
| 默认端口 | 8888 |
| 版本管理 | Git |

## 4. 项目目录

~~~text
fish-system/
├── pom.xml
├── common/                         # 前后端共享模块
│   └── src/main/java/com/fish/common/
│       ├── model/                  # Fish 等数据模型
│       ├── protocol/               # Request、Response、MessageType
│       └── constant/               # 共享常量和错误码
├── server/                         # Java Socket 服务端
│   └── src/main/java/com/fish/server/
│       ├── ServerApplication.java
│       ├── config/                 # 端口、路径等配置
│       ├── network/                # 客户端连接和消息处理
│       ├── service/                # 业务逻辑
│       ├── repository/             # 数据读写
│       ├── chat/                   # 聊天功能
│       └── annotation/             # 批注功能
├── client/                         # Java Swing 客户端
│   └── src/main/java/com/fish/client/
│       ├── ClientApplication.java
│       ├── network/                # Socket 客户端
│       ├── service/                # 客户端请求服务
│       ├── ui/                     # Swing 窗口和面板
│       └── util/                   # 界面工具类
├── data/
│   ├── fish_real.txt               # 鱼类主数据文件
│   ├── backup/                     # 数据备份
│   └── export/                     # 数据导出
├── images/                         # 按鱼类 id 保存的图片
├── docs/                           # 需求、接口和测试文档
└── README.md
~~~

## 5. 数据格式

鱼类数据文件使用 UTF-8 编码，第一行为表头，字段之间使用 | 分隔，共八个字段：

~~~text
id|nameCn|scientificName|family|habitat|maxLengthCm|sourceRef|description
~~~

| 字段 | 含义 | 说明 |
|---|---|---|
| id | 唯一编号 | 例如 F0001，修改资料时保持不变 |
| nameCn | 中文名 | 例如“大黄鱼” |
| scientificName | 学名 | 例如 Larimichthys crocea |
| family | 所属科 | 用于查询和统计 |
| habitat | 生境 | 用于查询和统计 |
| maxLengthCm | 最大体长 | 单位为厘米，允许为空 |
| sourceRef | 数据来源 | 保存来源链接 |
| description | 详细描述 | 保存鱼类介绍信息 |

Java 解析时应保留空字段：

~~~java
String[] fields = line.split("\\|", -1);
~~~

maxLengthCm 建议使用 Double，不要使用基本类型 double，以便表示空值。

鱼类图片不增加到原有八字段中，按照鱼类编号单独保存：

~~~text
images/F0001.jpg
images/F0002.jpg
~~~

## 6. 模块职责

### common 模块

common 是前后端共同依赖的模块，主要包括：

- Fish
- MessageType
- Request
- Response
- 错误码和共享常量

前端和后端禁止各自重新定义这些类。修改 common 前必须通知另一位成员，并同步更新接口文档。

### server 模块

服务器负责：

- 启动 ServerSocket
- 接收和管理多个客户端连接
- 读取和保存鱼类数据
- 执行查询、排序、统计和增删改
- 处理文件打开、保存、备份、恢复和导出
- 转发聊天消息
- 保存批注和操作记录
- 进行服务器端参数校验

客户端不得直接读写服务器的 fish_real.txt。

### client 模块

客户端负责：

- 创建 Java Swing 界面
- 连接服务器
- 发送请求并展示返回结果
- 展示鱼类列表和详情
- 提供增删改查、统计、聊天、批注和对比界面
- 显示连接状态、错误信息和操作结果

## 7. 通信协议约定

客户端与服务器之间使用 UTF-8 JSON 通信。所有请求包含 type 和 data，所有返回统一包含 code、message 和 data。

### 消息类型

~~~text
CONNECT
QUERY
GET_DETAIL
ADD
UPDATE
DELETE
SAVE
EXPORT
CHAT
ANNOTATION
REFRESH
~~~

### 查询示例

客户端请求：

~~~json
{
  "type": "QUERY",
  "data": {
    "keyword": "鲷",
    "family": "",
    "habitat": ""
  }
}
~~~

服务器返回：

~~~json
{
  "code": 200,
  "message": "查询成功",
  "data": []
}
~~~

### 错误码

| 错误码 | 含义 |
|---|---|
| 200 | 操作成功 |
| 400 | 请求参数错误 |
| 404 | 数据不存在 |
| 409 | 编号冲突或数据冲突 |
| 500 | 服务器内部错误 |

每增加一个接口，必须在 docs/API.md 中记录请求示例、成功返回、失败返回和测试结果。

## 8. 启动项目

### 使用 IDEA 启动

1. 打开项目根目录 fish-system。
2. 等待 Maven 依赖加载完成。
3. 先运行服务端的 ServerApplication。
4. 确认服务器监听端口 8888。
5. 再运行客户端的 ClientApplication。
6. 在客户端填写服务器地址和端口，点击连接。

默认连接信息：

~~~text
服务器地址：127.0.0.1
端口：8888
~~~

### Maven 编译

在项目根目录执行：

~~~bash
mvn clean install
~~~

## 9. Git 协作规范

主要分支：

~~~text
main                         稳定版本
develop                      日常联调版本
feature/server-dev           后端开发分支
feature/client-dev           前端开发分支
common-contract              common 或协议重大修改分支
~~~

后端开始工作前：

~~~bash
git checkout develop
git pull origin develop
git checkout feature/server-dev
git push -u origin feature/server-dev
~~~

前端开始工作前：

~~~bash
git checkout develop
git pull origin develop
git checkout feature/client-dev
git push -u origin feature/client-dev
~~~

日常提交：

~~~bash
git add .
git commit -m "feat: 完成鱼类查询接口"
git push
~~~

提交信息建议使用以下格式：

~~~text
feat: 新增功能
fix: 修复问题
refactor: 重构代码
docs: 更新文档
test: 增加测试
~~~

开发完成后，将功能分支合并到 develop，完成联调后再合并到 main。

如果两个人使用同一台电脑、同一个项目目录，不能同时在两个分支中工作，因为切换分支会改变该目录中的代码。最好每个人使用自己的项目副本。

## 10. 开发和联调顺序

1. 确认双方都能编译 common、server 和 client。
2. 后端实现服务器监听，前端实现连接窗口。
3. 联调 CONNECT，确认客户端能显示连接成功。
4. 后端读取 fish_real.txt，前端完成鱼类列表和 JTable。
5. 联调 QUERY 和 GET_DETAIL。
6. 分别开发新增、修改、删除和文件操作。
7. 测试两个客户端同时连接、修改和刷新。
8. 开发聊天、批注、图片和鱼类对比。
9. 完成异常处理、日志、界面整理和最终演示。

每完成一个接口就联调一次，不要等所有功能写完后才第一次联调。

## 11. 开发要求

- 前端和后端都必须使用 common 中的共享类。
- 服务器必须进行最终参数校验，不能只依赖前端校验。
- 网络请求不能阻塞 Swing 主线程，界面更新应回到 Swing 事件线程。
- 服务器处理多个客户端时，必须保证共享数据读写安全。
- 端口、文件路径和配置不能散落在代码中，应统一放在配置类或配置文件中。
- 新建文件必须放入正确的模块和包中。
- 不要提交 target/、IDEA 个人配置、日志和临时文件。
- 修改 common 或接口协议前必须通知另一位成员。
- 合并代码前必须完成编译和相关测试。

## 12. 第一阶段验收标准

- 服务端可以启动并监听 8888 端口。
- 客户端可以连接服务器并显示连接状态。
- 服务器可以正确读取 fish_real.txt。
- 客户端可以查询并显示鱼类列表。
- 客户端可以查看鱼类详情。
- 两个客户端可以连接同一个服务器。
- 一方修改资料后，另一方刷新可以看到变化。

## 13. 当前开发分工

| 成员 | 负责内容 |
|---|---|
| 后端成员 | server 模块、Socket 服务端、数据读写、业务逻辑、多客户端和服务端校验 |
| 前端成员 | client 模块、Swing 界面、用户操作、数据显示和客户端提示 |
| 共同负责 | common 模块、接口协议、联调、测试和最终演示 |

## 14. 相关文档

- docs/API.md：客户端与服务器通信协议
- docs/需求说明.md：项目需求和功能范围
- docs/测试记录.md：功能测试和联调记录
- data/fish_real.txt：鱼类基础数据

