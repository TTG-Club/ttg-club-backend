"""Партия «магические предметы»: заряды и постоянные бонусы предметов книги мастера.

Механика предмета (artifactes.mechanics, модель MagicItemMechanics) — два блока:
- resource — заряды: максимум, формула и событие восстановления. Число зарядов у
  предмета уже есть в колонке charge, но без формулы лист считал, что на рассвете
  возвращаются все заряды. Таблица CHARGES разобрана вручную по тексту предметов; там же
  исправлены расхождения колонки с текстом («Кольцо падающих звёзд», «Палочка секретов»);
- activeEffects — постоянные изменения листа, пока предмет надет (и настроен, если
  нужно): КД, спасброски, значения характеристик, скорости, чувства, сопротивления,
  бонусы заклинаний, преимущество. Таблица EFFECTS — тоже вручную.

Не вошло (нечем выразить в листе или зависит от условия):
- магический бонус оружия и доспехов +N — он уже лежит в колонке bonus, читать её
  должен лист;
- условные преимущества («проверки Скрытности, полагающиеся на тишину»), сопротивление
  на выбор («Кольцо сопротивления», «Доспех сопротивления»), «Камень удачи» (бонус к
  проверкам характеристик ключом листа не выразить), базовый КД «Мантии архимага»;
- предел 20 у камней Йоун: лист прибавляет +2 без предела.

    python -X utf8 -I gen_magic_items.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import norm  # noqa: E402

DAWN = "DAWN"
ALL = "все"
ABILITIES = ("strength", "dexterity", "constitution", "intelligence", "wisdom", "charisma")
NO_ARMOR_NO_SHIELD = 'self.armor === "none" && self.armor === "noShield"'

# url -> (максимум зарядов, формула восстановления | None, событие | None)
# Без события лист не восстанавливает заряды сам: предмет перезаряжается вне отдыха.
CHARGES = {
    "cube_of_force": (36, "1к20", DAWN),
    "cubic_gate": (3, "1к3", DAWN),
    "eyes_of_charming": (3, ALL, DAWN),
    "figurine_of_wondrous_power_(goat)": (24, None, None),  # все заряды через 7 дней
    "gem_of_brightness": (50, None, None),
    "gem_of_seeing": (3, "1к3", DAWN),
    "hammer_of_thunderbolts": (5, "1к4+1", DAWN),
    "helm_of_teleportation": (3, "1к3", DAWN),
    "mace_of_terror": (3, "1к3", DAWN),
    "medallion_of_thoughts": (3, "1к3", DAWN),
    "orb_of_dragonkind": (7, "1к4+3", DAWN),
    "pipes_of_haunting": (3, "1к3", DAWN),
    "pipes_of_the_sewers": (3, "1к3", DAWN),
    "ring_of_animal_influence": (3, "1к3", DAWN),
    "ring_of_elemental_command": (5, "1к4+1", DAWN),
    "ring_of_evasion": (3, "1к3", DAWN),
    "ring_of_shooting_stars": (6, "1к6", DAWN),
    "ring_of_the_ram": (3, "1к3", DAWN),
    "ring_of_three_wishes": (3, None, None),
    "robe_of_scintillating_colors": (3, "1к3", DAWN),
    "rod_of_resurrection": (5, "1", DAWN),
    "scarab_of_protection": (12, None, None),
    "staff_of_charming": (10, "1к8+2", DAWN),
    "staff_of_fire": (10, "1к6+4", DAWN),
    "staff_of_frost": (10, "1к6+4", DAWN),
    "staff_of_healing": (10, "1к6+4", DAWN),
    "staff_of_power": (20, "2к8+4", DAWN),
    "staff_of_striking": (10, "1к6+4", DAWN),
    "staff_of_swarming_insects": (10, "1к6+4", DAWN),
    "staff_of_the_magi": (50, "4к6+2", DAWN),
    "staff_of_the_woodlands": (10, "1к6+4", DAWN),
    "staff_of_withering": (3, "1к3", DAWN),
    "talisman_of_pure_good": (7, None, None),
    "talisman_of_ultimate_evil": (6, None, None),
    "trident_of_fish_command": (3, "1к3", DAWN),
    "wand_of_binding": (7, "1к6+1", DAWN),
    "wand_of_enemy_detection": (7, "1к6+1", DAWN),
    "wand_of_fear": (7, "1к6+1", DAWN),
    "wand_of_fireballs": (7, "1к6+1", DAWN),
    "wand_of_lightning_bolts": (7, "1к6+1", DAWN),
    "wand_of_magic_detection": (3, "1к3", DAWN),
    "wand_of_magic_missiles": (7, "1к6+1", DAWN),
    "wand_of_orcus": (7, "1к4+3", DAWN),
    "wand_of_paralysis": (7, "1к6+1", DAWN),
    "wand_of_polymorph": (7, "1к6+1", DAWN),
    "wand_of_secrets": (3, "1к3", DAWN),
    "wand_of_web": (7, "1к6+1", DAWN),
    "wand_of_wonder": (7, "1к6+1", DAWN),
}
# Заряды не в таблице: «Глаз и рука Векны» (две части по 8), «Клинок удачи» и «Вор девяти
# жизней» (случайное число зарядов при находке, без восстановления).


def change(key, value, mode="add", condition=None):
    result = {"key": key, "mode": mode, "value": str(value), "priority": 20}
    if condition:
        result["condition"] = condition
    return result


def saves(value):
    return [change(f"save.{ability}", value) for ability in ABILITIES]


def spell(attack=0, dc=0):
    return ([change("attack.spell", attack)] if attack else []) + ([change("spellSaveDC", dc)] if dc else [])


# url -> (изменения, флаги)
EFFECTS = {
    "ring_of_protection": ([change("armorClass", 1), *saves(1)], []),
    "cloak_of_protection": ([change("armorClass", 1), *saves(1)], []),
    "bracers_of_defense": ([change("armorClass", 2, condition=NO_ARMOR_NO_SHIELD)], []),
    "ioun_stone,_protection": ([change("armorClass", 1)], []),
    "ioun_stone,_mastery": ([change("proficiencyBonus", 1)], []),
    "ioun_stone,_agility": ([change("ability.dexterity", 2)], []),
    "ioun_stone,_fortitude": ([change("ability.constitution", 2)], []),
    "ioun_stone,_insight": ([change("ability.wisdom", 2)], []),
    "ioun_stone,_intellect": ([change("ability.intelligence", 2)], []),
    "ioun_stone,_leadership": ([change("ability.charisma", 2)], []),
    "ioun_stone,_strength": ([change("ability.strength", 2)], []),
    "gauntlets_of_ogre_power": ([change("ability.strength", 19, "upgrade")], []),
    "headband_of_intellect": ([change("ability.intelligence", 19, "upgrade")], []),
    "amulet_of_health": ([change("ability.constitution", 19, "upgrade")], []),
    "belt_of_hill_giant_strength_(hill)": ([change("ability.strength", 21, "upgrade")], []),
    "belt_of_giant_strength_(stone)": ([change("ability.strength", 23, "upgrade")], []),
    "belt_of_giant_strength_(frost)": ([change("ability.strength", 23, "upgrade")], []),
    "belt_of_giant_strength_(fire)": ([change("ability.strength", 25, "upgrade")], []),
    "belt_of_giant_strength_(cloud)": ([change("ability.strength", 27, "upgrade")], []),
    "belt_of_giant_strength_(storm)": ([change("ability.strength", 29, "upgrade")], []),
    "belt_of_dwarvenkind": ([change("ability.constitution", 2), change("sense.darkvision", 60, "upgrade")],
                            ["resistance.poison"]),
    "goggles_of_night": ([change("sense.darkvision", 60, "upgrade")], []),
    "robe_of_eyes": ([change("sense.darkvision", 120, "upgrade")], []),
    "boots_of_striding_and_springing": ([change("movement.walk", 30, "upgrade")], []),
    "ring_of_swimming": ([change("movement.swim", 40, "upgrade")], []),
    "cloak_of_the_manta_ray": ([change("movement.swim", 60, "upgrade")], []),
    "gloves_of_thievery": ([change("skill.sleightOfHand", 5)], []),
    "cloak_of_the_bat": ([], ["skill.stealth.advantage"]),
    "sentinel_shield": ([], ["initiative.advantage", "skill.perception.advantage"]),
    "ring_of_warmth": ([], ["resistance.cold"]),
    "boots_of_the_winterlands": ([], ["resistance.cold"]),
    "periapt_of_proof_against_poison": ([], ["immunity.poison"]),
    "staff_of_power": ([change("armorClass", 2), *saves(2), *spell(attack=2)], []),
    "staff_of_the_magi": (spell(attack=2), []),
    "staff_of_the_woodlands": (spell(attack=2), []),
    "robe_of_the_archmagi": (spell(attack=2, dc=2), []),
    "rod_of_the_pact_keeper_+1": (spell(attack=1, dc=1), []),
    "rod_of_the_pact_keeper_+2": (spell(attack=2, dc=2), []),
    "rod_of_the_pact_keeper_+3": (spell(attack=3, dc=3), []),
    "wand_of_the_war_mage_+1": (spell(attack=1), []),
    "wand_of_the_war_mage_+2": (spell(attack=2), []),
    "wand_of_the_war_mage_+3": (spell(attack=3), []),
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    catalog = {e["url"].rsplit("/", 1)[-1]: e for e in api.post("/items/magic", {"page": 0, "size": 5000}) or []
               if (e.get("source") or {}).get("shortName") == "DMG"}
    missing = sorted((set(CHARGES) | set(EFFECTS)) - set(catalog))
    if missing:
        sys.exit(f"Нет среди предметов DMG: {missing}")

    records = []
    for slug in sorted(set(CHARGES) | set(EFFECTS)):
        detail = api.post(catalog[slug]["url"], {})
        name = detail["name"]["rus"]
        mechanics = {}
        if slug in CHARGES:
            maximum, recharge, event = CHARGES[slug]
            resource = {"maxCharges": maximum}
            if recharge:
                resource["recharge"] = recharge
            if event:
                resource["rechargeEvent"] = event
            mechanics["resource"] = resource
        if slug in EFFECTS:
            changes, flags = EFFECTS[slug]
            mechanics["activation"] = "EQUIPPED"
            mechanics["activeEffects"] = [{
                "id": f"item-{slug}",
                "name": name,
                "description": "",
                "disabled": False,
                "origin": "item",
                "transfer": True,
                "duration": {"type": "permanent"},
                "changes": changes,
                "flags": flags,
            }]
        records.append({"table": "artifactes", "id": detail["id"], "name": name, "mechanics": mechanics})
        if norm(name) != norm(catalog[slug]["name"]["rus"]):
            sys.exit(f"{slug}: название карточки «{name}» не совпало со списком")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Магические предметы DMG: заряды и постоянные бонусы. Источник — gen_magic_items.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
