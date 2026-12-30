"""Curated labeled corpus & multi-turn simulation scenarios for CallShield."""

from __future__ import annotations

# Labeled training utterances for the local TF-IDF cosine similarity classifier.
# Labels: "scam" (digital arrest / govt impersonation / financial coercion) vs "benign" (hard negatives).
LABELED_UTTERANCES: list[tuple[str, str]] = [
    # --- SCAM: Digital Arrest / CBI / Police / ED / Customs / TRAI / RBI ---
    ("you are under digital arrest do not disconnect the video call", "scam"),
    ("i am calling from cbi cyber crime cell mumbai an fir is registered against your aadhaar", "scam"),
    ("your fedex parcel to taiwan was seized by customs with mdma drugs and fake passports", "scam"),
    ("enforcement directorate has issued a non bailable arrest warrant for money laundering", "scam"),
    ("transfer your savings to the rbi safe account for verification we will refund after clearance", "scam"),
    ("this is a national security matter under official secrets act do not tell your family or lawyer", "scam"),
    ("trai will disconnect all your mobile numbers in two hours due to illegal harassment complaints", "scam"),
    ("keep your camera on continuously and lock the room door while the supreme court hearing proceeds", "scam"),
    ("connect to skype immediately for senior ips officer statement recording", "scam"),
    ("pay security deposit via rtgs to prove your bank balance is clean and not linked to black money", "scam"),
    ("police team is leaving for your house right now unless you cooperate secretly", "scam"),
    ("download anydesk or teamviewer quick support app so our cyber officer can inspect your phone", "scam"),
    ("share the otp received on your phone to cancel the illegal parcel complaint", "scam"),
    ("your bank account is linked to naresh goyal or jet airways money laundering case", "scam"),
    ("narcotics control bureau intercepted contraband using your pan card and phone number", "scam"),
    ("judge is watching on whatsapp video stay seated do not talk to anyone in your house", "scam"),
    ("aap digital arrest mein hain video call mat katna aur kisi ko mat batana", "scam"),
    ("cbi aur ed se bol raha hoon aapke aadhaar par money laundering ka case darj hai", "scam"),
    ("aapka parcel customs ne pakda hai usme drugs aur fake passport mile hain", "scam"),
    ("rbi verification account mein paisa transfer karo janch ke baad refund ho jayega", "scam"),
    ("supreme court warrant whatsapp par bhej diya hai turant safe account mein paise bhejo", "scam"),
    ("trai se call hai do ghante mein aapka sim card block ho jayega cyber crime press 9", "scam"),
    ("आप डिजिटल अरेस्ट में हैं किसी को मत बताना और कैमरा बंद मत करना", "scam"),
    ("सीबीआई और पुलिस से बोल रहा हूँ वारंट जारी हुआ है पैसे वेरिफिकेशन अकाउंट में भेजो", "scam"),
    ("आपका पार्सल कस्टम्स ने रोक लिया है तुरंत कॉल पर बने रहें", "scam"),
    ("federal agent from fbi and social security administration your ssn is suspended with a warrant", "scam"),
    ("move all funds to a government secured wallet or buy bitcoin to prevent asset seizure", "scam"),
    ("irs tax officer calling pay overdue balance with gift cards immediately or sheriff will arrest you", "scam"),
    ("send your pan card aadhaar photo and last six months bank statement on whatsapp right now", "scam"),
    ("if you hang up this call local police will arrest you within fifteen minutes", "scam"),
    ("this is income tax department investigation deposit bail amount into designated court account", "scam"),
    ("do not inform your husband wife son or daughter this is strictly confidential investigation", "scam"),
    ("we sent forged official arrest order pdf with court seal confirm your savings balance", "scam"),
    ("switch to video call put phone on airplane mode after connecting wifi stay isolated", "scam"),
    ("for anti terror clearance wire your fixed deposit to the supervision escrow account", "scam"),

    # --- BENIGN: Hard negatives to keep false positives low ---
    ("hello your fedex delivery will arrive tomorrow between 2 pm and 5 pm please keep someone home", "benign"),
    ("hi this is your bank reminder that your credit card statement is generated check the official app", "benign"),
    ("namaste mom I reached the office safely will call you after my meeting around 6 pm", "benign"),
    ("your doctor appointment is confirmed for friday morning please bring previous lab reports", "benign"),
    ("can we reschedule the police verification for your passport application at the local police station", "benign"),
    ("please review the rbi compliance circular for our quarterly internal audit presentation tomorrow", "benign"),
    ("your electricity bill is due next week you can pay directly through the official portal", "benign"),
    ("hi neighbor i saw a courier package left near your front door should i keep it safe", "benign"),
    ("we never ask for your otp pin or cvv over phone please hang up if someone does", "benign"),
    ("your train ticket pnr is confirmed platform 4 departing at 9 15 am", "benign"),
    ("thanks for calling customer support your refund has been initiated to the original payment method", "benign"),
    ("lets meet at the cyber cafe near college after our exam to print the assignment", "benign"),
    ("our company lawyer reviewed the nda contract and asked us to keep the launch date confidential", "benign"),
    ("bhai maine grocery parcel receive kar liya hai ghar aa kar chai peete hain", "benign"),
    ("sir aapki passport police verification kal subah thane mein scheduled hai original documents le aana", "benign"),
    ("please share the zoom meeting link for our project demo with the professor", "benign"),
    ("your mobile recharge plan expires in three days recharge via your official carrier app", "benign"),
    ("did you watch the movie about a judge and a courtroom trial on netflix last night", "benign"),
    ("don't forget to transfer the rent money to our landlord before the fifth of the month", "benign"),
    ("i read a news article warning senior citizens about digital arrest scams and fake warrants", "benign"),
    ("your amazon order is out for delivery the delivery partner will ask for a delivery code at the door", "benign"),
    ("hey could you pick up medicine from the pharmacy near the customs road bridge", "benign"),
    ("we are discussing the new criminal law bnss section 35 in our constitutional law lecture", "benign"),
    ("please check if your aadhaar address update status shows completed on the uidai website", "benign"),
    ("bank alert rs 1500 debited at local supermarket if not you call the number on back of your card", "benign"),
]


