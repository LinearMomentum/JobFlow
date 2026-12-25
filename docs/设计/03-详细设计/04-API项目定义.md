# 04 API 项目定义

> 编号：DD-API  
> 版本：v1.0 / 2026-12-04  
> 状态：已确认（来自 API 接口设计 v1.0 的详细层）  
> 对应旧文档：`API接口设计.md` §1–§5；`api-rules.md`

---

## 1. 目的与范围

本文给出 JobFlow 全部 HTTP 接口的字段级契约：请求、响应、业务规则、错误码。

通用约定、统一响应结构、HTTP 状态码表见 [../02-基本设计/05-接口设计.md](../02-基本设计/05-接口设计.md)；本文重点是可实现的接口级定义。

---

## 2. 通用约定摘要

- Base URL：`/api/v1`；本地 `http://127.0.0.1:8080/api/v1`。
- JSON camelCase；日期 `YYYY-MM-DD`；时间戳 ISO 8601 UTC。
- 分页：`page` 从 1 开始，默认 1；`pageSize` 默认 20，最大 100。
- 成功响应：`{ success, data, error, requestId }`。
- 失败响应：`{ success:false, data:null, error:{ code, message, details }, requestId }`。
- 创建 `201`；异步任务 `202`；读取/更新/同步生成/删除 `200`。
- 无登录、无 401/403；仅本机访问。
- 删除为硬删除，成功返回 `200` + `{ "id": ... }`。
- AI 场景 single-flight：同场景同目标重复触发返回 `409 AI_TASK_ALREADY_RUNNING`。

---

## 3. 资源模型字段

### 3.1 通用

**`Page<T>`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `items` | array | 当前页数据 |
| `page` | number | 页码，从 1 开始 |
| `pageSize` | number | 每页条数 |
| `total` | number | 总条数 |
| `totalPages` | number | 总页数 |

**`AiTask`**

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

### 3.2 项目域

**`ProjectListItem`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project.id` |
| `projectName` * | string | `company_name` + 当前类型名称 |
| `projectType` | string | `project.project_type` |
| `companyName` | string | `project.company_name` |
| `companyAddress` | string/null | `project.company_address` |
| `applicationPlatform` | string/null | `project.application_platform` |
| `jobTitle` / `caseTitle` | string/null | 对应字段 |
| `roundCount` * | number | 项目轮次数 |
| `nextInterviewDate` | string/null | `interview_date >= 今日` 的最小值；无则为 null |
| `nextInterviewTime` | string/null | 同日最早的已填开始时间 HH:mm |
| `updatedAt` | string | `project.updated_at` |

**`Project`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project.id` |
| `projectType` | string | `project.project_type` |
| `companyName` | string | `project.company_name` |
| `applicationPlatform` | string/null | `project.application_platform` |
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

**`CreateProjectResult`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `project` | `Project` | 新项目 |
| `selfIntroDraftTaskId` * | number/null | 非首个项目且 AI 已配置时的初稿任务 |

**`Round`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_round.id` |
| `projectId` | number | `project_round.project_id` |
| `roundNo` | number | `project_round.round_no` |
| `name` | string | `project_round.name` |
| `interviewDate` | string | `project_round.interview_date` |
| `interviewTime` | string/null | `project_round.interview_time` (HH:mm) |
| `interviewUrl` | string/null | `project_round.interview_url` |
| `plannedDurationMinutes` | number | `project_round.planned_duration_minutes` |
| `status` * | string | `not_recorded` / `recorded` / `reviewed` |
| `qaCount` * | number | 该轮问答数 |
| `hasReview` * | boolean | 是否存在 `round_review` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`ProjectOverview`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `project` | `Project` | 项目详情 |
| `rounds` | `Round[]` | 按 `roundNo` 升序 |
| `selfIntro` | `SelfIntroSummary` | 自我介绍状态 |
| `aiRecord` | object | `{ lastUpdatedAt: string/null, count: number }` * |

**`SelfIntroSummary`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `draftStatus` | string | `project_self_intro.draft_status` |
| `hasFinal` * | boolean | `final_content != null` |
| `hasPending` * | boolean | `pending_content != null` |
| `pendingGeneratedAt` | string/null | `pending_generated_at` |
| `draftTaskId` * | number/null | 最近 `self_intro_initial` 任务 |

**`SelfIntro`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `finalContent` | string/null | `final_content` |
| `pendingContent` | string/null | `pending_content` |
| `pendingSource` | string/null | `pending_source` |
| `draftStatus` | string | `draft_status` |
| `pendingGeneratedAt` | string/null | `pending_generated_at` |
| `draftTaskId` * | number/null | 最近任务 |
| `attachments` | `Attachment[]` | 附件列表 |
| `updatedAt` | string | `updated_at` |

**`Attachment`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_attachment.id` |
| `originalName` | string | `original_name` |
| `contentType` | string/null | `content_type` |
| `fileSizeBytes` | number | `file_size_bytes` |
| `createdAt` | string | `created_at` |
| `downloadUrl` * | string | `/api/v1/projects/{projectId}/attachments/{id}/download` |

> 不返回 `stored_name`、`relative_path`。

**`ReverseQuestion`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `reverse_question.id` |
| `content` | string | `reverse_question.content` |
| `note` | string/null | `reverse_question.note` |
| `sortOrder` | number | `reverse_question.sort_order` |

