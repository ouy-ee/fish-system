# CONNECT 接口联调任务

## 1. 文档目的

本文档用于指导前后端完成项目第一阶段联调：客户端连接服务器并完成 CONNECT 握手。

本阶段只实现连接功能，不进入 QUERY、增删改、文件管理等后续功能。双方应按照本文档完成开发、测试和 Git 提交。

## 2. 前置条件

开始前确认：

- common 模块已经可以正常编译。
- Request、Response、MessageType 等共享类已经确定。
- client 和 server 都已经添加 Gson 依赖。
- docs/API.md 已记录 CONNECT 协议。
- 前后端已经分别创建开发分支：
  - feature/server-dev
  - feature/client-dev
- 服务器默认端口统一为 8888。
- 通信编码统一为 UTF-8。
- 每行 JSON 作为一条完整消息。

## 3. CONNECT 协议

### 3.1 客户端请求

~~~json
{
  "type": "CONNECT",
  "data": {
    "nickname": "学生A"
  }
}
~~~

### 3.2 连接成功响应

~~~json
{
  "code": 200,
  "message": "连接成功",
  "data": {
    "serverName": "Fish Information Server",
    "serverVersion": "1.0",
    "clientId": "C001"
  }
}
~~~

### 3.3 昵称为空响应

~~~json
{
  "code": 400,
  "message": "昵称不能为空",
  "data": null
}
~~~

### 3.4 通信约定

| 项目 | 约定 |
|---|---|
| 服务器地址 | 127.0.0.1 |
| 默认端口 | 8888 |
| 编码 | UTF-8 |
| 消息格式 | JSON |
| 消息边界 | 每行一条 JSON |
| 客户端请求 | type、data |
| 服务器响应 | code、message、data |
| 服务器名称 | Fish Information Server |
| 服务器版本 | 1.0 |

## 4. 后端任务

### 4.1 创建文件

在 server/src/main/java/com/fish/server/ 下创建：

~~~text
com/fish/server/
├── ServerApplication.java
├── config/
│   └── ServerConfig.java
├── network/
│   ├── ClientHandler.java
│   └── ClientSessionManager.java
└── util/
    └── ServerLogger.java
~~~

### 4.2 ServerConfig

文件位置：

~~~text
server/src/main/java/com/fish/server/config/ServerConfig.java
~~~

基础配置：

~~~java
package com.fish.server.config;

public class ServerConfig {
    public static final int DEFAULT_PORT = 8888;
    public static final String DATA_DIR = "data";
    public static final String DATA_FILE = "data/fish_real.txt";
    public static final String IMAGE_DIR = "images";
    public static final String LOG_DIR = "logs";
    public static final String SERVER_NAME = "Fish Information Server";
    public static final String SERVER_VERSION = "1.0";
}
~~~

### 4.3 ServerApplication

ServerApplication 需要完成：

1. 创建 logs 目录。
2. 启动 ServerLogger。
3. 创建 ServerSocket，监听 ServerConfig.DEFAULT_PORT。
4. 输出服务器启动日志。
5. 循环调用 accept() 等待客户端。
6. 每接受一个客户端，创建 ClientHandler。
7. 为 ClientHandler 创建线程并启动。
8. 服务器异常时记录日志，不直接结束程序。

建议流程：

~~~text
启动服务器
→ 创建日志目录
→ 监听 8888
→ 等待客户端
→ accept()
→ 创建 ClientHandler
→ 启动客户端处理线程
→ 继续等待下一个客户端
~~~

服务器启动后应能看到类似日志：

~~~text
服务器已启动，端口：8888
等待客户端连接...
~~~

### 4.4 ClientHandler

ClientHandler 负责处理一个客户端连接，具体要求：

1. 使用 UTF-8 创建 BufferedReader。
2. 使用 UTF-8 创建 PrintWriter。
3. 循环读取客户端发送的每行 JSON。
4. 使用 Gson 将 JSON 解析成 Request。
5. 判断 Request 的 MessageType。
6. 当前阶段只处理 CONNECT。
7. 读取 data 中的 nickname。
8. 校验 nickname 不能为空或只包含空白字符。
9. 调用 ClientSessionManager 生成 clientId。
10. 返回统一格式的 Response。
11. 发生异常时写入日志，不把 Java 堆栈发送给客户端。
12. 客户端断开后释放连接并从在线客户端列表移除。

建议处理逻辑：

~~~text
读取一行 JSON
→ 解析 Request
→ 判断 type 是否为 CONNECT
→ 读取 nickname
→ nickname 为空：返回 400
→ nickname 有效：生成 clientId
→ 注册在线客户端
→ 返回 200 和连接信息
~~~

