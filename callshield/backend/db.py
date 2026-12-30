"""SQLite persistence layer for CallShield (contacts, call sessions, events, family alerts, calibration)."""

from __future__ import annotations

import json
import sqlite3
import threading
import uuid
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterator


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


class CallShieldDB:
    """Thread-safe SQLite repository with parameterized queries everywhere."""

    def __init__(self, db_path: Path) -> None:
        self.db_path = db_path
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._init_schema()
        self._seed_defaults()

    @contextmanager
    def _conn(self) -> Iterator[sqlite3.Connection]:
        with self._lock:
            conn = sqlite3.connect(str(self.db_path), timeout=10.0)
            conn.row_factory = sqlite3.Row
            conn.execute("PRAGMA journal_mode=WAL")
            conn.execute("PRAGMA foreign_keys=ON")
            try:
                yield conn
                conn.commit()
            finally:
                conn.close()

    def _init_schema(self) -> None:
        with self._conn() as conn:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS trusted_contacts (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    relation TEXT NOT NULL,
                    phone TEXT NOT NULL,
                    channel TEXT NOT NULL DEFAULT 'sms_whatsapp',
                    is_primary INTEGER NOT NULL DEFAULT 0,
                    notify_threshold INTEGER NOT NULL DEFAULT 55,
                    created_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS call_sessions (
                    id TEXT PRIMARY KEY,
                    caller_name TEXT NOT NULL,
                    caller_number TEXT NOT NULL,
                    channel TEXT NOT NULL,
                    scenario_id TEXT,
                    metadata_json TEXT NOT NULL,
                    max_risk_score INTEGER NOT NULL DEFAULT 0,
                    latest_risk_score INTEGER NOT NULL DEFAULT 0,
                    latest_risk_level TEXT NOT NULL DEFAULT 'safe',
                    status TEXT NOT NULL DEFAULT 'active',
                    feedback TEXT,
                    started_at TEXT NOT NULL,
                    ended_at TEXT
                );

                CREATE TABLE IF NOT EXISTS session_events (
                    id TEXT PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    source TEXT NOT NULL,
                    redacted_text TEXT NOT NULL,
                    redacted_pii_json TEXT NOT NULL,
                    risk_score INTEGER NOT NULL,
                    risk_level TEXT NOT NULL,
                    signals_json TEXT NOT NULL,
                    phases_json TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (session_id) REFERENCES call_sessions(id) ON DELETE CASCADE
                );

                CREATE TABLE IF NOT EXISTS family_alerts (
                    id TEXT PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    contact_id TEXT,
                    contact_name TEXT NOT NULL,
                    contact_phone TEXT NOT NULL,
                    discreet INTEGER NOT NULL DEFAULT 1,
                    risk_score INTEGER NOT NULL,
                    risk_level TEXT NOT NULL,
                    caller_label TEXT NOT NULL,
                    tactics_json TEXT NOT NULL,
                    message_text TEXT NOT NULL,
                    recommended_action TEXT NOT NULL,
                    status TEXT NOT NULL DEFAULT 'delivered',
                    acknowledged_at TEXT,
                    acknowledged_note TEXT,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (session_id) REFERENCES call_sessions(id) ON DELETE CASCADE
                );

                CREATE TABLE IF NOT EXISTS settings (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                );
                """
            )

    def _seed_defaults(self) -> None:
        with self._conn() as conn:
            count = conn.execute("SELECT COUNT(*) FROM trusted_contacts").fetchone()[0]
            if count == 0:
                now = utc_now()
                defaults = [
                    (
                        "cnt-primary",
                        "Priya Sharma",
                        "Daughter",
                        "+91-98200-01122",
                        "sms_whatsapp",
                        1,
                        55,
                        now,
                    ),
                    (
                        "cnt-backup",
                        "Arjun Sharma",
                        "Son",
                        "+91-98111-03344",
                        "call_sms",
                        0,
                        70,
                        now,
                    ),
                ]
                conn.executemany(
                    """
                    INSERT INTO trusted_contacts
                    (id, name, relation, phone, channel, is_primary, notify_threshold, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    defaults,
                )

            existing_settings = conn.execute("SELECT COUNT(*) FROM settings").fetchone()[0]
            if existing_settings == 0:
                defaults_s = [
                    ("language", "en"),
                    ("discreet_mode", "true"),
                    ("auto_suggest_alert", "true"),
                    ("audio_cue_enabled", "true"),
                    ("on_device_only", "true"),
                    ("enable_optional_llm", "false"),
                ]
                conn.executemany("INSERT INTO settings (key, value) VALUES (?, ?)", defaults_s)

    # --- Settings ---
    def get_settings(self) -> dict[str, Any]:
        with self._conn() as conn:
            rows = conn.execute("SELECT key, value FROM settings").fetchall()
        out: dict[str, Any] = {}
        for row in rows:
            val = row["value"]
            if val in {"true", "false"}:
                out[row["key"]] = val == "true"
            else:
                out[row["key"]] = val
        return out

    def update_settings(self, updates: dict[str, Any]) -> dict[str, Any]:
        allowed = {
            "language",
            "discreet_mode",
            "auto_suggest_alert",
            "audio_cue_enabled",
            "on_device_only",
            "enable_optional_llm",
        }
        with self._conn() as conn:
            for k, v in updates.items():
                if k in allowed:
                    serialized = ("true" if v else "false") if isinstance(v, bool) else str(v)
                    conn.execute(
                        "INSERT INTO settings (key, value) VALUES (?, ?) "
                        "ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                        (k, serialized),
                    )
        return self.get_settings()

    # --- Trusted Contacts ---
    def list_contacts(self) -> list[dict[str, Any]]:
        with self._conn() as conn:
            rows = conn.execute(
                "SELECT * FROM trusted_contacts ORDER BY is_primary DESC, created_at ASC"
            ).fetchall()
        return [self._row_to_contact(r) for r in rows]

    def add_contact(
        self,
        *,
        name: str,
        relation: str,
        phone: str,
        channel: str = "sms_whatsapp",
        is_primary: bool = False,
        notify_threshold: int = 55,
    ) -> dict[str, Any]:
        cid = f"cnt-{uuid.uuid4().hex[:8]}"
        now = utc_now()
        with self._conn() as conn:
            if is_primary:
                conn.execute("UPDATE trusted_contacts SET is_primary = 0")
            conn.execute(
                """
                INSERT INTO trusted_contacts
                (id, name, relation, phone, channel, is_primary, notify_threshold, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (cid, name.strip(), relation.strip(), phone.strip(), channel, int(is_primary), int(notify_threshold), now),
            )
            row = conn.execute("SELECT * FROM trusted_contacts WHERE id = ?", (cid,)).fetchone()
        return self._row_to_contact(row)

    def update_contact(self, contact_id: str, updates: dict[str, Any]) -> dict[str, Any] | None:
        with self._conn() as conn:
            existing = conn.execute("SELECT * FROM trusted_contacts WHERE id = ?", (contact_id,)).fetchone()
            if not existing:
                return None
            if updates.get("is_primary"):
                conn.execute("UPDATE trusted_contacts SET is_primary = 0")
            fields = []
            vals = []
            for col in ("name", "relation", "phone", "channel", "notify_threshold"):
                if col in updates and updates[col] is not None:
                    fields.append(f"{col} = ?")
                    vals.append(int(updates[col]) if col == "notify_threshold" else str(updates[col]).strip())
            if "is_primary" in updates and updates["is_primary"] is not None:
                fields.append("is_primary = ?")
                vals.append(1 if updates["is_primary"] else 0)
            if fields:
                vals.append(contact_id)
                conn.execute(f"UPDATE trusted_contacts SET {', '.join(fields)} WHERE id = ?", vals)
            row = conn.execute("SELECT * FROM trusted_contacts WHERE id = ?", (contact_id,)).fetchone()
        return self._row_to_contact(row)

    def delete_contact(self, contact_id: str) -> bool:
        with self._conn() as conn:
            cur = conn.execute("DELETE FROM trusted_contacts WHERE id = ?", (contact_id,))
            return cur.rowcount > 0

    @staticmethod
    def _row_to_contact(row: sqlite3.Row) -> dict[str, Any]:
        return {
            "id": row["id"],
            "name": row["name"],
            "relation": row["relation"],
            "phone": row["phone"],
            "channel": row["channel"],
            "is_primary": bool(row["is_primary"]),
            "notify_threshold": int(row["notify_threshold"]),
            "created_at": row["created_at"],
        }

    # --- Sessions & Events ---
    def create_session(
        self,
        *,
        caller_name: str,
        caller_number: str,
        channel: str,
        scenario_id: str | None = None,
        metadata: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        sid = f"call-{uuid.uuid4().hex[:10]}"
        now = utc_now()
        with self._conn() as conn:
            conn.execute(
                """
                INSERT INTO call_sessions
                (id, caller_name, caller_number, channel, scenario_id, metadata_json, started_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (sid, caller_name.strip(), caller_number.strip(), channel.strip(), scenario_id, json.dumps(metadata or {}), now),
            )
            row = conn.execute("SELECT * FROM call_sessions WHERE id = ?", (sid,)).fetchone()
        return self._row_to_session(row, events=[])

    def get_session(self, session_id: str) -> dict[str, Any] | None:
        with self._conn() as conn:
            row = conn.execute("SELECT * FROM call_sessions WHERE id = ?", (session_id,)).fetchone()
            if not row:
                return None
            ev_rows = conn.execute(
                "SELECT * FROM session_events WHERE session_id = ? ORDER BY created_at ASC",
                (session_id,),
            ).fetchall()
        return self._row_to_session(row, events=[self._row_to_event(e) for e in ev_rows])

    def list_sessions(self, limit: int = 30) -> list[dict[str, Any]]:
        with self._conn() as conn:
            rows = conn.execute(
                "SELECT * FROM call_sessions ORDER BY started_at DESC LIMIT ?",
                (int(limit),),
            ).fetchall()
            result = []
            for r in rows:
                cnt = conn.execute(
                    "SELECT COUNT(*) FROM session_events WHERE session_id = ?", (r["id"],)
                ).fetchone()[0]
                alert_cnt = conn.execute(
                    "SELECT COUNT(*) FROM family_alerts WHERE session_id = ?", (r["id"],)
                ).fetchone()[0]
                s = self._row_to_session(r, events=None)
                s["event_count"] = cnt
                s["alert_count"] = alert_cnt
                result.append(s)
        return result

    def append_event(
        self,
        *,
        session_id: str,
        source: str,
        redacted_text: str,
        redacted_pii_types: list[str],
        risk_score: int,
        risk_level: str,
        signals: list[dict[str, Any]],
        phases: list[str],
        metadata_update: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        eid = f"evt-{uuid.uuid4().hex[:10]}"
        now = utc_now()
        with self._conn() as conn:
            s_row = conn.execute("SELECT * FROM call_sessions WHERE id = ?", (session_id,)).fetchone()
            if not s_row:
                raise KeyError(f"Session {session_id} not found")
            meta = json.loads(s_row["metadata_json"])
            if metadata_update:
                meta.update(metadata_update)
            max_score = max(int(s_row["max_risk_score"]), int(risk_score))
            conn.execute(
                """
                INSERT INTO session_events
                (id, session_id, source, redacted_text, redacted_pii_json, risk_score, risk_level, signals_json, phases_json, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    eid,
                    session_id,
                    source,
                    redacted_text,
                    json.dumps(redacted_pii_types),
                    int(risk_score),
                    risk_level,
                    json.dumps(signals),
                    json.dumps(phases),
                    now,
                ),
            )
            conn.execute(
                """
                UPDATE call_sessions
                SET latest_risk_score = ?, max_risk_score = ?, latest_risk_level = ?, metadata_json = ?
                WHERE id = ?
                """,
                (int(risk_score), max_score, risk_level, json.dumps(meta), session_id),
            )
            ev = conn.execute("SELECT * FROM session_events WHERE id = ?", (eid,)).fetchone()
        return self._row_to_event(ev)

    def end_session(self, session_id: str) -> dict[str, Any] | None:
        now = utc_now()
        with self._conn() as conn:
            cur = conn.execute(
                "UPDATE call_sessions SET status = 'ended', ended_at = ? WHERE id = ?",
                (now, session_id),
            )
            if cur.rowcount == 0:
                return None
        return self.get_session(session_id)

    def set_session_feedback(self, session_id: str, feedback: str) -> dict[str, Any] | None:
        if feedback not in {"confirmed_scam", "false_positive", "unsure"}:
            raise ValueError("Invalid feedback value")
        with self._conn() as conn:
            cur = conn.execute(
                "UPDATE call_sessions SET feedback = ? WHERE id = ?",
                (feedback, session_id),
            )
            if cur.rowcount == 0:
                return None
        return self.get_session(session_id)

    def get_feedback_bias(self) -> float:
        """Gentle self-calibration from user false-positive vs confirmed-scam labels."""
        with self._conn() as conn:
            fp = conn.execute("SELECT COUNT(*) FROM call_sessions WHERE feedback = 'false_positive'").fetchone()[0]
            sc = conn.execute("SELECT COUNT(*) FROM call_sessions WHERE feedback = 'confirmed_scam'").fetchone()[0]
        # Bounded gently to avoid poisoning by a few misclicks
        return max(-8.0, min(4.0, (sc * 0.5) - (fp * 1.5)))

    def get_stats(self) -> dict[str, Any]:
        with self._conn() as conn:
            total_calls = conn.execute("SELECT COUNT(*) FROM call_sessions").fetchone()[0]
            high_risk_calls = conn.execute("SELECT COUNT(*) FROM call_sessions WHERE max_risk_score >= 50").fetchone()[0]
            total_alerts = conn.execute("SELECT COUNT(*) FROM family_alerts").fetchone()[0]
            unack_alerts = conn.execute("SELECT COUNT(*) FROM family_alerts WHERE status = 'delivered'").fetchone()[0]
            false_positives = conn.execute("SELECT COUNT(*) FROM call_sessions WHERE feedback = 'false_positive'").fetchone()[0]
        return {
            "total_calls": total_calls,
            "high_risk_calls": high_risk_calls,
            "total_alerts": total_alerts,
            "unacknowledged_alerts": unack_alerts,
            "false_positives": false_positives,
        }

    # --- Family Alerts ---
    def create_alert(
        self,
        *,
        session_id: str,
        contact_id: str | None,
        contact_name: str,
        contact_phone: str,
        discreet: bool,
        risk_score: int,
        risk_level: str,
        caller_label: str,
        tactics: list[str],
        message_text: str,
        recommended_action: str,
    ) -> dict[str, Any]:
        aid = f"alrt-{uuid.uuid4().hex[:8]}"
        now = utc_now()
        with self._conn() as conn:
            conn.execute(
                """
                INSERT INTO family_alerts
                (id, session_id, contact_id, contact_name, contact_phone, discreet,
                 risk_score, risk_level, caller_label, tactics_json, message_text,
                 recommended_action, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'delivered', ?)
                """,
                (
                    aid,
                    session_id,
                    contact_id,
                    contact_name,
                    contact_phone,
                    int(discreet),
                    int(risk_score),
                    risk_level,
                    caller_label,
                    json.dumps(tactics),
                    message_text,
                    recommended_action,
                    now,
                ),
            )
            row = conn.execute("SELECT * FROM family_alerts WHERE id = ?", (aid,)).fetchone()
        return self._row_to_alert(row)

    def list_alerts(self, limit: int = 50) -> list[dict[str, Any]]:
        with self._conn() as conn:
            rows = conn.execute(
                "SELECT * FROM family_alerts ORDER BY created_at DESC LIMIT ?",
                (int(limit),),
            ).fetchall()
        return [self._row_to_alert(r) for r in rows]

    def acknowledge_alert(self, alert_id: str, note: str = "", status: str = "acknowledged") -> dict[str, Any] | None:
        if status not in {"acknowledged", "safe_verified", "escalated_1930"}:
            raise ValueError("Invalid alert status")
        now = utc_now()
        with self._conn() as conn:
            cur = conn.execute(
                """
                UPDATE family_alerts
                SET status = ?, acknowledged_at = ?, acknowledged_note = ?
                WHERE id = ?
                """,
                (status, now, note.strip()[:280], alert_id),
            )
            if cur.rowcount == 0:
                return None
            row = conn.execute("SELECT * FROM family_alerts WHERE id = ?", (alert_id,)).fetchone()
        return self._row_to_alert(row)

    @staticmethod
    def _row_to_session(row: sqlite3.Row, events: list[dict[str, Any]] | None) -> dict[str, Any]:
        out = {
            "id": row["id"],
            "caller_name": row["caller_name"],
            "caller_number": row["caller_number"],
            "channel": row["channel"],
            "scenario_id": row["scenario_id"],
            "metadata": json.loads(row["metadata_json"]),
            "max_risk_score": int(row["max_risk_score"]),
            "latest_risk_score": int(row["latest_risk_score"]),
            "latest_risk_level": row["latest_risk_level"],
            "status": row["status"],
            "feedback": row["feedback"],
            "started_at": row["started_at"],
            "ended_at": row["ended_at"],
        }
        if events is not None:
            out["events"] = events
        return out

    @staticmethod
    def _row_to_event(row: sqlite3.Row) -> dict[str, Any]:
        return {
            "id": row["id"],
            "session_id": row["session_id"],
            "source": row["source"],
            "redacted_text": row["redacted_text"],
            "redacted_pii_types": json.loads(row["redacted_pii_json"]),
            "risk_score": int(row["risk_score"]),
            "risk_level": row["risk_level"],
            "signals": json.loads(row["signals_json"]),
            "phases": json.loads(row["phases_json"]),
            "created_at": row["created_at"],
        }

    @staticmethod
    def _row_to_alert(row: sqlite3.Row) -> dict[str, Any]:
        return {
            "id": row["id"],
            "session_id": row["session_id"],
            "contact_id": row["contact_id"],
            "contact_name": row["contact_name"],
            "contact_phone": row["contact_phone"],
            "discreet": bool(row["discreet"]),
            "risk_score": int(row["risk_score"]),
            "risk_level": row["risk_level"],
            "caller_label": row["caller_label"],
            "tactics": json.loads(row["tactics_json"]),
            "message_text": row["message_text"],
            "recommended_action": row["recommended_action"],
            "status": row["status"],
            "acknowledged_at": row["acknowledged_at"],
            "acknowledged_note": row["acknowledged_note"],
            "created_at": row["created_at"],
        }
