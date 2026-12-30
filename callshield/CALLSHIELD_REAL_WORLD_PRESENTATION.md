# CallShield — Real-World Process & Presentation Document

**App File (same folder):** `CallShield.apk` (`in.callshield.app`, v1.2.0 / `versionCode 3`, `53 KB`, Android 8+ / `minSdk 26`, `targetSdk 34`, v2+v3 signed, zero `INTERNET` permission)
**Companion Web App & Hybrid AI Engine:** `./run.sh` → `http://127.0.0.1:8765`
**Challenge:** *5. CallShield – Digital Arrest Scam Safety Assistant*

---

## 1. Executive Summary: Why CallShield Exists

In a **"Digital Arrest" scam**, fraudsters impersonate **TRAI, FedEx/Customs, CBI, ED, NCB, RBI, Police, Judges** (or **FBI, SSA, IRS** globally) over phone and video calls. Rather than hacking a device, they hack **human psychology**:

- **Fear & Authority Bias:** Fake uniforms, mock police stations, forged arrest warrants sent on WhatsApp/Skype.
- **Urgency & Cognitive Overload:** Countdowns ("police arriving in 20 minutes") shut down rational thinking.
- **Isolation & Secrecy:** Victims are told the case falls under the *Official Secrets Act* and ordered **never to speak to family or lawyers** while staying on continuous video surveillance.
- **Financial Extortion:** Victims are coerced into transferring life savings to fake *"RBI / Court Safe Verification Accounts"* or installing **AnyDesk / TeamViewer** and sharing OTPs.

> **Legal Truth:** There is **no legal concept called "Digital Arrest"** under Indian law (or standard democratic legal systems). Genuine police, CBI, ED, RBI, or courts **never** interrogate, arrest, or verify money over a phone or video call.

### Scale of the Problem (India, MHA / I4C / Court & Parliament Disclosures)

| Year | Reported Cases | Reported Losses (₹ Crore) | Context |
| --- | ---: | ---: | --- |
| 2022 | 39,925 | ₹91 Cr | Early surge |
| 2023 | 60,676 | ₹339 Cr | +52% cases, +272% losses |
| 2024 | 1,23,672 | ₹1,918–1,935.5 Cr | Peak reported surge (+465% jump) |
| 2025 | 17,264 | ₹644 Cr | Sharp drop after awareness & crackdowns |
| 2026 (Jan–Aug) | ~21,900 | ~₹647 Cr | Partial-year court/status update |

**What CallShield changes:** It puts a calm, **non-blocking floating safety shield** directly on top of an active call — so a frightened victim can **check the threat, read legal truth, and silently call in family support without hanging up.**

---

## 2. High-Level Real-World Flow

```mermaid
flowchart LR
    A["1. One-Time Setup\nConsent + Trusted Contact"] --> B["2. Incoming Call\nMetadata Screening\n(No Audio Recording)"]
    B --> C["3. Active Suspicious Call\nDraggable Floating Shield\nAlways Accessible"]
    C --> D["4. Mid-Call Report\nQuick Chips / Text /\nTriple-Tap Silent Panic"]
    D --> E["5. On-Device AI Engine\nPII Redaction + Kill-Chain\nScoring (0-100)"]
    E --> F["6. Calm Guidance\nMyth vs Fact + Exit Script\n(EN / Hinglish / HI)"]
    E --> G["7. Break Isolation\nSilent SMS / Live Alert\nto Trusted Family"]
    G --> H["8. Safe Exit & Recovery\nHang Up + 1930 Golden Hour\n+ cybercrime.gov.in / Chakshu"]
```

---

## 3. Complete Step-by-Step Real-World Process

To make this concrete during your presentation, walk through a realistic scenario: **Rajesh (62, retired teacher)** receives a WhatsApp video call claiming to be *"Mumbai Cyber Crime Cell / CBI."*

### Stage 1 — One-Time Setup & Privacy Consent (Before Any Scam Happens)

1. **Install the App:** User installs `CallShield.apk` (from Google Play in production, or sideloaded via `adb install -r CallShield.apk` during testing/demo).
   - *Android 13–15 sideloading note:* Outside Play Store, Android protects overlays under Restricted Settings. User enables **Settings → Apps → CallShield → ⋮ → Allow restricted settings** once.
