"""End-to-end API tests for CallShield FastAPI backend & SQLite persistence."""

from __future__ import annotations

from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from backend.app import create_app


@pytest.fixture()
def client(tmp_path: Path) -> TestClient:
    app = create_app(db_path=tmp_path / "test_callshield.db")
    with TestClient(app) as tc:
        yield tc


def test_health_and_bootstrap(client: TestClient) -> None:
    h = client.get("/api/health")
    assert h.status_code == 200
    assert h.json()["status"] == "ok"

    b = client.get("/api/bootstrap")
    assert b.status_code == 200
    data = b.json()
    assert len(data["scenarios"]) >= 5
    assert len(data["contacts"]) >= 2
    assert len(data["legal_facts"]) >= 5
    assert len(data["resources"]) >= 4


def test_index_serves_html_with_security_headers(client: TestClient) -> None:
    r = client.get("/")
    assert r.status_code == 200
    assert "CallShield" in r.text
    assert r.headers["x-content-type-options"] == "nosniff"
    assert r.headers["x-frame-options"] == "SAMEORIGIN"


def test_contacts_crud_and_primary_switching(client: TestClient) -> None:
    c = client.post(
        "/api/contacts",
        json={
            "name": "Meera Nair",
            "relation": "Sister",
            "phone": "+91-98450-12345",
            "channel": "sms_whatsapp",
            "is_primary": True,
            "notify_threshold": 50,
        },
    )
    assert c.status_code == 201
    cid = c.json()["id"]
    assert c.json()["is_primary"] is True

    all_contacts = client.get("/api/contacts").json()
    primaries = [x for x in all_contacts if x["is_primary"]]
    assert len(primaries) == 1 and primaries[0]["id"] == cid

    p = client.patch(f"/api/contacts/{cid}", json={"notify_threshold": 60})
    assert p.status_code == 200 and p.json()["notify_threshold"] == 60

    d = client.delete(f"/api/contacts/{cid}")
    assert d.status_code == 200
    assert client.delete(f"/api/contacts/{cid}").status_code == 404


def test_full_call_analysis_alert_ack_and_redacted_evidence(client: TestClient) -> None:
    start = client.post(
        "/api/calls/start",
        json={
            "caller_name": "Fake CBI Officer",
            "caller_number": "+855-92-123-456",
            "channel": "WhatsApp Video",
            "metadata": {"is_international_or_voip": True, "caller_id_spoof_flag": True, "is_video_call": True},
        },
    )
    assert start.status_code == 201
    sid = start.json()["id"]

    # Send utterance containing PII (Aadhaar + OTP + UPI)
    a1 = client.post(
        f"/api/calls/{sid}/analyze",
        json={
            "text": (
                "CBI here. You are under digital arrest. Do not tell family. "
                "Send savings to scammer@ybl, give Aadhaar 1234 5678 9012 and OTP is 998877."
            ),
            "source": "caller",
            "language": "en",
        },
    )
    assert a1.status_code == 200
    body = a1.json()
    assert body["analysis"]["risk_score"] >= 88
    assert body["analysis"]["risk_level"] == "critical"
    assert "scammer@ybl" not in body["event"]["redacted_text"]
    assert "1234 5678 9012" not in body["event"]["redacted_text"]
    assert "998877" not in body["event"]["redacted_text"]

    # Trigger discreet silent family alert
    al = client.post(
        f"/api/calls/{sid}/alert",
        json={"discreet": True, "note": "Keep calm and check on me"},
    )
    assert al.status_code == 201
    alert_obj = al.json()["alerts"][0]
    assert alert_obj["discreet"] is True
    assert "Digital Arrest" in alert_obj["message_text"]
    assert "scammer@ybl" not in alert_obj["message_text"]

    # Acknowledge alert
    ack = client.post(
        f"/api/alerts/{alert_obj['id']}/acknowledge",
        json={"status": "acknowledged", "note": "Calling Dad on landline now"},
    )
    assert ack.status_code == 200
    assert ack.json()["alert"]["status"] == "acknowledged"

    # Feedback & calibration
    fb = client.post(f"/api/calls/{sid}/feedback", json={"feedback": "confirmed_scam"})
    assert fb.status_code == 200
    assert fb.json()["new_calibration_bias"] > 0

    # Evidence dossier export (verifying zero leaked PII)
    ev = client.get(f"/api/calls/{sid}/evidence")
    assert ev.status_code == 200
    assert "attachment;" in ev.headers["content-disposition"]
    raw_json = ev.text
    assert "1234 5678 9012" not in raw_json
    assert "scammer@ybl" not in raw_json
    assert "998877" not in raw_json
    assert ev.json()["call_details"]["max_risk_score"] >= 88

    # End call
    ended = client.post(f"/api/calls/{sid}/end")
    assert ended.status_code == 200 and ended.json()["status"] == "ended"


def test_settings_update_persists(client: TestClient) -> None:
    r = client.patch("/api/settings", json={"language": "hi", "discreet_mode": False})
    assert r.status_code == 200
    assert r.json()["language"] == "hi"
    assert r.json()["discreet_mode"] is False
    assert client.get("/api/settings").json()["language"] == "hi"
