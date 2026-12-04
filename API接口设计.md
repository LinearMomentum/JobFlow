# JobFlow API 接口设计 v1.0

> 依据：`JobFlow-功能模块梳理-v1.0.md`、`整体架构设计.md`、`数据库设计.md`、`schema.sql`、`api-rules.md`
> 状态：已确认（2026-12-01 修订：SPI / JLPT N1、共用材料、练习历史）
> 日期：2026-11-29
> 范围：接口清单、路径、方法、参数、响应、业务规则、统一响应、校验、异常、权限
> 不含：业务代码、数据库表结构变更、前端实现

---

## 0. 设计结论摘要

1. 接口风格：**REST + JSON**，统一前缀 `/api/v1`。
2. JSON 字段使用 **camelCase**；与数据库 `snake_case` 一一对应；派生字段明确标注 `*`（见 3.2）。
3. 统一响应结构：`success` / `data` / `error` / `requestId`；列表统一分页结构。
4. 错误使用 **HTTP 状态码 + 稳定业务错误码**；参数校验错误返回字段级明细。
5. v1 **无登录、无接口级权限**：后端仅监听本机，所有接口在同一本地信任边界内；401/403 暂不使用。
6. AI 操作分为：
   - **同步**：复盘、翻译、逆质问候选/改写、AI 解析、模拟面试出题、连接测试；
   - **异步**：自我介绍初稿、模拟面试点评/报告；通过 `202` + `AiTask` 轮询。
7. 不提供接口：项目 AI 自由聊天、导入历史、用户/权限、面试结果、导出/备份、错题分布分析。
8. 接口总数 **68** 个，按 M1–M8 + S2 分组；详见第 4 节。
9. API-Q1～API-Q8 已确认；模拟面试允许 0 题结束，0 题时持久化通用点评/报告（不调用 AI）。

---

## 1. 通用约定

### 1.1 Base URL

- 本地运行：`http://127.0.0.1:8080/api/v1`
- 开发环境：Vite 将 `/api` 代理到 Spring Boot。
- 本机监听，不对外暴露。

### 1.2 路径与方法

- 路径使用小写名词，资源层级表达归属：
  - `/projects/{projectId}/rounds/{roundId}`
  - `/projects/{projectId}/rounds/{roundId}/qa-items`
- 路径参数用于标识资源；查询参数用于筛选/分页；请求体用于创建/更新。
- 方法语义：
  - `GET`：读取，无业务副作用。
  - `POST`：创建资源或执行非幂等操作（AI 生成、导入、判题、开始/结束模拟）。
  - `PATCH`：部分更新；省略字段保持原值，显式 `null` 清空可空字段。
  - `PUT`：整体替换某个子资源（如问答翻译、反质问列表）。
  - `DELETE`：硬删除。

### 1.3 JSON 命名与数据库映射

- JSON 使用 camelCase，例如：
  - `projectType` ↔ `project.project_type`
  - `plannedDurationMinutes` ↔ `project_round.planned_duration_minutes`
  - `jpQuestionText` ↔ `qa_translation.jp_question_text`
- 不返回数据库内部字段：
  - `project_attachment.stored_name`
  - `project_attachment.relative_path`
  - `ai_config.api_key_encrypted`
  - `question.external_id`
- 响应中可以包含派生字段（如 `projectName`、`roundCount`），这些字段不落库，仅在查询时计算；完整清单见 3.2。
- 未在资源模型中定义的数据库字段不返回；数据库字段变更先由数据库设计确认，再同步到资源模型。

### 1.4 日期与时间

- 日期：`YYYY-MM-DD`（如 `2026-11-28`）。
- 时间戳：ISO 8601，UTC，带 `Z`，如 `2026-11-28T10:15:30Z`。
- 数据库使用 `timestamptz`，前端按本地时区展示。

### 1.5 ID 与分页

- 主键为 `bigint`，JSON 中作为 **number** 返回；本地单用户规模不会超过 JavaScript 安全整数范围。
- 路径中的 ID 必须为正整数。
- 分页参数：
  - `page`：从 **1** 开始，默认 `1`。
  - `pageSize`：默认 `20`，最大 `100`。
- 分页响应：
  ```json
  {
    "items": [],
    "page": 1,
    "pageSize": 20,
    "total": 0,
    "totalPages": 0
  }
  ```
- 非分页列表（轮次、逆质问、问答、消息、附件）直接返回数组。

### 1.6 权限与安全

- v1 无登录、无角色、无 Token；所有接口在本地单用户信任边界内可用。
- 不使用 401/403；若未来开放局域网/远程访问，再增加认证与接口级权限。
- 开发环境 CORS 仅允许 Vite 本地地址；本地运行前后端同源。
- 文件下载按路径中的 `projectId` + `attachmentId` 校验归属，不暴露磁盘路径。
- AI API Key 只写不读；任何接口都不返回明文或密文。
- 错误响应不包含堆栈、SQL、文件路径、系统提示词。

### 1.7 幂等与重复触发

- `GET` 无副作用。
- `POST /answers`、`POST /qa-items`、`POST /qualifications` 等创建操作以数据库自增 ID 区分；重复提交可能产生重复数据，前端需防抖。
- AI 生成场景统一做 single-flight：
  - 异步任务由 `ai_task` 部分唯一索引 + 服务端校验控制；
  - 同步生成使用进程内单飞锁（同一场景 + 同一目标）；
  - 两者统一返回 `409 AI_TASK_ALREADY_RUNNING`。
- 失败重试通过 `POST /ai-tasks/{taskId}/retry` 创建新任务，不复用旧任务。
- 项目/会话删除时，活动任务标记 `interrupted`，执行器写入前校验目标存在。
- 项目域写操作成功后，服务端统一回写 `project.updated_at`（Q-23）。
- 异步任务在业务事务提交后派发，避免任务读取到未提交数据。

### 1.8 硬删除

- 所有删除均为硬删除；删除项目/轮次/问答等按数据库设计第 4 节级联顺序执行。
- 删除接口成功返回 `200` + `data: {"id": ...}`，不使用 204，以保持统一响应结构。

---

## 2. 统一响应、错误与校验

### 2.1 成功响应

```json
{
  "success": true,
  "data": {},
  "error": null,
  "requestId": "2f1c9d0e-..."
}
```

- 创建资源：HTTP `201`。
- 异步任务：HTTP `202`。
- 读取/更新/同步生成/删除：HTTP `200`。

### 2.2 错误响应

```json
{
  "success": false,
  "data": null,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "请求参数校验失败",
    "details": [
      { "field": "companyName", "reason": "不能为空" }
    ]
  },
  "requestId": "2f1c9d0e-..."
}
```

- `code` 稳定、可识别；前端按 code 做 i18n 映射。
- `message` 为可读中文，不用于程序判断。
- `details` 用于字段级错误；非校验错误可为空数组。
- `requestId` 用于日志关联。

### 2.3 HTTP 状态码

| 状态码 | 使用场景 |
|---|---|
| 200 | 读取、更新、同步生成、删除成功 |
| 201 | 创建资源成功（项目、轮次、问答、附件、模拟会话、资格等） |
| 202 | 异步任务已接受（初稿、模拟点评/报告） |
| 400 | 参数校验失败、枚举非法、业务前置条件不满足且属于请求问题 |
| 404 | 项目/轮次/问答/题目/任务等资源不存在 |
| 409 | 状态冲突：轮次上限、AI 未配置、任务执行中、无待采纳版本、无复盘等 |
| 413 | 上传文件过大 |
| 415 | 文件类型不支持 |
| 500 | 未预期服务端错误 |
| 502 | 外部 AI 调用失败/返回异常 |
| 504 | 外部 AI 调用超时 |

> 401/403 在 v1 不使用；无登录、无接口级权限。

### 2.4 业务错误码

| code | HTTP | 场景 |
|---|---|---|
| `VALIDATION_ERROR` | 400 | 字段缺失、格式错误、长度/范围非法 |
| `RESOURCE_NOT_FOUND` | 404 | 通用资源不存在 |
| `PROJECT_NOT_FOUND` | 404 | 项目不存在 |
| `ROUND_NOT_FOUND` | 404 | 轮次不存在 |
| `QA_ITEM_NOT_FOUND` | 404 | 问答不存在 |
| `REVIEW_NOT_FOUND` | 404 | 复盘不存在 |
| `ATTACHMENT_NOT_FOUND` | 404 | 附件不存在 |
| `QUESTION_NOT_FOUND` | 404 | 题目不存在 |
| `WRONG_ITEM_NOT_FOUND` | 404 | 错题不存在 |
| `QUALIFICATION_NOT_FOUND` | 404 | 资格记录不存在 |
| `AI_TASK_NOT_FOUND` | 404 | AI 任务不存在 |
| `TARGET_NOT_FOUND` | 409 | 任务重试时目标项目/会话已删除 |
| `ROUND_LIMIT_REACHED` | 409 | 项目已有 3 轮 |
| `AI_NOT_CONFIGURED` | 409 | AI 未配置或未启用 |
| `AI_TASK_ALREADY_RUNNING` | 409 | 同场景同目标已有活动任务 |
| `AI_TASK_NOT_RETRYABLE` | 409 | 任务状态不是 failed/interrupted |
| `PENDING_OVERWRITE_CONFIRMATION_REQUIRED` | 409 | 已有待采纳版本，未确认覆盖 |
| `SELF_INTRO_PENDING_NOT_FOUND` | 409 | 无待采纳版本可采纳/丢弃 |
| `SELF_INTRO_FINAL_REQUIRED` | 409 | 改写前没有最终版 |
| `SELF_INTRO_FINAL_EXISTS` | 409 | 已有最终版时仍请求“初稿生成” |
| `REVERSE_PREREQUISITE_MISSING` | 409 | 公司型岗位信息/案件型案件信息缺失 |
| `REVERSE_ACTION_NOT_APPLICABLE` | 409 | 候选/改写接口与当前轮次不匹配 |
| `PREVIOUS_REVIEW_REQUIRED` | 409 | 后续轮改写缺少上一轮复盘 |
| `QA_REQUIRED` | 409 | 无问答时请求复盘/翻译 |
| `TRANSLATION_NOT_FOUND` | 409 | 编辑翻译时翻译不存在 |
| `MOCK_REVIEWS_REQUIRED` | 409 | 无任何已保存复盘，不能开始模拟面试 |
| `MOCK_SESSION_ENDED` | 409 | 会话已结束，不能继续答题/出题 |
| `MOCK_ANSWER_REQUIRED` | 409 | 模拟面试翻译时没有任何已回答题目 |
| `MOCK_ANSWER_OUT_OF_ORDER` | 409 | 当前没有待回答的问题 |
| `MOCK_QUESTION_ALREADY_PENDING` | 409 | 上一题尚未回答，不能继续出题 |
| `MOCK_FEEDBACK_NOT_FOUND` | 404 | 点评不存在 |
| `MOCK_REPORT_NOT_FOUND` | 404 | 报告不存在 |
| `NOT_ANSWER_MESSAGE` | 409 | 仅回答消息可保存翻译 |
| `CATEGORY_REQUIRED` | 400 | 按知识点练习但未提供 category |
| `IMPORT_FILE_INVALID` | 400 | CSV 格式/编码/表头非法 |
| `AI_CONFIG_INVALID` | 400 | AI 配置字段不完整/冲突 |
| `UNSUPPORTED_FILE_TYPE` | 415 | 非 Word/CSV 文件 |
| `FILE_TOO_LARGE` | 413 | 超过大小限制 |
| `AI_PROVIDER_ERROR` | 502 | 外部 AI 返回错误 |
| `AI_PROVIDER_TIMEOUT` | 504 | 外部 AI 超时 |
| `INTERNAL_ERROR` | 500 | 未预期错误 |

