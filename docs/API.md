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
| QUERY | 客户端 → 服务器 | 组合查询鱼类资料 |
| GET_DETAIL | 客户端 → 服务器 | 获取单条鱼类详情 |
| ADD | 客户端 → 服务器 | 新增鱼类资料 |
| UPDATE | 客户端 → 服务器 | 修改鱼类资料 |
| DELETE | 客户端 → 服务器 | 删除鱼类资料 |
| OPEN | 客户端 → 服务器 | 打开指定数据文件 |
| SAVE | 客户端 → 服务器 | 保存服务器当前数据 |
| SAVE_AS | 客户端 → 服务器 | 当前数据另存为新文件 |
| BACKUP | 客户端 → 服务器 | 备份服务器当前数据 |
| RESTORE | 客户端 → 服务器 | 从备份文件恢复数据 |
| EXPORT | 客户端 → 服务器 | 导出数据 |
| REFRESH | 客户端 → 服务器 | 重新获取服务器数据 |
| CHAT | 双向 | 发送和接收聊天消息 |
| ANNOTATION | 客户端 → 服务器 | 新增或查询鱼类批注 |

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

- keyword 可以匹配中文名、学名和描述
- family 和 habitat 支持精确匹配
- 多个条件同时存在时使用 AND
- 空的 maxLengthCm 排在有数值的记录之后
- 没有查询结果时返回空数组，不作为服务器错误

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
/*
*图片路径约定：
* Fish 模型不包含 imagePath 字段
* 客户端按 id 拼接图片路径：images/{id}.jpg，例如 F0001 -> images/F0001.jpg
* 如果图片不存在，客户端显示提示或占位图，不影响其他字段显示
*/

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

## 12. OPEN，打开数据文件

客户端请求：

~~~json
{
  "type": "OPEN",
  "data": {
    "fileName": "fish_real.txt"
  }
}
~~~

服务器成功响应：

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

处理规则：

- fileName 只能是 data 目录下的安全文件名，不允许路径穿越
- 服务器读取完整文件并逐条校验，全部校验成功后才替换当前工作数据
- 读取或格式错误时保留原来的工作数据，返回明确错误提示
- 打开成功后当前工作文件切换为该文件，并清除未保存状态

## 13. SAVE，保存数据

客户端请求：

~~~json
{
  "type": "SAVE",
  "data": {
    "fileName": "fish_real.txt"
  }
}
~~~

服务器成功响应：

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

- 服务器保存当前完整工作数据到 data 目录下的指定文件
- 先写入临时文件，校验写入成功后再替换目标文件，不产生半截文件
- 文件写入成功后才清除未保存状态
- 保存失败时保留原文件、内存数据和未保存标记

## 14. SAVE_AS，另存为

客户端请求：

~~~json
{
  "type": "SAVE_AS",
  "data": {
    "fileName": "fish_new.txt"
  }
}
~~~

服务器成功响应：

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

处理规则：

- 将当前完整工作数据写入 data 目录下的新文件
- 另存为成功后，当前工作文件路径切换为新文件，并清除未保存状态
- 另存为失败时不能改变当前工作文件路径
- 目标文件名与当前工作文件相同会被拒绝，避免未经二次确认覆盖正在编辑的主文件

## 15. BACKUP，备份数据

客户端请求：

~~~json
{
  "type": "BACKUP",
  "data": {}
}
~~~

服务器成功响应：

~~~json
{
  "code": 200,
  "message": "备份成功",
  "data": {
    "fileName": "fish_20261227_160000.txt"
  }
}
~~~

处理规则：

- 备份当前完整工作数据到 data/backup/ 目录
- 自动生成带时间的文件名 fish_yyyyMMdd_HHmmss.txt，同名时追加序号
- 备份成功后不清除未保存状态

## 16. RESTORE，恢复备份

客户端请求：

~~~json
{
  "type": "RESTORE",
  "data": {
    "fileName": "fish_20261227_160000.txt"
  }
}
~~~

服务器成功响应：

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

处理规则：

- fileName 只能是 data/backup/ 目录下的备份文件名
- 恢复前先完整校验备份文件，校验成功后才替换当前工作数据
- 校验失败时原工作数据保持不变
- 恢复只替换内存中的当前工作数据，服务器标记为未保存，用户确认后执行 SAVE 才会写入主文件
- 恢复会改变当前工作数据，服务器记录日志

## 17. EXPORT，导出数据

导出当前查询结果：

~~~json
{
  "type": "EXPORT",
  "data": {
    "scope": "CURRENT_RESULT",
    "fileName": "fish_query_result.txt",
    "fishList": []
  }
}
~~~

导出全部资料：

~~~json
{
  "type": "EXPORT",
  "data": {
    "scope": "ALL_DATA",
    "fileName": "fish_all.txt"
  }
}
~~~

服务器成功响应：

~~~json
{
  "code": 200,
  "message": "导出成功",
  "data": {
    "fileName": "fish_query_result.txt",
    "recordCount": 3
  }
}
~~~

scope 取值：

| 值 | 含义 |
|---|---|
| CURRENT_RESULT | 导出当前查询结果，数据由客户端 fishList 提供 |
| ALL_DATA | 导出服务器全部鱼类资料 |

处理规则：

- 导出文件统一保存到 data/export/ 目录，保留八列格式
- 导出当前结果不能覆盖正在编辑的主数据文件
- 导出全部资料必须使用服务器当前完整数据
- 导出成功后不清除未保存状态

## 18. REFRESH，刷新服务器数据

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
  "data": [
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
~~~

说明：
- REFRESH 用于重新获取服务器当前完整最新数据
- 返回结构与 QUERY 相同
- 无数据时返回空数组



## 19. CHAT，聊天消息

客户端请求：

~~~json
{
  "type": "CHAT",
  "data": {
    "nickname": "学生A",
    "message": "我已经修改了大黄鱼资料",
    "sendTime": "2026-12-25 20:00:00"
  }
}
~~~

服务器将消息广播给其他在线客户端：

~~~json
{
  "code": 200,
  "message": "收到聊天消息",
  "data": {
    "nickname": "学生A",
    "message": "我已经修改了大黄鱼资料",
    "sendTime": "2026-12-25 20:00:00"
  }
}
~~~

## 20. ANNOTATION，鱼类批注

客户端请求：

~~~json
{
  "type": "ANNOTATION",
  "data": {
    "fishId": "F0001",
    "nickname": "学生A",
    "content": "需要进一步核对体长来源",
    "createdAt": "2026-12-25 20:00:00"
  }
}
~~~

批注按鱼类 id 保存，客户端查看详情时可以加载对应批注。

## 21. 接口变更要求

- 新增接口前必须通知前后端成员
- 修改字段名时必须同步修改 common 和客户端、服务器
- 删除接口前必须确认没有代码继续使用
- 每个接口必须补充至少一个成功测试和一个失败测试
- 接口变更后更新本文件和测试记录