成功响应中的 clientId 由 ClientSessionManager 生成，例如：

~~~text
C001
C002
C003
~~~

### 4.5 ClientSessionManager

ClientSessionManager 负责：

- 生成自增 clientId。
- 保存在线客户端连接。
- 根据 clientId 注册客户端。
- 根据 clientId 移除客户端。
- 查询当前在线客户端。
- 为后续聊天和消息广播保留扩展能力。

建议使用：

- AtomicInteger 管理自增编号。
- ConcurrentHashMap 保存在线客户端。
- 客户端断开时及时移除。

clientId 需要格式化为三位数字：

~~~text
1  → C001
2  → C002
10 → C010
~~~

### 4.6 ServerLogger

ServerLogger 负责：

- 创建 logs 目录。
- 记录服务器启动。
- 记录客户端连接。
- 记录 CONNECT 成功和失败。
- 记录客户端断开。
- 记录服务器异常。

日志中至少包含：

~~~text
时间、日志级别、事件、客户端地址、clientId、异常说明
~~~

示例：

~~~text
2026-12-25 20:00:00 INFO 客户端连接成功 clientId=C001 address=/127.0.0.1
2026-12-25 20:00:05 WARN 客户端昵称为空 address=/127.0.0.1
~~~

## 5. 前端任务

### 5.1 创建文件

在 client/src/main/java/com/fish/client/ 下创建：

~~~text
com/fish/client/
├── ClientApplication.java
├── network/
│   └── SocketClient.java
├── ui/
│   └── MainFrame.java
└── util/
    └── DialogUtil.java
~~~

### 5.2 MainFrame

MainFrame 使用 Java Swing 实现，至少包含：

- 昵称输入框
- 连接按钮
- 连接状态显示区域
- 服务器名称显示区域
- 服务器版本显示区域

建议界面内容：

~~~text
昵称：[________________]
      [连接服务器]

连接状态：未连接
服务器名称：-
服务器版本：-
~~~

按钮点击后：

1. 读取昵称。
2. 如果昵称为空，弹出“昵称不能为空”。
3. 如果昵称有效，启动后台连接任务。
4. 连接期间按钮可以暂时禁用。
5. 收到服务器响应后更新界面。
6. 连接成功后显示服务器名称和版本。
7. 连接失败后恢复按钮并显示中文错误提示。

### 5.3 SocketClient

SocketClient 负责：

1. 在后台线程中连接 127.0.0.1:8888。
2. 使用 UTF-8 的 BufferedReader 和 PrintWriter。
3. 组装 CONNECT 请求。
4. 将请求转换为一行 JSON。
5. 发送请求并刷新输出流。
6. 读取服务器返回的一行 JSON。
7. 使用 Gson 解析 code、message 和 data。
8. 将结果返回给界面层。
9. 连接失败时抛出可处理的异常或返回失败结果。
10. 关闭时释放 Socket、输入流和输出流。

请求内容必须为：

~~~json
{
  "type": "CONNECT",
  "data": {
    "nickname": "学生A"
  }
}
~~~

### 5.4 DialogUtil

DialogUtil 统一处理中文提示，例如：

- 昵称不能为空
- 服务器未启动
- 连接失败
- 服务器返回错误
- 连接成功

不要在多个界面类中重复编写相同的提示逻辑。

## 6. 线程要求

### 6.1 网络不能阻塞界面

按钮监听器中不能直接执行耗时的 Socket 连接和读取操作。

错误做法：

~~~java
connectButton.addActionListener(e -> {
    socketClient.connect();
});
~~~

推荐使用后台任务：

~~~text
按钮监听器
→ 启动后台线程
→ 后台线程连接服务器
→ 读取响应
→ SwingUtilities.invokeLater 更新界面
~~~

### 6.2 更新 Swing 界面

收到服务器响应后，必须使用 SwingUtilities.invokeLater 更新界面：

~~~java
SwingUtilities.invokeLater(() -> {
    statusLabel.setText("连接成功");
    serverNameLabel.setText(serverName);
    serverVersionLabel.setText(serverVersion);
});
~~~

### 6.3 连接失败

服务器未启动、端口错误或连接中断时：

- 后台线程捕获异常。
- 不让异常直接导致客户端崩溃。
- 使用 SwingUtilities.invokeLater 更新提示。
- 界面保持可操作。
- 允许用户重新连接。

## 7. 前后端分工

