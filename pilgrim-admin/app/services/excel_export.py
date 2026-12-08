"""تصدير Excel النهائي للدفعة: ورقة المقبولين + ورقة المستبعدين.

لا تظهر أرقام الجوازات افتراضياً. إذا طُلبت صراحةً (include_passport_last4=True)
تظهر آخر 4 أرقام فقط.
"""
from __future__ import annotations

from io import BytesIO

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.utils import get_column_letter
from sqlalchemy.orm import Session

from ..crypto import decrypt, last4
from ..models import Batch, Permit, Pilgrim

HEADER_FILL = PatternFill("solid", fgColor="1F4E78")
HEADER_FONT = Font(color="FFFFFF", bold=True)


def _style_header(ws, ncols: int) -> None:
    for c in range(1, ncols + 1):
        cell = ws.cell(row=1, column=c)
        cell.fill = HEADER_FILL
        cell.font = HEADER_FONT
        cell.alignment = Alignment(horizontal="center", vertical="center")
    ws.freeze_panes = "A2"
    for c in range(1, ncols + 1):
        ws.column_dimensions[get_column_letter(c)].width = 20


def _permit_status_ar(status: str | None) -> str:
    return {"not_shown": "لم يظهر", "ready": "جاهز", "sent": "أُرسل"}.get(status or "not_shown", "لم يظهر")


def build_batch_workbook(db: Session, batch: Batch, include_passport_last4: bool = False) -> bytes:
    wb = Workbook()

    # ---- ورقة المقبولين ----
    ws = wb.active
    ws.title = "المقبولون"
    ws.sheet_view.rightToLeft = True

    headers = ["الاسم", "الجنسية", "الجنس", "رقم المجموعة",
               "تاريخ ووقت الموعد", "حالة التصريح", "ملاحظات"]
    if include_passport_last4:
        headers.insert(1, "آخر4 جواز")
    ws.append(headers)

    accepted = (
        db.query(Pilgrim)
        .filter(Pilgrim.batch_id == batch.id, Pilgrim.excluded.is_(False))
        .order_by(Pilgrim.group_id, Pilgrim.full_name)
        .all()
    )

    for p in accepted:
        permit = (
            db.query(Permit)
            .filter(Permit.pilgrim_id == p.id)
            .order_by(Permit.created_at.desc())
            .first()
        )
        appt = permit.appointment_at.strftime("%Y-%m-%d %H:%M") if permit and permit.appointment_at else ""
        pstatus = _permit_status_ar(permit.status if permit else None)
        group_no = p.group.number if p.group else ""

        row = [p.full_name, p.nationality, "ذكر" if p.gender == "M" else "أنثى",
               group_no, appt, pstatus, ""]
        if include_passport_last4:
            pp = last4(decrypt(p.passport_enc)) if p.passport_enc else ""
            row.insert(1, pp)
        ws.append(row)

    _style_header(ws, len(headers))

    # ---- ورقة المستبعدين ----
    ws2 = wb.create_sheet("المستبعدون")
    ws2.sheet_view.rightToLeft = True
    ws2.append(["الاسم", "الجنسية", "الجنس", "سبب الاستبعاد"])
    excluded = (
        db.query(Pilgrim)
        .filter(Pilgrim.batch_id == batch.id, Pilgrim.excluded.is_(True))
        .order_by(Pilgrim.full_name)
        .all()
    )
    for p in excluded:
        ws2.append([p.full_name, p.nationality,
                    "ذكر" if p.gender == "M" else "أنثى", p.exclude_reason or ""])
    _style_header(ws2, 4)

    buf = BytesIO()
    wb.save(buf)
    return buf.getvalue()
