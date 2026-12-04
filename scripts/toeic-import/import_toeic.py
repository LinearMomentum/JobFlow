#!/usr/bin/env python3
"""Build a JobFlow M7 CSV question bank from two TOEIC Part 5 style sources.

Sources:
  1. https://github.com/graykode/toeicbert
  2. https://huggingface.co/datasets/nggiabao19/toeic-tutor-v1

Only the Python standard library is required. The script downloads the GitHub
archive and reads the Hugging Face dataset through the public datasets-server
rows API. Downloaded files are treated as untrusted data and are only parsed as
JSON/zip; no downloaded code is executed.

Output columns match the JobFlow M7 CSV contract:
  exam,question_text,option_a,option_b,option_c,option_d,answer,section,year,
  question_no,category,explanation,source_url,external_id
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import random
import re
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path
from typing import Any, Iterable, Iterator

GITHUB_ARCHIVE = "https://codeload.github.com/graykode/toeicbert/zip/refs/heads/master"
GITHUB_REPO = "https://github.com/graykode/toeicbert"
MIRROR_DATA_URL = "https://raw.githubusercontent.com/tranvien98/fill_toeic/master/data.json"
MIRROR_PAGE = "https://github.com/tranvien98/fill_toeic"
HF_DATASET_ID = "nggiabao19/toeic-tutor-v1"
HF_DATASET_PAGE = f"https://huggingface.co/datasets/{HF_DATASET_ID}"
HF_ROWS_API = "https://datasets-server.huggingface.co/rows"
USER_AGENT = "JobFlow-TOEIC-Importer/1.0 (local study tool)"
MAX_JSON_BYTES = 100 * 1024 * 1024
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
    "source_url",
    "external_id",
]
OPTION_LETTERS = ("A", "B", "C", "D")


def http_get(url: str, timeout: int = 90) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.read()
    except urllib.error.HTTPError as exc:
        raise RuntimeError(f"HTTP {exc.code} for {url}") from exc
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Cannot download {url}: {exc.reason}") from exc


def safe_extract(zip_path: Path, target_dir: Path) -> None:
    target_root = target_dir.resolve()
    with zipfile.ZipFile(zip_path) as archive:
        for info in archive.infolist():
            destination = (target_root / info.filename).resolve()
            if destination != target_root and target_root not in destination.parents:
                raise RuntimeError(f"Unsafe zip entry: {info.filename}")
        archive.extractall(target_root)


def download_graykode(downloads_dir: Path) -> Path:
    downloads_dir.mkdir(parents=True, exist_ok=True)
    zip_path = downloads_dir / "toeicbert-master.zip"
    extract_dir = downloads_dir / "toeicbert-master"
    if not zip_path.exists() or zip_path.stat().st_size == 0:
        print(f"Downloading {GITHUB_ARCHIVE}")
        zip_path.write_bytes(http_get(GITHUB_ARCHIVE))
    if not extract_dir.exists():
        print(f"Extracting {zip_path.name}")
        safe_extract(zip_path, downloads_dir)
    return extract_dir


def load_json_files(root: Path) -> Iterator[tuple[Path, Any]]:
    for path in sorted(root.rglob("*.json")):
        try:
            if path.stat().st_size > MAX_JSON_BYTES:
                print(f"Skip large JSON: {path} ({path.stat().st_size} bytes)")
                continue
            text = path.read_text(encoding="utf-8-sig")
            if text.startswith("version https://git-lfs.github.com/spec"):
                print(f"Skip Git LFS pointer: {path}")
                continue
            yield path, json.loads(text)
        except (OSError, UnicodeError, json.JSONDecodeError) as exc:
            print(f"Skip unreadable JSON: {path}: {exc}")


def first_text(obj: dict[str, Any], *keys: str) -> str | None:
    for key in keys:
        value = obj.get(key)
        if isinstance(value, str) and value.strip():
            return value.strip()
    return None


def clean_text(value: str) -> str:
    return value.replace("\r\n", "\n").replace("\r", "\n").strip()


def extract_options(obj: dict[str, Any]) -> list[str] | None:
    raw = obj.get("options")
    values: list[Any] | None = None
    if isinstance(raw, dict):
        lowered = {str(key).strip().lower(): value for key, value in raw.items()}
        if all(letter.lower() in lowered for letter in OPTION_LETTERS):
            values = [lowered[letter.lower()] for letter in OPTION_LETTERS]
        elif all(str(index) in lowered for index in range(1, 5)):
            values = [lowered[str(index)] for index in range(1, 5)]
    elif isinstance(raw, list) and len(raw) == 4:
        values = raw

    if values is None:
        for keys in (
            ("option_a", "option_b", "option_c", "option_d"),
            ("optionA", "optionB", "optionC", "optionD"),
            ("A", "B", "C", "D"),
            ("1", "2", "3", "4"),
        ):
            if all(key in obj for key in keys):
                values = [obj[key] for key in keys]
                break

    if values is None:
        return None
    if not all(isinstance(value, str) and value.strip() for value in values):
        return None
    return [clean_text(value) for value in values]


def normalize_answer(raw: Any, options: list[str] | None = None) -> str | None:
    if isinstance(raw, bool) or raw is None:
        return None
    if isinstance(raw, int):
        # graykode/toeicbert uses option keys 1-4, so integer answers are
        # interpreted as 1-based. 0 is tolerated as an explicit zero index.
        if 1 <= raw <= 4:
            return OPTION_LETTERS[raw - 1]
        if raw == 0:
            return OPTION_LETTERS[0]
        return None
    text = str(raw).strip()
    upper = text.upper()
    if upper in OPTION_LETTERS:
        return upper
    if text.isdigit():
        number = int(text)
        if 0 <= number <= 3:
            return OPTION_LETTERS[number]
        if 1 <= number <= 4:
            return OPTION_LETTERS[number - 1]
    if options:
        normalized = text.casefold()
        for index, option in enumerate(options):
            if option.strip().casefold() == normalized:
                return OPTION_LETTERS[index]
    return None


def graykode_record(obj: dict[str, Any], source_url: str = GITHUB_REPO,
        source_name: str = "graykode/toeicbert") -> dict[str, Any] | None:
    question = first_text(obj, "question", "question_text", "stem", "sentence")
    if question is None or len(question) < 5:
        return None
    options = extract_options(obj)
    if options is None:
        return None
    answer = normalize_answer(
        obj.get(
            "answer",
            obj.get(
                "anwser",  # seen in some mirrors of this dataset
                obj.get("correct_answer", obj.get("correct", obj.get("label"))),
            ),
        ),
        options,
    )
    if answer is None:
        return None
    category = first_text(obj, "category", "topic", "grammar", "type") or ""
    explanation = first_text(obj, "explanation", "analysis", "comment") or ""
    section = first_text(obj, "section", "part") or "TOEIC Reading"
    return {
        "question": clean_text(question),
        "options": options,
        "answer": answer,
        "category": category,
        "explanation": explanation,
        "section": section,
        "source_url": source_url,
        "source": source_name,
    }


def walk_json(value: Any, source_url: str, source_name: str) -> Iterator[dict[str, Any]]:
    if isinstance(value, dict):
        record = graykode_record(value, source_url, source_name)
        if record is not None:
            yield record
            return
        for child in value.values():
            yield from walk_json(child, source_url, source_name)
    elif isinstance(value, list):
        for child in value:
            yield from walk_json(child, source_url, source_name)


def extract_graykode(files: Iterable[tuple[Path, Any]], source_url: str = GITHUB_REPO,
        source_name: str = "graykode/toeicbert") -> list[dict[str, Any]]:
    records: list[dict[str, Any]] = []
    for path, value in files:
        found = list(walk_json(value, source_url, source_name))
        if found:
            print(f"  {path}: {len(found)} question(s)")
            records.extend(found)
    return records


def download_mirror(downloads_dir: Path) -> Path:
    downloads_dir.mkdir(parents=True, exist_ok=True)
    path = downloads_dir / "fill_toeic-data.json"
    if not path.exists() or path.stat().st_size == 0:
        print(f"Downloading {MIRROR_DATA_URL}")
        path.write_bytes(http_get(MIRROR_DATA_URL))
    return path


def strip_code_fence(text: str) -> str:
    stripped = text.strip()
    if stripped.startswith("```"):
        lines = stripped.splitlines()
        if lines and lines[0].startswith("```"):
            lines = lines[1:]
        if lines and lines[-1].strip() == "```":
            lines = lines[:-1]
        return "\n".join(lines).strip()
    return stripped


def parse_json_object(text: str) -> dict[str, Any] | None:
    cleaned = strip_code_fence(text)
    start = cleaned.find("{")
    if start < 0:
        return None
    try:
        value, _ = json.JSONDecoder().raw_decode(cleaned[start:])
    except json.JSONDecodeError:
        return None
    return value if isinstance(value, dict) else None


def parse_instruction(instruction: str) -> tuple[str, list[str]] | None:
    pattern = re.compile(
        r"###\s*(?:Câu hỏi|Question)\s*:\s*(.*?)\s*"
        r"###\s*(?:Các lựa chọn|Options)\s*:\s*(.*?)(?:\n###|\Z)",
        re.IGNORECASE | re.DOTALL,
    )
    match = pattern.search(instruction)
    if not match:
        return None
    question = match.group(1).strip()
    options_block = match.group(2)
    options: dict[str, str] = {}
    for line in options_block.splitlines():
        option_match = re.match(r"^\s*([A-D])\s*[\.\)]\s*(.+)$", line.strip())
        if option_match:
            options[option_match.group(1)] = option_match.group(2).strip()
    if not question or len(options) != 4:
        return None
    return question, [options[letter] for letter in OPTION_LETTERS]


def explanation_from_analysis(output: dict[str, Any]) -> str:
    parts: list[str] = []
    analysis = output.get("analysis")
    if isinstance(analysis, dict):
        for key in ("correct_explanation", "wrong_analysis"):
            value = analysis.get(key)
            if isinstance(value, str) and value.strip():
                parts.append(value.strip())
        grammar = analysis.get("grammar_structure")
        if isinstance(grammar, dict):
            grammar_parts = [
                str(grammar[key]).strip()
                for key in ("phrase", "usage")
                if isinstance(grammar.get(key), str) and grammar[key].strip()
            ]
            if grammar_parts:
                parts.append(" / ".join(grammar_parts))
        elif isinstance(grammar, str) and grammar.strip():
            parts.append(grammar.strip())
    elif isinstance(analysis, str) and analysis.strip():
        parts.append(analysis.strip())

    for key in ("explanation", "analysis"):
        value = output.get(key)
        if isinstance(value, str) and value.strip() and value.strip() not in parts:
            parts.append(value.strip())

    unique: list[str] = []
    for part in parts:
        if part not in unique:
            unique.append(part)
    return "\n".join(unique)


def hf_record(row: dict[str, Any]) -> dict[str, Any] | None:
    output = row.get("output")
    parsed = parse_json_object(output) if isinstance(output, str) else None
    question: str | None = None
    options: list[str] | None = None
    answer: str | None = None
    category = ""
    explanation = ""

    if parsed is not None:
        question = first_text(parsed, "question", "question_text", "stem")
        raw_options = parsed.get("options")
        if isinstance(raw_options, dict):
            lowered = {str(key).strip().lower(): value for key, value in raw_options.items()}
            if all(letter.lower() in lowered for letter in OPTION_LETTERS):
                values = [lowered[letter.lower()] for letter in OPTION_LETTERS]
                if all(isinstance(value, str) and value.strip() for value in values):
                    options = [clean_text(value) for value in values]
        answer = normalize_answer(
            parsed.get("correct_answer", parsed.get("answer", parsed.get("correct"))),
            options,
        )
        category = first_text(parsed, "topic", "category", "grammar") or ""
        explanation = explanation_from_analysis(parsed)

    if question is None or options is None:
        instruction = row.get("instruction")
        if isinstance(instruction, str):
            fallback = parse_instruction(instruction)
            if fallback is not None:
                question, options = fallback

    if question is None or options is None or answer is None:
        return None
    if len(question.strip()) < 5:
        return None

    return {
        "question": clean_text(question),
        "options": options,
        "answer": answer,
        "category": category,
        "explanation": explanation,
        "section": "TOEIC Reading",
        "source_url": HF_DATASET_PAGE,
        "source": "nggiabao19/toeic-tutor-v1",
    }


def fetch_hf_rows() -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    for split in ("train", "test"):
        offset = 0
        while True:
            query = urllib.parse.urlencode(
                {
                    "dataset": HF_DATASET_ID,
                    "config": "default",
                    "split": split,
                    "offset": offset,
                    "length": 100,
                }
            )
            payload = json.loads(http_get(f"{HF_ROWS_API}?{query}").decode("utf-8"))
            batch = payload.get("rows") or []
            if not batch:
                break
            for item in batch:
                row = item.get("row")
                if isinstance(row, dict):
                    rows.append(row)
            total = payload.get("num_rows_total")
            offset += len(batch)
            if len(batch) < 100 or (isinstance(total, int) and offset >= total):
                break
    return rows


def normalize_question(question: str) -> str:
    normalized = unicodedata.normalize("NFKC", question)
    normalized = re.sub(r"\s+", " ", normalized).strip().lower()
    normalized = re.sub(r"^[\s\d\.\)\-]+", "", normalized)
    return normalized


def rebalance_options(options: list[str], answer: str, explanation: str,
        target_index: int) -> tuple[list[str], str, str]:
    """Move the correct option to target_index and remap A-D references.

    The source explanations sometimes refer to option letters ("Đáp án A").
    When options are reordered, those standalone letters are remapped so the
    explanation still points at the same option text.
    """
    correct_index = OPTION_LETTERS.index(answer)
    reordered = options[:]
    reordered[correct_index], reordered[target_index] = (
        reordered[target_index],
        reordered[correct_index],
    )
    index_map = {correct_index: target_index, target_index: correct_index}
    letter_map = {
        OPTION_LETTERS[index]: OPTION_LETTERS[index_map.get(index, index)]
        for index in range(4)
    }
    if explanation:
        pattern = re.compile(r"(?<![A-Za-z])([A-D])(?![A-Za-z])")
        explanation = pattern.sub(lambda match: letter_map[match.group(1)], explanation)
    return reordered, OPTION_LETTERS[target_index], explanation


def normalize_option_text(value: str) -> str:
    return re.sub(r"\s+", " ", unicodedata.normalize("NFKC", value)).strip().casefold()


def build_csv(
    records: Iterable[dict[str, Any]],
    output_path: Path,
    balance_answers: bool = True,
    seed: int = 20261130,
) -> tuple[int, int, int, int, dict[str, int], dict[str, int]]:
    candidates: dict[str, list[dict[str, Any]]] = {}
    invalid = 0
    per_source: dict[str, int] = {}

    for record in records:
        source = str(record.get("source", "unknown"))
        per_source[source] = per_source.get(source, 0) + 1
        question = record.get("question")
        options = record.get("options")
        answer = record.get("answer")
        if (
            not isinstance(question, str)
            or not question.strip()
            or not isinstance(options, list)
            or len(options) != 4
            or not all(isinstance(option, str) and option.strip() for option in options)
            or answer not in OPTION_LETTERS
        ):
            invalid += 1
            continue

        key = normalize_question(question)
        if len(key) < 10:
            invalid += 1
            continue
        clean_options = [option.strip() for option in options]
        candidates.setdefault(key, []).append(
            {
                "question_text": question.strip(),
                "options": clean_options,
                "answer": answer,
                "correct_key": normalize_option_text(
                    clean_options[OPTION_LETTERS.index(answer)]
                ),
                "section": str(record.get("section") or "TOEIC Reading")[:100],
                "category": str(record.get("category") or "")[:100],
                "explanation": str(record.get("explanation") or "")[:100000],
                "source_url": str(record.get("source_url") or "")[:500],
            }
        )

    prepared: list[dict[str, Any]] = []
    duplicates = 0
    conflicts = 0
    for key, group in candidates.items():
        correct_texts = {item["correct_key"] for item in group}
        if len(correct_texts) > 1:
            # The same stem appears with conflicting answer keys; dropping it is
            # safer than silently keeping a possibly wrong answer.
            conflicts += 1
            continue
        prepared.append(group[0])
        duplicates += len(group) - 1
        prepared[-1]["external_id"] = (
            "toeic-" + hashlib.sha1(key.encode("utf-8")).hexdigest()[:20]
        )

    if balance_answers:
        random.Random(seed).shuffle(prepared)
        for index, item in enumerate(prepared):
            target_index = index % 4
            options, answer, explanation = rebalance_options(
                item["options"], item["answer"], item["explanation"], target_index
            )
            item["options"] = options
            item["answer"] = answer
            item["explanation"] = explanation

    rows: list[dict[str, str]] = []
    answer_counts = {letter: 0 for letter in OPTION_LETTERS}
    for item in prepared:
        options = item["options"]
        rows.append(
            {
                "exam": "TOEIC",
                "question_text": item["question_text"],
                "option_a": options[0],
                "option_b": options[1],
                "option_c": options[2],
                "option_d": options[3],
                "answer": item["answer"],
                "section": item["section"],
                "year": "",
                "question_no": "",
                "category": item["category"],
                "explanation": item["explanation"],
                "source_url": item["source_url"],
                "external_id": item["external_id"],
            }
        )
        answer_counts[item["answer"]] += 1

    output_path.parent.mkdir(parents=True, exist_ok=True)
    with output_path.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=CSV_HEADER)
        writer.writeheader()
        writer.writerows(rows)
    return len(rows), invalid, duplicates, conflicts, per_source, answer_counts


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "toeic_question_bank.csv",
    )
    parser.add_argument(
        "--downloads",
        type=Path,
        default=script_dir / "downloads",
    )
    parser.add_argument(
        "--graykode-file",
        type=Path,
        action="append",
        default=[],
        help="Use a local JSON file instead of downloading the GitHub archive. Repeatable.",
    )
    parser.add_argument(
        "--mirror-file",
        type=Path,
        help="Use a local fill_toeic data.json instead of downloading it.",
    )
    parser.add_argument("--skip-github", action="store_true")
    parser.add_argument("--skip-hf", action="store_true")
    parser.add_argument("--skip-mirror", action="store_true")
    parser.add_argument(
        "--no-balance-answers",
        action="store_true",
        help="Keep original option order instead of distributing correct answers evenly.",
    )
    parser.add_argument("--seed", type=int, default=20261130)
    args = parser.parse_args()

    records: list[dict[str, Any]] = []

    if not args.skip_hf:
        print("Fetching Hugging Face rows ...")
        try:
            hf_rows = fetch_hf_rows()
            print(f"  Downloaded {len(hf_rows)} row(s)")
            hf_records = [record for row in hf_rows if (record := hf_record(row)) is not None]
            print(f"  Parsed {len(hf_records)} TOEIC question(s)")
            records.extend(hf_records)
        except Exception as exc:  # keep going if the other source is available
            print(f"  Hugging Face source failed: {exc}", file=sys.stderr)

    if not args.skip_github:
        try:
            if args.graykode_file:
                json_files = []
                for path in args.graykode_file:
                    try:
                        json_files.append(
                            (path, json.loads(path.read_text(encoding="utf-8-sig")))
                        )
                    except (OSError, UnicodeError, json.JSONDecodeError) as exc:
                        print(f"Skip local JSON {path}: {exc}")
            else:
                root = download_graykode(args.downloads)
                print(f"Scanning {root} ...")
                json_files = list(load_json_files(root))
            gray_records = extract_graykode(json_files)
            print(f"  Parsed {len(gray_records)} TOEIC question(s)")
            records.extend(gray_records)
        except Exception as exc:
            print(f"  graykode source failed: {exc}", file=sys.stderr)

    if not args.skip_mirror:
        try:
            if args.mirror_file:
                mirror_path = args.mirror_file
                mirror_value = json.loads(mirror_path.read_text(encoding="utf-8-sig"))
            else:
                mirror_path = download_mirror(args.downloads)
                mirror_value = json.loads(mirror_path.read_text(encoding="utf-8-sig"))
            mirror_records = extract_graykode(
                [(mirror_path, mirror_value)],
                MIRROR_PAGE,
                "tranvien98/fill_toeic",
            )
            print(f"  Parsed {len(mirror_records)} TOEIC question(s)")
            records.extend(mirror_records)
        except Exception as exc:
            print(f"  fill_toeic mirror failed: {exc}", file=sys.stderr)

    if not records:
        print(
            "No questions parsed. Check the network or pass local JSON files with "
            "--graykode-file / --mirror-file.",
            file=sys.stderr,
        )
        return 1

    total, invalid, duplicates, conflicts, per_source, answer_counts = build_csv(
        records,
        args.output,
        balance_answers=not args.no_balance_answers,
        seed=args.seed,
    )
    print()
    print("Source records:")
    for source, count in sorted(per_source.items()):
        print(f"  {source}: {count}")
    print(f"Invalid/skipped: {invalid}")
    print(f"Duplicates removed: {duplicates}")
    print(f"Conflicting duplicate questions dropped: {conflicts}")
    print(f"Written: {total} question(s)")
    print("Answer distribution: " + ", ".join(
        f"{letter}={answer_counts[letter]}" for letter in OPTION_LETTERS
    ))
    print(f"Options balanced: {'no' if args.no_balance_answers else 'yes'}")
    print(f"CSV: {args.output}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
