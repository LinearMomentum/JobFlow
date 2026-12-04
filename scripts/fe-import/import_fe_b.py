#!/usr/bin/env python3
"""Build a JobFlow M7 CSV from FE 科目B public questions.

Source: https://fe-kihon.com/kakomon/subject/B/1/
The index lists the 24 public 科目B questions (2023-2026, six per year).
Questions are IPA public content; explanations on the source site are not
copied into this CSV.

Only Python's standard library is used.
"""

from __future__ import annotations

import argparse
import csv
import html
import json
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

INDEX_URL = "https://fe-kihon.com/kakomon/subject/B/1/"
BASE_URL = "https://fe-kihon.com"
USER_AGENT = "JobFlow-FE-B-Importer/1.0 (local study tool)"
CSV_HEADER = [
    "exam",
    "question_text",
    "option_a",
    "option_b",
    "option_c",
    "option_d",
    "option_e",
    "option_f",
    "option_g",
    "option_h",
    "option_i",
    "option_j",
    "answer",
    "section",
    "year",
    "question_no",
    "category",
    "explanation",
    "image_urls",
    "source_url",
    "external_id",
]
CHOICE_LABELS = ["ア", "イ", "ウ", "エ", "オ", "カ", "キ", "ク", "ケ", "コ"]
LABEL_TO_LETTER = {
    label: chr(ord("A") + index) for index, label in enumerate(CHOICE_LABELS)
}
ANSWER_LABEL_PATTERN = "".join(CHOICE_LABELS)
YEAR_TO_EXAM = {
    2026: "2026r08",
    2025: "2025r07",
    2024: "2024r06",
    2023: "2023r05",
}


def http_get(url: str, timeout: int = 60) -> str:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as exc:
        raise RuntimeError(f"HTTP {exc.code} for {url}") from exc
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Cannot download {url}: {exc.reason}") from exc


def decode_astro(value: Any) -> Any:
    if isinstance(value, list) and len(value) == 2 and isinstance(value[0], int):
        kind, payload = value
        if kind == 0:
            if isinstance(payload, dict):
                return {key: decode_astro(child) for key, child in payload.items()}
            return payload
        if kind in (1,):
            return [decode_astro(child) for child in payload]
        if kind in (4, 5):
            return payload
        return payload
    if isinstance(value, dict):
        return {key: decode_astro(child) for key, child in value.items()}
    if isinstance(value, list):
        return [decode_astro(child) for child in value]
    return value


def extract_props(page: str) -> dict[str, Any] | None:
    match = re.search(
        r'component-url="/_astro/Quiz\.[^"]+"[^>]+props="([^"]+)"',
        page,
    )
    if not match:
        return None
    try:
        payload = json.loads(html.unescape(match.group(1)))
    except json.JSONDecodeError:
        return None
    question = decode_astro(payload.get("question"))
    return question if isinstance(question, dict) else None


def html_to_text(fragment: str) -> str:
    text = fragment or ""
    text = re.sub(r"<rt[^>]*>.*?</rt>", "", text, flags=re.IGNORECASE | re.DOTALL)
    text = re.sub(r"<br\s*/?>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(r"</(?:p|div|li|tr|h[1-6]|pre)>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(r"<li[^>]*>", "- ", text, flags=re.IGNORECASE)
    text = re.sub(r"</(?:td|th)>", " | ", text, flags=re.IGNORECASE)
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text).replace(" ", " ")
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    text = "\n".join(line.rstrip() for line in text.split("\n"))
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def remove_source_paragraphs(fragment: str) -> str:
    fragment = re.sub(r"<p>\s*出典：.*?</p>", "", fragment, flags=re.IGNORECASE | re.DOTALL)
    fragment = re.sub(
        r"<p>\s*原典PDFへのリンク.*?</p>",
        "",
        fragment,
        flags=re.IGNORECASE | re.DOTALL,
    )
    return fragment


