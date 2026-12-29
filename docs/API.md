# 客户端与服务器通信协议

## 1. 协议概述

客户端和服务器通过 Java Socket 通信，传输内容使用 UTF-8 编码的 JSON。

统一约定：

- 默认服务器端口：8888
- 每条消息使用一行 JSON 表示
- 客户端发送请求，服务器返回响应
- 所有请求包含 type 和 data
- 所有响应包含 code、message 和 data
- 服务器是鱼类数据的唯一管理者
- 客户端不得直接读写 fish_real.txt

## 2. 通用请求格式

~~~json
{
  "type": "消息类型",
  "data": {}
}
~~~

字段说明：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| type | String | 是 | MessageType 中定义的消息类型 |
| data | Object | 否 | 当前请求的数据，没有参数时可以为空对象 |

## 3. 通用响应格式

~~~json
{
  "code": 200,
  "message": "操作成功",
  "data": {}
}
~~~

字段说明：

| 字段 | 类型 | 说明 |
|---|---|---|
| code | int | 状态码 |
| message | String | 面向用户的提示信息 |
| data | Object 或 Array | 返回数据，失败时可以为空 |

## 4. 状态码

| 状态码 | 含义 | 使用场景 |
|---|---|---|
| 200 | 成功 | 请求处理成功 |
| 400 | 参数错误 | 缺少参数、字段格式错误 |
| 401 | 未登录或身份失效 | 启用登录功能后使用 |
| 403 | 无权限 | 当前角色不能执行该操作 |
| 404 | 数据不存在 | 查询的鱼类编号不存在 |
| 409 | 数据冲突 | 鱼类编号重复或并发修改冲突 |
| 500 | 服务器错误 | 文件读写或服务器内部异常 |

## 5. 消息类型总表

| 消息类型 | 方向 | 功能 |
|---|---|---|
| CONNECT | 客户端 → 服务器 | 建立连接并进行初始握手 |
| LOGIN | 客户端 → 服务器 | 用户登录 |
| LOGOUT | 客户端 → 服务器 | 用户退出登录 |
| QUERY | 客户端 → 服务器 | 组合查询鱼类资料 |
| GET_DETAIL | 客户端 → 服务器 | 获取单条鱼类详情 |
| ADD | 客户端 → 服务器 | 新增鱼类资料 |
| UPDATE | 客户端 → 服务器 | 修改鱼类资料 |
| DELETE | 客户端 → 服务器 | 删除鱼类资料 |
| SAVE | 客户端 → 服务器 | 保存服务器当前数据 |
| EXPORT | 客户端 → 服务器 | 导出数据 |
| REFRESH | 客户端 → 服务器 | 重新获取服务器数据 |
| CHAT | 双向 | 发送和接收聊天消息 |
| ANNOTATION | 客户端 → 服务器 | 新增或查询鱼类批注 |
| OPEN | 客户端 → 服务器 | 打开指定数据文件 |
| SAVE_AS | 客户端 → 服务器 | 另存为新文件 |
| BACKUP | 客户端 → 服务器 | 备份当前数据 |
| RESTORE | 客户端 → 服务器 | 从备份恢复数据 |
| VIEW_LOGS | 客户端 → 服务器 | 查询服务器操作日志（仅 ADMIN） |


## 6. CONNECT，建立连接

客户端请求：

~~~json
{
  "type": "CONNECT",
  "data": {
    "nickname": "学生A"
  }
}
~~~

服务器成功响应：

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

连接失败时：

~~~json
{
  "code": 400,
  "message": "昵称不能为空",
  "data": null
}
~~~

## 7. QUERY，查询鱼类

查询条件可以组合使用。空字符串表示不使用该条件。

客户端请求：

~~~json
{
  "type": "QUERY",
  "data": {
    "keyword": "鲷",
    "family": "",
    "habitat": "礁区",
    "sortField": "maxLengthCm",
    "sortOrder": "ASC"
  }
}
~~~

`sortField` 取值：

| 值 | 说明 |
|---|---|
| `""` | 不排序，保持服务器工作数据原有顺序 |
| `"id"` | 按编号排序 |
| `"maxLengthCm"` | 按最大体长排序 |

`sortOrder` 取值：

| 值 | 说明 |
|---|---|
| `ASC` | 升序 |
| `DESC` | 降序 |

服务器响应：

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

查询规则：

