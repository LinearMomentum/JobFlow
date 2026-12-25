# 04 API 項目定義

> 番号：DD-API  
> バージョン：v1.0 / 2026-12-04  
> 状態：確認済み（API インターフェース設計 v1.0 の詳細層に由来）  
> 対応する旧文書：`API接口设计.md` §1–§5；`api-rules.md`

---

## 1. 目的と範囲

本文は JobFlow の全 HTTP インターフェースのフィールドレベル契約を示す：リクエスト、レスポンス、業務ルール、エラーコード。

共通の約束、統一レスポンス構造、HTTP ステータスコード表は [../02-基本設計/05-インターフェース設計.md](../02-基本設計/05-インターフェース設計.md) を参照；本文は実装可能なインターフェースレベル定義を重点とする。

---

## 2. 共通の約束の要約

- Base URL：`/api/v1`；ローカル `http://127.0.0.1:8080/api/v1`。
- JSON camelCase；日付 `YYYY-MM-DD`；タイムスタンプ ISO 8601 UTC。
- ページング：`page` は 1 から開始、既定 1；`pageSize` 既定 20、最大 100。
- 成功レスポンス：`{ success, data, error, requestId }`。
- 失敗レスポンス：`{ success:false, data:null, error:{ code, message, details }, requestId }`。
- 作成 `201`；非同期タスク `202`；読み取り/更新/同期生成/削除 `200`。
- ログインなし、401/403 なし；ローカルアクセスのみ。
- 削除は物理削除で、成功時は `200` + `{ "id": ... }` を返す。
- AI シナリオはシングルフライト：同一シナリオ・同一対象の重複起動は `409 AI_TASK_ALREADY_RUNNING` を返す。

---

## 3. リソースモデルのフィールド

### 3.1 共通

**`Page<T>`**

| フィールド | 型 | 説明 |
|---|---|---|
| `items` | array | 現在のページデータ |
| `page` | number | ページ番号、1 から開始 |
| `pageSize` | number | 1ページあたりの件数 |
| `total` | number | 総件数 |
| `totalPages` | number | 総ページ数 |

**`AiTask`**

| フィールド | 型 | 出所 |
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

### 3.2 プロジェクト領域

**`ProjectListItem`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `project.id` |
| `projectName` * | string | `company_name` + 現在の種別名称 |
| `projectType` | string | `project.project_type` |
| `companyName` | string | `project.company_name` |
| `companyAddress` | string/null | `project.company_address` |
| `applicationPlatform` | string/null | `project.application_platform` |
| `jobTitle` / `caseTitle` | string/null | 対応フィールド |
| `roundCount` * | number | プロジェクトのラウンド数 |
| `nextInterviewDate` | string/null | `interview_date >= 今日` の最小値；なければ null |
| `nextInterviewTime` | string/null | 同日の最も早い開始時刻 HH:mm |
| `updatedAt` | string | `project.updated_at` |

**`Project`**

| フィールド | 型 | 出所 |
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

| フィールド | 型 | 説明 |
|---|---|---|
| `project` | `Project` | 新規プロジェクト |
| `selfIntroDraftTaskId` * | number/null | 最初以外のプロジェクトかつ AI 設定済みの場合の初稿タスク |

**`Round`**

| フィールド | 型 | 出所 |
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
| `qaCount` * | number | 当該ラウンドの Q&A 数 |
| `hasReview` * | boolean | `round_review` の有無 |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`ProjectOverview`**

| フィールド | 型 | 説明 |
|---|---|---|
| `project` | `Project` | プロジェクト詳細 |
| `rounds` | `Round[]` | `roundNo` 昇順 |
| `selfIntro` | `SelfIntroSummary` | 自己紹介状態 |
| `aiRecord` | object | `{ lastUpdatedAt: string/null, count: number }` * |

**`SelfIntroSummary`**

| フィールド | 型 | 出所 |
|---|---|---|
| `draftStatus` | string | `project_self_intro.draft_status` |
| `hasFinal` * | boolean | `final_content != null` |
| `hasPending` * | boolean | `pending_content != null` |
| `pendingGeneratedAt` | string/null | `pending_generated_at` |
| `draftTaskId` * | number/null | 直近の `self_intro_initial` タスク |

**`SelfIntro`**

| フィールド | 型 | 出所 |
|---|---|---|
| `finalContent` | string/null | `final_content` |
| `pendingContent` | string/null | `pending_content` |
| `pendingSource` | string/null | `pending_source` |
| `draftStatus` | string | `draft_status` |
| `pendingGeneratedAt` | string/null | `pending_generated_at` |
| `draftTaskId` * | number/null | 直近タスク |
| `attachments` | `Attachment[]` | 添付ファイル一覧 |
| `updatedAt` | string | `updated_at` |

**`Attachment`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `project_attachment.id` |
| `originalName` | string | `original_name` |
| `contentType` | string/null | `content_type` |
| `fileSizeBytes` | number | `file_size_bytes` |
| `createdAt` | string | `created_at` |
| `downloadUrl` * | string | `/api/v1/projects/{projectId}/attachments/{id}/download` |

> `stored_name`、`relative_path` は返さない。

**`ReverseQuestion`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `reverse_question.id` |
| `content` | string | `reverse_question.content` |
| `note` | string/null | `reverse_question.note` |
| `sortOrder` | number | `reverse_question.sort_order` |

**`ReverseQuestionList`**

| フィールド | 型 | 説明 |
|---|---|---|
| `items` | `ReverseQuestion[]` | 今回のラウンドの項目 |
| `canGenerate` * | boolean | 第1ラウンドかつポジション/案件情報が揃っている |
| `generateBlockedReason` * | string/null | 無効化理由コード |
| `canRewrite` * | boolean | 後続ラウンドかつ前ラウンドの振り返りが存在 |
| `rewriteBlockedReason` * | string/null | 無効化理由コード |
| `previousRoundId` * | number/null | 前ラウンド id |
| `previousReviewAvailable` * | boolean | 前ラウンドの振り返り有無 |

**`QaItem`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `qa_item.id` |
| `questionText` | string | `qa_item.question_text` |
| `answerText` | string | `qa_item.answer_text` |
| `sortOrder` | number | `qa_item.sort_order` |
| `translation` | `QaTranslation`/null | `qa_translation` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`QaTranslation`**

| フィールド | 型 | 出所 |
|---|---|---|
| `jpQuestionText` | string | `jp_question_text` |
| `jpAnswerText` | string | `jp_answer_text` |
| `updatedAt` | string | `updated_at` |

**`Review`**