**`ReverseQuestionList`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `items` | `ReverseQuestion[]` | 当前轮条目 |
| `canGenerate` * | boolean | 第一轮且岗位/案件信息齐全 |
| `generateBlockedReason` * | string/null | 禁用原因码 |
| `canRewrite` * | boolean | 后续轮且上一轮复盘存在 |
| `rewriteBlockedReason` * | string/null | 禁用原因码 |
| `previousRoundId` * | number/null | 上一轮 id |
| `previousReviewAvailable` * | boolean | 上一轮复盘是否存在 |

**`QaItem`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `qa_item.id` |
| `questionText` | string | `qa_item.question_text` |
| `answerText` | string | `qa_item.answer_text` |
| `sortOrder` | number | `qa_item.sort_order` |
| `translation` | `QaTranslation`/null | `qa_translation` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`QaTranslation`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `jpQuestionText` | string | `jp_question_text` |
| `jpAnswerText` | string | `jp_answer_text` |
| `updatedAt` | string | `updated_at` |

**`Review`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `roundId` | number | `round_review.round_id` |
| `content` | string | `round_review.content` |
| `generatedAt` | string | `generated_at` |
| `updatedAt` | string | `updated_at` |

**`AiRecord`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `project_ai_record.id` |
| `sceneType` | string | `scene_type` |
| `triggerText` | string | `trigger_text` |
| `resultText` | string | `result_text` |
| `createdAt` | string | `created_at` |

### 3.3 模拟面试

**`MockSessionSummary`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | `mock_session.id` |
| `status` | string | `in_progress` / `ended` |
| `startedAt` | string | `started_at` |
| `endedAt` | string/null | `ended_at` |
| `answeredCount` * | number | answer 消息数 |
| `feedbackStatus` * | string | `not_started` / `generating` / `generated` / `failed` |
| `reportStatus` * | string | 同上 |
| `createdAt` | string | `created_at` |

**`MockSessionDetail`**

| 字段 | 类型 | 说明 |
|---|---|---|
| 会话字段 | `MockSessionSummary` | 同上 |
| `messages` | `MockMessage[]` | 按 `sortOrder` 升序 |
| `feedback` | `MockText`/null | 点评 |
| `report` | `MockText`/null | 报告 |
| `feedbackTaskId` * | number/null | 最近一次点评任务 |
| `reportTaskId` * | number/null | 最近一次报告任务 |
| `updatedAt` | string | `updated_at` |

**`MockMessage`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `mock_message.id` |
| `messageType` | string | `message_type` |
| `content` | string | `content` |
| `translatedText` | string/null | `translated_text` |
| `sortOrder` | number | `sort_order` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`MockText`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `content` | string | `mock_feedback.content` / `mock_report.content` |
| `generatedAt` | string | `generated_at` |
| `updatedAt` | string | `updated_at` |

**`EndMockSessionResult`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `session` | `MockSessionSummary` | 结束后的会话 |
| `feedbackTaskId` | number/null | 有回答时的点评任务；0 题为 null |
| `noticeCode` * | string/null | 0 题时为 `ZERO_ANSWER_SESSION` |

### 3.4 题库与资格

**`QuestionSummary`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `category` | string/null | `category` |
| `questionText` | string | `question_text` |
| `createdAt` | string | `created_at` |