### 2.5 参数校验规则

- 路径/查询：
  - ID：正整数。
  - `page`：≥1，默认 1。
  - `pageSize`：1–100，默认 20。
  - `keyword`：0–100 字符。
  - 枚举：严格匹配，大小写敏感。
  - 日期：`YYYY-MM-DD`。
- 请求体：
  - 字符串长度不超过数据库字段长度；`text` 类业务文本最大 **100,000** 字符。
  - 问答问题/回答、逆质问正文、模拟消息最大 **20,000** 字符。
  - 题目题干最大 **10,000** 字符；选项最大 **5,000** 字符。
  - `sortOrder`：≥0；未提供时由服务端按数组顺序/末尾追加。
  - 数组：逆质问条目最多 **100** 条。
  - 未知字段默认忽略；关键字段严格校验。
- 文件：
  - Word：`.doc` / `.docx`，最大 **20 MB**。
  - CSV：UTF-8，最大 **10 MB**。
- 服务端校验所有输入，不只依赖前端。

---

## 3. 资源模型

> `*` 表示派生字段，不落库；其余字段与数据库列一一对应（camelCase ↔ snake_case）。

### 3.1 通用模型

#### `Page<T>`

| 字段 | 类型 | 说明 |
|---|---|---|
| `items` | array | 当前页数据 |
| `page` | number | 页码，从 1 开始 |
| `pageSize` | number | 每页条数 |
| `total` | number | 总条数 |
| `totalPages` | number | 总页数 |

#### `AiTask`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `ai_task.id` |
| `taskType` | string | `ai_task.task_type` |
| `targetType` | string | `ai_task.target_type` |
| `targetId` | number | `ai_task.target_id` |
| `projectId` | number/null | `ai_task.project_id` |
| `status` | string | `ai_task.status` |
| `errorCode` | string/null | `ai_task.error_code` |
| `errorMessage` | string/null | `ai_task.error_message` |
| `createdAt` | string | `ai_task.created_at` |
| `updatedAt` | string | `ai_task.updated_at` |
| `startedAt` | string/null | `ai_task.started_at` |
| `finishedAt` | string/null | `ai_task.finished_at` |

### 3.2 项目域模型

#### `ProjectListItem`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project.id` |
| `projectName` * | string | `company_name` + 当前类型名称 |
| `projectType` | string | `project.project_type` |
| `companyName` | string | `project.company_name` |
| `jobTitle` / `caseTitle` | string/null | 对应字段 |
| `roundCount` * | number | `count(project_round)` |
| `nextInterviewDate` | string/null | 查询时取该项目 `interview_date >= 今日` 的最小值；无后续面试为 `null` |
| `updatedAt` | string | `project.updated_at` |

#### `Project`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project.id` |
| `projectType` | string | `project.project_type` |
| `companyName` | string | `project.company_name` |
| `companyNature` | string/null | `project.company_nature` |
| `companyAddress` | string/null | `project.company_address` |
| `companyScope` | string/null | `project.company_scope` |
| `jobTitle` | string/null | `project.job_title` |
| `jobDescription` | string/null | `project.job_description` |
| `caseTitle` | string/null | `project.case_title` |
| `caseDescription` | string/null | `project.case_description` |
| `projectName` * | string | 派生 |
| `roundCount` * | number | 派生 |
| `createdAt` | string | `project.created_at` |
| `updatedAt` | string | `project.updated_at` |

#### `CreateProjectResult`

| 字段 | 类型 | 说明 |
|---|---|---|
| `project` | `Project` | 新项目 |
| `selfIntroDraftTaskId` * | number/null | 非首个项目且 AI 已配置时的初稿任务 |

#### `Round`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_round.id` |
| `projectId` | number | `project_round.project_id` |
| `roundNo` | number | `project_round.round_no` |
| `name` | string | `project_round.name` |
| `interviewDate` | string | `project_round.interview_date` |
| `plannedDurationMinutes` | number | `project_round.planned_duration_minutes` |
| `status` * | string | `not_recorded` / `recorded` / `reviewed` |
| `qaCount` * | number | 该轮问答数 |
| `hasReview` * | boolean | 是否存在 `round_review` |
| `createdAt` | string | `project_round.created_at` |
| `updatedAt` | string | `project_round.updated_at` |

#### `ProjectOverview`

| 字段 | 类型 | 说明 |
|---|---|---|
| `project` | `Project` | 项目详情 |
| `rounds` | `Round[]` | 按 `roundNo` 升序 |
| `selfIntro` | `SelfIntroSummary` | 自我介绍状态 |
| `aiRecord` | object | `{ lastUpdatedAt: string/null, count: number }` * |

#### `SelfIntroSummary`

| 字段 | 类型 | 来源 |
|---|---|---|
| `draftStatus` | string | `project_self_intro.draft_status` |
| `hasFinal` * | boolean | `final_content != null` |
| `hasPending` * | boolean | `pending_content != null` |
| `pendingGeneratedAt` | string/null | `project_self_intro.pending_generated_at` |
| `draftTaskId` * | number/null | 该目标最近一个 `self_intro_initial` 任务 |

#### `SelfIntro`

| 字段 | 类型 | 来源 |
|---|---|---|
| `finalContent` | string/null | `project_self_intro.final_content` |
| `pendingContent` | string/null | `project_self_intro.pending_content` |
| `pendingSource` | string/null | `project_self_intro.pending_source` |
| `draftStatus` | string | `project_self_intro.draft_status` |
| `pendingGeneratedAt` | string/null | `project_self_intro.pending_generated_at` |
| `draftTaskId` * | number/null | 最近任务 |
| `attachments` | `Attachment[]` | 附件列表 |
| `updatedAt` | string | `project_self_intro.updated_at` |

#### `Attachment`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_attachment.id` |
| `originalName` | string | `project_attachment.original_name` |
| `contentType` | string/null | `project_attachment.content_type` |
| `fileSizeBytes` | number | `project_attachment.file_size_bytes` |
| `createdAt` | string | `project_attachment.created_at` |
| `downloadUrl` * | string | `/api/v1/projects/{projectId}/attachments/{id}/download` |

> 不返回 `stored_name`、`relative_path`。

#### `ReverseQuestion`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `reverse_question.id` |
| `content` | string | `reverse_question.content` |
| `note` | string/null | `reverse_question.note` |
| `sortOrder` | number | `reverse_question.sort_order` |

#### `ReverseQuestionList`

| 字段 | 类型 | 说明 |
|---|---|---|
| `items` | `ReverseQuestion[]` | 当前轮条目 |
| `canGenerate` * | boolean | 第一轮且岗位/案件信息齐全 |
| `generateBlockedReason` * | string/null | 禁用原因码 |
| `canRewrite` * | boolean | 后续轮且上一轮复盘存在 |
| `rewriteBlockedReason` * | string/null | 禁用原因码 |
| `previousRoundId` * | number/null | 上一轮 id |
| `previousReviewAvailable` * | boolean | 上一轮复盘是否存在 |

#### `QaItem`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `qa_item.id` |
| `questionText` | string | `qa_item.question_text` |
| `answerText` | string | `qa_item.answer_text` |
| `sortOrder` | number | `qa_item.sort_order` |
| `translation` | `QaTranslation`/null | `qa_translation` |
| `createdAt` | string | `qa_item.created_at` |
| `updatedAt` | string | `qa_item.updated_at` |

#### `QaTranslation`

| 字段 | 类型 | 来源 |
|---|---|---|
| `jpQuestionText` | string | `qa_translation.jp_question_text` |
| `jpAnswerText` | string | `qa_translation.jp_answer_text` |
| `updatedAt` | string | `qa_translation.updated_at` |

#### `Review`

| 字段 | 类型 | 来源 |
|---|---|---|
| `roundId` | number | `round_review.round_id` |
| `content` | string | `round_review.content` |
| `generatedAt` | string | `round_review.generated_at` |
| `updatedAt` | string | `round_review.updated_at` |

#### `AiRecord`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_ai_record.id` |
| `sceneType` | string | `project_ai_record.scene_type` |
| `triggerText` | string | `project_ai_record.trigger_text` |
| `resultText` | string | `project_ai_record.result_text` |
| `createdAt` | string | `project_ai_record.created_at` |

