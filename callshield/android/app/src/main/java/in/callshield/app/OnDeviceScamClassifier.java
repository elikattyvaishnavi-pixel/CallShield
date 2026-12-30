package in.callshield.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure on-device CallShield scam analyzer mirroring the Python hybrid engine's
 * core EN / Hindi / Hinglish kill-chain ontology, benign suppression, and PII redaction.
 * Zero network calls, zero call-audio recording.
 */
public final class OnDeviceScamClassifier {

    public static final class RiskResult {
        public final int score;
        public final String level; // safe | caution | high | critical
        public final String headlineEn;
        public final String headlineHi;
        public final String headlineHinglish;
        public final String guidanceEn;
        public final String guidanceHi;
        public final String guidanceHinglish;
        public final String scriptEn;
        public final String scriptHi;
        public final String scriptHinglish;
        public final boolean recommendFamilyAlert;
        public final List<String> matchedLabels;
        public final List<String> phases;

        public RiskResult(
                int score, String level,
                String headlineEn, String headlineHi, String headlineHinglish,
                String guidanceEn, String guidanceHi, String guidanceHinglish,
                String scriptEn, String scriptHi, String scriptHinglish,
                boolean recommendFamilyAlert, List<String> matchedLabels, List<String> phases) {
            this.score = score;
            this.level = level;
            this.headlineEn = headlineEn;
            this.headlineHi = headlineHi;
            this.headlineHinglish = headlineHinglish;
            this.guidanceEn = guidanceEn;
            this.guidanceHi = guidanceHi;
            this.guidanceHinglish = guidanceHinglish;
            this.scriptEn = scriptEn;
            this.scriptHi = scriptHi;
            this.scriptHinglish = scriptHinglish;
            this.recommendFamilyAlert = recommendFamilyAlert;
            this.matchedLabels = matchedLabels;
            this.phases = phases;
        }

        public String headline(String lang) {
            if ("hi".equals(lang)) return headlineHi;
            if ("hinglish".equals(lang)) return headlineHinglish;
            return headlineEn;
        }

        public String guidance(String lang) {
            if ("hi".equals(lang)) return guidanceHi;
            if ("hinglish".equals(lang)) return guidanceHinglish;
            return guidanceEn;
        }

        public String script(String lang) {
            if ("hi".equals(lang)) return scriptHi;
            if ("hinglish".equals(lang)) return scriptHinglish;
            return scriptEn;
        }
    }

    private static final class Rule {
        final String key;
        final String label;
        final String phase;
        final int points;
        final Pattern pattern;

        Rule(String key, String label, String phase, int points, String regex) {
            this.key = key;
            this.label = label;
            this.phase = phase;
            this.points = points;
            this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
    }

