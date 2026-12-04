#!/usr/bin/env python3
"""Build a JobFlow M7 JLPT N1 CSV question bank from OpenJLPT.

Data source:
  https://github.com/evanclan/OpenJLPT (CC BY-SA 4.0)

Question types generated deterministically:
  - 漢字読み: word -> correct reading
  - 表記: example sentence with the reading in brackets -> correct kanji
  - 文脈規定: example sentence with a blank -> correct word
  - 文法形式の判断: grammar example with the pattern blanked -> correct pattern

Optional:
  - AI-generated 文の組み立て questions when an OpenAI-compatible API is configured.
  - Chinese explanations via the public Google Translate web endpoint; if that
    fails, the English gloss is kept with an [EN] marker.

The script only parses downloaded JSON; it never executes downloaded code.
OpenJLPT is CC BY-SA 4.0; generated CSV files that include OpenJLPT-derived
content should retain attribution and the same license when redistributed.
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import html
import json
import os
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path
from typing import Any, Iterable

OPENJLPT_COMMIT = "0d1d3410bec90bd4098a7c72de820543cb4f707c"
OPENJLPT_REPO = "https://github.com/evanclan/OpenJLPT"
OPENJLPT_LICENSE = "CC BY-SA 4.0"
RAW_BASE = f"https://raw.githubusercontent.com/evanclan/OpenJLPT/{OPENJLPT_COMMIT}/data/json"
VOCAB_URL = f"{RAW_BASE}/vocab/n1.json"
GRAMMAR_URL = f"{RAW_BASE}/grammar/n1.json"
SOURCE_URL = OPENJLPT_REPO
TRANSLATE_URL = "https://translate.googleapis.com/translate_a/single"
USER_AGENT = "JobFlow-JLPT-Importer/1.0 (local study tool)"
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
    "image_urls",
    "source_url",
    "external_id",
    "passage_key",
    "passage_text",
    "passage_image_urls",
]
LETTERS = ("A", "B", "C", "D")
KANJI_RE = re.compile(r"[一-鿿]")
CJK_RE = re.compile(r"[㐀-鿿]")
STOPWORDS = {
    "a",
    "an",
    "and",
    "be",
    "by",
    "for",
    "from",
    "in",
    "is",
    "it",
    "of",
    "on",
    "one",
    "or",
    "that",
    "the",
    "this",
    "to",
    "with",
}
FUNCTION_POS = {
    "aux",
    "aux-adj",
    "aux-v",
    "conj",
    "cop",
    "ctr",
    "int",
    "part",
    "pn",
    "pref",
    "prt",
    "suf",
}
SECTIONS = ("漢字読み", "表記", "文脈規定", "文法形式の判断", "文の組み立て")


def log(message: str) -> None:
    print(message, file=sys.stderr, flush=True)


def clean_text(value: Any) -> str:
    text = str(value or "").replace("　", " ")
    text = re.sub(r"<[^>]+>", "", text)
    text = re.sub(r"\s+", " ", text)
    return text.strip()


def contains_kanji(text: str) -> bool:
    return bool(KANJI_RE.search(text or ""))


def contains_chinese(text: str) -> bool:
    return bool(CJK_RE.search(text or ""))


def dedupe_translation(text: str) -> str:
    parts = [part.strip() for part in re.split(r"[;；]", text) if part.strip()]
    seen: set[str] = set()
    unique: list[str] = []
    for part in parts:
        key = re.sub(r"\s+", "", part)
        if key and key not in seen:
            seen.add(key)
            unique.append(part)
    return "；".join(unique) if unique else text.strip()


def stable_rng(key: str, seed: int) -> random.Random:
    digest = hashlib.sha256(f"{seed}:{key}".encode("utf-8")).hexdigest()
    return random.Random(int(digest[:16], 16))


def pos_tags(item: dict[str, Any]) -> tuple[str, ...]:
    value = item.get("pos") or []
    if isinstance(value, list):
        return tuple(str(part) for part in value)
    return (str(value),)


def is_content_word(item: dict[str, Any]) -> bool:
    tags = set(pos_tags(item))
    return bool(tags) and not tags.issubset(FUNCTION_POS)


def pos_overlap(left: tuple[str, ...], right: tuple[str, ...]) -> int:
    return len(set(left) & set(right))


def meaning_tokens(item: dict[str, Any]) -> set[str]:
    text = " ".join(str(value) for value in (item.get("meanings") or []))
    tokens = re.findall(r"[a-z][a-z'-]+", text.lower())
    return {token for token in tokens if len(token) > 1 and token not in STOPWORDS}


def candidate_score(
    mode: str,
    target_item: dict[str, Any],
    candidate_item: dict[str, Any],
    target_word: str,
    target_tokens: set[str] | None = None,
    candidate_tokens: set[str] | None = None,
) -> tuple[int, int, int, int, str]:
    candidate_word = clean_text(candidate_item.get("word"))
    target_kanji = set(KANJI_RE.findall(target_word))
    candidate_kanji = set(KANJI_RE.findall(candidate_word))
    kanji_overlap = len(target_kanji & candidate_kanji)
    if target_tokens is None:
        target_tokens = meaning_tokens(target_item)
    if candidate_tokens is None:
        candidate_tokens = meaning_tokens(candidate_item)
    meaning_overlap = len(target_tokens & candidate_tokens)
    structural_overlap = pos_overlap(
        pos_tags(target_item), pos_tags(candidate_item)
    )
    if mode == "hyoki":
        return (
            -kanji_overlap,
            -meaning_overlap,
            -structural_overlap,
            abs(len(candidate_word) - len(target_word)),
            candidate_word,
        )
    return (
        -meaning_overlap,
        -structural_overlap,
        abs(len(candidate_word) - len(target_word)),
        -kanji_overlap,
        candidate_word,
    )


def http_get(url: str, timeout: int = 90) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            length = int(response.headers.get("Content-Length") or 0)
            if length > MAX_JSON_BYTES:
                raise RuntimeError(f"Response too large for {url}")
            return response.read(MAX_JSON_BYTES + 1)
    except urllib.error.HTTPError as exc:
        raise RuntimeError(f"HTTP {exc.code} for {url}") from exc
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Cannot download {url}: {exc.reason}") from exc


def load_source(path: Path | None, url: str, cache_dir: Path, name: str) -> list[dict[str, Any]]:
    if path is not None:
        raw = path.read_bytes()
    else:
        cache_file = cache_dir / name
        if cache_file.exists():
            log(f"Using cached {cache_file}")
            raw = cache_file.read_bytes()
        else:
            log(f"Downloading {url}")
            raw = http_get(url)
            cache_file.parent.mkdir(parents=True, exist_ok=True)
            cache_file.write_bytes(raw)
    if len(raw) > MAX_JSON_BYTES:
        raise RuntimeError(f"{name} is unexpectedly large")
    data = json.loads(raw.decode("utf-8"))
    if not isinstance(data, list):
        raise RuntimeError(f"{name} is not a JSON array")
    return data


def load_translation_cache(path: Path) -> dict[str, str]:
    if not path.exists():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return {}
    return data if isinstance(data, dict) else {}


def save_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")


def translate_google(text: str, attempts: int = 2) -> str:
    query = urllib.parse.urlencode(
        {"client": "gtx", "sl": "en", "tl": "zh-CN", "dt": "t", "q": text}
    )
    request = urllib.request.Request(
        f"{TRANSLATE_URL}?{query}", headers={"User-Agent": USER_AGENT}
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
            ).strip()
            if translated and contains_chinese(translated):
                return translated
            raise RuntimeError("empty or non-Chinese translation")
        except Exception as exc:  # network, rate limit, malformed response
            last_error = exc
            if attempt < attempts:
                time.sleep(attempt)
    raise RuntimeError(f"google translation failed: {last_error}")


def translate_google_dict(texts: list[str]) -> list[str]:
    """Batch endpoint used by the browser dictionary; supports repeated q params."""
    params: list[tuple[str, str]] = [
        ("client", "dict-chrome-ex"),
        ("sl", "en"),
        ("tl", "zh-CN"),
    ]
    params.extend(("q", text) for text in texts)
    request = urllib.request.Request(
        "https://clients5.google.com/translate_a/t?" + urllib.parse.urlencode(params),
        headers={"User-Agent": USER_AGENT},
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        payload = json.loads(response.read().decode("utf-8"))
    if isinstance(payload, str):
        payload = [payload]
    if not isinstance(payload, list) or len(payload) != len(texts):
        raise RuntimeError("unexpected dict translation payload")
    result = [html.unescape(str(value)).strip() for value in payload]
    if not all(value and contains_chinese(value) for value in result):
        raise RuntimeError("empty or non-Chinese dict translation")
    return result


def translate_mymemory(text: str, attempts: int = 2) -> str:
    query = urllib.parse.urlencode({"q": text, "langpair": "en|zh-CN"})
    request = urllib.request.Request(
        f"https://api.mymemory.translated.net/get?{query}",
        headers={"User-Agent": USER_AGENT},
    )
    last_error: Exception | None = None
    for attempt in range(1, attempts + 1):
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                payload = json.loads(response.read().decode("utf-8"))
            translated = html.unescape(
                str((payload.get("responseData") or {}).get("translatedText") or "")
            ).strip()
            if "MYMEMORY WARNING" in translated.upper():
                raise RuntimeError("mymemory quota exhausted")
            if translated and contains_chinese(translated):
                return translated
            raise RuntimeError("empty or non-Chinese translation")
        except Exception as exc:
            last_error = exc
            if attempt < attempts:
                time.sleep(attempt)
    raise RuntimeError(f"mymemory translation failed: {last_error}")


def translate_text(text: str) -> str:
    errors: list[str] = []
    try:
        return translate_google(text)
    except Exception as exc:
        errors.append(f"google: {exc}")
    try:
        return translate_google_dict([text])[0]
    except Exception as exc:
        errors.append(f"google-dict: {exc}")
    try:
        return translate_mymemory(text)
    except Exception as exc:
        errors.append(f"mymemory: {exc}")
    raise RuntimeError("; ".join(errors))


def translate_many(
    texts: dict[str, str],
    cache: dict[str, str],
    workers: int,
    sleep_seconds: float,
) -> tuple[dict[str, str], int]:
    """Translate unique texts, reusing the cache. Returns (cache, failure count)."""
    pending = {key: value for key, value in texts.items() if key not in cache and value.strip()}
    if not pending:
        return cache, 0
    failures = 0
    completed = 0
    started = time.time()

    def work(item: tuple[str, str]) -> tuple[str, str | None]:
        key, text = item
        if sleep_seconds:
            time.sleep(sleep_seconds)
        try:
            return key, translate_text(text)
        except Exception as exc:
            log(f"Translation failed for {key}: {exc}")
            return key, None

    with ThreadPoolExecutor(max_workers=max(1, workers)) as executor:
        futures = [executor.submit(work, item) for item in pending.items()]
        for future in as_completed(futures):
            key, value = future.result()
            completed += 1
            if value:
                cache[key] = dedupe_translation(value)
            else:
                failures += 1
            if completed % 100 == 0:
                save_json(CACHE_DIR / "zh_cache.json", cache)
                log(f"Translated {completed}/{len(pending)} ({(time.time() - started):.0f}s)")
    save_json(CACHE_DIR / "zh_cache.json", cache)
    return cache, failures


def choose_options(
    correct: str,
    candidates: Iterable[str],
    key: str,
    seed: int,
) -> tuple[list[str], str] | None:
    correct = clean_text(correct)
    if not correct:
        return None
    pool: list[str] = []
    seen = {correct}
    for value in candidates:
        value = clean_text(value)
        if not value or value in seen:
            continue
        seen.add(value)
        pool.append(value)
    if len(pool) < 3:
        return None
    rng = stable_rng(key, seed)
    rng.shuffle(pool)
    options = [correct] + pool[:3]
    rng.shuffle(options)
    answer = LETTERS[options.index(correct)]
    return options, answer


def japanese_examples(item: dict[str, Any], word: str, max_examples: int = 2) -> list[tuple[int, str]]:
    examples = item.get("examples") or []
    result: list[tuple[int, str]] = []
    for index, example in enumerate(examples):
        sentence = clean_text((example or {}).get("ja"))
        if not sentence or len(sentence) > 160:
            continue
        if word not in sentence:
            continue
        if sentence.count(word) != 1:
            continue
        result.append((index, sentence))
        if len(result) >= max_examples:
            break
    return result


def vocab_question_rows(
    vocab: list[dict[str, Any]],
    meanings_zh: dict[str, str],
    seed: int,
    limit: int,
    distractor_mode: str,
) -> tuple[list[dict[str, str]], dict[str, int]]:
    rows: list[dict[str, str]] = []
    skipped: dict[str, int] = {}
    word_pool = [item for item in vocab if is_content_word(item)]
    token_cache = {
        clean_text(item.get("id")): meaning_tokens(item) for item in vocab
    }

    for index, item in enumerate(vocab):
        if limit and index >= limit:
            break
        word = clean_text(item.get("word"))
        reading = clean_text(item.get("reading"))
        meaning = meanings_zh.get(clean_text(item.get("id"))) or ""
        if not meaning:
            english = "; ".join(
                clean_text(value)
                for value in (item.get("meanings") or [])
                if clean_text(value)
            )
            meaning = f"[EN] {english}" if english else ""
        target_tokens = token_cache.get(clean_text(item.get("id")), set())
        if not word or not reading:
            skipped["missing_word_or_reading"] = skipped.get("missing_word_or_reading", 0) + 1
            continue

        # 漢字読み
        if contains_kanji(word):
            candidates = [
                clean_text(other.get("reading"))
                for other in vocab
                if other is not item
                and contains_kanji(clean_text(other.get("word")))
                and clean_text(other.get("reading")) != reading
            ]
            # Prefer readings of similar length.
            candidates.sort(key=lambda value: (abs(len(value) - len(reading)), value))
            chosen = choose_options(
                reading, candidates[:12], f"yomi:{item.get('id')}", seed
            )
            if chosen:
                options, answer = chosen
                rows.append(
                    make_row(
                        question=f"「{word}」の読み方として最も適切なものはどれか。",
                        options=options,
                        answer=answer,
                        section="漢字読み",
                        category="文字・語彙",
                        explanation=(
                            f"「{word}」的读音是「{reading}」。"
                            + (f"中文释义：{meaning}。" if meaning else "")
                        ),
                        external_id=f"jlpt-n1-vocab-{item.get('id')}-yomi",
                    )
                )
            else:
                skipped["yomi_options"] = skipped.get("yomi_options", 0) + 1

        # 表記 and 文脈規定 need a sentence containing the word exactly once.
        if len(word) < 2 or not contains_kanji(word):
            continue
        for example_index, sentence in japanese_examples(item, word, max_examples=2):
            # 表記
            bracket_sentence = sentence.replace(word, f"〔{reading}〕", 1)
            candidate_items = [
                other
                for other in word_pool
                if other is not item
                and len(clean_text(other.get("word"))) >= 2
                and clean_text(other.get("word"))
                and clean_text(other.get("word")) not in sentence
                and clean_text(other.get("reading")) != reading
            ]
            if distractor_mode == "strict":
                candidate_items = [
                    other
                    for other in candidate_items
                    if (
                        set(KANJI_RE.findall(word))
                        & set(KANJI_RE.findall(clean_text(other.get("word"))))
                    )
                    or (
                        target_tokens
                        & token_cache.get(clean_text(other.get("id")), set())
                    )
                ]
            candidate_items.sort(
                key=lambda other: candidate_score(
                    "hyoki",
                    item,
                    other,
                    word,
                    target_tokens,
                    token_cache.get(clean_text(other.get("id"))),
                )
            )
            candidates = [clean_text(other.get("word")) for other in candidate_items[:12]]
            chosen = choose_options(
                word, candidates, f"hyoki:{item.get('id')}:{example_index}", seed
            )
            if chosen:
                options, answer = chosen
                rows.append(
                    make_row(
                        question=(
                            "次の文の〔　〕内のひらがなを漢字で書くとき、"
                            "最も適切なものはどれか。\n" + bracket_sentence
                        ),
                        options=options,
                        answer=answer,
                        section="表記",
                        category="文字・語彙",
                        explanation=(
                            f"句中应写作「{word}」（读音：{reading}）。"
                            + (f"中文释义：{meaning}。" if meaning else "")
                        ),
                        external_id=f"jlpt-n1-vocab-{item.get('id')}-hyoki-{example_index}",
                    )
                )
            else:
                skipped["hyoki_options"] = skipped.get("hyoki_options", 0) + 1

            # 文脈規定
            blanked = sentence.replace(word, "（　）", 1)
            candidate_items = [
                other
                for other in word_pool
                if other is not item
                and len(clean_text(other.get("word"))) >= 2
                and clean_text(other.get("word"))
                and clean_text(other.get("word")) not in sentence
                and clean_text(other.get("reading")) != reading
            ]
            if distractor_mode == "strict":
                candidate_items = [
                    other
                    for other in candidate_items
                    if (
                        target_tokens
                        & token_cache.get(clean_text(other.get("id")), set())
                    )
                ]
            candidate_items.sort(
                key=lambda other: candidate_score(
                    "context",
                    item,
                    other,
                    word,
                    target_tokens,
                    token_cache.get(clean_text(other.get("id"))),
                )
            )
            candidates = [clean_text(other.get("word")) for other in candidate_items[:12]]
            chosen = choose_options(
                word, candidates, f"context:{item.get('id')}:{example_index}", seed
            )
            if chosen:
                options, answer = chosen
                rows.append(
                    make_row(
                        question=(
                            "次の文の（　）に入れるのに最も適切なものはどれか。\n"
                            + blanked
                        ),
                        options=options,
                        answer=answer,
                        section="文脈規定",
                        category="文字・語彙",
                        explanation=(
                            f"根据句意，应填入「{word}」（读音：{reading}）。"
                            + (f"中文释义：{meaning}。" if meaning else "")
                        ),
                        external_id=(
                            f"jlpt-n1-vocab-{item.get('id')}-context-{example_index}"
                        ),
                    )
                )
            else:
                skipped["context_options"] = skipped.get("context_options", 0) + 1

    return rows, skipped


def pattern_variants(pattern: str) -> list[str]:
    value = clean_text(pattern).replace("〜", "").replace("～", "")
    value = re.sub(r"（[^）]*）", "", value)
    value = re.sub(r"\([^)]*\)", "", value)
    return [part.strip() for part in re.split(r"[/／]", value) if part.strip()]


def display_pattern(variant: str) -> str:
    return f"〜{variant}"


def grammar_question_rows(
    grammar: list[dict[str, Any]],
    meanings_zh: dict[str, str],
    seed: int,
    limit: int,
) -> tuple[list[dict[str, str]], dict[str, int]]:
    rows: list[dict[str, str]] = []
    skipped: dict[str, int] = {}
    all_patterns: list[tuple[str, tuple[str, ...], str]] = []
    for item in grammar:
        variants = pattern_variants(item.get("pattern") or "")
        if variants:
            all_patterns.append(
                (
                    variants[0],
                    tuple(item.get("tags") or []),
                    clean_text(item.get("id")),
                )
            )
    tags_by_display = {
        display_pattern(variant): tags for variant, tags, _ in all_patterns
    }

    for index, item in enumerate(grammar):
        if limit and index >= limit:
            break
        pattern = clean_text(item.get("pattern"))
        variants = pattern_variants(pattern)
        if not variants:
            skipped["grammar_pattern"] = skipped.get("grammar_pattern", 0) + 1
            continue
        meaning = meanings_zh.get(clean_text(item.get("id"))) or ""
        if not meaning:
            meaning = clean_text(item.get("meaning"))
            if meaning:
                meaning = f"[EN] {meaning}"
        tags = tuple(item.get("tags") or [])
        examples = item.get("examples") or []
        for example_index, example in enumerate(examples):
            sentence = clean_text((example or {}).get("ja"))
            if not sentence or len(sentence) > 160:
                continue
            matched = next((variant for variant in sorted(variants, key=len, reverse=True)
                            if variant in sentence), None)
            if not matched:
                continue
            blanked = sentence.replace(matched, "（　）", 1)
            correct = display_pattern(matched)
            candidates: list[str] = []
            for other_variant, _, other_id in all_patterns:
                if other_id == clean_text(item.get("id")):
                    continue
                if other_variant in variants or other_variant in sentence:
                    continue
                candidates.append(display_pattern(other_variant))
            candidates.sort(
                key=lambda value: (
                    -pos_overlap(tags, tags_by_display.get(value, ())),
                    abs(len(value) - len(correct)),
                    value,
                )
            )
            chosen = choose_options(
                correct, candidates, f"grammar:{item.get('id')}:{example_index}", seed
            )
            if not chosen:
                skipped["grammar_options"] = skipped.get("grammar_options", 0) + 1
                continue
            options, answer = chosen
            rows.append(
                make_row(
                    question=(
                        "次の文の（　）に入れるのに最も適切なものはどれか。\n" + blanked
                    ),
                    options=options,
                    answer=answer,
                    section="文法形式の判断",
                    category="文法",
                    explanation=f"此处应使用「{correct}」。" + (
                        f"中文释义：{meaning}。" if meaning else ""
                    ),
                    external_id=f"jlpt-n1-grammar-{item.get('id')}-form-{example_index}",
                )
            )
    return rows, skipped


def make_row(
    question: str,
    options: list[str],
    answer: str,
    section: str,
    category: str,
    explanation: str,
    external_id: str,
) -> dict[str, str]:
    return {
        "exam": "JLPT N1",
        "question_text": question.strip(),
        "option_a": options[0],
        "option_b": options[1],
        "option_c": options[2],
        "option_d": options[3],
        "answer": answer,
        "section": section,
        "year": "",
        "question_no": "",
        "category": category,
        "explanation": clean_text(explanation),
        "image_urls": "",
        "source_url": SOURCE_URL,
        "external_id": external_id,
        "passage_key": "",
        "passage_text": "",
        "passage_image_urls": "",
    }


def validate_rows(rows: list[dict[str, str]]) -> tuple[list[dict[str, str]], dict[str, int]]:
    valid: list[dict[str, str]] = []
    skipped: dict[str, int] = {}
    seen_text: set[str] = set()
    seen_external: set[str] = set()
    for row in rows:
        options = [row[f"option_{letter.lower()}"] for letter in LETTERS]
        if any(not option.strip() for option in options):
            skipped["empty_option"] = skipped.get("empty_option", 0) + 1
            continue
        if len(set(options)) != 4:
            skipped["duplicate_option"] = skipped.get("duplicate_option", 0) + 1
            continue
        if row["answer"] not in LETTERS:
            skipped["invalid_answer"] = skipped.get("invalid_answer", 0) + 1
            continue
        key = row["question_text"]
        if key in seen_text:
            skipped["duplicate_stem"] = skipped.get("duplicate_stem", 0) + 1
            continue
        if row["external_id"] in seen_external:
            skipped["duplicate_external_id"] = skipped.get("duplicate_external_id", 0) + 1
            continue
        seen_text.add(key)
        seen_external.add(row["external_id"])
        valid.append(row)
    return valid, skipped


def ai_config(args: argparse.Namespace) -> tuple[str, str, str] | None:
    base_url = args.ai_base_url or os.environ.get("JLPT_AI_BASE_URL") or os.environ.get(
        "OPENAI_BASE_URL"
    )
    api_key = args.ai_api_key or os.environ.get("JLPT_AI_API_KEY") or os.environ.get(
        "OPENAI_API_KEY"
    )
    model = args.ai_model or os.environ.get("JLPT_AI_MODEL") or os.environ.get(
        "OPENAI_MODEL"
    )
    if not base_url or not api_key or not model:
        return None
    return base_url.rstrip("/"), api_key, model


def ai_chat(
    base_url: str,
    api_key: str,
    model: str,
    prompt: str,
    timeout: int = 120,
) -> str:
    payload = json.dumps(
        {
            "model": model,
            "messages": [
                {
                    "role": "system",
                    "content": "You create Japanese JLPT N1 multiple-choice questions. Return JSON only.",
                },
                {"role": "user", "content": prompt},
            ],
            "temperature": 0.2,
        },
        ensure_ascii=False,
    ).encode("utf-8")
    request = urllib.request.Request(
        f"{base_url}/chat/completions",
        data=payload,
        method="POST",
        headers={
            "Content-Type": "application/json",
            "Authorization": f"Bearer {api_key}",
            "User-Agent": USER_AGENT,
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        data = json.loads(response.read().decode("utf-8"))
    return data["choices"][0]["message"]["content"]


def extract_json(text: str) -> Any:
    start = text.find("{")
    end = text.rfind("}")
    if start < 0 or end <= start:
        raise ValueError("AI response has no JSON object")
    return json.loads(text[start : end + 1])


def ai_composition_rows(
    grammar: list[dict[str, Any]],
    config: tuple[str, str, str],
    cache_path: Path,
    limit: int,
    sleep_seconds: float,
) -> tuple[list[dict[str, str]], int]:
    cache: dict[str, dict[str, str]] = {}
    if cache_path.exists():
        try:
            loaded = json.loads(cache_path.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                cache = loaded
        except (OSError, json.JSONDecodeError):
            cache = {}
    base_url, api_key, model = config
    rows: list[dict[str, str]] = []
    failures = 0
    for index, item in enumerate(grammar):
        if limit and index >= limit:
            break
        grammar_id = clean_text(item.get("id"))
        if not grammar_id:
            continue
        cached = cache.get(grammar_id)
        if cached:
            rows.append(cached_to_row(cached, grammar_id))
            continue
        examples = "\n".join(
            f"- {clean_text((example or {}).get('ja'))}"
            for example in (item.get("examples") or [])[:3]
        )
        prompt = f"""JLPT N1の文法項目について、文の組み立て問題を1問作成してください。
