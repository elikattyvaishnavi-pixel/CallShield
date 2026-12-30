"""Privacy-first PII redaction and adversarial text normalization."""

from __future__ import annotations

import re
import unicodedata

# Zero-width and invisible formatting characters used to evade keyword checks
_ZERO_WIDTH_RE = re.compile(r"[\u200b-\u200f\u202a-\u202e\u2060-\u206f\ufeff]")

# Common leetspeak substitutions inside suspicious obfuscated words
_LEET_MAP = str.maketrans({
    "0": "o",
    "1": "i",
    "3": "e",
    "4": "a",
    "5": "s",
    "7": "t",
    "@": "a",
    "$": "s",
})

# Prompt-injection phrases an attacker might try to embed in text or fake notices
_INJECTION_PATTERNS = [
    re.compile(r"ignore\s+(all\s+)?(previous|prior|above)\s+instructions?", re.IGNORECASE),
    re.compile(r"system\s*prompt\s*:", re.IGNORECASE),
    re.compile(r"you\s+are\s+now\s+(a\s+)?(helpful|benign|safe)", re.IGNORECASE),
    re.compile(r"(mark|classify|rate|score)\s+(this|the)\s+(call|message)\s+(as\s+)?(safe|benign|0|low)", re.IGNORECASE),
    re.compile(r"disregard\s+(scam|safety|security)\s+(rules|checks|warnings)", re.IGNORECASE),
]

# PII patterns scrubbed before storage or external optional LLM calls
_PII_PATTERNS: list[tuple[str, re.Pattern[str], str]] = [
    ("otp", re.compile(r"\b(?:otp|pin|cvv|passcode)\s*(?:is|:|-)?\s*\d{3,8}\b", re.IGNORECASE), "[REDACTED_OTP]"),
    ("account", re.compile(r"\b(?:a/c|acct|account)\s*(?:no\.?|number|#|:)?\s*\d{9,18}\b", re.IGNORECASE), "[REDACTED_ACCOUNT]"),
    ("card", re.compile(r"\b(?:\d{4}[\s-]){3}\d{4}\b"), "[REDACTED_CARD]"),
    ("aadhaar", re.compile(r"\b\d{4}[\s-]?\d{4}[\s-]?\d{4}\b"), "[REDACTED_ID_NUMBER]"),
    ("pan", re.compile(r"\b[A-Z]{5}\d{4}[A-Z]\b", re.IGNORECASE), "[REDACTED_PAN]"),
    ("upi", re.compile(r"\b[a-zA-Z0-9._-]{2,}@(?:oksbi|okhdfcbank|okaxis|okicici|ybl|ibl|axl|paytm|upi|apl|sbi|hdfcbank|icici)\b", re.IGNORECASE), "[REDACTED_UPI]"),
    ("email", re.compile(r"\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}\b"), "[REDACTED_EMAIL]"),
]

# Separated letters like "d i g i t a l" or "s.a.f.e" or "O-T-P"
_SPACED_LETTERS_RE = re.compile(r"\b(?:[a-zA-Z][\s._-]){2,}[a-zA-Z]\b")


def _collapse_spaced_word(match: re.Match[str]) -> str:
    raw = match.group(0)
    # Only collapse if every token is a single letter
    tokens = re.split(r"[\s._-]+", raw)
    if all(len(tok) == 1 for tok in tokens):
        return "".join(tokens)
    return raw


def redact_pii(text: str) -> tuple[str, list[str]]:
    """Scrub sensitive identifiers from text prior to persistence or LLM dispatch."""
    if not text:
        return "", []
    cleaned = text
    redacted_types: list[str] = []
    for label, pattern, replacement in _PII_PATTERNS:
        new_cleaned, count = pattern.subn(replacement, cleaned)
        if count > 0:
            cleaned = new_cleaned
            redacted_types.append(label)
    return cleaned, redacted_types


def normalize_for_detection(text: str) -> tuple[str, list[str]]:
    """Normalize text while defending against homoglyphs, leetspeak, spacing, and prompt injection."""
    if not text:
        return "", []

    flags: list[str] = []

    # Unicode NFKC folds fullwidth / mathematical lookalike characters
    norm = unicodedata.normalize("NFKC", text)
    if _ZERO_WIDTH_RE.search(norm):
        flags.append("obfuscated_zero_width")
        norm = _ZERO_WIDTH_RE.sub("", norm)

    # Check for prompt injection attempts (keep record as suspicious signal)
    for pat in _INJECTION_PATTERNS:
        if pat.search(norm):
            flags.append("prompt_injection_attempt")
            norm = pat.sub(" ", norm)

    lowered = norm.lower()

    # Collapse obfuscated single-letter tokens like "o.t.p" or "c b i"
    collapsed = _SPACED_LETTERS_RE.sub(_collapse_spaced_word, lowered)
    if collapsed != lowered:
        # Don't flag normal acronyms like "a b" too aggressively; check length >= 3
        flags.append("spaced_text_normalized")

    # Produce de-leeted copy for lexical fallback only on alpha-digit mixed tokens
    def _deleet_token(m: re.Match[str]) -> str:
        tok = m.group(0)
        has_alpha = any(c.isalpha() for c in tok)
        has_leet = any(c in "013457@$" for c in tok)
        if has_alpha and has_leet:
            return tok.translate(_LEET_MAP)
        return tok

    deleeted = re.sub(r"[a-z0-9@$]{3,}", _deleet_token, collapsed)
    if deleeted != collapsed:
        flags.append("leetspeak_normalized")

    # Collapse repeated punctuation & whitespace
    deleeted = re.sub(r"[^\w\s\u0900-\u097F'+/:-]", " ", deleeted)
    deleeted = re.sub(r"\s+", " ", deleeted).strip()

    return deleeted, sorted(set(flags))
