#!/usr/bin/env python3
"""Build a JobFlow M7 CSV from fe-siken.com old FE questions.

This follows the same question source and HTML selectors as
https://github.com/mzki/feserver. feserver enforces a minimum 5 second
interval between requests; this script defaults to the same interval.

Default range: years 13-20 (2001-2008), which are not covered by the
hiromu2001/ipa-kakomon bank (2009+).

The question copyright belongs to IPA / fe-siken.com. Use for personal study;
do not redistribute the generated data without checking the source terms.
"""

from __future__ import annotations

import argparse
import csv
import html
import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

USER_AGENT = "JobFlow-FE-Feserver-Importer/1.0 (personal study)"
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
LABELS = ("ア", "イ", "ウ", "エ")
LABEL_TO_LETTER = {"ア": "A", "イ": "B", "ウ": "C", "エ": "D"}


def fetch(url: str) -> tuple[str | None, bytes]:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return url, response.read()
    except urllib.error.HTTPError as exc:
        if exc.code == 404:
            return None, b""
        raise


def decode_page(data: bytes) -> str:
    for encoding in ("utf-8", "cp932"):
        try:
            text = data.decode(encoding)
            if text.count("�") < 5:
                return text
        except UnicodeDecodeError:
            continue
    return data.decode("utf-8", "replace")


def html_to_text(fragment: str, base_url: str) -> tuple[str, list[str]]:
    image_urls: list[str] = []

    def replace_image(match: re.Match[str]) -> str:
        src = match.group(1)
        if src.startswith("/"):
            src = "https://www.fe-siken.com" + src
        elif src.startswith("http"):
            pass
        else:
            src = base_url.rsplit("/", 1)[0] + "/" + src
        image_urls.append(src)
        return f"{{{{fig:{len(image_urls) - 1}}}}}"

    text = fragment or ""
    text = re.sub(r"<img[^>]+src=\"([^\"]+)\"[^>]*>", replace_image, text,
                  flags=re.IGNORECASE)
    text = re.sub(r"<rt[^>]*>.*?</rt>", "", text, flags=re.IGNORECASE | re.DOTALL)
    text = re.sub(r"<br\s*/?>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(r"</(?:p|div|li|tr|h[1-6]|pre)>", "\n", text, flags=re.IGNORECASE)
    text = re.sub(r"</(?:td|th)>", " | ", text, flags=re.IGNORECASE)
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text).replace(" ", " ")
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    text = "\n".join(line.rstrip() for line in text.split("\n"))
    text = re.sub(r"\n{3,}", "\n\n", text).strip()
    return text, image_urls


def parse_question(url: str, page: str) -> dict[str, str] | None:
    body_match = re.search(r'<div id="mondai">(.*?)</div>', page, re.DOTALL)
    if not body_match:
        return None
    body, body_images = html_to_text(body_match.group(1), url)

    choice_match = re.search(
        r'<ul class="selectList[^"]*">(.*?)</ul>', page, re.DOTALL
    )
    if not choice_match:
        return None
    choices: dict[str, str] = {}
    image_urls = list(body_images)
    for item in re.findall(r"<li>(.*?)</li>", choice_match.group(1), re.DOTALL):
        label_match = re.search(r"<button[^>]*>([アイウエ])</button>", item)
        text_match = re.search(r'<span id="select_[a-z]">(.*?)</span>', item, re.DOTALL)
        if not label_match or not text_match:
            return None
        text, images = html_to_text(text_match.group(1), url)
        # Re-index choice images after the body images.
        for image in images:
            text = text.replace("{{fig:0}}", f"{{{{fig:{len(image_urls)}}}}}", 1)
            image_urls.append(image)
        choices[label_match.group(1)] = text
    if set(choices) != set(LABELS):
        return None

    answer_match = re.search(r'<span id="answerChar">([アイウエ])</span>', page)
    if not answer_match:
        return None

    category_match = re.search(
        r"<h3>分類 :</h3>\s*<div>(.*?)</div>", page, re.DOTALL
    )
    category = ""
    if category_match:
        category, _ = html_to_text(category_match.group(1), url)
        category = category.replace(" &raquo; ", " > ").replace("»", ">").strip()

    return {
        "exam": "基本情報技術者",
        "question_text": body,
        "option_a": choices["ア"],
        "option_b": choices["イ"],
        "option_c": choices["ウ"],
        "option_d": choices["エ"],
        "answer": LABEL_TO_LETTER[answer_match.group(1)],
        "section": "基本情報技術者 午前（旧制度）",
        "year": "",
        "question_no": "",
        "category": category[:100],
        "explanation": "",
        "image_urls": json.dumps(image_urls, ensure_ascii=False) if image_urls else "",
        "source_url": url[:500],
        "external_id": "",
    }


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--min-year", type=int, default=13)
    parser.add_argument("--max-year", type=int, default=20)
    parser.add_argument("--min-no", type=int, default=1)
    parser.add_argument("--max-no", type=int, default=80)
    parser.add_argument("--season", choices=["haru", "aki", "all"], default="all")
    parser.add_argument("--interval", type=float, default=5.0)
    parser.add_argument("--max-questions", type=int, default=0)
    parser.add_argument(
        "--output",
        type=Path,
        default=script_dir / "output" / "feserver_question_bank.csv",
    )
    args = parser.parse_args()

    seasons = ["haru", "aki"] if args.season == "all" else [args.season]
    rows: list[dict[str, str]] = []
    last_request = 0.0

    for year in range(args.min_year, args.max_year + 1):
        for season in seasons:
            for number in range(args.min_no, args.max_no + 1):
                if args.max_questions and len(rows) >= args.max_questions:
                    break
                wait = args.interval - (time.time() - last_request)
                if wait > 0:
                    time.sleep(wait)
                last_request = time.time()
                url = f"https://www.fe-siken.com/kakomon/{year}_{season}/q{number}.html"
                try:
                    final_url, data = fetch(url)
                except Exception as exc:
                    print(f"  skip {url}: {exc}", file=sys.stderr)
                    continue
                if final_url is None:
                    continue
                record = parse_question(url, decode_page(data))
                if record is None:
                    continue
                record["year"] = f"h{year}{season}"
                record["question_no"] = str(number)
                record["external_id"] = f"feserver-h{year}{season}-{number:02d}"
                rows.append(record)
                print(f"  {record['external_id']} {record['category']}")
            if args.max_questions and len(rows) >= args.max_questions:
                break
        if args.max_questions and len(rows) >= args.max_questions:
            break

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