### 3.3 模拟面试模型

#### `MockSessionSummary`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | `mock_session.id` |
| `status` | string | `in_progress` / `ended` |
| `startedAt` | string | `mock_session.started_at` |
| `endedAt` | string/null | `mock_session.ended_at` |
| `answeredCount` * | number | answer 消息数 |
| `feedbackStatus` * | string | `not_started` / `generating` / `generated` / `failed` |
| `reportStatus` * | string | 同上 |
| `createdAt` | string | `mock_session.created_at` |

#### `MockSessionDetail`

| 字段 | 类型 | 说明 |
|---|---|---|
| 会话字段 | `MockSessionSummary` | 同上 |
| `messages` | `MockMessage[]` | 按 `sortOrder` 升序 |
| `feedback` | `MockText`/null | 点评 |
| `report` | `MockText`/null | 报告 |
| `feedbackTaskId` * | number/null | 最近一次点评任务 |
| `reportTaskId` * | number/null | 最近一次报告任务 |
| `updatedAt` | string | `mock_session.updated_at` |

#### `MockMessage`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `mock_message.id` |
| `messageType` | string | `mock_message.message_type` |
| `content` | string | `mock_message.content` |
| `translatedText` | string/null | `mock_message.translated_text` |
| `sortOrder` | number | `mock_message.sort_order` |
| `createdAt` | string | `mock_message.created_at` |
| `updatedAt` | string | `mock_message.updated_at` |

#### `MockText`

| 字段 | 类型 | 来源 |
|---|---|---|
| `content` | string | `mock_feedback.content` / `mock_report.content` |
| `generatedAt` | string | `generated_at` |
| `updatedAt` | string | `updated_at` |

#### `EndMockSessionResult`

| 字段 | 类型 | 说明 |
|---|---|---|
| `session` | `MockSessionSummary` | 结束后的会话 |
| `feedbackTaskId` | number/null | 有回答时的点评任务；0 题为 null |
| `noticeCode` * | string/null | 0 题时为 `ZERO_ANSWER_SESSION` |

### 3.4 题库与资格模型

#### `QuestionSummary`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `question.exam_code` |
| `category` | string/null | `question.category` |
| `questionText` | string | `question.question_text` |
| `createdAt` | string | `question.created_at` |

#### `Passage`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question_passage.id` |
| `text` | string/null | `question_passage.passage_text` |
| `imageUrls` * | string[] | `question_passage.passage_image_urls` 解析结果；无图片为空数组 |

> `text` 与 `imageUrls` 至少一项非空；材料文本中的 `{{fig:N}}` 指向 `imageUrls[N]`。

#### `PracticeQuestion`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `question.exam_code` |
| `category` | string/null | `question.category` |
| `passage` | `Passage`/null | 共用材料；无材料为 null |
| `questionText` | string | `question.question_text` |
| `optionA` / `optionB` / `optionC` / `optionD` | string | 对应选项（兼容字段） |
| `options` * | string[] | 全部选项（4〜10 个），按 A〜J 顺序 |
| `imageUrls` * | string[] | `question.image_urls` 解析结果；无图片为空数组 |
| `updatedAt` | string | `question.updated_at` |

> 练习出题不返回答案、解析、AI 解析；防止提前看到答案。
> 题干或选项中的 `{{fig:N}}` 指向 `imageUrls[N]`。

#### `QuestionDetail`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `question.exam_code` |
| `sourceSection` | string/null | `question.source_section` |
| `sourceYear` | string/null | `question.source_year` |
| `sourceQuestionNo` | string/null | `question.source_question_no` |
| `category` | string/null | `question.category` |
| `passage` | `Passage`/null | 共用材料；无材料为 null |
| `questionText` | string | `question.question_text` |
| `optionA`~`optionD` | string | 前四个选项（兼容字段） |
| `options` * | string[] | 全部选项（4〜10 个），按 A〜J 顺序 |
| `answer` | string | `question.answer`，A〜J |
| `explanation` | string/null | `question.explanation` |
| `aiExplanation` | string/null | `question.ai_explanation` |
| `imageUrls` * | string[] | `question.image_urls` 解析结果；无图片为空数组 |
| `createdAt` | string | `question.created_at` |
| `updatedAt` | string | `question.updated_at` |

> 不返回 `external_id`、`source_url`（页面不使用，属于导入/溯源内部字段）。
> 题干或选项中的 `{{fig:N}}` 指向 `imageUrls[N]`。

#### `StartPracticeSessionResponse`

| 字段 | 类型 | 说明 |
|---|---|---|
| `sessionId` | number/null | 无题目时为 null，不创建会话 |
| `questions` * | `PracticeQuestion[]` | 本次抽到的题目 |

#### `PracticeSessionSummary`

| 字段 | 类型 | 来源/说明 |
|---|---|---|
| `id` | number | `practice_session.id` |
| `examCode` | string | `practice_session.exam_code` |
| `mode` | string | `random` / `category` / `wrong` |
| `category` | string/null | 按知识点会话的分类 |
| `status` | string | `in_progress` / `completed` |
| `startedAt` | string | 开始时间 |
| `endedAt` | string/null | 结束时间 |
| `requestedLimit` | number | 请求题数上限 |
| `questionCount` | number | 实际抽到的题数 |
| `answeredCount` * | number | 已作答数 |
| `correctCount` * | number | 正确数 |
| `accuracy` * | number | 单会话正确率，0–1 |

#### `PracticeAnswerDetail`

| 字段 | 类型 | 说明 |
|---|---|---|
| `questionId` | number | 题目 ID |
| `category` | string/null | 知识点 |
| `sourceSection` | string/null | 题目分区/题型 |
| `questionText` | string | 题干 |
| `selectedAnswer` | string | 所选字母 A〜J |
| `selectedOptionText` | string/null | 所选选项文本 |
| `correctAnswer` | string | 正确答案字母 |
| `correctOptionText` | string/null | 正确选项文本 |
| `correct` | boolean | 是否答对 |
| `answeredAt` | string | 作答时间 |

#### `PracticeSessionDetail`

| 字段 | 类型 | 说明 |
|---|---|---|
| `session` | `PracticeSessionSummary` | 会话汇总 |
| `answers` * | `PracticeAnswerDetail[]` | 已作答题列表，按作答时间升序 |

#### `ExamPracticeStat`

| 字段 | 类型 | 说明 |
|---|---|---|
| `examCode` | string | 资格 |
| `totalQuestions` | number | 题目总数 |
| `practicedQuestions` | number | 已作答的不同题目数 |
| `unseenQuestions` | number | 未作答题目数 |
| `coverageRate` | number | 覆盖率，0–1 |
| `totalAnswers` | number | 总提交次数 |
| `correctAnswers` | number | 正确提交次数 |
| `accuracyRate` | number | 正确率，0–1 |

#### `CategoryPracticeStat`

字段同 `ExamPracticeStat`，另增加 `category`（string/null）；未分类为 null。

#### `PracticeStats`

| 字段 | 类型 | 说明 |
|---|---|---|
| `exams` * | `ExamPracticeStat[]` | 按资格统计 |
| `categories` * | `CategoryPracticeStat[]` | 按知识点统计 |

#### `CheckResult`

| 字段 | 类型 | 说明 |
|---|---|---|
| `correct` | boolean | 是否答对 |
| `correctAnswer` | string | 正确答案 A〜J |
| `explanation` | string/null | 源解析 |
| `aiExplanation` | string/null | AI 解析 |
| `wrongItemId` * | number/null | 答错时返回错题标记 id；答对为 null |

#### `WrongItem`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | `wrong_item.id` |
| `questionId` | number | `wrong_item.question_id` |
| `examCode` | string | 题目所属资格 |
| `category` | string/null | 题目知识点 |
| `questionText` | string | 题干摘要/全文 |
| `createdAt` | string | `wrong_item.created_at` |

#### `QuestionBankSummary`

```json
{
  "items": [
    { "examCode": "ap", "questionCount": 120, "wrongCount": 8 },
    { "examCode": "fe", "questionCount": 95, "wrongCount": 3 },
    { "examCode": "toeic", "questionCount": 60, "wrongCount": 1 },
    { "examCode": "spi", "questionCount": 40, "wrongCount": 2 },
    { "examCode": "jlpt_n1", "questionCount": 80, "wrongCount": 5 }
  ]
}
```

#### `QuestionCategoryItem`

| 字段 | 类型 | 来源 |
|---|---|---|
| `category` | string | `question.category` |
| `questionCount` * | number | 该分类题目数 |

#### `ImportResult`

| 字段 | 类型 | 说明 |
|---|---|---|
| `total` | number | 数据行总数 |
| `success` | number | 成功写入行数 |
| `skipped` | number | 因重复跳过的行数 |
| `failed` | number | 校验失败行数 |
| `errors` | array | `{ rowNumber, field, message }` |

#### `Qualification`

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `qualification.id` |
| `name` | string | `qualification.name` |
| `acquiredDate` | string | `qualification.acquired_date` |
| `score` | string/null | `qualification.score` |
| `createdAt` | string | `qualification.created_at` |
| `updatedAt` | string | `qualification.updated_at` |

### 3.5 AI 配置模型

#### `AiConfig`

| 字段 | 类型 | 说明 |
|---|---|---|
| `configured` * | boolean | 是否已启用且必填配置齐全 |
| `endpoint` | string/null | `ai_config.endpoint` |
| `model` | string/null | `ai_config.model` |
| `enabled` | boolean | `ai_config.enabled` |
| `hasApiKey` * | boolean | 是否存在密文 |
| `lastTestStatus` | string | `not_tested` / `success` / `failed` |
| `lastTestedAt` | string/null | `last_tested_at` |
| `updatedAt` | string | `updated_at` |

> 不返回 `api_key_encrypted`；`apiKey` 仅写入。

### 3.6 派生字段清单

