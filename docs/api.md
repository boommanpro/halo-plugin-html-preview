# API

## 管理接口

所有管理接口挂在前缀 `/apis/console.api.html-preview.halo.run/v1alpha1` 下，仅 super-admin 可访问。

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/projects` | 上传新项目。multipart 字段：`file`（必填，zip）、`slug`（可选）、`displayName`（可选） |
| `GET` | `/projects` | 列出所有项目 |
| `GET` | `/projects/{name}` | 获取单个项目 |
| `PUT` | `/projects/{name}/replace` | 更新已存在项目的文件，multipart：`file`（必填）、`displayName`（可选）。slug 不变，旧文件被清理 |
| `DELETE` | `/projects/{name}` | 删除项目，磁盘文件一并清理 |

## slug 规则

上传时可指定 slug，需匹配 `^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$`；不填则自动生成 8 位随机串。同名 slug 已存在时上传会被拒绝，需走「更新」接口。

## 公开预览路由

匿名访问，不需要鉴权：

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/preview/{slug}` | 重定向到 index.html |
| `GET` | `/preview/{slug}/` | 返回 index.html |
| `GET` | `/preview/{slug}/**` | 返回项目内任意静态文件 |