**`Passage`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question_passage.id` |
| `text` | string/null | `passage_text` |
| `imageUrls` * | string[] | `passage_image_urls` 解析结果；无图片为空数组 |

> `text` 与 `imageUrls` 至少一项非空；`{{fig:N}}` 指向 `imageUrls[N]`。

**`PracticeQuestion`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `category` | string/null | `category` |
| `passage` | `Passage`/null | 共用材料 |
| `questionText` | string | `question_text` |
| `optionA`~`optionD` | string | 前四个选项（兼容字段） |
| `options` * | string[] | 全部选项（4〜10 个），按 A〜J 顺序 |
| `imageUrls` * | string[] | `image_urls` 解析结果 |
| `updatedAt` | string | `updated_at` |

> 练习出题不返回答案、解析、AI 解析。

**`QuestionDetail`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `sourceSection` | string/null | `source_section` |
| `sourceYear` | string/null | `source_year` |
| `sourceQuestionNo` | string/null | `source_question_no` |
| `category` | string/null | `category` |
| `passage` | `Passage`/null | 共用材料 |
| `questionText` | string | `question_text` |
| `optionA`~`optionD` | string | 前四个选项 |
| `options` * | string[] | 全部选项 |
| `answer` | string | A〜J |
| `explanation` | string/null | `explanation` |
| `aiExplanation` | string/null | `ai_explanation` |
| `imageUrls` * | string[] | `image_urls` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

> 不返回 `external_id`、`source_url`。

**`StartPracticeSessionResponse`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `sessionId` | number/null | 无题目时为 null，不创建会话 |
| `questions` * | `PracticeQuestion[]` | 本次抽到的题目 |

**`PracticeSessionSummary`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | `practice_session.id` |
| `examCode` | string | `exam_code` |
| `mode` | string | `random` / `category` / `wrong` |
| `category` | string/null | 按知识点会话的分类 |
| `status` | string | `in_progress` / `completed` |
| `startedAt` | string | 开始时间 |
| `endedAt` | string/null | 结束时间 |
| `requestedLimit` | number | 请求题数上限 |
| `questionCount` | number | 实际题数 |
| `answeredCount` * | number | 已作答数 |
| `correctCount` * | number | 正确数 |
| `accuracy` * | number | 单会话正确率，0–1 |

**`PracticeAnswerDetail`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `questionId` | number | 题目 ID |
| `category` | string/null | 知识点 |
| `sourceSection` | string/null | 分区/题型 |
| `questionText` | string | 题干 |
| `selectedAnswer` | string | 所选字母 A〜J |
| `selectedOptionText` | string/null | 所选选项文本 |
| `correctAnswer` | string | 正确答案字母 |
| `correctOptionText` | string/null | 正确选项文本 |
| `correct` | boolean | 是否答对 |
| `answeredAt` | string | 作答时间 |

**`PracticeSessionDetail`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `session` | `PracticeSessionSummary` | 会话汇总 |
| `answers` * | `PracticeAnswerDetail[]` | 已作答题列表，按作答时间升序 |

**`ExamPracticeStat`**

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

**`CategoryPracticeStat`**：字段同 `ExamPracticeStat`，另增加 `category`（string/null）；未分类为 null。

**`PracticeStats`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `exams` * | `ExamPracticeStat[]` | 按资格统计 |
| `categories` * | `CategoryPracticeStat[]` | 按知识点统计 |

**`CheckResult`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `correct` | boolean | 是否答对 |
| `correctAnswer` | string | 正确答案 A〜J |
| `explanation` | string/null | 源解析 |
| `aiExplanation` | string/null | AI 解析 |
| `wrongItemId` * | number/null | 答错时返回错题标记 id；答对为 null |

**`WrongItem`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | `wrong_item.id` |
| `questionId` | number | `wrong_item.question_id` |
| `examCode` | string | 题目所属资格 |
| `category` | string/null | 题目知识点 |
| `questionText` | string | 题干摘要/全文 |
| `createdAt` | string | `wrong_item.created_at` |

**`QuestionBankSummary`**：`items: [{ examCode, questionCount, wrongCount }]`，固定五资格。

**`QuestionCategoryItem`**：`category`、`questionCount` *。

**`ImportResult`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `total` | number | 数据行总数 |
| `success` | number | 成功写入行数 |
| `skipped` | number | 因重复跳过的行数 |
| `failed` | number | 校验失败行数 |
| `errors` | array | `{ rowNumber, field, message }` |

**`Qualification`**

| 字段 | 类型 | 来源 |
|---|---|---|
| `id` | number | `qualification.id` |
| `name` | string | `name` |
| `acquiredDate` | string | `acquired_date` |
| `score` | string/null | `score` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

### 3.5 AI 配置

**`AiConfig`**

| 字段 | 类型 | 说明 |
|---|---|---|
| `configured` * | boolean | 是否已启用且必填配置齐全 |
| `endpoint` | string/null | `endpoint` |
| `model` | string/null | `model` |
| `enabled` | boolean | `enabled` |
| `hasApiKey` * | boolean | 是否存在密文 |
| `lastTestStatus` | string | `not_tested` / `success` / `failed` |
| `lastTestedAt` | string/null | `last_tested_at` |
| `updatedAt` | string | `updated_at` |

> 不返回 `api_key_encrypted`；`apiKey` 仅写入。

---

## 4. 接口详细定义

### 4.1 M1 项目与轮次

#### API-M1-01 项目列表

- `GET /projects`
- 查询参数：

| 参数 | 类型 | 必填 | 默认 | 校验 |
|---|---|---|---|---|
| `keyword` | string | 否 | — | 0–100 字符；匹配公司名/岗位名/案件名 |
| `type` | string | 否 | `all` | `all` / `company_interview` / `case_interview` |
| `page` | number | 否 | 1 | ≥1 |
| `pageSize` | number | 否 | 20 | 1–100 |

- 响应 `200`：`Page<ProjectListItem>`。
- 规则：按 `nextInterviewDate ASC`（无下一轮面试排最后）、`updatedAt DESC` 排序；`projectName` 派生；空结果返回空分页。
- 错误：`400 VALIDATION_ERROR`。

#### API-M1-02 新建项目

- `POST /projects`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `projectType` | string | 是 | `company_interview` / `case_interview` |
| `companyName` | string | 是 | 1–200，非空白 |
| `applicationPlatform` | string/null | 否 | 0–100 |
| `companyNature` | string | 否 | 0–100 |
| `companyAddress` | string | 否 | 0–300 |
| `companyScope` | string | 否 | 0–100000 |
| `jobTitle` | string | 条件 | 公司型必填，1–200 |
| `jobDescription` | string | 条件 | 公司型必填，1–100000 |
| `caseTitle` | string | 条件 | 案件型必填，1–200 |
| `caseDescription` | string | 条件 | 案件型必填，1–100000 |

- 响应 `201`：`CreateProjectResult`。
- 规则：
  - 创建项目 + 初始化 `project_self_intro` 一行。
  - 首个项目（系统中无其他项目）不自动生成初稿。
  - 非首个项目且 AI 已配置：创建 `self_intro_initial` 异步任务；AI 未配置则 `draftStatus=not_generated`。
  - 公司型/案件型字段由服务端按类型校验。
- 错误：`400 VALIDATION_ERROR`。

#### API-M1-03 项目详情

- `GET /projects/{projectId}`
- 响应 `200`：`Project`。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-04 编辑项目

- `PATCH /projects/{projectId}`
- 请求体：创建字段的全部或部分；`projectType` 可变更。
- 规则：
  - 未提交字段保持不变；显式 `null` 清空可空字段。
  - 类型变更后按新类型校验。
  - 旧类型字段保留，不自动清空。
- 响应 `200`：`Project`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M1-05 删除项目

- `DELETE /projects/{projectId}`
- 响应 `200`：`{"id": 1}`。
- 规则：
  - 活动 AI 任务标记 `interrupted`。
  - 按数据库删除顺序清理项目域数据；删除附件文件。
  - 模拟面试、题库、资格记录不受影响。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-06 项目概览

- `GET /projects/{projectId}/overview`
- 响应 `200`：`ProjectOverview`。
- 规则：轮次状态、问答数、是否复盘、自我介绍状态、AI 记录最近时间均派生。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-07 轮次列表

- `GET /projects/{projectId}/rounds`
- 响应 `200`：`Round[]`，按 `roundNo` 升序。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M1-08 添加轮次

- `POST /projects/{projectId}/rounds`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `name` | string | 否 | 1–50；缺省为“第 N 轮” |
| `interviewDate` | string | 是 | `YYYY-MM-DD` |
| `interviewTime` | string/null | 否 | HH:mm，PATCH 显式传 null 清空 |
| `interviewUrl` | string/null | 否 | HTTP/HTTPS，最多 2048 字符。PATCH 省略保留，null 或空字符串清空 |
| `plannedDurationMinutes` | number | 是 | 1–1440 |

- 规则：服务端分配下一个 `roundNo`（1–3），不可由客户端指定；最多 3 轮；项目更新时间回写。
- 响应 `201`：`Round`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`、`409 ROUND_LIMIT_REACHED`。

