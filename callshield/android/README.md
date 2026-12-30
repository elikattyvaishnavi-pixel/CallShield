# CallShield Native Android App (`CallShield.apk`)

This folder contains the **real, compiled, v2+v3-signed installable Android app**:

- **Built APK**: [`/home/mani/callshield/CallShield.apk`](../CallShield.apk) (`53 KB`, zero third-party SDK dependencies, zero `INTERNET` permission, `minSdk 26` / Android 8+, `targetSdk 34` / Android 14+)
- **Package ID**: `in.callshield.app` (`1.2.0`, `versionCode 3`)
- **Offline Build Script**: [`build_apk.sh`](build_apk.sh) (uses `aapt2` + `javac` + `d8` + `zipalign` + `apksigner`)

## Included Native Components

- **`MainActivity.java`** — Calm Guardian native UI with Play-compliant Prominent Disclosure dialog, one-tap Start/Stop floating icon, **`ROLE_CALL_SCREENING` role prompt**, battery-optimization helper, **main-screen `English / Hinglish / हिन्दी` language picker**, **multiple trusted family contacts** (up to 5, stored in SQLite), Discreet Silent Mode toggle, offline EN/HI/Hinglish quick scam tester, legal reality facts, `1930` / `cybercrime.gov.in` / `sancharsaathi.gov.in` buttons, and **local SQLite Evidence Log with SAF JSON export & Share**.
- **`CallShieldDb.java`** — Pure Android `SQLiteOpenHelper` (`callshield_local.db`, offline-only, `allowBackup="false"`) storing trusted contacts, up to 500 PII-redacted structured incidents, automatic migration from legacy `SharedPreferences`, and `callshield-android-evidence/v1` JSON serialization.
- **`CallShieldOverlayService.java`** — Draggable `TYPE_APPLICATION_OVERLAY` floating shield icon with dynamic color + live risk badge, edge snapping, **triple-tap silent panic alert to all saved contacts**, and expandable non-blocking quick-report sheet (8 tactic chips, text input, synced EN/Hinglish/HI switcher, calm exit script, Silent Alert Family, Dial 1930) that operates **without ending the phone call**.
- **`CallShieldScreeningService.java`** — SIM-country-aware metadata-only `CallScreeningService` (no Default Dialer takeover, **zero covert call-audio recording**) that logs screened caller metadata into local SQLite.
- **`OnDeviceScamClassifier.java`** — Pure on-device EN / Hindi / Hinglish kill-chain classifier with benign-context suppression and PII redaction (`OTP`, `Aadhaar`, `PAN`, `UPI`, `account`, `card`, phone numbers in body text).
- **`TrustedContactNotifier.java`** — Multi-contact silent SMS alert dispatch (with SMS composer fallback), `1930` dialer intent, official portal links, and structured SQLite incident logging.
- **`SmsStatusReceiver.java`** — Real carrier sent/delivered callback receiver so CallShield reports actual SMS status instead of assuming success.

## Install on an Android Phone or Emulator

```bash
adb install -r /home/mani/callshield/CallShield.apk
```

*Sideloading note (Android 13–15):* After installing outside Google Play, Android marks "Display over other apps" as a Restricted Setting. Open **Settings → Apps → CallShield → ⋮ → Allow restricted settings**, then tap **Enable Floating CallShield Icon** inside CallShield.

## Rebuild APK

```bash
/home/mani/callshield/android/build_apk.sh
```
