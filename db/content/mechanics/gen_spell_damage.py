"""Партия «урон заклинаний»: колонка spells.damage для заклинаний книги игрока.

Урон разбирается из текста карточки заклинания на сайте:
- броски — разметка {@roll NкM} рядом с типом урона («урон огнём», «колющего урона»);
- лечение — «восстанавливает … хитов» рядом с броском;
- «+ ваш модификатор базовой характеристики» — abilityModifier;
- рост заговора («когда вы достигаете 5 уровня») — cantripScaling;
- усиление ячейкой («увеличивается на {@roll 1к6} за каждый уровень ячейки») — upcastDice.

Автоматический разбор только предлагает вариант. Всё, что он понял не так или не понял
вовсе, правится в OVERRIDES вручную, а заклинания, у которых урон нельзя выразить
бросками (зависит от выбора, не наносится сразу и т. п.), перечислены в SKIP с причиной.
Скрипт падает, если заклинание с бросками в тексте не попало ни в один из трёх случаев:
«разбор верный» (REVIEWED), OVERRIDES или SKIP. Так новое заклинание не уйдёт в партию
без ручной проверки.

    python -X utf8 -I gen_spell_damage.py --cache <dir> --out <файл партии> [--dump <файл разбора>]
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402

BOOKS = {"PHB"}

# основа слова -> тип урона (DamageType); огонь в enum называется FAIR
TYPE_STEMS = [
    ("огн", "FAIR"), ("холод", "COLD"), ("электричеств", "LIGHTNING"), ("яд", "POISON"),
    ("кислот", "ACID"), ("звук", "THUNDER"), ("некротическ", "NECROTIC"),
    ("психическ", "PSYCHIC"), ("дробящ", "BLUDGEONING"), ("колющ", "PIERCING"),
    ("рубящ", "SLASHING"), ("излучени", "RADIANT"), ("силов", "FORCE"),
]
TYPE_RE = re.compile(r"\b(" + "|".join(stem for stem, _ in TYPE_STEMS) + r")[а-яё]*", re.IGNORECASE)
ROLL_RE = re.compile(r"\{@(?:roll|damage|dice)\s+(\d+)\s*[кd]\s*(\d+)(?:\s*([+-])\s*(\d+))?[^}]*\}", re.IGNORECASE)
MARKUP_RE = re.compile(r"\{@\w+\s+([^}|]*)[^}]*\}")

def roll(dice, *types, bonus=0, ability=False, healing=False, condition=None):
    result = {"types": list(types)}
    if dice:
        result = {"dice": dice, **result}
    if bonus:
        result["bonus"] = bonus
    if ability:
        result["abilityModifier"] = True
    if healing:
        result["healing"] = True
    if condition:
        result["condition"] = condition
    return result


def damage(*rolls, upcast=None, cantrip=False):
    result = {"rolls": list(rolls)}
    if cantrip:
        result["cantripScaling"] = True
    if upcast:
        result["upcastDice"] = upcast
    return result


# Разбор проверен глазами и верен как есть
REVIEWED = {f"/spells/{slug}" for slug in """
acid_splash arms_of_hadar aura_of_vitality banishing_smite bestow_curse blade_barrier blight
blinding_smite branding_smite burning_hands chain_lightning chill_touch circle_of_death
cloud_of_daggers cloudkill cone_of_cold control_water cordon_of_arrows crusader's_mantle cure_wounds
disintegrate dissonant_whispers divine_favor dream earthquake ensnaring_strike evard's_black_tentacles feeblemind
finger_of_death fire_bolt fire_storm fireball flame_blade flaming_sphere forbiddance geas guiding_bolt
hail_of_thorns harm healing_word heat_metal hellish_rebuke hex hunter's_mark incendiary_cloud
inflict_wounds insect_plague lightning_bolt magic_missile moonbeam mordenkainen's_faithful_hound
mordenkainen's_sword otiluke's_freezing_sphere phantasmal_force phantasmal_killer poison_spray
prayer_of_healing produce_flame ray_of_frost ray_of_sickness regenerate sacred_flame scorching_ray
searing_smite shatter shocking_grasp spike_growth spiritual_weapon staggering_smite sunbeam sunburst
symbol thorn_whip thunderous_smite thunderwave vicious_mockery wall_of_fire web weird wind_wall
witch_bolt wrathful_smite
""".split()}

ELEMENTS = ("THUNDER", "ACID", "FAIR", "COLD", "LIGHTNING")
WEAPON = ("BLUDGEONING", "PIERCING", "SLASHING")

# url -> урон целиком, вместо разбора
OVERRIDES = {
    "/spells/bigby's_hand": damage(
        roll("4d8", "FORCE", condition="Сжатый кулак"),
        roll("2d6", "BLUDGEONING", ability=True, condition="Сжимающая длань"), upcast="2d8"),
    "/spells/call_lightning": damage(roll("3d10", "LIGHTNING"), upcast="1d10"),
    "/spells/chromatic_orb": damage(roll("3d8", *ELEMENTS, "POISON"), upcast="1d8"),
    "/spells/conjure_barrage": damage(roll("3d8", *WEAPON)),
    "/spells/conjure_volley": damage(roll("8d8", *WEAPON)),
    "/spells/delayed_blast_fireball": damage(roll("12d6", "FAIR"), upcast="1d6"),
    "/spells/destructive_wave": damage(roll("5d6", "THUNDER"), roll("5d6", "RADIANT", "NECROTIC")),
    # лучи, а не рост костей: на 5, 11 и 17 уровнях добавляется отдельная атака
    "/spells/eldritch_blast": damage(roll("1d10", "FORCE")),
    "/spells/elemental_weapon": damage(roll("1d4", *ELEMENTS)),
    "/spells/fire_shield": damage(roll("2d8", "FAIR", "COLD")),
    "/spells/flame_strike": damage(roll("4d6", "RADIANT"), roll("4d6", "FAIR"), upcast="1d6"),
    "/spells/glyph_of_warding": damage(roll("5d8", *ELEMENTS), upcast="1d8"),
    "/spells/goodberry": damage(roll(None, bonus=1, healing=True)),
    "/spells/heal": damage(roll(None, bonus=70, healing=True)),
    "/spells/hunger_of_hadar": damage(roll("2d6", "COLD", condition="В начале хода"),
                                      roll("2d6", "ACID", condition="В конце хода")),
    "/spells/ice_storm": damage(roll("2d8", "BLUDGEONING"), roll("4d6", "COLD"), upcast="1d8"),
    "/spells/lightning_arrow": damage(roll("4d8", "LIGHTNING"),
                                      roll("2d8", "LIGHTNING", condition="Существа рядом с целью"),
                                      upcast="1d8"),
    "/spells/mass_cure_wounds": damage(roll("3d8", ability=True, healing=True), upcast="1d8"),
    "/spells/mass_healing_word": damage(roll("1d4", ability=True, healing=True), upcast="1d4"),
    "/spells/melf's_acid_arrow": damage(roll("4d4", "ACID"),
                                        roll("2d4", "ACID", condition="В конце следующего хода цели"),
                                        upcast="1d4"),
    "/spells/meteor_swarm": damage(roll("20d6", "FAIR"), roll("20d6", "BLUDGEONING")),
    "/spells/prismatic_spray": damage(*[
        roll("10d6", kind, condition=color) for color, kind in
        (("Красный", "FAIR"), ("Оранжевый", "ACID"), ("Жёлтый", "LIGHTNING"),
         ("Зелёный", "POISON"), ("Голубой", "COLD"))]),
    "/spells/prismatic_wall": damage(*[
        roll("10d6", kind, condition=color) for color, kind in
        (("Красный", "FAIR"), ("Оранжевый", "ACID"), ("Жёлтый", "LIGHTNING"),
         ("Зелёный", "POISON"), ("Голубой", "COLD"))]),
    "/spells/shillelagh": damage(roll("1d8", "BLUDGEONING", ability=True)),
    "/spells/spirit_guardians": damage(roll("3d8", "RADIANT", "NECROTIC"), upcast="1d8"),
    "/spells/storm_of_vengeance": damage(
        roll("2d6", "THUNDER", condition="Раунд 1"), roll("1d6", "ACID", condition="Раунд 2"),
        roll("10d6", "LIGHTNING", condition="Раунд 3"), roll("2d6", "BLUDGEONING", condition="Раунд 4"),
        roll("1d6", "COLD", condition="Раунды 5–10")),
    "/spells/tsunami": damage(roll("6d10", "BLUDGEONING"),
                              roll("5d10", "BLUDGEONING", condition="Стена перемещается")),
    "/spells/vampiric_touch": damage(roll("3d6", "NECROTIC"), upcast="1d6"),
    "/spells/wall_of_ice": damage(roll("10d6", "COLD"), roll("5d6", "COLD", condition="Холодный воздух"),
                                  upcast="2d6"),
    "/spells/wall_of_thorns": damage(roll("7d8", "PIERCING", condition="Появление стены"),
                                     roll("7d8", "SLASHING", condition="Проход сквозь стену"),
                                     upcast="1d8"),
}

# url -> почему урона в партии нет
SKIP = {
    "/spells/alter_self": "кость безоружного удара, а не урон заклинания",
    "/spells/animate_objects": "урон оживлённых предметов",
    "/spells/bane": "к4 вычитается из броска, это не урон",
    "/spells/bless": "к4 прибавляется к броску, это не урон",
    "/spells/blink": "к20 на исчезновение",
    "/spells/color_spray": "кости определяют хиты под действием",
    "/spells/confusion": "кость поведения",
    "/spells/contact_other_plane": "урон самому заклинателю",
    "/spells/control_weather": "бросков урона нет",
    "/spells/dimension_door": "урон самому заклинателю при неудаче",
    "/spells/enhance_ability": "бросков урона нет",
    "/spells/enlarge_or_reduce": "меняет урон оружия цели",
    "/spells/false_life": "временные хиты, а не лечение",
    "/spells/guidance": "к4 прибавляется к проверке",
    "/spells/heroes'_feast": "прибавка к максимуму хитов",
    "/spells/meld_into_stone": "урон самому заклинателю",
    "/spells/mirror_image": "к20 на копии",
    "/spells/reincarnate": "к100 по таблице",
    "/spells/resistance": "к4 прибавляется к спасброску",
    "/spells/sleep": "кости определяют хиты под действием",
    "/spells/slow": "к20 на срыв заклинания",
    "/spells/teleport": "урон при неудачном перемещении",
    "/spells/time_stop": "кость числа ходов",
    "/spells/wish": "урон самому заклинателю после ослабления",
}


def plain(text: str) -> str:
    return re.sub(r"<[^>]+>", "", MARKUP_RE.sub(r"\1", text)).replace("\xa0", " ")


def paragraphs(value) -> list:
    if not value:
        return []
    if isinstance(value, str):
        return [value]
    result = []
    for item in value:
        if isinstance(item, str):
            result.append(item)
        else:
            result.extend(paragraphs(item.get("items") if isinstance(item, dict) else None))
    return result


def damage_type(window: str) -> list:
    found = []
    for match in TYPE_RE.finditer(window):
        stem = match.group(1).lower()
        for prefix, value in TYPE_STEMS:
            if stem == prefix and value not in found:
                found.append(value)
    return found


def parse(detail: dict) -> dict | None:
    """Черновик урона из текста; None — бросков нет."""
    level = detail["level"]
    text = paragraphs(detail.get("description"))
    rolls = []
    cantrip_scaling = False
    for paragraph in text:
        if level == 0 and re.search(r"5 уровн", paragraph) and re.search(r"11 уровн", paragraph):
            cantrip_scaling = True
            continue
        for sentence in re.split(r"(?<=[.!?])\s+", paragraph):
            for match in ROLL_RE.finditer(sentence):
                dice = f"{int(match.group(1))}d{int(match.group(2))}"
                bonus = int(match.group(4) or 0) * (-1 if match.group(3) == "-" else 1)
                tail = plain(sentence[match.end():match.end() + 90])
                head = plain(sentence[max(0, match.start() - 60):match.start()])
                healing = bool(re.search(r"хит", tail[:40] + head)) and bool(
                    re.search(r"восстанавлива|лечени|исцеля", plain(sentence)))
                types = [] if healing else (damage_type(tail[:45]) or damage_type(head[-45:]))
                ability = bool(re.search(r"модификатор (вашей )?(базовой|заклинательной)", tail[:70]))
                if not healing and not types and not re.search(r"урон", plain(sentence)):
                    continue
                roll = {"dice": dice, "types": types}
                if bonus:
                    roll["bonus"] = bonus
                if ability:
                    roll["abilityModifier"] = True
                if healing:
                    roll["healing"] = True
                if roll not in rolls:
                    rolls.append(roll)
    if not rolls:
        return None
    damage = {"rolls": rolls}
    if cantrip_scaling:
        damage["cantripScaling"] = True
    for paragraph in paragraphs(detail.get("upper")):
        match = ROLL_RE.search(paragraph)
        if match and re.search(r"за каждый (уровень|круг)", paragraph):
            damage["upcastDice"] = f"{int(match.group(1))}d{int(match.group(2))}"
            break
    return damage


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--dump", type=Path, help="разбор с текстом — для ручной проверки")
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    spells = api.post("/spells", {"page": 0, "size": 2000}) or []
    records, dump, unreviewed, seen = [], [], [], set()
    for entry in sorted(spells, key=lambda s: s["url"]):
        if (entry.get("source") or {}).get("shortName") not in BOOKS:
            continue
        detail = api.post(entry["url"], {})
        url = detail["url"]
        seen.add(url)
        draft = parse(detail)
        has_rolls = "{@roll" in json.dumps([detail.get("description"), detail.get("upper")], ensure_ascii=False)
        if url in SKIP:
            damage = None
        elif url in OVERRIDES:
            damage = OVERRIDES[url]
        elif url in REVIEWED:
            damage = draft
        elif draft or has_rolls:
            unreviewed.append(url)
            damage = None
        else:
            continue
        dump.append({"url": url, "name": detail["name"]["rus"], "level": detail["level"],
                     "draft": draft, "final": damage, "skip": SKIP.get(url),
                     "text": [plain(p) for p in paragraphs(detail.get("description")) + paragraphs(detail.get("upper"))
                              if "{@roll" in p or "урон" in p or "хит" in p]})
        if damage:
            records.append({"table": "spells", "id": detail["id"], "name": detail["name"]["rus"], "damage": damage})

    if args.dump:
        args.dump.write_text(json.dumps(dump, ensure_ascii=False, indent=1), encoding="utf-8")
    stale = (REVIEWED | set(OVERRIDES) | set(SKIP)) - seen
    if stale:
        sys.exit(f"В таблицах есть заклинания, которых нет среди книг {BOOKS}: {sorted(stale)}")
    if unreviewed:
        sys.exit(f"Не проверено вручную ({len(unreviewed)}): {', '.join(unreviewed[:20])}…")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Урон заклинаний книги игрока. Источник — gen_spell_damage.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
