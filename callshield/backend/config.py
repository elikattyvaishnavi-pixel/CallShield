"""Configuration and authoritative reference data for CallShield."""

from __future__ import annotations

import os
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
WEB_DIR = BASE_DIR / "web"
DATA_DIR = Path(os.environ.get("CALLSHIELD_DATA_DIR", str(BASE_DIR / "data")))
DB_PATH = Path(os.environ.get("CALLSHIELD_DB_PATH", str(DATA_DIR / "callshield.db")))

APP_NAME = "CallShield"
APP_VERSION = "1.0.0"

HOST = os.environ.get("CALLSHIELD_HOST", "127.0.0.1")
PORT = int(os.environ.get("CALLSHIELD_PORT", "8765"))

# Optional external OpenAI-compatible LLM adapter (disabled by default for privacy)
LLM_ENDPOINT_URL = os.environ.get("CALLSHIELD_LLM_URL", "").strip()
LLM_API_KEY = os.environ.get("CALLSHIELD_LLM_API_KEY", "").strip()
LLM_MODEL = os.environ.get("CALLSHIELD_LLM_MODEL", "local-model").strip()
LLM_TIMEOUT_SECONDS = float(os.environ.get("CALLSHIELD_LLM_TIMEOUT", "6.0"))

# Official reporting & awareness channels (verified via MHA/I4C, DoT, RBI, FBI, FTC)
OFFICIAL_RESOURCES = [
    {
        "id": "helpline_1930",
        "region": "India",
        "name": "National Cyber Crime Helpline",
        "action": "1930",
        "action_type": "tel",
        "url": "tel:1930",
        "badge": "Golden Hour",
        "description": "Call immediately if money was transferred or requested. Reporting within the first hour improves chances of freezing funds before withdrawal.",
    },
    {
        "id": "cybercrime_portal",
        "region": "India",
        "name": "National Cyber Crime Reporting Portal",
        "action": "cybercrime.gov.in",
        "action_type": "url",
        "url": "https://cybercrime.gov.in",
        "badge": "e-Zero FIR",
        "description": "File a formal online complaint backed by MHA / Indian Cyber Crime Coordination Centre (I4C).",
    },
    {
        "id": "sanchar_saathi_chakshu",
        "region": "India",
        "name": "Sanchar Saathi – Chakshu",
        "action": "sancharsaathi.gov.in",
        "action_type": "url",
        "url": "https://sancharsaathi.gov.in",
        "badge": "Report Call/SMS",
        "description": "Report suspected fraud calls, SMS, WhatsApp impersonation, and spoofed international numbers disguised as +91.",
    },
    {
        "id": "fbi_ic3",
        "region": "Global / US",
        "name": "FBI IC3",
        "action": "ic3.gov",
        "action_type": "url",
        "url": "https://www.ic3.gov",
        "badge": "Global Variant",
        "description": "Report FBI, DEA, SSA, IRS, or federal-warrant impersonation and 'government-secured wallet' scams.",
    },
    {
        "id": "ftc_reportfraud",
        "region": "Global / US",
        "name": "FTC ReportFraud",
        "action": "reportfraud.ftc.gov",
        "action_type": "url",
        "url": "https://reportfraud.ftc.gov",
        "badge": "Consumer Safety",
        "description": "Report government impersonation calls, gift-card demands, crypto ATM coercion, and phishing attempts.",
    },
]

# Official MHA / I4C / Parliamentary awareness statistics (sourced via search research)
RESEARCH_STATS = [
    {"year": "2022", "cases": 39925, "loss_crore": 91.0, "note": "Early surge phase"},
    {"year": "2023", "cases": 60676, "loss_crore": 339.0, "note": "+52% cases, +272% losses"},
    {"year": "2024", "cases": 123672, "loss_crore": 1935.5, "note": "Peak reported surge (~₹1,918–1,935.5 Cr)"},
    {"year": "2025", "cases": 17264, "loss_crore": 644.0, "note": "Decline after MHA/I4C crackdowns & awareness"},
    {"year": "2026 (Jan–Aug)", "cases": 21900, "loss_crore": 647.0, "note": "Partial-year court/status update figures"},
]

