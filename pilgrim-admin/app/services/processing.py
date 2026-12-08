"""معالجة السجلات: منع التكرار، فلترة الأعمار، واستيعابها في الدفعة."""

from __future__ import annotations

import datetime as dt
from dataclasses import dataclass

from sqlalchemy.orm import Session

from ..config import get_settings
from ..crypto import dedup_fingerprint, encrypt
from ..ingest.importer import UnifiedRecord
from ..models import Batch, Pilgrim

settings = get_settings()


@dataclass
class ReviewRow:
    record: UnifiedRecord
    accepted: bool
    reason: str | None = None  # سبب الاستبعاد إن وُجد
    fingerprint: str = ""


def age_on(birth_date: dt.date | None, ref: dt.date) -> int | None:
    if birth_date is None:
        return None
    years = ref.year - birth_date.year - ((ref.month, ref.day) < (birth_date.month, birth_date.day))
    return years


def review_records(db: Session, batch: Batch, records: list[UnifiedRecord]) -> list[ReviewRow]:
    """يفحص السجلات ويعلّم المقبول/المستبعد مع السبب — دون حفظ.

    قواعد الاستبعاد:
      • تكرار داخل الملف نفسه (نفس بصمة الجواز+الجنسية).
      • تكرار مع معتمر موجود في نفس الدفعة أو أي دفعة مفتوحة.
      • العمر أقل من الحد الأدنى في أول يوم من نطاق التواريخ.
    """
    # البصمات الموجودة مسبقاً في الدفعات المفتوحة
    existing_fps: set[str] = set(
        fp
        for (fp,) in db.query(Pilgrim.passport_fp)
        .join(Batch, Pilgrim.batch_id == Batch.id)
        .filter(Batch.status == "open")
        .all()
    )

    seen_in_file: set[str] = set()
    rows: list[ReviewRow] = []

    for rec in records:
        fp = dedup_fingerprint(rec.passport_no, rec.nationality)

        if fp in seen_in_file:
            rows.append(ReviewRow(rec, False, "مكرر داخل الملف", fp))
            continue
        if fp in existing_fps:
            rows.append(ReviewRow(rec, False, "مكرر مع دفعة مفتوحة", fp))
            continue

        age = age_on(rec.birth_date, batch.date_from)
        if age is not None and age < settings.min_age_years:
            seen_in_file.add(fp)
            rows.append(ReviewRow(rec, False, f"العمر {age} < {settings.min_age_years} سنوات", fp))
            continue

        seen_in_file.add(fp)
        rows.append(ReviewRow(rec, True, None, fp))

    return rows


def persist_review(db: Session, batch: Batch, rows: list[ReviewRow]) -> dict:
    """يحفظ السجلات (مقبولة ومستبعدة) في الدفعة. يعيد ملخصاً بالأعداد."""
    accepted = excluded = 0
    for row in rows:
        rec = row.record
        pilgrim = Pilgrim(
            batch_id=batch.id,
            full_name=rec.full_name,
            nationality=rec.nationality,
            gender=rec.gender,
            birth_date=rec.birth_date,
            passport_enc=encrypt(rec.passport_no),
            passport_fp=row.fingerprint,
            visa_no=rec.visa_no,
            whatsapp=rec.whatsapp,
            consent_whatsapp=rec.consent_whatsapp,
            family_key=rec.family_key,
            excluded=not row.accepted,
            exclude_reason=row.reason,
        )
        db.add(pilgrim)
        if row.accepted:
            accepted += 1
        else:
            excluded += 1
    db.commit()
    return {"accepted": accepted, "excluded": excluded}