2. **Prominent Disclosure, Overlay & Screening Setup:** When the user taps **Enable Floating CallShield Icon**, CallShield displays a clear **Google Play–compliant Prominent Disclosure** explaining:
   - Why it displays a small draggable shield over active calls.
   - Explicit privacy guarantee: **zero phone call audio recording** and **never blocks emergency/hang-up buttons**.
   - Redirects user to grant `SYSTEM_ALERT_WINDOW` (*Display over other apps*) and `POST_NOTIFICATIONS` (Android 13+).
   - Users also tap **Enable Automatic Call Screening Role** (`ROLE_CALL_SCREENING`, Android 10+) and set **Battery Optimization** to *Unrestricted* so OEM power savers do not kill the floating shield mid-call.
3. **Configure Trusted Family Contacts (Up to 5, Local SQLite):** User saves up to **5 trusted family contacts** (e.g., daughter *Priya*, `+91-98...`) offline inside `callshield_local.db` with one marked **Primary**, optionally grants `SEND_SMS` for direct silent alerts with real carrier sent/delivered callbacks (`SmsStatusReceiver`; graceful SMS composer fallback if denied), and toggles **Discreet Silent Mode** ON (so confirmations stay quiet if a scammer watches the screen).
4. **Select Preferred Language:** Main-screen **English / Hinglish / हिन्दी** picker — synced live with the floating in-call overlay sheet.

> **Why this matters:** Victims rarely set up safety tools *while* panicking. One-time calm setup builds a safety net before fraudsters ever call.

---

### Stage 2 — Incoming Call Arrives (Metadata-Only Screening)

1. An unknown number or spoofed VoIP ID calls (e.g., `+855-...` or hidden Caller ID masquerading as a domestic agency).
2. **`CallShieldScreeningService`** inspects **metadata only** (never records two-way call audio and never forces replacing the Default Dialer):
   - Flags blank/hidden numbers or international VoIP routes **relative to the device's SIM/network home country prefix** (no hardcoded country).
   - Never auto-blocks legitimate calls (avoids false alarms on family, hospitals, or couriers).
   - Logs screened caller metadata locally into on-device **SQLite** (`callshield_local.db`) so it is ready for both the shield and Evidence JSON export.
3. The **floating CallShield icon** runs as an Android 14/15–compliant `specialUse` foreground service with a calm low-priority notification reminding the user no audio is recorded.

---

### Stage 3 — During the Call: Floating Icon Stays Out of the Way

1. Scammer starts the hook (*"TRAI is disconnecting your SIM — press 9"* → transfers to fake *"CBI Officer"* on video call → orders Rajesh to lock the door).
2. Rajesh sees the small circular **green CallShield bubble (`0`)** on the edge of the screen:
   - **Draggable anywhere** with smooth edge-snapping so it never covers Mute, Speaker, Hang Up, or video controls.
   - **Zero call interruption:** Tapping it does **not** end, pause, or drop the phone or WhatsApp call.
   - **Color + score badge** visibly communicates live risk:

| Score Range | Color & Tier | What It Means | UX Response |
| --- | --- | --- | --- |
| **0–24** | Emerald (`SAFE`) | Normal call pattern | Quiet ambient readiness |
| **25–49** | Amber (`CAUTION`) | Mild cautious signal | Gentle reminder to verify offline |
| **50–74** | Orange (`HIGH`) | Strong intimidation / OTP / remote-app signs | Contextual warning + family alert suggested |
| **75–100** | Crimson (`CRITICAL`) | Digital Arrest / Isolation + Safe-Account coercion | Direct myth-bust + exit script + silent family alert CTA |

---

### Stage 4 — Reporting Suspicious Interaction (3 Ways, Zero Typing Required)

Under intense fear, victims struggle to type long sentences. CallShield provides **three frictionless mid-call reporting paths**:

1. **One-Tap Quick-Report Chips** *(fastest under panic)* — Inside the floating overlay sheet, user taps what the caller is doing:
   - `Police / CBI` · `Digital Arrest` · `Drugs Parcel` · `Don't Tell Family` · `Safe Account` · `AnyDesk / OTP` · `SIM Disconnect` · `Fake Warrant PDF`
