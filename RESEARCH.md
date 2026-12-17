# CallGuard research log

Date: 2026-11-09. Goal: a Truecaller-class caller ID and spam blocker for a US phone with no monthly fee.

## What Truecaller actually is

Two separate things:

1. **Spam blocking**: a list of numbers many people reported, plus auto-block.
2. **Names for unknown callers**: built from the address books its users upload. If anyone who has your number
   saved installs Truecaller, your name is in its database. This is the moat, and nobody else has it.

Part 1 can be rebuilt for free. Part 2 cannot be rebuilt at all; it can only be bought (CNAM) or taken
(Truecaller's private API).

## Ideas considered

| Idea | Finding | Decision |
|---|---|---|
| Unofficial Truecaller API wrappers (CallerPy, truecallerpy, truecallerjs) | They log in as you with your real Truecaller account and call its private app API. Against Truecaller's terms, the login response has a `suspended` field for a reason, and the sibling project `trunofficial` is marked "NOT WORKING ANYMORE". A call screener that silently stops identifying callers is worse than none. | **Rejected.** Also against this project's one hard rule: never depend on another app's private backend. |
| Open-source clients on that API (Benojir/Caller-ID) | Same backend, same problems. | Rejected. |
| Python backend on a home server | Not needed. The phone can fetch the spam data itself in one request (below). A server would only add something that can be down when a call comes in. | **Skipped.** |
| Free community / government spam lists synced daily | Works. See data sources. | **Adopted.** |

## Data sources tested

| Source | Test result (2026-11-09) | Used |
|---|---|---|
| **FCC consumer complaints** (`opendata.fcc.gov`, dataset `3xyp-aqkj`, Socrata) | No key. The server aggregates for us: one GET grouping "Unwanted Calls" complaints by caller number over 2 years returned ~110k rows, 6.8 MB, in 3.4 s. On the phone: 109,202 numbers after cleaning. | **Yes, the spam database.** |
| FTC Do Not Call complaints API (`api.ftc.gov/v0/dnc-complaints`) | Bigger feed, but: needs a data.gov key, 50 rows per page, demo key allows 10 requests/hour, the documented date filter returned 0 rows for a populated day, default order starts in 2020, and some rows are garbage (company names in the phone field). | No. Revisit with a real key if FCC coverage proves thin. |
| FTC daily CSV files (`ftc.gov`) | Every `www.ftc.gov` URL returned 404 to a non-browser client. A phone would hit the same wall. | No. |
| CallShield database (GitHub, MIT) | 51k curated numbers, but the stable file is 51 MB of JSON and it is one hobbyist's hosting. | No. |
| Android STIR/SHAKEN status (`Call.Details.getCallerNumberVerificationStatus`) | Built into Android 11+. The carrier tells the phone when caller ID failed verification. Free, live, no database. | **Yes.** |
| libphonenumber offline geocoder | City/state (or country) for any number, offline. | **Yes**, for the caller's location. |
| CNAM lookup (the carrier caller-name database) | The only legitimate source of names. Telnyx $0.003/lookup (business email required to sign up), SignalWire $0.008, Twilio $0.01 (personal sign-up, 100 free trial lookups). | Not for now: every lookup costs money. Revisit for names. |

## Prior art

- **CallShield** (github.com/SysAdminDoc/CallShield, MIT, updated the day of this research): US-focused, FCC+FTC
  data, 30+ detection layers, overlay. If you want a finished app today, install that. It has no caller names either.
- SpamBlocker (aj3423), Yet Another Call Blocker, Saracroche (France only): same family, no names.

None of the open-source apps name unknown callers, for the reason above.

## Honest limits

- **Names.** The app shows number, location and complaint count, never a name. CNAM, the only paid source, is good
  for businesses and landlines and patchy for personal mobiles (often just "WIRELESS CALLER" or a city). Nothing
  legitimate matches Truecaller on personal mobile numbers.
- **Spam lists lag.** Robocallers rotate numbers. A complaint list catches repeat offenders, not a number first
  used this morning. The spoofed-caller-ID and neighbor-spoofing checks cover part of that gap.
- FCC complaints are unverified, and legitimate callers get reported too (the Red Cross line has 43). Hence the
  threshold setting and the allow list.

## Sources

- https://opendata.fcc.gov/Consumer/CGB-Consumer-Complaints-Data/3xyp-aqkj
- https://www.ftc.gov/developer and https://catalog.data.gov/dataset/do-not-call-dnc-reported-calls-data-api
- https://telnyx.com/pricing/number-lookup , https://signalwire.com/pricing/lookup ,
  https://support.twilio.com/hc/en-us/articles/360051670533-Getting-Started-with-CNAM-Caller-ID
- https://github.com/sumithemmadi/truecallerpy , https://github.com/ritiek/trunofficial
- https://github.com/SysAdminDoc/CallShield , https://f-droid.org/packages/spam.blocker ,
  https://f-droid.org/packages/com.cbouvat.android.saracroche/
