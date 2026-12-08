import datetime as dt
from io import BytesIO

from openpyxl import load_workbook

from app.ingest.importer import UnifiedRecord
from app.services import excel_export, grouping, processing


def _rec(name, passport, gender="M"):
    return UnifiedRecord(
        full_name=name,
        nationality="مصري",
        gender=gender,
        birth_date=dt.date(1990, 1, 1),
        passport_no=passport,
    )


def _seed(db, batch):
    records = [_rec("محمد", "A1"), _rec("طفل", "A2", gender="M")]
    records[1] = UnifiedRecord(
        full_name="طفل", nationality="مصري", gender="M", birth_date=dt.date(2024, 1, 1), passport_no="A2"
    )
    rows = processing.review_records(db, batch, records)
    processing.persist_review(db, batch, rows)
    grouping.build_groups(db, batch)


def test_workbook_has_two_sheets(db, batch):
    _seed(db, batch)
    data = excel_export.build_batch_workbook(db, batch)
    wb = load_workbook(BytesIO(data))
    assert wb.sheetnames == ["المقبولون", "المستبعدون"]


def test_passport_hidden_by_default(db, batch):
    _seed(db, batch)
    data = excel_export.build_batch_workbook(db, batch, include_passport_last4=False)
    wb = load_workbook(BytesIO(data))
    headers = [c.value for c in wb["المقبولون"][1]]
    assert "آخر4 جواز" not in headers


def test_passport_last4_when_requested(db, batch):
    _seed(db, batch)
    data = excel_export.build_batch_workbook(db, batch, include_passport_last4=True)
    wb = load_workbook(BytesIO(data))
    ws = wb["المقبولون"]
    headers = [c.value for c in ws[1]]
    assert "آخر4 جواز" in headers
    col = headers.index("آخر4 جواز") + 1
    # القيمة مقنّعة (آخر 4 فقط)
    assert str(ws.cell(row=2, column=col).value).startswith("****")


def test_excluded_sheet_lists_child(db, batch):
    _seed(db, batch)
    data = excel_export.build_batch_workbook(db, batch)
    wb = load_workbook(BytesIO(data))
    names = [row[0].value for row in wb["المستبعدون"].iter_rows(min_row=2)]
    assert "طفل" in names
