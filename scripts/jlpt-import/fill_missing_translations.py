#!/usr/bin/env python3
"""Fill missing Chinese translations in the JLPT importer cache via MyMemory.

The main importer tries Google Translate first and falls back to MyMemory. When
Google rate-limits the IP for a long period, this helper fills only the missing
entries with a single-threaded, low-rate MyMemory loop and updates the cache.
"""

from __future__ import annotations

import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import import_jlpt_n1 as core


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache-dir", type=Path, default=script_dir / "cache")
    parser.add_argument("--sleep", type=float, default=0.6)
    parser.add_argument("--limit", type=int, default=0)
    args = parser.parse_args()

    cache_path = args.cache_dir / "zh_cache.json"
    vocab_path = args.cache_dir / "vocab_n1.json"
    grammar_path = args.cache_dir / "grammar_n1.json"
    cache = core.load_translation_cache(cache_path)
    vocab = json.loads(vocab_path.read_text(encoding="utf-8"))
    grammar = json.loads(grammar_path.read_text(encoding="utf-8"))

    texts: dict[str, str] = {}
    for item in vocab:
        item_id = core.clean_text(item.get("id"))
        if not item_id:
            continue
        texts[item_id] = "; ".join(
            core.clean_text(value)
            for value in (item.get("meanings") or [])
            if core.clean_text(value)
        )
    for item in grammar:
        item_id = core.clean_text(item.get("id"))
        if not item_id:
            continue
        texts[item_id] = core.clean_text(item.get("meaning"))

    missing = [item_id for item_id, text in texts.items() if item_id not in cache and text]
    if args.limit:
        missing = missing[: args.limit]
    print(f"Missing translations: {len(missing)}", file=sys.stderr, flush=True)

    failures = 0
    batch_size = 20
    for start in range(0, len(missing), batch_size):
        batch = missing[start : start + batch_size]
        batch_texts = [texts[item_id][:240] for item_id in batch]
        try:
            translated_list = core.translate_google_dict(batch_texts)
            for item_id, translated in zip(batch, translated_list):
                cache[item_id] = core.dedupe_translation(translated)
            print(
                f"Progress {min(start + len(batch), len(missing))}/{len(missing)}",
                file=sys.stderr,
                flush=True,
            )
        except Exception as exc:
            print(f"Batch failed, falling back: {exc}", file=sys.stderr, flush=True)
            for item_id, text in zip(batch, batch_texts):
                try:
                    cache[item_id] = core.dedupe_translation(
                        core.translate_mymemory(text)
                    )
                except Exception as item_error:
                    failures += 1
                    print(
                        f"FAILED {item_id}: {item_error}",
                        file=sys.stderr,
                        flush=True,
                    )
        core.save_json(cache_path, cache)
        time.sleep(max(0.0, args.sleep))
        if failures >= 30:
            print("Too many failures; stopping to avoid quota exhaustion.", file=sys.stderr)
            break

    core.save_json(cache_path, cache)
    print(
        f"Done. cached={len(cache)} failures={failures}",
        file=sys.stderr,
        flush=True,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