- keyword 可以匹配中文名、学名和描述，不区分大小写
- family 和 habitat 支持精确匹配
- 多个条件同时存在时使用 AND
- `sortField` 取值忽略大小写
- `sortField` 支持 `id` 和 `maxLengthCm`，空字符串表示不排序
- `sortOrder` 只能是 `ASC` 或 `DESC`，否则返回 400 查询参数错误
- 空的 maxLengthCm 在 ASC 和 DESC 下都排在有数值的记录之后
- 排序只作用于查询结果副本，不修改服务器原始工作数据
- 没有查询结果时返回空数组，不作为服务器错误
- 非法 `sortField` 或 `sortOrder` 返回 400：

排序字段 sortField 取值：

| sortField | sortOrder | 含义 |
|---|---|---|
| `""` | 任意 | 不排序，保持服务器工作数据原有顺序 |
| `"id"` | `ASC` / `DESC` | 按编号升序 / 降序，空编号统一放在最后 |
| `"maxLengthCm"` | `ASC` / `DESC` | 按最大体长升序 / 降序，空体长统一放在最后 |

- sortField 与 sortOrder 均忽略大小写；sortOrder 仅支持 ASC 或 DESC
- 按 id 排序时使用字典序比较并忽略编号首尾空格与大小写；本项目编号为 F0001、F0002 定长格式，字典序与数值序一致
- 排序只作用于查询结果副本，不改变服务器原始工作数据顺序

## 8. GET_DETAIL，查看详情

客户端请求：

~~~json
{
  "type": "GET_DETAIL",
  "data": {
    "id": "F0001"
  }
}
~~~

服务器成功响应：

~~~json
{
  "code": 200,
  "message": "获取详情成功",
  "data": {
    "id": "F0001",
    "nameCn": "大黄鱼",
    "scientificName": "Larimichthys crocea",
    "family": "石首鱼科",
    "habitat": "近岸",
    "maxLengthCm": 80.0,
    "sourceRef": "https://example.com",
    "description": "鱼类描述"
    
  }
}
~~~

找不到资料时返回 404。

图片路径约定：

- 响应 data 在鱼类八字段之外附带 imagePath 字段
- imagePath 由服务器根据 id 生成受控相对路径，例如 images/F0001.jpg
- 图片文件不存在时 imagePath 为 null，客户端显示"暂无图片"
- 客户端不能传入任意绝对路径


## 9. ADD，新增鱼类

客户端请求：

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

处理规则：

- id 不能为空
- id 不能与已有资料重复
- 服务器必须再次校验字段
- 新增成功后服务器返回新资料
- 服务器可以通知其他客户端刷新

## 10. UPDATE，修改鱼类

客户端请求：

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

处理规则：

- id 必须存在
- id 不允许被修改
- 修改成功后记录操作人和时间
- 修改失败时不能破坏原数据

## 11. DELETE，删除鱼类

客户端请求：

~~~json
{
  "type": "DELETE",
  "data": {
    "id": "F0011"
  }
}
~~~

处理规则：

- 客户端删除前必须二次确认
- 服务器删除前检查资料是否存在
- 删除成功后通知其他客户端刷新
- 删除失败时返回明确错误信息

## 12. SAVE，保存数据

客户端请求：