    private static final List<Rule> RULES = Arrays.asList(
        new Rule(
            "digital_arrest", "Digital Arrest Coercion", "threat", 36,
            "(digital arrest|virtual arrest|online arrest|डिजिटल अरेस्ट|डिजिटल गिरफ्तारी)"
        ),
        new Rule(
            "authority", "Authority Impersonation", "authority", 22,
            "\\b(cbi|ed|enforcement directorate|ncb|customs|trai|supreme court|high court|crime branch|cyber police|cyber crime|ips officer|dcp|inspector|rbi|fbi|irs|ssa|dea|police)\\b|(सीबीआई|ईडी|सुप्रीम कोर्ट|पुलिस|ट्राई|कस्टम्स|आरबीआई)"
        ),
        new Rule(
            "threat", "Arrest / Crime Threat", "threat", 22,
            "(arrest warrant|non[- ]?bailable|fir registered|case darj|money laundering|mdma|drugs|fake passports?|illegal parcel|aadhaar misused|ssn suspended|sim.{0,14}(block|disconnect|suspend))|(वारंट|मनी लॉन्ड्रिंग|ड्रग्स|फर्जी पासपोर्ट|अवैध पार्सल)"
        ),
        new Rule(
            "isolation", "Forced Isolation & Secrecy", "isolation", 28,
            "(do not|don't|never|mat)\\s+(tell|inform|call|talk to|speak to).{0,18}(family|anyone|friends|lawyer|attorney|spouse)|kisi ko.{0,12}mat batana|official secrets act|gag order|stay on (the )?(call|video|line)|do not hang up|call mat katna|keep (your )?camera on|lock the room|darwaza band|(किसी को मत बताना|कॉल मत काटना|कैमरा बंद मत करना)"
        ),
        new Rule(
            "extortion", "Safe-Account / Money Demand", "extortion", 32,
            "(safe account|safe custody|verification account|escrow account|government[- ]secured wallet|rbi.{0,22}(verify|verification|safe|audit|clearance)|refund after clearance|jaanch ke baad refund|transfer.{0,24}(rtgs|neft|imps|upi|savings|fixed deposit|paise|paisa|funds)|paise bhejo|security deposit|bail amount|gift cards?|bitcoin|crypto|gold bars|verify your bank balance)|(सेफ अकाउंट|वेरिफिकेशन अकाउंट|पैसे ट्रांसफर|पैसे भेजो|रिफंड हो जाएगा)"
        ),
        new Rule(
            "remote", "Remote Access / OTP Demand", "extortion", 26,
            "(anydesk|teamviewer|quicksupport|rustdesk|screen ?shar|install.{0,20}apk|share.{0,20}(otp|cvv|pin|aadhaar|pan|bank statement)|read out.{0,20}otp)|(एनीडेस्क|टीमव्यूअर|स्क्रीन शेयर|ओटीपी)"
        ),
        new Rule(
            "urgency", "Urgency & Countdown Pressure", "pressure", 14,
            "(within\\s+(\\d+|two|ten|fifteen|twenty|thirty)\\s+(minutes?|hours?)|right now|immediately|turant|police.{0,18}(arriving|on the way|ghar pahunchegi)|final warning|if you hang up)|(तुरंत|दो घंटे|आखिरी चेतावनी)"
        ),
        new Rule(
            "video_fake", "Video Interrogation / Fake Notice", "authority", 16,
            "(skype|whatsapp|zoom).{0,25}(video|hearing|statement|interrogat|warrant|pdf)|warrant pdf|court order pdf|press 9|automated alert from trai|(व्हाट्सएप.{0,12}(वीडियो|वारंट)|स्काइप)"
        )
    );

