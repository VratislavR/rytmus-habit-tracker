# Rytmus – dizajnové rozhodnutia

## Zadanie v skratke
- **Používateľ:** človek, ktorý si chce budovať návyky (pitný režim, pohyb, čítanie…) a nechce účet ani cloud.
- **Hlavné úlohy:** 1) odkliknúť dnešný návyk do 2 sekúnd, 2) pridať návyk s plánom a pripomienkami, 3) vidieť pokrok (séria, mesiac), 4) zálohovať dáta.
- **Inšpirácia:** tabuľkové habit trackery (mesačná mriežka návyk × deň, percentá), mobilné trackery (séria 🔥, heatmapa).
- **Prostredie:** offline, jedna ruka, ráno/večer, notifikácie ako hlavný spúšťač.

## Informačná architektúra
| Obrazovka | Účel | Navigácia |
|---|---|---|
| Sprievodca | 4 kroky: vitaj → ciele → zlé návyky → zhrnutie; vytvorí ciele a návyky naraz | 1. spustenie / Nastavenia |
| Dnes | náročnosť dňa (aj pauza), hrdina (XP), boss týždňa, nový začiatok, dobré a zlé návyky, nutkanie | tab 1 |
| Ciele | krátkodobé / dlhodobé / splnené, pokrok, WOOP | tab 2 |
| Hrdina | hodnosť, úroveň, týždenná výprava, obchod s odmenami (mince), atribúty, odznaky, ako sa získavajú XP, tipy z výskumu | tab 3 |
| Prehľad | mesačná mriežka návyk × deň, úspešnosť mesiaca | tab 4 |
| Nastavenia | notifikácie, presné alarmy, záloha/export, archív, sprievodca, o aplikácii | tab 5 |
| Detail návyku | štatistiky, kotva/minimum/identita, cesta k 66 dňom, heatmapa | z Dnes/Prehľad |
| Úprava návyku | typ, názov, ikona, farba, atribút, dni, cieľ + minimum, kotva/spúšťač, plán, identita, cieľ, pripomienky | FAB / detail |
| Úprava cieľa | typ, prianie, ikona, termín, merateľný cieľ, výsledok, prekážka, plán | Ciele |

Navigácia: `NavigationSuiteScaffold` – spodná lišta (telefón), rail (tablet/rozložené skladacie zariadenie).

Stavy: prázdny stav s výzvou „Začni svoj rytmus“, deň bez naplánovaných návykov, nesplnené validácie (názov, dni, cieľ), chyba importu (dáta sa nezmenia), vypnuté notifikácie / presné alarmy (stav + tlačidlo do systémových nastavení).

## Vizuálny systém
- **Farba:** zdrojová terakota `#C0582A` – teplá, energická, odlišná od generických fialových/modrých aplikácií. Terciárna zelenomodrá (`tertiary`) označuje „splnené“. Svetlá aj tmavá schéma sú ručne definované v `ui/theme/Color.kt`; dynamické farby (Android 12+) sú vedome vypnuté, aby farby návykov a stav „splnené“ boli konzistentné.
- **Farby návykov:** 8 odtieňov rovnakých v oboch témach; farba textu/ikony na nich sa volí podľa svietivosti (`onHabitColor`, prah 0,25) – kontrast ikon ≥ 3 : 1, textu ≈ 4,2–5,8 : 1.
- **Typografia:** systémový Roboto, škála M3 so zvýraznenými nadpismi (Bold/SemiBold).
- **Tvary:** 8 / 16 / 24 / 32 dp. **Rozostupy:** násobky 4 dp (`Spacing`).
- **Ikona:** pulz (rytmus srdca) s bodkou „dnešného dňa“, adaptívna + monochromatická (Android 13 témované ikony).

## Prístupnosť
- Dotykové plochy ≥ 48 dp (bunky mriežky 48 dp, tlačidlá 48–56 dp).
- Emoji ikony sú dekoratívne (`clearAndSetSemantics`), názov návyku je čítaný textom.
- Bunky mriežky sú `toggleable` s rolou Checkbox a popisom „Názov, 6. decembra: splnené“.
- Heatmapa má jeden súhrnný popis namiesto 140 buniek.
- Texty v `strings.xml`, slovenské množné čísla (one/few/many/other).

## Pripomienky
- `AlarmManager.setExactAndAllowWhileIdle`, ak má aplikácia povolenie presných alarmov; inak `setWindow` s oknom 10 min (bez otravného vyžadovania povolenia).
- Po každom spustení sa naplánuje nasledujúci výskyt (najbližší plánovaný deň).
- `RescheduleReceiver` obnoví alarmy po reštarte, aktualizácii, zmene času/pásma a zmene povolenia presných alarmov; `MainActivity` ich obnoví pri otvorení aplikácie (po „Vynútiť zastavenie“ či prenose na nový telefón systém nič nepošle).
- Notifikácia sa nezobrazí, ak je návyk už splnený; akcia „Hotovo“ nastaví počet na cieľ.

## Psychológia a herné prvky
Výskum so zdrojmi je v [VEDA.md](VEDA.md). Rozhodnutia:
- **Body sú spätná väzba, nie trest.** XP sa nikdy neodpočítavajú, hrdina nemá životy (na rozdiel od Habitiky) – odmena podmienená výkonom môže oslabiť vnútornú motiváciu, pozitívna spätná väzba ju posilňuje (Deci, Koestner & Ryan 1999).
- **XP sa neukladajú**, počítajú sa z histórie (`Rpg.compute`). Záloha, import aj oprava minulého dňa preto dávajú vždy rovnaký výsledok a nedá sa „rozbiť“ stav hry.
- **Náročný deň** = núdzová rezerva (Sharif & Shu) + pravidlo 2 minút: stačí `minTarget`, séria pokračuje. Ľahký a bežný deň menia len text povzbudenia.
- **Pauza** = deň mimo plánu (`DayLog.PAUSE`): `Stats` ho preskakuje ako nenaplánovaný, pripomienky ho kontrolujú cez `dayLevel`. Rieši chorobu a dovolenku bez „čo-už-efektu“ po prerušenej sérii.
- **Boss a mince** sa tiež neukladajú: boss = `Rpg.weekOf` + zásahy (splnenia, ustáté nutkania) proti HP = 70 % plánovaných splnení; mince = XP − súčet nákupov (`purchases`). Ukladajú sa len odmeny a nákupy (DB v3, `MIGRATION_2_3`, záloha v3).
- **Zlý návyk** ukladá zlyhania do `Entry.count` a ustáté nutkania do `Entry.resisted`; splnený je každý deň od vytvorenia bez zlyhania. Ustáté nutkania sú limitované na 5 za deň, aby sa body nedali „farmiť“.
- **Komu nie je aplikácia náhradou:** pri závislostiach sprievodca odporučí odbornú pomoc.

## Zámerne vynechané (zatiaľ)
Widget, cloudová synchronizácia, účty, lokalizácia mimo slovenčiny, týždenné kvóty („3× týždenne“), poznámky k dňom, vlastné emoji mimo ponuky.