#### API-M1-09 轮次详情

- `GET /projects/{projectId}/rounds/{roundId}`
- 响应 `200`：`Round`。
- 错误：`404 PROJECT_NOT_FOUND` / `ROUND_NOT_FOUND`（轮次不属于该项目视同不存在）。

#### API-M1-10 编辑轮次

- `PATCH /projects/{projectId}/rounds/{roundId}`
- 请求体：`name` / `interviewDate` / `interviewTime` / `interviewUrl` / `plannedDurationMinutes` 的部分或全部；`roundNo` 不可修改。
- 响应 `200`：`Round`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M1-11 删除轮次

- `DELETE /projects/{projectId}/rounds/{roundId}`
- 规则：级联删除本轮逆质问、问答、翻译、复盘；项目保留。
- 响应 `200`：`{"id": 2}`。
- 错误：`404 ROUND_NOT_FOUND`。

---

### 4.2 M2 自我介绍与附件

#### API-M2-01 自我介绍详情

- `GET /projects/{projectId}/self-intro`
- 响应 `200`：`SelfIntro`；无记录时返回默认对象（`draftStatus=none`，内容为空，附件为空）。
- 错误：`404 PROJECT_NOT_FOUND`。

#### API-M2-02 保存最终版

- `PUT /projects/{projectId}/self-intro/final`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：更新 `final_content`；不保留旧版本；项目更新时间回写。
- 响应 `200`：`SelfIntro`。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M2-03 保存待采纳版本

- `PUT /projects/{projectId}/self-intro/pending`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：
  - 必须存在待采纳内容；仅更新 `pending_content`，不改 `final_content`。
  - 保留原 `pending_source`；项目更新时间回写。
  - 不保留待采纳历史版本。
  - 若存在活动初稿任务，返回 `409 AI_TASK_ALREADY_RUNNING`。
- 响应 `200`：`SelfIntro`。
- 错误：`400 VALIDATION_ERROR`、`409 SELF_INTRO_PENDING_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`、`404 PROJECT_NOT_FOUND`。

#### API-M2-04 异步生成初稿

- `POST /projects/{projectId}/self-intro/initial-draft`
- 请求体：`{ "overwritePending": false }`（可选，默认 false）。
- 规则：
  - 前置：尚无最终版；AI 已配置；无同目标活动任务。
  - 已有最终版返回 `409 SELF_INTRO_FINAL_EXISTS`。
  - 已有待采纳且 `overwritePending=false` 返回 `409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`。
  - 创建 `self_intro_initial` 异步任务；`draftStatus=generating`。
  - 成功后写 `pending_content`、`pending_source=initial`、`draftStatus=generated`，并写 M5。
- 响应 `202`：`AiTask`。
- 错误：`409 SELF_INTRO_FINAL_EXISTS`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`404 PROJECT_NOT_FOUND`。

#### API-M2-05 同步改写

- `POST /projects/{projectId}/self-intro/rewrite`
- 请求体：`{ "overwritePending": false }`。
- 规则：
  - 前置：已有最终版；AI 已配置；无活动任务。
  - 上下文按 S3 场景配方（当前最终版为底稿 + 历史材料）。
  - 成功后写 `pending_content`、`pending_source=rewrite`、`draftStatus=generated`，并写 M5。
  - 不覆盖最终版；只进入待采纳。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_FINAL_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`502 AI_PROVIDER_ERROR`、`504 AI_PROVIDER_TIMEOUT`。

#### API-M2-06 采纳待采纳版本

- `POST /projects/{projectId}/self-intro/adopt`
- 规则：`final_content = pending_content`；清空待采纳字段；`draftStatus=none`；不保留旧版本；若有活动初稿任务，先标记 `interrupted`。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-07 丢弃待采纳版本

- `DELETE /projects/{projectId}/self-intro/pending`
- 规则：清空待采纳内容；若有活动初稿任务，标记 `interrupted`。
- 响应 `200`：`SelfIntro`。
- 错误：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-08 上传 Word 附件

- `POST /projects/{projectId}/attachments`
- `Content-Type: multipart/form-data`，字段 `file`。
- 规则：仅 `.doc` / `.docx`，≤20 MB；存储名由服务端生成；只留元数据 + 本地文件。
- 响应 `201`：`Attachment`。
- 错误：`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`、`404 PROJECT_NOT_FOUND`。

