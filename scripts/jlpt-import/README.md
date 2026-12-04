# JLPT N1 题库导入脚本

从 [OpenJLPT](https://github.com/evanclan/OpenJLPT) 的 N1 词汇、汉字、语法数据生成 JobFlow M7 可导入的 CSV。

只使用 Python 标准库；下载的 JSON 只作为数据解析，不执行任何下载代码。

## 生成范围

当前生成：

| section | 内容 | 说明 |
|---|---|---|
| 漢字読み | 词条 → 正确读音 | 使用 N1 词汇的 word / reading |
| 表記 | 例句中括号内读音 → 正确汉字 | 使用含目标词的 Tatoeba 例句 |
| 文脈規定 | 例句挖空 → 正确词 | 使用含目标词的 Tatoeba 例句 |
| 文法形式の判断 | 语法例句挖空 → 正确语法 | 使用 OpenJLPT 语法例句 |
| 文の組み立て | 4 个语块排序 | 仅在配置 AI API 时生成，可选 |

- `category` 为 `文字・語彙` / `文法`。
- `exam` 为 `JLPT N1`。
- 不听解，不做読解（読解需要单独的素材和授权）。
- `explanation` 默认翻译为简体中文；优先使用 Google Translate，遇到限流时回退到 Google dict 端点或 MyMemory。翻译失败时保留英文释义并加 `[EN]` 标记。

## 使用

```powershell
cd scripts\jlpt-import

# 全量生成 + 中文解析（首次会下载 OpenJLPT 数据）
python -I import_jlpt_n1.py

# 小批量试跑，不翻译、不调用 AI
python -I import_jlpt_n1.py --limit-vocab 30 --limit-grammar 5 --skip-translate --skip-ai

# 更宽松的干扰项（同词性随机补足）
python -I import_jlpt_n1.py --distractor-mode balanced

# 只生成词汇，不生成文法
python -I import_jlpt_n1.py --limit-grammar 0 --skip-ai
```

默认输出：

```
scripts\jlpt-import\output\jlpt_n1_question_bank.csv
```

> 本仓库只保留脚本，不包含 `output/`、`cache/` 下的生成结果与缓存。

生成后在 JobFlow 的「题库 → 导入题目」选择该 CSV。

如果 Google 翻译返回 429，可先用备用翻译源补翻缓存，再重新运行主脚本：

```powershell
python -I fill_missing_translations.py --sleep 0.6
python -I import_jlpt_n1.py --skip-ai --distractor-mode strict
```

## 常用参数

| 参数 | 说明 |
|---|---|
| `--limit-vocab N` | 只处理前 N 个词汇（0 = 全部） |
| `--limit-grammar N` | 只处理前 N 个语法点（0 = 全部） |
| `--distractor-mode strict` | 默认；表記要求同汉字/近义，文脈要求近义，质量更好但题量略少 |
| `--distractor-mode balanced` | 同词性随机补足干扰项，题量更多但题目可能偏简单 |
| `--skip-translate` | 不翻译，解析保留英文 |
| `--skip-ai` | 不生成 AI 文の組み立て题 |
| `--translate-workers N` | 翻译并发数，默认 4 |
| `--ai-base-url` / `--ai-api-key` / `--ai-model` | OpenAI 兼容 AI 配置，也可用环境变量 |

AI 环境变量：

```powershell
$env:JLPT_AI_BASE_URL = "https://api.deepseek.com/v1"
$env:JLPT_AI_API_KEY = "sk-..."
$env:JLPT_AI_MODEL = "deepseek-chat"
```

也兼容 `OPENAI_BASE_URL` / `OPENAI_API_KEY` / `OPENAI_MODEL`。未配置 AI 时脚本会自动跳过文の組み立て题，其余题目正常生成。

## 当前数据量与质量

在 `strict` 模式下，使用当前 OpenJLPT N1 数据测得：

| section | 题量 |
|---|---:|
| 漢字読み | 2,758 |
| 表記 | 2,937 |
| 文脈規定 | 1,941 |
| 文法形式の判断 | 312 |
| 合计 | 7,948 |

说明：

- 词汇题的干扰项由 OpenJLPT 的词性、汉字重叠、英文释义重合度选择；`strict` 模式会跳过无法找到可靠干扰项的词条。
- 表記/文脈题仍需抽样检查，尤其是同义或近义干扰项可能造成歧义。
- 日本語能力試験官方不公开过去问；本项目不包含官方真题，题目来自 OpenJLPT 数据与生成逻辑。
- 读解需要长文素材，当前未包含。

## 许可证与署名

- 数据来源：[OpenJLPT](https://github.com/evanclan/OpenJLPT)，commit `0d1d3410bec90bd4098a7c72de820543cb4f707c`。
- OpenJLPT 许可证：**CC BY-SA 4.0**。
- 上游来源：
  - 词汇等级与英文释义：Jonathan Waller's JLPT Resources（CC BY）
  - JMdict / KANJIDIC2：EDRDG（CC BY-SA 4.0）
  - 例句：Tatoeba（CC BY 2.0 FR）
  - 语法说明：OpenJLPT contributors（CC BY-SA 4.0）
- 由本脚本生成、包含 OpenJLPT 衍生内容的 CSV，再分发时应保留署名并以 **CC BY-SA 4.0** 共享。
- 仅用于个人学习；使用前请确认各上游来源的最新条款。
