"""Привязка включаемых эффектов рас (партия 11, 0065) к счётчикам партии 14 (0068): включение
эффекта тратит использование особенности.

Эффекты партии 11 уже залиты, а MechanicsDataChange пишет эффекты только в пустую колонку,
поэтому привязка — отдельный SQL changeset. Он меняет строку, только если её active_effects
всё ещё в точности такие, как залила партия 11 (правки из мастерской не трогаются); откат
возвращает прежнее значение там, где колонка совпадает с привязанной.

Исходные значения берутся из отката 0065 — это ровно то, что лежит в базе (с priority,
которое проставляет заливка). Счётчик ищется лист сначала на той же особенности, иначе
единственный на листе с этим ключом: «Оборот» разновидностей шифтера тратит «Смещение»
основной расы, поэтому у того счётчика свой ключ `shifting`.

    python -X utf8 -I gen_race_feat_toggle_links.py --out <changeset.yaml>
"""

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
CHANGES = ROOT / "src/main/resources/db/changelog/changes"
DATA = ROOT / "src/main/resources/db/changelog/data/mechanics"

# (таблица, id) -> (особенность со счётчиком, ключ счётчика)
LINKS = {
    ("race_features", 118): (("race_features", 118), "uses"),  # Сияющая душа
    ("race_features", 530): (("race_features", 507), "shifting"),  # Оборот (толстошкурые)
    ("race_features", 536): (("race_features", 507), "shifting"),  # Оборот (остронюхи)
    ("race_features", 539): (("race_features", 507), "shifting"),  # Оборот (быстроноги)
}

ROW = re.compile(r"^\s+\((\d+), '(.*)'::jsonb\),?$")

HEADER = """\
# Механика листа персонажа, партия 14 (продолжение): включаемые эффекты рас из партии 11 тратят
# счётчики партии 14 — «Сияющая душа» свой, «Оборот» разновидностей шифтера — «Смещение»
# основной расы (ключ shifting). Эффекты партии 11 уже залиты, а MechanicsDataChange пишет
# только в пустую колонку, поэтому здесь SQL: строка меняется, лишь если active_effects всё ещё
# в точности как после партии 11. Собрано db/content/mechanics/gen_race_feat_toggle_links.py.
"""


def stored_effects():
    """Значения active_effects после партии 11 — из отката 0065: (таблица, id) -> список."""
    table, result = None, {}
    for line in (CHANGES / "0065-mechanics-race-feat-effects.yaml").read_text(encoding="utf-8").splitlines():
        found = re.match(r"\s+update (\w+) t$", line)
        if found:
            table = found.group(1)
            continue
        row = ROW.match(line)
        if row:
            result[(table, int(row.group(1)))] = json.loads(row.group(2).replace("''", "'"))
    return result


def counter_keys():
    """Ключи счётчиков партии 14: (таблица, id) -> множество ключей."""
    data = json.loads((DATA / "0068-race-feat-counters.json").read_text(encoding="utf-8"))
    return {(r["table"], r["id"]): {c["key"] for c in r["mechanics"]["counters"]} for r in data["records"]}


def literal(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")).replace("'", "''")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    stored, keys = stored_effects(), counter_keys()

    rows = {}
    for target, (owner, key) in LINKS.items():
        if key not in keys.get(owner, set()):
            sys.exit(f"{owner}: нет счётчика {key} в партии 14")
        effects = stored.get(target)
        if not effects:
            sys.exit(f"{target}: нет эффектов партии 11")
        toggles = [e for e in effects if (e.get("activation") or {}).get("mode") == "toggle"]
        if len(toggles) != 1 or (toggles[0]["activation"].get("counter")):
            sys.exit(f"{target}: ожидался один включаемый эффект без счётчика")
        linked = [{**e, "activation": {"mode": "toggle", "counter": key, "amount": 1}}
                  if e in toggles else e for e in effects]
        rows.setdefault(target[0], []).append((target[1], effects, linked))

    out = [HEADER.rstrip("\n"), """databaseChangeLog:
  - changeSet:
      id: 0069-mechanics-race-toggle-counters
      author: mechanics-data
      changes:"""]
    rollback = ["      rollback:"]
    for table, items in rows.items():
        for forward, sql in ((True, out), (False, rollback)):
            values = ",\n".join(
                f"                ({row_id}, '{literal(old if forward else new)}'::jsonb,"
                f" '{literal(new if forward else old)}'::jsonb)"
                for row_id, old, new in items)
            sql.append(f"""        - sql:
            sql: >-
              update {table} t
              set active_effects = b.next
              from (values
{values}
              ) as b(id, prev, next)
              where t.id = b.id and t.active_effects = b.prev""")
    args.out.write_text("\n".join(out + rollback) + "\n", encoding="utf-8")
    print({table: len(items) for table, items in rows.items()}, "->", args.out)


if __name__ == "__main__":
    main()
