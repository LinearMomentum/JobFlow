#!/usr/bin/env python3
"""Merge the FE 午前/科目A bank and the FE 科目B bank into one M7 CSV."""

from __future__ import annotations

import argparse
import csv
from pathlib import Path

HEADER = [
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


def read_rows(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8-sig", newline="") as handle:
        return list(csv.DictReader(handle))


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--morning",
        type=Path,
        default=script_dir / "output" / "fe_question_bank_morning_a.csv",
    )
    parser.add_argument(
        "--subject-b",
        type=Path,
        default=script_dir / "output" / "fe_kakomon_b.csv",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "fe_question_bank.csv",
    )
    args = parser.parse_args()

    if not args.morning.exists():
        current = args.output
        if current.exists():
            args.morning.write_bytes(current.read_bytes())
            print(f"Backup: {args.morning}")
        else:
            raise SystemExit(f"Missing input: {args.morning}")

    rows = read_rows(args.morning) + read_rows(args.subject_b)
    seen: set[str] = set()
    merged: list[dict[str, str]] = []
    for row in rows:
        external_id = row.get("external_id", "").strip()
        if external_id and external_id in seen:
            continue
        if external_id:
            seen.add(external_id)
        merged.append({field: row.get(field, "") or "" for field in HEADER})

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=HEADER)
        writer.writeheader()
        writer.writerows(merged)
    print(f"Written: {len(merged)} question(s)")
    print(f"CSV: {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
