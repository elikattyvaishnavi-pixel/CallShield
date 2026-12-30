"""FastAPI backend + SSE real-time stream + static web serving for CallShield."""

from __future__ import annotations

import asyncio
import json
from dataclasses import asdict
from datetime import datetime, timezone
from typing import Any

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import FileResponse, JSONResponse, StreamingResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from .config import (
    ANDROID_PLATFORM_NOTES,
    APP_NAME,
    APP_VERSION,
    DB_PATH,
    LEGAL_FACTS,
    LLM_ENDPOINT_URL,
    OFFICIAL_RESOURCES,
    RESEARCH_STATS,
    WEB_DIR,
)
from .corpus import QUICK_REPORT_CHIPS, SCENARIOS
from .db import CallShieldDB
from .engine import CallShieldEngine


# ---------------------------------------------------------------------------
# Request schemas
# ---------------------------------------------------------------------------
class StartCallRequest(BaseModel):
    caller_name: str = Field(default="Unknown Caller", min_length=1, max_length=120)
    caller_number: str = Field(default="Hidden / VoIP", min_length=1, max_length=64)
    channel: str = Field(default="Phone Call", min_length=1, max_length=80)
    scenario_id: str | None = Field(default=None, max_length=80)
    metadata: dict[str, Any] = Field(default_factory=dict)


class AnalyzeRequest(BaseModel):
    text: str = Field(default="", max_length=4000)
    source: str = Field(default="user_report", max_length=40)
    metadata: dict[str, Any] = Field(default_factory=dict)
    language: str = Field(default="en", pattern="^(en|hi|hinglish)$")


class AlertRequest(BaseModel):
    contact_id: str | None = Field(default=None, max_length=64)
    discreet: bool = True
    note: str = Field(default="", max_length=300)
    alert_all: bool = False


class AlertAckRequest(BaseModel):
    status: str = Field(default="acknowledged", pattern="^(acknowledged|safe_verified|escalated_1930)$")
    note: str = Field(default="", max_length=280)


class ContactCreateRequest(BaseModel):
    name: str = Field(..., min_length=1, max_length=80)
    relation: str = Field(..., min_length=1, max_length=50)
    phone: str = Field(..., min_length=5, max_length=32)
    channel: str = Field(default="sms_whatsapp", pattern="^(sms_whatsapp|call_sms|email)$")
    is_primary: bool = False
    notify_threshold: int = Field(default=55, ge=20, le=95)


class ContactUpdateRequest(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=80)
    relation: str | None = Field(default=None, min_length=1, max_length=50)
    phone: str | None = Field(default=None, min_length=5, max_length=32)
    channel: str | None = Field(default=None, pattern="^(sms_whatsapp|call_sms|email)$")
    is_primary: bool | None = None
    notify_threshold: int | None = Field(default=None, ge=20, le=95)


class FeedbackRequest(BaseModel):
    feedback: str = Field(..., pattern="^(confirmed_scam|false_positive|unsure)$")


class SettingsUpdateRequest(BaseModel):
    language: str | None = Field(default=None, pattern="^(en|hi|hinglish)$")
    discreet_mode: bool | None = None
    auto_suggest_alert: bool | None = None
    audio_cue_enabled: bool | None = None
    on_device_only: bool | None = None
    enable_optional_llm: bool | None = None


# ---------------------------------------------------------------------------
# Lightweight in-process SSE event broker (for live Family Guardian updates)
# ---------------------------------------------------------------------------
class EventBroker:
    def __init__(self) -> None:
        self._subscribers: set[asyncio.Queue[dict[str, Any]]] = set()

    def subscribe(self) -> asyncio.Queue[dict[str, Any]]:
        q: asyncio.Queue[dict[str, Any]] = asyncio.Queue(maxsize=100)
        self._subscribers.add(q)
        return q

    def unsubscribe(self, q: asyncio.Queue[dict[str, Any]]) -> None:
        self._subscribers.discard(q)

    async def publish(self, event_type: str, data: dict[str, Any]) -> None:
        payload = {"type": event_type, "data": data, "ts": datetime.now(timezone.utc).isoformat()}
        dead: list[asyncio.Queue[dict[str, Any]]] = []
        for q in list(self._subscribers):
            try:
                q.put_nowait(payload)
            except asyncio.QueueFull:
                dead.append(q)
        for q in dead:
            self._subscribers.discard(q)


