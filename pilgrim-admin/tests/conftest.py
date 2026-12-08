"""تهيئة pytest: بيئة اختبار معزولة (SQLite مؤقت) ومثبّتات مشتركة.

مهم: نضبط متغيرات البيئة قبل أي استيراد لوحدات app، لأن المحرك والإعدادات
تُنشأ عند الاستيراد.
"""

import os
import tempfile

# --- بيئة الاختبار (قبل استيراد app) ---
_TMP = tempfile.mkdtemp(prefix="pilgrim_test_")
os.environ["DATABASE_URL"] = f"sqlite:///{_TMP}/test.db"
os.environ["STORAGE_DIR"] = f"{_TMP}/storage"
os.environ["SESSION_SECRET"] = "test-session-secret"
os.environ["ADMIN_USERNAME"] = "admin"
os.environ["ADMIN_PASSWORD"] = "pw123"
# مفتاح تشفير ثابت للاختبار
from cryptography.fernet import Fernet  # noqa: E402

os.environ["FIELD_ENCRYPTION_KEY"] = Fernet.generate_key().decode()
# واتساب "مفعّل" بقيم وهمية (سنعترض الاتصال الفعلي في الاختبارات)
os.environ["WHATSAPP_PHONE_NUMBER_ID"] = "test-phone-id"
os.environ["WHATSAPP_ACCESS_TOKEN"] = "test-token"
os.environ["WHATSAPP_VERIFY_TOKEN"] = "verify-123"
os.environ["WHATSAPP_APP_SECRET"] = "app-secret-123"

import datetime as dt  # noqa: E402
from io import BytesIO  # noqa: E402

import pandas as pd  # noqa: E402
import pytest  # noqa: E402

from app.db import Base, SessionLocal, engine  # noqa: E402
from app.models import Batch  # noqa: E402
from app.security import ensure_admin  # noqa: E402


@pytest.fixture(autouse=True)
def reset_db():
    """قاعدة بيانات نظيفة قبل كل اختبار."""
    Base.metadata.drop_all(bind=engine)
    Base.metadata.create_all(bind=engine)
    yield
    Base.metadata.drop_all(bind=engine)


@pytest.fixture
def db():
    session = SessionLocal()
    ensure_admin(session)
    try:
        yield session
    finally:
        session.close()


@pytest.fixture
def batch(db):
    b = Batch(name="دفعة اختبار", date_from=dt.date(2026, 3, 1), date_to=dt.date(2026, 3, 10))
    db.add(b)
    db.commit()
    db.refresh(b)
    return b


@pytest.fixture
def make_xlsx():
    """يعيد دالة تحوّل قائمة dicts إلى bytes لملف Excel."""

    def _make(records: list[dict]) -> bytes:
        buf = BytesIO()
        pd.DataFrame(records).to_excel(buf, index=False)
        return buf.getvalue()

    return _make


@pytest.fixture
def client():
    """عميل اختبار للويب مع تشغيل دورة حياة التطبيق (إنشاء الجداول + المشرف)."""
    from fastapi.testclient import TestClient

    from app.main import app

    with TestClient(app) as c:
        yield c


@pytest.fixture
def auth_client(client):
    client.post("/login", data={"username": "admin", "password": "pw123"})
    return client


# PDF مصغّر صالح للاختبارات
MINI_PDF = b"%PDF-1.4\n1 0 obj<</Type/Catalog>>endobj\n%%EOF"
