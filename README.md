# VeShinantam

VeShinantam is a standalone, private, offline-first Android app for planning Torah learning and chazarah. This repository is an early native MVP foundation built with Kotlin, Jetpack Compose, Material 3, Room, and WorkManager.

The repository also contains a Kotlin/Compose Multiplatform Web companion. Android and web can use the same optional Supabase account with email/password authentication, preserve device-local offline data, and require an explicit choice before resolving divergent cloud and device copies.

The web Today view now mirrors Android's separate new-learning, chazarah-due-today, overdue-learning, overdue-chazarah, and completed-today sections. Sections are collapsible, overdue work shows its due date, and the synchronized sort preference supports scheduled, newest-due, and natural reference ordering in English or Hebrew. The browser re-evaluates the local date after midnight, resume, and time-zone changes without requiring a reload.

The web Calendar grid shows filter-aware incomplete, partial, and complete status for each day, including completed/total counts. Users can choose Gregorian or Hebrew as the primary calendar, navigate real Hebrew-month boundaries, see both calendar dates in every view, and apply schedule/type filters to both the grid and day details.

Web schedule management supports pause/resume, archive/restore, confirmed permanent deletion, and separate confirmed bulk completion of overdue learning or chazarah. Bulk completion records the browser-local completion date, instant, and time zone so Android and web retain equivalent history.

The web preset creator uses the complete shared Android catalog: all 13 programs, exact bilingual unit sequences, verified worldwide positions and dates, program cadence/exclusions, searchable earlier positions, current-section starts, weekend chazarah, and official Oraysa review behavior.