| 字段 | 计算方式 | 不落库 |
|---|---|---|
| `projectName` | `companyName` + `jobTitle`（公司型）或 `caseTitle`（案件型） | 是 |
| `roundCount` | 项目轮次数 | 是 |
| `Round.status` | 无问答=not_recorded；有问答无复盘=recorded；有复盘=reviewed | 是 |
| `Round.qaCount` | `count(qa_item)` | 是 |
| `Round.hasReview` | `round_review` 是否存在 | 是 |
| `SelfIntro.hasFinal` / `hasPending` | 内容是否非空 | 是 |
| `SelfIntro.draftTaskId` | 最近 `self_intro_initial` 任务 | 是 |
| `Attachment.downloadUrl` | 按项目/附件路径生成 | 是 |
| `MockSession.answeredCount` | answer 消息数 | 是 |
| `MockSession.feedbackStatus` / `reportStatus` | 业务表 + 最近任务状态 | 是 |
| `MockSession.feedbackTaskId` / `reportTaskId` | 最近一次对应任务 | 是 |
| `CreateProjectResult.selfIntroDraftTaskId` | 非首个项目且 AI 已配置时的初稿任务 | 是 |
| `EndMockSession.noticeCode` | 0 题结束时为 `ZERO_ANSWER_SESSION` | 是 |
| `ReverseQuestionList.canGenerate` / `canRewrite` 等 | 轮次、岗位/案件信息、上一轮复盘是否存在 | 是 |
| `ProjectOverview.aiRecord` | `project_ai_record` 聚合 | 是 |
| `QuestionBankSummary.questionCount` / `wrongCount` | `question` / `wrong_item` 计数 | 是 |
| `QuestionCategoryItem.questionCount` | 按 `category` 计数 | 是 |
| `WrongItem.examCode` / `category` / `questionText` | 关联 `question` 读取 | 是 |
| `ImportResult` 各字段 | CSV 导入操作结果 | 是 |
| `Page` 各字段 | 分页包装 | 是 |
| `CheckResult.wrongItemId` | 答错时错题行 id | 是 |
| `AiConfig.configured` / `hasApiKey` | 配置状态/密文是否存在 | 是 |

---

## 4. 接口清单

### 4.1 M1 项目与轮次（11）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M1-01 | GET | `/projects` | 项目列表/筛选/分页 |
| API-M1-02 | POST | `/projects` | 新建项目 |
| API-M1-03 | GET | `/projects/{projectId}` | 项目详情 |
| API-M1-04 | PATCH | `/projects/{projectId}` | 编辑项目 |
| API-M1-05 | DELETE | `/projects/{projectId}` | 删除项目 |
| API-M1-06 | GET | `/projects/{projectId}/overview` | 项目概览 |
| API-M1-07 | GET | `/projects/{projectId}/rounds` | 轮次列表 |
| API-M1-08 | POST | `/projects/{projectId}/rounds` | 添加轮次 |
| API-M1-09 | GET | `/projects/{projectId}/rounds/{roundId}` | 轮次详情 |
| API-M1-10 | PATCH | `/projects/{projectId}/rounds/{roundId}` | 编辑轮次 |
| API-M1-11 | DELETE | `/projects/{projectId}/rounds/{roundId}` | 删除轮次 |

### 4.2 M2 自我介绍与附件（10）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M2-01 | GET | `/projects/{projectId}/self-intro` | 自我介绍详情 |
| API-M2-02 | PUT | `/projects/{projectId}/self-intro/final` | 保存最终版 |
| API-M2-03 | PUT | `/projects/{projectId}/self-intro/pending` | 保存待采纳版本 |
| API-M2-04 | POST | `/projects/{projectId}/self-intro/initial-draft` | 异步生成初稿 |
| API-M2-05 | POST | `/projects/{projectId}/self-intro/rewrite` | 同步改写 |
| API-M2-06 | POST | `/projects/{projectId}/self-intro/adopt` | 采纳待采纳版本 |
| API-M2-07 | DELETE | `/projects/{projectId}/self-intro/pending` | 丢弃待采纳版本 |
| API-M2-08 | POST | `/projects/{projectId}/attachments` | 上传 Word 附件 |
| API-M2-09 | GET | `/projects/{projectId}/attachments/{attachmentId}/download` | 下载附件 |
| API-M2-10 | DELETE | `/projects/{projectId}/attachments/{attachmentId}` | 删除附件 |

### 4.3 M3 逆质问（4）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M3-01 | GET | `/projects/{projectId}/rounds/{roundId}/reverse-questions` | 读取本轮逆质问与前置状态 |
| API-M3-02 | PUT | `/projects/{projectId}/rounds/{roundId}/reverse-questions` | 批量保存本轮逆质问 |
| API-M3-03 | POST | `/projects/{projectId}/rounds/{roundId}/reverse-questions/candidates` | 第一轮候选生成 |
| API-M3-04 | POST | `/projects/{projectId}/rounds/{roundId}/reverse-questions/rewrite` | 后续轮改写 |

### 4.4 M4 面试记录与复盘（9）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M4-01 | GET | `/projects/{projectId}/rounds/{roundId}/qa-items` | 问答列表 |
| API-M4-02 | POST | `/projects/{projectId}/rounds/{roundId}/qa-items` | 新增问答 |
| API-M4-03 | PUT | `/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}` | 更新问答 |
| API-M4-04 | DELETE | `/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}` | 删除问答 |
| API-M4-05 | POST | `/projects/{projectId}/rounds/{roundId}/translations` | 翻译本轮问答 |
| API-M4-06 | PUT | `/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}/translation` | 编辑单条翻译 |
| API-M4-07 | GET | `/projects/{projectId}/rounds/{roundId}/review` | 读取复盘 |
| API-M4-08 | POST | `/projects/{projectId}/rounds/{roundId}/review/generate` | 生成复盘 |
| API-M4-09 | PUT | `/projects/{projectId}/rounds/{roundId}/review` | 编辑复盘 |

### 4.5 M5 项目 AI 生成记录（1）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M5-01 | GET | `/projects/{projectId}/ai-records` | 生成记录列表 |

### 4.6 M6 模拟面试（10）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M6-01 | GET | `/mock-sessions` | 会话列表 |
| API-M6-02 | POST | `/mock-sessions` | 开始模拟面试 |
| API-M6-03 | GET | `/mock-sessions/{sessionId}` | 会话详情 |
| API-M6-04 | POST | `/mock-sessions/{sessionId}/answers` | 保存中文回答 |
| API-M6-05 | POST | `/mock-sessions/{sessionId}/questions` | 生成下一题 |
| API-M6-06 | POST | `/mock-sessions/{sessionId}/end` | 结束会话 |
| API-M6-07 | PUT | `/mock-sessions/{sessionId}/feedback` | 编辑点评 |
| API-M6-08 | PUT | `/mock-sessions/{sessionId}/report` | 编辑报告 |
| API-M6-09 | POST | `/mock-sessions/{sessionId}/translations` | 翻译全部回答 |
| API-M6-10 | PUT | `/mock-sessions/{sessionId}/messages/{messageId}/translation` | 编辑单条回答翻译 |

### 4.7 M7 题库（13）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M7-01 | POST | `/questions/import` | 导入 CSV |
| API-M7-02 | GET | `/question-bank/summary` | 五资格统计 |
| API-M7-03 | GET | `/question-bank/categories` | 按资格读取知识点列表 |
| API-M7-04 | POST | `/practice-sessions` | 创建练习会话并取题 |
| API-M7-05 | POST | `/practice-sessions/{sessionId}/answers` | 提交答案并记录 |
| API-M7-06 | POST | `/practice-sessions/{sessionId}/end` | 结束会话 |
| API-M7-07 | GET | `/practice-sessions` | 练习历史列表 |
| API-M7-08 | GET | `/practice-sessions/{sessionId}` | 练习会话详情 |
| API-M7-09 | GET | `/question-bank/stats` | 覆盖率与正确率统计 |
| API-M7-10 | GET | `/questions/{questionId}` | 题目详情 |
| API-M7-11 | POST | `/questions/{questionId}/ai-explanation` | 生成 AI 解析 |
| API-M7-12 | GET | `/wrong-items` | 错题列表 |
| API-M7-13 | DELETE | `/wrong-items/{wrongItemId}` | 移除错题 |

### 4.8 M8 资格记录（5）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-M8-01 | GET | `/qualifications` | 资格列表 |
| API-M8-02 | POST | `/qualifications` | 新增资格 |
| API-M8-03 | GET | `/qualifications/{qualificationId}` | 资格详情 |
| API-M8-04 | PUT | `/qualifications/{qualificationId}` | 更新资格 |
| API-M8-05 | DELETE | `/qualifications/{qualificationId}` | 删除资格 |

### 4.9 S2 AI 配置与任务（5）

| ID | 方法 | 路径 | 用途 |
|---|---|---|---|
| API-S2-01 | GET | `/settings/ai` | 读取 AI 配置状态 |
| API-S2-02 | PUT | `/settings/ai` | 保存 AI 配置 |
| API-S2-03 | POST | `/settings/ai/test` | 测试连接 |
| API-S2-04 | GET | `/ai-tasks/{taskId}` | 查询任务状态 |
| API-S2-05 | POST | `/ai-tasks/{taskId}/retry` | 重试失败任务 |

---

## 5. 接口详细设计

### 5.1 M1 项目与轮次

#### API-M1-01 项目列表

- `GET /api/v1/projects`
- 查询参数：

| 参数 | 类型 | 必填 | 默认 | 校验 |
|---|---|---|---|---|
| `keyword` | string | 否 | — | 0–100 字符；匹配公司名/岗位名/案件名 |
| `type` | string | 否 | `all` | `all` / `company_interview` / `case_interview` |
| `page` | number | 否 | 1 | ≥1 |
| `pageSize` | number | 否 | 20 | 1–100 |

- 响应 `200`：`Page<ProjectListItem>`。
- 规则：按 `nextInterviewDate ASC`（无下一轮面试的项目排最后）、`updatedAt DESC` 排序；`projectName` 派生；空结果返回空分页。
- 错误：`400 VALIDATION_ERROR`。