def parse_index() -> list[dict[str, str]]:
    page = http_get(INDEX_URL)
    entries = re.findall(
        r'<a class="directory-question" href="([^"]+)"[^>]*>.*?'
        r'<span class="directory-meta"[^>]*>(.*?)<span[^>]*>(.*?)</span>',
        page,
        flags=re.DOTALL,
    )
    result = []
    for href, meta, category in entries:
        meta_text = html.unescape(re.sub(r"<[^>]+>", "", meta)).strip()
        category_text = html.unescape(re.sub(r"<[^>]+>", "", category)).strip()
        number_match = re.search(r"問(\d+)", meta_text)
        if not number_match:
            continue
        result.append(
            {
                "href": href,
                "meta": meta_text,
                "category": category_text,
                "number": number_match.group(1),
            }
        )
    return result


def parse_question(entry: dict[str, str]) -> dict[str, str] | None:
    url = BASE_URL + entry["href"]
    page = http_get(url)
    question = extract_props(page)
    if question is None:
        return None

    body_html = remove_source_paragraphs(str(question.get("question_text") or ""))
    body = html_to_text(body_html)
    if not body:
        return None

    choices = question.get("choices")
    if not isinstance(choices, list) or not 4 <= len(choices) <= 10:
        return None
    by_label: dict[str, str] = {}
    for choice in choices:
        if not isinstance(choice, dict):
            return None
        label = str(choice.get("label") or "").strip()
        text = choice.get("text") or choice.get("html") or ""
        if label not in LABEL_TO_LETTER or not str(text).strip():
            return None
        by_label[label] = html_to_text(str(text))
    expected_labels = CHOICE_LABELS[: len(choices)]
    if set(by_label) != set(expected_labels):
        return None

    answer_match = re.search(
        rf"正解は\s*<strong>([{ANSWER_LABEL_PATTERN}])</strong>", page
    )
    if not answer_match:
        answer_match = re.search(
            rf'class="correct-answer"[^>]*>.*?<strong>([{ANSWER_LABEL_PATTERN}])</strong>',
            page,
            re.DOTALL,
        )
    if not answer_match:
        return None
    answer_label = answer_match.group(1)

    year = question.get("year")
    if not isinstance(year, int):
        year_match = re.search(r"(\d{4})", entry["meta"])
        year = int(year_match.group(1)) if year_match else None
    exam = YEAR_TO_EXAM.get(year) if isinstance(year, int) else None
    if exam is None:
        return None

    options = [by_label[label] for label in expected_labels]
    row: dict[str, str] = {
        "exam": "基本情報技術者",
        "question_text": body,
        "answer": LABEL_TO_LETTER[answer_label],
        "section": "基本情報技術者 科目B",
        "year": exam,
        "question_no": entry["number"],
        "category": entry["category"][:100],
        "explanation": "",
        "image_urls": "",
        "source_url": url[:500],
        "external_id": f"fe-b-{exam}-{int(entry['number']):02d}",
    }
    for index, letter in enumerate("abcdefghij"):
        row[f"option_{letter}"] = options[index] if index < len(options) else ""
    return row


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "fe_kakomon_b.csv",
    )
    args = parser.parse_args()

    print("Reading FE 科目B index ...")
    entries = parse_index()
    print(f"  {len(entries)} public question(s)")
    rows = []
    seen = set()
    for entry in entries:
        try:
            record = parse_question(entry)
        except Exception as exc:
            print(f"  skip {entry['href']}: {exc}", file=sys.stderr)
            continue
        if record is None:
            print(f"  skip unparsed {entry['href']}", file=sys.stderr)
            continue
        if record["external_id"] in seen:
            continue
        seen.add(record["external_id"])
        rows.append(record)

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=CSV_HEADER)
        writer.writeheader()
        writer.writerows(rows)
    print(f"Written: {len(rows)} question(s)")
    print(f"CSV: {args.output}")
    return 0 if rows else 1


if __name__ == "__main__":
    sys.exit(main())