| フィールド | 型 | 出所 |
|---|---|---|
| `roundId` | number | `round_review.round_id` |
| `content` | string | `round_review.content` |
| `generatedAt` | string | `generated_at` |
| `updatedAt` | string | `updated_at` |

**`AiRecord`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `project_ai_record.id` |
| `sceneType` | string | `scene_type` |
| `triggerText` | string | `trigger_text` |
| `resultText` | string | `result_text` |
| `createdAt` | string | `created_at` |

### 3.3 模擬面接

**`MockSessionSummary`**

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | number | `mock_session.id` |
| `status` | string | `in_progress` / `ended` |
| `startedAt` | string | `started_at` |
| `endedAt` | string/null | `ended_at` |
| `answeredCount` * | number | answer メッセージ数 |
| `feedbackStatus` * | string | `not_started` / `generating` / `generated` / `failed` |
| `reportStatus` * | string | 同上 |
| `createdAt` | string | `created_at` |

**`MockSessionDetail`**

| フィールド | 型 | 説明 |
|---|---|---|
| セッションフィールド | `MockSessionSummary` | 同上 |
| `messages` | `MockMessage[]` | `sortOrder` 昇順 |
| `feedback` | `MockText`/null | 講評 |
| `report` | `MockText`/null | レポート |
| `feedbackTaskId` * | number/null | 直近の講評タスク |
| `reportTaskId` * | number/null | 直近のレポートタスク |
| `updatedAt` | string | `updated_at` |

**`MockMessage`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `mock_message.id` |
| `messageType` | string | `message_type` |
| `content` | string | `content` |
| `translatedText` | string/null | `translated_text` |
| `sortOrder` | number | `sort_order` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

**`MockText`**

| フィールド | 型 | 出所 |
|---|---|---|
| `content` | string | `mock_feedback.content` / `mock_report.content` |
| `generatedAt` | string | `generated_at` |
| `updatedAt` | string | `updated_at` |

**`EndMockSessionResult`**

| フィールド | 型 | 説明 |
|---|---|---|
| `session` | `MockSessionSummary` | 終了後のセッション |
| `feedbackTaskId` | number/null | 回答あり時の講評タスク；0 問は null |
| `noticeCode` * | string/null | 0 問時は `ZERO_ANSWER_SESSION` |

### 3.4 問題集と資格

**`QuestionSummary`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `category` | string/null | `category` |
| `questionText` | string | `question_text` |
| `createdAt` | string | `created_at` |

**`Passage`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `question_passage.id` |
| `text` | string/null | `passage_text` |
| `imageUrls` * | string[] | `passage_image_urls` の解析結果；画像なしは空配列 |

> `text` と `imageUrls` の少なくとも一方が非空；`{{fig:N}}` は `imageUrls[N]` を指す。

**`PracticeQuestion`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `category` | string/null | `category` |
| `passage` | `Passage`/null | 共通材料 |
| `questionText` | string | `question_text` |
| `optionA`~`optionD` | string | 最初の4つの選択肢（互換フィールド） |
| `options` * | string[] | 全選択肢（4〜10 個）、A〜J 順 |
| `imageUrls` * | string[] | `image_urls` の解析結果 |
| `updatedAt` | string | `updated_at` |

> 練習の出題では解答、解説、AI 解説を返さない。

**`QuestionDetail`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `question.id` |
| `examCode` | string | `exam_code` |
| `sourceSection` | string/null | `source_section` |
| `sourceYear` | string/null | `source_year` |
| `sourceQuestionNo` | string/null | `source_question_no` |
| `category` | string/null | `category` |
| `passage` | `Passage`/null | 共通材料 |
| `questionText` | string | `question_text` |
| `optionA`~`optionD` | string | 最初の4つの選択肢 |
| `options` * | string[] | 全選択肢 |
| `answer` | string | A〜J |
| `explanation` | string/null | `explanation` |
| `aiExplanation` | string/null | `ai_explanation` |
| `imageUrls` * | string[] | `image_urls` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

> `external_id`、`source_url` は返さない。

**`StartPracticeSessionResponse`**

| フィールド | 型 | 説明 |
|---|---|---|
| `sessionId` | number/null | 問題なしは null、セッションを作成しない |
| `questions` * | `PracticeQuestion[]` | 今回抽出した問題 |

**`PracticeSessionSummary`**

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | number | `practice_session.id` |
| `examCode` | string | `exam_code` |
| `mode` | string | `random` / `category` / `wrong` |
| `category` | string/null | 知識ポイント別セッションの分類 |
| `status` | string | `in_progress` / `completed` |
| `startedAt` | string | 開始時刻 |
| `endedAt` | string/null | 終了時刻 |
| `requestedLimit` | number | リクエスト問題数上限 |
| `questionCount` | number | 実際の問題数 |
| `answeredCount` * | number | 回答済み数 |
| `correctCount` * | number | 正解数 |
| `accuracy` * | number | 単一セッションの正答率、0–1 |

**`PracticeAnswerDetail`**

| フィールド | 型 | 説明 |
|---|---|---|
| `questionId` | number | 問題 ID |
| `category` | string/null | 知識ポイント |
| `sourceSection` | string/null | セクション/問題種別 |
| `questionText` | string | 問題文 |
| `selectedAnswer` | string | 選択した文字 A〜J |
| `selectedOptionText` | string/null | 選択した選択肢テキスト |
| `correctAnswer` | string | 正解の文字 |
| `correctOptionText` | string/null | 正解の選択肢テキスト |
| `correct` | boolean | 正解かどうか |
| `answeredAt` | string | 回答時刻 |

**`PracticeSessionDetail`**

| フィールド | 型 | 説明 |
|---|---|---|
| `session` | `PracticeSessionSummary` | セッション集計 |
| `answers` * | `PracticeAnswerDetail[]` | 回答済み問題一覧、回答時刻昇順 |

**`ExamPracticeStat`**

| フィールド | 型 | 説明 |
|---|---|---|
| `examCode` | string | 資格 |
| `totalQuestions` | number | 問題総数 |
| `practicedQuestions` | number | 回答済みの異なる問題数 |
| `unseenQuestions` | number | 未回答問題数 |
| `coverageRate` | number | カバー率、0–1 |
| `totalAnswers` | number | 総送信回数 |
| `correctAnswers` | number | 正解送信回数 |
| `accuracyRate` | number | 正答率、0–1 |

**`CategoryPracticeStat`**：フィールドは `ExamPracticeStat` と同じで、さらに `category`（string/null）を追加；未分類は null。

**`PracticeStats`**

