# 开发指南

halo-plugin-html-preview 的项目结构、构建、本地开发与配置项。

## 项目结构

```text
halo-plugin-html-preview/
├── src/main/java/run/halo/htmlpreview/
│   ├── HtmlPreviewPlugin.java         # 插件入口
│   ├── extension/HtmlProject.java    # Extension 模型（GVK: html-preview.halo.run/v1alpha1）
│   ├── endpoint/
│   │   ├── HtmlProjectEndpoint.java   # 管理 API（super-admin 限定）
│   │   └── PublicPreviewRouter.java   # 公开预览路由（匿名）
│   ├── service/
│   │   ├── HtmlProjectService.java    # 上传/更新/删除/列表
│   │   ├── ProjectStorage.java        # 磁盘存储根目录管理
│   │   ├── ZipExtractor.java          # 安全解压 + 统计
│   │   └── PathGuard.java             # 路径/zip entry 安全守卫
│   └── dto/ProjectVo.java             # API 返回模型
├── src/main/resources/
│   ├── plugin.yaml                    # 插件元数据
│   └── extensions/role-template-anonymous.yaml  # 匿名访问 role
├── ui/                                # Console 前端（Vue 3 + Vite）
│   ├── src/
│   │   ├── index.ts                   # 插件入口（definePlugin）
│   │   └── views/ProjectManagementTab.vue  # 项目管理标签页
│   ├── package.json
│   └── vite.config.ts
├── build.gradle                       # 依赖 + haloPlugin devtools 配置
├── gradle.properties
└── settings.gradle
```

## 构建

需要 JDK 21+ 和 Node.js 22+（用于构建前端）。

```bash
./gradlew build -x test
```

前端单独构建（已包含在 `./gradlew build` 中）：

```bash
cd ui
pnpm install
pnpm run build     # 输出到 build/resources/main/console/{main.js,style.css}
```

## 本地开发

`build.gradle` 已配置 `run.halo.plugin.devtools` 0.6.2，使用 Docker 跑 Halo 2.25.0：

```bash
./gradlew haloServer    # 启动 Halo（默认端口 8090，管理员 admin/admin）
```

插件以 dev mode 加载，直接读取 `build/classes/java/main/` 和 `build/resources/main/`，修改 Java 或前端后 `./gradlew build` 即可热加载。

## 配置项

通过 Halo 配置文件覆盖默认值：

| 配置 | 默认值 | 说明 |
|---|---|---|
| `halo.plugin.html-preview.storage-root` | `~/.halo2/html-projects` | 项目文件存储根目录 |

## 安装 / 升级 / 卸载

| 操作 | 行为 |
|---|---|
| 安装 | 注册 `HtmlProject` Extension、注册管理与预览路由，不影响已有数据 |
| 启用 | 路由生效，可上传 / 预览项目 |
| 禁用 | 路由失效，已上传项目保留在磁盘上但无法访问 |
| 卸载 | 删除 `HtmlProject` Extension 资源，**磁盘上的项目文件不会自动删除**（可手动清理 `~/.halo2/html-projects/`） |
| 升级 | 兼容已有 Extension 数据；若结构有破坏性变更，会在版本说明中显式提示 |

## 安全与限制

- zip 解压时逐 entry 校验，含 `..`、绝对路径、反斜杠或 NUL 的一律拒绝
- 单个 zip ≤ 50 MB，单个 entry ≤ 50 MB
- 项目内文件数 ≤ 5000，解压总大小 ≤ 200 MB
- zip 根目录必须包含 `index.html`

## 技术栈

- Halo SDK 2.25.0
- Java 21 + Spring WebFlux
- Vue 3 + Vite 5 + `@halo-dev/ui-plugin-bundler-kit`
- Lombok
