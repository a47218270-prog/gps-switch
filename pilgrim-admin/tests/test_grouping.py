import datetime as dt

from app.ingest.importer import UnifiedRecord
from app.models import Group, Pilgrim
from app.services import grouping, processing


def _rec(name, passport, gender="M", family=None):
    return UnifiedRecord(
        full_name=name,
        nationality="مصري",
        gender=gender,
        birth_date=dt.date(1990, 1, 1),
        passport_no=passport,
        family_key=family,
    )


def _seed(db, batch, records):
    rows = processing.review_records(db, batch, records)
    processing.persist_review(db, batch, rows)


def test_groups_are_same_gender_and_sized(db, batch):
    records = [_rec(f"m{i}", f"M{i}", "M") for i in range(4)] + [
        _rec(f"f{i}", f"F{i}", "F") for i in range(4)
    ]
    _seed(db, batch, records)
    summary = grouping.build_groups(db, batch, size=4)
    assert summary["M"]["groups"] == 1 and summary["M"]["members"] == 4
    assert summary["F"]["groups"] == 1 and summary["F"]["members"] == 4
    for g in db.query(Group).filter(Group.batch_id == batch.id).all():
        members = db.query(Pilgrim).filter(Pilgrim.group_id == g.id).all()
        assert all(m.gender == g.gender for m in members)


def test_incomplete_group_flagged(db, batch):
    _seed(db, batch, [_rec(f"m{i}", f"M{i}", "M") for i in range(5)])
    summary = grouping.build_groups(db, batch, size=4)
    assert summary["M"]["groups"] == 2
    assert summary["M"]["incomplete"] == 1  # المجموعة الثانية فيها 1


def test_family_kept_together(db, batch):
    # عائلة من 3 + فردان، حجم 4: العائلة يجب أن تبقى في مجموعة واحدة
    records = [
        _rec("أب", "F1", "M", family="عائلة"),
        _rec("ابن1", "F2", "M", family="عائلة"),
        _rec("ابن2", "F3", "M", family="عائلة"),
        _rec("غريب1", "G1", "M"),
        _rec("غريب2", "G2", "M"),
    ]
    _seed(db, batch, records)
    grouping.build_groups(db, batch, size=4)
    groups = db.query(Group).filter(Group.batch_id == batch.id).all()
    # أعضاء كل مجموعة
    group_names = []
    for g in groups:
        names = {p.full_name for p in db.query(Pilgrim).filter(Pilgrim.group_id == g.id).all()}
        group_names.append(names)
    # العائلة الثلاثة في نفس المجموعة
    fam = {"أب", "ابن1", "ابن2"}
    assert any(fam.issubset(names) for names in group_names)


def test_rebuild_is_idempotent(db, batch):
    _seed(db, batch, [_rec(f"m{i}", f"M{i}", "M") for i in range(4)])
    grouping.build_groups(db, batch, size=4)
    grouping.build_groups(db, batch, size=4)  # إعادة بناء
    assert db.query(Group).filter(Group.batch_id == batch.id).count() == 1
