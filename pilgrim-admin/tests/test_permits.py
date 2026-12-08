import datetime as dt

import pytest

from app.models import Pilgrim
from app.services import permits as permits_svc
from tests.conftest import MINI_PDF


def _pilgrim(db, batch, **kw):
    from app.crypto import dedup_fingerprint, encrypt

    p = Pilgrim(
        batch_id=batch.id,
        full_name=kw.get("name", "محمد"),
        nationality="مصري",
        gender="M",
        passport_enc=encrypt("A1"),
        passport_fp=dedup_fingerprint("A1", "مصري"),
        **{k: v for k, v in kw.items() if k != "name"},
    )
    db.add(p)
    db.commit()
    db.refresh(p)
    return p


def test_archive_computes_sha_and_encrypts(db, batch):
    import hashlib
    import os

    p = _pilgrim(db, batch)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)
    assert permit.status == "ready"
    assert permit.sha256 == hashlib.sha256(MINI_PDF).hexdigest()
    # الملف على القرص مشفّر (ليس نفس البايتات)
    with open(permit.file_path, "rb") as f:
        on_disk = f.read()
    assert on_disk != MINI_PDF
    assert os.path.exists(permit.file_path)


def test_read_permit_roundtrip(db, batch):
    p = _pilgrim(db, batch)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)
    assert permits_svc.read_permit_bytes(permit) == MINI_PDF


def test_read_detects_tamper(db, batch):
    p = _pilgrim(db, batch)
    permit = permits_svc.archive_permit(db, p, MINI_PDF)
    permit.sha256 = "0" * 64  # بصمة خاطئة
    db.commit()
    with pytest.raises(RuntimeError):
        permits_svc.read_permit_bytes(permit)


def test_purge_expired(db, batch):
    p = _pilgrim(db, batch)
    old = permits_svc.archive_permit(
        db,
        p,
        MINI_PDF,
        appointment_at=dt.datetime.now(dt.UTC) - dt.timedelta(days=60),
    )
    fresh = permits_svc.archive_permit(
        db,
        p,
        MINI_PDF,
        appointment_at=dt.datetime.now(dt.UTC) + dt.timedelta(days=5),
    )
    deleted = permits_svc.purge_expired(db)
    assert deleted == 1
    from app.models import Permit

    remaining = {pr.id for pr in db.query(Permit).all()}
    assert fresh.id in remaining and old.id not in remaining