| フィールド | 型 | 説明 |
|---|---|---|
| `exams` * | `ExamPracticeStat[]` | 資格別統計 |
| `categories` * | `CategoryPracticeStat[]` | 知識ポイント別統計 |

**`CheckResult`**

| フィールド | 型 | 説明 |
|---|---|---|
| `correct` | boolean | 正解かどうか |
| `correctAnswer` | string | 正解 A〜J |
| `explanation` | string/null | 元の解説 |
| `aiExplanation` | string/null | AI 解説 |
| `wrongItemId` * | number/null | 誤答時に誤答マーク id を返す；正解時は null |

**`WrongItem`**

| フィールド | 型 | 説明 |
|---|---|---|
| `id` | number | `wrong_item.id` |
| `questionId` | number | `wrong_item.question_id` |
| `examCode` | string | 問題が属する資格 |
| `category` | string/null | 問題の知識ポイント |
| `questionText` | string | 問題文の概要/全文 |
| `createdAt` | string | `wrong_item.created_at` |

**`QuestionBankSummary`**：`items: [{ examCode, questionCount, wrongCount }]`、5資格固定。

**`QuestionCategoryItem`**：`category`、`questionCount` *。

**`ImportResult`**

| フィールド | 型 | 説明 |
|---|---|---|
| `total` | number | データ行総数 |
| `success` | number | 正常に書き込んだ行数 |
| `skipped` | number | 重複でスキップした行数 |
| `failed` | number | 検証失敗した行数 |
| `errors` | array | `{ rowNumber, field, message }` |

**`Qualification`**

| フィールド | 型 | 出所 |
|---|---|---|
| `id` | number | `qualification.id` |
| `name` | string | `name` |
| `acquiredDate` | string | `acquired_date` |
| `score` | string/null | `score` |
| `createdAt` | string | `created_at` |
| `updatedAt` | string | `updated_at` |

### 3.5 AI 設定

**`AiConfig`**

| フィールド | 型 | 説明 |
|---|---|---|
| `configured` * | boolean | 有効化済みかつ必須設定が揃っているか |
| `endpoint` | string/null | `endpoint` |
| `model` | string/null | `model` |
| `enabled` | boolean | `enabled` |
| `hasApiKey` * | boolean | 暗号文が存在するか |
| `lastTestStatus` | string | `not_tested` / `success` / `failed` |
| `lastTestedAt` | string/null | `last_tested_at` |
| `updatedAt` | string | `updated_at` |

> `api_key_encrypted` は返さない；`apiKey` は書き込み専用。

---

## 4. インターフェース詳細定義

### 4.1 M1 プロジェクトとラウンド

#### API-M1-01 プロジェクト一覧

- `GET /projects`
- クエリパラメータ：

| パラメータ | 型 | 必須 | 既定 | 検証 |
|---|---|---|---|---|
| `keyword` | string | いいえ | — | 0–100 文字；会社名/ポジション名/案件名に一致 |
| `type` | string | いいえ | `all` | `all` / `company_interview` / `case_interview` |
| `page` | number | いいえ | 1 | ≥1 |
| `pageSize` | number | いいえ | 20 | 1–100 |

- レスポンス `200`：`Page<ProjectListItem>`。
- ルール：`nextInterviewDate ASC`（次回面接なしは末尾）、`updatedAt DESC` でソート；`projectName` は派生；空結果は空のページングを返す。
- エラー：`400 VALIDATION_ERROR`。

#### API-M1-02 プロジェクト新規作成

- `POST /projects`
- リクエストボディ：

| フィールド | 型 | 必須 | 検証 |
|---|---|---|---|
| `projectType` | string | はい | `company_interview` / `case_interview` |
| `companyName` | string | はい | 1–200、非空白 |
| `applicationPlatform` | string/null | いいえ | 0–100 |
| `companyNature` | string | いいえ | 0–100 |
| `companyAddress` | string | いいえ | 0–300 |
| `companyScope` | string | いいえ | 0–100000 |
| `jobTitle` | string | 条件 | 会社型必須、1–200 |
| `jobDescription` | string | 条件 | 会社型必須、1–100000 |
| `caseTitle` | string | 条件 | 案件型必須、1–200 |
| `caseDescription` | string | 条件 | 案件型必須、1–100000 |

- レスポンス `201`：`CreateProjectResult`。
- ルール：
  - プロジェクト作成 + `project_self_intro` 1行初期化。
  - 最初のプロジェクト（システムに他プロジェクトなし）は初稿を自動生成しない。
  - 最初以外のプロジェクトかつ AI 設定済み：`self_intro_initial` 非同期タスクを作成；AI 未設定なら `draftStatus=not_generated`。
  - 会社型/案件型フィールドはサーバーが種別に応じて検証。
- エラー：`400 VALIDATION_ERROR`。

#### API-M1-03 プロジェクト詳細

- `GET /projects/{projectId}`
- レスポンス `200`：`Project`。
- エラー：`404 PROJECT_NOT_FOUND`。

#### API-M1-04 プロジェクト編集

- `PATCH /projects/{projectId}`
- リクエストボディ：作成フィールドの全部または一部；`projectType` は変更可能。
- ルール：
  - 未送信フィールドは変更しない；明示的な `null` は NULL 許容フィールドをクリア。
  - 種別変更後は新種別で検証。
  - 旧種別のフィールドは保持し、自動クリアしない。
- レスポンス `200`：`Project`。
- エラー：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M1-05 プロジェクト削除

- `DELETE /projects/{projectId}`
- レスポンス `200`：`{"id": 1}`。
- ルール：
  - 実行中 AI タスクを `interrupted` にマーク。
  - データベースの削除順序でプロジェクト領域データをクリーンアップ；添付ファイルを削除。
  - 模擬面接、問題集、資格記録は影響を受けない。
- エラー：`404 PROJECT_NOT_FOUND`。

#### API-M1-06 プロジェクト概要

- `GET /projects/{projectId}/overview`
- レスポンス `200`：`ProjectOverview`。
- ルール：ラウンド状態、Q&A 数、振り返り有無、自己紹介状態、AI 記録の直近時刻はいずれも派生。
- エラー：`404 PROJECT_NOT_FOUND`。

#### API-M1-07 ラウンド一覧

- `GET /projects/{projectId}/rounds`
- レスポンス `200`：`Round[]`、`roundNo` 昇順。
- エラー：`404 PROJECT_NOT_FOUND`。

#### API-M1-08 ラウンド追加

- `POST /projects/{projectId}/rounds`
- リクエストボディ：

