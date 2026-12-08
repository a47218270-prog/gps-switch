"""اختبار شامل للطبقة الإدارية بدون تشغيل خادم الويب.

يُنشئ ملف Excel تجريبياً، يستورده، يفحص التكرار والأعمار، يكوّن المجموعات،
ويصدّر Excel، ثم يطبع ملخصاً. يُشغَّل بـ: python smoke_test.py
"""

import datetime as dt
import os
import tempfile

# بيئة تجريبية (SQLite + مفاتيح مؤقتة) قبل استيراد التطبيق
os.environ.setdefault("DATABASE_URL", "sqlite:///./data/smoke.db")
from cryptography.fernet import Fernet  # noqa: E402

os.environ.setdefault("FIELD_ENCRYPTION_KEY", Fernet.generate_key().decode())
os.environ.setdefault("SESSION_SECRET", "smoke-secret")

from io import BytesIO  # noqa: E402

import pandas as pd  # noqa: E402

from app.db import SessionLocal, init_db  # noqa: E402
from app.ingest.importer import import_from_file  # noqa: E402
from app.models import Batch, Group, Pilgrim  # noqa: E402
from app.services import excel_export, grouping, processing  # noqa: E402

# نظّف قاعدة سابقة
os.makedirs("data", exist_ok=True)
if os.path.exists("data/smoke.db"):
    os.remove("data/smoke.db")
init_db()

# بيانات تجريبية: عائلة، أفراد، تكرار، وطفل دون 5 سنوات
rows = [
    {
        "الاسم": "محمد أحمد",
        "الجنسية": "مصري",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "1980-01-01",
        "رقم الجواز": "A1111111",
        "العائلة": "أحمد",
    },
    {
        "الاسم": "علي أحمد",
        "الجنسية": "مصري",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "2005-01-01",
        "رقم الجواز": "A2222222",
        "العائلة": "أحمد",
    },
    {
        "الاسم": "خالد سعيد",
        "الجنسية": "سعودي",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "1990-05-05",
        "رقم الجواز": "B3333333",
        "العائلة": "سعيد",
    },
    {
        "الاسم": "ناصر فهد",
        "الجنسية": "سعودي",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "1992-06-06",
        "رقم الجواز": "B4444444",
        "العائلة": "فهد",
    },
    {
        "الاسم": "سلمى محمد",
        "الجنسية": "مصري",
        "الجنس": "أنثى",
        "تاريخ الميلاد": "1985-03-03",
        "رقم الجواز": "C5555555",
        "العائلة": "محمد",
    },
    {
        "الاسم": "نورة محمد",
        "الجنسية": "مصري",
        "الجنس": "أنثى",
        "تاريخ الميلاد": "1988-04-04",
        "رقم الجواز": "C6666666",
        "العائلة": "محمد",
    },
    # تكرار (نفس جواز+جنسية لمحمد أحمد)
    {
        "الاسم": "محمد أحمد مكرر",
        "الجنسية": "مصري",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "1980-01-01",
        "رقم الجواز": "A1111111",
        "العائلة": "أحمد",
    },
    # طفل دون 5 سنوات
    {
        "الاسم": "طفل صغير",
        "الجنسية": "مصري",
        "الجنس": "ذكر",
        "تاريخ الميلاد": "2023-01-01",
        "رقم الجواز": "D7777777",
        "العائلة": "أحمد",
    },
]
df = pd.DataFrame(rows)
buf = BytesIO()
df.to_excel(buf, index=False)
content = buf.getvalue()

db = SessionLocal()
batch = Batch(name="دفعة اختبار", date_from=dt.date(2026, 3, 1), date_to=dt.date(2026, 3, 10))
db.add(batch)
db.commit()
db.refresh(batch)

result = import_from_file(content, "sample.xlsx")
print(f"سجلات مقروءة: {len(result.records)} | أخطاء قراءة: {len(result.errors)}")

review = processing.review_records(db, batch, result.records)
accepted = [r for r in review if r.accepted]
excluded = [r for r in review if not r.accepted]
print(f"مقبول: {len(accepted)} | مستبعد: {len(excluded)}")
for r in excluded:
    print(f"   ✗ {r.record.full_name}: {r.reason}")

summary = processing.persist_review(db, batch, review)
print(f"حُفظ: {summary}")

gsummary = grouping.build_groups(db, batch)
print(f"المجموعات: {gsummary}")

groups = db.query(Group).filter(Group.batch_id == batch.id).all()
for g in groups:
    members = [p.full_name for p in db.query(Pilgrim).filter(Pilgrim.group_id == g.id).all()]
    print(f"   مجموعة {g.number} ({g.gender}): {members}")

xlsx = excel_export.build_batch_workbook(db, batch, include_passport_last4=True)
out = os.path.join(tempfile.gettempdir(), "batch_export.xlsx")
with open(out, "wb") as f:
    f.write(xlsx)
print(f"Excel مُصدَّر ({len(xlsx)} بايت) → {out}")

db.close()
print("\n✅ نجح الاختبار الشامل.")
