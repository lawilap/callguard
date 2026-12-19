# CallGuard architecture

One Android app, no server. Package `io.github.lawilap.callguard`, Kotlin + Compose, min Android 12.

## Flow of an incoming call

```
call from a non-contact
  -> Android binds Screener (CallScreeningService)          contacts never reach us: they just ring
  -> decide(number, STIR status, spam row, your rules, settings)
  -> respondToCall: ring / reject / silence
  -> ring:   caller card over the ringing screen (or a notification if overlay is off)
     block:  quiet "Blocked ..." notification
  -> row written to the log (Recents tab shows every screened call, blocked or not)
```

`decide` order, first match wins: your allow list, your block list, hidden number, failed STIR/SHAKEN,
FCC complaints >= threshold, neighbor spoofing, otherwise ring.

## Files (`app/src/main/java/io/github/lawilap/callguard`)

| File | Job |
|---|---|
| `Engine.kt` | Pure logic: `decide`, `normalize`, FCC CSV row parser, `Config`. No Android, unit-tested. |
| `Db.kt` | SQLite (`SQLiteOpenHelper`): `spam`, `rules`, `log`. Settings in SharedPreferences. |
| `Sync.kt` | One GET to the FCC open-data server, swaps the `spam` table in a transaction. Daily WorkManager job. |
| `Info.kt` | Offline location and number formatting (libphonenumber), plus the free people-search link. |
| `Screener.kt` | The `CallScreeningService`, the overlay card, notifications. |
| `MainActivity.kt` | UI: Protect (setup, database, lookup), Recents, Lists, Settings. |

## Choices

- **No backend.** The FCC server does the aggregation; the phone stores the result. Nothing to host or keep up.
- **No contacts permission.** Android skips screening for contacts unless an app asks to read them. Not asking
  means contacts can never be blocked by mistake and the app never sees the address book.
- **Plain SQLite, not Room.** Three tables, a dozen queries.
- **Sync replaces the table.** Refuses to if the download has under 1,000 rows, so a bad response cannot wipe it.

## Known ceilings

- UI reads SQLite on the main thread (indexed single-row lookups). Noted at the top of `MainActivity.kt`.
- The overlay lives in the app process with no foreground service. If Android kills the process mid-ring the
  card disappears early. Add a short foreground service if that shows up on the phone.
- Call-waiting: a second call while you are already on one keeps its card up until the 45 s backstop.

## Build

```bash
./gradlew testDebugUnitTest assembleRelease
```

Release signing comes from `signing.file` in `local.properties` (see `app/build.gradle.kts`); without it the
release APK is unsigned. CI builds and tests the debug variant.