#### API-M1-02 新建项目

- `POST /api/v1/projects`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `projectType` | string | 是 | `company_interview` / `case_interview` |
| `companyName` | string | 是 | 1–200，非空白 |
| `companyNature` | string | 否 | 0–100 |
| `companyAddress` | string | 否 | 0–300 |
| `companyScope` | string | 否 | 0–100000 |
| `jobTitle` | string | 条件 | 公司型必填，1–200 |
| `jobDescription` | string | 条件 | 公司型必填，1–100000 |
| `caseTitle` | string | 条件 | 案件型必填，1–200 |
| `caseDescription` | string | 条件 | 案件型必填，1–100000 |

- 响应 `201`：
  ```json
  {
    "project": { "...": "Project" },
    "selfIntroDraftTaskId": 123
  }
  ```
  `selfIntroDraftTaskId` 仅在“非首个项目 + AI 已配置”时返回；否则为 null。
- 规则：
  - 创建项目 + 初始化 `project_self_intro` 一行。
  - 首个项目（系统中无其他项目）不自动生成初稿（Q-19）。
  - 非首个项目且 AI 已配置：创建 `self_intro_initial` 异步任务；AI 未配置则 `draftStatus=not_generated`。
  - 公司型字段/案件型字段由服务端按类型校验。
- 错误：`400 VALIDATION_ERROR`。

#### API-M1-03 项目详情

- `GET /api/v1/projects/{projectId}`
- 响应 `200`：`Project`。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-04 编辑项目

- `PATCH /api/v1/projects/{projectId}`
- 请求体：项目创建字段的全部或部分；`projectType` 可变更。
- 规则：
  - 未提交字段保持不变；显式 `null` 清空可空字段。
  - 类型变更后按新类型校验：公司型必须有岗位名称/介绍，案件型必须有案件名称/详情。
  - 旧类型字段保留，不自动清空（Q-17）。
- 响应 `200`：`Project`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M1-05 删除项目

- `DELETE /api/v1/projects/{projectId}`
- 响应 `200`：`{"id": 1}`。
- 规则：
  - 将活动 AI 任务标记 `interrupted`。
  - 按数据库设计 4.1 顺序删除项目域数据；删除附件文件。
  - 模拟面试、题库、资格记录不受影响。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-06 项目概览

- `GET /api/v1/projects/{projectId}/overview`
- 响应 `200`：`ProjectOverview`。
- 规则：轮次状态、问答数、是否复盘、自我介绍状态、AI 记录最近时间均派生。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-07 轮次列表

- `GET /api/v1/projects/{projectId}/rounds`
- 响应 `200`：`Round[]`，按 `roundNo` 升序。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-08 添加轮次

- `POST /api/v1/projects/{projectId}/rounds`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `name` | string | 否 | 1–50；缺省为“第 N 轮” |
| `interviewDate` | string | 是 | `YYYY-MM-DD` |
| `plannedDurationMinutes` | number | 是 | 1–1440 |

- 规则：
  - 服务端分配下一个 `roundNo`（1–3），不可由客户端指定。
  - 最多 3 轮；达到上限返回 `409 ROUND_LIMIT_REACHED`。
  - 项目最近更新时间回写。
- 响应 `201`：`Round`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`、`409 ROUND_LIMIT_REACHED`。

#### API-M1-09 轮次详情

- `GET /api/v1/projects/{projectId}/rounds/{roundId}`
- 响应 `200`：`Round`。
- 错误：`404 PROJECT_NOT_FOUND` / `ROUND_NOT_FOUND`（轮次不属于该项目视同不存在）。

#### API-M1-10 编辑轮次

- `PATCH /api/v1/projects/{projectId}/rounds/{roundId}`
- 请求体：`name` / `interviewDate` / `plannedDurationMinutes` 的部分或全部；`roundNo` 不可修改。
- 响应 `200`：`Round`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M1-11 删除轮次

- `DELETE /api/v1/projects/{projectId}/rounds/{roundId}`
- 规则：级联删除本轮逆质问、问答、翻译、复盘；项目保留。
- 响应 `200`：`{"id": 2}`。
- 错误：`404 ROUND_NOT_FOUND`。

---

### 5.2 M2 自我介绍与附件

#### API-M2-01 自我介绍详情

- `GET /api/v1/projects/{projectId}/self-intro`
- 响应 `200`：`SelfIntro`；无记录时返回默认对象（`draftStatus=none`，内容为空，附件为空）。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M2-02 保存最终版

- `PUT /api/v1/projects/{projectId}/self-intro/final`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：更新 `final_content`；不保留旧版本；项目更新时间回写。
- 响应 `200`：`SelfIntro`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M2-03 保存待采纳版本

- `PUT /api/v1/projects/{projectId}/self-intro/pending`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：
  - 必须存在待采纳内容；仅更新 `pending_content`，不改 `final_content`。
  - 保留原 `pending_source`；项目更新时间回写。
  - 不保留待采纳历史版本；后续采纳时覆盖最终版。
  - 若存在活动初稿任务，返回 `409 AI_TASK_ALREADY_RUNNING`，避免编辑结果被任务完成覆盖。
- 响应 `200`：`SelfIntro`。
- 错误：`400 VALIDATION_ERROR`、`409 SELF_INTRO_PENDING_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`、`404 PROJECT_NOT_FOUND`。

#### API-M2-04 异步生成初稿

- `POST /api/v1/projects/{projectId}/self-intro/initial-draft`
- 请求体：`{ "overwritePending": false }`（可选，默认 false）。
- 规则：
  - 前置：尚无最终版；AI 已配置；无同目标活动任务。
  - 若已有最终版，返回 `409 SELF_INTRO_FINAL_EXISTS`，应使用改写接口。
  - 若已有待采纳内容且 `overwritePending=false`，返回 `409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`。
  - 创建 `self_intro_initial` 异步任务；`draftStatus=generating`。
  - 成功后写入 `pending_content`、`pending_source=initial`、`draftStatus=generated`，并写 M5。
- 响应 `202`：`AiTask`。
- 错误：`409 SELF_INTRO_FINAL_EXISTS`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`404 PROJECT_NOT_FOUND`。

#### API-M2-05 同步改写

- `POST /api/v1/projects/{projectId}/self-intro/rewrite`
- 请求体：`{ "overwritePending": false }`。
- 规则：
  - 前置：已有最终版；AI 已配置；无活动任务。
  - 上下文按 S3 场景配方（当前最终版为底稿 + 历史材料）。
  - 成功后写 `pending_content`、`pending_source=rewrite`、`draftStatus=generated`，并写 M5。
  - 不覆盖最终版；只进入待采纳。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_FINAL_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`502 AI_PROVIDER_ERROR`、`504 AI_PROVIDER_TIMEOUT`。

#### API-M2-06 采纳待采纳版本

- `POST /api/v1/projects/{projectId}/self-intro/adopt`
- 规则：`final_content = pending_content`；清空待采纳字段；`draftStatus=none`；不保留旧版本；若有活动初稿任务，先标记 `interrupted`，避免任务完成后覆盖已采纳结果。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-07 丢弃待采纳版本

- `DELETE /api/v1/projects/{projectId}/self-intro/pending`
- 规则：清空待采纳内容；若有活动初稿任务，标记 `interrupted`。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-08 上传 Word 附件

- `POST /api/v1/projects/{projectId}/attachments`
- `Content-Type: multipart/form-data`，字段 `file`。
- 规则：仅 `.doc` / `.docx`，≤20 MB；存储名由服务端生成；只留元数据 + 本地文件。
- 响应 `201`：`Attachment`。
- 错误：`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`、`404 PROJECT_NOT_FOUND`。

#### API-M2-09 下载附件

- `GET /api/v1/projects/{projectId}/attachments/{attachmentId}/download`
- 响应：`200` 二进制流，`Content-Disposition: attachment; filename="..."`。
- 说明：这是统一 JSON 响应的**唯一例外**；错误仍返回 JSON 错误结构。
- 错误：`404 ATTACHMENT_NOT_FOUND`。

#### API-M2-10 删除附件

- `DELETE /api/v1/projects/{projectId}/attachments/{attachmentId}`
- 规则：删除元数据；事务提交后删除本地文件。
- 响应 `200`：`{"id": 3}`。
- 错误：`404 ATTACHMENT_NOT_FOUND`。

---

### 5.3 M3 逆质问

#### API-M3-01 读取本轮逆质问

- `GET /api/v1/projects/{projectId}/rounds/{roundId}/reverse-questions`
- 响应 `200`：`ReverseQuestionList`。
- 规则：
  - `canGenerate`：第一轮且公司型岗位信息/案件型案件信息齐全。
  - `canRewrite`：第二轮起且上一轮复盘存在。
  - 禁用原因码用于前端提示。
  - 历史版本：前端按轮次对历史轮次调用本接口读取，只读展示；不需要单独的“历史”接口。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M3-02 批量保存本轮逆质问

- `PUT /api/v1/projects/{projectId}/rounds/{roundId}/reverse-questions`
- 请求体：
  ```json
  {
    "items": [
      { "content": "...", "note": "...", "sortOrder": 0 }
    ]
  }
  ```
- 规则：
  - 整体替换本轮条目；`items` 最多 100 条。
  - 未提供 `sortOrder` 时按数组顺序。
  - 不覆盖其他轮次；项目更新时间回写。
- 响应 `200`：`ReverseQuestion[]`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M3-03 第一轮候选生成

- `POST /api/v1/projects/{projectId}/rounds/{roundId}/reverse-questions/candidates`
- 请求体：无。
- 规则：
  - 仅第一轮；使用公司型岗位信息或案件型案件信息。
  - 同步 AI 调用；不落库，返回候选由用户选择后通过批量保存接口写入。
  - 成功写 M5（`reverse_question_initial`）。
- 响应 `200`：`{ "candidates": [{ "content": "..." }] }`。
- 错误：`409 REVERSE_ACTION_NOT_APPLICABLE`（非第一轮）、`409 REVERSE_PREREQUISITE_MISSING`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M3-04 后续轮改写

- `POST /api/v1/projects/{projectId}/rounds/{roundId}/reverse-questions/rewrite`
- 请求体：无。
- 规则：
  - 仅第二轮起；要求上一轮复盘存在。
  - 上下文：客户公司 + 岗位/案件信息 + 上一轮逆质问 + 上一轮复盘。
  - 同步 AI；不落库，返回可编辑条目；用户保存时调用批量保存。
  - 成功写 M5（`reverse_question_rewrite`）。
- 响应 `200`：`{ "items": [{ "content": "..." }] }`。
- 错误：`409 REVERSE_ACTION_NOT_APPLICABLE`（第一轮）、`409 PREVIOUS_REVIEW_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