| フィールド | 型 | 必須 | 検証 |
|---|---|---|---|
| `name` | string | いいえ | 1–50；既定は「第 N ラウンド」 |
| `interviewDate` | string | はい | `YYYY-MM-DD` |
| `interviewTime` | string/null | 任意 | HH:mm。PATCH で null を指定するとクリア |
| `interviewUrl` | string/null | 任意 | HTTP/HTTPS、最大2048文字。PATCH では省略で維持、null または空文字でクリア |
| `plannedDurationMinutes` | number | はい | 1–1440 |

- ルール：サーバーが次の `roundNo`（1–3）を割り当て、クライアント指定不可；最大 3 ラウンド；プロジェクトの更新日時を書き戻す。
- レスポンス `201`：`Round`。
- エラー：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`、`409 ROUND_LIMIT_REACHED`。

#### API-M1-09 ラウンド詳細

- `GET /projects/{projectId}/rounds/{roundId}`
- レスポンス `200`：`Round`。
- エラー：`404 PROJECT_NOT_FOUND` / `ROUND_NOT_FOUND`（ラウンドが当該プロジェクトに属さない場合は存在しないものとして扱う）。

#### API-M1-10 ラウンド編集

- `PATCH /projects/{projectId}/rounds/{roundId}`
- リクエストボディ：`name` / `interviewDate` / `interviewTime` / `interviewUrl` / `plannedDurationMinutes` の一部または全部；`roundNo` は変更不可。
- レスポンス `200`：`Round`。
- エラー：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M1-11 ラウンド削除

- `DELETE /projects/{projectId}/rounds/{roundId}`
- ルール：当該ラウンドの逆質問、Q&A、翻訳、振り返りをカスケード削除；プロジェクトは保持。
- レスポンス `200`：`{"id": 2}`。
- エラー：`404 ROUND_NOT_FOUND`。

---

### 4.2 M2 自己紹介と添付ファイル

#### API-M2-01 自己紹介詳細

- `GET /projects/{projectId}/self-intro`
- レスポンス `200`：`SelfIntro`；レコードがない場合は既定オブジェクトを返す（`draftStatus=none`、内容は空、添付ファイルは空）。
- エラー：`404 PROJECT_NOT_FOUND`。

#### API-M2-02 最終版保存

- `PUT /projects/{projectId}/self-intro/final`
- リクエストボディ：`{ "content": "..." }`、1–100000 文字。
- ルール：`final_content` を更新；旧バージョンは保持しない；プロジェクトの更新日時を書き戻す。
- レスポンス `200`：`SelfIntro`。
- エラー：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

#### API-M2-03 採用待ちバージョン保存

- `PUT /projects/{projectId}/self-intro/pending`
- リクエストボディ：`{ "content": "..." }`、1–100000 文字。
- ルール：
  - 採用待ち内容が存在しなければならない；`pending_content` のみ更新し、`final_content` は変更しない。
  - 元の `pending_source` を保持；プロジェクトの更新日時を書き戻す。
  - 採用待ちの履歴バージョンは保持しない。
  - 実行中の初稿タスクがある場合は `409 AI_TASK_ALREADY_RUNNING` を返す。
- レスポンス `200`：`SelfIntro`。
- エラー：`400 VALIDATION_ERROR`、`409 SELF_INTRO_PENDING_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`、`404 PROJECT_NOT_FOUND`。

#### API-M2-04 非同期初稿生成

- `POST /projects/{projectId}/self-intro/initial-draft`
- リクエストボディ：`{ "overwritePending": false }`（任意、既定 false）。
- ルール：
  - 前提：最終版なし；AI 設定済み；同一対象の実行中タスクなし。
  - 最終版がある場合は `409 SELF_INTRO_FINAL_EXISTS`。
  - 採用待ちがあり `overwritePending=false` の場合は `409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`。
  - `self_intro_initial` 非同期タスクを作成；`draftStatus=generating`。
  - 成功後に `pending_content`、`pending_source=initial`、`draftStatus=generated` を書き込み、M5 も書き込む。
- レスポンス `202`：`AiTask`。
- エラー：`409 SELF_INTRO_FINAL_EXISTS`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`404 PROJECT_NOT_FOUND`。

#### API-M2-05 同期書き換え

- `POST /projects/{projectId}/self-intro/rewrite`
- リクエストボディ：`{ "overwritePending": false }`。
- ルール：
  - 前提：最終版あり；AI 設定済み；実行中タスクなし。
  - コンテキストは S3 シナリオレシピに従う（現在の最終版を下書き + 履歴材料）。
  - 成功後に `pending_content`、`pending_source=rewrite`、`draftStatus=generated` を書き込み、M5 も書き込む。
  - 最終版を上書きしない；採用待ちに入るのみ。
- レスポンス `200`：`SelfIntro`。
- エラー：`409 SELF_INTRO_FINAL_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`409 PENDING_OVERWRITE_CONFIRMATION_REQUIRED`、`502 AI_PROVIDER_ERROR`、`504 AI_PROVIDER_TIMEOUT`。

#### API-M2-06 採用待ちバージョンの採用

- `POST /projects/{projectId}/self-intro/adopt`
- ルール：`final_content = pending_content`；採用待ちフィールドをクリア；`draftStatus=none`；旧バージョンは保持しない；実行中の初稿タスクがある場合は先に `interrupted` にマーク。
- レスポンス `200`：`SelfIntro`。
- エラー：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-07 採用待ちバージョンの破棄

- `DELETE /projects/{projectId}/self-intro/pending`
- ルール：採用待ち内容をクリア；実行中の初稿タスクがある場合は `interrupted` にマーク。
- レスポンス `200`：`SelfIntro`。
- エラー：`409 SELF_INTRO_PENDING_NOT_FOUND`、`404 PROJECT_NOT_FOUND`。

#### API-M2-08 Word 添付ファイルのアップロード

- `POST /projects/{projectId}/attachments`
- `Content-Type: multipart/form-data`、フィールド `file`。
- ルール：`.doc` / `.docx` のみ、≤20 MB；保存名はサーバーが生成；メタデータ + ローカルファイルのみ保持。
- レスポンス `201`：`Attachment`。
- エラー：`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`、`404 PROJECT_NOT_FOUND`。

#### API-M2-09 添付ファイルのダウンロード

- `GET /projects/{projectId}/attachments/{attachmentId}/download`
- レスポンス：`200` バイナリストリーム、`Content-Disposition: attachment; filename="..."`。
- 説明：これは統一 JSON レスポンスの唯一の例外；エラー時は引き続き JSON エラー構造を返す。
- エラー：`404 ATTACHMENT_NOT_FOUND`。

