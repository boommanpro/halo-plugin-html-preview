# halo-plugin-html-preview

把 zip 打包的纯前端项目（HTML / CSS / JS / 图片）一键发布为公开静态站点的 [Halo](https://halo.run) 插件，访问路径形如 `/preview/{slug}/`。

- **演示站**：<https://boommanpro.cn/>（站内 `/preview/{slug}/` 页面由本插件提供）
- **主主题**：[halo-theme-boommanpro](https://github.com/boommanpro/halo-theme-boommanpro)
- **环境要求**：Halo `>= 2.20.0`

## 截图

| 项目管理 | 上传对话框 |
|:---:|:---:|
| ![项目管理](screenshots/03-project-management.png) | ![上传对话框](screenshots/04-upload-dialog.png) |

| 预览站点 | 子页面 |
|:---:|:---:|
| ![预览站点](screenshots/05-preview-site.png) | ![子页面](screenshots/06-preview-subpage.png) |

## 特性

- **上传即发布**：上传 zip 后立即获得 `/preview/{slug}/` 公开链接
- **slug 可自定义**：不填则自动生成；slug 不可重复，更新时保持不变
- **在线更新**：重新上传即可替换，旧文件被清理，链接不变
- **安全防护**：解压时逐项校验路径，限制单文件大小、文件数与总大小
- **卡片网格管理页**：统计、预览、复制链接、更新、删除

## 安装与使用

1. 从 [Releases](https://github.com/boommanpro/halo-plugin-html-preview/releases) 下载 `halo-plugin-html-preview-x.y.z.jar`
2. Halo Console → **插件** → **安装** → 上传 JAR，启用插件
3. 在插件的 **项目管理** 页上传 zip（根目录需包含 `index.html`），可指定 slug
4. 访问 `/preview/{slug}/`，或在管理页复制链接

## 限制

- zip 根目录必须包含 `index.html`
- 单个 zip 与单个文件均 ≤ 50 MB
- 项目内文件数 ≤ 5000，解压总大小 ≤ 200 MB

## 隐私说明

本插件不收集任何用户数据，不上报遥测，不依赖第三方服务。上传的项目解压后存放在 Halo 服务器本地（默认 `~/.halo2/html-projects/{slug}/`），并通过 `/preview/{slug}/` 对所有访客公开，请勿上传含敏感信息的文件。

## 构建

需要 JDK 21+ 和 Node.js 22+。

```bash
./gradlew build -x test
```

产物为 `build/libs/halo-plugin-html-preview-x.y.z.jar`。

## 文档

- [API](docs/api.md)：管理接口与公开预览路由
- [开发指南](docs/development.md)：项目结构、本地开发、配置项、安装 / 升级 / 卸载

## 许可

[MIT](LICENSE)