The web app is deployed automatically from `main` to [GitHub Pages](https://rosegmp.github.io/VeShinantam/).

## What is implemented now

- A four-tab Compose application shell with Today as the default screen
- Branded automatic light/dark color schemes
- English and Hebrew resources with RTL support
- Persistent in-app English/Hebrew interface switching with immediate RTL/LTR refresh, also applied to widgets and notifications
- An independent English, Hebrew, or bilingual sefarim-display preference used for learning references across Today, Calendar, material selectors, and the widget; schedule names remain single-language
- An optional in-app reader for precisely mapped daily assignments, loading licensed Hebrew and English editions from Sefaria on demand and retaining only license-permitted passages in a small device-local cache
- Sefaria reader text decodes the HTML entities present in some Tehillim verses, and Hebrew passages and references are rendered right-aligned
- Android page-based Mishnah Berurah assignments can open a user-selected HebrewBooks PDF locally; each chelek is calibrated once to its printed daf/amud sequence, while automated access to or downloads from HebrewBooks remain excluded by its terms
- Hebrew sefer references use Hebrew-letter numbering, including daf/amud notation such as `ברכות דף ב.`
- Consistent Ashkenazi transliteration in user-facing English references
- Room-backed Today tasks grouped into expandable sections, with past tasks completed today separated from overdue work
- Persistent, individually completable bilingual tasks with completion/undo history
- Room entities, DAO, versioned schema/migration, repository, and debug-only fixtures
- Custom schedule creation with single-language names and unit labels, start/finish dates, pace or finish-by planning, weekdays, missed-work behavior, optional chazarah overrides, preview, and save
- Offline preset programs for Daf Yomi Bavli, Oraysa, Dirshu Amud Yomi, Mishnah Yomis, Dirshu Mishnah Berurah, Yerushalmi Yomi (Vilna), Yerushalmi Yomi (Schottenstein), Rambam, Chofetz Chaim, Tehillim, Hachzek Pele Yoetz, Kitzur Shulchan Aruch Yomi, and Nach Yomi, with versioned worldwide positions and dated earlier-position selection
- Monthly Tehillim follows the Hebrew day of the month, repeats each month, and combines days 29 and 30 in a 29-day month; existing schedules update while preserving completed history
- Optional Friday/Shabbos chazarah for every preset and custom schedule, with Oraysa retaining its official daily and weekend pattern; additional interval chazaros remain independently configurable
- Structured custom material selection for Gemara, Mishnah, Mishnah Berurah, Kitzur, or Other; includes ordered from/to selectors, pre-populated unit lists, exact Gemara daf/amud endpoints, Mishnah mishnah/perek choice, and two-sided Mishnah Berurah page plus seif/siman choices backed by unit-specific structures
- Room-backed Calendar month browser with Gregorian/Hebrew dates, completion-status grid, schedule/type filters, unrestricted month navigation, and individual completion
- Schedule lifecycle management with future-only pace/weekday/start-date editing, pause, resume, archive, restore, separate confirmed bulk completion of past learning or chazarah, and confirmed permanent deletion
- Room-backed Progress overview with completion percentage, learning/chazarah totals, current and longest scheduled-day streaks, milestone badges, optional locally persisted goals, and a 30-day chazarah workload
- A pure scheduling engine and unit tests for pace/date distribution and chazarah rules
- Settings-backed daily aggregate reminders at a user-selected local time, with correct learning/chazarah counts, a Today-screen notification link, and automatic rescheduling after reboot, clock/time-zone changes, and app updates
- A localized home-screen widget listing today’s tasks and separately counting overdue learning and chazarah, refreshed after changes and at day rollover
- Versioned JSON backup and transactional restore through Android’s system file picker, covering schedules, tasks, completion history, exclusions, goals, and user preferences
- Optional Supabase account with a durable per-entity outbox, revisions, tombstones, deterministic conflict handling, and automatic network-constrained retries; rollout remains gated until the matching Android/web release
- Printable A4 schedule PDFs for any positive number of days starting today (7, 14, 30, 60, and 90 day shortcuts), localized for English/Hebrew and the selected sefarim and primary-calendar display, with one checkbox per task
- Signed HTTPS preset catalog updates can add or revise bilingual preset schedules without a new APK, with rollback protection, offline caching, daily optional checks, and a bundled fallback
- In-app update checks can download a newer signed GitHub release, verify its checksum and signer, and open Android's installer for user confirmation
- Exported Room schemas with on-device upgrade tests for every database version, plus committed compatibility fixtures for every supported backup format
- Repeatable device smoke and release-build scripts with clean-build reproducibility and SHA-256 verification
- Complete product specification, wireframes, and implementation roadmap in `docs/`

Schedules supports preset and custom-plan creation, Calendar provides a full month browser, and Progress summarizes live Room data. See `docs/ROADMAP.md` for the precise MVP boundary.

## Build

Prerequisites: Android Studio with Android SDK 36, JDK 17+, and internet access for the first dependency resolution. The app supports Android 7.0 (API 24) and newer.

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Open this directory directly in Android Studio. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

See `docs/RELEASE.md` for release-key setup, signed builds, verification, and private-distribution guidance.

## Project map

- `app/src/main/java/app/veshinantam/domain` — deterministic domain model and scheduling rules
- `app/src/main/java/app/veshinantam/data` — offline Room foundation
- `shared/src/commonMain/kotlin/app/veshinantam/shared/text` — shared Sefaria reference mapping, response parsing, and cache-license policy
- `app/src/main/java/app/veshinantam/ui` — Compose app shell and theme
- `app/src/main/java/app/veshinantam/notifications` — persisted daily reminder settings, scheduling, and aggregate notifications
- `app/src/test` — pure JVM scheduling tests
- `app/src/androidTest` — dependency-free on-device migration and end-to-end data-path smoke tests
- `scripts` — device smoke and reproducible release packaging
- `docs` — product specification, wireframes, Android roadmap, [web parity roadmap](docs/WEB_PARITY_ROADMAP.md), [parity matrix](docs/WEB_PARITY_MATRIX.md), and [browser QA matrix](docs/WEB_BROWSER_QA.md)

No code or assets are shared with any other project.