---

### 5.4 M4 面试记录与复盘

#### API-M4-01 问答列表

- `GET /api/v1/projects/{projectId}/rounds/{roundId}/qa-items`
- 响应 `200`：`QaItem[]`，按 `sortOrder` 升序。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M4-02 新增问答

- `POST /api/v1/projects/{projectId}/rounds/{roundId}/qa-items`
- 请求体：`{ "questionText": "...", "answerText": "...", "sortOrder": 0 }`；问题和回答必填，`sortOrder` 可选，省略时追加到末尾。
- 响应 `201`：`QaItem`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M4-03 更新问答

- `PUT /api/v1/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- 请求体：`questionText`、`answerText`、`sortOrder` 全量。
- 规则：更新问答；已有日语翻译保留，不自动删除；用户可重新翻译。
- 响应 `200`：`QaItem`。
- 错误：`400 VALIDATION_ERROR`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-04 删除问答

- `DELETE /api/v1/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- 规则：级联删除该问答翻译；复盘不删除。
- 响应 `200`：`{"id": 5}`。
- 错误：`404 QA_ITEM_NOT_FOUND`。

#### API-M4-05 翻译本轮问答

- `POST /api/v1/projects/{projectId}/rounds/{roundId}/translations`
- 请求体：无。
- 规则：
  - 前置：本轮至少一条问答；AI 已配置。
  - 同步翻译问题 + 回答；upsert `qa_translation`；覆盖已有翻译。
  - 成功写 M5（`qa_translation`）。
- 响应 `200`：`QaItem[]`（含翻译）。
- 错误：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-06 编辑单条翻译

- `PUT /api/v1/projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}/translation`
- 请求体：`{ "jpQuestionText": "...", "jpAnswerText": "..." }`。
- 规则：翻译必须已存在；只更新，不新建。
- 响应 `200`：`QaTranslation`。
- 错误：`400 VALIDATION_ERROR`、`409 TRANSLATION_NOT_FOUND`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-07 读取复盘

- `GET /api/v1/projects/{projectId}/rounds/{roundId}/review`
- 响应 `200`：`Review | null`（无复盘时 data 为 null）。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M4-08 生成复盘

- `POST /api/v1/projects/{projectId}/rounds/{roundId}/review/generate`
- 请求体：无。
- 规则：
  - 前置：本轮至少一条问答；AI 已配置。
  - 上下文：本轮问答 + 项目 AI 生成记录 + 本轮逆质问 + 公司 + 岗位/案件信息。
  - 同步生成；upsert `round_review`；覆盖已有复盘；写 M5（`interview_review`）。
- 响应 `200`：`Review`。
- 错误：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-09 编辑复盘

- `PUT /api/v1/projects/{projectId}/rounds/{roundId}/review`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：复盘必须已存在；只更新，不新建。
- 响应 `200`：`Review`。
- 错误：`400 VALIDATION_ERROR`、`404 REVIEW_NOT_FOUND`。

---

### 5.5 M5 项目 AI 生成记录

#### API-M5-01 生成记录列表

- `GET /api/v1/projects/{projectId}/ai-records`
- 查询参数：`sceneType`（可选，枚举）、`page`、`pageSize`。
- 响应 `200`：`Page<AiRecord>`，按 `createdAt DESC`。
- 规则：只读；无新增/编辑/删除接口。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

---

### 5.6 M6 模拟面试

#### API-M6-01 会话列表

- `GET /api/v1/mock-sessions`
- 查询参数：`status`（可选：`in_progress` / `ended`）、`page`、`pageSize`。
- 响应 `200`：`Page<MockSessionSummary>`，按 `startedAt DESC`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M6-02 开始模拟面试

- `POST /api/v1/mock-sessions`
- 请求体：无。
- 规则：
  - 前置：至少存在一条已保存复盘；AI 已配置。
  - 创建 `in_progress` 会话；不生成第一题（由 `POST /questions` 生成）。
  - 不关联项目。
- 响应 `201`：`MockSessionSummary`。
- 错误：`409 MOCK_REVIEWS_REQUIRED`、`409 AI_NOT_CONFIGURED`。

#### API-M6-03 会话详情

- `GET /api/v1/mock-sessions/{sessionId}`
- 响应 `200`：`MockSessionDetail`（含消息、点评、报告、生成状态）。
- 错误：`404 RESOURCE_NOT_FOUND`。

#### API-M6-04 保存回答

- `POST /api/v1/mock-sessions/{sessionId}/answers`
- 请求体：`{ "answerText": "..." }`，1–20000 字符。
- 规则：
  - 会话必须 `in_progress`。
  - 最后一条消息必须是 `question`；否则 `409 MOCK_ANSWER_OUT_OF_ORDER`。
  - 只保存回答，不调用 AI；前端随后调用“生成下一题”。
- 响应 `201`：`MockMessage`（`messageType=answer`）。
- 错误：`400 VALIDATION_ERROR`、`409 MOCK_SESSION_ENDED`、`409 MOCK_ANSWER_OUT_OF_ORDER`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-05 生成下一题

- `POST /api/v1/mock-sessions/{sessionId}/questions`
- 请求体：无。
- 规则：
  - 会话必须 `in_progress`；AI 已配置。
  - 最后一条消息不能是未回答的 `question`；否则 `409 MOCK_QUESTION_ALREADY_PENDING`。
  - 同步 AI；上下文为全部历史复盘 + 本次已答问答；保存为 `question` 消息。
  - 不写 M5；不写项目上下文。
- 响应 `200`：`MockMessage`（`messageType=question`）。
- 错误：`409 MOCK_SESSION_ENDED`、`409 MOCK_QUESTION_ALREADY_PENDING`、`409 AI_NOT_CONFIGURED`、`502/504`。

#### API-M6-06 结束会话

- `POST /api/v1/mock-sessions/{sessionId}/end`
- 请求体：无。
- 规则：
  - 会话必须 `in_progress`；设置 `status=ended`、`ended_at=now()`。
  - **已回答 0 题**：允许结束；不要求 AI 配置；不创建 AI 任务；写入 `mock_feedback` 与 `mock_report` 各一条通用提示记录：
    - 点评：`本次模拟面试未作答，暂无有效点评。`
    - 报告：`本次模拟面试未作答，未生成总结报告。`
    两条记录均为系统文本、可编辑；`feedbackStatus` / `reportStatus` 为 `generated`。
  - **已回答 ≥1 题**：AI 必须已配置；点评/报告上下文只使用已作答的问答，未回答的最后一题不进入；创建 `mock_feedback` 异步任务；点评成功后由系统创建 `mock_report` 任务。
  - 不写项目 AI 记录。
- 响应：
  - 有回答：`202`
    ```json
    {
      "session": { "...": "MockSessionSummary" },
      "feedbackTaskId": 456,
      "noticeCode": null
    }
    ```
  - 0 题：`200`
    ```json
    {
      "session": { "...": "MockSessionSummary" },
      "feedbackTaskId": null,
      "noticeCode": "ZERO_ANSWER_SESSION"
    }
    ```
    此时通用点评/报告已持久化，`feedbackStatus` / `reportStatus` 为 `generated`；`feedbackTaskId` 为 null。
- 错误：`409 MOCK_SESSION_ENDED`、`409 AI_NOT_CONFIGURED`（仅 ≥1 题时）、`409 AI_TASK_ALREADY_RUNNING`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-07 编辑点评

- `PUT /api/v1/mock-sessions/{sessionId}/feedback`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：点评必须已生成；只更新；若同会话有点评生成任务在活动，返回 `409 AI_TASK_ALREADY_RUNNING`。
- 响应 `200`：`MockText`。
- 错误：`400 VALIDATION_ERROR`、`404 MOCK_FEEDBACK_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-08 编辑报告

- `PUT /api/v1/mock-sessions/{sessionId}/report`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：报告必须已生成；只更新；若同会话有报告生成任务在活动，返回 `409 AI_TASK_ALREADY_RUNNING`。
- 响应 `200`：`MockText`。
- 错误：`400 VALIDATION_ERROR`、`404 MOCK_REPORT_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-09 翻译全部回答

- `POST /api/v1/mock-sessions/{sessionId}/translations`
- 请求体：无。
- 规则：
  - 至少一条回答；AI 已配置。
  - 同步翻译所有 `answer` 消息的中文回答；upsert `translated_text`；覆盖已有翻译。
  - 不写 M5。