#### API-M2-09 下载附件

- `GET /projects/{projectId}/attachments/{attachmentId}/download`
- 响应：`200` 二进制流，`Content-Disposition: attachment; filename="..."`。
- 说明：这是统一 JSON 响应的唯一例外；错误仍返回 JSON 错误结构。
- 错误：`404 ATTACHMENT_NOT_FOUND`。

#### API-M2-10 删除附件

- `DELETE /projects/{projectId}/attachments/{attachmentId}`
- 规则：删除元数据；事务提交后删除本地文件。
- 响应 `200`：`{"id": 3}`。
- 错误：`404 ATTACHMENT_NOT_FOUND`。

---

### 4.3 M3 逆质问

#### API-M3-01 读取本轮逆质问

- `GET /projects/{projectId}/rounds/{roundId}/reverse-questions`
- 响应 `200`：`ReverseQuestionList`。
- 规则：
  - `canGenerate`：第一轮且公司型岗位信息/案件型案件信息齐全。
  - `canRewrite`：第二轮起且上一轮复盘存在。
  - 禁用原因码用于前端提示。
  - 历史版本：前端按轮次调用本接口读取，只读展示；不需要单独的历史接口。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M3-02 批量保存本轮逆质问

- `PUT /projects/{projectId}/rounds/{roundId}/reverse-questions`
- 请求体：

```json
{
  "items": [
    { "content": "...", "note": "...", "sortOrder": 0 }
  ]
}
```

- 规则：整体替换本轮条目；`items` 最多 100 条；未提供 `sortOrder` 时按数组顺序；不覆盖其他轮次；项目更新时间回写。
- 响应 `200`：`ReverseQuestion[]`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M3-03 第一轮候选生成

- `POST /projects/{projectId}/rounds/{roundId}/reverse-questions/candidates`
- 请求体：无。
- 规则：仅第一轮；使用公司型岗位信息或案件型案件信息；同步 AI；不落库，返回候选由用户选择后批量保存；成功写 M5（`reverse_question_initial`）。
- 响应 `200`：`{ "candidates": [{ "content": "..." }] }`。
- 错误：`409 REVERSE_ACTION_NOT_APPLICABLE`、`409 REVERSE_PREREQUISITE_MISSING`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M3-04 后续轮改写

- `POST /projects/{projectId}/rounds/{roundId}/reverse-questions/rewrite`
- 请求体：无。
- 规则：仅第二轮起；要求上一轮复盘存在；上下文 = 客户公司 + 岗位/案件信息 + 上一轮逆质问 + 上一轮复盘；同步 AI；不落库；成功写 M5（`reverse_question_rewrite`）。
- 响应 `200`：`{ "items": [{ "content": "..." }] }`。
- 错误：`409 REVERSE_ACTION_NOT_APPLICABLE`、`409 PREVIOUS_REVIEW_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

---

### 4.4 M4 面试记录与复盘

#### API-M4-01 问答列表

- `GET /projects/{projectId}/rounds/{roundId}/qa-items`
- 响应 `200`：`QaItem[]`，按 `sortOrder` 升序。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M4-02 新增问答

- `POST /projects/{projectId}/rounds/{roundId}/qa-items`
- 请求体：`{ "questionText": "...", "answerText": "...", "sortOrder": 0 }`；问题和回答必填，`sortOrder` 可选，省略时追加到末尾。
- 响应 `201`：`QaItem`。
- 错误：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M4-03 更新问答

- `PUT /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- 请求体：`questionText`、`answerText`、`sortOrder` 全量。
- 规则：更新问答；已有日语翻译保留，不自动删除；用户可重新翻译。
- 响应 `200`：`QaItem`。
- 错误：`400 VALIDATION_ERROR`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-04 删除问答