文法: {clean_text(item.get('pattern'))}
意味: {clean_text(item.get('meaning'))}
接続: {clean_text(item.get('formation'))}
例文:
{examples}

条件:
- 日本語のN1レベルの自然な文を4つのまとまりに分け、正しい順序を選ぶ問題にしてください。
- question_text に4つのまとまりを「ア」「イ」「ウ」「エ」として提示してください。
- options は4つの順序文字列（例: 「ア→イ→ウ→エ」）で、重複しないようにしてください。
- answer は A/B/C/D のいずれかです。
- explanation_zh は簡潔な中国語の解説です。
- JSONのみを出力: {{"question_text":"...","options":["...","...","...","..."],"answer":"A","explanation_zh":"..."}}"""
        try:
            if sleep_seconds:
                time.sleep(sleep_seconds)
            content = ai_chat(base_url, api_key, model, prompt)
            data = extract_json(content)
            options = [clean_text(value) for value in data.get("options", [])]
            answer = clean_text(data.get("answer")).upper()
            question = clean_text(data.get("question_text"))
            explanation = clean_text(data.get("explanation_zh"))
            if len(options) != 4 or len(set(options)) != 4 or answer not in LETTERS:
                raise ValueError("invalid AI question")
            if not question or not explanation:
                raise ValueError("empty AI question or explanation")
            cached = {
                "question_text": question,
                "options": options,
                "answer": answer,
                "explanation_zh": explanation,
            }
            cache[grammar_id] = cached
            save_json(cache_path, cache)
            rows.append(cached_to_row(cached, grammar_id))
            log(f"AI composition generated: {grammar_id}")
        except Exception as exc:
            failures += 1
            log(f"AI composition failed for {grammar_id}: {exc}")
    return rows, failures


def cached_to_row(cached: dict[str, Any], grammar_id: str) -> dict[str, str]:
    options = [clean_text(value) for value in cached["options"]]
    return make_row(
        question=clean_text(cached["question_text"]),
        options=options,
        answer=clean_text(cached["answer"]).upper(),
        section="文の組み立て",
        category="文法",
        explanation=clean_text(cached["explanation_zh"]),
        external_id=f"jlpt-n1-grammar-{grammar_id}-composition",
    )


def write_csv(path: Path, rows: list[dict[str, str]]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=CSV_HEADER)
        writer.writeheader()
        for row in rows:
            writer.writerow(row)


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--vocab-file", type=Path)
    parser.add_argument("--grammar-file", type=Path)
    parser.add_argument("--output", type=Path, default=script_dir / "output" / "jlpt_n1_question_bank.csv")
    parser.add_argument("--cache-dir", type=Path, default=script_dir / "cache")
    parser.add_argument("--limit-vocab", type=int, default=0, help="0 = all vocab")
    parser.add_argument("--limit-grammar", type=int, default=0, help="0 = all grammar")
    parser.add_argument(
        "--distractor-mode",
        choices=("strict", "balanced"),
        default="strict",
        help="strict requires semantic/same-kanji distractors; balanced fills with same POS",
    )
    parser.add_argument("--skip-translate", action="store_true", help="Keep English glosses")
    parser.add_argument("--skip-ai", action="store_true", help="Skip AI composition questions")
    parser.add_argument("--translate-workers", type=int, default=4)
    parser.add_argument("--translate-sleep", type=float, default=0.0)
    parser.add_argument("--ai-base-url")
    parser.add_argument("--ai-api-key")
    parser.add_argument("--ai-model")
    parser.add_argument("--ai-sleep", type=float, default=0.5)
    parser.add_argument("--seed", type=int, default=20261201)
    args = parser.parse_args()

    global CACHE_DIR
    CACHE_DIR = args.cache_dir
    CACHE_DIR.mkdir(parents=True, exist_ok=True)

    vocab = load_source(args.vocab_file, VOCAB_URL, CACHE_DIR, "vocab_n1.json")
    grammar = load_source(args.grammar_file, GRAMMAR_URL, CACHE_DIR, "grammar_n1.json")
    log(f"Loaded vocab={len(vocab)}, grammar={len(grammar)}")

    translation_cache = load_translation_cache(CACHE_DIR / "zh_cache.json")
    meanings_zh: dict[str, str] = {}
    if args.skip_translate:
        log("Translation disabled; explanations will keep English glosses.")
    else:
        vocab_for_translation = vocab[: args.limit_vocab] if args.limit_vocab else vocab
        grammar_for_translation = (
            grammar[: args.limit_grammar] if args.limit_grammar else grammar
        )
        vocab_texts = {
            clean_text(item.get("id")): "; ".join(
                clean_text(value) for value in (item.get("meanings") or []) if clean_text(value)
            )
            for item in vocab_for_translation
            if clean_text(item.get("id"))
        }
        grammar_texts = {
            clean_text(item.get("id")): clean_text(item.get("meaning"))
            for item in grammar_for_translation
            if clean_text(item.get("id")) and clean_text(item.get("meaning"))
        }
        all_texts = {**vocab_texts, **grammar_texts}
        translation_cache, failures = translate_many(
            all_texts,
            translation_cache,
            args.translate_workers,
            args.translate_sleep,
        )
        meanings_zh = {
            key: dedupe_translation(translation_cache[key])
            for key in all_texts
            if key in translation_cache
        }
        log(f"Translations ready: {len(meanings_zh)}/{len(all_texts)}, failures={failures}")

    vocab_rows, vocab_skipped = vocab_question_rows(
        vocab, meanings_zh, args.seed, args.limit_vocab, args.distractor_mode
    )
    grammar_rows, grammar_skipped = grammar_question_rows(
        grammar, meanings_zh, args.seed, args.limit_grammar
    )
    rows = vocab_rows + grammar_rows

    config = ai_config(args)
    if args.skip_ai:
        log("AI composition disabled.")
    elif config is None:
        log("AI composition skipped: set JLPT_AI_BASE_URL / JLPT_AI_API_KEY / JLPT_AI_MODEL.")
    else:
        ai_rows, ai_failures = ai_composition_rows(
            grammar,
            config,
            CACHE_DIR / "ai_grammar.json",
            args.limit_grammar,
            args.ai_sleep,
        )
        rows.extend(ai_rows)
        log(f"AI composition rows={len(ai_rows)}, failures={ai_failures}")

    valid_rows, validation_skipped = validate_rows(rows)
    counts: dict[str, int] = {}
    for row in valid_rows:
        counts[row["section"]] = counts.get(row["section"], 0) + 1
    for section in SECTIONS:
        if section in counts:
            valid_rows_for_section = [row for row in valid_rows if row["section"] == section]
            for number, row in enumerate(valid_rows_for_section, start=1):
                row["question_no"] = str(number)

    write_csv(args.output, valid_rows)
    log(f"Wrote {len(valid_rows)} rows to {args.output}")
    log("Section counts: " + json.dumps(counts, ensure_ascii=False))
    log("Vocab skipped: " + json.dumps(vocab_skipped, ensure_ascii=False))
    log("Grammar skipped: " + json.dumps(grammar_skipped, ensure_ascii=False))
    log("Validation skipped: " + json.dumps(validation_skipped, ensure_ascii=False))
    log(
        f"Attribution: {OPENJLPT_REPO} ({OPENJLPT_LICENSE}); "
        "derived CSV should keep attribution and share-alike when redistributed."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
