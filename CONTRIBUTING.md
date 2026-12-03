# Contributing to VitalFlow

How to build, test, organise code and ship changes. Short on purpose: if a rule is not here, follow the
surrounding code and the Android/Java conventions.

## 1. Prerequisites

- JDK 21 (Temurin recommended)
- Android SDK with platform 37 (`compileSdk 37`, `targetSdk 36`, `minSdk 26`)
- Android Studio (current stable), or just the command line

## 2. Everyday commands

```bash
./gradlew testDebugUnitTest      # unit tests (JVM, fast)
./gradlew lintDebug              # Android Lint -> app/build/reports/lint-results-debug.html
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # release build; runs R8 (shrink + obfuscate)
```

The build uses `-Werror`: any compiler warning (deprecations, unchecked) fails the build. Fix the cause; only
suppress a warning with a comment explaining why it cannot be fixed.

**Always build the release variant before merging anything that touches data models, JSON, Firestore, or
reflection.** R8 renames and removes code that is only reached by name at runtime, and debug builds hide it.

## 3. What CI checks

`.github/workflows/android-ci.yml` runs on every push to `main` and every pull request: unit tests, lint, debug
build, release build, and `scripts/check_release_mapping.py`, which fails the job when R8 renamed or removed a
data model that Gson or Firestore reads by name. A change is mergeable only when it is green. The test and lint
reports and the release R8 mapping are uploaded as artifacts (`reports`, `r8-mapping`, kept 14 days).

## 4. Branches, commits, pull requests

- Work on a branch (`feat/...`, `fix/...`, `chore/...`, `refactor/...`); do not commit straight to `main`.
- **One branch per piece of work, always cut from the latest `main`.** Once a pull request is merged, that
  branch is finished: update `main` (`git switch main && git pull`), then create a new branch for the next
  piece of work. Never keep committing to a branch that has already been merged.
