"""أرشفة التصاريح التي استُلمت رسمياً من نسك.

النظام لا يولّد ولا يعدّل أي تصريح أو QR. دوره هنا:
  • تخزين ملف PDF الذي رفعته أنت (بعد استلامه رسمياً) مشفّراً على القرص.
  • حساب بصمة SHA-256 لإثبات أن الملف المحفوظ هو نفسه الذي رُفع.
  • ربط التصريح بالمعتمر الصحيح فقط.
"""
from __future__ import annotations

import datetime as dt
import hashlib
import os
import uuid

from cryptography.fernet import Fernet
from sqlalchemy.orm import Session

from ..config import get_settings
from ..models import Permit, Pilgrim

settings = get_settings()


def _storage_path(batch_id: int) -> str:
    path = os.path.join(settings.storage_dir, "permits", str(batch_id))
    os.makedirs(path, exist_ok=True)
    return path


def _fernet() -> Fernet:
    key = settings.field_encryption_key
    if not key:
        raise RuntimeError("FIELD_ENCRYPTION_KEY غير مضبوط لتشفير الملفات.")
    return Fernet(key.encode())


def archive_permit(
    db: Session,
    pilgrim: Pilgrim,
    content: bytes,
    appointment_at: dt.datetime | None = None,
    note: str | None = None,
) -> Permit:
    """يؤرشف ملف تصريح مستلَم للمعتمر المحدّد. يعيد سجل Permit.

    الملف يُخزَّن مشفّراً؛ البصمة تُحسب على المحتوى الأصلي (قبل التشفير).
    """
    sha = hashlib.sha256(content).hexdigest()

    folder = _storage_path(pilgrim.batch_id)
    fname = f"{uuid.uuid4().hex}.pdf.enc"
    full = os.path.join(folder, fname)

    with open(full, "wb") as f:
        f.write(_fernet().encrypt(content))

    permit = Permit(
        pilgrim_id=pilgrim.id,
        batch_id=pilgrim.batch_id,
        status="ready",
        file_path=full,
        sha256=sha,
        appointment_at=appointment_at,
        note=note,
    )
    db.add(permit)
    db.commit()
    db.refresh(permit)
    return permit


def read_permit_bytes(permit: Permit) -> bytes:
    """يفك تشفير الملف المؤرشف ويتحقّق من مطابقة البصمة قبل إعادته."""
    if not permit.file_path or not os.path.exists(permit.file_path):
        raise FileNotFoundError("ملف التصريح غير موجود.")
    with open(permit.file_path, "rb") as f:
        content = _fernet().decrypt(f.read())
    if permit.sha256 and hashlib.sha256(content).hexdigest() != permit.sha256:
        raise RuntimeError("بصمة التصريح لا تطابق المحفوظ — احتمال تلف الملف.")
    return content


def purge_expired(db: Session) -> int:
    """يحذف التصاريح التي مضى على موعدها أكثر من PERMIT_RETENTION_DAYS. يعيد العدد المحذوف."""
    cutoff = dt.datetime.now(dt.timezone.utc) - dt.timedelta(days=settings.permit_retention_days)
    expired = (
        db.query(Permit)
        .filter(Permit.appointment_at.isnot(None), Permit.appointment_at < cutoff)
        .all()
    )
    count = 0
    for permit in expired:
        if permit.file_path and os.path.exists(permit.file_path):
            os.remove(permit.file_path)
        db.delete(permit)
        count += 1
    db.commit()
    return count