#### API-M2-10 添付ファイル削除

- `DELETE /projects/{projectId}/attachments/{attachmentId}`
- ルール：メタデータを削除；トランザクションコミット後にローカルファイルを削除。
- レスポンス `200`：`{"id": 3}`。
- エラー：`404 ATTACHMENT_NOT_FOUND`。

---

### 4.3 M3 逆質問

#### API-M3-01 今回のラウンドの逆質問読み取り

- `GET /projects/{projectId}/rounds/{roundId}/reverse-questions`
- レスポンス `200`：`ReverseQuestionList`。
- ルール：
  - `canGenerate`：第1ラウンドかつ会社型ポジション情報/案件型案件情報が揃っている。
  - `canRewrite`：第2ラウンド以降かつ前ラウンドの振り返りが存在。
  - 無効化理由コードはフロントエンドの通知に使用。
  - 履歴バージョン：フロントエンドがラウンド別に本インターフェースを呼び出して読み取り、読み取り専用で表示；個別の履歴インターフェースは不要。
- エラー：`404 ROUND_NOT_FOUND`。

#### API-M3-02 今回のラウンドの逆質問一括保存

- `PUT /projects/{projectId}/rounds/{roundId}/reverse-questions`
- リクエストボディ：

```json
{
  "items": [
    { "content": "...", "note": "...", "sortOrder": 0 }
  ]
}
```

- ルール：今回のラウンドの項目を全体置換；`items` は最大 100 件；`sortOrder` 未指定時は配列順；他ラウンドを上書きしない；プロジェクトの更新日時を書き戻す。
- レスポンス `200`：`ReverseQuestion[]`。
- エラー：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M3-03 第1ラウンド候補生成

- `POST /projects/{projectId}/rounds/{roundId}/reverse-questions/candidates`
- リクエストボディ：なし。
- ルール：第1ラウンドのみ；会社型のポジション情報または案件型の案件情報を使用；同期 AI；DB に保存せず、候補を返してユーザー選択後に一括保存；成功時に M5 を書き込み（`reverse_question_initial`）。
- レスポンス `200`：`{ "candidates": [{ "content": "..." }] }`。
- エラー：`409 REVERSE_ACTION_NOT_APPLICABLE`、`409 REVERSE_PREREQUISITE_MISSING`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M3-04 後続ラウンド書き換え

- `POST /projects/{projectId}/rounds/{roundId}/reverse-questions/rewrite`
- リクエストボディ：なし。
- ルール：第2ラウンド以降のみ；前ラウンドの振り返りが存在することを要求；コンテキスト = 顧客会社 + ポジション/案件情報 + 前ラウンドの逆質問 + 前ラウンドの振り返り；同期 AI；DB に保存しない；成功時に M5 を書き込み（`reverse_question_rewrite`）。
- レスポンス `200`：`{ "items": [{ "content": "..." }] }`。
- エラー：`409 REVERSE_ACTION_NOT_APPLICABLE`、`409 PREVIOUS_REVIEW_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

---

### 4.4 M4 面接記録と振り返り

#### API-M4-01 Q&A 一覧

- `GET /projects/{projectId}/rounds/{roundId}/qa-items`
- レスポンス `200`：`QaItem[]`、`sortOrder` 昇順。
- エラー：`404 ROUND_NOT_FOUND`。

#### API-M4-02 Q&A 追加

- `POST /projects/{projectId}/rounds/{roundId}/qa-items`
- リクエストボディ：`{ "questionText": "...", "answerText": "...", "sortOrder": 0 }`；質問と回答は必須、`sortOrder` は任意で、省略時は末尾に追加。
- レスポンス `201`：`QaItem`。
- エラー：`400 VALIDATION_ERROR`、`404 ROUND_NOT_FOUND`。

#### API-M4-03 Q&A 更新

- `PUT /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- リクエストボディ：`questionText`、`answerText`、`sortOrder` の全量。
- ルール：Q&A を更新；既存の日本語翻訳は保持し、自動削除しない；ユーザーは再翻訳可能。
- レスポンス `200`：`QaItem`。
- エラー：`400 VALIDATION_ERROR`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-04 Q&A 削除

- `DELETE /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}`
- ルール：当該 Q&A の翻訳をカスケード削除；振り返りは削除しない。
- レスポンス `200`：`{"id": 5}`。
- エラー：`404 QA_ITEM_NOT_FOUND`。

#### API-M4-05 今回のラウンドの Q&A 翻訳

- `POST /projects/{projectId}/rounds/{roundId}/translations`
- リクエストボディ：なし。
- ルール：
  - 前提：今回のラウンドに少なくとも1件の Q&A；AI 設定済み。
  - 質問 + 回答を同期翻訳；`qa_translation` を upsert；既存の翻訳を上書き。
  - 成功時に M5 を書き込み（`qa_translation`）。
- レスポンス `200`：`QaItem[]`（翻訳を含む）。
- エラー：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-06 単一翻訳の編集

- `PUT /projects/{projectId}/rounds/{roundId}/qa-items/{qaItemId}/translation`
- リクエストボディ：`{ "jpQuestionText": "...", "jpAnswerText": "..." }`。
- ルール：翻訳が存在しなければならない；更新のみで、新規作成しない。
- レスポンス `200`：`QaTranslation`。
- エラー：`400 VALIDATION_ERROR`、`409 TRANSLATION_NOT_FOUND`、`404 QA_ITEM_NOT_FOUND`。

#### API-M4-07 振り返り読み取り

- `GET /projects/{projectId}/rounds/{roundId}/review`
- レスポンス `200`：`Review | null`（振り返りがない場合 data は null）。
- エラー：`404 ROUND_NOT_FOUND`。

#### API-M4-08 振り返り生成

- `POST /projects/{projectId}/rounds/{roundId}/review/generate`
- リクエストボディ：なし。
- ルール：
  - 前提：今回のラウンドに少なくとも1件の Q&A；AI 設定済み。
  - コンテキスト：今回のラウンドの Q&A + プロジェクト AI 生成記録 + 今回のラウンドの逆質問 + 会社 + ポジション/案件情報。
  - 同期生成；`round_review` を upsert；既存の振り返りを上書き；M5 を書き込み（`interview_review`）。