- 响应 `200`：`MockMessage[]`。
- 错误：`409 MOCK_ANSWER_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M6-10 编辑单条回答翻译

- `PUT /api/v1/mock-sessions/{sessionId}/messages/{messageId}/translation`
- 请求体：`{ "translatedText": "..." }`，1–20000 字符。
- 规则：仅 `answer` 消息可编辑；问题本身已是日语，不允许设置翻译。
- 响应 `200`：`MockMessage`。
- 错误：`400 VALIDATION_ERROR`、`409 NOT_ANSWER_MESSAGE`、`404 RESOURCE_NOT_FOUND`。

---

### 5.7 M7 题库

#### API-M7-01 CSV 导入

- `POST /api/v1/questions/import`
- `Content-Type: multipart/form-data`，字段 `file`（UTF-8 CSV，≤10 MB）。
- 响应 `200`：
  ```json
  {
    "total": 100,
    "success": 92,
    "skipped": 3,
    "failed": 5,
    "errors": [
      { "rowNumber": 7, "field": "answer", "message": "answer 必须为 A〜J" }
    ]
  }
  ```
- 规则：
  - 校验表头、必填字段、exam、answer、选项。
  - `option_e`〜`option_j` 可选；出现时必须从 E 开始连续，answer 不得超过实际选项数。
  - `external_id` 非空时按 `exam + external_id` 判重，重复跳过；为空不去重。
  - `image_urls` 为可选 JSON 字符串数组；仅接受 http/https 地址，最多 20 个。
  - `passage_key`、`passage_text`、`passage_image_urls` 可选；材料字段必须配合 `passage_key`。
  - 同一 `exam + passage_key` 的合法行至少一行提供材料，且所有非空材料必须一致；缺失或不一致时整组失败。
  - 重复导入时，组内一致的新材料覆盖已有共用材料（即使题目全部因重复跳过），并把已有题目补挂到对应题组。
  - `total = success + skipped + failed`；`skipped` 只统计合法组内重复 `external_id` 的行。
  - 部分成功仍返回 `200`，由 `skipped`、`failed` 和 `errors` 表示；文件级错误返回 400/415。
  - 不保存导入批次历史。
- 错误：`400 IMPORT_FILE_INVALID`、`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`。

#### API-M7-02 题库统计

- `GET /api/v1/question-bank/summary`
- 响应 `200`：`QuestionBankSummary`；固定返回五个资格，无题目时计数为 0。

#### API-M7-03 知识点列表

- `GET /api/v1/question-bank/categories`
- 查询参数：`examCode`（必填，`ap` / `fe` / `toeic` / `spi` / `jlpt_n1`）。
- 响应 `200`：
  ```json
  {
    "items": [
      { "category": "データベース", "questionCount": 12 }
    ]
  }
  ```
- 规则：
  - 只返回该资格下 `category` 非空的题目分类，按 `category` 升序。
  - `questionCount` 为该分类的题目数；无分类时返回空数组。
  - 用于 P-14 的“按知识点”选择。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-04 创建练习会话

- `POST /api/v1/practice-sessions`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `examCode` | string | 是 | `ap` / `fe` / `toeic` / `spi` / `jlpt_n1` |
| `mode` | string | 是 | `random` / `category` / `wrong` |
| `category` | string | 条件 | `mode=category` 必填，1–100 |
| `limit` | number | 否 | 1–500，默认 500 |

- 响应 `200`：`StartPracticeSessionResponse`。
  ```json
  {
    "sessionId": 12,
    "questions": [ { "id": 1001, "examCode": "jlpt_n1", "category": "文字・語彙", "questionText": "...", "options": ["..."] } ]
  }
  ```
- 规则：
  - 先按模式抽题，再创建 `in_progress` 会话。
  - `random` / `category` 优先未作答题目；已作答题目按最久未练补足。
  - `wrong` 只抽该资格错题本题目，不使用未刷优先。
  - 题目为空时不创建会话，返回 `sessionId=null` 和空 `questions`。
  - 返回前将同一 `passage.id` 的题目相邻排列，组内按 `question.id` 升序。
  - 不返回答案/解析。
- 错误：`400 VALIDATION_ERROR`、`400 CATEGORY_REQUIRED`。

#### API-M7-05 提交答案

- `POST /api/v1/practice-sessions/{sessionId}/answers`
- 请求体：`{ "questionId": 1001, "selectedAnswer": "A" }`。
- 响应 `200`：`CheckResult`。
- 规则：
  - 会话必须为 `in_progress`；已结束返回 `409 PRACTICE_SESSION_ENDED`。
  - 题目必须属于会话资格；按知识点模式必须匹配分类；错题模式必须仍在错题本。
  - 记录 `practice_answer`；同一会话同一题重复提交返回已有结果，不重复写入。
  - 答错时 upsert `wrong_item`；答对不删除已有错题。
- 错误：`400 VALIDATION_ERROR`、`400 PRACTICE_QUESTION_MISMATCH`、`404 QUESTION_NOT_FOUND`、`404 PRACTICE_SESSION_NOT_FOUND`、`409 PRACTICE_SESSION_ENDED`。

#### API-M7-06 结束会话

- `POST /api/v1/practice-sessions/{sessionId}/end`
- 响应 `200`：`PracticeSessionSummary`。
- 规则：进行中会话置为 `completed` 并写入 `endedAt`；已结束会话幂等返回当前汇总。
- 错误：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-07 练习历史列表

- `GET /api/v1/practice-sessions`
- 查询参数：`examCode`（可选）、`page`（默认 1）、`pageSize`（默认 20，1–100）。
- 响应 `200`：`Page<PracticeSessionSummary>`，按 `startedAt DESC`。
- 规则：
  - 只返回至少有一条作答记录的会话；空会话不返回。
  - 进行中且已有作答的会话照常返回。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-08 练习会话详情

- `GET /api/v1/practice-sessions/{sessionId}`
- 响应 `200`：`PracticeSessionDetail`。
- 规则：返回会话汇总和逐题作答记录；只包含已作答题；选项文本由题目选项和答案字母映射。
- 错误：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-09 练习统计

- `GET /api/v1/question-bank/stats`
- 响应 `200`：`PracticeStats`。
- 规则：
  - 按资格和知识点统计题目总数、已刷数、未刷数、覆盖率、作答次数、正确数、正确率。
  - 覆盖率 = 已作答的不同题目数 / 题目总数。
  - 正确率 = 正确提交次数 / 总提交次数。
  - 统计包含三种练习模式的全部作答；空会话不计入。
  - 未分类题目在知识点统计中 `category=null`。

#### API-M7-10 题目详情

- `GET /api/v1/questions/{questionId}`
- 响应 `200`：`QuestionDetail`。
- 用途：错题详情/结果查看；返回答案与解析。
- 错误：`404 QUESTION_NOT_FOUND`。

#### API-M7-11 生成 AI 解析

- `POST /api/v1/questions/{questionId}/ai-explanation`
- 请求体：无。
- 规则：AI 已配置；上下文包含共用材料文本（仅有图片时标注图片材料）；同步生成/覆盖 `ai_explanation`；保留源解析；不写 M5。
- 响应 `200`：`QuestionDetail`。
- 错误：`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`404 QUESTION_NOT_FOUND`、`502/504`。

#### API-M7-12 错题列表

- `GET /api/v1/wrong-items`
- 查询参数：`examCode`（可选）、`page`、`pageSize`。
- 响应 `200`：`Page<WrongItem>`，按 `createdAt DESC`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-13 移除错题

- `DELETE /api/v1/wrong-items/{wrongItemId}`
- 响应 `200`：`{"id": 9}`。
- 错误：`404 WRONG_ITEM_NOT_FOUND`。

---

### 5.8 M8 资格记录

#### API-M8-01 资格列表

- `GET /api/v1/qualifications`
- 查询参数：`page`、`pageSize`。
- 响应 `200`：`Page<Qualification>`，按 `acquiredDate DESC`。
- 允许同名资格多条。

#### API-M8-02 新增资格

- `POST /api/v1/qualifications`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `name` | string | 是 | 1–100，非空白 |
| `acquiredDate` | string | 是 | `YYYY-MM-DD` |
| `score` | string | 否 | 0–64 |

- 响应 `201`：`Qualification`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M8-03 资格详情

- `GET /api/v1/qualifications/{qualificationId}`
- 响应 `200`：`Qualification`。
- 错误：`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-04 更新资格

- `PUT /api/v1/qualifications/{qualificationId}`
- 请求体：`name`、`acquiredDate`、`score` 全量；`score` 省略视为清空。
- 响应 `200`：`Qualification`。
- 错误：`400 VALIDATION_ERROR`、`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-05 删除资格

- `DELETE /api/v1/qualifications/{qualificationId}`
- 响应 `200`：`{"id": 3}`。
- 错误：`404 QUALIFICATION_NOT_FOUND`。

---

### 5.9 S2 AI 配置与任务

#### API-S2-01 读取 AI 配置

- `GET /api/v1/settings/ai`
- 响应 `200`：`AiConfig`；未配置时返回默认对象（`configured=false`，字段为空）。
- 不返回 API Key 密文。

#### API-S2-02 保存 AI 配置

- `PUT /api/v1/settings/ai`
- 请求体：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `endpoint` | string | 条件 | 1–500；启用时必填 |
| `apiKey` | string | 否 | 1–4096；只写；不返回 |
| `model` | string | 条件 | 1–100；启用时必填 |
| `enabled` | boolean | 是 | 是否启用 |
| `clearApiKey` | boolean | 否 | 是否清空已有 Key |

- 规则：
  - `apiKey` 省略时保留已有密文；`clearApiKey=true` 时清空。
  - `apiKey` 与 `clearApiKey=true` 同时出现时返回 `400 AI_CONFIG_INVALID`。
  - `enabled=true` 时 endpoint/model/已有或新 Key 必须齐全，否则 400。
  - 单套配置，固定 `config_key=default`。
- 响应 `200`：`AiConfig`。
- 错误：`400 VALIDATION_ERROR`、`AI_CONFIG_INVALID`。

#### API-S2-03 测试连接

- `POST /api/v1/settings/ai/test`
- 请求体：无；使用已保存配置。
- 响应 `200`：
  ```json
  {
    "connected": false,
    "errorCode": "AI_AUTH_FAILED",
    "message": "鉴权失败",
    "testedAt": "2026-11-28T10:20:00Z"
  }
  ```
- 规则：连接失败是测试结果，仍返回 200；未配置/未启用返回 `409 AI_NOT_CONFIGURED`。
- 错误：`409 AI_NOT_CONFIGURED`。

#### API-S2-04 查询任务状态