- `DELETE /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- 规则：级联删除该问答翻译；复盘不删除。
- 响应 `200`：`{"id": 5}`。
- 错误：`404 QA_ITEM_NOT_FOUND`。

#### API-M4-05 翻译本轮问答

- `POST /projects/{projectId}/rounds/{roundId}/translations`
- 请求体：无。
- 规则：
  - 前置：本轮至少一条问答；AI 已配置。
  - 同步翻译问题 + 回答；upsert `qa_translation`；覆盖已有翻译。
  - 成功写 M5（`qa_translation`）。
- 响应 `200`：`QaItem[]`（含翻译）。
- 错误：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-06 编辑单条翻译

- `PUT /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}/translation`
- 请求体：`{ "jpQuestionText": "...", "jpAnswerText": "..." }`。
- 规则：翻译必须已存在；只更新，不新建。
- 响应 `200`：`QaTranslation`。
- 错误：`400 VALIDATION_ERROR`、`409 TRANSLATION_NOT_FOUND`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-07 读取复盘

- `GET /projects/{projectId}/rounds/{roundId}/review`
- 响应 `200`：`Review | null`（无复盘时 data 为 null）。
- 错误：`404 ROUND_NOT_FOUND`。

#### API-M4-08 生成复盘

- `POST /projects/{projectId}/rounds/{roundId}/review/generate`
- 请求体：无。
- 规则：
  - 前置：本轮至少一条问答；AI 已配置。
  - 上下文：本轮问答 + 项目 AI 生成记录 + 本轮逆质问 + 公司 + 岗位/案件信息。
  - 同步生成；upsert `round_review`；覆盖已有复盘；写 M5（`interview_review`）。
- 响应 `200`：`Review`。
- 错误：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-09 编辑复盘

- `PUT /projects/{projectId}/rounds/{roundId}/review`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：复盘必须已存在；只更新，不新建。
- 响应 `200`：`Review`。
- 错误：`400 VALIDATION_ERROR`、`404 REVIEW_NOT_FOUND`。

---

### 4.5 M5 项目 AI 生成记录

#### API-M5-01 生成记录列表

- `GET /projects/{projectId}/ai-records`
- 查询参数：`sceneType`（可选，枚举）、`page`、`pageSize`。
- 响应 `200`：`Page<AiRecord>`，按 `createdAt DESC`。
- 规则：只读；无新增/编辑/删除接口。
- 错误：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

---

### 4.6 M6 模拟面试

#### API-M6-01 会话列表

- `GET /mock-sessions`
- 查询参数：`status`（可选：`in_progress` / `ended`）、`page`、`pageSize`。
- 响应 `200`：`Page<MockSessionSummary>`，按 `startedAt DESC`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M6-02 开始模拟面试

- `POST /mock-sessions`
- 请求体：无。
- 规则：至少一条已保存复盘；AI 已配置；创建 `in_progress` 会话；不生成第一题；不关联项目。
- 响应 `201`：`MockSessionSummary`。
- 错误：`409 MOCK_REVIEWS_REQUIRED`、`409 AI_NOT_CONFIGURED`。

#### API-M6-03 会话详情

- `GET /mock-sessions/{sessionId}`
- 响应 `200`：`MockSessionDetail`。
- 错误：`404 RESOURCE_NOT_FOUND`。

#### API-M6-04 保存回答

- `POST /mock-sessions/{sessionId}/answers`
- 请求体：`{ "answerText": "..." }`，1–20000 字符。
- 规则：会话必须 `in_progress`；最后一条消息必须是 `question`，否则 `409 MOCK_ANSWER_OUT_OF_ORDER`；只保存回答，不调用 AI。
- 响应 `201`：`MockMessage`（`messageType=answer`）。
- 错误：`400 VALIDATION_ERROR`、`409 MOCK_SESSION_ENDED`、`409 MOCK_ANSWER_OUT_OF_ORDER`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-05 生成下一题

- `POST /mock-sessions/{sessionId}/questions`
- 请求体：无。
- 规则：会话必须 `in_progress`；AI 已配置；最后一条消息不能是未回答的 `question`；同步 AI；上下文 = 全部历史复盘 + 本次已答问答；保存为 `question`；不写 M5。
- 响应 `200`：`MockMessage`（`messageType=question`）。
- 错误：`409 MOCK_SESSION_ENDED`、`409 MOCK_QUESTION_ALREADY_PENDING`、`409 AI_NOT_CONFIGURED`、`502/504`。

#### API-M6-06 结束会话

- `POST /mock-sessions/{sessionId}/end`
- 请求体：无。
- 规则：
  - 会话必须 `in_progress`；设置 `status=ended`、`ended_at=now()`。
  - **0 题**：允许结束；不要求 AI 配置；不创建任务；写入通用点评/报告：
    - 点评：`本次模拟面试未作答，暂无有效点评。`
    - 报告：`本次模拟面试未作答，未生成总结报告。`
    - `feedbackStatus` / `reportStatus` 为 `generated`。
  - **≥1 题**：AI 必须已配置；只使用已作答问答；创建 `mock_feedback` 异步任务；点评成功后创建 `mock_report` 任务。
  - 不写项目 AI 记录。
- 响应：
  - 有回答：`202` + `{ session, feedbackTaskId, noticeCode:null }`。
  - 0 题：`200` + `{ session, feedbackTaskId:null, noticeCode:"ZERO_ANSWER_SESSION" }`。
- 错误：`409 MOCK_SESSION_ENDED`、`409 AI_NOT_CONFIGURED`（仅 ≥1 题）、`409 AI_TASK_ALREADY_RUNNING`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-07 编辑点评

- `PUT /mock-sessions/{sessionId}/feedback`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：点评必须已生成；只更新；若点评任务活动，返回 `409 AI_TASK_ALREADY_RUNNING`。
- 响应 `200`：`MockText`。
- 错误：`400 VALIDATION_ERROR`、`404 MOCK_FEEDBACK_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-08 编辑报告

- `PUT /mock-sessions/{sessionId}/report`
- 请求体：`{ "content": "..." }`，1–100000 字符。
- 规则：报告必须已生成；只更新；若报告任务活动，返回 `409 AI_TASK_ALREADY_RUNNING`。
- 响应 `200`：`MockText`。
- 错误：`400 VALIDATION_ERROR`、`404 MOCK_REPORT_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-09 翻译全部回答

- `POST /mock-sessions/{sessionId}/translations`
- 请求体：无。
- 规则：至少一条回答；AI 已配置；同步翻译所有 `answer` 消息；upsert `translated_text`；覆盖已有翻译；不写 M5。
- 响应 `200`：`MockMessage[]`。
- 错误：`409 MOCK_ANSWER_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M6-10 编辑单条回答翻译

- `PUT /mock-sessions/{sessionId}/messages/{messageId}/translation`
- 请求体：`{ "translatedText": "..." }`，1–20000 字符。
- 规则：仅 `answer` 消息可编辑；问题不允许设置翻译。
- 响应 `200`：`MockMessage`。
- 错误：`400 VALIDATION_ERROR`、`409 NOT_ANSWER_MESSAGE`、`404 RESOURCE_NOT_FOUND`。

---

### 4.7 M7 题库

#### API-M7-01 CSV 导入

