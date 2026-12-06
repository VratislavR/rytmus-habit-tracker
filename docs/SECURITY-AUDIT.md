# Bezpečnostný audit – Rytmus

**Dátum:** 2026-12-06 · **Revízia:** `24d8432` · **Metóda:** skill `security-audit`, profil `quick` (jedna vlna lovcov + záverečný kritik pokrytia), rozpočet 10 agentov (minutých 9).

> Toto je **čiastočný prechod**, nie dôkaz úplnej bezpečnosti. Audit bol len zo zdrojového kódu: na stroji nebol izolovaný sandbox, JDK ani Android SDK, takže sa nespúšťal žiadny kód aplikácie. Oficiálne validátory výstupov odmietajú bežať na Windows (chýba ochrana `O_NOFOLLOW`). Ich validačná logika bola preto spustená priamo nad dátami a prešla bez chýb. Stav behu je `incomplete`.

## Zhrnutie

Aplikácia nemá povolenie `INTERNET`, neexportuje nič okrem spúšťača a systémového receivera. Všetky `PendingIntent`y sú nemenné a explicitné. Jediný nedôveryhodný vstup je súbor zálohy, ktorý si používateľ sám vyberie. **Nebola potvrdená žiadna zraniteľnosť.**

| Výsledok | Počet |
|---|---|
| Potvrdené (confirmed) | 0 |
| Na overenie (needs_validation) | 1 – opravené preventívne |
| Zamietnuté (rejected) | 3 |

## Na overenie

**Import zálohy prijímal ľubovoľné 64-bitové id návyku** (`rytmus:Backup.fromJson:unbounded-imported-habit-id`)
- Trasa: `ui/SettingsScreen.kt` (výber súboru) → `data/Backup.kt:57` (len kontrola `id > 0`) → `HabitDao.replaceAll`.
- Možné dôsledky:
  - podvrhnutá záloha s id `9223372036854775807` by vyčerpala sekvenciu `AUTOINCREMENT`, takže pridanie ďalšieho návyku by zlyhalo;
  - id zhodné modulo 2³² by zdieľali `requestCode` alarmov aj notifikácií.
- Prečo len „na overenie“: generované DDL Roomu a správanie SQLite/AlarmManagera nebolo možné pozorovať bez spustenia.
- Dopad: len vlastné dáta používateľa, ktorý import vedome potvrdil. Ak by sa to potvrdilo, závažnosť by bola nízka.
- **Oprava (urobená):** id musí byť v rozsahu `1..Backup.MAX_ID` (`Int.MAX_VALUE / 5 − 1`). Pribudol regresný test `backupRejectsIdOutsideIntRange`.

## Zamietnuté (nie sú to bezpečnostné chyby)

| Tvrdenie | Prečo zamietnuté | Čo sme aj tak urobili |
|---|---|---|
| Vydanie obsahuje ladiaci (debuggable) APK | `run-as` aj debugger vyžadujú ADB autorizované vlastníkom odomknutého zariadenia. Ten má rovnaký prístup aj cez UI a export. | README to priznáva; podpísané release zostavenie je v pláne. |
| Akcia „Hotovo“ funguje zo zamknutej obrazovky | Mení len vlastné, nevýznamné počítadlo vlastníka; je vratná; receiver je neexportovaný a `PendingIntent` nemenný. | Opravená **chyba správnosti**: akcia teraz nesie deň notifikácie, takže stará notifikácia po polnoci neoznačí nový deň. |
| Import 2 500 pripomienok prekročí limit alarmov | Týka sa len spoľahlivosti pre používateľa, ktorý import spustil. | Plánovanie každého alarmu je v `try/catch`; jeden zlyhaný alarm nezastaví ostatné ani nespôsobí hlásenie „import zlyhal“. |

## Overené ochrany

- `RescheduleReceiver` (exportovaný kvôli systému) spracuje len povolené akcie. Jeho jediný účinok je idempotentné preplánovanie.
- CSV export neutralizuje vzorce (`= + - @ \t \r`) a úvodzovky.
- Import: limit 5 MiB a 500 návykov, kontrola formátu, verzie, dĺžok, rozsahov, dátumov a väzieb. Zápis prebehne v jednej transakcii, takže pri chybe sa nič nezmení. Extrémne vnorený JSON (`StackOverflowError`) je ošetrený.
- CI: `permissions: contents: read`, zápis len v release jobe na značkách `v*`, `persist-credentials: false`, žiadne tajomstvá v repozitári.

## Odporúčané spevnenie (zatiaľ neurobené)

- Pripnúť GitHub Actions na SHA a zapnúť Gradle dependency verification.
- Vydávať `assembleRelease` podpísaný stabilným kľúčom z CI secrets. Dnes môže mať každé vydanie iný debug kľúč, takže aktualizácia môže vyžadovať preinštalovanie; pred ním treba urobiť zálohu.
- Voliteľne `setAuthenticationRequired(true)` pre akciu „Hotovo“ (Android 12+).

## Neskontrolované (odložené kritikom pokrytia)

1. Exportovaná `MainActivity` a navigačné trasy `habit/{id}`, `edit/{id}`: či ich iná aplikácia vie otvoriť cez deep-link extras v NavControlleri.
2. Prenos dát na nové zariadenie (`data_extraction_rules.xml` vylučuje len cloud). Alarmy sa po obnove naplánujú pri prvom otvorení aplikácie (opravené po audite).
3. Obsah notifikácie na zamknutej obrazovke (názov návyku; riadi ho systémové nastavenie súkromia notifikácií).
