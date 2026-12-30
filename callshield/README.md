# CallShield — Digital Arrest Scam Safety Assistant

An AI-powered, privacy-first in-call safety assistant built for Challenge **5. CallShield – Digital Arrest Scam Safety Assistant**.

During suspected "digital arrest" calls, fraudsters impersonate police, CBI, ED, Customs, TRAI, RBI, or federal agents to induce panic, enforce isolation, and coerce money transfers. **CallShield** provides a **draggable floating icon** that lets users report suspicious interactions **without ending the call**, receive **instant multilingual scam-awareness guidance** (English, Hinglish, Hindi), trigger **cooling-off friction** before banking transfers, and **discreetly alert a trusted family member** in real time.

## What's Included

1. **Interactive Web App & Realistic Call Simulator** (`web/`):
   - Draggable floating CallShield icon with dynamic risk aura, edge-snapping, click-to-expand non-blocking sheet, and **triple-tap discreet silent family alert**.
   - 5 realistic multi-turn call scenarios (CBI/Narcotics Mumbai, Hinglish Police/Fake Warrant, TRAI + AnyDesk/OTP, Global FBI/SSA Crypto, and a **legitimate courier call** to verify low false positives).
   - **UPI / Banking App Switcher** simulating mid-call transfer pressure with a 10-second protective pause ("Good Friction").
   - **Family Guardian Live View** receiving real-time alerts via **Server-Sent Events (SSE)** with one-tap acknowledgment & WhatsApp/SMS copy payload.
   - **Incident Vault** with redacted call timelines, **Golden Hour 1930 countdown**, false-positive feedback calibration, and **Evidence Dossier JSON export** ready for `1930` / `cybercrime.gov.in` / `Chakshu`.
   - **Legal Shield & Research** tab with MHA/I4C 2022–2026 loss chart, Myth vs. Legal Reality deck, and official reporting portals.
2. **Hybrid Privacy-First AI Engine + FastAPI Backend** (`backend/`):
   - Zero external downloads or API keys required to run locally.
   - Adversarial normalizer (NFKC, zero-width stripping, leetspeak/spacing decoding, prompt-injection detection) + regex PII redaction (`OTP`, `Aadhaar`, `PAN`, `UPI`, `account`, `card`, `email`).
   - EN / Hindi / Hinglish 8-dimension kill-chain ontology + pure-NumPy TF-IDF cosine similarity classifier trained on scam & benign hard-negatives + multi-turn escalation graph.
   - Optional opt-in external OpenAI-compatible LLM refinement (`CALLSHIELD_LLM_URL`, `CALLSHIELD_LLM_API_KEY`).
   - Thread-safe SQLite persistence (`data/callshield.db`) + SSE broker.
3. **Installable Native Android App (`CallShield.apk`)** — [CallShield.apk](CallShield.apk) & [`android/`](android/README.md):
   - Compiled & v2+v3-signed APK (`37 KB`, `in.callshield.app`, `minSdk 26` / `targetSdk 34`, zero third-party deps) with draggable `SYSTEM_ALERT_WINDOW` floating shield, triple-tap silent alert, 8 quick-report chips, `CallScreeningService`, `OnDeviceScamClassifier`, `TrustedContactNotifier`, and Play-compliant Prominent Disclosure flow.
   - Install via `adb install -r /home/mani/callshield/CallShield.apk` or rebuild via `./android/build_apk.sh`.
4. **Research & Architecture Report** (`docs/ARCHITECTURE_AND_RESEARCH.md`).

## Quick Start

```bash
cd /home/mani/callshield
chmod +x run.sh
./run.sh
```

Open **http://127.0.0.1:8765** in your browser.

### Optional Environment Variables

| Variable | Default | Purpose |
| --- | --- | --- |
| `CALLSHIELD_HOST` | `127.0.0.1` | Server bind host |
| `CALLSHIELD_PORT` | `8765` | Server bind port |
| `CALLSHIELD_DB_PATH` | `data/callshield.db` | SQLite file path |
| `CALLSHIELD_LLM_URL` | *(empty)* | Optional OpenAI-compatible chat completions endpoint |
| `CALLSHIELD_LLM_API_KEY` | *(empty)* | API key for optional LLM refinement |
| `CALLSHIELD_LLM_MODEL` | `local-model` | Model name for optional LLM refinement |

## Running Tests

```bash
cd /home/mani/callshield
python3 -m pytest -v tests/test_engine.py tests/test_api.py
python3 tests/test_e2e_cdp.py
```

## Official Help Channels

- **1930** — National Cyber Crime Helpline (India, *Golden Hour* fund freeze)
- **https://cybercrime.gov.in** — National Cyber Crime Reporting Portal (MHA / I4C, supports e-Zero FIR)
- **https://sancharsaathi.gov.in** — Sanchar Saathi *Chakshu* (report fraud calls/SMS/WhatsApp)
- **https://www.ic3.gov** / **https://reportfraud.ftc.gov** — Global / US government-impersonation variants
