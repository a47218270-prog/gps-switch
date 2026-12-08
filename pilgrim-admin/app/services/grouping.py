"""تكوين المجموعات: حجم ثابت (افتراضياً 4)، نفس الجنس، مع إبقاء العائلة معاً قدر الإمكان."""
from __future__ import annotations

from collections import defaultdict

from sqlalchemy.orm import Session

from ..config import get_settings
from ..models import Batch, Group, Pilgrim

settings = get_settings()


def _chunk_keeping_families(pilgrims: list[Pilgrim], size: int) -> list[list[Pilgrim]]:
    """يرتّب بحيث تبقى العائلة (نفس family_key) متجاورة ثم يقطّع إلى مجموعات بالحجم المطلوب.

    هذه مقاربة عملية: نجمع أفراد كل عائلة معاً، ونرتّب العائلات من الأكبر للأصغر،
    ثم نملأ المجموعات بالتتابع. العائلات الأكبر من الحجم تُقسَّم حتماً، لكن أفرادها
    يبقون في مجموعات متتالية.
    """
    by_family: dict[str, list[Pilgrim]] = defaultdict(list)
    for p in pilgrims:
        key = (p.family_key or f"__solo_{p.id}").strip()
        by_family[key].append(p)

    # العائلات الأكبر أولاً لتقليل تشتّتها
    families = sorted(by_family.values(), key=len, reverse=True)

    ordered: list[Pilgrim] = []
    for fam in families:
        ordered.extend(fam)

    return [ordered[i : i + size] for i in range(0, len(ordered), size)]


def build_groups(db: Session, batch: Batch, size: int | None = None) -> dict:
    """يحذف المجموعات السابقة لهذه الدفعة ويعيد بناءها. يعيد ملخصاً.

    يجمع كل جنس على حدة. آخر مجموعة في كل جنس قد تكون أصغر من الحجم المطلوب
    وتُعلَّم كـ "ناقصة" لينتبه المشرف.
    """
    size = size or settings.group_size

    # تنظيف المجموعات القديمة
    db.query(Pilgrim).filter(Pilgrim.batch_id == batch.id).update({Pilgrim.group_id: None})
    db.query(Group).filter(Group.batch_id == batch.id).delete()
    db.flush()

    accepted = (
        db.query(Pilgrim)
        .filter(Pilgrim.batch_id == batch.id, Pilgrim.excluded.is_(False))
        .all()
    )

    number = 0
    summary = {"M": {"groups": 0, "members": 0, "incomplete": 0},
               "F": {"groups": 0, "members": 0, "incomplete": 0}}

    for gender in ("M", "F"):
        members = [p for p in accepted if p.gender == gender]
        for chunk in _chunk_keeping_families(members, size):
            number += 1
            grp = Group(batch_id=batch.id, number=number, gender=gender)
            db.add(grp)
            db.flush()
            for p in chunk:
                p.group_id = grp.id
            summary[gender]["groups"] += 1
            summary[gender]["members"] += len(chunk)
            if len(chunk) < size:
                summary[gender]["incomplete"] += 1

    db.commit()
    return summary
