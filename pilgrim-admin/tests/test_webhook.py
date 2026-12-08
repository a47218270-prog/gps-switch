import hashlib
import hmac
import json

from app.crypto import dedup_fingerprint, encrypt
from app.models import Notification, Pilgrim
from app.services import whatsapp

APP_SECRET = "app-secret-123"


def _sign(body: bytes) -> str:
    return "sha256=" + hmac.new(APP_SECRET.encode(), body, hashlib.sha256).hexdigest()


def _pilgrim(db, batch, wamid="wamid.ABC"):
    p = Pilgrim(
        batch_id=batch.id,
        full_name="محمد",
        nationality="مصري",
        gender="M",
        passport_enc=encrypt("A1"),
        passport_fp=dedup_fingerprint("A1", "مصري"),
        whatsapp="+201",
        consent_whatsapp=True,
    )
    db.add(p)
    db.commit()
    db.refresh(p)
    note = Notification(pilgrim_id=p.id, template="t", dedup_key="k1", status="sent", provider_msg_id=wamid)
    db.add(note)
    db.commit()
    db.refresh(note)
    return p, note


# ---------------- verify (GET) ----------------
def test_verify_webhook_token():
    assert whatsapp.verify_webhook("subscribe", "verify-123", "CH") == "CH"
    assert whatsapp.verify_webhook("subscribe", "wrong", "CH") is None
    assert whatsapp.verify_webhook("x", "verify-123", "CH") is None


def test_webhook_get_endpoint(client):
    r = client.get(
        "/webhooks/whatsapp",
        params={"hub.mode": "subscribe", "hub.verify_token": "verify-123", "hub.challenge": "42"},
    )
    assert r.status_code == 200 and r.text == "42"
    r = client.get(
        "/webhooks/whatsapp",
        params={"hub.mode": "subscribe", "hub.verify_token": "nope", "hub.challenge": "42"},
    )
    assert r.status_code == 403


# ---------------- signature ----------------
def test_verify_signature():
    body = b'{"a":1}'
    assert whatsapp.verify_signature(body, _sign(body)) is True
    assert whatsapp.verify_signature(body, "sha256=deadbeef") is False
    assert whatsapp.verify_signature(body, None) is False


# ---------------- status handling ----------------
def test_handle_status_updates_notification(db, batch):
    _p, note = _pilgrim(db, batch, wamid="wamid.XYZ")
    payload = {
        "entry": [{"changes": [{"value": {"statuses": [{"id": "wamid.XYZ", "status": "delivered"}]}}]}]
    }
    res = whatsapp.handle_status_webhook(db, payload)
    assert res == {"updated": 1, "ignored": 0}
    db.refresh(note)
    assert note.delivery_status == "delivered"
    assert note.delivery_updated_at is not None


def test_handle_status_failed_captures_detail(db, batch):
    _p, note = _pilgrim(db, batch, wamid="wamid.F")
    payload = {
        "entry": [
            {
                "changes": [
                    {
                        "value": {
                            "statuses": [
                                {"id": "wamid.F", "status": "failed", "errors": [{"title": "رقم غير صالح"}]}
                            ]
                        }
                    }
                ]
            }
        ]
    }
    whatsapp.handle_status_webhook(db, payload)
    db.refresh(note)
    assert note.delivery_status == "failed"
    assert "غير صالح" in note.delivery_detail


def test_handle_status_ignores_unknown(db, batch):
    _pilgrim(db, batch, wamid="wamid.KNOWN")
    payload = {"entry": [{"changes": [{"value": {"statuses": [{"id": "wamid.UNKNOWN", "status": "read"}]}}]}]}
    res = whatsapp.handle_status_webhook(db, payload)
    assert res == {"updated": 0, "ignored": 1}


def test_webhook_post_requires_valid_signature(auth_client, db, batch):
    _p, _note = _pilgrim(db, batch, wamid="wamid.P")
    body = json.dumps(
        {"entry": [{"changes": [{"value": {"statuses": [{"id": "wamid.P", "status": "read"}]}}]}]}
    ).encode()

    # توقيع خاطئ -> 403
    r = auth_client.post("/webhooks/whatsapp", content=body, headers={"X-Hub-Signature-256": "sha256=bad"})
    assert r.status_code == 403

    # توقيع صحيح -> 200 وتحديث
    r = auth_client.post("/webhooks/whatsapp", content=body, headers={"X-Hub-Signature-256": _sign(body)})
    assert r.status_code == 200
    assert r.json()["updated"] == 1


# ---------------- queue processing endpoint ----------------
def test_process_queue_endpoint(auth_client, db, batch, monkeypatch):
    p = Pilgrim(
        batch_id=batch.id,
        full_name="علي",
        nationality="مصري",
        gender="M",
        passport_enc=encrypt("A2"),
        passport_fp=dedup_fingerprint("A2", "مصري"),
        whatsapp="+202",
        consent_whatsapp=True,
    )
    db.add(p)
    db.commit()
    db.refresh(p)
    whatsapp.queue_notification(db, p, "rawdah_appointment")

    monkeypatch.setattr(whatsapp, "_send_template", lambda *a, **k: {"messages": [{"id": "wamid.Q"}]})
    r = auth_client.post("/notifications/process", follow_redirects=False)
    assert r.status_code == 302
    assert "qsent=1" in r.headers["location"]

    stats = whatsapp.queue_stats(db)
    assert stats["sent"] >= 1