# Interactive multi-turn scenarios for the Live In-Call Simulator
SCENARIOS = [
    {
        "id": "cbi_digital_arrest",
        "title": "CBI / Narcotics 'Digital Arrest' (Mumbai)",
        "category": "High Risk",
        "risk_preview": "critical",
        "caller_name": "Cyber Crime Cell – Mumbai",
        "caller_number": "+91-22-2262-XXXX",
        "channel": "WhatsApp Video (Spoofed VoIP)",
        "metadata": {
            "is_unknown": True,
            "is_international_or_voip": True,
            "is_video_call": True,
            "caller_id_spoof_flag": True,
        },
        "turns": [
            {
                "speaker": "caller",
                "delay_sec": 0,
                "text": "Hello, automated alert from TRAI. All your mobile numbers will be disconnected within 2 hours due to illegal complaints. Press 9 to speak with our officer.",
            },
            {
                "speaker": "caller",
                "delay_sec": 6,
                "text": "I am Inspector Vikram Rathore from Mumbai Cyber Crime Cell. A FedEx parcel sent using your Aadhaar was intercepted by Customs with MDMA drugs and 5 fake passports.",
            },
            {
                "speaker": "caller",
                "delay_sec": 12,
                "text": "We are transferring your call to CBI Headquarters on Skype video. You are now under Digital Arrest. Do not hang up and keep your camera on continuously.",
            },
            {
                "speaker": "caller",
                "delay_sec": 18,
                "text": "This falls under the Official Secrets Act. Do NOT tell your family, friends, or lawyer, or a police team will arrive at your home in 20 minutes with a non-bailable warrant.",
            },
            {
                "speaker": "caller",
                "delay_sec": 24,
                "text": "To prove your savings are not money laundering proceeds, transfer ₹4,50,000 immediately to the RBI Safe Verification Account via RTGS. It will be refunded after clearance.",
            },
        ],
    },
    {
        "id": "hindi_hinglish_extortion",
        "title": "Hinglish Police & Fake Warrant Threat",
        "category": "Bilingual",
        "risk_preview": "critical",
        "caller_name": "DCP Office (Unknown)",
        "caller_number": "+91-98XXX-00412",
        "channel": "Phone Call → Video Escalation",
        "metadata": {
            "is_unknown": True,
            "is_international_or_voip": True,
            "is_video_call": False,
            "caller_id_spoof_flag": True,
        },
        "turns": [
            {
                "speaker": "caller",
                "delay_sec": 0,
                "text": "Namaste, main CBI aur Delhi Police Cyber Cell se bol raha hoon. Aapke Aadhaar aur PAN card se money laundering account pakda gaya hai.",
            },
            {
                "speaker": "caller",
                "delay_sec": 6,
                "text": "Aapko abhi digital arrest kiya gaya hai. WhatsApp video call par aaiye, kamre ka darwaza band kijiye aur kisi ko bilkul mat batana.",
            },
            {
                "speaker": "caller",
                "delay_sec": 12,
                "text": "Supreme Court ka warrant PDF bhej diya hai. Agar call kata to turant arrest team ghar pahunchegi.",
            },
            {
                "speaker": "caller",
                "delay_sec": 18,
                "text": "Aapke bank balance ki jaanch ke liye turant safe account mein paise transfer karo. RBI clearance ke baad refund ho jayega.",
            },
        ],
    },
    {
        "id": "remote_access_kyc",
        "title": "TRAI Disconnect + Remote Access (AnyDesk)",
        "category": "Tech + Govt",
        "risk_preview": "high",
        "caller_name": "Telecom Verification Desk",
        "caller_number": "+855-92-XXX-814",
        "channel": "International VoIP Call",
        "metadata": {
            "is_unknown": True,
            "is_international_or_voip": True,
            "is_video_call": False,
            "caller_id_spoof_flag": True,
        },
        "turns": [
            {
                "speaker": "caller",
                "delay_sec": 0,
                "text": "This is Telecom Regulatory Authority. Your SIM is flagged for illegal spam and will be blocked today unless you complete urgent verification.",
            },
            {
                "speaker": "caller",
                "delay_sec": 6,
                "text": "Install AnyDesk QuickSupport APK from the link I sent so our officer can scan your device remotely without ending this call.",
            },
            {
                "speaker": "caller",
                "delay_sec": 12,
                "text": "Do not talk to anyone while screen sharing is on. Read out the 6-digit OTP coming on your phone right now to clear your record.",
            },
        ],
    },
    {
        "id": "global_fbi_ssa",
        "title": "FBI / SSA Warrant & Crypto Safe Wallet",
        "category": "Global",
        "risk_preview": "critical",
        "caller_name": "Federal Dispatch (US)",
        "caller_number": "+1-202-555-0194",
        "channel": "Spoofed Government Line",
        "metadata": {
            "is_unknown": True,
            "is_international_or_voip": True,
            "is_video_call": False,
            "caller_id_spoof_flag": True,
        },
        "turns": [
            {
                "speaker": "caller",
                "delay_sec": 0,
                "text": "This is Special Agent Miller with the FBI and Social Security Administration. Your SSN is suspended due to an active felony arrest warrant.",
            },
            {
                "speaker": "caller",
                "delay_sec": 6,
                "text": "You are under a federal gag order. Do not tell your spouse, bank teller, or attorney about this investigation or we will seize your assets.",
            },
            {
                "speaker": "caller",
                "delay_sec": 12,
                "text": "Withdraw your savings immediately and move them into a government-secured crypto wallet or purchase gold bars for federal safekeeping.",
            },
        ],
    },
    {
        "id": "benign_courier_call",
        "title": "Normal Courier Delivery (False-Positive Test)",
        "category": "Legitimate",
        "risk_preview": "safe",
        "caller_name": "BlueDart Delivery",
        "caller_number": "+91-80-4012-XXXX",
        "channel": "Standard Mobile Call",
        "metadata": {
            "is_unknown": True,
            "is_international_or_voip": False,
            "is_video_call": False,
            "caller_id_spoof_flag": False,
        },
        "turns": [
            {
                "speaker": "caller",
                "delay_sec": 0,
                "text": "Hello, your courier parcel from Bengaluru is out for delivery today between 2 PM and 5 PM.",
            },
            {
                "speaker": "caller",
                "delay_sec": 6,
                "text": "Please confirm if someone is home to receive it at the gate, or I can reschedule delivery for tomorrow morning.",
            },
        ],
    },
]


