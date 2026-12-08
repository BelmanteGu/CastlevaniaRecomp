#!/usr/bin/env python3
"""The achievements list Station-Z shows (docs/castlevania/STATIONZ.md), from Steam's public achievements page.

usage: tools/castlevania_achievements.py <Steam achievements page .html> [out.tsv] [--icons]
  --icons: also download every icon to <out dir>/icons/<id>.jpg (the APK's copy, assets/stationz/icons)
  (the page of app 4231820, e.g. private/castlevania-full/achievements_steam/page_en.html)
  out: private/castlevania-full/stationz/achievements.tsv (the APK build copies it into assets/stationz/)

The game numbers its 30 achievements 0..29 (PlatformAchievementService.Unlock(int), AchievementsData ids "0".."29");
Steam's api names are the same numbers (1..29; 0, "all achievements", is the PS5 platinum and has no Steam entry). The
ids written are the names of the game's Achievement assets (ID_xxx_<name>, bundle 150f09ad...).

Columns: index, id, language (en / pt), title, text, image (https). Titles are the official English names in both
languages; the Portuguese texts are translations of Steam's descriptions.
"""
import html
import json
import os
import re
import sys

ICON = "https://shared.fastly.steamstatic.com/community_assets/images/apps/4231820/"
CAPSULE = ("https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/4231820/"
           "a296479a772d37cfb6c36c59059b72d663abca38/library_capsule.jpg")

IDS = [
    "AllAchievements", "DefeatLeon", "DefeatJoan", "DefeatMedusa", "SaintLouisScale", "DefeatTalos", "DefeatCarmilla",
    "DefeatDeath", "DefeatMammon", "DefeatArthur", "DefeatSuccubus", "DefeatDoppel", "DefeatIsaac", "DefeatDracula",
    "ObtainAllTalents", "ObtainAllWeapons", "ObtainOneWeaponOfEachType", "ObtainLegendaryWeapon", "FinalSecretZone",
    "BadEnding", "NormalEnding", "TrueEnding", "FullCompletion", "FinishUnderXh", "ObtainAllHMUpgrades",
    "DestroyAllCandles", "FindAllClues", "VisitAllSaveRoom", "DistanceWalked", "WhipAndCrossKill",
]

PT = {
    0: "Desbloqueie todas as outras conquistas",
    1: "Derrote o Caído",
    2: "Derrote a Guerreira",
    3: "Derrote a Profetisa",
    4: "Sobreviva ao veredito do Juiz",
    5: "Derrote o Construtor",
    6: "Derrote a Ocultista",
    7: "Derrote a Sombra",
    8: "Derrote o Avarento",
    9: "Derrote o Rei Frágil",
    10: "Derrote a Tentadora",
    11: "Derrote o Eu",
    12: "Derrote o Fanático",
    13: "Derrote o Drácula",
    14: "Desbloqueie todas as bênçãos de todos os arcanos",
    15: "Encontre todas as armas do jogo",
    16: "Encontre uma arma de cada família do jogo",
    17: "Encontre uma arma lendária",
    18: "Por que o Drácula insiste em esconder as coisas lá?",
    19: "Termine o jogo com o final ruim",
    20: "Termine o jogo com o final normal",
    21: "Termine o jogo com o final verdadeiro",
    22: "Chegue a 100% de conclusão do jogo",
    23: "Termine o jogo em menos de 4 horas",
    24: "Encontre todos os aumentos de vida e de mana",
    25: "Destrua 666 velas",
    26: "Encontre todas as pistas",
    27: "Ative todos os espelhos da vida",
    28: "Percorra 19,86 km",
    29: "Mate um inimigo com o feitiço do arcano do Caído usando um chicote",
}


def steam_entries(page):
    text = html.unescape(open(page, encoding="utf-8", errors="replace").read()).replace('\\"', '"')
    out = {}
    for m in re.finditer(r'\{"internal_key":\d+,"api_name":"(\d+)",.*?"groupid":\d+[^}]*\}', text):
        try:
            e = json.loads(m.group(0))
        except ValueError:
            continue
        out[int(e["api_name"])] = e
    return out


def main():
    icons = "--icons" in sys.argv
    argv = [a for a in sys.argv if a != "--icons"]
    if len(argv) < 2:
        sys.exit(__doc__)
    sys.argv = argv
    out = sys.argv[2] if len(sys.argv) > 2 else "private/castlevania-full/stationz/achievements.tsv"
    steam = steam_entries(sys.argv[1])
    missing = [k for k in range(1, 30) if k not in steam]
    if missing:
        sys.exit(f"the page has no Steam entry for {missing}")
    rows = []
    for k, ident in enumerate(IDS):
        if k == 0:
            title, en, image = "Platinum", "Unlock every other achievement", CAPSULE
        else:
            e = steam[k]
            title, en, image = e["name"], e["description"], ICON + e["icon_achieved"]
        for lang, txt in (("en", en), ("pt", PT[k])):
            rows.append("\t".join([str(k), ident, lang, title, txt, image]))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    print(f"{out}: {len(IDS)} achievements, {len(rows)} lines")
    if icons:
        import urllib.request
        d = os.path.join(os.path.dirname(out), "icons")
        os.makedirs(d, exist_ok=True)
        for row in rows[::2]:
            f = row.split("\t")
            with urllib.request.urlopen(f[5], timeout=20) as r, open(os.path.join(d, f[1] + ".jpg"), "wb") as o:
                o.write(r.read())
        print(f"{d}: {len(rows) // 2} icons")


if __name__ == "__main__":
    main()
