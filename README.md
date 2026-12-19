<p align="center">
  <img src="docs/banner.svg" alt="CallGuard: spam call blocker for Android" width="100%">
</p>

<p align="center">
  <a href="https://github.com/lawilap/callguard/actions/workflows/ci.yml"><img src="https://github.com/lawilap/callguard/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-3ddc84" alt="Android 12+">
  <img src="https://img.shields.io/badge/Kotlin-Compose-7f52ff" alt="Kotlin and Compose">
  <img src="https://img.shields.io/badge/accounts-none-555" alt="No account">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-blue" alt="Apache-2.0"></a>
</p>

<p align="center">
  <b>Blocks robocalls and spoofed numbers using the FCC's public complaint data and your carrier's caller-ID check.<br>
  Your contacts never leave the phone, because CallGuard never reads them.</b>
</p>

![Three screens: protection status and spam database, a number lookup showing 38 FCC complaints, and the settings](docs/screens.webp)
<sub>Real screens from a Galaxy S26 Ultra. The looked-up number is 1-800-RED-CROSS: real charities collect FCC complaints too, which is why
the threshold is adjustable and your allow list wins over everything.</sub>

## How a call is decided

Android hands every call from a number that isn't in your contacts to CallGuard before it rings.
The first rule that matches wins:

```mermaid
flowchart LR
    A[Incoming call<br>from a non-contact] --> B{Your allow list?}
    B -- yes --> R[Ring]
    B -- no --> C{Your block list?}
    C -- yes --> X[Block]
    C -- no --> D{Hidden number?}
    D -- yes --> H[Your setting]
    D -- no --> E{Caller ID failed<br>STIR/SHAKEN?}
    E -- yes --> X
    E -- no --> F{FCC complaints<br>at or above threshold?}
    F -- yes --> X
    F -- no --> G{Neighbor spoofing?<br>optional}
    G -- yes --> X
    G -- no --> R
```

A call that rings gets a caller card over the ringing screen: location, complaint count, and a
**Who is this?** link that opens a free people-search page in your browser. A blocked call is rejected
(or silenced, so it can still leave voicemail) and shows up in **Recents** with the reason.

## Why CallGuard

| | Truecaller-style apps | CallGuard |
|---|---|---|
| Account | Phone number sign-up | None |
| Your contacts | Uploaded to build their name database | Never read (no contacts permission) |
| Spam data | Their users' reports | FCC consumer complaints, ~110k numbers over 2 years |
| Cost | Ads or subscription | Free |

What it can't do: name unknown personal mobiles. Truecaller can because millions of people upload
their address books; nothing that respects privacy can match that. The research behind these choices,
including what was tried and dropped, is in [RESEARCH.md](RESEARCH.md).

## Install

Download the APK from [Releases](https://github.com/lawilap/callguard/releases), open it, and allow
installing from your browser when Android asks. Then open CallGuard and turn on **Screen incoming calls**.

Or build it yourself (JDK 21, Android SDK):

```bash
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Permissions, and why

| Permission | Why | Required |
|---|---|---|
| Call screening role | Lets Android ask CallGuard about calls from non-contacts | Yes |
| Internet | The daily FCC download, nothing else | Yes |
| Display over other apps | The caller card on the ringing screen | No, falls back to a notification |
| Notifications | "Blocked (408) 555-0199" notices | No |
| Phone state | Takes the caller card down when ringing stops | No |

There is no contacts permission. Contacts always ring, and CallGuard never sees them.

## What leaves your phone

One HTTPS request a day to `opendata.fcc.gov` for the complaint list. No analytics, no crash reporting,
no account. The **Who is this?** and **Search web** buttons open your browser only when you tap them.

## Keys you'll need

None. The FCC dataset is public and needs no key.

## Limits

- Robocallers rotate numbers. A complaint list catches repeat offenders, not a number first used this
  morning; the STIR/SHAKEN and neighbor-spoofing checks cover part of that gap.
- FCC complaints are unverified, and legitimate callers get reported too. That's why the threshold is
  adjustable and your allow list wins over everything.
- US numbers only for the spam data. Location lookup works for any country.

How the code is laid out: [ARCHITECTURE.md](ARCHITECTURE.md).

## License

Apache-2.0 for the code (see [NOTICE](NOTICE)). Complaint data comes from the FCC's public
[Consumer Complaints dataset](https://opendata.fcc.gov/Consumer/CGB-Consumer-Complaints-Data/3xyp-aqkj).
