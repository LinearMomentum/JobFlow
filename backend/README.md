# JobFlow Backend

Spring Boot 3.5 + Java 21 + PostgreSQL 16 + Flyway。

## 前置条件

- JDK 21（项目按 Java 21 LTS 构建）
- Maven 3.10.x（当前机器安装在 `Z:\maven\apache-maven-3.10.1`）
- PostgreSQL 16（通过项目 `deploy/docker-compose.yml` 启动）

## 启动数据库

在项目根目录执行：

```powershell
docker compose -f deploy/docker-compose.yml up -d
```

默认连接信息：

```text
jdbc:postgresql://127.0.0.1:5432/jobflow
username: jobflow
password: jobflow_local_dev
```

可通过环境变量覆盖：

```text
DB_URL
DB_USERNAME
DB_PASSWORD
SERVER_PORT
JOBFLOW_UPLOAD_DIR
```

## 启动后端

在 `backend/` 目录执行：

```powershell
mvn spring-boot:run
```

默认使用 `local` profile，端口 `8080`，仅监听 `127.0.0.1`。

开发模式（允许 Vite 的 CORS）：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

## 构建与测试

项目与轮次接口回归测试需要 Docker。在 `backend/` 下运行 `mvn -Dtest=ProjectApiIntegrationTest test`，Testcontainers 会启动独立的 PostgreSQL 测试库。

```powershell
mvn clean test
mvn clean package
```

## 本地地址

- 健康检查：`http://127.0.0.1:8080/actuator/health`
- Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`
- OpenAPI JSON：`http://127.0.0.1:8080/v3/api-docs`

## 目录说明

```text
src/main/java/com/jobflow/
├─ common/          # 配置、错误、统一响应、Query Port
├─ platform/        # 文件存储、通用异步任务
├─ ai/              # S2 AI 接入、S3 上下文组装
├─ project/         # M1
├─ selfintro/       # M2
├─ reverse/         # M3
├─ interview/       # M4
├─ airecord/        # M5
├─ mock/            # M6
├─ questionbank/    # M7
└─ qualification/   # M8
```

每个业务模块后续按 `api` / `application` / `domain` / `infrastructure` 分层。

## 数据库迁移

- Flyway 迁移目录：`src/main/resources/db/migration`
- 初始基线：`V1__init.sql`；后续变更通过 `V2`–`V8` 迁移追加（V6 面试时刻、V7 应聘平台、V8 面试链接）
- 项目根目录 `schema.sql` 为当前完整 schema，供阅读和新建库参考
- 应用启动时自动执行迁移；请勿同时手动执行 `schema.sql`，避免与 Flyway 冲突。

## Maven Wrapper

当前使用本机 Maven。如需生成项目自带 Wrapper，可执行：

```powershell
mvn -N wrapper:wrapper -Dmaven=3.10.1
```