LEGAL_FACTS = [
    {
        "id": "no_digital_arrest",
        "myth": "Police, CBI, ED, or judges can put me under 'Digital Arrest' on a video call.",
        "fact": "There is NO legal concept called 'Digital Arrest' under Indian law (or standard democratic legal systems). Genuine agencies never interrogate or detain citizens over Skype, WhatsApp, or Zoom.",
        "fact_hi": "भारतीय कानून में 'डिजिटल अरेस्ट' नाम की कोई प्रक्रिया नहीं है। असली पुलिस, CBI, ED या जज कभी भी वीडियो कॉल पर पूछताछ या गिरफ्तारी नहीं करते।",
        "fact_hinglish": "Indian law mein 'Digital Arrest' jaisa kuch nahi hota. Real Police, CBI, ED ya Judge kabhi video call par arrest ya interrogation nahi karte.",
        "authority": "MHA / I4C Official Advisory",
    },
    {
        "id": "no_safe_account",
        "myth": "I must transfer savings to an 'RBI / Government Safe Account' to verify clean funds.",
        "fact": "No law enforcement agency, court, or the RBI ever asks citizens to transfer money to a 'safe account', escrow, UPI ID, or crypto wallet to prove innocence or clear a warrant.",
        "fact_hi": "पुलिस, कोर्ट या RBI कभी भी जांच या निर्दोष साबित करने के लिए किसी 'सेफ अकाउंट' या UPI में पैसे ट्रांसफर करने को नहीं कहते।",
        "fact_hinglish": "Police, Court ya RBI kabhi bhi verification ke liye 'safe account' ya UPI mein paisa bhejne ko nahi kehte.",
        "authority": "RBI & I4C Advisory",
    },
    {
        "id": "written_notice_bnss",
        "myth": "An arrest warrant sent on WhatsApp means I will be jailed immediately if I hang up.",
        "fact": "Legal summons and notices (e.g., under BNSS Section 35) are served through formal legal procedures, never enforced by threatening instant arrest on an unverified video call.",
        "fact_hi": "असली नोटिस या समन (जैसे BNSS धारा 35) औपचारिक कानूनी प्रक्रिया से मिलते हैं — WhatsApp पर भेजे गए PDF या वीडियो कॉल की धमकी से नहीं।",
        "fact_hinglish": "Real notice ya summons (jaise BNSS Section 35) formal legal channel se aata hai — WhatsApp PDF ya video call threat se nahi.",
        "authority": "BNSS Section 35 / Supreme Court Context",
    },
    {
        "id": "secrecy_is_scam",
        "myth": "The Official Secrets Act forbids me from telling my family or lawyer about this call.",
        "fact": "Legitimate law enforcement never forbids you from consulting family or legal counsel. Forced secrecy and continuous camera surveillance are the #1 signature of an extortion scam.",
        "fact_hi": "असली कानून कभी आपको परिवार या वकील से बात करने से नहीं रोकता। 'किसी को मत बताना' और कैमरा चालू रखवाना सबसे बड़ी ठगी की पहचान है।",
        "fact_hinglish": "Real police kabhi aapko family ya lawyer se baat karne se nahi rokti. 'Kisi ko mat batana' aur camera on rakhna sabse bada scam signal hai.",
        "authority": "Anti-Scam Behavioral Research",
    },
    {
        "id": "spoofed_numbers",
        "myth": "The caller ID showed a local Indian / official government number, so it must be real.",
        "fact": "Cross-border fraud syndicates spoof VoIP Caller IDs to mimic police stations, TRAI, or +91 numbers. Verify offline by hanging up and calling back via official websites or visiting the nearest station.",
        "fact_hi": "ठग VoIP स्पूफिंग से नकली भारतीय (+91) या सरकारी नंबर दिखा सकते हैं। हमेशा कॉल काटकर खुद आधिकारिक नंबर से या नजदीकी थाने में जांच करें।",
        "fact_hinglish": "Scammers VoIP spoofing se fake +91 ya govt number dikha sakte hain. Call cut karke offline verify karein.",
        "authority": "DoT / Sanchar Saathi",
    },
    {
        "id": "golden_hour_recovery",
        "myth": "If I already transferred money or shared details, nothing can be done now.",
        "fact": "Act immediately within the 'Golden Hour'. Call 1930, alert your bank's fraud desk, file on cybercrime.gov.in (supporting e-Zero FIR), and preserve screenshots/transaction IDs so mule accounts can be frozen faster.",
        "fact_hi": "यदि पैसे चले गए हैं तो तुरंत 'गोल्डन आवर' में 1930 पर कॉल करें, बैंक को सूचित करें और cybercrime.gov.in पर शिकायत दर्ज करें ताकि पैसा फ्रीज हो सके।",
        "fact_hinglish": "Agar paisa transfer ho gaya hai to turant Golden Hour mein 1930 call karein, bank ko alert karein, aur cybercrime.gov.in par report file karein.",
        "authority": "I4C / 1930 & RBI Mule Hunter",
    },
]

ANDROID_PLATFORM_NOTES = {
    "overlay": "Uses SYSTEM_ALERT_WINDOW (TYPE_APPLICATION_OVERLAY) with explicit user consent and a prominent disclosure before requesting permission. Complies with Android 15 foreground-service launch rules.",
    "screening": "Uses Android CallScreeningService (no invasive call-audio recording) to evaluate caller metadata and risk signals without becoming the Default Dialer unless the user explicitly chooses.",
    "audio_privacy": "Android 14/15 restrict third-party two-way call audio capture. CallShield therefore uses privacy-first user-initiated reporting, optional microphone-only voice notes (explicit tap), and on-device pattern scoring — zero covert call recording.",
    "play_policy": "Aligns with Google Play Sensitive Permissions policy: core purpose declaration, clear opt-in disclosure, dismissible non-obstructive floating control that never covers emergency/hang-up controls.",
}
