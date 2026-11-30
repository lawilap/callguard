# CallGuard

A spam call blocker for Android that needs no account and no server. Work in progress.

The plan: block calls from numbers with complaints in the FCC's public unwanted-call data, and calls
whose caller ID failed the carrier's STIR/SHAKEN check. Contacts are never read, so they always ring.
Why these data sources and not others: [RESEARCH.md](RESEARCH.md).

```bash
./gradlew testDebugUnitTest
```

Apache-2.0, see [NOTICE](NOTICE).