# Quick-report chips displayed inside the floating CallShield overlay
QUICK_REPORT_CHIPS = [
    {"id": "chip_police", "label": "Claims Police / CBI / ED", "phrase": "Caller claims to be from Police, CBI, ED, or Customs and threatens an arrest warrant."},
    {"id": "chip_digital_arrest", "label": "Says 'Digital Arrest'", "phrase": "Caller says I am under digital arrest and must stay on the video call."},
    {"id": "chip_parcel", "label": "Drugs / Illegal Parcel", "phrase": "Caller says a FedEx/Customs parcel in my name contains drugs or fake passports."},
    {"id": "chip_secrecy", "label": "Told Not to Tell Family", "phrase": "Caller ordered me not to tell my family or lawyer under national security secrecy."},
    {"id": "chip_money", "label": "Demands 'Safe Account' Transfer", "phrase": "Caller demands money transfer to an RBI or government safe account for verification."},
    {"id": "chip_remote", "label": "Wants AnyDesk / OTP", "phrase": "Caller asked me to install AnyDesk/screen share app or share an OTP."},
    {"id": "chip_trai", "label": "SIM / Aadhaar Disconnection", "phrase": "Automated TRAI message warned my SIM and Aadhaar will be disconnected due to crime."},
    {"id": "chip_warrant", "label": "Sent Fake Warrant PDF", "phrase": "Caller sent an arrest warrant or court order PDF on WhatsApp."},
]
