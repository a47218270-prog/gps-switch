from app.services import whatsapp


def test_health(client):
    r = client.get("/health")
    assert r.status_code == 200
    assert r.json()["status"] == "ok"


def test_dashboard_requires_login(client):
    r = client.get("/", follow_redirects=False)
    assert r.status_code == 302
    assert r.headers["location"] == "/login"


def test_bad_login(client):
    r = client.post("/login", data={"username": "admin", "password": "nope"}, follow_redirects=False)
    assert r.status_code == 401


def test_login_lockout_after_attempts(client):
    # 5 محاولات خاطئة ثم قفل
    for _ in range(5):
        client.post("/login", data={"username": "admin", "password": "x"}, follow_redirects=False)
    r = client.post("/login", data={"username": "admin", "password": "pw123"}, follow_redirects=False)
    # مقفل حتى مع كلمة المرور الصحيحة
    assert r.status_code == 401
    assert "مقفل" in r.text


def test_full_upload_review_confirm_excel(auth_client, make_xlsx):
    data = make_xlsx(
        [
            {"الاسم": "محمد", "الجنسية": "مصري", "الجنس": "ذكر", "رقم الجواز": "A1"},
            {"الاسم": "علي", "الجنسية": "مصري", "الجنس": "ذكر", "رقم الجواز": "A2"},
            {
                "الاسم": "طفل",
                "الجنسية": "مصري",
                "الجنس": "ذكر",
                "تاريخ الميلاد": "2024-01-01",
                "رقم الجواز": "A3",
            },
        ]
    )
    r = auth_client.post(
        "/upload",
        data={"name": "دفعة ويب", "date_from": "2026-03-01", "date_to": "2026-03-10"},
        files={"file": ("p.xlsx", data, "application/vnd.ms-excel")},
        follow_redirects=False,
    )
    assert r.status_code == 302
    bid = r.headers["location"].split("/")[-1]

    r = auth_client.get(f"/review/{bid}")
    assert "علي" in r.text and "العمر" in r.text  # مقبول + سبب استبعاد الطفل

    r = auth_client.post(f"/review/{bid}/confirm", follow_redirects=False)
    assert r.status_code == 302

    r = auth_client.get(f"/batch/{bid}/excel")
    assert r.status_code == 200
    assert r.content[:2] == b"PK"  # ملف xlsx صالح


def test_permit_upload_download_and_send(auth_client, make_xlsx, monkeypatch):
    from tests.conftest import MINI_PDF

    data = make_xlsx(
        [
            {
                "الاسم": "محمد",
                "الجنسية": "مصري",
                "الجنس": "ذكر",
                "رقم الجواز": "A1",
                "واتساب": "+201",
                "موافقة": "نعم",
            },
        ]
    )
    r = auth_client.post(
        "/upload",
        data={"name": "دفعة", "date_from": "2026-03-01", "date_to": "2026-03-10"},
        files={"file": ("p.xlsx", data, "application/vnd.ms-excel")},
        follow_redirects=False,
    )
    bid = r.headers["location"].split("/")[-1]
    auth_client.post(f"/review/{bid}/confirm")

    # رقم المعتمر
    from app.db import SessionLocal
    from app.models import Permit, Pilgrim

    d = SessionLocal()
    pid = d.query(Pilgrim).first().id
    d.close()

    # رفع تصريح
    r = auth_client.post(
        f"/pilgrim/{pid}/permit",
        data={"appointment": "2026-03-05T09:30"},
        files={"file": ("permit.pdf", MINI_PDF, "application/pdf")},
        follow_redirects=False,
    )
    assert r.status_code == 302 and r.headers["location"] == f"/batch/{bid}"

    d = SessionLocal()
    permid = d.query(Permit).filter(Permit.pilgrim_id == pid).first().id
    d.close()

    # تنزيل
    r = auth_client.get(f"/permit/{permid}/download")
    assert r.status_code == 200 and r.content == MINI_PDF

    # إرسال (باعتراض Graph API)
    monkeypatch.setattr(whatsapp, "_upload_media", lambda *a, **k: "M1")
    monkeypatch.setattr(whatsapp, "_send_template", lambda *a, **k: {"messages": [{"id": "x"}]})
    r = auth_client.post(f"/permit/{permid}/send", follow_redirects=False)
    assert r.status_code == 302
    assert "status=sent" in r.headers["location"]