- レスポンス `200`：`Review`。
- エラー：`409 QA_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M4-09 振り返り編集

- `PUT /projects/{projectId}/rounds/{roundId}/review`
- リクエストボディ：`{ "content": "..." }`、1–100000 文字。
- ルール：振り返りが存在しなければならない；更新のみで、新規作成しない。
- レスポンス `200`：`Review`。
- エラー：`400 VALIDATION_ERROR`、`404 REVIEW_NOT_FOUND`。

---

### 4.5 M5 プロジェクト AI 生成記録

#### API-M5-01 生成記録一覧

- `GET /projects/{projectId}/ai-records`
- クエリパラメータ：`sceneType`（任意、列挙）、`page`、`pageSize`。
- レスポンス `200`：`Page<AiRecord>`、`createdAt DESC`。
- ルール：読み取り専用；追加/編集/削除インターフェースなし。
- エラー：`400 VALIDATION_ERROR`、`404 PROJECT_NOT_FOUND`。

---

### 4.6 M6 模擬面接

#### API-M6-01 セッション一覧

- `GET /mock-sessions`
- クエリパラメータ：`status`（任意：`in_progress` / `ended`）、`page`、`pageSize`。
- レスポンス `200`：`Page<MockSessionSummary>`、`startedAt DESC`。
- エラー：`400 VALIDATION_ERROR`。

#### API-M6-02 模擬面接の開始

- `POST /mock-sessions`
- リクエストボディ：なし。
- ルール：少なくとも1件の保存済み振り返り；AI 設定済み；`in_progress` セッションを作成；最初の問題を生成しない；プロジェクトに紐づかない。
- レスポンス `201`：`MockSessionSummary`。
- エラー：`409 MOCK_REVIEWS_REQUIRED`、`409 AI_NOT_CONFIGURED`。

#### API-M6-03 セッション詳細

- `GET /mock-sessions/{sessionId}`
- レスポンス `200`：`MockSessionDetail`。
- エラー：`404 RESOURCE_NOT_FOUND`。

#### API-M6-04 回答保存

- `POST /mock-sessions/{sessionId}/answers`
- リクエストボディ：`{ "answerText": "..." }`、1–20000 文字。
- ルール：セッションは `in_progress` でなければならない；最後のメッセージは `question` でなければならず、そうでなければ `409 MOCK_ANSWER_OUT_OF_ORDER`；回答のみ保存し、AI を呼び出さない。
- レスポンス `201`：`MockMessage`（`messageType=answer`）。
- エラー：`400 VALIDATION_ERROR`、`409 MOCK_SESSION_ENDED`、`409 MOCK_ANSWER_OUT_OF_ORDER`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-05 次の問題生成

- `POST /mock-sessions/{sessionId}/questions`
- リクエストボディ：なし。
- ルール：セッションは `in_progress`；AI 設定済み；最後のメッセージが未回答の `question` であってはならない；同期 AI；コンテキスト = 全履歴の振り返り + 今回の回答済み Q&A；`question` として保存；M5 に書き込まない。
- レスポンス `200`：`MockMessage`（`messageType=question`）。
- エラー：`409 MOCK_SESSION_ENDED`、`409 MOCK_QUESTION_ALREADY_PENDING`、`409 AI_NOT_CONFIGURED`、`502/504`。

#### API-M6-06 セッション終了

- `POST /mock-sessions/{sessionId}/end`
- リクエストボディ：なし。
- ルール：
  - セッションは `in_progress`；`status=ended`、`ended_at=now()` を設定。
  - **0 問**：終了を許可；AI 設定を要求しない；タスクを作成しない；汎用の講評/レポートを書き込む：
    - 講評：`本次模拟面试未作答，暂无有效点评。`
    - レポート：`本次模拟面试未作答，未生成总结报告。`
    - `feedbackStatus` / `reportStatus` は `generated`。
  - **≥1 問**：AI 設定済みでなければならない；回答済み Q&A のみ使用；`mock_feedback` 非同期タスクを作成；講評成功後に `mock_report` タスクを作成。
  - プロジェクト AI 記録には書き込まない。
- レスポンス：
  - 回答あり：`202` + `{ session, feedbackTaskId, noticeCode:null }`。
  - 0 問：`200` + `{ session, feedbackTaskId:null, noticeCode:"ZERO_ANSWER_SESSION" }`。
- エラー：`409 MOCK_SESSION_ENDED`、`409 AI_NOT_CONFIGURED`（≥1 問のみ）、`409 AI_TASK_ALREADY_RUNNING`、`404 RESOURCE_NOT_FOUND`。

#### API-M6-07 講評編集

- `PUT /mock-sessions/{sessionId}/feedback`
- リクエストボディ：`{ "content": "..." }`、1–100000 文字。
- ルール：講評は生成済みでなければならない；更新のみ；講評タスクが実行中の場合は `409 AI_TASK_ALREADY_RUNNING` を返す。
- レスポンス `200`：`MockText`。
- エラー：`400 VALIDATION_ERROR`、`404 MOCK_FEEDBACK_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-08 レポート編集

- `PUT /mock-sessions/{sessionId}/report`
- リクエストボディ：`{ "content": "..." }`、1–100000 文字。
- ルール：レポートは生成済みでなければならない；更新のみ；レポートタスクが実行中の場合は `409 AI_TASK_ALREADY_RUNNING` を返す。
- レスポンス `200`：`MockText`。
- エラー：`400 VALIDATION_ERROR`、`404 MOCK_REPORT_NOT_FOUND`、`409 AI_TASK_ALREADY_RUNNING`。

#### API-M6-09 全回答の翻訳

