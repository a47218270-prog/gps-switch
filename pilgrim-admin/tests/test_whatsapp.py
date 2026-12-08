from app.crypto import dedup_fingerprint, encrypt
from app.models import Notification, Pilgrim
from app.services import permits as permits_svc
from app.services import whatsapp
from tests.conftest import MINI_PDF


def _pilgrim(db, batch, consent=True, wa="+201"):
    p = Pilgrim(
        batch_id=batch.id,
        full_name="محمد",
        nationality="مصري",
        gender="M",
        passport_enc=encrypt("A1"),
        passport_fp=dedup_fingerprint("A1", "مصري"),
        whatsapp=wa,
        consent_whatsapp=consent,
    )
    db.add(p)
    db.commit()
    db.refresh(p)
    return p


def test_queue_requires_consent(db, batch):
    p = _pilgrim(db, batch, consent=False)
    assert whatsapp.queue_notification(db, p, "tpl") is None
    assert db.query(Notification).count() == 0


def test_queue_dedup(db, batch):
    p = _pilgrim(db, batch)
    n1 = whatsapp.queue_notification(db, p, "tpl")
    n2 = whatsapp.queue_notification(db, p, "tpl")
    assert n1.id == n2.id
    assert db.query(Notification).count() == 1


def test_send_permit_success(db, batch, monkeypatch):
    p = _pilgrim(db, batch)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)

    calls = {"upload": 0, "send": 0}

    def fake_upload(content, filename, mime="application/pdf"):
        calls["upload"] += 1
        assert content == MINI_PDF  # يتلقّى الملف الأصلي بعد التحقق من البصمة
        return "MEDIA1"

    def fake_send(to, name, lang, components=None):
        calls["send"] += 1
        assert to == "+201"
        assert components[0]["parameters"][0]["document"]["id"] == "MEDIA1"
        return {"messages": [{"id": "wamid.X"}]}

    monkeypatch.setattr(whatsapp, "_upload_media", fake_upload)
    monkeypatch.setattr(whatsapp, "_send_template", fake_send)

    res = whatsapp.send_permit_document(db, permit)
    assert res["status"] == "sent"
    db.refresh(permit)
    assert permit.status == "sent"
    assert calls == {"upload": 1, "send": 1}


def test_send_permit_dedup_skips(db, batch, monkeypatch):
    p = _pilgrim(db, batch)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)
    monkeypatch.setattr(whatsapp, "_upload_media", lambda *a, **k: "M")
    monkeypatch.setattr(whatsapp, "_send_template", lambda *a, **k: {"messages": [{"id": "x"}]})

    assert whatsapp.send_permit_document(db, permit)["status"] == "sent"
    # إرسال ثانٍ لنفس التصريح
    assert whatsapp.send_permit_document(db, permit)["status"] == "skipped"


def test_send_permit_no_consent_fails(db, batch, monkeypatch):
    p = _pilgrim(db, batch, consent=False)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)
    called = {"n": 0}
    monkeypatch.setattr(whatsapp, "_upload_media", lambda *a, **k: called.__setitem__("n", called["n"] + 1))
    res = whatsapp.send_permit_document(db, permit)
    assert res["status"] == "failed"
    assert called["n"] == 0  # لم يحاول الإرسال أصلاً