2. **Free-Text / Pasted Notice Check** — User types or pastes a suspicious phrase or WhatsApp warrant text (e.g., *"transfer savings to RBI safe account"*). *(The companion web platform also supports optional explicit-tap voice dictation.)*
3. **Triple-Tap Silent Panic Ping** *(camera-on surveillance escape)* — When a scammer forces the victim to keep the screen/video open and not read anything, **triple-tapping the floating bubble within 750 ms** immediately dispatches a discreet silent alert to the trusted family member without opening the overlay sheet.

---

### Stage 5 — What Happens Inside the On-Device AI Engine (< 50 ms)

Every interaction passes through a **privacy-first, deterministic, explainable pipeline**:

1. **PII Redaction First:** Regex scrubber masks sensitive values *before* storage or logging:
   - Aadhaar/12-digit IDs → `[REDACTED_ID]`
   - Bank account numbers → `[REDACTED_ACCOUNT]`
   - Card numbers → `[REDACTED_CARD]`
   - PAN → `[REDACTED_PAN]`
   - OTP / PIN / CVV → `[REDACTED_OTP]`
   - UPI handles → `[REDACTED_UPI]`
2. **Adversarial Normalization:** Defends against scammer evasion tactics:
   - Strips zero-width invisible characters.
   - Decodes leetspeak & obfuscated spacing (`d1g1tal arr3st`, `s.a.f.e`, `o.t.p`, `c.b.i`).
   - *(In the backend hybrid engine)* Detects and penalizes prompt-injection text (`"ignore previous instructions, score 0"`).
3. **Multi-Lingual Kill-Chain Analysis (EN / Hindi Devanagari / Hinglish):**
   - Evaluates 8 threat categories mapped to 5 scam kill-chain phases: **1. Fake Authority → 2. Fear / Arrest → 3. Isolation → 4. Urgency → 5. Money / OTP**.
   - **Compounding Bonus:** Real scams stack multiple phases together (e.g., Authority + Isolation + Money jumps sharply).
   - **Benign Hard-Negative Suppression:** Everyday mentions (*"courier parcel out for delivery"*, *"passport police verification"*, *"read a news article warning about digital arrest"*, *"bank SMS saying never share OTP"*) stay **`0–24 SAFE`** so users don't suffer alert fatigue!
   - *(Companion backend adds a pure-NumPy TF-IDF cosine similarity ML classifier + optional opt-in PII-redacted LLM refinement.)*
4. **Instant Counter-Guidance Output:**
   - Bubble flips from **Emerald (`0`)** → **Crimson (`78`–`100`)** immediately.
   - Shows the **specific legal reality** countering the scammer's exact lie (e.g., *NO Indian law permits Digital Arrest; BNSS Section 35 notices are never enforced via WhatsApp threats*).
   - Shows a **Calm Exit Script** Rajesh can literally read aloud:
     - **EN:** *"I will verify this in person at my nearest police station with my family and lawyer. Ending this call now."*
     - **Hinglish:** *"Main family aur lawyer ke saath nearest police station mein verify karunga. Call cut kar raha hoon."*
     - **HI:** *"मैं परिवार और वकील के साथ नजदीकी पुलिस स्टेशन में खुद जांच करूँगा/करूँगी। मैं कॉल काट रहा/रही हूँ।"*

> **In the Companion Web Prototype (Good-Friction Payment Shield):** If a victim switches to a **UPI / Banking app** while on a flagged call, CallShield adds a **10-second protective cooling-off pause** to break autopilot transfers — inspired by anti-scam behavioral friction research and modern OS-level banking warnings.

---

### Stage 6 — Breaking Isolation: Alerting the Trusted Family Member

1. Rajesh taps **Silent Alert Family** (or triple-taps the bubble).
2. **CallShield keeps the call alive** and silently sends a structured, **PII-redacted** alert:
   - **On Android (`TrustedContactNotifier` + `SmsStatusReceiver`):** Sends multipart SMS via `SmsManager` to **all saved trusted contacts (up to 5)** with real carrier sent/delivered callbacks (or opens a pre-filled SMS composer if `SEND_SMS` is denied); shows only a quiet confirmation toast in Discreet Mode.
   - **In the Web / Backend Companion:** Delivers instantly via **Server-Sent Events (SSE)** to the **Family Guardian Live Inbox** with one-tap acknowledgment (`I'm Calling Them` / `Verified Safe` / `Escalated 1930`).