- `POST /questions/import`
- `Content-Type: multipart/form-data`，字段 `file`（UTF-8 CSV，≤10 MB）。
- 响应 `200`：`ImportResult`。
- 规则：
  - 校验表头、必填字段、exam、answer、选项。
  - `option_e`〜`option_j` 可选；出现时必须从 E 开始连续；answer 不得超过实际选项数。
  - `external_id` 非空时按 `exam + external_id` 判重，重复跳过；为空不去重。
  - `image_urls` 为可选 JSON 字符串数组；仅 http/https，最多 20 个。
  - `passage_key`、`passage_text`、`passage_image_urls` 可选；材料字段必须配合 `passage_key`。
  - 同一 `exam + passage_key` 的合法行至少一行提供材料，且所有非空材料一致；缺失或不一致整组失败。
  - 重复导入时，组内一致的新材料覆盖已有共用材料（即使题目全部因重复跳过），并把已有题目补挂到题组。
  - `total = success + skipped + failed`；`skipped` 只统计合法组内重复 `external_id` 的行。
  - 部分成功仍返回 `200`；文件级错误返回 400/415。
  - 不保存导入批次历史。
- 错误：`400 IMPORT_FILE_INVALID`、`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`。

#### API-M7-02 题库统计

- `GET /question-bank/summary`
- 响应 `200`：`QuestionBankSummary`；固定返回五资格，无题目时计数为 0。

#### API-M7-03 知识点列表

- `GET /question-bank/categories?examCode=...`
- `examCode` 必填：`ap` / `fe` / `toeic` / `spi` / `jlpt_n1`。
- 响应 `200`：`{ "items": [{ "category": "...", "questionCount": 12 }] }`。
- 规则：只返回该资格下 `category` 非空的题目分类，按 `category` 升序；无分类返回空数组。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-04 创建练习会话

- `POST /practice-sessions`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `examCode` | string | 是 | 五资格编码 |
| `mode` | string | 是 | `random` / `category` / `wrong` |
| `category` | string | 条件 | `mode=category` 必填，1–100 |
| `limit` | number | 否 | 1–500，默认 500 |

- 响应 `200`：`StartPracticeSessionResponse`。
- 规则：
  - 先按模式抽题，再创建 `in_progress` 会话。
  - `random` / `category` 优先未作答题目；已作答题目按最久未练补足。
  - `wrong` 只抽该资格错题本题目，不使用未刷优先。
  - 题目为空时不创建会话，返回 `sessionId=null` 和空 `questions`。
  - 同一 `passage.id` 的题目相邻排列，组内按 `question.id` 升序。
  - 不返回答案/解析。
- 错误：`400 VALIDATION_ERROR`、`400 CATEGORY_REQUIRED`。

#### API-M7-05 提交答案

- `POST /practice-sessions/{sessionId}/answers`
- 请求体：`{ "questionId": 1001, "selectedAnswer": "A" }`。
- 响应 `200`：`CheckResult`。
- 规则：
  - 会话必须 `in_progress`；已结束返回 `409 PRACTICE_SESSION_ENDED`。
  - 题目必须属于会话资格；按知识点模式必须匹配分类；错题模式必须仍在错题本。
  - 记录 `practice_answer`；同一会话同一题重复提交返回已有结果，不重复写入。
  - 答错时 upsert `wrong_item`；答对不删除已有错题。
- 错误：`400 VALIDATION_ERROR`、`400 PRACTICE_QUESTION_MISMATCH`、`404 QUESTION_NOT_FOUND`、`404 PRACTICE_SESSION_NOT_FOUND`、`409 PRACTICE_SESSION_ENDED`。

#### API-M7-06 结束会话

- `POST /practice-sessions/{sessionId}/end`
- 响应 `200`：`PracticeSessionSummary`。
- 规则：进行中会话置为 `completed` 并写入 `endedAt`；已结束会话幂等返回当前汇总。
- 错误：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-07 练习历史列表

- `GET /practice-sessions?examCode=&page=&pageSize=`
- 响应 `200`：`Page<PracticeSessionSummary>`，按 `startedAt DESC`。
- 规则：只返回至少有一条作答记录的会话；进行中且有作答的会话照常返回。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-08 练习会话详情

- `GET /practice-sessions/{sessionId}`
- 响应 `200`：`PracticeSessionDetail`。
- 规则：返回会话汇总和逐题作答记录；只包含已作答题；选项文本由题目选项和答案字母映射。
- 错误：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-09 练习统计

- `GET /question-bank/stats`
- 响应 `200`：`PracticeStats`。
- 规则：
  - 按资格和知识点统计题目总数、已刷数、未刷数、覆盖率、作答次数、正确数、正确率。
  - 覆盖率 = 已作答的不同题目数 / 题目总数。
  - 正确率 = 正确提交次数 / 总提交次数。
  - 统计包含三种练习模式的全部作答；空会话不计入。
  - 未分类题目在知识点统计中 `category=null`。

#### API-M7-10 题目详情

- `GET /questions/{questionId}`
- 响应 `200`：`QuestionDetail`。
- 用途：错题详情/结果查看；返回答案与解析。
- 错误：`404 QUESTION_NOT_FOUND`。

#### API-M7-11 生成 AI 解析