def create_app(db_path=None) -> FastAPI:
    app = FastAPI(title=APP_NAME, version=APP_VERSION)
    db = CallShieldDB(db_path or DB_PATH)
    engine = CallShieldEngine()
    broker = EventBroker()

    app.state.db = db
    app.state.engine = engine
    app.state.broker = broker

    @app.middleware("http")
    async def add_security_headers(request: Request, call_next):
        response = await call_next(request)
        response.headers["X-Content-Type-Options"] = "nosniff"
        response.headers["X-Frame-Options"] = "SAMEORIGIN"
        response.headers["Referrer-Policy"] = "strict-origin-when-cross-origin"
        return response

    # --- Health & Bootstrap ---
    @app.get("/api/health")
    async def health() -> dict[str, Any]:
        return {
            "status": "ok",
            "app": APP_NAME,
            "version": APP_VERSION,
            "llm_configured": bool(LLM_ENDPOINT_URL),
            "engine": "on_device_hybrid",
        }

    @app.get("/api/bootstrap")
    async def bootstrap() -> dict[str, Any]:
        return {
            "app": APP_NAME,
            "version": APP_VERSION,
            "llm_configured": bool(LLM_ENDPOINT_URL),
            "settings": db.get_settings(),
            "stats": db.get_stats(),
            "contacts": db.list_contacts(),
            "scenarios": SCENARIOS,
            "quick_chips": QUICK_REPORT_CHIPS,
            "resources": OFFICIAL_RESOURCES,
            "legal_facts": LEGAL_FACTS,
            "research_stats": RESEARCH_STATS,
            "android_notes": ANDROID_PLATFORM_NOTES,
        }

    # --- Settings ---
    @app.get("/api/settings")
    async def get_settings() -> dict[str, Any]:
        return db.get_settings()

    @app.patch("/api/settings")
    async def patch_settings(req: SettingsUpdateRequest) -> dict[str, Any]:
        updates = req.model_dump(exclude_none=True)
        return db.update_settings(updates)

    # --- Contacts ---
    @app.get("/api/contacts")
    async def list_contacts() -> list[dict[str, Any]]:
        return db.list_contacts()

    @app.post("/api/contacts", status_code=201)
    async def create_contact(req: ContactCreateRequest) -> dict[str, Any]:
        return db.add_contact(**req.model_dump())

    @app.patch("/api/contacts/{contact_id}")
    async def patch_contact(contact_id: str, req: ContactUpdateRequest) -> dict[str, Any]:
        updated = db.update_contact(contact_id, req.model_dump(exclude_none=True))
        if not updated:
            raise HTTPException(status_code=404, detail="Trusted contact not found")
        return updated

    @app.delete("/api/contacts/{contact_id}")
    async def delete_contact(contact_id: str) -> dict[str, Any]:
        ok = db.delete_contact(contact_id)
        if not ok:
            raise HTTPException(status_code=404, detail="Trusted contact not found")
        return {"deleted": True, "id": contact_id}

    # --- Call Sessions & Live Analysis ---
    @app.post("/api/calls/start", status_code=201)
    async def start_call(req: StartCallRequest) -> dict[str, Any]:
        session = db.create_session(
            caller_name=req.caller_name,
            caller_number=req.caller_number,
            channel=req.channel,
            scenario_id=req.scenario_id,
            metadata=req.metadata,
        )
        await broker.publish("session_started", {"session_id": session["id"], "caller_name": session["caller_name"]})
        return session

    @app.get("/api/calls")
    async def list_calls() -> list[dict[str, Any]]:
        return db.list_sessions()

    @app.get("/api/calls/{session_id}")
    async def get_call(session_id: str) -> dict[str, Any]:
        s = db.get_session(session_id)
        if not s:
            raise HTTPException(status_code=404, detail="Call session not found")
        return s

    @app.post("/api/calls/{session_id}/analyze")
    async def analyze_call(session_id: str, req: AnalyzeRequest) -> dict[str, Any]:
        session = db.get_session(session_id)
        if not session:
            raise HTTPException(status_code=404, detail="Call session not found")

        prior_texts = [ev["redacted_text"] for ev in session.get("events", []) if ev["redacted_text"]]
        merged_meta = dict(session["metadata"])
        merged_meta.update(req.metadata or {})

        settings = db.get_settings()
        use_llm = bool(settings.get("enable_optional_llm")) and not bool(settings.get("on_device_only", True))
        bias = db.get_feedback_bias()

        result = engine.analyze(
            req.text,
            prior_turns=prior_texts,
            metadata=merged_meta,
            language=req.language or str(settings.get("language", "en")),
            enable_llm=use_llm,
            trusted_contact_bias=bias,
        )

        event = db.append_event(
            session_id=session_id,
            source=req.source,
            redacted_text=result.redacted_text or "[Metadata risk check]",
            redacted_pii_types=result.redacted_pii_types,
            risk_score=result.risk_score,
            risk_level=result.risk_level,
            signals=result.detected_signals,
            phases=result.kill_chain_phases,
            metadata_update=req.metadata or None,
        )

        payload = {
            "session_id": session_id,
            "event": event,
            "analysis": asdict(result),
            "stats": db.get_stats(),
        }
        await broker.publish(
            "risk_updated",
            {
                "session_id": session_id,
                "risk_score": result.risk_score,
                "risk_level": result.risk_level,
                "caller_name": session["caller_name"],
            },
        )
        return payload

    @app.post("/api/calls/{session_id}/end")
    async def end_call(session_id: str) -> dict[str, Any]:
        ended = db.end_session(session_id)
        if not ended:
            raise HTTPException(status_code=404, detail="Call session not found")
        await broker.publish("session_ended", {"session_id": session_id})
        return ended

    @app.post("/api/calls/{session_id}/feedback")
    async def submit_feedback(session_id: str, req: FeedbackRequest) -> dict[str, Any]:
        updated = db.set_session_feedback(session_id, req.feedback)
        if not updated:
            raise HTTPException(status_code=404, detail="Call session not found")
        return {"session": updated, "new_calibration_bias": db.get_feedback_bias()}

    # --- Evidence Dossier Export (ready for 1930 / cybercrime.gov.in / e-Zero FIR) ---
    @app.get("/api/calls/{session_id}/evidence")
    async def export_evidence(session_id: str) -> JSONResponse:
        session = db.get_session(session_id)
        if not session:
            raise HTTPException(status_code=404, detail="Call session not found")
        alerts = [a for a in db.list_alerts(100) if a["session_id"] == session_id]
        tactics = sorted({
            sig["label"]
            for ev in session.get("events", [])
            for sig in ev.get("signals", [])
        })
        dossier = {
            "dossier_type": "CallShield Cyber Incident Evidence Summary",
            "generated_at": datetime.now(timezone.utc).isoformat(),
            "privacy_notice": "Sensitive identifiers (OTP, Aadhaar, PAN, UPI IDs, account/card numbers) were redacted prior to storage.",
            "call_details": {
                "session_id": session["id"],
                "caller_name": session["caller_name"],
                "caller_number": session["caller_number"],
                "channel": session["channel"],
                "started_at": session["started_at"],
                "ended_at": session["ended_at"],
                "max_risk_score": session["max_risk_score"],
                "highest_risk_level": session["latest_risk_level"],
                "user_feedback": session["feedback"],
            },
            "detected_tactics": tactics,
            "redacted_timeline": [
                {
                    "timestamp": ev["created_at"],
                    "source": ev["source"],
                    "risk_score": ev["risk_score"],
                    "risk_level": ev["risk_level"],
                    "redacted_excerpt": ev["redacted_text"],
                    "redacted_pii_types": ev["redacted_pii_types"],
                }
                for ev in session.get("events", [])
            ],
            "family_alerts_sent": [
                {
                    "alert_id": a["id"],
                    "contact_name": a["contact_name"],
                    "status": a["status"],
                    "created_at": a["created_at"],
                }
                for a in alerts
            ],
            "official_next_steps": [
                "Call 1930 immediately if any money was transferred (Golden Hour account freeze).",
                "Submit formal report at https://cybercrime.gov.in (supports e-Zero FIR).",
                "Report the caller number/message at Sanchar Saathi Chakshu: https://sancharsaathi.gov.in.",
                "If banking details were exposed, freeze debit/UPI limits via your bank's official app or helpline.",
            ],
        }
        return JSONResponse(
            content=dossier,
            headers={"Content-Disposition": f'attachment; filename="callshield-evidence-{session_id}.json"'},
        )

    # --- Trusted Family Alerts ---
    @app.post("/api/calls/{session_id}/alert", status_code=201)
    async def send_family_alert(session_id: str, req: AlertRequest) -> dict[str, Any]:
        session = db.get_session(session_id)
        if not session:
            raise HTTPException(status_code=404, detail="Call session not found")

        contacts = db.list_contacts()
        if not contacts:
            raise HTTPException(status_code=400, detail="No trusted contacts configured")

        if req.alert_all:
            targets = contacts
        elif req.contact_id:
            targets = [c for c in contacts if c["id"] == req.contact_id]
            if not targets:
                raise HTTPException(status_code=404, detail="Selected contact not found")
        else:
            primary = [c for c in contacts if c["is_primary"]]
            targets = [primary[0]] if primary else [contacts[0]]

        # Summarize detected tactics (never leak raw PII)
        tactics = sorted({
            sig["label"]
            for ev in session.get("events", [])
            for sig in ev.get("signals", [])
        })
        tactics_text = ", ".join(tactics[:4]) if tactics else "Manual help request during active call"
        caller_label = f"{session['caller_name']} ({session['caller_number']})"
        score = int(session["max_risk_score"])
        level = session["latest_risk_level"]
        mode_label = "SILENT safety check" if req.discreet else "Urgent safety alert"
        note_suffix = f' Note: "{req.note.strip()}"' if req.note.strip() else ""

        message_text = (
            f"[CallShield {mode_label}] Your family member may be on a suspicious call "
            f"(Risk: {score}/100 - {level.upper()}). Caller: {caller_label}. "
            f"Patterns noticed: {tactics_text}.{note_suffix} "
            f"Please reach them on ANOTHER phone or check on them in person — remind them NO police/CBI/RBI "
            f"does 'Digital Arrest' or demands money over calls."
        )
        recommended_action = (
            "Call them on a separate phone/landline or visit in person right away. Stay calm and reassure them "
            "they are NOT in trouble — help them hang up before any transfer. If money moved, dial 1930 immediately."
        )

        created_alerts = []
        for target in targets:
            alert = db.create_alert(
                session_id=session_id,
                contact_id=target["id"],
                contact_name=target["name"],
                contact_phone=target["phone"],
                discreet=req.discreet,
                risk_score=score,
                risk_level=level,
                caller_label=caller_label,
                tactics=tactics or ["Manual Help Request"],
                message_text=message_text,
                recommended_action=recommended_action,
            )
            created_alerts.append(alert)
            await broker.publish("family_alert", alert)

        return {"alerts": created_alerts, "stats": db.get_stats()}

    @app.get("/api/alerts")
    async def list_alerts() -> list[dict[str, Any]]:
        return db.list_alerts()

    @app.post("/api/alerts/{alert_id}/acknowledge")
    async def acknowledge_alert(alert_id: str, req: AlertAckRequest) -> dict[str, Any]:
        updated = db.acknowledge_alert(alert_id, note=req.note, status=req.status)
        if not updated:
            raise HTTPException(status_code=404, detail="Alert not found")
        await broker.publish("alert_updated", updated)
        return {"alert": updated, "stats": db.get_stats()}

    # --- Real-time SSE Stream ---
    @app.get("/api/events/stream")
    async def sse_stream(request: Request) -> StreamingResponse:
        q = broker.subscribe()

        async def generator():
            try:
                yield f"event: connected\ndata: {json.dumps({'ok': True})}\n\n"
                while True:
                    if await request.is_disconnected():
                        break
                    try:
                        event = await asyncio.wait_for(q.get(), timeout=15.0)
                        yield f"event: {event['type']}\ndata: {json.dumps(event['data'])}\n\n"
                    except asyncio.TimeoutError:
                        yield ": keepalive\n\n"
            finally:
                broker.unsubscribe(q)

        return StreamingResponse(
            generator(),
            media_type="text/event-stream",
            headers={"Cache-Control": "no-cache", "Connection": "keep-alive"},
        )

    # --- Static Web Frontend ---
    @app.get("/")
    async def serve_index() -> FileResponse:
        return FileResponse(str(WEB_DIR / "index.html"))

    if WEB_DIR.exists():
        app.mount("/static", StaticFiles(directory=str(WEB_DIR)), name="static")

    return app


app = create_app()