- `POST /mock-sessions/{sessionId}/translations`
- リクエストボディ：なし。
- ルール：少なくとも1件の回答；AI 設定済み；すべての `answer` メッセージを同期翻訳；`translated_text` を upsert；既存の翻訳を上書き；M5 に書き込まない。
- レスポンス `200`：`MockMessage[]`。
- エラー：`409 MOCK_ANSWER_REQUIRED`、`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`502/504`。

#### API-M6-10 単一回答翻訳の編集

- `PUT /mock-sessions/{sessionId}/messages/{messageId}/translation`
- リクエストボディ：`{ "translatedText": "..." }`、1–20000 文字。
- ルール：`answer` メッセージのみ編集可能；質問には翻訳を設定できない。
- レスポンス `200`：`MockMessage`。
- エラー：`400 VALIDATION_ERROR`、`409 NOT_ANSWER_MESSAGE`、`404 RESOURCE_NOT_FOUND`。

---

### 4.7 M7 問題集

#### API-M7-01 CSV インポート

- `POST /questions/import`
- `Content-Type: multipart/form-data`、フィールド `file`（UTF-8 CSV、≤10 MB）。
- レスポンス `200`：`ImportResult`。
- ルール：
  - ヘッダー、必須フィールド、exam、answer、選択肢を検証。
  - `option_e`〜`option_j` は任意；出現時は E から連続；answer は実際の選択肢数を超えてはならない。
  - `external_id` が非空の場合は `exam + external_id` で重複判定し、重複はスキップ；空の場合は重複排除しない。
  - `image_urls` は任意の JSON 文字列配列；http/https のみ、最大 20 個。
  - `passage_key`、`passage_text`、`passage_image_urls` は任意；材料フィールドは `passage_key` と組み合わせる必要がある。
  - 同一 `exam + passage_key` の正常行の少なくとも1行が材料を提供し、すべての非空材料が一致；欠落または不一致はグループ全体の失敗。
  - 再インポート時、グループ内で一致する新材料で既存の共通材料を上書きし（問題がすべて重複でスキップされても）、既存問題を問題グループに追加関連付け。
  - `total = success + skipped + failed`；`skipped` は正常なグループ内で重複した `external_id` の行のみを数える。
  - 部分成功でも `200` を返す；ファイルレベルのエラーは 400/415。
  - インポートバッチ履歴は保存しない。
- エラー：`400 IMPORT_FILE_INVALID`、`413 FILE_TOO_LARGE`、`415 UNSUPPORTED_FILE_TYPE`。

#### API-M7-02 問題集統計

- `GET /question-bank/summary`
- レスポンス `200`：`QuestionBankSummary`；固定で5資格を返し、問題がない場合は件数 0。

#### API-M7-03 知識ポイント一覧

- `GET /question-bank/categories?examCode=...`
- `examCode` 必須：`ap` / `fe` / `toeic` / `spi` / `jlpt_n1`。
- レスポンス `200`：`{ "items": [{ "category": "...", "questionCount": 12 }] }`。
- ルール：当該資格で `category` が非 NULL の問題分類のみ返し、`category` 昇順；分類なしは空配列。
- エラー：`400 VALIDATION_ERROR`。

#### API-M7-04 練習セッション作成

- `POST /practice-sessions`
- リクエストボディ：

| フィールド | 型 | 必須 | 検証 |
|---|---|---|---|
| `examCode` | string | はい | 5資格コード |
| `mode` | string | はい | `random` / `category` / `wrong` |
| `category` | string | 条件 | `mode=category` 必須、1–100 |
| `limit` | number | いいえ | 1–500、既定 500 |

- レスポンス `200`：`StartPracticeSessionResponse`。
- ルール：
  - 先にモード別に問題を抽出し、その後 `in_progress` セッションを作成。
  - `random` / `category` は未回答問題を優先；回答済み問題は最も長く未練習の問題で補う。
  - `wrong` は当該資格の誤答ノートの問題のみ抽出し、未回答優先は使用しない。
  - 問題が空の場合はセッションを作成せず、`sessionId=null` と空の `questions` を返す。
  - 同一 `passage.id` の問題は隣接配置し、グループ内は `question.id` 昇順。
  - 解答/解説を返さない。
- エラー：`400 VALIDATION_ERROR`、`400 CATEGORY_REQUIRED`。

#### API-M7-05 回答送信

- `POST /practice-sessions/{sessionId}/answers`
- リクエストボディ：`{ "questionId": 1001, "selectedAnswer": "A" }`。
- レスポンス `200`：`CheckResult`。
- ルール：
  - セッションは `in_progress`；終了済みは `409 PRACTICE_SESSION_ENDED` を返す。
  - 問題はセッションの資格に属する；知識ポイント別モードは分類が一致；誤答モードは誤答ノートに残っている。
  - `practice_answer` を記録；同一セッション・同一問題の重複送信は既存結果を返し、重複書き込みしない。
  - 誤答時は `wrong_item` を upsert；正解時も既存の誤答を削除しない。
- エラー：`400 VALIDATION_ERROR`、`400 PRACTICE_QUESTION_MISMATCH`、`404 QUESTION_NOT_FOUND`、`404 PRACTICE_SESSION_NOT_FOUND`、`409 PRACTICE_SESSION_ENDED`。

#### API-M7-06 セッション終了

- `POST /practice-sessions/{sessionId}/end`
- レスポンス `200`：`PracticeSessionSummary`。
- ルール：進行中セッションを `completed` にし、`endedAt` を書き込む；終了済みセッションは冪等に現在の集計を返す。
- エラー：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-07 練習履歴一覧

- `GET /practice-sessions?examCode=&page=&pageSize=`
- レスポンス `200`：`Page<PracticeSessionSummary>`、`startedAt DESC`。
- ルール：少なくとも1件の回答記録があるセッションのみ返す；進行中で回答のあるセッションも通常どおり返す。
- エラー：`400 VALIDATION_ERROR`。

#### API-M7-08 練習セッション詳細

- `GET /practice-sessions/{sessionId}`
- レスポンス `200`：`PracticeSessionDetail`。
- ルール：セッション集計と問題ごとの回答記録を返す；回答済み問題のみ含む；選択肢テキストは問題の選択肢と解答文字からマッピング。
- エラー：`404 PRACTICE_SESSION_NOT_FOUND`。

#### API-M7-09 練習統計

- `GET /question-bank/stats`
- レスポンス `200`：`PracticeStats`。
- ルール：
  - 資格別・知識ポイント別に問題総数、解答済み数、未解答数、カバー率、回答回数、正解数、正答率を統計。
  - カバー率 = 回答済みの異なる問題数 / 問題総数。
  - 正答率 = 正解送信回数 / 総送信回数。
  - 統計には3つの練習モードの全回答を含む；空セッションは計上しない。
  - 未分類問題は知識ポイント統計で `category=null`。

#### API-M7-10 問題詳細

- `GET /questions/{questionId}`
- レスポンス `200`：`QuestionDetail`。
- 用途：誤答詳細/結果表示；解答と解説を返す。
- エラー：`404 QUESTION_NOT_FOUND`。

#### API-M7-11 AI 解説生成

- `POST /questions/{questionId}/ai-explanation`
- リクエストボディ：なし。
- ルール：AI 設定済み；コンテキストに共通材料テキストを含む（画像のみの場合は画像材料と注記）；同期生成/`ai_explanation` を上書き；元の解説を保持；M5 に書き込まない。
- レスポンス `200`：`QuestionDetail`。
- エラー：`409 AI_NOT_CONFIGURED`、`409 AI_TASK_ALREADY_RUNNING`、`404 QUESTION_NOT_FOUND`、`502/504`。

#### API-M7-12 誤答一覧

- `GET /wrong-items?examCode=&page=&pageSize=`
- レスポンス `200`：`Page<WrongItem>`、`createdAt DESC`。
- エラー：`400 VALIDATION_ERROR`。

#### API-M7-13 誤答削除

- `DELETE /wrong-items/{wrongItemId}`
- レスポンス `200`：`{"id": 9}`。
- エラー：`404 WRONG_ITEM_NOT_FOUND`。

---

### 4.8 M8 資格記録

#### API-M8-01 資格一覧

- `GET /qualifications?page=&pageSize=`
- レスポンス `200`：`Page<Qualification>`、`acquiredDate DESC`。
- 同名資格の複数件を許可。

#### API-M8-02 資格追加

- `POST /qualifications`
- リクエストボディ：

| フィールド | 型 | 必須 | 検証 |
|---|---|---|---|
| `name` | string | はい | 1–100、非空白 |
| `acquiredDate` | string | はい | `YYYY-MM-DD` |
| `score` | string | いいえ | 0–64 |

- レスポンス `201`：`Qualification`。
- エラー：`400 VALIDATION_ERROR`。

#### API-M8-03 資格詳細

- `GET /qualifications/{qualificationId}`
- レスポンス `200`：`Qualification`。
- エラー：`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-04 資格更新