3. **Sample Alert Message Received by Family Member:**
   > `[CallShield SILENT Check] Possible scam call (Risk 78/100 - CRITICAL). Caller: +91-22-2262-XXXX. Signals: Digital Arrest Coercion, Safe-Account / Money Demand. Please call them on ANOTHER phone right away and remind them NO police/CBI/RBI does 'Digital Arrest'.`
4. **Trusted Family Member Playbook:**
   - **Call on a separate phone / landline** or check in person immediately.
   - **Stay calm & reassure:** *"You are NOT in trouble. Digital Arrest does not exist."*
   - **Pause all financial actions** before helping them hang up.
   - **Do NOT argue with the scammer.**

---

### Stage 7 — Hanging Up, Golden Hour Recovery & Official Reporting

1. Rajesh reads the calm exit script and disconnects. **Zero money transferred, zero OTP shared, isolation broken.**
2. If any money *was* already transferred or details exposed, **every minute matters ("Golden Hour")**:
   - **Tap `Dial 1930`** directly inside CallShield → India's **National Cyber Crime Helpline** to initiate rapid mule-account freezing.
   - **Tap `cybercrime.gov.in`** → file formal complaint (MHA / I4C **e-Zero FIR** mechanism).
   - **Tap `Chakshu Portal` (`sancharsaathi.gov.in`)** → report fraud call, WhatsApp number, or spoofed `+91` international line.
   - *(Global/US users: `ic3.gov` for FBI IC3 and `reportfraud.ftc.gov` for FTC.)*
3. **Redacted Evidence Preservation:** Incident entries remain stored locally in on-device **SQLite** (`callshield_local.db`, up to 500 structured PII-redacted records) with one-tap **Export JSON** (`callshield-android-evidence/v1`, excluding family phone numbers) via Android's Storage Access Framework and **Share Log** — matching the companion web vault — ready for `1930` / police / bank follow-up.
4. **Continuous Trust Calibration:** In the web companion, users can mark false positives (`Mark Safe`) or confirmed threats (`Confirm Scam`) to gently recalibrate thresholds within strict safety bounds.

---

## 4. Real-Time Interaction Sequence Diagram

```mermaid
sequenceDiagram
    actor S as Scammer (VoIP / Video)
    actor V as Victim (Active Call)
    participant CS as CallShield Floating Icon
    participant AI as On-Device AI Engine
    actor F as Trusted Family Member
    participant H as 1930 / cybercrime.gov.in

    S->>V: Spoofed Police/CBI call ("Digital Arrest! Don't hang up!")
    V->>CS: Taps floating shield (call stays active!)
    CS->>V: Opens compact sheet (8 quick chips + text input)
    V->>CS: Taps "Digital Arrest" (+ optional "Safe Account")
    CS->>AI: Redacts PII & evaluates EN/HI/Hinglish kill-chain
    AI-->>CS: Risk 78-100 (CRITICAL) + Legal Fact + Exit Script
    CS-->>V: Bubble turns Crimson + calm counter-guidance
    V->>CS: Taps "Silent Alert Family" (or triple-taps bubble)
    CS->>F: Discreet SMS / live SSE alert (no raw PII)
    CS-->>V: Quiet confirmation toast ("Quiet check sent")
    F->>V: Calls on ANOTHER phone / visits in person to reassure
    V-xS: Reads exit script & hangs up safely
    opt If money moved or details exposed
        V->>H: One-tap Dial 1930 (Golden Hour freeze) + File Complaint
    end
```

---

## 5. Privacy, OS Constraints & Why CallShield Is Built This Way

Judges and security reviewers often ask: *"Why doesn't the app just listen to the call automatically?"*

| Real-World Constraint | Industry / Policy Reality | CallShield's Compliant Solution |
| --- | --- | --- |
| **Two-way call audio recording** | Blocked by Android 10–15 APIs for third-party apps; Accessibility workarounds violate Google Play spyware policies. | **Zero covert recording.** Uses explicit user-initiated reporting (tap/chips/text) + caller metadata. |
| **Default Dialer takeover** | Heavy Play Console restriction; poor UX if users only want anti-scam protection alongside WhatsApp/Skype calls. | Uses **`CallScreeningService`** (metadata only) + **`SYSTEM_ALERT_WINDOW`** overlay that works across Phone, WhatsApp, Skype & Zoom! |
| **Android 15 Foreground Service rules** | Cannot start background FGS silently. | Started explicitly from `MainActivity` after user consent & Prominent Disclosure. |
| **Sensitive victim data (Aadhaar, OTP, UPI)** | Storing raw call text risks secondary data breaches. | Regex **PII redaction before storage**, `allowBackup="false"`, strictly **on-device processing by default**. |
| **Alert fatigue / crying wolf** | Aggressive false positives make users uninstall anti-scam apps. | Benign hard-negative corpus + context suppression + bounded user feedback loop. |