- `GET /api/v1/ai-tasks/{taskId}`
- 响应 `200`：`AiTask`。
- 错误：`404 AI_TASK_NOT_FOUND`。

#### API-S2-05 重试失败任务

- `POST /api/v1/ai-tasks/{taskId}/retry`
- 请求体：无。
- 规则：
  - 仅允许 `failed` / `interrupted` 任务重试；其他状态 `409`。
  - 校验目标仍存在、AI 已配置、同目标无活动任务。
  - 创建同类型新任务；旧任务保留。
- 响应 `202`：`AiTask`。
- 错误：`404 AI_TASK_NOT_FOUND`、`409 AI_TASK_NOT_RETRYABLE`、`409 AI_TASK_ALREADY_RUNNING`、`409 AI_NOT_CONFIGURED`、`409 TARGET_NOT_FOUND`。

---

## 6. 完整性、一致性与覆盖检查

### 6.1 模块覆盖

| 模块 | 接口 ID | 覆盖 |
|---|---|---|
| M1 项目与轮次 | M1-01～M1-11 | 列表/筛选、创建、详情、编辑、删除、概览、轮次 CRUD |
| M2 自我介绍 | M2-01～M2-10 | 最终版、待采纳编辑、异步初稿、同步改写、采纳/丢弃、附件 |
| M3 逆质问 | M3-01～M3-04 | 读取、批量保存、第一轮候选、后续轮改写 |
| M4 面试记录与复盘 | M4-01～M4-09 | 问答 CRUD、翻译、复盘生成/编辑 |
| M5 AI 生成记录 | M5-01 | 只读分页 |
| M6 模拟面试 | M6-01～M6-10 | 列表、开始、详情、回答、出题、结束、点评/报告、翻译 |
| M7 题库 | M7-01～M7-13 | 导入、统计、知识点、练习会话、作答、历史、覆盖率/正确率、详情、AI 解析、错题 |
| M8 资格记录 | M8-01～M8-05 | CRUD |
| S2 AI | S2-01～S2-05 | 配置、测试、任务查询/重试 |

### 6.2 页面覆盖

| 页面 | 主要接口 |
|---|---|
| P-01 项目列表 | M1-01 |
| P-02 新建/编辑项目 | M1-02、M1-03、M1-04 |
| P-03 项目概览 | M1-06、M1-07 |
| P-04 自我介绍 | M2-01～M2-10 |
| P-05 面试轮次 | M1-07～M1-11 |
| P-06 逆质问 | M3-01～M3-04 |
| P-07 面试记录与复盘 | M4-01～M4-09 |
| P-08 AI 生成记录 | M5-01 |
| P-09 模拟面试列表 | M6-01 |
| P-10 模拟面试进行 | M6-02～M6-05 |
| P-11 模拟面试结果 | M6-03、M6-06～M6-10 |
| P-12 题库首页 | M7-02 |
| P-13 导入题目 | M7-01 |
| P-14 练习设置 | M7-02、M7-03 |
| P-15 练习页 | M7-04、M7-05、M7-06、M7-11 |
| P-16 错题本 | M7-10、M7-12、M7-13 |
| P-16A 练习历史与统计 | M7-06、M7-07、M7-08、M7-09 |
| P-17 资格记录 | M8-01～M8-05 |
| P-18 设置 | S2-01～S2-03 |

### 6.3 数据库一致性

- 请求/响应字段均来自 `数据库设计.md` 中的列；派生字段见 3.6。2026-12-01 题库扩展新增 `question.passage_id`、`question_passage` 及 `Passage` 模型，已同步到数据库设计。
- 不返回内部字段：`stored_name`、`relative_path`、`api_key_encrypted`、`external_id`、`source_url`。
- 状态枚举与数据库 CHECK 一致：
  - `projectType`：`company_interview` / `case_interview`
  - `draftStatus`：`none` / `not_generated` / `generating` / `generated` / `failed`
  - `pendingSource`：`initial` / `rewrite`
  - `mock status`：`in_progress` / `ended`
  - `messageType`：`question` / `answer`
  - `examCode`：`ap` / `fe` / `toeic` / `spi` / `jlpt_n1`
  - `answer`：`A`–`J`
  - `practiceMode`：`random` / `category` / `wrong`
  - `practiceSessionStatus`：`in_progress` / `completed`
  - `taskStatus`：`pending` / `running` / `succeeded` / `failed` / `interrupted`
- 2026-12-01 新增 `question.passage_id`、`question_passage`、`practice_session`、`practice_answer` 表；新增 `Passage`、`PracticeSessionSummary`、`PracticeSessionDetail`、`PracticeStats` 模型。

### 6.4 架构一致性

- 所有 AI 调用均经后端 S2/S3；前端不直接调用外部 AI。
- 同步场景：复盘、翻译、逆质问候选/改写、AI 解析、模拟面试出题、连接测试。
- 异步场景：自我介绍初稿、模拟面试有回答时的点评/报告；`202 + AiTask` 轮询。0 题结束不创建任务，返回 200 + `noticeCode`，并持久化通用点评/报告。
- M5 只读接口，不提供写接口；项目域 AI 操作成功后由服务端写 `project_ai_record`。
- 模拟面试、题库 AI 调用不写 M5。
- 删除项目/轮次时活动任务标记 `interrupted`；文件下载校验归属。
- 无自由聊天、导入历史、用户/权限、导出/备份接口。

### 6.5 已知边界

- 文件下载是统一 JSON 响应的唯一例外，返回二进制流。
- 非分页列表：轮次、逆质问、问答、消息、附件；规模受项目/轮次上限约束。
- 项目列表关键词搜索由后端 ILIKE 实现；不在 API 层暴露 SQL。
- 错题答对后不自动移除；无“自动移出错题”接口。
- 题目详情接口返回答案/解析；练习列表接口不返回，避免提前显示。
- 模拟面试 0 题结束不调用 AI，结束接口返回 `noticeCode=ZERO_ANSWER_SESSION`，并持久化通用点评/报告；结果页据此展示。

---

## 7. 已确认设计选项

> 2026-11-28 已确认 API-Q1～API-Q8；2026-11-29 修订：0 题结束持久化通用点评/报告，导入结果保留 `skipped`。以下保留问题与结论，供追溯。

### API-Q1 JSON 字段命名

**问题**：请求/响应 JSON 字段使用 camelCase 还是与数据库一致的 snake_case？

**本设计的选择**：camelCase，映射到 DB snake_case。

**建议**：camelCase。Vue/TypeScript 前端和后端 DTO 更自然；数据库字段不变。

**已确认（2026-11-28）：采用 camelCase。**

### API-Q2 统一响应结构

**问题**：是否采用 `success/data/error/requestId` 统一包裹？

**本设计的选择**：采用统一包裹；列表 `data` 内使用 `items/page/pageSize/total/totalPages`。

**建议**：采用。便于前端统一拦截、错误码映射和分页处理。

**已确认（2026-11-28）：采用统一包裹结构。**

### API-Q3 更新接口使用方法

**问题**：项目/轮次更新使用 `PATCH` 部分更新，还是 `PUT` 整体替换？

**本设计的选择**：使用 `PATCH`；省略字段保持原值，显式 `null` 清空可空字段。

**为什么问**：项目类型切换时，若用 `PUT` 容易把旧岗位/案件字段清空，与 Q-17 冲突；`PATCH` 更适合保留字段。

**建议**：`PATCH`。

**已确认（2026-11-28）：项目/轮次更新采用 `PATCH`。**

### API-Q4 模拟面试答题与出题是否合并

**问题**：用户发送回答时，是否用一个接口同时保存回答并生成下一题？

**本设计的选择**：拆成 `POST /answers`（保存回答）和 `POST /questions`（生成下一题）。

**为什么问**：AI 出题失败时，回答已经保存，用户可只重试出题，不会重复保存回答；合并接口难以表达部分成功。

**建议**：拆分。

**已确认（2026-11-28）：保存回答与生成下一题拆分为两个接口。**

### API-Q5 模拟面试是否允许 0 题结束（已确认：允许）

**问题**：用户开始模拟面试后一题未答，是否允许结束？

**确认结果（2026-11-29 修订）**：允许 0 题结束。0 题时不创建 AI 任务，但会持久化一条通用点评和一条通用报告，返回 `noticeCode=ZERO_ANSWER_SESSION`；有回答时仍由 AI 自动生成点评/报告。

**为什么问**：0 题结束时点评/报告缺少素材；用户已明确希望“随时结束”包含 0 题，因此采用通用提示而非报错。

### API-Q6 练习判题是否由服务端完成

**问题**：练习判题和错题写入是否由服务端接口完成？

**本设计的选择**：`POST /questions/{id}/check` 服务端判题；答错自动写 `wrong_item`；答对不移除。

**建议**：服务端判题。符合 Q-10，避免前端绕过判题/错题规则。

**已确认（2026-11-28）：采用服务端判题；答错自动写错题，答对不移除。**

### API-Q7 逆质问保存方式

**问题**：本轮逆质问使用批量 `PUT` 整体替换，还是逐条 CRUD？

**本设计的选择**：批量 `PUT`；生成候选/改写返回未持久化列表，用户编辑后整体保存。

**建议**：批量 `PUT`。与页面“编辑后保存本轮版本”一致，减少接口数量。

**已确认（2026-11-28）：采用批量 `PUT`。**

### API-Q8 AI Key 更新语义

**问题**：保存 AI 配置时如何区分“保留旧 Key”和“清空 Key”？

**本设计的选择**：`apiKey` 省略表示保留；`clearApiKey=true` 表示清空；明文 Key 永不返回。

**建议**：采用该语义。

**已确认（2026-11-28）：采用该语义。**

---

## 8. 下一步

1. API-Q1～API-Q8 已确认；第 7 节为确认记录。
2. 以本文件作为 API 契约基线；等待你审核后，再进入接口实现与任务拆分。
3. 实现前可补充 OpenAPI/Swagger 文档；本阶段不写业务代码。
4. 若后续需要远程访问，再追加认证与接口级权限设计。