- `PUT /qualifications/{qualificationId}`
- リクエストボディ：`name`、`acquiredDate`、`score` の全量；`score` 省略はクリアとみなす。
- レスポンス `200`：`Qualification`。
- エラー：`400 VALIDATION_ERROR`、`404 QUALIFICATION_NOT_FOUND`。

#### API-M8-05 資格削除

- `DELETE /qualifications/{qualificationId}`
- レスポンス `200`：`{"id": 3}`。
- エラー：`404 QUALIFICATION_NOT_FOUND`。

---

### 4.9 S2 AI 設定とタスク

#### API-S2-01 AI 設定の読み取り

- `GET /settings/ai`
- レスポンス `200`：`AiConfig`；未設定時は既定オブジェクトを返す（`configured=false`、フィールドは空）。
- API Key 暗号文は返さない。

#### API-S2-02 AI 設定の保存

- `PUT /settings/ai`
- リクエストボディ：

| フィールド | 型 | 必須 | 説明 |
|---|---|---|---|
| `endpoint` | string | 条件 | 1–500；有効化時は必須 |
| `apiKey` | string | いいえ | 1–4096；書き込み専用；返さない |
| `model` | string | 条件 | 1–100；有効化時は必須 |
| `enabled` | boolean | はい | 有効かどうか |
| `clearApiKey` | boolean | いいえ | 既存 Key をクリアするか |

- ルール：
  - `apiKey` 省略時は既存の暗号文を保持；`clearApiKey=true` 時はクリア。
  - `apiKey` と `clearApiKey=true` が同時に出現した場合は `400 AI_CONFIG_INVALID` を返す。
  - `enabled=true` の場合、endpoint/model/既存または新規 Key が揃っている必要があり、そうでなければ 400。
  - 単一設定、固定 `config_key=default`。
- レスポンス `200`：`AiConfig`。
- エラー：`400 VALIDATION_ERROR`、`AI_CONFIG_INVALID`。

#### API-S2-03 接続テスト

- `POST /settings/ai/test`
- リクエストボディ：なし；保存済み設定を使用。
- レスポンス `200`：`{ connected, errorCode, message, testedAt }`。
- ルール：接続失敗はテスト結果であり、引き続き 200 を返す；未設定/未有効は `409 AI_NOT_CONFIGURED` を返す。
- エラー：`409 AI_NOT_CONFIGURED`。

#### API-S2-04 タスク状態照会

- `GET /ai-tasks/{taskId}`
- レスポンス `200`：`AiTask`。
- エラー：`404 AI_TASK_NOT_FOUND`。

#### API-S2-05 失敗タスクの再試行

- `POST /ai-tasks/{taskId}/retry`
- リクエストボディ：なし。
- ルール：
  - `failed` / `interrupted` タスクのみ再試行可能；他状態は 409。
  - 対象が存在すること、AI 設定済み、同一対象に実行中タスクがないことを検証。
  - 同種別の新規タスクを作成；旧タスクは保持。
- レスポンス `202`：`AiTask`。
- エラー：`404 AI_TASK_NOT_FOUND`、`409 AI_TASK_NOT_RETRYABLE`、`409 AI_TASK_ALREADY_RUNNING`、`409 AI_NOT_CONFIGURED`、`409 TARGET_NOT_FOUND`。

---

## 5. 補足エラーコード

以下のエラーコードはインターフェース詳細ルールに現れるが、旧文書のエラーコード総表に収録されていない；本設計はインターフェースルールを正とする：

| code | HTTP | シナリオ |
|---|---|---|
| `PRACTICE_SESSION_NOT_FOUND` | 404 | 練習セッションが存在しない |
| `PRACTICE_SESSION_ENDED` | 409 | 練習セッション終了済み |
| `PRACTICE_QUESTION_MISMATCH` | 400 | 問題がセッションの資格/分類/誤答範囲に属さない |
| `AI_AUTH_FAILED` | — | 接続テスト結果コード（HTTP エラーではない） |

---

## 6. 整合性と未確認

| 番号 | 事項 | 影響 | 状態 |
|---|---|---|---|
| TBD-API-01 | 旧エラーコード総表に練習関連のエラーコードが欠落しており、本文で補足 | フロントエンド/バックエンドのエラーマッピング | 補足済み、コード照合待ち |
| TBD-API-02 | `project_ai_record.scene_type` の保存値と P-08 表示ラベルのマッピング | P-08 表示 | コード照合待ち |
| TBD-API-03 | `SelfIntro.draftStatus` に `none` が含まれるか | 画面状態 | コード照合待ち |
| TBD-API-04 | 実際のルート、DTO フィールド名が本文と完全に一致するか | 結合テスト | インターフェースごとに確認待ち |
| TBD-API-05 | 添付ファイルダウンロードインターフェースが本当に統一レスポンスの唯一の例外か | フロントエンドのダウンロード処理 | コード照合待ち |

---

## 7. 追跡

- 共通の約束：`../02-基本設計/05-インターフェース設計.md`。
- データモデル：`../02-基本設計/04-データモデル設計.md`；物理定義は [03-データベース物理設計.md](03-データベース物理設計.md) を参照。
- 画面と機能：[01-画面詳細設計.md](01-画面詳細設計.md)、[02-機能詳細設計.md](02-機能詳細設計.md) を参照。
- テスト：[07-テスト設計.md](07-テスト設計.md) を参照。
