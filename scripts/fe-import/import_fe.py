#!/usr/bin/env python3
"""Build a JobFlow M7 CSV from IPA FE past questions.

Source:
  https://github.com/hiromu2001/ipa-kakomon

The repository contains 1,840 FE questions transcribed from IPA past/public
question PDFs, with four choices, answer, category and Japanese explanation.
Image questions keep their image URLs in `image_urls`; placeholders such as
`{{fig:0}}` in the question/choice text refer to the array index.

IPA permits use of published past questions without permission or fee when the
source is credited. This script keeps the source URL and explanation; review the
IPA usage notes before redistributing the generated CSV.

Only Python's standard library is used. Downloaded JSON is parsed, never
executed.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any, Iterable

REPO = "hiromu2001/ipa-kakomon"
TREE_API = f"https://api.github.com/repos/{REPO}/git/trees/main?recursive=1"
RAW_BASE = f"https://raw.githubusercontent.com/{REPO}/main/"
RAW_IMAGE_BASE = f"https://raw.githubusercontent.com/{REPO}/main/public/"
USER_AGENT = "JobFlow-FE-Importer/1.0 (local study tool)"
CSV_HEADER = [
    "exam",
    "question_text",
    "option_a",
    "option_b",
    "option_c",
    "option_d",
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
LABEL_TO_LETTER = {"ア": "A", "イ": "B", "ウ": "C", "エ": "D"}
LETTERS = ("A", "B", "C", "D")


def http_get(url: str, timeout: int = 60) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.read()
    except urllib.error.HTTPError as exc:
        raise RuntimeError(f"HTTP {exc.code} for {url}") from exc
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Cannot download {url}: {exc.reason}") from exc


def list_question_files() -> list[str]:
    payload = json.loads(http_get(TREE_API).decode("utf-8"))
    files = [
        item["path"]
        for item in payload.get("tree", [])
        if item.get("type") == "blob"
        and re.fullmatch(r"public/data/fe/[^/]+\.json", item["path"])
        and not item["path"].endswith("/index.json")
    ]
    return sorted(files)


def fetch_question_file(path: str, downloads_dir: Path, refresh: bool) -> Any:
    local_path = downloads_dir / path.replace("/", "__")
    if refresh or not local_path.exists() or local_path.stat().st_size == 0:
        local_path.parent.mkdir(parents=True, exist_ok=True)
        local_path.write_bytes(http_get(RAW_BASE + urllib.parse.quote(path)))
    return json.loads(local_path.read_text(encoding="utf-8-sig"))


def normalize(text: str) -> str:
    value = unicodedata.normalize("NFKC", text or "")
    return re.sub(r"\s+", " ", value).strip().casefold()


def choice_texts(question: dict[str, Any]) -> list[str] | None:
    choices = question.get("choices")
    if not isinstance(choices, list):
        return None
    by_label: dict[str, str] = {}
    for choice in choices:
        if not isinstance(choice, dict):
            return None
        label = str(choice.get("label", "")).strip()
        text = choice.get("text")
        if label not in LABEL_TO_LETTER or not isinstance(text, str) or not text.strip():
            return None
        by_label[label] = text.strip()
    if set(by_label) != set(LABEL_TO_LETTER):
        return None
    return [by_label[label] for label in ("ア", "イ", "ウ", "エ")]


def parse_record(question: dict[str, Any], source_url: str) -> dict[str, Any] | None:
    body = question.get("body")
    if not isinstance(body, str) or not body.strip():
        return None
    choices = choice_texts(question)
    if choices is None:
        return None
    answer_label = question.get("answer")
    answer = LABEL_TO_LETTER.get(answer_label)
    if answer is None:
        return None

    source = str(question.get("source") or "")
    category = str(
        question.get("middle")
        or question.get("major")
        or question.get("field")
        or "未分類"
    ).strip()[:100]
    section = "基本情報技術者 科目A" if "科目A" in source else "基本情報技術者 午前"
    exam = str(question.get("exam") or "")
    number = question.get("number")
    question_id = str(question.get("id") or "").strip()

    image_paths = question.get("images") or []
    image_urls = [
        RAW_IMAGE_BASE + urllib.parse.quote(str(path).lstrip("/"), safe="/")
        for path in image_paths
    ]
    figure_refs = [
        int(match)
        for match in re.findall(r"\{\{fig:(\d+)\}\}", body + "\n" + "\n".join(choices))
    ]
    if any(index >= len(image_urls) for index in figure_refs):
        return None

    return {
        "exam": "基本情報技術者",
        "question_text": body.strip(),
        "options": choices,
        "answer": answer,
        "section": section[:100],
        "year": exam[:32],
        "question_no": "" if number is None else str(number)[:32],
        "category": category,
        "explanation": str(question.get("explanation") or "")[:100000],
        "image_urls": json.dumps(image_urls, ensure_ascii=False) if image_urls else "",
        "source_url": source_url[:500],
        "external_id": f"fe-{question_id}"[:100],
        "key": normalize(body)
        + "|"
        + "|".join(normalize(choice) for choice in choices)
        + "|"
        + "|".join(image_urls),
    }


def build_records(files: list[str], downloads_dir: Path, refresh: bool) -> tuple[dict[str, list[dict[str, Any]]], int, int]:
    candidates: dict[str, list[dict[str, Any]]] = {}
    image_questions = 0
    skipped_invalid = 0
    for path in files:
        source_url = RAW_BASE + urllib.parse.quote(path)
        data = fetch_question_file(path, downloads_dir, refresh)
        if not isinstance(data, list):
            skipped_invalid += 1
            continue
        for question in data:
            if not isinstance(question, dict):
                skipped_invalid += 1
                continue
            record = parse_record(question, source_url)
            if record is None:
                skipped_invalid += 1
                continue
            if record["image_urls"]:
                image_questions += 1
            candidates.setdefault(record["key"], []).append(record)
    return candidates, image_questions, skipped_invalid


def write_csv(candidates: dict[str, list[dict[str, Any]]], output: Path) -> tuple[int, int, int, dict[str, int]]:
    rows: list[dict[str, str]] = []
    duplicates = 0
    conflicts = 0
    answer_counts = {letter: 0 for letter in LETTERS}
    for key, group in candidates.items():
        answers = {item["answer"] for item in group}
        if len(answers) > 1:
            conflicts += 1
            continue
        duplicates += len(group) - 1
        item = group[0]
        options = item["options"]
        digest = hashlib.sha1(key.encode("utf-8")).hexdigest()[:20]
        external_id = item["external_id"] or f"fe-{digest}"
        rows.append(
            {
                "exam": item["exam"],
                "question_text": item["question_text"],
                "option_a": options[0],
                "option_b": options[1],
                "option_c": options[2],
                "option_d": options[3],
                "answer": item["answer"],
                "section": item["section"],
                "year": item["year"],
                "question_no": item["question_no"],
                "category": item["category"],
                "explanation": item["explanation"],
                "image_urls": item["image_urls"],
                "source_url": item["source_url"],
                "external_id": external_id,
            }
        )
        answer_counts[item["answer"]] += 1

    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=CSV_HEADER)
        writer.writeheader()
        writer.writerows(rows)
    return len(rows), duplicates, conflicts, answer_counts


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "fe_question_bank_morning_a.csv",
    )
    parser.add_argument(
        "--downloads",
        type=Path,
        default=script_dir / "downloads",
    )
    parser.add_argument("--refresh", action="store_true")
    args = parser.parse_args()

    print("Listing FE question files ...")
    files = list_question_files()
    print(f"  {len(files)} file(s)")
    print("Downloading and parsing JSON ...")
    candidates, image_questions, skipped_invalid = build_records(
        files, args.downloads, args.refresh
    )
    total, duplicates, conflicts, answer_counts = write_csv(candidates, args.output)

    print()
    print(f"Unique question keys: {len(candidates)}")
    print(f"Image questions parsed: {image_questions}")
    print(f"Invalid/skipped questions: {skipped_invalid}")
    print(f"Duplicates removed: {duplicates}")
    print(f"Conflicting duplicate questions dropped: {conflicts}")
    print(f"Written: {total} question(s)")
    print("Answer distribution: " + ", ".join(
        f"{letter}={answer_counts[letter]}" for letter in LETTERS
    ))
    print(f"CSV: {args.output}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
