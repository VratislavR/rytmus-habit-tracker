# Rytmus 🔥 – sledovanie návykov pre Android

**Rytmus** je jednoduchá, súkromná a offline aplikácia na budovanie návykov. Nastavíš si, čo chceš robiť každý deň (alebo len v niektoré dni), odklikávaš splnené, sleduješ série a mesačný prehľad v štýle tabuľky – a pre každý návyk si určíš vlastné časy pripomienok.

> Malé kroky každý deň, v pravidelnom rytme, robia veľkú zmenu.

[![Android CI](https://github.com/VratislavR/rytmus-habit-tracker/actions/workflows/android.yml/badge.svg)](https://github.com/VratislavR/rytmus-habit-tracker/actions/workflows/android.yml)

---

## Funkcie

### Návyky
- **Ľubovoľné návyky** s názvom, ikonou (emoji) a farbou z 8-farebnej palety.
- **Plán po dňoch**: každý deň, pracovné dni, víkend alebo vlastný výber dní (po–ne).
- **Dva typy cieľa**:
  - *splnené / nesplnené* (napr. „Meditovať“),
  - *počet za deň s jednotkou* (napr. „Piť vodu – 8 pohárov“, „Kroky – 10 000“).
- **Inšpirácia** – 10 hotových šablón (voda, čítanie, pohyb, meditácia, kroky, spánok, bez sladkostí, denník vďačnosti, cudzí jazyk, bez mobilu pred spaním).
- **Archív** – návyk môžeš odložiť bez straty histórie a neskôr obnoviť.

### Pripomienky (notifikácie)
- **Až 5 časov pripomienok pre každý návyk zvlášť.**
- Pripomienka príde **len v naplánované dni** a **len ak návyk ešte nie je splnený**.
- Tlačidlo **„Hotovo“ priamo v notifikácii** – návyk splníš bez otvorenia aplikácie.
- **Presné pripomienky** (Android 12+), ak ich povolíš; inak s toleranciou do 10 minút.
- Pripomienky sa obnovia po reštarte telefónu, aktualizácii aplikácie aj po zmene času či časového pásma.
- Povolenie na notifikácie aplikácia pýta až vtedy, keď si pridávaš prvú pripomienku.

### Prehľad a štatistiky
- **Obrazovka Dnes** – kruhový ukazovateľ dňa, zoznam dnešných návykov, ťuknutie = splnené, +/− pri počítaných návykoch.
- **Týždenný pás** – doplnenie alebo oprava posledných 7 dní.
- **Mesačná mriežka** (inšpirovaná tabuľkovými habit trackermi) – riadok = návyk, stĺpec = deň, ťuknutím deň splníš/zrušíš; úspešnosť každého návyku aj celého mesiaca.
- **Detail návyku** – aktuálna séria 🔥, najdlhšia séria, úspešnosť za 30 dní, počet splnených dní a **heatmapa posledných 20 týždňov** v štýle GitHubu.
- Séria sa **neprerušuje** dňami mimo plánu ani nesplneným dneškom (deň ešte neskončil).

### Dáta a súkromie
- **Bez internetu** – aplikácia nemá povolenie `INTERNET`; žiadne účty, reklamy, analytika.
- **Záloha do JSON** a **obnovenie zo zálohy** (súbor si uložíš, kam chceš – Disk, USB, e-mail).
- **Export do CSV** pre Excel / Google Sheets (s ochranou proti CSV formula injection).
- Cloudová záloha Androidu je vypnutá; prenos na nový telefón (kábel / Wi-Fi) funguje.

### Dizajn a prístupnosť
- Material Design 3, svetlá aj tmavá téma, teplá terakotová paleta.
- Zobrazenie cez celý displej (edge-to-edge).
- **Adaptívna navigácia** – spodná lišta na telefóne, bočný rail na tablete / rozloženom skladacom telefóne.
- Dotykové plochy ≥ 48 dp, popisy pre TalkBack, podpora veľkého písma.
- Slovenčina vrátane správnych množných čísel (1 deň, 2 dni, 5 dní).

## Inštalácia

1. Otvor [Releases](https://github.com/VratislavR/rytmus-habit-tracker/releases) a stiahni najnovší `rytmus-vX.Y.Z.apk`
   (alebo artefakt `rytmus-debug-apk` z posledného behu v záložke [Actions](https://github.com/VratislavR/rytmus-habit-tracker/actions)).
2. V telefóne povoľ inštaláciu z neznámych zdrojov pre prehliadač alebo správcu súborov.
3. Nainštaluj APK. Vyžaduje **Android 8.0 (API 26)** alebo novší.

> APK z Releases je zatiaľ podpísaný ladiacim (debug) kľúčom – vhodný na osobné používanie, nie na Google Play.

## Zostavenie zo zdrojového kódu

Požiadavky: JDK 17+ (odporúčané 21), Android SDK s platformou 37.1, Gradle 9.9.3.

```bash
gradle assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
gradle testDebugUnitTest      # unit testy logiky (série, pripomienky, záloha)
gradle lintDebug              # Android lint
```

Alebo projekt otvor v **Android Studio** a spusti konfiguráciu `app`.
Každý push na `main` automaticky zostaví APK, spustí testy a lint v GitHub Actions; značka `v*` vytvorí vydanie s APK.

## Technológie

| Oblasť | Použité |
|---|---|
| Jazyk | Kotlin 2.5 (vstavaný Kotlin v AGP 9) |
| UI | Jetpack Compose, Material 3, adaptívna navigácia (`NavigationSuiteScaffold`) |
| Navigácia | Navigation Compose |
| Dáta | Room (SQLite), Kotlin Flow |
| Pripomienky | `AlarmManager` + `BroadcastReceiver`, `NotificationCompat` |
| Build | Android Gradle Plugin 9.5, version catalog, R8 pre release |
| CI | GitHub Actions (testy, lint, APK, vydania) |

## Architektúra

Jeden modul `app`, rozdelený podľa vrstiev:

```
app/src/main/java/sk/rezo/rytmus/
├── RytmusApp.kt            # Application + jednoduchý DI kontajner
├── MainActivity.kt         # navigácia (Dnes / Prehľad / Nastavenia, detail, úprava)
├── data/
│   ├── Model.kt            # Room entity Habit, Entry, DAO, databáza
│   ├── HabitRepository.kt  # jediný zdroj pravdy, plánuje pripomienky pri uložení
│   ├── Stats.kt            # čistá logika: série, najdlhšia séria, úspešnosť
│   └── Backup.kt           # JSON záloha s validáciou, CSV export
├── reminders/
│   └── Reminders.kt        # plánovač alarmov, notifikácie, receivery
└── ui/                     # obrazovky (Compose) + ViewModely, téma v ui/theme
```

Tok dát je jednosmerný: Room → `Flow` → ViewModel (`StateFlow`) → Compose; akcie idú späť cez ViewModel do repozitára.
Podrobnosti dizajnu sú v [docs/DESIGN.md](docs/DESIGN.md).

## Bezpečnosť

- Žiadne sieťové povolenie, žiadne tretie strany.
- `ReminderReceiver` nie je exportovaný; `PendingIntent`y sú `FLAG_IMMUTABLE` s explicitným komponentom.
- `RescheduleReceiver` je exportovaný len kvôli systémovým broadcastom a ignoruje iné akcie.
- Import zálohy je považovaný za nedôveryhodný vstup: limit 5 MB, kontrola formátu, rozsahov, dĺžok a väzieb; pri chybe sa nič nezmení.
- Výsledky bezpečnostného auditu: [docs/SECURITY-AUDIT.md](docs/SECURITY-AUDIT.md).

## Plány do budúcna

- Widget na plochu, anglická lokalizácia, týždenné ciele („3× týždenne“), poznámky k dňu, podpísané release zostavenie pre Google Play.

## Autor

**Vratislav Režo** – návrh a vývoj.

## Licencia

[MIT](LICENSE) © 2026 Vratislav Režo