- `POST /questions/{questionId}/ai-explanation`
- 请求体：无。
- 规则：AI 已配置；上下文包含共用材料文本（仅有图片时标注图片材料）；同步生成/覆盖 `ai_explanation`；保留源解析；不写 M5。
- 响应 `200`：`QuestionDetail`。
- 错误：`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`404 QUESTION_NOT_FOUND`、`502/504`。

#### API-M7-12 错题列表

- `GET /wrong-items?examCode=&page=&pageSize=`
- 响应 `200`：`Page<WrongItem>`，按 `createdAt DESC`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M7-13 移除错题

- `DELETE /wrong-items/{wrongItemId}`
- 响应 `200`：`{"id": 9}`。
- 错误：`404 WRONG_ITEM_NOT_FOUND`。

---

### 4.8 M8 资格记录

#### API-M8-01 资格列表

- `GET /qualifications?page=&pageSize=`
- 响应 `200`：`Page<Qualification>`，按 `acquiredDate DESC`。
- 允许同名资格多条。

#### API-M8-02 新增资格

- `POST /qualifications`
- 请求体：

| 字段 | 类型 | 必填 | 校验 |
|---|---|---|---|
| `name` | string | 是 | 1–100，非空白 |
| `acquiredDate` | string | 是 | `YYYY-MM-DD` |
| `score` | string | 否 | 0–64 |

- 响应 `201`：`Qualification`。
- 错误：`400 VALIDATION_ERROR`。

#### API-M8-03 资格详情

- `GET /qualifications/{qualificationId}`
- 响应 `200`：`Qualification`。
- 错误：`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-04 更新资格

- `PUT /qualifications/{qualificationId}`
- 请求体：`name`、`acquiredDate`、`score` 全量；`score` 省略视为清空。
- 响应 `200`：`Qualification`。
- 错误：`400 VALIDATION_ERROR`、`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-05 删除资格

- `DELETE /qualifications/{qualificationId}`
- 响应 `200`：`{"id": 3}`。
- 错误：`404 QUALIFICATION_NOT_FOUND`。

---

### 4.9 S2 AI 配置与任务

#### API-S2-01 读取 AI 配置

- `GET /settings/ai`
- 响应 `200`：`AiConfig`；未配置时返回默认对象（`configured=false`，字段为空）。
- 不返回 API Key 密文。

#### API-S2-02 保存 AI 配置

- `PUT /settings/ai`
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
  - `apiKey` 与 `clearApiKey=true` 同时出现返回 `400 AI_CONFIG_INVALID`。
  - `enabled=true` 时 endpoint/model/已有或新 Key 必须齐全，否则 400。
  - 单套配置，固定 `config_key=default`。
- 响应 `200`：`AiConfig`。
- 错误：`400 VALIDATION_ERROR`、`AI_CONFIG_INVALID`。

#### API-S2-03 测试连接

- `POST /settings/ai/test`
- 请求体：无；使用已保存配置。
- 响应 `200`：`{ connected, errorCode, message, testedAt }`。
- 规则：连接失败是测试结果，仍返回 200；未配置/未启用返回 `409 AI_NOT_CONFIGURED`。
- 错误：`409 AI_NOT_CONFIGURED`。

#### API-S2-04 查询任务状态

- `GET /ai-tasks/{taskId}`
- 响应 `200`：`AiTask`。
- 错误：`404 AI_TASK_NOT_FOUND`。

#### API-S2-05 重试失败任务

- `POST /ai-tasks/{taskId}/retry`
- 请求体：无。
- 规则：
  - 仅允许 `failed` / `interrupted` 任务重试；其他状态 409。
  - 校验目标仍存在、AI 已配置、同目标无活动任务。
  - 创建同类型新任务；旧任务保留。
- 响应 `202`：`AiTask`。
- 错误：`404 AI_TASK_NOT_FOUND`、`409 AI_TASK_NOT_RETRYABLE`、`409 AI_TASK_ALREADY_RUNNING`、`409 AI_NOT_CONFIGURED`、`409 TARGET_NOT_FOUND`。

---

## 5. 补充错误码

以下错误码出现在接口详细规则中，但未收录于旧文档的错误码总表；本设计以接口规则为准：

| code | HTTP | 场景 |
|---|---|---|
| `PRACTICE_SESSION_NOT_FOUND` | 404 | 练习会话不存在 |
| `PRACTICE_SESSION_ENDED` | 409 | 练习会话已结束 |
| `PRACTICE_QUESTION_MISMATCH` | 400 | 题目不属于会话资格/分类/错题范围 |
| `AI_AUTH_FAILED` | — | 连接测试结果码（非 HTTP 错误） |

---

## 6. 一致性与待确认

| 编号 | 事项 | 影响 | 状态 |
|---|---|---|---|
| TBD-API-01 | 旧错误码总表缺少练习相关错误码，本文已补 | 前后端错误映射 | 已补，待核对代码 |
| TBD-API-02 | `project_ai_record.scene_type` 存储值与 P-08 展示标签映射 | P-08 展示 | 待核对代码 |
| TBD-API-03 | `SelfIntro.draftStatus` 是否包含 `none` | 页面状态 | 待核对代码 |
| TBD-API-04 | 实际路由、DTO 字段名与本文是否完全一致 | 联调 | 待逐接口核对 |
| TBD-API-05 | 附件下载接口是否确实为统一响应唯一例外 | 前端下载处理 | 待核对代码 |

---

## 7. 追踪

- 通用约定：`../02-基本设计/05-接口设计.md`。
- 数据模型：`../02-基本设计/04-数据模型设计.md`；物理定义见 [03-数据库物理设计.md](03-数据库物理设计.md)。
- 画面与功能：见 [01-画面详细设计.md](01-画面详细设计.md)、[02-功能详细设计.md](02-功能详细设计.md)。
- 测试：见 [07-测试设计.md](07-测试设计.md)。
