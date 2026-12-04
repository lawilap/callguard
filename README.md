# CallGuard

A spam call blocker for Android 12+. No account, no server, and it never reads your contacts.

- Blocks numbers with FCC unwanted-call complaints (about 110,000 numbers over two years, refreshed daily)
- Blocks calls whose caller ID failed your carrier's STIR/SHAKEN verification
- Contacts always ring: Android only asks CallGuard about numbers that aren't in your contacts

## Install

Download the APK from Releases, open CallGuard, and turn on **Screen incoming calls**. Or build it:

```bash
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## What leaves your phone

One request a day to `opendata.fcc.gov` for the complaint list. Nothing else.

## Keys you'll need

None. The FCC dataset is public.

Research notes: [RESEARCH.md](RESEARCH.md). Apache-2.0, see [NOTICE](NOTICE).