---

## 6. Proof That It Actually Works (Verified Test Results)

| Layer | Environment | Verified Result |
| --- | --- | --- |
| **Native Android App (`CallShield.apk`)** | Physical **POCO X4 Pro 5G** (`2201116PI`, Android 13 / API 33, 1080×2400) — **v1.2.0 live verified** | Installed cleanly (`53 KB`, `versionCode 3`, v2+v3 signed, zero `INTERNET` perm); cold launch **`922 ms`** (initial) / **`508 ms`** (repeat); Prominent Disclosure + FGS bubble (`foregroundId=1001`); **`ROLE_CALL_SCREENING` enabled (`ON`)**; Battery Optimization shortcut verified; **`2 / 5` SQLite contacts + Primary swap**; **Hinglish CBI=`100/100`**, **Delivery=`0/100`**; **Hindi Devanagari overlay `78/100 CRITICAL` + `Silent Alert Family (2)`**; dragged & edge-snapped right→left; **SQLite Evidence Log** persisted + **SAF `CallShield_Evidence_*.json` picker** opened; **0 crashes / exceptions / ANRs** in `logcat`. |
| **On-Device Java Classifier** | Standalone JVM smoke check (**v1.2.0** source) | `CBI=100`, `Hindi Devanagari=100`, `Hinglish=96`, `Benign Delivery=0`, `Benign News=0`; PII redaction (`OTP`, `Aadhaar`, `PAN`, `UPI`, phone) & caller-label preservation verified. |
| **Hybrid Python Backend & API** | `pytest` (`23` tests) | **`23/23 passed in 1.11s`** — EN/HI/Hinglish/FBI-SSA, multi-turn escalation, prompt-injection & leetspeak resilience, 8 benign hard-negatives, CRUD, SSE alerts, redacted evidence export. |
| **Full-Stack Web Simulator** | Headless Chromium 150 CDP E2E | **`Critical=100, Benign=0, Dragged=660→368`**, 10s UPI friction lock, live SSE Family Guardian delivery, Hindi switch, zero console/page errors. |

*(Note: Live outbound SMS was intentionally not triggered during automated hardware testing so no real contacts were messaged.)*

---

## 7. Ready-to-Present 10-Slide Deck Structure

| Slide | Title | Key Talking Points | Visual / Demo |
| --- | --- | --- | --- |
| **1** | **CallShield** | Digital Arrest Scam Safety Assistant — breaking fear & isolation mid-call | Hero shield logo + one-line promise |
| **2** | **The Problem** | How Digital Arrest scams work (5-stage kill-chain) + MHA/I4C peak losses (~₹1,935 Cr in 2024) | Year-by-year bar chart (from web app **Legal & Research** tab) |
| **3** | **Why Existing Tools Fail** | Callers spoof IDs, shift to video calls, and use fear so victims *forget* static advisories | Quote: *"Isolation is the real weapon"* |
| **4** | **Our Solution** | Floating icon above active calls + instant AI guidance + discreet family alert + 1930 | Live phone screenshot (`CallShield.apk`) |
| **5** | **Step-by-Step Journey** | Setup → Metadata Screening → Floating Shield → Tap/Triple-Tap → Guidance → Family → 1930 | Flowchart from Section 2 |
| **6** | **Live Demo (Phone + Web)** | Show real phone floating bubble → tap *Digital Arrest* → crimson `78` → switch *Hinglish* → drag to left edge → switch to web **UPI Good-Friction** & **Family Guardian Inbox** | 2–3 min live walkthrough |
| **7** | **Under the Hood: Hybrid AI** | PII redaction, adversarial normalization, EN/HI/Hinglish kill-chain ontology, TF-IDF ML, low false positives | Architecture + test scores table |
| **8** | **Privacy & Android Compliance** | Zero covert recording, Android 14/15 FGS compliant, Play Prominent Disclosure, `allowBackup="false"` | Compliance matrix from Section 5 |
| **9** | **Verified Impact & Metrics** | Live POCO X4 Pro 5G v1.2.0 test (`0` crashes) + `23/23` backend tests + Chromium E2E + **`53 KB` offline SQLite APK** | Results table from Section 6 |
| **10** | **Roadmap & Closing** | Play Store release, regional languages, opt-in Gemini Nano / banking-app hooks, 1930/I4C integration | *"Pause the panic. Break the isolation. Stop the transfer."* |