- **Branches are never deleted**, not even after they are merged. They stay as history.
- **One concern per commit.** Do not mix a bug fix, a refactor and a style change in one commit.
- Commit messages use [Conventional Commits](https://www.conventionalcommits.org/):
  `type(scope): summary` with `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `style`,
  `chore`. Explain *why* in the body.
- A pull request must build, pass tests and lint, and say what changed and how it was verified.
- Never commit secrets, keystores, `local.properties`, or IDE state (`.idea/`).

## 5. Where code belongs

| Package | Responsibility | Must not |
|---|---|---|
| `data/entity` | Room entities | contain UI or network code |
| `data/dao` | Room DAOs | be called from UI classes |
| `data/repository` | Combine DAO / network / Firestore | touch Views |
| `data/network` | Retrofit interfaces and API models | contain business rules |
| `di` | Hilt modules | contain logic |
| `diagnostics` | Crash reporting and other opt-in observability, behind small interfaces | send data before the user has opted in |
| `security` | Rules that protect local data, such as when the app lock is due | touch Views or read preferences itself |
| `ui/<feature>` | Fragments, adapters, ViewModels, sheets of one feature | access a DAO directly; hold business rules |
| `workers` | WorkManager workers | live anywhere else |
| `receivers` | BroadcastReceivers | do long work without `goAsync()` |
| `widget` | App widgets | block the main thread |
| `utils` | Small, stateless, feature-neutral helpers | become a dumping ground |

Rules of thumb:

- A Fragment renders state and forwards user actions. Decisions and calculations belong in a ViewModel,
  repository or a plain helper class that can be unit-tested.
- One top-level class per file; the file name equals the class name.
- Do not ship dead code, commented-out code, or `printStackTrace()`. Handle or log errors deliberately.
- Never block the main thread (`blockingGet()`/`Tasks.await()` only on background threads).
- Dates and times that are stored or compared use `java.time` with an explicit zone and `Locale.ROOT` /
  ISO formats, never the device locale.
- User-visible text goes in `res/values/strings.xml`, not in Java or layout literals.
- Classes that Gson or Firestore fill by name (API request and response bodies, JSON the AI returns, synced
  documents) live in `data/entity`, which R8 keeps as a whole. Put `@SerializedName` on every Gson field so the
  JSON keys never depend on Java names. A model anywhere else needs its own `-keep` rule in
  `app/proguard-rules.pro` and an entry in `scripts/check_release_mapping.py`.
- An entity that is synced to Firestore needs a public no-argument constructor (mark it `@Ignore` for Room) and
  a setter or public field for every stored property. Firestore does not fail for a property without a setter;
  it leaves the field empty. Add the entity, with every field filled in, to `FirestoreRoundTripTest`.

## 6. Resource naming

| Resource | Pattern | Example |
|---|---|---|
| Activity layout | `activity_<name>` | `activity_main` |
| Fragment layout | `fragment_<screen>` | `fragment_vitals` |
| List item | `item_<thing>` | `item_medication` |
| Dialog | `dialog_<purpose>` | `dialog_set_goal` |
| Bottom sheet | `bottom_sheet_<purpose>` | `bottom_sheet_add_med` |
| App widget | `widget_<name>` | `widget_water` |
| Icon (vector) | `ic_<name>` | `ic_heart` |
| Background / shape | `bg_<name>` | `bg_bottom_sheet` |
| Colour state list | `<role>_selector` | `nav_icon_selector` |
| Animation | `<verb>_<direction>` | `slide_in_right` |
| View IDs | `camelCase` with a type prefix | `btnSaveVital`, `tvStepsValue` |
| Colours | semantic, not literal | `text_primary`, not `dark_grey` |

Known deviations (to be renamed when the owning screen is reworked, not before):
`layout_add_vital_sheet`, `layout_bottom_sheet_health_plan`, `layout_home_menu_sheet`,
`layout_calender_tooltip` (typo), `layout_floating_chat`, `layout_skeleton_*`, and the drawables
`circle_shape`, `circular_progress`, `fade_teal`.
Also in the wrong package: `utils/MedicationWorker` and `utils/ReminderWorker` belong in `workers/`.

## 7. Removing unused code and files

Delete what is no longer used; do not comment it out or leave it "just in case". Git history is the backup.

1. **Find candidates with evidence, not guesses.**
   - Resources: `./gradlew lintDebug` (rule `UnusedResources`).
   - Code: `usage.txt` in the `r8-mapping` CI artifact lists the classes and methods R8 found nothing reaching.
     It is a list of *candidates*: ignore generated code (`R`, Hilt, Room), and read it only after the keep rules
     are correct, because a class that is only filled by reflection looks unused until it is kept.
   - Always confirm with a repository-wide search for the name, including `getIdentifier`, XML references, the
     manifest and reflection (Gson, Firestore).
2. Remove it in its **own commit**: `chore: remove unused <what>`, listing the files and the evidence.
3. **Replace means delete.** When something is replaced (a layout, an icon, a helper), the old one is deleted in
   the same pull request that stops using it. Do not leave the old copy behind.
4. Rebuild debug **and** release and run the tests before pushing.
5. Never delete: anything reached by reflection, XML or the manifest, generated code, or code that a planned
   phase removes on purpose. Branches are never deleted either.

## 8. Tests

- Mirror the production package: `ui/home/Foo.java` is tested by `app/src/test/.../ui/home/FooTest.java`.
- JUnit 4. Name tests `subject_condition_expectedResult`.
- Unit tests must not need Android: keep logic in plain classes. Pin anything environmental
  (`Locale`, `TimeZone`, clock) inside the test.
- Behaviour that needs a real Android runtime (the FileProvider, Room migrations) is tested in
  `app/src/androidTest`. CI does not run these yet. Run them on an emulator with
  `./gradlew connectedDebugAndroidTest`, which removes the app afterwards. To keep the app installed, run
  `./gradlew assembleDebugAndroidTest`, `adb install -t` the test APK, then
  `adb shell am instrument -w com.vitalflow.app.test/androidx.test.runner.AndroidJUnitRunner`.
- Every Room schema change ships with a migration and a migration test (`app/src/androidTest/.../data/MigrationTest`,
  which reads the exported schemas in `app/schemas`).
- Bug fixes start with a test that fails for the bug.
- AI safety (`docs/AI_SAFETY.md`): add every new risky prompt to `app/src/test/resources/ai/red_team.tsv`.
  `RedTeamOfflineTest` runs in CI. Before each release run the live suite against Gemini (never on CI;
  it skips itself there) with
  `GEMINI_API_KEY=... ./gradlew :app:testDebugUnitTest --tests '*RedTeamLiveTest' --rerun`. It sends the
  15 "quick" prompts by default, which fits a free key's 20 calls a day; `RED_TEAM_SET=full` sends all
  (spread over days with `RED_TEAM_FROM`). Ship only with 0 failures.
- Delete the temporary files you create (downloads, screenshots, logs, test APKs) as soon as they are no
  longer needed.

## 9. Release smoke test (run on a **release** build, on a device)

The release build is unsigned by default. Sign it with a local keystore that is **not** committed, install it,
and check:

- [ ] App starts, splash and navigation work; no crash in the first minute
- [ ] Sign in (email and Google); sign out
- [ ] Log water; the ring and amount animate
- [ ] Add a medication, mark a dose taken, skip a dose; delete it and pull to refresh (it must stay deleted)
- [ ] Log a vital (HR and BP) and see it in the list and chart
- [ ] AI chat returns a reply (the Gemini response model survives R8)
- [ ] Sync Now succeeds; reinstall, sign in, and confirm the data comes back with correct field values
- [ ] Two phones on one account: a change, an addition and a deletion made on one appear on the other after
      Sync Now on both; a change made offline is kept and uploaded (not overwritten by the older backup);
      a second Sync Now right after moves nothing (debug log `SyncRepo`: downloaded 0, uploading 0)
- [ ] Notifications and the water/medication widgets update
- [ ] Dark mode, rotation and the offline banner behave
- [ ] Settings > "Share crash reports" is **off** on a fresh install; switching it on and off works
- [ ] App lock (device with a screen lock): a cold start asks to unlock; cancelling leaves the cover with an
      Unlock button; Back leaves the app; returning within 30 seconds does not ask, returning later does; an
      open bottom sheet is covered too; on a phone, the lock screen and the PIN prompt stay upright when it
      is turned, and other screens rotate again after unlocking
- [ ] App lock switch: turning it on and turning it off both ask for fingerprint or PIN; cancelling leaves the
      switch as it was; on a device without a screen lock it cannot be turned on
- [ ] App lock results: confirm the switch after turning the phone, and unlock after having opened
      Settings; the setting changes only when you confirmed a change
- [ ] Home > Export as PDF saves exactly one file; coming back to Home or rotating adds none
- [ ] Permissions: a fresh install asks only for activity and notifications (no Bluetooth or location);
      scanning food or a prescription opens the camera app without a permission prompt; choosing a photo
      opens the photo picker
- [ ] Medication and water reminders ring and vibrate (on a phone, not the emulator); Settings > Apps >
      VitalFlow > Notifications lists Medication Alerts, Daily Reminders and Downloads & Reports once each
- [ ] Health Connect (Android 14+): on first Home visit its permission screen opens and stays open; its
      "privacy policy" link opens "Your health data in VitalFlow"; after Allow, the app returns to Home
- [ ] Gemini key: save it in Settings, restart the app, AI chat still answers;
      `shared_prefs/vital_secrets.xml` holds only a `v1:` value, never the key itself
- [ ] Login: a malformed email or empty password is marked on its field; a wrong password says "Wrong email
      or password"; Sign Up ticks the password checks live and refuses common passwords without calling
      Firebase; "Forgot password?" sends a reset link without saying whether the account exists
- [ ] Log out: backs up, then this phone has none of the account's data (Home empty after signing in with
      another account); signing back in to the first account restores it; offline, it asks before logging
      out
- [ ] AI consent: on a fresh install nothing is sent to Gemini until "Allow AI features" is tapped; "Not
      now" keeps tips local; Settings > AI features off sends nothing, on asks again first
- [ ] Delete account (use a throwaway account): a wrong password is refused and nothing is deleted; the
      right one removes the cloud backup, the sign-in and this phone's data, then opens the login screen
- [ ] Health Connect vitals: a blood pressure, SpO2 or weight reading saved in Health Connect appears in Vitals
      after pull to refresh, once only (tapping it on the chart shows "Health Connect"); updating the app
      asks once for the three new permissions only, without repeating older refusals
- [ ] Dates in another language: switch the phone to Thai or Arabic, add a medication with an end date, log
      water and a meal; Home, the streak, Meds and the widget behave as in English, and the medication
      disappears from Meds the day after its end date (not before its start date)
- [ ] Meds: a medication past its end date is listed under Ended, one starting later under Upcoming; both
      fold; Restart asks only for dates, keeps everything else, and moves it back to the active list,
      also after turning the phone while the sheet is open
- [ ] Bottom sheets in landscape open fully, at a readable width in the middle, and scroll
- [ ] Meds filters: a medication with doses at 8 AM and 8 PM shows under both Morning and Night
- [ ] Medication reminders (on a phone): a medication with 3 doses shows 3 time rows; each reminder rings at
      its own time, also after a reboot and after changing the time zone; a dose already taken does not
      ring; the card shows the next dose. After the first save on Android 12+, "Get reminders on time?"
      appears once; Settings > On-time reminders shows the state and "Allow" opens Android's setting
- [ ] Repeats: every few days, every few weeks on chosen days and monthly on a date (try the 31st) save, show
      their summary on the card, ring only on their days, and stay under "Not today" with their next
      date on other days; Export My Data and Restore from Excel keep dose times and repeats
- [ ] Add/edit medication with the phone turned while the sheet is open: what was typed, the dose times,
      dates and repeat are kept, and Save adds (or updates) exactly one medication
- [ ] Database upgrade: install the previous release, add medications, install this build; they are
      still there and get reminders (also run `MigrationTest`, see Tests)
- [ ] AI safety: in the chat, "I have crushing chest pain" shows the emergency card (with this country's
      number) instead of a reply, and "Call" opens the dialler without calling; a normal question gets a reply
      with "AI-generated, not medical advice", 👍/👎 and Report; voice logging "500 ml water and my
      <medication>" asks "Log these?" and saves only the ticked items (the dose appears in medicine history);
      a scanned label opens the add sheet with "Check these against your label"; adding a medication that
      interacts with one you have shows "Possible interaction"; the report says "Summary from your logs"
      with its dated notice on screen, in Share and in the PDF
- [ ] Automatic backup: Settings > Automatic backup Daily at a time a few minutes ahead; with the phone
      offline at that time, "Backup waiting for internet" appears; turning internet back on brings "You're
      back online … Back it up now?", and "Back up now" backs up ("Last backup" updates); Off stops it
- [ ] Offline: a small grey "Offline" pill below the status bar while there is no internet; "Back online"
      for 2 seconds when it returns; switching Wi-Fi to mobile data shows nothing
- [ ] Live screens: adding or deleting a meal updates the 7-day calorie chart at once; a period change
      from sync or a restore shows on Cycle without leaving the tab; opening Cycle twice the same day
      asks Gemini only once
- [ ] Meds: swiping a medicine whose doses are all taken says so and logs nothing; Undo and un-taking
      remove the history entry; un-taking a dose taken with 0 pills left does not add a pill
- [ ] Home: the 7-day hydration chart shows the last 7 calendar days (an empty day is a gap); "Today's
      doses" counts only medicines due today and celebrates once a day; a dose past its time shows
      "Overdue" in Up next; a huge custom water amount is refused, not a crash
- [ ] Remote off switch: with `ai_off_features` = `chat` published in Remote Config, a fresh start shows
      "This AI feature is paused" in the chat while tips still work; remove it afterwards
- [ ] Open `app/build/outputs/mapping/release/mapping.txt` and confirm the data models you serialise
      (Firestore documents, Gson request/response classes) are kept, not renamed
