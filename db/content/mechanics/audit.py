"""Аудит заполненности механик листа персонажа по публичному API сайта.

Обходит списки и карточки разделов (классы и архетипы с умениями, расы с умениями, черты,
предыстории, особенности классов, магические предметы, заклинания) и пишет:
  - <out>/entities.csv — по строке на запись: раздел, источник, url, есть ли mechanics, сколько эффектов;
  - <out>/summary.md — сводка «раздел × группа источников: всего / с механикой / с эффектами».

Ответы кэшируются в <cache> (повторный запуск не ходит в сеть; --refresh — заново).
Только чтение: POST на публичные ручки каталога, как это делает сайт.

    python -I audit.py --base https://5e14.ttg.club --cache <dir> --out <dir>
"""

import argparse
import csv
import hashlib
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

SECTIONS = ["classes", "races", "traits", "backgrounds", "options", "items/magic", "spells"]


class Api:
    def __init__(self, base: str, cache: Path, refresh: bool, delay: float):
        self.base = base.rstrip("/")
        self.delay = delay
        self.cache = cache
        self.refresh = refresh
        cache.mkdir(parents=True, exist_ok=True)

    def post(self, path: str, body: dict):
        key = hashlib.sha1((path + json.dumps(body, sort_keys=True)).encode()).hexdigest()
        file = self.cache / f"{key}.json"
        if file.exists() and not self.refresh:
            return json.loads(file.read_text(encoding="utf-8"))
        data = json.dumps(body).encode()
        for attempt in range(6):
            # сайт ограничивает частоту запросов (429): не чаще одного запроса в delay секунд
            time.sleep(self.delay)
            try:
                request = urllib.request.Request(
                    f"{self.base}/api/v1{urllib.parse.quote(path, safe='/')}", data=data, method="POST",
                    headers={"Content-Type": "application/json", "User-Agent": "ttg-mechanics-audit"})
                with urllib.request.urlopen(request, timeout=60) as response:
                    text = response.read().decode("utf-8")
                break
            except urllib.error.HTTPError as error:
                if error.code == 429 and attempt < 5:
                    time.sleep(60 * (attempt + 1))
                    continue
                print(f"! {path}: {error}", file=sys.stderr)
                return None
            except Exception as error:  # noqa: BLE001 — сеть: повторить с паузой
                if attempt == 5:
                    print(f"! {path}: {error}", file=sys.stderr)
                    return None
                time.sleep(5 * (attempt + 1))
        file.write_text(text, encoding="utf-8")
        return json.loads(text)


def source_of(item: dict) -> tuple[str, str]:
    source = item.get("source") or {}
    if isinstance(source, str):
        return source, "?"
    group = (source.get("group") or {}).get("shortName") or "?"
    return source.get("shortName") or "?", group


def name_of(item: dict) -> str:
    name = item.get("name")
    if isinstance(name, dict):
        return name.get("rus") or name.get("eng") or ""
    return name or ""


def has_value(value) -> bool:
    return value not in (None, {}, [])


def row(section, kind, parent_source, item, url):
    book, group = source_of(item)
    if book == "?":
        book, group = parent_source
    mechanics = item.get("mechanics")
    return {
        "section": section,
        "kind": kind,
        "source": book,
        "group": group,
        "url": url,
        "id": item.get("id"),
        "name": name_of(item),
        "level": item.get("level") or "",
        "mechanics": int(has_value(mechanics)),
        "mechanicsKeys": ",".join(sorted(k for k, v in (mechanics or {}).items() if has_value(v))),
        "effects": len(item.get("activeEffects") or (mechanics or {}).get("activeEffects") or []),
        "damage": int(has_value(item.get("damage"))) if kind == "spell" else "",
    }


def nested_rows(section, parent, detail, url):
    """Вложенные записи с механикой: умения классов/архетипов, умения рас."""
    rows = []
    seen = set()
    parent_source = source_of(detail)

    def walk(node, path):
        if isinstance(node, dict):
            if "mechanics" in node and node is not detail and "level" in node:
                key = ("feature", node.get("id"), node.get("archetypeFeature"))
                if key not in seen:
                    seen.add(key)
                    kind = "archetype-feature" if parent == "archetype" else "class-feature"
                    rows.append(row(section, kind, parent_source, node, url))
            elif "mechanics" in node and node is not detail:
                key = ("nested", node.get("id"), name_of(node))
                if key not in seen:
                    seen.add(key)
                    rows.append(row(section, f"{parent}-feature", parent_source, node, url))
            for value in node.values():
                walk(value, path)
        elif isinstance(node, list):
            for value in node:
                walk(value, path)

    walk(detail, "")
    return rows


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--refresh", action="store_true")
    parser.add_argument("--threads", type=int, default=1)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, args.refresh, args.delay)
    args.out.mkdir(parents=True, exist_ok=True)

    jobs = []  # (section, kind, url)
    for section in SECTIONS:
        items = api.post(f"/{section}", {"page": 0, "size": 5000}) or []
        print(f"{section}: {len(items)}", file=sys.stderr)
        for item in items:
            kind = {"classes": "class", "races": "race", "traits": "feat", "backgrounds": "background",
                    "options": "option", "items/magic": "magic-item", "spells": "spell"}[section]
            jobs.append((section, kind, item["url"]))
            # разновидности рас приходят в списке
            for sub in item.get("subraces") or []:
                if sub.get("url"):
                    jobs.append((section, "subrace", sub["url"]))

    def fetch(job):
        section, kind, url = job
        return job, api.post(url, {})

    rows = []
    archetype_jobs = []
    with ThreadPoolExecutor(args.threads) as pool:
        for (section, kind, url), detail in pool.map(fetch, jobs):
            if not detail:
                continue
            rows.append(row(section, kind, ("?", "?"), detail, url))
            if kind == "class":
                for archetype in detail.get("archetypes") or []:
                    archetype_jobs.append((section, "archetype", archetype["url"]))
                rows.extend(nested_rows(section, "class", detail, url))
            elif kind in ("race", "subrace"):
                rows.extend(nested_rows(section, kind, detail, url))
        for (section, kind, url), detail in pool.map(fetch, archetype_jobs):
            if not detail:
                continue
            rows.append(row(section, kind, ("?", "?"), detail, url))
            rows.extend(r for r in nested_rows(section, "archetype", detail, url) if r["kind"] == "archetype-feature")

    with (args.out / "entities.csv").open("w", newline="", encoding="utf-8-sig") as file:
        writer = csv.DictWriter(file, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)

    summary = defaultdict(lambda: [0, 0, 0, 0])
    for r in rows:
        cell = summary[(r["kind"], r["group"])]
        cell[0] += 1
        cell[1] += r["mechanics"]
        cell[2] += 1 if r["effects"] else 0
        cell[3] += r["damage"] or 0
    lines = ["| Вид | Группа источников | Всего | С механикой | С эффектами | С уроном |", "|---|---|---|---|---|---|"]
    for (kind, group), (total, mech, eff, dmg) in sorted(summary.items()):
        lines.append(f"| {kind} | {group} | {total} | {mech} | {eff} | {dmg if kind == 'spell' else ''} |")
    (args.out / "summary.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