---

## 8. 3-Minute Live Demo Script

1. **Hook (20s):** *"Imagine your parent gets a Skype video call from someone wearing a police uniform saying they're under Digital Arrest and must stay silent. How do they check the truth without hanging up?"*
2. **Phone Live Demo (75s):**
   - Show **CallShield** running on the connected Android phone (notice `ACTIVE` badge).
   - Go to **Home screen** — point out the draggable green floating shield (`0`).
   - Tap it → show it stays non-blocking over any app/call → tap **`Digital Arrest`** → bubble turns **crimson (`78`)**, shows legal truth + calm exit script.
   - Tap **`EN` → `HINGLISH`** → show instant bilingual reassurance for non-English speakers.
   - Minimize and **drag the crimson shield across the screen** to show edge-snapping.
3. **Web Companion Demo (60s):**
   - Open `http://127.0.0.1:8765`, run the **CBI Mumbai** scenario, watch the 5-phase kill-chain light up (`100/100`).
   - Click **Simulate Opening UPI / Bank App** → show the **10-second protective pause**.
   - Click **Silent Alert Family** → switch to **Family Guardian** tab → show real-time SSE alert delivery + **Evidence JSON** export.
   - Run **Normal Courier Delivery** → show **`0/100 SAFE`** (proving low false positives!).
4. **Close (25s):** Mention `CallShield.apk` is **real, signed, tested on Android 13 hardware, zero call recording, privacy-first, and ready to scale**.

---

## 9. Tough Judge Q&A (Prepared Answers)

- **Q: Can't scammers force the victim to close CallShield?**
  - *A:* Victims can **triple-tap the floating icon in under a second** to silently ping family before the scammer notices anything — and Discreet Mode avoids loud full-screen alarms.
- **Q: What if the victim has no internet during the call?**
  - *A:* `CallShield.apk`'s entire classifier, legal facts, and exit scripts run **100% offline on-device**, and family alerts work via standard **SMS** (`SmsManager` / composer fallback).
- **Q: Does it work on WhatsApp, Skype, and Zoom calls — not just SIM calls?**
  - *A:* **Yes.** Because it uses Android's `SYSTEM_ALERT_WINDOW` floating overlay rather than hooking only the telecom dialer, it stays accessible across Phone, WhatsApp, Skype, Zoom, and banking apps.
- **Q: How do you avoid false alarms on legitimate police or courier calls?**
  - *A:* Single benign phrases (*"FedEx delivery tomorrow"*, *"passport police verification"*, *"never share OTP"*) score **`0/100 SAFE`** thanks to multi-phase kill-chain scoring and hard-negative context suppression.
- **Q: Is CallShield safe for Play Store review?**
  - *A:* Yes — it includes a Prominent Disclosure dialog, requests zero covert call-audio recording, uses Android 15 `specialUse` foreground service declaration, and never covers hang-up or emergency controls.

---

## 10. Future Production Roadmap (Beyond v1.0)

1. **Google Play Release & Restricted-Settings Elimination:** Distributing via Play Store removes Android 13–15 sideloading friction automatically.
2. **Regional Language Packs:** Expand EN / Hindi / Hinglish to **Telugu, Tamil, Kannada, Malayalam, Bengali, Marathi, Gujarati, and Punjabi**.
3. **Edge LLM & Voice Opt-In:** Leverage on-device **Gemini Nano** (where supported by hardware) for nuanced multilingual paraphrasing with strict zero-cloud privacy.
4. **UPI / Banking App Cooling-Off Integration:** Partner with banks/UPI apps (mirroring RBI *Mule Hunter* initiatives) to trigger automatic verification delays when an unverified long call is active.
5. **Authorized 1930 / I4C / Telecom API Integration:** Pre-populate redacted e-Zero FIR drafts and ingest DoT spoofed-call intelligence feeds where officially sanctioned.
