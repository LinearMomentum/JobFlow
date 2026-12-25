# JobFlow

面试准备与复盘工具：Vue 3 单页前端 + Spring Boot 模块化单体后端 + PostgreSQL 16。

[日本語版 README](README.ja.md)

## 目录结构

```text
JobFlow/
├─ backend/       # Spring Boot 3.x / Java 21
├─ frontend/      # Vue 3 + TypeScript + Vite
├─ deploy/        # PostgreSQL Docker Compose
├─ scripts/       # 本地环境脚本
├─ data/          # 本地附件目录（运行时生成，不提交）
├─ docs/          # 三层设计文档（中文 / 日文）
├─ prototype/     # 交互原型（设计参考）
└─ *.md           # 需求、架构、数据库、API 设计文档
```

## 环境要求

- JDK 21 LTS
- Maven 3.10.x
- Node.js 20.19+
- Docker Desktop（PostgreSQL 16）
- PostgreSQL 16（由 Docker 提供）

## 一键启动

以下命令在项目根目录执行。

双击 `scripts\start-jobflow.cmd`，或在 PowerShell 执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\start-jobflow.ps1"
```

脚本会自动检查 JDK 21 / Maven / npm / Docker，启动 PostgreSQL、后端和前端，等待健康检查通过后打开浏览器。

## 一键停止

双击 `scripts\stop-jobflow.cmd`，或在 PowerShell 执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1"
```

默认只关闭前端（端口 5173）和后端（端口 8080），保留 PostgreSQL。

```powershell
# 同时停止 PostgreSQL（保留数据卷）
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1" -IncludeDatabase

# 端口被非预期进程占用时强制停止
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\stop-jobflow.ps1" -Force
```

## 手动启动

### 1. 启动数据库

```powershell
docker compose -f deploy/docker-compose.yml up -d
```

默认连接：

```text
jdbc:postgresql://127.0.0.1:5432/jobflow
username: jobflow
password: jobflow_local_dev
```

### 2. 启动后端

```powershell
cd backend
mvn spring-boot:run
```

- 默认 profile：`local`
- 地址：`http://127.0.0.1:8080`
- 健康检查：`http://127.0.0.1:8080/actuator/health`
- Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`

开发模式（Vite 代理 / CORS）：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

### 3. 启动前端

```powershell
cd frontend
npm install
npm run dev
```

- 地址：`http://localhost:5173`
- Vite 将 `/api` 代理到 `http://127.0.0.1:8080`

## 数据库迁移

后端启动时由 Flyway 自动执行 `backend/src/main/resources/db/migration` 下的迁移脚本。`V1__init.sql` 是初始基线，后续变更通过 `V2`–`V8` 等迁移追加；项目根目录 `schema.sql` 为当前完整 schema，供阅读和新建库参考。

不要同时手动执行 `schema.sql`，否则会与 Flyway 冲突。

## 当前基础工程范围

- 后端：Spring Boot 骨架、统一响应/错误码、全局异常处理、requestId 日志、CORS、异步线程池、本地文件存储、Flyway 基线、Actuator、Swagger。
- 前端：布局、路由骨架、导航、中文/日本語切换、Element Plus、Pinia、Axios 统一实例、API 类型、页面占位。
- 数据库：PostgreSQL 16 Docker Compose、命名卷、健康检查、仅本机端口映射。

## 项目与面试轮次

新建或编辑项目时可填写应聘平台。列表只显示地址中的地段，概览保留完整地址。每轮面试可单独填写开始时间和会议链接，在概览中可直接打开下一轮的链接。

[回归测试命令与覆盖范围](docs/设计/03-详细设计/07-测试设计.md)

## 文档

- 中文设计文档：根目录 `*.md`
- 日文设计文档：[docs/ja/README.md](docs/ja/README.md)
- 交互原型：[prototype/](prototype/)

## 安全说明

- 不要提交 `.env`、`data/` 或真实 API Key。
- 开发默认数据库密码仅用于本地环境，生产或公开部署请通过环境变量覆盖。
- AI API Key 由应用加密存储；本地主密钥位于 `data/.ai-key`，该目录已被忽略。

## 许可证

[MIT](LICENSE)