~~~json
{
  "type": "SAVE",
  "data": {
    "fileName": "fish_real.txt"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "保存成功",
  "data": {
    "fileName": "fish_real.txt",
    "recordCount": 10
  }
}
~~~

处理规则：

- 服务器保存当前完整工作数据
- 文件写入成功后才返回成功
- 保存失败时保留内存数据
- 保存失败时客户端不能清除未保存标记
- 建议采用临时文件写入成功后替换目标文件的原子保存方式

## 13. EXPORT，导出数据

本接口需要 ADMIN 权限，请求 data 中必须携带当前有效 `sessionId`。未登录或会话失效返回 401，USER 调用返回 403。

客户端请求导出当前查询结果：

~~~json
{
  "type": "EXPORT",
  "data": {
    "sessionId": "S002",
    "scope": "CURRENT_RESULT",
    "fileName": "fish_query_result.txt",
    "fishList": [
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
}
~~~

客户端请求导出全部资料：

~~~json
{
  "type": "EXPORT",
  "data": {
    "sessionId": "S002",
    "scope": "ALL_DATA",
    "fileName": "fish_all.txt"
  }
}
~~~

`scope` 取值：

| 值 | 含义 |
|---|---|
| `CURRENT_RESULT` | 当前查询结果，由请求中的 `fishList` 提供 |
| `ALL_DATA` | 服务器全部资料，使用服务器当前完整工作数据 |

成功响应：

~~~json
{
  "code": 200,
  "message": "导出成功",
  "data": {
    "scope": "CURRENT_RESULT",
    "fileName": "fish_query_result.txt",
    "recordCount": 2,
    "relativePath": "data/export/fish_query_result.txt"
  }
}
~~~

导出全部资料成功响应：

~~~json
{
  "code": 200,
  "message": "导出成功",
  "data": {
    "scope": "ALL_DATA",
    "fileName": "fish_all.txt",
    "recordCount": 10,
    "relativePath": "data/export/fish_all.txt"
  }
}
~~~

参数错误响应：

~~~json
{
  "code": 400,
  "message": "文件名不能包含路径分隔符",
  "data": null
}
~~~

当前查询结果为空时：

~~~json
{
  "code": 400,
  "message": "当前查询结果为空，请先查询再导出",
  "data": null
}
~~~

文件写入失败响应：

~~~json
{
  "code": 500,
  "message": "导出失败：文件写入失败",
  "data": null
}
~~~

处理规则：

- 需要 ADMIN 权限，请求 data 必须携带有效 `sessionId`
- `scope` 只允许 `CURRENT_RESULT` 或 `ALL_DATA`
- `CURRENT_RESULT` 使用请求中的 `fishList`；空列表返回 400“当前查询结果为空，请先查询再导出”
- `ALL_DATA` 使用服务器当前完整工作数据
- 导出文件统一保存到 `data/export/`
- 导出文件不能覆盖 `data/fish_real.txt`，即使 `fileName` 传 `fish_real.txt` 也只写入 `data/export/fish_real.txt`
- 文件名不能包含 `/`、`\`、`..` 等路径穿越字符
- 导出文件使用 UTF-8 编码，保持标准八列格式
- 导出成功后不清除未保存状态
- 无论成功、参数错误还是写入失败，服务器都必须返回完整 JSON 并 flush，不能无响应

## 14. REFRESH，刷新服务器数据

客户端请求：

~~~json
{
  "type": "REFRESH",
  "data": {}
}
~~~

服务器成功响应：

~~~json
{
  "code": 200,
  "message": "刷新成功",
  "data": {
    "dataVersion": 5,
    "lastModifiedBy": "管理员",
    "lastModifiedAt": "2026-12-29 10:00:00",
    "recordCount": 10,
    "fishList": [
      {
        "id": "F0001",
        "nameCn": "大黄鱼",
        "scientificName": "Larimichthys crocea",
        "family": "石首鱼科",
        "habitat": "近岸",
        "maxLengthCm": 80.0,
        "sourceRef": "https://example.com",
        "description": "鱼类描述"
      }
    ]
  }
}
~~~

说明：
- REFRESH 用于重新获取服务器当前唯一工作数据，客户端刷新时不能使用本地旧缓存
- data 包含 dataVersion（数据版本，每次 ADD、UPDATE、DELETE、OPEN、RESTORE 成功后加 1）、
  lastModifiedBy（最后修改人昵称）、lastModifiedAt（最后修改时间）、
  recordCount（记录数）和 fishList（鱼类列表）
- 服务器尚无修改记录时 lastModifiedBy 和 lastModifiedAt 为 "-"
- 无数据时 fishList 为空数组



## 15. CHAT，聊天消息

客户端发送请求（登录后才能发送）：

~~~json
{
  "type": "CHAT",
  "data": {
    "action": "SEND",
    "sessionId": "S001",
    "messageId": "M001",
    "content": "我已经修改了大黄鱼资料",
    "sendTime": "2026-12-29 10:00:00"
  }
}
~~~

服务器先广播 CHAT_MESSAGE 给所有在线客户端（包含发送者）：

~~~json
{
  "code": 200,
  "message": "收到聊天消息",
  "data": {
    "event": "CHAT_MESSAGE",
    "messageId": "M001",
    "senderId": "C001",
    "username": "admin",
    "nickname": "管理员",
    "content": "我已经修改了大黄鱼资料",
    "sendTime": "2026-12-29 10:00:00"
  }
}
~~~

再给发送者单独返回 CHAT_ACK，只表示发送成功：

~~~json
{
  "code": 200,
  "message": "发送成功",
  "data": {
    "event": "CHAT_ACK",
    "messageId": "M001"
  }
}
~~~

失败响应：

~~~json
{
  "code": 400,
  "message": "聊天内容不能为空",
  "data": null
}
~~~

聊天规则：

- action 必须为 SEND，其他值返回 400
- sessionId 必须有效，未登录、会话失效或连接已断开返回 401
- 消息内容不能为空，不能超过 500 个字符，违反时返回 400
- messageId 由客户端生成，缺失时由服务器生成，保证一次消息唯一
- username 和 nickname 由服务器从登录会话中获取，不信任客户端传入值
- CHAT_MESSAGE 是服务器异步推送事件，统一负责显示聊天内容；
  CHAT_ACK 只用于确认发送成功，客户端不要把两者当作两条聊天消息显示（可用 messageId 去重）
- sendTime 为空时由服务器生成
- 广播时某个客户端发送失败只移除该客户端，不影响其他客户端

## 16. ANNOTATION，鱼类批注

添加批注请求：

~~~json
{
  "type": "ANNOTATION",
  "data": {
    "action": "ADD",
    "fishId": "F0001",
    "nickname": "学生A",
    "content": "需要进一步核对体长来源",
    "createdAt": "2026-12-25 20:00:00"
  }
}
~~~

查询批注请求：

~~~json
{
  "type": "ANNOTATION",
  "data": {
    "action": "LIST",
    "fishId": "F0001"
  }
}
~~~

服务器成功响应：

~~~json
{
  "code": 200,
  "message": "批注操作成功",
  "data": {
    "fishId": "F0001",
    "annotations": [
      {
        "fishId": "F0001",
        "nickname": "学生A",
        "content": "需要进一步核对体长来源",
        "createdAt": "2026-12-25 20:00:00"
      }
    ]
  }
}
~~~

批注规则：

- action 为 ADD 时添加批注，为 LIST 时查询批注
- fishId 必须存在，不存在时返回 404
- content 不能为空，为空时返回 400
- 批注按 fishId 关联，只显示当前鱼类的批注
- createdAt 为空时由服务器生成
- 批注当前保存在服务器内存中

## 17. OPEN / SAVE_AS / BACKUP / RESTORE，文件管理补充接口

文件目录约定：

~~~text
data/
├── fish_real.txt          # 当前主数据文件
├── backup/                # 备份文件
└── export/                # 导出文件
~~~

文件名规则：

- 只允许安全的相对文件名，不得包含 `/`、`\` 或 `..` 等路径穿越字符
- 所有数据文件使用 UTF-8 编码，保留标准八列格式
- 导出文件不能覆盖当前主数据文件

### 17.1 OPEN，打开文件

~~~json
{
  "type": "OPEN",
  "data": {
    "fileName": "fish_real.txt"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "打开文件成功",
  "data": {
    "fileName": "fish_real.txt",
    "recordCount": 10
  }
}
~~~

失败响应示例：

~~~json
{
  "code": 400,
  "message": "文件格式错误",
  "data": null
}
~~~

打开成功后替换当前工作数据并清除未保存标记；读取或校验失败时保留原工作数据。

### 17.2 SAVE_AS，另存为

~~~json
{
  "type": "SAVE_AS",
  "data": {
    "fileName": "fish_new.txt"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "另存为成功",
  "data": {
    "fileName": "fish_new.txt",
    "recordCount": 10
  }
}
~~~

另存为成功后当前工作文件路径切换为新文件并清除未保存标记；失败时保持原路径不变。

### 17.3 BACKUP，备份

~~~json
{
  "type": "BACKUP",
  "data": {}
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "备份成功",
  "data": {
    "fileName": "fish_20261227_160000.txt"
  }
}
~~~

备份文件保存到 `data/backup/`，文件名由服务器自动生成（带时间戳）；
备份成功不清除未保存标记。

### 17.4 RESTORE，恢复备份

~~~json
{
  "type": "RESTORE",
  "data": {
    "fileName": "fish_20261227_160000.txt"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "恢复成功",
  "data": {
    "fileName": "fish_20261227_160000.txt",
    "recordCount": 10
  }
}
~~~

恢复前先校验文件，校验成功后才替换当前工作数据；恢复失败时原数据不变。
恢复只替换内存中的当前工作数据，客户端显示未保存标记，用户确认后再执行 SAVE。

## 18. LOGIN，登录

### 18.1 角色和权限

系统设置 USER、ADMIN 两种角色：

| 角色 | 说明 |
|---|---|
| USER | 普通用户，进行资料查询和协作 |
| ADMIN | 管理员，拥有完整管理权限 |

权限矩阵：

| 功能 | USER | ADMIN |
|---|---:|---:|
| 登录和退出 | 允许 | 允许 |
| 查询鱼类 | 允许 | 允许 |
| 查看详情、图片和对比 | 允许 | 允许 |
| 聊天和批注 | 允许 | 允许 |
| 新增鱼类 | 不允许 | 允许 |
| 修改鱼类 | 不允许 | 允许 |
| 删除鱼类 | 不允许 | 允许 |
| 打开、保存和另存为 | 不允许 | 允许 |
| 备份和恢复 | 不允许 | 允许 |
| 导出全部数据 | 不允许 | 允许 |
| 查看服务器日志 | 不允许 | 允许 |

权限由服务器判断。客户端隐藏按钮只用于改善体验，不能代替服务器端权限校验。

必须校验权限的接口：ADD、UPDATE、DELETE、OPEN、SAVE、SAVE_AS、BACKUP、RESTORE、EXPORT、VIEW_LOGS。
调用这些接口时 data 中必须携带 sessionId，服务器按以下流程校验：

~~~text
读取 sessionId
→ 检查会话是否存在
→ 检查会话是否有效
→ 获取当前角色
→ 判断是否拥有当前权限
→ 有权限则执行
→ 无权限返回 403
~~~

未携带 sessionId 或会话失效时返回 401：

~~~json
{
  "code": 401,
  "message": "未登录或会话已失效，请重新登录",
  "data": null
}
~~~

角色没有权限时返回 403：

~~~json
{
  "code": 403,
  "message": "当前角色没有执行该操作的权限",
  "data": null
}
~~~

### 18.2 登录请求

初始账号（密码只保存在 data/users.json 的 SHA-256 哈希中，服务器不保存明文密码）：

| 用户名 | 密码 | 角色 |
|---|---|---|
| admin | admin123 | ADMIN |
| student | student123 | USER |
| disabled | disabled123 | USER（enabled=false，登录返回 403） |

客户端请求：

~~~json
{
  "type": "LOGIN",
  "data": {
    "username": "student",
    "password": "student123"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "登录成功",
  "data": {
    "sessionId": "S001",
    "clientId": "C001",
    "username": "student",
    "nickname": "学生",
    "role": "USER",
    "permissions": [
      "QUERY",
      "GET_DETAIL",
      "CHAT",
      "ANNOTATION",
      "REFRESH"
    ]
  }
}
~~~

失败响应：

~~~json
{
  "code": 401,
  "message": "用户名或密码错误",
  "data": null
}
~~~

- 用户名或密码错误返回 401
- enabled 为 false 的账号登录返回 403（账号已被禁用）
- 同一连接重复登录时旧会话自动失效

## 19. LOGOUT，退出登录

客户端请求：

~~~json
{
  "type": "LOGOUT",
  "data": {
    "sessionId": "S001"
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "退出成功",
  "data": null
}
~~~

退出后服务器删除会话，原 sessionId 不能继续调用需要权限的接口。
重复退出同样返回 200（幂等）。

## 20. VIEW_LOGS，查看服务器日志

只有 ADMIN 可以调用，USER 调用时返回 403。

客户端请求：

~~~json
{
  "type": "VIEW_LOGS",
  "data": {
    "sessionId": "S002",
    "date": "2026-12-28",
    "keyword": "LOGIN",
    "page": 1,
    "pageSize": 50
  }
}
~~~

成功响应：

~~~json
{
  "code": 200,
  "message": "日志查询成功",
  "data": {
    "total": 20,
    "page": 1,
    "pageSize": 50,
    "records": [
      "2026-12-28 10:30:00 INFO clientId=C001 username=student role=USER action=LOGIN target=- result=SUCCESS note=-"
    ]
  }
}
~~~

字段说明：

| 字段 | 类型 | 说明 |
|---|---|---|
| date | String | 查询日期（yyyy-MM-dd），为空表示不限制 |
| keyword | String | 关键词，不区分大小写包含匹配，为空表示不限制 |
| page | int | 页码，从 1 开始，缺省为 1 |
| pageSize | int | 每页条数，缺省为 50，最大 200 |
| total | int | 匹配日志总数 |
| records | String[] | 当前页日志行，最新的日志在前 |

每条日志至少包含：时间、级别、clientId、username、角色、操作、目标、结果、说明。
日志中不记录明文密码、passwordHash 和完整敏感 sessionId。

## 21. 接口变更要求

- 新增接口前必须通知前后端成员
- 修改字段名时必须同步修改 common 和客户端、服务器
- 删除接口前必须确认没有代码继续使用
- 每个接口必须补充至少一个成功测试和一个失败测试
- 接口变更后更新本文件和测试记录

