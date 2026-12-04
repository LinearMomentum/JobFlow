# 基本情報技術者・応用情報技術者题库

从公开数据生成 JobFlow M7 CSV：

- **FE 午前 / 科目A**：[hiromu2001/ipa-kakomon](https://github.com/hiromu2001/ipa-kakomon)
- **FE 科目B 公开问题**：[fe-kihon.com](https://fe-kihon.com/kakomon/subject/B/1/)（2023〜2026，共 24 题）
- **AP 午前**：[hiromu2001/ipa-kakomon](https://github.com/hiromu2001/ipa-kakomon)

## 生成

```powershell
cd scripts\fe-import

# FE 午前 / 科目A
python -I import_fe.py

# FE 科目B 公开问题
python -I import_fe_b.py

# 合并 FE 两个来源
python -I merge_fe_csv.py

# 応用情報技術者 午前
python -I import_ap.py
```

输出：

```
output\fe_question_bank.csv               # FE 全量（午前/科目A + 科目B）
output\fe_question_bank_morning_a.csv     # FE 午前/科目A
output\fe_kakomon_b.csv                   # FE 科目B
output\ap_question_bank.csv               # AP 午前
```

> 本仓库只保留脚本，不包含 `downloads/`、`output/`、`samples/` 下的下载数据、真题样本和生成结果。

## 当前结果

| 文件 | 题数 | 大小 | 说明 |
|---|---:|---:|---|
| `fe_question_bank.csv` | 1,717 | 约 2.1 MB | FE 午前/科目A + 科目B |
| `fe_question_bank_morning_a.csv` | 1,693 | 约 2.0 MB | FE 午前/科目A |
| `fe_kakomon_b.csv` | 24 | 约 37 KB | FE 科目B 公开问题 |
| `ap_question_bank.csv` | 2,348 | 约 3.0 MB | AP 午前 |

FE 科目B 的选项数量为 4〜10 个，因此 M7 已同步支持 A〜J 选项。

## FE 科目B

- 每年公开 6 题，2023〜2026 共 24 题
- 选项数量：4 题 9 道、5 题 2 道、6 题 6 道、7〜10 题各 1〜3 道
- 解析未复制站点解析，导入后可用 M7 的「AI 解析」生成
- `source_url` 指向原题页面

## 图片

有图题目的图片 URL 写入 `image_urls`（JSON 数组），题干/选项中的 `{{fig:N}}` 指向数组下标。FE 午前/科目A 和 AP 图片直接引用 GitHub raw：

```
https://raw.githubusercontent.com/hiromu2001/ipa-kakomon/main/public/data/...
```

显示图片需要能访问 GitHub。

## 格式说明

源数据使用 Markdown 表格和 LaTeX 数学公式。M7 按纯文本展示，因此 CSV 中会看到 `$...$`、`\dfrac`、Markdown 表格等原始标记。

## mzki/feserver

`import_feserver.py` 按 feserver 的同一数据源和选择器抓取 fe-siken.com 旧制度午前（默认平成13〜20年，即当前题库未覆盖的 2001〜2008 年）。

```powershell
# 默认 5 秒间隔，抓取全部缺失年份（约 1,280 题，耗时约 1.8 小时）
python -I import_feserver.py

# 先小批量试用
python -I import_feserver.py --max-questions 20 --interval 5
```

feserver 原项目要求请求间隔至少 5 秒，本脚本默认遵守该限制。全量抓取前请确认可以接受对 fe-siken.com 的访问量与耗时；生成结果建议仅个人使用。

## 版权与出处

- FE/AP 题目：独立行政法人情報処理推進機構（IPA）情報処理技術者試験 過去問題。IPA 公表问题可无须许可、无须使用费使用，但需要注明出处；修改时需注明。
- FE 科目B 题目：IPA 公开问题，页面文本来自 fe-kihon.com。
- 解析：FE 午前/科目A、AP 的解析来自 `hiromu2001/ipa-kakomon`。FE 科目B 未复制 fe-kihon.com 的解析。

用于个人学习没有问题；公开分发或商用前请保留出处说明并确认各站点条款。
