#!/usr/bin/env python3
"""Translate non-empty explanation fields in the TOEIC CSV to Chinese.

The generated question bank keeps English questions/options and Vietnamese
explanations from the Hugging Face source. This script translates only the
explanation column (vi -> zh-CN), preserving line breaks and every other CSV
field.

It uses the public Google Translate web endpoint, so no API key is required.
Run it after import_toeic.py.
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

TRANSLATE_URL = "https://translate.googleapis.com/translate_a/single"
USER_AGENT = "JobFlow-TOEIC-Importer/1.0 (local study tool)"
CJK_PATTERN = re.compile(r"[一-鿿]")


def contains_chinese(text: str) -> bool:
    return bool(CJK_PATTERN.search(text))


def translate(text: str, attempts: int = 3) -> str:
    query = urllib.parse.urlencode(
        {
            "client": "gtx",
            "sl": "vi",
            "tl": "zh-CN",
            "dt": "t",
            "q": text,
        }
    )
    request = urllib.request.Request(
        f"{TRANSLATE_URL}?{query}",
        headers={"User-Agent": USER_AGENT},
    )
    last_error: Exception | None = None
    for attempt in range(1, attempts + 1):
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                payload = json.loads(response.read().decode("utf-8"))
            segments = payload[0] if payload else []
            translated = "".join(
                segment[0]
                for segment in segments
                if isinstance(segment, list) and segment and isinstance(segment[0], str)
            )
            translated = translated.strip()
            if translated:
                return translated
            raise RuntimeError("empty translation")
        except Exception as exc:  # network, rate limit, malformed response
            last_error = exc
            if attempt < attempts:
                time.sleep(attempt)
    raise RuntimeError(f"translation failed: {last_error}")


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--input",
        type=Path,
        default=script_dir / "output" / "toeic_question_bank.csv",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "toeic_question_bank_zh.csv",
    )
    parser.add_argument("--workers", type=int, default=3)
    parser.add_argument(
        "--limit",
        type=int,
        default=0,
        help="Translate only the first N non-empty explanations (0 = all).",
    )
    args = parser.parse_args()

    with args.input.open(encoding="utf-8-sig", newline="") as handle:
        reader = csv.DictReader(handle)
        fieldnames = reader.fieldnames
        rows = list(reader)
    if not fieldnames or "explanation" not in fieldnames:
        print("CSV has no explanation column", file=sys.stderr)
        return 1

    targets = [
        index
        for index, row in enumerate(rows)
        if row.get("explanation", "").strip()
        and not contains_chinese(row["explanation"])
    ]
    if args.limit > 0:
        targets = targets[: args.limit]

    print(f"Rows: {len(rows)}")
    print(f"Explanations to translate: {len(targets)}")
    if not targets:
        print("Nothing to translate.")
        return 0

    results: dict[int, str] = {}
    failures = 0
    started = time.time()
    with ThreadPoolExecutor(max_workers=max(1, args.workers)) as executor:
        futures = {
            executor.submit(translate, rows[index]["explanation"]): index
            for index in targets
        }
        completed = 0
        for future in as_completed(futures):
            index = futures[future]
            completed += 1
            try:
                results[index] = future.result()
            except Exception as exc:
                failures += 1
                print(f"  row {index + 2}: {exc}", file=sys.stderr)
            if completed % 50 == 0 or completed == len(futures):
                elapsed = time.time() - started
                print(f"  {completed}/{len(futures)} done ({elapsed:.1f}s)")

    for index, translated in results.items():
        rows[index]["explanation"] = translated

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(rows)

    print(f"Translated: {len(results)}")
    print(f"Failures kept as original: {failures}")
    print(f"CSV: {args.output}")
    return 0 if failures == 0 else 2


if __name__ == "__main__":
    sys.exit(main())