| 角色 | 本阶段负责内容 | 完成标志 |
|---|---|---|
| 后端 | ServerConfig、ServerApplication、ClientHandler、ClientSessionManager、ServerLogger | 服务器可以接收 CONNECT 并返回正确 JSON |
| 前端 | MainFrame、SocketClient、DialogUtil、后台连接线程 | 客户端可以输入昵称、连接服务器并显示结果 |
| 共同 | 核对协议、启动两端、完成验收 | CONNECT 全部验收标准通过 |

## 8. 实施顺序

### 后端顺序

1. 创建 ServerConfig。
2. 创建 ServerLogger 并验证 logs 目录。
3. 创建 ClientSessionManager 并验证 C001、C002 编号。
4. 创建 ClientHandler 并实现 CONNECT。
5. 创建 ServerApplication 并启动监听。
6. 使用 Telnet、Socket 测试程序或前端客户端发送 CONNECT。
7. 检查成功和失败响应。
8. 检查 logs 目录中的日志。

### 前端顺序

1. 创建 MainFrame 基础窗口。
2. 增加昵称输入框、连接按钮和状态标签。
3. 创建 SocketClient。
4. 实现后台连接线程。
5. 发送 CONNECT JSON。
6. 解析服务器响应。
7. 使用 invokeLater 更新界面。
8. 测试昵称为空和服务器未启动。
9. 显示 serverName、serverVersion 和连接状态。

### 联调顺序

~~~text
后端启动
→ 前端启动
→ 输入学生A
→ 点击连接
→ 服务器收到 CONNECT
→ 服务器返回 200
→ 客户端显示连接成功和服务器信息
~~~

## 9. 验收标准

| 编号 | 验收内容 | 通过标准 | 状态 |
|---|---|---|---|
| CONNECT-001 | 后端启动 | ServerApplication 正常启动并监听 8888 | [ ] |
| CONNECT-002 | 客户端连接 | 客户端可以连接 127.0.0.1:8888 | [ ] |
| CONNECT-003 | CONNECT 成功 | 输入有效昵称后返回 code 200 | [ ] |
| CONNECT-004 | 连接信息显示 | 客户端显示连接成功、serverName 和 serverVersion | [ ] |
| CONNECT-005 | 空昵称处理 | 不填昵称时提示“昵称不能为空” | [ ] |
| CONNECT-006 | 服务器未启动 | 客户端显示连接失败，窗口不卡死 | [ ] |
| CONNECT-007 | clientId 自增 | 多次连接得到 C001、C002 等不同编号 | [ ] |
| CONNECT-008 | 日志记录 | logs 目录能看到客户端连接记录 | [ ] |
| CONNECT-009 | 异常处理 | 服务器异常不向客户端发送 Java 堆栈 | [ ] |
| CONNECT-010 | 资源释放 | 客户端断开后服务器释放连接资源 | [ ] |

## 10. Git 提交和合并

### 后端提交

在 feature/server-dev 分支执行：

~~~powershell
git add server common docs/API.md docs/CONNECT联调任务.md
git commit -m "feat: 完成 CONNECT 服务端接口"
git push
~~~

### 前端提交

在 feature/client-dev 分支执行：

~~~powershell
git add client common docs/API.md docs/CONNECT联调任务.md
git commit -m "feat: 完成 CONNECT 客户端连接"
git push
~~~

### 合并和联调

1. 后端分支合并到 develop。
2. 前端分支合并到 develop。
3. 两人都拉取最新 develop。
4. 在 develop 分支完成 CONNECT 联调。
5. 验收标准全部通过后，再进入 QUERY 开发。

~~~powershell
git checkout develop
git pull origin develop
~~~

注意：如果 common 或 API 文档发生修改，双方必须同步拉取，不能继续使用旧版本开发。

## 11. 问题排查顺序

出现问题时，按以下顺序检查：

1. server 和 client 是否使用同一个端口。
2. 服务器是否已经先启动。
3. 客户端地址是否为 127.0.0.1。
4. 两边是否都使用 UTF-8。
5. 请求是否为一行完整 JSON。
6. type 是否为 CONNECT。
7. nickname 是否存在且非空。
8. Gson 是否成功解析 Request 和 Response。
9. 客户端是否在后台线程执行网络请求。
10. 界面更新是否使用 SwingUtilities.invokeLater。
11. logs 目录是否有异常记录。
12. common 模块和 API 文档是否为最新版本。

## 12. 完成记录

| 项目 | 记录 |
|---|---|
| 后端负责人 | 待填写 |
| 前端负责人 | 待填写 |
| 开始日期 | 待填写 |
| 完成日期 | 待填写 |
| 联调环境 | 待填写 |
| 遗留问题 | 待填写 |
| 是否通过验收 | [ ] 是  [ ] 否 |

