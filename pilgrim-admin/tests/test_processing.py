import datetime as dt

from app.ingest.importer import UnifiedRecord
from app.models import Batch, Pilgrim
from app.services import processing


def _rec(name, passport, nat="مصري", gender="M", birth=dt.date(1990, 1, 1), family=None):
    return UnifiedRecord(
        full_name=name,
        nationality=nat,
        gender=gender,
        birth_date=birth,
        passport_no=passport,
        family_key=family,
    )


def test_age_on_boundary():
    assert processing.age_on(dt.date(2021, 3, 2), dt.date(2026, 3, 1)) == 4  # لم يُكمل 5
    assert processing.age_on(dt.date(2021, 3, 1), dt.date(2026, 3, 1)) == 5


def test_duplicate_within_file_excluded(db, batch):
    rows = processing.review_records(db, batch, [_rec("محمد", "A1"), _rec("مكرر", "A1")])
    assert [r.accepted for r in rows] == [True, False]
    assert "مكرر داخل الملف" in rows[1].reason


def test_under_age_excluded(db, batch):
    rows = processing.review_records(db, batch, [_rec("طفل", "A9", birth=dt.date(2024, 1, 1))])
    assert rows[0].accepted is False
    assert "سنوات" in rows[0].reason


def test_duplicate_across_open_batch_excluded(db):
    b1 = Batch(name="b1", date_from=dt.date(2026, 3, 1), date_to=dt.date(2026, 3, 10), status="open")
    db.add(b1)
    db.commit()
    db.refresh(b1)
    # معتمر موجود في دفعة مفتوحة
    rows = processing.review_records(db, b1, [_rec("محمد", "A1")])
    processing.persist_review(db, b1, rows)

    b2 = Batch(name="b2", date_from=dt.date(2026, 4, 1), date_to=dt.date(2026, 4, 10), status="open")
    db.add(b2)
    db.commit()
    db.refresh(b2)
    rows2 = processing.review_records(db, b2, [_rec("محمد مرة أخرى", "A1")])
    assert rows2[0].accepted is False
    assert "دفعة مفتوحة" in rows2[0].reason


def test_persist_counts_and_encrypts(db, batch):
    rows = processing.review_records(db, batch, [_rec("محمد", "A1"), _rec("مكرر", "A1")])
    summary = processing.persist_review(db, batch, rows)
    assert summary == {"accepted": 1, "excluded": 1}
    pilgrims = db.query(Pilgrim).filter(Pilgrim.batch_id == batch.id).all()
    # الجواز مخزَّن مشفّراً وليس بوضوح
    for p in pilgrims:
        assert p.passport_enc and p.passport_enc != "A1"
