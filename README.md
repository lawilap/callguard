# CallGuard

A spam call blocker for Android 12+. No account, no server, and it never reads your contacts.

- Blocks numbers with FCC unwanted-call complaints (about 110,000 numbers over two years, refreshed daily)
- Blocks calls whose caller ID failed your carrier's STIR/SHAKEN verification
- Your own allow and block lists, including prefixes like `408555*`
- A caller card over the ringing screen: location, complaint count, and what CallGuard decided
- Recents shows every screened call and why it rang or was blocked
- Contacts always ring: Android only asks CallGuard about numbers that aren't in your contacts

## Install

Download the APK from Releases, open CallGuard, and turn on **Screen incoming calls**. Or build it:

```bash
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## What leaves your phone

One request a day to `opendata.fcc.gov` for the complaint list. Nothing else, unless you tap
**Search web** or **Who is this?**, which open your browser.

## Keys you'll need

None. The FCC dataset is public.

Research notes: [RESEARCH.md](RESEARCH.md). Apache-2.0, see [NOTICE](NOTICE).
