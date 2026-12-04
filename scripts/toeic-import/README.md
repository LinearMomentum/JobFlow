# TOEIC 题库导入脚本

把以下 TOEIC Part 5 风格数据源整理成 JobFlow M7 可导入的 CSV：

- [graykode/toeicbert](https://github.com/graykode/toeicbert)（仓库实际只有 3 道示例题）
- [nggiabao19/toeic-tutor-v1](https://huggingface.co/datasets/nggiabao19/toeic-tutor-v1)
- [tranvien98/fill_toeic](https://github.com/tranvien98/fill_toeic)（与 graykode 格式相同的公开镜像，3,625 题）

脚本只用 Python 标准库；下载的数据只作为 JSON/zip 解析，不执行任何下载的代码。

## 使用

```powershell
cd scripts\toeic-import
python -I import_toeic.py
```

默认输出：

```
scripts\toeic-import\output\toeic_question_bank.csv
```

> 本仓库只保留脚本，不包含 `downloads/`、`output/` 下的下载数据与生成结果。

生成后在 JobFlow 的「题库 → 导入题目」选择该 CSV 即可。

## 常用参数

```powershell
# 只处理 Hugging Face 数据
python -I import_toeic.py --skip-github --skip-mirror

# 只处理 graykode，并指定本地 JSON（如果 GitHub 仓库中没有数据文件）
python -I import_toeic.py --skip-hf --skip-mirror --graykode-file <toeic.json 路径>

# 使用本地的 fill_toeic data.json
python -I import_toeic.py --mirror-file <fill_toeic-data.json 路径>

# 保留原始选项顺序，不做答案均衡
python -I import_toeic.py --no-balance-answers

# 自定义输出位置
python -I import_toeic.py --output data\toeic.csv
```

## 处理规则

1. 读取三个来源的题目 JSON。
2. 校验：题干、A–D 四个选项、答案 A–D 都必须存在。
3. 去重：按 NFKC + 小写 + 空白归一化后的题干去重；先处理 Hugging Face 数据，保留其中更完整的解析和分类。
4. 冲突处理：同一题干在不同记录里出现**不同正确答案文本**时，整组丢弃，避免保留错误答案。
5. 答案均衡：默认打乱全部题目顺序，再把正确答案轮换到 A/B/C/D；打乱选项时会同步重映射解析中的 `A/B/C/D` 引用。
6. 转换字段：
   - `exam=TOEIC`
   - `section=TOEIC Reading`
   - `category` 取 topic/category（若有）
   - `explanation` 取解析（若有）
   - `external_id=toeic-<题干哈希>`，用于 M7 的重复导入跳过
7. 输出 UTF-8 BOM CSV，字段顺序与 M7 契约一致。

当前生成结果：4,422 题，答案分布 A=1106、B=1106、C=1105、D=1105。

## 中文解析

Hugging Face 来源的 831 条解析原本是越南语。生成题目 CSV 后，可再执行：

```powershell
python -I translate_explanations.py
```

输出：

```
scripts\toeic-import\output\toeic_question_bank_zh.csv
```

该文件保留英文题干、选项、答案分布和 `external_id`，只把非空的 `explanation` 从越南语翻译为简体中文。导入 M7 时使用这份中文版即可。

翻译使用 Google Translate 的公开 Web 接口，不需要 API Key；质量适合学习参考，但机器翻译可能有措辞偏差，正式使用前建议抽查。

## 数据来源与版权

两个数据源都不是 ETS 官方题库。`graykode/toeicbert` 的代码仓库是 MIT，但题目文本的来源和授权需要自行确认；`nggiabao19/toeic-tutor-v1` 页面没有明确的 license 标签。生成结果建议仅用于个人学习，不要公开再分发或用于商业用途。若用于正式产品，请替换为已获授权的题库。

## 如果 graykode 数据没有下载到

当前 `graykode/toeicbert` 仓库实际上只包含 `test.json` 中的 3 道示例题。README 提到的 7,067 道题数据集并没有随仓库发布，因此默认运行只能从 graykode 来源拿到 3 道题。

如果你找到了完整的题目 JSON，可以指定本地文件：

```powershell
python -I import_toeic.py --skip-hf --graykode-file <题目JSON路径>
```

脚本兼容 `answer` 以及部分镜像中的拼写 `anwser`。