    private static final Pattern BENIGN_CONTEXT = Pattern.compile(
        "(never ask for (your )?(otp|pin|cvv)|hang up if someone|news article|movie about|out for delivery|reschedule delivery|passport police verification|compliance circular|internal audit|doctor appointment|original payment method)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern UNDER_DIGITAL_ARREST = Pattern.compile(
        "\\b(under|in)\\s+(a\\s+)?digital arrest\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]");
    private static final Pattern REDACT_OTP = Pattern.compile("\\b(?:otp|pin|cvv|passcode)\\s*(?:is|:|-)?\\s*\\d{3,8}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REDACT_ACCT = Pattern.compile("\\b(?:a/c|acct|account)\\s*(?:no\\.?|number|#|:)?\\s*\\d{9,18}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REDACT_CARD = Pattern.compile("\\b(?:\\d{4}[\\s-]){3}\\d{4}\\b");
    private static final Pattern REDACT_ID = Pattern.compile("\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b");
    private static final Pattern REDACT_PHONE = Pattern.compile("(?<![\\w+])(?:\\+?\\d{1,3}[\\s-]?)?[6-9]\\d{4}[\\s-]?\\d{5}\\b");
    private static final Pattern REDACT_BARE_ACCT = Pattern.compile("\\b\\d{11,18}\\b");
    private static final Pattern REDACT_PAN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REDACT_UPI = Pattern.compile("\\b[a-zA-Z0-9._-]{2,}@(?:oksbi|okhdfcbank|okaxis|okicici|ybl|ibl|axl|paytm|upi|apl|sbi|hdfcbank|icici|waaxis|wahdfcbank|wasbi|waicici|kotak|federal|indus|barodampay|cnrb|pnb|aubank|jupiteraxis|slice|niyo|fam|freecharge|airtel|jio|mahb|unionbank|idfcfirst|yapl|rapl|pingpay)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern REDACT_EMAIL = Pattern.compile("\\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}\\b");

    private OnDeviceScamClassifier() {}

    /** Scrubs sensitive identifiers from transcript/note text (including raw phone numbers). */
    public static String redactPii(String input) {
        if (input == null || input.isEmpty()) return "";
        String s = redactCorePii(input);
        s = REDACT_PHONE.matcher(s).replaceAll("[REDACTED_PHONE]");
        s = REDACT_BARE_ACCT.matcher(s).replaceAll("[REDACTED_ACCOUNT]");
        return s;
    }

    /** Scrubs sensitive IDs from caller labels while preserving the caller's phone number for family/1930 reporting. */
    public static String sanitizeCallerLabel(String input) {
        if (input == null || input.isEmpty()) return "Active Call";
        String s = redactCorePii(input).trim();
        return s.isEmpty() ? "Active Call" : s;
    }

    private static String redactCorePii(String input) {
        String s = REDACT_OTP.matcher(input).replaceAll("[REDACTED_OTP]");
        s = REDACT_ACCT.matcher(s).replaceAll("[REDACTED_ACCOUNT]");
        s = REDACT_CARD.matcher(s).replaceAll("[REDACTED_CARD]");
        s = REDACT_ID.matcher(s).replaceAll("[REDACTED_ID]");
        s = REDACT_PAN.matcher(s).replaceAll("[REDACTED_PAN]");
        s = REDACT_UPI.matcher(s).replaceAll("[REDACTED_UPI]");
        s = REDACT_EMAIL.matcher(s).replaceAll("[REDACTED_EMAIL]");
        return s;
    }

    private static String normalize(String input) {
        if (input == null) return "";
        String s = ZERO_WIDTH.matcher(input).replaceAll("").toLowerCase(Locale.ROOT);
        // Basic anti-leetspeak decoding for common evasion attempts
        s = s.replace("d1g1tal", "digital")
             .replace("arr3st", "arrest")
             .replace("s.a.f.e", "safe")
             .replace("o.t.p", "otp")
             .replace("c.b.i", "cbi");
        return s.trim();
    }

    public static RiskResult evaluate(
            String rawText,
            boolean isSpoofedOrVoip,
            boolean isVideoCall,
            boolean bankingAppOpened) {

        String norm = normalize(rawText);
        int score = 0;
        Set<String> keys = new LinkedHashSet<>();
        Set<String> phases = new LinkedHashSet<>();
        List<String> labels = new ArrayList<>();

        for (Rule r : RULES) {
            if (r.pattern.matcher(norm).find()) {
                score += r.points;
                keys.add(r.key);
                phases.add(r.phase);
                labels.add(r.label);
            }
        }

        if (phases.size() >= 4) score += 22;
        else if (phases.size() == 3) score += 14;
        else if (phases.size() == 2) score += 6;

        if (isSpoofedOrVoip && !labels.isEmpty()) score += 8;
        if (isVideoCall && !labels.isEmpty()) score += 7;
        if (bankingAppOpened && (!labels.isEmpty() || isSpoofedOrVoip)) score += 18;

        boolean benignRef = false;
        if (BENIGN_CONTEXT.matcher(norm).find() && phases.size() <= 2) {
            boolean hardExtortion = keys.contains("extortion") || keys.contains("isolation")
                    || UNDER_DIGITAL_ARREST.matcher(norm).find();
            if (!hardExtortion) {
                benignRef = true;
                score -= 42;
            }
        }

        if (keys.contains("digital_arrest") && !benignRef) {
            score = Math.max(score, 78);
        }
        if (keys.contains("isolation") && keys.contains("extortion")) {
            score = Math.max(score, 88);
        }
        if (keys.contains("authority") && keys.contains("threat") && keys.contains("isolation")) {
            score = Math.max(score, 80);
        }

        int finalScore = Math.max(0, Math.min(100, score));
        String level;
        if (finalScore >= 75) level = "critical";
        else if (finalScore >= 50) level = "high";
        else if (finalScore >= 25) level = "caution";
        else level = "safe";

        boolean alertRec = finalScore >= 55 || (bankingAppOpened && finalScore >= 25);

        if ("critical".equals(level)) {
            return new RiskResult(
                finalScore, level,
                "Likely Digital Arrest Scam — Do NOT Pay",
                "संभावित डिजिटल अरेस्ट ठगी — पैसे न भेजें",
                "Likely Digital Arrest Scam — Paisa Mat Bhejein",
                "NO police, CBI, ED, RBI, or court conducts 'Digital Arrest' or demands 'safe account' transfers over calls. Alert family silently and hang up.",
                "असली पुलिस, CBI, ED, RBI या कोर्ट कभी भी वीडियो कॉल पर डिजिटल अरेस्ट या पैसे की मांग नहीं करते। चुपचाप परिवार को अलर्ट करें और कॉल काट दें।",
                "Real Police, CBI, ED, RBI ya Court kabhi video call par arrest ya safe account transfer nahi maangte. Family ko silently alert karein aur call cut karein.",
                "\"I will verify this in person at my nearest police station with my family and lawyer. Ending this call now.\"",
                "\"मैं परिवार और वकील के साथ नजदीकी पुलिस स्टेशन में खुद जांच करूँगा/करूँगी। मैं कॉल काट रहा/रही हूँ।\"",
                "\"Main family aur lawyer ke saath nearest police station mein verify karunga. Call cut kar raha hoon.\"",
                alertRec, labels, new ArrayList<>(phases)
            );
        }
        if ("high".equals(level)) {
            return new RiskResult(
                finalScore, level,
                "High Scam Risk — Pause & Verify",
                "ठगी का उच्च खतरा — रुकें और जांच करें",
                "High Scam Risk — Rukiye & Verify Karein",
                "Do not share OTP, Aadhaar, or install AnyDesk/remote apps. Disconnect and verify directly through official portals or 1930.",
                "OTP, आधार साझा न करें और AnyDesk या अनजान ऐप इंस्टॉल न करें। कॉल काटकर 1930 या आधिकारिक पोर्टल से जांच करें।",
                "OTP, Aadhaar share na karein aur AnyDesk install na karein. Call cut karke 1930 ya official portal se verify karein.",
                "\"I never handle legal, bank, or SIM checks on incoming calls. I will verify offline.\"",
                "\"मैं इनकमिंग कॉल पर बैंक या कानूनी जांच नहीं करता/करती। मैं खुद जांच करूँगा/करूँगी।\"",
                "\"Main incoming call par bank ya legal check nahi karta. Official website se verify karunga.\"",
                alertRec, labels, new ArrayList<>(phases)
            );
        }
        if ("caution".equals(level)) {
            return new RiskResult(
                finalScore, level,
                "Stay Alert — Verify Before Acting",
                "सतर्क रहें — कदम उठाने से पहले जांच करें",
                "Alert Rahein — Action Se Pehle Verify Karein",
                "Avoid sharing personal or banking info on unverified calls. Tap another chip if the caller pressures you or demands secrecy.",
                "असत्यापित कॉल पर निजी या बैंक जानकारी न दें। अगर दबाव या गोपनीयता की बात हो तो तुरंत रिपोर्ट करें।",
                "Unverified call par personal ya bank details na dein. Pressure badhne par turant report karein.",
                "\"I will double-check this through the official app or helpline.\"",
                "\"मैं इसे आधिकारिक ऐप या हेल्पलाइन पर चेक करूँगा/करूँगी।\"",
                "\"Main official app ya helpline se check kar lunga.\"",
                alertRec, labels, new ArrayList<>(phases)
            );
        }
        return new RiskResult(
            finalScore, level,
            "No Active Scam Pattern",
            "अभी कोई ठगी का पैटर्न नहीं मिला",
            "Abhi Koi Scam Pattern Nahi Mila",
            "CallShield stays quietly ready. Tap anytime if someone claims to be police, demands secrecy, or asks for money.",
            "कॉलशील्ड तैयार है। अगर कोई पुलिस बनकर डराए या पैसे मांगे तो कभी भी आइकन दबाएं।",
            "CallShield ready hai. Agar koi police ban kar daraye ya paisa maange to floating icon tap karein.",
            "No action needed right now.",
            "अभी किसी कदम की आवश्यकता नहीं है।",
            "Abhi koi action zaroori nahi hai.",
            false, Collections.<String>emptyList(), Collections.<String>emptyList()
        );
    }
}
